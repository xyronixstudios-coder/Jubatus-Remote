// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import app.jubatus.shared.*
import app.jubatus.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.MouseInfo
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.InputStream

class Catch(val name: String, val size: Long, val tmp: File) {
    var progress by mutableStateOf(0f)
    var done by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var error by mutableStateOf("")
}

private fun humanSize(b: Long) = when {
    b <= 0 -> ""
    b < 1024 -> "$b B"
    b < 1_048_576 -> "${b / 1024} KB"
    b < 1_073_741_824 -> "%.1f MB".format(b / 1_048_576.0)
    else -> "%.2f GB".format(b / 1_073_741_824.0)
}

object Fling {
    val catches = mutableStateListOf<Catch>()
    private val inbox = File(Core.downloads, ".incoming").apply { mkdirs() }

    suspend fun receive(s: Session, p: Packet, body: InputStream) {
        val name = File(p.s("name")).name.ifBlank { "dosya" }
        val size = p.payload
        val xid = p.s("xid")
        val c = Catch(name, size, File(inbox, "${System.nanoTime()}.part"))
        catches.add(c)
        Linux.notify(L("fling_incoming"), name)
        val tid = Transfers.start(name, size, false)
        try {
            c.tmp.outputStream().use { o -> receiveTo(body, o, size) { d -> c.progress = if (size > 0) d.toFloat() / size else 1f; Transfers.progress(tid, d) } }
            c.progress = 1f; c.done = true
            Transfers.finish(tid, true)
            ack(s, xid, true, "")
            Core.node.scope.launch { delay(120_000); catchIt(c) }   // tıklanmazsa kendiliğinden kaydet
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            c.failed = true; c.error = msg
            Transfers.finish(tid, false, msg)
            ack(s, xid, false, msg)
            Core.node.logLine("alma hatası: $msg")
            Core.node.scope.launch { delay(8000); catches.remove(c); c.tmp.delete() }
        }
    }

    private fun ack(s: Session, xid: String, ok: Boolean, err: String) {
        if (xid.isBlank()) return
        Core.node.scope.launch { runCatching { s.send(pkt(T.FILE_ACK, "xid" to xid, "ok" to ok, "err" to err)) } }
    }

    fun catchIt(c: Catch) {
        if (!c.done || c !in catches) return
        val ext = File(c.name).extension.let { if (it.isEmpty()) "" else ".$it" }
        val base = File(c.name).nameWithoutExtension
        var f = File(Core.downloads, c.name); var i = 1
        while (f.exists()) { f = File(Core.downloads, "$base ($i)$ext"); i++ }
        val ok = c.tmp.renameTo(f) || runCatching { c.tmp.copyTo(f, true); c.tmp.delete() }.getOrDefault(false)
        catches.remove(c)
        if (ok) { Core.received.add(0, f); Linux.notify(L("fling_caught"), f.name) }
    }
}

object Clip {
    var auto by mutableStateOf(false)
    val history = mutableStateListOf<String>()
    private var lastSeen = ""

    private fun read(): String? = runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String
    }.getOrNull()
    private fun write(t: String) { runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(t), null) } }

    fun copy(t: String) { lastSeen = t; write(t) }
    fun fromPhone(t: String) {
        if (t.isBlank()) return
        lastSeen = t; write(t)
        history.add(0, t); if (history.size > 20) history.removeAt(history.lastIndex)
        Linux.notify(L("clip_from_phone"), t.take(80))
    }
    fun toPhone() {
        val t = read()?.takeIf { it.isNotBlank() } ?: return
        lastSeen = t; Core.node.broadcast(pkt(T.CLIP, "text" to t.take(100_000)))
    }
    fun watch() {
        Core.node.scope.launch {
            while (true) {
                delay(1200)
                if (!auto || Core.node.sessions.value.isEmpty()) continue
                val t = read() ?: continue
                if (t.isNotBlank() && t != lastSeen && t.length < 100_000) { lastSeen = t; Core.node.broadcast(pkt(T.CLIP, "text" to t)) }
            }
        }
    }
}

private fun cursorPos(): WindowPosition = runCatching {
    val p = MouseInfo.getPointerInfo().location
    val sc = Toolkit.getDefaultToolkit().screenSize
    WindowPosition(maxOf(0, minOf(p.x - 190, sc.width - 400)).dp, maxOf(0, minOf(p.y - 40, sc.height - 380)).dp)
}.getOrElse { WindowPosition(Alignment.BottomEnd) }

@Composable
fun ApplicationScope.CatchWindow() {
    val list = Fling.catches
    if (list.isEmpty()) return
    val t by Core.theme.collectAsState()
    I18n.apply(t.lang)
    val dark = when (t.mode) { "dark", "amoled" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val cs = scheme(t, dark)
    val h = (24 + 104 * minOf(list.size, 4)).dp
    val ws = rememberWindowState(position = remember { cursorPos() }, size = DpSize(380.dp, h))
    LaunchedEffect(h) { ws.size = DpSize(380.dp, h) }
    Window(onCloseRequest = {}, state = ws, title = "Jubatus", undecorated = true, alwaysOnTop = true, resizable = false) {
        MaterialTheme(colorScheme = cs) {
            Surface(Modifier.fillMaxSize(), color = cs.background, contentColor = cs.onBackground) {
                Box(Modifier.fillMaxSize()) {
                    if (t.glass) Aurora(cs)
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { list.take(4).forEach { CatchCard(it) } }
                }
            }
        }
    }
}

@Composable
private fun CatchCard(c: Catch) {
    val cs = MaterialTheme.colorScheme
    val sc = remember { Animatable(.6f) }
    LaunchedEffect(Unit) { sc.animateTo(1f, spring(dampingRatio = .45f, stiffness = 320f)) }
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().height(94.dp).graphicsLayer { scaleX = sc.value; scaleY = sc.value }.clip(shape)
        .background(cs.primaryContainer).border(1.dp, cs.primary.copy(alpha = .6f), shape)
        .clickable(enabled = c.done) { Fling.catchIt(c) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(Icons.Default.Folder)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, fontWeight = FontWeight.Bold, maxLines = 1)
            if (!c.done && !c.failed) LinearProgressIndicator({ c.progress }, Modifier.fillMaxWidth().padding(vertical = 6.dp))
            else Text(if (c.failed) L("fling_failed") else L("fling_click"), color = cs.primary, fontWeight = FontWeight.Bold)
            Text(if (c.failed) c.error else if (!c.done) "${(c.progress * 100).toInt()}% • ${humanSize(c.size)}" else humanSize(c.size), style = MaterialTheme.typography.bodySmall)
        }
    }
}
