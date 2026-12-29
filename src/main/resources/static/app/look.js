/* Фон приложения: готовые варианты или своя картинка. Всё хранится только на этом устройстве. */
(function(){
"use strict";
var KEY="wa_look",IMG="wa_bg_img",root=document.documentElement;
function $(id){return document.getElementById(id);}
function get(k){try{return localStorage.getItem(k);}catch(e){return null;}}
function put(k,v){try{if(v==null)localStorage.removeItem(k);else localStorage.setItem(k,v);return true;}catch(e){return false;}}
var P={bg:"none",veil:55,btn:"color",hue:null,sat:0,blur:0};
try{Object.assign(P,JSON.parse(get(KEY)||"{}"));}catch(e){}
var image=get(IMG),lang="ru";
if(P.bg==="photo"&&!image)P.bg="none";
function stars(){var a=[],s=7;for(var i=0;i<26;i++){s=(s*9301+49297)%233280;var x=(s%100);s=(s*9301+49297)%233280;var y=(s%100);
a.push("radial-gradient("+(i%5?1:1.6)+"px "+(i%5?1:1.6)+"px at "+x+"% "+y+"%,#fff 98%,transparent)");}return a.join(",");}
function svg(body){return 'url("data:image/svg+xml,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 800" preserveAspectRatio="xMidYMid slice">'+body+'</svg>')+'")';}
function sky(a,b){return '<linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="'+a+'"/><stop offset="1" stop-color="'+b+'"/></linearGradient><rect width="400" height="800" fill="url(#s)"/>';}
function rnd(seed){return function(){seed=(seed*9301+49297)%233280;return seed/233280;};}
function hill(y,amp,color,seed){var r=rnd(seed),d="M0 800V"+y;for(var x=0;x<=400;x+=50)d+="L"+x+" "+Math.round(y-r()*amp);return '<path fill="'+color+'" d="'+d+'V800Z"/>';}
function dots(n,seed,color,max,h){var r=rnd(seed),o="";for(var i=0;i<n;i++)o+='<circle cx="'+Math.round(r()*400)+'" cy="'+Math.round(r()*h)+'" r="'+(r()*max+.4).toFixed(1)+'" fill="'+color+'" opacity="'+(r()*.6+.4).toFixed(2)+'"/>';return o;}
function town(y,color,seed){var r=rnd(seed),o="",x=0;while(x<400){var w=24+Math.round(r()*34),h=60+Math.round(r()*190);
o+='<rect x="'+x+'" y="'+(y-h)+'" width="'+w+'" height="'+(h+800-y)+'" fill="'+color+'"/>';
for(var wy=y-h+10;wy<y+40;wy+=16)for(var wx=x+5;wx<x+w-6;wx+=10)if(r()>.68)o+='<rect x="'+wx+'" y="'+wy+'" width="4" height="6" fill="#ffd27a"/>';x+=w+3;}return o;}
function waves(){var o="",c=["#3d8fb8","#2a7aa6","#1b6492","#124f7c","#0b3b62"];for(var i=0;i<5;i++){var y=430+i*70;o+='<path fill="'+c[i]+'" d="M0 '+y+'Q50 '+(y-34)+' 100 '+y+'T200 '+y+'T300 '+y+'T400 '+y+'V800H0Z"/>';}return o;}
function contours(){var o="",r=rnd(5);[[90,170],[320,480],[60,690]].forEach(function(c){for(var i=1;i<9;i++)o+='<ellipse cx="'+c[0]+'" cy="'+c[1]+'" rx="'+(i*26+Math.round(r()*12))+'" ry="'+(i*19+Math.round(r()*10))+'" fill="none" stroke="#7fd8b0" stroke-opacity=".3" stroke-width="1.5" transform="rotate('+Math.round(r()*30-15)+' '+c[0]+' '+c[1]+')"/>';});return o;}
var PRESETS={
none:{ru:"Обычный",en:"Plain"},
stars:{ru:"Звёзды",en:"Stars",hue:228,sat:.6,css:stars()+",linear-gradient(170deg,#0a1130,#27346b)"},
aurora:{ru:"Сияние",en:"Aurora",hue:165,sat:.7,css:"radial-gradient(120% 60% at 15% 10%,#3ddc97 0,transparent 60%),radial-gradient(100% 70% at 90% 35%,#4f7df3 0,transparent 62%),radial-gradient(90% 60% at 40% 95%,#8b5cf6 0,transparent 65%),linear-gradient(#0b1c33,#10233f)"},
dawn:{ru:"Рассвет",en:"Dawn",hue:345,sat:.65,css:"radial-gradient(60% 35% at 70% 62%,#ffd98a 0,transparent 70%),linear-gradient(175deg,#3b3a7e 0,#a85a86 40%,#f29a6b 68%,#f7c98b)"},
ocean:{ru:"Океан",en:"Ocean",hue:200,sat:.75,css:"radial-gradient(90% 45% at 20% 0,#7fe3e0 0,transparent 65%),radial-gradient(120% 60% at 90% 100%,#0a3d6b 0,transparent 70%),linear-gradient(#2a9bc4,#0f5c93)"},
forest:{ru:"Лес",en:"Forest",hue:135,sat:.5,css:"radial-gradient(80% 50% at 80% 8%,#d9f2a6 0,transparent 60%),radial-gradient(130% 50% at 10% 100%,#0d3b25 0,transparent 70%),linear-gradient(#7fb77e,#1f6b47)"},
mountains:{ru:"Горы",en:"Mountains",hue:215,sat:.55,css:svg(sky("#27407a","#f0b9a0")+hill(520,170,"#6b77a8",3)+hill(610,130,"#42568a",11)+hill(700,100,"#1f2f55",29))},
city:{ru:"Город",en:"City",hue:265,sat:.55,css:svg(sky("#111538","#6a4178")+dots(60,7,"#fff",1.4,380)+town(640,"#241d4a",4)+town(730,"#120f2b",19))},
desert:{ru:"Пустыня",en:"Desert",hue:25,sat:.7,css:svg(sky("#f7a85c","#fde0a8")+'<circle cx="290" cy="240" r="62" fill="#fff2c4"/>'+hill(590,60,"#d98243",8)+hill(670,70,"#b4602f",15)+hill(750,50,"#83421f",23))},
sakura:{ru:"Сакура",en:"Sakura",hue:335,sat:.6,css:svg(sky("#f7c6d9","#fbeaf0")+dots(130,12,"#e5739d",6,800)+dots(70,31,"#fff",7,800))},
space:{ru:"Космос",en:"Space",hue:255,sat:.6,css:svg(sky("#05060f","#161040")+'<radialGradient id="n"><stop offset="0" stop-color="#b14fd8" stop-opacity=".7"/><stop offset="1" stop-color="#b14fd8" stop-opacity="0"/></radialGradient><circle cx="90" cy="250" r="230" fill="url(#n)"/>'+dots(170,41,"#fff",1.6,800)+'<circle cx="300" cy="590" r="74" fill="#3f6fd1"/><ellipse cx="300" cy="590" rx="125" ry="28" fill="none" stroke="#e9c37b" stroke-width="7" transform="rotate(-18 300 590)"/>')},
waves:{ru:"Волны",en:"Waves",hue:200,sat:.7,css:svg(sky("#bfe6ee","#6fb8cf")+'<circle cx="80" cy="190" r="52" fill="#fff6d6"/>'+waves())},
snow:{ru:"Снег",en:"Snow",hue:208,sat:.5,css:svg(sky("#5d7698","#c4d4e6")+hill(640,120,"#e4edf7",17)+hill(730,80,"#f8fbff",37)+dots(140,9,"#fff",2.6,800))},
map:{ru:"Рельеф",en:"Contours",hue:155,sat:.55,css:svg(sky("#0c2b2a","#123f38")+contours())},
sunset:{ru:"Закат",en:"Sunset",hue:12,sat:.7,css:"radial-gradient(70% 30% at 50% 72%,#ffe08a 0,transparent 70%),linear-gradient(#2b1855 0,#8e2f6b 45%,#e8603c 72%,#3a1030)"},
candy:{ru:"Карамель",en:"Candy",hue:290,sat:.65,css:"radial-gradient(90% 50% at 0 0,#ff9ac8 0,transparent 60%),radial-gradient(90% 50% at 100% 40%,#8ad8ff 0,transparent 60%),radial-gradient(100% 50% at 20% 100%,#ffd68a 0,transparent 65%),linear-gradient(#b9a2f5,#b9a2f5)"},
graphite:{ru:"Графит",en:"Graphite",hue:220,sat:.12,css:"repeating-linear-gradient(135deg,rgba(255,255,255,.05) 0 2px,transparent 2px 9px),linear-gradient(160deg,#3a3f47,#15171b)"},
photo:{ru:"Своя картинка",en:"My picture"}};
var TEXT={ru:{bg:"Фон",upload:"Загрузить картинку",change:"Заменить картинку",remove:"Убрать картинку",veil:"Приглушить фон",btn:"Кнопки",theme:"Как в теме",color:"Цвет фона",pic:"Картинка",note:"Фон хранится только на этом устройстве.",bad:"Не удалось открыть эту картинку",full:"Картинка не поместилась в память устройства"},
en:{bg:"Background",upload:"Upload a picture",change:"Change picture",remove:"Remove picture",veil:"Dim the background",btn:"Buttons",theme:"As theme",color:"Match",pic:"Picture",note:"The background is stored only on this device.",bad:"Could not open this picture",full:"The picture does not fit into device storage"}};

/* ---------- цвет кнопок под фон ---------- */
function hsl(h,s,l){var a=s*Math.min(l,1-l);function f(n){var k=(n+h/30)%12;return l-a*Math.max(-1,Math.min(k-3,9-k,1));}return [f(0),f(8),f(4)];}
function lum(c){return c.map(function(v){return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}).reduce(function(s,v,i){return s+v*[.2126,.7152,.0722][i];},0);}
/* подбираем светлоту, чтобы белый текст на кнопке читался в любом оттенке */
function accent(h,s,dark){var target=dark?.25:.16,lo=0,hi=1,c;
for(var i=0;i<20;i++){var m=(lo+hi)/2;c=hsl(h,s,m);if(lum(c)>target)hi=m;else lo=m;}
return "rgb("+c.map(function(v){return Math.round(v*255);}).join(",")+")";}
/* самый заметный насыщенный оттенок картинки */
function dominant(img){
var c=document.createElement("canvas");c.width=c.height=48;var g=c.getContext("2d");g.drawImage(img,0,0,48,48);
var d=g.getImageData(0,0,48,48).data,bins=[];for(var i=0;i<24;i++)bins.push({w:0,s:0,x:0,y:0});
for(i=0;i<d.length;i+=4){var r=d[i]/255,gg=d[i+1]/255,b=d[i+2]/255,max=Math.max(r,gg,b),min=Math.min(r,gg,b),l=(max+min)/2,delta=max-min;
if(delta<.08||l<.08||l>.95)continue;
var h=max===r?((gg-b)/delta+6)%6:max===gg?(b-r)/delta+2:(r-gg)/delta+4;h*=60;
var s=delta/(1-Math.abs(2*l-1)),w=delta*delta,bin=bins[Math.floor(h/15)%24];
bin.w+=w;bin.s+=s*w;bin.x+=Math.cos(h*Math.PI/180)*w;bin.y+=Math.sin(h*Math.PI/180)*w;}
var best=bins.reduce(function(a,b){return b.w>a.w?b:a;});
if(best.w<.5)return {hue:215,sat:.12};
return {hue:(Math.atan2(best.y,best.x)*180/Math.PI+360)%360,sat:Math.max(.45,Math.min(.85,best.s/best.w))};}

function apply(){
var on=P.bg!=="none"&&(P.bg!=="photo"||image),layer=$("bglayer"),css=P.bg==="photo"?'url("'+image+'")':on?PRESETS[P.bg].css:"";
root.classList.toggle("hasbg",!!on);
layer.style.backgroundImage=css;
root.style.setProperty("--veil",P.veil+"%");
blurUi();
/* оформление (панели и поля) в цветах картинки */
var st=document.body.style,dk=/\bdark/.test(document.body.className);
if(on&&P.ui==="bg"){var uh=Math.round(P.bg==="photo"?P.hue:PRESETS[P.bg].hue),us=Math.round(100*(P.bg==="photo"?P.sat:PRESETS[P.bg].sat)*.5);
st.setProperty("--bg","hsl("+uh+","+us+"%,"+(dk?9:93)+"%)");st.setProperty("--card","hsl("+uh+","+us+"%,"+(dk?16:98)+"%)");}
else{st.removeProperty("--bg");st.removeProperty("--card");}
var tint=on&&P.btn!=="theme",pic=on&&P.btn==="pic";
var hue=P.bg==="photo"?P.hue:on?PRESETS[P.bg].hue:null,sat=P.bg==="photo"?P.sat:on?PRESETS[P.bg].sat:0;
if(tint&&hue!=null)document.body.style.setProperty("--ac",accent(hue,sat,/\bdark/.test(document.body.className)));
else document.body.style.removeProperty("--ac");
root.classList.toggle("picbtn",!!pic);
if(pic)root.style.setProperty("--btnimg",css);else root.style.removeProperty("--btnimg");}
function blurUi(){root.style.setProperty("--blur",(P.blur||0)+"px");root.classList.toggle("hasblur",P.bg!=="none"&&P.blur>0);}
function save(){put(KEY,JSON.stringify(P));apply();sync(lang);}
function say(k){if(window.toast)window.toast(TEXT[lang][k]);}

function sync(l){
lang=l==="en"?"en":"ru";var t=TEXT[lang];
$("lk_title").textContent=t.bg;$("lk_note").textContent=t.note;$("lk_veil_l").textContent=t.veil;$("lk_btn_l").textContent=t.btn;
$("lk_grid").innerHTML=Object.keys(PRESETS).filter(function(k){return k!=="photo"||image;}).map(function(k){
return '<button type="button" data-bg="'+k+'" aria-pressed="'+(P.bg===k)+'"'+(P.bg===k?' class="on"':"")+'><i></i><span>'+PRESETS[k][lang]+"</span></button>";}).join("");
$("lk_grid").querySelectorAll("button").forEach(function(b){var k=b.dataset.bg;
b.firstChild.style.background=k==="photo"?'url("'+image+'") center/cover':PRESETS[k].css||"var(--bg)";if(k!=="photo")b.firstChild.style.backgroundSize="cover";});
$("lk_upload").textContent=image?t.change:t.upload;$("lk_remove").textContent=t.remove;$("lk_remove").hidden=!image;
$("lk_more").hidden=P.bg==="none";
if(!$("lk_ui")){$("lk_more").insertAdjacentHTML("beforeend",'<div class="row"><span id="lk_ui_l"></span><div class="seg" id="lk_ui"><button type="button" data-v="theme"></button><button type="button" data-v="bg"></button></div></div>');
$("lk_ui").addEventListener("click",function(e){var b=e.target.closest("[data-v]");if(!b)return;P.ui=b.dataset.v;save();});}
$("lk_ui_l").textContent=lang==="en"?"Design colors":"Цвета оформления";
$("lk_ui").querySelectorAll("button").forEach(function(b){b.textContent=b.dataset.v==="theme"?(lang==="en"?"Theme":"Тема"):(lang==="en"?"Picture":"Картинка");b.classList.toggle("on",(P.ui==="bg")===(b.dataset.v==="bg"));});
if(!$("lk_blur")){$("lk_veil").insertAdjacentHTML("afterend",'<div class="cs" id="lk_blur_l"></div><input type="range" id="lk_blur" min="0" max="24" step="1">');
$("lk_blur").oninput=function(){P.blur=+this.value;blurUi();$("lk_blur_l").textContent=(lang==="en"?"Panel blur: ":"Размытие панелей: ")+P.blur;};
$("lk_blur").onchange=function(){put(KEY,JSON.stringify(P));};}
$("lk_blur").value=P.blur||0;$("lk_blur_l").textContent=(lang==="en"?"Panel blur: ":"Размытие панелей: ")+(P.blur||0);
$("lk_veil").value=P.veil;$("lk_veil").setAttribute("aria-label",t.veil);
$("lk_btn").querySelectorAll("button").forEach(function(b){b.textContent=t[b.dataset.v];b.classList.toggle("on",b.dataset.v===P.btn);b.setAttribute("aria-pressed",b.dataset.v===P.btn);});}

function load(file){
if(!file)return;
var reader=new FileReader();
reader.onerror=function(){say("bad");};
reader.onload=function(){
var img=new Image();
img.onerror=function(){say("bad");};
img.onload=function(){
/* уменьшаем, пока не поместится в хранилище */
var sizes=[1600,1100,800],data=null,c=document.createElement("canvas");
for(var i=0;i<sizes.length;i++){
var k=Math.min(1,sizes[i]/Math.max(img.width,img.height));c.width=Math.max(1,Math.round(img.width*k));c.height=Math.max(1,Math.round(img.height*k));
var g=c.getContext("2d");g.fillStyle="#fff";g.fillRect(0,0,c.width,c.height);g.drawImage(img,0,0,c.width,c.height);
data=c.toDataURL("image/jpeg",.82);if(put(IMG,data))break;data=null;}
if(!data){say("full");return;}
var d=dominant(img);image=data;P.bg="photo";P.hue=d.hue;P.sat=d.sat;save();};
img.src=reader.result;};
reader.readAsDataURL(file);}

$("lk_grid").addEventListener("click",function(e){var b=e.target.closest("[data-bg]");if(!b)return;P.bg=b.dataset.bg;save();});
$("lk_upload").onclick=function(){$("lk_file").click();};
$("lk_file").onchange=function(){load(this.files[0]);this.value="";};
$("lk_remove").onclick=function(){image=null;put(IMG,null);if(P.bg==="photo")P.bg="none";save();};
$("lk_veil").oninput=function(){P.veil=+this.value;root.style.setProperty("--veil",P.veil+"%");};
$("lk_veil").onchange=function(){put(KEY,JSON.stringify(P));};
$("lk_btn").addEventListener("click",function(e){var b=e.target.closest("[data-v]");if(!b)return;P.btn=b.dataset.v;save();});
/* при смене темы цвет кнопок пересчитывается под светлую или тёмную */
new MutationObserver(apply).observe(document.body,{attributes:true,attributeFilter:["class"]});
apply();
window.Look={sync:sync};
})();
