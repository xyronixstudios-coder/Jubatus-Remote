// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jubatus.shared.*
import kotlinx.coroutines.delay

@Composable
private fun PhoneArt(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(modifier.size(78.dp, 140.dp).clip(RoundedCornerShape(16.dp)).background(cs.primaryContainer)
        .border(3.dp, cs.onSurface.copy(alpha = .75f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center, content = content)
}

@Composable
private fun PcArt(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(150.dp, 98.dp).clip(RoundedCornerShape(10.dp)).background(cs.primaryContainer)
            .border(3.dp, cs.onSurface.copy(alpha = .75f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center, content = content)
        Box(Modifier.size(24.dp, 10.dp).background(cs.onSurface.copy(alpha = .6f)))
        Box(Modifier.size(70.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(cs.onSurface.copy(alpha = .6f)))
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

@Composable
private fun NumRow(n: Int, text: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(cs.primary), contentAlignment = Alignment.Center) {
            Text("$n", color = cs.onPrimary, fontWeight = FontWeight.Bold)
        }
        Text(text, Modifier.weight(1f))
    }
}

@Composable
private fun IconRow(icon: ImageVector, title: String, text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Avatar(icon)
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold); Text(text, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun CmdBox(title: String, cmd: String, onCopy: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done) { delay(1500); done = false } }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontWeight = FontWeight.Bold)
        Text(cmd, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        OutlinedButton({ onCopy(cmd); done = true }) {
            Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text(if (done) L("ob_copied") else L("ob_cmd_copy"))
        }
    }
}

@Composable
private fun StepInstallOnPhone(qr: ImageBitmap?, onCopy: (String) -> Unit, onOpen: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Title(L("ob_pc1_title"))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        PhoneArt { Icon(Icons.Default.QrCodeScanner, null, Modifier.size(40.dp), tint = cs.onPrimaryContainer) }
        Icon(Icons.Default.ArrowForward, null, tint = cs.primary)
        Box(Modifier.size(190.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(10.dp)) {
            if (qr != null) Image(qr, null, Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
        }
    }
    NumRow(1, L("ob_pc1_a")); NumRow(2, L("ob_pc1_b")); NumRow(3, L("ob_pc1_c"))
    Text(L("ob_pc1_note"), style = MaterialTheme.typography.bodySmall)
    Text(APK_URL, fontFamily = FontFamily.Monospace, fontSize = 11.sp, textAlign = TextAlign.Center)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ onCopy(APK_URL) }) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text(L("ob_link_copy")) }
        OutlinedButton({ onOpen(RELEASES_URL) }) { Icon(Icons.Default.OpenInBrowser, null); Spacer(Modifier.width(6.dp)); Text(L("ob_link_open")) }
    }
}

@Composable
private fun StepInstallOnPc(onCopy: (String) -> Unit, onShare: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Title(L("ob_ph1_title"))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        PhoneArt { Icon(Icons.Default.Share, null, Modifier.size(36.dp), tint = cs.onPrimaryContainer) }
        Icon(Icons.Default.ArrowForward, null, tint = cs.primary)
        PcArt { Icon(Icons.Default.Download, null, Modifier.size(38.dp), tint = cs.onPrimaryContainer) }
    }
    NumRow(1, L("ob_ph1_a"))
    Button({ onShare("Jubatus Remote (Linux)\n$DEB_URL\n$APPIMAGE_URL\n$RELEASES_URL") }) {
        Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text(L("ob_share"))
    }
    OutlinedButton({ onCopy(RELEASES_URL) }) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text(L("ob_link_copy")) }
    NumRow(2, L("ob_ph1_b"))
    CmdBox(L("ob_deb"), "wget $DEB_URL && sudo apt install ./jubatus-remote_amd64.deb", onCopy)
    CmdBox(L("ob_appimage"), "wget $APPIMAGE_URL && chmod +x JubatusRemote-x86_64.AppImage && ./JubatusRemote-x86_64.AppImage", onCopy)
}

@Composable
private fun StepConnect() {
    val cs = MaterialTheme.colorScheme
    Title(L("ob_s2_title"))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        PcArt { Icon(Icons.Default.Computer, null, Modifier.size(34.dp), tint = cs.onPrimaryContainer) }
        Icon(Icons.Default.Link, null, Modifier.size(30.dp), tint = cs.primary)
        PhoneArt { Icon(Icons.Default.PhoneAndroid, null, Modifier.size(34.dp), tint = cs.onPrimaryContainer) }
    }
    IconRow(Icons.Default.Wifi, L("ob_s2_wifi"), L("ob_s2_wifi_t"))
    IconRow(Icons.Default.Usb, L("ob_s2_usb"), L("ob_s2_usb_t"))
    IconRow(Icons.Default.Bluetooth, L("ob_s2_bt"), L("ob_s2_bt_t"))
    Text(L("ob_s2_note"), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
}

@Composable
private fun StepPair() {
    val cs = MaterialTheme.colorScheme
    Title(L("ob_s3_title"))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PcArt { Text("482 193", color = cs.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 22.sp) }
        Text("=", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = cs.primary)
        PhoneArt {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("482 193", color = cs.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Box(Modifier.clip(RoundedCornerShape(50)).background(cs.primary).padding(horizontal = 14.dp, vertical = 4.dp)) {
                    Text(L("yes"), color = cs.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    NumRow(1, L("ob_s3_a")); NumRow(2, L("ob_s3_b")); NumRow(3, L("ob_s3_c"))
}

@Composable
private fun StepPerms(onPerms: () -> Unit) {
    Title(L("ob_s4_title"))
    IconRow(Icons.Default.Notifications, L("ob_s4_notif"), L("ob_s4_notif_t"))
    IconRow(Icons.Default.Accessibility, L("ob_s4_a11y"), L("ob_s4_a11y_t"))
    IconRow(Icons.Default.BatteryChargingFull, L("ob_s4_batt"), L("ob_s4_batt_t"))
    Text(L("ob_s4_restricted"), style = MaterialTheme.typography.bodySmall)
    Button(onPerms) { Text(L("ob_open_phone_tab")) }
}

/** İlk açılış rehberi. PC'de telefona APK kurdurur (QR), telefonda Linux sürümünü kurdurur. */
@Composable
fun Onboarding(isPc: Boolean, qr: ImageBitmap?, onCopy: (String) -> Unit, onOpen: (String) -> Unit,
               onShare: (String) -> Unit, onPerms: () -> Unit, onFinish: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val total = if (isPc) 3 else 4
    var step by remember { mutableStateOf(0) }
    Surface(Modifier.fillMaxSize(), color = cs.background, contentColor = cs.onBackground) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Jubatus Remote", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    TextButton(onFinish) { Text(L("ob_skip")) }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(step, transitionSpec = {
                        (slideInHorizontally { w -> if (targetState > initialState) w else -w } + fadeIn()) togetherWith
                            (slideOutHorizontally { w -> if (targetState > initialState) -w else w } + fadeOut())
                    }, label = "onboarding") { s ->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            when (s) {
                                0 -> if (isPc) StepInstallOnPhone(qr, onCopy, onOpen) else StepInstallOnPc(onCopy, onShare)
                                1 -> StepConnect()
                                2 -> StepPair()
                                else -> StepPerms(onPerms)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) OutlinedButton({ step-- }) { Text(L("ob_back")) } else Spacer(Modifier.width(1.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                        repeat(total) { i ->
                            Box(Modifier.padding(4.dp).size(if (i == step) 20.dp else 8.dp, 8.dp).clip(CircleShape)
                                .background(if (i == step) cs.primary else cs.onSurface.copy(alpha = .25f)))
                        }
                    }
                    Button({ if (step < total - 1) step++ else onFinish() }) { Text(if (step < total - 1) L("ob_next") else L("ob_done")) }
                }
            }
        }
    }
}
