/* Консоль команд бота для владельца, в Telegram и в приложениях. */
(function(){
"use strict";
var open,box,log,input;
function safe(t){return esc(t).replace(/&amp;(amp|lt|gt|quot|#39);/g,"&$1;").replace(/&lt;(\/?)(b|i|u|code|pre)&gt;/g,"<$1$2>").replace(/&lt;a href=.*?&gt;|&lt;\/a&gt;/g,"");}
function add(html,mine){var d=document.createElement("div");d.style.cssText="white-space:pre-wrap;word-break:break-word;margin:6px 0;padding:8px 10px;border-radius:10px;background:"+(mine?"#1f4d7a":"#1b2836");d.innerHTML=html;log.appendChild(d);log.scrollTop=log.scrollHeight;return d;}
async function send(o,label){
  add(esc(label),true);
  try{
    var r=await POST("/api/console",o);
    if(!r.ok)return add("Ошибка "+esc(r.error||""));
    if(!r.replies.length)add("<i>Без ответа. Фото и файлы приходят в чат бота.</i>");
    r.replies.forEach(function(m){
      var d=add(safe(m.text||""));
      m.buttons.forEach(function(b){
        var x=document.createElement("button");x.textContent=b.text;x.style.cssText="margin:4px 4px 0 0;padding:6px 10px;border:0;border-radius:8px;background:#3d8bfd;color:#fff";
        x.onclick=function(){if(b.data)send({data:b.data},b.text);else if(b.url)window.open(b.url,"_blank");};
        d.appendChild(x);
      });
      log.scrollTop=log.scrollHeight;
    });
  }catch(e){add("Нет связи");}
}
function build(){
  box=document.createElement("div");
  box.style.cssText="position:fixed;inset:0;z-index:9000;display:flex;flex-direction:column;background:#0b1622;color:#e8f0f7;font:14px/1.45 ui-monospace,monospace;padding:max(12px,env(safe-area-inset-top)) 12px 12px";
  box.innerHTML='<div style="display:flex;justify-content:space-between;align-items:center"><b>Консоль</b><button type="button" style="background:none;border:0;color:inherit;font-size:24px">×</button></div><div style="flex:1;overflow:auto"></div><form style="display:flex;gap:8px"><input autocomplete="off" autocapitalize="off" placeholder="/help" style="flex:1;min-width:0;padding:10px;border-radius:10px;border:1px solid #2b4257;background:#122233;color:inherit;font:inherit"><button style="padding:10px 16px;border:0;border-radius:10px;background:#3d8bfd;color:#fff">›</button></form>';
  log=box.children[1];input=box.querySelector("input");
  box.querySelector("button").onclick=function(){box.remove();};
  box.querySelector("form").onsubmit=function(e){e.preventDefault();var t=input.value.trim();if(t){input.value="";send({text:t},t);}};
}
/* кнопка появляется в настройках, когда известна роль */
var timer=setInterval(function(){
  if(!authData()||S.role!=="OWNER"&&S.role!=="ADMIN"||open)return;
  var anchor=document.getElementById("ver");if(!anchor)return;
  open=document.createElement("button");open.type="button";open.textContent="Консоль";
  open.style.cssText="display:block;width:100%;margin:12px 0;padding:14px;border-radius:14px;border:1px solid currentColor;background:none;color:inherit;font:inherit;cursor:pointer";
  open.onclick=function(){if(!box)build();document.body.appendChild(box);input.focus();};
  anchor.parentNode.insertBefore(open,anchor);clearInterval(timer);
},1000);
})();
