// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import app.jubatus.shared.*
import app.jubatus.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Toolkit
import java.io.File
import java.io.InputStream
import javax.imageio.ImageIO

object Media {
    var phone by mutableStateOf<MediaInfo?>(null)
    var phoneArt by mutableStateOf<ImageBitmap?>(null)
    var pc by mutableStateOf<MediaInfo?>(null)
    var islandOn by mutableStateOf(true)
    var pinned by mutableStateOf(false)
    var missing by mutableStateOf(false)
    private var player = ""
    private var lastSig = ""; private var lastTrack = ""; private var lastBeat = 0L; private var lastSessions = 0
    private var vol = 0; private var volAt = 0L

    fun start() {
        Core.node.scope.launch {
            var tick = 0; var warned = false
            while (true) {
                delay(1000)
                if (tick++ % 10 == 0) missing = Linux.run("which", "playerctl") == null
                if (missing) {
                    if (!warned) { warned = true; Core.node.logLine("medya: playerctl yok (sudo apt install playerctl)") }
                    if (pc != null) pc = null
                    continue
                }
                runCatching { poll() }
            }
        }
    }

    private fun poll() {
        val n = Core.node.sessions.value.count { it.peer.platform == "android" }
        val newSession = n > lastSessions; lastSessions = n
        val out = Linux.run("playerctl", "-a", "metadata", "--format",
            "{{status}}\t{{title}}\t{{artist}}\t{{playerName}}\t{{position}}\t{{mpris:length}}\t{{mpris:artUrl}}")
        val rows = out?.lines()?.map { it.split("\t") }?.filter { it.size >= 7 } ?: emptyList()
        val r = rows.firstOrNull { it[0] == "Playing" } ?: rows.firstOrNull()
        if (r == null) {
            if (pc != null || lastSig != "none" || newSession) { pc = null; player = ""; lastSig = "none"; lastTrack = ""; push(null, null) }
            return
        }
        player = r[3]
        val playing = r[0] == "Playing"
        val pos = (r[4].toDoubleOrNull() ?: 0.0).toLong() / 1000
        val dur = (r[5].toDoubleOrNull() ?: 0.0).toLong() / 1000
        val now = System.currentTimeMillis()
        if (now - volAt > 4000) { vol = Linux.getVolume().coerceAtLeast(0); volAt = now }
        val info = MediaInfo("pc", r[1], r[2], r[3], playing, pos, dur, vol)
        pc = info
        val sig = "${info.key}|$playing|$vol"
        if (!(sig != lastSig || newSession || (playing && now - lastBeat > 3000))) return
        lastSig = sig; lastBeat = now
        var art: ByteArray? = null
        if (info.key != lastTrack || newSession) {
            lastTrack = info.key
            art = runCatching { val f = File(java.net.URI(r[6])); if (f.length() in 1..400_000) f.readBytes() else null }.getOrNull()
        }
        push(info, art)
    }

    private fun push(i: MediaInfo?, art: ByteArray?) {
        val kv: Array<Pair<String, Any?>> = if (i == null) arrayOf("src" to "pc", "title" to "", "playing" to false)
        else arrayOf("src" to "pc", "title" to i.title, "artist" to i.artist, "player" to i.player,
            "playing" to i.playing, "pos" to i.pos, "dur" to i.dur, "vol" to i.vol)
        Core.node.sessions.value.filter { it.peer.platform == "android" }.forEach { s ->
            Core.node.scope.launch { runCatching { if (art != null) s.sendBytes(T.MEDIA, art, *kv) else s.send(pkt(T.MEDIA, *kv)) } }
        }
    }

    fun fromPhone(p: Packet, body: InputStream) {
        val bytes = if (p.payload in 1..600_000) body.readNBytes(p.payload.toInt()) else null
        val m = mediaFrom(p)
        if (m.title.isBlank() && !m.playing) { phone = null; phoneArt = null; return }
        if (bytes != null) phoneArt = runCatching { ImageIO.read(bytes.inputStream())?.toComposeImageBitmap() }.getOrNull()
        else if (phone?.key != m.key) phoneArt = null
        phone = m
    }

    /** Bu PC'deki oynatıcıyı yönetir (telefon da bunu çağırır). */
    fun command(cmd: String, v: Double) {
        val opt: Array<String> = if (player.isNotBlank()) arrayOf("-p", player) else emptyArray()
        fun pc(vararg a: String) = Linux.run("playerctl", *opt, *a)
        when (cmd) {
            "toggle" -> pc("play-pause"); "play" -> pc("play"); "pause" -> pc("pause")
            "next" -> pc("next"); "prev" -> pc("previous")
            "seek" -> pc("position", "%.1f".format(v / 1000.0).replace(',', '.'))
            "vol" -> Linux.setVolume(v.toInt())
        }
        lastSig = ""
    }
}

@Composable
fun MediaTab() {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    @Suppress("UNUSED_EXPRESSION") tick
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Panel(L("media_pc")) {
            val m = Media.pc
            if (Media.missing) Text(L("media_need_playerctl"), color = MaterialTheme.colorScheme.error)
            if (m == null) Text(L("media_nothing")) else {
                Text(m.title, fontWeight = FontWeight.Bold); Text(m.artist); Text(m.player, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ Media.command("prev", 0.0) }) { Icon(Icons.Default.SkipPrevious, null) }
                    FilledIconButton({ Media.command("toggle", 0.0) }) { Icon(if (m.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null) }
                    IconButton({ Media.command("next", 0.0) }) { Icon(Icons.Default.SkipNext, null) }
                }
            }
        }
        Panel(L("media_phone")) {
            val ph = Media.phone
            if (ph == null) Text(L("media_nothing")) else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                        val a = Media.phoneArt
                        if (a != null) Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Default.MusicNote, null, Modifier.size(36.dp))
                    }
                    Column { Text(ph.title, fontWeight = FontWeight.Bold); Text(ph.artist); Text(ph.player, style = MaterialTheme.typography.bodySmall) }
                }
                if (ph.dur > 0) {
                    var drag by remember { mutableStateOf<Float?>(null) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(fmtTime(ph.livePos()), style = MaterialTheme.typography.bodySmall)
                        Slider(drag ?: (ph.livePos().toFloat() / ph.dur).coerceIn(0f, 1f), { drag = it }, Modifier.weight(1f),
                            onValueChangeFinished = { drag?.let { f -> Core.toPhone(pkt(T.MEDIA_CMD, "cmd" to "seek", "v" to (f * ph.dur).toLong())) }; drag = null })
                        Text(fmtTime(ph.dur), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ Core.toPhone(pkt(T.MEDIA_CMD, "cmd" to "prev")) }) { Icon(Icons.Default.SkipPrevious, null) }
                    FilledIconButton({ Core.toPhone(pkt(T.MEDIA_CMD, "cmd" to "toggle")) }) { Icon(if (ph.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null) }
                    IconButton({ Core.toPhone(pkt(T.MEDIA_CMD, "cmd" to "next")) }) { Icon(Icons.Default.SkipNext, null) }
                }
                var v by remember(ph.vol) { mutableStateOf(ph.vol / 100f) }
                Text(L("media_phone_vol"), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VolumeUp, null)
                    Slider(v, { v = it }, Modifier.weight(1f), onValueChangeFinished = { Core.toPhone(pkt(T.MEDIA_CMD, "cmd" to "vol", "v" to (v * 100).toInt())) })
                }
            }
        }
        Panel(L("media_island")) {
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(Media.islandOn, { Media.islandOn = it }); Spacer(Modifier.width(10.dp)); Text(L("media_island_show")) }
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(Media.pinned, { Media.pinned = it }); Spacer(Modifier.width(10.dp)); Text(L("media_island_pin")) }
        }
    }
}

/** Ekranın üstünde beliren siyah "dinamik ada": telefondaki müzik değişince açılır, tıklayınca genişler. */
@Composable
fun ApplicationScope.IslandWindow() {
    val m = Media.phone ?: return
    if (!Media.islandOn) return
    var show by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(m.key, m.playing) { show = true; delay(5500); show = false }
    if (!(show || expanded || Media.pinned)) return
    val sc = remember { Toolkit.getDefaultToolkit().screenSize }
    val w = if (expanded) 350 else 340
    val h = if (expanded) 210 else 72
    val ws = rememberWindowState(position = WindowPosition(((sc.width - w) / 2).dp, 10.dp), size = DpSize(w.dp, h.dp))
    LaunchedEffect(w, h) { ws.size = DpSize(w.dp, h.dp); ws.position = WindowPosition(((sc.width - w) / 2).dp, 10.dp) }
    Window(onCloseRequest = {}, state = ws, title = "Jubatus Island", undecorated = true, transparent = true,
        alwaysOnTop = true, resizable = false, focusable = false) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            IslandView(m, Media.phoneArt, expanded, { expanded = !expanded }, { c -> Core.toPhone(pkt(T.MEDIA_CMD, "cmd" to c)) })
        }
    }
}
