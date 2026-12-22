(async function () {
  "use strict";
  var port;
  try { port = browser.runtime.connectNative("aurora"); } catch (e) { return; }
  if (!port) return;
  var adsOn = true;
  var siteOn = true;
  var hiddenAds = [];

  function respond(id, value) {
    try { port.postMessage({ id: id, result: JSON.stringify(value) }); } catch (e) {}
  }
  function absUrl(u) {
    if (!u) return null;
    try { return new URL(u, location.href).href; } catch (e) { return null; }
  }
  function fmtDur(sec) {
    try {
      sec = Math.round(sec);
      var h = Math.floor(sec / 3600), m = Math.floor((sec % 3600) / 60), s = sec % 60;
      var out = h > 0 ? (h + ":" + (m < 10 ? "0" : "") + m) : ("" + m);
      return out + ":" + (s < 10 ? "0" : "") + s;
    } catch (e) { return ""; }
  }
  var MEDIA_RE = /\.(mp4|webm|m3u8|mpd|mkv|mov|m4v|avi|flv|3gp|m4a|mp3|aac|ogg|oga|opus|wav|flac|weba)(\?|#|$)/i;
  var AUDIO_RE = /\.(mp3|m4a|aac|ogg|oga|opus|wav|flac|weba)(\?|#|$)/i;

  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

  // YouTube video id from any watch / shorts / live / embed / youtu.be link.
  function ytVideoIdFromUrl(u) {
    try {
      var url = new URL(u, location.href);
      var host = (url.hostname || "").toLowerCase().replace(/^(www|m|music)\./, "");
      var path = url.pathname || "";
      var id = null;
      if (host === "youtu.be") {
        id = path.slice(1).split("/")[0];
      } else if (host === "youtube.com" || host === "youtube-nocookie.com") {
        if (path === "/watch") id = url.searchParams.get("v");
        else {
          var m = path.match(/^\/(shorts|live|embed|v)\/([^\/?#]+)/);
          if (m) id = m[2];
        }
      }
      id = (id || "").replace(/[^A-Za-z0-9_-]/g, "");
      return id.length >= 6 ? id : null;
    } catch (e) { return null; }
  }

  // Balanced {...} starting at startBrace, so a giant inline player JSON can be parsed safely.
  function balancedJson(text, startBrace) {
    var depth = 0, inStr = false, esc = false;
    for (var i = startBrace; i < text.length; i++) {
      var c = text.charAt(i);
      if (inStr) {
        if (esc) esc = false;
        else if (c === "\\") esc = true;
        else if (c === '"') inStr = false;
        continue;
      }
      if (c === '"') { inStr = true; continue; }
      if (c === "{") depth++;
      else if (c === "}") {
        depth--;
        if (depth === 0) return text.slice(startBrace, i + 1);
      }
    }
    return null;
  }

  // window.ytInitialPlayerResponse from the page's own JS world, or from an inline script tag.
  function ytPlayer() {
    try {
      var pw = window;
      try { if (window.wrappedJSObject) pw = window.wrappedJSObject; } catch (e) {}
      try {
        var direct = pw ? pw.ytInitialPlayerResponse : null;
        if (direct && direct.videoDetails) return direct;
      } catch (e) {}
    } catch (e) {}
    try {
      var scripts = document.querySelectorAll("script");
      for (var i = 0; i < scripts.length; i++) {
        var t = scripts[i].textContent || "";
        var idx = t.indexOf("ytInitialPlayerResponse");
        if (idx < 0) continue;
        var eq = t.indexOf("=", idx);
        if (eq < 0) continue;
        var b = t.indexOf("{", eq);
        if (b < 0 || b - eq > 40) continue;
        var js = balancedJson(t, b);
        if (!js) continue;
        try {
          var o = JSON.parse(js);
          if (o && o.videoDetails) return o;
        } catch (e2) {}
      }
    } catch (e) {}
    try {
      var pw2 = window;
      try { if (window.wrappedJSObject) pw2 = window.wrappedJSObject; } catch (e) {}
      var data = pw2 ? pw2.ytInitialData : null;
      if (data && data.videoDetails) return data;
    } catch (e) {}
    return null;
  }

  // Elements including everything inside open shadow roots.
  function deepAll(root, sel, out, depth) {
    if (!root || depth > 6) return out;
    try {
      var found = root.querySelectorAll(sel);
      for (var i = 0; i < found.length; i++) out.push(found[i]);
    } catch (e) {}
    try {
      var all = root.querySelectorAll("*");
      for (var j = 0; j < all.length; j++) {
        var sr = null;
        try { sr = all[j].shadowRoot; } catch (e) {}
        if (sr) deepAll(sr, sel, out, depth + 1);
      }
    } catch (e) {}
    return out;
  }

  function detect() {
    var out = [];
    var seen = {};
    function add(url, kind, title, meta) {
      if (!url) return;
      var u = ("" + url).trim();
      if (!u || u.indexOf("blob:") === 0 || u.indexOf("data:") === 0) return;
      if (u.indexOf("javascript:") === 0 || u.indexOf("about:") === 0) return;
      var a = absUrl(u);
      if (!a || a.indexOf("http") !== 0) return;
      if (seen[a]) return;
      seen[a] = 1;
      out.push({
        url: a,
        kind: kind || "video",
        title: (title || document.title || "Video").slice(0, 120),
        meta: (meta || "").slice(0, 80)
      });
    }
    // YouTube: the page URL alone is a video; take title and length from the player data when it is there
    try {
      var pageId = ytVideoIdFromUrl(location.href);
      if (pageId) {
        var player = ytPlayer();
        var vd = player && player.videoDetails ? player.videoDetails : null;
        var ytTitle = vd && vd.title ? ("" + vd.title) : ("" + (document.title || "")).replace(/\s*-\s*YouTube\s*$/i, "");
        var ytTitleClean = (ytTitle || "YouTube video").slice(0, 120);
        var lenSec = vd && vd.lengthSeconds ? parseInt(vd.lengthSeconds, 10) : 0;
        var ytMeta = lenSec > 0 ? (fmtDur(lenSec) + " \u00b7 YouTube") : "YouTube";
        add("https://www.youtube.com/watch?v=" + pageId, "video", ytTitleClean, ytMeta);
        try {
          var sd = player && player.streamingData ? player.streamingData : null;
          var fmts = [];
          if (sd) {
            if (sd.formats && sd.formats.length) fmts = fmts.concat(sd.formats);
            if (sd.adaptiveFormats && sd.adaptiveFormats.length) fmts = fmts.concat(sd.adaptiveFormats);
          }
          for (var fq = 0; fq < fmts.length && fq < 24; fq++) {
            var fm = fmts[fq] || {};
            if (!fm.url) continue;
            var isAud = ("" + (fm.mimeType || "")).indexOf("audio") === 0;
            add(fm.url, isAud ? "audio" : "stream", ytTitleClean, [fm.qualityLabel || fm.quality || (isAud ? "audio" : "video"), ("" + (fm.mimeType || "")).split(";")[0]].filter(Boolean).join(" \u00b7 "));
          }
        } catch (e) {}
      }
    } catch (e) {}
    try {
      var media = deepAll(document, "video, audio", [], 0);
      for (var i = 0; i < media.length; i++) {
        var el = media[i];
        var isV = el.tagName.toLowerCase() === "video";
        var src = el.currentSrc || el.getAttribute("src") || "";
        var dur = (el.duration && isFinite(el.duration) && el.duration > 0) ? fmtDur(el.duration) : "";
        var res = (isV && el.videoWidth) ? (el.videoWidth + "x" + el.videoHeight) : "";
        var title = el.getAttribute("title") || el.getAttribute("aria-label") || "";
        var meta = [dur, res].filter(Boolean).join(" \u00b7 ");
        if (src) add(src, isV ? "video" : "audio", title, meta);
        var sources = el.querySelectorAll("source");
        for (var j = 0; j < sources.length; j++) {
          var s = sources[j];
          var su = s.getAttribute("src") || s.src;
          if (!su) continue;
          var st = s.getAttribute("type") || "";
          var k = st.indexOf("audio") === 0 ? "audio" : (isV ? "video" : "audio");
          add(su, k, title, meta || st);
        }
      }
      var frames = document.querySelectorAll("iframe");
      for (var f = 0; f < frames.length; f++) {
        var fr = frames[f];
        var fu = fr.getAttribute("src") || fr.src || "";
        if (fu) {
          var yt = fu.match(/(?:youtube\.com\/embed\/|youtube-nocookie\.com\/embed\/|youtu\.be\/)([A-Za-z0-9_-]{6,})/i);
          if (yt) {
            add("https://www.youtube.com/watch?v=" + yt[1], "embed", fr.getAttribute("title") || document.title, "YouTube embed");
          } else {
            var vm = fu.match(/player\.vimeo\.com\/video\/(\d+)/i);
            if (vm) add("https://vimeo.com/" + vm[1], "embed", fr.getAttribute("title") || document.title, "Vimeo embed");
            else if (/dailymotion\.com\/embed|twitch\.tv\/v\/|streamable\.com\/e\/|facebook\.com\/plugins\/video|tiktok\.com\/embed/i.test(fu)) {
              add(fu, "embed", fr.getAttribute("title") || document.title, "Embedded player");
            }
          }
        }
        try {
          var doc = fr.contentDocument;
          if (doc) {
            var inner = doc.querySelectorAll("video, audio");
            for (var q = 0; q < inner.length; q++) {
              var ie = inner[q];
              var is = ie.currentSrc || ie.getAttribute("src") || "";
              if (is) add(is, ie.tagName.toLowerCase() === "video" ? "video" : "audio", ie.getAttribute("title") || document.title, "in frame");
            }
          }
        } catch (e) {}
      }
    } catch (e) {}
    try {
      var entries = performance.getEntriesByType("resource") || [];
      for (var n = 0; n < entries.length; n++) {
        var en = entries[n];
        var nm = en && en.name ? en.name : "";
        if (!nm || !MEDIA_RE.test(nm)) continue;
        if (en.initiatorType === "img") continue;
        var kind2 = AUDIO_RE.test(nm) ? "audio" : (/\.(m3u8|mpd)(\?|#|$)/i.test(nm) ? "stream" : "video");
        add(nm, kind2, document.title, (en.initiatorType || "resource") + " \u00b7 " + Math.round((en.transferSize || 0) / 1024) + " KB");
      }
    } catch (e) {}
    try {
      var metas = document.querySelectorAll("meta[property], meta[name], meta[itemprop]");
      for (var m = 0; m < metas.length; m++) {
        var mt = metas[m];
        var key = (mt.getAttribute("property") || mt.getAttribute("name") || mt.getAttribute("itemprop") || "").toLowerCase();
        if (key.indexOf("og:video") === 0 || key.indexOf("og:audio") === 0 || key.indexOf("twitter:player:stream") === 0 || key === "contenturl") {
          var c = mt.getAttribute("content");
          if (c && c.indexOf("http") === 0) add(c, key.indexOf("audio") >= 0 ? "audio" : "video", mt.getAttribute("title") || document.title, key);
        }
      }
    } catch (e) {}
    try {
      var lds = document.querySelectorAll('script[type="application/ld+json"]');
      for (var l = 0; l < lds.length; l++) {
        var txt = lds[l].textContent || "";
        var re = /"contentUrl"\s*:\s*"([^"]+)"/g;
        var mm;
        while ((mm = re.exec(txt)) !== null) {
          add(mm[1].replace(/\\\//g, "/"), "video", document.title, "JSON-LD contentUrl");
        }
      }
    } catch (e) {}
    try {
      var html = document.documentElement ? document.documentElement.innerHTML : "";
      if (html && html.length < 3000000) {
        var rx = /https?:\/\/[^"'\s\\<>]*?\.(?:m3u8|mpd|mp4|webm|mkv|mov|m4v|m4a|mp3|aac|ogg|wav|flac)(?:\?[^"'\s<>]*)?/gi;
        var ur;
        while ((ur = rx.exec(html)) !== null) {
          var uu = ur[0].replace(/&amp;/g, "&");
          var kk = AUDIO_RE.test(uu) ? "audio" : (/\.(m3u8|mpd)(\?|#|$)/i.test(uu) ? "stream" : "video");
          add(uu, kk, document.title, "page source");
        }
        var keyRx = /"(?:playbackUrl|contentUrl|videoUrl|streamUrl|hlsUrl|hls|dashUrl|masterUrl|playlistUrl|file)"\s*:\s*"(https?:[^"]+)"/gi;
        var kr;
        while ((kr = keyRx.exec(html)) !== null) {
          var ku = kr[1].replace(/\\\//g, "/");
          var kk2 = AUDIO_RE.test(ku) ? "audio" : (/\.(m3u8|mpd)(\?|#|$)/i.test(ku) ? "stream" : "video");
          add(ku, kk2, document.title, "player data");
        }
      }
    } catch (e) {}
    try {
      var links = document.querySelectorAll("a[href]");
      for (var a = 0; a < links.length; a++) {
        var href = links[a].getAttribute("href") || "";
        if (MEDIA_RE.test(href)) {
          var lt = (links[a].textContent || "").trim().slice(0, 80) || document.title;
          add(href, AUDIO_RE.test(href) ? "audio" : "video", lt, "link");
        }
      }
    } catch (e) {}
    return { ok: true, count: out.length, items: out.slice(0, 40), pageTitle: document.title || "", url: location.href };
  }

  function reader() {
    try {
      function textOf(el) { return ((el && el.innerText) || "").replace(/\s+/g, " ").trim(); }
      var best = null, bestScore = 0;
      var cands = document.querySelectorAll("article, main, [role=main], div, section");
      for (var i = 0; i < cands.length; i++) {
        var el = cands[i];
        var ps = el.querySelectorAll("p");
        var score = 0, chars = 0;
        for (var j = 0; j < ps.length; j++) {
          var t = (ps[j].innerText || "").trim();
          if (t.length > 40) { score += t.length; chars++; }
        }
        if (chars < 2) continue;
        var tag = el.tagName.toLowerCase();
        if (tag === "article" || tag === "main" || el.getAttribute("role") === "main") score *= 1.4;
        var linkChars = 0;
        var as = el.querySelectorAll("a");
        for (var k = 0; k < as.length; k++) linkChars += ((as[k].innerText || "").length);
        if (score > 0 && linkChars / score > 0.6) score *= 0.4;
        if (score > bestScore) { bestScore = score; best = el; }
      }
      if (!best || bestScore < 220) return { ok: false, error: "No readable article found on this page" };
      var titleEl = best.querySelector("h1") || document.querySelector("h1");
      var title = (titleEl ? textOf(titleEl) : "") || document.title || "Article";
      var bylineEl = best.querySelector("[rel=author], .author, .byline, [class*=author], [class*=byline]");
      var byline = bylineEl ? textOf(bylineEl).slice(0, 80) : "";
      var parts = [];
      var blocks = best.querySelectorAll("p, h2, h3, h4, li, blockquote, pre");
      for (var b = 0; b < blocks.length; b++) {
        var bt = (blocks[b].innerText || "").trim();
        if (bt.length < 2) continue;
        var last = parts.length ? parts[parts.length - 1] : "";
        if (last === bt) continue;
        parts.push(bt);
      }
      var text = parts.join("\n\n");
      if (text.length < 200) return { ok: false, error: "No readable article found on this page" };
      return { ok: true, title: title.slice(0, 140), byline: byline, site: location.hostname, text: text.slice(0, 60000), url: location.href };
    } catch (e) {
      return { ok: false, error: String(e) };
    }
  }

  var DARK_ID = "__aurora_dark_css";
  function forceDark(on) {
    try {
      var existing = document.getElementById(DARK_ID);
      if (!on) {
        if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
        return { ok: true, on: false };
      }
      if (!existing) {
        existing = document.createElement("style");
        existing.id = DARK_ID;
        existing.textContent = "html{background:#0b0f16!important;color-scheme:dark!important}" +
          "body{background:#0b0f16!important;color:#dbe4ef!important}" +
          "body *:not(img):not(video):not(canvas):not(iframe):not(svg):not(picture):not(source){background-color:transparent!important;color:#dbe4ef!important;border-color:#243044!important}" +
          "a,a *{color:#3ddc84!important}input,textarea,select{background-color:#121a28!important;color:#e6edf5!important}";
        (document.head || document.documentElement).appendChild(existing);
      }
      return { ok: true, on: true };
    } catch (e) { return { ok: false, error: String(e) }; }
  }

  function cosmeticAds(on) {
    if (!on) {
      for (var k = 0; k < hiddenAds.length; k++) { try { hiddenAds[k].style.display = ""; } catch (e) {} }
      hiddenAds = [];
      return;
    }
    try {
      var sel = 'ins.adsbygoogle, iframe[src*="doubleclick"], iframe[src*="googlesyndication"], iframe[src*="adservice"], [id^="google_ads"], [id*="ad-banner"], [class*="ad-banner"], [data-ad-slot]';
      var els = document.querySelectorAll(sel);
      for (var i = 0; i < els.length; i++) {
        try {
          if (els[i].style.display !== "none") { els[i].style.display = "none"; hiddenAds.push(els[i]); }
        } catch (e) {}
      }
    } catch (e) {}
  }

  // ---- page zoom ----
  var zoomPct = 100;
  function applyZoom(pct) {
    try {
      var n = parseInt(pct, 10);
      if (!n || n < 50) n = 50;
      if (n > 200) n = 200;
      zoomPct = n;
      var root = document.documentElement;
      if (!root) return { ok: false, error: "no document" };
      if (n === 100) {
        root.style.removeProperty("zoom");
      } else {
        root.style.setProperty("zoom", (n / 100) + "");
      }
      return { ok: true, zoom: n };
    } catch (e) { return { ok: false, error: String(e) }; }
  }

  // ---- hide element picker ----
  var HIDE_ID = "__aurora_hide_css";
  function hideEls(json) {
    try {
      var sels = [];
      try { sels = JSON.parse(json || "[]"); } catch (e) { sels = []; }
      var existing = document.getElementById(HIDE_ID);
      if (!sels || !sels.length) {
        if (existing && existing.parentNode) existing.parentNode.removeChild(existing);
        return { ok: true, count: 0 };
      }
      var css = [];
      for (var i = 0; i < sels.length; i++) {
        var sel = ("" + sels[i]).trim();
        if (sel) css.push(sel + "{display:none!important}");
      }
      if (!existing) {
        existing = document.createElement("style");
        existing.id = HIDE_ID;
        (document.head || document.documentElement).appendChild(existing);
      }
      existing.textContent = css.join("\n");
      return { ok: true, count: css.length };
    } catch (e) { return { ok: false, error: String(e) }; }
  }

  function cssPath(el) {
    try {
      function esc(v) {
        try { if (window.CSS && CSS.escape) return CSS.escape(v); } catch (e) {}
        return ("" + v).replace(/[^A-Za-z0-9_-]/g, "\\$&");
      }
      if (el.id) {
        var idSel = "#" + esc(el.id);
        try { if (document.querySelectorAll(idSel).length === 1) return idSel; } catch (e) {}
      }
      var parts = [];
      var cur = el;
      var depth = 0;
      while (cur && cur.nodeType === 1 && cur !== document.documentElement && depth < 8) {
        var tag = cur.tagName.toLowerCase();
        if (tag === "body") { parts.unshift("body"); break; }
        var n = 1;
        var sib = cur;
        while ((sib = sib.previousElementSibling)) {
          if (sib.tagName === cur.tagName) n++;
        }
        parts.unshift(tag + ":nth-of-type(" + n + ")");
        cur = cur.parentElement;
        depth++;
      }
      return parts.join(" > ");
    } catch (e) { return ""; }
  }

  var pickActive = false;
  function startPicker() {
    if (pickActive) return { ok: true, picking: true };
    pickActive = true;
    var root = document.body || document.documentElement;
    var hover = document.createElement("div");
    hover.id = "__aurora_pick_hover";
    hover.style.cssText = "position:fixed;z-index:2147483646;pointer-events:none;border:2px solid #3DDC84;background:rgba(61,220,132,0.18);border-radius:4px;box-sizing:border-box";
    var bar = document.createElement("div");
    bar.id = "__aurora_pick_bar";
    bar.textContent = "Tap an element to hide  ·  Cancel";
    bar.style.cssText = "position:fixed;left:8px;right:8px;bottom:12px;z-index:2147483647;background:#0c1420;color:#e6edf5;font:600 14px sans-serif;padding:12px 14px;border-radius:12px;border:1px solid #3DDC84;text-align:center";
    var current = null;
    function isOurs(el) {
      try {
        if (!el) return true;
        if (el.id === "__aurora_pick_hover" || el.id === "__aurora_pick_bar") return true;
        if (el.closest && el.closest("#__aurora_pick_bar")) return true;
      } catch (e) {}
      return false;
    }
    function move(ev) {
      try {
        var el = document.elementFromPoint(ev.clientX, ev.clientY);
        if (isOurs(el)) return;
        current = el;
        var r = el.getBoundingClientRect();
        hover.style.left = r.left + "px";
        hover.style.top = r.top + "px";
        hover.style.width = Math.max(0, r.width) + "px";
        hover.style.height = Math.max(0, r.height) + "px";
      } catch (e) {}
    }
    function cleanup() {
      pickActive = false;
      try { document.removeEventListener("mousemove", move, true); } catch (e) {}
      try { document.removeEventListener("touchmove", move, true); } catch (e) {}
      try { document.removeEventListener("click", click, true); } catch (e) {}
      try { if (hover.parentNode) hover.parentNode.removeChild(hover); } catch (e) {}
      try { if (bar.parentNode) bar.parentNode.removeChild(bar); } catch (e) {}
    }
    function cancel(ev) {
      try { if (ev) { ev.preventDefault(); ev.stopPropagation(); } } catch (e) {}
      cleanup();
      try { port.postMessage({ type: "cancelled" }); } catch (e) {}
    }
    function click(ev) {
      try {
        if (ev.target && (ev.target === bar || (ev.target.closest && ev.target.closest("#__aurora_pick_bar")))) { cancel(ev); return; }
        ev.preventDefault();
        ev.stopPropagation();
      } catch (e) {}
      var el = current || document.elementFromPoint(ev.clientX, ev.clientY);
      if (!el || isOurs(el)) return;
      if (el === document.body || el === document.documentElement) {
        try {
          var kids = document.body ? document.body.children : [];
          for (var i = 0; i < kids.length; i++) {
            var r = kids[i].getBoundingClientRect();
            if (ev.clientX >= r.left && ev.clientX <= r.right && ev.clientY >= r.top && ev.clientY <= r.bottom) { el = kids[i]; break; }
          }
        } catch (e2) {}
      }
      var sel = cssPath(el);
      if (!sel) return;
      try { el.style.setProperty("display", "none", "important"); } catch (e) {}
      cleanup();
      var host = (location.hostname || "").toLowerCase().replace(/^www\./, "");
      try { port.postMessage({ type: "picked", selector: sel, host: host }); } catch (e) {}
    }
    try {
      root.appendChild(hover);
      root.appendChild(bar);
      document.addEventListener("mousemove", move, true);
      document.addEventListener("touchmove", move, true);
      document.addEventListener("click", click, true);
    } catch (e) {
      cleanup();
      return { ok: false, error: String(e) };
    }
    return { ok: true, picking: true };
  }

  // Single-page apps fill in the player a moment after load: re-scan for ~2 s while nothing is found
  async function detectWhenReady() {
    var res = detect();
    if (res.count > 0) return res;
    for (var t = 0; t < 3; t++) {
      await sleep(650);
      res = detect();
      if (res.count > 0) return res;
    }
    return res;
  }

  // Fetches a file inside the page, so the page's cookies and user agent go with it (blob: links, cookie-protected files)
  async function fetchFileBase64(url) {
    try {
      var r = await fetch(url, { credentials: "include", cache: "no-store" });
      if (!r.ok) return { ok: false, error: "HTTP " + r.status };
      var blob = await r.blob();
      if (blob.size > 20 * 1024 * 1024) return { ok: false, error: "too big" };
      var buf = await blob.arrayBuffer();
      var bytes = new Uint8Array(buf);
      var bin = "";
      var chunk = 0x8000;
      for (var i = 0; i < bytes.length; i += chunk) {
        bin += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk));
      }
      var cd = "";
      try { cd = r.headers.get("content-disposition") || ""; } catch (e2) {}
      return {
        ok: true,
        b64: btoa(bin),
        mime: (blob.type || r.headers.get("content-type") || "").split(";")[0].trim(),
        size: blob.size,
        cd: cd,
        finalUrl: r.url || url
      };
    } catch (e) {
      return { ok: false, error: String(e) };
    }
  }

  var pageMuted = false;
  function applyMute(on) {
    pageMuted = !!on;
    try {
      var els = document.querySelectorAll("audio,video");
      for (var i = 0; i < els.length; i++) { try { els[i].muted = pageMuted; } catch (e) {} }
    } catch (e) {}
    return { ok: true, muted: pageMuted };
  }
  try {
    document.addEventListener("play", function (ev) {
      if (pageMuted) { try { ev.target.muted = true; } catch (e) {} }
    }, true);
  } catch (e) {}

  port.onMessage.addListener(function (msg) {
    if (!msg) return;
    if (msg.id === undefined || msg.id === null) {
      if (msg.op === "ads" && typeof msg.on !== "undefined") { adsOn = !!msg.on; cosmeticAds(adsOn && siteOn); }
      if (msg.op === "forceDark") forceDark(msg.arg === "on");
      return;
    }
    var id = msg.id;
    var op = msg.op;
    if (op === "ping") {
      respond(id, { ok: true, url: location.href, title: document.title || "", vw: innerWidth, vh: innerHeight });
    } else if (op === "detect") {
      detectWhenReady().then(function (r) { respond(id, r); }, function (e) { respond(id, { ok: false, error: String(e) }); });
    } else if (op === "reader") {
      respond(id, reader());
    } else if (op === "pageHtml") {
      try {
        var dt = document.doctype ? ("<!DOCTYPE " + document.doctype.name + ">\n") : "";
        var rootHtml = document.documentElement ? document.documentElement.outerHTML : "";
        var fullHtml = dt + (rootHtml || "");
        respond(id, { ok: true, title: document.title || "", url: location.href, html: fullHtml.slice(0, 1500000), bytes: fullHtml.length });
      } catch (e2) {
        respond(id, { ok: false, error: String(e2) });
      }
    } else if (op === "scrollTop") {
      var st = 0;
      try { st = window.scrollY || (document.documentElement ? document.documentElement.scrollTop : 0) || (document.body ? document.body.scrollTop : 0) || 0; } catch (e) {}
      respond(id, { ok: true, top: st });
    } else if (op === "forceDark") {
      respond(id, forceDark(msg.arg === "on"));
    } else if (op === "zoom") {
      respond(id, applyZoom(msg.arg));
    } else if (op === "mute") {
      respond(id, applyMute(msg.arg === "on"));
    } else if (op === "pageInfo") {
      var pInfoY = 0, pInfoH = 0, pInfoVh = 0;
      try {
        pInfoY = window.scrollY || 0;
        pInfoVh = window.innerHeight || 0;
        pInfoH = Math.max(document.documentElement ? document.documentElement.scrollHeight : 0, document.body ? document.body.scrollHeight : 0);
      } catch (e) {}
      respond(id, { ok: true, y: pInfoY, vh: pInfoVh, h: pInfoH });
    } else if (op === "scrollTo") {
      var pScrollY = parseInt(msg.arg || "0", 10) || 0;
      try { window.scrollTo(0, pScrollY); } catch (e) {}
      respond(id, { ok: true, y: pScrollY });
    } else if (op === "pickElement") {
      respond(id, startPicker());
    } else if (op === "hideEls") {
      respond(id, hideEls(msg.arg));
    } else if (op === "fetchFile") {
      fetchFileBase64("" + msg.arg).then(function (r) { respond(id, r); }, function (e) { respond(id, { ok: false, error: String(e) }); });
    } else if (op === "userAgent") {
      respond(id, { ok: true, ua: (navigator.userAgent || "") });
    } else if (op === "adsState") {
      adsOn = msg.arg !== "off";
      cosmeticAds(adsOn && siteOn);
      respond(id, { ok: true, on: adsOn });
    } else if (op === "adsSite") {
      var parts = ("" + msg.arg).split("|");
      siteOn = parts[0] !== "off";
      cosmeticAds(adsOn && siteOn);
      respond(id, { ok: true, on: siteOn, host: parts[1] || "" });
    } else {
      respond(id, { ok: false, error: "unknown op" });
    }
  });
  cosmeticAds(adsOn && siteOn);
})();
