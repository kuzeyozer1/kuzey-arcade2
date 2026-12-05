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
const GAMES = {bandit:'Pine Lake Bandit',bastion:'Bastion Defense',beatblaster:'Beat Blaster',bonjourparis:'Bonjour Paris',cardquest:'Card Quest',
  castlesiege:'Castle Siege',crypt:'Crypt Crawler',dodger:'Space Dodger',farm:'Little Farmstead',galaxyguardian:'Galaxy Guardian',gearworks:'Gear Works',
  gemcascade:'Gem Cascade',goalrush:'Goal Rush',kuzeytown:'Kuzey World',laser:'Laser Labyrinth',minigolf:'Mini Golf World',monstersurvivors:'Monster Survivors',
  neonswarm:'Neon Swarm',ninjarun:'Ninja Run',pinballplanet:'Pinball Planet',pixelpeaks:'Pixel Peaks',roborampart:'Robo Rampart',skyraiders:'Sky Raiders',
  'snake-arena':'Snake Arena Live',snake:'Neon Snake Rush',stack:'Tower Stack',starsiege:'Star Siege',tankcommander:'Tank Commander',temples:'Five Temples',
  turbotrails:'Turbo Trails',words:'Word Detective',craft:'Kuzey Craft',voidbridge:'Void Bridge',blockbreakout:'Block Breakout',giftrush:'Gift Rush'};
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
  kz_gallery_full:'Your gallery is full (40). Delete an old one first.', kz_not_found:'Not found, or it is not shared with you.', kz_not_admin:'This page is only for the arcade owner.' };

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
    toast(`✅ Daily challenge done! +${reward} 🪙`, `🔥 ${s} day streak`);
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
  // event-only items (can only be bought while the event is on)
  { id:'frame:frost', kind:'frame', name:'❄️ Frosty frame', price:100, css:'0 0 0 3px #e8f8ff, 0 0 18px #9fe3ff', event:'winter' },
  { id:'avatar:⛄', kind:'avatar', name:'⛄ avatar', em:'⛄', price:80, event:'winter' },
  { id:'avatar:🎃', kind:'avatar', name:'🎃 avatar', em:'🎃', price:80, event:'halloween' },
  { id:'frame:moon', kind:'frame', name:'🌙 Moonlight frame', price:100, css:'0 0 0 3px #f6e7a8, 0 0 18px #c9b6ff', event:'ramadan' },
  { id:'frame:festival', kind:'frame', name:'🎈 Festival frame', price:100, css:'0 0 0 3px #ff3d3d, 0 0 0 6px #fff', event:'april' },
  { id:'title:Summer Champ', kind:'title', name:'🌞 “Summer Champ”', price:100, event:'summer' },
];
const owned = () => get(H+'owned', []);
const equip = () => get(H+'equip', { frame:'', title:'', theme:'' });
function coins(){
  const c = counts(), B = bank(), L = dailyLog(), E = badgesEvents();
  const earned = c.trophies*10 + c.lessons*15 + c.disc*10 + c.chapters*3 + c.books*50 + B.playDays*5
    + Object.values(L).reduce((n, x) => n + (x.reward || 30), 0) + Object.keys(E).length*25 + badges().filter(b => b.got).length*20 + get(H+'bonus', 0);
  const spent = owned().reduce((n, id) => n + ((SHOP.find(s => s.id === id) || {}).price || 0), 0);
  return { earned, spent, coins: Math.max(0, earned - spent) };
}
function buy(id){
  const it = SHOP.find(s => s.id === id); if (!it) throw new Error('No such item.');
  if (owned().includes(id)) return;
  const s = season(); if (it.event && (!s || s.kind !== it.event)) throw new Error('This item is only in the shop during its event.');
  if (coins().coins < it.price) throw new Error('Not enough coins yet. Keep playing!');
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
  const card = { frame:E.frame, title:titleOf(E.title), streak:streak(), coins:coins().coins,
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
  return esc(n.kind);
}
async function sendMsg(to, code){
  await rpc('kz_msg_send', { p_to:to, p_code:code });
  const D = days(), t = today(); (D[t] || (D[t] = { pages:{}, sec:{} })).msg = 1; set(H+'days', D); checkDaily();
}
async function friends(){ const all = await rpc('kz_people', { p_search:'' }); const f = all.filter(p => p.rel === 'friend'); set(H+'friends', f.length); return f; }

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

/* ---------------- look: styles, toast, home strip, bell, theme, seasonal decor ---------------- */
const css = `
.kz-toast{position:fixed;z-index:99999;left:50%;top:calc(14px + env(safe-area-inset-top,0px));transform:translate(-50%,-20px);opacity:0;transition:.35s;background:#1c1550;color:#fff;border:2px solid #ffd23f;border-radius:16px;padding:10px 16px;font:700 15px/1.35 system-ui,sans-serif;text-align:center;box-shadow:0 10px 30px rgba(0,0,0,.5);pointer-events:none;max-width:calc(100% - 24px)}
.kz-toast.on{opacity:1;transform:translate(-50%,0)}.kz-toast small{display:block;opacity:.8;font-weight:600}
.kz-strip{display:flex;flex-wrap:wrap;gap:8px;justify-content:center;align-items:stretch;margin:10px auto 0;max-width:980px}
.kz-chip{display:flex;align-items:center;gap:6px;background:#151036;border:1px solid #2c2468;border-radius:12px;padding:6px 12px;color:#ecebff;text-decoration:none;font-weight:700;font-size:14px;cursor:pointer}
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
.kz-decor{position:fixed;inset:0;pointer-events:none;z-index:0}.kz-banner{margin:8px auto 0;max-width:980px;text-align:center;font-weight:700;padding:6px 12px;border-radius:12px;background:linear-gradient(90deg,rgba(62,240,255,.12),rgba(255,61,154,.12));border:1px solid #2c2468}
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
  s.innerHTML = `<a class="kz-chip" href="profile/" title="Coins and shop">🪙 <b>${c.coins}</b></a>
    <a class="kz-chip" href="profile/" title="Daily streak">🔥 <b>${streak()}</b></a>
    <a class="kz-chip kz-chal ${done ? 'done' : ''}" ${ch.href && !done ? `href="${ch.href}"` : 'href="profile/"'}><span>${done ? '✅' : '🎯'}</span><span class="t">${done ? 'Daily challenge done! Come back tomorrow' : 'Today: ' + esc(ch.text)}${prog}</span></a>
    <span class="kz-chip" id="kzBell" title="Notifications">🔔 <span class="kz-dot" id="kzDot" ${notes.unread ? '' : 'hidden'}>${notes.unread}</span></span>
    <a class="kz-chip" href="profile/">👤 Profile</a><a class="kz-chip" href="leaderboards/">🏆 Leaderboards</a><a class="kz-chip" href="gallery/">🎨 Gallery</a>${isAdmin ? '<a class="kz-chip" href="stats/" style="border-color:#ffd23f">📊 Admin</a>' : ''}`;
  s.querySelector('#kzBell').onclick = openBell;
}
function bell(){ const d = document.getElementById('kzDot'); if (d) { d.textContent = notes.unread; d.hidden = !notes.unread; } }
async function openBell(){
  const p = document.createElement('div'); p.className = 'kz-panel';
  p.innerHTML = `<div class="kz-box"><div class="kz-row" style="justify-content:space-between;align-items:center"><h3>🔔 Notifications</h3><button class="kz-btn" data-x>Close</button></div><div id="kzN">Loading…</div>
    <h3>💬 Send a friend a message</h3><div id="kzF">Loading…</div></div>`;
  document.body.appendChild(p); p.onclick = e => { if (e.target === p || e.target.dataset.x !== undefined) p.remove(); };
  const N = p.querySelector('#kzN'), F = p.querySelector('#kzF');
  if (!online()) { N.innerHTML = '<p>Log in to your online account (☁️) to get notifications and messages from friends.</p>'; F.innerHTML = ''; return; }
  try { notes = await rpc('kz_notes_get'); } catch(e){ N.textContent = e.message; }
  N.innerHTML = notes.notes.length ? notes.notes.map(n => `<div class="kz-n ${n.read ? '' : 'new'}">${noteText(n)}${n.kind === 'msg' ? `<div class="kz-row kz-msgs" style="margin-top:6px">${[1,6,2,4].map(i => `<button data-to="${esc(n.data.by.username)}" data-c="${i}">${esc(MSGS[i])}</button>`).join('')}</div>` : ''}<time>${new Date(n.at).toLocaleString()}</time></div>`).join('') : '<p>Nothing new yet.</p>';
  rpc('kz_notes_read').then(() => { notes.unread = 0; bell(); }).catch(() => {});
  const fl = await friends().catch(() => []);
  F.innerHTML = fl.length ? `<select id="kzTo" class="kz-btn">${fl.map(f => `<option value="${esc(f.username)}">${esc(f.avatar)} ${esc(f.name)}</option>`).join('')}</select><div class="kz-row kz-msgs" style="margin-top:8px">${MSGS.map((m, i) => `<button data-c="${i}">${esc(m)}</button>`).join('')}</div><p id="kzMe" class="kz-err"></p>`
    : '<p>Add friends with the 👥 button on the home page, then you can send them messages.</p>';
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
  const a = document.getElementById('kzStrip'); if (a && !document.getElementById('kzBanner')) { const b = document.createElement('div'); b.id = 'kzBanner'; b.className = 'kz-banner'; b.innerHTML = `${s.em} <b>${esc(s.name)}</b> is on! Special items in the <a href="profile/" style="color:#3ef0ff">shop</a> and an event badge. ${s.em}`; a.parentNode.insertBefore(b, a.nextSibling); }
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  const cv = document.createElement('canvas'); cv.className = 'kz-decor'; document.body.prepend(cv); const x = cv.getContext('2d');
  let W, Hh; const fit = () => { W = cv.width = innerWidth; Hh = cv.height = innerHeight; }; fit(); addEventListener('resize', fit);
  const glyph = { snow:'❄', bats:'🦇', balloons:'🎈', stars:'✦', sun:'☀' }[s.decor];
  const P = Array.from({ length: s.decor === 'snow' ? 34 : 14 }, () => ({ x:Math.random()*innerWidth, y:Math.random()*innerHeight, v:.3+Math.random()*1.2, s:10+Math.random()*16, w:Math.random()*6 }));
  (function f(t){ x.clearRect(0, 0, W, Hh); x.globalAlpha = .4;
    for (const p of P) { if (s.decor === 'balloons' || s.decor === 'sun') { p.y -= p.v*.6; if (p.y < -30) { p.y = Hh + 20; p.x = Math.random()*W; } } else { p.y += p.v*(s.decor === 'bats' ? .5 : 1); if (p.y > Hh + 20) { p.y = -20; p.x = Math.random()*W; } }
      const dx = Math.sin(t/900 + p.w)*(s.decor === 'bats' ? 30 : 12); x.font = p.s + 'px system-ui'; x.fillStyle = s.decor === 'stars' ? '#f6e7a8' : '#fff'; x.fillText(glyph, p.x + dx, p.y); }
    requestAnimationFrame(f); })(0);
}
function refresh(){ strip(); }

/* ---------------- start ---------------- */
window.KZ = { BASE, GAMES, SHOP, MSGS, rpc, online, acct, counts, coins, buy, wear, equip, owned, frameCss, titleOf, badges, streak, challenge, dailyLog,
  days, bank, time, season, badgesEvents, share, sendMsg, friends, parent, pinHash, usedToday, limitToday, toast, esc, today, pushCard, noteText, notes:() => notes };
function tick(){ if (!document.hidden) { touch(15); checkDaily(); checkLimit(); if (IS_HOME) refresh(); } }
function startHub(){
  baseline(); markEvent(); const s = streak(); if (s > get(H+'beststreak', 0)) set(H+'beststreak', s);
  touch(1); checkDaily(); checkLimit(); strip(); applyTheme(); decor();
  setInterval(tick, 15000);
  announce();
  setTimeout(() => { pushScores(); pushCard(false); pollNotes(); checkAdmin(); fetchBonus(); if (online()) friends().catch(() => {}); }, 2500);
  setInterval(() => { pushScores(); pushCard(false); fetchBonus(); }, 120000);
  if (IS_HOME) setInterval(announce, 120000);
  if (IS_HOME) setInterval(pollNotes, 30000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) { checkDaily(); checkLimit(); if (IS_HOME) { refresh(); pollNotes(); } } });
  dispatchEvent(new Event('kz-ready'));
}
if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', startHub); else startHub();
})();
