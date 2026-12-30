-- Avatar frames and profile pictures for the community. Run after community.sql.
--
-- The server alone decides who may use a locked frame: a modified app can only
-- change what its own screen shows, never what other people see.
--
-- No unlock code is written here, because this repository is public. Add one in
-- the SQL editor, replacing YOUR_CODE:
--
--   insert into community.coupons (code_hash)
--   values (encode(sha256(convert_to(lower('YOUR_CODE'), 'UTF8')), 'hex'));

create table community.frames (
  id text primary key,
  free boolean not null default false
);
insert into community.frames (id, free) values
  ('ink', true), ('lilies', false), ('thorns', false),
  ('sakura', false), ('redcat', false), ('wolf', false);

-- max_uses null means any number of accounts.
create table community.coupons (
  code_hash text primary key,
  active boolean not null default true,
  max_uses integer,
  created_at timestamptz not null default now()
);

-- Deleting a coupon also takes back what it unlocked.
create table community.unlocks (
  user_id uuid primary key references community.profiles (user_id) on delete cascade,
  code_hash text not null references community.coupons (code_hash) on delete cascade,
  created_at timestamptz not null default now()
);

create table community.code_attempts (
  person text not null,
  created_at timestamptz not null default now()
);
create index code_attempts_person on community.code_attempts (person, created_at);

alter table community.frames enable row level security;
alter table community.coupons enable row level security;
alter table community.unlocks enable row level security;
alter table community.code_attempts enable row level security;

alter table community.profiles
  add column frame text references community.frames (id) on delete set null,
  add column avatar_at timestamptz;

create function community.can_use(p_user uuid, p_frame text) returns boolean
language sql stable set search_path = '' as $$
  select exists (
    select 1 from community.frames f
    where f.id = p_frame
      and (f.free or exists (select 1 from community.unlocks u where u.user_id = p_user)))
$$;

-- One picture per account, named after it, small and JPEG only.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatars', 'avatars', true, 204800, array['image/jpeg']);

create policy avatars_select_own on storage.objects for select to authenticated
  using (bucket_id = 'avatars' and name = (select auth.uid())::text || '.jpg');
create policy avatars_insert_own on storage.objects for insert to authenticated
  with check (bucket_id = 'avatars' and name = (select auth.uid())::text || '.jpg');
create policy avatars_update_own on storage.objects for update to authenticated
  using (bucket_id = 'avatars' and name = (select auth.uid())::text || '.jpg')
  with check (bucket_id = 'avatars' and name = (select auth.uid())::text || '.jpg');
create policy avatars_delete_own on storage.objects for delete to authenticated
  using (bucket_id = 'avatars' and name = (select auth.uid())::text || '.jpg');

-- What the signed-in user's profile looks like and what they may use.
create function public.community_look() returns jsonb
language sql security definer stable set search_path = '' as $$
  select jsonb_build_object(
    'username', p.username,
    'unlocked', exists (select 1 from community.unlocks u where u.user_id = p.user_id),
    'free', (select coalesce(jsonb_agg(f.id), '[]'::jsonb) from community.frames f where f.free),
    'frame', case when community.can_use(p.user_id, p.frame) then p.frame end,
    'avatar', case when p.avatar_at is not null
      then p.user_id::text || '.jpg?v=' || extract(epoch from p.avatar_at)::bigint end)
  from (select 1) one left join community.profiles p on p.user_id = auth.uid()
$$;

-- Answers with a status instead of raising, so a wrong try stays counted.
create function public.community_redeem(p_code text) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
  v_user uuid := auth.uid();
  v_person text;
  v_hash text;
  v_max integer;
begin
  if v_user is null then raise exception 'not_signed_in'; end if;
  if not exists (select 1 from community.profiles where user_id = v_user) then
    return jsonb_build_object('status', 'no_profile');
  end if;
  if exists (select 1 from community.unlocks where user_id = v_user) then
    return jsonb_build_object('status', 'ok');
  end if;
  v_person := community.person(v_user);
  -- Parallel requests of one person wait for each other.
  perform pg_advisory_xact_lock(hashtextextended(v_person, 1));
  delete from community.code_attempts where created_at < now() - interval '1 day';
  if (select count(*) from community.code_attempts
        where person = v_person and created_at > now() - interval '1 hour') >= 5
     or (select count(*) from community.code_attempts where person = v_person) >= 15 then
    return jsonb_build_object('status', 'too_many');
  end if;
  v_hash := encode(sha256(convert_to(lower(btrim(coalesce(p_code, ''))), 'UTF8')), 'hex');
  select max_uses into v_max from community.coupons where code_hash = v_hash and active for update;
  if not found then
    insert into community.code_attempts (person) values (v_person);
    return jsonb_build_object('status', 'wrong_code');
  end if;
  if v_max is not null
     and (select count(*) from community.unlocks where code_hash = v_hash) >= v_max then
    return jsonb_build_object('status', 'used_up');
  end if;
  insert into community.unlocks (user_id, code_hash) values (v_user, v_hash)
  on conflict (user_id) do nothing;
  return jsonb_build_object('status', 'ok');
end $$;

-- A null frame takes the frame off.
create function public.community_set_frame(p_frame text) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  if p_frame is not null and not community.can_use(auth.uid(), p_frame) then
    return jsonb_build_object('status', 'locked');
  end if;
  update community.profiles set frame = p_frame where user_id = auth.uid();
  if not found then return jsonb_build_object('status', 'no_profile'); end if;
  return jsonb_build_object('status', 'ok');
end $$;

-- Called after the picture was uploaded, or with false to stop showing it.
create function public.community_set_avatar(p_has boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  if p_has and not exists (select 1 from storage.objects
        where bucket_id = 'avatars' and name = auth.uid()::text || '.jpg') then
    return jsonb_build_object('status', 'no_file');
  end if;
  update community.profiles set avatar_at = case when p_has then now() end
  where user_id = auth.uid();
  if not found then return jsonb_build_object('status', 'no_profile'); end if;
  return jsonb_build_object('status', 'ok');
end $$;

revoke execute on function public.community_look() from public, anon;
revoke execute on function public.community_redeem(text) from public, anon;
revoke execute on function public.community_set_frame(text) from public, anon;
revoke execute on function public.community_set_avatar(boolean) from public, anon;
grant execute on function public.community_look() to authenticated;
grant execute on function public.community_redeem(text) to authenticated;
grant execute on function public.community_set_frame(text) to authenticated;
grant execute on function public.community_set_avatar(boolean) to authenticated;

-- The feed now carries each author's picture and frame; older apps ignore both.
create or replace function public.community_feed(
  p_before bigint default null, p_sort text default 'new', p_before_likes integer default null
) returns jsonb
language sql security definer stable set search_path = '' as $$
  with viewer as (select community.person(auth.uid()) as person)
  select coalesce(jsonb_agg(to_jsonb(r) - 'rank' order by r.rank desc, r.id desc), '[]'::jsonb) from (
    select x.id, x.title, x.year, x.media_type, x.poster_path, x.note, x.created_at,
           p.username, coalesce(x.user_id = auth.uid(), false) as mine,
           x.like_count as likes,
           exists (select 1 from community.likes l, viewer v
                   where l.post_id = x.id and l.person = v.person) as liked,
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
