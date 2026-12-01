// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import app.jubatus.shared.USB_PORT
import app.jubatus.shared.json
import kotlinx.serialization.json.*
import java.awt.MouseInfo
import java.awt.Robot
import java.awt.event.InputEvent
import java.io.File
import java.net.URL

data class PcStat(val cpu: Int, val ramUsed: Int, val ramTotal: Int, val uptimeMin: Int, val volume: Int, val host: String)

object Linux {
    fun run(vararg c: String): String? = try {
        val p = ProcessBuilder(*c).redirectErrorStream(true).start()
        val o = p.inputStream.bufferedReader().readText(); p.waitFor()
        if (p.exitValue() == 0) o else null
    } catch (_: Exception) { null }

    private val have = mutableMapOf<String, Boolean>()
    fun has(c: String) = have.getOrPut(c) { run("which", c) != null }

    fun getVolume(): Int = run("wpctl", "get-volume", "@DEFAULT_AUDIO_SINK@")
        ?.substringAfter("Volume:", "")?.trim()?.split(" ")?.firstOrNull()?.toDoubleOrNull()?.let { (it * 100).toInt() }
        ?: run("pactl", "get-sink-volume", "@DEFAULT_SINK@")?.let { Regex("(\\d+)%").find(it)?.groupValues?.get(1)?.toInt() } ?: -1

    fun setVolume(p: Int) {
        val v = p.coerceIn(0, 100)
        run("wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", "%.2f".format(v / 100.0)) ?: run("pactl", "set-sink-volume", "@DEFAULT_SINK@", "$v%")
    }

    fun move(dx: Int, dy: Int) = when {
        has("ydotool") -> run("ydotool", "mousemove", "-x", "$dx", "-y", "$dy")
        has("xdotool") -> run("xdotool", "mousemove_relative", "--", "$dx", "$dy")
        else -> { val p = MouseInfo.getPointerInfo().location; Robot().mouseMove(p.x + dx, p.y + dy); "" }
    }
    fun click(right: Boolean) = when {
        has("ydotool") -> run("ydotool", "click", if (right) "0xC1" else "0xC0")
        has("xdotool") -> run("xdotool", "click", if (right) "3" else "1")
        else -> { val m = if (right) InputEvent.BUTTON3_DOWN_MASK else InputEvent.BUTTON1_DOWN_MASK
            Robot().apply { mousePress(m); mouseRelease(m) }; "" }
    }
    fun scroll(dy: Int) = when {
        has("ydotool") -> run("ydotool", "mousemove", "-w", "-x", "0", "-y", "${-dy}")
        has("xdotool") -> run("xdotool", "click", if (dy > 0) "5" else "4")
        else -> { Robot().mouseWheel(dy.coerceIn(-3, 3)); "" }
    }
    private var ring: Process? = null
    @Synchronized fun ringStart() {
        ringStop()
        if (!has("paplay")) return
        ring = runCatching { ProcessBuilder("sh", "-c", "while true; do paplay /usr/share/sounds/freedesktop/stereo/phone-incoming-call.oga || sleep 2; done").start() }.getOrNull()
    }
    @Synchronized fun ringStop() {
        ring?.let { p -> val kids = p.descendants().toList(); p.destroy(); kids.forEach { it.destroy() } }
        ring = null
    }

    fun geocode(q: String): Triple<Double, Double, String>? = runCatching {
        val c = URL("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + java.net.URLEncoder.encode(q, "UTF-8")).openConnection()
        c.setRequestProperty("User-Agent", "JubatusRemote/1.0"); c.connectTimeout = 6000; c.readTimeout = 8000
        val o = json.parseToJsonElement(c.getInputStream().bufferedReader().readText()).jsonArray.firstOrNull()?.jsonObject ?: return@runCatching null
        Triple(o["lat"]!!.jsonPrimitive.content.toDouble(), o["lon"]!!.jsonPrimitive.content.toDouble(), o["display_name"]!!.jsonPrimitive.content)
    }.getOrNull()

    fun notify(title: String, text: String) { run("notify-send", "-a", "Jubatus Remote", title, text) }
    fun adbReverse(p: Int = Core.node.port): String = try {
        val pr = ProcessBuilder("adb", "reverse", "tcp:$USB_PORT", "tcp:$p").redirectErrorStream(true).start()
        val o = pr.inputStream.bufferedReader().readText().trim(); pr.waitFor()
        if (pr.exitValue() == 0) "ok" else o.ifBlank { "hata" }
    } catch (e: Exception) { e.message ?: "hata" }
    fun command(cmd: String) { when (cmd) { "lock" -> run("loginctl", "lock-session"); "suspend" -> run("systemctl", "suspend") } }

    fun status(): PcStat {
        val cores = Runtime.getRuntime().availableProcessors()
        val load = File("/proc/loadavg").readText().split(" ")[0].toDouble()
        val mem = File("/proc/meminfo").readLines().associate { it.substringBefore(":") to (it.substringAfter(":").trim().split(" ")[0].toLongOrNull() ?: 0L) }
        val tot = (mem["MemTotal"] ?: 0) / 1024; val used = tot - (mem["MemAvailable"] ?: 0) / 1024
        val up = File("/proc/uptime").readText().split(" ")[0].toDouble().toInt() / 60
        return PcStat((load * 100 / cores).toInt().coerceIn(0, 100), used.toInt(), tot.toInt(), up, getVolume(), Core.me.name)
    }

    /** Yalnızca kullanıcı açarsa: IP tabanlı yaklaşık konum. */
    fun ipLocation(): JsonObject? = runCatching {
        json.parseToJsonElement(URL("https://ipwho.is/").readText()).jsonObject
    }.getOrNull()
}
