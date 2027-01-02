/* Одинаковые данные на всех устройствах: настройки с сервера и оформление. */
(function(){
"use strict";
var KEYS=["wa_theme","wa_look","wa_map","wa_hours","wa_home","wa_nomap"],SEEN="wa_synced",busy=false;
function snapshot(){var o={};KEYS.forEach(function(k){var v=localStorage.getItem(k);if(v!==null)o[k]=v;});var t=imageTag();if(t)o.wa_bg=t;return JSON.stringify(o);}
function imageTag(){var s=localStorage.getItem("wa_bg_img"),h=0;if(!s)return null;for(var i=0;i<s.length;i++)h=(h*31+s.charCodeAt(i))|0;return s.length+"."+h;}
async function call(o){
  var r=await fetch("/api/prefs",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(body(o))});
  return await r.json();
}
function post(data){
  if(data===undefined)return call({});
  var o={data:data},tag=JSON.parse(data).wa_bg;
  if(tag&&tag!==JSON.parse(localStorage.getItem(SEEN)||"{}").wa_bg)o.image=localStorage.getItem("wa_bg_img");
  return call(o);
}
async function take(data){
  if(sessionStorage.getItem("wa_taken")===data)return;   /* не перезагружаться по кругу */
  var o=JSON.parse(data);
  if(o.wa_bg&&o.wa_bg!==imageTag()){var r=await call({wantImage:true});if(!r.image)return;localStorage.setItem("wa_bg_img",r.image);}
  KEYS.forEach(function(k){if(k in o)localStorage.setItem(k,o[k]);else localStorage.removeItem(k);});
  sessionStorage.setItem("wa_taken",data);
  localStorage.setItem(SEEN,snapshot());location.reload();
}
/* pull: сначала спросить сервер; изменённое на этом устройстве важнее */
async function sync(pull){
  if(busy||!authData())return;
  busy=true;
  try{
    var local=snapshot(),seen=localStorage.getItem(SEEN);
    if(seen!==null&&local!==seen){if((await post(local)).ok)localStorage.setItem(SEEN,local);}
    else if(pull||seen===null){
      var r=await post();
      if(r.ok&&r.data&&r.data!==local&&!(imageTag()&&!JSON.parse(r.data).wa_bg))await take(r.data);
      else if(r.ok&&(!r.data||imageTag()&&!JSON.parse(r.data).wa_bg)){if((await post(local)).ok)localStorage.setItem(SEEN,local);}
      else if(r.ok)localStorage.setItem(SEEN,local);
    }
  }catch(e){}
  busy=false;
}
function refresh(){if(document.hidden)return;loadState();sync(true);}
sync(true);
setInterval(function(){sync(false);},5000);
setInterval(refresh,15000);
/* только в приложениях: копия для работы без сети и пометка об этом */
if(navigator.userAgent.indexOf("WorldTimeMapDesktop")>=0){
  if(navigator.serviceWorker)navigator.serviceWorker.register("sw.js").catch(function(){});
  var note=document.createElement("div"),css=document.createElement("style"),down=false,fails=0;
  note.id="offnote";
  note.style.cssText="position:fixed;left:50%;bottom:76px;transform:translateX(-50%);z-index:90;padding:8px 14px;border-radius:10px;background:#1d2b3a;color:#fff;font:13px system-ui,sans-serif;white-space:nowrap;pointer-events:none";
  /* без сети остаются время, карта, ползунок, избранные и мировые города */
  css.textContent='html.offline .ni[data-p="2"],html.offline .ni[data-p="3"],html.offline .ni[data-p="4"],html.offline .ni[data-p="5"],html.offline .netonly,html.offline #b_meet,html.offline #s_cus,html.offline #list button,html.offline #favlist button,html.offline .ov{display:none!important}html.offline #list,html.offline #favlist,html.offline #wm_pins{pointer-events:none}';
  document.head.appendChild(css);
  document.getElementById("q").parentElement.classList.add("netonly");
  var network=function(off){
    var was=down;down=off;
    document.documentElement.classList.toggle("offline",off);
    note.textContent=S.lang==="en"?"Offline: saved data":"Нет сети: сохранённые данные";
    if(!off){note.remove();if(was){loadState();sync(true);}return;}
    if(!note.isConnected)document.body.appendChild(note);
    if(page!==0&&page!==1)go(0);
  };
  /* navigator.onLine в WebView часто врёт, поэтому спрашиваем сам сервер */
  /* один долгий ответ (сервер просыпается) — ещё не обрыв сети */
  var answer=function(bad){fails=bad?fails+1:0;if(!bad||fails>=2)network(bad);};
  var probe=function(){
    if(!navigator.onLine)return network(true);
    var stop=new AbortController(),t=setTimeout(function(){stop.abort();},12000);
    fetch("/api/ping",{cache:"no-store",signal:stop.signal}).then(function(r){answer(r.status>=500);},function(){answer(true);}).finally(function(){clearTimeout(t);});
  };
  window.addEventListener("offline",probe);
  window.addEventListener("online",probe);
  setInterval(probe,10000);
  probe();
}
/* Android: города для виджетов на экране телефона */
if(window.WTMNative){
  var widgets=function(){
    if(!S.favorites)return;
    window.WTMNative.save(JSON.stringify({lang:S.lang||"ru",home:S.homeCity&&S.homeCity.timezone||"",
      cities:S.favorites.map(function(c){return {n:c.name,z:c.timezone};})}));
  };
  setInterval(widgets,5000);
  /* кнопка в карточке города: закрепить виджет (есть только в новом APK) */
  if(window.WTMNative.addWidget){
    var pin=document.createElement("button");pin.type="button";pin.className="btn sm gy full";
    var label=function(){pin.textContent=S.lang==="en"?"Add widget to home screen":"Виджет на рабочий стол";};
    label();setInterval(label,1000);
    pin.onclick=function(){
      var head=document.getElementById("mc_head"),name=document.getElementById("mc_name").textContent;
      if(head.dataset.tz)window.WTMNative.addWidget(name,head.dataset.tz);
    };
    document.querySelector("#mc_view .fa").appendChild(pin);
  }
}
var last=Date.now();
function back(){if(!document.hidden&&Date.now()-last>5000){last=Date.now();refresh();}}
window.addEventListener("focus",back);
document.addEventListener("visibilitychange",back);
})();
