// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.jubatus.shared.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ANSWER = listOf("answer", "accept", "pick up", "cevapla", "yanıtla", "yanitla", "kabul", "antworten", "annehmen",
    "répondre", "repondre", "décrocher", "decrocher", "contestar", "responder", "aceptar", "ответить", "принять")
private val REJECT = listOf("decline", "reject", "dismiss", "hang up", "hangup", "end call", "end", "ignore", "reddet", "kapat",
    "sonlandır", "sonlandir", "ablehnen", "auflegen", "beenden", "refuser", "raccrocher", "rechazar", "colgar", "отклонить", "завершить", "сбросить")

fun matches(t: String, words: List<String>): Boolean {
    val x = t.lowercase().trim()
    if (x.isEmpty()) return false
    return words.any { w -> if (w.length <= 3) x == w || x.split(" ", "\n").contains(w) else x.contains(w) }
}

class CallRef(val key: String, val pkg: String, val app: String, val name: String, val sbn: StatusBarNotification, val incoming: Boolean)

object Calls {
    @Volatile var phoneState = "idle"
    @Volatile var ref: CallRef? = null
    private fun log(s: String) = Core.node.logLine(s)

    fun isDialerPkg(p: String) = listOf("incallui", "dialer", "telecom", "android.phone", "telephonyui").any { p.contains(it) }

    @Suppress("DEPRECATION")
    fun appLabel(ctx: Context, n: Notification, pkg: String): String {
        val ai = runCatching {
            if (Build.VERSION.SDK_INT >= 33) n.extras.getParcelable("android.appInfo", ApplicationInfo::class.java)
            else n.extras.getParcelable<ApplicationInfo>("android.appInfo")
        }.getOrNull()
        return runCatching { ctx.packageManager.getApplicationLabel(ai ?: ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }

    /** "incoming" / "ongoing" / null (arama bildirimi değil) */
    fun classify(sbn: StatusBarNotification): String? {
        if (true) return null
        val n = sbn.notification; val ex = n.extras
        val titles = n.actions?.map { it.title?.toString() ?: "" } ?: emptyList()
        val hasAns = titles.any { matches(it, ANSWER) } || ex.containsKey("android.answerIntent")
        val hasRej = titles.any { matches(it, REJECT) } || ex.containsKey("android.declineIntent") || ex.containsKey("android.hangUpIntent")
        val type = ex.getInt("android.callType", 0)
        val isCall = n.category == Notification.CATEGORY_CALL || type != 0
        if (!isCall && !(hasAns && hasRej)) return null
        return if (type == 1 || type == 3 || (type == 0 && hasAns)) "incoming" else "ongoing"
    }

    fun onCallNotif(ctx: Context, sbn: StatusBarNotification, kind: String) {
        val title = (sbn.notification.extras.getCharSequence("android.title") ?: "").toString()
        val r = CallRef(sbn.key, sbn.packageName, appLabel(ctx, sbn.notification, sbn.packageName), title, sbn, kind == "incoming")
        val prev = ref
        ref = r
        if (phoneState != "idle" || isDialerPkg(sbn.packageName)) { if (prev == null) log("arama bildirimi bulundu (yedek yol): ${sbn.packageName}"); return }
        if (prev != null && prev.key == r.key && prev.incoming == r.incoming) return
        log("uygulama araması: ${r.app} (${kind})")
        Core.node.broadcast(pkt(T.CALL, "state" to (if (r.incoming) "ringing" else "offhook"), "number" to "", "name" to title, "app" to r.app))
    }

    fun onRemoved(sbn: StatusBarNotification) {
        val r = ref ?: return
        if (r.key != sbn.key) return
        ref = null
        Core.node.scope.launch {
            delay(900)
            if (ref == null && phoneState == "idle" && !isDialerPkg(r.pkg)) Core.node.broadcast(pkt(T.CALL, "state" to "idle"))
        }
    }

    @Suppress("DEPRECATION")
    private fun pendingFor(n: Notification, answer: Boolean): PendingIntent? {
        val ex = n.extras
        fun pi(k: String): PendingIntent? = runCatching {
            if (Build.VERSION.SDK_INT >= 33) ex.getParcelable(k, PendingIntent::class.java) else ex.getParcelable<PendingIntent>(k)
        }.getOrNull()
        pi(if (answer) "android.answerIntent" else "android.declineIntent")?.let { return it }
        if (!answer) pi("android.hangUpIntent")?.let { return it }
        n.actions?.forEach { a -> if (matches(a.title?.toString() ?: "", if (answer) ANSWER else REJECT)) a.actionIntent?.let { return it } }
        return null
    }

    private fun fire(ctx: Context, pi: PendingIntent) {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                val o = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                pi.send(ctx, 0, null, null, null, null, o.toBundle()); return
            } catch (_: Exception) { }
        }
        pi.send()
    }

    @SuppressLint("MissingPermission")
    private fun telecom(ctx: Context, answer: Boolean): String {
        if (ctx.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return "izin yok (ANSWER_PHONE_CALLS)"
        val tm = ctx.getSystemService(TelecomManager::class.java)
        return if (answer) { tm.acceptRingingCall(); "ok" } else if (Build.VERSION.SDK_INT >= 28) { if (tm.endCall()) "ok" else "endCall false döndü" } else "desteklenmiyor"
    }

    private fun viaNotif(ctx: Context, answer: Boolean): String {
        val list = LinkedHashMap<String, StatusBarNotification>()
        ref?.let { list[it.key] = it.sbn }
        runCatching { NotifService.inst?.activeNotifications?.filter { classify(it) != null }?.forEach { list[it.key] = it } }
        if (list.isEmpty()) return "arama bildirimi yok"
        for (sbn in list.values) { val pi = pendingFor(sbn.notification, answer) ?: continue; fire(ctx, pi); return "ok" }
        return "bildirimde düğme yok"
    }

    private fun viaA11y(answer: Boolean): String {
        val a = RemoteAccessibility.inst ?: return "erişilebilirlik kapalı"
        return if (a.clickText(if (answer) ANSWER else REJECT)) "ok" else "ekranda düğme bulunamadı (pencereler: ${a.lastSeen})"
    }

    private fun headset(ctx: Context): String {
        val am = ctx.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_HEADSETHOOK))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_HEADSETHOOK))
        return "ok"
    }

    private suspend fun verify(answer: Boolean, isPhone: Boolean): Boolean {
        repeat(6) {
            delay(300)
            val ok = if (isPhone) (if (answer) phoneState == "offhook" else phoneState == "idle")
                     else (if (answer) (ref == null || ref?.incoming == false) else ref == null)
            if (ok) return true
        }
        return false
    }

    fun act(ctx: Context, s: Session, answer: Boolean) {
        Core.node.scope.launch {
            val label = if (answer) "cevapla" else "reddet"
            val isPhone = phoneState != "idle"
            if (!isPhone && ref == null) {
                log("arama $label: aktif arama yok")
                runCatching { s.send(pkt(T.NOTICE, "code" to "call_none")) }; return@launch
            }
            val steps = mutableListOf<Pair<String, () -> String>>()
            if (isPhone) steps += "telecom" to { telecom(ctx, answer) }
            steps += "bildirim" to { viaNotif(ctx, answer) }
            steps += "erişilebilirlik" to { viaA11y(answer) }
            if (isPhone && answer) steps += "kulaklık tuşu" to { headset(ctx) }
            var ok = false
            val trail = mutableListOf<String>()
            for ((name, fn) in steps) {
                val r = try { fn() } catch (e: Throwable) { e.javaClass.simpleName + ": " + e.message }
                log("arama $label → $name: $r")
                trail.add("$name: $r")
                if (r != "ok") continue
                if (verify(answer, isPhone)) { ok = true; break } else log("arama $label → $name gönderildi ama sonuç görülmedi")
            }
            runCatching { s.send(pkt(T.NOTICE, "code" to if (ok) "call_ok" else "call_fail", "detail" to (if (ok) "" else trail.joinToString("\n")))) }
        }
    }
}

class NotifService : NotificationListenerService() {
    companion object { @Volatile var inst: NotifService? = null }
    override fun onListenerConnected() { inst = this; Core.init(this); MediaBridge.attach(this) }
    override fun onListenerDisconnected() { inst = null }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        Core.init(this)
        val kind = Calls.classify(sbn)
        if (kind != null) { Calls.onCallNotif(this, sbn, kind); return }
        if (sbn.isOngoing) return
        val e = sbn.notification.extras
        Core.node.broadcast(pkt(T.NOTIF, "app" to Calls.appLabel(this, sbn.notification, sbn.packageName),
            "title" to (e.getCharSequence("android.title") ?: ""), "text" to (e.getCharSequence("android.text") ?: "")))
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification) { Calls.onRemoved(sbn) }
}

class RemoteAccessibility : AccessibilityService() {
    companion object { var inst: RemoteAccessibility? = null }
    @Volatile var lastSeen = ""
    override fun onServiceConnected() { inst = this }
    override fun onUnbind(i: Intent?): Boolean { inst = null; return super.onUnbind(i) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        val (w, h) = realSize(this)
        val same = x1 == x2 && y1 == y2
        val p = Path().apply { moveTo(x1 * w, y1 * h); lineTo(x2 * w + if (same) 1f else 0f, y2 * h) }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, ms.coerceAtLeast(1))).build(), null, null)
    }

    /** Yalnızca arama uygulamasının / sistem arayüzünün penceresinde dokunur (başka uygulamaya yanlışlıkla basmamak için). */
    fun clickText(words: List<String>): Boolean {
        val roots = ArrayList<AccessibilityNodeInfo>()
        runCatching { windows.forEach { w -> w.root?.let { roots.add(it) } } }
        rootInActiveWindow?.let { roots.add(it) }
        lastSeen = roots.mapNotNull { it.packageName?.toString() }.distinct().joinToString()
        for (r in roots) {
            val p = r.packageName?.toString() ?: continue
            if (!(p == Calls.ref?.pkg || Calls.isDialerPkg(p) || p == "com.android.systemui")) continue
            val n = find(r, words) ?: continue
            var c: AccessibilityNodeInfo? = n
            while (c != null && !c.isClickable) c = c.parent
            if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        }
        return false
    }
    private fun find(n: AccessibilityNodeInfo, words: List<String>): AccessibilityNodeInfo? {
        if (matches(n.text?.toString() ?: "", words) || matches(n.contentDescription?.toString() ?: "", words)) return n
        for (i in 0 until n.childCount) n.getChild(i)?.let { c -> find(c, words)?.let { return it } }
        return null
    }
}
