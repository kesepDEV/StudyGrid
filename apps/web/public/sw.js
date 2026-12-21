const CACHE='studygrid-shell-v5', STATIC='studygrid-static-v1';
// Content-hashed build files and versioned fonts never change, so serve them from the cache first.
const immutable=p=>p.startsWith('/_next/static/')||p.startsWith('/fonts/pretendard-');
const trim=async()=>{const c=await caches.open(STATIC),keys=await c.keys();await Promise.all(keys.slice(0,Math.max(0,keys.length-250)).map(k=>c.delete(k)))};
self.addEventListener('install',event=>{event.waitUntil(caches.open(CACHE).then(c=>c.addAll(['/','/icon.svg','/manifest.webmanifest'])));self.skipWaiting();});
self.addEventListener('activate',event=>event.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k!==CACHE&&k!==STATIC).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
self.addEventListener('fetch',event=>{const u=new URL(event.request.url);if(u.pathname.replace(/\/$/,'')==='/spotify')return;if(u.pathname.replace(/\/$/,'')==='/auth/callback')return;if(event.request.method!=='GET'||u.origin!==self.location.origin)return;
if(immutable(u.pathname)){event.respondWith(caches.open(STATIC).then(c=>c.match(event.request).then(hit=>hit||fetch(event.request).then(response=>{if(response.ok){c.put(event.request,response.clone()).then(trim);}return response;}))));return;}
event.respondWith(fetch(event.request).then(response=>{if(response.ok){const copy=response.clone();caches.open(CACHE).then(c=>c.put(event.request,copy));}return response;}).catch(()=>caches.match(event.request).then(hit=>hit||(event.request.mode==='navigate'?caches.match('/'):Response.error()))));});

// StudyGrid pushes are FCM data messages: {data:{type,title,body,...}}.
self.addEventListener('push',event=>{let p={};try{p=event.data?event.data.json():{}}catch{}const d=p.data||p;if(!d.body)return;
event.waitUntil(self.registration.showNotification(d.title||'StudyGrid',{body:d.body,tag:d.type||'studygrid',renotify:true,requireInteraction:d.type==='live',data:d,icon:'/icon.svg',badge:'/icon.svg'}));});
self.addEventListener('notificationclick',event=>{event.notification.close();event.waitUntil(self.clients.matchAll({type:'window',includeUncontrolled:true}).then(list=>{const open=list.find(c=>new URL(c.url).origin===self.location.origin);if(open){open.postMessage({push:event.notification.data});return open.focus()}return self.clients.openWindow('/?push='+encodeURIComponent((event.notification.data||{}).type||''))}));});
