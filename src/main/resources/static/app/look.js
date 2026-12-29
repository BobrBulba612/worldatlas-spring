/* Фон приложения: готовые варианты или своя картинка. Всё хранится только на этом устройстве. */
(function(){
"use strict";
var KEY="wa_look",IMG="wa_bg_img",root=document.documentElement;
function $(id){return document.getElementById(id);}
function get(k){try{return localStorage.getItem(k);}catch(e){return null;}}
function put(k,v){try{if(v==null)localStorage.removeItem(k);else localStorage.setItem(k,v);return true;}catch(e){return false;}}
var P={bg:"none",veil:55,btn:"color",hue:null,sat:0};
try{Object.assign(P,JSON.parse(get(KEY)||"{}"));}catch(e){}
var image=get(IMG),lang="ru";
if(P.bg==="photo"&&!image)P.bg="none";
function stars(){var a=[],s=7;for(var i=0;i<26;i++){s=(s*9301+49297)%233280;var x=(s%100);s=(s*9301+49297)%233280;var y=(s%100);
a.push("radial-gradient("+(i%5?1:1.6)+"px "+(i%5?1:1.6)+"px at "+x+"% "+y+"%,#fff 98%,transparent)");}return a.join(",");}
var PRESETS={
none:{ru:"Обычный",en:"Plain"},
stars:{ru:"Звёзды",en:"Stars",hue:228,sat:.6,css:stars()+",linear-gradient(170deg,#0a1130,#27346b)"},
aurora:{ru:"Сияние",en:"Aurora",hue:165,sat:.7,css:"radial-gradient(120% 60% at 15% 10%,#3ddc97 0,transparent 60%),radial-gradient(100% 70% at 90% 35%,#4f7df3 0,transparent 62%),radial-gradient(90% 60% at 40% 95%,#8b5cf6 0,transparent 65%),linear-gradient(#0b1c33,#10233f)"},
dawn:{ru:"Рассвет",en:"Dawn",hue:345,sat:.65,css:"radial-gradient(60% 35% at 70% 62%,#ffd98a 0,transparent 70%),linear-gradient(175deg,#3b3a7e 0,#a85a86 40%,#f29a6b 68%,#f7c98b)"},
ocean:{ru:"Океан",en:"Ocean",hue:200,sat:.75,css:"radial-gradient(90% 45% at 20% 0,#7fe3e0 0,transparent 65%),radial-gradient(120% 60% at 90% 100%,#0a3d6b 0,transparent 70%),linear-gradient(#2a9bc4,#0f5c93)"},
forest:{ru:"Лес",en:"Forest",hue:135,sat:.5,css:"radial-gradient(80% 50% at 80% 8%,#d9f2a6 0,transparent 60%),radial-gradient(130% 50% at 10% 100%,#0d3b25 0,transparent 70%),linear-gradient(#7fb77e,#1f6b47)"},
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
var tint=on&&P.btn!=="theme",pic=on&&P.btn==="pic";
var hue=P.bg==="photo"?P.hue:on?PRESETS[P.bg].hue:null,sat=P.bg==="photo"?P.sat:on?PRESETS[P.bg].sat:0;
if(tint&&hue!=null)document.body.style.setProperty("--ac",accent(hue,sat,/\bdark/.test(document.body.className)));
else document.body.style.removeProperty("--ac");
root.classList.toggle("picbtn",!!pic);
if(pic)root.style.setProperty("--btnimg",css);else root.style.removeProperty("--btnimg");}
function save(){put(KEY,JSON.stringify(P));apply();sync(lang);}
function say(k){if(window.toast)window.toast(TEXT[lang][k]);}

function sync(l){
lang=l==="en"?"en":"ru";var t=TEXT[lang];
$("lk_title").textContent=t.bg;$("lk_note").textContent=t.note;$("lk_veil_l").textContent=t.veil;$("lk_btn_l").textContent=t.btn;
$("lk_grid").innerHTML=Object.keys(PRESETS).filter(function(k){return k!=="photo"||image;}).map(function(k){
return '<button type="button" data-bg="'+k+'" aria-pressed="'+(P.bg===k)+'"'+(P.bg===k?' class="on"':"")+'><i></i><span>'+PRESETS[k][lang]+"</span></button>";}).join("");
$("lk_grid").querySelectorAll("button").forEach(function(b){var k=b.dataset.bg;
b.firstChild.style.background=k==="photo"?'url("'+image+'") center/cover':PRESETS[k].css||"var(--bg)";});
$("lk_upload").textContent=image?t.change:t.upload;$("lk_remove").textContent=t.remove;$("lk_remove").hidden=!image;
$("lk_more").hidden=P.bg==="none";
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
