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
function hide(){if(gone||!splash)return;gone=true;splash.classList.add("out");setTimeout(function(){splash.remove();},350);}
var baseLoad=loadState;
loadState=async function(){try{return await baseLoad.apply(this,arguments);}finally{hide();}};
if(get("wa_state"))setTimeout(hide,450);
setTimeout(hide,5000);

/* ---------- крестик у всплывающих окон ---------- */
function addCross(ov){
if(ov.id==="ov_terms"||ov.querySelector(":scope>.xbtn"))return;
var mo=ov.querySelector(".mo"),b=document.createElement("button");
b.type="button";b.className="xbtn";b.textContent="\u00d7";b.setAttribute("aria-label","Close");ov.appendChild(b);
b.onclick=function(e){e.stopPropagation();var c=ov.querySelector('[id$="_close"]');if(c)c.click();else ov.classList.remove("show");};
function place(){if(!mo||!ov.classList.contains("show")){b.style.top="12px";b.style.right="12px";return;}
b.style.top=Math.max(8,mo.offsetTop-46)+"px";
b.style.right=Math.max(8,ov.clientWidth-mo.offsetLeft-mo.offsetWidth-18)+"px";}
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
if(!w||S.showWeather===false){if(el)el.remove();return;}
if(!el){el=document.createElement("div");el.className="wx";t.appendChild(el);}
var v=(ICON[String(w.i).slice(0,2)]||"")+" "+(w.t>0?"+":"")+w.t+"\u00b0";if(el.textContent!==v)el.textContent=v;});}
async function loadWx(){
if(wxBusy||S.showWeather===false){paintWx();return;}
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

/* ---------- отключение карты ---------- */
var noMap=get("wa_nomap")==="1";
var baseScene=drawScene;
drawScene=function(){if(noMap)return;return baseScene.apply(this,arguments);};
$("t_simpleMode").parentNode.insertAdjacentHTML("afterend",'<div class="row"><span id="l_map"></span><button type="button" class="tg" id="t_map" role="switch"></button></div>');
function mapUi(){root.classList.toggle("nomap",noMap);$("t_map").classList.toggle("on",!noMap);$("t_map").setAttribute("aria-checked",!noMap);}
function toggleMap(){noMap=!noMap;put("wa_nomap",noMap?"1":"0");mapUi();if(!noMap)setTimeout(drawMap,50);}
$("t_map").onclick=toggleMap;
/* убрать карту можно и прямо с главного экрана */
var off=document.createElement("button");off.type="button";off.className="maphide";off.textContent="\u00d7";$("wm").appendChild(off);
off.onclick=function(e){e.stopPropagation();toggleMap();toast(tr("Карта убрана. Вернуть можно в настройках.","Map hidden. Turn it back on in Settings."));};
["pointerdown","pointerup","click"].forEach(function(t){off.addEventListener(t,function(e){e.stopPropagation();});});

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
function paintUi(){$("mt_paint").innerHTML=KINDS.map(function(k){
return '<button type="button" data-k="'+k[0]+'"'+(paint===k[0]?' class="on"':"")+">"+(k[1]?'<i style="background:'+k[1]+'"></i>':"")+NAMES[k[0]][en()?1:0]+"</button>";}).join("");
$("mt_legend").textContent=tr("Чтобы изменить часы, выберите цвет и нажимайте на квадратики. Изменения сохраняются для каждого города.","To change hours, choose a color and tap the squares. Changes are kept for each city.");}
function keep(){put("wa_hours",JSON.stringify(HOURS));}
$("mt_paint").onclick=function(e){var b=e.target.closest("[data-k]");if(!b)return;
if(b.dataset.k==="auto"){M.cities.forEach(function(k){delete HOURS[k];});keep();paint="";renderMeet();}else paint=b.dataset.k;
paintUi();};
/* в режиме раскраски нажатие меняет цвет, а не выбранный час */
$("mt_grid").addEventListener("click",function(e){var c=e.target.closest("[data-h]");if(!c||!paint)return;e.stopPropagation();
var row=c.closest("[data-city]"),key=row&&row.dataset.city;if(!key)return;
(HOURS[key]=HOURS[key]||{})[+c.dataset.local]=paint;keep();renderMeet();},true);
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
$("l_map").textContent=tr("Карта на главной","Map on the home page");
pk[0].placeholder=tr("Поиск места","Search for a place");
$("mt_q").placeholder=tr("Добавить город","Add a city");
saveUi();mapUi();$("ver").textContent=tr("Версия 30","Version 30");
terms.textContent=tr("Пользовательское соглашение","Terms of use");
off.setAttribute("aria-label",tr("Убрать карту","Hide the map"));}
var baseLang=applyLang;
applyLang=function(){var r=baseLang.apply(this,arguments);labels();return r;};
labels();pages();renderHome();
})();
