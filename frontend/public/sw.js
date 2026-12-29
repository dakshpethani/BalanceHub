/* global Request, URL, fetch, Response */
// Keep this list public and closed. Never cache a response from a visited URL.
// Bump the shell version when any offline asset changes.
const prefix = "balancehub-shell-";
const version = prefix + "v4";
const assets = [
  "/offline.html",
  "/offline.js",
  "/offline.css",
  "/manifest.webmanifest",
  "/icon-192.png",
  "/icon-512.png",
  "/maskable-512.png",
  "/apple-touch-icon.png",
];

globalThis.addEventListener("install", (event) => {
  event.waitUntil(
    (async () => {
      const cache = await globalThis.caches.open(version);
      await cache.addAll(
        assets.map(
          (path) =>
            new Request(path, {
              credentials: "omit",
              cache: "no-store",
              redirect: "error",
            }),
        ),
      );
    })(),
  );
});

// Let existing tabs finish their work before replacing a worker.
globalThis.addEventListener("activate", (event) => {
  event.waitUntil(
    (async () => {
      const keys = await globalThis.caches.keys();
      await Promise.all(
        keys
          .filter((k) => k.startsWith(prefix) && k !== version)
          .map((k) => globalThis.caches.delete(k)),
      );
      await globalThis.clients.claim();
    })(),
  );
});

globalThis.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET" || request.headers.has("Authorization")) return;
  const url = new URL(request.url);
  if (url.origin !== globalThis.location.origin) return;
  const path = url.pathname;
  if (!url.search && assets.includes(path)) {
    event.respondWith(
      globalThis.caches
        .match(path, { cacheName: version })
        .then((hit) => hit || fetch(request)),
    );
    return;
  }
  if (
    request.mode !== "navigate" ||
    !/^\/(?:$|(?:connections|activity|notifications|profile|expenses|wallet|budget|settlements|guide|register|login|privacy|terms)(?:\/|$))/.test(
      path,
    )
  )
    return;
  event.respondWith(
    fetch(request).catch(
      async () =>
        (await globalThis.caches.match("/offline.html", {
          cacheName: version,
        })) || Response.error(),
    ),
  );
});
