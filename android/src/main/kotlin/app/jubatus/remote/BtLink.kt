// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.jubatus.shared.Node
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

/** Eşleşmiş bilgisayarlara Bluetooth (RFCOMM) ile kendiliğinden bağlanır; TLS yerel köprüden geçer. */
object BtLink {
    val SERVICE: UUID = UUID.fromString("7a1b6f0e-5d1c-4c8e-9d2e-4a6b1c0f7a11")
    private val fails = HashMap<String, Int>()
    private val next = HashMap<String, Long>()

    private fun pipe(a: InputStream, b: OutputStream, end: () -> Unit) = Thread {
        try { val buf = ByteArray(8192); while (true) { val n = a.read(buf); if (n < 0) break; b.write(buf, 0, n); b.flush() } }
        catch (_: Exception) {} finally { end() }
    }.start()

    @SuppressLint("MissingPermission")
    fun start(ctx: Context, node: Node) {
        node.scope.launch {
            while (isActive) {
                delay(6000)
                if (node.sessions.value.isNotEmpty()) continue
                if (Build.VERSION.SDK_INT >= 31 && ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) continue
                val ad = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: continue
                if (!ad.isEnabled) continue
                for (d in ad.bondedDevices.orEmpty()) {
                    if (node.sessions.value.isNotEmpty()) break
                    val cls = d.bluetoothClass?.majorDeviceClass
                    if (cls != null && cls != BluetoothClass.Device.Major.COMPUTER && cls != BluetoothClass.Device.Major.UNCATEGORIZED) continue
                    if ((next[d.address] ?: 0L) > System.currentTimeMillis()) continue
                    try {
                        ad.cancelDiscovery()
                        val bt = d.createInsecureRfcommSocketToServiceRecord(SERVICE)
                        bt.connect()
                        node.logLine("bluetooth: ${d.name} bağlandı")
                        val srv = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")); srv.soTimeout = 5000
                        node.dial("127.0.0.1", srv.localPort)
                        val s: Socket = srv.accept(); srv.close()
                        val end = { runCatching { bt.close() }; runCatching { s.close() }; Unit }
                        pipe(bt.inputStream, s.getOutputStream(), end)
                        pipe(s.getInputStream(), bt.outputStream, end)
                        fails[d.address] = 0
                    } catch (e: Exception) {
                        val n = (fails[d.address] ?: 0) + 1; fails[d.address] = n
                        next[d.address] = System.currentTimeMillis() + minOf(120_000L, 10_000L * n)
                    }
                }
            }
        }
    }
}
