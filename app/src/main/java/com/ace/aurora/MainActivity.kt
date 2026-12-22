package com.ace.aurora

import androidx.activity.compose.BackHandler
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoView

class MainActivity : ComponentActivity() {
    private val pendingUrl = mutableStateOf<String?>(null)
    private val defaultBrowser = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingUrl.value = viewUrl(intent)
        defaultBrowser.value = DefaultBrowser.isDefault(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1002)
                }
            } catch (_: Throwable) {
            }
        }
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                AuroraApp(
                    pendingUrl = pendingUrl.value,
                    onUrlHandled = { pendingUrl.value = null },
                    isDefaultBrowser = defaultBrowser.value,
                    onSetDefaultBrowser = { requestDefaultBrowser() },
                    onFullscreen = { on -> setFullscreen(on) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val u = viewUrl(intent)
        if (u != null) pendingUrl.value = u
    }

    override fun onResume() {
        super.onResume()
        defaultBrowser.value = DefaultBrowser.isDefault(this)
    }

    @Suppress("DEPRECATION")
    private fun setFullscreen(on: Boolean) {
        try {
            val d = window.decorView
            d.systemUiVisibility = if (on) {
                (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
            } else {
                View.SYSTEM_UI_FLAG_VISIBLE
            }
        } catch (_: Throwable) {
        }
    }

    private fun viewUrl(intent: Intent?): String? {
        if (intent?.action == Intent.ACTION_VIEW) {
            val data = intent.dataString
            if (!data.isNullOrBlank() && (data.startsWith("http://") || data.startsWith("https://"))) return data
        }
        return null
    }

    private fun requestDefaultBrowser() {
        val i = DefaultBrowser.requestIntent(this)
        if (i != null) {
            try {
                // Must be startActivityForResult: the permission controller reads getCallingPackage(),
                // which is null with plain startActivity, and silently drops the role request.
                @Suppress("DEPRECATION")
                startActivityForResult(i, 1001)
                return
            } catch (_: Throwable) {
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: Throwable) {
            Toast.makeText(this, "Open Settings > Apps > Default apps to make Aurora your default browser", Toast.LENGTH_LONG).show()
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AuroraApp(
    pendingUrl: String? = null,
    onUrlHandled: () -> Unit = {},
    isDefaultBrowser: Boolean = false,
    onSetDefaultBrowser: () -> Unit = {},
    onFullscreen: (Boolean) -> Unit = {}
) {
    val ctx = LocalContext.current
    val browser = remember { AuroraBrowser(ctx.applicationContext) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val addressFocused = remember { mutableStateOf(false) }
    var addrQuery by remember { mutableStateOf("") }
    var kbTick by remember { mutableStateOf(0) }
    fun dropAddressKeyboard() {
        if (addressFocused.value) {
            addressFocused.value = false
            addrQuery = ""
            kbTick++
        }
    }
    var sheet by remember { mutableStateOf("") }
    var reader by remember { mutableStateOf<ReaderArticle?>(null) }
    var detect by remember { mutableStateOf<DetectState?>(null) }
    var findOpen by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findInfo by remember { mutableStateOf<FindInfo?>(null) }
    fun tip(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    val keyguard = remember { ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }
    val deviceSecure = remember { try { keyguard.isDeviceSecure } catch (_: Throwable) { false } }
    var pendingPrivate by remember { mutableStateOf<(() -> Unit)?>(null) }
    val confirmCredential = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val act = pendingPrivate
        pendingPrivate = null
        if (res.resultCode == Activity.RESULT_OK && act != null) act() else if (act != null) tip("Private tabs are locked")
    }
    fun guardPrivate(then: () -> Unit) {
        val locked = browser.store.privateLock
        if (locked && deviceSecure) {
            val i = keyguard.createConfirmDeviceCredentialIntent("Private tabs", "Confirm your screen lock to open private tabs")
            if (i != null) {
                pendingPrivate = then
                try {
                    confirmCredential.launch(i)
                    return
                } catch (_: Throwable) {
                    pendingPrivate = null
                }
            }
        }
        then()
    }
    fun pickTab(tab: TabState) {
        if (tab.isPrivate && tab.id != browser.activeId) guardPrivate { browser.selectTab(tab) } else browser.selectTab(tab)
    }

    var importMsg by remember { mutableStateOf(browser.store.lastImport()) }
    var importBusy by remember { mutableStateOf(false) }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importBusy = true
            scope.launch {
                val msg = browser.importFromFile(uri)
                importBusy = false
                importMsg = msg
                tip(msg)
            }
        }
    }

    val activeTabNow = browser.activeTab
    val hasLinkMenu = browser.linkMenu != null
    val canGoBackInPage = activeTabNow != null && !activeTabNow.isHome
    BackHandler(enabled = sheet.isNotBlank() || detect != null || findOpen || reader != null || hasLinkMenu || canGoBackInPage) {
        when {
            sheet == "settings" -> sheet = "more"
            sheet.isNotBlank() -> sheet = ""
            detect != null -> detect = null
            findOpen -> {
                findOpen = false
                findQuery = ""
                findInfo = null
                browser.clearFind()
            }
            reader != null -> reader = null
            hasLinkMenu -> browser.linkMenu = null
            canGoBackInPage -> {
                val t = browser.activeTab
                if (t != null && t.canBack) browser.goBack() else browser.goHome()
            }
        }
    }

    LaunchedEffect(Unit) {
        browser.ensureEngine()
    }

    LaunchedEffect(browser.fullScreen) {
        onFullscreen(browser.fullScreen)
    }

    LaunchedEffect(pendingUrl) {
        val u = pendingUrl
        if (!u.isNullOrBlank()) {
            browser.openExternalUrl(u)
            onUrlHandled()
        }
    }

    val active = browser.activeTab
    val addr = if (active == null || active.isHome) "" else active.url
    val tabProgress = active?.progress ?: 0
    val loading = active?.loading == true && tabProgress in 1..99

    Box(Modifier.fillMaxSize().background(A.Ink)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            AddressBar(
                address = addr,
                privateTab = active?.isPrivate == true,
                loading = loading,
                secure = active?.secure == true,
                bookmarked = active != null && !active.isHome && browser.store.isBookmarked(active.url),
                onGo = { text -> addrQuery = ""; browser.navigate(text) },
                onAskPally = { browser.askPally() },
                onReload = { dropAddressKeyboard(); browser.reload() },
                onStop = { browser.stopLoading() },
                onToggleBookmark = { dropAddressKeyboard(); browser.toggleBookmark() },
                onFocusChange = {
                    addressFocused.value = it
                    if (!it) addrQuery = ""
                },
                onTextChange = { addrQuery = it },
                dismissTick = kbTick
            )
            val showSuggest = addressFocused.value && addrQuery.isNotBlank() && addrQuery != addr
            val suggestionList = if (showSuggest) browser.suggestions(addrQuery) else emptyList()
            if (showSuggest) {
                val q = addrQuery.trim()
                val engineName = browser.store.engineLabel(browser.store.searchEngine)
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(16.dp))
                        .background(A.Card).border(1.dp, A.Line, RoundedCornerShape(16.dp))
                ) {
                    suggestionList.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                dropAddressKeyboard()
                                browser.navigate(s.url)
                            }.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlobeIcon(A.Muted, Modifier.size(14.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, color = A.Text, fontSize = 13.sp, maxLines = 1)
                                Text(s.url, color = A.Muted, fontSize = 10.sp, maxLines = 1)
                            }
                            Box(
                                Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                    .semantics { contentDescription = "Open suggestion in new tab" }
                                    .clickable {
                                        dropAddressKeyboard()
                                        browser.newTab(s.url)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("\u2197", color = A.Gold, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            dropAddressKeyboard()
                            if (q.isNotEmpty()) browser.navigate(q)
                        }.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlobeIcon(A.Emerald, Modifier.size(14.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Search $engineName for \"$q\"", color = A.Emerald, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text("Or enter a link like example.com", color = A.Muted, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
            if (loading) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(A.Line)) {
                    Box(
                        Modifier.fillMaxWidth((tabProgress.coerceIn(0, 100) / 100f)).height(2.dp).background(A.Emerald)
                    )
                }
            }
            if (findOpen) {
                FindBar(
                    query = findQuery,
                    info = findInfo,
                    onQuery = { q ->
                        findQuery = q
                        scope.launch { findInfo = browser.find(q, true) }
                    },
                    onNext = { scope.launch { findInfo = browser.find(findQuery, true) } },
                    onPrev = { scope.launch { findInfo = browser.find(findQuery, false) } },
                    onClose = {
                        findOpen = false
                        findQuery = ""
                        findInfo = null
                        browser.clearFind()
                    }
                )
            }
            if (active != null && active.error.isNotBlank() && !active.isHome) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF2A1215)).clickable { active.error = "" }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(active.error, color = Color(0xFFFFB4AB), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(
                        "Retry",
                        color = A.Gold,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable { browser.reload() }.padding(horizontal = 8.dp)
                    )
                    Text("\u2715", color = Color(0xFFFFB4AB), fontSize = 12.sp)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { c ->
                        GeckoView(c).also { gv ->
                            try {
                                gv.setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                            } catch (_: Throwable) {
                            }
                            try {
                                gv.coverUntilFirstPaint(0xFF070B12.toInt())
                            } catch (_: Throwable) {
                            }
                            browser.attachView(gv)
                        }
                    },
                    update = { gv ->
                        browser.attachView(gv)
                        gv.setOnTouchListener { _, ev ->
                            dropAddressKeyboard()
                            browser.handleTouch(ev)
                            false
                        }
                        val tab = browser.activeTab
                        if (tab != null && !tab.isHome && tab.session != null) {
                            val s = tab.session
                            if (s != null && gv.session !== s) {
                                try {
                                    gv.setSession(s)
                                } catch (_: Throwable) {
                                }
                            }
                            gv.visibility = View.VISIBLE
                        } else {
                            gv.visibility = View.INVISIBLE
                        }
                    }
                )
                if (active == null || active.isHome) {
                    HomeScreen(
                        stats = HomeStats(
                            tabCount = browser.tabs.size,
                            blocked = browser.blocked,
                            blockAds = browser.blockAdsOn,
                            privateTab = active?.isPrivate == true,
                            lastTitle = browser.store.history.firstOrNull()?.title ?: ""
                        ),
                        recent = browser.store.history,
                        shortcuts = browser.store.shortcuts.toList(),
                        onRecent = { h ->
                            dropAddressKeyboard()
                            browser.openUrlInActiveTab(h.url)
                        },
                        onRecentNew = { h ->
                            dropAddressKeyboard()
                            browser.newTab(h.url)
                        },
                        onContinue = {
                            dropAddressKeyboard()
                            val last = browser.store.history.firstOrNull()?.url ?: "https://m.youtube.com"
                            browser.openUrlInActiveTab(last)
                        },
                        onShortcut = { sc ->
                            dropAddressKeyboard()
                            browser.openUrlInActiveTab(sc.url)
                        },
                        onEditShortcuts = {
                            dropAddressKeyboard()
                            sheet = "shortcuts"
                        },
                        onClearRecent = {
                            dropAddressKeyboard()
                            browser.clearHistory()
                            tip("Recent cleared")
                        },
                        onSeeRecent = {
                            dropAddressKeyboard()
                            sheet = "history"
                        },
                        onSeeTopSites = {
                            dropAddressKeyboard()
                            sheet = "history"
                        },
                        bookmarks = browser.store.bookmarks,
                        onBookmark = { bm ->
                            dropAddressKeyboard()
                            browser.openUrlInActiveTab(bm.url)
                        },
                        onBookmarkNew = { bm ->
                            dropAddressKeyboard()
                            browser.newTab(bm.url)
                        },
                        onSeeBookmarks = {
                            dropAddressKeyboard()
                            sheet = "bookmarks"
                        },
                        reading = browser.store.readingList,
                        onReading = { item ->
                            dropAddressKeyboard()
                            browser.openUrlInActiveTab(item.url)
                        },
                        onReadingNew = { item ->
                            dropAddressKeyboard()
                            browser.newTab(item.url)
                        },
                        onSeeReading = {
                            dropAddressKeyboard()
                            sheet = "readinglist"
                        },
                        onTopSite = { site ->
                            dropAddressKeyboard()
                            browser.openUrlInActiveTab(site.url)
                        },
                        onTopSiteNew = { site ->
                            dropAddressKeyboard()
                            browser.newTab(site.url)
                        },
                        onPrivate = {
                            dropAddressKeyboard()
                            guardPrivate {
                                browser.newTab(private = true)
                                tip("Private tab - nothing is saved")
                            }
                        },
                        onClosePrivate = {
                            dropAddressKeyboard()
                            browser.closePrivateTabs()
                        }
                    )
                }
            }
            PageTabs(
                tabs = browser.tabs,
                activeId = browser.activeId,
                onPick = { pickTab(it) },
                onClose = { browser.closeTab(it) },
                onNew = { browser.newTab() }
            )
            BottomNav(
                tabCount = browser.tabs.size,
                privateTab = active?.isPrivate == true,
                privateCount = browser.tabs.count { it.isPrivate },
                downloadsBadge = browser.store.downloads.count { it.status == "downloading" }.takeIf { it > 0 }?.toString(),
                onBack = { dropAddressKeyboard(); browser.goBack() },
                onForward = { dropAddressKeyboard(); browser.goForward() },
                onHome = { dropAddressKeyboard(); browser.goHome() },
                onTabs = { dropAddressKeyboard(); sheet = "tabs" },
                onDownloads = { dropAddressKeyboard(); sheet = "downloads" },
                onMore = { dropAddressKeyboard(); sheet = "more" }
            )
        }

        val anySheet = sheet.isNotEmpty() || detect != null || browser.linkMenu != null
        AnimatedVisibility(visible = anySheet, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            Box(
                Modifier.fillMaxSize().background(Color(0x99000000)).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    sheet = ""
                    detect = null
                    browser.linkMenu = null
                }
            )
        }

        AnimatedVisibility(
            visible = browser.linkMenu != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            val target = browser.linkMenu
            if (target != null) {
                LinkSheet(
                    target = target,
                    onOpenNew = {
                        browser.linkMenu = null
                        browser.newTab(target.url)
                    },
                    onOpenPrivate = {
                        browser.linkMenu = null
                        guardPrivate { browser.newTab(target.url, private = true) }
                    },
                    onCopy = {
                        browser.linkMenu = null
                        browser.copyLink(target.url)
                    },
                    onShare = {
                        browser.linkMenu = null
                        browser.shareLink(target.url)
                    },
                    showBookworm = browser.isBookFile(target.url),
                    showSonar = target.kind == "media" || browser.isMediaFile(target.url),
                    onBookworm = {
                        browser.linkMenu = null
                        browser.openInBookworm(target.url)
                    },
                    onDownload = {
                        browser.linkMenu = null
                        browser.downloadLink(target.url)
                    },
                    onSaveImage = {
                        browser.linkMenu = null
                        browser.saveImageLink(target.url)
                    },
                    onSonar = {
                        browser.linkMenu = null
                        browser.sendToSonar(target.url)
                    },
                    onAskPally = {
                        browser.linkMenu = null
                        browser.askPallyLink(target.url)
                    },
                    onReadLater = {
                        browser.linkMenu = null
                        browser.addReadingFromLink(target.url, target.label)
                    },
                    linkBookmarked = browser.store.isBookmarked(target.url),
                    onBookmarkLink = {
                        browser.linkMenu = null
                        browser.bookmarkFromLink(target.url, target.label)
                    },
                    onClose = { browser.linkMenu = null }
                )
            }
        }

        AnimatedVisibility(
            visible = sheet == "more",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            MoreSheet(
                blockAds = browser.blockAdsOn,
                blocked = browser.blocked,
                forceDark = browser.forceDarkOn,
                desktop = browser.desktopDefault,
                bookmarked = browser.isBookmarked(),
                inReadingList = active != null && !active.isHome && browser.store.isInReadingList(active.url),
                siteHost = if (active != null && !active.isHome) browser.hostOf(active.url) else "",
                siteBlocked = if (active != null && !active.isHome) browser.siteAdsBlocked(browser.hostOf(active.url)) else false,
                siteDesktop = if (active != null && !active.isHome) browser.siteDesktopOn(browser.hostOf(active.url)) else false,
                siteDark = if (active != null && !active.isHome) browser.siteForceDarkOn(browser.hostOf(active.url)) else false,
                pageZoom = browser.store.pageZoom,
                hiddenCount = if (active != null && !active.isHome) browser.hiddenCount(browser.hostOf(active.url)) else 0,
                sitePullDisabled = if (active != null && !active.isHome) browser.store.isPullBlocked(browser.hostOf(active.url)) else false,
                onToggleSitePull = {
                    if (active != null && !active.isHome) browser.toggleSitePull(browser.hostOf(active.url))
                },
                onOpenPermissions = { sheet = "permissions" },
                isDefaultBrowser = isDefaultBrowser,
                onSetDefaultBrowser = { sheet = ""; onSetDefaultBrowser() },
                onToggleAds = { browser.setBlockAds(!browser.blockAdsOn) },
                onToggleSiteAds = {
                    if (active != null && !active.isHome) browser.toggleSiteAds(browser.hostOf(active.url))
                },
                onToggleSiteDesktop = {
                    if (active != null && !active.isHome) browser.toggleSiteDesktop(browser.hostOf(active.url))
                },
                onToggleSiteDark = {
                    if (active != null && !active.isHome) browser.toggleSiteDark(browser.hostOf(active.url))
                },
                onZoomIn = { browser.zoomIn() },
                onZoomOut = { browser.zoomOut() },
                onUnhideSite = {
                    if (active != null && !active.isHome) browser.clearHiddenOn(browser.hostOf(active.url))
                },
                bookFile = browser.isCurrentBookFile(),
                onOpenBookworm = {
                    val u = active?.url ?: ""
                    sheet = ""
                    if (u.isNotBlank()) browser.openInBookworm(u)
                },
                onOpenSettings = { sheet = "settings" },
                onClose = { sheet = "" },
                onAction = { id ->
                    when (id) {
                        "incognito" -> {
                            sheet = ""
                            guardPrivate {
                                browser.newTab(private = true)
                                tip("Private tab - nothing is saved")
                            }
                        }
                        "downloads" -> sheet = "downloads"
                        "bookmarks" -> sheet = "bookmarks"
                        "history" -> sheet = "history"
                        "reader" -> {
                            sheet = ""
                            scope.launch {
                                val a = browser.readerMode()
                                if (a == null) tip("No readable article found on this page") else reader = a
                            }
                        }
                        "pdf" -> {
                            sheet = ""
                            scope.launch { tip(browser.savePdf()) }
                        }
                        "find" -> {
                            sheet = ""
                            findOpen = true
                            findQuery = ""
                            findInfo = null
                        }
                        "desktop" -> {
                            sheet = ""
                            browser.toggleDesktop()
                            tip(if (browser.desktopDefault) "Desktop site on" else "Mobile site on")
                        }
                        "dark" -> {
                            sheet = ""
                            browser.toggleForceDark()
                            tip(if (browser.forceDarkOn) "Force dark on" else "Force dark off")
                        }
                        "screenshot" -> {
                            sheet = ""
                            scope.launch { tip(browser.screenshot()) }
                        }
                        "share" -> {
                            sheet = ""
                            browser.sharePage()
                        }
                        "askpally" -> {
                            sheet = ""
                            browser.askPally()
                        }
                        "detect" -> {
                            sheet = ""
                            val d = DetectState()
                            d.loading = true
                            detect = d
                            scope.launch { detect = browser.detectVideos() }
                        }
                        "reload" -> {
                            sheet = ""
                            browser.reload()
                        }
                        "bookmark" -> {
                            sheet = ""
                            browser.toggleBookmark()
                        }
                        "copylink" -> {
                            sheet = ""
                            browser.copyCurrentLink()
                        }
                        "readlater" -> {
                            sheet = ""
                            browser.toggleReadingList()
                        }
                        "readinglist" -> sheet = "readinglist"
                        "saveoffline" -> {
                            sheet = ""
                            scope.launch { tip(browser.saveOffline()) }
                        }
                        "duplicate" -> {
                            sheet = ""
                            val t = browser.activeTab
                            if (t != null && t.isPrivate) guardPrivate { browser.duplicateActiveTab() } else browser.duplicateActiveTab()
                        }
                        "closetab" -> {
                            sheet = ""
                            browser.closeActiveTab()
                        }
                        "pinhome" -> {
                            sheet = ""
                            browser.pinCurrentToHome()
                        }
                        "hideelement" -> {
                            sheet = ""
                            browser.startHideElement()
                        }
                        "fullshot" -> {
                            sheet = ""
                            scope.launch { tip(browser.fullPageScreenshot()) }
                        }
                        "addhome" -> {
                            sheet = ""
                            browser.addToHomeScreen()
                        }
                        "offline" -> sheet = "offline"
                        else -> sheet = ""
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = detect != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            val d = detect ?: DetectState()
            DetectSheet(
                state = d,
                onClose = { detect = null },
                onRefresh = {
                    val nd = DetectState()
                    nd.loading = true
                    detect = nd
                    scope.launch { detect = browser.detectVideos() }
                },
                onSend = { item ->
                    browser.sendToSonar(item.url)
                    detect = null
                },
                onOpen = { item ->
                    detect = null
                    browser.newTab(item.url)
                }
            )
        }

        AnimatedVisibility(
            visible = sheet == "tabs",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            TabsSheet(
                tabs = browser.tabs,
                activeId = browser.activeId,
                closedCount = browser.closedTabs.size,
                onPick = {
                    pickTab(it)
                    sheet = ""
                },
                onCloseTab = { browser.closeTab(it) },
                onReopenClosed = {
                    browser.reopenClosedTab()
                    sheet = ""
                },
                lastWindowCount = browser.lastWindow.size,
                onRestoreWindow = {
                    val n = browser.reopenLastWindow()
                    tip(if (n > 0) "Restored $n " + (if (n == 1) "tab" else "tabs") else "No closed window")
                    sheet = ""
                },
                onMuteTab = { t -> browser.toggleTabMute(t) },
                onNewTab = { browser.newTab(); sheet = "" },
                onNewPrivate = {
                    sheet = ""
                    guardPrivate { browser.newTab(private = true) }
                },
                onCloseAll = {
                    browser.closeAllTabs()
                    sheet = ""
                },
                onCloseOthers = {
                    browser.closeOtherTabs()
                    sheet = ""
                },
                onClosePrivate = {
                    browser.closePrivateTabs()
                    sheet = ""
                },
                onCloseDuplicates = { browser.closeDuplicateTabs() },
                onBookmarkAll = { browser.bookmarkAllTabs() },
                onMove = { t, d -> browser.moveTab(t, d) },
                onDuplicate = {
                    sheet = ""
                    val t = browser.activeTab
                    if (t != null && t.isPrivate) guardPrivate { browser.duplicateActiveTab() } else browser.duplicateActiveTab()
                },
                onClose = { sheet = "" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "settings",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            SettingsSheet(
                engine = browser.store.searchEngine,
                historyCount = browser.store.history.size,
                hasBackup = browser.hasBackup(),
                lastImport = importMsg,
                importBusy = importBusy,
                isDefaultBrowser = isDefaultBrowser,
                privateLock = browser.store.privateLock,
                httpsOnly = browser.store.httpsOnly,
                clearOnExit = browser.store.clearOnExit,
                sendDnt = browser.store.sendDnt,
                homepageUrl = browser.store.homepageUrl,
                onSaveHomepage = { u -> browser.saveHomepage(u) },
                onExportReading = { scope.launch { tip(browser.exportReadingHtml()) } },
                deviceSecure = deviceSecure,
                onTogglePrivateLock = {
                    if (!browser.store.privateLock && !deviceSecure) {
                        tip("Set a phone screen lock first")
                    } else {
                        browser.setPrivateLock(!browser.store.privateLock)
                        tip(if (browser.store.privateLock) "Private tabs are locked" else "Private tab lock off")
                    }
                },
                onToggleHttpsOnly = {
                    browser.toggleHttpsOnly()
                    tip(if (browser.store.httpsOnly) "HTTPS-only on" else "HTTPS-only off")
                },
                onToggleClearOnExit = {
                    browser.toggleClearOnExit()
                    tip(if (browser.store.clearOnExit) "Clear on exit on" else "Clear on exit off")
                },
                onToggleDnt = {
                    browser.toggleSendDnt()
                    tip(if (browser.store.sendDnt) "Do Not Track on" else "Do Not Track off")
                },
                onClearCookies = { scope.launch { tip(browser.clearCookiesAndSiteData()) } },
                onClearCache = { scope.launch { tip(browser.clearCache()) } },
                onTestNotification = {
                    DownloadNotify.done(ctx, 9001, "aurora-test.pdf", "Downloads/Aurora")
                    tip("Test notification sent")
                },
                onSetDefaultBrowser = { onSetDefaultBrowser() },
                onEngine = { id -> browser.setSearchEngine(id) },
                customEngines = browser.store.customEngines.toList(),
                onAddEngine = { n, u -> browser.addCustomEngine(n, u) },
                onRemoveEngine = { n -> browser.removeCustomEngine(n) },
                onExport = { scope.launch { tip(browser.exportBackup()) } },
                onExportBookmarks = { scope.launch { tip(browser.exportBookmarksHtml()) } },
                onExportHistory = { scope.launch { tip(browser.exportHistoryHtml()) } },
                onRestore = { tip(browser.restoreBackup()) },
                onImportRoot = {
                    if (!importBusy) {
                        importBusy = true
                        scope.launch {
                            val msg = browser.importFromChromeRoot()
                            importBusy = false
                            importMsg = msg
                            tip(msg)
                        }
                    }
                },
                onPickBookmarks = {
                    try { importPicker.launch(arrayOf("text/html", "application/json", "*/*")) } catch (_: Throwable) {}
                },
                onPickHistory = {
                    try { importPicker.launch(arrayOf("application/json", "*/*")) } catch (_: Throwable) {}
                },
                onClearHistory = {
                    browser.clearHistory()
                    tip("History cleared")
                },
                onClose = { sheet = "more" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "downloads",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            DownloadsSheet(
                items = browser.store.downloads,
                onOpen = { browser.openDownload(it) },
                onShare = { browser.shareDownload(it) },
                onDelete = { browser.deleteDownloadFile(it) },
                onRetry = { browser.retryDownload(it) },
                onPause = { browser.pauseDownload(it) },
                onResume = { browser.resumeDownload(it) },
                onClear = { browser.clearFinishedDownloads() },
                onClose = { sheet = "" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "bookmarks",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            BookmarksSheet(
                items = browser.store.bookmarks,
                onOpen = { bm ->
                    sheet = ""
                    browser.openUrlInActiveTab(bm.url)
                },
                onOpenNewTab = { bm ->
                    sheet = ""
                    browser.openInNewTab(bm.url)
                },
                onRemove = { bm -> browser.removeBookmark(bm.url) },
                onEdit = { oldUrl, title, url, folder -> browser.editBookmark(oldUrl, title, url, folder) },
                onAdd = { title, url, folder -> browser.addBookmark(title, url, folder) },
                onClose = { sheet = "" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "shortcuts",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            ShortcutsSheet(
                shortcuts = browser.store.shortcuts.toList(),
                currentUrl = if (active != null && !active.isHome && active.url.startsWith("http")) active.url else "",
                onAdd = { label, url ->
                    val ok = browser.addShortcut(label, url)
                    tip(if (ok) "Shortcut added" else "Enter a link first")
                    ok
                },
                onUpdate = { i, label, url ->
                    val ok = browser.updateShortcut(i, label, url)
                    tip(if (ok) "Shortcut saved" else "Enter a link first")
                    ok
                },
                onRemove = { i ->
                    browser.removeShortcut(i)
                    tip("Shortcut removed")
                },
                onMove = { i, d -> browser.moveShortcut(i, d) },
                onReset = {
                    browser.resetShortcuts()
                    tip("Shortcuts reset")
                },
                onPinCurrent = { browser.pinCurrentToHome() },
                onClose = { sheet = "" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "history",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            HistorySheet(
                items = browser.store.history,
                onOpen = { h ->
                    sheet = ""
                    browser.openUrlInActiveTab(h.url)
                },
                onOpenNewTab = { h ->
                    sheet = ""
                    browser.openInNewTab(h.url)
                },
                onRemove = { h -> browser.removeHistoryEntry(h.url) },
                onClear = { browser.clearHistory() },
                onClearHour = { browser.clearHistoryLastHour() },
                onClearToday = { browser.clearHistoryToday() },
                onClose = { sheet = "" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "readinglist",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            ReadingListSheet(
                items = browser.store.readingList,
                onOpen = { item ->
                    sheet = ""
                    browser.openUrlInActiveTab(item.url)
                },
                onOpenNewTab = { item ->
                    sheet = ""
                    browser.openInNewTab(item.url)
                },
                onRemove = { item -> browser.removeReading(item.url) },
                onClearAll = {
                    browser.store.clearReadingList()
                    tip("Reading list cleared")
                },
                onClose = { sheet = "" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "permissions",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            val permHost = if (active != null && !active.isHome) browser.hostOf(active.url) else ""
            PermissionsSheet(
                host = permHost,
                camera = browser.store.sitePermissionAllowed(permHost, "camera"),
                microphone = browser.store.sitePermissionAllowed(permHost, "microphone"),
                location = browser.store.sitePermissionAllowed(permHost, "location"),
                notifications = browser.store.sitePermissionAllowed(permHost, "notifications"),
                onToggle = { perm, allowed -> browser.setSitePermission(permHost, perm, allowed) },
                onClose = { sheet = "more" }
            )
        }

        AnimatedVisibility(
            visible = sheet == "offline",
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(260)) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(140))
        ) {
            OfflinePagesSheet(
                items = browser.store.offlinePages.toList(),
                onOpen = { page ->
                    sheet = ""
                    browser.openOfflinePage(page)
                },
                onRemove = { page -> browser.removeOfflinePage(page) },
                onClose = { sheet = "" }
            )
        }

        val article = reader
        if (article != null) {
            ReaderOverlay(
                article = article,
                onClose = { reader = null },
                inReadingList = run {
                    val t = browser.activeTab
                    t != null && !t.isHome && t.url.isNotBlank() && browser.store.isInReadingList(t.url)
                },
                onToggleReadLater = {
                    val t = browser.activeTab
                    if (t != null && !t.isHome && t.url.isNotBlank()) browser.toggleReadingList()
                }
            )
        }
    }
}
