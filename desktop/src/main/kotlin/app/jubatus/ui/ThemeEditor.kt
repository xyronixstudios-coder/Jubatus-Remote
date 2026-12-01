// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.ui

import androidx.compose.foundation.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.jubatus.shared.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Upload
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

val swatches = listOf(0xFF7C4DFF, 0xFF2979FF, 0xFF00BFA5, 0xFF43A047, 0xFFFFB300, 0xFFFF6E40, 0xFFE91E63, 0xFFD50000, 0xFF263238, 0xFFFFFFFF)

/** Zemin açıksa siyah, koyuysa beyaz yazı. */
fun on(c: Color) = if (c.luminance() > .45f) Color(0xFF0B0B0F) else Color(0xFFF5F5F7)

fun scheme(t: ThemeSettings, dark: Boolean): ColorScheme {
    val bg = when {
        t.background != 0L -> Color(t.background)
        t.mode == "amoled" -> Color.Black
        dark -> Color(0xFF0E1014)
        else -> Color(0xFFF4F6FA)
    }
    val fg = on(bg)
    val p = Color(t.primary); val s = Color(t.secondary); val tr = Color(t.tertiary)
    val pc = lerp(bg, p, .28f); val sc = lerp(bg, s, .28f)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p, onPrimary = on(p), primaryContainer = pc, onPrimaryContainer = on(pc),
        secondary = s, onSecondary = on(s), secondaryContainer = sc, onSecondaryContainer = on(sc),
        tertiary = tr, onTertiary = on(tr),
        background = bg, onBackground = fg, surface = bg, onSurface = fg,
        surfaceVariant = lerp(bg, fg, .07f), onSurfaceVariant = fg,
        surfaceContainerLowest = lerp(bg, fg, .02f), surfaceContainerLow = lerp(bg, fg, .04f),
        surfaceContainer = lerp(bg, fg, .07f), surfaceContainerHigh = lerp(bg, fg, .10f), surfaceContainerHighest = lerp(bg, fg, .13f),
        outline = fg.copy(alpha = .5f), outlineVariant = fg.copy(alpha = .2f), inverseSurface = fg, inverseOnSurface = bg, surfaceTint = p,
    )
}

val LocalGlass = compositionLocalOf { false }
val LocalBackdrop = compositionLocalOf<@Composable () -> Unit> { {} }
val LocalRootSize = compositionLocalOf { IntSize.Zero }

@Composable
fun Aurora(cs: ColorScheme) {
    Box(Modifier.fillMaxSize().background(cs.background).drawBehind {
        val w = size.width; val h = size.height; val r = maxOf(w, h)
        drawRect(Brush.radialGradient(listOf(cs.primary.copy(.60f), Color.Transparent), Offset(w * .12f, h * .08f), r * .65f))
        drawRect(Brush.radialGradient(listOf(cs.secondary.copy(.50f), Color.Transparent), Offset(w * .92f, h * .35f), r * .60f))
        drawRect(Brush.radialGradient(listOf(cs.tertiary.copy(.45f), Color.Transparent), Offset(w * .40f, h * 1.0f), r * .65f))
    })
}

/** blurred: arka plan resminin küçültülüp bulanıklaştırılmış hali (platform koduna ait). */
@Composable
fun AppRoot(cs: ColorScheme, t: ThemeSettings, bg: ImageBitmap?, blurred: ImageBitmap?, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = cs) {
        BoxWithConstraints(Modifier.fillMaxSize().background(cs.background)) {
            val w = constraints.maxWidth; val h = constraints.maxHeight
            val backdrop: @Composable () -> Unit = {
                if (blurred != null) Image(blurred, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
                else Aurora(cs)
            }
            CompositionLocalProvider(LocalGlass provides t.glass, LocalBackdrop provides backdrop,
                LocalRootSize provides IntSize(w, h), LocalContentColor provides cs.onBackground) {
                if (bg != null) {
                    Image(bg, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (!t.glass) Box(Modifier.fillMaxSize().background(cs.background.copy(alpha = .62f)))
                } else if (t.glass) Aurora(cs)
                content()
            }
        }
    }
}

/** Liquid Glass: bulanık zemin, ışık yansıması, parlak kenar, yumuşak gölge. */
@Composable
fun GlassBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(28.dp), content: @Composable BoxScope.() -> Unit) {
    val backdrop = LocalBackdrop.current; val rs = LocalRootSize.current; val d = LocalDensity.current
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    var pos by remember { mutableStateOf(IntOffset.Zero) }
    Box(modifier.shadow(14.dp, shape, ambientColor = Color.Black.copy(.30f), spotColor = Color.Black.copy(.30f)).clip(shape)
        .onGloballyPositioned { val o = it.positionInRoot(); pos = IntOffset(o.x.roundToInt(), o.y.roundToInt()) }) {
        Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopStart, unbounded = true)
            .requiredSize(with(d) { rs.width.toDp() }, with(d) { rs.height.toDp() })
            .offset { IntOffset(-pos.x, -pos.y) }) { backdrop() }
        if (dark) Box(Modifier.matchParentSize().background(Color.Black.copy(.20f)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            listOf(Color.White.copy(if (dark) .16f else .50f), Color.White.copy(if (dark) .05f else .22f)))))
        Box(Modifier.matchParentSize().drawBehind {
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(.35f), Color.Transparent), Offset(size.width * .12f, 0f), size.width * .5f),
                radius = size.width * .5f, center = Offset(size.width * .12f, 0f))
        })
        Box(Modifier.matchParentSize().border(1.2.dp, Brush.linearGradient(
            listOf(Color.White.copy(.80f), Color.White.copy(.08f), Color.White.copy(.30f))), shape))
        content()
    }
}

@Composable
fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val body: @Composable ColumnScope.() -> Unit = {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); content()
    }
    if (LocalGlass.current) GlassBox(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = body)
    } else Card(Modifier.fillMaxWidth().padding(bottom = 14.dp), shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceVariant.copy(alpha = .94f), contentColor = cs.onSurface)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = body)
    }
}

@Composable
fun Banner(connected: Boolean, title: String, sub: String) {
    val cs = MaterialTheme.colorScheme
    val row: @Composable RowScope.() -> Unit = {
        Box(Modifier.size(14.dp).clip(CircleShape).background(if (connected) Color(0xFF2ECC71) else Color(0xFFE0A100)))
        Spacer(Modifier.width(14.dp))
        Column { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text(sub) }
    }
    if (LocalGlass.current) GlassBox(Modifier.fillMaxWidth().padding(bottom = 14.dp), RoundedCornerShape(32.dp)) {
        Box(Modifier.background(cs.primary.copy(.22f))) { Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, content = row) }
    } else Card(Modifier.fillMaxWidth().padding(bottom = 14.dp), shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = cs.primaryContainer, contentColor = cs.onPrimaryContainer)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, content = row)
    }
}

@Composable
fun Avatar(icon: ImageVector) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(46.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = cs.onPrimaryContainer)
    }
}

@Composable
fun EmptyState(icon: ImageVector, text: String) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = .5f))
        Text(text, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .7f))
    }
}

@Composable
fun BatteryRing(level: Int, charging: Boolean) {
    val c = when { charging -> Color(0xFF2ECC71); level in 0..20 -> Color(0xFFE53935); else -> MaterialTheme.colorScheme.primary }
    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(progress = { level.coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxSize(), color = c,
            trackColor = c.copy(alpha = .2f), strokeWidth = 9.dp)
        Text(if (level < 0) "…" else "$level%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorRow(label: String, value: Long, onChange: (Long) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            swatches.forEach { c ->
                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                    .border(if (c == value) 3.dp else 1.dp, if (c == value) MaterialTheme.colorScheme.onSurface else Color.Gray, CircleShape)
                    .clickable { onChange(c) })
            }
            var hex by remember(value) { mutableStateOf("%06X".format(value and 0xFFFFFF)) }
            OutlinedTextField(hex, {
                hex = it.take(6).uppercase()
                if (hex.length == 6) hex.toLongOrNull(16)?.let { v -> onChange(0xFF000000 or v) }
            }, Modifier.width(120.dp), singleLine = true, prefix = { Text("#") })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeEditor(t: ThemeSettings, onChange: (ThemeSettings) -> Unit, pickImage: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Panel(L("language")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                I18n.langs.forEach { k -> FilterChip(t.lang == k, { onChange(t.copy(lang = k)) }, { Text(I18n.names[k] ?: k) }) }
            }
        }
        Panel(L("theme")) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "theme_system", "dark" to "theme_dark", "light" to "theme_light", "amoled" to "theme_amoled").forEach { (k, l) ->
                    FilterChip(t.mode == k, { onChange(t.copy(mode = k)) }, { Text(L(l)) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(t.glass, { onChange(t.copy(glass = it)) }); Spacer(Modifier.width(12.dp))
                Column { Text(L("glass"), fontWeight = FontWeight.Bold); Text(L("glass_hint"), style = MaterialTheme.typography.bodySmall) }
            }
            ColorRow(L("color_primary"), t.primary) { onChange(t.copy(primary = it)) }
            ColorRow(L("color_secondary"), t.secondary) { onChange(t.copy(secondary = it)) }
            ColorRow(L("color_tertiary"), t.tertiary) { onChange(t.copy(tertiary = it)) }
            ColorRow(L("color_bg"), t.background.takeIf { it != 0L } ?: 0xFF000000) { onChange(t.copy(background = it)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(pickImage) { Text(L("bg_pick")) }
                OutlinedButton({ onChange(t.copy(bgImage = "")) }) { Text(L("bg_clear")) }
                OutlinedButton({ onChange(ThemeSettings(lang = t.lang)) }) { Text(L("reset")) }
            }
        }
    }
}

@Composable
fun Diag(lines: List<String>, onRescan: () -> Unit = {}) {
    val cb = LocalClipboardManager.current
    Panel("Tanılama / Diagnostics") {
        if (lines.isEmpty()) Text("—")
        lines.takeLast(18).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        Button(onRescan) { Text(L("rescan")) }
        TextButton({ cb.setText(AnnotatedString(lines.joinToString("\n"))) }) { Text("Kopyala / Copy") }
    }
}

/** Cam modunda sayfa geçişi: yaylanarak büyüyen / sönen. */
@Composable
fun <S> Page(state: S, glass: Boolean, content: @Composable (S) -> Unit) {
    if (!glass) { content(state); return }
    AnimatedContent(targetState = state, transitionSpec = {
        (fadeIn(animationSpec = tween(320, delayMillis = 80)) + scaleIn(animationSpec = spring(dampingRatio = .55f, stiffness = 260f), initialScale = .9f)) togetherWith
            (fadeOut(animationSpec = tween(140)) + scaleOut(animationSpec = tween(180), targetScale = 1.04f))
    }, label = "page") { s -> Column(Modifier.fillMaxWidth()) { content(s) } }
}

/** Damla gibi akan seçim göstergesi: öndeki kenar hızlı, arkadaki yavaş; arada gerilip büzülür. */
@Composable
fun GlassNav(items: List<Pair<String, ImageVector>>, selected: Int, onSelect: (Int) -> Unit, vertical: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val d = LocalDensity.current
    val starts = remember(items.size) { mutableStateListOf<Float>().apply { repeat(items.size) { add(0f) } } }
    val sizes = remember(items.size) { mutableStateListOf<Float>().apply { repeat(items.size) { add(0f) } } }
    val cross = remember { mutableStateOf(0f) }
    val a = remember { Animatable(0f) }
    val b = remember { Animatable(0f) }
    var prev by remember { mutableStateOf(-1) }
    val ts = starts.getOrElse(selected) { 0f }
    val ss = sizes.getOrElse(selected) { 0f }
    LaunchedEffect(selected, ts, ss) {
        if (ss <= 0f) return@LaunchedEffect
        val e = ts + ss
        if (prev < 0) { a.snapTo(ts); b.snapTo(e); prev = selected; return@LaunchedEffect }
        val fwd = selected >= prev; prev = selected
        val fast = spring<Float>(dampingRatio = .52f, stiffness = 650f)
        val slow = spring<Float>(dampingRatio = .62f, stiffness = 170f)
        launch { a.animateTo(ts, if (fwd) slow else fast) }
        launch { b.animateTo(e, if (fwd) fast else slow) }
    }
    val len = (b.value - a.value).coerceAtLeast(0f)
    val stretch = (len - ss).coerceAtLeast(0f)
    val inset = with(d) { minOf(9f, stretch / 14f).toDp() }
    val shape = RoundedCornerShape(50)
    Box(modifier) {
        if (ss > 0f && cross.value > 0f) {
            val ind = if (vertical)
                Modifier.offset { IntOffset(0, a.value.roundToInt()) }.height(with(d) { len.toDp() }).width(with(d) { cross.value.toDp() }).padding(horizontal = inset)
            else
                Modifier.offset { IntOffset(a.value.roundToInt(), 0) }.width(with(d) { len.toDp() }).height(with(d) { cross.value.toDp() }).padding(vertical = inset)
            Box(ind.clip(shape)
                .background(Brush.verticalGradient(listOf(cs.primary.copy(.42f), cs.primary.copy(.16f))))
                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.85f), Color.White.copy(.10f), Color.White.copy(.40f))), shape))
        }
        val item: @Composable (Int, Modifier) -> Unit = { i, m ->
            val isSel = i == selected
            Column(m.onGloballyPositioned { c ->
                val p = c.positionInParent()
                val s0 = if (vertical) p.y else p.x
                val z0 = (if (vertical) c.size.height else c.size.width).toFloat()
                val x0 = (if (vertical) c.size.width else c.size.height).toFloat()
                if (starts[i] != s0) starts[i] = s0
                if (sizes[i] != z0) sizes[i] = z0
                if (cross.value != x0) cross.value = x0
            }.clip(shape).clickable(remember { MutableInteractionSource() }, null) { onSelect(i) }.padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(items[i].second, items[i].first, tint = if (isSel) cs.primary else cs.onSurface.copy(.8f))
                Text(items[i].first, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    color = if (isSel) cs.primary else cs.onSurface.copy(.8f), fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
            }
        }
        if (vertical) Column(Modifier.fillMaxWidth()) { items.forEachIndexed { i, _ -> item(i, Modifier.fillMaxWidth()) } }
        else Row(Modifier.fillMaxWidth()) { items.forEachIndexed { i, _ -> item(i, Modifier.weight(1f)) } }
    }
}

fun fmtBytes(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1_048_576 -> "${b / 1024} KB"
    b < 1_073_741_824 -> "%.1f MB".format(b / 1_048_576.0)
    else -> "%.2f GB".format(b / 1_073_741_824.0)
}

fun fmtTime(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

/** Gönderme / alma ilerlemesi: yüzde, hız ve hata metni. */
@Composable
fun TransferBar(modifier: Modifier = Modifier) {
    val list by Transfers.list.collectAsState()
    if (list.isEmpty()) return
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(600); now = System.currentTimeMillis() } }
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.takeLast(3).forEach { XferCard(it, now) }
    }
}

@Composable
private fun XferCard(x: Xfer, now: Long) {
    val cs = MaterialTheme.colorScheme
    val fail = x.state == "fail"; val done = x.state == "ok"; val ack = x.state == "ack"
    val bg = when { fail -> cs.errorContainer; done -> Color(0xFF1B5E20); else -> cs.primaryContainer }
    val fg = when { fail -> cs.onErrorContainer; done -> Color.White; else -> cs.onPrimaryContainer }
    val el = ((if (x.t1 > 0) x.t1 else now) - x.t0).coerceAtLeast(1)
    val speed = x.done * 1000.0 / el
    val pct = if (x.total > 0) (x.done * 100 / x.total).toInt().coerceIn(0, 100) else -1
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (x.up) Icons.Default.Upload else Icons.Default.Download, null)
                Column(Modifier.weight(1f)) {
                    Text(x.name, maxLines = 1, fontWeight = FontWeight.Bold)
                    Text(when {
                        fail -> L("xfer_failed")
                        done -> "${L("xfer_done")} • ${fmtBytes(x.total)}"
                        ack -> L("xfer_verifying")
                        else -> "${L(if (x.up) "xfer_sending" else "xfer_receiving")} • ${fmtBytes(x.done)}" +
                            (if (x.total > 0) " / ${fmtBytes(x.total)}" else "") + " • ${fmtBytes(speed.toLong())}/s"
                    }, style = MaterialTheme.typography.bodySmall)
                }
                Text(when { fail -> "✕"; pct >= 0 -> "$pct%"; else -> "…" }, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                if (fail || done) IconButton({ Transfers.dismiss(x.id) }) { Icon(Icons.Default.Close, null) }
            }
            if (!fail && !done) {
                if (pct >= 0) LinearProgressIndicator({ pct / 100f }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (fail && x.error.isNotBlank()) Text(x.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Cover(art: ImageBitmap?, size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(Color(0xFF2A2A30)), contentAlignment = Alignment.Center) {
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Default.MusicNote, null, Modifier.size(size / 2), tint = Color.White.copy(alpha = .7f))
    }
}

@Composable
private fun Equalizer(on: Boolean) {
    val t = rememberInfiniteTransition(label = "eq")
    Row(Modifier.height(18.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(380, 520, 450).forEachIndexed { i, ms ->
            val h by t.animateFloat(.25f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse), label = "b$i")
            Box(Modifier.width(3.dp).fillMaxHeight(if (on) h else .25f).clip(RoundedCornerShape(2.dp)).background(Color(0xFF30D158)))
        }
    }
}

/** iPhone "dinamik ada" tarzı hap: küçükken şarkı adı, tıklayınca kapak, ilerleme ve kontroller. */
@Composable
fun IslandView(m: MediaInfo, art: ImageBitmap?, expanded: Boolean, onToggle: () -> Unit, onCmd: (String) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (expanded) 34.dp else 30.dp)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(expanded, m.playing) { while (expanded && m.playing) { delay(500); now = System.currentTimeMillis() } }
    val live = remember(now, m) { m.livePos() }
    Box(modifier.animateContentSize(spring(dampingRatio = .62f, stiffness = 380f)).clip(shape).background(Color.Black)
        .border(1.dp, Color.White.copy(alpha = .14f), shape).clickable(onClick = onToggle)) {
        if (!expanded) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp).widthIn(min = 200.dp, max = 300.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Cover(art, 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(m.title.ifBlank { "—" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    Text(m.artist, color = Color.White.copy(alpha = .65f), fontSize = 11.sp, maxLines = 1)
                }
                Equalizer(m.playing)
            }
        } else {
            Column(Modifier.padding(16.dp).width(310.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Cover(art, 64.dp)
                    Column(Modifier.weight(1f)) {
                        Text(m.title.ifBlank { "—" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2)
                        Text(m.artist, color = Color.White.copy(alpha = .7f), fontSize = 13.sp, maxLines = 1)
                        Text(m.player + " • " + (if (m.src == "pc") "PC" else L("this_phone")), color = Color.White.copy(alpha = .5f), fontSize = 11.sp, maxLines = 1)
                    }
                    Equalizer(m.playing)
                }
                if (m.dur > 0) Column {
                    LinearProgressIndicator({ (live.toFloat() / m.dur).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Color.White, trackColor = Color.White.copy(alpha = .2f))
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(fmtTime(live), color = Color.White.copy(alpha = .6f), fontSize = 11.sp)
                        Text(fmtTime(m.dur), color = Color.White.copy(alpha = .6f), fontSize = 11.sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ onCmd("prev") }) { Icon(Icons.Default.SkipPrevious, null, Modifier.size(32.dp), tint = Color.White) }
                    Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White).clickable { onCmd("toggle") }, contentAlignment = Alignment.Center) {
                        Icon(if (m.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(32.dp), tint = Color.Black)
                    }
                    IconButton({ onCmd("next") }) { Icon(Icons.Default.SkipNext, null, Modifier.size(32.dp), tint = Color.White) }
                }
            }
        }
    }
}
