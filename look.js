/* look.js — shared avatar-character system for Kuzey Arcade.
   Exposes window.KZLOOK: catalog, SVG renderer, and save/load to kuzey:profile.look.
   A custom "look" is an enhancement layered on top of the classic emoji avatar;
   where no look is saved, the site keeps using the emoji. */
(function(){
'use strict';

var TIER_RANK={free:0,premium:1,pro:2};

var CAT=[
  {id:'bg',        label:'Background'},
  {id:'skin',      label:'Skin'},
  {id:'hair',      label:'Hair'},
  {id:'hairColor', label:'Hair colour'},
  {id:'eyes',      label:'Eyes'},
  {id:'eyeColor',  label:'Eye colour'},
  {id:'glasses',   label:'Glasses'},
  {id:'shirt',     label:'Shirt'},
  {id:'shirtColor',label:'Shirt colour'}
];
var C={
  bg:[
    {id:'night',tier:'free'},{id:'slate',tier:'free'},{id:'sky',tier:'free'},{id:'mint',tier:'free'},
    {id:'sunset',tier:'premium'},{id:'ocean',tier:'premium'},{id:'candy',tier:'premium'},
    {id:'neon',tier:'pro'},{id:'stars',tier:'pro'},{id:'rainbow',tier:'pro'}
  ],
  skin:[
    {id:'#ffe0bd',tier:'free'},{id:'#f1c9a0',tier:'free'},{id:'#e0ac69',tier:'free'},
    {id:'#c68642',tier:'free'},{id:'#8d5524',tier:'free'},{id:'#5a3825',tier:'free'},
    {id:'#bdeecb',tier:'premium'},{id:'#cbb6ff',tier:'pro'},{id:'#b8c0cc',tier:'pro'}
  ],
  hair:[
    {id:'none',tier:'free'},{id:'short',tier:'free'},{id:'spiky',tier:'free'},
    {id:'long',tier:'premium'},{id:'bun',tier:'premium'},{id:'curly',tier:'premium'},
    {id:'mohawk',tier:'pro'},{id:'afro',tier:'pro'}
  ],
  hairColor:[
    {id:'#2b1b0e',tier:'free'},{id:'#4a2c14',tier:'free'},{id:'#e6c067',tier:'free'},
    {id:'#d94f4f',tier:'free'},{id:'#9b9b9b',tier:'free'},
    {id:'#3ef0ff',tier:'premium'},{id:'#ff3d9a',tier:'pro'},{id:'#9b5cff',tier:'pro'}
  ],
  eyes:[
    {id:'round',tier:'free'},{id:'happy',tier:'free'},{id:'sleepy',tier:'free'},
    {id:'wink',tier:'premium'},{id:'star',tier:'pro'},{id:'heart',tier:'pro'}
  ],
  eyeColor:[
    {id:'#5a3b1a',tier:'free'},{id:'#2b6fd6',tier:'free'},{id:'#3a9b4a',tier:'free'},
    {id:'#8a6d2b',tier:'premium'},{id:'#3ef0ff',tier:'pro'},{id:'#ffd23f',tier:'pro'}
  ],
  glasses:[
    {id:'none',tier:'free'},{id:'round',tier:'free'},
    {id:'square',tier:'premium'},{id:'sun',tier:'pro'},{id:'stars',tier:'pro'}
  ],
  shirt:[
    {id:'tee',tier:'free'},{id:'stripes',tier:'free'},{id:'tank',tier:'free'},
    {id:'hoodie',tier:'premium'},{id:'collar',tier:'premium'},
    {id:'suit',tier:'pro'},{id:'hero',tier:'pro'}
  ],
  shirtColor:[
    {id:'#ffffff',tier:'free'},{id:'#3b3570',tier:'free'},{id:'#d94f4f',tier:'free'},{id:'#2b6fd6',tier:'free'},
    {id:'#ffd23f',tier:'premium'},{id:'#3ef0ff',tier:'pro'},{id:'#ff3d9a',tier:'pro'}
  ]
};
var COLOR_CATS={skin:1,hairColor:1,eyeColor:1,shirtColor:1};
var LABELS={
  night:'Night',slate:'Slate',sky:'Sky',mint:'Mint',sunset:'Sunset',ocean:'Ocean',candy:'Candy',neon:'Neon',stars:'Stars',rainbow:'Rainbow',
  none:'None',short:'Short',spiky:'Spiky',long:'Long',bun:'Bun',curly:'Curly',mohawk:'Mohawk',afro:'Afro',
  round:'Round',happy:'Happy',sleepy:'Sleepy',wink:'Wink',star:'Star',heart:'Heart',square:'Square',sun:'Shades',
  tee:'T-shirt',stripes:'Stripes',tank:'Tank',hoodie:'Hoodie',collar:'Collar',suit:'Suit',hero:'Hero'
};
var DEFAULT={bg:'sky',skin:'#f1c9a0',hair:'short',hairColor:'#4a2c14',eyes:'round',eyeColor:'#5a3b1a',glasses:'none',shirt:'tee',shirtColor:'#3ef0ff'};

function normalize(look){
  var s={}, i, cat, ok;
  for(i=0;i<CAT.length;i++){
    cat=CAT[i].id;
    ok=look && look[cat] && C[cat].some(function(o){return o.id===look[cat];});
    s[cat]= ok ? look[cat] : DEFAULT[cat];
  }
  return s;
}

/* ---- drawing ---- */
var uid=0;
function starPath(cx,cy,r){var p='',i,ang,rr;for(i=0;i<10;i++){ang=-Math.PI/2+i*Math.PI/5;rr=i%2?r*0.45:r;p+=(i?'L':'M')+(cx+rr*Math.cos(ang)).toFixed(1)+' '+(cy+rr*Math.sin(ang)).toFixed(1);}return p+'Z';}
function heartPath(cx,cy,s){return 'M'+cx+' '+(cy+s*0.9)+' C '+(cx-s*1.2)+' '+(cy-s*0.3)+', '+(cx-s*0.5)+' '+(cy-s*1.1)+', '+cx+' '+(cy-s*0.35)+' C '+(cx+s*0.5)+' '+(cy-s*1.1)+', '+(cx+s*1.2)+' '+(cy-s*0.3)+', '+cx+' '+(cy+s*0.9)+' Z';}
function shade(hex,amt){var h=hex.replace('#','');var n=parseInt(h.length===3?h.split('').map(function(c){return c+c;}).join(''):h,16);var r=(n>>16)&255,g=(n>>8)&255,b=n&255,f=amt/100;function adj(v){return Math.max(0,Math.min(255,Math.round(v+(amt<0?v:255-v)*f)));}return '#'+[adj(r),adj(g),adj(b)].map(function(v){return v.toString(16).padStart(2,'0');}).join('');}

function bgLayer(id,u){
  var solid={night:'#0b0820',slate:'#2a2550',sky:'#4aa3ff',mint:'#57d6a0'};
  if(solid[id]) return '<rect width="200" height="200" fill="'+solid[id]+'"/>';
  function defs(g){return '<defs><linearGradient id="g'+u+'" x1="0" y1="0" x2="0" y2="1">'+g+'</linearGradient></defs><rect width="200" height="200" fill="url(#g'+u+')"/>';}
  if(id==='sunset') return defs('<stop offset="0" stop-color="#ff8a5c"/><stop offset="1" stop-color="#ff3d9a"/>');
  if(id==='ocean')  return defs('<stop offset="0" stop-color="#2bd6e0"/><stop offset="1" stop-color="#2b6fd6"/>');
  if(id==='candy')  return defs('<stop offset="0" stop-color="#ff9ad2"/><stop offset="1" stop-color="#9b5cff"/>');
  if(id==='rainbow') return '<defs><linearGradient id="g'+u+'" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#ff6b81"/><stop offset=".3" stop-color="#ffd23f"/><stop offset=".6" stop-color="#5cf2b4"/><stop offset="1" stop-color="#3ef0ff"/></linearGradient></defs><rect width="200" height="200" fill="url(#g'+u+')"/>';
  if(id==='neon'){var lines='',i,p;for(i=1;i<10;i++){p=i*20;lines+='<line x1="0" y1="'+p+'" x2="200" y2="'+p+'" stroke="#3ef0ff" stroke-opacity=".18"/><line x1="'+p+'" y1="0" x2="'+p+'" y2="200" stroke="#ff3d9a" stroke-opacity=".12"/>';}return '<rect width="200" height="200" fill="#0d0a26"/>'+lines;}
  if(id==='stars'){var st='',pts=[[30,40],[60,25],[150,35],[170,70],[40,90],[120,20],[90,55],[165,130],[25,150]],k;for(k=0;k<pts.length;k++)st+='<circle cx="'+pts[k][0]+'" cy="'+pts[k][1]+'" r="'+(1+((pts[k][0]+pts[k][1])%3))+'" fill="#fff" fill-opacity=".9"/>';return '<rect width="200" height="200" fill="#120d33"/>'+st;}
  return '<rect width="200" height="200" fill="#0b0820"/>';
}
function shirtLayer(style,color){
  var dk=shade(color,-26);
  var base='<path d="M40 200 L40 170 Q40 150 70 142 L130 142 Q160 150 160 170 L160 200 Z" fill="'+color+'"/>';
  var extra='';
  if(style==='stripes') extra='<g fill="'+dk+'"><rect x="40" y="156" width="120" height="7"/><rect x="40" y="172" width="120" height="7"/><rect x="40" y="188" width="120" height="7"/></g>';
  if(style==='tank') base='<path d="M60 200 L60 168 Q60 150 84 146 L116 146 Q140 150 140 168 L140 200 Z" fill="'+color+'"/>';
  if(style==='hoodie') extra='<path d="M62 146 Q100 132 138 146 L138 158 Q100 148 62 158 Z" fill="'+dk+'"/><rect x="84" y="176" width="32" height="18" rx="4" fill="'+dk+'"/><line x1="92" y1="146" x2="92" y2="168" stroke="'+dk+'" stroke-width="3"/><line x1="108" y1="146" x2="108" y2="168" stroke="'+dk+'" stroke-width="3"/>';
  if(style==='collar') extra='<path d="M86 142 L100 158 L114 142 L108 142 L100 150 L92 142 Z" fill="'+dk+'"/>';
  if(style==='suit'){base='<path d="M40 200 L40 170 Q40 150 70 142 L130 142 Q160 150 160 170 L160 200 Z" fill="#23204a"/>';extra='<path d="M86 142 L100 170 L114 142 Z" fill="#fff"/><path d="M96 142 L100 156 L104 142 Z" fill="'+color+'"/><path d="M78 144 L100 172 L74 180 Z" fill="#1a1838"/><path d="M122 144 L100 172 L126 180 Z" fill="#1a1838"/>';}
  if(style==='hero') extra='<circle cx="100" cy="172" r="15" fill="#fff"/><path d="'+starPath(100,172,11)+'" fill="'+color+'"/>';
  return base+extra;
}
function hairLayer(style,c){
  if(style==='none') return '';
  if(style==='short') return '<path d="M54 86 Q50 36 100 34 Q150 36 146 86 Q150 60 128 50 Q100 40 72 50 Q50 60 54 86 Z" fill="'+c+'"/>';
  if(style==='spiky') return '<path d="M56 70 L58 40 L72 60 L84 32 L96 58 L100 30 L104 58 L116 32 L128 60 L142 40 L144 72 Q100 48 56 70 Z" fill="'+c+'"/>';
  if(style==='long')  return '<path d="M50 150 Q44 70 100 34 Q156 70 150 150 L136 150 Q150 84 100 62 Q50 84 64 150 Z" fill="'+c+'"/><path d="M54 86 Q50 40 100 36 Q150 40 146 86 Q140 58 100 52 Q60 58 54 86 Z" fill="'+c+'"/>';
  if(style==='bun')   return '<circle cx="100" cy="30" r="15" fill="'+c+'"/><path d="M54 84 Q52 44 100 42 Q148 44 146 84 Q140 58 100 54 Q60 58 54 84 Z" fill="'+c+'"/>';
  if(style==='curly') return '<g fill="'+c+'"><circle cx="62" cy="64" r="16"/><circle cx="82" cy="46" r="18"/><circle cx="100" cy="40" r="18"/><circle cx="118" cy="46" r="18"/><circle cx="138" cy="64" r="16"/></g>';
  if(style==='mohawk')return '<path d="M92 30 L108 30 L112 78 L88 78 Z" fill="'+c+'"/><path d="M92 30 L100 14 L108 30 Z" fill="'+c+'"/>';
  if(style==='afro')  return '<g fill="'+c+'"><circle cx="100" cy="46" r="42"/><circle cx="58" cy="60" r="22"/><circle cx="142" cy="60" r="22"/></g>';
  return '';
}
function eyesLayer(style,color){
  var L=80,R=120,Y=92;
  function one(x){
    if(style==='round') return '<ellipse cx="'+x+'" cy="'+Y+'" rx="9" ry="11" fill="#fff"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="6" fill="'+color+'"/><circle cx="'+x+'" cy="'+(Y+1)+'" r="3" fill="#1a1020"/><circle cx="'+(x-2)+'" cy="'+(Y-2)+'" r="1.6" fill="#fff"/>';
    if(style==='happy') return '<path d="M'+(x-9)+' '+(Y+2)+' Q'+x+' '+(Y-10)+' '+(x+9)+' '+(Y+2)+'" fill="none" stroke="#1a1020" stroke-width="3.5" stroke-linecap="round"/>';
    if(style==='sleepy')return '<path d="M'+(x-9)+' '+Y+' Q'+x+' '+(Y+6)+' '+(x+9)+' '+Y+'" fill="none" stroke="#1a1020" stroke-width="3.5" stroke-linecap="round"/>';
    if(style==='star')  return '<path d="'+starPath(x,Y,10)+'" fill="'+color+'"/><circle cx="'+(x-2)+'" cy="'+(Y-2)+'" r="1.6" fill="#fff"/>';
    if(style==='heart') return '<path d="'+heartPath(x,Y,8)+'" fill="'+color+'"/>';
    return '';
  }
  if(style==='wink') return '<path d="M'+(L-9)+' '+Y+' Q'+L+' '+(Y+6)+' '+(L+9)+' '+Y+'" fill="none" stroke="#1a1020" stroke-width="3.5" stroke-linecap="round"/>'+one(R);
  return one(L)+one(R);
}
function glassesLayer(style){
  var L=80,R=120,Y=92;
  if(style==='none') return '';
  if(style==='round') return '<g fill="none" stroke="#2a2440" stroke-width="3"><circle cx="'+L+'" cy="'+Y+'" r="13"/><circle cx="'+R+'" cy="'+Y+'" r="13"/><line x1="'+(L+13)+'" y1="'+Y+'" x2="'+(R-13)+'" y2="'+Y+'"/></g>';
  if(style==='square')return '<g fill="none" stroke="#2a2440" stroke-width="3"><rect x="'+(L-13)+'" y="'+(Y-11)+'" width="26" height="22" rx="4"/><rect x="'+(R-13)+'" y="'+(Y-11)+'" width="26" height="22" rx="4"/><line x1="'+(L+13)+'" y1="'+Y+'" x2="'+(R-13)+'" y2="'+Y+'"/></g>';
  if(style==='sun')   return '<g><rect x="'+(L-14)+'" y="'+(Y-11)+'" width="28" height="22" rx="7" fill="#15121f"/><rect x="'+(R-14)+'" y="'+(Y-11)+'" width="28" height="22" rx="7" fill="#15121f"/><line x1="'+(L+14)+'" y1="'+(Y-6)+'" x2="'+(R-14)+'" y2="'+(Y-6)+'" stroke="#15121f" stroke-width="4"/></g>';
  if(style==='stars') return '<g><rect x="'+(L-14)+'" y="'+(Y-12)+'" width="28" height="24" rx="5" fill="#15121f" fill-opacity=".55" stroke="#ffd23f" stroke-width="2"/><rect x="'+(R-14)+'" y="'+(Y-12)+'" width="28" height="24" rx="5" fill="#15121f" fill-opacity=".55" stroke="#ffd23f" stroke-width="2"/><path d="'+starPath(L,Y,6)+'" fill="#ffd23f"/><path d="'+starPath(R,Y,6)+'" fill="#ffd23f"/><line x1="'+(L+14)+'" y1="'+Y+'" x2="'+(R-14)+'" y2="'+Y+'" stroke="#ffd23f" stroke-width="2"/></g>';
  return '';
}

function draw(look){
  var s=normalize(look), u=++uid, skin=s.skin, skinDk=shade(skin,-18);
  return '<svg viewBox="0 0 200 200" xmlns="http://www.w3.org/2000/svg">'
    +bgLayer(s.bg,u)
    +shirtLayer(s.shirt,s.shirtColor)
    +'<rect x="90" y="118" width="20" height="26" fill="'+skinDk+'"/>'
    +'<ellipse cx="54" cy="94" rx="8" ry="10" fill="'+skin+'"/>'
    +'<ellipse cx="146" cy="94" rx="8" ry="10" fill="'+skin+'"/>'
    +'<ellipse cx="100" cy="88" rx="46" ry="50" fill="'+skin+'"/>'
    +eyesLayer(s.eyes,s.eyeColor)
    +'<path d="M97 104 Q100 108 103 104" fill="none" stroke="'+skinDk+'" stroke-width="2.5" stroke-linecap="round"/>'
    +'<path d="M88 118 Q100 128 112 118" fill="none" stroke="#9c3b4e" stroke-width="3" stroke-linecap="round"/>'
    +glassesLayer(s.glasses)
    +hairLayer(s.hair,s.hairColor)
    +'</svg>';
}

/* ---- persistence (stored on the live profile, alongside avatar/color) ---- */
function readProfile(){try{return JSON.parse(localStorage.getItem('kuzey:profile'))||{};}catch(e){return {};}}
function get(){return normalize(readProfile().look);}
function has(){var p=readProfile();return !!(p.look&&typeof p.look==='object');}
function set(look){try{var p=readProfile();p.look=normalize(look);localStorage.setItem('kuzey:profile',JSON.stringify(p));return true;}catch(e){return false;}}

window.KZLOOK={
  CAT:CAT, C:C, LABELS:LABELS, COLOR_CATS:COLOR_CATS, TIER_RANK:TIER_RANK, DEFAULT:DEFAULT,
  FREE_FOR_NOW:true,                 // flip to false when Premium/Pro tiers go live
  normalize:normalize, draw:draw, get:get, set:set, has:has,
  labelOf:function(cat,id){return COLOR_CATS[cat]?'':(LABELS[id]||id);}
};
})();
