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
  css.textContent="html:not(.appacc) #b_link,html:not(.appacc) #acc,html.appacc #s_rem,html.appacc #s_rem2,html.appacc #b_rem,html.appacc #b_rem2{display:none!important}";
  document.head.appendChild(css);
  var link=document.createElement("button");link.type="button";link.className="btn w full";link.id="b_link";
  link.onclick=function(){sessionStorage.setItem(LINK,"1");location.reload();};
  document.getElementById("b_adv").before(link);
  /* профиль аккаунта приложения: юзернейм, ник и пароль */
  var acc=document.createElement("div");acc.id="acc";
  acc.innerHTML='<div class="sec"></div><button type="button" class="btn w gy" data-acc></button><form class="card" hidden style="margin-top:8px">'+["username","nick","newPassword","password"].map(function(n){
    return '<input name="'+n+'" '+(/assword/.test(n)?'type="password" maxlength="72"':'maxlength="24"')+' autocapitalize="none" spellcheck="false" style="box-sizing:border-box;width:100%;margin-bottom:8px;padding:11px;border-radius:10px;border:1px solid var(--bd);background:transparent;color:inherit;font:inherit">';
  }).join("")+'<button class="btn w full"></button><div class="cs" role="status" style="margin-top:6px"></div></form>';
  document.getElementById("p2").appendChild(acc);
  var form=acc.querySelector("form"),note=form.querySelector(".cs"),filled=false,toggle=acc.querySelector("[data-acc]");
  toggle.onclick=function(){form.hidden=!form.hidden;note.textContent="";if(!form.hidden)form.scrollIntoView({block:"nearest"});};
  form.onsubmit=function(e){
    e.preventDefault();
    var en=(window.S||{}).lang==="en";
    fetch("/api/account",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({initData:window.DESK_AUTH,
      username:form.username.value,nick:form.nick.value,newPassword:form.newPassword.value,password:form.password.value})})
    .then(function(r){return r.json();}).then(function(d){
      var errors={username:en?"Username: 4–20 Latin letters, digits or _.":"Юзернейм: 4–20 латинских букв, цифр или _.",
        nick:en?"Nickname: 2–24 letters or digits.":"Ник: 2–24 буквы или цифры.",
        username_taken:en?"This username is taken.":"Этот юзернейм занят.",nick_taken:en?"This nickname is taken.":"Этот ник занят.",
        password:en?"Password: 8 to 72 characters.":"Пароль: от 8 до 72 знаков.",
        wrong_password:en?"Wrong current password.":"Неверный текущий пароль.",
        too_fast:en?"Too many attempts, wait 10 minutes.":"Слишком много попыток, подождите 10 минут."};
      note.textContent=d.ok?(en?"Saved":"Сохранено"):errors[d.error]||(en?"Something went wrong.":"Не получилось.");
      if(d.ok){form.newPassword.value=form.password.value="";filled=false;loadState();}
    }).catch(function(){note.textContent=en?"Cannot reach the server.":"Нет связи с сервером.";});
  };
  setInterval(function(){
    var state=window.S||{};
    document.documentElement.classList.toggle("appacc",!!state.app);
    link.textContent=state.lang==="en"?"Link Telegram":"Привязать Telegram";
    var en=state.lang==="en",has=!!state.hasPassword;
    acc.querySelector(".sec").textContent=en?"Account":"Аккаунт";
    form.username.placeholder=en?"username":"юзернейм";form.nick.placeholder=en?"nickname":"ник";
    form.newPassword.placeholder=has?(en?"new password (optional)":"новый пароль (если нужно)"):(en?"set a password, 8+ characters":"придумайте пароль, от 8 знаков");
    form.password.placeholder=en?"current password":"текущий пароль";form.password.style.display=has?"":"none";
    form.querySelector("button").textContent=en?"Save":"Сохранить";
    toggle.textContent=en?"\u2699\ufe0f Settings":"\u2699\ufe0f Настройки";
    if(state.app&&!filled){filled=true;form.username.value=state.username||"";form.nick.value=state.firstName||"";}
  },500);
  if(!linking)return;
}
/* самый первый экран — язык */
var picked=localStorage.getItem("deskLang");
if(picked)ru=picked==="ru";
else if(!linking){
  var first=document.createElement("div");first.id="langbox";
  first.style.cssText="position:fixed;inset:0;z-index:100000;display:flex;background:#0b1622;color:#e8f0f7;font:15px/1.5 system-ui,sans-serif";
  var choice="display:block;width:100%;margin-top:10px;padding:14px;border:0;border-radius:10px;background:#3d8bfd;color:#fff;font-size:17px;cursor:pointer";
  first.innerHTML='<div style="margin:auto;width:min(300px,85vw);text-align:center"><img src="planet.png" width="72" height="72" alt="">'
   +'<h1 style="font-size:20px;margin:14px 0">Choose language<br>Выберите язык</h1>'
   +'<button type="button" data-l="ru" style="'+choice+'">Русский</button><button type="button" data-l="en" style="'+choice+'">English</button></div>';
  document.body.appendChild(first);
  first.onclick=function(e){var l=e.target.getAttribute("data-l");if(l){localStorage.setItem("deskLang",l);location.reload();}};
  return;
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
 +'<input name="username" required maxlength="21" autocomplete="username" autocapitalize="none" spellcheck="false" placeholder="'+t("юзернейм: латиница, от 4","username: Latin, 4+")+'" style="'+field+'">'
 +'<input name="nick" maxlength="24" autocomplete="off" placeholder="'+t("ник","nickname")+'" style="'+field+'">'
 +'<input name="password" type="password" required maxlength="72" autocomplete="current-password" placeholder="'+t("пароль: от 8 знаков","password: 8+ characters")+'" style="'+field+'">'
 +'<button style="'+button+'">'+t("Создать аккаунт","Create account")+'</button>'
 +'<p data-msg style="min-height:22px;margin:6px 0;color:#ff9b8a"></p>'
 +'<a href="#" data-mode style="color:#7fb4ff">'+t("Уже есть аккаунт? Войти по паролю","Have an account? Sign in with password")+'</a></form>')
 +(linking?'':'<p style="margin:14px 0 0"><a href="#" data-lang style="color:#7d93a8">'+t("Сменить язык","Change language")+'</a></p>')
 +'</div>';
document.body.appendChild(box);
var change=box.querySelector("[data-lang]");
if(change)change.onclick=function(e){e.preventDefault();localStorage.removeItem("deskLang");location.reload();};
var ERRORS={code:t("Код неверный или устарел.","Wrong or expired code."),
  too_fast:t("Слишком много попыток, попробуйте позже.","Too many attempts, try later."),
  username:t("Юзернейм: 4–20 латинских букв, цифр или _, первой буква.","Username: 4–20 Latin letters, digits or _, starting with a letter."),
  nick:t("Ник: 2–24 буквы или цифры.","Nickname: 2–24 letters or digits."),
  username_taken:t("Этот юзернейм занят.","This username is taken."),
  nick_taken:t("Этот ник занят.","This nickname is taken."),
  password:t("Пароль: от 8 до 72 знаков.","Password: 8 to 72 characters."),
  wrong_password:t("Неверный юзернейм или пароль.","Wrong username or password.")};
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
var signIn=false;
if(newForm){
  newForm.onsubmit=function(e){e.preventDefault();
    send(newForm,signIn?"/api/desktop/password":"/api/desktop/register",
      {username:newForm.username.value,password:newForm.password.value,nick:newForm.nick.value,lang:ru?"ru":"en"});};
  var mode=box.querySelector("[data-mode]");
  mode.onclick=function(e){e.preventDefault();signIn=!signIn;
    newForm.nick.style.display=signIn?"none":"";
    newForm.querySelector("button").textContent=signIn?t("Войти по паролю","Sign in"):t("Создать аккаунт","Create account");
    mode.textContent=signIn?t("Нет аккаунта? Создать","No account? Create one"):t("Уже есть аккаунт? Войти по паролю","Have an account? Sign in with password");};
}
var back=box.querySelector("[data-back]");
if(back)back.onclick=function(){sessionStorage.removeItem(LINK);location.reload();};
})();
