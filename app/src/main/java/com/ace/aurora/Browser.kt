package com.ace.aurora

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.gecko.util.ThreadUtils
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.abs

private const val TAG = "AuroraGecko"
private const val EXT_URI = "resource://android/assets/aurora_ext/"
private const val EXT_ID = "aurora@ace.aurora"
private const val EXT_APP = "aurora"
private const val ADS_URI = "resource://android/assets/aurora_ads/"
private const val ADS_ID = "aurora-ads@ace.aurora"
private const val ADS_APP = "aurora_bg"
const val PALLY_WA = "https://wa.me/12132856642?text="

/** One GeckoRuntime for the process, with the GeckoView 137 cold-start race guard. */
object AuroraGecko {
    @Volatile
    private var runtime: GeckoRuntime? = null

    @Volatile
    private var failed: Boolean = false

    @Volatile
    var extension: WebExtension? = null

    @Volatile
    var adsExtension: WebExtension? = null

    fun runtime(context: Context): GeckoRuntime? {
        if (failed) return null
        runtime?.let { return it }
        return try {
            // GeckoView 137 races itself on a cold start: GeckoRuntime.init() adds a
            // ProcessLifecycleOwner observer whose onResume posts a clipboard refresh to
            // ThreadUtils.sGeckoHandler before GeckoThread.run() has created that handler.
            // Seed the handler on the main looper so the post lands.
            if (ThreadUtils.sGeckoHandler == null) {
                ThreadUtils.sGeckoHandler = Handler(Looper.getMainLooper())
            }
            val settings = GeckoRuntimeSettings.Builder()
                .aboutConfigEnabled(false)
                .consoleOutput(false)
                .build()
            val created = GeckoRuntime.create(context.applicationContext, settings)
            runtime = created
            created
        } catch (e: Throwable) {
            failed = true
            Log.i(TAG, "gecko: runtime failed ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }
}

private suspend fun ensureBuiltInExtension(rt: GeckoRuntime, uri: String, id: String): WebExtension? =
    suspendCancellableCoroutine { cont ->
        try {
            rt.webExtensionController.ensureBuiltIn(uri, id).then(
                object : GeckoResult.OnValueListener<WebExtension, Void> {
                    override fun onValue(value: WebExtension?): GeckoResult<Void>? {
                        if (cont.isActive) cont.resume(value)
                        return null
                    }
                },
                object : GeckoResult.OnExceptionListener<Void> {
                    override fun onException(exception: Throwable): GeckoResult<Void>? {
                        Log.i(TAG, "gecko: extension $id failed ${exception.message}")
                        if (cont.isActive) cont.resume(null)
                        return null
                    }
                }
            )
        } catch (e: Throwable) {
            Log.i(TAG, "gecko: extension $id threw ${e.message}")
            if (cont.isActive) cont.resume(null)
        }
    }

private suspend fun awaitPdfStream(r: GeckoResult<InputStream>): InputStream? =
    suspendCancellableCoroutine { cont ->
        r.then(
            object : GeckoResult.OnValueListener<InputStream, Void> {
                override fun onValue(value: InputStream?): GeckoResult<Void>? {
                    if (cont.isActive) cont.resume(value)
                    return null
                }
            },
            object : GeckoResult.OnExceptionListener<Void> {
                override fun onException(exception: Throwable): GeckoResult<Void>? {
                    if (cont.isActive) cont.resume(null)
                    return null
                }
            }
        )
    }

private suspend fun awaitBitmap(r: GeckoResult<Bitmap>): Bitmap? =
    suspendCancellableCoroutine { cont ->
        r.then(
            object : GeckoResult.OnValueListener<Bitmap, Void> {
                override fun onValue(value: Bitmap?): GeckoResult<Void>? {
                    if (cont.isActive) cont.resume(value)
                    return null
                }
            },
            object : GeckoResult.OnExceptionListener<Void> {
                override fun onException(exception: Throwable): GeckoResult<Void>? {
                    if (cont.isActive) cont.resume(null)
                    return null
                }
            }
        )
    }

private suspend fun awaitFinder(r: GeckoResult<GeckoSession.FinderResult>): GeckoSession.FinderResult? =
    suspendCancellableCoroutine { cont ->
        r.then(
            object : GeckoResult.OnValueListener<GeckoSession.FinderResult, Void> {
                override fun onValue(value: GeckoSession.FinderResult?): GeckoResult<Void>? {
                    if (cont.isActive) cont.resume(value)
                    return null
                }
            },
            object : GeckoResult.OnExceptionListener<Void> {
                override fun onException(exception: Throwable): GeckoResult<Void>? {
                    if (cont.isActive) cont.resume(null)
                    return null
                }
            }
        )
    }

/** Talks to the content helper extension on one tab's page. */
class PageBridge {
    private var port: WebExtension.Port? = null
    private val pending = HashMap<Int, CancellableContinuation<String>>()
    private var nextId = 1
    var onEvent: ((JSONObject) -> Unit)? = null

    fun attach(p: WebExtension.Port) {
        port = p
        try {
            p.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                    handle(message)
                }

                override fun onDisconnect(port: WebExtension.Port) {
                    if (this@PageBridge.port === port) this@PageBridge.port = null
                }
            })
        } catch (e: Throwable) {
            Log.i(TAG, "gecko: port delegate failed ${e.message}")
        }
    }

    private fun handle(message: Any) {
        val obj: JSONObject = when (message) {
            is JSONObject -> message
            is String -> try {
                JSONObject(message)
            } catch (_: Exception) {
                return
            }
            else -> try {
                JSONObject(message.toString())
            } catch (_: Exception) {
                return
            }
        }
        val id = obj.optInt("id", -1)
        if (id < 0) {
            try { onEvent?.invoke(obj) } catch (_: Throwable) {}
            return
        }
        val result = if (obj.isNull("result")) "null" else obj.optString("result", "null")
        val cont = pending.remove(id) ?: return
        if (cont.isActive) cont.resume(result)
    }

    suspend fun call(op: String, arg: String = "", timeoutMs: Long = 6000L, waitPortMs: Long = 8000L): String {
        var waited = 0L
        while (port == null && waited < waitPortMs) {
            delay(100)
            waited += 100
        }
        val p = port ?: return "null"
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<String> { cont ->
                val id = nextId++
                pending[id] = cont
                try {
                    val msg = JSONObject()
                    msg.put("id", id)
                    msg.put("op", op)
                    msg.put("arg", arg)
                    p.postMessage(msg)
                } catch (_: Throwable) {
                    pending.remove(id)
                    if (cont.isActive) cont.resume("null")
                }
                cont.invokeOnCancellation { pending.remove(id) }
            }
        } ?: "null"
    }
}

class AuroraBrowser(private val app: Context) {
    val store = AuroraStore(app)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val tabs = mutableStateListOf<TabState>()
    val closedTabs = mutableStateListOf<ClosedTab>()
    val lastWindow = mutableStateListOf<ClosedTab>()
    var activeId by mutableStateOf("")
    var engineState by mutableStateOf("starting")
    var blocked by mutableStateOf(0)
    var blockAdsOn by mutableStateOf(store.blockAds)
    var forceDarkOn by mutableStateOf(store.forceDark)
    var desktopDefault by mutableStateOf(store.desktop)
    var linkMenu by mutableStateOf<LinkTarget?>(null)
    var fullScreen by mutableStateOf(false)
    private var autoClearPending = false

    private var geckoView: GeckoView? = null
    private var rt: GeckoRuntime? = null
    private var adsPort: WebExtension.Port? = null
    private var restorePending = false
    private var downX = 0f
    private var downY = 0f
    private var trackingSwipe = false
    private var scrollAtTop = false
    private var pullFired = false
    private val downloadGates = HashMap<String, PauseGate>()
    private val dlSamples = HashMap<String, Pair<Long, Long>>()

    val activeTab: TabState?
        get() = tabs.firstOrNull { it.id == activeId }

    init {
        DownloadNotify.ensureChannel(app)
        if (store.clearOnExit) {
            if (store.consumePendingClear()) autoClearPending = true
            store.markDirtyForClear()
        }
        val saved = parseSession(store.loadSessionJson())
        if (saved.isNotEmpty()) {
            saved.forEach { s ->
                val t = TabState(UUID.randomUUID().toString(), false)
                t.isHome = false
                t.url = s.url
                t.title = s.title.ifBlank { titleForUrl(s.url) }
                t.secure = s.url.startsWith("https://")
                tabs.add(t)
                if (s.active) activeId = t.id
            }
            if (tabs.none { it.id == activeId }) activeId = tabs.first().id
            restorePending = true
            Log.i(TAG, "gecko: session has ${tabs.size} tab(s) to restore")
        } else {
            val t = TabState(UUID.randomUUID().toString(), false)
            tabs.add(t)
            activeId = t.id
        }
    }

    private fun parseSession(raw: String): List<SessionTab> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<SessionTab>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("u", "")
                if (!u.startsWith("http")) continue
                out.add(SessionTab(u, o.optString("t", ""), o.optBoolean("a", false)))
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Saves the open non-private tabs so they come back after the app restarts. */
    fun persistSession() {
        try {
            val arr = JSONArray()
            tabs.forEach { t ->
                if (t.isPrivate || t.isHome || !t.url.startsWith("http")) return@forEach
                arr.put(JSONObject().put("u", t.url).put("t", t.title).put("a", t.id == activeId))
            }
            store.saveSession(arr.toString())
        } catch (_: Throwable) {
        }
    }

    fun attachView(gv: GeckoView) {
        geckoView = gv
    }

    private fun tip(msg: String) {
        try {
            Handler(Looper.getMainLooper()).post { Toast.makeText(app, msg, Toast.LENGTH_SHORT).show() }
        } catch (_: Throwable) {}
    }

    suspend fun ensureEngine(): Boolean {
        if (rt != null && AuroraGecko.extension != null) return true
        if (engineState == "failed") return false
        val runtime = AuroraGecko.runtime(app)
        if (runtime == null) {
            engineState = "failed"
            return false
        }
        rt = runtime
        if (AuroraGecko.extension == null) {
            val ext = ensureBuiltInExtension(runtime, EXT_URI, EXT_ID)
            if (ext == null) {
                engineState = "failed"
                Log.i(TAG, "gecko: content extension missing")
                return false
            }
            AuroraGecko.extension = ext
            Log.i(TAG, "gecko: content helper ready")
            try {
                runtime.webExtensionController.setAllowedInPrivateBrowsing(ext, true)
            } catch (_: Throwable) {
            }
        }
        if (AuroraGecko.adsExtension == null) {
            val ads = ensureBuiltInExtension(runtime, ADS_URI, ADS_ID)
            if (ads != null) {
                AuroraGecko.adsExtension = ads
                Log.i(TAG, "gecko: ad shield ready")
                try {
                    runtime.webExtensionController.setAllowedInPrivateBrowsing(ads, true)
                } catch (_: Throwable) {
                }
                try {
                    ads.setMessageDelegate(object : WebExtension.MessageDelegate {
                        override fun onConnect(port: WebExtension.Port) {
                            adsPort = port
                            Log.i(TAG, "gecko: ad shield connected")
                            try {
                                port.setDelegate(object : WebExtension.PortDelegate {
                                    override fun onPortMessage(message: Any, port: WebExtension.Port) {}
                                    override fun onDisconnect(port: WebExtension.Port) {
                                        if (adsPort === port) adsPort = null
                                    }
                                })
                            } catch (_: Throwable) {
                            }
                            try {
                                val m = JSONObject()
                                m.put("op", "ads")
                                m.put("on", blockAdsOn)
                                val allow = JSONArray()
                                store.allowedSites.forEach { allow.put(it) }
                                m.put("allow", allow)
                                port.postMessage(m)
                                val dm = JSONObject()
                                dm.put("op", "dnt")
                                dm.put("on", store.sendDnt)
                                port.postMessage(dm)
                            } catch (_: Throwable) {
                            }
                        }
                    }, ADS_APP)
                } catch (e: Throwable) {
                    Log.i(TAG, "gecko: ads delegate failed ${e.message}")
                }
            } else {
                Log.i(TAG, "gecko: ad shield extension missing, using tracking protection only")
            }
        }
        engineState = "ready"
        Log.i(TAG, "gecko: ready blocked=tracking-protection")
        if (autoClearPending) {
            autoClearPending = false
            try {
                val flags = StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.DOM_STORAGES or StorageController.ClearFlags.ALL_CACHES
                runtime.storageController.clearData(flags)
                Log.i(TAG, "clear on exit: done")
            } catch (e: Throwable) {
                Log.i(TAG, "clear on exit: failed ${e.message}")
            }
        }
        if (restorePending) {
            restorePending = false
            val waiting = ArrayList(tabs).filter { !it.isPrivate && !it.isHome && it.url.startsWith("http") && it.session == null }
            Log.i(TAG, "gecko: restoring ${waiting.size} tab(s)")
            waiting.forEach { t -> scope.launch { loadInto(t, t.url) } }
        }
        return true
    }

    private fun createSessionFor(tab: TabState): Boolean {
        val runtime = rt ?: return false
        val ext = AuroraGecko.extension ?: return false
        if (tab.session != null) return true
        val desktop = desktopFor(tab)
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(tab.isPrivate)
            .useTrackingProtection(blockAdsOn)
            .userAgentMode(if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .viewportMode(if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .build()
        val session = GeckoSession(settings)
        val bridge = PageBridge()
        bridge.onEvent = { obj -> handlePageEvent(tab, obj) }
        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tab.canBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tab.canForward = canGoForward
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                val msg = error.message ?: "load failed"
                tab.error = "Page didn't load: $msg"
                tab.loading = false
                Log.i(TAG, "gecko: load error $msg")
                return null
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                val t = newTab(null, tab.isPrivate, true)
                t.isHome = false
                t.url = uri
                t.title = titleForUrl(uri)
                if (!createSessionFor(t)) return null
                try {
                    t.session?.loadUri(uri)
                } catch (_: Throwable) {
                }
                persistSession()
                return if (t.session != null) GeckoResult.fromValue(t.session) else null
            }
        })
        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    tab.title = title
                    if (!tab.isPrivate && tab.url.startsWith("http")) store.updateHistoryTitle(tab.url, title)
                    if (!tab.isPrivate) persistSession()
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                startDownload(tab, response)
            }

            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                val link = element.linkUri
                val src = element.srcUri
                val url = when {
                    !link.isNullOrBlank() -> link
                    !src.isNullOrBlank() -> src
                    else -> return
                }
                val kind = when {
                    !link.isNullOrBlank() -> "link"
                    element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE -> "image"
                    element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_VIDEO ||
                        element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_AUDIO -> "media"
                    else -> "link"
                }
                val label = (element.title ?: element.altText ?: "").trim()
                linkMenu = LinkTarget(url, label, kind)
                Log.i(TAG, "gecko: long press $kind $url")
            }

            override fun onCrash(session: GeckoSession) {
                tab.error = "The page stopped responding. Tap refresh to try again."
                Log.i(TAG, "gecko: content crashed")
            }

            override fun onCloseRequest(session: GeckoSession) {
                closeTab(tab)
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                this@AuroraBrowser.fullScreen = fullScreen
                Log.i(TAG, "gecko: fullscreen $fullScreen")
            }
        })
        session.setPermissionDelegate(object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                val host = hostOf(perm.uri)
                val p = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "location"
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "notifications"
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> "autoplay"
                    else -> "other"
                }
                val allow = if (p == "autoplay" || p == "other") true else store.sitePermissionAllowed(host, p)
                Log.i(TAG, "permission $p host=$host allowed=$allow")
                val value = if (allow) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                return GeckoResult.fromValue(value)
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val host = hostOf(uri)
                val vAllow = video != null && video.isNotEmpty() && store.sitePermissionAllowed(host, "camera")
                val aAllow = audio != null && audio.isNotEmpty() && store.sitePermissionAllowed(host, "microphone")
                Log.i(TAG, "permission media host=$host camera=$vAllow microphone=$aAllow")
                try {
                    if (!vAllow && !aAllow) callback.reject()
                    else callback.grant(if (vAllow) video!![0] else null, if (aAllow) audio!![0] else null)
                } catch (_: Throwable) {}
            }
        })
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tab.loading = true
                tab.progress = 5
                tab.error = ""
                if (url.startsWith("http")) {
                    tab.url = url
                    tab.secure = url.startsWith("https://")
                    tab.isHome = false
                }
                // per-site desktop: switch the layout when this host differs from the global default
                try {
                    val wantDesktop = desktopDefault || store.isDesktopSite(hostOf(url))
                    val nowDesktop = session.settings.userAgentMode == GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                    if (wantDesktop != nowDesktop) {
                        session.settings.setUserAgentMode(if (wantDesktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                        session.settings.setViewportMode(if (wantDesktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                    }
                } catch (_: Throwable) {
                }
                if (!tab.isPrivate) persistSession()
                try {
                    geckoView?.coverUntilFirstPaint(0xFF070B12.toInt())
                } catch (_: Throwable) {
                }
                Log.i(TAG, "gecko: page start $url")
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                tab.progress = progress
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab.loading = false
                tab.progress = 100
                if (!success && tab.error.isBlank()) tab.error = "Page didn't load"
                scope.launch {
                    val raw = bridge.call("ping", timeoutMs = 2500)
                    applyPing(tab, raw)
                    persistSession()
                    val darkHere = siteForceDarkOn(hostOf(tab.url))
                    bridge.call("forceDark", if (darkHere) "on" else "off", timeoutMs = 2000)
                    val siteHost = hostOf(tab.url)
                    val siteBlock = blockAdsOn && !store.isSiteAllowed(siteHost)
                    bridge.call("adsState", if (blockAdsOn) "on" else "off", timeoutMs = 1500)
                    bridge.call("adsSite", (if (siteBlock) "on" else "off") + "|" + siteHost, timeoutMs = 1500)
                    bridge.call("zoom", store.pageZoom.toString(), timeoutMs = 1500)
                    bridge.call("mute", if (tab.muted) "on" else "off", timeoutMs = 1200)
                    val hideArr = JSONArray()
                    store.hiddenFor(siteHost).forEach { hideArr.put(it) }
                    bridge.call("hideEls", hideArr.toString(), timeoutMs = 1500)
                    Log.i(TAG, "gecko: page stop success=$success url=${tab.url} title=${tab.title}")
                }
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                tab.secure = securityInfo.isSecure
            }
        })
        session.setContentBlockingDelegate(object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                blocked += 1
            }
        })
        try {
            session.getWebExtensionController().setMessageDelegate(ext, object : WebExtension.MessageDelegate {
                override fun onConnect(port: WebExtension.Port) {
                    bridge.attach(port)
                    Log.i(TAG, "gecko: page bridge connected")
                }
            }, EXT_APP)
            session.open(runtime)
        } catch (e: Throwable) {
            Log.i(TAG, "gecko: session failed ${e.javaClass.simpleName}: ${e.message}")
            tab.error = "The browser engine failed to open this tab"
            return false
        }
        tab.session = session
        tab.bridge = bridge
        return true
    }

    private fun applyPing(tab: TabState, raw: String) {
        if (raw == "null" || raw.isBlank()) return
        try {
            val o = JSONObject(raw)
            if (!o.optBoolean("ok", false)) return
            val url = o.optString("url", "")
            val title = o.optString("title", "")
            if (url.startsWith("http")) {
                tab.url = url
                tab.secure = url.startsWith("https://")
                tab.isHome = false
                if (title.isNotBlank()) tab.title = title
                if (!tab.isPrivate) store.addHistory(url, title.ifBlank { titleForUrl(url) })
            }
        } catch (_: Exception) {
        }
    }

    suspend fun loadInto(tab: TabState, url: String) {
        val target = upgradeHttps(url)
        tab.isHome = false
        tab.url = target
        tab.title = titleForUrl(target)
        tab.error = ""
        tab.secure = target.startsWith("https://")
        if (!ensureEngine()) {
            tab.error = "The browser engine didn't start on this phone"
            return
        }
        if (!createSessionFor(tab)) return
        tab.loading = true
        tab.progress = 5
        try {
            tab.session?.loadUri(target)
        } catch (e: Throwable) {
            tab.error = "Couldn't open that link"
        }
        if (!tab.isPrivate) persistSession()
    }

    /** HTTPS-only: http:// links are opened over https when the host is not a local address. */
    private fun upgradeHttps(url: String): String {
        if (!store.httpsOnly) return url
        val u = url.trim()
        if (!u.startsWith("http://", ignoreCase = true)) return u
        val rest = u.substring(7)
        val host = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').lowercase()
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host.startsWith("10.") ||
            host.startsWith("192.168.") || host.startsWith("169.254.") || host.endsWith(".local")) return u
        return "https://" + rest
    }

    fun setHttpsOnly(on: Boolean) = store.updateHttpsOnly(on)

    fun toggleHttpsOnly() = store.updateHttpsOnly(!store.httpsOnly)

    /** Clears cookies and site storage for every host, like a browser's Clear browsing data. */
    fun clearCookiesAndSiteData(): String {
        val r = rt ?: AuroraGecko.runtime(app)
        if (r == null) {
            tip("The browser engine isn't ready yet")
            return "The browser engine isn't ready yet"
        }
        return try {
            val flags = StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.DOM_STORAGES
            r.storageController.clearData(flags)
            tip("Cookies and site data cleared")
            "Cookies and site data cleared"
        } catch (e: Throwable) {
            val msg = "Couldn't clear cookies: ${e.message}"
            tip(msg)
            msg
        }
    }

    /** Clears the page and image caches. */
    fun clearCache(): String {
        val r = rt ?: AuroraGecko.runtime(app)
        if (r == null) {
            tip("The browser engine isn't ready yet")
            return "The browser engine isn't ready yet"
        }
        return try {
            val flags = StorageController.ClearFlags.ALL_CACHES
            r.storageController.clearData(flags)
            tip("Cache cleared")
            "Cache cleared"
        } catch (e: Throwable) {
            val msg = "Couldn't clear cache: ${e.message}"
            tip(msg)
            msg
        }
    }

    fun navigate(input: String) {
        val t = input.trim()
        if (t.isEmpty()) return
        val tab = activeTab ?: return
        val url = normalizeInputCustom(t) { q -> store.searchUrl(q) } ?: return
        scope.launch { loadInto(tab, url) }
    }

    fun openUrlInActiveTab(url: String) {
        val t = activeTab ?: newTab()
        scope.launch { loadInto(t, url) }
    }

    fun openExternalUrl(url: String) {
        val cur = activeTab
        if (cur == null || cur.isHome) openUrlInActiveTab(url) else newTab(url)
    }

    fun openInNewTab(url: String) {
        newTab(url)
    }

    fun newTab(url: String? = null, private: Boolean = false, activate: Boolean = true): TabState {
        val t = TabState(UUID.randomUUID().toString(), private)
        tabs.add(t)
        if (activate) activeId = t.id
        if (url != null) scope.launch { loadInto(t, url) }
        persistSession()
        return t
    }

    fun selectTab(tab: TabState) {
        activeId = tab.id
        persistSession()
    }

    fun closeTab(tab: TabState) {
        val idx = tabs.indexOf(tab)
        if (idx < 0) return
        if (!tab.isHome && !tab.isPrivate && tab.url.startsWith("http")) {
            closedTabs.add(0, ClosedTab(tab.url, tab.title.ifBlank { titleForUrl(tab.url) }))
            while (closedTabs.size > 10) closedTabs.removeAt(closedTabs.size - 1)
        }
        try {
            tab.session?.close()
        } catch (_: Throwable) {
        }
        tabs.removeAt(idx)
        if (tabs.isEmpty()) {
            val t = TabState(UUID.randomUUID().toString(), false)
            tabs.add(t)
            activeId = t.id
        } else if (activeId == tab.id) {
            val next = tabs.getOrNull(idx.coerceAtMost(tabs.size - 1))
            if (next != null) activeId = next.id
        }
        persistSession()
    }

    fun closePrivateTabs() {
        val priv = ArrayList(tabs).filter { it.isPrivate }
        if (priv.isEmpty()) return
        priv.forEach { t -> closeTab(t) }
        tip("Private tabs closed")
    }

    fun closeDuplicateTabs() {
        val seen = HashSet<String>()
        var closed = 0
        ArrayList(tabs).forEach { t ->
            if (t.isHome || t.url.isBlank()) return@forEach
            val key = t.url.trim().trimEnd('/').lowercase()
            if (!seen.add(key)) {
                if (!t.isPrivate && t.url.startsWith("http")) {
                    closedTabs.add(0, ClosedTab(t.url, t.title.ifBlank { titleForUrl(t.url) }))
                    while (closedTabs.size > 10) closedTabs.removeAt(closedTabs.size - 1)
                }
                try {
                    t.session?.close()
                } catch (_: Throwable) {
                }
                val idx = tabs.indexOf(t)
                tabs.removeAt(idx)
                if (tabs.isEmpty()) {
                    val nt = TabState(UUID.randomUUID().toString(), false)
                    tabs.add(nt)
                    activeId = nt.id
                } else if (activeId == t.id) {
                    val next = tabs.getOrNull(idx.coerceAtMost(tabs.size - 1))
                    if (next != null) activeId = next.id
                }
                closed++
            }
        }
        if (closed > 0) {
            persistSession()
            tip("Closed $closed duplicate" + (if (closed == 1) " tab" else " tabs"))
        } else {
            tip("No duplicate tabs")
        }
    }

    fun reopenClosedTab() {
        val c = closedTabs.firstOrNull() ?: return
        closedTabs.removeAt(0)
        val t = newTab(null, false, true)
        scope.launch { loadInto(t, c.url) }
    }

    fun goHome() {
        if (store.homepageUrl.isNotBlank()) {
            openUrlInActiveTab(store.homepageUrl)
            return
        }
        val home = tabs.firstOrNull { it.isHome && it.session == null }
        if (home != null) {
            activeId = home.id
            persistSession()
        } else {
            newTab()
        }
    }

    fun goBack() {
        val tab = activeTab ?: return
        if (!tab.isHome) tab.session?.goBack()
    }

    fun stopLoading() {
        val tab = activeTab ?: return
        try {
            tab.session?.stop()
        } catch (_: Throwable) {
        }
        tab.loading = false
    }

    fun closeAllTabs() {
        lastWindow.clear()
        ArrayList(tabs).forEach { t ->
            if (!t.isHome && !t.isPrivate && t.url.startsWith("http")) {
                lastWindow.add(ClosedTab(t.url, t.title.ifBlank { titleForUrl(t.url) }))
            }
        }
        ArrayList(tabs).forEach { t ->
            try {
                t.session?.close()
            } catch (_: Throwable) {
            }
        }
        tabs.clear()
        val t = TabState(UUID.randomUUID().toString(), false)
        tabs.add(t)
        activeId = t.id
        persistSession()
    }

    fun reopenLastWindow(): Int {
        val list = ArrayList(lastWindow)
        if (list.isEmpty()) return 0
        lastWindow.clear()
        list.reversed().forEach { c -> newTab(c.url) }
        Log.i(TAG, "restore last window tabs=${list.size}")
        return list.size
    }

    fun closeOtherTabs() {
        val keep = activeTab ?: return
        if (tabs.size <= 1) return
        ArrayList(tabs).forEach { t ->
            if (t.id != keep.id) {
                if (!t.isHome && !t.isPrivate && t.url.startsWith("http")) {
                    closedTabs.add(0, ClosedTab(t.url, t.title.ifBlank { titleForUrl(t.url) }))
                    while (closedTabs.size > 10) closedTabs.removeAt(closedTabs.size - 1)
                }
                try {
                    t.session?.close()
                } catch (_: Throwable) {
                }
                tabs.remove(t)
            }
        }
        activeId = keep.id
        persistSession()
        tip("Other tabs closed")
    }

    fun duplicateActiveTab(): Boolean {
        val t = activeTab ?: return false
        if (t.isHome) {
            tip("Open a page first")
            return false
        }
        newTab(t.url, private = t.isPrivate, activate = true)
        return true
    }

    fun closeActiveTab() {
        val t = activeTab ?: return
        if (t.isHome) {
            tip("This is the home tab")
            return
        }
        closeTab(t)
    }

    fun copyLink(url: String) {
        try {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("link", url))
            tip("Link copied")
        } catch (_: Throwable) {
            tip("Couldn't copy the link")
        }
    }

    fun shareLink(url: String) {
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
            }
            app.startActivity(Intent.createChooser(i, "Share link").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
            tip("Couldn't open share")
        }
    }

    fun goForward() {
        val tab = activeTab ?: return
        if (!tab.isHome) tab.session?.goForward()
    }

    fun reload() {
        val tab = activeTab ?: return
        if (!tab.isHome && tab.session != null) {
            tab.error = ""
            tab.loading = true
            tab.session?.reload()
        }
    }

    fun desktopFor(tab: TabState): Boolean =
        desktopDefault || store.isDesktopSite(hostOf(tab.url))

    fun toggleDesktop() {
        desktopDefault = !desktopDefault
        store.setDesktop(desktopDefault)
        val tab = activeTab
        val s = tab?.session
        if (s != null) {
            try {
                s.settings.setUserAgentMode(
                    if (desktopDefault) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                )
                s.settings.setViewportMode(
                    if (desktopDefault) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                )
                s.reload()
            } catch (_: Throwable) {
            }
        }
    }

    // ---- per-site desktop layout ----
    fun siteDesktopOn(host: String): Boolean = host.isNotBlank() && store.isDesktopSite(host)

    fun toggleSiteDesktop(host: String) {
        if (host.isBlank()) return
        val on = !store.isDesktopSite(host)
        store.setDesktopSite(host, on)
        val tab = activeTab
        if (tab != null && !tab.isHome && hostOf(tab.url) == host) {
            val s = tab.session
            if (s != null) {
                val desktop = on || desktopDefault
                try {
                    s.settings.setUserAgentMode(if (desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                    s.settings.setViewportMode(if (desktop) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                    s.reload()
                } catch (_: Throwable) {
                }
            }
        }
        tip(if (on) "Desktop layout on $host" else "Mobile layout on $host")
    }

    // ---- swipe from the edge: back / forward; pull down at the top: refresh ----
    fun handleTouch(ev: MotionEvent): Boolean {
        try {
            val dm = app.resources.displayMetrics
            val edge = 28f * dm.density
            val dist = 76f * dm.density
            val pullDist = 84f * dm.density
            val slop = 64f * dm.density
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    pullFired = false
                    scrollAtTop = false
                    val w = geckoView?.width?.takeIf { it > 0 } ?: dm.widthPixels
                    trackingSwipe = downX <= edge || downX >= w - edge
                    val tab = activeTab
                    if (!trackingSwipe && tab != null && !tab.isHome && tab.session != null) {
                        val b = tab.bridge
                        if (b != null) {
                            scope.launch {
                                try {
                                    val raw = b.call("scrollTop", timeoutMs = 700)
                                    val o = JSONObject(raw)
                                    if (o.optBoolean("ok", false)) scrollAtTop = o.optDouble("top", 999.0) <= 8.0
                                } catch (_: Throwable) {
                                }
                            }
                        }
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (trackingSwipe) {
                        if (abs(dy) < slop && abs(dx) > dist) {
                            trackingSwipe = false
                            val tab = activeTab
                            if (tab != null && !tab.isHome) {
                                if (dx > 0) {
                                    tab.session?.goBack()
                                    Log.i(TAG, "gecko: swipe back")
                                } else {
                                    tab.session?.goForward()
                                    Log.i(TAG, "gecko: swipe forward")
                                }
                            }
                        }
                    } else if (!pullFired && scrollAtTop && dy > pullDist && dy > abs(dx) * 1.4f) {
                        val h = geckoView?.height?.takeIf { it > 0 } ?: dm.heightPixels
                        val tab = activeTab
                        if (downY < h * 0.5f && tab != null && !tab.isHome && !tab.loading && !store.isPullBlocked(hostOf(tab.url))) {
                            pullFired = true
                            Log.i(TAG, "gecko: pull to refresh ${tab.url}")
                            reload()
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    trackingSwipe = false
                    pullFired = false
                }
            }
        } catch (_: Throwable) {
        }
        return false
    }

    // ---- home shortcuts ----
    fun addShortcut(label: String, url: String): Boolean = store.addShortcut(label, url)
    fun updateShortcut(index: Int, label: String, url: String): Boolean = store.updateShortcut(index, label, url)
    fun removeShortcut(index: Int) = store.removeShortcut(index)
    fun moveShortcut(index: Int, dir: Int) = store.moveShortcut(index, dir)
    fun resetShortcuts() = store.resetShortcuts()
    fun pinCurrentToHome(): Boolean {
        val tab = activeTab ?: return false
        if (tab.isHome || !tab.url.startsWith("http")) {
            tip("Open a page first")
            return false
        }
        if (store.shortcuts.any { it.url == tab.url }) {
            tip("Already on home")
            return false
        }
        val ok = store.addShortcut(tab.title.ifBlank { titleForUrl(tab.url) }, tab.url)
        if (ok) tip("Pinned to home") else tip("Home is full - remove a shortcut first")
        return ok
    }

    fun setPrivateLock(on: Boolean) = store.updatePrivateLock(on)

    fun toggleForceDark() {
        forceDarkOn = !forceDarkOn
        store.setForceDark(forceDarkOn)
        applyForceDarkToActive()
    }

    fun siteForceDarkOn(host: String): Boolean = store.siteForceDark(host, forceDarkOn)

    fun toggleSiteDark(host: String) {
        if (host.isBlank()) return
        val next = !siteForceDarkOn(host)
        store.setSiteForceDark(host, next)
        applyForceDarkToActive()
        tip(if (next) "Dark pages on $host" else "Normal colours on $host")
    }

    fun toggleSitePull(host: String) {
        if (host.isBlank()) return
        val nowBlocked = !store.isPullBlocked(host)
        store.setPullBlocked(host, nowBlocked)
        tip(if (nowBlocked) "Pull to refresh off on $host" else "Pull to refresh on on $host")
        Log.i(TAG, "pull to refresh site host=$host disabled=$nowBlocked")
    }

    fun setSitePermission(host: String, permission: String, allowed: Boolean) {
        store.setSitePermission(host, permission, allowed)
        Log.i(TAG, "permission set host=$host perm=$permission allowed=$allowed")
    }

    fun saveHomepage(raw: String) {
        store.updateHomepageUrl(raw)
        tip(if (store.homepageUrl.isBlank()) "Homepage cleared" else "Homepage saved")
        Log.i(TAG, "homepage url=${store.homepageUrl}")
    }

    fun toggleTabMute(tab: TabState) {
        tab.muted = !tab.muted
        Log.i(TAG, "tab mute on=${tab.muted}")
        scope.launch {
            try { tab.bridge?.call("mute", if (tab.muted) "on" else "off", timeoutMs = 1500) } catch (_: Throwable) {}
        }
        tip(if (tab.muted) "Tab muted" else "Tab unmuted")
    }

    fun addToHomeScreen() {
        val tab = activeTab
        val url = if (tab != null && !tab.isHome && tab.url.startsWith("http")) tab.url else store.homepageUrl
        if (!url.startsWith("http")) {
            tip("Open a page first")
            return
        }
        val title = (if (tab != null && !tab.isHome) tab.title else "").ifBlank { titleForUrl(url) }.take(40)
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.setClassName(app.packageName, "com.ace.aurora.MainActivity")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val icon = androidx.core.graphics.drawable.IconCompat.createWithResource(app, app.applicationInfo.icon)
            val sc = androidx.core.content.pm.ShortcutInfoCompat.Builder(app, "aurora-site-" + url.hashCode())
                .setShortLabel(title)
                .setIcon(icon)
                .setIntent(intent)
                .build()
            val supported = androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(app)
            if (supported) {
                androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(app, sc, null)
                tip("Shortcut added to Home")
            } else {
                tip("This launcher doesn't add Home shortcuts")
            }
            Log.i(TAG, "add to home url=$url supported=$supported")
        } catch (e: Throwable) {
            tip("Couldn't add the shortcut")
            Log.i(TAG, "add to home failed ${e.message}")
        }
    }

    private fun applyForceDarkToActive() {
        val tab = activeTab ?: return
        if (tab.isHome || tab.session == null) return
        val on = siteForceDarkOn(hostOf(tab.url))
        scope.launch {
            tab.bridge?.call("forceDark", if (on) "on" else "off", 3000)
        }
    }

    fun moveTab(tab: TabState, dir: Int) {
        val idx = tabs.indexOf(tab)
        if (idx < 0) return
        val to = idx + dir
        if (to < 0 || to >= tabs.size) return
        tabs.removeAt(idx)
        tabs.add(to, tab)
        persistSession()
    }

    fun setBlockAds(on: Boolean) {
        blockAdsOn = on
        store.setBlockAds(on)
        applySiteAds()
    }

    // ---- per-site ad-block pause ----
    fun hostOf(url: String): String {
        return try {
            val h = Uri.parse(url).host ?: return ""
            h.removePrefix("www.")
        } catch (_: Throwable) {
            ""
        }
    }

    fun siteAdsBlocked(host: String): Boolean = blockAdsOn && host.isNotBlank() && !store.isSiteAllowed(host)

    fun toggleSiteAds(host: String) {
        if (host.isBlank()) return
        val wasBlocked = !store.isSiteAllowed(host)
        store.setSiteAllowed(host, wasBlocked)
        applySiteAds()
        tip(if (wasBlocked) "Ads allowed on $host" else "Ads blocked on $host")
    }

    private fun applySiteAds() {
        adsPort?.let { p ->
            try {
                val m = JSONObject()
                m.put("op", "ads")
                m.put("on", blockAdsOn)
                val allow = JSONArray()
                store.allowedSites.forEach { allow.put(it) }
                m.put("allow", allow)
                p.postMessage(m)
            } catch (_: Throwable) {
            }
        }
        tabs.forEach { t ->
            val s = t.session
            val host = hostOf(t.url)
            val block = blockAdsOn && !store.isSiteAllowed(host)
            if (s != null) {
                try {
                    s.settings.setUseTrackingProtection(block)
                } catch (_: Throwable) {
                }
            }
            t.bridge?.let { b ->
                scope.launch {
                    b.call("adsState", if (blockAdsOn) "on" else "off", 1500)
                    b.call("adsSite", (if (block) "on" else "off") + "|" + host, 1500)
                }
            }
        }
    }

    // ---- clear on exit / do not track / page zoom / hide element ----
    fun toggleClearOnExit() {
        store.updateClearOnExit(!store.clearOnExit)
        tip(if (store.clearOnExit) "Clear on exit on" else "Clear on exit off")
        Log.i(TAG, if (store.clearOnExit) "clear on exit on" else "clear on exit off")
    }

    fun toggleSendDnt() {
        store.updateSendDnt(!store.sendDnt)
        applyDnt()
        tip(if (store.sendDnt) "Do Not Track on" else "Do Not Track off")
        Log.i(TAG, if (store.sendDnt) "dnt on" else "dnt off")
    }

    private fun applyDnt() {
        adsPort?.let { p ->
            try {
                val m = JSONObject()
                m.put("op", "dnt")
                m.put("on", store.sendDnt)
                p.postMessage(m)
            } catch (_: Throwable) {
            }
        }
    }

    fun zoomIn() {
        store.updatePageZoom(store.pageZoom + 25)
        applyZoomToActive()
        tip("Zoom ${store.pageZoom}%")
        Log.i(TAG, "zoom ${store.pageZoom}")
    }

    fun zoomOut() {
        store.updatePageZoom(store.pageZoom - 25)
        applyZoomToActive()
        tip("Zoom ${store.pageZoom}%")
        Log.i(TAG, "zoom ${store.pageZoom}")
    }

    private fun applyZoomToActive() {
        val tab = activeTab ?: return
        if (tab.isHome || tab.session == null) return
        val pct = store.pageZoom
        scope.launch { tab.bridge?.call("zoom", pct.toString(), 2000) }
    }

    fun hiddenCount(host: String): Int = store.hiddenCountFor(host)

    fun startHideElement() {
        val tab = activeTab
        if (tab == null || tab.isHome || tab.session == null) {
            tip("Open a page first")
            return
        }
        scope.launch {
            val r = tab.bridge?.call("pickElement", "", 3000)
            if (r != null && r.contains("\"picking\":true")) {
                tip("Tap the element to hide")
                Log.i(TAG, "hide element: picker started")
            } else {
                tip("Couldn't start the element picker")
            }
        }
    }

    fun clearHiddenOn(host: String) {
        if (host.isBlank()) return
        store.clearHidden(host)
        val tab = activeTab
        if (tab != null && !tab.isHome && tab.session != null) {
            scope.launch { tab.bridge?.call("hideEls", "[]", 1500) }
        }
        tip("Hidden elements shown again on $host")
        Log.i(TAG, "hidden cleared host=$host")
    }

    private fun handlePageEvent(tab: TabState, obj: JSONObject) {
        when (obj.optString("type", "")) {
            "picked" -> {
                val host = hostOf(tab.url).ifBlank { obj.optString("host", "") }
                val sel = obj.optString("selector", "")
                if (host.isBlank() || sel.isBlank()) return
                store.addHidden(host, sel)
                val arr = JSONArray()
                store.hiddenFor(host).forEach { arr.put(it) }
                scope.launch { tab.bridge?.call("hideEls", arr.toString(), 1500) }
                tip("Element hidden on $host")
                Log.i(TAG, "hidden element host=$host sel=$sel")
            }
            "cancelled" -> {
                tip("Hide element cancelled")
                Log.i(TAG, "hide element: cancelled")
            }
        }
    }

    // ---- address bar suggestions ----
    fun suggestions(query: String): List<Suggestion> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<Suggestion>()
        for (b in store.bookmarks) {
            if (b.url.lowercase().contains(q) || b.title.lowercase().contains(q)) out.add(Suggestion(b.title.ifBlank { b.url }, b.url))
        }
        for (h in store.history) {
            if (out.any { it.url == h.url }) continue
            if (h.url.lowercase().contains(q) || h.title.lowercase().contains(q)) out.add(Suggestion(h.title.ifBlank { h.url }, h.url))
        }
        return out.take(6)
    }

    // ---- backup ----
    suspend fun exportBackup(): String {
        val json = store.backupJson()
        store.saveInternalBackup(json)
        return try {
            val stamp = android.text.format.DateFormat.format("yyyyMMdd-HHmmss", System.currentTimeMillis()).toString()
            val name = "aurora-backup-$stamp.json"
            val bytes = json.toByteArray(Charsets.UTF_8)
            val saved = withContext(Dispatchers.IO) {
                Downloads.saveStream(app, name, "application/json", bytes.inputStream()) { _, _ -> }
            }
            "Backup saved to ${saved.path}"
        } catch (e: Throwable) {
            "Backup failed: ${e.message}"
        }
    }

    suspend fun exportBookmarksHtml(): String {
        val list = ArrayList(store.bookmarks)
        val sb = StringBuilder()
        sb.append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        sb.append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        sb.append("<TITLE>Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
        for (b in list) {
            val t = b.title.ifBlank { b.url }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            val u = b.url.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            sb.append("    <DT><A HREF=\"$u\" ADD_DATE=\"${b.time / 1000}\">$t</A>\n")
        }
        sb.append("</DL><p>\n")
        return try {
            val bytes = sb.toString().toByteArray(Charsets.UTF_8)
            val saved = withContext(Dispatchers.IO) {
                Downloads.saveStream(app, "bookmarks.html", "text/html", ByteArrayInputStream(bytes)) { _, _ -> }
            }
            val e = DownloadEntry(
                UUID.randomUUID().toString(), "bookmarks.html", "aurora://bookmarks", "text/html",
                saved.uriString, saved.path, System.currentTimeMillis(), saved.size, "done"
            )
            e.progress = 1f
            store.addDownload(e)
            "Exported ${list.size} bookmarks to ${saved.path}"
        } catch (e: Throwable) {
            "Export failed: ${e.message}"
        }
    }

    suspend fun exportHistoryHtml(): String {
        val list = ArrayList(store.history)
        val sb = StringBuilder()
        sb.append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        sb.append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        sb.append("<TITLE>History</TITLE>\n<H1>History</H1>\n<DL><p>\n")
        for (h in list) {
            val t = h.title.ifBlank { h.url }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            val u = h.url.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            sb.append("    <DT><A HREF=\"$u\" ADD_DATE=\"${h.time / 1000}\">$t</A>\n")
        }
        sb.append("</DL><p>\n")
        return try {
            val bytes = sb.toString().toByteArray(Charsets.UTF_8)
            val saved = withContext(Dispatchers.IO) {
                Downloads.saveStream(app, "history.html", "text/html", ByteArrayInputStream(bytes)) { _, _ -> }
            }
            val e = DownloadEntry(
                UUID.randomUUID().toString(), "history.html", "aurora://history", "text/html",
                saved.uriString, saved.path, System.currentTimeMillis(), saved.size, "done"
            )
            e.progress = 1f
            store.addDownload(e)
            "Exported ${list.size} history pages to ${saved.path}"
        } catch (e: Throwable) {
            "Export failed: ${e.message}"
        }
    }

    suspend fun exportReadingHtml(): String {
        val list = ArrayList(store.readingList)
        val sb = StringBuilder()
        sb.append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        sb.append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        sb.append("<TITLE>Reading list</TITLE>\n<H1>Reading list</H1>\n<DL><p>\n")
        for (r in list) {
            val t = r.title.ifBlank { r.url }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            val u = r.url.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            sb.append("    <DT><A HREF=\"$u\" ADD_DATE=\"${r.time / 1000}\">$t</A>\n")
        }
        sb.append("</DL><p>\n")
        return try {
            val bytes = sb.toString().toByteArray(Charsets.UTF_8)
            val saved = withContext(Dispatchers.IO) {
                Downloads.saveStream(app, "reading.html", "text/html", ByteArrayInputStream(bytes)) { _, _ -> }
            }
            val e = DownloadEntry(
                UUID.randomUUID().toString(), "reading.html", "aurora://reading", "text/html",
                saved.uriString, saved.path, System.currentTimeMillis(), saved.size, "done"
            )
            e.progress = 1f
            store.addDownload(e)
            "Exported ${list.size} reading list pages to ${saved.path}"
        } catch (e: Throwable) {
            "Export failed: ${e.message}"
        }
    }

    fun setSearchEngine(id: String) {
        store.updateSearchEngine(id)
        tip("Search engine: " + store.engineLabel(id))
    }

    fun addCustomEngine(name: String, url: String): Boolean {
        val ok = store.addCustomEngine(name, url)
        tip(if (ok) "Search engine added" else "Add a name and a link with %s")
        return ok
    }

    fun removeCustomEngine(name: String) {
        store.removeCustomEngine(name)
        tip("Search engine removed")
    }

    fun hasBackup(): Boolean = store.readInternalBackup() != null

    fun restoreBackup(): String {
        val text = store.readInternalBackup() ?: return "No backup yet - export one first"
        val msg = store.restoreBackupJson(text)
        blockAdsOn = store.blockAds
        forceDarkOn = store.forceDark
        desktopDefault = store.desktop
        applySiteAds()
        return msg
    }

    // ---- import from Chrome ----
    suspend fun importFromChromeRoot(): String {
        val res = withContext(Dispatchers.IO) { ChromeImport.readFromRoot(app) }
        if (!res.ok) return res.message
        val counts = store.mergeImported(res.bookmarks, res.history)
        if (counts.total == 0 && counts.skipped == 0) return "Chrome had no bookmarks or history to import"
        val msg = counts.summary("Chrome")
        store.setLastImport(msg)
        return msg
    }

    suspend fun importFromFile(uri: android.net.Uri): String {
        val text = withContext(Dispatchers.IO) {
            try {
                app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (_: Throwable) {
                ""
            }
        }
        if (text.isBlank()) return "Could not read that file"
        val t = text.trim()
        var bookmarks: List<Bookmark> = emptyList()
        var history: List<HistoryEntry> = emptyList()
        var source = "file"
        if (t.startsWith("{")) {
            if (t.contains("Browser History")) {
                history = ChromeImport.parseTakeoutHistoryJson(t)
                source = "History.json"
            } else {
                bookmarks = ChromeImport.parseChromeBookmarksJson(t)
                source = "Chrome bookmarks"
            }
        } else {
            val looksHistory = t.contains("<TITLE>History</TITLE>", ignoreCase = true) ||
                t.contains("<H1>History</H1>", ignoreCase = true)
            if (looksHistory) {
                history = ChromeImport.parseHistoryHtml(t)
                source = "history.html"
            } else {
                bookmarks = ChromeImport.parseBookmarksHtml(t)
                source = "bookmarks.html"
            }
        }
        if (bookmarks.isEmpty() && history.isEmpty()) {
            return if (source == "History.json" || source == "history.html") "No history found in that file"
            else if (source == "Chrome bookmarks") "No bookmarks found in that file"
            else "No bookmarks found in that file (is it a bookmarks.html export?)"
        }
        val counts = store.mergeImported(bookmarks, history)
        val msg = counts.summary(source)
        store.setLastImport(msg)
        return msg
    }

    // ---- bookmarks / history ----
    fun toggleBookmark(): Boolean {
        val tab = activeTab ?: return false
        if (tab.isHome || tab.url.isBlank()) {
            tip("Open a page first")
            return false
        }
        val added = store.toggleBookmark(tab.url, tab.title.ifBlank { titleForUrl(tab.url) })
        tip(if (added) "Bookmarked" else "Bookmark removed")
        return added
    }

    fun isBookmarked(): Boolean {
        val tab = activeTab ?: return false
        return !tab.isHome && tab.url.isNotBlank() && store.isBookmarked(tab.url)
    }

    fun removeBookmark(url: String) = store.removeBookmark(url)

    fun addBookmark(title: String, url: String, folder: String = ""): Boolean {
        val ok = store.addBookmarkManual(title, url, folder)
        tip(if (ok) "Bookmark saved" else "Enter a link first")
        return ok
    }

    fun bookmarkAllTabs(): Int {
        var added = 0
        ArrayList(tabs).forEach { t ->
            if (t.isHome || t.isPrivate || !t.url.startsWith("http")) return@forEach
            if (store.isBookmarked(t.url)) return@forEach
            if (store.addBookmarkManual(t.title.ifBlank { titleForUrl(t.url) }, t.url)) added++
        }
        tip(if (added > 0) "Bookmarked $added " + (if (added == 1) "tab" else "tabs") else "All tabs already bookmarked")
        return added
    }

    fun editBookmark(oldUrl: String, title: String, url: String, folder: String = ""): Boolean {
        val ok = store.updateBookmark(oldUrl, title, url, folder)
        tip(if (ok) "Bookmark updated" else "Bookmark not found")
        return ok
    }

    fun removeHistoryEntry(url: String) = store.removeHistory(url)
    fun clearHistory() = store.clearHistory()

    fun clearHistoryLastHour() {
        store.clearHistorySince(System.currentTimeMillis() - 3600_000L)
        tip("Cleared history from the last hour")
    }

    fun clearHistoryToday() {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        store.clearHistorySince(cal.timeInMillis)
        tip("Cleared today's history")
    }

    fun clearFinishedDownloads() = store.clearFinishedDownloads()

    // ---- reading list ----
    fun toggleReadingList(): Boolean {
        val tab = activeTab ?: return false
        if (tab.isHome || !tab.url.startsWith("http")) {
            tip("Open a page first")
            return false
        }
        val added = store.toggleReading(tab.url, tab.title.ifBlank { titleForUrl(tab.url) })
        tip(if (added) "Saved to reading list" else "Removed from reading list")
        return added
    }

    fun removeReading(url: String) = store.removeReading(url)

    fun addReadingFromLink(url: String, label: String): Boolean {
        if (!url.startsWith("http")) {
            tip("Can't save that link")
            return false
        }
        val title = label.trim().ifBlank { titleForUrl(url) }
        val added = store.toggleReading(url, title)
        tip(if (added) "Saved to reading list" else "Removed from reading list")
        return added
    }

    fun bookmarkFromLink(url: String, label: String): Boolean {
        if (!url.startsWith("http")) {
            tip("Can't bookmark that link")
            return false
        }
        val title = label.trim().ifBlank { titleForUrl(url) }
        val added = store.toggleBookmark(url, title)
        tip(if (added) "Bookmarked" else "Bookmark removed")
        return added
    }

    fun copyCurrentLink(): Boolean {
        val tab = activeTab ?: return false
        if (tab.isHome || !tab.url.startsWith("http")) {
            tip("Open a page first")
            return false
        }
        copyLink(tab.url)
        return true
    }

    fun isCurrentBookFile(): Boolean {
        val tab = activeTab ?: return false
        return !tab.isHome && isBookFile(tab.url)
    }

    // ---- downloads ----
    private fun startDownload(tab: TabState, response: WebResponse) {
        val url = response.uri
        val body = response.body
        if (body == null) {
            // blob: links, data: links and redirected cookie-protected files come from the page's own session
            downloadLink(url)
            return
        }
        val disp = headerOf(response, "content-disposition")
        val ctype = headerOf(response, "content-type") ?: ""
        var name = parseDispositionName(disp) ?: nameFromUrl(url) ?: ("download_" + System.currentTimeMillis())
        name = sanitizeFileName(name)
        if (!name.contains('.')) {
            val ext = Downloads.extForMime(ctype) ?: Downloads.extForMime(mimeFromUrl(url))
            if (ext != null) name = sanitizeFileName("$name.$ext")
        }
        val mime = Downloads.mimeFor(name, ctype)
        val len = headerOf(response, "content-length")?.trim()?.toLongOrNull() ?: -1L
        val entry = DownloadEntry(
            id = UUID.randomUUID().toString(),
            name = name,
            url = url,
            mime = mime,
            uriString = "",
            path = "Downloads/Aurora/$name",
            time = System.currentTimeMillis(),
            totalBytes = len,
            status = "downloading"
        )
        store.addDownload(entry)
        val gate = PauseGate()
        downloadGates[entry.id] = gate
        val nid = entry.id.hashCode()
        tip("Downloading $name")
        DownloadNotify.progress(app, nid, name, -1)
        scope.launch {
            try {
                var lastNotify = 0L
                val saved = withContext(Dispatchers.IO) {
                    Downloads.saveStream(app, name, mime, body, gate) { done, total ->
                        if (total > 0) entry.total = total
                        entry.progress = if (entry.total > 0) (done.toFloat() / entry.total).coerceIn(0f, 1f) else 0f
                        val now = System.currentTimeMillis()
                        trackProgress(entry, done, now)
                        if (now - lastNotify > 600L) {
                            lastNotify = now
                            val pct = if (entry.total > 0) (entry.progress * 100).toInt() else -1
                            DownloadNotify.progress(app, nid, name, pct)
                        }
                    }
                }
                entry.uriString = saved.uriString
                entry.path = saved.path
                if (saved.size > 0) entry.total = saved.size
                entry.progress = 1f
                entry.speed = 0f
                entry.etaSec = 0L
                entry.status = "done"
                downloadGates.remove(entry.id)
                dlSamples.remove(entry.id)
                store.updateDownload(entry)
                DownloadNotify.done(app, nid, name, saved.path, saved.uriString, mime)
                Log.i(TAG, "download done name=$name size=${saved.size} mime=$mime uri=${saved.uriString}")
                tip("Saved to ${saved.path}")
            } catch (e: Throwable) {
                entry.status = "failed"
                downloadGates.remove(entry.id)
                dlSamples.remove(entry.id)
                store.updateDownload(entry)
                DownloadNotify.failed(app, nid, name)
                tip("Download failed: $name")
                Log.i(TAG, "gecko: download failed ${e.message}")
            }
        }
    }

    fun openDownload(e: DownloadEntry) {
        if (e.status == "downloading") {
            tip("Still downloading")
            return
        }
        if (e.status != "done" || e.uriString.isBlank()) {
            tip("Saved at ${e.path}")
            return
        }
        val err = Downloads.open(app, e.uriString, e.mime, e.name)
        if (err != null) tip(err)
    }

    fun shareDownload(e: DownloadEntry) {
        if (e.status != "done" || e.uriString.isBlank()) {
            tip("File isn't saved yet")
            return
        }
        if (!Downloads.share(app, e.uriString, e.mime, e.name)) tip("Couldn't share the file")
    }

    fun deleteDownloadFile(e: DownloadEntry) {
        try {
            if (e.uriString.startsWith("content:")) {
                app.contentResolver.delete(Uri.parse(e.uriString), null, null)
            } else if (e.uriString.startsWith("file:")) {
                val f = File(Uri.parse(e.uriString).path ?: "")
                if (f.exists()) f.delete()
            }
        } catch (_: Throwable) {
        }
        store.removeDownload(e)
        tip("File deleted")
    }

    fun retryDownload(e: DownloadEntry) {
        if (e.url.isBlank()) {
            tip("No link saved for this file")
            return
        }
        store.removeDownload(e)
        downloadLink(e.url)
    }

    fun pauseDownload(e: DownloadEntry) {
        if (e.status != "downloading") return
        val gate = downloadGates[e.id]
        if (gate != null) gate.paused = true
        e.status = "paused"
        e.speed = 0f
        e.etaSec = -1L
        store.updateDownload(e)
        tip("Paused ${e.name}")
        Log.i(TAG, "download paused name=${e.name}")
    }

    fun resumeDownload(e: DownloadEntry) {
        if (e.status != "paused") return
        val gate = downloadGates[e.id]
        if (gate == null) {
            store.removeDownload(e)
            downloadLink(e.url)
            return
        }
        gate.paused = false
        e.status = "downloading"
        store.updateDownload(e)
        tip("Resumed ${e.name}")
        Log.i(TAG, "download resumed name=${e.name}")
    }

    private fun trackProgress(entry: DownloadEntry, done: Long, now: Long) {
        val prev = dlSamples[entry.id]
        if (prev == null) {
            dlSamples[entry.id] = Pair(now, done)
            return
        }
        val dt = now - prev.first
        if (dt < 400L) return
        val db = (done - prev.second).coerceAtLeast(0L)
        val inst = (db.toFloat() * 1000f / dt).coerceAtLeast(0f)
        entry.speed = if (entry.speed > 0f) entry.speed * 0.45f + inst * 0.55f else inst
        dlSamples[entry.id] = Pair(now, done)
        entry.etaSec = if (entry.total > 0 && entry.speed > 1f) (((entry.total - done).coerceAtLeast(0L)) / entry.speed).toLong() else -1L
    }

    fun saveImageLink(rawUrl: String) {
        Log.i(TAG, "save image link $rawUrl")
        downloadLink(rawUrl)
    }

    private class PreparedDownload(val name: String, val mime: String, val bytes: ByteArray)

    /** Downloads a link or image straight into Downloads/Aurora with our own progress entry and notification. */
    fun downloadLink(rawUrl: String) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://") && !url.startsWith("blob:") && !url.startsWith("data:")) {
            tip("Can't download that link")
            return
        }
        scope.launch {
            var openConn: HttpURLConnection? = null
            try {
                // 1) data: URLs decode right here
                if (url.startsWith("data:")) {
                    val pre = decodeDataUrl(url)
                    if (pre == null) { tip("Download failed"); return@launch }
                    saveDownloadBytes(url, pre.name, pre.mime, pre.bytes)
                    return@launch
                }
                // 2) blob: and page links are fetched inside the active tab, so cookies and the page user agent go along
                val tab = activeTab
                if (tab != null && !tab.isHome && tab.bridge != null) {
                    val raw = try { tab.bridge?.call("fetchFile", url, 60000L) } catch (_: Throwable) { null }
                    if (raw != null && raw.isNotBlank() && raw != "null") {
                        val pre = parsePageFetch(raw, url)
                        if (pre != null) {
                            saveDownloadBytes(url, pre.name, pre.mime, pre.bytes)
                            return@launch
                        }
                    }
                }
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    tip("Couldn't download that link")
                    return@launch
                }
                // 3) plain connection with the page user agent and referer, following redirects
                var current = url
                var redirects = 0
                var finalConn: HttpURLConnection? = null
                val ua = pageUserAgent()
                val ref = activeTab?.url ?: ""
                while (true) {
                    val candidate = (URL(current).openConnection() as HttpURLConnection)
                    openConn = candidate
                    candidate.connectTimeout = 15000
                    candidate.readTimeout = 30000
                    candidate.instanceFollowRedirects = false
                    candidate.setRequestProperty("User-Agent", ua)
                    if (ref.startsWith("http")) candidate.setRequestProperty("Referer", ref)
                    val code = withContext(Dispatchers.IO) { candidate.responseCode }
                    if (code in 300..399 && redirects < 5) {
                        val loc = candidate.getHeaderField("Location")
                        candidate.disconnect()
                        openConn = null
                        if (loc.isNullOrBlank()) break
                        current = URL(URL(current), loc).toString()
                        redirects += 1
                        continue
                    }
                    finalConn = candidate
                    break
                }
                val c = finalConn ?: throw IllegalStateException("no connection")
                val code = c.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val ctype = (c.contentType ?: "").substringBefore(';').trim()
                val disp = c.getHeaderField("Content-Disposition")
                var name = parseDispositionName(disp) ?: nameFromUrl(current) ?: nameFromUrl(url) ?: ("download_" + System.currentTimeMillis())
                if (name.isBlank()) name = "download_" + System.currentTimeMillis()
                name = sanitizeFileName(name)
                if (!name.contains('.')) {
                    val ext = Downloads.extForMime(ctype) ?: Downloads.extForMime(mimeFromUrl(url))
                    if (ext != null) name = sanitizeFileName("$name.$ext")
                }
                val mime = Downloads.mimeFor(name, ctype)
                val len = c.contentLengthLong
                val entry = DownloadEntry(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    url = url,
                    mime = mime,
                    uriString = "",
                    path = "Downloads/Aurora/$name",
                    time = System.currentTimeMillis(),
                    totalBytes = if (len > 0) len else -1L,
                    status = "downloading"
                )
                store.addDownload(entry)
                val gate = PauseGate()
                downloadGates[entry.id] = gate
                val nid = entry.id.hashCode()
                DownloadNotify.progress(app, nid, name, -1)
                tip("Downloading $name")
                val input = withContext(Dispatchers.IO) { c.inputStream }
                var lastNotify = 0L
                val saved = withContext(Dispatchers.IO) {
                    Downloads.saveStream(app, name, mime, input, gate) { done, total ->
                        if (total > 0) entry.total = total
                        entry.progress = if (entry.total > 0) (done.toFloat() / entry.total).coerceIn(0f, 1f) else 0f
                        val now = System.currentTimeMillis()
                        trackProgress(entry, done, now)
                        if (now - lastNotify > 600L) {
                            lastNotify = now
                            val pct = if (entry.total > 0) (entry.progress * 100).toInt() else -1
                            DownloadNotify.progress(app, nid, name, pct)
                        }
                    }
                }
                entry.uriString = saved.uriString
                entry.path = saved.path
                if (saved.size > 0) entry.total = saved.size
                entry.progress = 1f
                entry.speed = 0f
                entry.etaSec = 0L
                entry.status = "done"
                downloadGates.remove(entry.id)
                dlSamples.remove(entry.id)
                store.updateDownload(entry)
                DownloadNotify.done(app, nid, name, saved.path, saved.uriString, mime)
                tip("Saved to ${saved.path}")
            } catch (e: Throwable) {
                tip("Download failed")
                Log.i(TAG, "download failed url=$url err=${e.message}")
            } finally {
                try { openConn?.disconnect() } catch (_: Throwable) {}
            }
        }
    }

    private fun decodeDataUrl(url: String): PreparedDownload? {
        return try {
            val comma = url.indexOf(',')
            if (comma < 0) return null
            val meta = url.substring(5, comma)
            val payload = url.substring(comma + 1)
            val declared = meta.substringBefore(';').ifBlank { "text/plain" }
            val bytes = if (meta.contains(";base64", true)) {
                android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
            } else {
                URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
            if (bytes.isEmpty()) return null
            val ext = Downloads.extForMime(declared) ?: "bin"
            val name = sanitizeFileName("download-" + System.currentTimeMillis() + "." + ext)
            PreparedDownload(name, Downloads.mimeFor(name, declared), bytes)
        } catch (_: Throwable) {
            null
        }
    }

    private fun parsePageFetch(raw: String, url: String): PreparedDownload? {
        return try {
            val o = JSONObject(raw)
            if (!o.optBoolean("ok", false)) return null
            val b64 = o.optString("b64", "")
            if (b64.isBlank()) return null
            val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val finalUrl = o.optString("finalUrl", url)
            val cd = o.optString("cd", "")
            var name = parseDispositionName(cd) ?: nameFromUrl(finalUrl) ?: nameFromUrl(url) ?: ("download-" + System.currentTimeMillis())
            name = sanitizeFileName(name)
            if (!name.contains('.')) {
                val ext = Downloads.extForMime(o.optString("mime", "")) ?: "bin"
                name = sanitizeFileName("$name.$ext")
            }
            val mime = Downloads.mimeFor(name, o.optString("mime", ""))
            PreparedDownload(name, mime, bytes)
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun saveDownloadBytes(url: String, name: String, mime: String, bytes: ByteArray) {
        val entry = DownloadEntry(
            id = UUID.randomUUID().toString(),
            name = name,
            url = url,
            mime = mime,
            uriString = "",
            path = "Downloads/Aurora/$name",
            time = System.currentTimeMillis(),
            totalBytes = bytes.size.toLong(),
            status = "downloading"
        )
        store.addDownload(entry)
        val nid = entry.id.hashCode()
        DownloadNotify.progress(app, nid, name, -1)
        tip("Downloading $name")
        try {
            val saved = withContext(Dispatchers.IO) {
                Downloads.saveStream(app, name, mime, ByteArrayInputStream(bytes)) { done, total ->
                    if (total > 0) entry.total = total
                    entry.progress = if (entry.total > 0) (done.toFloat() / entry.total).coerceIn(0f, 1f) else 0f
                }
            }
            entry.uriString = saved.uriString
            entry.path = saved.path
            if (saved.size > 0) entry.total = saved.size
            entry.progress = 1f
            entry.status = "done"
            store.updateDownload(entry)
            DownloadNotify.done(app, nid, name, saved.path, saved.uriString, mime)
            tip("Saved to ${saved.path}")
        } catch (e: Throwable) {
            entry.status = "failed"
            store.updateDownload(entry)
            DownloadNotify.failed(app, nid, name)
            tip("Download failed")
        }
    }

    private suspend fun pageUserAgent(): String {
        val tab = activeTab
        if (tab != null && !tab.isHome && tab.bridge != null) {
            try {
                val raw = withTimeoutOrNull(800) { tab.bridge?.call("userAgent", "", 800L) }
                if (raw != null && raw.isNotBlank() && raw != "null") {
                    val o = JSONObject(raw)
                    val ua = o.optString("ua", "")
                    if (ua.isNotBlank()) return ua
                }
            } catch (_: Throwable) {
            }
        }
        return "Mozilla/5.0 (Android 14; Mobile; rv:137.0) Gecko/137.0 Firefox/137.0"
    }

    // ---- page tools ----
    suspend fun detectVideos(): DetectState {
        val out = DetectState()
        val tab = activeTab
        if (tab == null || tab.isHome || tab.session == null) {
            out.scanned = true
            out.error = "Open a page first, then scan it"
            return out
        }
        out.pageUrl = tab.url
        out.pageTitle = tab.title
        val ytId = youtubeVideoId(tab.url)
        val list = ArrayList<VideoItem>()
        fun readRaw(raw: String?) {
            if (raw.isNullOrBlank() || raw == "null") return
            try {
                val o = JSONObject(raw)
                if (!o.optBoolean("ok", false)) {
                    if (out.error.isBlank()) out.error = o.optString("error", "Scan failed")
                    return
                }
                val arr = o.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val it = arr.optJSONObject(i) ?: continue
                    val u = it.optString("url", "")
                    if (u.isBlank()) continue
                    if (list.any { x -> x.url == u }) continue
                    list.add(VideoItem(u, it.optString("kind", "video"), it.optString("title", ""), it.optString("meta", "")))
                }
                out.pageTitle = o.optString("pageTitle", tab.title)
                out.pageUrl = o.optString("url", tab.url)
            } catch (e: Exception) {
                if (out.error.isBlank()) out.error = "Scan failed: ${e.message}"
            }
        }
        // On a YouTube watch page we already know the video, so don't sit waiting long on the page scanner.
        val firstRaw = try {
            tab.bridge?.call("detect", timeoutMs = if (ytId != null) 3000L else 9000L, waitPortMs = if (ytId != null) 900L else 8000L)
        } catch (_: Throwable) {
            null
        } ?: "null"
        readRaw(firstRaw)
        // Single-page apps (YouTube, X, TikTok) often fill in the video just after the page stops loading.
        if (list.isEmpty() && ytId == null && (tab.loading || tab.progress < 100)) {
            delay(2000)
            val again = try {
                tab.bridge?.call("detect", timeoutMs = 9000)
            } catch (_: Throwable) {
                null
            } ?: "null"
            readRaw(again)
        }
        if (ytId != null) {
            val watch = "https://www.youtube.com/watch?v=$ytId"
            val have = list.any { it.url == watch || (youtubeVideoId(it.url) == ytId && it.kind == "video") }
            if (!have) {
                val cleanTitle = tab.title.trim().removeSuffix(" - YouTube").trim().ifBlank { "YouTube video $ytId" }
                list.add(0, VideoItem(watch, "video", cleanTitle, "YouTube"))
            }
        }
        out.scanned = true
        if (list.isEmpty() && (firstRaw == "null" || firstRaw.isBlank()) && out.error.isBlank()) {
            out.error = "The page scanner didn't answer. Try again once the page loads."
        }
        out.items = list
        Log.i(TAG, "gecko: detect found ${list.size} on ${out.pageUrl}")
        return out
    }

    suspend fun readerMode(): ReaderArticle? {
        val tab = activeTab ?: return null
        if (tab.isHome || tab.session == null) return null
        val raw = tab.bridge?.call("reader", timeoutMs = 7000) ?: return null
        return try {
            val o = JSONObject(raw)
            if (!o.optBoolean("ok", false)) null
            else ReaderArticle(
                o.optString("title", tab.title),
                o.optString("site", ""),
                o.optString("byline", ""),
                o.optString("text", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun savePdf(): String {
        val tab = activeTab ?: return "Open a page first"
        if (tab.isHome || tab.session == null) return "Open a page first"
        val stream = try {
            tab.session?.saveAsPdf()?.let { awaitPdfStream(it) }
        } catch (_: Throwable) {
            null
        } ?: return "Couldn't make the PDF"
        val base = sanitizeFileName(tab.title.ifBlank { tab.url }).removeSuffix(".pdf").ifBlank { "page" }
        val name = "$base.pdf"
        return try {
            val saved = withContext(Dispatchers.IO) {
                Downloads.saveStream(app, name, "application/pdf", stream) { _, _ -> }
            }
            val e = DownloadEntry(
                UUID.randomUUID().toString(), name, tab.url, "application/pdf",
                saved.uriString, saved.path, System.currentTimeMillis(), saved.size, "done"
            )
            e.progress = 1f
            store.addDownload(e)
            "Saved PDF to ${saved.path}"
        } catch (e: Throwable) {
            "PDF failed: ${e.message}"
        }
    }

    suspend fun screenshot(): String {
        val tab = activeTab ?: return "Nothing to capture"
        if (tab.isHome) return "Open a page first"
        if (tab.isPrivate) return "Screenshots are off in private tabs"
        val gv = geckoView ?: return "Browser view not ready"
        val bmp = try {
            awaitBitmap(gv.capturePixels())
        } catch (_: Throwable) {
            null
        } ?: return "Couldn't take the screenshot"
        val stamp = android.text.format.DateFormat.format("yyyyMMdd-HHmmss", System.currentTimeMillis()).toString()
        val name = "aurora-$stamp.png"
        return try {
            val saved = withContext(Dispatchers.IO) { Downloads.saveBitmap(app, name, bmp) }
            val e = DownloadEntry(
                UUID.randomUUID().toString(), name, tab.url, "image/png",
                saved.uriString, saved.path, System.currentTimeMillis(), saved.size, "done"
            )
            e.progress = 1f
            store.addDownload(e)
            "Screenshot saved to ${saved.path}"
        } catch (e: Throwable) {
            "Screenshot failed: ${e.message}"
        }
    }

    suspend fun fullPageScreenshot(): String {
        val tab = activeTab ?: return "Nothing to capture"
        if (tab.isHome) return "Open a page first"
        if (tab.isPrivate) return "Screenshots are off in private tabs"
        val gv = geckoView ?: return "Browser view not ready"
        val raw = try { tab.bridge?.call("pageInfo", timeoutMs = 5000) } catch (_: Throwable) { null } ?: "null"
        var pageH = 0
        var viewH = 0
        var origY = 0
        try {
            val o = JSONObject(raw)
            pageH = o.optInt("h", 0)
            viewH = o.optInt("vh", 0)
            origY = o.optInt("y", 0)
        } catch (_: Exception) {}
        val stamp = android.text.format.DateFormat.format("yyyyMMdd-HHmmss", System.currentTimeMillis()).toString()
        val name = "aurora-full-$stamp.png"
        val shots = ArrayList<Bitmap>()
        try {
            if (pageH <= viewH + 40 || viewH <= 0) {
                val bmp = awaitBitmap(gv.capturePixels()) ?: return "Couldn't take the screenshot"
                shots.add(bmp)
            } else {
                var y = 0
                var screens = 0
                while (y < pageH && screens < 8) {
                    try { tab.bridge?.call("scrollTo", y.toString(), timeoutMs = 2500) } catch (_: Throwable) {}
                    delay(550)
                    val bmp = awaitBitmap(gv.capturePixels()) ?: break
                    shots.add(bmp)
                    screens += 1
                    y += viewH
                }
                try { tab.bridge?.call("scrollTo", origY.toString(), timeoutMs = 2500) } catch (_: Throwable) {}
            }
            if (shots.isEmpty()) return "Couldn't take the screenshot"
            val w = shots[0].width
            var total = 0
            for (b in shots) total += b.height
            val out = Bitmap.createBitmap(w, total, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            var top = 0
            for (b in shots) {
                canvas.drawBitmap(b, 0f, top.toFloat(), null)
                top += b.height
            }
            val saved = withContext(Dispatchers.IO) { Downloads.saveBitmap(app, name, out) }
            val e = DownloadEntry(
                UUID.randomUUID().toString(), name, tab.url, "image/png",
                saved.uriString, saved.path, System.currentTimeMillis(), saved.size, "done"
            )
            e.progress = 1f
            store.addDownload(e)
            Log.i(TAG, "full page screenshot name=$name shots=${shots.size}")
            return "Full page saved to ${saved.path}"
        } catch (e: Throwable) {
            return "Screenshot failed: ${e.message}"
        }
    }

    fun openOfflinePage(page: OfflinePage) {
        val f = File(File(app.filesDir, "offline"), page.name)
        if (!f.exists()) {
            tip("Saved page file is missing")
            return
        }
        val bytes = try { f.readBytes() } catch (_: Throwable) { null }
        if (bytes == null || bytes.isEmpty()) {
            tip("Saved page file is missing")
            return
        }
        val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        val dataUrl = "data:text/html;base64," + b64
        val tab = activeTab ?: newTab(activate = true)
        tab.isHome = false
        tab.url = page.url
        tab.title = page.title.ifBlank { titleForUrl(page.url) }
        tab.error = ""
        scope.launch {
            if (!ensureEngine()) return@launch
            if (!createSessionFor(tab)) return@launch
            tab.loading = true
            tab.progress = 5
            try {
                tab.session?.loadUri(dataUrl)
            } catch (_: Throwable) {
                tab.error = "Couldn't open the saved page"
            }
        }
        Log.i(TAG, "offline open name=${page.name}")
        tip("Opening saved page")
    }

    fun removeOfflinePage(page: OfflinePage) {
        store.removeOfflinePage(page)
        tip("Offline page removed")
    }

    suspend fun saveOffline(): String {
        val tab = activeTab ?: return "Open a page first"
        if (tab.isHome || tab.session == null) return "Open a page first"
        val raw = try {
            tab.bridge?.call("pageHtml", timeoutMs = 9000)
        } catch (_: Throwable) {
            null
        } ?: "null"
        if (raw == "null" || raw.isBlank()) return "Couldn't read the page"
        var title = tab.title
        var html = ""
        try {
            val o = JSONObject(raw)
            if (!o.optBoolean("ok", false)) return o.optString("error", "Couldn't read the page")
            title = o.optString("title", tab.title)
            html = o.optString("html", "")
        } catch (_: Exception) {
            return "Couldn't read the page"
        }
        if (html.isBlank()) return "Couldn't read the page"
        val base = sanitizeFileName(title.ifBlank { tab.url }).removeSuffix(".html").ifBlank { "page" }
        val name = "$base.html"
        return try {
            val bytes = html.toByteArray(Charsets.UTF_8)
            val saved = withContext(Dispatchers.IO) {
                Downloads.saveStream(app, name, "text/html", ByteArrayInputStream(bytes)) { _, _ -> }
            }
            val e = DownloadEntry(
                UUID.randomUUID().toString(), name, tab.url, "text/html",
                saved.uriString, saved.path, System.currentTimeMillis(), saved.size, "done"
            )
            e.progress = 1f
            store.addDownload(e)
            try {
                val dir = File(app.filesDir, "offline")
                if (!dir.exists()) dir.mkdirs()
                File(dir, name).writeBytes(bytes)
            } catch (_: Throwable) {}
            store.addOfflinePage(OfflinePage(tab.url, title.ifBlank { tab.title }, name, saved.uriString, saved.path, System.currentTimeMillis()))
            "Saved offline to ${saved.path}"
        } catch (e: Throwable) {
            "Offline save failed: ${e.message}"
        }
    }

    suspend fun find(query: String, forward: Boolean): FindInfo? {
        val tab = activeTab ?: return null
        if (tab.isHome) return null
        val s = tab.session ?: return null
        if (query.isEmpty()) {
            try {
                s.finder.clear()
            } catch (_: Throwable) {
            }
            return FindInfo(0, 0)
        }
        return try {
            val finder = s.finder
            finder.setDisplayFlags(GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL or GeckoSession.FINDER_DISPLAY_DIM_PAGE)
            val flags = if (forward) GeckoSession.FINDER_FIND_FORWARD else GeckoSession.FINDER_FIND_BACKWARDS
            val res = awaitFinder(finder.find(query, flags)) ?: return null
            FindInfo(res.current, res.total)
        } catch (_: Throwable) {
            null
        }
    }

    fun clearFind() {
        val s = activeTab?.session ?: return
        try {
            s.finder.clear()
        } catch (_: Throwable) {
        }
    }

    // ---- sharing ----
    fun sharePage() {
        val tab = activeTab ?: return
        val text = ((if (tab.isHome) "" else tab.title) + "\n" + (if (tab.isHome) "" else tab.url)).trim()
        if (text.isBlank()) {
            tip("Open a page first")
            return
        }
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            app.startActivity(Intent.createChooser(i, "Share page").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
            tip("Couldn't open share")
        }
    }

    fun askPally() {
        val tab = activeTab
        val url = if (tab != null && !tab.isHome) tab.url else ""
        val title = if (tab != null && !tab.isHome) tab.title else ""
        val msg = if (url.isBlank()) "Hey Pally" else "Pally, look at this page: $title - $url"
        openPallyMessage(msg)
    }

    fun askPallyLink(url: String) {
        if (url.isBlank()) {
            tip("No link to send")
            return
        }
        openPallyMessage("Pally, look at this link: $url")
    }

    private fun openPallyMessage(msg: String) {
        try {
            val enc = URLEncoder.encode(msg, "UTF-8")
            app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PALLY_WA + enc)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
            try {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, msg)
                }
                app.startActivity(Intent.createChooser(i, "Ask Pally").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Throwable) {
                tip("Couldn't open Pally")
            }
        }
    }

    fun isBookFile(url: String): Boolean {
        val p = try {
            Uri.parse(url).path?.lowercase() ?: url.lowercase()
        } catch (_: Throwable) {
            url.lowercase()
        }
        return p.endsWith(".pdf") || p.endsWith(".epub")
    }

    fun isMediaFile(url: String): Boolean {
        val p = try {
            Uri.parse(url).path?.lowercase() ?: url.lowercase()
        } catch (_: Throwable) {
            url.lowercase()
        }
        return Regex("\\.(mp4|webm|m3u8|mpd|mkv|mov|m4v|avi|flv|3gp|m4a|mp3|aac|ogg|oga|opus|wav|flac|weba)$").containsMatchIn(p)
    }

    fun openInBookworm(url: String) {
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
                setPackage("com.ace.bookworm")
            }
            app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            tip("Sent to Bookworm")
        } catch (_: Throwable) {
            copyLink(url)
            tip("Bookworm didn't open - link copied")
        }
    }

    fun sendToSonar(url: String) {
        try {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("link", url))
        } catch (_: Throwable) {
        }
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, url)
                setPackage("com.ace.songgrab")
            }
            app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            tip("Sent to Sonar")
        } catch (_: Throwable) {
            tip("Link copied - paste it in Sonar")
        }
    }
}

/**
 * Pulls the video id out of a YouTube watch, shorts, live, embed or youtu.be link
 * (m.youtube.com, www.youtube.com, youtube.com, music.youtube.com, youtu.be).
 */
fun youtubeVideoId(rawUrl: String): String? {
    val s = rawUrl.trim()
    if (s.isBlank()) return null
    val u = try {
        android.net.Uri.parse(s)
    } catch (_: Throwable) {
        return null
    }
    val host = (u.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
    val segs = u.pathSegments ?: emptyList()
    val id: String? = try {
        when {
            host == "youtu.be" -> segs.firstOrNull()
            host == "youtube.com" || host == "music.youtube.com" || host.endsWith(".youtube.com") -> when {
                segs.firstOrNull() == "watch" -> u.getQueryParameter("v")
                segs.size >= 2 && (segs[0] == "shorts" || segs[0] == "live" || segs[0] == "embed" || segs[0] == "v") -> segs[1]
                else -> null
            }
            else -> null
        }
    } catch (_: Throwable) {
        null
    }
    val clean = (id ?: "").trim().takeWhile { it.isLetterOrDigit() || it == '_' || it == '-' }
    if (clean.length < 6) return null
    return clean
}

fun searchUrlFor(engine: String, query: String): String {
    val enc = URLEncoder.encode(query, "UTF-8")
    return when (engine.lowercase()) {
        "google" -> "https://www.google.com/search?q=$enc"
        "bing" -> "https://www.bing.com/search?q=$enc"
        "brave" -> "https://search.brave.com/search?q=$enc"
        "startpage" -> "https://www.startpage.com/sp/search?query=$enc"
        "ecosia" -> "https://www.ecosia.org/search?q=$enc"
        else -> "https://duckduckgo.com/?q=$enc"
    }
}

fun customSearchUrl(template: String, query: String): String {
    val enc = URLEncoder.encode(query, "UTF-8")
    return if (template.contains("%s")) template.replace("%s", enc) else template + enc
}

fun normalizeInputCustom(raw: String, search: (String) -> String): String? {
    val t = raw.trim()
    if (t.isEmpty()) return null
    if (t.startsWith("http://") || t.startsWith("https://")) return t
    if (t.startsWith("about:")) return t
    val first = t.substringBefore('/')
    if (!t.contains(" ") && (first.contains(".") || first.startsWith("localhost"))) return "https://$t"
    return search(t)
}

fun normalizeInput(raw: String, engine: String = "duckduckgo"): String? {
    val t = raw.trim()
    if (t.isEmpty()) return null
    if (t.startsWith("http://") || t.startsWith("https://")) return t
    if (t.startsWith("about:")) return t
    val first = t.substringBefore('/')
    if (!t.contains(" ") && (first.contains(".") || first.startsWith("localhost"))) return "https://$t"
    return searchUrlFor(engine, t)
}

fun titleForUrl(url: String): String {
    return try {
        val u = Uri.parse(url)
        val host = u.host ?: return url.take(60)
        host.removePrefix("www.")
    } catch (_: Throwable) {
        url.take(60)
    }
}

fun shortcutUrl(name: String): String = when (name) {
    "YouTube" -> "https://m.youtube.com"
    "Scribd" -> "https://www.scribd.com"
    "Bookworm" -> "https://standardebooks.org"
    "Quran" -> "https://quran.com"
    "WhatsApp" -> "https://wa.me/"
    "Wikipedia" -> "https://www.wikipedia.org"
    else -> "https://duckduckgo.com/?q=" + URLEncoder.encode(name, "UTF-8")
}

private fun headerOf(resp: WebResponse, name: String): String? {
    for ((k, v) in resp.headers) {
        if (k.equals(name, true)) return v
    }
    return null
}

private fun parseDispositionName(v: String?): String? {
    if (v.isNullOrBlank()) return null
    try {
        val star = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(v)
        if (star != null) return URLDecoder.decode(star.groupValues[1].trim('"'), "UTF-8")
        val plain = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(v)
        if (plain != null) return plain.groupValues[1].trim()
    } catch (_: Throwable) {
    }
    return null
}

private fun nameFromUrl(url: String): String? {
    return try {
        val path = Uri.parse(url).path ?: return null
        val last = path.substringAfterLast('/')
        if (last.isBlank()) null else URLDecoder.decode(last, "UTF-8")
    } catch (_: Throwable) {
        null
    }
}

private fun mimeFromUrl(url: String): String {
    return try {
        Downloads.mimeFor(nameFromUrl(url) ?: "", "")
    } catch (_: Throwable) {
        "application/octet-stream"
    }
}
