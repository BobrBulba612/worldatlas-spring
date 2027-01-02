/* Приложение для компьютера: вход по коду из бота вместо подписи Telegram. */
(function(){
if(navigator.userAgent.indexOf("WorldTimeMapDesktop")<0)return;
/* вне Telegram скрипт telegram.org может не загрузиться */
if(!window.Telegram||!window.Telegram.WebApp)window.Telegram={WebApp:{initData:"",initDataUnsafe:{},ready:function(){},expand:function(){}}};
var KEY="deskToken",token=null;
try{token=localStorage.getItem(KEY);}catch(e){}
var ru=(navigator.language||"ru").indexOf("ru")===0;
if(token){
  window.DESK_AUTH="desk:"+token;
  /* ключ отозван командой /app_logout или данные удалены — спросить код снова */
  fetch("/api/state?initData="+encodeURIComponent(window.DESK_AUTH)).then(function(r){return r.json();}).then(function(s){
    if(s.error==="unauthorized"){localStorage.removeItem(KEY);location.reload();}
  }).catch(function(){});
  return;
}
/* гость: приложение без Telegram — только время, карта и мировые города */
var GUEST="deskGuest",guest=false;
try{guest=localStorage.getItem(GUEST)==="1";}catch(e){}
if(guest){
  window.DESK_GUEST=true;
  var css=document.createElement("style");
  css.textContent='html.guest .ni[data-p="1"],html.guest .ni[data-p="2"],html.guest .ni[data-p="4"],html.guest .ni[data-p="5"],html.guest .noguest,html.guest #q_box,html.guest #b_meet,html.guest #s_cus,html.guest #s_home,html.guest #homecard,html.guest #s_home2,html.guest #homecard2,html.guest #s_cus2,html.guest #b_addcus2,html.guest #s_rem2,html.guest #b_rem2,html.guest #list button,html.guest #ov_city{display:none!important}html.guest .lastrow{border-bottom:0}html.guest #list .g-fav{display:none}html.guest #list,html.guest #wm_pins{pointer-events:none}';
  document.head.appendChild(css);
  document.documentElement.classList.add("guest");
  document.getElementById("q").parentElement.id="q_box";
  document.getElementById("t_simpleMode").parentElement.classList.add("noguest");
  document.getElementById("b_fmt").parentElement.classList.add("lastrow");
  var link=document.createElement("button");link.type="button";link.className="btn w full";link.id="b_link";
  var text=function(){var en=document.documentElement.lang==="en"||document.getElementById("b_lang").querySelector(".on[data-v=en]");link.textContent=en?"Link Telegram":"Привязать Telegram";};
  text();setInterval(text,500);
  link.onclick=function(){localStorage.removeItem(GUEST);location.reload();};
  document.getElementById("b_adv").before(link);
  return;
}
var box=document.createElement("div");
box.style.cssText="position:fixed;inset:0;z-index:100000;display:flex;align-items:center;justify-content:center;background:#0b1622;color:#e8f0f7;font:15px/1.5 system-ui,sans-serif";
box.innerHTML='<form style="width:min(340px,90vw);text-align:center">'
 +'<img src="planet.png" width="72" height="72" alt="">'
 +'<h1 style="font-size:22px;margin:14px 0 8px">WorldTimeMap</h1>'
 +'<p style="margin:0 0 16px;color:#9fb3c8">'+(ru?"Отправьте боту <b>/app</b> и введите код.":"Send <b>/app</b> to the bot and enter the code.")+'</p>'
 +'<input maxlength="12" autocomplete="off" spellcheck="false" style="box-sizing:border-box;width:100%;padding:12px;border-radius:10px;border:1px solid #2b4257;background:#122233;color:inherit;font-size:22px;letter-spacing:4px;text-align:center;text-transform:uppercase">'
 +'<button style="width:100%;margin-top:10px;padding:12px;border:0;border-radius:10px;background:#3d8bfd;color:#fff;font-size:15px;cursor:pointer">'+(ru?"Войти":"Sign in")+'</button>'
 +'<p data-msg style="min-height:22px;color:#ff9b8a"></p>'
 +'<button type="button" data-skip style="width:100%;margin-bottom:6px;padding:11px;border:1px solid #2b4257;border-radius:10px;background:none;color:inherit;font-size:15px;cursor:pointer">'+(ru?"Пропустить":"Skip")+'</button>'
 +'<p style="margin:0 0 16px;font-size:12px;color:#7d93a8">'+(ru?"Telegram можно привязать позже в настройках.":"You can link Telegram later in Settings.")+'</p>'
 +'<a href="https://t.me/WorldTimeMapBot" target="_blank" style="color:#7fb4ff">'+(ru?"Открыть бота":"Open the bot")+'</a></form>';
document.body.appendChild(box);
var input=box.querySelector("input"),msg=box.querySelector("[data-msg]");
input.focus();
box.querySelector("[data-skip]").onclick=function(){
  /* без аккаунта не показываем то, что осталось от прошлого входа */
  ["wa_state","wa_unsent"].forEach(function(k){localStorage.removeItem(k);});
  localStorage.setItem("deskGuest","1");location.reload();
};
box.querySelector("form").onsubmit=function(e){
  e.preventDefault();msg.textContent="";
  fetch("/api/desktop/login",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({code:input.value})})
  .then(function(r){return r.json();}).then(function(d){
    if(d.ok){localStorage.setItem(KEY,d.token);localStorage.removeItem(GUEST);location.reload();}
    else msg.textContent=d.error==="too_fast"?(ru?"Слишком много попыток, подождите минуту.":"Too many attempts, wait a minute."):(ru?"Код неверный или устарел.":"Wrong or expired code.");
  }).catch(function(){msg.textContent=ru?"Нет связи с сервером.":"Cannot reach the server.";});
};
})();
