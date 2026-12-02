// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import app.jubatus.shared.*
import app.jubatus.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK && r.data != null)
            startForegroundService(Intent(this, ScreenService::class.java).putExtra("code", r.resultCode).putExtra("data", r.data))
    }
    private val lnp = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        Core.node.logLine("yerel ağ izni: " + if (r.values.all { it }) "verildi" else "VERİLMEDİ"); Core.node.rescan() }
    fun requestScreen() = capture.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    fun openTether() {
        try { startActivity(Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")) }
        catch (e: Exception) { startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
    }
    private fun handle(i: Intent) { Outbox.ingest(this, i); if (i.getBooleanExtra("screen", false)) requestScreen(); if (i.getBooleanExtra("tether", false)) openTether() }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge(); Core.init(this); Onboard.init()
        runCatching { startForegroundService(Intent(this, JubatusService::class.java)) }
        handle(intent)
        if (Build.VERSION.SDK_INT >= 36 && checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK") != PackageManager.PERMISSION_GRANTED)
            lnp.launch(arrayOf("android.permission.ACCESS_LOCAL_NETWORK"))
        setContent { App(this) }
    }
}

private val tabs = listOf("nav_devices" to Icons.Default.Devices, "nav_pc" to Icons.Default.Computer, "nav_phone" to Icons.Default.PhoneAndroid,
    "nav_location" to Icons.Default.LocationOn, "nav_settings" to Icons.Default.Settings)

private fun shrink(raw: Bitmap): Bitmap {
    val tw = maxOf(16, raw.width / 28); var b = raw
    while (b.width > tw * 2) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
    return Bitmap.createScaledBitmap(b, tw, maxOf(16, raw.height / 28), true)
}

@Composable
fun App(act: MainActivity) {
    val t by Core.theme.collectAsState()
    I18n.apply(t.lang)
    val ctx = LocalContext.current
    val dark = when (t.mode) { "dark", "amoled" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val cs = scheme(t, dark)
    val sess0 by Core.node.sessions.collectAsState()
    LaunchedEffect(sess0.isNotEmpty()) { if (sess0.isNotEmpty() && Onboard.show) Onboard.finish() }
    var tab by remember { mutableStateOf(0) }
    val raw = remember(t.bgImage) { if (t.bgImage.isBlank()) null else runCatching { BitmapFactory.decodeFile(t.bgImage, BitmapFactory.Options().apply { inSampleSize = 2 }) }.getOrNull() }
    val bg = remember(raw) { raw?.asImageBitmap() }
    val blurred = remember(raw) { raw?.let { shrink(it).asImageBitmap() } }
    val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        u?.let { ctx.contentResolver.openInputStream(it)?.use { i -> val f = File(ctx.filesDir, "bg_${System.currentTimeMillis()}.img"); f.outputStream().use { o -> i.copyTo(o) }
            Core.setTheme(t.copy(bgImage = f.absolutePath)) } } }
    key(t.lang) {
        AppRoot(cs, t, bg, blurred) {
            Scaffold(containerColor = Color.Transparent, contentColor = cs.onBackground, bottomBar = {
                if (t.glass) GlassBox(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp), RoundedCornerShape(36.dp)) {
                    GlassNav(tabs.map { L(it.first) to it.second }, tab, { tab = it }, vertical = false, modifier = Modifier.padding(6.dp))
                } else NavigationBar(containerColor = cs.surfaceVariant.copy(alpha = .92f), contentColor = cs.onSurface) {
                    tabs.forEachIndexed { i, (n, ic) -> NavigationBarItem(tab == i, { tab = i }, { Icon(ic, L(n)) }, label = { Text(L(n)) }) } }
            }) { pad ->
                Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
                    Page(tab, t.glass) { tab -> when (tab) { 0 -> Devices(act); 1 -> PcTab(); 2 -> PhoneTab(act); 3 -> LocTab()
                        else -> { ThemeEditor(t, Core::setTheme) { pickBg.launch(arrayOf("image/*")) }
                            PairedDevices(Core.node.trust, Core.node.sessions.collectAsState().value.map { it.peerPin }.toSet(), Perm.FOR_PHONE) { Core.node.forget(it) }
                                OutlinedButton({ Onboard.show = true }) { Text(L("ob_guide")) }
                                OutlinedButton({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("GPL-3.0 • GitHub") }
                                OutlinedButton({ Core.node.forgetAll() }) { Text(L("reset_pairs")) } } } }
                }
            }
            FlingLayer()
            Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.TopCenter) { Column(horizontalAlignment = Alignment.CenterHorizontally) { PhoneIsland(); TransferBar() } }
            if (Onboard.show) Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Onboarding(isPc = false, qr = null,
                    onCopy = { t -> runCatching { ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Jubatus", t)) } },
                    onOpen = { u -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                    onShare = { t -> runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                    onPerms = { tab = 2; Onboard.finish() }, onFinish = { Onboard.finish() })
            }
            Core.pair?.let { r -> AlertDialog({}, title = { Text(L("pair_title")) },
                text = { Text(L("pair_text").format(r.peer.name, r.peer.platform, r.code)) },
                confirmButton = { Button({ r.answer.complete(true) }) { Text(L("yes")) } },
                dismissButton = { OutlinedButton({ r.answer.complete(false) }) { Text(L("no")) } }) }
            if (FindPhone.active) AlertDialog({}, title = { Text(L("find_ringing_title")) }, text = { Text(L("find_ringing_text")) },
                confirmButton = { Button({ FindPhone.stop() }) { Text(L("mute")) } })
        }
    }
}

@Composable fun Devices(act: MainActivity) {
    val sess by Core.node.sessions.collectAsState(); val near by Core.node.nearby.collectAsState()
    Banner(sess.isNotEmpty(), if (sess.isNotEmpty()) L("status_on") else L("status_off"), if (sess.isEmpty()) Core.node.me.name else sess.joinToString { it.peer.name })
    Diag(Core.node.log.collectAsState().value) { Core.node.rescan() }
    Panel(L("connected")) {
        if (sess.isEmpty()) Text(L("none_connected"))
        sess.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) { Avatar(Icons.Default.Computer); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text(s.peer.name, fontWeight = FontWeight.Bold); Text(s.peer.platform, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton({ s.close() }) { Text(L("disconnect")) } } }
    }
    Panel(L("nearby")) {
        near.values.filter { n -> sess.none { it.peer.id == n.info.id } }.forEach { n -> Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(Icons.Default.Wifi); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(n.info.name, fontWeight = FontWeight.Bold); Text(n.host, style = MaterialTheme.typography.bodySmall) }
            Button({ Core.node.connect(n.host, n.port) }) { Text(L("connect")) } } }
        Text(L("nearby_hint"), style = MaterialTheme.typography.bodySmall)
    }
    Panel(L("cable_bt")) {
        Text(L("cable_tip"), style = MaterialTheme.typography.bodySmall)
        Button({ act.openTether() }) { Icon(Icons.Default.Usb, null); Text("  " + L("usb_tether_btn")) }
        Text(L("bt_tip"), style = MaterialTheme.typography.bodySmall)
        var ip by remember { mutableStateOf("") }
        OutlinedTextField(ip, { ip = it }, Modifier.fillMaxWidth(), label = { Text(L("ip_label")) }, singleLine = true)
        Button({ if (ip.isNotBlank()) Core.node.connect(ip.trim()) }) { Icon(Icons.Default.Bluetooth, null); Text("  " + L("connect")) }
    }
}

@Composable fun PcTab() {
    val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    val pc = Core.pc
    if (pc == null && Core.node.sessions.collectAsState().value.isEmpty()) { EmptyState(Icons.Default.Computer, L("pc_not_connected")); return }
    MediaPanel()
    Panel(L("pc_status")) {
        if (pc == null) Text(L("waiting")) else {
            Text(pc.host, style = MaterialTheme.typography.titleMedium)
            Text("CPU %${pc.cpu}"); LinearProgressIndicator({ pc.cpu / 100f }, Modifier.fillMaxWidth())
            Text("RAM ${pc.ramUsed}/${pc.ramTotal} MB"); LinearProgressIndicator({ pc.ramUsed.toFloat() / pc.ramTotal.coerceAtLeast(1) }, Modifier.fillMaxWidth())
            Text("${L("uptime")}: ${pc.uptime / 60} h ${pc.uptime % 60} min")
        }
    }
    Panel(L("pc_volume")) {
        var v by remember(pc?.volume) { mutableStateOf((pc?.volume ?: 50).coerceIn(0, 100).toFloat()) }
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.VolumeUp, null); Slider(v, { v = it; Core.node.broadcast(pkt(T.VOL_SET, "percent" to v.roundToInt())) }, valueRange = 0f..100f, modifier = Modifier.weight(1f)); Text("${v.roundToInt()}") }
    }
    Panel(L("touchpad")) {
        Box(Modifier.fillMaxWidth().height(230.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = .15f), RoundedCornerShape(20.dp))
            .pointerInput(Unit) { detectTapGestures { Core.node.broadcast(pkt(T.CLICK, "button" to "left")) } }
            .pointerInput(Unit) { detectDragGestures { c, d -> c.consume(); Core.node.broadcast(pkt(T.MOVE, "dx" to (d.x * 1.6f).roundToInt(), "dy" to (d.y * 1.6f).roundToInt())) } }) {
            Text(L("touchpad_hint"), Modifier.align(Alignment.Center))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ Core.node.broadcast(pkt(T.CLICK, "button" to "left")) }, Modifier.weight(1f)) { Text(L("left")) }
            Button({ Core.node.broadcast(pkt(T.CLICK, "button" to "right")) }, Modifier.weight(1f)) { Text(L("right")) }
            OutlinedButton({ Core.node.broadcast(pkt(T.SCROLL, "dy" to -3)) }) { Text("▲") }
            OutlinedButton({ Core.node.broadcast(pkt(T.SCROLL, "dy" to 3)) }) { Text("▼") }
        }
    }
    Panel(L("file_power")) {
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u ?: return@rememberLauncherForActivityResult
            val s = Core.node.sessions.value.firstOrNull() ?: return@rememberLauncherForActivityResult
            var name = "file"; var size = 0L
            ctx.contentResolver.query(u, null, null, null, null)?.use { c -> if (c.moveToFirst()) { name = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)); size = c.getLong(c.getColumnIndexOrThrow(OpenableColumns.SIZE)) } }
            if (size <= 0L) { Outbox.add(ctx, listOf(u)); return@rememberLauncherForActivityResult }
            sc.launch(kotlinx.coroutines.Dispatchers.IO) { ctx.contentResolver.openInputStream(u)?.use { run { val st = it; val id = Transfers.start(name, size, true); try { s.send(pkt(T.FILE, "name" to name, "xid" to id, payload = size), st) { d -> Transfers.progress(id, d) }; Transfers.sent(id) } catch (e: Exception) { Transfers.finish(id, false, e.message ?: e.javaClass.simpleName) } } } } }
        Button({ pick.launch(arrayOf("*/*")) }) { Icon(Icons.Default.FileUpload, null); Text("  " + L("send_pc_file")) }
        val pickMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { us -> Outbox.add(ctx, us) }
        Button({ pickMany.launch(arrayOf("*/*")) }) { Icon(Icons.Default.Send, null); Text("  " + L("fling_btn")) }
        OutlinedButton({ Outbox.sendClipboard(ctx) }) { Icon(Icons.Default.ContentPaste, null); Text("  " + L("clip_to_pc")) }
        var ask by remember { mutableStateOf<String?>(null) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ ask = "lock" }) { Icon(Icons.Default.Lock, null); Text(" " + L("lock")) }
            OutlinedButton({ ask = "suspend" }) { Icon(Icons.Default.Bedtime, null); Text(" " + L("sleep")) }
        }
        ask?.let { c -> AlertDialog({ ask = null }, title = { Text(L("areyousure")) }, text = { Text(if (c == "lock") L("lock") else L("sleep")) },
            confirmButton = { Button({ Core.node.broadcast(pkt(T.PC_CMD, "cmd" to c)); ask = null }) { Text(L("yes")) } },
            dismissButton = { OutlinedButton({ ask = null }) { Text(L("no")) } }) }
        Text(L("downloads_note").format(Core.received.size), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable fun Check(label: String, ok: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Cancel, null, tint = if (ok) Color(0xFF2ECC71) else Color(0xFFE53935))
    Spacer(Modifier.width(8.dp)); Text(label)
}

@Composable fun PhoneTab(act: MainActivity) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        runCatching { ctx.startForegroundService(Intent(ctx, JubatusService::class.java)) }; tick++ }
    fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    @Suppress("UNUSED_EXPRESSION") tick
    Panel(L("perms")) {
        Text(L("perm_restricted"), style = MaterialTheme.typography.bodySmall)
        OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) }) { Text("App info") }
        Check(L("nav_location"), has(Manifest.permission.ACCESS_FINE_LOCATION))
        Check(L("perm_localnet"), Build.VERSION.SDK_INT < 36 || has("android.permission.ACCESS_LOCAL_NETWORK"))
        Check("Bluetooth", Build.VERSION.SDK_INT < 31 || has(Manifest.permission.BLUETOOTH_CONNECT))
        Check(L("perm_notif_access"), NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName))
        Check(L("perm_a11y"), RemoteAccessibility.inst != null)
        Check(L("perm_battery"), ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName))
        Button({ perms.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.BLUETOOTH_CONNECT, "android.permission.ACCESS_LOCAL_NETWORK")) }) { Text(L("perm_basic")) }
        OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text(L("perm_notif_access")) }
        OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text(L("perm_a11y")) }
        OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }) { Text(L("perm_battery")) }
    }
    Panel(L("screen_title")) {
        Button({ act.requestScreen() }) { Icon(Icons.Default.Cast, null); Text("  " + L("share_screen")) }
        OutlinedButton({ ctx.stopService(Intent(ctx, ScreenService::class.java)) }) { Text(L("stop")) }
    }
}

@Composable fun LocTab() {
    val ctx = LocalContext.current
    fun open(lat: Double, lon: Double) = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    Panel("PC • " + L("nav_location")) {
        val l = Core.pcLoc
        if (l == null || l.address.isBlank()) Text(L("pc_not_shared")) else {
            Text(l.address, fontWeight = FontWeight.Bold)
            Text(if (l.src == "ip") L("loc_approx") else L("loc_manual"), style = MaterialTheme.typography.bodySmall)
            Button({ open(l.lat, l.lon) }) { Icon(Icons.Default.LocationOn, null); Text("  " + L("open_map")) }
        }
    }
    Panel(L("this_phone")) {
        val l = Core.lastLoc
        if (l == null) Text(L("loc_waiting")) else {
            Text(l.s("address").ifBlank { L("no_addr") }, fontWeight = FontWeight.Bold); Text("%.4f, %.4f".format(l.d("lat"), l.d("lon")))
            Button({ open(l.d("lat"), l.d("lon")) }) { Icon(Icons.Default.LocationOn, null); Text("  " + L("open_map")) }
        }
    }
}
