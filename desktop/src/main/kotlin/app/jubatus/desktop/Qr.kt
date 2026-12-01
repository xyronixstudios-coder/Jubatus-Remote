// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.awt.image.BufferedImage
import java.io.File

fun qrImage(text: String, px: Int = 480): ImageBitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, px, px, mapOf(EncodeHintType.MARGIN to 0))
    val img = BufferedImage(px, px, BufferedImage.TYPE_INT_RGB)
    for (x in 0 until px) for (y in 0 until px) img.setRGB(x, y, if (m.get(x, y)) 0x000000 else 0xFFFFFF)
    return img.toComposeImageBitmap()
}

object Onboard {
    private val f = File(Core.dir, "onboarded")
    var show by mutableStateOf(!f.exists() && Core.node.trust.all().isEmpty())
    fun finish() { show = false; runCatching { f.writeText("1") } }
}
