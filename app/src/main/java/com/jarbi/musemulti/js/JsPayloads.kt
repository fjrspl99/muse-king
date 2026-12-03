package com.jarbi.musemulti.js

/**
 * JavaScript injected into muse.ai pages ONLY (the session activity
 * checks the host before evaluating anything here).
 *
 * Security rules for everything in this file:
 * - Never read `document.cookie`, `localStorage` or `sessionStorage`.
 * - Bridges only RECEIVE what the page chooses to send (a reply snippet,
 *   a usage percentage, a file's base64 bytes). Nothing is exfiltrated
 *   silently: the reply watcher only fires when Muse visibly finishes
 *   a reply in the chat the user is looking at.
 *
 * All three payloads are best-effort heuristics over the live DOM — the
 * app never depends on them for correctness.
 */
object JsPayloads {

    /**
     * Watches for Muse finishing a reply. Strategy: a MutationObserver on
     * the whole document looks for a "generating" indicator going away
     * (buttons / spinners whose labels say the model is still working).
     * When the page has been quiet for 3 seconds after activity, the
     * newest assistant message text is sent once to MuseReplyBridge.
     * Deduplicated by a hash of the message text so the same reply is
     * never reported twice.
     */
    const val REPLY_WATCHER = """
(function () {
  if (window.__museReplyWatcherInstalled) return;
  window.__museReplyWatcherInstalled = true;
  var seen = {};
  var quietTimer = null;

  function hash(s) {
    var h = 0;
    for (var i = 0; i < s.length; i++) {
      h = ((h << 5) - h + s.charCodeAt(i)) | 0;
    }
    return 'h' + h;
  }

  function isGenerating() {
    // Common "still working" markers. Any match = still generating.
    var btns = document.querySelectorAll('button');
    for (var i = 0; i < btns.length; i++) {
      var t = (btns[i].getAttribute('aria-label') || btns[i].textContent || '').toLowerCase();
      if (t.indexOf('stop') !== -1 || t.indexOf('berhenti') !== -1 ||
          t.indexOf('generating') !== -1 || t.indexOf('membuat') !== -1) {
        return true;
      }
    }
    return !!document.querySelector('[data-state="generating"], .animate-pulse, [aria-busy="true"]');
  }

  function latestAssistantText() {
    // Last sizeable text block in the chat. We do not assume a fixed
    // DOM structure: take the longest recent text node cluster.
    var candidates = document.querySelectorAll('main [class*="message"], main article, main [data-message-author-role="assistant"]');
    var best = '';
    for (var i = 0; i < candidates.length; i++) {
      var txt = (candidates[i].innerText || '').trim();
      if (txt.length > best.length) best = txt;
    }
    if (!best) {
      var all = document.body ? document.body.innerText || '' : '';
      var lines = all.split('\n').map(function (l) { return l.trim(); }).filter(Boolean);
      best = lines.slice(-3).join(' ');
    }
    return best;
  }

  function maybeDone() {
    if (isGenerating()) return;
    var text = latestAssistantText();
    if (!text || text.length < 4) return;
    var key = hash(text);
    if (seen[key]) return;
    seen[key] = true;
    try {
      window.MuseReplyBridge.postMessage(text.slice(0, 200));
    } catch (e) { /* bridge unavailable — ignore */ }
  }

  function schedule() {
    if (quietTimer) clearTimeout(quietTimer);
    quietTimer = setTimeout(maybeDone, 3000);
  }

  var obs = new MutationObserver(schedule);
  obs.observe(document.documentElement, { childList: true, subtree: true, characterData: true });
})();
"""

    /**
     * Reads the usage percentage from the in-app Settings → General usage
     * panel. It scans visible text for a "<number>% … used/usage" pattern
     * and reports the first plausible match (0–100). When nothing matches
     * it reports nothing — the dashboard then shows "—".
     */
    const val TOKEN_METER = """
(function () {
  try {
    var text = document.body ? document.body.innerText || '' : '';
    var m = text.match(/(\\d{1,3})\\s*%\\s*(?:used|usage|terpakai|digunakan)/i)
         || text.match(/(?:used|usage|terpakai|digunakan)[^\\d]{0,20}(\\d{1,3})\\s*%/i);
    if (m) {
      var pct = parseInt(m[1], 10);
      if (pct >= 0 && pct <= 100) {
        window.MuseTokenBridge.postMessage(String(pct));
      }
    }
  } catch (e) { /* best-effort only */ }
})();
"""

    /**
     * Downloads a blob:/data: URL the WebView itself cannot hand to the
     * DownloadManager. Called from the app (Kotlin) with the URL; the page
     * fetches it, base64-encodes it and hands the bytes to
     * MuseDownloadBridge, which writes the file to Downloads.
     * Only ever runs on muse.ai pages.
     */
    fun blobDownload(url: String, fileName: String): String {
        val safeUrl = url.replace("\\", "\\\\").replace("'", "\\'")
        val safeName = fileName.replace("\\", "\\\\").replace("'", "\\'")
        return """
(function () {
  fetch('$safeUrl')
    .then(function (r) { return r.blob(); })
    .then(function (blob) {
      var reader = new FileReader();
      reader.onloadend = function () {
        var base64 = (reader.result || '').split(',')[1] || '';
        try {
          window.MuseDownloadBridge.postMessage(JSON.stringify({ b: base64, n: '$safeName', m: blob.type || 'application/octet-stream' }));
        } catch (e) { /* bridge unavailable */ }
      };
      reader.readAsDataURL(blob);
    })
    .catch(function () { /* cannot fetch — leave it to the user */ });
})();
"""
    }
}
