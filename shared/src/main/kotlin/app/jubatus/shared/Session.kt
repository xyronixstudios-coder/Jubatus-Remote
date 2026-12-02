// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.shared

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.*
import javax.net.ssl.SSLSocket

class Limited(private val i: InputStream, var left: Long) : InputStream() {
    override fun read(): Int { if (left <= 0) return -1; val r = i.read(); if (r >= 0) left--; return r }
    override fun read(b: ByteArray, o: Int, l: Int): Int {
        if (left <= 0) return -1
        val n = i.read(b, o, minOf(l.toLong(), left).toInt()); if (n > 0) left -= n; return n
    }
    fun drain() { val b = ByteArray(8192); while (left > 0 && read(b) >= 0) { } }
}

class Session(
    val outbound: Boolean,
    private val sock: SSLSocket, private val me: DeviceInfo, private val trust: TrustStore, private val myFp: String,
    private val askPair: suspend (DeviceInfo, String) -> Boolean,
    private val onHello: (Session) -> Boolean,
    private val onReady: (Session) -> Unit,
    private val onPacket: suspend (Session, Packet, InputStream) -> Unit,
) {
    lateinit var peer: DeviceInfo
    val hasPeer get() = ::peer.isInitialized
    @Volatile var lastError = ""
    @Volatile var ready = false
    @Volatile var peerPin = ""
    private val deniedSeen = HashSet<String>()
    var onLog: (String) -> Unit = {}
    @Volatile private var lastRx = System.currentTimeMillis()
    private val inp by lazy {
        DataInputStream(BufferedInputStream(object : FilterInputStream(sock.inputStream) {
            override fun read(): Int = super.read().also { if (it >= 0) lastRx = System.currentTimeMillis() }
            override fun read(b: ByteArray, o: Int, l: Int): Int = super.read(b, o, l).also { if (it > 0) lastRx = System.currentTimeMillis() }
        }))
    }
    private val out by lazy { DataOutputStream(BufferedOutputStream(sock.outputStream)) }
    private val wlock = Mutex()

    suspend fun send(p: Packet, body: InputStream? = null, onProgress: ((Long) -> Unit)? = null) = wlock.withLock {
        withContext(Dispatchers.IO) {
            val b = json.encodeToString(Packet.serializer(), p).toByteArray()
            out.writeInt(b.size); out.write(b)
            if (body != null && p.payload > 0) {
                val buf = ByteArray(65536); var left = p.payload; var sent = 0L
                while (left > 0) {
                    val n = body.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n < 0) { close(); throw IOException("dosya beklenenden kısa ($sent / ${p.payload} bayt)") }
                    out.write(buf, 0, n); left -= n; sent += n; onProgress?.invoke(sent)
                }
            }
            out.flush()
        }
    }
    suspend fun sendBytes(type: String, bytes: ByteArray, vararg kv: Pair<String, Any?>) =
        send(pkt(type, *kv, payload = bytes.size.toLong()), bytes.inputStream())

    private fun read(): Packet {
        val n = inp.readInt(); require(n in 1..1_000_000)
        val b = ByteArray(n); inp.readFully(b)
        return json.decodeFromString(Packet.serializer(), String(b))
    }

    fun close() { runCatching { sock.close() } }
    fun remoteHost(): String = sock.inetAddress?.hostAddress ?: ""

    suspend fun run() = withContext(Dispatchers.IO) {
        try {
            runCatching { sock.tcpNoDelay = true; sock.keepAlive = true; sock.soTimeout = 15_000 }
            sock.startHandshake()
            onLog("TLS tamam: ${sock.session.protocol}")
            val peerFp = fingerprint(sock.session.peerCertificates[0].encoded)
            peerPin = peerFp
            send(pkt(T.HELLO, "id" to me.id, "name" to me.name, "platform" to me.platform, "v" to 2))
            val h = read(); if (h.type != T.HELLO) { lastError = "HELLO bekleniyordu, gelen: ${h.type}"; return@withContext }
            peer = DeviceInfo(h.s("id"), h.s("name"), h.s("platform"))
            if (!onHello(this@Session)) { lastError = "aynı cihazla başka bir bağlantı sürüyor (bu kopya kapatıldı)"; return@withContext }

            val known = trust.isTrusted(peerFp)
            send(pkt(T.PAIR_STATE, "known" to known))
            val ps = read(); if (ps.type != T.PAIR_STATE) { lastError = "PAIR_STATE bekleniyordu, gelen: ${ps.type}"; return@withContext }
            val need = !(known && ps.s("known") == "true")
            if (need) {
                if (trust.isBlocked(peerFp, peer.id)) { lastError = "bu cihaz kaldırılmıştı; sen elle bağlanana kadar eşleşme istekleri yok sayılır"; return@withContext }
                onLog("eşleşme gerekli (ben tanıyorum=$known, karşı=${ps.s("known")})")
                if (h.i("v") < 2) { lastError = "karşı cihazın sürümü eski: güvenli eşleşme için iki cihazı da güncelle"; return@withContext }
                val nonce = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
                send(pkt(T.PAIR_COMMIT, "c" to hexOf(sha256(myFp.toByteArray() + nonce))))
                val pcm = read(); if (pcm.type != T.PAIR_COMMIT) { lastError = "PAIR_COMMIT bekleniyordu, gelen: ${pcm.type}"; return@withContext }
                send(pkt(T.PAIR_REVEAL, "n" to hexOf(nonce)))
                val prv = read(); if (prv.type != T.PAIR_REVEAL) { lastError = "PAIR_REVEAL bekleniyordu, gelen: ${prv.type}"; return@withContext }
                val peerNonce = bytesOf(prv.s("n"))
                if (peerNonce.size != 16 || hexOf(sha256(peerFp.toByteArray() + peerNonce)) != pcm.s("c")) {
                    lastError = "eşleşme taahhüdü doğrulanamadı (olası saldırı)"; return@withContext
                }
                val code = sasCode(myFp, nonce, peerFp, peerNonce)
                val ok = withTimeoutOrNull(60_000) { askPair(peer, code) } ?: false
                send(pkt(if (ok) T.PAIR_OK else T.PAIR_NO))
                sock.soTimeout = 75_000
                if (!ok || read().type != T.PAIR_OK) { lastError = "eşleşme reddedildi veya zaman aşımı"; return@withContext }
                trust.add(peerFp, peer.name, peer.id, peer.platform)
            }
            sock.soTimeout = 0
            ready = true
            onReady(this@Session)
            coroutineScope {
                val wd = launch {
                    while (isActive) {
                        delay(3000)
                        launch { runCatching { send(pkt(T.PING)) } }
                        if (System.currentTimeMillis() - lastRx > 12_000) { lastError = "zaman aşımı: karşı taraf yanıt vermiyor"; close(); break }
                    }
                }
                try {
                    while (true) {
                        val p = read()
                        if (p.type == T.PING) continue
                        if (p.type == T.BYE) break
                        val lim = Limited(inp, p.payload)
                        val perm = Perm.forPacket(p.type)
                        if (perm != null && !trust.allows(peerFp, perm)) {
                            lim.drain()
                            if (deniedSeen.add(p.type)) {
                                onLog("engellendi: ${p.type} ($perm izni kapalı)")
                                runCatching { send(pkt(T.NOTICE, "code" to "denied", "detail" to L("perm_$perm"))) }
                            }
                            continue
                        }
                        onPacket(this@Session, p, lim)
                        lim.drain()
                    }
                } finally { wd.cancel() }
            }
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) {
            if (lastError.isBlank()) lastError = (if (outbound) "giden " else "gelen ") + e.javaClass.simpleName + ": " + (e.message ?: "") +
                (e.cause?.let { " <- " + it.javaClass.simpleName + ": " + it.message } ?: "")
        } finally { close() }
    }
}
