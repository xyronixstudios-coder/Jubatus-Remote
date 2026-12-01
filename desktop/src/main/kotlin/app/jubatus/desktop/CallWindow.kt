// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.*
import app.jubatus.shared.*
import app.jubatus.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun flash(msg: String) {
    Core.notice = msg
    Core.node.scope.launch { delay(6000); if (Core.notice == msg) Core.notice = "" }
}

@Composable
fun ApplicationScope.CallWindow() {
    val c = Core.call ?: return
    val t by Core.theme.collectAsState()
    I18n.apply(t.lang)
    val dark = when (t.mode) { "dark", "amoled" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val cs = scheme(t, dark)
    val ws = rememberWindowState(position = WindowPosition(Alignment.Center), size = DpSize(400.dp, 600.dp))
    Window(onCloseRequest = {}, state = ws, title = "Jubatus Remote", undecorated = true, alwaysOnTop = true, resizable = false) {
        MaterialTheme(colorScheme = cs) {
            Surface(Modifier.fillMaxSize(), color = cs.background, contentColor = cs.onBackground) {
                Box(Modifier.fillMaxSize()) {
                    if (t.glass) Aurora(cs)
                    CallBody(c) { ws.isMinimized = true }
                }
            }
        }
    }
}

@Composable
private fun RoundBtn(color: Color, icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(36.dp), tint = Color.White)
        }
        Spacer(Modifier.height(8.dp)); Text(label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CallBody(c: CallInfo, minimize: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    var route by remember { mutableStateOf("phone") }
    val ringing = c.state == "ringing"
    val title = c.name.ifBlank { c.number.ifBlank { L("unknown_number") } }
    val sec = if (c.since > 0) ((now - c.since) / 1000).toInt() else 0
    val phoneName = Core.phone()?.peer?.name ?: ""
    Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(minimize) { Icon(Icons.Default.Remove, L("call_minimize")) }
        }
        Text(if (ringing) L("call_incoming") else "${L("in_call")}  %02d:%02d".format(sec / 60, sec % 60), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(26.dp))
        Box(Modifier.size(120.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
            val ini = c.name.trim().firstOrNull()?.uppercase()
            if (ini != null) Text(ini, fontSize = 52.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
            else Icon(Icons.Default.Person, null, Modifier.size(64.dp), tint = cs.onPrimaryContainer)
        }
        Spacer(Modifier.height(18.dp))
        Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (c.app.isNotBlank()) Text(c.app, style = MaterialTheme.typography.titleMedium)
        if (c.name.isNotBlank() && c.number.isNotBlank()) Text(c.number, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.weight(1f))
        if (Core.notice.isNotBlank()) Text(Core.notice, color = cs.error, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        run {
            Text(L("call_audio"), fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(route == "phone", {
                    route = "phone"; Core.toPhone(pkt(T.CALL_ROUTE, "to" to "phone"))
                    Core.node.scope.launch { BtAudio.toPhone(phoneName) }
                }, { Text(L("call_on_phone")) })
                FilterChip(route == "pc", {
                    route = "pc"
                    Core.node.scope.launch {
                        flash(L("bt_connecting")); val code = BtAudio.toPc(phoneName); flash(L("notice_$code"))
                        Core.toPhone(pkt(T.CALL_ROUTE, "to" to "pc"))
                    }
                }, { Text(L("call_on_pc")) })
            }
            Text(L("call_hint"), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundBtn(Color(0xFFE53935), Icons.Default.CallEnd, if (ringing) L("reject") else L("hangup")) { Core.toPhone(pkt(T.CALL_REJECT)) }
            if (ringing) RoundBtn(Color(0xFF2ECC71), Icons.Default.Call, L("answer")) { Core.toPhone(pkt(T.CALL_ANSWER)) }
        }
    }
}
