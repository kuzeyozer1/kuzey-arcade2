-- Kuzey Arcade memberships (Free / Pro / Premium). Premium is the top tier.
-- The tier lives ONLY here, on the server. The browser can't change it: the profile a player uploads
-- (kuzey:profile) is ignored for tiers. Nothing is paywalled while KZLOOK.FREE_FOR_NOW is true in look.js.
--
-- Who can set a tier:
--   * the admin, from the stats page (for testing or gifts)        -> kz_admin_member_set
--   * later, the payment webhook (Edge Function, service role only) -> kz_member_grant(..., 'paid')
-- The first 100 PAID Premium members get a Founding Member number (admin/gift grants never use one up).

create table if not exists public.kz_memberships (
  username   text primary key references public.kz_accounts(username) on delete cascade,
  tier       text not null check (tier in ('pro', 'premium')),
  source     text not null default 'admin' check (source in ('admin', 'gift', 'paid')),
  since      timestamptz not null default now(),
  until      timestamptz,                -- null = no end date
  founder_no int unique,                 -- Founding Member number (1..100)
  updated_at timestamptz not null default now()
);
alter table public.kz_memberships enable row level security;   -- no policies: only the functions below touch it

-- the tier a player has right now ('free' if none or it ran out)
create or replace function public.kz_tier_of(u text) returns text
language sql stable security definer set search_path = public as $$
  select coalesce((select tier from kz_memberships where username = u and (until is null or until > now())), 'free')
$$;

-- give or change a membership. Internal: called by kz_admin_member_set and, later, by the payment webhook.
create or replace function public.kz_member_grant(p_user text, p_tier text, p_until timestamptz, p_source text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare was_active boolean; n int;
begin
  if p_tier not in ('pro', 'premium') then raise exception 'kz_bad_tier'; end if;
  if not exists (select 1 from kz_accounts where username = p_user) then raise exception 'kz_no_user'; end if;
  was_active := kz_tier_of(p_user) <> 'free';
  insert into kz_memberships (username, tier, source, until)
    values (p_user, p_tier, p_source, p_until)
    on conflict (username) do update set tier = excluded.tier, source = excluded.source, until = excluded.until,
      since = case when was_active then kz_memberships.since else now() end, updated_at = now();
  if p_source = 'paid' and p_tier = 'premium' then
    perform pg_advisory_xact_lock(hashtext('kz_founders'));
    if (select founder_no from kz_memberships where username = p_user) is null
       and (select count(*) from kz_memberships where founder_no is not null) < 100 then
      select coalesce(max(founder_no), 0) + 1 into n from kz_memberships;
      update kz_memberships set founder_no = n where username = p_user;
    end if;
  end if;
  return (select to_jsonb(m) from kz_memberships m where username = p_user);
end $$;

-- my own membership
create or replace function public.kz_member_get(p_token text) returns jsonb
language plpgsql volatile security definer set search_path = public as $$  -- volatile: kz_user_for updates the session time
declare u text := kz_user_for(p_token); m kz_memberships;
begin
  select * into m from kz_memberships where username = u;
  return jsonb_build_object('tier', kz_tier_of(u), 'since', m.since, 'until', m.until,
    'founder_no', m.founder_no, 'source', m.source, 'expired', m.username is not null and kz_tier_of(u) = 'free');
end $$;

-- admin: set a player's tier ('free' takes it away). p_days null = no end date.
create or replace function public.kz_admin_member_set(p_token text, p_user text, p_tier text, p_days int default null)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
  perform kz_admin(p_token);
  if p_tier = 'free' then
    -- keep paid records (and Founding numbers); just end them now
    delete from kz_memberships where username = p_user and source <> 'paid';
    update kz_memberships set until = now(), updated_at = now() where username = p_user;
  else
    perform kz_member_grant(p_user, p_tier, case when p_days is null then null else now() + make_interval(days => p_days) end, 'admin');
  end if;
  return kz_person(p_user);
end $$;

-- admin: everyone with a membership
create or replace function public.kz_admin_members(p_token text) returns json
language plpgsql volatile security definer set search_path = public as $$
begin
  perform kz_admin(p_token);
  return coalesce((select json_agg(json_build_object('who', kz_person(m.username), 'tier', m.tier, 'active', kz_tier_of(m.username) <> 'free',
      'source', m.source, 'since', m.since, 'until', m.until, 'founder_no', m.founder_no) order by m.updated_at desc)
    from kz_memberships m), '[]'::json);
end $$;

-- everywhere a player is shown (leaderboards, friends, chat cards...), include their tier and Founding number
create or replace function public.kz_person(u text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object('username', a.username, 'name', coalesce(a.profile->>'name', a.username),
     'avatar', coalesce(a.profile->>'avatar', '🦊'), 'color', coalesce(a.profile->>'color', '#3ef0ff'),
     'frame', coalesce(c.card->>'frame', ''), 'title', coalesce(c.card->>'title', ''),
     'look', c.card->'look', 'tier', kz_tier_of(a.username),
     'founder', (select founder_no from kz_memberships where username = a.username))
   from kz_accounts a left join kz_cards c on c.username = a.username where a.username = u
$$;

-- only the RPCs meant for the site are callable from the browser
revoke all on function public.kz_tier_of(text) from public, anon, authenticated;
revoke all on function public.kz_member_grant(text, text, timestamptz, text) from public, anon, authenticated;
grant execute on function public.kz_member_get(text) to anon, authenticated;
grant execute on function public.kz_admin_member_set(text, text, text, int) to anon, authenticated;
grant execute on function public.kz_admin_members(text) to anon, authenticated;
