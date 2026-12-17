/* perks.js — shared upgrades, skins, modes and membership perks for Kuzey Arcade games.
   Used by Dungeon Depths, Boss Rush, Platform Peril and Last Stand.

   - Upgrades are permanent and bought once per level with arcade coins (🪙). Purchases go through
     KZ.buy() in hub.js (items are registered in window.KZ_GAME_ITEMS), so they come out of the
     same wallet as the shop and sync with the account.
   - Some upgrades, skins and modes need Pro ✨ or Premium 💎. Premium is the TOP tier.
   - Membership perks (automatic): Pro = +1 life and 1 revive per run.
                                   Premium = +2 lives, 2 revives and a starting power-up.
   - The real tier comes ONLY from the server, via KZ.tier() in hub.js (never kuzey:profile.tier,
     which players can edit). While memberships are free for now (KZ.freeForNow(), i.e.
     KZLOOK.FREE_FOR_NOW in look.js), players can try any tier with the "try one free" switch.

   const P = PERKS.init({game, title, upgrades:[{id,ic,name,desc,max,price:[...],tier}], modes:[{id,ic,name,desc,tier}]})
   P.lv(id)  P.tier()  P.has('pro')  P.extraLives()  P.revives()  P.premiumStart()
   P.mode()  P.skin()  P.heroColor(fallback)  P.shotColor(fallback)  P.trail(x,y)  P.drawTrail(ctx)
   P.startRun()  P.tryRevive(onYes,onNo)  P.openShop(onClose)  P.menuButton(beforeEl, onChange) */
(function(){
'use strict';
if(window.PERKS)return;
// preview = memberships not switched on yet (the same switch as the shop and Avatar Designer)
function preview(){return window.KZ&&KZ.freeForNow?!!KZ.freeForNow():true}
var RANK={free:0,pro:1,premium:2};
var SKINS=[
  {id:'classic',ic:'🙂',name:'Classic',tier:'free',desc:'Your profile colour'},
  {id:'neon',ic:'💠',name:'Neon',tier:'pro',col:'#3ef0ff',shot:'#3ef0ff'},
  {id:'inferno',ic:'🔥',name:'Inferno',tier:'pro',col:'#ff6a3d',shot:'#ffd23f'},
  {id:'toxic',ic:'🧪',name:'Toxic',tier:'pro',col:'#7ae05a',shot:'#c6ff5a'},
  {id:'golden',ic:'👑',name:'Golden',tier:'premium',col:'#ffd23f',shot:'#fff3a6',trail:['#ffd23f','#fff3a6']},
  {id:'galaxy',ic:'🌌',name:'Galaxy',tier:'premium',col:'#b98bff',shot:'#ff8ad8',trail:['#b98bff','#ff8ad8','#fff']},
  {id:'rainbow',ic:'🌈',name:'Rainbow',tier:'premium',rainbow:1,trail:'rainbow'}
];
var get=function(k,d){try{var v=localStorage.getItem(k);return v==null?d:JSON.parse(v)}catch(e){return d}};
var put=function(k,v){try{localStorage.setItem(k,JSON.stringify(v))}catch(e){}};
var esc=function(s){return String(s==null?'':s).replace(/[&<>"']/g,function(c){return{'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]})};

var css=''
+'.pk-btn{font:900 15px Orbitron,ui-monospace,monospace;letter-spacing:.05em;border:2px solid #ffd23f;background:linear-gradient(90deg,#2a1f00,#3a2a00);color:#ffd23f;border-radius:12px;padding:12px 16px;cursor:pointer;display:flex;align-items:center;gap:12px;width:100%;text-align:left}'
+'.pk-btn small{display:block;font:400 12.5px "Chakra Petch",system-ui,sans-serif;color:#e8d9a0;letter-spacing:0}.pk-btn .ic{font-size:24px}'
+'.pk-ov{position:fixed;inset:0;z-index:60;background:rgba(6,3,16,.9);display:flex;align-items:center;justify-content:center;padding:14px;overflow:auto;font-family:"Chakra Petch",system-ui,sans-serif;color:#f6ecff}'
+'.pk-box{width:min(560px,100%);background:#160c2a;border:2px solid #44285e;border-radius:18px;padding:16px;margin:auto;display:flex;flex-direction:column;gap:12px}'
+'.pk-h{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap}.pk-h h2{margin:0;font:900 18px Orbitron,monospace;color:#ffd23f}'
+'.pk-wal{font:900 13px Orbitron,monospace;color:#ffd23f;border:1px solid #ffd23f;border-radius:999px;padding:5px 11px;background:#2a1f00}'
+'.pk-tabs{display:flex;gap:6px}.pk-tabs button{flex:1;cursor:pointer;border:1px solid #44285e;background:#1f1238;color:#bda0dc;border-radius:10px;padding:9px 4px;font:900 12px Orbitron,monospace}'
+'.pk-tabs button[aria-pressed=true]{background:#ffd23f;color:#2a1f00;border-color:#ffd23f}'
+'.pk-try{display:flex;align-items:center;gap:6px;flex-wrap:wrap;font-size:12.5px;color:#bda0dc;background:#1f1238;border:1px dashed #44285e;border-radius:12px;padding:8px 10px}'
+'.pk-try button{cursor:pointer;border:1px solid #44285e;background:#160c2a;color:#f6ecff;border-radius:8px;padding:5px 10px;font:700 12px "Chakra Petch",sans-serif}.pk-try button.on{border-color:#ffd23f;color:#ffd23f}'
+'.pk-list{display:flex;flex-direction:column;gap:8px;max-height:52vh;overflow:auto;padding-right:2px}'
+'.pk-it{display:grid;grid-template-columns:36px 1fr auto;gap:10px;align-items:center;border:2px solid #44285e;border-radius:12px;padding:9px 11px;background:#1c1030}'
+'.pk-it.premium{border-color:rgba(255,210,63,.55);box-shadow:0 0 10px rgba(255,210,63,.15) inset}.pk-it.pro{border-color:rgba(255,79,163,.5)}.pk-it.sel{border-color:#3ef0ff}'
+'.pk-it .ic{font-size:24px;text-align:center}.pk-it b{font:900 13px Orbitron,monospace}.pk-it small{display:block;color:#bda0dc;font-size:12px}'
+'.pk-tag{display:inline-block;font:900 9px Orbitron,monospace;border-radius:5px;padding:2px 5px;margin-left:6px;vertical-align:2px}'
+'.pk-tag.premium{background:linear-gradient(135deg,#fff3a6,#ffd23f 45%,#ff9a3d);color:#2a1f00}.pk-tag.pro{background:linear-gradient(90deg,#7ad8ff,#b98bff);color:#0a0620}'
+'.pk-pips{display:flex;gap:3px;margin-top:4px}.pk-pips i{width:16px;height:6px;border-radius:3px;background:#2a1a50}.pk-pips i.on{background:#ffd23f}'
+'.pk-it button{font:900 12px Orbitron,monospace;border:0;border-radius:9px;padding:9px 10px;background:#ffd23f;color:#2a1a00;cursor:pointer;min-width:78px}'
+'.pk-it button[disabled]{background:#2a1a50;color:#bda0dc;cursor:default}.pk-it button.lock{background:#2a1a50;color:#ff9ad0}'
+'.pk-perks{font-size:12.5px;color:#bda0dc;line-height:1.6;background:#1f1238;border-radius:12px;padding:8px 11px}.pk-perks b{color:#f6ecff}'
+'.pk-close{font:900 15px Orbitron,monospace;border:0;border-radius:12px;padding:13px;background:linear-gradient(90deg,#ff4fa3,#ff8ac0);color:#2a0018;cursor:pointer}'
+'.pk-msg{min-height:18px;text-align:center;font-size:13px;color:#ffd23f}'
+'.pk-rv{text-align:center}.pk-rv .big{font:900 34px Orbitron,monospace;color:#ff7aa8;margin:0}.pk-rv .row{display:flex;gap:8px}.pk-rv .row button{flex:1}'
+'.pk-rv .ring{width:70px;height:70px;margin:4px auto;border-radius:50%;border:5px solid #ff7aa8;display:flex;align-items:center;justify-content:center;font:900 26px Orbitron,monospace}'
+'.pk-sec{font:900 11px Orbitron,monospace;color:#bda0dc;letter-spacing:.08em;margin:4px 0 -2px}';
function addCss(){if(document.getElementById('pk-css'))return;var s=document.createElement('style');s.id='pk-css';s.textContent=css;document.head.appendChild(s)}

function realTier(){var t=(window.KZ&&KZ.tier)?KZ.tier():'free';return RANK[t]!=null?t:'free'}
function tryTier(){var t=get('kuzey:perks:try','free');return RANK[t]!=null?t:'free'}
function effTier(){var r=realTier(),t=preview()?tryTier():'free';return RANK[t]>RANK[r]?t:r}
function hasTier(t){return RANK[effTier()]>=RANK[t||'free']}
function tagOf(t){return t==='premium'?'<span class="pk-tag premium">💎 PREMIUM</span>':t==='pro'?'<span class="pk-tag pro">✨ PRO</span>':''}
function owned(){return get('kz:hub:owned',[])||[]}
function wallet(){return(window.KZ&&KZ.coins)?KZ.coins().coins:null}

function init(cfg){
  addCss();
  var G=cfg.game, UP=cfg.upgrades||[], MODES=[{id:'normal',ic:'🎮',name:'Normal',desc:'The classic game.',tier:'free'}].concat(cfg.modes||[]);
  var KEY='kuzey:perks:'+G;
  var st=Object.assign({skin:'classic',mode:'normal'},get(KEY,{}));
  function save(){put(KEY,st)}
  // register coin items so KZ.buy can find them
  window.KZ_GAME_ITEMS=window.KZ_GAME_ITEMS||[];
  UP.forEach(function(u){for(var l=1;l<=u.max;l++){var id='perk:'+G+':'+u.id+':'+l;
    if(!window.KZ_GAME_ITEMS.some(function(x){return x.id===id}))window.KZ_GAME_ITEMS.push({id:id,kind:'perk',name:(cfg.title||G)+': '+u.name+' '+l,price:u.price[l-1]})}});
  function lv(id){var u=UP.filter(function(x){return x.id===id})[0];if(!u)return 0;if(!hasTier(u.tier))return 0;var o=owned(),n=0;
    for(var l=1;l<=u.max;l++){if(o.indexOf('perk:'+G+':'+id+':'+l)>=0)n=l;else break}return n}
  function mode(){var m=MODES.filter(function(x){return x.id===st.mode})[0];return(m&&hasTier(m.tier))?m:MODES[0]}
  function skin(){var s=SKINS.filter(function(x){return x.id===st.skin})[0];return(s&&hasTier(s.tier))?s:SKINS[0]}
  var revLeft=0, trail=[];
  var api={
    SKINS:SKINS, MODES:MODES, UP:UP,
    lv:lv, tier:effTier, has:hasTier, mode:mode, skin:skin,
    extraLives:function(){return hasTier('premium')?2:hasTier('pro')?1:0},
    revives:function(){return hasTier('premium')?2:hasTier('pro')?1:0},
    premiumStart:function(){return hasTier('premium')},
    revivesLeft:function(){return revLeft},
    startRun:function(){revLeft=api.revives();trail=[]},
    heroColor:function(fb){var s=skin();if(s.rainbow)return 'hsl('+((performance.now()/8)%360|0)+',95%,62%)';return s.col||fb},
    shotColor:function(fb){var s=skin();if(s.rainbow)return 'hsl('+((performance.now()/5)%360|0)+',95%,70%)';return s.shot||fb},
    trail:function(x,y){var s=skin();if(!s.trail)return;var c=s.trail==='rainbow'?'hsl('+((performance.now()/6)%360|0)+',95%,65%)':s.trail[(Math.random()*s.trail.length)|0];
      trail.push({x:x+(Math.random()-.5)*8,y:y+(Math.random()-.5)*8,c:c,t:1});if(trail.length>40)trail.shift()},
    drawTrail:function(ctx){for(var i=trail.length-1;i>=0;i--){var p=trail[i];p.t-=.035;if(p.t<=0){trail.splice(i,1);continue}
      ctx.globalAlpha=p.t*.7;ctx.fillStyle=p.c;ctx.beginPath();ctx.arc(p.x,p.y,2+p.t*4,0,6.283);ctx.fill()}ctx.globalAlpha=1},
    tryRevive:function(onYes,onNo){
      if(revLeft<=0){onNo();return}
      var ov=document.createElement('div');ov.className='pk-ov';var n=5;
      ov.innerHTML='<div class="pk-box pk-rv"><p class="big">💖 REVIVE?</p><div class="ring" id="pkN">5</div>'
        +'<p style="margin:0;color:#bda0dc">'+(hasTier('premium')?'Premium 💎':'Pro ✨')+' revive · <b style="color:#fff">'+revLeft+'</b> left this run</p>'
        +'<div class="row"><button class="pk-close" id="pkNo" style="background:#2a1a50;color:#f6ecff">No thanks</button><button class="pk-close" id="pkYes">▶ REVIVE</button></div></div>';
      document.body.appendChild(ov);
      var done=false,iv=setInterval(function(){n--;var e=ov.querySelector('#pkN');if(e)e.textContent=n;if(n<=0)finish(false)},1000);
      function finish(yes){if(done)return;done=true;clearInterval(iv);ov.remove();if(yes){revLeft--;onYes()}else onNo()}
      ov.querySelector('#pkYes').onclick=function(){finish(true)};ov.querySelector('#pkNo').onclick=function(){finish(false)};
      ov.querySelector('#pkYes').focus();
    },
    openShop:function(onClose,tab){openShop(api,cfg,st,save,tab||'up',onClose)},
    menuButton:function(before,onChange){
      var b=document.createElement('button');b.className='pk-btn';b.type='button';
      function label(){var m=mode(),t=effTier();b.innerHTML='<span class="ic">⭐</span><span>UPGRADES &amp; PERKS<small>Mode: '+m.ic+' '+esc(m.name)
        +' · '+(t==='premium'?'💎 Premium':t==='pro'?'✨ Pro':'Free')+(preview()&&t!=='free'&&realTier()!==t?' (trying)':'')+'</small></span>'}
      label();b.onclick=function(){api.openShop(function(){label();if(onChange)onChange()})};
      before.parentNode.insertBefore(b,before);api.refreshButton=label;return b;
    }
  };
  return api;
}

function openShop(api,cfg,st,save,tab,onClose){
  var ov=document.createElement('div');ov.className='pk-ov';ov.setAttribute('role','dialog');ov.setAttribute('aria-modal','true');
  document.body.appendChild(ov);var msg='';
  function draw(){
    var w=wallet(),t=effTier();
    var h='<div class="pk-box"><div class="pk-h"><h2>⭐ '+esc(cfg.title||'')+' PERKS</h2><span class="pk-wal">🪙 '+(w==null?'…':w.toLocaleString())+'</span></div>';
    if(preview())h+='<div class="pk-try"><span>🧪 Memberships are in preview — try one free:</span>'
      +['free','pro','premium'].map(function(x){return '<button data-try="'+x+'" class="'+(tryTier()===x?'on':'')+'">'+(x==='premium'?'💎 Premium':x==='pro'?'✨ Pro':'Free')+'</button>'}).join('')+'</div>';
    h+='<div class="pk-perks">Your perks: '+(t==='premium'?'<b>💎 Premium</b> — +2 lives, 2 revives per run, a starting power-up, all skins, modes and upgrades.'
      :t==='pro'?'<b>✨ Pro</b> — +1 life, 1 revive per run, Pro skins, modes and upgrades. <b>Premium</b> gets even more!'
      :'<b>Free</b> — buy upgrades with coins. <b>✨ Pro</b>: +1 life &amp; 1 revive. <b>💎 Premium</b> (best): +2 lives, 2 revives &amp; a starting power-up.')+(cfg.premiumNote&&t!=='premium'?'<br>💎 Premium start: '+esc(cfg.premiumNote):'')+'</div>';
    h+='<div class="pk-tabs">'+[['up','🪙 Upgrades'],['skin','🎨 Skins'],['mode','🎮 Modes']].map(function(x){return '<button data-tab="'+x[0]+'" aria-pressed="'+(tab===x[0])+'">'+x[1]+'</button>'}).join('')+'</div><div class="pk-list">';
    if(tab==='up'){
      api.UP.forEach(function(u){var lk=!hasTier(u.tier),own=owned(),l=0;for(var i=1;i<=u.max;i++){if(own.indexOf('perk:'+cfg.game+':'+u.id+':'+i)>=0)l=i;else break}
        var maxed=l>=u.max,price=u.price[l],btn;
        if(lk)btn='<button class="lock" data-lock="'+u.tier+'">🔒 '+(u.tier==='premium'?'PREM':'PRO')+'</button>';
        else if(maxed)btn='<button disabled>MAX ✓</button>';
        else btn='<button data-buy="'+u.id+'" '+(w!=null&&w<price?'disabled':'')+'>🪙 '+price+'</button>';
        h+='<div class="pk-it '+u.tier+'"><span class="ic">'+u.ic+'</span><div><b>'+esc(u.name)+'</b>'+tagOf(u.tier)+'<small>'+esc(u.desc)+'</small><div class="pk-pips">'
          +Array.from({length:u.max},function(_,i){return '<i class="'+(i<l?'on':'')+'"></i>'}).join('')+'</div></div>'+btn+'</div>'});
    }else if(tab==='skin'){
      SKINS.forEach(function(s){var lk=!hasTier(s.tier),sel=api.skin().id===s.id;
        var sw=s.rainbow?'linear-gradient(90deg,#ff6b81,#ffd23f,#5cf2b4,#3ef0ff,#b98bff)':(s.col||'#888');
        h+='<div class="pk-it '+s.tier+(sel?' sel':'')+'"><span class="ic">'+s.ic+'</span><div><b>'+esc(s.name)+'</b>'+tagOf(s.tier)
          +'<small><span style="display:inline-block;width:40px;height:8px;border-radius:4px;background:'+sw+';vertical-align:1px"></span> '+(s.desc||(s.trail?'Glows and leaves a sparkle trail':'Glow and bullet colour'))+'</small></div>'
          +(lk?'<button class="lock" data-lock="'+s.tier+'">🔒</button>':sel?'<button disabled>ON ✓</button>':'<button data-skin="'+s.id+'">USE</button>')+'</div>'});
    }else{
      api.MODES.forEach(function(m){var lk=!hasTier(m.tier),sel=api.mode().id===m.id;
        h+='<div class="pk-it '+m.tier+(sel?' sel':'')+'"><span class="ic">'+m.ic+'</span><div><b>'+esc(m.name)+'</b>'+tagOf(m.tier)+'<small>'+esc(m.desc)+'</small></div>'
          +(lk?'<button class="lock" data-lock="'+m.tier+'">🔒</button>':sel?'<button disabled>ON ✓</button>':'<button data-mode="'+m.id+'">PLAY</button>')+'</div>'});
    }
    h+='</div><div class="pk-msg" role="status">'+msg+'</div><button class="pk-close" data-close>DONE</button></div>';
    ov.innerHTML=h;msg='';
    ov.querySelectorAll('[data-tab]').forEach(function(b){b.onclick=function(){tab=b.dataset.tab;draw()}});
    ov.querySelectorAll('[data-try]').forEach(function(b){b.onclick=function(){put('kuzey:perks:try',b.dataset.try);msg=b.dataset.try==='free'?'Back to Free.':'Trying '+(b.dataset.try==='premium'?'💎 Premium':'✨ Pro')+' for free!';draw()}});
    ov.querySelectorAll('[data-lock]').forEach(function(b){b.onclick=function(){msg=b.dataset.lock==='premium'?'This needs 💎 Premium.':'This needs ✨ Pro (or Premium).';if(preview())msg+=' Use the preview switch above to try it!';draw()}});
    ov.querySelectorAll('[data-skin]').forEach(function(b){b.onclick=function(){st.skin=b.dataset.skin;save();draw()}});
    ov.querySelectorAll('[data-mode]').forEach(function(b){b.onclick=function(){st.mode=b.dataset.mode;save();draw()}});
    ov.querySelectorAll('[data-buy]').forEach(function(b){b.onclick=function(){
      var u=api.UP.filter(function(x){return x.id===b.dataset.buy})[0],own=owned(),l=0;for(var i=1;i<=u.max;i++){if(own.indexOf('perk:'+cfg.game+':'+u.id+':'+i)>=0)l=i;else break}
      if(!window.KZ||!KZ.buy){msg='Coins are still loading — try again in a second.';draw();return}
      try{KZ.buy('perk:'+cfg.game+':'+u.id+':'+(l+1));msg='🎉 '+u.name+' is now level '+(l+1)+'!'}catch(e){msg=String(e&&e.message||e)}
      draw()}});
    ov.querySelector('[data-close]').onclick=close;
  }
  function close(){ov.remove();document.removeEventListener('keydown',key);if(onClose)onClose()}
  function key(e){if(e.key==='Escape')close()}
  document.addEventListener('keydown',key);
  draw();
  if(wallet()==null){var n=0,iv=setInterval(function(){if(wallet()!=null||++n>30){clearInterval(iv);if(document.body.contains(ov))draw()}},300)}
}

window.PERKS={init:init,tier:effTier,has:hasTier,preview:preview};
})();
