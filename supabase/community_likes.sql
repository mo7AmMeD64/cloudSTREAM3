-- Run after community.sql: likes, a "most liked" order, and permanent deletion of posts.

create function community.person(p_user uuid) returns text
language sql stable set search_path = '' as $$
  select md5(community.email_key(email)) from auth.users where id = p_user
$$;

-- What the daily limit counts. It outlives a deleted post, so deleting and
-- posting again does not reset the limit. It holds no content.
create table community.post_log (
  id bigint generated always as identity primary key,
  person text not null,
  created_at timestamptz not null default now()
);
create index post_log_person_idx on community.post_log (person, created_at);
alter table community.post_log enable row level security;
insert into community.post_log (person, created_at)
select community.person(user_id), created_at from community.posts
where created_at > now() - interval '2 days';

-- Posts are now removed for good.
delete from community.posts where deleted_at is not null;
alter table community.posts drop column deleted_at;
create index if not exists posts_feed_idx on community.posts (id desc) where not hidden;

alter table community.posts add column like_count integer not null default 0;
create table community.likes (
  post_id bigint not null references community.posts(id) on delete cascade,
  person text not null,
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, person)
);
create index likes_user_idx on community.likes (user_id);
create index likes_person_idx on community.likes (person);
alter table community.likes enable row level security;

-- Security definer: deleting an account cascades here as the auth service role.
create function community.count_like() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    update community.posts set like_count = like_count + 1 where id = new.post_id;
  else
    update community.posts set like_count = like_count - 1 where id = old.post_id;
  end if;
  return null;
end $$;
create trigger likes_count after insert or delete on community.likes
  for each row execute function community.count_like();

revoke all on function community.person(uuid), community.count_like()
  from public, anon, authenticated;

create or replace function public.community_set_username(p_username text) returns void
language plpgsql security definer set search_path = '' as $$
declare v text := regexp_replace(btrim(coalesce(p_username,'')), '\s+', ' ', 'g');
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  if v !~ '^[A-Za-z0-9_ء-ي ]{3,20}$' then raise exception 'username_invalid'; end if;
  if lower(v) ~ '(admin|developer|cloud ?3|koda|moderator|مشرف|مطور|الاداره|الإدارة|المدير)' then
    raise exception 'username_invalid';
  end if;
  perform community.check_text(v);
  begin
    insert into community.profiles (user_id, username) values (auth.uid(), v)
    on conflict (user_id) do nothing;
  exception when unique_violation then raise exception 'username_taken';
  end;
end $$;

create or replace function public.community_me() returns jsonb
language sql security definer stable set search_path = '' as $$
  select jsonb_build_object(
    'username', p.username,
    'banned', not coalesce(p.is_admin, false) and exists (
      select 1 from community.profiles b
      where b.banned and b.user_id in (select community.same_person(auth.uid()))),
    'admin', coalesce(p.is_admin, false),
    -- Admins have no daily limit, so their counter never goes down.
    'remaining', case when p.is_admin then 2 else greatest(0, 2 - (
      select count(*) from community.post_log g
      where g.person = community.person(auth.uid())
      and (g.created_at at time zone 'Asia/Baghdad')::date = (now() at time zone 'Asia/Baghdad')::date)) end)
  from (select 1) one left join community.profiles p on p.user_id = auth.uid()
$$;

create or replace function public.community_create_post(
  p_user uuid, p_tmdb_id int, p_media_type text, p_title text,
  p_year text, p_poster_path text, p_note text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_banned boolean; v_admin boolean; v_person text; v_note text := btrim(coalesce(p_note,''));
begin
  if not exists (select 1 from auth.users where id = p_user and email_confirmed_at is not null) then
    raise exception 'not_signed_in';
  end if;
  v_person := community.person(p_user);
  -- Serializes one person's posts, so parallel requests cannot pass the limit.
  perform pg_advisory_xact_lock(hashtextextended(v_person, 0));
  select banned, is_admin into v_banned, v_admin from community.profiles where user_id = p_user for update;
  if not found then raise exception 'no_profile'; end if;
  if not v_admin then
    if v_banned or exists (select 1 from community.profiles b
        where b.banned and b.user_id in (select community.same_person(p_user))) then
      raise exception 'banned';
    end if;
    if (select count(*) from community.post_log where person = v_person
        and (created_at at time zone 'Asia/Baghdad')::date = (now() at time zone 'Asia/Baghdad')::date) >= 2 then
      raise exception 'daily_limit';
    end if;
  end if;
  if exists (select 1 from community.posts where user_id = p_user and tmdb_id = p_tmdb_id
             and media_type = p_media_type) then
    raise exception 'duplicate';
  end if;
  perform community.check_text(v_note);
  insert into community.posts (user_id, tmdb_id, media_type, title, year, poster_path, note)
  values (p_user, p_tmdb_id, p_media_type, left(p_title,200), p_year, p_poster_path, v_note);
  insert into community.post_log (person) values (v_person);
  delete from community.post_log where created_at < now() - interval '3 days';
end $$;

-- Removes the post, its likes and its reports for good.
create or replace function public.community_delete(p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  delete from community.posts
  where id = p_id and (user_id = auth.uid()
    or exists (select 1 from community.profiles where user_id = auth.uid() and is_admin));
  if not found then raise exception 'not_allowed'; end if;
end $$;

create or replace function public.community_ban(p_post_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
declare v_target uuid;
begin
  if not exists (select 1 from community.profiles where user_id = auth.uid() and is_admin) then
    raise exception 'not_allowed';
  end if;
  select user_id into v_target from community.posts where id = p_post_id;
  update community.profiles set banned = true where user_id = v_target and not is_admin;
  if found then
    delete from community.likes where person = community.person(v_target);
  end if;
end $$;

-- p_like states what the caller wants, so a repeated request changes nothing.
create function public.community_like(p_id bigint, p_like boolean) returns jsonb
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
    if exists (select 1 from community.profiles b
        where b.banned and b.user_id in (select community.same_person(auth.uid()))) then
      raise exception 'banned';
    end if;
    insert into community.likes (post_id, person, user_id) values (p_id, v_person, auth.uid())
    on conflict do nothing;
  else
    delete from community.likes where post_id = p_id and person = v_person;
  end if;
  select like_count into v_count from community.posts where id = p_id;
  return jsonb_build_object('likes', v_count, 'liked', coalesce(p_like, false));
end $$;

-- The new parameters have defaults, so released builds keep working.
drop function public.community_feed(bigint);
create function public.community_feed(
  p_before bigint default null, p_sort text default 'new', p_before_likes integer default null)
returns jsonb language sql security definer stable set search_path = '' as $$
  with viewer as (select community.person(auth.uid()) as person)
  select coalesce(jsonb_agg(to_jsonb(r) - 'rank' order by r.rank desc, r.id desc), '[]'::jsonb) from (
    select x.id, x.title, x.year, x.media_type, x.poster_path, x.note, x.created_at,
           p.username, coalesce(x.user_id = auth.uid(), false) as mine,
           x.like_count as likes,
           exists (select 1 from community.likes l, viewer v
                   where l.post_id = x.id and l.person = v.person) as liked,
           case when p_sort = 'top' then x.like_count else 0 end as rank
    from community.posts x join community.profiles p using (user_id)
    where not x.hidden and not p.banned
      and (p_sort is distinct from 'top' or x.like_count > 0)
      and (p_before is null or case when p_sort = 'top'
                                    then (x.like_count, x.id) < (p_before_likes, p_before)
                                    else x.id < p_before end)
    order by rank desc, x.id desc limit 20) r
$$;

revoke all on function public.community_feed(bigint, text, integer), public.community_like(bigint, boolean)
  from public, anon, authenticated;
grant execute on function public.community_feed(bigint, text, integer) to anon, authenticated;
grant execute on function public.community_like(bigint, boolean) to authenticated;

-- A banned person's reports do not count.
create or replace function public.community_report(p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not exists (select 1 from auth.users where id = auth.uid() and email_confirmed_at is not null) then
    raise exception 'not_signed_in';
  end if;
  if exists (select 1 from community.profiles b
      where b.banned and b.user_id in (select community.same_person(auth.uid()))) then
    raise exception 'banned';
  end if;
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
