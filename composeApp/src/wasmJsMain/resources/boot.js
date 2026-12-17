// Runs before portal.js (kept out of index.html so the site can forbid inline scripts)
// Compose for Web needs WebAssembly GC (Chrome/Edge 119+, Firefox 120+, Safari 18.2+).
// Older phones are sent to the basic HTML form, which works everywhere.
(function () {
    var gc = false;
    try {
        gc = WebAssembly.validate(new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 95, 1, 120, 0]));
    } catch (e) { gc = false; }
    if (!gc) {
        var m = /#\/apply\/(s[1-6])/.exec(location.hash);
        location.replace(m ? '/basic/apply/' + m[1] : (location.hash.indexOf('#/track') === 0 ? '/basic/apply' : '/basic/apply'));
    }
})();
// Remove the splash once Compose has drawn its canvas
new MutationObserver(function (_, obs) {
    if (document.querySelector('canvas')) { var l = document.getElementById('loading'); if (l) l.remove(); obs.disconnect(); }
}).observe(document.documentElement, { childList: true, subtree: true });
