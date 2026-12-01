// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract

fun contactName(c: Context, num: String): String {
    if (num.isBlank() || c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return ""
    return runCatching {
        c.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num)),
            arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) ?: "" else "" } ?: ""
    }.getOrDefault("")
}

/** Arama sesini Bluetooth (PC) ya da telefona yönlendirmeyi dener; cihaza göre sistem karar verebilir. */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
fun routeCallAudio(c: Context, toPc: Boolean) = runCatching {
    val am = c.getSystemService(AudioManager::class.java)
    if (toPc) {
        if (Build.VERSION.SDK_INT >= 31) am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }?.let { am.setCommunicationDevice(it) }
        else { am.startBluetoothSco(); am.isBluetoothScoOn = true }
        am.isSpeakerphoneOn = false
    } else {
        if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice() else { am.stopBluetoothSco(); am.isBluetoothScoOn = false }
    }
}

@SuppressLint("MissingPermission")
fun btName(c: Context): String = runCatching {
    if (Build.VERSION.SDK_INT >= 31 && c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) ""
    else c.getSystemService(BluetoothManager::class.java)?.adapter?.name ?: ""
}.getOrDefault("")
