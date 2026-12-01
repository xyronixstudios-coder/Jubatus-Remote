// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Jubatus Remote contributors

package app.jubatus.remote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

object Onboard {
    private val f get() = File(Core.app.filesDir, "jubatus/onboarded")
    var show by mutableStateOf(false)
    fun init() { show = !f.exists() && Core.node.trust.all().isEmpty() }
    fun finish() { show = false; runCatching { f.writeText("1") } }
}
