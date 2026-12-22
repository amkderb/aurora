(function () {
  "use strict";
  var port = null;
  try { port = browser.runtime.connectNative("aurora_bg"); } catch (e) {}
  var on = true;
  var dnt = false;
  var allow = [];
  var BLOCK = [
    "doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com",
    "google-analytics.com", "googletagmanager.com", "adservice.google.com",
    "advertising.com", "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net",
    "outbrain.com", "taboola.com", "popads.net", "popcash.net", "propellerads.com",
    "mgid.com", "revcontent.com", "zedo.com", "quantserve.com", "scorecardresearch.com",
    "moatads.com", "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com",
    "adcolony.com", "applovin.com", "unityads.unity3d.com", "amazon-adsystem.com",
    "adroll.com", "bidswitch.net", "contextweb.com", "districtm.io", "sharethrough.com"
  ];
  function siteAllowed(host) {
    for (var i = 0; i < allow.length; i++) {
      var a = ("" + allow[i]).toLowerCase().replace(/^www\./, "");
      if (!a) continue;
      if (host === a || host.slice(-(a.length + 1)) === "." + a) return true;
    }
    return false;
  }
  function hostBlocked(host) {
    for (var i = 0; i < BLOCK.length; i++) {
      var b = BLOCK[i];
      if (host === b || host.slice(-(b.length + 1)) === "." + b) return true;
    }
    return false;
  }
  try {
    browser.webRequest.onBeforeRequest.addListener(function (details) {
      if (!on) return {};
      try {
        var u = new URL(details.url);
        var host = (u.hostname || "").toLowerCase();
        if (allow.length) {
          var doc = details.originUrl || details.documentUrl || "";
          if (doc) {
            try {
              var dhost = new URL(doc).hostname.toLowerCase().replace(/^www\./, "");
              if (siteAllowed(dhost)) return {};
            } catch (e) {}
          }
        }
        if (hostBlocked(host)) {
          try { if (port) port.postMessage({ type: "blocked", host: host }); } catch (e) {}
          return { cancel: true };
        }
      } catch (e) {}
      return {};
    }, { urls: ["<all_urls>"] }, ["blocking"]);
  } catch (e) {}
  try {
    browser.webRequest.onBeforeSendHeaders.addListener(function (details) {
      if (!dnt) return {};
      try {
        var h = details.requestHeaders || [];
        var hasD = false, hasG = false;
        for (var i = 0; i < h.length; i++) {
          var nm = ("" + (h[i].name || "")).toLowerCase();
          if (nm === "dnt") { h[i].value = "1"; hasD = true; }
          if (nm === "sec-gpc") { h[i].value = "1"; hasG = true; }
        }
        if (!hasD) h.push({ name: "DNT", value: "1" });
        if (!hasG) h.push({ name: "Sec-GPC", value: "1" });
        return { requestHeaders: h };
      } catch (e) { return {}; }
    }, { urls: ["<all_urls>"] }, ["blocking", "requestHeaders"]);
  } catch (e) {}
  try {
    if (port) {
      port.onMessage.addListener(function (msg) {
        if (msg && msg.op === "ads") {
          if (typeof msg.on !== "undefined") on = !!msg.on;
          if (msg.allow && msg.allow.length !== undefined) allow = msg.allow;
          try { port.postMessage({ type: "state", on: on, allow: allow.length }); } catch (e) {}
        }
        if (msg && msg.op === "dnt") {
          dnt = !!msg.on;
          try { port.postMessage({ type: "dnt", on: dnt }); } catch (e) {}
        }
      });
      port.postMessage({ type: "ready", on: on, dnt: dnt });
    }
  } catch (e) {}
})();
