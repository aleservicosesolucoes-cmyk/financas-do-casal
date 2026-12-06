const CACHE='minhas-financas-shell-v20261206-14';
const ROOT=new URL('./',self.registration.scope);
const ASSETS=['icone-normal-v12-192.png','icone-normal-v12-512.png','icone-maskable-v12-512.png','manifest.webmanifest','icone-original-v10.png','icone-adaptavel-v9.svg','icone-preenchido-v9.svg','Minhas%20Finan%C3%A7as%20em%20Equil%C3%ADbrio.png','file_0000000052d8820ebb609888d7c577f2.png'].map(p=>new URL(p,ROOT).href);
const SHELL=ROOT.href;
self.addEventListener('install',e=>e.waitUntil((async()=>{
 const c=await caches.open(CACHE);
 await Promise.all([SHELL,...ASSETS].map(async url=>{try{const r=await fetch(url,{cache:'reload'});if(r.ok)await c.put(url,r)}catch{}}));
 await self.skipWaiting();
})()));
self.addEventListener('activate',e=>e.waitUntil((async()=>{
 for(const k of await caches.keys())if(k.startsWith('minhas-financas-shell-')&&k!==CACHE)await caches.delete(k);
 await self.clients.claim();
})()));
self.addEventListener('fetch',e=>{
 const r=e.request,u=new URL(r.url);
 if(r.method!=='GET'||u.origin!==ROOT.origin||!u.pathname.startsWith(ROOT.pathname))return;
 if(r.mode==='navigate'){
  e.respondWith((async()=>{const c=await caches.open(CACHE);try{const res=await fetch(r,{cache:'no-store'});if(res.ok&&res.headers.get('content-type')?.includes('text/html'))await c.put(SHELL,res.clone());return res}catch{return await c.match(SHELL)||new Response('Sem conexão. Reconecte para acessar Minhas Finanças.',{status:503})}})());
  return;
 }
 u.search='';u.hash='';
 if(ASSETS.includes(u.href)){
  e.respondWith((async()=>{const c=await caches.open(CACHE);try{const res=await fetch(r,{cache:'no-cache'});if(res.ok){await c.put(u.href,res.clone());return res}return await c.match(u.href)||res}catch{return await c.match(u.href)||Response.error()}})());
 }
});
