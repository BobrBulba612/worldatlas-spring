/* «Мои данные»: скачать и удалить — в профиле */
(function(){
var page=document.getElementById("p2");
var section=document.createElement("div");
section.innerHTML='<div class="sec"></div><button type="button" class="btn w gy" data-get></button><button type="button" class="btn w dg" data-del style="margin-top:8px"></button>';
page.appendChild(section);
function en(){return S.lang==="en";}
function t(ru,e){return en()?e:ru;}
function labels(){
  section.querySelector(".sec").textContent=t("Мои данные","My data");
  section.querySelector("[data-get]").textContent=t("Скачать мои данные","Download my data");
  section.querySelector("[data-del]").textContent=t("Удалить мои данные","Delete my data");
}
labels();setInterval(labels,1000);
function post(url,extra){
  var body=Object.assign({initData:authData()},extra||{});
  return fetch(url,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(body)}).then(function(r){return r.json();});
}
function sheet(html){
  var box=document.createElement("div");
  box.style.cssText="position:fixed;inset:0;z-index:95000;overflow:auto;display:flex;padding:16px;background:rgba(5,10,20,.75)";
  box.innerHTML='<div class="card" style="margin:auto;width:min(420px,100%)">'+html
    +'<div class="cs" data-msg role="status" style="margin-top:6px"></div><button type="button" class="btn w gy" data-close style="margin-top:8px">'+t("Закрыть","Close")+'</button></div>';
  document.body.appendChild(box);
  box.querySelector("[data-close]").onclick=function(){box.remove();};
  return box;
}
var offline=function(){toast(t("Нет связи с сервером.","Cannot reach the server."));};

section.querySelector("[data-get]").onclick=function(){
  post("/api/account/export").then(function(d){
    if(!d.ok){toast(t("Не получилось, попробуйте позже.","Failed, try later."));return;}
    /* в Telegram и старом APK файл сохранить нечем — там только копирование */
    var android=window.WTMNative,desktop=!android&&!!window.DESK_AUTH||navigator.userAgent.indexOf("Electron")>=0;
    var canSave=android?!!android.saveFile:desktop;
    var box=sheet('<textarea readonly rows="12" style="box-sizing:border-box;width:100%;padding:10px;border-radius:10px;border:1px solid var(--bd);background:transparent;color:inherit;font:12px/1.4 monospace"></textarea>'
      +(canSave?'<button type="button" class="btn w" data-save style="margin-top:8px">'+t("Сохранить файл","Save file")+'</button>':'')
      +'<button type="button" class="btn w'+(canSave?" gy":"")+'" data-copy style="margin-top:8px">'+t("Скопировать","Copy")+'</button>'
      +(canSave?'':'<div class="cs" style="margin-top:6px">'+(android?t("Чтобы сохранять файлом, установите новую версию приложения.","Install the new app version to save a file."):t("Файлом можно получить в боте: /export","Get it as a file in the bot: /export"))+'</div>'));
    var area=box.querySelector("textarea"),msg=box.querySelector("[data-msg]");area.value=d.text;
    var save=box.querySelector("[data-save]");
    if(save)save.onclick=function(){
      if(android){android.saveFile(d.text);return;}
      var link=document.createElement("a");link.href=URL.createObjectURL(new Blob([d.text],{type:"text/plain;charset=utf-8"}));
      link.download="worldtimemap-data.txt";document.body.appendChild(link);link.click();link.remove();
      setTimeout(function(){URL.revokeObjectURL(link.href);},10000);
    };
    box.querySelector("[data-copy]").onclick=function(){
      var done=function(){msg.textContent=t("Скопировано","Copied");};
      var old=function(){area.select();if(document.execCommand("copy"))done();};
      if(navigator.clipboard)navigator.clipboard.writeText(d.text).then(done,old);else old();
    };
  }).catch(offline);
};

section.querySelector("[data-del]").onclick=function(){
  var password=!!(S.app&&S.hasPassword);
  var box=sheet('<div class="ct">'+t("Удалить все данные?","Delete all data?")+'</div><p class="cs">'
    +t("Настройки, избранное, свои города, напоминания и чат поддержки будут стёрты без восстановления.","Settings, favorites, custom cities, reminders and the support chat will be erased for good.")
    +(S.app?" "+t("Аккаунт приложения будет удалён.","Your app account will be removed."):" "+t("Роль сотрудника и блокировка сохраняются.","A staff role or a ban stays."))+'</p>'
    +(password?'<input type="password" maxlength="72" placeholder="'+t("пароль","password")+'" style="box-sizing:border-box;width:100%;margin-bottom:8px;padding:11px;border-radius:10px;border:1px solid var(--bd);background:transparent;color:inherit;font:inherit">':'')
    +'<button type="button" class="btn w dg" data-yes>'+t("Да, удалить","Yes, delete")+'</button>');
  var yes=box.querySelector("[data-yes]"),msg=box.querySelector("[data-msg]"),input=box.querySelector("input");
  yes.onclick=function(){
    yes.disabled=true;
    post("/api/account/delete",{confirm:true,password:input?input.value:""}).then(function(d){
      if(!d.ok){yes.disabled=false;
        msg.textContent=d.error==="wrong_password"?t("Неверный пароль.","Wrong password."):d.error==="too_fast"?t("Слишком много попыток, подождите 10 минут.","Too many attempts, wait 10 minutes."):t("Не получилось.","Something went wrong.");
        return;}
      /* чтобы фоновые запросы не завели запись заново и не вернули настройки */
      window.authData=function(){return "";};
      ["wa_state","wa_unsent","deskToken","deskLang"].forEach(function(k){localStorage.removeItem(k);});
      if(window.WTMNative&&window.WTMNative.setReminders)window.WTMNative.setReminders("[]");
      if(window.WTMNative)window.WTMNative.save(JSON.stringify({lang:"ru",home:"",cities:[]}));
      if(!window.DESK_AUTH&&window.Telegram&&Telegram.WebApp.close)Telegram.WebApp.close();
      location.reload();
    }).catch(function(){yes.disabled=false;offline();});
  };
};
})();
