/* экран блокировки с обжалованием: раз в час можно написать в поддержку */
(function(){
var box=null,timer=0;
function ru(){var s=localStorage.getItem("deskLang")||navigator.language||"ru";return s.indexOf("ru")===0;}
function t(a,b){return ru()?a:b;}
function ask(text){
  return fetch("/api/chat/appeal",{method:"POST",headers:{"Content-Type":"application/json"},
    body:JSON.stringify({initData:window.DESK_AUTH||(window.Telegram&&Telegram.WebApp.initData)||"",text:text||""})})
    .then(function(r){return r.json();});
}
window.showBanned=function(){
  if(box){refresh();return;}
  var splash=document.getElementById("splash");if(splash)splash.remove();
  box=document.createElement("div");box.id="banbox";
  box.style.cssText="position:fixed;inset:0;z-index:90000;overflow:auto;display:flex;background:#0b1622;color:#e8f0f7;font:15px/1.5 system-ui,sans-serif";
  var button="width:100%;margin-top:10px;padding:12px;border:0;border-radius:10px;background:#3d8bfd;color:#fff;font-size:15px;cursor:pointer";
  box.innerHTML='<div style="margin:auto;padding:24px 0;width:min(360px,90vw);text-align:center">'
   +'<h1 style="font-size:21px;margin:0 0 14px">\ud83d\udeab '+t("Вы заблокированы","You are banned")+'</h1>'
   +'<div data-reply style="display:none;margin-bottom:12px;padding:12px;border-radius:10px;background:#122233;text-align:left;white-space:pre-wrap;overflow-wrap:anywhere"></div>'
   +'<button type="button" data-open style="'+button+'">'+t("Обжаловать бан","Appeal the ban")+'</button>'
   +'<form hidden><p style="margin:12px 0 8px;color:#9fb3c8;text-align:left">'+t("Опишите ситуацию подробно: что произошло, когда, что вы писали или делали и почему считаете блокировку ошибкой. Писать можно раз в час.","Describe the situation in detail: what happened, when, what you wrote or did, and why you think the ban is a mistake. You can write once an hour.")+'</p>'
   +'<textarea rows="7" maxlength="950" style="box-sizing:border-box;width:100%;padding:11px;border-radius:10px;border:1px solid #2b4257;background:#122233;color:inherit;font:inherit"></textarea>'
   +'<button style="'+button+'">'+t("Отправить","Send")+'</button></form>'
   +'<p data-msg role="status" style="min-height:22px;color:#9fb3c8"></p></div>';
  document.body.appendChild(box);
  var form=box.querySelector("form"),open=box.querySelector("[data-open]"),area=form.querySelector("textarea");
  open.onclick=function(){open.hidden=true;open.style.display="none";form.hidden=false;area.focus();};
  form.onsubmit=function(e){
    e.preventDefault();var send=form.querySelector("button");
    if(area.value.trim().length<30){say(t("Слишком коротко: напишите подробнее (от 30 знаков).","Too short: write at least 30 characters."));return;}
    send.disabled=true;
    ask(area.value).then(function(d){
      send.disabled=false;
      if(d.ok){area.value="";}
      show(d);
    }).catch(function(){send.disabled=false;say(t("Нет связи с сервером.","Cannot reach the server."));});
  };
  refresh();timer=setInterval(refresh,30000);
};
function say(text){if(box)box.querySelector("[data-msg]").textContent=text;}
function show(d){
  if(!box)return;
  var open=box.querySelector("[data-open]"),form=box.querySelector("form"),reply=box.querySelector("[data-reply]");
  if(d.wait>0){
    form.hidden=true;open.style.display="none";
    say(t("Обращение отправлено. Следующее можно через "," Appeal sent. Next one in ")+Math.ceil(d.wait/60)+t(" мин."," min."));
  }else if(d.ok){say("");if(form.hidden)open.style.display="";}
  else say(t("Не получилось отправить.","Could not send."));
  if(d.reply){reply.style.display="";reply.textContent=t("Ответ поддержки:\n","Support reply:\n")+d.reply;}
}
function refresh(){ask("").then(function(d){if(d.ok)show(d);}).catch(function(){});}
window.hideBanned=function(){if(box){clearInterval(timer);box.remove();box=null;}};
})();
