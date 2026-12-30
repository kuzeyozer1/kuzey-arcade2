/* Kuzey Arcade categories: buttons above the games that show only one kind of game, plus a search box */
(function(){
const CATS=[
 ['all','⭐','All'],
 ['adventure','🗺️','Adventure',['blockbreakout','pixelpeaks','crypt','cardquest','temples','bandit','craft','voidbridge','ninjarun','kuzeytown']],
 ['action','💥','Action',['starsiege','skyraiders','neonswarm','tankcommander','galaxyguardian','monstersurvivors','dodger','snake','snake-arena','voidbridge','ninjarun','temples']],
 ['puzzle','🧩','Puzzle',['laser','gemcascade','stack','words','gearworks','illusions']],
 ['strategy','🏰','Strategy',['blockbreakout','bastion','roborampart','castlesiege','cardquest','gearworks','farm']],
 ['racing','🏎️','Racing & Sports',['turbotrails','minigolf','goalrush','pinballplanet']],
 ['pretend','🏡','Pretend & Build',['kuzeytown','farm','craft','pixel','flipbook','app-forge']],
 ['music','🎵','Music & Art',['beatblaster','beats','piano','pixel','kaleido','flipbook','voice','fractal']],
 ['learn','📚','Learning',['bonjourparis','space','reader','english','yazili','sosyal','elements','flags','mathgym','typing','cards','codes','words']],
 ['multi','🎮','Multiplayer',['starsiege','stack','gemcascade','ninjarun','galaxyguardian','neonswarm','words','laser','bonjourparis','beatblaster','pinballplanet','turbotrails','pixelpeaks','dodger','snake','minigolf','snake-arena','goalrush']],
 ['tools','🛠️','Tools',['timer','convert','weather','planner','picker','qr','reader','blockpeek','bookclub','fll','elementals','minecraft','app-forge']]];
const idOf=a=>(a.getAttribute('href')||'').replace(/\.html$/,'').replace(/\/$/,'');
let cur='all';try{cur=localStorage.getItem('kuzey:cat')||'all'}catch(e){}
function apply(){const q=(document.getElementById('catQ').value||'').trim().toLowerCase(),cat=CATS.find(c=>c[0]===cur)||CATS[0];let shown=0;
  document.querySelectorAll('a.game').forEach(a=>{const id=idOf(a),inCat=cur==='all'||(cat[3]||[]).includes(id),txt=a.textContent.toLowerCase(),ok=inCat&&(!q||txt.includes(q));a.hidden=!ok;if(ok)shown++});
  document.querySelectorAll('.games').forEach(g=>{const any=[...g.querySelectorAll('a.game')].some(a=>!a.hidden);g.hidden=!any;let h=g.previousElementSibling;if(h&&h.classList.contains('sect'))h.hidden=!any});
  document.getElementById('catNone').hidden=shown>0;
  document.querySelectorAll('#catBar [data-c]').forEach(b=>b.classList.toggle('on',b.dataset.c===cur))}

/* ⭐ favourites: tap the star on a game and it moves into "My favourites" at the top.
   Saved in localStorage 'kuzey:favs' (a list of game ids), so it also travels with the Kuzey Arcade account. */
const FK='kuzey:favs';
const getFavs=()=>{try{const v=JSON.parse(localStorage.getItem(FK));return Array.isArray(v)?v.filter(x=>typeof x==='string'):[]}catch(e){return[]}};
const setFavs=v=>{try{localStorage.setItem(FK,JSON.stringify(v))}catch(e){}};
const trl=()=>{try{return JSON.parse(localStorage.getItem('kuzey:lang'))==='tr'}catch(e){return false}};
const homes=new Map(); // card -> placeholder where it lives when it is not a favourite
function favs(){
  const cats=document.getElementById('cats');if(!cats)return;
  let grid=document.getElementById('favs');
  if(!grid){const h=document.createElement('h2');h.className='sect';h.id='favsH';
    grid=document.createElement('div');grid.className='games';grid.id='favs';cats.after(h,grid)}
  document.getElementById('favsH').textContent=trl()?'⭐ FAVORİLERİM':'⭐ MY FAVORITES';
  if(!window.KZ_MEGA)window.KZ_MEGA=[...document.querySelectorAll('#mega a.game')];
  const list=getFavs(),cards=[...document.querySelectorAll('a.game')];
  for(const a of cards){
    const id=idOf(a);if(!id)continue;
    if(!homes.has(a)){const ph=document.createComment('fav:'+id);a.before(ph);homes.set(a,ph);
      if(a.closest('#mega'))a.dataset.from='mega';
      const b=document.createElement('button');b.type='button';b.className='favBtn';
      b.onclick=e=>{e.preventDefault();e.stopPropagation();toggle(id)};a.prepend(b)}
    const on=list.includes(id),b=a.querySelector(':scope > .favBtn');
    b.textContent=on?'★':'☆';b.classList.toggle('on',on);b.setAttribute('aria-pressed',on);
    const t=on?(trl()?'Favorilerden çıkar':'Remove from favorites'):(trl()?'Favorilere ekle':'Add to favorites');b.title=t;b.setAttribute('aria-label',t);
    if(!on&&a.parentElement===grid)homes.get(a).after(a);
  }
  // favourites in the order they were added
  for(const id of list){const a=cards.find(c=>idOf(c)===id);if(a)grid.appendChild(a)}
}
function toggle(id){const l=getFavs(),i=l.indexOf(id);if(i<0)l.push(id);else l.splice(i,1);setFavs(l);favs();apply();
  const toast=window.KZ&&KZ.toast;if(toast)toast(i<0?(trl()?'⭐ Favorilere eklendi':'⭐ Added to your favorites'):(trl()?'Favorilerden çıkarıldı':'Removed from favorites'))}
addEventListener('storage',e=>{if(e.key===FK){favs();apply()}});
function build(){const host=document.getElementById('cats');if(!host)return;const all=[...document.querySelectorAll('a.game')].map(idOf);
  host.innerHTML=`<div id="catBar">${CATS.map(c=>{const n=c[0]==='all'?all.length:all.filter(id=>c[3].includes(id)).length;return`<button data-c="${c[0]}"><span>${c[1]}</span>${c[2]} <small>${n}</small></button>`}).join('')}</div>
    <input id="catQ" type="search" placeholder="🔍 Search games" autocomplete="off"><p id="catNone" hidden>No games found. Try another word!</p>`;
  host.querySelectorAll('[data-c]').forEach(b=>b.onclick=()=>{cur=b.dataset.c;try{localStorage.setItem('kuzey:cat',cur)}catch(e){}apply();b.scrollIntoView({block:'nearest',inline:'center',behavior:'smooth'})});
  document.getElementById('catQ').oninput=apply;favs();apply()}
const st=document.createElement('style');st.textContent=`#cats{display:flex;flex-direction:column;gap:10px}
#catBar{display:flex;gap:8px;overflow-x:auto;padding:2px 2px 6px;scrollbar-width:thin}
#catBar button{flex:none;display:flex;align-items:center;gap:6px;border:2px solid var(--line);background:var(--panel);color:var(--ink);border-radius:999px;padding:8px 14px;font:600 14px var(--body);cursor:pointer;white-space:nowrap}
#catBar button span{font-size:18px}#catBar button small{color:var(--mute);font-size:12px}
#catBar button.on{background:linear-gradient(90deg,var(--cyan),var(--pink));border-color:transparent;color:#0b0820}#catBar button.on small{color:#0b0820}
#catQ{width:100%;box-sizing:border-box;background:var(--panel);border:2px solid var(--line);border-radius:14px;color:var(--ink);padding:10px 14px;font:16px var(--body)}
#catNone{margin:0;color:var(--mute);text-align:center}
.game{position:relative}
.favBtn{position:absolute;top:6px;right:6px;z-index:2;width:34px;height:34px;border-radius:50%;border:1.5px solid rgba(255,255,255,.35);background:rgba(11,8,32,.72);color:#fff;font:20px/1 system-ui,sans-serif;display:grid;place-items:center;cursor:pointer;padding:0;-webkit-backdrop-filter:blur(3px);backdrop-filter:blur(3px);transition:transform .15s}
.favBtn:hover,.favBtn:focus-visible{transform:scale(1.12);border-color:#ffd23f;outline:none}
.favBtn.on{color:#ffd23f;border-color:#ffd23f;text-shadow:0 0 8px rgba(255,210,63,.8)}
.game:not(:has(canvas)) .info h2{padding-right:36px}
.game:not(:has(canvas)) .favBtn{width:30px;height:30px;font-size:17px}
#favs .game{border-color:color-mix(in srgb,#ffd23f 45%,var(--line))}
a.game[hidden],.games[hidden],.sect[hidden],#catNone[hidden]{display:none!important}`;document.head.appendChild(st);
if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',build);else build();
})();
