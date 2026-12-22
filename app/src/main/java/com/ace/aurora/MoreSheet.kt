package com.ace.aurora

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MoreSheet(
    blockAds: Boolean,
    blocked: Int,
    forceDark: Boolean,
    desktop: Boolean,
    bookmarked: Boolean,
    inReadingList: Boolean = false,
    siteHost: String,
    siteBlocked: Boolean,
    siteDesktop: Boolean = false,
    siteDark: Boolean = false,
    pageZoom: Int = 100,
    hiddenCount: Int = 0,
    sitePullDisabled: Boolean = false,
    onToggleSitePull: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    isDefaultBrowser: Boolean,
    onSetDefaultBrowser: () -> Unit,
    onToggleAds: () -> Unit,
    onToggleSiteAds: () -> Unit,
    onToggleSiteDesktop: () -> Unit = {},
    onToggleSiteDark: () -> Unit = {},
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onUnhideSite: () -> Unit = {},
    bookFile: Boolean = false,
    onOpenBookworm: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onAction: (String) -> Unit,
    onClose: () -> Unit
) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xFF0C1420)).border(1.dp, A.Line, shape)
            .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF2A3648)))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("More", color = A.Text, fontFamily = A.Serif, fontWeight = FontWeight.Black, fontSize = 26.sp)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(14.dp)).background(A.Card).border(1.dp, A.Line, RoundedCornerShape(14.dp))
                    .clickable { onOpenSettings() }.padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text("Settings", color = A.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2715", color = A.Muted, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Incognito", Modifier.weight(1f), onClick = { onAction("incognito") }) { IncognitoIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile("Downloads", Modifier.weight(1f), onClick = { onAction("downloads") }) { DownloadIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile("Bookmarks", Modifier.weight(1f), onClick = { onAction("bookmarks") }) { BookmarkIcon(A.Text, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("History", Modifier.weight(1f), onClick = { onAction("history") }) { HistoryIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile("Reader mode", Modifier.weight(1f), onClick = { onAction("reader") }) { ReaderIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile("Save as PDF", Modifier.weight(1f), onClick = { onAction("pdf") }) { PdfIcon(A.Text, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Find in page", Modifier.weight(1f), onClick = { onAction("find") }) { FindIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile(if (desktop) "Desktop \u2713" else "Desktop site", Modifier.weight(1f), onClick = { onAction("desktop") }) { DesktopIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile(if (forceDark) "Dark \u2713" else "Force dark", Modifier.weight(1f), onClick = { onAction("dark") }) { MoonIcon(A.Gold, A.Card, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Screenshot", Modifier.weight(1f), onClick = { onAction("screenshot") }) { ShotIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile("Share page", Modifier.weight(1f), onClick = { onAction("share") }) { ShareIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile("Ask Pally", Modifier.weight(1f), highlight = true, onClick = { onAction("askpally") }) { SparkIcon(A.EmeraldDeep, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Detect videos", Modifier.weight(1f), onClick = { onAction("detect") }) { DetectIcon(A.Gold, Modifier.size(20.dp)) }
            MoreTile("Reload page", Modifier.weight(1f), onClick = { onAction("reload") }) { PlayIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile(if (bookmarked) "Bookmarked" else "Bookmark", Modifier.weight(1f), onClick = { onAction("bookmark") }) { BookmarkIcon(if (bookmarked) A.Emerald else A.Text, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Copy link", Modifier.weight(1f), onClick = { onAction("copylink") }) { ShareIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile(if (inReadingList) "Read later \u2713" else "Read later", Modifier.weight(1f), onClick = { onAction("readlater") }) { BookmarkIcon(A.Gold, Modifier.size(20.dp)) }
            MoreTile("Reading list", Modifier.weight(1f), onClick = { onAction("readinglist") }) { ReaderIcon(A.Text, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Save offline", Modifier.weight(1f), onClick = { onAction("saveoffline") }) { DownloadIcon(A.Gold, Modifier.size(20.dp)) }
            MoreTile("Duplicate tab", Modifier.weight(1f), onClick = { onAction("duplicate") }) { PlayIcon(A.Text, Modifier.size(20.dp)) }
            MoreTile("Close tab", Modifier.weight(1f), onClick = { onAction("closetab") }) { GlobeIcon(A.Text, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Pin to home", Modifier.weight(1f), onClick = { onAction("pinhome") }) { HomeIcon(A.Gold, Modifier.size(20.dp)) }
            MoreTile("Hide element", Modifier.weight(1f), onClick = { onAction("hideelement") }) { FindIcon(A.Gold, Modifier.size(20.dp)) }
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoreTile("Full screenshot", Modifier.weight(1f), onClick = { onAction("fullshot") }) { ShotIcon(A.Gold, Modifier.size(20.dp)) }
            MoreTile("Add to Home", Modifier.weight(1f), onClick = { onAction("addhome") }) { HomeIcon(A.Gold, Modifier.size(20.dp)) }
            MoreTile("Saved pages", Modifier.weight(1f), onClick = { onAction("offline") }) { ReaderIcon(A.Emerald, Modifier.size(20.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Page zoom", color = A.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Make pages bigger or smaller on every site", color = A.Muted, fontSize = 11.sp)
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF182334)).border(1.dp, A.Line, CircleShape)
                    .semantics { contentDescription = "Zoom out" }
                    .clickable { onZoomOut() },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2212", color = A.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text("${pageZoom}%", color = A.Emerald, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF182334)).border(1.dp, A.Line, CircleShape)
                    .semantics { contentDescription = "Zoom in" }
                    .clickable { onZoomIn() },
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = A.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(Modifier.fillMaxWidth().clickable { onToggleAds() }, verticalAlignment = Alignment.CenterVertically) {
                ShieldIcon(A.Emerald, Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Block ads + trackers", color = A.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("$blocked blocked since launch", color = A.Muted, fontSize = 11.sp)
                }
                Text(if (blockAds) "ON" else "OFF", color = if (blockAds) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (blockAds) A.Emerald else Color(0xFF283446)),
                    contentAlignment = if (blockAds) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (blockAds) A.EmeraldDeep else A.Muted))
                }
            }
            if (siteHost.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clickable { onToggleSiteAds() }, verticalAlignment = Alignment.CenterVertically) {
                    GlobeIcon(A.Gold, Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Ads on $siteHost", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (siteBlocked) "Blocked on this site" else "Paused - ads allowed here", color = A.Muted, fontSize = 11.sp)
                    }
                    Text(if (siteBlocked) "ON" else "OFF", color = if (siteBlocked) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (siteBlocked) A.Emerald else Color(0xFF283446)),
                        contentAlignment = if (siteBlocked) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (siteBlocked) A.EmeraldDeep else A.Muted))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clickable { onToggleSiteDesktop() }, verticalAlignment = Alignment.CenterVertically) {
                    DesktopIcon(A.Gold, Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Desktop on $siteHost", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (siteDesktop) "Desktop layout here" else "Mobile layout here", color = A.Muted, fontSize = 11.sp)
                    }
                    Text(if (siteDesktop) "ON" else "OFF", color = if (siteDesktop) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (siteDesktop) A.Emerald else Color(0xFF283446)),
                        contentAlignment = if (siteDesktop) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (siteDesktop) A.EmeraldDeep else A.Muted))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clickable { onToggleSiteDark() }, verticalAlignment = Alignment.CenterVertically) {
                    MoonIcon(A.Gold, A.Card, Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Dark on $siteHost", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (siteDark) "Dark pages on this site" else "Normal colours here", color = A.Muted, fontSize = 11.sp)
                    }
                    Text(if (siteDark) "ON" else "OFF", color = if (siteDark) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (siteDark) A.Emerald else Color(0xFF283446)),
                        contentAlignment = if (siteDark) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (siteDark) A.EmeraldDeep else A.Muted))
                    }
                }
                if (hiddenCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().clickable { onUnhideSite() }, verticalAlignment = Alignment.CenterVertically) {
                        FindIcon(A.Gold, Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Show hidden on $siteHost ($hiddenCount)", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Tap to bring hidden elements back", color = A.Muted, fontSize = 11.sp)
                        }
                        Text("SHOW", color = A.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clickable { onToggleSitePull() }, verticalAlignment = Alignment.CenterVertically) {
                    PlayIcon(A.Gold, Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Pull to refresh on $siteHost", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (sitePullDisabled) "Pull to refresh off here" else "Pull down at the top to refresh", color = A.Muted, fontSize = 11.sp)
                    }
                    Text(if (sitePullDisabled) "OFF" else "ON", color = if (sitePullDisabled) A.Muted else A.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clickable { onOpenPermissions() }, verticalAlignment = Alignment.CenterVertically) {
                    ShieldIcon(A.Gold, Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Permissions on $siteHost", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Camera, microphone, location, notifications", color = A.Muted, fontSize = 11.sp)
                    }
                    Text("\u203A", color = A.Muted, fontSize = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                .clickable { onSetDefaultBrowser() }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlobeIcon(if (isDefaultBrowser) A.Emerald else A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Default browser", color = A.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (isDefaultBrowser) "Aurora is your default browser" else "Aurora isn't your default browser",
                    color = A.Muted,
                    fontSize = 11.sp
                )
            }
            Text("\u203A", color = A.Muted, fontSize = 18.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                .clickable { onOpenSettings() }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlobeIcon(A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Import from Chrome", color = A.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Bookmarks and history from Chrome, or export files", color = A.Muted, fontSize = 11.sp)
            }
            Text("\u203A", color = A.Muted, fontSize = 18.sp)
        }
        if (bookFile) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                    .clickable { onOpenBookworm() }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BookmarkIcon(A.Emerald, Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Open this book in Bookworm", color = A.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Send the PDF or EPUB link straight to Bookworm", color = A.Muted, fontSize = 11.sp)
                }
                Text("\u203A", color = A.Muted, fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        FooterLine("Aurora 2.9 \u00b7 GeckoView engine \u00b7 nothing leaves your phone")
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun MoreTile(label: String, modifier: Modifier = Modifier, highlight: Boolean = false, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape)
            .background(if (highlight) Color(0xFF0F3323) else A.Card)
            .border(1.dp, if (highlight) A.Emerald else A.Line, shape)
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (highlight) A.Emerald else Color(0xFF182334)),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            color = if (highlight) A.Emerald else A.Text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 13.sp
        )
    }
}
