// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.jubatus.shared.*
import app.jubatus.ui.*
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

fun main() = application {
    LaunchedEffect(Unit) { Core.start() }
    CatchWindow()
    IslandWindow()
    Window(onCloseRequest = ::exitApplication, title = "Jubatus Remote", icon = painterResource("logo.png"),
        state = rememberWindowState(width = 1160.dp, height = 760.dp)) { App() }
}

private fun pick(title: String): File? {
    val d = FileDialog(null as Frame?, title, FileDialog.LOAD).apply { isVisible = true }
    return d.file?.let { File(d.directory, it) }
}

private fun tinyBlur(s: BufferedImage): ImageBitmap {
    val w = maxOf(16, s.width / 28); val h = maxOf(16, s.height / 28)
    val d = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    d.createGraphics().apply { drawImage(s.getScaledInstance(w, h, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null); dispose() }
    return d.toComposeImageBitmap()
}

private val tabs: List<Pair<String, ImageVector>> = listOf(
    "nav_devices" to Icons.Default.Devices, "nav_phone" to Icons.Default.PhoneAndroid, "nav_files" to Icons.Default.Folder,
    "nav_screen" to Icons.Default.Cast, "nav_notifs" to Icons.Default.Notifications, "nav_location" to Icons.Default.LocationOn,
    "nav_media" to Icons.Default.MusicNote, "nav_settings" to Icons.Default.Settings)

@Composable
fun App() {
    val t by Core.theme.collectAsState()
    I18n.apply(t.lang)
    val dark = when (t.mode) { "dark", "amoled" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val cs = scheme(t, dark)
    val sess0 by Core.node.sessions.collectAsState()
    LaunchedEffect(sess0.isNotEmpty()) { if (sess0.isNotEmpty() && Onboard.show) Onboard.finish() }
    var tab by remember { mutableStateOf(0) }
    val src = remember(t.bgImage) { if (t.bgImage.isBlank()) null else runCatching { ImageIO.read(File(t.bgImage)) }.getOrNull() }
    val bg = remember(src) { src?.toComposeImageBitmap() }
    val blurred = remember(src) { src?.let { tinyBlur(it) } }
    key(t.lang) {
        AppRoot(cs, t, bg, blurred) {
            Row(Modifier.fillMaxSize()) {
                if (t.glass) GlassBox(Modifier.fillMaxHeight().width(96.dp).padding(10.dp), RoundedCornerShape(32.dp)) {
                    Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource("logo.png"), null, Modifier.padding(top = 14.dp).size(48.dp))
                        Text("Jubatus", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                        GlassNav(tabs.map { L(it.first) to it.second }, tab, { tab = it }, vertical = true, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                } else NavigationRail(containerColor = cs.surfaceVariant.copy(alpha = .85f), contentColor = cs.onSurface) {
                    Image(painterResource("logo.png"), null, Modifier.padding(top = 14.dp).size(48.dp))
                    Text("Jubatus", fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 14.dp))
                    tabs.forEachIndexed { i, (n, ic) -> NavigationRailItem(tab == i, { tab = i }, { Icon(ic, L(n)) }, label = { Text(L(n)) }) }
                }
                Box(Modifier.weight(1f).padding(24.dp)) {
                    Page(tab, t.glass) { tab -> when (tab) { 0 -> Devices(); 1 -> PhoneTab(); 2 -> Files(); 3 -> Mirror(); 4 -> Notifs(); 5 -> Location(); 6 -> MediaTab()
                        else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                            ThemeEditor(t, Core::setTheme) { pick(L("bg_pick"))?.let { f -> Core.setTheme(t.copy(bgImage = f.absolutePath)) } }
                            PairedDevices(Core.node.trust, Core.node.sessions.collectAsState().value.map { it.peerPin }.toSet(), Perm.FOR_PC) { Core.node.forget(it) }
                            OutlinedButton({ Onboard.show = true }) { Text(L("ob_guide")) }
                            OutlinedButton({ runCatching { Desktop.getDesktop().browse(java.net.URI(REPO_URL)) } }) { Text("GPL-3.0 • GitHub") }
                            OutlinedButton({ Core.node.forgetAll() }) { Text(L("reset_pairs")) }
                        } } }
                }
            }
            if (Core.notice.isNotBlank()) Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.BottomCenter) {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = cs.inverseSurface, contentColor = cs.inverseOnSurface)) {
                    Text(Core.notice, Modifier.padding(horizontal = 22.dp, vertical = 14.dp), fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) { TransferBar(Modifier.width(400.dp)) }
            if (Onboard.show) Onboarding(isPc = true, qr = remember { qrImage(APK_URL) }, onCopy = { Clip.copy(it) },
                onOpen = { u -> runCatching { Desktop.getDesktop().browse(java.net.URI(u)) } }, onShare = {}, onPerms = {}, onFinish = { Onboard.finish() })
            Core.pair?.let { r ->
                AlertDialog(onDismissRequest = {}, title = { Text(L("pair_title")) },
                    text = { Text(L("pair_text").format(r.peer.name, r.peer.platform, r.code)) },
                    confirmButton = { Button({ r.answer.complete(true) }) { Text(L("yes")) } },
                    dismissButton = { OutlinedButton({ r.answer.complete(false) }) { Text(L("no")) } })
            }
        }
    }
}

@Composable fun Devices() = Column(Modifier.verticalScroll(rememberScrollState())) {
    val sess by Core.node.sessions.collectAsState(); val near by Core.node.nearby.collectAsState()
    Banner(sess.isNotEmpty(), if (sess.isNotEmpty()) L("status_on") else L("status_off"),
        if (sess.isEmpty()) Core.me.name else sess.joinToString { it.peer.name })
    Diag(Core.node.log.collectAsState().value) { Core.node.rescan() }
    Panel(L("connected")) {
        if (sess.isEmpty()) Text(L("none_connected"))
        sess.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(if (s.peer.platform == "android") Icons.Default.PhoneAndroid else Icons.Default.Computer); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(s.peer.name, fontWeight = FontWeight.Bold); Text(s.peer.platform, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton({ s.close() }) { Text(L("disconnect")) } } }
    }
    Panel(L("nearby")) {
        near.values.filter { n -> sess.none { it.peer.id == n.info.id } }.forEach { n ->
            Row(verticalAlignment = Alignment.CenterVertically) { Avatar(Icons.Default.Wifi); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text(n.info.name, fontWeight = FontWeight.Bold); Text(n.host, style = MaterialTheme.typography.bodySmall) }
                Button({ Core.node.connect(n.host, n.port) }) { Text(L("connect")) } } }
        Text(L("nearby_hint"), style = MaterialTheme.typography.bodySmall)
    }
    Panel(L("cable_bt")) {
        Text(L("cable_tip"), style = MaterialTheme.typography.bodySmall)
        Text(L("bt_tip"), style = MaterialTheme.typography.bodySmall)
        Button({ Linux.adbReverse() }) { Icon(Icons.Default.Usb, null); Spacer(Modifier.width(8.dp)); Text(L("usb_prepare")) }
        var ip by remember { mutableStateOf("") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(ip, { ip = it }, label = { Text(L("ip_label")) }, singleLine = true, modifier = Modifier.weight(1f))
            Button({ if (ip.isNotBlank()) Core.node.connect(ip.trim()) }) { Icon(Icons.Default.Bluetooth, null); Spacer(Modifier.width(6.dp)); Text(L("connect")) }
        }
    }
}

@Composable fun PhoneTab() = Column(Modifier.verticalScroll(rememberScrollState())) {
    val sess by Core.node.sessions.collectAsState()
    val ph = sess.firstOrNull { it.peer.platform == "android" }
    if (ph == null) { EmptyState(Icons.Default.PhoneAndroid, L("phone_not_connected")); return@Column }
    var confirm by remember { mutableStateOf(false) }
    Banner(true, ph.peer.name, L("status_on"))
    Panel(L("battery")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            BatteryRing(Core.battery, Core.charging)
            Text(if (Core.battery < 0) L("waiting") else if (Core.charging) L("charging") else "%${Core.battery}")
        }
    }
    Panel(L("find_phone")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ confirm = true }) { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text(L("find_btn")) }
            OutlinedButton({ Core.toPhone(pkt(T.FIND_STOP)) }) { Text(L("stop_sound")) }
        }
    }
    Core.call?.let { c -> Panel(L("call")) {
        Text("${if (c.state == "ringing") L("ringing") else L("in_call")}: ${c.number.ifBlank { L("unknown_number") }}", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.state == "ringing") Button({ Core.toPhone(pkt(T.CALL_ANSWER)) }) { Icon(Icons.Default.Call, null); Text(" " + L("answer")) }
            OutlinedButton({ Core.toPhone(pkt(T.CALL_REJECT)) }) { Icon(Icons.Default.CallEnd, null); Text(" " + if (c.state == "ringing") L("reject") else L("hangup")) }
        } } }
    if (confirm) AlertDialog({ confirm = false }, title = { Text(L("areyousure")) }, text = { Text(L("find_confirm_text")) },
        confirmButton = { Button({ Core.toPhone(pkt(T.FIND)); confirm = false }) { Text(L("yes")) } },
        dismissButton = { OutlinedButton({ confirm = false }) { Text(L("no")) } })
}

@Composable fun Files() = Column(Modifier.verticalScroll(rememberScrollState())) {
    Panel(L("send_to_phone")) {
        Button({ pick(L("pick_send"))?.let(Core::sendFile) }) { Icon(Icons.Default.FileUpload, null); Spacer(Modifier.width(8.dp)); Text(L("pick_send")) }
        Text("${L("received_dir")}: ${Core.downloads.absolutePath}", style = MaterialTheme.typography.bodySmall)
    }
    Panel(L("clip_title")) {
        Button({ Clip.toPhone() }) { Icon(Icons.Default.ContentPaste, null); Spacer(Modifier.width(8.dp)); Text(L("clip_to_phone")) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(Clip.auto, { Clip.auto = it }); Spacer(Modifier.width(10.dp))
            Column { Text(L("clip_auto")); Text(L("clip_auto_hint"), style = MaterialTheme.typography.bodySmall) }
        }
        Clip.history.take(5).forEach { t -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.take(90), Modifier.weight(1f), maxLines = 1); TextButton({ Clip.copy(t) }) { Text(L("clip_copy")) } } }
    }
    Panel(L("received")) {
        if (Core.received.isEmpty()) Text("—")
        Core.received.forEach { f -> Row(verticalAlignment = Alignment.CenterVertically) { Avatar(Icons.Default.Folder); Spacer(Modifier.width(12.dp))
            TextButton({ runCatching { Desktop.getDesktop().open(f) } }) { Text(f.name) } } }
    }
}

@Composable fun Mirror() = Column(Modifier.verticalScroll(rememberScrollState())) {
    var preset by remember { mutableStateOf("q_auto") }
    fun start(p: String) {
        val (q, s, f) = when (p) { "q_low" -> Triple(35, 50, 10); "q_med" -> Triple(60, 75, 15); "q_high" -> Triple(80, 100, 20); else -> Triple(70, 100, 15) }
        Core.toPhone(pkt(T.SCREEN_START, "quality" to q, "scale" to s, "fps" to f, "auto" to (p == "q_auto")))
    }
    Panel(L("screen_title")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("q_auto", "q_low", "q_med", "q_high").forEach { k ->
                FilterChip(preset == k, { preset = k; if (Core.frame != null) start(k) }, { Text(L(k)) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ start(preset) }) { Text(L("start_apply")) }
            OutlinedButton({ Core.toPhone(pkt(T.SCREEN_STOP)); Core.frame = null }) { Text(L("stop")) }
        }
        if (Core.notice.isNotBlank()) Text(Core.notice, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        Text(L("screen_hint"), style = MaterialTheme.typography.bodySmall)
    }
    val f = Core.frame
    if (f == null) EmptyState(Icons.Default.Cast, L("no_stream")) else {
        Box(Modifier.height(660.dp).clip(RoundedCornerShape(36.dp)).background(Color(0xFF050505)).padding(10.dp)) {
            Image(f, null, Modifier.fillMaxHeight().aspectRatio(f.width.toFloat() / f.height).clip(RoundedCornerShape(26.dp))
                .pointerInput(Unit) { detectTapGestures { o -> Core.toPhone(pkt(T.TAP, "x" to o.x / size.width, "y" to o.y / size.height)) } }
                .pointerInput(Unit) {
                    var a = Offset.Zero; var b = Offset.Zero
                    detectDragGestures(onDragStart = { a = it; b = it }, onDrag = { c, _ -> b = c.position },
                        onDragEnd = { Core.toPhone(pkt(T.SWIPE, "x1" to a.x / size.width, "y1" to a.y / size.height, "x2" to b.x / size.width, "y2" to b.y / size.height)) })
                })
        }
    }
}

@Composable fun Notifs() {
    if (Core.notifs.isEmpty()) { EmptyState(Icons.Default.Notifications, L("notifs_empty")); return }
    LazyColumn { items(Core.notifs.toList()) { n -> Panel(n.app) { Text(n.title, fontWeight = FontWeight.Bold); Text(n.text) } } }
}

@Composable fun Location() = Column(Modifier.verticalScroll(rememberScrollState())) {
    Panel(L("phone_where")) {
        val l = Core.phoneLoc
        if (l == null) Text(L("loc_waiting")) else {
            Text(l.address.ifBlank { L("no_addr") }, style = MaterialTheme.typography.titleMedium)
            Text("%.5f, %.5f".format(l.lat, l.lon), style = MaterialTheme.typography.bodySmall)
            Button({ runCatching { Desktop.getDesktop().browse(java.net.URI("https://www.openstreetmap.org/?mlat=${l.lat}&mlon=${l.lon}#map=17/${l.lat}/${l.lon}")) } }) {
                Icon(Icons.Default.LocationOn, null); Spacer(Modifier.width(6.dp)); Text(L("open_map")) }
        }
    }
    Panel(L("pc_loc")) {
        OutlinedTextField(PcLoc.address, { PcLoc.address = it }, Modifier.fillMaxWidth(), label = { Text(L("pc_addr_label")) })
        Button({ PcLoc.apply(PcLoc.address) }) { Text(L("pc_addr_save")) }
        if (PcLoc.status.isNotBlank()) Text(PcLoc.status, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(PcLoc.useIp, { PcLoc.useIp = it; if (it && PcLoc.address.isBlank()) PcLoc.viaIp() }); Spacer(Modifier.width(10.dp)); Text(L("share_ip_loc"))
        }
        Text(L("share_ip_hint"), style = MaterialTheme.typography.bodySmall)
    }
}
