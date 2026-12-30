/* Kuzey Arcade hub: coins + shop, daily challenge + streak, badges, weekly leaderboards, notifications + safe chat,
   gallery sharing, parent time limits and seasonal events. Loaded by account.js on every page.
   Everything you earn is worked out from what is saved on the device (trophies, lessons, books...), so it can never be
   counted twice, and it travels with your Kuzey Arcade account because it lives in normal localStorage keys. */
(function(){
'use strict';
if (window.KZ) return;
const BASE = (document.currentScript && document.currentScript.src || '').replace(/hub\.js(\?.*)?$/, '');
const URLS = { url:'https://ahdidgzraaisooduipkt.supabase.co', key:'sb_publishable_PMvvVoPQYgi9Awd4kmtz-Q_is5vBUfn' };
const H = 'kz:hub:';
const get = (k, d) => { try { const v = localStorage.getItem(k); return v == null ? d : JSON.parse(v); } catch(e){ return d; } };
const set = (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch(e){} };
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const today = (d = new Date()) => d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0') + '-' + String(d.getDate()).padStart(2,'0');
const dayDiff = (a, b) => Math.round((new Date(b + 'T12:00') - new Date(a + 'T12:00')) / 864e5);
const PATH = location.pathname.replace(/\/index\.html$/, '/');
const IS_HOME = !!document.getElementById('acct');

/* ---------------- games ---------------- */
const GAMES = {bandit:'Pine Lake Bandit',bastion:'Ironhold',beatblaster:'Beat Blaster',bonjourparis:'Bonjour Paris',cardquest:'Card Quest',
  castlesiege:'Castle Siege',crypt:'Crypt Crawler',dodger:'Space Dodger',farm:'Little Farmstead',galaxyguardian:'Galaxy Guardian',gearworks:'Gear Works',
  gemcascade:'Gem Cascade',goalrush:'Goal Rush',kuzeytown:'Kuzey World',laser:'Laser Labyrinth',minigolf:'Mini Golf World',monstersurvivors:'Horde Night',
  neonswarm:'Neon Swarm',ninjarun:'Ninja Run',pinballplanet:'Pinball Planet',pixelpeaks:'Pixel Peaks',roborampart:'Mech Maze',skyraiders:'Sky Raiders',
  'snake-arena':'Snake Arena Live',snake:'Neon Snake Rush',stack:'Tower Stack',starsiege:'Orbital Siege',tankcommander:'Tank Commander',temples:'Five Temples',
  turbotrails:'Turbo Trails',words:'Word Detective',craft:'Kuzey Cubes',voidbridge:'Void Bridge',blockbreakout:'Block Breakout',giftrush:'Gift Rush'};
const gameOfPath = p => { const m = p.match(/\/([a-z0-9-]+)\.html$/); return m && GAMES[m[1]] ? m[1] : null; };
const GAME_HERE = gameOfPath(PATH);
const areaOf = p => /\/reader\//.test(p) ? 'reader' : /\/learn\//.test(p) ? 'learn' : /\/fun\//.test(p) ? 'fun' : gameOfPath(p) ? 'game' : 'other';

/* ---------------- talking to Supabase (same login as the account) ---------------- */
function acct(){ const A = get('kuzeyacct:list', null); if (!A) return null; return (A.accounts || []).find(a => a.id === A.current) || null; }
function online(){ const a = acct(); return a && a.cloud && a.cloud.token ? a.cloud : null; }
async function rpc(fn, args = {}){
  const c = online(); if (!c) { const e = new Error('Log in to your online account first (☁️ on the home page).'); e.code = 'login'; throw e; }
  let r; try { r = await fetch(URLS.url + '/rest/v1/rpc/' + fn, { method:'POST', headers:{ 'Content-Type':'application/json', apikey:URLS.key }, body:JSON.stringify(Object.assign({ p_token:c.token }, args)) }); }
  catch(e){ const x = new Error('No internet right now.'); x.offline = true; throw x; }
  const j = await r.json().catch(() => null);
  if (!r.ok) { const x = new Error((j && j.message) || ('Server error ' + r.status)); x.code = j && j.message; throw x; }
  if (j && j.error) { const x = new Error(ERRS[j.error] || j.error); x.code = j.error; throw x; }
  return j;
}
const ERRS = { kz_not_friends:'You can only do that with friends.', kz_slow_down:'Slow down a little!', kz_too_big:'That is too big to share.',
  kz_gallery_full:'Your gallery is full (40). Delete an old one first.', kz_not_found:'Not found, or it is not shared with you.', kz_not_admin:'This page is only for the arcade owner.',
  kz_no_score:'Play that game this week first, so you have a score to send.', kz_levels_full:'You have shared 30 levels. Delete an old one first.', kz_bad_score:'That score is too high to be real.',
  kz_report_short:'Please write a little more (at least 5 letters).', kz_bad_report:'Pick bug or idea.', kz_reports_busy:'Lots of reports right now. Try again in a while, or log in first.' };

/* ---------------- activity: which pages, how long (for challenges and the parent page) ---------------- */
function days(){ return get(H+'days', {}); }
// bank = things that only change once a day (travels with the account). time = seconds played (stays on this device:
// it changes every 15 seconds, and the account would otherwise upload your whole save every minute).
function bank(){ return get(H+'bank', { playDays:0, lastPlayDay:'' }); }
function time(){ return get(H+'time', { readSec:0, gameSec:0, learnSec:0 }); }
function touch(sec){
  const D = days(), t = today(), d = D[t] || (D[t] = { pages:{}, sec:{} });
  d.pages[PATH] = (d.pages[PATH] || 0) + sec;
  const area = areaOf(PATH); d.sec[area] = (d.sec[area] || 0) + sec;
  if (location.search.includes('mp=')) d.mp = 1;
  // keep two weeks of detail
  const keys = Object.keys(D).sort(); while (keys.length > 15) delete D[keys.shift()];
  set(H+'days', D);
  const B = bank();
  if (area === 'game' && B.lastPlayDay !== t) { B.playDays++; B.lastPlayDay = t; set(H+'bank', B); }
  const T = time();
  if (area === 'reader') T.readSec += sec; if (area === 'game') T.gameSec += sec; if (area === 'learn') T.learnSec += sec;
  set(H+'time', T);
  if (area === 'game') set(H+'bossSec', Math.min(1800, get(H+'bossSec', 0) + sec));
}

/* ---------------- what you have achieved (read from the saves) ---------------- */
function counts(){
  let trophies = 0; const bests = {};
  for (let i = 0; i < localStorage.length; i++){
    const k = localStorage.key(i);
    if (k.startsWith('kuzey:ach:')) { try { trophies += Object.keys(JSON.parse(localStorage.getItem(k)) || {}).length; } catch(e){} }
    else if (k.startsWith('kuzey:score:')) {
      const g = k.slice(12).split(':')[0]; if (!GAMES[g]) continue;
      try { const o = JSON.parse(localStorage.getItem(k)) || {}; for (const v of Object.values(o)) if (typeof v === 'number' && isFinite(v) && v > (bests[g] || 0)) bests[g] = Math.floor(v); } catch(e){}
    }
  }
  let chapters = 0, books = 0;
  for (let i = 0; i < localStorage.length; i++){
    const k = localStorage.key(i); if (!k.startsWith('kr.p.')) continue;
    try { const p = JSON.parse(localStorage.getItem(k)); chapters += (p.ch || 0); if (p.pct >= 0.98) books++; } catch(e){}
  }
  const lessons = (get('learn:done', []) || []).filter(n => n < 19).length;
  const disc = (get('pu:found', []) || []).length;
  return { trophies, bests, chapters, books, lessons, disc };
}

/* ---------------- daily challenge ---------------- */
const SEEDGAMES = ['snake','stack','dodger','temples','pinballplanet','minigolf','turbotrails','words','skyraiders','neonswarm','ninjarun','gemcascade','giftrush'];
function hash(s){ let h = 2166136261; for (const ch of s) { h ^= ch.charCodeAt(0); h = Math.imul(h, 16777619); } return h >>> 0; }
function baseline(){
  let B = get(H+'base', null);
  if (!B || B.day !== today()) { const c = counts(); B = { day:today(), trophies:c.trophies, lessons:c.lessons, disc:c.disc, chapters:c.chapters, bests:c.bests, msg:0 }; set(H+'base', B); }
  return B;
}
function challenge(day = today()){
  const c = counts(), h = hash('kz' + day), g = SEEDGAMES[h % SEEDGAMES.length];
  const pool = [
    { id:'trophy', text:'Earn a new 🏆 trophy in any game', test:(c,B,d)=>c.trophies>B.trophies },
    { id:'three', text:'Play 3 different games today', test:(c,B,d)=>Object.keys(d.pages||{}).filter(p=>gameOfPath(p)).length>=3, prog:(c,B,d)=>Math.min(3,Object.keys(d.pages||{}).filter(p=>gameOfPath(p)).length)+'/3' },
    { id:'best', text:'Beat your best score in any game', test:(c,B,d)=>Object.keys(c.bests).some(k=>c.bests[k]>(B.bests[k]||0)) },
    { id:'read', text:'Read in the 📚 Kuzey Reader for 5 minutes', test:(c,B,d)=>(d.sec&&d.sec.reader||0)>=300, prog:(c,B,d)=>Math.min(5,Math.floor((d.sec&&d.sec.reader||0)/60))+'/5 min' },
    { id:'chapter', text:'Reach a new chapter in any book', test:(c,B,d)=>c.chapters>B.chapters },
    { id:'lesson', text:'Finish a 💻 Learn to Code lesson', test:(c,B,d)=>c.lessons>B.lessons, ok:c.lessons<18 },
    { id:'disc', text:'Find a new 🌌 Pocket Universe discovery', test:(c,B,d)=>c.disc>B.disc, ok:c.disc<9 },
    { id:'ten', text:'Play games for 10 minutes', test:(c,B,d)=>(d.sec&&d.sec.game||0)>=600, prog:(c,B,d)=>Math.min(10,Math.floor((d.sec&&d.sec.game||0)/60))+'/10 min' },
    { id:'game', text:`Play ${GAMES[g]} today`, test:(c,B,d)=>Object.keys(d.pages||{}).some(p=>p.endsWith('/'+g+'.html')), href:g+'.html' },
    { id:'msg', text:'Send a friend a message 💬', test:(c,B,d)=>!!d.msg, ok:!!online() },
    { id:'mp', text:'Play a multiplayer game with a friend', test:(c,B,d)=>!!d.mp, ok:!!online() },
  ];
  // pick once per day and keep it, so the challenge never changes halfway through the day
  const B = get(H+'base', null), keep = B && B.day === day && B.ch && pool.find(x => x.id === B.ch);
  if (keep) return keep;
  const ok = pool.filter(x => x.ok !== false), pick = ok[(h >>> 4) % ok.length];
  if (B && B.day === day) { B.ch = pick.id; set(H+'base', B); }
  return pick;
}
function dailyLog(){ return get(H+'daily', {}); }
function streak(){
  const L = dailyLog(), t = today(); let s = 0, d = new Date();
  if (!L[t]) d.setDate(d.getDate() - 1);           // today not done yet: count up to yesterday
  for (;;) { const k = today(d); if (!L[k]) break; s++; d.setDate(d.getDate() - 1); }
  return s;
}
function checkDaily(){
  const t = today(), L = dailyLog(); if (L[t]) return;
  const B = baseline(), ch = challenge(t), d = days()[t] || {};
  if (ch.test(counts(), B, d)) {
    const s = streak() + 1, reward = 30 + (s >= 7 ? 20 : s >= 3 ? 10 : 0);
    L[t] = { id:ch.id, reward }; set(H+'daily', L);
    toast(`✅ Daily challenge done! +${reward} 🪙`, `🔥 ${s} day streak`); confetti();
    refresh();
  }
}

/* ---------------- seasonal events ---------------- */
const RAMADAN = { 2026:['02-18','03-19'], 2027:['02-08','03-09'], 2028:['01-28','02-26'], 2029:['01-16','02-14'], 2030:['01-06','02-04'] };
function season(d = new Date()){
  const y = d.getFullYear(), md = String(d.getMonth()+1).padStart(2,'0') + '-' + String(d.getDate()).padStart(2,'0');
  const r = RAMADAN[y]; if (r && md >= r[0] && md <= r[1]) return { id:'ramadan'+y, kind:'ramadan', name:'Ramadan Nights', em:'🌙', decor:'stars', item:'frame:moon' };
  if (md >= '04-18' && md <= '04-25') return { id:'april'+y, kind:'april', name:'23 April Festival', em:'🎈', decor:'balloons', item:'frame:festival' };
  if (md >= '06-21' && md <= '08-31') return { id:'summer'+y, kind:'summer', name:'Summer Splash', em:'🌞', decor:'sun', item:'title:Summer Champ' };
  if (md >= '10-24' && md <= '11-01') return { id:'halloween'+y, kind:'halloween', name:'Spooky Week', em:'🎃', decor:'bats', item:'avatar:🎃' };
  if (md >= '12-01' || md <= '01-06') { const yy = md >= '12-01' ? y : y-1; return { id:'winter'+yy, kind:'winter', name:'Winter Wonderland', em:'❄️', decor:'snow', item:'frame:frost' }; }
  return null;
}
function badgesEvents(){ return get(H+'events', {}); }
function markEvent(){ const s = season(); if (!s) return; const E = badgesEvents(); if (!E[s.id]) { E[s.id] = { name:s.name, em:s.em, at:today() }; set(H+'events', E); toast(`${s.em} ${s.name} has started!`, 'You got an event badge +25 🪙'); } }

/* ---------------- season pass: a new season every month ----------------
   Season XP = coins you earn during the month (season rewards themselves don't count). Every 80 XP is a tier.
   Tier rewards are coins, a title at tier 5 and a frame you can only get this season at tier 10. */
const SEASONS = [
  // January … December
  ['New Year Neon','🎆','#ff3d9a'],['Heart Hack','💘','#ff5d8a'],['Spring Circuit','🌱','#7ae05a'],['Kite Quest','🪁','#ffd23f'],
  ['Ocean Run','🌊','#3ef0ff'],['Sun Blaster','☀️','#ffb02e'],['Dino Days','🦕','#5cf2b4'],['Star Forge','⭐','#ffd23f'],
  ['Back to Code','💻','#4f8bff'],['Ghost Signal','👻','#b98bff'],['Leaf Storm','🍂','#ff8a3d'],['Frost Byte','🧊','#7ad8ff']];
const TIER_XP = 80, TIERS = [
  { coins:20 }, { coins:20 }, { coins:30 }, { coins:30 }, { title:true },
  { coins:40 }, { coins:40 }, { coins:50 }, { coins:60 }, { frame:true }];
function seasonNow(d = new Date()){
  const id = d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0'), [name, em, color] = SEASONS[d.getMonth()];
  const ends = new Date(d.getFullYear(), d.getMonth()+1, 1);
  return { id, name, em, color, ends, frame:'frame:s-' + id, title:'title:' + name + ' Hero', featured:SEEDGAMES[hash('season' + id) % SEEDGAMES.length] };
}
function seasonItems(){
  // the current season's frame and title, plus any you won in earlier seasons, so they still show
  const ids = new Set(get(H+'owned', []).filter(i => /^(frame:s-|title:.* Hero$)/.test(i)));
  const S = seasonNow(); ids.add(S.frame); ids.add(S.title);
  const out = [];
  for (const id of ids) {
    if (id.startsWith('frame:s-')) { const m = id.slice(8).split('-'), sn = SEASONS[(+m[1] - 1) % 12] || SEASONS[0];
      out.push({ id, kind:'frame', name:sn[1] + ' ' + sn[0] + ' frame', price:0, season:true, css:`0 0 0 3px ${sn[2]}, 0 0 0 6px #0b0820, 0 0 0 8px ${sn[2]}, 0 0 18px ${sn[2]}` }); }
    else out.push({ id, kind:'title', name:'“' + id.slice(6) + '”', price:0, season:true });
  }
  return out;
}
function earnedNoSeason(){ return coins().earned - get(H+'seasonCoins', 0); }
function seasonState(){
  const S = seasonNow(); let st = get(H+'season', null);
  if (!st || st.id !== S.id) { st = { id:S.id, base:earnedNoSeason(), claimed:[] }; set(H+'season', st); }
  const xp = Math.max(0, earnedNoSeason() - st.base), tier = Math.min(TIERS.length, Math.floor(xp / TIER_XP));
  return { S, xp, tier, next:tier < TIERS.length ? (tier+1)*TIER_XP : null, claimed:st.claimed, tiers:TIERS, TIER_XP };
}
function claimTier(i){
  const ss = seasonState(), st = get(H+'season', null);
  if (i >= ss.tier || st.claimed.includes(i)) return false;
  const t = TIERS[i];
  if (t.coins) set(H+'seasonCoins', get(H+'seasonCoins', 0) + t.coins);
  if (t.title || t.frame) { const id = t.title ? ss.S.title : ss.S.frame; if (!owned().includes(id)) set(H+'owned', owned().concat(id)); wear(id); }
  st.claimed.push(i); set(H+'season', st); confetti(); toast(`${ss.S.em} Tier ${i+1} reward!`, t.coins ? `+${t.coins} 🪙` : t.title ? 'New title: ' + titleOf(ss.S.title) : 'New season frame!');
  refresh(); pushCard(true); return true;
}

/* ---------------- shop ---------------- */
const SHOP = [
  // frames go round your avatar
  { id:'frame:gold', kind:'frame', name:'Gold frame', price:120, css:'0 0 0 3px #ffd23f, 0 0 12px #ffd23f' },
  { id:'frame:neon', kind:'frame', name:'Neon frame', price:150, css:'0 0 0 3px #3ef0ff, 0 0 14px #3ef0ff' },
  { id:'frame:fire', kind:'frame', name:'Fire frame', price:200, css:'0 0 0 3px #ff6a2a, 0 0 16px #ff2a2a' },
  { id:'frame:ice', kind:'frame', name:'Ice frame', price:200, css:'0 0 0 3px #bfefff, 0 0 16px #5ad8ff' },
  { id:'frame:galaxy', kind:'frame', name:'Galaxy frame', price:300, css:'0 0 0 3px #b98bff, 0 0 18px #ff6ac1' },
  { id:'frame:rainbow', kind:'frame', name:'Rainbow frame', price:450, css:'0 0 0 2px #ff5d5d, 0 0 0 4px #ffd23f, 0 0 0 6px #5cf2b4, 0 0 0 8px #4f8bff' },
  // titles under your name
  { id:'title:Rookie', kind:'title', name:'“Rookie”', price:40 },
  { id:'title:Speed Demon', kind:'title', name:'“Speed Demon”', price:120 },
  { id:'title:Bookworm', kind:'title', name:'“Bookworm”', price:120 },
  { id:'title:Code Wizard', kind:'title', name:'“Code Wizard”', price:150 },
  { id:'title:Star Pilot', kind:'title', name:'“Star Pilot”', price:150 },
  { id:'title:Snake Charmer', kind:'title', name:'“Snake Charmer”', price:150 },
  { id:'title:Night Owl', kind:'title', name:'“Night Owl”', price:180 },
  { id:'title:Arcade Legend', kind:'title', name:'“Arcade Legend”', price:600 },
  // avatars
  ...['🐉','🦈','🐳','🦜','🦋','🦕','🦦','👾','🚀','🤠','🧙','🥷','🦸','🧛','🐝','🌵'].map((e, i) => ({ id:'avatar:'+e, kind:'avatar', name:e+' avatar', em:e, price:80 + (i%4)*40 })),
  // home page themes
  { id:'theme:ocean', kind:'theme', name:'Ocean home', price:150, bg:'radial-gradient(ellipse at 50% -10%,#0b4f6c 0%,#041a26 65%)' },
  { id:'theme:sunset', kind:'theme', name:'Sunset home', price:150, bg:'radial-gradient(ellipse at 50% -10%,#7a2a5a 0%,#1a0a26 65%)' },
  { id:'theme:forest', kind:'theme', name:'Forest home', price:150, bg:'radial-gradient(ellipse at 50% -10%,#1f5a34 0%,#061a10 65%)' },
  { id:'theme:candy', kind:'theme', name:'Candy home', price:200, bg:'radial-gradient(ellipse at 50% -10%,#8a3a8a 0%,#2a0a3a 65%)' },
  // ---- big shop update: more frames ----
  { id:'frame:mint', kind:'frame', name:'Mint frame', price:110, was:90, css:'0 0 0 3px #5cf2b4, 0 0 12px #5cf2b4' },
  { id:'frame:bubblegum', kind:'frame', name:'Bubblegum frame', price:110, was:90, css:'0 0 0 3px #ff8ad8, 0 0 12px #ff8ad8' },
  { id:'frame:lime', kind:'frame', name:'Laser lime frame', price:140, was:110, css:'0 0 0 3px #b6ff3d, 0 0 14px #b6ff3d' },
  { id:'frame:ruby', kind:'frame', name:'Ruby frame', price:200, was:160, css:'0 0 0 3px #ff2a5a, 0 0 0 5px #5a0a1a, 0 0 14px #ff2a5a' },
  { id:'frame:emerald', kind:'frame', name:'Emerald frame', price:200, was:160, css:'0 0 0 3px #2ee08a, 0 0 0 5px #0a3a22, 0 0 14px #2ee08a' },
  { id:'frame:sapphire', kind:'frame', name:'Sapphire frame', price:200, was:160, css:'0 0 0 3px #3d6bff, 0 0 0 5px #0a1a5a, 0 0 14px #3d6bff' },
  { id:'frame:toxic', kind:'frame', name:'Toxic frame', price:280, was:220, css:'0 0 0 3px #9dff00, 0 0 0 6px #1a2a00, 0 0 22px #9dff00' },
  { id:'frame:lava', kind:'frame', name:'Lava frame', price:310, was:250, css:'0 0 0 3px #ffb02e, 0 0 0 6px #ff3d00, 0 0 22px #ff3d00' },
  { id:'frame:shadow', kind:'frame', name:'Shadow frame', price:310, was:250, css:'0 0 0 3px #1a1030, 0 0 0 5px #6a4aa8, 0 0 20px #000' },
  { id:'frame:pixel', kind:'frame', name:'Pixel frame', price:350, was:280, css:'4px 0 0 0 #3ef0ff, -4px 0 0 0 #ff3d9a, 0 4px 0 0 #ffd23f, 0 -4px 0 0 #5cf2b4' },
  { id:'frame:aurora', kind:'frame', name:'Aurora frame', price:480, was:380, css:'0 0 0 3px #5cf2b4, 0 0 0 6px #3ef0ff, 0 0 0 9px #b98bff, 0 0 24px #5cf2b4' },
  { id:'frame:diamond', kind:'frame', name:'Diamond frame', price:690, was:550, css:'0 0 0 2px #fff, 0 0 0 4px #bfefff, 0 0 0 6px #fff, 0 0 26px #e8fbff, 0 0 40px #7ad8ff' },
  { id:'frame:legend', kind:'frame', name:'👑 Legend frame', price:1120, was:900, css:'0 0 0 3px #ffd23f, 0 0 0 6px #1a1030, 0 0 0 9px #ffd23f, 0 0 0 12px #ff3d9a, 0 0 34px #ffd23f' },
  // ---- more titles ----
  { id:'title:Button Masher', kind:'title', name:'“Button Masher”', price:80, was:60 },
  { id:'title:High Scorer', kind:'title', name:'“High Scorer”', price:120, was:100 },
  { id:'title:Pixel Artist', kind:'title', name:'“Pixel Artist”', price:150, was:120 },
  { id:'title:Boss Slayer', kind:'title', name:'“Boss Slayer”', price:200, was:160 },
  { id:'title:Dungeon Diver', kind:'title', name:'“Dungeon Diver”', price:200, was:160 },
  { id:'title:Puzzle Master', kind:'title', name:'“Puzzle Master”', price:200, was:160 },
  { id:'title:Robot Builder', kind:'title', name:'“Robot Builder”', price:200, was:160 },
  { id:'title:Combo King', kind:'title', name:'“Combo King”', price:220, was:180 },
  { id:'title:Combo Queen', kind:'title', name:'“Combo Queen”', price:220, was:180 },
  { id:'title:Dragon Tamer', kind:'title', name:'“Dragon Tamer”', price:280, was:220 },
  { id:'title:Galaxy Brain', kind:'title', name:'“Galaxy Brain”', price:310, was:250 },
  { id:'title:Unstoppable', kind:'title', name:'“Unstoppable”', price:380, was:300 },
  { id:'title:Hall of Famer', kind:'title', name:'“Hall of Famer”', price:560, was:450 },
  { id:'title:Kuzey Champion', kind:'title', name:'“Kuzey Champion”', price:1000, was:800 },
  // ---- more avatars ----
  ...['🦩','🦚','🦥','🦘','🐊','🦭','🦇','🐞','🧞','🧝','🦹','🎅','🐻','🦓','🦒','🎮'].map((e, i) => ({ id:'avatar:'+e, kind:'avatar', name:e+' avatar', em:e, price:120, was:100 + (i%4)*50 })),
  // ---- more home themes ----
  { id:'theme:midnight', kind:'theme', name:'Midnight home', price:190, was:150, bg:'radial-gradient(ellipse at 50% -10%,#1a2a6c 0%,#02030f 65%)' },
  { id:'theme:lava', kind:'theme', name:'Volcano home', price:250, was:200, bg:'radial-gradient(ellipse at 50% -10%,#8a2a0a 0%,#1a0500 65%)' },
  { id:'theme:arctic', kind:'theme', name:'Arctic home', price:250, was:200, bg:'radial-gradient(ellipse at 50% -10%,#3a7a9a 0%,#06141e 65%)' },
  { id:'theme:jungle', kind:'theme', name:'Jungle home', price:250, was:200, bg:'radial-gradient(ellipse at 30% -10%,#2a7a2a 0%,#0a2a10 45%,#020a04 80%)' },
  { id:'theme:retro', kind:'theme', name:'Retro grid home', price:310, was:250, bg:'linear-gradient(transparent 0 96%,#ff3d9a55 96%) 0 0/100% 40px, linear-gradient(90deg,transparent 0 96%,#ff3d9a55 96%) 0 0/40px 100%, linear-gradient(#1a0a3a,#3a0a4a)' },
  { id:'theme:nebula', kind:'theme', name:'Nebula home', price:380, was:300, bg:'radial-gradient(circle at 20% 20%,#ff3d9a44 0,transparent 40%), radial-gradient(circle at 80% 30%,#3ef0ff33 0,transparent 40%), radial-gradient(ellipse at 50% -10%,#3a1a6a 0%,#05041a 70%)' },
  { id:'theme:gold', kind:'theme', name:'Golden home', price:560, was:450, bg:'radial-gradient(ellipse at 50% -10%,#8a6a0a 0%,#2a1a00 55%,#0a0600 85%)' },
  { id:'theme:rainbow', kind:'theme', name:'Rainbow home', price:750, was:600, bg:'linear-gradient(160deg,#3a0a2a 0%,#3a2a0a 25%,#0a3a1a 50%,#0a2a4a 75%,#2a0a4a 100%)' },
  // ---- pets: a little buddy who follows you around the arcade ----
  ...[['🐶','Puppy',100],['🐱','Kitten',100],['🐹','Hamster',120],['🐰','Bunny',120],['🐢','Turtle',150],['🦔','Hedgehog',150],
      ['🐥','Chick',150],['🦖','Baby T-Rex',220],['🐉','Mini dragon',300],['🦄','Unicorn',300],['🤖','Robo buddy',350],['👾','Space invader',400]]
    .map(([e, n, price]) => ({ id:'pet:'+n, kind:'pet', name:n, em:e, price:Math.round(price*1.25/10)*10, was:price })),
  // ---- mega shop update: 50 expensive items. tier:'pro' / tier:'premium' = may need a membership later (see premium-ideas.md) ----
  { id:'frame:holo', kind:'frame', name:'Hologram frame', price:1200, tier:'pro', css:'0 0 0 2px #3ef0ff, 0 0 0 4px #ff3d9a, 0 0 0 6px #ffd23f, 0 0 0 8px #5cf2b4, 0 0 28px #b98bff' },
  { id:'frame:plasma', kind:'frame', name:'Plasma frame', price:500, css:'0 0 0 3px #ff5df2, 0 0 0 6px #3a0a4a, 0 0 24px #ff5df2, 0 0 44px #7a3dff' },
  { id:'frame:thunder', kind:'frame', name:'Thunder frame', price:550, css:'0 0 0 3px #fff36a, 0 0 0 5px #2a2a6a, 0 0 0 7px #fff36a, 0 0 26px #fff36a' },
  { id:'frame:sakura', kind:'frame', name:'Sakura frame', price:500, css:'0 0 0 3px #ffc4dd, 0 0 0 6px #ff7ab0, 0 0 20px #ffc4dd' },
  { id:'frame:deepsea', kind:'frame', name:'Deep sea frame', price:600, css:'0 0 0 3px #1ad0c8, 0 0 0 6px #04304a, 0 0 0 8px #1ad0c8, 0 0 24px #0a7aff' },
  { id:'frame:obsidian', kind:'frame', name:'Obsidian frame', price:700, css:'0 0 0 3px #2a1a3a, 0 0 0 5px #8a5aff, 0 0 0 8px #0a0612, 0 0 22px #8a5aff' },
  { id:'frame:circuit', kind:'frame', name:'Circuit frame', price:750, css:'3px 3px 0 0 #5cf2b4, -3px -3px 0 0 #5cf2b4, 0 0 0 5px #0a2a1a, 0 0 24px #5cf2b4' },
  { id:'frame:crystal', kind:'frame', name:'Crystal frame', price:900, css:'0 0 0 2px #e8fbff, 0 0 0 4px #9fe3ff, 0 0 0 6px #e8fbff, 0 0 0 8px #9fe3ff, 0 0 30px #e8fbff' },
  { id:'frame:cosmic', kind:'frame', name:'Cosmic frame', price:1100, css:'0 0 0 3px #b98bff, 0 0 0 6px #1a0a3a, 0 0 0 9px #3ef0ff, 0 0 30px #b98bff, 0 0 50px #3ef0ff' },
  { id:'frame:phoenix', kind:'frame', name:'🔥 Phoenix frame', price:2400, tier:'premium', css:'0 0 0 3px #ffd23f, 0 0 0 6px #ff6a2a, 0 0 0 9px #ff2a2a, 0 0 32px #ff6a2a, 0 0 60px #ffd23f' },
  { id:'frame:blackhole', kind:'frame', name:'🕳️ Black hole frame', price:2800, tier:'premium', css:'0 0 0 4px #000, 0 0 0 6px #ff9a3d, 0 0 0 10px #000, 0 0 0 12px #b98bff, 0 0 40px #ff9a3d' },
  { id:'frame:prism', kind:'frame', name:'💠 Prism frame', price:3500, tier:'premium', css:'0 0 0 2px #ff5d5d, 0 0 0 4px #ff9a3d, 0 0 0 6px #ffd23f, 0 0 0 8px #5cf2b4, 0 0 0 10px #3ef0ff, 0 0 0 12px #4f8bff, 0 0 0 14px #b98bff, 0 0 36px #fff' },
  // ---- titles ----
  { id:'title:Speedrunner', kind:'title', name:'“Speedrunner”', price:400 },
  { id:'title:Coin Collector', kind:'title', name:'“Coin Collector”', price:450 },
  { id:'title:Level Architect', kind:'title', name:'“Level Architect”', price:500 },
  { id:'title:Pixel Wizard', kind:'title', name:'“Pixel Wizard”', price:500 },
  { id:'title:Star Captain', kind:'title', name:'“Star Captain”', price:550 },
  { id:'title:Season Veteran', kind:'title', name:'“Season Veteran”', price:600 },
  { id:'title:Final Boss', kind:'title', name:'“Final Boss”', price:750 },
  { id:'title:The Unbeatable', kind:'title', name:'“The Unbeatable”', price:900 },
  { id:'title:Grandmaster', kind:'title', name:'“Grandmaster”', price:1200 },
  { id:'title:Myth', kind:'title', name:'“Myth”', price:1500 },
  { id:'title:Arcade Royalty', kind:'title', name:'“Arcade Royalty”', price:2000, tier:'pro' },
  { id:'title:Legend of Kuzey', kind:'title', name:'“Legend of Kuzey”', price:3000, tier:'premium' },
  // ---- avatars ----
  ...[['🐋',500],['🦅',500],['🐆',550],['🦢',550],['🦀',600],['🐘',600],['🦏',700],['🐅',800],['🤴',1500,'pro'],['👸',1500,'pro']]
    .map(([e, price, tier]) => ({ id:'avatar:'+e, kind:'avatar', name:e+' avatar', em:e, price, ...(tier ? { tier } : {}) })),
  // ---- home themes ----
  { id:'theme:cyber', kind:'theme', name:'Cyber city home', price:600, bg:'linear-gradient(transparent 0 97%,#3ef0ff33 97%) 0 0/100% 32px, radial-gradient(ellipse at 50% 120%,#ff3d9a55 0%,transparent 60%), linear-gradient(#05041a,#1a0a3a)' },
  { id:'theme:sakura', kind:'theme', name:'Cherry blossom home', price:600, bg:'radial-gradient(circle at 15% 10%,#ffc4dd33 0,transparent 35%), radial-gradient(ellipse at 50% -10%,#7a2a4a 0%,#1a0614 65%)' },
  { id:'theme:underwater', kind:'theme', name:'Underwater home', price:700, bg:'linear-gradient(180deg,#0a6a8a 0%,#043a5a 35%,#02142a 80%)' },
  { id:'theme:storm', kind:'theme', name:'Thunderstorm home', price:750, bg:'radial-gradient(ellipse at 70% -10%,#4a4a7a 0%,#14142a 50%,#05050f 85%)' },
  { id:'theme:deepspace', kind:'theme', name:'Deep space home', price:900, bg:'radial-gradient(circle at 80% 15%,#ffffff22 0,transparent 8%), radial-gradient(circle at 25% 70%,#3ef0ff18 0,transparent 30%), radial-gradient(ellipse at 50% 50%,#0a0a2a 0%,#000 80%)' },
  { id:'theme:aurora', kind:'theme', name:'Aurora sky home', price:1600, tier:'pro', bg:'radial-gradient(ellipse at 30% -5%,#5cf2b466 0,transparent 45%), radial-gradient(ellipse at 70% -5%,#b98bff55 0,transparent 45%), linear-gradient(#041a26,#02050f)' },
  { id:'theme:blackgold', kind:'theme', name:'Black & gold home', price:2500, tier:'premium', bg:'radial-gradient(ellipse at 50% -10%,#ffd23f44 0%,transparent 50%), linear-gradient(135deg,#0a0800 0%,#1a1400 50%,#000 100%)' },
  { id:'theme:galaxycore', kind:'theme', name:'Galaxy core home', price:3200, tier:'premium', bg:'radial-gradient(circle at 50% 30%,#ffd23f55 0,#ff3d9a33 15%,#7a3dff33 35%,transparent 60%), radial-gradient(ellipse at 50% 50%,#0a0420 0%,#000 85%)' },
  // ---- pets ----
  ...[['🦊','Fox cub',500],['🦉','Owlet',500],['🐼','Panda',600],['🐙','Octopus',650],['👻','Ghost buddy',800],['🦈','Baby shark',900],
      ['🛸','UFO',1800,'pro'],['🐲','Dragon king',4000,'premium']]
    .map(([e, n, price, tier]) => ({ id:'pet:'+n, kind:'pet', name:n, em:e, price, ...(tier ? { tier } : {}) })),
  // event-only items (can only be bought while the event is on)
  { id:'frame:frost', kind:'frame', name:'❄️ Frosty frame', price:100, css:'0 0 0 3px #e8f8ff, 0 0 18px #9fe3ff', event:'winter' },
  { id:'avatar:⛄', kind:'avatar', name:'⛄ avatar', em:'⛄', price:80, event:'winter' },
  { id:'pet:Penguin', kind:'pet', name:'🐧 Penguin pet', em:'🐧', price:150, was:120, event:'winter' },
  { id:'title:Snow Day Hero', kind:'title', name:'❄️ “Snow Day Hero”', price:120, was:100, event:'winter' },
  { id:'theme:snowglobe', kind:'theme', name:'🎄 Snow globe home', price:190, was:150, bg:'radial-gradient(ellipse at 50% -10%,#2a5a7a 0%,#0a1a2a 60%,#050a14 90%)', event:'winter' },
  { id:'avatar:🎃', kind:'avatar', name:'🎃 avatar', em:'🎃', price:80, event:'halloween' },
  { id:'frame:moon', kind:'frame', name:'🌙 Moonlight frame', price:100, css:'0 0 0 3px #f6e7a8, 0 0 18px #c9b6ff', event:'ramadan' },
  { id:'frame:festival', kind:'frame', name:'🎈 Festival frame', price:100, css:'0 0 0 3px #ff3d3d, 0 0 0 6px #fff', event:'april' },
  { id:'title:Summer Champ', kind:'title', name:'🌞 “Summer Champ”', price:100, event:'summer' },
];
for (const it of seasonItems()) if (!SHOP.some(x => x.id === it.id)) SHOP.push(it);
const owned = () => get(H+'owned', []);
const equip = () => get(H+'equip', { frame:'', title:'', theme:'', pet:'' });
const petOf = id => (SHOP.find(s => s.id === id) || {}).em || '';
/* ---------------- memberships: Free / ✨ Pro / 💎 Premium (Premium is the top tier, see premium-ideas.md) ----------------
   The tier comes ONLY from the server (kz_member_get, table kz_memberships). It's cached per player in 'kz:member',
   a device-only key that is never uploaded. kuzey:profile.tier is NOT used: players can edit their own profile.
   While KZLOOK.FREE_FOR_NOW is true (look.js), every 'content' perk is free for everyone; 'status' perks
   (badges, glowing name) only ever show for real members, so they keep meaning something. */
const TIER_RANK = { free:0, pro:1, premium:2 };
const freeForNow = () => !window.KZLOOK || KZLOOK.FREE_FOR_NOW !== false;
function member(){ const o = online(), m = get('kz:member', null); return o && m && m.user === o.user ? m : { tier:'free' }; }
const myTier = () => member().tier || 'free';
// One list of every perk, so turning tiers on later is one switch. Add new perks here and check them with KZ.has('name').
const PERKS = {
  badge:        { tier:'pro',     kind:'status',  name:'✨ PRO / 💎 PREMIUM badge next to your name' },
  glowName:     { tier:'pro',     kind:'status',  name:'Glowing name' },
  joinSparkle:  { tier:'pro',     kind:'status',  name:'A sparkle when you arrive' },
  proItems:     { tier:'pro',     kind:'content', name:'✨ Pro shop and avatar items' },
  premiumItems: { tier:'premium', kind:'content', name:'💎 Premium shop and avatar items' },
  megaFull:     { tier:'pro',     kind:'content', name:'Extra modes, skins and upgrades in Dungeon Depths, Boss Rush, Platform Peril and Last Stand (perks.js)' },
  gameLives:    { tier:'pro',     kind:'content', name:'Extra lives and revives in the new games (Pro +1/1, Premium +2/2 and a starting power-up)' },
  doubleCoins:  { tier:'pro',     kind:'content', name:'Double-coin weekends', todo:true },
  moreAI:       { tier:'pro',     kind:'content', name:'More AI helper questions', todo:true },
  animatedBadge:{ tier:'premium', kind:'status',  name:'Animated Premium badge' },
  founder:      { tier:'premium', kind:'status',  name:'👑 Founding Member number (first 100)' },
  smartAI:      { tier:'premium', kind:'content', name:'Smart AI helper (Claude)', todo:true },
  monthlyDrop:  { tier:'premium', kind:'content', name:'Monthly drop', todo:true },
  secretRoom:   { tier:'premium', kind:'content', name:'Secret arcade room', todo:true },
};
function has(perk){
  const p = PERKS[perk]; if (!p) return false;
  if (p.kind === 'content' && freeForNow()) return true;
  return TIER_RANK[myTier()] >= TIER_RANK[p.tier];
}
async function fetchMember(){
  const o = online(); if (!o) return;
  try {
    const r = await rpc('kz_member_get'), was = JSON.stringify(member());
    const m = { user:o.user, tier:r.tier || 'free', founder:r.founder_no || null, until:r.until || null, expired:!!r.expired };
    set('kz:member', m);
    if (JSON.stringify(m) !== was) { if (window.KuzeyAccount && KuzeyAccount.redraw) KuzeyAccount.redraw(); dispatchEvent(new Event('kz-member')); }
    if (IS_HOME && has('joinSparkle') && get(H+'sparkle', '') !== today()) { set(H+'sparkle', today()); confetti(); toast(m.tier === 'premium' ? '💎 Welcome back, Premium member!' : '✨ Welcome back, Pro member!'); }
  } catch(e){}
}
// the little badge shown next to a member's name (pass a person from the server, or nothing for yourself)
function tierBadge(tier, founder){
  if (tier !== 'pro' && tier !== 'premium') return '';
  return `<span class="kz-tier kz-tier-${tier}">${tier === 'premium' ? '💎 PREMIUM' : '✨ PRO'}</span>` + (founder ? `<span class="kz-tier kz-founder" title="Founding Member">👑 #${founder}</span>` : '');
}
const nameClass = tier => tier === 'pro' || tier === 'premium' ? 'kz-glow-' + tier : '';
// Pro / Premium shop items: anyone can buy them with coins while FREE_FOR_NOW is true.
function tierLocked(it){
  if (!it.tier || freeForNow()) return false;
  return (TIER_RANK[myTier()] || 0) < (TIER_RANK[it.tier] || 0);
}
// rarity comes from the price: common, rare, epic, legendary, mythic
const rarity = it => it.season ? ['Season','#7ad8ff'] : it.event ? ['Event','#ff8ad8'] : it.price >= 1500 ? ['Mythic','#ff3d9a'] : it.price >= 600 ? ['Legendary','#ffd23f'] : it.price >= 300 ? ['Epic','#b98bff'] : it.price >= 150 ? ['Rare','#3ef0ff'] : ['Common','#9aa0b8'];
function coins(){
  const c = counts(), B = bank(), L = dailyLog(), E = badgesEvents();
  const earned = c.trophies*10 + c.lessons*15 + c.disc*10 + c.chapters*3 + c.books*50 + B.playDays*5
    + Object.values(L).reduce((n, x) => n + (x.reward || 30), 0) + Object.keys(E).length*25 + badges().filter(b => b.got).length*20 + get(H+'bonus', 0)
    + get(H+'rewards', 0) + get(H+'seasonCoins', 0);
  // what you paid: saved when you buy. Older buys of items whose price went up count at the old price ('was').
  const paid = get(H+'paid', {});
  const spent = owned().reduce((n, id) => { const it = SHOP.find(s => s.id === id) || {}; return n + (paid[id] ?? it.was ?? it.price ?? 0); }, 0);
  return { earned, spent, coins: Math.max(0, earned - spent) };
}
// Avatar Designer parts bought with coins ('look:<part>:<id>', catalogue in look.js),
// and game upgrades from perks.js ('perk:<game>:<upgrade>:<level>', listed in window.KZ_GAME_ITEMS)
const lookItem = id => (window.KZLOOK && KZLOOK.coinItem) ? KZLOOK.coinItem(id) : null;
function buy(id){
  const it = SHOP.find(s => s.id === id) || lookItem(id) || (window.KZ_GAME_ITEMS || []).find(s => s.id === id); if (!it) throw new Error('No such item.');
  if (owned().includes(id)) return;
  if (it.season) throw new Error('This one is a season pass reward. Reach its tier to get it.');
  const s = season(); if (it.event && (!s || s.kind !== it.event)) throw new Error('This item is only in the shop during its event.');
  if (tierLocked(it)) throw new Error(it.tier === 'pro' ? 'This is a Pro item.' : 'This is a Premium item.');
  if (coins().coins < it.price) throw new Error('Not enough coins yet. Keep playing!');
  set(H+'paid', Object.assign(get(H+'paid', {}), { [id]: it.price }));
  set(H+'owned', owned().concat(id)); wear(id); refresh(); pushCard(true);
}
function wear(id){
  const it = SHOP.find(s => s.id === id); if (!it || (!owned().includes(id) && id)) return;
  const E = equip();
  if (it.kind === 'avatar') { if (window.KuzeyAccount && window.KuzeyAccount.setLook) window.KuzeyAccount.setLook({ avatar:it.em }); }
  else E[it.kind] = E[it.kind] === id ? '' : id;   // tap again to take it off
  set(H+'equip', E); applyTheme(); refresh(); pushCard(true);
}
const frameCss = id => (SHOP.find(s => s.id === id) || {}).css || '';
const titleOf = id => id ? id.replace(/^title:/, '') : '';

/* ---------------- badges ---------------- */
function badges(){
  const c = counts(), B = bank(), s = Math.max(streak(), get(H+'beststreak', 0)), L = Object.keys(dailyLog()).length, fr = get(H+'friends', 0), shared = get(H+'shared', 0);
  return [
    { id:'t1', em:'🏆', name:'First trophy', got:c.trophies>=1, d:'Win any trophy' },
    { id:'t25', em:'🥇', name:'Trophy hunter', got:c.trophies>=25, d:'25 trophies' },
    { id:'t100', em:'👑', name:'Trophy royalty', got:c.trophies>=100, d:'100 trophies' },
    { id:'d1', em:'✅', name:'Challenger', got:L>=1, d:'Finish a daily challenge' },
    { id:'s3', em:'🔥', name:'On fire', got:s>=3, d:'3 day streak' },
    { id:'s7', em:'💫', name:'Week warrior', got:s>=7, d:'7 day streak' },
    { id:'s30', em:'🌟', name:'Unstoppable', got:s>=30, d:'30 day streak' },
    { id:'b1', em:'📖', name:'Bookworm', got:c.books>=1, d:'Finish a whole book' },
    { id:'b5', em:'📚', name:'Library hero', got:c.books>=5, d:'Finish 5 books' },
    { id:'l1', em:'💻', name:'Hello, code', got:c.lessons>=1, d:'Finish a Learn to Code lesson' },
    { id:'l18', em:'🧙', name:'Code wizard', got:c.lessons>=18, d:'Finish every lesson' },
    { id:'u1', em:'🌌', name:'Stargazer', got:c.disc>=3, d:'3 Pocket Universe discoveries' },
    { id:'u9', em:'🪐', name:'Universe master', got:c.disc>=9, d:'All 9 discoveries' },
    { id:'p10', em:'🕹️', name:'Regular', got:B.playDays>=10, d:'Play on 10 different days' },
    { id:'f1', em:'🤝', name:'Friendly', got:fr>=1, d:'Make a friend' },
    { id:'f5', em:'🎉', name:'Popular', got:fr>=5, d:'5 friends' },
    { id:'g1', em:'🎨', name:'Artist', got:shared>=1, d:'Share something to the gallery' },
    { id:'sh5', em:'🛍️', name:'Shopper', got:owned().length>=5, d:'Buy 5 things in the shop' },
  ];
}

/* ---------------- profile card (what friends see) ---------------- */
let lastCard = '';
async function pushCard(force){
  if (!online()) return;
  const c = counts(), E = equip();
  const look = (get('kuzey:profile', {}) || {}).look || null;
  const card = { frame:E.frame, title:titleOf(E.title), pet:petOf(E.pet), streak:streak(), coins:coins().coins, look,
    stats:{ trophies:c.trophies, books:c.books, chapters:c.chapters, lessons:c.lessons, disc:c.disc },
    badges:badges().filter(b => b.got).map(b => b.em).join(''), events:Object.values(badgesEvents()).map(e => e.em).join('') };
  const s = JSON.stringify(card); if (!force && s === lastCard) return;
  try { await rpc('kz_card_set', { p_card:card }); lastCard = s; } catch(e){}
}

/* ---------------- leaderboards: send your best score for games you played this week ---------------- */
async function pushScores(){
  if (!online()) return;
  const c = counts(), D = days(), now = new Date();
  const monday = new Date(now); monday.setDate(now.getDate() - ((now.getDay() + 6) % 7)); const wk = today(monday);
  const playedThisWeek = new Set(); for (const [d, v] of Object.entries(D)) if (d >= wk) for (const p of Object.keys(v.pages || {})) { const g = gameOfPath(p); if (g) playedThisWeek.add(g); }
  const sent = get(H+'sent', {});
  for (const g of playedThisWeek) {
    const best = c.bests[g]; if (!best) continue;
    const key = g + '@' + wk; if (sent[key] >= best) continue;
    try { await rpc('kz_score_submit', { p_game:g, p_score:best }); sent[key] = best; } catch(e){ if (e.offline) break; }
  }
  for (const k of Object.keys(sent)) if (k.split('@')[1] < wk) delete sent[k];
  set(H+'sent', sent);
}

/* ---------------- notifications + safe chat ---------------- */
const MSGS = ['Hi! 👋','Good game! 🎮','Rematch? 🔁','Wow! 😮','Nice score! 🏆','Want to play? 🕹️','Thanks! 🙏','Haha 😂','Well played! 👏','See you later! 👋',
  "Let's play Snake! 🐍",'Check out my creation! 🎨','Happy birthday! 🎂','Good luck! 🍀','GG! ✨','Be right back 🕐',"I'm reading 📚",'That was close! 😅',"You're on fire! 🔥",'Good night! 🌙'];
let notes = { unread:0, notes:[] };
let isAdmin = false;   // the owner sees an Admin button (the server checks again on the stats page)
async function checkAdmin(){ if (!IS_HOME || !online()) return; try { isAdmin = (await rpc('kz_is_admin')) === true; if (isAdmin) strip(); } catch(e){} }
async function fetchBonus(){ if (!online()) return; try { const r = await rpc('kz_my_extra'); if (typeof r.bonus === 'number') { set(H+'bonus', r.bonus); if (IS_HOME) refresh(); } } catch(e){} }
async function announce(){
  if (!IS_HOME) return;
  let a = null;
  try { const r = await fetch(URLS.url + '/rest/v1/rpc/kz_announce_get', { method:'POST', headers:{ 'Content-Type':'application/json', apikey:URLS.key }, body:'{}' }); a = await r.json(); } catch(e){ return; }
  const bar = document.getElementById('kzAnnounce'); if (bar) bar.remove();
  if (!a || !a.body || get(H+'annRead', 0) === a.id) return;
  const el = document.createElement('div'); el.id = 'kzAnnounce'; el.className = 'kz-banner'; el.style.cssText = 'border-color:#ffd23f;display:flex;gap:10px;align-items:center;justify-content:center';
  el.innerHTML = `<span style="font-size:20px">${esc(a.emoji)}</span><span>${esc(a.body)}</span><button class="kz-chip" style="padding:2px 10px" id="kzAnnX">✕</button>`;
  const host = document.getElementById('kzStrip'); if (host) host.parentNode.insertBefore(el, host.nextSibling); else document.body.prepend(el);
  el.querySelector('#kzAnnX').onclick = () => { set(H+'annRead', a.id); el.remove(); };
}
async function pollNotes(){ if (!online() || document.hidden) return; try { notes = await rpc('kz_notes_get'); bell(); } catch(e){} }
function noteText(n){
  const d = n.data || {}, who = d.by ? esc(d.by.name) : 'Someone';
  if (n.kind === 'msg') return `<b>${who}</b>: ${esc(MSGS[d.code] || '👋')}`;
  if (n.kind === 'beat') return `<b>${who}</b> beat your ${esc(GAMES[d.game] || d.game)} score: <b>${d.score}</b> vs your ${d.yours} 😱`;
  if (n.kind === 'star') return `<b>${who}</b> gave a ⭐ to “${esc(d.title)}”`;
  if (n.kind === 'chal') return `⚔️ <b>${who}</b> challenges you: beat <b>${d.score}</b> in ${esc(GAMES[d.game] || d.game)}! <a class="kz-btn" style="padding:2px 10px" href="${BASE}${esc(d.game)}.html">Play</a>`;
  if (n.kind === 'chal_won') return `⚔️ <b>${who}</b> beat your challenge in ${esc(GAMES[d.game] || d.game)}: <b>${d.score}</b> vs your ${d.yours}. Rematch?`;
  if (n.kind === 'lvlstar') return `<b>${who}</b> gave a ⭐ to your level “${esc(d.title)}”`;
  if (n.kind === 'report') return `${d.kind === 'idea' ? '💡 New idea' : '🐞 New bug report'} from <b>${d.by ? who : 'a guest'}</b>${d.page ? ` <small style="opacity:.7">(${esc(d.page)})</small>` : ''}: “${esc(d.msg)}” <button class="kz-btn" data-reports style="padding:2px 10px">Open</button>`;
  if (n.kind === 'report_reply') return `📨 <b>${who}</b> read your ${d.kind === 'idea' ? 'idea' : 'bug report'} “${esc(d.msg)}”: <b>${esc(REPLIES[d.code] || REPLIES[0])}</b>`;
  if (n.kind === 'boss') return `${esc(d.em)} The Community Boss <b>${esc(d.name)}</b> is beaten! You helped: +60 🪙 and a badge.`;
  return esc(n.kind);
}
async function sendMsg(to, code){
  await rpc('kz_msg_send', { p_to:to, p_code:code });
  const D = days(), t = today(); (D[t] || (D[t] = { pages:{}, sec:{} })).msg = 1; set(H+'days', D); checkDaily();
}
async function friends(){ const all = await rpc('kz_people', { p_search:'' }); const f = all.filter(p => p.rel === 'friend'); set(H+'friends', f.length); return f; }

/* ---------------- bug reports and ideas (they go to the arcade owner, the 'kuzey' account) ---------------- */
const REPLIES = ['Thanks! 🙏', 'Fixed it! ✅', 'Working on it 🔧', 'Great idea! 💡'];
const isKuzey = () => { const c = online(); return !!(c && String(c.user || '').toLowerCase() === 'kuzey'); };
async function sendReport(kind, msg, page){
  const c = online(), device = (innerWidth + 'x' + innerHeight + ' ' + (matchMedia('(pointer:coarse)').matches ? 'touch' : 'mouse') + ' ' + navigator.userAgent).slice(0, 160);
  let r; try { r = await fetch(URLS.url + '/rest/v1/rpc/kz_report_send', { method:'POST', headers:{ 'Content-Type':'application/json', apikey:URLS.key },
    body:JSON.stringify({ p_token:c ? c.token : '', p_kind:kind, p_msg:msg, p_page:page, p_device:device }) }); }
  catch(e){ throw new Error('No internet right now.'); }
  const j = await r.json().catch(() => null);
  if (!r.ok) throw new Error((j && j.message) || ('Server error ' + r.status));
  if (j && j.error) throw new Error(ERRS[j.error] || j.error);
  return j;
}
function openReport(kind, from){
  if (document.getElementById('kzReport')) return;
  const tr = get('kuzey:lang', 'en') === 'tr', page = (GAME_HERE && GAMES[GAME_HERE]) || (from && /^[a-z0-9-]{1,30}$/.test(from) ? (GAMES[from] || from + '.html') : '') || (PATH === '/' ? (tr ? 'Ana sayfa' : 'Home page') : PATH);
  const p = document.createElement('div'); p.className = 'kz-panel'; p.id = 'kzReport';
  p.innerHTML = `<div class="kz-box" role="dialog" aria-modal="true" aria-labelledby="kzRpT"><div class="kz-row" style="justify-content:space-between;align-items:center"><h3 id="kzRpT">${tr ? '📨 Kuzey\'e yaz' : '📨 Tell Kuzey'}</h3><button class="kz-btn" data-x>${tr ? 'Kapat' : 'Close'}</button></div>
    <div class="kz-row kz-rpk" role="radiogroup"><button class="kz-btn" data-k="bug" role="radio">🐞 ${tr ? 'Hata buldum' : 'I found a bug'}</button><button class="kz-btn" data-k="idea" role="radio">💡 ${tr ? 'Bir fikrim var' : 'I have an idea'}</button></div>
    <p class="kz-rph" style="margin:10px 0 6px;font-size:14px;opacity:.85"></p>
    <textarea id="kzRpMsg" maxlength="600" rows="5" style="width:100%;box-sizing:border-box;border-radius:12px;border:1px solid #2c2468;background:#0b0820;color:#ecebff;padding:10px;font:15px/1.4 system-ui,sans-serif;resize:vertical"></textarea>
    <div class="kz-row" style="justify-content:space-between;align-items:center;margin-top:6px"><small style="opacity:.65">${tr ? 'Sayfa' : 'Page'}: ${esc(page)} · <span id="kzRpN">0</span>/600</small><button class="kz-btn" id="kzRpGo" style="border-color:#5cf2b4">${tr ? 'Gönder' : 'Send to Kuzey'} ➤</button></div>
    <p style="font-size:12.5px;opacity:.7;margin:10px 0 0">${tr ? 'Sadece Kuzey okur. Adını, şifreni, adresini veya telefonunu yazma.' : 'Only Kuzey reads this. Don\'t write your real name, password, address or phone number.'}${online() ? '' : (tr ? ' Giriş yaparsan Kuzey sana cevap verebilir.' : ' Log in (☁️) if you want Kuzey to be able to answer you.')}</p>
    <p class="kz-err" id="kzRpE" aria-live="polite"></p></div>`;
  document.body.appendChild(p);
  const ta = p.querySelector('#kzRpMsg'), go = p.querySelector('#kzRpGo'), E = p.querySelector('#kzRpE');
  const hint = { bug:tr ? 'Ne oldu? Ne yaptığında oldu? (örnek: "Boss Rush\'ta 3. bosta oyun donuyor")' : 'What went wrong, and what were you doing? (like "Boss Rush freezes on the 3rd boss")',
    idea:tr ? 'Arcade\'i nasıl daha iyi yapalım? Yeni oyun, yeni özellik, her şey olur!' : 'How can the arcade get better? A new game, a feature, anything!' };
  let k = kind === 'idea' ? 'idea' : 'bug';
  const pick = v => { k = v; p.querySelectorAll('[data-k]').forEach(b => { const on = b.dataset.k === k; b.setAttribute('aria-checked', on); b.style.borderColor = on ? '#3ef0ff' : ''; b.style.background = on ? '#2d2470' : ''; });
    p.querySelector('.kz-rph').textContent = hint[k]; ta.placeholder = hint[k]; };
  p.querySelectorAll('[data-k]').forEach(b => b.onclick = () => pick(b.dataset.k)); pick(k);
  ta.oninput = () => { p.querySelector('#kzRpN').textContent = ta.value.length; E.textContent = ''; };
  const close = () => { p.remove(); document.removeEventListener('keydown', onKey); };
  const onKey = e => { if (e.key === 'Escape') close(); }; document.addEventListener('keydown', onKey);
  p.onclick = e => { if (e.target === p || e.target.dataset.x !== undefined) close(); };
  go.onclick = async () => {
    const msg = ta.value.trim(); if (msg.length < 5) { E.textContent = ERRS.kz_report_short; ta.focus(); return; }
    go.disabled = true; go.textContent = '…';
    try { await sendReport(k, msg, page); close(); toast(tr ? '📨 Kuzey\'e gönderildi, teşekkürler!' : '📨 Sent to Kuzey. Thank you!', online() ? (tr ? 'Cevabı 🔔 bildirimlerde göreceksin.' : 'You will see his answer in 🔔 notifications.') : ''); }
    catch(e){ E.textContent = e.message; go.disabled = false; go.textContent = tr ? 'Gönder' : 'Send to Kuzey'; }
  };
  setTimeout(() => ta.focus(), 30);
}
/* Kuzey's own inbox of reports, inside the bell panel */
async function reportInbox(box, all){
  box.innerHTML = 'Loading…';
  let r; try { r = await rpc('kz_reports_get', { p_all:!!all }); } catch(e){ box.textContent = e.message; return; }
  const when = t => new Date(t).toLocaleString([], { month:'short', day:'numeric', hour:'2-digit', minute:'2-digit' });
  box.innerHTML = `<div class="kz-row" style="justify-content:space-between;align-items:center"><span>${r.open} open</span><button class="kz-btn" data-all>${all ? 'Only open ones' : 'Show done ones too'}</button></div>` +
    (r.reports.length ? r.reports.map(x => `<div class="kz-n ${x.status === 'new' ? 'new' : ''}" data-id="${x.id}">
      <div>${x.kind === 'idea' ? '💡' : '🐞'} <b>${x.by ? esc(x.by.avatar) + ' ' + esc(x.by.name) + ' <small style="opacity:.6">@' + esc(x.by.username) + '</small>' : 'Guest'}</b> · ${esc(x.page)}</div>
      <div style="white-space:pre-wrap;margin:4px 0">${esc(x.msg)}</div><time title="${esc(x.device)}">${when(x.at)}${x.status === 'done' ? ' · done' + (x.reply != null ? ' · replied “' + esc(REPLIES[x.reply]) + '”' : '') : ''}</time>
      ${x.status === 'new' ? `<div class="kz-row" style="margin-top:6px">${x.by ? REPLIES.map((t, i) => `<button class="kz-btn" data-r="${i}">${esc(t)}</button>`).join('') : ''}<button class="kz-btn" data-r="">✔ Done${x.by ? ' (no reply)' : ''}</button></div>` : ''}</div>`).join('')
      : '<p>No reports here. 🎉</p>');
  box.querySelector('[data-all]').onclick = () => reportInbox(box, !all);
  box.querySelectorAll('[data-r]').forEach(b => b.onclick = async () => {
    const id = +b.closest('[data-id]').dataset.id; b.disabled = true;
    try { await rpc('kz_report_mark', { p_id:id, p_reply:b.dataset.r === '' ? null : +b.dataset.r }); toast(b.dataset.r === '' ? 'Marked as done' : 'Answer sent: ' + REPLIES[+b.dataset.r]); reportInbox(box, all); }
    catch(e){ toast(e.message); b.disabled = false; }
  });
}

/* ---------------- gallery ---------------- */
async function share(kind, title, content){ const r = await rpc('kz_gallery_share', { p_kind:kind, p_title:title, p_content:content }); set(H+'shared', get(H+'shared', 0) + 1); pushCard(true); return r; }

/* ---------------- parents: daily time limit ---------------- */
function parent(){ return get(H+'parent', null); }
async function pinHash(pin){ const b = await crypto.subtle.digest('SHA-256', new TextEncoder().encode('kz-parent:' + pin)); return [...new Uint8Array(b)].map(x => x.toString(16).padStart(2,'0')).join(''); }
function usedToday(){ const P = parent() || {}, d = days()[today()] || {}, s = d.sec || {}; return (s.game || 0) + (P.countAll ? (s.reader || 0) + (s.learn || 0) + (s.fun || 0) : 0); }
function limitToday(){ const P = parent(); if (!P || !P.limit) return 0; const x = get(H+'extra', {}); return (P.limit + (x[today()] || 0)) * 60; }
function checkLimit(){
  const lim = limitToday(), area = areaOf(PATH), P = parent() || {};
  const counts = area === 'game' || (P.countAll && (area === 'reader' || area === 'learn' || area === 'fun'));
  if (!lim || !counts || usedToday() < lim) { const o = document.getElementById('kzLimit'); if (o) o.remove(); return; }
  if (document.getElementById('kzLimit')) return;
  const o = document.createElement('div'); o.id = 'kzLimit'; o.className = 'kz-limit';
  o.innerHTML = `<div class="kz-card"><div style="font-size:54px">⏰</div><h2>Time's up for today!</h2><p>You've played your ${P.limit} minutes. Great job. Come back tomorrow!</p>
    <a class="kz-btn" href="${BASE}index.html">Back to the arcade</a><details><summary>Parent: add 15 minutes</summary><input id="kzPin" type="password" inputmode="numeric" maxlength="6" placeholder="Parent PIN"><button class="kz-btn" id="kzMore">+15 minutes</button><p id="kzPe" class="kz-err"></p></details></div>`;
  document.body.appendChild(o);
  o.querySelector('#kzMore').onclick = async () => {
    if (await pinHash(o.querySelector('#kzPin').value) !== P.pin) { o.querySelector('#kzPe').textContent = 'Wrong PIN.'; return; }
    const x = get(H+'extra', {}); x[today()] = (x[today()] || 0) + 15; set(H+'extra', x); o.remove();
  };
}

/* ---------------- together: who's playing now, the Community Boss, rewards, challenges ---------------- */
// every minute: tell friends where you are, and turn the minutes you played into hits on the Community Boss
async function heartbeat(){
  if (!online() || document.hidden) return;
  const where = GAME_HERE || (IS_HOME ? 'home' : areaOf(PATH));
  try { await rpc('kz_here', { p_game:where }); } catch(e){ return; }
  const sec = get(H+'bossSec', 0), min = Math.floor(sec / 60);
  if (min >= 1) { try { const r = await rpc('kz_boss_hit', { p_minutes:min }); set(H+'bossSec', sec - min*60); if (r.dmg) { set(H+'bossDmg', get(H+'bossDmg', 0) + r.dmg); dispatchEvent(new Event('kz-boss')); } } catch(e){} }
}
async function fetchRewards(){
  if (!online()) return;
  try { const r = await rpc('kz_rewards_get'); const before = get(H+'rewards', 0); set(H+'rewards', r.coins || 0); set(H+'rewardList', r.list || []);
    if ((r.coins || 0) > before && before >= 0 && get(H+'rewardsSeen', false)) { confetti(); toast('🎁 You got a reward!', `+${(r.coins || 0) - before} 🪙`); }
    set(H+'rewardsSeen', true); refresh(); } catch(e){}
}
const rewards = () => get(H+'rewardList', []);
async function boss(){
  const c = online();
  try { const r = await fetch(URLS.url + '/rest/v1/rpc/kz_boss_get', { method:'POST', headers:{ 'Content-Type':'application/json', apikey:URLS.key }, body:JSON.stringify(c ? { p_token:c.token } : {}) }); return await r.json(); }
  catch(e){ return null; }
}
async function friendsNow(){ if (!online()) return []; try { return await rpc('kz_friends_now'); } catch(e){ return []; } }
async function sendChallenge(to, game){ return rpc('kz_challenge_send', { p_to:to, p_game:game }); }
async function challenges(){ return rpc('kz_challenges'); }
// games you have a leaderboard score for this week (the server only accepts challenges for those)
function challengeable(){
  const sent = get(H+'sent', {}), out = [];
  for (const k of Object.keys(sent)) { const [g] = k.split('@'); if (GAMES[g] && !out.includes(g)) out.push(g); }
  return out;
}

/* ---------------- shared levels (used by the level makers in Laser Labyrinth, Pixel Peaks and Mini Golf World) ---------------- */
// KZ.levels.attach({ game:'laser', code:'#edCode', load:'#edLoad', where:'#edCode' })
// adds "Share online" and "Friends' levels" buttons next to the game's own share-code box.
function levelsAttach(o){
  const box = document.querySelector(o.code), loadBtn = document.querySelector(o.load); if (!box || !loadBtn || box.dataset.kzLv) return;
  box.dataset.kzLv = 1;
  const row = document.createElement('div'); row.className = 'kz-lvrow';
  row.innerHTML = `<button type="button" class="kz-btn" data-a="share">🌍 Share online</button><button type="button" class="kz-btn" data-a="browse">📂 Friends' levels</button>`;
  box.insertAdjacentElement('afterend', row);
  row.querySelector('[data-a=share]').onclick = async () => {
    const code = box.value.trim();
    if (!code) { toast('First finish your level to get its code.'); return; }
    if (!online()) { toast('Log in to your online account first (☁️ on the home page).'); return; }
    const title = prompt('Give your level a name:', 'My level'); if (title === null) return;
    try { const r = await rpc('kz_level_share', { p_game:o.game, p_title:title, p_code:code }); toast(r.again ? 'Already shared! 👍' : 'Shared with your friends! 🌍', 'Everyone else can see it after the arcade owner checks it.'); }
    catch(e){ toast(e.message); }
  };
  row.querySelector('[data-a=browse]').onclick = () => levelBrowser(o.game, code => { box.value = code; loadBtn.click(); });
}
async function levelBrowser(game, use){
  const p = document.createElement('div'); p.className = 'kz-panel';
  p.innerHTML = `<div class="kz-box"><div class="kz-row" style="justify-content:space-between;align-items:center"><h3>📂 Shared levels</h3><button class="kz-btn" data-x>Close</button></div>
    <div class="kz-row" id="kzLt"><button class="kz-btn" data-k="friends">👥 Friends</button><button class="kz-btn" data-k="all">🌍 Everyone</button><button class="kz-btn" data-k="mine">⭐ Mine</button></div><div id="kzLl" style="margin-top:8px">Loading…</div></div>`;
  document.body.appendChild(p); p.onclick = e => { if (e.target === p || e.target.dataset.x !== undefined) p.remove(); };
  const L = p.querySelector('#kzLl');
  if (!online()) { L.innerHTML = '<p>Log in to your online account (☁️ on the home page) to see your friends\' levels.</p>'; return; }
  let kind = 'friends';
  async function draw(){
    p.querySelectorAll('#kzLt [data-k]').forEach(b => b.style.borderColor = b.dataset.k === kind ? '#3ef0ff' : '');
    L.textContent = 'Loading…';
    let list; try { list = await rpc('kz_level_list', { p_game:game, p_kind:kind }); } catch(e){ L.textContent = e.message; return; }
    L.innerHTML = list.length ? list.map(l => `<div class="kz-n kz-lv"><div><b>${esc(l.title)}</b><small>${esc(l.who.avatar)} ${esc(l.who.name)} · ▶ ${l.plays} · ⭐ ${l.stars}${l.mine && !l.public ? ' · 👀 friends only' : ''}</small></div>
      <div class="kz-row">${l.mine ? `<button class="kz-btn" data-del="${l.id}">🗑️</button>` : `<button class="kz-btn" data-star="${l.id}">${l.starred ? '⭐' : '☆'}</button>`}<button class="kz-btn" data-play="${l.id}" style="border-color:#5cf2b4">▶ Play</button></div></div>`).join('')
      : `<p>${kind === 'mine' ? 'You have not shared a level yet. Finish one, then press 🌍 Share online.' : 'No levels here yet. Ask a friend to share one!'}</p>`;
    L.querySelectorAll('[data-play]').forEach(b => b.onclick = async () => { try { const r = await rpc('kz_level_get', { p_id:b.dataset.play }); p.remove(); use(r.code); toast('▶ ' + r.title, 'by ' + r.who.name); } catch(e){ toast(e.message); } });
    L.querySelectorAll('[data-star]').forEach(b => b.onclick = async () => { try { await rpc('kz_level_star', { p_id:b.dataset.star }); draw(); } catch(e){ toast(e.message); } });
    L.querySelectorAll('[data-del]').forEach(b => b.onclick = async () => { if (!confirm('Delete this shared level?')) return; try { await rpc('kz_level_delete', { p_id:b.dataset.del }); draw(); } catch(e){ toast(e.message); } });
  }
  p.querySelectorAll('#kzLt [data-k]').forEach(b => b.onclick = () => { kind = b.dataset.k; draw(); });
  draw();
}

/* ---------------- little celebrations (they respect "reduce motion") ---------------- */
const calm = () => matchMedia('(prefers-reduced-motion: reduce)').matches;
function confetti(){
  if (calm()) return;
  const cv = document.createElement('canvas'); cv.className = 'kz-confetti'; document.body.appendChild(cv);
  const x = cv.getContext('2d'), W = cv.width = innerWidth, Hh = cv.height = innerHeight, cols = ['#3ef0ff','#ff3d9a','#ffd23f','#5cf2b4','#b98bff'];
  const P = Array.from({ length:110 }, () => ({ x:W/2 + (Math.random()-.5)*80, y:Hh*.35, vx:(Math.random()-.5)*14, vy:-Math.random()*13-4, r:Math.random()*6.3, c:cols[Math.random()*5|0], s:5+Math.random()*6 }));
  let f = 0; (function step(){ x.clearRect(0, 0, W, Hh);
    for (const q of P) { q.vy += .35; q.vx *= .99; q.x += q.vx; q.y += q.vy; q.r += .2; x.save(); x.translate(q.x, q.y); x.rotate(q.r); x.fillStyle = q.c; x.fillRect(-q.s/2, -q.s/4, q.s, q.s/2); x.restore(); }
    if (++f < 110) requestAnimationFrame(step); else cv.remove(); })();
}
let lastCoins = null;
function coinFly(from, n){
  const chip = document.getElementById('kzCoins'); if (!chip || calm()) return;
  const r = chip.getBoundingClientRect();
  for (let i = 0; i < Math.min(8, n); i++) {
    const c = document.createElement('div'); c.className = 'kz-coinfly'; c.textContent = '🪙';
    const sx = from ? from.x : innerWidth/2, sy = from ? from.y : innerHeight/2;
    c.style.left = sx + 'px'; c.style.top = sy + 'px'; document.body.appendChild(c);
    setTimeout(() => { c.style.transform = `translate(${r.left + r.width/2 - sx}px,${r.top + r.height/2 - sy}px) scale(.6)`; c.style.opacity = '.2'; }, 30 + i*70);
    setTimeout(() => c.remove(), 900 + i*70);
  }
}
function checkBadges(){
  const got = badges().filter(b => b.got), ids = got.map(b => b.id).join(',');
  const seen = get(H+'badgesSeen', null);
  if (seen === null) { set(H+'badgesSeen', ids); return; }
  const fresh = got.filter(b => !seen.split(',').includes(b.id));
  if (fresh.length) { set(H+'badgesSeen', ids); confetti(); toast(`${fresh[0].em} New badge: ${fresh[0].name}!`, '+20 🪙'); }
}

/* ---------------- look: styles, toast, home strip, bell, theme, seasonal decor ---------------- */
const css = `
.kz-toast{position:fixed;z-index:99999;left:50%;top:calc(14px + env(safe-area-inset-top,0px));transform:translate(-50%,-20px);opacity:0;transition:.35s;background:#1c1550;color:#fff;border:2px solid #ffd23f;border-radius:16px;padding:10px 16px;font:700 15px/1.35 system-ui,sans-serif;text-align:center;box-shadow:0 10px 30px rgba(0,0,0,.5);pointer-events:none;max-width:calc(100% - 24px)}
.kz-toast.on{opacity:1;transform:translate(-50%,0)}.kz-toast small{display:block;opacity:.8;font-weight:600}
.kz-strip{display:flex;flex-wrap:wrap;gap:8px;justify-content:center;align-items:stretch;margin:10px auto 0;max-width:980px}
.kz-tier{display:inline-flex;align-items:center;font-size:10px;font-weight:900;letter-spacing:.06em;border-radius:999px;padding:1px 7px;margin-left:6px;vertical-align:middle;white-space:nowrap;line-height:1.5;font-family:system-ui,sans-serif;text-shadow:none}
.kz-tier-pro{background:linear-gradient(90deg,#7ad8ff,#b98bff);color:#0a0620}
.kz-tier-premium{background:linear-gradient(90deg,#ffd23f,#ff9a3d,#fff3b0,#ffd23f);background-size:300% 100%;color:#1a1000;animation:kzShine 4s linear infinite}
.kz-founder{background:#1a1030;color:#ffd23f;border:1px solid #ffd23f}
.kz-glow-pro{text-shadow:0 0 8px #b98bffcc}.kz-glow-premium{text-shadow:0 0 10px #ffd23fdd,0 0 2px #fff}
@keyframes kzShine{to{background-position:-300% 0}}
@media (prefers-reduced-motion: reduce){.kz-tier-premium{animation:none}}
.kz-chip{display:flex;align-items:center;gap:6px;background:#151036;border:1px solid #2c2468;border-radius:12px;padding:6px 12px;color:#ecebff;text-decoration:none;font-weight:700;font-size:14px;cursor:pointer}
.kz-pet{font-size:18px;padding:3px 10px;animation:kzPetIdle 2.4s ease-in-out infinite}.kz-pet.hop{animation:kzPetHop .6s ease}
@keyframes kzPetIdle{0%,100%{transform:translateY(0)}50%{transform:translateY(-2px)}}@keyframes kzPetHop{0%,100%{transform:translateY(0) rotate(0)}40%{transform:translateY(-14px) rotate(-12deg)}70%{transform:translateY(0) rotate(8deg)}}
@media (prefers-reduced-motion: reduce){.kz-pet,.kz-pet.hop{animation:none}}
button.kz-chip{font:700 14px system-ui,sans-serif}
.kz-chip:hover{border-color:#3ef0ff}.kz-chip b{color:#ffd23f}
.kz-chal{flex:1 1 320px;min-width:0}.kz-chal .t{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.kz-chal.done{border-color:#5cf2b4}
.kz-dot{background:#ff3d9a;color:#fff;border-radius:99px;padding:0 7px;font-size:12px;min-width:20px;text-align:center}
.kz-panel{position:fixed;inset:0;z-index:99990;background:rgba(5,4,26,.6);display:grid;place-items:start center;padding:70px 12px 12px}
.kz-box{width:min(460px,100%);max-height:calc(100dvh - 90px);overflow:auto;background:#151036;border:1px solid #2c2468;border-radius:18px;padding:14px;color:#ecebff;font:15px/1.45 system-ui,sans-serif}
.kz-box h3{margin:4px 0 10px;font-size:18px}.kz-n{padding:8px 10px;border-radius:10px;background:#1d1648;margin:6px 0}.kz-n.new{border-left:3px solid #ff3d9a}
.kz-n time{display:block;font-size:12px;opacity:.6}.kz-row{display:flex;gap:6px;flex-wrap:wrap}.kz-msgs button,.kz-btn{border:1px solid #2c2468;background:#221a5a;color:#ecebff;border-radius:10px;padding:6px 10px;font:600 14px system-ui,sans-serif;cursor:pointer;text-decoration:none;display:inline-block}
.kz-msgs button:hover,.kz-btn:hover{border-color:#3ef0ff}.kz-err{color:#ff7a8a;font-weight:700}
.kz-limit{position:fixed;inset:0;z-index:99995;background:rgba(5,4,26,.92);display:grid;place-items:center;color:#fff;text-align:center;font:16px/1.5 system-ui,sans-serif}
.kz-limit .kz-card{max-width:380px;padding:24px}.kz-limit input{margin:8px 0;padding:8px;border-radius:8px;border:1px solid #444;background:#111;color:#fff;font-size:18px;width:140px;text-align:center}
.kz-decor{position:fixed;inset:0;pointer-events:none;z-index:0}
.kz-confetti{position:fixed;inset:0;pointer-events:none;z-index:99998}
.kz-coinfly{position:fixed;z-index:99997;font-size:22px;pointer-events:none;transition:transform .75s cubic-bezier(.5,-.3,.7,1),opacity .75s;margin:-11px 0 0 -11px}
.kz-lvrow{display:flex;gap:8px;flex-wrap:wrap;margin:8px 0}
.kz-lv{display:flex;justify-content:space-between;align-items:center;gap:8px}.kz-lv small{display:block;opacity:.7}
.kz-chal-row{display:flex;gap:6px;flex-wrap:wrap;align-items:center}
@media (max-width:600px){.kz-toast{top:auto;bottom:calc(84px + env(safe-area-inset-bottom,0px));transform:translate(-50%,20px)}.kz-toast.on{transform:translate(-50%,0)}}.kz-banner{margin:8px auto 0;max-width:980px;text-align:center;font-weight:700;padding:6px 12px;border-radius:12px;background:linear-gradient(90deg,rgba(62,240,255,.12),rgba(255,61,154,.12));border:1px solid #2c2468}
`;
const st = document.createElement('style'); st.textContent = css; (document.head || document.documentElement).appendChild(st);
let toastT;
function toast(t, sub){
  let el = document.querySelector('.kz-toast'); if (!el) { el = document.createElement('div'); el.className = 'kz-toast'; document.body.appendChild(el); }
  el.innerHTML = esc(t) + (sub ? `<small>${esc(sub)}</small>` : ''); el.classList.add('on'); clearTimeout(toastT); toastT = setTimeout(() => el.classList.remove('on'), 3500);
}
function strip(){
  if (!IS_HOME) return;
  let s = document.getElementById('kzStrip');
  if (!s) { s = document.createElement('div'); s.id = 'kzStrip'; s.className = 'kz-strip'; const a = document.getElementById('acct'); a.parentNode.insertBefore(s, a.nextSibling); }
  const c = coins(), ch = challenge(), L = dailyLog(), done = !!L[today()], d = days()[today()] || {}, B = baseline();
  const prog = !done && ch.prog ? ` <span style="opacity:.7">(${ch.prog(counts(), B, d)})</span>` : '';
  if (lastCoins !== null && c.coins > lastCoins) coinFly(null, Math.ceil((c.coins - lastCoins) / 10));
  lastCoins = c.coins;
  s.innerHTML = `<a class="kz-chip" id="kzCoins" href="profile/" title="Coins and shop">🪙 <b>${c.coins}</b></a>
    <a class="kz-chip" href="profile/" title="Daily streak">🔥 <b>${streak()}</b></a>
    <a class="kz-chip kz-chal ${done ? 'done' : ''}" ${ch.href && !done ? `href="${ch.href}"` : 'href="profile/"'}><span>${done ? '✅' : '🎯'}</span><span class="t">${done ? 'Daily challenge done! Come back tomorrow' : 'Today: ' + esc(ch.text)}${prog}</span></a>
    ${petOf(equip().pet) ? `<span class="kz-chip kz-pet" id="kzPet" title="Your pet">${petOf(equip().pet)}</span>` : ''}<span class="kz-chip" id="kzBell" title="Notifications">🔔 <span class="kz-dot" id="kzDot" ${notes.unread ? '' : 'hidden'}>${notes.unread}</span></span>
    <button class="kz-chip" id="kzRep" type="button" title="Report a bug or send an idea to Kuzey">🐞 <span class="kz-wide">Report</span></button><a class="kz-chip kz-wide" href="profile/">👤 Profile</a><a class="kz-chip kz-wide" href="leaderboards/">🏆 Leaderboards</a><a class="kz-chip kz-wide" href="gallery/">🎨 Gallery</a>${isAdmin ? '<a class="kz-chip" href="stats/" style="border-color:#ffd23f">📊 Admin</a>' : ''}`;
  s.querySelector('#kzBell').onclick = openBell;
  s.querySelector('#kzRep').onclick = () => openReport('bug');
  const pt = s.querySelector('#kzPet'); if (pt) pt.onclick = () => { pt.classList.remove('hop'); void pt.offsetWidth; pt.classList.add('hop'); };
}
function bell(){ const d = document.getElementById('kzDot'); if (d) { d.textContent = notes.unread; d.hidden = !notes.unread; } }
async function openBell(){
  const p = document.createElement('div'); p.className = 'kz-panel';
  p.innerHTML = `<div class="kz-box"><div class="kz-row" style="justify-content:space-between;align-items:center"><h3>🔔 Notifications</h3><button class="kz-btn" data-x>Close</button></div><div id="kzN">Loading…</div>
    ${isKuzey() ? '<h3>📨 Bug reports &amp; ideas</h3><div id="kzR"></div>' : ''}
    <h3>⚔️ Challenge a friend</h3><div id="kzC">Loading…</div>
    <h3>💬 Send a friend a message</h3><div id="kzF">Loading…</div></div>`;
  document.body.appendChild(p); p.onclick = e => { if (e.target === p || e.target.dataset.x !== undefined) p.remove(); };
  const N = p.querySelector('#kzN'), F = p.querySelector('#kzF'), C = p.querySelector('#kzC'), R = p.querySelector('#kzR');
  if (R) reportInbox(R, false);
  N.addEventListener('click', e => { if (e.target.closest('[data-reports]') && R) R.scrollIntoView({ behavior:'smooth', block:'start' }); });
  if (!online()) { N.innerHTML = '<p>Log in to your online account (☁️) to get notifications and messages from friends.</p>'; F.innerHTML = ''; C.innerHTML = ''; return; }
  try { notes = await rpc('kz_notes_get'); } catch(e){ N.textContent = e.message; }
  N.innerHTML = notes.notes.length ? notes.notes.map(n => `<div class="kz-n ${n.read ? '' : 'new'}">${noteText(n)}${n.kind === 'msg' ? `<div class="kz-row kz-msgs" style="margin-top:6px">${[1,6,2,4].map(i => `<button data-to="${esc(n.data.by.username)}" data-c="${i}">${esc(MSGS[i])}</button>`).join('')}</div>` : ''}<time>${new Date(n.at).toLocaleString()}</time></div>`).join('') : '<p>Nothing new yet.</p>';
  rpc('kz_notes_read').then(() => { notes.unread = 0; bell(); }).catch(() => {});
  const fl = await friends().catch(() => []);
  F.innerHTML = fl.length ? `<select id="kzTo" class="kz-btn">${fl.map(f => `<option value="${esc(f.username)}">${esc(f.avatar)} ${esc(f.name)}</option>`).join('')}</select><div class="kz-row kz-msgs" style="margin-top:8px">${MSGS.map((m, i) => `<button data-c="${i}">${esc(m)}</button>`).join('')}</div><p id="kzMe" class="kz-err"></p>`
    : '<p>Add friends with the 👥 button on the home page, then you can send them messages.</p>';
  const cg = challengeable();
  C.innerHTML = !fl.length ? '<p>Add friends first, then you can challenge them.</p>' : !cg.length ? '<p>Play a game this week (while online) to get a score you can challenge friends with.</p>'
    : `<div class="kz-chal-row"><select id="kzCf" class="kz-btn">${fl.map(f => `<option value="${esc(f.username)}">${esc(f.avatar)} ${esc(f.name)}</option>`).join('')}</select>
       <select id="kzCg" class="kz-btn">${cg.map(g => `<option value="${g}">${esc(GAMES[g])}</option>`).join('')}</select><button class="kz-btn" id="kzCgo" style="border-color:#ff3d9a">⚔️ Send</button></div>
       <p style="font-size:13px;opacity:.75;margin:6px 0 0">They have to beat your best score this week. You'll get a note when they do.</p><div id="kzCl"></div>`;
  const go = p.querySelector('#kzCgo');
  if (go) go.onclick = async () => { try { const r = await sendChallenge(p.querySelector('#kzCf').value, p.querySelector('#kzCg').value); toast('⚔️ Challenge sent!', 'Score to beat: ' + r.score); } catch(e){ toast(e.message); } };
  challenges().then(list => { const el = p.querySelector('#kzCl'); if (!el || !list.length) return;
    el.innerHTML = list.slice(0, 6).map(c => `<div class="kz-n">${c.mine ? 'You → ' : '⚔️ '}${esc(c.who.avatar)} <b>${esc(c.who.name)}</b>${c.mine ? '' : ' → you'}: ${esc(GAMES[c.game] || c.game)} <b>${c.score}</b> ${c.status === 'won' ? `· beaten with ${c.beaten} ✅` : '· open'}</div>`).join(''); }).catch(() => {});
  p.querySelectorAll('.kz-msgs button').forEach(b => b.onclick = async () => {
    const to = b.dataset.to || (p.querySelector('#kzTo') || {}).value; if (!to) return;
    try { await sendMsg(to, +b.dataset.c); toast('Sent! ' + MSGS[+b.dataset.c]); } catch(e){ const m = p.querySelector('#kzMe'); if (m) m.textContent = e.message; else toast(e.message); }
  });
}
function applyTheme(){
  if (!IS_HOME) return; const E = equip(), it = SHOP.find(s => s.id === E.theme);
  document.body.style.background = it ? it.bg + ' fixed, #05041a' : '';
}
function decor(){
  const s = season(); if (!IS_HOME || !s) return;
  const a = document.getElementById('kzStrip');
  if (a && !document.getElementById('kzBanner') && get(H+'bannerX', '') !== s.id) { const b = document.createElement('div'); b.id = 'kzBanner'; b.className = 'kz-banner'; b.innerHTML = `${s.em} <b>${esc(s.name)}</b> is on! Special items in the <a href="profile/" style="color:#3ef0ff">shop</a> and an event badge. <button class="kz-chip" style="padding:2px 10px;display:inline-flex" aria-label="Close">✕</button>`; a.parentNode.insertBefore(b, a.nextSibling);
    b.querySelector('button').onclick = () => { set(H+'bannerX', s.id); b.remove(); }; }
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  const cv = document.createElement('canvas'); cv.className = 'kz-decor'; document.body.prepend(cv); const x = cv.getContext('2d');
  let W, Hh; const fit = () => { W = cv.width = innerWidth; Hh = cv.height = innerHeight; }; fit(); addEventListener('resize', fit);
  const glyph = { snow:'❄', bats:'🦇', balloons:'🎈', stars:'✦', sun:'☀' }[s.decor];
  const small = innerWidth < 600;
  const P = Array.from({ length: (s.decor === 'snow' ? 34 : 14) / (small ? 2.5 : 1) | 0 }, () => ({ x:Math.random()*innerWidth, y:Math.random()*innerHeight, v:.3+Math.random()*1.2, s:10+Math.random()*16, w:Math.random()*6 }));
  (function f(t){ x.clearRect(0, 0, W, Hh); x.globalAlpha = small ? .22 : .3;
    for (const p of P) { if (s.decor === 'balloons' || s.decor === 'sun') { p.y -= p.v*.6; if (p.y < -30) { p.y = Hh + 20; p.x = Math.random()*W; } } else { p.y += p.v*(s.decor === 'bats' ? .5 : 1); if (p.y > Hh + 20) { p.y = -20; p.x = Math.random()*W; } }
      const dx = Math.sin(t/900 + p.w)*(s.decor === 'bats' ? 30 : 12); x.font = p.s + 'px system-ui'; x.fillStyle = s.decor === 'stars' ? '#f6e7a8' : '#fff'; x.fillText(glyph, p.x + dx, p.y); }
    requestAnimationFrame(f); })(0);
}
function refresh(){ strip(); }

/* ---------------- start ---------------- */
window.KZ = { BASE, GAMES, SHOP, MSGS, petOf, rarity, tierLocked, TIER_RANK, PERKS, has, member, tier:myTier, tierBadge, nameClass, freeForNow, fetchMember, rpc, online, acct, counts, coins, buy, wear, equip, owned, frameCss, titleOf, badges, streak, challenge, dailyLog,
  days, bank, time, season, badgesEvents, share, sendMsg, friends, parent, pinHash, usedToday, limitToday, toast, esc, today, pushCard, noteText, notes:() => notes,
  report:openReport, sendReport, REPLIES, seasonState, seasonNow, claimTier, rewards, boss, friendsNow, sendChallenge, challenges, challengeable, confetti, coinFly, openBell,
  levels:{ attach:levelsAttach, browse:levelBrowser } };
function tick(){ if (!document.hidden) { touch(15); checkDaily(); checkLimit(); checkBadges(); if (IS_HOME) refresh(); } }
function startHub(){
  baseline(); markEvent(); const s = streak(); if (s > get(H+'beststreak', 0)) set(H+'beststreak', s);
  touch(1); checkDaily(); checkLimit(); strip(); applyTheme(); decor();
  setInterval(tick, 15000);
  announce();
  checkBadges(); seasonState();
  // the three level makers get "Share online" and "Friends' levels" buttons next to their share-code box
  const LV = { laser:['#edCode','#edLoad'], pixelpeaks:['#mkCode','#mkLoad'], minigolf:['#edCodeTx','#edLoadB'] }[GAME_HERE];
  if (LV) levelsAttach({ game:GAME_HERE, code:LV[0], load:LV[1] });
  setTimeout(() => { pushScores(); pushCard(false); pollNotes(); checkAdmin(); fetchMember(); fetchBonus(); fetchRewards(); heartbeat(); if (online()) friends().catch(() => {}); }, 2500);
  setInterval(() => { pushScores(); pushCard(false); fetchBonus(); fetchRewards(); fetchMember(); }, 120000);
  setInterval(heartbeat, 60000);
  if (IS_HOME) setInterval(announce, 120000);
  if (IS_HOME) setInterval(pollNotes, 30000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) { checkDaily(); checkLimit(); if (IS_HOME) { refresh(); pollNotes(); } } });
  if (/[?&]report=1/.test(location.search)) { const f = new URLSearchParams(location.search).get('from'); setTimeout(() => openReport('bug', f), 300); }
  dispatchEvent(new Event('kz-ready'));
}
if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', startHub); else startHub();
})();
