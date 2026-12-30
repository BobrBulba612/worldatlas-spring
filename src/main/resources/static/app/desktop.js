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
var box=document.createElement("div");
box.style.cssText="position:fixed;inset:0;z-index:100000;display:flex;align-items:center;justify-content:center;background:#0b1622;color:#e8f0f7;font:15px/1.5 system-ui,sans-serif";
box.innerHTML='<form style="width:min(340px,90vw);text-align:center">'
 +'<img src="planet.png" width="72" height="72" alt="">'
 +'<h1 style="font-size:22px;margin:14px 0 8px">WorldTimeMap</h1>'
 +'<p style="margin:0 0 16px;color:#9fb3c8">'+(ru?"Отправьте боту <b>/app</b> и введите код.":"Send <b>/app</b> to the bot and enter the code.")+'</p>'
 +'<input maxlength="12" autocomplete="off" spellcheck="false" style="box-sizing:border-box;width:100%;padding:12px;border-radius:10px;border:1px solid #2b4257;background:#122233;color:inherit;font-size:22px;letter-spacing:4px;text-align:center;text-transform:uppercase">'
 +'<button style="width:100%;margin-top:10px;padding:12px;border:0;border-radius:10px;background:#3d8bfd;color:#fff;font-size:15px;cursor:pointer">'+(ru?"Войти":"Sign in")+'</button>'
 +'<p data-msg style="min-height:22px;color:#ff9b8a"></p>'
 +'<a href="https://t.me/WorldTimeMapBot" target="_blank" style="color:#7fb4ff">'+(ru?"Открыть бота":"Open the bot")+'</a></form>';
document.body.appendChild(box);
var input=box.querySelector("input"),msg=box.querySelector("[data-msg]");
input.focus();
box.querySelector("form").onsubmit=function(e){
  e.preventDefault();msg.textContent="";
  fetch("/api/desktop/login",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({code:input.value})})
  .then(function(r){return r.json();}).then(function(d){
    if(d.ok){localStorage.setItem(KEY,d.token);location.reload();}
    else msg.textContent=d.error==="too_fast"?(ru?"Слишком много попыток, подождите минуту.":"Too many attempts, wait a minute."):(ru?"Код неверный или устарел.":"Wrong or expired code.");
  }).catch(function(){msg.textContent=ru?"Нет связи с сервером.":"Cannot reach the server.";});
};
})();
