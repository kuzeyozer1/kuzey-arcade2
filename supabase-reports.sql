-- Kuzey Arcade bug reports and ideas: players write a message, it lands in the 'kuzey' account's inbox
-- (🔔 bell on the home page), and Kuzey can mark it done and send a ready-made reply.
-- Builds on supabase-setup.sql (kz_user_for, kz_sessions) and supabase-systems.sql (kz_note, kz_person).
-- Safe to run again. The table has row level security with NO policies: only these functions can touch it.
create table if not exists public.kz_reports (
  id bigserial primary key,
  at timestamptz not null default now(),
  username text,                       -- null when the player is not logged in
  kind text not null check (kind in ('bug','idea')),
  page text not null default '',
  msg text not null,
  device text not null default '',
  status text not null default 'new' check (status in ('new','done')),
  reply int
);
create index if not exists kz_reports_at on public.kz_reports (at desc);
alter table public.kz_reports enable row level security;
revoke all on public.kz_reports from anon, authenticated;

-- anyone can send (logged in or a guest). Limits: 5-600 letters; logged in = 1 per 20 s and 6 an hour;
-- guests share 30 an hour in total.
create or replace function public.kz_report_send(p_token text, p_kind text, p_msg text, p_page text default '', p_device text default '')
returns json language plpgsql security definer set search_path to 'public', 'extensions' as $$
declare me text := null; m text := left(btrim(coalesce(p_msg, '')), 600); k text := lower(coalesce(p_kind, '')); rid bigint;
begin
  if coalesce(p_token, '') <> '' then
    begin me := kz_user_for(p_token); exception when others then me := null; end;
  end if;
  if k not in ('bug', 'idea') then return json_build_object('error', 'kz_bad_report'); end if;
  if length(m) < 5 then return json_build_object('error', 'kz_report_short'); end if;
  if me is not null then
    if exists (select 1 from kz_reports where username = me and at > now() - interval '20 seconds')
       or (select count(*) from kz_reports where username = me and at > now() - interval '1 hour') >= 6
      then return json_build_object('error', 'kz_slow_down'); end if;
  else
    if (select count(*) from kz_reports where username is null and at > now() - interval '1 hour') >= 30
      then return json_build_object('error', 'kz_reports_busy'); end if;
  end if;
  insert into kz_reports (username, kind, page, msg, device)
    values (me, k, left(coalesce(p_page, ''), 120), m, left(coalesce(p_device, ''), 160)) returning id into rid;
  perform kz_note('kuzey', 'report', jsonb_build_object('id', rid, 'kind', k, 'page', left(coalesce(p_page, ''), 120),
    'msg', left(m, 160), 'by', case when me is null then null else kz_person(me) end));
  return json_build_object('ok', true, 'id', rid);
end $$;

-- Kuzey's list of reports (newest first, open ones unless p_all)
create or replace function public.kz_reports_get(p_token text, p_all boolean default false)
returns json language plpgsql security definer set search_path to 'public', 'extensions' as $$
declare me text := kz_user_for(p_token);
begin
  if me <> 'kuzey' then return json_build_object('error', 'kz_not_admin'); end if;
  return json_build_object(
    'open', (select count(*) from kz_reports where status = 'new'),
    'reports', coalesce((select json_agg(json_build_object('id', r.id, 'at', r.at, 'kind', r.kind, 'page', r.page, 'msg', r.msg,
        'device', r.device, 'status', r.status, 'reply', r.reply,
        'by', case when r.username is null then null else kz_person(r.username) end) order by r.at desc)
      from (select * from kz_reports where p_all or status = 'new' order by at desc limit 100) r), '[]'::json));
end $$;

-- Kuzey marks a report done, optionally sending the player a ready-made reply (codes 0-3, see REPLIES in hub.js)
create or replace function public.kz_report_mark(p_token text, p_id bigint, p_reply int default null)
returns json language plpgsql security definer set search_path to 'public', 'extensions' as $$
declare me text := kz_user_for(p_token); r kz_reports;
begin
  if me <> 'kuzey' then return json_build_object('error', 'kz_not_admin'); end if;
  if p_reply is not null and (p_reply < 0 or p_reply > 3) then return json_build_object('error', 'kz_bad_msg'); end if;
  update kz_reports set status = 'done', reply = coalesce(p_reply, reply) where id = p_id returning * into r;
  if r.id is null then return json_build_object('error', 'kz_not_found'); end if;
  if p_reply is not null and r.username is not null then
    perform kz_note(r.username, 'report_reply', jsonb_build_object('kind', r.kind, 'code', p_reply, 'msg', left(r.msg, 60), 'by', kz_person('kuzey')));
  end if;
  return json_build_object('ok', true);
end $$;

grant execute on function public.kz_report_send(text, text, text, text, text) to anon, authenticated;
grant execute on function public.kz_reports_get(text, boolean) to anon, authenticated;
grant execute on function public.kz_report_mark(text, bigint, int) to anon, authenticated;
