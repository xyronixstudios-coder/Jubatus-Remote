// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.jubatus.shared.*
import app.jubatus.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.roundToInt

object MediaBridge {
    var pc by mutableStateOf<MediaInfo?>(null)          // PC'de çalan
    var pcArt by mutableStateOf<ImageBitmap?>(null)
    var phone by mutableStateOf<MediaInfo?>(null)       // telefonda çalan
    @Volatile var artDirty = true
    private var ctx: Context? = null
    private var started = false
    private var listenerAdded = false
    private var lastSig = ""; private var lastTrack = ""; private var lastBeat = 0L
    private var ctrls: List<MediaController> = emptyList()
    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { refresh(true) }
        override fun onPlaybackStateChanged(state: PlaybackState?) { refresh(true) }
    }

    fun attach(c: Context) {
        ctx = c.applicationContext
        runCatching {
            val msm = c.getSystemService(MediaSessionManager::class.java)
            val cn = ComponentName(c, NotifService::class.java)
            if (!listenerAdded) { listenerAdded = true; msm.addOnActiveSessionsChangedListener({ l -> setCtrls(l) }, cn) }
            setCtrls(msm.getActiveSessions(cn))
        }.onFailure { Core.node.logLine("medya: ${it.message}") }
        if (!started) { started = true; Core.node.scope.launch { while (true) { delay(2500); refresh(false) } } }
    }

    fun connected() { artDirty = true; lastSig = ""; Core.node.scope.launch { delay(300); refresh(true) } }

    private fun setCtrls(l: List<MediaController>?) {
        ctrls.forEach { runCatching { it.unregisterCallback(cb) } }
        ctrls = l ?: emptyList()
        ctrls.forEach { runCatching { it.registerCallback(cb, Handler(Looper.getMainLooper())) } }
        refresh(true)
    }

    private fun pick(): MediaController? =
        ctrls.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: ctrls.firstOrNull { it.metadata != null }

    @Synchronized
    fun refresh(force: Boolean) {
        val c = ctx ?: return
        val mc = pick(); val md = mc?.metadata
        if (mc == null || md == null) {
            if (phone != null || lastSig != "none") {
                phone = null; lastSig = "none"
                Core.node.broadcast(pkt(T.MEDIA, "src" to "phone", "title" to "", "playing" to false))
            }
            return
        }
        val st = mc.playbackState
        val playing = st?.state == PlaybackState.STATE_PLAYING
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0)
        var pos = st?.position ?: 0L
        if (playing && st != null) pos += ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        pos = pos.coerceIn(0, if (dur > 0) dur else Long.MAX_VALUE)
        val am = c.getSystemService(AudioManager::class.java)
        val vol = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val app = runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(mc.packageName, 0)).toString() }.getOrDefault(mc.packageName)
        val info = MediaInfo("phone", title, artist, app, playing, pos, dur, vol)
        phone = info
        val sig = "${info.key}|$playing|$vol"
        val now = System.currentTimeMillis()
        if (!(force || sig != lastSig || artDirty || (playing && now - lastBeat > 3000))) return
        lastSig = sig; lastBeat = now
        var art: ByteArray? = null
        if (info.key != lastTrack || artDirty) {
            lastTrack = info.key; artDirty = false
            art = runCatching {
                val b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) ?: return@runCatching null
                val k = 256f / maxOf(b.width, b.height)
                val s = if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true) else b
                val o = ByteArrayOutputStream(); s.compress(Bitmap.CompressFormat.JPEG, 80, o); o.toByteArray()
            }.getOrNull()
        }
        val kv: Array<Pair<String, Any?>> = arrayOf("src" to "phone", "title" to info.title, "artist" to info.artist, "player" to info.player,
            "playing" to info.playing, "pos" to info.pos, "dur" to info.dur, "vol" to info.vol)
        Core.node.sessions.value.forEach { s ->
            Core.node.scope.launch { runCatching { if (art != null) s.sendBytes(T.MEDIA, art, *kv) else s.send(pkt(T.MEDIA, *kv)) } }
        }
    }

    fun fromPc(p: Packet, body: InputStream) {
        val bytes = if (p.payload in 1..600_000) readExactly(body, p.payload.toInt()) else null
        val m = mediaFrom(p)
        if (m.title.isBlank() && !m.playing) { pc = null; pcArt = null; return }
        if (bytes != null) pcArt = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        else if (pc?.key != m.key) pcArt = null
        pc = m
    }

    /** PC'den gelen komutu telefondaki oynatıcıya uygular. */
    fun command(c: Context, cmd: String, v: Double) {
        val mc = pick(); val t = mc?.transportControls
        val am = c.getSystemService(AudioManager::class.java)
        fun key(code: Int) { am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }
        when (cmd) {
            "toggle" -> if (t != null) { if (mc.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play() } else key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "play" -> t?.play() ?: key(KeyEvent.KEYCODE_MEDIA_PLAY)
            "pause" -> t?.pause() ?: key(KeyEvent.KEYCODE_MEDIA_PAUSE)
            "next" -> t?.skipToNext() ?: key(KeyEvent.KEYCODE_MEDIA_NEXT)
            "prev" -> t?.skipToPrevious() ?: key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "seek" -> t?.seekTo(v.toLong())
            "vol" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, (am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * v / 100).roundToInt(), 0)
        }
        Core.node.scope.launch { delay(500); refresh(true) }
    }
}

@Composable
fun MediaPanel() {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    @Suppress("UNUSED_EXPRESSION") tick
    Panel(L("media_pc")) {
        val m = MediaBridge.pc
        if (m == null) Text(L("media_nothing")) else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    val a = MediaBridge.pcArt
                    if (a != null) Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Default.MusicNote, null, Modifier.size(32.dp))
                }
                Column(Modifier.weight(1f)) { Text(m.title, fontWeight = FontWeight.Bold, maxLines = 2); Text(m.artist, maxLines = 1); Text(m.player, style = MaterialTheme.typography.bodySmall) }
            }
            if (m.dur > 0) {
                var drag by remember { mutableStateOf<Float?>(null) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(fmtTime(m.livePos()), style = MaterialTheme.typography.bodySmall)
                    Slider(drag ?: (m.livePos().toFloat() / m.dur).coerceIn(0f, 1f), { drag = it }, Modifier.weight(1f),
                        onValueChangeFinished = { drag?.let { f -> Core.node.broadcast(pkt(T.MEDIA_CMD, "cmd" to "seek", "v" to (f * m.dur).toLong())) }; drag = null })
                    Text(fmtTime(m.dur), style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ Core.node.broadcast(pkt(T.MEDIA_CMD, "cmd" to "prev")) }) { Icon(Icons.Default.SkipPrevious, null) }
                FilledIconButton({ Core.node.broadcast(pkt(T.MEDIA_CMD, "cmd" to "toggle")) }) { Icon(if (m.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null) }
                IconButton({ Core.node.broadcast(pkt(T.MEDIA_CMD, "cmd" to "next")) }) { Icon(Icons.Default.SkipNext, null) }
            }
        }
    }
}

/** Uygulamanın üstünde beliren "dinamik ada": PC'deki müzik değişince açılır. */
@Composable
fun PhoneIsland() {
    val m = MediaBridge.pc ?: return
    var show by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(m.key, m.playing) { show = true; delay(5500); show = false }
    AnimatedVisibility(show || expanded,
        enter = slideInVertically(spring(.6f, 380f)) { -it } + scaleIn(spring(.6f, 380f), initialScale = .6f) + fadeIn(),
        exit = slideOutVertically { -it } + scaleOut(targetScale = .7f) + fadeOut()) {
        IslandView(m, MediaBridge.pcArt, expanded, { expanded = !expanded }, { c -> Core.node.broadcast(pkt(T.MEDIA_CMD, "cmd" to c)) }, Modifier.padding(top = 6.dp))
    }
}
