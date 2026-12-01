// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import app.jubatus.shared.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import kotlin.math.roundToInt

class Outgoing(val uri: Uri?, val text: String?, val name: String, val size: Long, val mime: String)

private fun sizeStr(b: Long) = when {
    b <= 0 -> ""
    b < 1024 -> "$b B"
    b < 1_048_576 -> "${b / 1024} KB"
    b < 1_073_741_824 -> "%.1f MB".format(b / 1_048_576.0)
    else -> "%.2f GB".format(b / 1_073_741_824.0)
}

object Outbox {
    val items = mutableStateListOf<Outgoing>()
    var toast by mutableStateOf("")

    private fun describe(c: Context, u: Uri): Outgoing {
        var name = "dosya"; var size = 0L
        runCatching {
            c.contentResolver.query(u, null, null, null, null)?.use { q ->
                if (q.moveToFirst()) {
                    q.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = q.getString(it) ?: name }
                    q.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = q.getLong(it) }
                }
            }
        }
        return Outgoing(u, null, name, size, c.contentResolver.getType(u) ?: "application/octet-stream")
    }

    fun add(c: Context, us: List<Uri>) { us.forEach { items.add(describe(c, it)) } }

    @Suppress("DEPRECATION")
    fun ingest(c: Context, i: Intent) {
        val act = i.action ?: return
        if (act != Intent.ACTION_SEND && act != Intent.ACTION_SEND_MULTIPLE) return
        val uris = ArrayList<Uri>()
        if (act == Intent.ACTION_SEND) {
            val u = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (u != null) uris.add(u)
        } else {
            val l = if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            if (l != null) uris.addAll(l)
        }
        uris.forEach { items.add(describe(c, it)) }
        if (uris.isEmpty()) i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let {
            items.add(Outgoing(null, it, if (it.trim().startsWith("http")) "Link" else "Text", it.length.toLong(), "text/plain"))
        }
        i.action = null
    }

    suspend fun fly(c: Context, o: Outgoing): Boolean = withContext(Dispatchers.IO) {
        val s = Core.node.sessions.value.let { l -> l.firstOrNull { it.peer.platform == "linux" } ?: l.firstOrNull() } ?: return@withContext false
        try {
            if (o.text != null) s.send(pkt(T.CLIP, "text" to o.text.take(100_000), "fling" to true))
            else {
                var size = o.size; var tmp: File? = null
                var stream: InputStream = c.contentResolver.openInputStream(o.uri!!) ?: return@withContext false
                if (size <= 0) {
                    val f = File.createTempFile("fling", null, c.cacheDir)
                    stream.use { i -> f.outputStream().use { i.copyTo(it) } }
                    size = f.length(); tmp = f; stream = f.inputStream()
                }
                val tid = Transfers.start(o.name, size, true)
                try { stream.use { s.send(pkt(T.FILE, "name" to o.name, "fling" to true, "mime" to o.mime, "xid" to tid, payload = size), it) { d -> Transfers.progress(tid, d) } }; Transfers.sent(tid) }
                catch (e: Exception) { Transfers.finish(tid, false, e.message ?: e.javaClass.simpleName); throw e }
                finally { tmp?.delete() }
            }
            true
        } catch (e: Exception) { Core.node.logLine("gönderilemedi: ${e.message}"); false }
    }

    fun sendClipboard(c: Context) {
        val t = runCatching { c.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(c)?.toString() }.getOrNull()
        if (t.isNullOrBlank()) { toast = L("clip_empty"); return }
        if (Core.node.sessions.value.isEmpty()) { toast = L("fling_no_pc"); return }
        Core.node.broadcast(pkt(T.CLIP, "text" to t.take(100_000))); toast = L("clip_sent")
    }
}

@Composable
fun FlingLayer() {
    val cs = MaterialTheme.colorScheme
    if (Outbox.toast.isNotBlank()) {
        LaunchedEffect(Outbox.toast) { delay(3000); Outbox.toast = "" }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
            Surface(shape = RoundedCornerShape(24.dp), color = cs.inverseSurface, contentColor = cs.inverseOnSurface) {
                Text(Outbox.toast, Modifier.padding(horizontal = 20.dp, vertical = 12.dp), fontWeight = FontWeight.Bold)
            }
        }
    }
    if (Outbox.items.isEmpty()) return

    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val d = LocalDensity.current
    val off = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val fade = remember { Animatable(1f) }
    var busy by remember { mutableStateOf(false) }
    val thr = with(d) { 110.dp.toPx() }
    val far = with(d) { 1000.dp.toPx() }
    val cur = Outbox.items.first()
    val more = Outbox.items.size - 1
    val inf = rememberInfiniteTransition(label = "arrow")
    val pulse by inf.animateFloat(.35f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pulse")

    fun fire(dirIn: Offset) {
        if (busy) return
        if (Core.node.sessions.value.isEmpty()) {
            Outbox.toast = L("fling_no_pc")
            scope.launch { off.animateTo(Offset.Zero, spring(dampingRatio = .55f)) }
            return
        }
        busy = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val dist = dirIn.getDistance()
        val dir = if (dist < 1f) Offset(0f, -1f) else dirIn / dist
        Outbox.toast = L("fling_sending")
        scope.launch(Dispatchers.IO) { if (!Outbox.fly(ctx, cur)) Outbox.toast = L("fling_failed") }
        scope.launch {
            launch { fade.animateTo(0f, tween(340)) }
            off.animateTo(dir * far, tween(380, easing = FastOutLinearInEasing))
            Outbox.items.remove(cur)
            off.snapTo(Offset.Zero); fade.snapTo(1f); busy = false
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("↑", fontSize = 44.sp, color = Color.White.copy(alpha = pulse))
            Surface(
                modifier = Modifier
                    .offset { IntOffset(off.value.x.roundToInt(), off.value.y.roundToInt()) }
                    .graphicsLayer { alpha = fade.value; rotationZ = off.value.x / 35f }
                    .pointerInput(cur) {
                        detectDragGestures(onDragEnd = {
                            if (off.value.getDistance() > thr) fire(off.value)
                            else scope.launch { off.animateTo(Offset.Zero, spring(dampingRatio = .5f, stiffness = 300f)) }
                        }) { ch, drag -> ch.consume(); scope.launch { off.snapTo(off.value + drag) } }
                    },
                shape = RoundedCornerShape(28.dp), color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shadowElevation = 14.dp
            ) {
                Column(Modifier.padding(28.dp).widthIn(min = 220.dp, max = 300.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(if (cur.text != null) Icons.Default.Link else Icons.Default.InsertDriveFile, null, Modifier.size(56.dp))
                    Text(cur.name, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
                    if (cur.text != null) Text(cur.text.take(60), maxLines = 2, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    else Text(sizeStr(cur.size))
                    if (more > 0) Text("+$more", style = MaterialTheme.typography.labelLarge)
                }
            }
            Text(L("fling_hint"), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button({ fire(Offset(0f, -1f)) }) { Text(L("fling_send")) }
                OutlinedButton({ Outbox.items.clear() }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text(L("no")) }
            }
        }
    }
}
