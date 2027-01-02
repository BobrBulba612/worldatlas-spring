/* админ-панель: обзор и пользователи */
(function(){
"use strict";
var tab="stats",query="",timer=0,seq=0;
function tr(ru,en){return S.lang==="en"?en:ru;}
function who(x){return (x.username?"@"+x.username:(x.firstName||tr("Без имени","No name")))+(x.app?" (app)":"");}
function card(n,label){return '<div class="card"><b>'+esc(n)+'</b><span class="cs">'+label+"</span></div>";}
function tabs(role){
var list=[["stats",tr("Обзор","Overview")]];
if(rk(role)>=3)list.push(["users",tr("Пользователи","Users")]);
return '<div class="atabs">'+list.map(function(t){return '<button type="button" class="btn sm'+(tab===t[0]?"":" gy")+'" data-tab="'+t[0]+'">'+t[1]+"</button>";}).join("")+
'<button type="button" class="btn sm gy" data-tab="'+tab+'" aria-label="'+tr("Обновить","Refresh")+'">\u21bb</button></div>';}

window.renderAdmin=async function(){
var el=E("admbox"),role=S.role||"USER",my=++seq;
if(rk(role)<1){el.innerHTML='<div class="em">'+T("noacc")+"</div>";return;}
if(tab==="users"&&rk(role)<3)tab="stats";
el.innerHTML=tabs(role)+'<div id="a_body"><div class="card">'+T("load")+"</div></div>";
el.querySelector(".atabs").onclick=function(e){var b=e.target.closest("[data-tab]");if(b){tab=b.dataset.tab;renderAdmin();}};
var box=E("a_body");
try{
if(tab==="stats"){
var d=await GET("/api/admin/stats"),c=await GET("/api/admin/stats/daily?days=60");if(my!==seq)return;
if(!d.ok){box.innerHTML=T("noacc");return;}
box.innerHTML='<div class="tiles">'+card(d.total,T("tot"))+card(d.withHome,T("wh"))+card(d.banned,tr("Заблокировано","Blocked"))+"</div>"
+'<div class="sec">'+T("chart")+'</div><div class="card">'+(c.ok?chart(c.series):T("noacc"))+"</div>";}
else{
box.innerHTML='<input class="inp" id="a_q" autocomplete="off"><div class="card" id="a_us">'+T("load")+"</div>";
var q=E("a_q");q.value=query;q.placeholder=tr("Поиск: имя или @юзернейм","Search: name or @username");
q.oninput=function(){query=q.value;clearTimeout(timer);timer=setTimeout(users,300);};
await users();}
}catch(e){box.innerHTML='<div class="card">'+T("err")+"</div>";}};

async function users(){
var el=E("a_us"),asked=query;if(!el)return;
try{var u=await GET("/api/admin/users?q="+encodeURIComponent(asked));if(asked!==query)return;
if(!u.ok){el.innerHTML=T("noacc");return;}
el.innerHTML=u.users.length?u.users.map(function(x,i){return '<div class="arow" data-i="'+i+'"><div>'+esc(who(x))+(x.banned?" \ud83d\udeab":"")+"<small>"+esc(x.username?x.firstName||"":tr("нет юзернейма","no username"))+'</small></div><span class="bd '+String(x.role||"user").toLowerCase()+'">'+x.role+"</span></div>";}).join(""):tr("Никого не нашлось","No one found");
el.querySelectorAll("[data-i]").forEach(function(row){row.onclick=function(){openUser(u.users[+row.dataset.i]);};});}catch(e){el.textContent=T("err");}}

async function openUser(x){
var r=await GET("/api/admin/roles");
if(!r.ok){toast(T("noacc"));return;}
admModal('<div class="ct">'+esc(who(x))+'</div><div class="cs">'+esc(x.firstName||"")+"</div>"
+(x.username&&!x.app?'<a class="btn w gy" style="display:block;text-align:center;text-decoration:none;margin-top:10px" href="https://t.me/'+encodeURIComponent(x.username)+'" target="_blank" rel="noopener">'+tr("Открыть в Telegram","Open in Telegram")+"</a>":"")
+'<label class="lbl" style="margin-top:12px">'+tr("Ранг","Rank")+'</label><select class="inp" id="au_role">'
+r.roles.map(function(n){return "<option"+(n===x.role?" selected":"")+">"+n+"</option>";}).join("")+"</select>"
+'<button class="btn w" id="au_save">'+T("save")+"</button>"
+'<button class="btn w '+(x.banned?"gy":"dg")+'" id="au_ban" style="margin-top:8px">'+(x.banned?T("unban"):T("ban"))+"</button>"
+'<button class="btn w gy" id="au_close" style="margin-top:8px">'+T("close")+"</button>");
E("au_close").onclick=admClose;
E("au_save").onclick=async function(){
var res=await POST("/api/admin/role",{chatId:x.chatId,role:E("au_role").value});
toast(res.ok?T("ok"):(res.error||T("fail")));if(res.ok){admClose();renderAdmin();}};
E("au_ban").onclick=async function(){
if(!x.banned&&!confirm(tr("Заблокировать ","Block ")+who(x)+"?"))return;
var res=await POST("/api/admin/ban",{chatId:x.chatId,banned:!x.banned});
toast(res.ok?T("ok"):(res.error||T("fail")));if(res.ok){admClose();renderAdmin();}};}
})();
