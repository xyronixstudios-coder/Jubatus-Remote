// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.shared

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.*
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.*

fun fingerprint(der: ByteArray) = MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

/** İki cihazda da aynı çıkan 6 haneli doğrulama kodu (ortadaki adam saldırısını yakalar). */
fun pairingCode(a: String, b: String): String {
    val h = MessageDigest.getInstance("SHA-256").digest(listOf(a, b).sorted().joinToString("|").toByteArray())
    return "%06d".format(BigInteger(1, h.copyOf(4)).mod(BigInteger.valueOf(1_000_000)).toInt())
}

@Serializable
data class Paired(val fp: String, val name: String, val id: String = "", val platform: String = "",
                  val since: Long = 0L, val perms: Set<String> = Perm.ALL)

/** "Bu cihaz BENİM üzerimde şunu yapabilir" izinleri. */
object Perm {
    const val FILES = "files"; const val CLIP = "clip"; const val NOTIF = "notif"; const val INPUT = "input"
    const val VOLUME = "volume"; const val POWER = "power"; const val SCREEN = "screen"; const val FIND = "find"
    const val MEDIA = "media"; const val LOC = "loc"
    val ALL: Set<String> = setOf(FILES, CLIP, NOTIF, INPUT, VOLUME, POWER, SCREEN, FIND, MEDIA, LOC)
    val FOR_PC = listOf(FILES, CLIP, NOTIF, INPUT, VOLUME, POWER, MEDIA, LOC)
    val FOR_PHONE = listOf(FILES, CLIP, INPUT, SCREEN, FIND, MEDIA, LOC)

    fun forPacket(type: String): String? = when (type) {
        T.FILE -> FILES
        T.CLIP -> CLIP
        T.NOTIF -> NOTIF
        T.MOVE, T.CLICK, T.SCROLL, T.TAP, T.SWIPE -> INPUT
        T.VOL_SET -> VOLUME
        T.PC_CMD -> POWER
        T.SCREEN_START -> SCREEN
        T.FIND -> FIND
        T.MEDIA, T.MEDIA_CMD -> MEDIA
        T.LOCATION, T.PC_LOC -> LOC
        else -> null
    }
}

class TrustStore(private val legacyFile: File) {
    private val store = File(legacyFile.parentFile, "paired.json")
    private val ser = ListSerializer(Paired.serializer())
    private val m = LinkedHashMap<String, Paired>()
    private val blockedFp = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val blockedId = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    val flow = MutableStateFlow<List<Paired>>(emptyList())

    init {
        runCatching {
            if (store.exists()) json.decodeFromString(ser, store.readText()).forEach { m[it.fp] = it }
            else if (legacyFile.exists()) {   // eski sürümden taşı: tüm izinler açık
                json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), legacyFile.readText())
                    .forEach { (fp, n) -> m[fp] = Paired(fp, n, since = System.currentTimeMillis()) }
                if (m.isNotEmpty()) save()
            }
        }
        flow.value = m.values.toList()
    }

    private fun save() {
        runCatching { store.writeText(json.encodeToString(ser, m.values.toList())) }
        flow.value = m.values.toList()
    }

    @Synchronized fun isTrusted(fp: String) = m.containsKey(fp)
    @Synchronized fun allows(fp: String, perm: String) = m[fp]?.perms?.contains(perm) ?: false
    @Synchronized fun all(): Map<String, String> = m.mapValues { it.value.name }

    @Synchronized fun add(fp: String, name: String, id: String = "", platform: String = "") {
        val old = m[fp]
        m[fp] = old?.copy(name = name, id = id.ifBlank { old.id }, platform = platform.ifBlank { old.platform })
            ?: Paired(fp, name, id, platform, System.currentTimeMillis())
        blockedFp.remove(fp); save()
    }
    @Synchronized fun setPerm(fp: String, perm: String, on: Boolean) {
        val p = m[fp] ?: return
        m[fp] = p.copy(perms = if (on) p.perms + perm else p.perms - perm); save()
    }
    /** Tek cihazı kaldırır; elle bağlanılana kadar bu cihazdan gelen eşleşme istekleri yok sayılır. */
    @Synchronized fun remove(fp: String) {
        val p = m.remove(fp)
        blockedFp.add(fp); p?.id?.takeIf { it.isNotBlank() }?.let { blockedId.add(it) }
        save()
    }
    @Synchronized fun clear() { m.clear(); blockedFp.clear(); blockedId.clear(); runCatching { legacyFile.writeText("{}") }; save() }
    fun isBlocked(fp: String, id: String = "") = fp in blockedFp || (id.isNotBlank() && id in blockedId)
    fun unblockAll() { blockedFp.clear(); blockedId.clear() }
}

fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
fun hexOf(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
fun bytesOf(h: String): ByteArray = runCatching { ByteArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }.getOrDefault(ByteArray(0))

/** Taahhüt-açma ile üretilen eşleşme kodu: iki parmak izine ve iki taraflı rastgele değere bağlıdır. */
fun sasCode(fpA: String, nA: ByteArray, fpB: String, nB: ByteArray): String {
    val aFirst = fpA < fpB
    val f1 = if (aFirst) fpA else fpB; val n1 = if (aFirst) nA else nB
    val f2 = if (aFirst) fpB else fpA; val n2 = if (aFirst) nB else nA
    val h = sha256("$f1|$f2|${hexOf(n1)}|${hexOf(n2)}".toByteArray())
    return "%06d".format(BigInteger(1, h.copyOf(4)).mod(BigInteger.valueOf(1_000_000)).toInt())
}

/** Cihaza özel RSA anahtarı + kendinden imzalı sertifika. Güven = sertifika parmak izi sabitleme (pinning). */
class Identity(dir: File) {
    private val pw = "jubatus".toCharArray()
    val ctx: SSLContext
    val fingerprint: String

    init {
        dir.mkdirs()
        runCatching { java.nio.file.Files.setPosixFilePermissions(dir.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")) }
        val f = File(dir, "identity-ec.p12")
        val ks = KeyStore.getInstance("PKCS12")
        if (f.exists()) f.inputStream().use { ks.load(it, pw) } else {
            val kp = KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val n = X500Name("CN=jubatus-remote")
            val now = Date()
            val holder = JcaX509v3CertificateBuilder(n, BigInteger.valueOf(System.nanoTime()), now,
                Date(now.time + 3650L * 86_400_000), n, kp.public)
                .build(JcaContentSignerBuilder("SHA256withECDSA").build(kp.private))
            val cert = JcaX509CertificateConverter().getCertificate(holder)
            ks.load(null, null); ks.setKeyEntry("id", kp.private, pw, arrayOf(cert))
            f.outputStream().use { ks.store(it, pw) }
        }
        fingerprint = fingerprint((ks.getCertificate("id") as X509Certificate).encoded)
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, pw) }
        // Bilerek her sertifikayı TLS katmanında kabul eder: gerçek doğrulama Session içinde
        // parmak izi sabitleme + iki taraflı kod onayı ile yapılır. Güvenilmeyen cihaz veri paketi gönderemez.
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>, a: String) {}
            override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {}
            override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
        }
        ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, arrayOf(tm), SecureRandom()) }
    }
}
