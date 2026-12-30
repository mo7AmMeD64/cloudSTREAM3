-- Weekly limits for changing the picture and the username. Run after
-- community_frames.sql, then deploy functions/community again.

create table community.change_log (
  id bigint generated always as identity primary key,
  person text not null,
  kind text not null check (kind in ('avatar','name')),
  created_at timestamptz not null default now()
);
create index change_log_person on community.change_log (person, kind, created_at);
alter table community.change_log enable row level security;

-- Changes still allowed in the last seven days; admins are never limited.
create function community.changes_left(p_user uuid, p_kind text) returns integer
language sql stable set search_path = '' as $$
  select case when exists (select 1 from community.profiles where user_id = p_user and is_admin) then 2
  else greatest(0, 2 - (select count(*)::integer from community.change_log
    where person = community.person(p_user) and kind = p_kind
      and created_at > now() - interval '7 days')) end
$$;

-- Pictures are written by the server function only, so the limit cannot be skipped.
drop policy avatars_select_own on storage.objects;
drop policy avatars_insert_own on storage.objects;
drop policy avatars_update_own on storage.objects;
drop policy avatars_delete_own on storage.objects;

create function public.community_claim_avatar(p_user uuid) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare v_banned boolean; v_person text; v_id bigint;
begin
  select banned and not is_admin into v_banned from community.profiles where user_id = p_user;
  if not found then return jsonb_build_object('status', 'no_profile'); end if;
  if v_banned then return jsonb_build_object('status', 'banned'); end if;
  v_person := community.person(p_user);
  perform pg_advisory_xact_lock(hashtextextended(v_person, 2));
  if community.changes_left(p_user, 'avatar') <= 0 then
    return jsonb_build_object('status', 'avatar_limit');
  end if;
  delete from community.change_log where created_at < now() - interval '8 days';
  insert into community.change_log (person, kind) values (v_person, 'avatar') returning id into v_id;
  return jsonb_build_object('status', 'ok', 'claim', v_id);
end $$;

-- After the upload: show the picture, or give the try back if it failed.
create function public.community_finish_avatar(p_user uuid, p_claim bigint, p_ok boolean) returns void
language plpgsql security definer set search_path = '' as $$
begin
  if p_ok then
    update community.profiles set avatar_at = now() where user_id = p_user;
  else
    delete from community.change_log where id = p_claim and person = community.person(p_user);
  end if;
end $$;

create function public.community_clear_avatar(p_user uuid) returns void
language sql security definer set search_path = '' as $$
  update community.profiles set avatar_at = null where user_id = p_user
$$;

revoke execute on function public.community_claim_avatar(uuid) from public, anon, authenticated;
revoke execute on function public.community_finish_avatar(uuid, bigint, boolean) from public, anon, authenticated;
revoke execute on function public.community_clear_avatar(uuid) from public, anon, authenticated;
grant execute on function public.community_claim_avatar(uuid) to service_role;
grant execute on function public.community_finish_avatar(uuid, bigint, boolean) to service_role;
grant execute on function public.community_clear_avatar(uuid) to service_role;

-- Kept so the previous app build can still remove a picture.
create or replace function public.community_set_avatar(p_has boolean) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  if p_has then return jsonb_build_object('status', 'update_app'); end if;
  update community.profiles set avatar_at = null where user_id = auth.uid();
  return jsonb_build_object('status', 'ok');
end $$;

-- A name can now be changed, within the same weekly limit.
create or replace function public.community_set_username(p_username text) returns void
language plpgsql security definer set search_path = '' as $$
declare
  v text := regexp_replace(btrim(coalesce(p_username,'')), '\s+', ' ', 'g');
  v_old text; v_admin boolean; v_banned boolean; v_person text;
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  v_person := community.person(auth.uid());
  perform pg_advisory_xact_lock(hashtextextended(v_person, 3));
  select username, is_admin, banned into v_old, v_admin, v_banned
    from community.profiles where user_id = auth.uid();
  if v_old = v then return; end if;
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
      if v_banned and not v_admin then raise exception 'banned'; end if;
      if community.changes_left(auth.uid(), 'name') <= 0 then raise exception 'name_limit'; end if;
      update community.profiles set username = v where user_id = auth.uid();
      insert into community.change_log (person, kind) values (v_person, 'name');
    end if;
  exception when unique_violation then raise exception 'username_taken';
  end;
end $$;

create or replace function public.community_look() returns jsonb
language sql security definer stable set search_path = '' as $$
  select jsonb_build_object(
    'username', p.username,
    'unlocked', exists (select 1 from community.unlocks u where u.user_id = p.user_id),
    'free', (select coalesce(jsonb_agg(f.id), '[]'::jsonb) from community.frames f where f.free),
    'frame', case when community.can_use(p.user_id, p.frame) then p.frame end,
    'avatar', case when p.avatar_at is not null
      then p.user_id::text || '.jpg?v=' || extract(epoch from p.avatar_at)::bigint end,
    'avatar_left', community.changes_left(auth.uid(), 'avatar'),
    'name_left', community.changes_left(auth.uid(), 'name'))
  from (select 1) one left join community.profiles p on p.user_id = auth.uid()
$$;
