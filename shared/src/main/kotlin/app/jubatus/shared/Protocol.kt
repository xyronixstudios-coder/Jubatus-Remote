// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.shared

import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.io.File

const val PORT = 47616
val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Tüm mesajlar: [4 bayt uzunluk][JSON Packet][payload bayt]. */
@Serializable
data class Packet(val type: String, val data: JsonObject = JsonObject(emptyMap()), val payload: Long = 0) {
    fun s(k: String) = data[k]?.jsonPrimitive?.contentOrNull ?: ""
    fun d(k: String) = data[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
    fun i(k: String) = d(k).toInt()
}

@Serializable data class DeviceInfo(val id: String, val name: String, val platform: String)
class PairReq(val peer: DeviceInfo, val code: String, val answer: CompletableDeferred<Boolean>)

fun pkt(type: String, vararg kv: Pair<String, Any?>, payload: Long = 0) = Packet(type, buildJsonObject {
    kv.forEach { (k, v) ->
        when (v) { is Number -> put(k, v); is Boolean -> put(k, v); null -> put(k, JsonNull); else -> put(k, v.toString()) }
    }
}, payload)

object T {
    const val PING = "ping"; const val BYE = "bye"; const val NOTICE = "notice"; const val CALL_ROUTE = "call.route"; const val CLIP = "clip"; const val FILE_ACK = "file.ack"; const val MEDIA = "media"; const val MEDIA_CMD = "media.cmd"
    const val HELLO = "hello"; const val PAIR_STATE = "pair.state"; const val PAIR_OK = "pair.ok"; const val PAIR_NO = "pair.no"; const val PAIR_COMMIT = "pair.commit"; const val PAIR_REVEAL = "pair.reveal"
    const val BATTERY = "battery"; const val NOTIF = "notif"; const val CALL = "call"
    const val CALL_ANSWER = "call.answer"; const val CALL_REJECT = "call.reject"
    const val FIND = "find"; const val FIND_STOP = "find.stop"
    const val LOCATION = "loc"; const val PC_LOC = "pc.loc"; const val FILE = "file"
    const val SCREEN_START = "screen.start"; const val SCREEN_STOP = "screen.stop"; const val FRAME = "frame"
    const val TAP = "tap"; const val SWIPE = "swipe"
    const val VOL_SET = "vol.set"; const val PC_STATUS = "pc.status"; const val PC_CMD = "pc.cmd"
    const val MOVE = "mouse.move"; const val CLICK = "mouse.click"; const val SCROLL = "mouse.scroll"
}

@Serializable
data class ThemeSettings(
    val mode: String = "system",          // system | dark | light
    val primary: Long = 0xFF7C4DFF,
    val secondary: Long = 0xFF00BFA5,
    val tertiary: Long = 0xFFFF6E40,
    val background: Long = 0,             // 0 = varsayılan
    val bgImage: String = "",
    val lang: String = "auto",
    val glass: Boolean = false,
) {
    fun save(f: File) = runCatching { f.writeText(json.encodeToString(serializer(), this)) }
    companion object {
        fun load(f: File) = runCatching { json.decodeFromString(serializer(), f.readText()) }.getOrDefault(ThemeSettings())
    }
}

const val REPO_URL = "https://github.com/xyronixstudios-coder/Jubatus-Remote"
const val RELEASES_URL = "$REPO_URL/releases/latest"
const val APK_URL = "$REPO_URL/releases/latest/download/JubatusRemote.apk"
const val DEB_URL = "$REPO_URL/releases/latest/download/jubatus-remote_amd64.deb"
const val APPIMAGE_URL = "$REPO_URL/releases/latest/download/JubatusRemote-x86_64.AppImage"
