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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SEARCH_ENGINES = listOf(
    "duckduckgo" to "DuckDuckGo",
    "google" to "Google",
    "bing" to "Bing",
    "brave" to "Brave",
    "startpage" to "Startpage",
    "ecosia" to "Ecosia"
)

@Composable
fun SettingsSheet(
    engine: String,
    historyCount: Int,
    hasBackup: Boolean,
    lastImport: String,
    importBusy: Boolean,
    isDefaultBrowser: Boolean,
    privateLock: Boolean = false,
    httpsOnly: Boolean = false,
    clearOnExit: Boolean = false,
    sendDnt: Boolean = false,
    homepageUrl: String = "",
    onSaveHomepage: (String) -> Unit = {},
    onExportReading: () -> Unit = {},
    deviceSecure: Boolean = false,
    onTogglePrivateLock: () -> Unit = {},
    onToggleHttpsOnly: () -> Unit = {},
    onToggleClearOnExit: () -> Unit = {},
    onToggleDnt: () -> Unit = {},
    onClearCookies: () -> Unit = {},
    onClearCache: () -> Unit = {},
    onTestNotification: () -> Unit = {},
    onSetDefaultBrowser: () -> Unit,
    onEngine: (String) -> Unit,
    customEngines: List<CustomEngine> = emptyList(),
    onAddEngine: (String, String) -> Boolean = { _, _ -> false },
    onRemoveEngine: (String) -> Unit = {},
    onExport: () -> Unit,
    onExportBookmarks: () -> Unit = {},
    onExportHistory: () -> Unit = {},
    onRestore: () -> Unit,
    onImportRoot: () -> Unit,
    onPickBookmarks: () -> Unit,
    onPickHistory: () -> Unit,
    onClearHistory: () -> Unit,
    onClose: () -> Unit
) {
    var engineName by remember { mutableStateOf("") }
    var engineUrl by remember { mutableStateOf("") }
    var homeUrl by remember { mutableStateOf(homepageUrl) }
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xFF0C1420)).border(1.dp, A.Line, shape)
            .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF2A3648)))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Settings", color = A.Text, fontFamily = A.Serif, fontWeight = FontWeight.Black, fontSize = 24.sp)
                Text("Saved on this phone only", color = A.Muted, fontSize = 12.sp)
            }
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(A.Card).border(1.dp, A.Line, CircleShape).clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("\u2715", color = A.Muted, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("SEARCH ENGINE", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SEARCH_ENGINES.take(3).forEach { (id, label) ->
                EngineChip(label, selected = engine == id, modifier = Modifier.weight(1f)) { onEngine(id) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SEARCH_ENGINES.drop(3).forEach { (id, label) ->
                EngineChip(label, selected = engine == id, modifier = Modifier.weight(1f)) { onEngine(id) }
            }
            if (SEARCH_ENGINES.size < 6) Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Text("HOMEPAGE", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (homeUrl.isEmpty()) Text("Homepage URL (blank for Aurora home)", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                BasicTextField(
                    value = homeUrl,
                    onValueChange = { homeUrl = it },
                    singleLine = true,
                    textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(A.Emerald),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Homepage URL" }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Emerald, RoundedCornerShape(16.dp))
                .clickable { onSaveHomepage(homeUrl) }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Save homepage", color = A.Emerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Text("DEFAULT BROWSER", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlobeIcon(if (isDefaultBrowser) A.Emerald else A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (isDefaultBrowser) "Aurora is your default browser" else "Aurora isn't your default browser",
                    color = if (isDefaultBrowser) A.Emerald else A.Text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Open links from other apps straight in Aurora", color = A.Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (isDefaultBrowser) A.Card else A.Emerald)
                .border(1.dp, if (isDefaultBrowser) A.Line else A.Emerald, RoundedCornerShape(16.dp))
                .clickable { onSetDefaultBrowser() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (isDefaultBrowser) "Default browser settings" else "Make Aurora default browser",
                color = if (isDefaultBrowser) A.Text else A.EmeraldDeep,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
        Spacer(Modifier.height(18.dp))
        Text("PRIVACY", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                .clickable { onTogglePrivateLock() }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IncognitoIcon(if (privateLock) A.Emerald else A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Lock private tabs", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (!deviceSecure) "Set a phone screen lock first"
                    else if (privateLock) "Aurora asks for your screen lock before private tabs"
                    else "Ask for your screen lock before opening private tabs",
                    color = A.Muted,
                    fontSize = 11.sp
                )
            }
            Text(if (privateLock) "ON" else "OFF", color = if (privateLock) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (privateLock) A.Emerald else Color(0xFF283446)),
                contentAlignment = if (privateLock) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (privateLock) A.EmeraldDeep else A.Muted))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                .clickable { onTestNotification() }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DownloadIcon(A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Test notification", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Check that download alerts show on this phone", color = A.Muted, fontSize = 11.sp)
            }
            Text("\u203A", color = A.Muted, fontSize = 18.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                .clickable { onToggleHttpsOnly() }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlobeIcon(if (httpsOnly) A.Emerald else A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("HTTPS-only", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (httpsOnly) "http:// links are upgraded to https"
                    else "http:// links stay as typed",
                    color = A.Muted,
                    fontSize = 11.sp
                )
            }
            Text(if (httpsOnly) "ON" else "OFF", color = if (httpsOnly) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (httpsOnly) A.Emerald else Color(0xFF283446)),
                contentAlignment = if (httpsOnly) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (httpsOnly) A.EmeraldDeep else A.Muted))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                .clickable { onToggleClearOnExit() }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DownloadIcon(if (clearOnExit) A.Emerald else A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Clear on exit", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (clearOnExit) "Cookies, cache and site data are wiped next time Aurora opens"
                    else "Cookies and site data stay until you clear them",
                    color = A.Muted,
                    fontSize = 11.sp
                )
            }
            Text(if (clearOnExit) "ON" else "OFF", color = if (clearOnExit) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (clearOnExit) A.Emerald else Color(0xFF283446)),
                contentAlignment = if (clearOnExit) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (clearOnExit) A.EmeraldDeep else A.Muted))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp))
                .clickable { onToggleDnt() }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShieldIcon(if (sendDnt) A.Emerald else A.Gold, Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Send Do Not Track", color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (sendDnt) "Pages get DNT and GPC headers asking them not to track you"
                    else "No tracking preference is sent to pages",
                    color = A.Muted,
                    fontSize = 11.sp
                )
            }
            Text(if (sendDnt) "ON" else "OFF", color = if (sendDnt) A.Emerald else A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.width(44.dp).height(24.dp).clip(RoundedCornerShape(12.dp)).background(if (sendDnt) A.Emerald else Color(0xFF283446)),
                contentAlignment = if (sendDnt) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(Modifier.padding(horizontal = 3.dp).size(18.dp).clip(CircleShape).background(if (sendDnt) A.EmeraldDeep else A.Muted))
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("BACKUP", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                    .clickable { onExport() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Export backup", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (hasBackup) A.Card else A.Card.copy(alpha = 0.4f))
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable(enabled = hasBackup) { onRestore() }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Restore backup", color = if (hasBackup) A.Text else A.Muted, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Emerald, RoundedCornerShape(16.dp))
                .clickable { onExportBookmarks() }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Export bookmarks.html", color = A.Emerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Saves bookmarks, history, search engine and site settings to Downloads/Aurora and keeps a copy inside Aurora for restoring",
            color = A.Muted,
            fontSize = 11.sp
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Gold, RoundedCornerShape(16.dp))
                .clickable { onExportHistory() }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Export history.html", color = A.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Gold, RoundedCornerShape(16.dp))
                .clickable { onExportReading() }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Export reading.html", color = A.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        Text("IMPORT FROM CHROME", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Emerald)
                .clickable(enabled = !importBusy) { onImportRoot() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(if (importBusy) "Importing from Chrome..." else "Import from Chrome", color = A.EmeraldDeep, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable(enabled = !importBusy) { onPickBookmarks() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Bookmarks.html", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(A.Card)
                    .border(1.dp, A.Line, RoundedCornerShape(16.dp))
                    .clickable(enabled = !importBusy) { onPickHistory() }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("History.json", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "With root, Aurora reads Chrome's own bookmarks and history straight from the phone. Without root, export bookmarks.html from Chrome or History.json from Google Takeout and pick the file. An Aurora history.html export works with the History.json button too.",
            color = A.Muted,
            fontSize = 11.sp
        )
        if (lastImport.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(lastImport, color = A.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(18.dp))
        Text("DATA", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onClearHistory() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Clear history ($historyCount pages)", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onClearCookies() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Clear cookies and site data", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(16.dp)).clickable { onClearCache() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Clear cache", color = A.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        Text("CUSTOM SEARCH ENGINE", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        customEngines.forEach { ce ->
            val sel = engine == "custom:" + ce.name
            Row(
                Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) A.Emerald else A.Card)
                    .border(1.dp, if (sel) A.Emerald else A.Line, RoundedCornerShape(14.dp))
                    .clickable { onEngine("custom:" + ce.name) }.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(ce.name, color = if (sel) A.EmeraldDeep else A.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(ce.url, color = if (sel) A.EmeraldDeep else A.Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "Remove",
                    color = if (sel) A.EmeraldDeep else A.Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .semantics { contentDescription = "Remove custom engine" }
                        .clickable { onRemoveEngine(ce.name) }.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (engineName.isEmpty()) Text("Engine name", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                BasicTextField(
                    value = engineName,
                    onValueChange = { engineName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(A.Emerald),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Engine name" }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (engineUrl.isEmpty()) Text("Engine URL (%s for the query)", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                BasicTextField(
                    value = engineUrl,
                    onValueChange = { engineUrl = it },
                    singleLine = true,
                    textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(A.Emerald),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Engine URL" }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(A.Card)
                .border(1.dp, A.Emerald, RoundedCornerShape(16.dp))
                .clickable {
                    if (onAddEngine(engineName, engineUrl)) {
                        engineName = ""
                        engineUrl = ""
                    }
                }.padding(vertical = 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Add search engine", color = A.Emerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("ABOUT", color = A.Muted, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(A.Card)
                .border(1.dp, A.Line, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Aurora " + BuildConfig.VERSION_NAME, color = A.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("GeckoView 137 engine \u00b7 personal use \u00b7 no accounts, no ads", color = A.Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        FooterLine("Aurora 2.9 \u00b7 GeckoView engine \u00b7 nothing leaves your phone")
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun EngineChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) A.Emerald else A.Card)
            .border(1.dp, if (selected) A.Emerald else A.Line, RoundedCornerShape(14.dp))
            .clickable { onClick() }.padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) A.EmeraldDeep else A.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
