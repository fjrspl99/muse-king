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
     * Built-in server-action id for the token stats (0.1.9, from the
     * multi-agent-account-manager repo). Same literal as
     * DEFAULT_ACTION_ID inside TOKEN_STATS below. It goes stale
     * whenever Muse redeploys (HTTP 409) — SessionActivity captures
     * the fresh id from the app's own traffic and injects it instead.
     */
    const val DEFAULT_TOKEN_ACTION_ID = "40e0249eeae158685b6a8d0c3b203f53dd4f2c7d63"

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
     * Reads ABSOLUTE token counts (0.1.9: the user wants real amounts
     * like "1B/10B" or "200M", never a percent). Reports one JSON
     * message {"remaining":1000000000,"total":10000000000,"free":1250};
     * a value that is not found is null. When nothing matches it
     * reports a diagnostic instead: {"debug":"L1:404 L2:noid L3:- L4:-"}
     * (0.1.10) so the dashboard can show which layer failed.
     *
     * Why the 0.1.8 DOM scraping never worked: Muse's usage numbers
     * are NOT in visible page text. They live in a `subscription`
     * JSON object ({usage: {percentUsed, quotaStatus, ...},
     * usageRowValueLabel, topupBalance, topupTotal}) delivered as a
     * Next.js RSC payload. This was learned from the
     * multi-agent-account-manager repo (user 9 Des 18:21 WIB):
     * src-tauri/src/protocol_muse.rs — map_muse_subscription_value,
     * parse_muse_subscription_response, post_muse_sub_action
     * (fetchSubscriptionAction server action). The stats tries, in
     * order (0.1.12: snapshot, not live — user 9 Des 18:57 WIB,
     * "token left gak harus live calculating ... biar gak error"):
     * one POST per run, on open / refresh / every 10 min while the
     * session is in use. No bundle-download discovery at all (it
     * errored on slow connections — 0.1.10/0.1.11 showed
     * L1:http409 + L2:noid even with 12 bundles):
     *   1. scan the loaded page's HTML for the embedded RSC
     *      subscription JSON (instant, no network);
     *   2. the same server action (POST / with Next-Action header,
     *      body [{"includeAgreement":true}]), RSC parsed line by
     *      line, plus a brace-match fallback for multi-line JSON;
     *   3. the 0.1.8 visible-text scraping (pair / remaining keyword
     *      / used-of-total, free tokens near free/gratis/referral).
     * The action id comes from the app itself: SessionActivity
     * captures it from the app's own fetchSubscriptionAction call
     * (shouldInterceptRequest) and injects it as
     * window.__museActionId (source in window.__museActionSrc:
     * 'app' = captured live, 'saved' = persisted earlier,
     * 'def' = built-in default). The diagnostic's L2 now reports
     * that source instead of discovery.
     * Every fetch has a 15 s timeout. The usage label ("1B / 10B")
     * is parsed with the same toCount logic; topupBalance is the
     * free (referral) token balance. The parser was unit-tested in
     * Node against the repo's test RSC string, multi-line RSC,
     * escaped page HTML and __NEXT_DATA__ JSON (all pass).
     *
     * NOTE: this is a Kotlin raw string, so a single backslash here
     * is a single backslash in the injected JS. (The 0.1.6 version had
     * double backslashes, which made the regex look for a literal
     * backslash and never match.)
     */
    const val TOKEN_STATS = """
(function () {
  // "1.5B" -> 1500000000, "200M" -> 200000000,
  // "1,250,000" / "1.250.000" -> 1250000, "2 juta" -> 2000000.
  function toCount(s) {
    if (!s) return null;
    var t = String(s).replace(/\s+/g, '').toLowerCase();
    var mult = 1;
    var suf = t.match(/(triliun|miliar|milyar|juta|ribu|t|b|m|k)$/);
    if (suf) {
      var w = suf[1];
      if (w === 't' || w === 'triliun') mult = 1e12;
      else if (w === 'b' || w === 'miliar' || w === 'milyar') mult = 1e9;
      else if (w === 'm' || w === 'juta') mult = 1e6;
      else if (w === 'k' || w === 'ribu') mult = 1e3;
      t = t.slice(0, t.length - w.length);
    }
    if (!/^[0-9][0-9.,]*$/.test(t)) return null;
    var num;
    var hasDot = t.indexOf('.') !== -1;
    var hasComma = t.indexOf(',') !== -1;
    if (hasDot && hasComma) {
      num = parseInt(t.replace(/[.,]/g, ''), 10);
    } else if (hasComma) {
      var cp = t.split(',');
      if (cp.length === 2 && cp[1].length <= 2) num = parseFloat(t.replace(',', '.'));
      else num = parseInt(t.replace(/,/g, ''), 10);
    } else if (hasDot) {
      var dp = t.split('.');
      if (dp.length === 2 && dp[1].length <= 2) num = parseFloat(t);
      else num = parseInt(t.replace(/\./g, ''), 10);
    } else {
      num = parseInt(t, 10);
    }
    if (isNaN(num)) return null;
    return Math.round(num * mult);
  }
  function numPat() {
    return '([0-9][0-9.,]*)\\s*(T|B|M|K|juta|miliar|milyar|ribu)?';
  }
  // 0.1.16: the id that produced the reported subscription, so
  // the app can save it for the next run. Set ONLY on a POST that
  // actually returned a subscription — a failed id must never
  // overwrite the good saved one.
  var currentId = null, currentSrc = null;
  function report(remaining, total, free, freeTotal, freeLabel, freeUsedPct, raw) {
    if (remaining === null && total === null && free === null && freeLabel === null && freeUsedPct === null) return false;
    try {
      window.MuseTokenBridge.postMessage(JSON.stringify({ remaining: remaining, total: total, free: free, freeTotal: freeTotal, freeLabel: freeLabel || null, freeUsedPct: freeUsedPct, actionId: currentId, actionSrc: currentSrc, raw: raw || null }));
      return true;
    } catch (e) { return false; }
  }
  // 0.1.10 diagnostics: short codes per layer, shown on the card
  // while the counts are unknown (L1 server action, L2 id source,
  // L3 page-HTML scan, L4 visible text).
  var dbg = { l1: '-', l2: '-', l3: '-', l4: '-' };
  function finishDebug() {
    try {
      window.MuseTokenBridge.postMessage(JSON.stringify({ debug: 'L1:' + dbg.l1 + ' L2:' + dbg.l2 + ' L3:' + dbg.l3 + ' L4:' + dbg.l4 }));
    } catch (e) { /* bridge unavailable */ }
  }

  // ---- subscription JSON (RSC payload) ----
  function mapSub(node) {
    if (!node || typeof node !== 'object') return null;
    var s = (node.subscription && node.subscription.usage) ? node.subscription : node;
    var u = s.usage;
    if (!u || typeof u !== 'object') return null;
    if (!('state' in u || 'percentUsed' in u || 'percent_used' in u || 'quotaStatus' in u || 'quota_status' in u)) return null;
    return s;
  }
  function findSub(val, depth) {
    if (depth > 4 || val === null || typeof val !== 'object') return null;
    var m = mapSub(val);
    if (m) return m;
    var k, f, i;
    if (val instanceof Array) {
      for (i = 0; i < val.length; i++) { f = findSub(val[i], depth + 1); if (f) return f; }
    } else {
      for (k in val) { f = findSub(val[k], depth + 1); if (f) return f; }
    }
    return null;
  }
  function extractJsonObject(text, braceIdx) {
    var depth = 0, inStr = false, esc = false;
    for (var i = braceIdx; i < text.length; i++) {
      var ch = text[i];
      if (esc) { esc = false; continue; }
      if (ch === '\\' && inStr) { esc = true; continue; }
      if (ch === '"') { inStr = !inStr; continue; }
      if (inStr) continue;
      if (ch === '{') depth++;
      else if (ch === '}') { depth--; if (depth === 0) return text.slice(braceIdx, i + 1); }
    }
    return null;
  }
  function tryParseSubJson(raw) {
    try { return JSON.parse(raw); } catch (e) {}
    try { return JSON.parse(raw.replace(/\\"/g, '"').replace(/\\\\/g, '\\')); } catch (e2) {}
    return null;
  }
  function subFromRsc(body) {
    var lines = body.split('\n');
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i].replace(/^\s+/, '');
      var start = line.search(/[\{\[]/);
      if (start < 0) continue;
      try {
        var val = JSON.parse(line.slice(start));
        var found = findSub(val, 0);
        if (found) return found;
      } catch (e) { /* not JSON — next line */ }
    }
    // The subscription JSON may span lines: brace-match it out of
    // the whole body instead.
    var pos = 0;
    while (true) {
      var idx = body.indexOf('subscription', pos);
      if (idx < 0) return null;
      pos = idx + 12;
      var colon = body.indexOf(':', idx);
      if (colon < 0 || colon - idx > 15) continue;
      var brace = body.indexOf('{', colon);
      if (brace < 0 || brace - colon > 2) continue;
      var raw = extractJsonObject(body, brace);
      if (!raw) continue;
      var parsed = tryParseSubJson(raw);
      if (!parsed) continue;
      var s = mapSub(parsed);
      if (s) return s;
      var f = findSub(parsed, 0);
      if (f) return f;
    }
  }
  // 0.1.16 (user 9 Des 20:18 WIB: "gunain cara yg digithub orang
  // china aja"): parse the subscription the way the reference app
  // does — map_muse_subscription_value in ldfx7 /
  // multi-agent-account-manager, src-tauri/src/protocol_muse.rs.
  // The plan row is a PERCENT (percentUsed -> remaining % = 100 -
  // used; DEPLETED with no percent -> 100% used; UNLIMITED -> no
  // percent at all), never an absolute count. The extra row's
  // VALUE is the label string (topupRowValueLabel — the same
  // string the Usage page shows, e.g. "26B tokens left"), NOT the
  // raw topupBalance number: that number is what showed 1.1B on
  // the card while Usage showed 26B. The used percent is
  // (topupTotal - topupBalance) / topupTotal, the way the
  // reference app shows "Extra 3% · 29B tokens left".
  function numsFromSub(s) {
    var u = s.usage || {};
    var state = (typeof u.state === 'string') ? u.state : '';
    var qStatus = u.quotaStatus || u.quota_status || '';
    var pct = (typeof u.percentUsed === 'number') ? u.percentUsed : u.percent_used;
    var remaining = null, total = null, free = null, freeTotal = null;
    var freeLabel = null, freeUsedPct = null;
    var label = s.usageRowValueLabel || s.usage_row_value_label || null;
    if (state !== 'UNLIMITED') {
      var usedPct = null;
      if (typeof pct === 'number' && isFinite(pct)) usedPct = Math.round(pct);
      else if (qStatus === 'DEPLETED') usedPct = 100;
      if (usedPct !== null) {
        usedPct = Math.max(0, Math.min(100, usedPct));
        remaining = 100 - usedPct;
        total = 100;
      }
    }
    // Fallback when there is no percent at all: the old label-pair
    // parse for absolute counts (the repo has no equivalent — this
    // only runs when percentUsed is missing entirely).
    if (remaining === null && label) {
      var pair = String(label).match(new RegExp(numPat() + '\\s*/\\s*' + numPat(), 'i'));
      if (pair) {
        var r = toCount(pair[1] + (pair[2] || ''));
        var tt = toCount(pair[3] + (pair[4] || ''));
        if (r !== null && tt !== null && r >= 1000 && tt >= r) { remaining = r; total = tt; }
      }
      if (remaining === null) {
        var rem = String(label).match(new RegExp('(?:remaining|sisa|tersisa|left)[^0-9]{0,40}' + numPat(), 'i'));
        if (rem) { var rv = toCount(rem[1] + (rem[2] || '')); if (rv !== null && rv >= 100) remaining = rv; }
      }
      if (remaining === null) {
        var rem2 = String(label).match(new RegExp(numPat() + '[^0-9]{0,40}(?:remaining|sisa|tersisa|left)', 'i'));
        if (rem2) { var rv2 = toCount(rem2[1] + (rem2[2] || '')); if (rv2 !== null && rv2 >= 100) remaining = rv2; }
      }
    }
    var topLabel = s.topupRowValueLabel || s.topup_row_value_label || null;
    if (topLabel && String(topLabel).trim()) freeLabel = String(topLabel).trim();
    var bal = (typeof s.topupBalance === 'number') ? s.topupBalance : s.topup_balance;
    if (typeof bal === 'number' && isFinite(bal) && bal > 0) free = Math.round(bal);
    var tot = (typeof s.topupTotal === 'number') ? s.topupTotal : s.topup_total;
    if (typeof tot === 'number' && isFinite(tot) && tot > 0) freeTotal = Math.round(tot);
    if (free !== null && freeTotal !== null && freeTotal > 0) {
      freeUsedPct = Math.round((freeTotal - free) / freeTotal * 100);
      freeUsedPct = Math.max(0, Math.min(100, freeUsedPct));
    }
    // 0.1.16 TEMPORARY raw values (user 9 Des 20:00 WIB: bonus
    // 1.1B on the card vs 26B on the Usage page): the exact API
    // numbers + the topup label, so the mismatch can be read off
    // a screenshot. REMOVE once the numbers match the Usage page.
    var raw = 'bal=' + ((typeof bal === 'number') ? bal : '-') +
      ' tot=' + ((typeof tot === 'number') ? tot : '-') +
      ' pct=' + ((typeof pct === 'number') ? pct : '-') +
      ' st=' + (state || '-') +
      ' toplbl=' + (freeLabel ? freeLabel.slice(0, 30) : '-') +
      ' lbl=' + (label ? String(label).slice(0, 30) : '-');
    return { remaining: remaining, total: total, free: free, freeTotal: freeTotal, freeLabel: freeLabel, freeUsedPct: freeUsedPct, raw: raw };
  }
  function tryNums(sub) {
    if (!sub) return false;
    var n = numsFromSub(sub);
    return report(n.remaining, n.total, n.free, n.freeTotal, n.freeLabel, n.freeUsedPct, n.raw);
  }

  // ---- fetch with a timeout (slow connections must not hang the
  // stats forever — 0.1.9's sequential bundle discovery could take
  // minutes on a slow line and blocked the fast local layers) ----
  function fetchTimeout(url, options, ms) {
    options = options || {};
    if (typeof AbortController === 'undefined') return fetch(url, options);
    var controller = new AbortController();
    options.signal = controller.signal;
    var timer = setTimeout(function () { try { controller.abort(); } catch (e) {} }, ms);
    return fetch(url, options).then(function (r) { clearTimeout(timer); return r; }, function (e) { clearTimeout(timer); throw e; });
  }

  // ---- server action (same call the reference app makes) ----
  // 0.1.12 (user 9 Des 18:57 WIB, "biar gak error"): snapshot, not
  // live — one POST per run, no bundle-download discovery (it
  // errored on slow connections). The id comes from the app itself:
  // Kotlin captures it from the app's own fetchSubscriptionAction
  // call (shouldInterceptRequest) and injects it here as
  // window.__museActionId, so a Muse redeploy stops breaking the
  // POST with HTTP 409. Until then, the built-in default is used.
  var DEFAULT_ACTION_ID = '40e0249eeae158685b6a8d0c3b203f53dd4f2c7d63';
  function postSubAction(actionId) {
    return fetchTimeout('/', {
      method: 'POST',
      credentials: 'include',
      headers: {
        'Accept': 'text/x-component',
        'Content-Type': 'text/plain;charset=UTF-8',
        'Next-Action': actionId
      },
      body: '[{"includeAgreement":true}]'
    }, 15000).then(function (r) {
      if (!r.ok) return { sub: null, error: 'http' + r.status };
      return r.text().then(function (body) {
        var sub = subFromRsc(body);
        return { sub: sub, error: sub ? null : 'nosub' };
      });
    }).catch(function () { return { sub: null, error: 'err' }; });
  }
  // ---- 0.1.13: fresh action id from the loaded page ----
  // Port of extract_muse_sub_action_id_from_script in the
  // multi-agent-account-manager repo: find "fetchSubscriptionAction",
  // look at the 220 chars before it, take the last
  // "createServerReference" in that window, then scan the
  // double-quoted parts in reverse for a 32-64 hex id. Runs over
  // the document we already loaded — no bundle downloads, so a
  // slow connection can't kill it the way discovery did.
  function extractActionIdFromText(html) {
    try {
      var needle = 'fetchSubscriptionAction';
      var pos = html.indexOf(needle);
      if (pos < 0) return null;
      var start = pos > 220 ? pos - 220 : 0;
      var slice = html.substring(start, pos);
      var refIdx = slice.lastIndexOf('createServerReference');
      if (refIdx < 0) refIdx = 0;
      var parts = slice.substring(refIdx).split('"');
      for (var i = parts.length - 1; i >= 0; i--) {
        var p = parts[i];
        if (p.length >= 32 && p.length <= 64 && /^[0-9a-fA-F]+$/.test(p)) return p;
      }
      return null;
    } catch (e) { return null; }
  }
  function extractActionIdFromHtml() {
    try {
      var html = document.documentElement ? document.documentElement.innerHTML : '';
      return extractActionIdFromText(html);
    } catch (e) { return null; }
  }

  // ---- embedded RSC subscription JSON in the loaded page ----
  function scanPageHtml() {
    try {
      var html = document.documentElement ? document.documentElement.innerHTML : '';
      var pos = 0;
      while (true) {
        var idx = html.indexOf('subscription', pos);
        if (idx < 0) return null;
        pos = idx + 12;
        var colon = html.indexOf(':', idx);
        if (colon < 0 || colon - idx > 15) continue;
        var brace = html.indexOf('{', colon);
        if (brace < 0 || brace - colon > 2) continue;
        var raw = extractJsonObject(html, brace);
        if (!raw) continue;
        var parsed = tryParseSubJson(raw);
        if (!parsed) continue;
        var s = mapSub(parsed);
        if (s) return s;
        var f = findSub(parsed, 0);
        if (f) return f;
      }
    } catch (e) { return null; }
  }

  // ---- 0.1.8 visible-text fallback ----
  function runTextFallback() {
    try {
      var text = document.body ? document.body.innerText || '' : '';
      var remaining = null, total = null;
      var pair = text.match(new RegExp(numPat() + '\\s*/\\s*' + numPat(), 'i'));
      if (pair) {
        var r = toCount(pair[1] + (pair[2] || ''));
        var tt = toCount(pair[3] + (pair[4] || ''));
        if (r !== null && tt !== null && r >= 1000 && tt >= r) { remaining = r; total = tt; }
      }
      if (remaining === null) {
        var rem = text.match(new RegExp('(?:remaining|sisa|tersisa|left)[^0-9]{0,40}' + numPat(), 'i'));
        if (rem) {
          var rv = toCount(rem[1] + (rem[2] || ''));
          if (rv !== null && rv >= 100) remaining = rv;
        }
      }
      if (remaining === null) {
        var u1 = text.match(new RegExp('(?:used|terpakai|digunakan)[^0-9]{0,40}' + numPat() + '[^0-9]{0,40}(?:of|dari|/)\\s*' + numPat(), 'i'));
        if (u1) {
          var used1 = toCount(u1[1] + (u1[2] || ''));
          var tot1 = toCount(u1[3] + (u1[4] || ''));
          if (used1 !== null && tot1 !== null && tot1 > used1 && tot1 >= 1000) { remaining = tot1 - used1; total = tot1; }
        }
      }
      if (remaining === null) {
        var u2 = text.match(new RegExp(numPat() + '\\s*(?:used|terpakai|digunakan)[^0-9]{0,40}(?:of|dari|/)\\s*' + numPat(), 'i'));
        if (u2) {
          var used2 = toCount(u2[1] + (u2[2] || ''));
          var tot2 = toCount(u2[3] + (u2[4] || ''));
          if (used2 !== null && tot2 !== null && tot2 > used2 && tot2 >= 1000) { remaining = tot2 - used2; total = tot2; }
        }
      }
      var f = text.match(/(?:free|gratis|referral)[^\d\n]{0,25}tokens?[^\d\n]{0,25}([\d.,]+)/i)
          || text.match(/tokens?[^\d\n]{0,25}(?:free|gratis|referral)[^\d\n]{0,25}([\d.,]+)/i)
          || text.match(/(?:undang\s*teman|invite\s*(?:friends?|a\s*friend))[^\d\n]{0,30}([\d.,]+)/i);
      var free = null;
      if (f) {
        var n = toCount(f[1]);
        if (n !== null && n >= 0) free = n;
      }
      return report(remaining, total, free, null, null, null, null);
    } catch (e) { return false; }
  }

  // ---- 0.1.16: bundle discovery, faithful port of
  // discover_muse_sub_action_id in the reference repo ----
  // The reference repo GETs the home page, takes up to 12 unique
  // /_next/static/*.js paths, GETs each and runs the extractor.
  // 0.1.29 (user 9 Des 23:27-23:30 WIB: "balikin ke versi
  // 0.1.18 cuma detect data + notifikasinya", "detail container
  // samain kayak versi terbaru"): detection reverts to 0.1.18 —
  // fetch ALL 12 bundles IN PARALLEL, first bundle yielding an
  // id wins. (0.1.19 had reverted parallel to sequential on the
  // unproven guess that parallel splits bandwidth; the user
  // reports 0.1.18 — parallel — is the version where detection
  // worked.) The captured-id path is untouched and is tried
  // before discovery. There is still NO settings page and NO
  // subscription URL (user 22:23 WIB); the 0.1.25 /settings
  // fetch and iframe stay removed.
  function discoverActionIdFromBundles(onFound, onNone) {
    // 0.1.19: home page timeout 15 s -> 30 s (slow connection).
    fetchTimeout('/', { method: 'GET', credentials: 'include' }, 30000)
      .then(function (r) { return r.ok ? r.text() : null; })
      .then(function (html) {
        if (!html) { onNone(); return; }
        var paths = [];
        var rest = html;
        while (true) {
          var idx = rest.indexOf('/_next/static/');
          if (idx < 0) break;
          var sub = rest.substring(idx);
          var end = sub.search(/["']/);
          if (end < 0) break;
          var path = sub.substring(0, end);
          if (path.slice(-3) === '.js' && paths.indexOf(path) < 0) {
            paths.push(path);
            if (paths.length >= 12) break;
          }
          rest = sub.substring(end);
        }
        if (!paths.length) { onNone(); return; }
        // 0.1.18: PARALLEL — all bundles fire at once, first id
        // wins. The done/settled guard makes sure onFound/onNone
        // fires exactly once even though many fetches race.
        var done = false;
        var settled = 0;
        function settle() {
          settled++;
          if (settled >= paths.length && !done) { done = true; onNone(); }
        }
        for (var i = 0; i < paths.length; i++) {
          (function (p) {
            fetchTimeout(p, { method: 'GET', credentials: 'include' }, 25000)
              .then(function (r2) { return r2.ok ? r2.text() : null; })
              .then(function (js) {
                var id = js ? extractActionIdFromText(js) : null;
                if (id && !done) { done = true; onFound(id); }
                else settle();
              })
              .catch(function () { settle(); });
          })(paths[i]);
        }
      })
      .catch(function () { onNone(); });
  }

  // ---- run: snapshot, not live (user 9 Des 18:57 WIB) ----
  // One POST per run, on open / refresh / every 10 min while the
  // session is in use. The POST chain is authoritative (reference
  // repo) — the page scan is only a fallback now (0.1.17): on
  // 0.1.16 the scan ran first and picked a subscription object
  // with percentUsed=0 off the loaded page, so Free showed 100%
  // while Usage showed 100% used. The scan only runs when every
  // POST fails.
  // 1b. (0.1.13) Fresh id from the loaded page's flight data if
  // it's there — it names fetchSubscriptionAction itself, so it
  // wins over the injected id (traffic capture can catch ANY
  // server action's id).
  var pageId = extractActionIdFromHtml();
  var injectedId = (typeof window !== 'undefined' && window.__museActionId) ? window.__museActionId : null;
  var injectedSrc = (typeof window !== 'undefined' && window.__museActionSrc) ? window.__museActionSrc : 'def';
  // 2. Server action, with a fall-through chain (0.1.16): a stale
  // id that returns no subscription no longer ends the run — the
  // stats moves on to the next source. Order: page id, captured /
  // saved id, bundle discovery (reference repo, 0.1.19 form;
  // 0.1.26 doc-paths + force-cache REVERTED in 0.1.27), built-in
  // default, then the visible-text fallback.
  function tryPost(id, src, onFail) {
    dbg.l2 = src;
    postSubAction(id).then(function (res) {
      if (res.sub) {
        currentId = id; currentSrc = src;
        dbg.l1 = 'ok';
        if (tryNums(res.sub)) return;
      } else {
        dbg.l1 = res.error || 'err';
      }
      onFail();
    }).catch(function () { onFail(); });
  }
  function attemptDefault() {
    tryPost(DEFAULT_ACTION_ID, 'def', function () {
      // 2b. Page-HTML scan (fallback only, 0.1.17 — see above).
      var scanned = scanPageHtml();
      if (scanned) {
        dbg.l3 = 'found';
        if (tryNums(scanned)) return;
      }
      // 3. Visible-text fallback (fast, local).
      if (runTextFallback()) { dbg.l4 = 'match'; return; }
      finishDebug();
    });
  }
  function attemptBundles() {
    dbg.l2 = 'bundle';
    discoverActionIdFromBundles(
      function (id) { tryPost(id, 'bundle', attemptDefault); },
      attemptDefault
    );
  }
  function attemptInjected() {
    if (injectedId) tryPost(injectedId, injectedSrc, attemptBundles);
    else attemptBundles();
  }
  if (pageId) tryPost(pageId, 'page', attemptInjected);
  else attemptInjected();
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
