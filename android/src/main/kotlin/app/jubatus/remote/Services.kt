// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.*
import android.hardware.display.DisplayManager
import android.location.*
import android.media.*
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.*
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.jubatus.shared.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private fun Context.has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

/** Telefonu bul: yumuşak başlar, ~10 sn'de duyulur seviyeye çıkar. */
object FindPhone {
    private var mp: MediaPlayer? = null
    private var tone: AudioTrack? = null
    private var vib: Vibrator? = null
    private var appCtx: Context? = null
    private val h = Handler(Looper.getMainLooper())
    var active by mutableStateOf(false)

    private fun stopNow() {
        h.removeCallbacksAndMessages(null)
        runCatching { mp?.stop() }; runCatching { mp?.release() }; mp = null
        runCatching { tone?.stop() }; runCatching { tone?.release() }; tone = null
        runCatching { vib?.cancel() }; vib = null
        runCatching { appCtx?.getSystemService(NotificationManager::class.java)?.cancel(14) }
        active = false
    }
    fun stop() { h.post { stopNow() } }

    private fun chime(): AudioTrack {
        val rate = 22050; val n = rate * 2
        val pcm = ShortArray(n)
        for (i in 0 until n) {
            val tt = i / rate.toDouble(); val ph = tt % 1.0
            val f = if (ph < 0.5) 784.0 else 988.0
            val env = Math.exp(-5.0 * (ph % 0.5))
            pcm[i] = (Math.sin(2 * Math.PI * f * tt) * env * 22000).toInt().toShort()
        }
        val tr = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(n * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        tr.write(pcm, 0, n); tr.setLoopPoints(0, n, -1)
        return tr
    }

    fun start(c: Context, onDone: (String?) -> Unit) {
        h.post {
            appCtx = c.applicationContext
            stopNow()
            var err: String? = null
            try {
                val am = c.getSystemService(AudioManager::class.java)
                runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, (am.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.8).toInt(), 0) }
                for (type in listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)) {
                    val u = runCatching { RingtoneManager.getDefaultUri(type) }.getOrNull() ?: continue
                    val p = MediaPlayer()
                    try {
                        p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        p.setDataSource(c, u); p.isLooping = true; p.setVolume(.15f, .15f); p.prepare(); p.start()
                        mp = p; break
                    } catch (e: Exception) { runCatching { p.release() } }
                }
                if (mp == null) tone = chime().also { it.setVolume(.15f); it.play() }
                runCatching {
                    vib = c.getSystemService(Vibrator::class.java)
                    vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 900), 0))
                }
                active = true
                var v = .15f
                h.postDelayed(object : Runnable {
                    override fun run() { v = minOf(1f, v + .05f); mp?.setVolume(v, v); tone?.setVolume(v); if (v < 1f) h.postDelayed(this, 800) }
                }, 800)
                h.postDelayed({ stopNow() }, 90_000)
            } catch (e: Exception) { err = e.javaClass.simpleName + ": " + e.message; stopNow() }
            onDone(err)
        }
    }
}

class JubatusService : Service() {
    private var started = false; private var locStarted = false
    private var phoneListener: PhoneStateListener? = null
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Core.init(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("main", "Jubatus Remote", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(this, "main").setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentTitle("Jubatus Remote çalışıyor").setOngoing(true).build()
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        if (has(Manifest.permission.ACCESS_FINE_LOCATION)) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        try { ServiceCompat.startForeground(this, 1, n, type) } catch (e: Exception) { Core.node.logLine("servis başlatılamadı: ${e.message}") }
        if (!started) { started = true; boot() }
        if (!locStarted && has(Manifest.permission.ACCESS_FINE_LOCATION)) { locStarted = true; startLocation() }
        return START_STICKY
    }

    private fun boot() {
        getSystemService(WifiManager::class.java).createMulticastLock("jubatus").apply { setReferenceCounted(false); acquire() }
        Core.node.onConnected = { s ->
            Core.node.scope.launch { Core.lastBattery?.let { s.send(it) }; Core.lastLoc?.let { s.send(it) }; runCatching { s.send(pkt("btinfo", "name" to btName(this@JubatusService))) }; MediaBridge.connected() }
        }
        Core.node.logLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        Core.node.logLine("yerel ağ izni: " + if (Build.VERSION.SDK_INT < 36) "gerekmiyor" else if (has("android.permission.ACCESS_LOCAL_NETWORK")) "verildi" else "VERİLMEDİ")
        Core.node.start()
        BtLink.start(this, Core.node)
        runCatching { getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) { Core.node.kick() }
            override fun onLost(network: android.net.Network) { Core.node.kick() }
        }) }
        ContextCompat.registerReceiver(this, object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val p = pkt(T.BATTERY, "level" to l, "charging" to (st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL))
                Core.lastBattery = p; Core.node.broadcast(p); Core.usbHint(i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == BatteryManager.BATTERY_PLUGGED_USB)
            }
        }, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun startCalls() {
        phoneListener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, number: String?) {
                val s = when (state) { TelephonyManager.CALL_STATE_RINGING -> "ringing"; TelephonyManager.CALL_STATE_OFFHOOK -> "offhook"; else -> "idle" }
                Calls.phoneState = s; val n = number ?: ""; Core.node.scope.launch { Core.node.broadcast(pkt(T.CALL, "state" to s, "number" to n, "name" to contactName(this@JubatusService, n))) }
            }
        }
        getSystemService(TelephonyManager::class.java).listen(phoneListener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        val lm = getSystemService(LocationManager::class.java)
        val l = object : LocationListener {
            override fun onLocationChanged(loc: Location) { Core.node.scope.launch {
                @Suppress("DEPRECATION")
                val a = runCatching { Geocoder(this@JubatusService, Locale("tr")).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.getAddressLine(0) }.getOrNull() ?: ""
                val p = pkt(T.LOCATION, "lat" to loc.latitude, "lon" to loc.longitude, "address" to a)
                Core.lastLoc = p; Core.node.broadcast(p) } }
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
            @Deprecated("old API") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        }
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { lm.isProviderEnabled(it) }
            .forEach { lm.requestLocationUpdates(it, 30_000L, 25f, l, Looper.getMainLooper()) }
    }
}

fun realSize(c: Context): Pair<Int, Int> {
    val wm = c.getSystemService(android.view.WindowManager::class.java)
    return if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.let { it.width() to it.height() }
    else { val m = android.util.DisplayMetrics(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m); m.widthPixels to m.heightPixels }
}

/** MediaProjection -> JPEG. Tam çözünürlük, ayrı iş parçacığı, kare atlama, otomatik kalite. */
class ScreenService : Service() {
    companion object {
        @Volatile var running = false; @Volatile var quality = 70; @Volatile var scale = 100
        @Volatile var fps = 15; @Volatile var auto = true
    }
    private var proj: MediaProjection? = null
    private var vd: android.hardware.display.VirtualDisplay? = null
    private var ir: ImageReader? = null
    private var th: HandlerThread? = null
    private var handler: Handler? = null
    private var bmp: Bitmap? = null
    private var curQ = 70f
    private var curW = 0; private var curH = 0
    private val busy = AtomicBoolean(false)
    @Volatile private var last = 0L
    private val dl = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { if (running) attach() }
    }
    override fun onBind(i: Intent?): IBinder? = null

    private fun attach() {
        val (rw, rh) = realSize(this)
        val k = minOf(1f, 1280f / maxOf(rw, rh))
        val w = (rw * k).toInt() / 2 * 2; val h = (rh * k).toInt() / 2 * 2
        if (w == curW && h == curH && vd != null) return
        curW = w; curH = h
        val old = ir
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ frame(it, w, h) }, handler)
        val dpi = resources.displayMetrics.densityDpi
        if (vd == null) vd = proj!!.createVirtualDisplay("jubatus", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler)
        else { vd!!.resize(w, h, dpi); vd!!.surface = r.surface }
        ir = r; bmp = null
        runCatching { old?.close() }
    }

    private fun frame(r: ImageReader, w: Int, h: Int) {
        val img = try { r.acquireLatestImage() } catch (e: Exception) { null } ?: return
        try {
            val now = SystemClock.uptimeMillis()
            if (now - last < 1000L / fps.coerceAtLeast(1) || !busy.compareAndSet(false, true)) return
            last = now
            val pl = img.planes[0]; val pad = (pl.rowStride - pl.pixelStride * w) / pl.pixelStride
            val full = bmp?.takeIf { it.width == w + pad && it.height == h } ?: Bitmap.createBitmap(w + pad, h, Bitmap.Config.ARGB_8888).also { bmp = it }
            full.copyPixelsFromBuffer(pl.buffer)
            val src = if (pad == 0) full else Bitmap.createBitmap(full, 0, 0, w, h)
            val out = if (scale < 100) Bitmap.createScaledBitmap(src, w * scale / 100, h * scale / 100, true) else src
            val o = ByteArrayOutputStream(96 * 1024)
            out.compress(Bitmap.CompressFormat.JPEG, if (auto) curQ.toInt() else quality, o)
            if (out !== src) out.recycle(); if (src !== full) src.recycle()
            val bytes = o.toByteArray()
            Core.node.scope.launch {
                val t0 = SystemClock.uptimeMillis()
                try { Core.node.sessions.value.forEach { runCatching { it.sendBytes(T.FRAME, bytes) } } }
                finally {
                    val ms = SystemClock.uptimeMillis() - t0
                    if (ms > 120) curQ = maxOf(30f, curQ - 8f) else if (ms < 50) curQ = minOf(85f, curQ + 2f)
                    busy.set(false)
                }
            }
        } catch (e: Exception) { busy.set(false) } finally { img.close() }
    }

    @Suppress("DEPRECATION")
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Core.init(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("main", "Jubatus Remote", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(this, "main").setSmallIcon(android.R.drawable.ic_menu_share).setContentTitle(L("sharing")).build()
        ServiceCompat.startForeground(this, 2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        if (running) return START_NOT_STICKY
        val data = i?.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY
        proj = getSystemService(MediaProjectionManager::class.java).getMediaProjection(i.getIntExtra("code", 0), data)
        th = HandlerThread("jubatus-screen").also { it.start() }
        handler = Handler(th!!.looper)
        proj!!.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopSelf() } }, handler)
        getSystemService(DisplayManager::class.java).registerDisplayListener(dl, handler)
        running = true
        attach()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        runCatching { getSystemService(DisplayManager::class.java).unregisterDisplayListener(dl) }
        runCatching { vd?.release() }; runCatching { ir?.close() }; runCatching { proj?.stop() }; th?.quitSafely()
        vd = null; ir = null; proj = null
        super.onDestroy()
    }
}
