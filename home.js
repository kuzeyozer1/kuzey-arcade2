/* Kuzey Arcade home page extras: the featured banner (Community Boss, game of the week, season pass, events),
   "friends playing now", the season pass panel and the tab bar for phones. Uses window.KZ from hub.js. */
(function(){
'use strict';
const $ = s => document.querySelector(s);
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
const tr = () => { try { return JSON.parse(localStorage.getItem('kuzey:lang')) === 'tr'; } catch(e){ return false; } };

/* a friend's face: their drawn character if they made one, else their emoji */
function face(p, size = 34){
  const look = p && p.look && window.KZLOOK ? KZLOOK.draw(KZLOOK.normalize(p.look)) : '';
  return `<span class="hm-face" style="width:${size}px;height:${size}px;border-color:${esc(p.color || '#3ef0ff')};font-size:${size*.58}px" title="${esc(p.name)}">${look || esc(p.avatar || '🦊')}</span>`;
}
function weekKey(d = new Date()){ const t = new Date(d); t.setDate(t.getDate() - ((t.getDay() + 6) % 7)); return t.toISOString().slice(0, 10); }
function hash(s){ let h = 2166136261; for (const ch of s) { h ^= ch.charCodeAt(0); h = Math.imul(h, 16777619); } return h >>> 0; }

/* ---------------- featured banner ---------------- */
let slides = [], at = 0, timer = null, bossData = null;
function gameOfWeek(){
  const cards = window.KZ_MEGA || [...document.querySelectorAll('#mega a.game')]; if (!cards.length) return null; // KZ_MEGA keeps the order even when some are favourites
  const a = cards[hash('gotw' + weekKey()) % cards.length];
  return { href:a.getAttribute('href'), title:a.querySelector('h2').textContent, text:a.querySelector('p').textContent.replace(/^(NEW|UPDATED|BIG UPDATE)!\s*/, ''),
    acc:getComputedStyle(a).getPropertyValue('--acc').trim() || '#3ef0ff', canvas:a.querySelector('canvas') };
}
function bossSlide(b){
  const pct = b.max_hp ? Math.max(0, b.hp / b.max_hp) : 0, K = window.KZ, on = K && K.online();
  const ends = new Date(b.ends + 'T00:00'), days = Math.max(0, Math.ceil((ends - Date.now()) / 864e5));
  return `<div class="hm-slide hm-boss" style="--acc:${esc(b.color)}">
    <div class="hm-art"><span class="hm-bossem ${b.beaten ? 'down' : ''}">${esc(b.em)}</span></div>
    <div class="hm-txt"><small class="hm-kick">⚔️ COMMUNITY BOSS · THIS WEEK</small><h2>${esc(b.name)}</h2>
      <div class="hm-hp" role="progressbar" aria-valuemin="0" aria-valuemax="${b.max_hp}" aria-valuenow="${b.hp}" aria-label="Boss health"><i style="width:${(pct*100).toFixed(1)}%"></i><span>${b.beaten ? 'BEATEN! 🎉' : `${b.hp} / ${b.max_hp} HP`}</span></div>
      <p>${b.beaten ? `Everyone who helped gets <b>60 🪙</b> and a badge. A new boss comes on Monday.` : `Every minute you play <b>any game</b> hits it. A new best score this week hits it for <b>25</b>. Beat it together for <b>60 🪙</b> and a badge!`}</p>
      <div class="hm-row">${b.top.map(t => face(t.who, 30)).join('')}<span class="hm-mute">${b.helpers} helper${b.helpers === 1 ? '' : 's'} · ${days} day${days === 1 ? '' : 's'} left${on ? ` · your hits: <b>${b.mine}</b>` : ''}</span></div>
      ${on ? '' : `<button class="hm-btn" data-act="login">☁️ Log in to join the fight</button>`}</div></div>`;
}
function gameSlide(g){
  return `<a class="hm-slide hm-game" href="${esc(g.href)}" style="--acc:${esc(g.acc)}">
    <div class="hm-art"><canvas width="320" height="180" id="hmCv" aria-hidden="true"></canvas></div>
    <div class="hm-txt"><small class="hm-kick">🌟 GAME OF THE WEEK</small><h2>${esc(g.title)}</h2><p>${esc(g.text)}</p><span class="hm-btn">▶ PLAY</span></div></a>`;
}
function seasonSlide(){
  const ss = KZ.seasonState(), S = ss.S, pct = ss.next ? (ss.xp - ss.tier*ss.TIER_XP) / ss.TIER_XP : 1, unclaimed = Array.from({ length:ss.tier }, (_, i) => i).filter(i => !ss.claimed.includes(i)).length;
  const days = Math.max(0, Math.ceil((S.ends - Date.now()) / 864e5));
  return `<div class="hm-slide hm-season" style="--acc:${S.color}">
    <div class="hm-art"><span class="hm-bossem">${S.em}</span></div>
    <div class="hm-txt"><small class="hm-kick">🎖️ SEASON PASS · ${days} DAY${days === 1 ? '' : 'S'} LEFT</small><h2>${esc(S.name)}</h2>
      <div class="hm-hp"><i style="width:${(pct*100).toFixed(1)}%"></i><span>Tier ${ss.tier} / ${ss.tiers.length}${ss.next ? ` · ${ss.xp} / ${ss.next} XP` : ' · MAX!'}</span></div>
      <p>Every coin you earn this month is season XP. Reach tier 10 for a frame you can only get this season.</p>
      <button class="hm-btn" data-act="season">${unclaimed ? `🎁 Claim ${unclaimed} reward${unclaimed > 1 ? 's' : ''}` : 'Open season pass'}</button></div></div>`;
}
function eventSlide(e){
  return `<a class="hm-slide hm-event" href="profile/"><div class="hm-art"><span class="hm-bossem">${esc(e.em)}</span></div>
    <div class="hm-txt"><small class="hm-kick">🎉 EVENT</small><h2>${esc(e.name)}</h2><p>Special items in the shop and an event badge, only while it lasts.</p><span class="hm-btn">🛍️ Open the shop</span></div></a>`;
}
function build(){
  const host = $('#hero'); if (!host || !window.KZ) return;
  const g = gameOfWeek(), e = KZ.season();
  slides = [];
  if (bossData && bossData.name) slides.push(() => bossSlide(bossData));
  if (g) slides.push(() => gameSlide(g));
  slides.push(seasonSlide);
  if (e) slides.push(() => eventSlide(e));
  if (at >= slides.length) at = 0;
  host.innerHTML = `<div class="hm-stage">${slides[at]()}</div>
    <div class="hm-dots">${slides.map((_, i) => `<button aria-label="Show item ${i+1}" class="${i === at ? 'on' : ''}" data-i="${i}"></button>`).join('')}</div>`;
  host.querySelectorAll('.hm-dots button').forEach(b => b.onclick = () => { at = +b.dataset.i; build(); restart(); });
  const act = host.querySelector('[data-act]');
  if (act) act.onclick = ev => { ev.preventDefault(); if (act.dataset.act === 'season') seasonPanel(); else if (window.KuzeyAccount) KuzeyAccount.cloud(); };
}
function restart(){ clearInterval(timer); if (!calm) timer = setInterval(() => { if (document.hidden || hoverHero) return; at = (at + 1) % slides.length; build(); }, 8000); }
let hoverHero = false;
// the game-of-the-week picture is the game card's own picture, drawn bigger
(function mirror(){
  const cv = document.getElementById('hmCv'), g = cv && gameOfWeek();
  if (cv && g && g.canvas) { const x = cv.getContext('2d'); x.imageSmoothingEnabled = false; x.drawImage(g.canvas, 0, 0, cv.width, cv.height); }
  setTimeout(mirror, 600);
})();
async function loadBoss(){ if (!window.KZ) return; const b = await KZ.boss(); if (b && b.name) { const first = !bossData; bossData = b; if (first || at === 0) build(); } }

/* ---------------- season pass panel ---------------- */
function seasonPanel(){
  const draw = () => {
    const ss = KZ.seasonState(), S = ss.S;
    return `<div class="kz-box hm-pass" style="--acc:${S.color}"><div class="kz-row" style="justify-content:space-between;align-items:center"><h3>${S.em} ${esc(S.name)} · Season pass</h3><button class="kz-btn" data-x>Close</button></div>
      <p style="margin:0 0 8px;opacity:.8">${ss.xp} XP earned this month. Every ${ss.TIER_XP} XP is a new tier.</p>
      <div class="hm-tiers">${ss.tiers.map((t, i) => { const got = i < ss.tier, done = ss.claimed.includes(i);
        const what = t.coins ? `+${t.coins} 🪙` : t.title ? `Title “${esc(S.title.slice(6))}”` : `${S.em} Season frame`;
        return `<div class="hm-tier ${got ? 'got' : ''} ${done ? 'done' : ''} ${t.frame ? 'big' : ''}"><b>${i+1}</b><span>${what}</span>${done ? '✅' : got ? `<button class="kz-btn" data-claim="${i}">Claim</button>` : `<small>${(i+1)*ss.TIER_XP} XP</small>`}</div>`; }).join('')}</div>
      <div class="hm-tier pro"><b>👑</b><span>Pro track: extra rewards every tier</span><small>Coming soon</small></div>
      <p style="font-size:13px;opacity:.7;margin:8px 0 0">Featured game this season: <a href="${S.featured}.html" style="color:#3ef0ff">${esc(KZ.GAMES[S.featured] || S.featured)}</a></p></div>`;
  };
  const p = document.createElement('div'); p.className = 'kz-panel'; p.innerHTML = draw(); document.body.appendChild(p);
  const bind = () => p.querySelectorAll('[data-claim]').forEach(b => b.onclick = () => { KZ.claimTier(+b.dataset.claim); p.innerHTML = draw(); bind(); build(); });
  p.onclick = e => { if (e.target === p || e.target.dataset.x !== undefined) p.remove(); };
  bind();
}

/* ---------------- friends playing now ---------------- */
async function friendsNow(){
  const host = $('#hmNow'); if (!host || !window.KZ) return;
  if (!KZ.online()) { host.hidden = true; return; }
  const list = await KZ.friendsNow();
  if (!list.length) { host.hidden = true; return; }
  host.hidden = false;
  host.innerHTML = `<span class="hm-live">● LIVE</span><span class="hm-lbl">Friends playing now</span>` + list.map(f => {
    const g = KZ.GAMES[f.game], where = g || (f.game === 'home' ? 'in the arcade' : f.game === 'reader' ? 'reading 📚' : 'online');
    return `<span class="hm-friend">${face(f.who, 32)}<span><b>${esc(f.who.name)}</b><small>${esc(where)}</small></span>${g ? `<a class="hm-mini" href="${esc(f.game)}.html">Join</a>` : ''}</span>`;
  }).join('');
}

/* ---------------- phone tab bar ---------------- */
function tabBar(){
  if ($('#hmTabs')) return;
  const n = document.createElement('nav'); n.id = 'hmTabs'; n.setAttribute('aria-label', 'Arcade');
  n.innerHTML = `<a href="#top" data-t="home"><span>🏠</span>Home</a><button data-t="mp"><span>🎮</span>Play together</button><button data-t="fr"><span>👥</span>Friends</button><a href="server/"><span>⛏️</span>Server</a><a href="leaderboards/"><span>🏆</span>Boards</a><a href="profile/"><span>👤</span>Me</a>`;
  document.body.appendChild(n);
  n.querySelector('[data-t=home]').onclick = e => { e.preventDefault(); scrollTo({ top:0, behavior:calm ? 'auto' : 'smooth' }); };
  n.querySelector('[data-t=mp]').onclick = () => window.KuzeyAccount && KuzeyAccount.multiplayer();
  n.querySelector('[data-t=fr]').onclick = () => window.KuzeyAccount && KuzeyAccount.friends();
}

function start(){
  build(); restart(); tabBar(); loadBoss(); friendsNow();
  const h = $('#hero'); if (h) { h.addEventListener('pointerenter', () => hoverHero = true); h.addEventListener('pointerleave', () => hoverHero = false); }
  setInterval(() => { if (!document.hidden) { loadBoss(); friendsNow(); } }, 45000);
  addEventListener('kz-boss', loadBoss);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) { loadBoss(); friendsNow(); } });
}
if (window.KZ) start(); else addEventListener('kz-ready', start, { once:true });
})();
