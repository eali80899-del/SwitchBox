// SPDX-FileCopyrightText: 2026 SwitchBox contributors
// SPDX-License-Identifier: GPL-3.0-or-later

package org.yuzu.yuzu_emu.ui.main

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.yuzu.yuzu_emu.R
import org.yuzu.yuzu_emu.activities.EmulationActivity
import org.yuzu.yuzu_emu.utils.ThemeHelper

/**
 * SwitchBox entry screen hosted inside Eden's Android application.
 * The emulator runtime, JNI layer, GPU setup and emulation lifecycle remain Eden's.
 */
class SwitchBoxHomeActivity : AppCompatActivity() {
    private val gamePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // The temporary grant on the launch intent is still supplied below.
        }

        val launch = Intent(this, EmulationActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(uri, "application/octet-stream")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newUri(
                contentResolver,
                "SwitchBox game file",
                uri
            )
        }
        try {
            startActivity(launch)
        } catch (error: Exception) {
            Toast.makeText(
                this,
                "Could not start the emulator: ${error.localizedMessage ?: "unknown error"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 36, 36, 36)
            setBackgroundColor(android.graphics.Color.rgb(7, 21, 47))
        }
        val title = TextView(this).apply {
            text = "SWITCHBOX"
            textSize = 30f
            setTextColor(android.graphics.Color.rgb(85, 216, 237))
            gravity = Gravity.CENTER
            letterSpacing = 0.18f
        }
        val subtitle = TextView(this).apply {
            text = "Nintendo Switch emulator"
            textSize = 15f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 28)
        }
        val addGame = Button(this).apply {
            text = "Add game file"
            setOnClickListener { gamePicker.launch(arrayOf("*/*")) }
        }
        val note = TextView(this).apply {
            text = "Choose a game file you are authorized to use.\nSupported formats: XCI, NSP, NCA, NRO."
            textSize = 13f
            setTextColor(android.graphics.Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        root.addView(subtitle, LinearLayout.LayoutParams(-1, -2))
        root.addView(addGame, LinearLayout.LayoutParams(-1, -2))
        root.addView(note, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }
}
