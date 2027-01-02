/* дополнения: загрузка, крестики, поиск мест, погода, карта, сохранение */
(function(){
"use strict";
function $(id){return document.getElementById(id);}
function en(){return S.lang==="en";}
function tr(ru,e){return en()?e:ru;}
var root=document.documentElement;
function get(k){try{return localStorage.getItem(k);}catch(e){return null;}}
function put(k,v){try{localStorage.setItem(k,v);}catch(e){}}

/* ---------- экран загрузки ---------- */
var splash=$("splash"),gone=false;
function hide(){if(gone||!splash)return;gone=true;
  setTimeout(function(){splash.classList.add("out");setTimeout(function(){splash.remove();},750);},Math.max(0,(window.SPLASH_UNTIL||0)-performance.now()));}
var baseLoad=loadState;
loadState=async function(){try{return await baseLoad.apply(this,arguments);}finally{hide();}};
if(get("wa_state")||window.DESK_GUEST)setTimeout(hide,450);
setTimeout(hide,5000);

/* ---------- крестик у всплывающих окон ---------- */
function addCross(ov){
if(ov.id==="ov_terms"||ov.querySelector(":scope>.xbtn"))return;
var mo=ov.querySelector(".mo"),b=document.createElement("button");
b.type="button";b.className="xbtn";b.textContent="\u00d7";b.setAttribute("aria-label","Close");ov.appendChild(b);
b.onclick=function(e){e.stopPropagation();var c=ov.querySelector('[id$="_close"]');if(c)c.click();else ov.classList.remove("show");};
function place(){var top=10,right=10;
if(mo&&ov.classList.contains("show")){var gap=ov.clientWidth-mo.offsetLeft-mo.offsetWidth;
if(gap>=52){right=gap-44;top=Math.max(6,mo.offsetTop-30);}else{right=6;top=Math.max(4,mo.offsetTop-44);}}
b.style.top=top+"px";b.style.right=right+"px";}
new MutationObserver(function(){requestAnimationFrame(place);}).observe(ov,{attributes:true,attributeFilter:["class"],childList:true,subtree:true});
if(mo&&window.ResizeObserver)new ResizeObserver(place).observe(mo);
window.addEventListener("resize",place);place();}
document.querySelectorAll(".ov").forEach(addCross);
new MutationObserver(function(list){list.forEach(function(m){m.addedNodes.forEach(function(n){if(n.classList&&n.classList.contains("ov"))addCross(n);});});})
.observe(document.body,{childList:true});

/* ---------- поиск мест ---------- */
function suggest(input,box,onPick){
var timer=0,seq=0;
function clear(){box.innerHTML="";box.hidden=true;}
input.addEventListener("input",function(){
var q=input.value.trim(),my=++seq;clearTimeout(timer);if(q.length<2){clear();return;}
timer=setTimeout(async function(){
try{var p=P();p.set("q",q);var list=await (await fetch("/api/cities/search?"+p)).json();
list=list.filter(function(x){return x.timezone;}).slice(0,8);
if(my!==seq)return;box.innerHTML="";box.hidden=false;
if(!list.length){var d=document.createElement("div");d.className="cs";d.textContent=tr("Ничего не найдено","Nothing found");box.appendChild(d);return;}
list.forEach(function(x){var b=document.createElement("button"),s=document.createElement("small");b.type="button";b.textContent=pick(x,"name");
s.textContent=pick(x,"country")||"";b.appendChild(s);
b.onclick=function(){clear();input.value="";onPick(x);};box.appendChild(b);});}catch(e){clear();}},300);});
return clear;}
function field(before,id){
var i=document.createElement("input"),b=document.createElement("div");
i.className="inp";i.id=id;i.autocomplete="off";b.className="sug";b.hidden=true;
before.parentNode.insertBefore(i,before);before.parentNode.insertBefore(b,before);return [i,b];}
var pk=field($("pk_map"),"pk_q");
var pkClear=suggest(pk[0],pk[1],async function(x){
try{var p=P();p.set("key",x.key);var c=await (await fetch("/api/geo/coords?"+p)).json();
var at=c.lat!=null?[c.lat,c.lon]:window.ZONES&&ZONES[x.timezone];
if(at)pkFly(at[0],at[1],6);else toast(T("nf"));}catch(e){toast(T("err"));}});
$("mt_q").insertAdjacentHTML("afterend",'<div class="sug" id="mt_sug" hidden></div>');
var mtClear=suggest($("mt_q"),$("mt_sug"),function(x){
var key=x.key;
M.extra=M.extra.filter(function(c){return c.key!==key;});M.extra.push({key:key,name:pick(x,"name"),tz:x.timezone});
if(M.cities.indexOf(key)<0){if(M.cities.length>=5){toast(T("mt_max"));return;}M.cities.push(key);}
M.hour=null;renderMeet();});
new MutationObserver(function(){if(!$("ov_pick").classList.contains("show")){pkClear();pk[0].value="";}}).observe($("ov_pick"),{attributes:true,attributeFilter:["class"]});
new MutationObserver(function(){if(!$("ov_meet").classList.contains("show")){mtClear();$("mt_q").value="";}}).observe($("ov_meet"),{attributes:true,attributeFilter:["class"]});

/* ---------- погода на плитках ---------- */
var WX={},wxAt=0,wxLang="",wxBusy=false;
var ICON={"01":"\u2600\ufe0f","02":"\ud83c\udf24\ufe0f","03":"\u2601\ufe0f","04":"\u2601\ufe0f","09":"\ud83c\udf27\ufe0f","10":"\ud83c\udf26\ufe0f","11":"\u26c8\ufe0f","13":"\u2744\ufe0f","50":"\ud83c\udf2b\ufe0f"};
function tiles(){return Array.prototype.slice.call(document.querySelectorAll("#list [data-city]"));}
function paintWx(){
tiles().forEach(function(t){var w=WX[decodeURIComponent(t.dataset.city)],el=t.querySelector(".wx");
if(!w||S.showWeather===false||!shown("wx")){if(el)el.remove();return;}
if(!el){el=document.createElement("div");el.className="wx";t.appendChild(el);}
var v=(ICON[String(w.i).slice(0,2)]||"")+" "+(w.t>0?"+":"")+w.t+"\u00b0";if(el.textContent!==v)el.textContent=v;});}
async function loadWx(){
if(wxBusy||S.showWeather===false||!shown("wx")){paintWx();return;}
var fresh=Date.now()-wxAt<600000&&wxLang===S.lang;
var keys=tiles().map(function(t){return decodeURIComponent(t.dataset.city);}).filter(function(k){return !fresh||!(k in WX);}).slice(0,24);
if(!keys.length){paintWx();return;}
wxBusy=true;
try{var p=P();keys.forEach(function(k){p.append("key",k);});var r=await (await fetch("/api/weather?"+p)).json();
if(wxLang!==S.lang){WX={};}
keys.forEach(function(k){WX[k]=r[k]||null;});if(!fresh)wxAt=Date.now();wxLang=S.lang;}catch(e){}
wxBusy=false;paintWx();}
var baseHome=renderHome;
renderHome=function(){baseHome.apply(this,arguments);paintWx();loadWx();};
setInterval(function(){if(!document.hidden&&page===0)loadWx();},600000);

/* ---------- что показывать на главной ---------- */
var PARTS=[["map","Карта и время","Map and time"],["clock","Часы и ползунок под картой","Clock and slider under the map"],["search","Поиск города","City search"],["meet","Кнопка «Время встречи»","Meeting time button"],["fav","Избранные","Favorites"],["world","Города мира","World cities"],["wx","Погода на плитках","Weather on tiles"]];
var H={};try{H=JSON.parse(get("wa_home"))||{};}catch(err){}
if(get("wa_nomap")==="1"&&H.map===undefined)H.map=false;
function shown(k){return H[k]!==false;}
var baseScene=drawScene;
drawScene=function(){if(!shown("map"))return;return baseScene.apply(this,arguments);};
var anchor=$("b_view").closest(".card");
while(anchor.previousElementSibling&&anchor.previousElementSibling.classList.contains("sec"))anchor=anchor.previousElementSibling;
anchor.insertAdjacentHTML("beforebegin",'<div class="sec" id="l_parts"></div><div class="card" id="parts">'+PARTS.map(function(p){
return '<div class="row"><span id="l_h_'+p[0]+'"></span><button type="button" class="tg" id="h_'+p[0]+'" role="switch"></button></div>';}).join("")+"</div>");
function partsUi(){PARTS.forEach(function(p){var k=p[0],b=$("h_"+k);root.classList.toggle("no-"+k,!shown(k));
b.classList.toggle("on",shown(k));b.disabled=k==="clock"&&!shown("map");b.setAttribute("aria-checked",shown(k));b.setAttribute("aria-label",p[en()?2:1]);});}
function setPart(k,v){H[k]=v;put("wa_home",JSON.stringify(H));partsUi();
if(!v&&(k==="map"||k==="clock")&&$("sh_now"))$("sh_now").click();
if(k==="map"&&v)setTimeout(function(){window.dispatchEvent(new Event("resize"));drawMap();},60);
if(k==="wx"){if(v)loadWx();else paintWx();}}
PARTS.forEach(function(p){$("h_"+p[0]).onclick=function(){setPart(p[0],!shown(p[0]));};});
/* ---------- кнопка «Сохранить» ---------- */
var save=document.createElement("button"),saved=false;
save.type="button";save.className="btn w";save.id="adv_save";save.style.marginTop="8px";
$("adv_close").parentNode.insertBefore(save,$("adv_close"));
function saveUi(){save.textContent=saved?"\u2713 "+tr("Сохранено","Saved"):tr("Сохранить","Save");save.classList.toggle("gy",saved);}
save.onclick=function(e){e.stopPropagation();saved=true;saveUi();toast(tr("Сохранено","Saved"));};
["click","input","change"].forEach(function(t){$("ov_adv").addEventListener(t,function(e){
if(e.target!==save&&saved&&e.target.closest("button,input,.tg")){saved=false;saveUi();}});});

/* ---------- только видимая страница рисуется ---------- */
var sleep=0;
function pages(){var cur=$("p"+page);document.querySelectorAll(".page").forEach(function(el){el.classList.toggle("off",el!==cur);});}
var baseGo=go;
go=function(p){document.querySelectorAll(".page").forEach(function(el){el.classList.remove("off");});
var r=baseGo.apply(this,arguments);clearTimeout(sleep);sleep=setTimeout(pages,450);return r;};

/* ---------- свои часы работы, утра-вечера и ночи ---------- */
var paint="";
var KINDS=[["",""],["work","#2f9e60"],["free","#e2b33c"],["sleep","#6f7686"],["auto",""]];
var NAMES={"":["Выбор часа","Pick hour"],work:["Работа","Work"],free:["Утро и вечер","Morning, evening"],sleep:["Ночь","Night"],auto:["Вернуть авто","Back to auto"]};
$("mt_grid").insertAdjacentHTML("beforebegin",'<div class="mt-paint" id="mt_paint"></div>');
function paintUi(){$("mt_grid").classList.toggle("painting",!!paint);$("mt_paint").innerHTML=KINDS.map(function(k){
return '<button type="button" data-k="'+k[0]+'"'+(paint===k[0]?' class="on"':"")+">"+(k[1]?'<i style="background:'+k[1]+'"></i>':"")+NAMES[k[0]][en()?1:0]+"</button>";}).join("");
$("mt_legend").textContent=tr("Чтобы изменить часы, выберите цвет и нажимайте или ведите по квадратикам. Изменения сохраняются для каждого города.","To change hours, choose a color, then tap or drag across the squares. Changes are kept for each city.");}
function keep(){put("wa_hours",JSON.stringify(HOURS));}
$("mt_paint").onclick=function(e){var b=e.target.closest("[data-k]");if(!b)return;
if(b.dataset.k==="auto"){M.cities.forEach(function(k){delete HOURS[k];});keep();paint="";renderMeet();}else paint=b.dataset.k;
paintUi();};
/* в режиме раскраски можно нажать или провести по нескольким квадратикам */
var drawing=false;
function dab(el){var c=el&&el.closest&&el.closest("#mt_grid [data-h]");if(!c)return;
var row=c.closest("[data-city]"),key=row&&row.dataset.city;if(!key)return;
(HOURS[key]=HOURS[key]||{})[+c.dataset.local]=paint;c.className=paint+(c.classList.contains("sel")?" sel":"");}
$("mt_grid").addEventListener("pointerdown",function(e){if(!paint||!e.target.closest("[data-h]"))return;e.preventDefault();drawing=true;dab(e.target);});
document.addEventListener("pointermove",function(e){if(drawing)dab(document.elementFromPoint(e.clientX,e.clientY));});
["pointerup","pointercancel"].forEach(function(t){document.addEventListener(t,function(){if(!drawing)return;drawing=false;keep();renderMeet();});});
$("mt_grid").addEventListener("click",function(e){if(paint&&e.target.closest("[data-h]"))e.stopPropagation();},true);
var baseMeet=renderMeet;
renderMeet=function(){baseMeet.apply(this,arguments);paintUi();};

/* ---------- соглашение внизу настроек ---------- */
var terms=document.createElement("button");terms.type="button";terms.className="btn w gy";terms.id="b_terms";terms.style.marginTop="14px";$("p3").appendChild(terms);
terms.onclick=async function(){
try{var d=await (await fetch("/api/terms?lang="+(en()?"en":"ru"))).json();
admModal('<div class="ct">'+esc(d.title)+'</div><div class="terms-read">'+d.sections.map(function(s){return "<h4>"+esc(s.heading)+"</h4><p>"+esc(s.body)+"</p>";}).join("")+
'</div><button class="btn w gy" id="tr_close" style="margin-top:14px">'+T("close")+"</button>");
$("tr_close").onclick=admClose;}catch(e){toast(T("err"));}};

/* чтобы было видно, какая версия загрузилась */
$("p3").insertAdjacentHTML("beforeend",'<div class="ver" id="ver"></div>');

/* ---------- подписи ---------- */
function labels(){
$("l_parts").textContent=tr("Главная страница","Home page");
PARTS.forEach(function(p){$("l_h_"+p[0]).textContent=p[en()?2:1];});
pk[0].placeholder=tr("Поиск места","Search for a place");
$("mt_q").placeholder=tr("Добавить город","Add a city");
saveUi();partsUi();$("ver").textContent=tr("Версия 47","Version 47");
terms.textContent=tr("Пользовательское соглашение","Terms of use");
}
var baseLang=applyLang;
applyLang=function(){var r=baseLang.apply(this,arguments);labels();return r;};
labels();pages();renderHome();
})();
