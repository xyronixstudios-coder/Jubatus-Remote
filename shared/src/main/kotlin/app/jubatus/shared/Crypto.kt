// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.shared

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

class TrustStore(private val file: File) {
    private val ser = MapSerializer(String.serializer(), String.serializer())
    private val m = mutableMapOf<String, String>().apply {
        runCatching { putAll(json.decodeFromString(ser, file.readText())) }
    }
    @Synchronized fun isTrusted(fp: String) = m.containsKey(fp)
    @Synchronized fun add(fp: String, name: String) { m[fp] = name; file.writeText(json.encodeToString(ser, m)) }
    @Synchronized fun clear() { m.clear(); file.writeText("{}") }
    @Synchronized fun all(): Map<String, String> = m.toMap()
}

/** Cihaza özel RSA anahtarı + kendinden imzalı sertifika. Güven = sertifika parmak izi sabitleme (pinning). */
class Identity(dir: File) {
    private val pw = "jubatus".toCharArray()
    val ctx: SSLContext
    val fingerprint: String

    init {
        dir.mkdirs()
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
