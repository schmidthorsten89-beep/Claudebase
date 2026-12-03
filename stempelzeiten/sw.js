// Service Worker für die Stempelzeiten-App: macht sie installierbar und offline nutzbar.
// Bei Änderungen an den Dateien die Versionsnummer erhöhen, damit alte Caches entfernt werden.
const CACHE = 'stempelzeiten-v10';
const NETZ_TIMEOUT = 3000;   // ms bis zum Rückgriff auf den Cache
const ASSETS = [
  './',
  './index.html',
  './manifest.webmanifest',
  './icon.svg',
  './icon-192.png',
  './icon-512.png',
  './icon-maskable-512.png',
  './apple-touch-icon.png',
];

self.addEventListener('install', event => {
  event.waitUntil(
    caches.open(CACHE)
      .then(cache => cache.addAll(ASSETS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', event => {
  event.waitUntil(
    caches.keys()
      .then(keys => Promise.all(keys.filter(k => k.startsWith('stempelzeiten-') && k !== CACHE).map(k => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', event => {
  const req = event.request;
  if (req.method !== 'GET' || new URL(req.url).origin !== self.location.origin) return;

  if (req.mode === 'navigate') {
    // Seite: Netz zuerst (immer aktuell). Antwortet das Netz nicht innerhalb von
    // NETZ_TIMEOUT ms (schlechtes oder kein Netz), kommt die Seite aus dem Cache.
    // Eine spätere Netzantwort aktualisiert den Cache trotzdem für den nächsten Start.
    const netz = fetch(req).then(res => {
      if (res.ok) {
        const copy = res.clone();
        caches.open(CACHE).then(cache => cache.put('./index.html', copy));
      }
      return res;
    });
    event.waitUntil(netz.catch(() => {}));
    event.respondWith(new Promise(resolve => {
      let fertig = false;
      const ausCache = () => caches.match('./index.html').then(hit => {
        if (fertig) return;
        if (hit) { fertig = true; resolve(hit); }
      });
      const timer = setTimeout(ausCache, NETZ_TIMEOUT);
      netz.then(res => { clearTimeout(timer); if (!fertig) { fertig = true; resolve(res); } })
        .catch(() => { clearTimeout(timer); caches.match('./index.html').then(hit => {
          if (!fertig) { fertig = true; resolve(hit || Response.error()); }
        }); });
    }));
    return;
  }

  // Übrige Dateien (Icons, Manifest): Cache zuerst, sonst Netz.
  event.respondWith(
    caches.match(req).then(hit => hit || fetch(req).then(res => {
      if (res.ok) {
        const copy = res.clone();
        caches.open(CACHE).then(cache => cache.put(req, copy));
      }
      return res;
    }))
  );
});
