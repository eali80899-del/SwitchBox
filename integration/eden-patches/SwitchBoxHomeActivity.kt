// SPDX-FileCopyrightText: 2026 SwitchBox contributors
// SPDX-License-Identifier: GPL-3.0-or-later

package org.yuzu.yuzu_emu.ui.main

import android.content.ClipData
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.yuzu.yuzu_emu.activities.EmulationActivity
import org.yuzu.yuzu_emu.features.settings.model.Settings
import org.yuzu.yuzu_emu.features.settings.ui.SettingsActivity
import org.yuzu.yuzu_emu.model.Game
import org.yuzu.yuzu_emu.utils.ThemeHelper

/** SwitchBox game library hosted inside Eden's Android app and using Eden's native runtime. */
class SwitchBoxHomeActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("switchbox_library", MODE_PRIVATE) }
    private lateinit var gameList: LinearLayout
    private lateinit var countLabel: TextView
    private var pendingCoverFor: Uri? = null

    private val gamePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val name = displayName(uri)
        val extension = name.substringAfterLast('.', "").lowercase()
        if (extension !in SUPPORTED_EXTENSIONS) {
            Toast.makeText(this, "Unsupported file / ملف غير مدعوم. Choose XCI, NSP, NCA or NRO.", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            Toast.makeText(this, "Could not keep access to this file. Please choose it again.", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        val saved = prefs.getStringSet(KEY_GAMES, emptySet()).orEmpty().toMutableSet()
        if (saved.add(uri.toString())) {
            prefs.edit().putStringSet(KEY_GAMES, saved).apply()
            refreshLibrary()
        } else {
            Toast.makeText(this, "Game already added / اللعبة مضافة من قبل", Toast.LENGTH_SHORT).show()
        }
    }

    private val coverPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val gameUri = pendingCoverFor
        pendingCoverFor = null
        if (uri == null || gameUri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            prefs.edit().putString(coverKey(gameUri), uri.toString()).apply()
            refreshLibrary()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Could not access this image / تعذر فتح الصورة", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(10))
            setBackgroundColor(NAVY)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(18))
        }
        header.addView(TextView(this).apply {
            text = "SWITCHBOX"
            textSize = 27f
            letterSpacing = 0.16f
            setTextColor(CYAN)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        header.addView(TextView(this).apply {
            text = "GAME LIBRARY  •  مكتبة الألعاب"
            textSize = 13f
            setTextColor(LIGHT_TEXT)
            setPadding(0, dp(4), 0, 0)
        })
        root.addView(header)

        val addButton = Button(this).apply {
            text = "＋  Add game file  •  إضافة لعبة"
            textSize = 15f
            setTextColor(NAVY)
            backgroundTintList = ColorStateList.valueOf(CYAN)
            setOnClickListener { gamePicker.launch(arrayOf("*/*")) }
        }
        root.addView(addButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))

        val graphicsButton = Button(this).apply {
            text = "Graphics & GPU settings  •  إعدادات الرسوميات"
            textSize = 13f
            setOnClickListener { openSettings(Settings.MenuTag.SECTION_RENDERER) }
        }
        root.addView(graphicsButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply {
            topMargin = dp(8)
        })

        val controlsButton = Button(this).apply {
            text = "Controller settings  •  إعدادات التحكم"
            textSize = 13f
            setOnClickListener { openSettings(Settings.MenuTag.SECTION_INPUT) }
        }
        root.addView(controlsButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply {
            topMargin = dp(4)
        })

        countLabel = TextView(this).apply {
            textSize = 12f
            letterSpacing = 0.12f
            setTextColor(CYAN)
            setPadding(dp(4), dp(18), dp(4), dp(10))
        }
        root.addView(countLabel)

        val scroll = ScrollView(this)
        gameList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(gameList)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(TextView(this).apply {
            text = "Tap a game to play • اضغط على اللعبة للتشغيل"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(MUTED_TEXT)
            setPadding(0, dp(10), 0, dp(4))
        })
        setContentView(root)
        refreshLibrary()
    }

    private fun refreshLibrary() {
        if (!::gameList.isInitialized) return
        gameList.removeAllViews()
        val uris = prefs.getStringSet(KEY_GAMES, emptySet()).orEmpty()
            .mapNotNull { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
            .sortedBy { displayName(it).lowercase() }
        countLabel.text = "YOUR GAMES  •  ألعابك  (${uris.size})"

        if (uris.isEmpty()) {
            gameList.addView(TextView(this).apply {
                text = "Your library is empty\nمكتبتك فارغة\n\nTap Add game file to begin.\nاضغط إضافة لعبة للبدء."
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(LIGHT_TEXT)
                setPadding(dp(20), dp(38), dp(20), dp(38))
                setBackgroundColor(PANEL)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return
        }

        uris.forEach { uri ->
            val name = displayName(uri)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(8), dp(10))
                setBackgroundColor(PANEL)
                isClickable = true
                isFocusable = true
                setOnClickListener { launchGame(uri, name) }
            }
            val cover = ImageView(this).apply {
                contentDescription = "Cover for $name"
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.rgb(27, 58, 104))
                val coverUri = prefs.getString(coverKey(uri), null)?.let { Uri.parse(it) }
                if (coverUri != null) {
                    runCatching {
                        contentResolver.openInputStream(coverUri)?.use { stream ->
                            setImageBitmap(BitmapFactory.decodeStream(stream))
                        }
                    }
                }
            }
            card.addView(cover, LinearLayout.LayoutParams(dp(66), dp(84)))

            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(6), 0)
            }
            details.addView(TextView(this).apply {
                text = name
                textSize = 14f
                maxLines = 2
                setTextColor(LIGHT_TEXT)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            details.addView(TextView(this).apply {
                text = "Tap to launch • اضغط للتشغيل"
                textSize = 11f
                setTextColor(MUTED_TEXT)
                setPadding(0, dp(4), 0, dp(4))
            })
            details.addView(Button(this).apply {
                text = "Choose cover"
                textSize = 10f
                minHeight = dp(34)
                setPadding(dp(6), 0, dp(6), 0)
                setOnClickListener {
                    pendingCoverFor = uri
                    coverPicker.launch(arrayOf("image/*"))
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
            card.addView(details, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            card.addView(Button(this).apply {
                text = "×"
                textSize = 20f
                minWidth = dp(38)
                setTextColor(Color.rgb(255, 138, 138))
                setOnClickListener { removeGame(uri) }
            }, LinearLayout.LayoutParams(dp(42), dp(48)))

            gameList.addView(card, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }
    }

    private fun removeGame(uri: Uri) {
        val saved = prefs.getStringSet(KEY_GAMES, emptySet()).orEmpty().toMutableSet()
        saved.remove(uri.toString())
        val cover = prefs.getString(coverKey(uri), null)?.let { Uri.parse(it) }
        prefs.edit().putStringSet(KEY_GAMES, saved).remove(coverKey(uri)).apply()
        runCatching { contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        if (cover != null) {
            runCatching { contentResolver.releasePersistableUriPermission(cover, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        refreshLibrary()
    }

    private fun launchGame(uri: Uri, name: String) {
        val launch = Intent(this, EmulationActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(contentResolver, name, uri)
        }
        try {
            startActivity(launch)
        } catch (error: Exception) {
            Toast.makeText(this, "Could not start emulator / تعذر تشغيل المحاكي: ${error.localizedMessage ?: "unknown"}", Toast.LENGTH_LONG).show()
        }
    }

    private fun openSettings(menuTag: Settings.MenuTag) {
        val settingsIntent = Intent(this, SettingsActivity::class.java).apply {
            putExtra("menuTag", menuTag)
            putExtra("game", null as Game?)
        }
        startActivity(settingsIntent)
    }

    private fun displayName(uri: Uri): String {
        var name = uri.lastPathSegment ?: "Game file"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        return name
    }

    private fun coverKey(uri: Uri) = "cover_${uri}"
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val KEY_GAMES = "game_uris"
        private val SUPPORTED_EXTENSIONS = setOf("xci", "nsp", "nca", "nro")
        private val NAVY = Color.rgb(7, 21, 47)
        private val PANEL = Color.rgb(16, 38, 74)
        private val CYAN = Color.rgb(85, 216, 237)
        private val LIGHT_TEXT = Color.rgb(240, 245, 255)
        private val MUTED_TEXT = Color.rgb(156, 178, 210)
    }
}
