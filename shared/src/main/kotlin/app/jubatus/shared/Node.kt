// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.shared

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.InputStream
import java.net.*
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

const val BEACON_PORT = 47617
const val USB_PORT = 47618
const val MCAST_PORT = 47619
private const val MCAST_GROUP = "239.255.77.77"

data class LocalNet(val ip: Inet4Address, val prefix: Int, val broadcast: InetAddress?)

private fun ifaces(): List<NetworkInterface> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && listOf("docker", "veth", "br-", "virbr", "rmnet", "ccmni", "tun", "ppp", "dummy").none { p -> it.name.startsWith(p) } }
}.getOrDefault(emptyList())

fun localNets(): List<LocalNet> = ifaces().flatMap { ni ->
    ni.interfaceAddresses
        .filter { it.address is Inet4Address && !it.address.isLoopbackAddress && !it.address.isLinkLocalAddress }
        .map { LocalNet(it.address as Inet4Address, it.networkPrefixLength.toInt(), it.broadcast) }
}

private fun ipStr(a: Int) = "${(a ushr 24) and 255}.${(a ushr 16) and 255}.${(a ushr 8) and 255}.${a and 255}"

private fun bcast(n: LocalNet): InetAddress? = n.broadcast ?: runCatching {
    val ip = ByteBuffer.wrap(n.ip.address).int
    val mask = if (n.prefix <= 0) 0 else -1 shl (32 - n.prefix)
    InetAddress.getByName(ipStr(ip or mask.inv()))
}.getOrNull()

class Node(
    val me: DeviceInfo, dir: File,
    private val askPair: suspend (DeviceInfo, String) -> Boolean,
    private val onPacket: suspend (Session, Packet, InputStream) -> Unit,
) {
    data class Nearby(val info: DeviceInfo, val host: String, val port: Int, val seen: Long)

    val identity = Identity(dir)
    val trust = TrustStore(File(dir, "trusted.json"))
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val sessions = MutableStateFlow<List<Session>>(emptyList())
    val nearby = MutableStateFlow<Map<String, Nearby>>(emptyMap())
    val log = MutableStateFlow<List<String>>(emptyList())
    var onConnected: (Session) -> Unit = {}
    @Volatile var port = PORT
    var nets: () -> List<LocalNet> = { localNets() }
    @Volatile private var got = 0
    private var scanSig = ""
    private var scans = 0
    private var loopLogged = 0L
    private val dialing = ConcurrentHashMap.newKeySet<String>()
    private val active = ConcurrentHashMap.newKeySet<String>()
    private val waiting = ConcurrentHashMap.newKeySet<String>()
    private val connecting = ConcurrentHashMap<String, Session>()
    private val failUntil = ConcurrentHashMap<String, Long>()
    private val scanPool = Executors.newFixedThreadPool(64).asCoroutineDispatcher()
    private val kicks = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Ağ değişti / bağlantı koptu: beklemeden hemen yeniden ara. */
    fun kick() { kicks.tryEmit(Unit) }
    fun rescan() { failUntil.clear(); logLine("elle arama başlatıldı"); kick() }
    /** Kullanıcı bilerek bağlanıyor: kaldırılmış cihazların engeli de kalkar. */
    fun connect(host: String, port: Int = PORT) { trust.unblockAll(); dial(host, port) }
    fun forget(fp: String) { trust.remove(fp); sessions.value.filter { it.peerPin == fp }.forEach { it.close() }; logLine("cihaz kaldırıldı") }
    fun forgetAll() { trust.clear(); sessions.value.forEach { it.close() }; logLine("tüm eşleşmeler silindi") }
    private suspend fun pause(ms: Long) { withTimeoutOrNull(ms) { kicks.first() } }

    fun logLine(s: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss").format(java.util.Date())
        log.update { cur ->
            val last = cur.lastOrNull()
            val base = last?.substringAfter(" ")?.replace(Regex(" \\(x\\d+\\)$"), "")
            if (last != null && base == s) {
                val n = Regex(" \\(x(\\d+)\\)$").find(last)?.groupValues?.get(1)?.toInt() ?: 1
                cur.dropLast(1) + "$t $s (x${n + 1})"
            } else (cur + "$t $s").takeLast(40)
        }
    }

    fun broadcast(p: Packet) = sessions.value.forEach { s -> scope.launch { runCatching { s.send(p) } } }

    /** Aynı cihazla iki bağlantı yarışırsa iki taraf da aynısını seçer: ID'si küçük olanın açtığı kalır. */
    private fun accept(x: Session): Boolean {
        if (x.peer.id == me.id) return false
        fun dialer(s: Session) = if (s.outbound) me.id else s.peer.id
        val winner = minOf(me.id, x.peer.id)
        val old = connecting.putIfAbsent(x.peer.id, x) ?: return true
        if (old === x) return true
        if (old.ready) return false
        return if (dialer(x) == winner) { connecting.replace(x.peer.id, old, x); old.close(); true } else false
    }

    private suspend fun handle(s: SSLSocket, outbound: Boolean) {
        val host = s.inetAddress?.hostAddress ?: ""
        active.add(host)
        runCatching { s.enabledProtocols = arrayOf("TLSv1.2") }
        val sess = Session(outbound, s, me, trust, identity.fingerprint,
            askPair = { p, c -> logLine("eşleşme kodu $c: ${p.name}"); askPair(p, c) },
            onHello = { x -> accept(x) },
            onReady = { x -> sessions.update { it + x }; logLine("BAĞLANDI: ${x.peer.name} (${x.remoteHost()})"); onConnected(x) },
            onPacket = onPacket)
        sess.onLog = { logLine((if (outbound) "-> " else "<- ") + it) }
        try { sess.run() } finally {
            active.remove(host)
            sessions.update { it - sess }
            if (sess.hasPeer) connecting.remove(sess.peer.id, sess)
            if (outbound && !sess.ready && host != "127.0.0.1") failUntil[host] = System.currentTimeMillis() + 20_000
            if (sess.lastError.isNotBlank() && (sess.hasPeer || outbound)) logLine("kapandı: ${sess.lastError}")
            if (sess.ready) { logLine("bağlantı koptu: ${sess.peer.name}"); kick() }
        }
    }

    /** Wi-Fi, USB tethering, Bluetooth köprüsü (127.0.0.1), adb reverse ya da elle IP. */
    fun dial(host: String, port: Int = PORT) {
        val key = "$host:$port"
        if (host != "127.0.0.1" && host in active) return
        if (!dialing.add(key)) return
        scope.launch {
            try {
                val raw = Socket(); raw.connect(InetSocketAddress(host, port), 3000)
                handle(identity.ctx.socketFactory.createSocket(raw, host, port, true) as SSLSocket, true)
            } catch (e: Exception) {
                val m = e.message?.substringAfterLast(": ")
                if (host != "127.0.0.1") logLine("bağlanamadı $key → $m")
                else if (System.currentTimeMillis() - loopLogged > 30_000) { loopLogged = System.currentTimeMillis(); logLine("USB/köprü yolu kapalı ($key): $m") }
            } finally { dialing.remove(key) }
        }
    }

    private fun blocked(host: String) = (failUntil[host] ?: 0L) > System.currentTimeMillis()

    private fun onSeen(info: DeviceInfo, host: String, port: Int) {
        val first = nearby.value[info.id] == null
        nearby.update { it + (info.id to Nearby(info, host, port, System.currentTimeMillis())) }
        if (first) logLine("görüldü: ${info.name} ($host:$port)")
        if (sessions.value.any { it.peer.id == info.id } || blocked(host) || host in active || trust.isBlocked("", info.id)) return
        if (me.id < info.id) dial(host, port)
        else if (waiting.add(host)) scope.launch {
            delay(6000); waiting.remove(host)
            if (sessions.value.none { it.peer.id == info.id } && !blocked(host) && host !in active) dial(host, port)
        }
    }

    private fun onBeacon(buf: ByteArray, len: Int, from: InetAddress) {
        try {
            val p = json.decodeFromString(Packet.serializer(), String(buf, 0, len))
            if (p.type != "beacon" || p.s("id") == me.id) return
            val host = (from as? Inet4Address)?.hostAddress ?: return
            got++
            onSeen(DeviceInfo(p.s("id"), p.s("name"), p.s("os")), host, p.i("port").takeIf { it > 0 } ?: PORT)
        } catch (_: Exception) { }
    }

    fun start() {
        logLine("cihaz: ${me.name} (${me.platform})")
        scope.launch {
            var srv: SSLServerSocket? = null
            for (p in listOf(PORT) + (PORT + 4..PORT + 13)) {
                try { srv = identity.ctx.serverSocketFactory.createServerSocket(p) as SSLServerSocket; port = p; break }
                catch (e: Exception) { logLine("port $p kullanımda (başka bir Jubatus kopyası açık olabilir)") }
            }
            val ss = srv ?: run { logLine("SUNUCU HATASI: boş port bulunamadı"); return@launch }
            ss.needClientAuth = true
            logLine("dinleniyor: TCP $port")
            while (isActive) { val s = ss.accept() as SSLSocket; launch { handle(s, false) } }
        }
        scope.launch { beaconLoop() }
        scope.launch { scanLoop() }
        if (me.platform == "android") scope.launch {
            while (isActive) { pause(4000); if (sessions.value.isEmpty()) dial("127.0.0.1", USB_PORT) }
        }
    }

    private suspend fun beaconLoop() {
        val sock = runCatching {
            DatagramSocket(null as SocketAddress?).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(BEACON_PORT)) }
        }.onFailure { logLine("UDP HATASI: ${it.message}") }.getOrNull()
        val ms = runCatching {
            MulticastSocket(null as SocketAddress?).apply { reuseAddress = true; bind(InetSocketAddress(MCAST_PORT)) }
        }.onFailure { logLine("ÇOKLU YAYIN HATASI: ${it.message}") }.getOrNull()
        logLine("yayın: UDP $BEACON_PORT" + if (ms != null) " + çoklu yayın $MCAST_PORT" else "")
        sock?.let { s -> scope.launch {
            val buf = ByteArray(2048)
            while (isActive && !s.isClosed) {
                try { val dp = DatagramPacket(buf, buf.size); s.receive(dp); onBeacon(dp.data, dp.length, dp.address) }
                catch (_: Exception) { Thread.sleep(200) }
            }
        } }
        ms?.let { m -> scope.launch {
            val buf = ByteArray(2048)
            while (isActive && !m.isClosed) {
                try { val dp = DatagramPacket(buf, buf.size); m.receive(dp); onBeacon(dp.data, dp.length, dp.address) }
                catch (_: Exception) { Thread.sleep(200) }
            }
        } }
        val grp = InetAddress.getByName(MCAST_GROUP)
        val joined = HashSet<String>()
        var lastSig = "?"; var sent = 0; var udpErr = ""
        while (scope.isActive) {
            val ns = nets()
            val sig = ns.joinToString { "${it.ip.hostAddress}/${it.prefix}" }
            if (sig != lastSig) {
                lastSig = sig
                logLine(if (ns.isEmpty()) "UYARI: ağ yok (Wi-Fi/USB/Bluetooth bağlı mı?)" else "ağ: $sig")
                if (sent > 0) kick()
            }
            val msg = json.encodeToString(Packet.serializer(),
                pkt("beacon", "id" to me.id, "name" to me.name, "os" to me.platform, "port" to port)).toByteArray()
            if (sock != null) (ns.mapNotNull { bcast(it) } + InetAddress.getByName("255.255.255.255")).distinct()
                .forEach { a -> runCatching { sock.send(DatagramPacket(msg, msg.size, a, BEACON_PORT)) }.onFailure { e ->
                    val m = "${a.hostAddress}: ${e.message}"; if (m != udpErr) { udpErr = m; logLine("UDP gönderme hatası $m") } } }
            if (ms != null) ifaces()
                .filter { runCatching { it.supportsMulticast() }.getOrDefault(false) && it.interfaceAddresses.any { a -> a.address is Inet4Address } }
                .forEach { ni ->
                    if (joined.add(ni.name)) runCatching { ms.joinGroup(InetSocketAddress(grp, 0), ni) }.onFailure { joined.remove(ni.name) }
                    runCatching { ms.networkInterface = ni; ms.send(DatagramPacket(msg, msg.size, grp, MCAST_PORT)) }
                }
            sent++
            if (sent % 10 == 0 && sessions.value.isEmpty()) logLine("durum: gönderilen=$sent alınan=$got ağ=${ns.size}")
            nearby.update { m -> m.filterValues { System.currentTimeMillis() - it.seen < 10_000 } }
            pause(1500)
        }
    }

    /** Yayın engelliyse bile aynı alt ağda açık portu olan cihazı bulup bağlanır (Wi-Fi, USB ve BT tethering dahil). */
    private suspend fun scanLoop() {
        while (scope.isActive) {
            pause(2500)
            if (sessions.value.isNotEmpty()) continue
            val ns = nets()
            val own = ns.map { it.ip.hostAddress }.toSet()
            val hosts = ns.flatMap { n ->
                val ip = ByteBuffer.wrap(n.ip.address).int
                val pre = n.prefix.coerceIn(24, 30)
                val base = ip and (-1 shl (32 - pre))
                (1 until (1 shl (32 - pre)) - 1).map { ipStr(base + it) }
            }.filter { it !in own && !blocked(it) && it !in active }.distinct()
            val sig = hosts.size.toString() + own.joinToString()
            if (hosts.isNotEmpty() && sig != scanSig) { scanSig = sig; logLine("tarama: ${hosts.size} adres, TCP $PORT") }
            val cRef = java.util.concurrent.atomic.AtomicInteger(); val cTo = java.util.concurrent.atomic.AtomicInteger()
            val cUnr = java.util.concurrent.atomic.AtomicInteger(); val cPerm = java.util.concurrent.atomic.AtomicInteger()
            val cOth = java.util.concurrent.atomic.AtomicInteger(); var sample = ""
            val found = coroutineScope {
                hosts.map { h -> async(scanPool) {
                    try { Socket().use { it.connect(InetSocketAddress(h, PORT), 350) }; h }
                    catch (e: SocketTimeoutException) { cTo.incrementAndGet(); null }
                    catch (e: Exception) {
                        val m = (e.message ?: "").lowercase()
                        when {
                            "refused" in m -> cRef.incrementAndGet()
                            "permit" in m || "eperm" in m || "denied" in m -> { cPerm.incrementAndGet(); sample = e.message ?: "" }
                            "unreachable" in m || "no route" in m -> cUnr.incrementAndGet()
                            else -> { cOth.incrementAndGet(); sample = e.message ?: "" }
                        }
                        null
                    }
                } }.awaitAll().filterNotNull()
            }
            scans++
            if (scans % 4 == 1 || found.isNotEmpty())
                logLine("tarama sonucu: açık=${found.size} reddedildi=$cRef zaman aşımı=$cTo erişilemez=$cUnr izin=$cPerm diğer=$cOth" + if (sample.isNotBlank()) " (örnek: $sample)" else "")
            if (found.isNotEmpty()) logLine("tarama buldu: ${found.joinToString()}")
            found.forEach { dial(it) }
        }
    }

    fun stop() { scope.cancel() }
}
