-- Kuzey Arcade social: who's playing now, the weekly Community Boss, rewards, "beat my score" challenges,
-- shared levels, and score checks (anti-cheat).
-- Builds on supabase-setup.sql and supabase-systems.sql. Run it after them. Safe to run again.
-- Same safety pattern: tables have row level security with NO policies, so nobody can read them directly;
-- the website only calls these SECURITY DEFINER functions, which check the login token first.

-- ---------------------------------------------------------------- tables
create table if not exists public.kz_presence (
  username text primary key references public.kz_accounts(username) on delete cascade,
  game text not null default 'home', at timestamptz not null default now());

create table if not exists public.kz_bosses (
  week text primary key, name text not null, em text not null, color text not null,
  max_hp int not null, hp int not null, beaten_at timestamptz);

create table if not exists public.kz_boss_hits (
  week text not null references public.kz_bosses(week) on delete cascade,
  username text not null references public.kz_accounts(username) on delete cascade,
  dmg int not null default 0, day date not null default current_date, day_dmg int not null default 0,
  last_at timestamptz not null default now(), play_at timestamptz,
  primary key (week, username));
alter table public.kz_boss_hits add column if not exists play_at timestamptz;

create table if not exists public.kz_rewards (
  username text not null references public.kz_accounts(username) on delete cascade,
  id text not null, coins int not null default 0, em text not null default '🎁', name text not null,
  at timestamptz not null default now(),
  primary key (username, id));

create table if not exists public.kz_challenges (
  id uuid primary key default gen_random_uuid(),
  from_user text not null references public.kz_accounts(username) on delete cascade,
  to_user text not null references public.kz_accounts(username) on delete cascade,
  game text not null, score bigint not null, status text not null default 'open' check (status in ('open','won')),
  beaten bigint, at timestamptz not null default now(), done_at timestamptz);
create index if not exists kz_challenges_to on public.kz_challenges (to_user, game, status);
create index if not exists kz_challenges_from on public.kz_challenges (from_user, at desc);

create table if not exists public.kz_levels (
  id uuid primary key default gen_random_uuid(),
  username text not null references public.kz_accounts(username) on delete cascade,
  game text not null check (game in ('laser','pixelpeaks','minigolf')),
  title text not null, code text not null,
  plays int not null default 0, stars int not null default 0,
  public boolean not null default false,          -- friends see it at once; everyone else after the owner approves it
  created_at timestamptz not null default now());
create index if not exists kz_levels_game on public.kz_levels (game, created_at desc);

create table if not exists public.kz_level_stars (
  level uuid not null references public.kz_levels(id) on delete cascade,
  username text not null references public.kz_accounts(username) on delete cascade,
  primary key (level, username));

-- highest score the leaderboard accepts for a game (no row = the old limit of 100 million)
create table if not exists public.kz_game_caps (game text primary key, max_score bigint not null);

alter table public.kz_presence enable row level security;
alter table public.kz_bosses enable row level security;
alter table public.kz_boss_hits enable row level security;
alter table public.kz_rewards enable row level security;
alter table public.kz_challenges enable row level security;
alter table public.kz_levels enable row level security;
alter table public.kz_level_stars enable row level security;
alter table public.kz_game_caps enable row level security;

-- ---------------------------------------------------------------- friends can see your avatar look
create or replace function public.kz_person(u text) returns jsonb language sql stable security definer set search_path = public as
$$ select jsonb_build_object('username', a.username, 'name', coalesce(a.profile->>'name', a.username),
     'avatar', coalesce(a.profile->>'avatar', '🦊'), 'color', coalesce(a.profile->>'color', '#3ef0ff'),
     'frame', coalesce(c.card->>'frame', ''), 'title', coalesce(c.card->>'title', ''),
     'look', c.card->'look')
   from kz_accounts a left join kz_cards c on c.username = a.username where a.username = u $$;
revoke execute on function public.kz_person(text) from public, anon, authenticated;

-- ---------------------------------------------------------------- who's playing now
create or replace function public.kz_here(p_token text, p_game text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); g text := coalesce(p_game, 'home');
begin
  if g !~ '^[a-z0-9-]{2,30}$' then g := 'home'; end if;
  insert into kz_presence (username, game, at) values (me, g, now())
    on conflict (username) do update set game = excluded.game, at = now();
  return json_build_object('ok', true);
end $$;

create or replace function public.kz_friends_now(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  return coalesce((select json_agg(json_build_object('who', kz_person(p.username), 'game', p.game, 'at', p.at) order by p.at desc)
    from kz_presence p
   where p.at > now() - interval '3 minutes' and p.username <> me and kz_are_friends(me, p.username)), '[]'::json);
end $$;

-- ---------------------------------------------------------------- rewards (coins and badges the server gives)
create or replace function public.kz_rewards_get(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  return json_build_object(
    'coins', coalesce((select sum(coins) from kz_rewards where username = me), 0),
    'list', coalesce((select json_agg(json_build_object('id', id, 'coins', coins, 'em', em, 'name', name, 'at', at) order by at desc)
              from kz_rewards where username = me), '[]'::json));
end $$;

-- ---------------------------------------------------------------- the weekly Community Boss
-- One boss a week that everyone fights together. Playing any game hits it (1 per minute, checked against the clock),
-- and every new weekly best score hits it for 25. Each player can do at most 150 a day, so nobody can beat it alone.
create or replace function public.kz_boss_now()
returns public.kz_bosses language plpgsql security definer set search_path = public, extensions as $$
declare wk text := kz_week(); b kz_bosses; roster jsonb := '[
  {"name":"Glitch Kraken","em":"🐙","color":"#b14fff"},
  {"name":"Magma Titan","em":"🌋","color":"#ff6a2a"},
  {"name":"Frost Wyrm","em":"🐉","color":"#7ad8ff"},
  {"name":"Robo Rex","em":"🦖","color":"#5cf2b4"},
  {"name":"Void Eye","em":"👁️","color":"#ff3d9a"},
  {"name":"Storm Golem","em":"⛈️","color":"#ffd23f"},
  {"name":"Pixel Phantom","em":"👻","color":"#ecebff"},
  {"name":"Cactus King","em":"🌵","color":"#7ae05a"}]'::jsonb;
  n int; pick jsonb; hp int;
begin
  select * into b from kz_bosses where week = wk;
  if found then return b; end if;
  n := (abs(hashtext(wk)) % jsonb_array_length(roster));
  pick := roster -> n;
  -- tougher when more people play: about 2 hours of play per active player, at least 600
  select greatest(600, 120 * count(distinct username)) into hp from kz_sessions where used_at > now() - interval '14 days';
  insert into kz_bosses (week, name, em, color, max_hp, hp) values (wk, pick->>'name', pick->>'em', pick->>'color', hp, hp)
    on conflict (week) do nothing;
  select * into b from kz_bosses where week = wk;
  return b;
end $$;
revoke execute on function public.kz_boss_now() from public, anon, authenticated;

create or replace function public.kz_boss_damage(p_user text, p_dmg int)
returns int language plpgsql security definer set search_path = public, extensions as $$
declare b kz_bosses := kz_boss_now(); h kz_boss_hits; room int; d int; mvp text;
begin
  if p_dmg <= 0 or b.hp <= 0 then return 0; end if;
  insert into kz_boss_hits (week, username) values (b.week, p_user) on conflict do nothing;
  select * into h from kz_boss_hits where week = b.week and username = p_user for update;
  if h.day <> current_date then h.day_dmg := 0; end if;
  room := greatest(0, 150 - h.day_dmg);
  d := least(p_dmg, room);
  if d <= 0 then return 0; end if;
  update kz_bosses set hp = greatest(0, hp - d) where week = b.week returning * into b;
  update kz_boss_hits set dmg = dmg + d, day = current_date, day_dmg = (case when day = current_date then day_dmg else 0 end) + d, last_at = now()
   where week = b.week and username = p_user;
  if b.hp = 0 and b.beaten_at is null then
    update kz_bosses set beaten_at = now() where week = b.week;
    -- everyone who helped gets coins and a badge; the biggest hitter gets a bit more
    insert into kz_rewards (username, id, coins, em, name)
      select username, 'boss:' || b.week, 60, b.em, 'Beat ' || b.name from kz_boss_hits where week = b.week and dmg >= 5
      on conflict do nothing;
    select username into mvp from kz_boss_hits where week = b.week order by dmg desc, last_at limit 1;
    if mvp is not null then
      insert into kz_rewards (username, id, coins, em, name) values (mvp, 'boss-mvp:' || b.week, 40, '🥇', 'Top hitter vs ' || b.name)
        on conflict do nothing;
    end if;
    perform kz_note(username, 'boss', jsonb_build_object('name', b.name, 'em', b.em)) from kz_boss_hits where week = b.week and dmg >= 5;
  end if;
  return d;
end $$;
revoke execute on function public.kz_boss_damage(text, int) from public, anon, authenticated;

-- the page sends how many minutes you played since last time; the server never counts more minutes than really passed
create or replace function public.kz_boss_hit(p_token text, p_minutes int)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); b kz_bosses := kz_boss_now(); last timestamptz; real int; d int;
begin
  insert into kz_boss_hits (week, username) values (b.week, me) on conflict do nothing;
  select play_at into last from kz_boss_hits where week = b.week and username = me;
  real := case when last is null then 3 else floor(extract(epoch from now() - last) / 60)::int end;
  if real < 1 then return json_build_object('dmg', 0); end if;
  update kz_boss_hits set play_at = now() where week = b.week and username = me;
  d := kz_boss_damage(me, least(coalesce(p_minutes, 0), real, 10));
  return json_build_object('dmg', d);
end $$;

-- anyone can look at the boss (the home page shows it before you log in); with a token you also see your own hits
create or replace function public.kz_boss_get(p_token text default null)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare b kz_bosses := kz_boss_now(); me text; mine int;
begin
  if p_token is not null then
    begin me := kz_user_for(p_token); exception when others then me := null; end;
  end if;
  if me is not null then select dmg into mine from kz_boss_hits where week = b.week and username = me; end if;
  return json_build_object('week', b.week, 'name', b.name, 'em', b.em, 'color', b.color, 'max_hp', b.max_hp, 'hp', b.hp,
    'beaten', b.beaten_at is not null, 'helpers', (select count(*) from kz_boss_hits where week = b.week and dmg > 0),
    'top', coalesce((select json_agg(json_build_object('who', kz_person(h.username), 'dmg', h.dmg) order by h.dmg desc)
             from (select * from kz_boss_hits where week = b.week and dmg > 0 order by dmg desc limit 5) h), '[]'::json),
    'mine', coalesce(mine, 0),
    'ends', to_char(date_trunc('week', now() at time zone 'Europe/Istanbul') + interval '7 days', 'YYYY-MM-DD'));
end $$;

-- ---------------------------------------------------------------- score checks + boss hits + challenges
create or replace function public.kz_score_submit(p_token text, p_game text, p_score bigint)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); wk text := kz_week(); old bigint; oldat timestamptz; f record; theirs bigint; cap bigint; c record;
begin
  if p_game !~ '^[a-z0-9-]{2,30}$' then return json_build_object('error', 'kz_bad_game'); end if;
  select max_score into cap from kz_game_caps where game = p_game;
  if p_score is null or p_score < 0 or p_score > coalesce(cap, 100000000) then return json_build_object('error', 'kz_bad_score'); end if;
  select score, at into old, oldat from kz_scores where username = me and game = p_game and week = wk;
  if old is not null and old >= p_score then return json_build_object('best', old, 'improved', false); end if;
  if oldat is not null and oldat > now() - interval '5 seconds' then return json_build_object('error', 'kz_slow_down'); end if;
  insert into kz_scores (username, game, week, score) values (me, p_game, wk, p_score)
    on conflict (username, game, week) do update set score = excluded.score, at = now();
  -- tell friends you just passed
  for f in select case when k.a = me then k.b else k.a end as friend from kz_friends k where k.status = 'friends' and (k.a = me or k.b = me) loop
    select score into theirs from kz_scores where username = f.friend and game = p_game and week = wk;
    if theirs is not null and theirs < p_score and (old is null or old <= theirs) then
      perform kz_note(f.friend, 'beat', jsonb_build_object('by', kz_person(me), 'game', p_game, 'score', p_score, 'yours', theirs));
    end if;
  end loop;
  -- a new weekly best hits the Community Boss
  perform kz_boss_damage(me, 25);
  -- challenges you just won
  for c in select * from kz_challenges where to_user = me and game = p_game and status = 'open' and score < p_score loop
    update kz_challenges set status = 'won', beaten = p_score, done_at = now() where id = c.id;
    perform kz_note(c.from_user, 'chal_won', jsonb_build_object('by', kz_person(me), 'game', p_game, 'score', p_score, 'yours', c.score));
  end loop;
  return json_build_object('best', p_score, 'improved', true);
end $$;

-- "beat my score": sends your real best this week (from the server, not from the page) to a friend
create or replace function public.kz_challenge_send(p_token text, p_to text, p_game text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); u text := lower(trim(p_to)); s bigint;
begin
  if me = u or not kz_are_friends(me, u) then return json_build_object('error', 'kz_not_friends'); end if;
  select score into s from kz_scores where username = me and game = p_game and week = kz_week();
  if s is null then return json_build_object('error', 'kz_no_score'); end if;
  if (select count(*) from kz_challenges where from_user = me and at > now() - interval '1 day') >= 15 then return json_build_object('error', 'kz_slow_down'); end if;
  -- one open challenge per friend per game: a new one replaces the old
  delete from kz_challenges where from_user = me and to_user = u and game = p_game and status = 'open';
  insert into kz_challenges (from_user, to_user, game, score) values (me, u, p_game, s);
  perform kz_note(u, 'chal', jsonb_build_object('by', kz_person(me), 'game', p_game, 'score', s));
  return json_build_object('ok', true, 'score', s);
end $$;

create or replace function public.kz_challenges(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  return coalesce((select json_agg(json_build_object('id', c.id, 'game', c.game, 'score', c.score, 'status', c.status, 'beaten', c.beaten, 'at', c.at,
      'mine', c.from_user = me, 'who', kz_person(case when c.from_user = me then c.to_user else c.from_user end)) order by c.status, c.at desc)
    from kz_challenges c where (c.from_user = me or c.to_user = me) and c.at > now() - interval '14 days'), '[]'::json);
end $$;

-- ---------------------------------------------------------------- shared levels (Laser Labyrinth, Pixel Peaks, Mini Golf World)
create or replace function public.kz_level_share(p_token text, p_game text, p_title text, p_code text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); t text := left(regexp_replace(trim(coalesce(p_title, '')), '\s+', ' ', 'g'), 40); i uuid;
begin
  if p_game not in ('laser','pixelpeaks','minigolf') then return json_build_object('error', 'kz_bad_game'); end if;
  if length(coalesce(p_code, '')) < 8 or length(p_code) > 20000 then return json_build_object('error', 'kz_too_big'); end if;
  if t = '' then t := 'My level'; end if;
  if exists (select 1 from kz_levels where username = me and created_at > now() - interval '20 seconds') then return json_build_object('error', 'kz_slow_down'); end if;
  if (select count(*) from kz_levels where username = me) >= 30 then return json_build_object('error', 'kz_levels_full'); end if;
  select id into i from kz_levels where username = me and game = p_game and code = p_code;
  if i is not null then return json_build_object('ok', true, 'id', i, 'again', true); end if;
  insert into kz_levels (username, game, title, code) values (me, p_game, t, p_code) returning id into i;
  return json_build_object('ok', true, 'id', i);
end $$;

-- p_kind: 'friends' (yours and your friends'), 'all' (also everyone's approved levels), 'mine'
create or replace function public.kz_level_list(p_token text, p_game text, p_kind text default 'friends')
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  return coalesce((select json_agg(json_build_object('id', l.id, 'title', l.title, 'who', kz_person(l.username), 'plays', l.plays, 'stars', l.stars,
      'public', l.public, 'mine', l.username = me, 'starred', exists (select 1 from kz_level_stars s where s.level = l.id and s.username = me),
      'at', l.created_at) order by l.stars desc, l.created_at desc)
    from (select * from kz_levels l where l.game = p_game and (
        (p_kind = 'mine' and l.username = me) or
        (p_kind = 'friends' and kz_are_friends(me, l.username)) or
        (p_kind = 'all' and (l.public or kz_are_friends(me, l.username))))
      order by l.stars desc, l.created_at desc limit 60) l), '[]'::json);
end $$;

create or replace function public.kz_level_get(p_token text, p_id uuid)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); l kz_levels;
begin
  select * into l from kz_levels where id = p_id;
  if not found or not (l.public or kz_are_friends(me, l.username)) then return json_build_object('error', 'kz_not_found'); end if;
  if l.username <> me then update kz_levels set plays = plays + 1 where id = p_id; end if;
  return json_build_object('id', l.id, 'game', l.game, 'title', l.title, 'code', l.code, 'who', kz_person(l.username));
end $$;

create or replace function public.kz_level_star(p_token text, p_id uuid)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token); l kz_levels; n int;
begin
  select * into l from kz_levels where id = p_id;
  if not found or l.username = me or not (l.public or kz_are_friends(me, l.username)) then return json_build_object('error', 'kz_not_found'); end if;
  if exists (select 1 from kz_level_stars where level = p_id and username = me) then
    delete from kz_level_stars where level = p_id and username = me;
  else
    insert into kz_level_stars (level, username) values (p_id, me);
    perform kz_note(l.username, 'lvlstar', jsonb_build_object('by', kz_person(me), 'title', l.title, 'game', l.game));
  end if;
  select count(*) into n from kz_level_stars where level = p_id;
  update kz_levels set stars = n where id = p_id;
  return json_build_object('stars', n);
end $$;

create or replace function public.kz_level_delete(p_token text, p_id uuid)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_user_for(p_token);
begin
  delete from kz_levels where id = p_id and (username = me or exists (select 1 from kz_admins where username = me));
  return json_build_object('ok', true);
end $$;

-- ---------------------------------------------------------------- owner tools (stats page)
create or replace function public.kz_admin_levels(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_admin(p_token);
begin
  return coalesce((select json_agg(json_build_object('id', l.id, 'game', l.game, 'title', l.title, 'who', kz_person(l.username), 'public', l.public,
      'plays', l.plays, 'stars', l.stars, 'at', l.created_at) order by l.public, l.created_at desc)
    from (select * from kz_levels order by public, created_at desc limit 100) l), '[]'::json);
end $$;

create or replace function public.kz_admin_level_ok(p_token text, p_id uuid, p_ok boolean)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_admin(p_token);
begin
  if p_ok then update kz_levels set public = true where id = p_id; else update kz_levels set public = false where id = p_id; end if;
  return json_build_object('ok', true);
end $$;

create or replace function public.kz_admin_caps(p_token text)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_admin(p_token);
begin
  return coalesce((select json_agg(json_build_object('game', g.game, 'cap', c.max_score, 'top', g.top) order by g.game)
    from (select game, max(score) top from kz_scores group by game) g left join kz_game_caps c on c.game = g.game), '[]'::json);
end $$;

create or replace function public.kz_admin_cap_set(p_token text, p_game text, p_max bigint)
returns json language plpgsql security definer set search_path = public, extensions as $$
declare me text := kz_admin(p_token);
begin
  if p_max is null or p_max <= 0 then delete from kz_game_caps where game = p_game;
  else insert into kz_game_caps (game, max_score) values (p_game, p_max) on conflict (game) do update set max_score = excluded.max_score; end if;
  return json_build_object('ok', true);
end $$;
