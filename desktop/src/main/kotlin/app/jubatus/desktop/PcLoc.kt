// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.jubatus.shared.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.io.File

/** PC konumu: elle girilen adres (doğru) veya IP'den yaklaşık konum. Bağlanır bağlanmaz telefona gider. */
object PcLoc {
    private val f = File(Core.dir, "pc-address.txt")
    var address by mutableStateOf(runCatching { f.readText().trim() }.getOrDefault(""))
    var useIp by mutableStateOf(false)
    var status by mutableStateOf("")
    private var cur: Packet? = null

    fun init() {
        Core.node.onConnected = { s -> Core.node.scope.launch { cur?.let { runCatching { s.send(it) } } } }
        if (address.isNotBlank()) apply(address, false)
    }

    private fun publish(p: Packet) { cur = p; Core.node.broadcast(p) }

    fun apply(q: String, save: Boolean = true) {
        address = q.trim()
        if (save) runCatching { f.writeText(address) }
        if (address.isBlank()) {
            status = ""
            if (useIp) viaIp() else publish(pkt(T.PC_LOC, "lat" to 0.0, "lon" to 0.0, "address" to "", "src" to "none"))
            return
        }
        status = "…"
        Core.node.scope.launch {
            val r = Linux.geocode(address)
            if (r == null) { status = L("pc_addr_notfound"); return@launch }
            status = r.third
            publish(pkt(T.PC_LOC, "lat" to r.first, "lon" to r.second, "address" to r.third, "src" to "manual"))
        }
    }

    fun viaIp() {
        Core.node.scope.launch {
            val j = Linux.ipLocation() ?: run { status = L("pc_addr_notfound"); return@launch }
            fun d(k: String) = j[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
            fun s(k: String) = j[k]?.jsonPrimitive?.contentOrNull ?: ""
            val a = listOf(s("city"), s("region"), s("country")).filter { it.isNotBlank() }.joinToString(", ")
            status = a
            publish(pkt(T.PC_LOC, "lat" to d("latitude"), "lon" to d("longitude"), "address" to a, "src" to "ip"))
        }
    }
}
