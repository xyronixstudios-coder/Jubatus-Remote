// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.jubatus.shared.*

/** Eşleşmiş cihazlar: durum, cihaz başına izinler ve kaldırma. keys: bu cihazda gösterilecek izin anahtarları. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PairedDevices(trust: TrustStore, connected: Set<String>, keys: List<String>, onForget: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val list by trust.flow.collectAsState()
    var ask by remember { mutableStateOf<Paired?>(null) }
    Panel(L("dev_title")) {
        if (list.isEmpty()) Text(L("dev_none"))
        list.forEach { d ->
            val on = d.fp in connected
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(if (d.platform == "android") Icons.Default.PhoneAndroid else Icons.Default.Computer)
                    Column(Modifier.weight(1f)) {
                        Text(d.name, fontWeight = FontWeight.Bold)
                        Text((if (on) L("dev_connected") else L("dev_offline")) +
                            (if (d.since > 0) " • " + L("dev_since") + " " + java.text.SimpleDateFormat("yyyy-MM-dd").format(java.util.Date(d.since)) else ""),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton({ ask = d }) { Text(L("dev_forget")) }
                }
                Text(L("dev_allow"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    keys.forEach { k -> FilterChip(k in d.perms, { trust.setPerm(d.fp, k, k !in d.perms) }, { Text(L("perm_$k")) }) }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(cs.outlineVariant))
        }
        Text(L("dev_blocked_note"), style = MaterialTheme.typography.bodySmall)
    }
    ask?.let { d ->
        AlertDialog({ ask = null }, title = { Text(L("dev_forget")) }, text = { Text(d.name + "\n\n" + L("dev_forget_q")) },
            confirmButton = { Button({ onForget(d.fp); ask = null }) { Text(L("yes")) } },
            dismissButton = { OutlinedButton({ ask = null }) { Text(L("no")) } })
    }
}
