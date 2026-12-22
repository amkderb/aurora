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
    try {
      var media = document.querySelectorAll("video, audio");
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
      respond(id, detect());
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
