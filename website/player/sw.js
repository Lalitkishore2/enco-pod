// Cache only the public player shell. No media, APKs, EQ links or device readings.
const prefix = 'encopod:' + self.registration.scope;
const cacheName = prefix + '__PLAYER_VERSION__';
const assets = ['index.html','app.webmanifest','icon-180.png','icon-192.png','icon-512.png'];
self.addEventListener('install', event => {
  event.waitUntil(caches.open(cacheName).then(cache => cache.addAll(assets)));
});
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(names => Promise.all(names
    .filter(name => name.startsWith(prefix) && name !== cacheName)
    .map(name => caches.delete(name)))));
});
self.addEventListener('fetch', event => {
  const request = event.request;
  if (request.method !== 'GET' || !request.url.startsWith(self.registration.scope)) return;
  const path = request.url.slice(self.registration.scope.length).split(/[?#]/)[0] || 'index.html';
  if (!assets.includes(path)) return;
  event.respondWith(fetch(request).catch(async () => {
    const cache = await caches.open(cacheName);
    return cache.match(path);
  }));
});
