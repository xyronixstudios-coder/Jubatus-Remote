// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.shared

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class Xfer(
    val id: Long, val name: String, val total: Long, val up: Boolean, val done: Long = 0,
    val state: String = "run",            // run | ack | ok | fail
    val error: String = "", val t0: Long = System.currentTimeMillis(), val t1: Long = 0,
)

object Transfers {
    val list = MutableStateFlow<List<Xfer>>(emptyList())
    private val ids = AtomicLong(0)
    private val lastPush = ConcurrentHashMap<Long, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun upd(id: Long, f: (Xfer) -> Xfer) = list.update { l -> l.map { if (it.id == id) f(it) else it } }
    private fun autoRemove(id: Long, ms: Long) {
        scope.launch { delay(ms); list.update { l -> l.filter { it.id != id || it.state == "run" || it.state == "ack" } } }
    }

    fun start(name: String, total: Long, up: Boolean): Long {
        val id = ids.incrementAndGet()
        list.update { (it + Xfer(id, name, total, up)).takeLast(6) }
        return id
    }
    fun progress(id: Long, done: Long) {
        val now = System.currentTimeMillis()
        val total = list.value.firstOrNull { it.id == id }?.total ?: return
        if (now - (lastPush[id] ?: 0L) < 120 && done < total) return
        lastPush[id] = now
        upd(id) { it.copy(done = done) }
    }
    /** Baytların hepsi gönderildi; karşı tarafın onayı bekleniyor. */
    fun sent(id: Long) {
        upd(id) { it.copy(done = maxOf(it.done, it.total), state = "ack") }
        scope.launch {
            delay(25_000)
            upd(id) { if (it.state == "ack") it.copy(state = "ok", t1 = System.currentTimeMillis()) else it }
            autoRemove(id, 6000)
        }
    }
    fun ack(id: Long, ok: Boolean, err: String) { if (list.value.any { it.id == id }) finish(id, ok, err) }
    fun finish(id: Long, ok: Boolean, err: String = "") {
        lastPush.remove(id)
        upd(id) { it.copy(state = if (ok) "ok" else "fail", error = err, done = if (ok) maxOf(it.done, it.total) else it.done, t1 = System.currentTimeMillis()) }
        autoRemove(id, if (ok) 6000 else 25_000)
    }
    fun dismiss(id: Long) { list.update { l -> l.filter { it.id != id } } }
}

/** Tam [total] bayt okur; bağlantı erken kapanırsa nedeniyle birlikte hata fırlatır. */
fun receiveTo(inp: InputStream, out: OutputStream, total: Long, onProgress: (Long) -> Unit) {
    val buf = ByteArray(65536); var got = 0L
    while (got < total) {
        val n = inp.read(buf, 0, minOf(buf.size.toLong(), total - got).toInt())
        if (n < 0) throw IOException("bağlantı koptu ($got / $total bayt alındı)")
        out.write(buf, 0, n); got += n; onProgress(got)
    }
}

fun readExactly(i: InputStream, n: Int): ByteArray {
    val b = ByteArray(n); var o = 0
    while (o < n) { val r = i.read(b, o, n - o); if (r < 0) break; o += r }
    return if (o == n) b else b.copyOf(o)
}

data class MediaInfo(
    val src: String, val title: String, val artist: String, val player: String,
    val playing: Boolean, val pos: Long, val dur: Long, val vol: Int, val at: Long = System.currentTimeMillis(),
) {
    val key get() = "$src|$title|$artist"
    fun livePos(): Long = if (playing && dur > 0) minOf(dur, pos + (System.currentTimeMillis() - at)) else pos
}

fun mediaFrom(p: Packet) = MediaInfo(p.s("src"), p.s("title"), p.s("artist"), p.s("player"),
    p.s("playing") == "true", p.d("pos").toLong(), p.d("dur").toLong(), p.i("vol"))
