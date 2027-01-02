/* Офлайн-режим приложений: сначала сеть, без неё (или пока сервер спит) — сохранённая копия. */
var CACHE="wtm-v54",FILES=["index.html", "console.js", "admin.js", "appeal.js", "account.js", "notify.js", "desktop.js", "extra.js", "land.svg", "look.js", "manifest.json", "map.js", "planet.png", "sync.js", "zones.js", "fonts/OFL.txt", "fonts/golos-text-cyrillic-wght-normal.woff2", "fonts/golos-text-latin-wght-normal.woff2"];
self.addEventListener("install",function(e){e.waitUntil(caches.open(CACHE).then(function(c){return c.addAll(FILES);}).then(function(){return self.skipWaiting();}));});
self.addEventListener("activate",function(e){e.waitUntil(caches.keys().then(function(keys){
  return Promise.all(keys.filter(function(k){return k!==CACHE;}).map(function(k){return caches.delete(k);}));}).then(function(){return self.clients.claim();}));});
self.addEventListener("fetch",function(e){
  var url=new URL(e.request.url);
  if(e.request.method!=="GET"||url.origin!==location.origin||url.pathname.indexOf("/app/")!==0)return;
  e.respondWith(caches.open(CACHE).then(function(cache){
    return cache.match(e.request,{ignoreSearch:true}).then(function(saved){
      var net=fetch(e.request).then(function(r){
        if(r.ok){cache.put(url.pathname,r.clone());return r;}
        return saved&&r.status>=500?saved:r;
      });
      if(!saved)return net;
      var slow=new Promise(function(done){setTimeout(function(){done(saved);},4000);});
      return Promise.race([net.catch(function(){return saved;}),slow]);
    });
  }));
});
