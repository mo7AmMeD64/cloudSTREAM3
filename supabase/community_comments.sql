-- Comments on recommendations and removal of accounts. Run after
-- community_limits.sql, then deploy functions/community again.

create table community.comments (
  id bigint generated always as identity primary key,
  post_id bigint not null references community.posts(id) on delete cascade,
  user_id uuid not null references community.profiles(user_id) on delete cascade,
  body text not null check (char_length(body) between 1 and 300),
  created_at timestamptz not null default now()
);
create index comments_post on community.comments (post_id, id);
create index comments_user on community.comments (user_id);

-- Two comments per person on each post. Both come back two hours after the first
-- one; deleting a comment does not give it back.
create table community.comment_quota (
  person text not null,
  post_id bigint not null references community.posts(id) on delete cascade,
  started_at timestamptz not null default now(),
  used integer not null default 1,
  primary key (person, post_id)
);

-- Mailboxes whose account was removed by an admin. Only a hash is kept.
create table community.removed (
  person text primary key,
  created_at timestamptz not null default now()
);

alter table community.comments enable row level security;
alter table community.comment_quota enable row level security;
alter table community.removed enable row level security;

create function community.is_banned(p_user uuid) returns boolean
language sql stable set search_path = '' as $$
  select p_user is not null
    and not exists (select 1 from community.profiles where user_id = p_user and is_admin)
    and (exists (select 1 from community.removed r where r.person = community.person(p_user))
      or exists (select 1 from community.profiles b
                 where b.banned and b.user_id in (select community.same_person(p_user))))
$$;
revoke all on function community.is_banned(uuid) from public, anon, authenticated;

create function public.community_comments(p_post bigint, p_before bigint default null) returns jsonb
language sql security definer stable set search_path = '' as $$
  with post as (
    select x.id from community.posts x join community.profiles p on p.user_id = x.user_id
    where x.id = p_post and not x.hidden and not p.banned
  ), visible as (
    select c.id, c.body, c.created_at, c.user_id, p.username, p.is_admin, p.avatar_at, p.frame
    from community.comments c join community.profiles p on p.user_id = c.user_id
    where c.post_id = (select id from post) and not p.banned
  ), older as (
    select * from visible where p_before is null or id < p_before
  ), viewer as (
    select p.username, p.is_admin from community.profiles p where p.user_id = auth.uid()
  ), quota as (
    select q.used, q.started_at from community.comment_quota q
    where q.post_id = p_post and q.person = community.person(auth.uid())
      and q.started_at > now() - interval '2 hours'
  )
  select jsonb_build_object(
    'found', exists (select 1 from post),
    'comments', coalesce((
      select jsonb_agg(jsonb_build_object(
          'id', c.id, 'body', c.body, 'created_at', c.created_at, 'username', c.username,
          'mine', coalesce(c.user_id = auth.uid(), false), 'admin', c.is_admin,
          'avatar', case when c.avatar_at is not null
            then c.user_id::text || '.jpg?v=' || extract(epoch from c.avatar_at)::bigint end,
          'frame', case when community.can_use(c.user_id, c.frame) then c.frame end)
        order by c.id desc)
      from (select * from older order by id desc limit 30) c), '[]'::jsonb),
    'more', (select count(*) from older) > 30,
    'total', (select count(*) from visible),
    'username', (select username from viewer),
    'admin', coalesce((select is_admin from viewer), false),
    'banned', community.is_banned(auth.uid()),
    'left', case when coalesce((select is_admin from viewer), false) then 2
      else greatest(0, 2 - coalesce((select used from quota), 0)) end,
    'reset_in', coalesce((select ceil(extract(epoch from
      started_at + interval '2 hours' - now()))::integer from quota), 0))
$$;

create function public.community_add_comment(p_post bigint, p_body text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_body text; v_admin boolean; v_used integer;
begin
  if not exists (select 1 from auth.users where id = auth.uid() and email_confirmed_at is not null) then
    raise exception 'not_signed_in';
  end if;
  select is_admin into v_admin from community.profiles where user_id = auth.uid();
  if not found then raise exception 'no_profile'; end if;
  if community.is_banned(auth.uid()) then raise exception 'banned'; end if;
  -- Drop invisible and direction-changing characters, then keep it one paragraph.
  v_body := btrim(regexp_replace(
    regexp_replace(coalesce(p_body, ''), '[\u200B\u202A-\u202E\u2066-\u2069]', '', 'g'),
    '\s+', ' ', 'g'));
  if v_body = '' or char_length(v_body) > 300 then raise exception 'comment_invalid'; end if;
  perform 1 from community.posts x join community.profiles p on p.user_id = x.user_id
  where x.id = p_post and not x.hidden and not p.banned
  for share of x;
  if not found then raise exception 'not_found'; end if;
  perform community.check_text(v_body);
  if not v_admin then
    -- One statement, so parallel requests cannot pass the limit.
    insert into community.comment_quota as q (person, post_id)
    values (community.person(auth.uid()), p_post)
    on conflict (person, post_id) do update set
      used = case when q.started_at <= now() - interval '2 hours' then 1 else q.used + 1 end,
      started_at = case when q.started_at <= now() - interval '2 hours' then now() else q.started_at end
    returning used into v_used;
    if v_used > 2 then raise exception 'comment_limit'; end if;
  end if;
  insert into community.comments (post_id, user_id, body) values (p_post, auth.uid(), v_body);
  delete from community.comment_quota where started_at < now() - interval '1 day';
end $$;

create function public.community_delete_comment(p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  delete from community.comments
  where id = p_id and (user_id = auth.uid()
    or exists (select 1 from community.profiles where user_id = auth.uid() and is_admin));
  if not found then raise exception 'not_allowed'; end if;
end $$;

create function public.community_ban_comment(p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
declare v_target uuid;
begin
  if not exists (select 1 from community.profiles where user_id = auth.uid() and is_admin) then
    raise exception 'not_allowed';
  end if;
  select user_id into v_target from community.comments where id = p_id;
  update community.profiles set banned = true where user_id = v_target and not is_admin;
  if found then
    delete from community.likes where person = community.person(v_target);
  end if;
end $$;

-- First half of removing an account; functions/community deletes it afterwards.
create function public.community_ban_and_remove(p_admin uuid, p_post bigint, p_comment bigint) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_target uuid;
begin
  if not exists (select 1 from community.profiles where user_id = p_admin and is_admin) then
    return jsonb_build_object('status', 'forbidden');
  end if;
  if p_comment is not null then
    select user_id into v_target from community.comments where id = p_comment;
  else
    select user_id into v_target from community.posts where id = p_post;
  end if;
  if v_target is null then return jsonb_build_object('status', 'not_found'); end if;
  if exists (select 1 from community.profiles
      where is_admin and user_id in (select community.same_person(v_target))) then
    return jsonb_build_object('status', 'forbidden');
  end if;
  insert into community.removed (person) values (community.person(v_target)) on conflict do nothing;
  update community.profiles set banned = true where user_id in (select community.same_person(v_target));
  delete from community.likes where person = community.person(v_target);
  delete from community.unlocks where user_id = v_target;
  return jsonb_build_object('status', 'ok', 'user', v_target);
end $$;

revoke all on function public.community_comments(bigint, bigint),
  public.community_add_comment(bigint, text), public.community_delete_comment(bigint),
  public.community_ban_comment(bigint), public.community_ban_and_remove(uuid, bigint, bigint)
  from public, anon, authenticated;
grant execute on function public.community_comments(bigint, bigint) to anon, authenticated;
grant execute on function public.community_add_comment(bigint, text),
  public.community_delete_comment(bigint), public.community_ban_comment(bigint) to authenticated;
grant execute on function public.community_ban_and_remove(uuid, bigint, bigint) to service_role;

-- Existing functions, now aware of removed mailboxes and comment counts.
create or replace function public.community_feed(p_before bigint default null, p_sort text default 'new', p_before_likes integer default null)
returns jsonb language sql stable security definer set search_path = '' as $$
  with viewer as (select community.person(auth.uid()) as person)
  select coalesce(jsonb_agg(to_jsonb(r) - 'rank' order by r.rank desc, r.id desc), '[]'::jsonb) from (
    select x.id, x.title, x.year, x.media_type, x.poster_path, x.note, x.created_at,
           p.username, coalesce(x.user_id = auth.uid(), false) as mine,
           x.like_count as likes,
           exists (select 1 from community.likes l, viewer v
                   where l.post_id = x.id and l.person = v.person) as liked,
           (select count(*) from community.comments c
              join community.profiles cp on cp.user_id = c.user_id
              where c.post_id = x.id and not cp.banned) as comments,
           case when p.avatar_at is not null
             then p.user_id::text || '.jpg?v=' || extract(epoch from p.avatar_at)::bigint end as avatar,
           case when community.can_use(p.user_id, p.frame) then p.frame end as frame,
           case when p_sort = 'top' then x.like_count else 0 end as rank
    from community.posts x join community.profiles p using (user_id)
    where not x.hidden and not p.banned
      and (p_sort is distinct from 'top' or x.like_count > 0)
      and (p_before is null or case when p_sort = 'top'
                                    then (x.like_count, x.id) < (p_before_likes, p_before)
                                    else x.id < p_before end)
    order by rank desc, x.id desc limit 20) r
$$;

create or replace function public.community_me() returns jsonb
language sql stable security definer set search_path = '' as $$
  select jsonb_build_object(
    'username', p.username,
    'banned', community.is_banned(auth.uid()),
    'admin', coalesce(p.is_admin, false),
    -- Admins have no daily limit, so their counter never goes down.
    'remaining', case when p.is_admin then 2 else greatest(0, 2 - (
      select count(*) from community.post_log g
      where g.person = community.person(auth.uid())
      and (g.created_at at time zone 'Asia/Baghdad')::date = (now() at time zone 'Asia/Baghdad')::date)) end)
  from (select 1) one left join community.profiles p on p.user_id = auth.uid()
$$;

create or replace function public.community_set_username(p_username text) returns void
language plpgsql security definer set search_path = '' as $$
declare
  v text := regexp_replace(btrim(coalesce(p_username,'')), '\s+', ' ', 'g');
  v_old text; v_admin boolean; v_person text;
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  v_person := community.person(auth.uid());
  perform pg_advisory_xact_lock(hashtextextended(v_person, 3));
  select username, is_admin into v_old, v_admin
    from community.profiles where user_id = auth.uid();
  if v_old = v then return; end if;
  if community.is_banned(auth.uid()) then raise exception 'banned'; end if;
  if v !~ '^[A-Za-z0-9_ء-ي ]{3,20}$' then raise exception 'username_invalid'; end if;
  if not coalesce(v_admin, false)
     and lower(v) ~ '(admin|developer|cloud ?3|koda|moderator|مشرف|مطور|الاداره|الإدارة|المدير)' then
    raise exception 'username_invalid';
  end if;
  perform community.check_text(v);
  begin
    if v_old is null then
      insert into community.profiles (user_id, username) values (auth.uid(), v)
      on conflict (user_id) do nothing;
    else
      if community.changes_left(auth.uid(), 'name') <= 0 then raise exception 'name_limit'; end if;
      update community.profiles set username = v where user_id = auth.uid();
      insert into community.change_log (person, kind) values (v_person, 'name');
    end if;
  exception when unique_violation then raise exception 'username_taken';
  end;
end $$;

create or replace function public.community_like(p_id bigint, p_like boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_person text; v_owner uuid; v_count integer;
begin
  if not exists (select 1 from auth.users where id = auth.uid() and email_confirmed_at is not null) then
    raise exception 'not_signed_in';
  end if;
  v_person := community.person(auth.uid());
  -- Locking the post first keeps likes and deletion in one order.
  select user_id into v_owner from community.posts where id = p_id and not hidden for no key update;
  if not found then raise exception 'not_found'; end if;
  if p_like then
    if community.person(v_owner) = v_person then raise exception 'own_post'; end if;
    if community.is_banned(auth.uid()) then raise exception 'banned'; end if;
    insert into community.likes (post_id, person, user_id) values (p_id, v_person, auth.uid())
    on conflict do nothing;
  else
    delete from community.likes where post_id = p_id and person = v_person;
  end if;
  select like_count into v_count from community.posts where id = p_id;
  return jsonb_build_object('likes', v_count, 'liked', coalesce(p_like, false));
end $$;

create or replace function public.community_report(p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not exists (select 1 from auth.users where id = auth.uid() and email_confirmed_at is not null) then
    raise exception 'not_signed_in';
  end if;
  if community.is_banned(auth.uid()) then raise exception 'banned'; end if;
  insert into community.reports (post_id, reporter)
  select id, auth.uid() from community.posts where id = p_id and user_id <> auth.uid()
  on conflict do nothing;
  -- Reports never hide an admin's post.
  update community.posts x set hidden = true
  where x.id = p_id
    and (select count(distinct community.email_key(u.email))
         from community.reports r join auth.users u on u.id = r.reporter
         where r.post_id = p_id) >= 3
    and not exists (select 1 from community.profiles p where p.user_id = x.user_id and p.is_admin);
end $$;
