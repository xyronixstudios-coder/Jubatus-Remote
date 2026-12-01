// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.jubatus.shared.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.InputStream
import java.util.UUID
import javax.imageio.ImageIO

data class Notif(val app: String, val title: String, val text: String)
data class CallInfo(val state: String, val number: String, val name: String = "", val since: Long = 0L, val app: String = "")
data class Loc(val lat: Double, val lon: Double, val address: String)

object Core {
    val dir = File(System.getProperty("user.home"), ".config/jubatus-remote").apply { mkdirs() }
    val downloads = File(System.getProperty("user.home"), "Jubatus").apply { mkdirs() }
    private val idFile = File(dir, "device-id")
    private fun host() = runCatching { File("/etc/hostname").readText().trim() }.getOrDefault("linux-pc")
    val me = DeviceInfo(if (idFile.exists()) idFile.readText() else UUID.randomUUID().toString().also { idFile.writeText(it) }, host(), "linux")

    private val themeFile = File(dir, "theme.json")
    val theme = MutableStateFlow(ThemeSettings.load(themeFile))
    fun setTheme(t: ThemeSettings) { theme.value = t; t.save(themeFile) }

    var battery by mutableStateOf(-1); var charging by mutableStateOf(false)
    val notifs = mutableStateListOf<Notif>()
    var call by mutableStateOf<CallInfo?>(null)
    var phoneLoc by mutableStateOf<Loc?>(null)
    var frame by mutableStateOf<ImageBitmap?>(null)
    val received = mutableStateListOf<File>()
    var pair by mutableStateOf<PairReq?>(null)
    var shareIpLoc by mutableStateOf(false)
    var notice by mutableStateOf("")
    private val frames = kotlinx.coroutines.channels.Channel<ByteArray>(kotlinx.coroutines.channels.Channel.CONFLATED)

    val node = Node(me, dir, { p, c -> ask(p, c) }, { s, p, b -> handle(s, p, b) })
    fun phone() = node.sessions.value.firstOrNull { it.peer.platform == "android" }
    fun toPhone(p: Packet) { phone()?.let { s -> node.scope.launch { runCatching { s.send(p) } } } }

    private suspend fun ask(peer: DeviceInfo, code: String): Boolean {
        val d = CompletableDeferred<Boolean>(); pair = PairReq(peer, code, d)
        Linux.notify("Jubatus Remote eşleşme isteği", "${peer.name} • kod $code")
        return try { d.await() } finally { pair = null }
    }

    fun start() {
        node.start()
        BtBridge.start()
        PcLoc.init()
        Clip.watch()
        Media.start()
        node.scope.launch { for (b in frames) { runCatching { ImageIO.read(b.inputStream())?.toComposeImageBitmap() }.getOrNull()?.let { frame = it } } }
        node.scope.launch {
            var last = ""; var lastRev = ""
            while (true) {
                delay(4000)
                if (node.sessions.value.isNotEmpty() || !Linux.has("adb")) continue
                val d = Linux.run("adb", "devices")?.lines()?.drop(1)?.filter { it.isNotBlank() }?.joinToString { it.replace("\t", ":") } ?: ""
                if (d != last) { last = d; node.logLine("kablo/adb: " + d.ifBlank { "telefon yok" }) }
                if (d.contains(":device")) { val r: String = Linux.adbReverse() ?: "hata"; if (r != lastRev) { lastRev = r; node.logLine("adb reverse: $r") } }
            }
        }
        node.scope.launch {
            while (true) {
                delay(3000)
                val st = Linux.status()
                node.broadcast(pkt(T.PC_STATUS, "cpu" to st.cpu, "ramUsed" to st.ramUsed, "ramTotal" to st.ramTotal,
                    "uptime" to st.uptimeMin, "volume" to st.volume, "host" to st.host))
            }
        }
        node.scope.launch {
            while (true) {
                delay(60_000)
                if (shareIpLoc) Linux.ipLocation()?.let { j ->
                    fun d(k: String) = j[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    fun s(k: String) = j[k]?.jsonPrimitive?.contentOrNull ?: ""
                    node.broadcast(pkt(T.PC_LOC, "lat" to d("latitude"), "lon" to d("longitude"), "address" to "${s("city")}, ${s("region")}, ${s("country")}"))
                }
            }
        }
    }

    fun ackFile(s: Session, p: Packet, ok: Boolean, err: String) {
        val x = p.s("xid"); if (x.isBlank()) return
        node.scope.launch { runCatching { s.send(pkt(T.FILE_ACK, "xid" to x, "ok" to ok, "err" to err)) } }
    }

    fun sendFile(f: File) {
        val s = phone() ?: run { notice = L("phone_not_connected"); return }
        val id = Transfers.start(f.name, f.length(), true)
        node.scope.launch {
            try {
                f.inputStream().use { s.send(pkt(T.FILE, "name" to f.name, "xid" to id, payload = f.length()), it) { d -> Transfers.progress(id, d) } }
                Transfers.sent(id)
            } catch (e: Exception) { Transfers.finish(id, false, e.message ?: e.javaClass.simpleName) }
        }
    }

    private suspend fun handle(s: Session, p: Packet, body: InputStream) {
        when (p.type) {
            T.BATTERY -> { battery = p.i("level"); charging = p.s("charging") == "true" }
            T.NOTIF -> { notifs.add(0, Notif(p.s("app"), p.s("title"), p.s("text"))); if (notifs.size > 50) notifs.removeLast()
                Linux.notify("${p.s("app")}: ${p.s("title")}", p.s("text")) }
            T.CALL -> {
                val st = p.s("state")
                if (st == "idle") { Linux.ringStop(); call = null }
                else {
                    val prev = call
                    val since = if (st == "offhook") (prev?.takeIf { it.state == "offhook" }?.since ?: System.currentTimeMillis()) else 0L
                    call = CallInfo(st, p.s("number").ifBlank { prev?.number ?: "" }, p.s("name").ifBlank { prev?.name ?: "" }, since, p.s("app").ifBlank { prev?.app ?: "" })
                    if (st == "ringing") Linux.ringStart() else Linux.ringStop()
                }
            }
            T.LOCATION -> phoneLoc = Loc(p.d("lat"), p.d("lon"), p.s("address"))
            T.FILE -> {
                if (p.s("fling") == "true") { Fling.receive(s, p, body); return }
                val name = File(p.s("name")).name.ifBlank { "dosya" }
                var f = File(downloads, name); var n = 1
                while (f.exists()) f = File(downloads, "${f.nameWithoutExtension}($n).${f.extension}".removeSuffix(".").also { n++ })
                val tid = Transfers.start(f.name, p.payload, false)
                try { f.outputStream().use { o -> receiveTo(body, o, p.payload) { d -> Transfers.progress(tid, d) } }; Transfers.finish(tid, true) }
                catch (e: Exception) { val m = e.message ?: e.javaClass.simpleName; Transfers.finish(tid, false, m); runCatching { f.delete() }; ackFile(s, p, false, m); return }
                ackFile(s, p, true, "")
                received.add(0, f); Linux.notify("Dosya alındı", f.name)
            }
            T.FRAME -> if (p.payload in 1..8_000_000) frames.trySend(body.readNBytes(p.payload.toInt()))
            T.NOTICE -> { val m = L("notice_" + p.s("code")) + (p.s("detail").takeIf { it.isNotBlank() }?.let { "\n" + it } ?: ""); notice = m; node.scope.launch { delay(15000); if (notice == m) notice = "" } }
            "btinfo" -> BtAudio.phoneBtName = p.s("name")
            T.CLIP -> Clip.fromPhone(p.s("text"))
            T.MEDIA -> Media.fromPhone(p, body)
            T.MEDIA_CMD -> Media.command(p.s("cmd"), p.d("v"))
            T.FILE_ACK -> Transfers.ack(p.s("xid").toLongOrNull() ?: -1L, p.s("ok") == "true", p.s("err"))
            T.VOL_SET -> Linux.setVolume(p.i("percent"))
            T.MOVE -> Linux.move(p.i("dx"), p.i("dy"))
            T.CLICK -> Linux.click(p.s("button") == "right")
            T.SCROLL -> Linux.scroll(p.i("dy"))
            T.PC_CMD -> Linux.command(p.s("cmd"))   // yalnızca beyaz liste: lock, suspend
        }
    }
}
