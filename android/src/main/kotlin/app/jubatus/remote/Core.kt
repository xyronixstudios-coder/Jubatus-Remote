// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import androidx.compose.runtime.*
import androidx.core.app.NotificationCompat
import app.jubatus.shared.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.InputStream
import java.util.UUID

data class PcStatus(val cpu: Int, val ramUsed: Int, val ramTotal: Int, val uptime: Int, val volume: Int, val host: String)
data class Loc(val lat: Double, val lon: Double, val address: String, val src: String = "")

object Core {
    lateinit var app: Context
    lateinit var node: Node
    lateinit var themeFile: File
    val theme = MutableStateFlow(ThemeSettings())
    var pc by mutableStateOf<PcStatus?>(null)
    var pcLoc by mutableStateOf<Loc?>(null)
    val received = mutableStateListOf<String>()
    var pair by mutableStateOf<PairReq?>(null)
    var lastLoc: Packet? = null
    var lastBattery: Packet? = null

    @Synchronized fun init(c: Context) {
        if (::node.isInitialized) return
        app = c.applicationContext
        val dir = File(app.filesDir, "jubatus").apply { mkdirs() }
        val idf = File(dir, "device-id")
        val id = if (idf.exists()) idf.readText() else UUID.randomUUID().toString().also { idf.writeText(it) }
        themeFile = File(dir, "theme.json"); theme.value = ThemeSettings.load(themeFile)
        node = Node(DeviceInfo(id, android.os.Build.MODEL, "android"), dir, { p, code -> ask(p, code) }, { s, p, b -> handle(s, p, b) })
        node.nets = { androidNets(app) }
    }
    fun setTheme(t: ThemeSettings) { theme.value = t; t.save(themeFile) }

    fun ackFile(s: Session, p: Packet, ok: Boolean, err: String) {
        val x = p.s("xid"); if (x.isBlank()) return
        node.scope.launch { runCatching { s.send(pkt(T.FILE_ACK, "xid" to x, "ok" to ok, "err" to err)) } }
    }

    private fun notify(id: Int, title: String, text: String, extra: String? = null) {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("alert", "Uyarılar", NotificationManager.IMPORTANCE_HIGH))
        val i = Intent(app, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK; extra?.let { putExtra(it, true) } }
        val pi = PendingIntent.getActivity(app, id, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(id, NotificationCompat.Builder(app, "alert").setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentTitle(title).setContentText(text).setContentIntent(pi).setAutoCancel(true).build())
    }

    private var usbNotified = false
    fun usbHint(plugged: Boolean) {
        if (!plugged || node.sessions.value.isNotEmpty()) { usbNotified = false; return }
        if (usbNotified) return
        usbNotified = true; notify(13, L("usb_tether_hint"), L("usb_tether_btn"), "tether")
    }

    private suspend fun gesture(s: Session, x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        if (!ScreenService.running) return
        val r = RemoteAccessibility.inst
        if (r == null) s.send(pkt(T.NOTICE, "code" to "a11y_off")) else r.swipe(x1, y1, x2, y2, ms)
    }

    private suspend fun ask(peer: DeviceInfo, code: String): Boolean {
        val d = CompletableDeferred<Boolean>(); pair = PairReq(peer, code, d)
        notify(10, "Eşleşme isteği", "${peer.name} • kod $code")
        return try { d.await() } finally { pair = null }
    }

    @SuppressLint("MissingPermission")
    private suspend fun handle(s: Session, p: Packet, body: InputStream) {
        when (p.type) {
            T.PC_STATUS -> pc = PcStatus(p.i("cpu"), p.i("ramUsed"), p.i("ramTotal"), p.i("uptime"), p.i("volume"), p.s("host"))
            T.PC_LOC -> pcLoc = Loc(p.d("lat"), p.d("lon"), p.s("address"), p.s("src"))
            T.FILE -> {
                val dir = app.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)!!
                var f = File(dir, File(p.s("name")).name.ifBlank { "dosya" }); var n = 1
                while (f.exists()) f = File(dir, "${n++}_${File(p.s("name")).name}")
                val tid = Transfers.start(f.name, p.payload, false)
                try { f.outputStream().use { o -> receiveTo(body, o, p.payload) { d -> Transfers.progress(tid, d) } }; Transfers.finish(tid, true) }
                catch (e: Exception) { val m = e.message ?: e.javaClass.simpleName; Transfers.finish(tid, false, m); runCatching { f.delete() }; ackFile(s, p, false, m); return }
                ackFile(s, p, true, "")
                received.add(0, f.absolutePath); notify(11, "Dosya alındı", f.name)
            }
            T.FIND -> {
                node.logLine("telefonu bul isteği alındı")
                notify(14, L("find_ringing_title"), L("find_ringing_text"))
                FindPhone.start(app) { err ->
                    node.logLine(if (err == null) "alarm çalıyor" else "alarm HATASI: $err")
                    node.scope.launch { runCatching { s.send(pkt(T.NOTICE, "code" to if (err == null) "find_ok" else "find_fail")) } }
                }
            }
            T.CLIP -> {
                val t = p.s("text")
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    runCatching { app.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Jubatus", t)) }
                }
                notify(15, L("clip_from_pc"), t.take(80))
            }
            T.MEDIA -> MediaBridge.fromPc(p, body)
            T.MEDIA_CMD -> MediaBridge.command(app, p.s("cmd"), p.d("v"))
            T.NOTICE -> Outbox.toast = L("notice_" + p.s("code")) + (p.s("detail").takeIf { it.isNotBlank() }?.let { " (" + it + ")" } ?: "")
            T.FILE_ACK -> Transfers.ack(p.s("xid").toLongOrNull() ?: -1L, p.s("ok") == "true", p.s("err"))
            T.FIND_STOP -> FindPhone.stop()
            T.CALL_ROUTE -> routeCallAudio(app, p.s("to") == "pc")
            T.CALL_ANSWER -> Calls.act(app, s, true)
            T.CALL_REJECT -> Calls.act(app, s, false)
            T.SCREEN_START -> { ScreenService.quality = p.i("quality").coerceIn(10, 95); ScreenService.scale = p.i("scale").coerceIn(25, 100); ScreenService.fps = p.i("fps").let { if (it == 0) 15 else it.coerceIn(5, 30) }; ScreenService.auto = p.s("auto") == "true"
                if (!ScreenService.running) notify(12, "PC ekranınızı görmek istiyor", "Başlatmak için dokunun", "screen") }
            T.SCREEN_STOP -> app.stopService(Intent(app, ScreenService::class.java))
            T.TAP -> gesture(s, p.d("x").toFloat(), p.d("y").toFloat(), p.d("x").toFloat(), p.d("y").toFloat(), 60)
            T.SWIPE -> gesture(s, p.d("x1").toFloat(), p.d("y1").toFloat(), p.d("x2").toFloat(), p.d("y2").toFloat(), 300)
        }
    }
}

@Suppress("DEPRECATION")
fun androidNets(c: android.content.Context): List<LocalNet> = runCatching {
    val cm = c.getSystemService(android.net.ConnectivityManager::class.java)
    val a = cm.allNetworks.filter { n -> cm.getNetworkCapabilities(n)?.let { c ->
        !c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) && !c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) } ?: true }.flatMap { n ->
        cm.getLinkProperties(n)?.linkAddresses.orEmpty().mapNotNull { la ->
            (la.address as? java.net.Inet4Address)?.takeIf { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?.let { LocalNet(it, la.prefixLength, null) }
        }
    }
    (a + localNets()).distinctBy { it.ip.hostAddress }
}.getOrElse { localNets() }
