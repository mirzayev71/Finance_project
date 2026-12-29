// Finance.yeta.uz Service Worker v2
// Fixes Chrome ERR_FAILED on 302 navigation redirects (e.g. / -> /login) and offline fallback.
const CACHE_NAME = 'finance-yeta-v3';
const STATIC_ASSETS = [
  '/manifest.json',
  '/icons/icon.svg'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(STATIC_ASSETS).catch(() => {}))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(
        keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))
      ))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;

  // CRITICAL: Never intercept document navigations (mode === 'navigate') or API calls.
  // Spring Security uses 302 redirects (/ -> /login, /login -> /); letting the browser
  // handle navigations natively prevents Chrome ERR_FAILED on redirected responses.
  if (req.mode === 'navigate') return;

  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  // Cache only static assets (CSS, JS, images, icons, manifest) with Stale-While-Revalidate
  const isStatic =
    url.pathname.startsWith('/css/') ||
    url.pathname.startsWith('/js/') ||
    url.pathname.startsWith('/images/') ||
    url.pathname.startsWith('/icons/') ||
    url.pathname === '/manifest.json';

  if (!isStatic) return;

  event.respondWith(
    caches.open(CACHE_NAME).then(async (cache) => {
      const cached = await cache.match(req);
      const networkPromise = fetch(req)
        .then((res) => {
          if (res && res.ok && !res.redirected && res.type === 'basic') {
            cache.put(req, res.clone()).catch(() => {});
          }
          return res;
        })
        .catch(() => null);

      if (cached) {
        event.waitUntil(networkPromise);
        return cached;
      }
      const net = await networkPromise;
      return net || new Response('', { status: 503, statusText: 'Offline' });
    })
  );
});
