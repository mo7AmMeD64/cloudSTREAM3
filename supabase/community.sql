-- Community recommendations. Tables live in a schema the REST API does not expose.
create schema if not exists community;
revoke all on schema community from public, anon, authenticated;

create table community.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  username text not null check (username ~ '^[A-Za-z0-9_ء-ي ]{3,20}$'),
  is_admin boolean not null default false,
  banned boolean not null default false,
  rules_accepted_at timestamptz not null default now()
);
create unique index profiles_username_key on community.profiles (lower(username));

create table community.posts (
  id bigint generated always as identity primary key,
  user_id uuid not null references community.profiles(user_id) on delete cascade,
  tmdb_id integer not null check (tmdb_id > 0),
  media_type text not null check (media_type in ('movie','tv')),
  title text not null check (char_length(title) between 1 and 200),
  year text check (year ~ '^[0-9]{4}$'),
  poster_path text check (poster_path ~ '^/[A-Za-z0-9_-]+\.(jpg|png)$'),
  note text not null default '' check (char_length(note) <= 300),
  hidden boolean not null default false,
  deleted_at timestamptz,
  created_at timestamptz not null default now()
);
create index posts_feed_idx on community.posts (id desc) where deleted_at is null and not hidden;
create index posts_user_idx on community.posts (user_id, created_at);

create table community.reports (
  post_id bigint not null references community.posts(id) on delete cascade,
  reporter uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, reporter)
);
create table community.banned_words (word text primary key);
insert into community.banned_words values
  ('سكس'),('اباحي'),('اباحيه'),('بورن'),('porn'),('sex'),('xxx'),
  ('رافضي'),('روافض'),('ناصبي'),('نواصب'),('صفوي'),('مجوسي');
create table community.config (key text primary key, value text not null);

alter table community.profiles enable row level security;
alter table community.posts enable row level security;
alter table community.reports enable row level security;
alter table community.banned_words enable row level security;
alter table community.config enable row level security;

create function community.check_text(p text) returns void
language plpgsql set search_path = '' as $$
declare t text;
begin
  t := translate(lower(coalesce(p,'')), 'أإآةىـًٌٍَُِّْ', 'ااا' || 'هي');
  if t ~ '(https?://|www\.|t\.me/|[a-z0-9-]+\.(com|net|org|me|io)\M)' then
    raise exception 'link_not_allowed';
  end if;
  if exists (
    select 1 from regexp_split_to_table(t, '[^a-z0-9ء-ي]+') w
    join community.banned_words b on w = b.word or w = 'ال' || b.word or w = 'وال' || b.word
  ) then
    raise exception 'bad_word';
  end if;
end $$;

-- One mailbox is one person: name+1@ reaches the same inbox as name@, and Gmail
-- also ignores dots. The limit, bans and reports count people, not accounts.
create function community.email_key(p text) returns text
language sql immutable set search_path = '' as $$
  select case when d in ('gmail.com', 'googlemail.com')
              then replace(l, '.', '') || '@gmail.com'
              else l || '@' || d end
  from (select split_part(split_part(lower(p), '@', 1), '+', 1) as l,
               split_part(lower(p), '@', 2) as d) e
$$;

-- Every account with a profile that belongs to the same person, the given one included.
create function community.same_person(p_user uuid) returns setof uuid
language sql stable set search_path = '' as $$
  select p_user
  union
  select p.user_id from community.profiles p join auth.users u on u.id = p.user_id
  where community.email_key(u.email) =
        (select community.email_key(email) from auth.users where id = p_user)
$$;
revoke all on function community.email_key(text), community.same_person(uuid)
  from public, anon, authenticated;

create function public.community_me() returns jsonb
language sql security definer stable set search_path = '' as $$
  select jsonb_build_object(
    'username', p.username,
    'banned', not coalesce(p.is_admin, false) and exists (
      select 1 from community.profiles b
      where b.banned and b.user_id in (select community.same_person(auth.uid()))),
    'admin', coalesce(p.is_admin, false),
    -- Admins have no daily limit, so their counter never goes down.
    'remaining', case when p.is_admin then 2 else greatest(0, 2 - (
      select count(*) from community.posts x
      where x.user_id in (select community.same_person(auth.uid()))
      and (x.created_at at time zone 'Asia/Baghdad')::date = (now() at time zone 'Asia/Baghdad')::date)) end)
  from (select 1) one left join community.profiles p on p.user_id = auth.uid()
$$;

create function public.community_set_username(p_username text) returns void
language plpgsql security definer set search_path = '' as $$
declare v text := regexp_replace(btrim(coalesce(p_username,'')), '\s+', ' ', 'g');
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  if v !~ '^[A-Za-z0-9_ء-ي ]{3,20}$' then raise exception 'username_invalid'; end if;
  if lower(v) ~ '(admin|cloud ?3|koda|moderator|مشرف|الاداره|الإدارة|المدير)' then
    raise exception 'username_invalid';
  end if;
  perform community.check_text(v);
  begin
    insert into community.profiles (user_id, username) values (auth.uid(), v)
    on conflict (user_id) do nothing;
  exception when unique_violation then raise exception 'username_taken';
  end;
end $$;

-- Called only by the Edge Function, which takes title and poster from TMDB itself.
create function public.community_create_post(
  p_user uuid, p_tmdb_id int, p_media_type text, p_title text,
  p_year text, p_poster_path text, p_note text) returns void
language plpgsql security definer set search_path = '' as $$
declare v_banned boolean; v_admin boolean; v_email text; v_note text := btrim(coalesce(p_note,''));
begin
  select email into v_email from auth.users where id = p_user and email_confirmed_at is not null;
  if not found then raise exception 'not_signed_in'; end if;
  -- Serializes one person's posts, so parallel requests cannot pass the limit.
  perform pg_advisory_xact_lock(hashtextextended(community.email_key(v_email), 0));
  select banned, is_admin into v_banned, v_admin from community.profiles where user_id = p_user for update;
  if not found then raise exception 'no_profile'; end if;
  if not v_admin then
    if v_banned or exists (select 1 from community.profiles b
        where b.banned and b.user_id in (select community.same_person(p_user))) then
      raise exception 'banned';
    end if;
    if (select count(*) from community.posts where user_id in (select community.same_person(p_user))
        and (created_at at time zone 'Asia/Baghdad')::date = (now() at time zone 'Asia/Baghdad')::date) >= 2 then
      raise exception 'daily_limit';
    end if;
  end if;
  if exists (select 1 from community.posts where user_id = p_user and tmdb_id = p_tmdb_id
             and media_type = p_media_type and deleted_at is null) then
    raise exception 'duplicate';
  end if;
  perform community.check_text(v_note);
  insert into community.posts (user_id, tmdb_id, media_type, title, year, poster_path, note)
  values (p_user, p_tmdb_id, p_media_type, left(p_title,200), p_year, p_poster_path, v_note);
end $$;

create function public.community_feed(p_before bigint default null) returns jsonb
language sql security definer stable set search_path = '' as $$
  select coalesce(jsonb_agg(to_jsonb(r) order by r.id desc), '[]'::jsonb) from (
    select x.id, x.title, x.year, x.media_type, x.poster_path, x.note, x.created_at,
           p.username, coalesce(x.user_id = auth.uid(), false) as mine
    from community.posts x join community.profiles p using (user_id)
    where x.deleted_at is null and not x.hidden and not p.banned
      and (p_before is null or x.id < p_before)
    order by x.id desc limit 20) r
$$;

-- Soft delete: a deleted post still counts toward that day's limit.
create function public.community_delete(p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  update community.posts set deleted_at = now()
  where id = p_id and deleted_at is null and (user_id = auth.uid()
    or exists (select 1 from community.profiles where user_id = auth.uid() and is_admin));
  if not found then raise exception 'not_allowed'; end if;
end $$;

create function public.community_report(p_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if not exists (select 1 from auth.users where id = auth.uid() and email_confirmed_at is not null) then
    raise exception 'not_signed_in';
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

create function public.community_ban(p_post_id bigint) returns void
language plpgsql security definer set search_path = '' as $$
declare v_target uuid;
begin
  if not exists (select 1 from community.profiles where user_id = auth.uid() and is_admin) then
    raise exception 'not_allowed';
  end if;
  select user_id into v_target from community.posts where id = p_post_id;
  update community.profiles set banned = true where user_id = v_target and not is_admin;
end $$;

create function public.community_tmdb_key() returns text
language sql security definer stable set search_path = '' as $$
  select value from community.config where key = 'tmdb_api_key'
$$;

revoke all on function
  public.community_me(), public.community_set_username(text),
  public.community_create_post(uuid,int,text,text,text,text,text),
  public.community_feed(bigint), public.community_delete(bigint),
  public.community_report(bigint), public.community_ban(bigint), public.community_tmdb_key()
from public, anon, authenticated;
grant execute on function public.community_feed(bigint) to anon, authenticated;
grant execute on function public.community_me(), public.community_set_username(text),
  public.community_delete(bigint), public.community_report(bigint), public.community_ban(bigint)
  to authenticated;
grant execute on function public.community_create_post(uuid,int,text,text,text,text,text),
  public.community_tmdb_key() to service_role;
