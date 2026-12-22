package com.ace.aurora

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AddressBar(
    address: String,
    privateTab: Boolean,
    loading: Boolean,
    secure: Boolean,
    bookmarked: Boolean,
    onGo: (String) -> Unit,
    onAskPally: () -> Unit,
    onReload: () -> Unit = {},
    onStop: () -> Unit = {},
    onToggleBookmark: () -> Unit = {},
    onFocusChange: (Boolean) -> Unit = {},
    onTextChange: (String) -> Unit = {},
    dismissTick: Int = 0
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(address)) }
    val sink = remember { FocusRequester() }
    LaunchedEffect(address) {
        if (!focused) field = TextFieldValue(address)
    }
    fun dropKeyboard() {
        focused = false
        onFocusChange(false)
        try {
            sink.requestFocus()
        } catch (_: Throwable) {
            focusManager.clearFocus(force = true)
        }
        keyboard?.hide()
    }
    LaunchedEffect(dismissTick) {
        if (dismissTick > 0) dropKeyboard()
    }
    LaunchedEffect(focused) {
        if (focused) field = field.copy(selection = TextRange(0, field.text.length))
    }
    fun submit() {
        val t = field.text.trim()
        if (t.isNotEmpty()) {
            onGo(t)
            field = TextFieldValue(t)
            dropKeyboard()
        }
    }
    Column(
        Modifier.fillMaxWidth().background(if (privateTab) A.Graphite else Color.Transparent)
    ) {
        if (privateTab) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, top = 6.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IncognitoIcon(A.Gold, Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Incognito", color = A.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f).height(1.dp).background(A.GraphiteLine))
                Spacer(Modifier.width(8.dp))
                Text("Private browsing", color = A.Emerald, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        Row(
            Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp))
                .background(if (privateTab) A.Graphite2 else A.Card)
                .border(1.dp, if (focused) A.Emerald else if (privateTab) A.Gold.copy(alpha = 0.60f) else A.Line, RoundedCornerShape(23.dp))
                .padding(start = 13.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                privateTab -> IncognitoIcon(A.Gold, Modifier.size(16.dp))
                secure -> LockIcon(A.Emerald, Modifier.size(15.dp))
                else -> GlobeIcon(A.Muted, Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (field.text.isEmpty() && !focused) {
                    Text("Search or type a URL", color = A.Muted, fontSize = 13.sp, maxLines = 1)
                }
                BasicTextField(
                    value = field,
                    onValueChange = { field = it; onTextChange(it.text) },
                    singleLine = true,
                    textStyle = TextStyle(color = A.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(A.Emerald),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    modifier = Modifier.fillMaxWidth()
                        .semantics {
                            contentDescription = if (field.text.isEmpty()) "Address bar, Search or type a URL" else "Address bar"
                        }
                        .onKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                submit()
                                true
                            } else {
                                false
                            }
                        }.onFocusChanged { st ->
                            val now = st.isFocused
                            if (now && !focused) {
                                field = field.copy(selection = TextRange(0, field.text.length))
                            }
                            if (now != focused) {
                                focused = now
                                onFocusChange(now)
                            }
                        }
                )
            }
            if (focused && field.text.isNotEmpty()) {
                Spacer(Modifier.width(2.dp))
                Box(
                    Modifier.size(24.dp).clip(CircleShape).clickable {
                        field = TextFieldValue("")
                        onTextChange("")
                    }.semantics { contentDescription = "Clear address" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("\u2715", color = A.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (address.isNotBlank()) {
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.size(28.dp).clip(CircleShape).clickable { if (loading) onStop() else onReload() }
                        .semantics { contentDescription = if (loading) "Stop loading" else "Reload page" },
                    contentAlignment = Alignment.Center
                ) {
                    if (loading) {
                        Text("\u2715", color = A.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else {
                        ReloadIcon(A.Muted, Modifier.size(16.dp))
                    }
                }
                Box(
                    Modifier.size(28.dp).clip(CircleShape).clickable { onToggleBookmark() }
                        .semantics { contentDescription = if (bookmarked) "Remove bookmark" else "Bookmark this page" },
                    contentAlignment = Alignment.Center
                ) {
                    StarIcon(if (bookmarked) A.Gold else A.Muted, filled = bookmarked, modifier = Modifier.size(17.dp))
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.height(46.dp).clip(RoundedCornerShape(23.dp))
                .background(Brush.horizontalGradient(listOf(A.Emerald, Color(0xFF25B06C))))
                .clickable { dropKeyboard(); onAskPally() }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SparkIcon(A.EmeraldDeep, Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Ask Pally", color = A.EmeraldDeep, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.size(1.dp).focusRequester(sink).focusable())
        }
    }
}

@Composable
fun PageTabs(
    tabs: List<TabState>,
    activeId: String,
    onPick: (TabState) -> Unit,
    onClose: (TabState) -> Unit,
    onNew: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(tabs, key = { it.id }) { tab ->
                val selected = tab.id == activeId
                Row(
                    Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (selected) A.Emerald else if (tab.isPrivate) A.Graphite2 else A.Card2)
                        .border(1.dp, if (selected) A.Emerald else if (tab.isPrivate) A.Gold.copy(alpha = 0.55f) else A.Line, RoundedCornerShape(18.dp))
                        .clickable { onPick(tab) }
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tab.isPrivate) {
                        IncognitoIcon(if (selected) A.EmeraldDeep else A.Gold, Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        tab.label,
                        color = if (selected) A.EmeraldDeep else A.Text,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 110.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).clickable { onClose(tab) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("\u2715", color = if (selected) A.EmeraldDeep else A.Muted, fontSize = 11.sp)
                    }
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(A.Card2)
                .border(1.dp, A.Line, CircleShape).clickable { onNew() },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = A.Emerald, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun BottomNav(
    tabCount: Int,
    privateTab: Boolean = false,
    privateCount: Int = 0,
    downloadsBadge: String? = null,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onTabs: () -> Unit,
    onDownloads: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(22.dp))
            .background(if (privateTab) A.Graphite else A.Card2)
            .border(1.dp, if (privateTab) A.Gold.copy(alpha = 0.45f) else A.Line, RoundedCornerShape(22.dp)).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val dim = if (privateTab) A.Spy else A.Muted
        NavBtn("Back", Modifier.weight(1f), onClick = onBack) { BackIcon(dim, Modifier.size(21.dp)) }
        NavBtn("Forward", Modifier.weight(1f), onClick = onForward) { ForwardIcon(dim, Modifier.size(21.dp)) }
        NavBtn("Home", Modifier.weight(1f), onClick = onHome) { HomeIcon(if (privateTab) A.Gold else A.Emerald, Modifier.size(21.dp)) }
        if (privateTab) {
            NavBtn("Tabs", Modifier.weight(1f), desc = "Incognito tabs", onClick = onTabs) {
                Row(
                    Modifier.clip(RoundedCornerShape(13.dp)).background(A.Graphite2)
                        .border(1.dp, A.Emerald, RoundedCornerShape(13.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IncognitoIcon(A.Gold, Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(privateCount.toString(), color = A.Emerald, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
        } else {
            NavBtn("Tabs", Modifier.weight(1f), badge = tabCount.toString(), onClick = onTabs) { TabsIcon(A.Text, Modifier.size(21.dp)) }
        }
        NavBtn("Downloads", Modifier.weight(1f), badge = downloadsBadge, onClick = onDownloads) { DownloadIcon(if (downloadsBadge != null) A.Emerald else if (privateTab) A.Spy else A.Muted, Modifier.size(21.dp)) }
        NavBtn("More", Modifier.weight(1f), onClick = onMore) { MoreIcon(A.Gold, Modifier.size(21.dp)) }
    }
}

@Composable
fun NavBtn(label: String, modifier: Modifier = Modifier, badge: String? = null, desc: String? = null, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val descText = desc
    Column(
        modifier.clip(RoundedCornerShape(14.dp))
            .then(if (descText != null) Modifier.semantics { contentDescription = descText } else Modifier)
            .clickable { onClick() }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            icon()
            if (badge != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(16.dp).clip(CircleShape).background(A.Gold),
                    contentAlignment = Alignment.Center
                ) {
                    Text(badge, color = A.Ink, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(label, color = A.Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ReloadIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.12f
        drawArc(color = color, startAngle = -50f, sweepAngle = 300f, useCenter = false, topLeft = Offset(w * 0.14f, h * 0.14f), size = Size(w * 0.72f, h * 0.72f), style = Stroke(sw, cap = StrokeCap.Round))
        val p = Path()
        p.moveTo(w * 0.78f, h * 0.08f)
        p.lineTo(w * 0.86f, h * 0.36f)
        p.lineTo(w * 0.58f, h * 0.34f)
        p.close()
        drawPath(p, color)
    }
}

@Composable
fun StarIcon(color: Color, filled: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val p = Path()
        val cx = w * 0.50f
        val cy = h * 0.52f
        val outer = w * 0.44f
        val inner = outer * 0.44f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val a = Math.toRadians((-90 + i * 36).toDouble())
            val x = cx + (r * Math.cos(a)).toFloat()
            val y = cy + (r * Math.sin(a)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        if (filled) drawPath(p, color) else drawPath(p, color, style = Stroke(w * 0.09f))
    }
}

@Composable
fun FooterLine(text: String) {
    Text(
        text = text,
        color = A.Muted.copy(alpha = 0.75f),
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}
