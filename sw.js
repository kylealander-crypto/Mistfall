// MISTFALL offline support. The game is a small page and two files of code (sim.HASH.js, ui.HASH.js) and the pictures of the ages (art/), kept in a cache so it
// opens with no connection. It stays on the version it has until the player taps "Update now" in the game, which asks this
// worker to fetch the new version. Saves live in the browser's own storage and are never touched here.
// OPT2 (Dec 30): a version is put in the cache whole: first its code files, the page last, so the page in the cache always has its code.
var CACHE = 'mistfall-app';
var FILES = ['./manifest.webmanifest', './icon-192.png', './icon-512.png', './icon-maskable-512.png', './apple-touch-icon.png'];
var PAGE = './index.html';
function codeOf(html) { var o = [], m, r = /<script[^>]* src="((?:sim|ui)\.[0-9a-f]{12}\.js)"/g; while ((m = r.exec(html))) o.push('./' + m[1]); return o; }
function artOf(html) { return (html.match(/art\/[0-9a-f]{12}\.webp/g) || []).filter(function (f, i, a) { return a.indexOf(f) === i; }).map(function (f) { return './' + f; }); }
function haveArt(c, list) { // TOTAL WAR part 1: the pictures, six at a time, after the game itself; one that fails is fetched when a page shows it
  var i = 0, go = function () { if (i >= list.length) return null; var f = list[i++]; return c.match(f).then(function (h) { return h ? null : get(f).then(function (r) { return c.put(f, r); }); }).catch(function () { }).then(go); };
  return Promise.all([go(), go(), go(), go(), go(), go()]);
}
function get(f, fresh) { return fetch(f, fresh ? { cache: 'no-store' } : {}).then(function (r) { if (!r || !r.ok) throw new Error(f + ' ' + (r && r.status)); return r; }); }
function haveAll(c, list) { return Promise.all(list.map(function (f) { return c.match(f).then(function (h) { return h ? null : get(f).then(function (r) { return c.put(f, r); }); }); })); }
function takeNew(c) { // the newest version, whole or not at all
  return get(PAGE, true).then(function (r) {
    return r.clone().text().then(function (html) {
      var code = codeOf(html), art = artOf(html);
      return haveAll(c, code).then(function () {
        return Promise.all(FILES.map(function (f) { return get(f, true).then(function (x) { return c.put(f, x); }).catch(function () { }); }));
      }).then(function () { return c.put(PAGE, r); }).then(function () { return c.keys(); }).then(function (ks) {
        return Promise.all(ks.map(function (k) { var m = /\/((?:sim|ui)\.[0-9a-f]{12}\.js)$/.exec(new URL(k.url).pathname); var a = /\/(art\/[0-9a-f]{12}\.webp)$/.exec(new URL(k.url).pathname); return m && code.indexOf('./' + m[1]) < 0 || a && art.indexOf('./' + a[1]) < 0 ? c.delete(k) : null; }));
      });
    });
  });
}
self.addEventListener('install', function (e) {
  e.waitUntil(caches.open(CACHE).then(function (c) {
    return c.match(PAGE).then(function (have) {
      if (!have) return takeNew(c);
      return have.text().then(function (html) { return haveAll(c, codeOf(html)); }); // the page it has: its code beside it
    });
  }).then(function () { return self.skipWaiting(); }));
});
self.addEventListener('activate', function (e) {
  e.waitUntil(caches.keys().then(function (ks) { return Promise.all(ks.filter(function (k) { return k !== CACHE; }).map(function (k) { return caches.delete(k); })); }).then(function () { return caches.open(CACHE); }).then(function (c) { return c.delete('./'); }).then(function () { return self.clients.claim(); }));
});
function allArt() { return caches.open(CACHE).then(function (c) { return c.match(PAGE).then(function (h) { return h ? h.text() : ''; }).then(function (html) { return haveArt(c, artOf(html)); }); }).catch(function () { }); }
self.addEventListener('message', function (e) {
  if (e.data === 'mf-art') { e.waitUntil(allArt()); return; }
  if (e.data !== 'mf-update') return;
  var src = e.source, done = function () { if (src) src.postMessage('mf-updated'); };
  e.waitUntil(caches.open(CACHE).then(takeNew).then(done, done));
});
self.addEventListener('fetch', function (e) {
  var req = e.request, u = new URL(req.url);
  if (req.method !== 'GET' || u.origin !== self.location.origin) return;
  if (/(version\.json|privacy\.html)$/.test(u.pathname)) return;
  var page = req.mode === 'navigate' || /\/(index\.html)?$/.test(u.pathname);
  var key = page ? PAGE : req;
  e.respondWith(caches.match(key).then(function (hit) {
    return hit || fetch(req).then(function (r) {
      if (r && r.ok) { var copy = r.clone(); caches.open(CACHE).then(function (c) { c.put(key, copy); }); }
      return r;
    });
  }));
});
