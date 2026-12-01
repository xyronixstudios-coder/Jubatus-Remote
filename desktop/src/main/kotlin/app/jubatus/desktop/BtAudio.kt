// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

/** Arama sesini bu PC'ye (Bluetooth HFP) alır / telefona geri verir. Jubatus bağlantısı Wi-Fi veya kablo olsa da ses Bluetooth'tan gider. */
object BtAudio {
    @Volatile var phoneBtName = ""
    private var prevSink = ""
    private var prevSource = ""

    private fun ctl(vararg a: String) = Linux.run("bluetoothctl", *a)

    private fun devices(): List<String> {
        val all = LinkedHashSet<String>()
        listOf(arrayOf("devices", "Paired"), arrayOf("paired-devices"), arrayOf("devices")).forEach { a ->
            ctl(*a)?.lines()?.filter { it.startsWith("Device ") }?.forEach { l -> l.split(" ").getOrNull(1)?.let { all.add(it) } }
        }
        return all.toList()
    }

    /** Telefonu ada, "phone" simgesine ve Handsfree Audio Gateway profiline göre bulur. */
    private fun pick(name: String): String? {
        var best: String? = null; var bs = 0
        for (m in devices()) {
            val info = ctl("info", m) ?: continue
            val n = Regex("Name: (.*)").find(info)?.groupValues?.get(1)?.trim() ?: ""
            var sc = 0
            if (phoneBtName.isNotBlank() && n.equals(phoneBtName, true)) sc += 100
            if (name.isNotBlank() && (n.equals(name, true) || n.contains(name, true))) sc += 80
            if (info.contains("Icon: phone")) sc += 50
            if (info.contains("0000111f", true)) sc += 40
            if (info.contains("Paired: yes")) sc += 5
            if (info.contains("Connected: yes")) sc += 3
            if (sc > bs) { bs = sc; best = m }
        }
        return if (bs >= 40) best else null
    }

    private fun pa(kind: String, tag: String, skipMonitor: Boolean): String? =
        Linux.run("pactl", "list", "short", kind)?.lines()
            ?.firstOrNull { it.contains(tag, true) && !(skipMonitor && it.contains(".monitor")) }?.split("\t")?.getOrNull(1)

    fun toPc(name: String): String {
        val m = pick(name) ?: return "bt_nodev"
        val tag = m.replace(":", "_")
        if (ctl("info", m)?.contains("Connected: yes") != true) ctl("connect", m)
        var card: String? = null
        repeat(16) { if (card == null) { card = pa("cards", tag, false); if (card == null) Thread.sleep(500) } }
        val c = card ?: return "bt_noconnect"
        val sink = Linux.run("pactl", "get-default-sink")?.trim() ?: ""
        val src = Linux.run("pactl", "get-default-source")?.trim() ?: ""
        if (sink.isNotBlank() && !sink.contains(tag, true)) prevSink = sink
        if (src.isNotBlank() && !src.contains(tag, true)) prevSource = src
        val ok = listOf("headset-head-unit", "headset-head-unit-msbc", "headset-head-unit-cvsd").any { Linux.run("pactl", "set-card-profile", c, it) != null }
        if (!ok) return "bt_noprofile"
        Thread.sleep(900)
        pa("sinks", tag, false)?.let { Linux.run("pactl", "set-default-sink", it) }
        pa("sources", tag, true)?.let { Linux.run("pactl", "set-default-source", it) }
        return "bt_ok"
    }

    fun toPhone(name: String) {
        val m = pick(name) ?: return
        val tag = m.replace(":", "_")
        pa("cards", tag, false)?.let { Linux.run("pactl", "set-card-profile", it, "a2dp-sink") }
        if (prevSink.isNotBlank()) Linux.run("pactl", "set-default-sink", prevSink)
        if (prevSource.isNotBlank()) Linux.run("pactl", "set-default-source", prevSource)
    }
}
