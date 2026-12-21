(function () {
  "use strict";
  var port = null;
  try { port = browser.runtime.connectNative("aurora_bg"); } catch (e) {}
  var on = true;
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
        if (hostBlocked(host)) {
          try { if (port) port.postMessage({ type: "blocked", host: host }); } catch (e) {}
          return { cancel: true };
        }
      } catch (e) {}
      return {};
    }, { urls: ["<all_urls>"] }, ["blocking"]);
  } catch (e) {}
  try {
    if (port) {
      port.onMessage.addListener(function (msg) {
        if (msg && msg.op === "ads" && typeof msg.on !== "undefined") {
          on = !!msg.on;
          try { port.postMessage({ type: "state", on: on }); } catch (e) {}
        }
      });
      port.postMessage({ type: "ready", on: on });
    }
  } catch (e) {}
})();
