/* look.js — shared avatar-character system for Kuzey Arcade.
   Exposes window.KZLOOK: catalog, SVG renderer, and save/load to kuzey:profile.look.
   A custom "look" is an enhancement layered on top of the classic emoji avatar;
   where no look is saved, the site keeps using the emoji.

   Item tiers:
     free    — everyone
     coin    — bought once with game coins (🪙), via KZ.buy('look:<cat>:<id>') in hub.js
     pro     — Pro membership
     premium — Premium membership (the TOP tier: Premium is better than Pro) */
(function(){
'use strict';

var TIER_RANK={free:0,pro:1,premium:2};   // Premium is the top tier (premium-ideas.md)

var CAT=[
  {id:'bg',        label:'Background', icon:'🌄'},
  {id:'skin',      label:'Skin',       icon:'🖐️'},
  {id:'hair',      label:'Hair',       icon:'💇'},
  {id:'hairColor', label:'Hair colour',icon:'🎨'},
  {id:'brows',     label:'Eyebrows',   icon:'〰️'},
  {id:'eyes',      label:'Eyes',       icon:'👀'},
  {id:'eyeColor',  label:'Eye colour', icon:'🔵'},
  {id:'mouth',     label:'Mouth',      icon:'👄'},
  {id:'extra',     label:'Extras',     icon:'✨'},
  {id:'glasses',   label:'Glasses',    icon:'👓'},
  {id:'hat',       label:'Hat',        icon:'🧢'},
  {id:'shirt',     label:'Shirt',      icon:'👕'},
  {id:'shirtColor',label:'Shirt colour',icon:'🟦'}
];
var C={
  bg:[
    {id:'night',tier:'free'},{id:'slate',tier:'free'},{id:'sky',tier:'free'},{id:'mint',tier:'free'},
    {id:'peach',tier:'free'},{id:'forest',tier:'free'},
    {id:'beach',tier:'coin',price:400},{id:'arcade',tier:'coin',price:500},
    {id:'sunset',tier:'pro'},{id:'ocean',tier:'pro'},{id:'candy',tier:'pro'},
    {id:'neon',tier:'premium'},{id:'stars',tier:'premium'},{id:'rainbow',tier:'premium'},
    {id:'galaxy',tier:'premium'},{id:'aurora',tier:'premium'}
  ],
  skin:[
    {id:'#fde7d6',tier:'free'},{id:'#ffe0bd',tier:'free'},{id:'#f1c9a0',tier:'free'},{id:'#e0ac69',tier:'free'},
    {id:'#c68642',tier:'free'},{id:'#a86b3c',tier:'free'},{id:'#8d5524',tier:'free'},{id:'#5a3825',tier:'free'},
    {id:'#bdeecb',tier:'pro'},{id:'#cbb6ff',tier:'premium'},{id:'#b8c0cc',tier:'premium'}
  ],
  hair:[
    {id:'none',tier:'free'},{id:'buzz',tier:'free'},{id:'short',tier:'free'},{id:'side',tier:'free'},
    {id:'spiky',tier:'free'},{id:'ponytail',tier:'free'},
    {id:'wavy',tier:'coin',price:300},
    {id:'long',tier:'pro'},{id:'bun',tier:'pro'},{id:'curly',tier:'pro'},
    {id:'mohawk',tier:'premium'},{id:'afro',tier:'premium'},{id:'flame',tier:'premium'}
  ],
  hairColor:[
    {id:'#2b1b0e',tier:'free'},{id:'#4a2c14',tier:'free'},{id:'#7a4a24',tier:'free'},{id:'#e6c067',tier:'free'},
    {id:'#f4e3b0',tier:'free'},{id:'#d94f4f',tier:'free'},{id:'#9b9b9b',tier:'free'},
    {id:'#3ef0ff',tier:'pro'},{id:'#5cf2b4',tier:'pro'},{id:'#ff3d9a',tier:'premium'},{id:'#9b5cff',tier:'premium'}
  ],
  brows:[
    {id:'soft',tier:'free'},{id:'bold',tier:'free'},{id:'arched',tier:'free'}
  ],
  eyes:[
    {id:'round',tier:'free'},{id:'happy',tier:'free'},{id:'sleepy',tier:'free'},{id:'dot',tier:'free'},{id:'wide',tier:'free'},
    {id:'cool',tier:'coin',price:150},
    {id:'wink',tier:'pro'},{id:'anime',tier:'pro'},
    {id:'star',tier:'premium'},{id:'heart',tier:'premium'},{id:'robot',tier:'premium'}
  ],
  eyeColor:[
    {id:'#5a3b1a',tier:'free'},{id:'#2b6fd6',tier:'free'},{id:'#3a9b4a',tier:'free'},
    {id:'#8a6d2b',tier:'pro'},{id:'#3ef0ff',tier:'premium'},{id:'#ffd23f',tier:'premium'}
  ],
  mouth:[
    {id:'smile',tier:'free'},{id:'grin',tier:'free'},{id:'open',tier:'free'},{id:'flat',tier:'free'},
    {id:'tongue',tier:'coin',price:150},
    {id:'fangs',tier:'pro'}
  ],
  extra:[
    {id:'none',tier:'free'},
    {id:'freckles',tier:'coin',price:80},{id:'blush',tier:'coin',price:80},{id:'bandage',tier:'coin',price:120},
    {id:'mustache',tier:'coin',price:250},
    {id:'facepaint',tier:'pro'},
    {id:'sparkle',tier:'premium'}
  ],
  glasses:[
    {id:'none',tier:'free'},{id:'round',tier:'free'},
    {id:'monocle',tier:'coin',price:250},
    {id:'square',tier:'pro'},{id:'sun',tier:'premium'},{id:'stars',tier:'premium'},{id:'visor',tier:'premium'}
  ],
  hat:[
    {id:'none',tier:'free'},
    {id:'cap',tier:'coin',price:150},{id:'beanie',tier:'coin',price:200},{id:'headphones',tier:'coin',price:350},
    {id:'party',tier:'pro'},
    {id:'crown',tier:'premium'},{id:'halo',tier:'premium'}
  ],
  shirt:[
    {id:'tee',tier:'free'},{id:'stripes',tier:'free'},{id:'tank',tier:'free'},
    {id:'jersey',tier:'coin',price:300},{id:'overalls',tier:'coin',price:350},
    {id:'hoodie',tier:'pro'},{id:'collar',tier:'pro'},{id:'jacket',tier:'pro'},
    {id:'suit',tier:'premium'},{id:'hero',tier:'premium'},{id:'armor',tier:'premium'}
  ],
  shirtColor:[
    {id:'#ffffff',tier:'free'},{id:'#3b3570',tier:'free'},{id:'#d94f4f',tier:'free'},{id:'#2b6fd6',tier:'free'},
    {id:'#ffd23f',tier:'pro'},{id:'#3ef0ff',tier:'premium'},{id:'#ff3d9a',tier:'premium'}
  ]
};
var COLOR_CATS={skin:1,hairColor:1,eyeColor:1,shirtColor:1};
var LABELS={
  night:'Night',slate:'Slate',sky:'Sky',mint:'Mint',peach:'Peach',forest:'Forest',beach:'Beach',arcade:'Arcade',
  sunset:'Sunset',ocean:'Ocean',candy:'Candy',neon:'Neon',stars:'Stars',rainbow:'Rainbow',galaxy:'Galaxy',aurora:'Aurora',
  none:'None',buzz:'Buzz',short:'Short',side:'Side part',spiky:'Spiky',ponytail:'Ponytail',wavy:'Wavy',long:'Long',bun:'Bun',
  curly:'Curly',mohawk:'Mohawk',afro:'Afro',flame:'Flame',
  soft:'Soft',bold:'Bold',arched:'Arched',
  round:'Round',happy:'Happy',sleepy:'Sleepy',dot:'Dot',wide:'Wide',cool:'Cool',wink:'Wink',anime:'Anime',star:'Star',heart:'Heart',robot:'Robot',
  smile:'Smile',grin:'Grin',open:'Wow',flat:'Calm',tongue:'Tongue',fangs:'Fangs',
  freckles:'Freckles',blush:'Blush',bandage:'Bandage',mustache:'Mustache',facepaint:'Face paint',sparkle:'Sparkle',
  monocle:'Monocle',square:'Square',sun:'Shades',visor:'Cyber visor',
  cap:'Cap',beanie:'Beanie',headphones:'Headphones',party:'Party hat',crown:'Crown',halo:'Halo',
  tee:'T-shirt',stripes:'Stripes',tank:'Tank',jersey:'Jersey',overalls:'Overalls',hoodie:'Hoodie',collar:'Collar',jacket:'Jacket',
  suit:'Suit',hero:'Hero',armor:'Armor'
};
var DEFAULT={bg:'sky',skin:'#f1c9a0',hair:'short',hairColor:'#4a2c14',brows:'soft',eyes:'round',eyeColor:'#5a3b1a',
  mouth:'smile',extra:'none',glasses:'none',hat:'none',shirt:'tee',shirtColor:'#3ef0ff'};

function normalize(look){
  var s={}, i, cat, ok;
  for(i=0;i<CAT.length;i++){
    cat=CAT[i].id;
    ok=look && look[cat] && C[cat].some(function(o){return o.id===look[cat];});
    s[cat]= ok ? look[cat] : DEFAULT[cat];
  }
  return s;
}

/* ---- coin items (bought with game coins in hub.js; ownership lives in kz:hub:owned) ---- */
function itemOf(cat,id){var L=C[cat];if(!L)return null;for(var i=0;i<L.length;i++)if(L[i].id===id)return L[i];return null;}
function coinId(cat,id){return 'look:'+cat+':'+id;}
function coinItem(sid){
  var m=/^look:([A-Za-z]+):(.+)$/.exec(sid||''); if(!m) return null;
  var o=itemOf(m[1],m[2]); if(!o||o.tier!=='coin') return null;
  var cl=(CAT.filter(function(c){return c.id===m[1];})[0]||{}).label||m[1];
  return {id:sid,kind:'look',name:(LABELS[o.id]||o.id)+' ('+cl+')',price:o.price};
}
function ownedIds(){try{return JSON.parse(localStorage.getItem('kz:hub:owned'))||[];}catch(e){return [];}}
function ownsCoin(cat,id){return ownedIds().indexOf(coinId(cat,id))>=0;}

/* ---- drawing ---- */
var uid=0;
function starPath(cx,cy,r){var p='',i,ang,rr;for(i=0;i<10;i++){ang=-Math.PI/2+i*Math.PI/5;rr=i%2?r*0.45:r;p+=(i?'L':'M')+(cx+rr*Math.cos(ang)).toFixed(1)+' '+(cy+rr*Math.sin(ang)).toFixed(1);}return p+'Z';}
function heartPath(cx,cy,s){return 'M'+cx+' '+(cy+s*0.9)+' C '+(cx-s*1.2)+' '+(cy-s*0.3)+', '+(cx-s*0.5)+' '+(cy-s*1.1)+', '+cx+' '+(cy-s*0.35)+' C '+(cx+s*0.5)+' '+(cy-s*1.1)+', '+(cx+s*1.2)+' '+(cy-s*0.3)+', '+cx+' '+(cy+s*0.9)+' Z';}
function shade(hex,amt){var h=hex.replace('#','');var n=parseInt(h.length===3?h.split('').map(function(c){return c+c;}).join(''):h,16);var r=(n>>16)&255,g=(n>>8)&255,b=n&255,f=amt/100;function adj(v){return Math.max(0,Math.min(255,Math.round(v+(amt<0?v:255-v)*f)));}return '#'+[adj(r),adj(g),adj(b)].map(function(v){return v.toString(16).padStart(2,'0');}).join('');}
function lingrad(u,name,stops,x2,y2){return '<linearGradient id="'+name+u+'" x1="0" y1="0" x2="'+(x2==null?0:x2)+'" y2="'+(y2==null?1:y2)+'">'+stops+'</linearGradient>';}
function sp(o,c){return '<stop offset="'+o+'" stop-color="'+c+'"/>';}

function bgLayer(id,u){
  var solid={night:'#0b0820',slate:'#2a2550',sky:'#4aa3ff',mint:'#57d6a0',peach:'#ffb38a',forest:'#2f7a4f'};
  var out;
  function grad(g,x2,y2){return '<defs>'+lingrad(u,'g',g,x2,y2)+'</defs><rect width="200" height="200" fill="url(#g'+u+')"/>';}
  if(solid[id]) out='<rect width="200" height="200" fill="'+solid[id]+'"/>';
  else if(id==='sunset') out=grad(sp(0,'#ff8a5c')+sp(1,'#ff3d9a'));
  else if(id==='ocean')  out=grad(sp(0,'#2bd6e0')+sp(1,'#2b6fd6'));
  else if(id==='candy')  out=grad(sp(0,'#ff9ad2')+sp(1,'#9b5cff'));
  else if(id==='rainbow') out=grad(sp(0,'#ff6b81')+sp(.3,'#ffd23f')+sp(.6,'#5cf2b4')+sp(1,'#3ef0ff'),1,1);
  else if(id==='neon'){var lines='',i,p;for(i=1;i<10;i++){p=i*20;lines+='<line x1="0" y1="'+p+'" x2="200" y2="'+p+'" stroke="#3ef0ff" stroke-opacity=".18"/><line x1="'+p+'" y1="0" x2="'+p+'" y2="200" stroke="#ff3d9a" stroke-opacity=".12"/>';}out='<rect width="200" height="200" fill="#0d0a26"/>'+lines;}
  else if(id==='stars'){var st='',pts=[[30,40],[60,25],[150,35],[170,70],[40,90],[120,20],[90,55],[165,130],[25,150]],k;for(k=0;k<pts.length;k++)st+='<circle cx="'+pts[k][0]+'" cy="'+pts[k][1]+'" r="'+(1+((pts[k][0]+pts[k][1])%3))+'" fill="#fff" fill-opacity=".9"/>';out='<rect width="200" height="200" fill="#120d33"/>'+st;}
  else if(id==='beach') out='<defs>'+lingrad(u,'g',sp(0,'#7fd3ff')+sp(1,'#c8efff'))+'</defs><rect width="200" height="200" fill="url(#g'+u+')"/><circle cx="160" cy="40" r="18" fill="#ffe066"/><path d="M0 150 Q50 140 100 150 T200 150 L200 200 L0 200Z" fill="#2bb5d6"/><path d="M0 168 Q60 160 120 170 T200 166 L200 200 L0 200Z" fill="#f3d58e"/>';
  else if(id==='arcade'){var px='',cols=['#ff3d9a','#3ef0ff','#ffd23f','#5cf2b4','#9b5cff'],q;for(q=0;q<22;q++){px+='<rect x="'+((q*37)%190)+'" y="'+((q*53)%190)+'" width="8" height="8" fill="'+cols[q%5]+'" fill-opacity=".55"/>';}out='<rect width="200" height="200" fill="#1a0f3d"/>'+px+'<rect y="176" width="200" height="24" fill="#2a1a5e"/><g fill="#ffd23f" fill-opacity=".8"><rect x="10" y="184" width="10" height="8"/><rect x="40" y="184" width="10" height="8"/><rect x="150" y="184" width="10" height="8"/><rect x="180" y="184" width="10" height="8"/></g>';}
  else if(id==='galaxy'){var gs='',gp=[[22,30],[48,64],[170,24],[182,96],[30,120],[140,14],[12,180],[188,170],[72,18]],j;for(j=0;j<gp.length;j++)gs+='<circle cx="'+gp[j][0]+'" cy="'+gp[j][1]+'" r="'+(j%3?1.2:2)+'" fill="#fff"/>';
    out='<defs><radialGradient id="g'+u+'" cx=".5" cy=".4" r=".75">'+sp(0,'#ff3d9a')+sp(.35,'#7a3dff')+sp(1,'#0a0420')+'</radialGradient></defs><rect width="200" height="200" fill="url(#g'+u+')"/>'+gs
      +'<circle cx="164" cy="150" r="16" fill="#ffd23f"/><ellipse cx="164" cy="150" rx="28" ry="7" fill="none" stroke="#fff" stroke-opacity=".75" stroke-width="3" transform="rotate(-18 164 150)"/>';}
  else if(id==='aurora') out='<rect width="200" height="200" fill="#04121f"/><path d="M0 60 Q50 20 100 55 T200 40 L200 95 Q150 70 100 100 T0 90Z" fill="#5cf2b4" fill-opacity=".45"/><path d="M0 95 Q60 60 110 95 T200 80 L200 125 Q140 105 100 130 T0 125Z" fill="#b98bff" fill-opacity=".38"/><g fill="#fff"><circle cx="30" cy="20" r="1.3"/><circle cx="90" cy="14" r="1"/><circle cx="170" cy="18" r="1.5"/><circle cx="140" cy="8" r="1"/></g>';
  else out='<rect width="200" height="200" fill="#0b0820"/>';
  // soft vignette so the character pops on every background
  return out+'<defs><radialGradient id="v'+u+'" cx=".5" cy=".45" r=".7">'+sp(.6,'rgba(0,0,0,0)')+sp(1,'rgba(0,0,0,.28)')+'</radialGradient></defs><rect width="200" height="200" fill="url(#v'+u+')"/>';
}
function shirtLayer(style,color,u){
  var dk=shade(color,-26), lt=shade(color,25);
  var body='M34 200 L36 172 Q38 150 70 141 L130 141 Q162 150 164 172 L166 200 Z';
  var base='<path d="'+body+'" fill="'+color+'"/><path d="M82 141 Q100 154 118 141" fill="none" stroke="'+dk+'" stroke-width="4" stroke-linecap="round"/>';
  var extra='';
  if(style==='stripes') extra='<g fill="'+dk+'"><rect x="36" y="158" width="128" height="7"/><rect x="36" y="174" width="128" height="7"/><rect x="36" y="190" width="128" height="7"/></g>';
  if(style==='tank') base='<path d="M60 200 L60 168 Q60 150 84 146 L116 146 Q140 150 140 168 L140 200 Z" fill="'+color+'"/>';
  if(style==='hoodie') extra='<path d="M62 146 Q100 132 138 146 L138 158 Q100 148 62 158 Z" fill="'+dk+'"/><rect x="84" y="176" width="32" height="18" rx="4" fill="'+dk+'"/><line x1="92" y1="146" x2="92" y2="168" stroke="'+dk+'" stroke-width="3"/><line x1="108" y1="146" x2="108" y2="168" stroke="'+dk+'" stroke-width="3"/>';
  if(style==='collar') extra='<path d="M86 142 L100 158 L114 142 L108 142 L100 150 L92 142 Z" fill="'+dk+'"/>';
  if(style==='suit'){base='<path d="'+body+'" fill="#23204a"/>';extra='<path d="M86 142 L100 170 L114 142 Z" fill="#fff"/><path d="M96 142 L100 156 L104 142 Z" fill="'+color+'"/><path d="M78 144 L100 172 L74 180 Z" fill="#1a1838"/><path d="M122 144 L100 172 L126 180 Z" fill="#1a1838"/>';}
  if(style==='hero') extra='<circle cx="100" cy="172" r="15" fill="#fff"/><path d="'+starPath(100,172,11)+'" fill="'+color+'"/>';
  if(style==='jersey') extra='<path d="M84 141 L100 158 L116 141" fill="none" stroke="#fff" stroke-width="5"/><rect x="36" y="160" width="12" height="40" fill="#fff" fill-opacity=".7"/><rect x="152" y="160" width="12" height="40" fill="#fff" fill-opacity=".7"/><text x="100" y="190" text-anchor="middle" font-family="Arial,sans-serif" font-weight="900" font-size="26" fill="#fff" stroke="'+dk+'" stroke-width="1.5">10</text>';
  if(style==='overalls') extra='<path d="M66 200 L66 162 L134 162 L134 200Z" fill="#3b5ba9"/><path d="M76 162 L76 141 L86 141 L86 162Z M114 162 L114 141 L124 141 L124 162Z" fill="#3b5ba9"/><circle cx="81" cy="166" r="3.5" fill="#ffd23f"/><circle cx="119" cy="166" r="3.5" fill="#ffd23f"/><rect x="88" y="174" width="24" height="16" rx="3" fill="#2f4a8c"/>';
  if(style==='jacket') extra='<path d="M92 141 L108 141 L108 200 L92 200Z" fill="#fff"/><path d="M70 141 L92 141 L94 200 L60 200Z M130 141 L108 141 L106 200 L140 200Z" fill="'+dk+'"/><line x1="100" y1="150" x2="100" y2="200" stroke="#bbb" stroke-width="2" stroke-dasharray="3 3"/><path d="M80 141 L92 160 L92 141Z M120 141 L108 160 L108 141Z" fill="'+shade(color,-45)+'"/>';
  if(style==='armor'){base='<defs>'+lingrad(u,'a',sp(0,'#f2f5ff')+sp(.5,'#9aa6c4')+sp(1,shade(color,-30)),1,1)+'</defs><path d="'+body+'" fill="url(#a'+u+')"/>';
    extra='<path d="M70 150 L130 150 L124 196 L76 196Z" fill="'+color+'" fill-opacity=".35" stroke="#e9eeff" stroke-width="2"/><path d="'+starPath(100,172,10)+'" fill="#ffd23f" stroke="#fff" stroke-width="1"/><circle cx="100" cy="172" r="15" fill="none" stroke="#ffd23f" stroke-width="2"/><ellipse cx="50" cy="160" rx="18" ry="12" fill="url(#a'+u+')" stroke="#e9eeff" stroke-width="2"/><ellipse cx="150" cy="160" rx="18" ry="12" fill="url(#a'+u+')" stroke="#e9eeff" stroke-width="2"/>';}
  // light from top-left: highlight on left shoulder
  var hl=(style==='suit'||style==='armor')?'':'<path d="M44 170 Q46 152 70 145" fill="none" stroke="'+lt+'" stroke-opacity=".6" stroke-width="5" stroke-linecap="round"/>';
  return base+hl+extra;
}
function hairBack(style,c){
  if(style==='long') return '<path d="M50 150 Q40 70 100 36 Q160 70 150 150 Z" fill="'+shade(c,-15)+'"/>';
  if(style==='ponytail') return '<path d="M136 56 Q184 74 164 146 Q154 116 132 92Z" fill="'+shade(c,-12)+'"/>';
  return '';
}
function hairLayer(style,c,u){
  if(style==='none') return '';
  var hi=shade(c,30), out='';
  if(style==='buzz') out='<path d="M56 80 Q54 40 100 38 Q146 40 144 80 Q140 54 100 50 Q60 54 56 80 Z" fill="'+c+'" fill-opacity=".85"/>';
  else if(style==='short') out='<path d="M54 86 Q50 36 100 34 Q150 36 146 86 Q150 60 128 50 Q100 40 72 50 Q50 60 54 86 Z" fill="'+c+'"/>';
  else if(style==='side') out='<path d="M54 88 Q48 34 104 33 Q152 38 146 84 Q140 56 114 50 Q118 66 88 70 Q64 72 54 88 Z" fill="'+c+'"/>';
  else if(style==='spiky') out='<path d="M56 70 L58 40 L72 60 L84 32 L96 58 L100 30 L104 58 L116 32 L128 60 L142 40 L144 72 Q100 48 56 70 Z" fill="'+c+'"/>';
  else if(style==='ponytail') out='<path d="M54 84 Q52 40 100 38 Q148 40 146 84 Q140 56 100 52 Q60 56 54 84 Z" fill="'+c+'"/><rect x="134" y="54" width="10" height="12" rx="3" fill="#ff3d9a" transform="rotate(30 139 60)"/>';
  else if(style==='wavy') out='<path d="M50 96 Q44 38 100 32 Q156 38 150 96 Q144 72 136 74 Q130 56 118 64 Q108 50 98 62 Q86 50 78 66 Q66 58 62 76 Q54 78 50 96 Z" fill="'+c+'"/>';
  else if(style==='long')  out='<path d="M54 86 Q50 40 100 36 Q150 40 146 86 Q140 58 100 52 Q60 58 54 86 Z" fill="'+c+'"/><path d="M52 90 Q46 120 56 148 L64 148 Q56 118 60 92Z M148 90 Q154 120 144 148 L136 148 Q144 118 140 92Z" fill="'+c+'"/>';
  else if(style==='bun')   out='<circle cx="100" cy="30" r="15" fill="'+c+'"/><path d="M54 84 Q52 44 100 42 Q148 44 146 84 Q140 58 100 54 Q60 58 54 84 Z" fill="'+c+'"/>';
  else if(style==='curly') out='<g fill="'+c+'"><circle cx="62" cy="64" r="16"/><circle cx="82" cy="46" r="18"/><circle cx="100" cy="40" r="18"/><circle cx="118" cy="46" r="18"/><circle cx="138" cy="64" r="16"/></g>';
  else if(style==='mohawk')out='<path d="M92 30 L108 30 L112 78 L88 78 Z" fill="'+c+'"/><path d="M92 30 L100 14 L108 30 Z" fill="'+c+'"/>';
  else if(style==='afro')  out='<g fill="'+c+'"><circle cx="100" cy="46" r="42"/><circle cx="58" cy="60" r="22"/><circle cx="142" cy="60" r="22"/></g>';
  else if(style==='flame') return '<defs>'+lingrad(u,'f',sp(0,'#fff27a')+sp(.45,'#ff9a3d')+sp(1,c))+'</defs><path d="M56 80 Q48 50 64 38 Q64 56 76 52 Q70 28 92 14 Q90 38 102 36 Q104 12 124 6 Q116 32 128 40 Q142 28 148 44 Q152 62 144 82 Q100 50 56 80 Z" fill="url(#f'+u+')"/><path d="M80 52 Q84 36 94 30 Q92 46 100 46 Q104 30 114 24 Q112 42 120 50" fill="none" stroke="#fff6b0" stroke-opacity=".7" stroke-width="3" stroke-linecap="round"/>';
  else return '';
  // shine strand
  return out+'<path d="M74 50 Q88 42 104 42" fill="none" stroke="'+hi+'" stroke-opacity=".55" stroke-width="4" stroke-linecap="round"/>';
}
function browsLayer(style,c){
  var d=shade(c,-10), L=80, R=120;
  if(style==='bold') return '<g stroke="'+d+'" stroke-width="6" stroke-linecap="round" fill="none"><path d="M'+(L-10)+' 76 L'+(L+9)+' 74"/><path d="M'+(R-9)+' 74 L'+(R+10)+' 76"/></g>';
  if(style==='arched') return '<g stroke="'+d+'" stroke-width="3.5" stroke-linecap="round" fill="none"><path d="M'+(L-10)+' 76 Q'+L+' 64 '+(L+9)+' 72"/><path d="M'+(R-9)+' 72 Q'+R+' 64 '+(R+10)+' 76"/></g>';
  return '<g stroke="'+d+'" stroke-width="3.5" stroke-linecap="round" fill="none"><path d="M'+(L-9)+' 76 Q'+L+' 71 '+(L+9)+' 75"/><path d="M'+(R-9)+' 75 Q'+R+' 71 '+(R+9)+' 76"/></g>';
}
function eyesLayer(style,color,skin){
  var L=80,R=120,Y=92;
  function one(x){
    if(style==='round') return '<ellipse cx="'+x+'" cy="'+Y+'" rx="9" ry="11" fill="#fff"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="6" fill="'+color+'"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="3" fill="#1a1020"/><circle cx="'+(x-2)+'" cy="'+(Y-2)+'" r="1.6" fill="#fff"/>';
    if(style==='wide') return '<ellipse cx="'+x+'" cy="'+Y+'" rx="11" ry="13" fill="#fff"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="7.5" fill="'+color+'"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="3.8" fill="#1a1020"/><circle cx="'+(x-3)+'" cy="'+(Y-3)+'" r="2.2" fill="#fff"/>';
    if(style==='dot') return '<circle cx="'+x+'" cy="'+Y+'" r="5" fill="#1a1020"/><circle cx="'+(x-1.5)+'" cy="'+(Y-1.5)+'" r="1.4" fill="#fff"/>';
    if(style==='happy') return '<path d="M'+(x-9)+' '+(Y+2)+' Q'+x+' '+(Y-10)+' '+(x+9)+' '+(Y+2)+'" fill="none" stroke="#1a1020" stroke-width="3.5" stroke-linecap="round"/>';
    if(style==='sleepy')return '<path d="M'+(x-9)+' '+Y+' Q'+x+' '+(Y+6)+' '+(x+9)+' '+Y+'" fill="none" stroke="#1a1020" stroke-width="3.5" stroke-linecap="round"/>';
    if(style==='cool') return '<ellipse cx="'+x+'" cy="'+(Y+2)+'" rx="9" ry="8" fill="#fff"/><circle cx="'+x+'" cy="'+(Y+3)+'" r="5.5" fill="'+color+'"/><circle cx="'+x+'" cy="'+(Y+3)+'" r="2.6" fill="#1a1020"/><path d="M'+(x-11)+' '+(Y-8)+' L'+(x+11)+' '+(Y-8)+' L'+(x+11)+' '+(Y+1)+' L'+(x-11)+' '+(Y+1)+'Z" fill="'+skin+'"/><line x1="'+(x-10)+'" y1="'+(Y+1)+'" x2="'+(x+10)+'" y2="'+(Y+1)+'" stroke="#1a1020" stroke-width="3" stroke-linecap="round"/>';
    if(style==='anime') return '<ellipse cx="'+x+'" cy="'+(Y+1)+'" rx="9" ry="13" fill="#fff"/><ellipse cx="'+x+'" cy="'+(Y+3)+'" rx="7" ry="10" fill="'+color+'"/><ellipse cx="'+x+'" cy="'+(Y+5)+'" rx="3.5" ry="5" fill="#1a1020"/><circle cx="'+(x-3)+'" cy="'+(Y-2)+'" r="2.8" fill="#fff"/><circle cx="'+(x+3)+'" cy="'+(Y+7)+'" r="1.4" fill="#fff"/><path d="M'+(x-11)+' '+(Y-9)+' Q'+x+' '+(Y-16)+' '+(x+11)+' '+(Y-9)+'" fill="none" stroke="#1a1020" stroke-width="3.5" stroke-linecap="round"/>';
    if(style==='star')  return '<path d="'+starPath(x,Y,10)+'" fill="'+color+'"/><circle cx="'+(x-2)+'" cy="'+(Y-2)+'" r="1.6" fill="#fff"/>';
    if(style==='heart') return '<path d="'+heartPath(x,Y,8)+'" fill="'+color+'"/>';
    if(style==='robot') return '<circle cx="'+x+'" cy="'+Y+'" r="13" fill="'+color+'" fill-opacity=".22"/><rect x="'+(x-10)+'" y="'+(Y-5)+'" width="20" height="10" rx="5" fill="#15121f"/><rect x="'+(x-8)+'" y="'+(Y-3)+'" width="16" height="6" rx="3" fill="'+color+'"/><rect x="'+(x-6)+'" y="'+(Y-2)+'" width="5" height="2" rx="1" fill="#fff" fill-opacity=".85"/>';
    return '';
  }
  if(style==='wink') return '<path d="M'+(L-9)+' '+Y+' Q'+L+' '+(Y+6)+' '+(L+9)+' '+Y+'" fill="none" stroke="#1a1020" stroke-width="3.5" stroke-linecap="round"/>'+eyeRound(R,Y,color);
  return one(L)+one(R);
}
function eyeRound(x,Y,color){return '<ellipse cx="'+x+'" cy="'+Y+'" rx="9" ry="11" fill="#fff"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="6" fill="'+color+'"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="3" fill="#1a1020"/><circle cx="'+(x-2)+'" cy="'+(Y-2)+'" r="1.6" fill="#fff"/>';}
function mouthLayer(style){
  if(style==='grin') return '<path d="M86 116 Q100 132 114 116 Z" fill="#6b1f2f" stroke="#9c3b4e" stroke-width="2" stroke-linejoin="round"/><path d="M88 117 L112 117 L110 121 L90 121Z" fill="#fff"/>';
  if(style==='open') return '<ellipse cx="100" cy="121" rx="7" ry="8" fill="#6b1f2f" stroke="#9c3b4e" stroke-width="2"/><ellipse cx="100" cy="125" rx="4" ry="3" fill="#ff7a8a"/>';
  if(style==='flat') return '<path d="M90 120 L110 120" stroke="#9c3b4e" stroke-width="3" stroke-linecap="round"/>';
  if(style==='tongue') return '<path d="M88 118 Q100 128 112 118" fill="none" stroke="#9c3b4e" stroke-width="3" stroke-linecap="round"/><path d="M98 123 Q98 132 104 132 Q110 132 109 122Z" fill="#ff6b81" stroke="#d94f6a" stroke-width="1.5"/>';
  if(style==='fangs') return '<path d="M86 116 Q100 132 114 116 Z" fill="#6b1f2f" stroke="#9c3b4e" stroke-width="2" stroke-linejoin="round"/><path d="M90 117 L94 117 L92 124Z M106 117 L110 117 L108 124Z" fill="#fff"/>';
  return '<path d="M88 118 Q100 128 112 118" fill="none" stroke="#9c3b4e" stroke-width="3" stroke-linecap="round"/>';
}
function extraLayer(style,skinDk,hairColor){
  if(style==='freckles'){var f='',pts=[[66,106],[72,110],[62,112],[70,116],[134,106],[128,110],[138,112],[130,116]],i;for(i=0;i<pts.length;i++)f+='<circle cx="'+pts[i][0]+'" cy="'+pts[i][1]+'" r="1.8"/>';return '<g fill="'+shade(skinDk,-15)+'" fill-opacity=".8">'+f+'</g>';}
  if(style==='blush') return '<ellipse cx="68" cy="110" rx="9" ry="5" fill="#ff6b8a" fill-opacity=".45"/><ellipse cx="132" cy="110" rx="9" ry="5" fill="#ff6b8a" fill-opacity=".45"/>';
  if(style==='bandage') return '<g transform="rotate(-25 132 108)"><rect x="118" y="103" width="28" height="10" rx="4" fill="#f5d4a8" stroke="#d9b180" stroke-width="1"/><rect x="128" y="103" width="8" height="10" fill="#e8c393"/></g>';
  if(style==='mustache') return '<path d="M100 110 Q90 104 80 110 Q86 116 100 112 Q114 116 120 110 Q110 104 100 110Z" fill="'+shade(hairColor,-10)+'"/>';
  if(style==='facepaint') return '<g stroke="#ff3d9a" stroke-width="3.5" stroke-linecap="round"><line x1="60" y1="104" x2="74" y2="106"/><line x1="60" y1="112" x2="74" y2="113"/><line x1="140" y1="104" x2="126" y2="106"/><line x1="140" y1="112" x2="126" y2="113"/></g>';
  if(style==='sparkle') return '<g><path d="'+starPath(30,40,9)+'" fill="#ffd23f"/><path d="'+starPath(170,58,7)+'" fill="#fff"/><path d="'+starPath(26,120,6)+'" fill="#fff"/><path d="'+starPath(176,124,9)+'" fill="#ffd23f"/><path d="'+starPath(152,22,5)+'" fill="#3ef0ff"/></g>';
  return '';
}
function glassesLayer(style,u){
  var L=80,R=120,Y=92;
  if(style==='none') return '';
  if(style==='round') return '<g fill="none" stroke="#2a2440" stroke-width="3"><circle cx="'+L+'" cy="'+Y+'" r="13"/><circle cx="'+R+'" cy="'+Y+'" r="13"/><line x1="'+(L+13)+'" y1="'+Y+'" x2="'+(R-13)+'" y2="'+Y+'"/></g>';
  if(style==='square')return '<g fill="none" stroke="#2a2440" stroke-width="3"><rect x="'+(L-13)+'" y="'+(Y-11)+'" width="26" height="22" rx="4"/><rect x="'+(R-13)+'" y="'+(Y-11)+'" width="26" height="22" rx="4"/><line x1="'+(L+13)+'" y1="'+Y+'" x2="'+(R-13)+'" y2="'+Y+'"/></g>';
  if(style==='sun')   return '<g><rect x="'+(L-14)+'" y="'+(Y-11)+'" width="28" height="22" rx="7" fill="#15121f"/><rect x="'+(R-14)+'" y="'+(Y-11)+'" width="28" height="22" rx="7" fill="#15121f"/><line x1="'+(L+14)+'" y1="'+(Y-6)+'" x2="'+(R-14)+'" y2="'+(Y-6)+'" stroke="#15121f" stroke-width="4"/><path d="M'+(L-9)+' '+(Y-6)+' L'+(L-3)+' '+(Y-6)+'" stroke="#fff" stroke-opacity=".5" stroke-width="2.5" stroke-linecap="round"/></g>';
  if(style==='stars') return '<g><rect x="'+(L-14)+'" y="'+(Y-12)+'" width="28" height="24" rx="5" fill="#15121f" fill-opacity=".55" stroke="#ffd23f" stroke-width="2"/><rect x="'+(R-14)+'" y="'+(Y-12)+'" width="28" height="24" rx="5" fill="#15121f" fill-opacity=".55" stroke="#ffd23f" stroke-width="2"/><path d="'+starPath(L,Y,6)+'" fill="#ffd23f"/><path d="'+starPath(R,Y,6)+'" fill="#ffd23f"/><line x1="'+(L+14)+'" y1="'+Y+'" x2="'+(R-14)+'" y2="'+Y+'" stroke="#ffd23f" stroke-width="2"/></g>';
  if(style==='monocle') return '<g><circle cx="'+R+'" cy="'+Y+'" r="13" fill="#fff" fill-opacity=".12" stroke="#d4a017" stroke-width="3"/><path d="M'+(R+10)+' '+(Y+9)+' Q'+(R+20)+' '+(Y+30)+' '+(R+12)+' '+(Y+48)+'" fill="none" stroke="#d4a017" stroke-width="1.5"/></g>';
  if(style==='visor') return '<defs>'+lingrad(u,'vz',sp(0,'#3ef0ff')+sp(1,'#ff3d9a'),1,0)+'</defs><rect x="58" y="80" width="84" height="24" rx="12" fill="url(#vz'+u+')" fill-opacity=".88" stroke="#15121f" stroke-width="2.5"/><path d="M66 86 L96 86" stroke="#fff" stroke-opacity=".7" stroke-width="3" stroke-linecap="round"/>';
  return '';
}
function hatLayer(style,color){
  var dk=shade(color,-28);
  if(style==='cap') return '<path d="M52 74 Q50 28 100 28 Q150 28 148 74 Z" fill="'+color+'"/><path d="M100 68 Q150 60 180 76 Q152 84 100 76Z" fill="'+dk+'"/><circle cx="100" cy="29" r="4" fill="'+dk+'"/><path d="M72 40 Q86 32 100 32" fill="none" stroke="#fff" stroke-opacity=".35" stroke-width="4" stroke-linecap="round"/>';
  if(style==='beanie') return '<path d="M52 76 Q50 24 100 24 Q150 24 148 76 Z" fill="'+color+'"/><g stroke="'+dk+'" stroke-width="2" stroke-opacity=".5"><line x1="76" y1="34" x2="74" y2="66"/><line x1="100" y1="28" x2="100" y2="66"/><line x1="124" y1="34" x2="126" y2="66"/></g><rect x="48" y="64" width="104" height="16" rx="8" fill="'+dk+'"/><circle cx="100" cy="20" r="10" fill="'+dk+'"/>';
  if(style==='headphones') return '<path d="M50 92 Q48 28 100 28 Q152 28 150 92" fill="none" stroke="#2a2440" stroke-width="8" stroke-linecap="round"/><rect x="38" y="78" width="20" height="32" rx="9" fill="'+color+'" stroke="#2a2440" stroke-width="3"/><rect x="142" y="78" width="20" height="32" rx="9" fill="'+color+'" stroke="#2a2440" stroke-width="3"/>';
  if(style==='party') return '<path d="M100 0 L126 48 L74 48Z" fill="'+color+'"/><path d="M89 20 L111 20 L114 27 L86 27Z M81 35 L119 35 L122 42 L78 42Z" fill="#fff" fill-opacity=".7"/><circle cx="100" cy="2" r="7" fill="#ffd23f"/>';
  if(style==='crown') return '<path d="M64 48 L62 16 L82 34 L100 8 L118 34 L138 16 L136 48 Z" fill="#ffd23f" stroke="#c79a00" stroke-width="2.5" stroke-linejoin="round"/><rect x="64" y="40" width="72" height="9" fill="#f0b800"/><circle cx="100" cy="44" r="4.5" fill="#ff3d9a"/><circle cx="80" cy="44" r="3.5" fill="#3ef0ff"/><circle cx="120" cy="44" r="3.5" fill="#5cf2b4"/><circle cx="62" cy="16" r="3" fill="#fff6b0"/><circle cx="100" cy="8" r="3" fill="#fff6b0"/><circle cx="138" cy="16" r="3" fill="#fff6b0"/>';
  if(style==='halo') return '<ellipse cx="100" cy="20" rx="38" ry="11" fill="none" stroke="#fff3a6" stroke-opacity=".45" stroke-width="12"/><ellipse cx="100" cy="20" rx="36" ry="10" fill="none" stroke="#ffe066" stroke-width="5"/>';
  return '';
}

function draw(look){
  var s=normalize(look), u=++uid, skin=s.skin, skinDk=shade(skin,-18), skinLt=shade(skin,22);
  return '<svg viewBox="0 0 200 200" xmlns="http://www.w3.org/2000/svg">'
    +bgLayer(s.bg,u)
    +hairBack(s.hair,s.hairColor)
    +shirtLayer(s.shirt,s.shirtColor,u)
    +'<rect x="89" y="116" width="22" height="28" rx="6" fill="'+skinDk+'"/>'
    +'<ellipse cx="54" cy="94" rx="8" ry="10" fill="'+skin+'"/><ellipse cx="55" cy="95" rx="3.5" ry="5" fill="'+skinDk+'" fill-opacity=".6"/>'
    +'<ellipse cx="146" cy="94" rx="8" ry="10" fill="'+skin+'"/><ellipse cx="145" cy="95" rx="3.5" ry="5" fill="'+skinDk+'" fill-opacity=".6"/>'
    +'<defs><radialGradient id="sk'+u+'" cx=".4" cy=".35" r=".75">'+sp(0,skinLt)+sp(.55,skin)+sp(1,skinDk)+'</radialGradient></defs>'
    +'<ellipse cx="100" cy="88" rx="46" ry="50" fill="url(#sk'+u+')"/>'
    +browsLayer(s.brows,s.hairColor)
    +eyesLayer(s.eyes,s.eyeColor,skin)
    +'<path d="M97 104 Q100 108 103 104" fill="none" stroke="'+skinDk+'" stroke-width="2.5" stroke-linecap="round"/>'
    +mouthLayer(s.mouth)
    +extraLayer(s.extra,skinDk,s.hairColor)
    +glassesLayer(s.glasses,u)
    +hairLayer(s.hair,s.hairColor,u)
    +hatLayer(s.hat,s.shirtColor)
    +'</svg>';
}

/* ---- persistence (stored on the live profile, alongside avatar/color) ---- */
function readProfile(){try{return JSON.parse(localStorage.getItem('kuzey:profile'))||{};}catch(e){return {};}}
function get(){return normalize(readProfile().look);}
function has(){var p=readProfile();return !!(p.look&&typeof p.look==='object');}
function set(look){try{var p=readProfile();p.look=normalize(look);localStorage.setItem('kuzey:profile',JSON.stringify(p));return true;}catch(e){return false;}}

window.KZLOOK={
  CAT:CAT, C:C, LABELS:LABELS, COLOR_CATS:COLOR_CATS, TIER_RANK:TIER_RANK, DEFAULT:DEFAULT,
  FREE_FOR_NOW:true,                 // flip to false when Premium/Pro tiers go live (coin items always need coins)
  normalize:normalize, draw:draw, get:get, set:set, has:has,
  itemOf:itemOf, coinId:coinId, coinItem:coinItem, ownsCoin:ownsCoin,
  labelOf:function(cat,id){return COLOR_CATS[cat]?'':(LABELS[id]||id);}
};
})();
