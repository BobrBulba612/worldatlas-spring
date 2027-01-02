/* Приложение для компьютера: вход по коду из бота вместо подписи Telegram. */
(function(){
if(navigator.userAgent.indexOf("WorldTimeMapDesktop")<0)return;
/* вне Telegram скрипт telegram.org может не загрузиться */
if(!window.Telegram||!window.Telegram.WebApp)window.Telegram={WebApp:{initData:"",initDataUnsafe:{},ready:function(){},expand:function(){}}};
var KEY="deskToken",LINK="deskLink",token=null,linking=false;
try{token=localStorage.getItem(KEY);linking=sessionStorage.getItem(LINK)==="1";localStorage.removeItem("deskGuest");}catch(e){}
var ru=(navigator.language||"ru").indexOf("ru")===0;
if(token){
  window.DESK_AUTH="desk:"+token;
  /* ключ отозван командой /app_logout или данные удалены — спросить код снова */
  fetch("/api/state?initData="+encodeURIComponent(window.DESK_AUTH)).then(function(r){return r.json();}).then(function(s){
    if(s.error==="unauthorized"){localStorage.removeItem(KEY);location.reload();}
  }).catch(function(){});
  /* аккаунт без Telegram: кнопка привязки в настройках, напоминаний нет (их присылает бот) */
  var css=document.createElement("style");
  css.textContent="html:not(.appacc) #b_link,html.appacc #s_rem,html.appacc #s_rem2,html.appacc #b_rem,html.appacc #b_rem2{display:none!important}";
  document.head.appendChild(css);
  var link=document.createElement("button");link.type="button";link.className="btn w full";link.id="b_link";
  link.onclick=function(){sessionStorage.setItem(LINK,"1");location.reload();};
  document.getElementById("b_adv").before(link);
  setInterval(function(){
    var state=window.S||{};
    document.documentElement.classList.toggle("appacc",!!state.app);
    link.textContent=state.lang==="en"?"Link Telegram":"Привязать Telegram";
  },500);
  if(!linking)return;
}
/* вход по коду из бота или новый аккаунт приложения с юзернеймом и ником */
var box=document.createElement("div");
box.style.cssText="position:fixed;inset:0;z-index:100000;overflow:auto;display:flex;background:#0b1622;color:#e8f0f7;font:15px/1.5 system-ui,sans-serif";
var field='box-sizing:border-box;width:100%;padding:11px;border-radius:10px;border:1px solid #2b4257;background:#122233;color:inherit;font-size:17px;text-align:center;margin-bottom:8px';
var button='width:100%;padding:12px;border:0;border-radius:10px;background:#3d8bfd;color:#fff;font-size:15px;cursor:pointer';
function t(a,b){return ru?a:b;}
box.innerHTML='<div style="margin:auto;padding:20px 0;width:min(340px,90vw);text-align:center">'
 +'<img src="planet.png" width="64" height="64" alt="">'
 +'<h1 style="font-size:22px;margin:10px 0 6px">WorldTimeMap</h1>'
 +'<form data-code><p style="margin:0 0 10px;color:#9fb3c8">'+t("Отправьте боту <b>/app</b> и введите код.","Send <b>/app</b> to the bot and enter the code.")+'</p>'
 +'<input name="code" maxlength="12" autocomplete="off" spellcheck="false" style="'+field+';letter-spacing:4px;text-transform:uppercase">'
 +'<button style="'+button+'">'+t("Войти","Sign in")+'</button>'
 +'<p data-msg style="min-height:22px;margin:6px 0;color:#ff9b8a"></p>'
 +'<a href="https://t.me/WorldTimeMapBot" target="_blank" style="color:#7fb4ff">'+t("Открыть бота","Open the bot")+'</a></form>'
 +(linking?'<button type="button" data-back style="'+button+';background:none;border:1px solid #2b4257;margin-top:14px">'+t("Назад","Back")+'</button>'
 :'<form data-new style="margin-top:18px;border-top:1px solid #2b4257;padding-top:14px"><p style="margin:0 0 10px;color:#9fb3c8">'+t("Или без Telegram","Or without Telegram")+'</p>'
 +'<input name="username" required maxlength="21" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="'+t("юзернейм: латиница, от 4","username: Latin, 4+")+'" style="'+field+'">'
 +'<input name="nick" required maxlength="24" autocomplete="off" placeholder="'+t("ник","nickname")+'" style="'+field+'">'
 +'<button style="'+button+'">'+t("Создать аккаунт","Create account")+'</button>'
 +'<p data-msg style="min-height:22px;margin:6px 0;color:#ff9b8a"></p></form>')
 +'</div>';
document.body.appendChild(box);
var ERRORS={code:t("Код неверный или устарел.","Wrong or expired code."),
  too_fast:t("Слишком много попыток, попробуйте позже.","Too many attempts, try later."),
  username:t("Юзернейм: 4–20 латинских букв, цифр или _, первой буква.","Username: 4–20 Latin letters, digits or _, starting with a letter."),
  nick:t("Ник: 2–24 буквы или цифры.","Nickname: 2–24 letters or digits."),
  username_taken:t("Этот юзернейм занят.","This username is taken."),
  nick_taken:t("Этот ник занят.","This nickname is taken.")};
function send(form,url,body){
  var msg=form.querySelector("[data-msg]"),btn=form.querySelector("button");msg.textContent="";btn.disabled=true;
  fetch(url,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(body)})
  .then(function(r){return r.json();}).then(function(d){
    if(!d.ok){btn.disabled=false;msg.textContent=ERRORS[d.error]||t("Не получилось.","Something went wrong.");return;}
    /* другой аккаунт — копия прежнего на этом устройстве не нужна */
    ["wa_state","wa_unsent"].forEach(function(k){localStorage.removeItem(k);});
    sessionStorage.removeItem(LINK);localStorage.setItem(KEY,d.token);location.reload();
  }).catch(function(){btn.disabled=false;msg.textContent=t("Нет связи с сервером.","Cannot reach the server.");});
}
var codeForm=box.querySelector("[data-code]"),newForm=box.querySelector("[data-new]");
codeForm.onsubmit=function(e){e.preventDefault();send(codeForm,"/api/desktop/login",{code:codeForm.code.value});};
if(newForm)newForm.onsubmit=function(e){e.preventDefault();send(newForm,"/api/desktop/register",{username:newForm.username.value,nick:newForm.nick.value,lang:ru?"ru":"en"});};
var back=box.querySelector("[data-back]");
if(back)back.onclick=function(){sessionStorage.removeItem(LINK);location.reload();};
})();
