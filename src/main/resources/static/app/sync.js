/* Одинаковые данные на всех устройствах: настройки с сервера и оформление. */
(function(){
"use strict";
var KEYS=["wa_theme","wa_look","wa_map","wa_hours","wa_home","wa_nomap"],SEEN="wa_synced",busy=false;
function snapshot(){var o={};KEYS.forEach(function(k){var v=localStorage.getItem(k);if(v!==null)o[k]=v;});return JSON.stringify(o);}
async function post(data){
  var r=await fetch("/api/prefs",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(body(data===undefined?{}:{data:data}))});
  return await r.json();
}
function take(data){
  var o=JSON.parse(data);
  KEYS.forEach(function(k){if(k in o)localStorage.setItem(k,o[k]);else localStorage.removeItem(k);});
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
      if(r.ok&&r.data&&r.data!==local)take(r.data);
      else if(r.ok&&!r.data){if((await post(local)).ok)localStorage.setItem(SEEN,local);}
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
  var note=document.createElement("div");
  note.id="offnote";
  note.style.cssText="position:fixed;left:50%;bottom:76px;transform:translateX(-50%);z-index:9999;padding:8px 14px;border-radius:10px;background:#1d2b3a;color:#fff;font:13px system-ui,sans-serif;white-space:nowrap;pointer-events:none";
  var network=function(){
    note.textContent=S.lang==="en"?"Offline: saved data, no weather":"Нет сети: сохранённые данные, без погоды";
    if(navigator.onLine)note.remove();else document.body.appendChild(note);
  };
  window.addEventListener("offline",network);
  window.addEventListener("online",function(){network();loadState();sync(true);});
  network();
}
var last=Date.now();
function back(){if(!document.hidden&&Date.now()-last>5000){last=Date.now();refresh();}}
window.addEventListener("focus",back);
document.addEventListener("visibilitychange",back);
})();
