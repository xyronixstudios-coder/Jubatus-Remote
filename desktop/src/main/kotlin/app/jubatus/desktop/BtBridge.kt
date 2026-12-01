// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** BlueZ RFCOMM profili açar; gelen Bluetooth bağlantısını yerel TLS sunucusuna köprüler. */
object BtBridge {
    private val PY = """
import sys, socket, threading
try:
    import dbus, dbus.service, dbus.mainloop.glib
    from gi.repository import GLib
except Exception:
    print("bluetooth: python3-dbus ve python3-gi gerekli (sudo apt install python3-dbus python3-gi)", flush=True)
    sys.exit(2)
UUID = "7a1b6f0e-5d1c-4c8e-9d2e-4a6b1c0f7a11"
PORT = int(sys.argv[1])

def pipe(a, b):
    try:
        while True:
            d = a.recv(4096)
            if not d: break
            b.sendall(d)
    except Exception:
        pass
    for x in (a, b):
        try: x.shutdown(socket.SHUT_RDWR)
        except Exception: pass

def bridge(bt):
    try:
        t = socket.create_connection(("127.0.0.1", PORT))
    except Exception as e:
        print("bluetooth: yerel sunucuya bağlanılamadı " + str(e), flush=True); return
    threading.Thread(target=pipe, args=(bt, t), daemon=True).start()
    pipe(t, bt)

class Prof(dbus.service.Object):
    @dbus.service.method("org.bluez.Profile1", in_signature="", out_signature="")
    def Release(self): pass
    @dbus.service.method("org.bluez.Profile1", in_signature="oha{sv}", out_signature="")
    def NewConnection(self, path, fd, props):
        s = socket.socket(fileno=fd.take())
        print("bluetooth: telefon bağlandı", flush=True)
        threading.Thread(target=bridge, args=(s,), daemon=True).start()
    @dbus.service.method("org.bluez.Profile1", in_signature="o", out_signature="")
    def RequestDisconnection(self, path): pass

try:
    dbus.mainloop.glib.DBusGMainLoop(set_as_default=True)
    bus = dbus.SystemBus()
    Prof(bus, "/jubatus/profile")
    mgr = dbus.Interface(bus.get_object("org.bluez", "/org/bluez"), "org.bluez.ProfileManager1")
    mgr.RegisterProfile("/jubatus/profile", UUID, {"Name": "Jubatus Remote", "Role": "server",
        "RequireAuthentication": False, "RequireAuthorization": False})
    print("bluetooth: köprü hazır", flush=True)
    GLib.MainLoop().run()
except Exception as e:
    print("bluetooth: başlatılamadı " + str(e), flush=True)
    sys.exit(3)
"""

    fun start() {
        Core.node.scope.launch {
            delay(2500)
            var tries = 0
            while (isActive) {
                val f = File(Core.dir, "btbridge.py").apply { writeText(PY) }
                val p = runCatching { ProcessBuilder("python3", f.absolutePath, Core.node.port.toString()).redirectErrorStream(true).start() }.getOrNull()
                if (p == null) { Core.node.logLine("bluetooth: python3 bulunamadı"); return@launch }
                Runtime.getRuntime().addShutdownHook(Thread { p.destroy() })
                p.inputStream.bufferedReader().forEachLine { Core.node.logLine(it.take(160)) }
                if (p.waitFor() == 2 || ++tries >= 3) return@launch
                delay(10_000)
            }
        }
    }
}
