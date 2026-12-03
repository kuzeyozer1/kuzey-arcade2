-- Kuzey Arcade systems: leaderboards, profile cards, safe preset chat, notifications, gallery, owner stats.
-- Builds on supabase-setup.sql (kz_accounts, kz_sessions, kz_friends, kz_user_for).
-- Same safety pattern: tables have row level security with NO policies, so nobody can read them directly;
-- the website only calls these SECURITY DEFINER functions, which check the login token first.

create table if not exists public.kz_scores (
  username text not null references public.kz_accounts(username) on delete cascade,
  game text not null, week text not null, score bigint not null, at timestamptz not null default now(),
  primary key (username, game, week));
create index if not exists kz_scores_board on public.kz_scores (game, week, score desc);

create table if not exists public.kz_cards (
  username text primary key references public.kz_accounts(username) on delete cascade,
  card jsonb not null default '{}'::jsonb, updated_at timestamptz not null default now());

create table if not exists public.kz_notes (
  id bigserial primary key,
  username text not null references public.kz_accounts(username) on delete cascade,
  kind text not null, data jsonb not null default '{}'::jsonb, read boolean not null default false,
  at timestamptz not null default now());
create index if not exists kz_notes_user on public.kz_notes (username, at desc);

create table if not exists public.kz_gallery (
  id uuid primary key default gen_random_uuid(),
  username text not null references public.kz_accounts(username) on delete cascade,
  kind text not null check (kind in ('page','universe')),
  title text not null, content text not null, stars int not null default 0,
  created_at timestamptz not null default now());
create index if not exists kz_gallery_user on public.kz_gallery (username, created_at desc);

create table if not exists public.kz_stars (
  item uuid not null references public.kz_gallery(id) on delete cascade,
  username text not null references public.kz_accounts(username) on delete cascade,
  primary key (item, username));

create table if not exists public.kz_admins (username text primary key references public.kz_accounts(username) on delete cascade);

alter table public.kz_scores enable row level security;
alter table public.kz_cards enable row level security;
alter table public.kz_notes enable row level security;
alter table public.kz_gallery enable row level security;
alter table public.kz_stars enable row level security;
alter table public.kz_admins enable row level security;

-- helpers --------------------------------------------------------------
create or replace function public.kz_week() returns text language sql stable set search_path = '' as
$$ select to_char(now() at time zone 'Europe/Istanbul', 'IYYY-"W"IW') $$;

create or replace function public.kz_are_friends(x text, y text) returns boolean language sql stable set search_path = public as
$$ select x = y or exists (select 1 from kz_friends f where f.status = 'friends' and ((f.a = x and f.b = y) or (f.a = y and f.b = x))) $$;
revoke execute on function public.kz_are_friends(text, text) from public, anon, authenticated;

create or replace function public.kz_note(p_user text, p_kind text, p_data jsonb) returns void language sql security definer set search_path = public as
$$ insert into kz_notes (username, kind, data) values (p_user, p_kind, p_data);
   delete from kz_notes where username = p_user and id not in (select id from kz_notes where username = p_user order by at desc limit 60); $$;
revoke execute on function public.kz_note(text, text, jsonb) from public, anon, authenticated;

create or replace function public.kz_person(u text) returns jsonb language sql stable security definer set search_path = public as
$$ select jsonb_build_object('username', a.username, 'name', coalesce(a.profile->>'name', a.username),
     'avatar', coalesce(a.profile->>'avatar', '🦊'), 'color', coalesce(a.profile->>'color', '#3ef0ff'),
     'frame', coalesce(c.card->>'frame', ''), 'title', coalesce(c.card->>'title', ''))
   from kz_accounts a left join kz_cards c on c.username = a.username where a.username = u $$;
revoke execute on function public.kz_person(text) from public, anon, authenticated;

-- leaderboards -----------------------------------------------------------
create or replace function public.kz_score_submit(p_token text, p_game text, p_score bigint)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); wk text := kz_week(); old bigint; f record; theirs bigint;
begin
  if p_game !~ '^[a-z0-9-]{2,30}$' then return json_build_object('error', 'kz_bad_game'); end if;
  if p_score is null or p_score < 0 or p_score > 100000000 then return json_build_object('error', 'kz_bad_score'); end if;
  select score into old from kz_scores where username = me and game = p_game and week = wk;
  if old is not null and old >= p_score then return json_build_object('best', old, 'improved', false); end if;
  insert into kz_scores (username, game, week, score) values (me, p_game, wk, p_score)
    on conflict (username, game, week) do update set score = excluded.score, at = now();
  -- tell friends you just passed
  for f in select case when k.a = me then k.b else k.a end as friend from kz_friends k where k.status = 'friends' and (k.a = me or k.b = me) loop
    select score into theirs from kz_scores where username = f.friend and game = p_game and week = wk;
    if theirs is not null and theirs < p_score and (old is null or old <= theirs) then
      perform kz_note(f.friend, 'beat', jsonb_build_object('by', kz_person(me), 'game', p_game, 'score', p_score, 'yours', theirs));
    end if;
  end loop;
  return json_build_object('best', p_score, 'improved', true);
end $$;

create or replace function public.kz_board(p_token text, p_game text, p_friends boolean default false)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); wk text := kz_week(); r json; mine json;
begin
  select coalesce(json_agg(x order by x.score desc, x.at), '[]'::json) into r from (
    select s.username, s.score, s.at, kz_person(s.username) as who from kz_scores s
     where s.game = p_game and s.week = wk and (not p_friends or kz_are_friends(me, s.username))
     order by s.score desc, s.at limit 10) x;
  select json_build_object('score', s.score, 'rank', 1 + (select count(*) from kz_scores o where o.game = p_game and o.week = wk
            and o.score > s.score and (not p_friends or kz_are_friends(me, o.username))))
    into mine from kz_scores s where s.username = me and s.game = p_game and s.week = wk;
  return json_build_object('week', wk, 'top', r, 'me', mine);
end $$;

create or replace function public.kz_board_games(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  return coalesce((select json_agg(json_build_object('game', game, 'players', n) order by n desc) from
    (select game, count(*) n from kz_scores where week = kz_week() group by game) g), '[]'::json);
end $$;

-- profile cards ----------------------------------------------------------
create or replace function public.kz_card_set(p_token text, p_card jsonb)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  if length(p_card::text) > 6000 then return json_build_object('error', 'kz_too_big'); end if;
  insert into kz_cards (username, card) values (me, p_card) on conflict (username) do update set card = excluded.card, updated_at = now();
  return json_build_object('ok', true);
end $$;

create or replace function public.kz_card_get(p_token text, p_user text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); u text := lower(trim(p_user));
begin
  if not kz_are_friends(me, u) then return json_build_object('error', 'kz_not_friends'); end if;
  return json_build_object('who', kz_person(u), 'card', coalesce((select card from kz_cards where username = u), '{}'::jsonb),
    'scores', coalesce((select json_agg(json_build_object('game', game, 'score', score) order by score desc) from kz_scores where username = u and week = kz_week()), '[]'::json));
end $$;

-- safe chat (preset messages only) and notifications ----------------------
create or replace function public.kz_msg_send(p_token text, p_to text, p_code int)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); u text := lower(trim(p_to));
begin
  if me = u or not kz_are_friends(me, u) then return json_build_object('error', 'kz_not_friends'); end if;
  if p_code is null or p_code < 0 or p_code > 40 then return json_build_object('error', 'kz_bad_msg'); end if;
  if exists (select 1 from kz_notes where username = u and kind = 'msg' and data->'by'->>'username' = me and at > now() - interval '4 seconds')
    then return json_build_object('error', 'kz_slow_down'); end if;
  perform kz_note(u, 'msg', jsonb_build_object('by', kz_person(me), 'code', p_code));
  return json_build_object('ok', true);
end $$;

create or replace function public.kz_notes_get(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  return json_build_object(
    'unread', (select count(*) from kz_notes where username = me and not read),
    'notes', coalesce((select json_agg(json_build_object('id', id, 'kind', kind, 'data', data, 'read', read, 'at', at) order by at desc)
               from (select * from kz_notes where username = me order by at desc limit 30) n), '[]'::json));
end $$;

create or replace function public.kz_notes_read(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin update kz_notes set read = true where username = me and not read; return json_build_object('ok', true); end $$;

-- gallery (only you and your friends can see your creations) --------------
create or replace function public.kz_gallery_share(p_token text, p_kind text, p_title text, p_content text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); new_id uuid;
begin
  if p_kind not in ('page','universe') then return json_build_object('error', 'kz_bad_kind'); end if;
  if length(coalesce(p_content,'')) < 2 or length(p_content) > 150000 then return json_build_object('error', 'kz_too_big'); end if;
  if (select count(*) from kz_gallery where username = me) >= 40 then return json_build_object('error', 'kz_gallery_full'); end if;
  insert into kz_gallery (username, kind, title, content)
    values (me, p_kind, left(coalesce(nullif(trim(p_title), ''), 'Untitled'), 40), p_content) returning id into new_id;
  return json_build_object('id', new_id);
end $$;

create or replace function public.kz_gallery_list(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  return coalesce((select json_agg(json_build_object('id', g.id, 'kind', g.kind, 'title', g.title, 'stars', g.stars, 'at', g.created_at,
      'who', kz_person(g.username), 'mine', g.username = me,
      'starred', exists (select 1 from kz_stars s where s.item = g.id and s.username = me)) order by g.created_at desc)
    from (select * from kz_gallery where kz_are_friends(me, username) order by created_at desc limit 120) g), '[]'::json);
end $$;

create or replace function public.kz_gallery_get(p_token text, p_id uuid)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); g kz_gallery;
begin
  select * into g from kz_gallery where id = p_id;
  if not found or not kz_are_friends(me, g.username) then return json_build_object('error', 'kz_not_found'); end if;
  return json_build_object('id', g.id, 'kind', g.kind, 'title', g.title, 'content', g.content, 'stars', g.stars, 'who', kz_person(g.username), 'mine', g.username = me);
end $$;

create or replace function public.kz_gallery_star(p_token text, p_id uuid)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); g kz_gallery; had boolean;
begin
  select * into g from kz_gallery where id = p_id;
  if not found or not kz_are_friends(me, g.username) or g.username = me then return json_build_object('error', 'kz_not_found'); end if;
  delete from kz_stars where item = p_id and username = me returning true into had;
  if had then update kz_gallery set stars = greatest(0, stars - 1) where id = p_id; return json_build_object('starred', false); end if;
  insert into kz_stars (item, username) values (p_id, me);
  update kz_gallery set stars = stars + 1 where id = p_id;
  perform kz_note(g.username, 'star', jsonb_build_object('by', kz_person(me), 'id', g.id, 'title', g.title));
  return json_build_object('starred', true);
end $$;

create or replace function public.kz_gallery_delete(p_token text, p_id uuid)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin delete from kz_gallery where id = p_id and username = me; return json_build_object('ok', true); end $$;

-- owner stats ------------------------------------------------------------
create or replace function public.kz_is_admin(p_token text)
returns boolean language sql security definer set search_path = public, extensions as
$$ select exists (select 1 from kz_admins where username = kz_user_for(p_token)) $$;

create or replace function public.kz_stats(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  if not exists (select 1 from kz_admins where username = me) then return json_build_object('error', 'kz_not_admin'); end if;
  return json_build_object(
    'accounts', (select count(*) from kz_accounts),
    'new_week', (select count(*) from kz_accounts where created_at > now() - interval '7 days'),
    'online', (select count(distinct username) from kz_sessions where used_at > now() - interval '3 minutes'),
    'active_today', (select count(distinct username) from kz_sessions where used_at > now() - interval '24 hours'),
    'active_week', (select count(distinct username) from kz_sessions where used_at > now() - interval '7 days'),
    'friendships', (select count(*) from kz_friends where status = 'friends'),
    'invites_week', (select count(*) from kz_invites where created_at > now() - interval '7 days'),
    'games', coalesce((select json_agg(json_build_object('game', game, 'players', n, 'top', top) order by n desc)
        from (select game, count(*) n, max(score) top from kz_scores where week = kz_week() group by game) g), '[]'::json),
    'gallery', (select count(*) from kz_gallery),
    'messages_week', (select count(*) from kz_notes where kind = 'msg' and at > now() - interval '7 days'),
    'book_clubs', (select count(*) from bc_clubs), 'book_club_members', (select count(*) from bc_members),
    'fll_groups', (select count(*) from groups),
    'newest', coalesce((select json_agg(json_build_object('username', username, 'at', created_at) order by created_at desc)
        from (select username, created_at from kz_accounts order by created_at desc limit 5) n), '[]'::json));
end $$;

insert into public.kz_admins (username) values ('kuzey') on conflict do nothing;

-- Update (stats page shows WHO): kz_stats also returns 'people' (seen in the last 7 days with last device and friend count),
-- 'all_accounts' (joined + last seen) and 'invites' (last 20 game invites). Applied as migration kz_stats_show_who.

-- Added later (Forgot password): kz_resets table + kz_reset_request (kid asks), kz_reset_make (owner approves, returns a
-- one-time code), kz_reset_pending (owner's list) and kz_reset_apply (kid sets a new password with the code). Applied as
-- migration kz_password_reset_flow. No password is ever shown; new ones are bcrypt-hashed and all sessions are logged out.

-- Admin tools (migration kz_admin_tools): kz_accounts gains banned + bonus columns; kz_login blocks banned accounts.
-- Owner-only functions: kz_announce_set/get (home-page banner), kz_admin_account, kz_admin_set (rename/ban/unban/make or
-- remove owner/bonus/delete), kz_my_extra (player reads bonus coins), kz_admin_gallery(+_del), kz_admin_messages,
-- kz_admin_scores(+_del for removing a cheat score). kz_admin(token) raises unless the caller is in kz_admins.

-- Admin edit progress (migration kz_admin_edit_progress): kz_admin_data_get / kz_admin_data_set let the owner read and
-- overwrite any player's whole save (all games' scores, trophies, progress). Setting it bumps updated_at so the player's
-- device pulls the change on its next sync. Owner-only; validates the save is a JSON object under 8 MB.
