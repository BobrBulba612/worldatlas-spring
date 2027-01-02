/* напоминания уведомлениями: без разрешения напоминание не создаётся */
(function(){
var native=window.WTMNative,desktop=!native&&navigator.userAgent.indexOf("WorldTimeMapDesktop")>=0;
function t(ru,en){return S.lang==="en"?en:ru;}
function allowed(){
  if(native){
    if(!native.notificationsEnabled){
      if(!S.app)return Promise.resolve(true);
      toast(t("Обновите приложение, чтобы получать напоминания.","Update the app to get reminders."));return Promise.resolve(false);
    }
    if(native.notificationsEnabled())return Promise.resolve(true);
    native.requestNotifications();
    toast(t("Включите уведомления и нажмите «Сохранить» ещё раз.","Allow notifications, then press Save again."));
    return Promise.resolve(false);
  }
  var no=function(){toast(t("Без уведомлений напоминание не придёт. Разрешите их.","Allow notifications, otherwise the reminder cannot reach you."));return false;};
  if(desktop){
    if(!window.Notification)return Promise.resolve(no());
    return Notification.requestPermission().then(function(p){return p==="granted"||no();});
  }
  var app=window.Telegram&&Telegram.WebApp;
  if(!app||!app.requestWriteAccess||!app.isVersionAtLeast||!app.isVersionAtLeast("6.9"))return Promise.resolve(true);
  return new Promise(function(done){app.requestWriteAccess(function(ok){done(ok||no());});});
}
var button=document.getElementById("mr_save"),save=button.onclick,asking=false;
button.onclick=function(){
  if(asking)return;asking=true;
  var self=this;
  allowed().then(function(ok){asking=false;if(ok)save.call(self);},function(){asking=false;save.call(self);});
};

function list(){
  return (S.reminders||[]).filter(function(r){return r.zone;}).map(function(r){
    var days=String(r.daysEn||"").toLowerCase();
    return {id:r.id,time:r.time,zone:r.zone,text:r.text||r.city||"",
      days:["mon","tue","wed","thu","fri","sat","sun"].filter(function(d){return days==="every day"||days.indexOf(d)>=0;})};
  });
}
/* Android сам ставит будильники, приложение может быть закрыто */
if(native&&native.setReminders){
  var sent="";
  setInterval(function(){
    if(!S.reminders)return;
    var json=JSON.stringify(list());
    if(json!==sent){sent=json;native.setReminders(json);}
  },3000);
}
/* компьютер: уведомление показывает открытое приложение */
function now(zone){
  var shift=/^(?:UTC|GMT)?([+-])(\d\d?)(?::(\d\d))?$/.exec(zone),date=new Date(),options={weekday:"short",hour:"2-digit",minute:"2-digit",hourCycle:"h23"};
  if(shift){date=new Date(date.getTime()+(shift[1]==="-"?-1:1)*((+shift[2])*60+(+shift[3]||0))*60000);options.timeZone="UTC";}
  else options.timeZone=zone;
  var part={};new Intl.DateTimeFormat("en-US",options).formatToParts(date).forEach(function(p){part[p.type]=p.value;});
  return {day:part.weekday.toLowerCase(),time:part.hour+":"+part.minute};
}
if(desktop&&window.Notification){
  setInterval(function(){
    list().forEach(function(r){
      try{
        var at=now(r.zone);
        if(at.time!==r.time||r.days.indexOf(at.day)<0)return;
        var key="rem_shown_"+r.id,stamp=new Date().toDateString()+at.time;
        if(localStorage.getItem(key)===stamp)return;
        localStorage.setItem(key,stamp);
        new Notification("\u23f0 WorldTimeMap",{body:r.text});
      }catch(e){}
    });
  },15000);
}
})();
