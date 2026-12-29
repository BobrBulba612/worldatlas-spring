/* Карта и шар: всё рисует видеокарта (WebGL), поэтому движение идёт без рывков.
   Если WebGL недоступен, остаётся простая плоская карта на обычном canvas. */
(function(){
"use strict";
var D=Math.PI/180;
var reduce=window.matchMedia&&matchMedia("(prefers-reduced-motion: reduce)").matches;
var landPromise=null;
/* суша одним контуром из land.svg */
function land(){
if(!landPromise)landPromise=fetch("land.svg").then(function(r){if(!r.ok)throw new Error("land");return r.text();}).then(function(t){return new Path2D(/ d="([^"]+)"/.exec(t)[1]);}).catch(function(e){landPromise=null;throw e;});
return landPromise;}
function wrap(lon){return ((lon+180)%360+360)%360-180;}
function clamp(v,a,b){return v<a?a:v>b?b:v;}

/* R — суша, G — мягкое свечение у берегов, B — огни городов */
function texture(path){
var W=2048,H=1024;
function canvas(w,h){var c=document.createElement("canvas");c.width=w;c.height=h;return c;}
var sharp=canvas(W,H),g=sharp.getContext("2d");g.scale(W/360,H/180);g.fillStyle="#fff";g.fill(path,"evenodd");
var small=canvas(256,128),s=small.getContext("2d");s.drawImage(sharp,0,0,256,128);
var soft=canvas(W,H),q=soft.getContext("2d");q.imageSmoothingQuality="high";q.drawImage(small,0,0,W,H);
var lights=canvas(W,H),l=lights.getContext("2d");l.fillStyle="#000";l.fillRect(0,0,W,H);l.globalCompositeOperation="lighter";
var z=window.ZONES||{};
Object.keys(z).forEach(function(k){if(k.indexOf("Etc/")===0||k.indexOf("Antarctica")===0||k.indexOf("/")<0)return;
var x=(z[k][1]+180)/360*W,y=(90-z[k][0])/180*H,r=9,gr=l.createRadialGradient(x,y,0,x,y,r);
gr.addColorStop(0,"rgba(255,255,255,.95)");gr.addColorStop(.3,"rgba(255,255,255,.4)");gr.addColorStop(1,"rgba(255,255,255,0)");
l.fillStyle=gr;l.fillRect(x-r,y-r,r*2,r*2);});
var a=g.getImageData(0,0,W,H),b=q.getImageData(0,0,W,H),c=l.getImageData(0,0,W,H),d=a.data;
for(var i=0;i<d.length;i+=4){d[i]=d[i+3];d[i+1]=b.data[i+3];d[i+2]=c.data[i];d[i+3]=255;}
g.putImageData(a,0,0);return sharp;}

var VS="attribute vec2 p;void main(){gl_Position=vec4(p,0.,1.);}";
var FS=[
"#ifdef GL_FRAGMENT_PRECISION_HIGH","precision highp float;","#else","precision mediump float;","#endif",
"uniform sampler2D tex;uniform vec2 res,center,ppd,sun;uniform float globe,radius,night,pr;",
"const float D=0.017453292519943;",
"float hash(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}",
"float line(float deg,float step,float w){float m=abs(mod(deg+step*.5,step)-step*.5);return 1.-smoothstep(0.,w,m);}",
"void main(){",
" vec2 px=vec2(gl_FragCoord.x-res.x*.5,gl_FragCoord.y-res.y*.5);",
" float lon,lat,limb=1.,alpha=1.,deg;",
" vec3 space=vec3(.027,.051,.118);",
" vec2 cell=floor(gl_FragCoord.xy/(pr*3.));float star=step(.9965,hash(cell))*(.25+.55*hash(cell+7.));",
" if(globe>.5){",
"  vec2 q=px/radius;float r2=dot(q,q);",
"  if(r2>1.){",
"   float r=sqrt(r2);float halo=exp(-(r-1.)*15.);",
"   gl_FragColor=vec4(space+vec3(.16,.42,.85)*halo*.75+star*(1.-halo),1.);return;}",
"  float c=sqrt(1.-r2),s0=sin(center.y*D),c0=cos(center.y*D);",
"  float sl=clamp(c*s0+q.y*c0,-1.,1.);lat=asin(sl)/D;lon=center.x+atan(q.x,c*c0-q.y*s0)/D;",
"  limb=.62+.38*c;alpha=clamp((1.-sqrt(r2))*radius,0.,1.);deg=1./(radius*D*max(c,.25));",
" }else{lon=center.x+px.x/ppd.x;lat=center.y+px.y/ppd.y;deg=1./ppd.x;",
"  if(lat>90.||lat<-90.){gl_FragColor=vec4(space+star,1.);return;}}",
" vec2 uv=vec2(fract((lon+180.)/360.),clamp((90.-lat)/180.,0.,1.));",
" vec3 t=texture2D(tex,uv).rgb;",
" float ground=smoothstep(.35,.65,t.r);",
" vec3 sea=mix(vec3(.035,.29,.52),vec3(.06,.45,.66),smoothstep(0.,.55,t.g));",
" float dry=smoothstep(12.,26.,abs(lat))*(1.-smoothstep(30.,46.,abs(lat)));",
" vec3 soil=mix(vec3(.33,.62,.30),vec3(.64,.64,.33),dry*.65);",
" soil=mix(soil,vec3(.86,.90,.91),smoothstep(63.,77.,abs(lat)));",
" vec3 col=mix(sea,soil,ground);",
" float grid=max(line(lon,30.,deg*1.2),line(lat,30.,deg*1.2));",
" col+=grid*.07;",
" float z=sin(lat*D)*sin(sun.x*D)+cos(lat*D)*cos(sun.x*D)*cos((lon-sun.y)*D);",
" float dayk=mix(1.,smoothstep(-.14,.12,z),night);",
" vec3 dark=col*vec3(.17,.21,.40)+vec3(.012,.016,.045);",
" col=mix(dark,col,dayk);",
" col+=vec3(.55,.24,.04)*night*exp(-z*z*110.)*.38;",
" col+=vec3(1.,.76,.36)*t.b*night*(1.-smoothstep(-.12,.02,z))*(.35+.65*ground);",
" col*=limb;",
" if(globe>.5){col+=vec3(.20,.48,.90)*pow(1.-(limb-.62)/.38,3.)*.45*(.35+.65*dayk);col=mix(space+vec3(.12,.31,.64),col,alpha);}",
" gl_FragColor=vec4(col,1.);}"].join("\n");

/* opt: canvas, onFrame(), onTap(x,y), sun(), enabled() */
function View(opt){
var v=this,c=opt.canvas;v.c=c;v.opt=opt;
v.mode="flat";v.lon=0;v.lat=12;v.zoom=1;v.w=0;v.h=0;v.gl=null;v.ready=false;v.path=null;
var vx=0,vy=0,raf=0,last=0,fly=null,ptr={},moved=0,started=0,lastTap=0,samples=[];
v.spin=false;v.night=true;
v.size=function(){var r=c.getBoundingClientRect();v.w=r.width;v.h=r.height;return r;};
v.radius=function(){return Math.max(10,Math.min(v.w,v.h)/2-14)*v.zoom;};
/* пиксели на градус плоской карты: в общем виде весь мир по ширине */
v.ppd=function(){var x=Math.max(v.w,1)/360*v.zoom;return [x,Math.max(Math.max(v.h,1)/150,x)];};
function limits(){
v.zoom=clamp(v.zoom,1,v.mode==="globe"?3.2:14);v.lon=wrap(v.lon);
if(v.mode==="globe")v.lat=clamp(v.lat,-78,78);
else{var half=v.h/2/v.ppd()[1],top=Math.max(0,86-half),bottom=Math.min(0,-62+half);
v.lat=half>=74?12:clamp(v.lat,bottom,top);}}
/* место точки на экране или null, если её сейчас не видно */
v.project=function(lat,lon){
if(v.mode==="globe"){
var f=lat*D,f0=v.lat*D,d=(lon-v.lon)*D,cosc=Math.sin(f0)*Math.sin(f)+Math.cos(f0)*Math.cos(f)*Math.cos(d);
if(cosc<0.1)return null;var R=v.radius();
return [v.w/2+R*Math.cos(f)*Math.sin(d),v.h/2-R*(Math.cos(f0)*Math.sin(f)-Math.sin(f0)*Math.cos(f)*Math.cos(d))];}
var p=v.ppd(),x=v.w/2+wrap(lon-v.lon)*p[0],y=v.h/2-(lat-v.lat)*p[1];
return x<-20||x>v.w+20||y<-20||y>v.h+20?null:[x,y];};
v.zoomed=function(){return v.zoom>1.02;};
function touchAction(){c.style.touchAction=v.mode==="globe"||v.zoomed()?"none":"pan-y";}
function setup(){
var gl=c.getContext("webgl",{antialias:false,alpha:false,powerPreference:"low-power"});
if(!gl)return false;
function sh(type,src){var s=gl.createShader(type);gl.shaderSource(s,src);gl.compileShader(s);return gl.getShaderParameter(s,gl.COMPILE_STATUS)?s:null;}
var a=sh(gl.VERTEX_SHADER,VS),b=sh(gl.FRAGMENT_SHADER,FS);if(!a||!b)return false;
var p=gl.createProgram();gl.attachShader(p,a);gl.attachShader(p,b);gl.linkProgram(p);
if(!gl.getProgramParameter(p,gl.LINK_STATUS))return false;
gl.useProgram(p);
var buf=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,buf);gl.bufferData(gl.ARRAY_BUFFER,new Float32Array([-1,-1,3,-1,-1,3]),gl.STATIC_DRAW);
var loc=gl.getAttribLocation(p,"p");gl.enableVertexAttribArray(loc);gl.vertexAttribPointer(loc,2,gl.FLOAT,false,0,0);
var tx=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,tx);
gl.texImage2D(gl.TEXTURE_2D,0,gl.RGB,gl.RGB,gl.UNSIGNED_BYTE,v.image);
gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.REPEAT);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
v.u={};["res","center","ppd","sun","globe","radius","night","pr"].forEach(function(n){v.u[n]=gl.getUniformLocation(p,n);});
v.gl=gl;return true;}
c.addEventListener("webglcontextlost",function(e){e.preventDefault();v.gl=null;});
c.addEventListener("webglcontextrestored",function(){if(setup())v.redraw();});
v.load=function(){
if(v.ready||v.loading)return;v.loading=true;
land().then(function(path){v.path=path;v.image=texture(path);if(!setup())v.flatOnly=true;v.ready=true;v.loading=false;v.redraw();})
.catch(function(){v.loading=false;});};
function paint(){
if(!v.w||!v.h)v.size();if(!v.w||!v.h)return;
limits();
var pr=Math.min(window.devicePixelRatio||1,1.5),w=Math.round(v.w*pr),h=Math.round(v.h*pr);
if(v.ready){
if(c.width!==w||c.height!==h){c.width=w;c.height=h;}
var s=opt.sun(),p=v.ppd(),gl=v.gl;
if(gl){gl.viewport(0,0,w,h);
gl.uniform2f(v.u.res,w,h);gl.uniform2f(v.u.center,v.lon,v.lat);gl.uniform2f(v.u.ppd,p[0]*pr,p[1]*pr);gl.uniform2f(v.u.sun,s[0],s[1]);
gl.uniform1f(v.u.globe,v.mode==="globe"?1:0);gl.uniform1f(v.u.radius,v.radius()*pr);gl.uniform1f(v.u.night,v.night?1:0);gl.uniform1f(v.u.pr,pr);
gl.drawArrays(gl.TRIANGLES,0,3);}
else{var g=c.getContext("2d");if(g){v.mode="flat";g.setTransform(1,0,0,1,0,0);g.fillStyle="#0c5a8c";g.fillRect(0,0,w,h);g.fillStyle="#6aa84a";
for(var k=-1;k<=1;k++){g.setTransform(p[0]*pr,0,0,p[1]*pr,w/2+(k*360-180-v.lon)*p[0]*pr,h/2-(90-v.lat)*p[1]*pr);g.fill(v.path,"evenodd");}
g.setTransform(1,0,0,1,0,0);}}}
opt.onFrame();}
function tick(t){
raf=0;var dt=last?Math.min(48,t-last):16;last=t;var more=false;
if(fly){var k=Math.min(1,(t-fly.t0)/fly.ms),e=k<.5?4*k*k*k:1-Math.pow(-2*k+2,3)/2;
v.lon=fly.lon+fly.dlon*e;v.lat=fly.lat+fly.dlat*e;v.zoom=fly.z+fly.dz*e;if(k<1)more=true;else{fly=null;touchAction();}}
else if(!points().length){
if(Math.abs(vx)>.0006||Math.abs(vy)>.0006){v.lon+=vx*dt;v.lat+=vy*dt;var f=Math.exp(-dt/260);vx*=f;vy*=f;more=true;}
else{vx=vy=0;if(v.spin&&v.mode==="globe"&&opt.enabled()){v.lon+=dt*.006;more=true;}}}
paint();
if(more){if(!raf)raf=requestAnimationFrame(tick);}else last=0;}
v.redraw=function(){if(!raf)raf=requestAnimationFrame(tick);};
v.stop=function(){vx=vy=0;fly=null;};
v.setMode=function(m){if(v.flatOnly)m="flat";if(m!==v.mode){v.mode=m;v.zoom=1;v.stop();}touchAction();};
v.flyTo=function(lat,lon,zoom){
vx=vy=0;if(zoom==null)zoom=v.zoom;
if(reduce){v.lat=lat;v.lon=lon;v.zoom=zoom;touchAction();v.redraw();return;}
fly={t0:performance.now(),ms:700,lon:v.lon,lat:v.lat,z:v.zoom,dlon:wrap(lon-v.lon),dlat:lat-v.lat,dz:zoom-v.zoom};last=0;v.redraw();};
/* градусы на пиксель в текущем масштабе */
function perPx(){if(v.mode==="globe"){var k=1/D/v.radius();return [k,k];}var p=v.ppd();return [1/p[0],1/p[1]];}
function pan(dx,dy){var k=perPx();v.lon-=dx*k[0];v.lat+=dy*k[1];}
v.zoomBy=function(f,cx,cy){
var before=v.zoom,old=perPx();v.zoom=clamp(v.zoom*f,1,v.mode==="globe"?3.2:14);
if(v.mode==="flat"&&cx!=null){var r=c.getBoundingClientRect(),now=perPx(),dx=cx-r.left-v.w/2,dy=cy-r.top-v.h/2;
v.lon+=dx*(old[0]-now[0]);v.lat-=dy*(old[1]-now[1]);}
if(before!==v.zoom){touchAction();v.redraw();}};
function points(){return Object.keys(ptr).map(function(k){return ptr[k];});}
c.addEventListener("pointerdown",function(e){
if(e.button>0)return;fly=null;vx=vy=0;
if(!points().length){moved=0;started=e.timeStamp;samples=[];}
ptr[e.pointerId]={x:e.clientX,y:e.clientY};
try{c.setPointerCapture(e.pointerId);}catch(x){}});
c.addEventListener("pointermove",function(e){
var p=ptr[e.pointerId];if(!p)return;
var a=points().map(function(q){return {x:q.x,y:q.y};}),dx=e.clientX-p.x,dy=e.clientY-p.y;
p.x=e.clientX;p.y=e.clientY;moved+=Math.abs(dx)+Math.abs(dy);
if(points().length===1){pan(dx,dy);samples.push({t:e.timeStamp,x:e.clientX,y:e.clientY});if(samples.length>8)samples.shift();}
else{var b=points(),d0=Math.hypot(a[0].x-a[1].x,a[0].y-a[1].y),d1=Math.hypot(b[0].x-b[1].x,b[0].y-b[1].y);
moved+=100;samples=[];pan(dx/2,dy/2);if(d0>0&&d1>0)v.zoomBy(d1/d0,(b[0].x+b[1].x)/2,(b[0].y+b[1].y)/2);}
v.redraw();});
function up(e){
if(!ptr[e.pointerId])return;delete ptr[e.pointerId];
if(points().length)return;
if(e.type==="pointerup"&&moved<8&&e.timeStamp-started<500){
if(e.timeStamp-lastTap<300){v.zoomBy(2,e.clientX,e.clientY);lastTap=0;}else{lastTap=e.timeStamp;if(opt.onTap)opt.onTap(e.clientX,e.clientY);}}
else if(!reduce&&samples.length>1){
/* инерция по скорости за последние 100 мс */
var end=samples[samples.length-1],i=0;while(i<samples.length-2&&end.t-samples[i].t>100)i++;
var s=samples[i],ms=end.t-s.t;
if(ms>0&&e.timeStamp-end.t<60){var k=perPx();vx=clamp(-(end.x-s.x)/ms*k[0],-.25,.25);vy=clamp((end.y-s.y)/ms*k[1],-.2,.2);}}
last=0;v.redraw();}
c.addEventListener("pointerup",up);c.addEventListener("pointercancel",up);
c.addEventListener("lostpointercapture",function(e){delete ptr[e.pointerId];});
c.addEventListener("wheel",function(e){
/* обычное колесо листает страницу; приближаем с Ctrl, щипком тачпада или уже на приближенной карте */
if(!e.ctrlKey&&v.mode==="flat"&&!v.zoomed()&&e.deltaY>0)return;
e.preventDefault();v.zoomBy(Math.exp(-e.deltaY*(e.ctrlKey?.01:.0018)),e.clientX,e.clientY);},{passive:false});
c.addEventListener("keydown",function(e){
var s={ArrowLeft:[60,0],ArrowRight:[-60,0],ArrowUp:[0,45],ArrowDown:[0,-45]}[e.key];
if(s){var k=perPx();v.flyTo(clamp(v.lat+s[1]*k[1],-78,78),v.lon-s[0]*k[0]);}
else if(e.key==="+"||e.key==="=")v.zoomBy(1.5);else if(e.key==="-")v.zoomBy(1/1.5);else return;
e.preventDefault();e.stopPropagation();});
/* движение по карте не должно листать вкладки */
["touchstart","touchend"].forEach(function(n){c.addEventListener(n,function(e){e.stopPropagation();},{passive:true});});
/* два пальца: не даём браузеру увеличить всю страницу */
c.addEventListener("touchmove",function(e){if(e.touches.length>1)e.preventDefault();},{passive:false});
if(window.ResizeObserver)new ResizeObserver(function(){v.size();v.redraw();}).observe(c);
touchAction();}
window.WorldMap={View:View,land:land};
})();
