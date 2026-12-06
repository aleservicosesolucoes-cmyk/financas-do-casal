const CACHE = 'minhas-financas-shell-v20261206-5';
const ROOT = new URL('./', self.location.href).href;
const paths = ['./','./index.html','./manifest.webmanifest','./Minhas%20Finan%C3%A7as%20em%20Equil%C3%ADbrio.png','./file_0000000052d8820ebb609888d7c577f2.png'];
const shell = new Set(paths.map(p => new URL(p, ROOT).href));
self.addEventListener('install', event => event.waitUntil((async () => {
  const cache = await caches.open(CACHE);
  for (const url of shell) {
    try {
      const response = await fetch(url, {cache:'reload'});
      if (response.ok) await cache.put(url, response);
    } catch {}
  }
  await self.skipWaiting();
})()));
self.addEventListener('activate', event => event.waitUntil((async () => {
  for (const name of await caches.keys()) {
    if (name.startsWith('minhas-financas-shell-') && name !== CACHE) await caches.delete(name);
  }
  await self.clients.claim();
})()));
self.addEventListener('fetch', event => {
  const request = event.request;
  const url = new URL(request.url);
  if (request.method !== 'GET' || url.origin !== self.location.origin || !url.href.startsWith(ROOT)) return;
  const clean = new URL(url.href);
  clean.search = '';
  clean.hash = '';
  const isNavigation = request.mode === 'navigate';
  if (!isNavigation && !shell.has(clean.href)) return;
  event.respondWith((async () => {
    const cache = await caches.open(CACHE);
    const key = isNavigation ? ROOT : clean.href;
    try {
      const response = await fetch(request, {cache:'no-store'});
      if (response.ok) {
        try { await cache.put(key, response.clone()); } catch {}
        return response;
      }
      return (await cache.match(key)) || response;
    } catch {
      return (await cache.match(key)) || new Response(isNavigation ? 'Sem conexão. Reconecte para acessar Minhas Finanças.' : 'Recurso indisponível sem conexão.', {status:503, headers:{'Content-Type':'text/plain; charset=utf-8'}});
    }
  })());
});
