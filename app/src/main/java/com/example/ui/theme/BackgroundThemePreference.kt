package com.example.ui.theme

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

enum class BackgroundPreset(
    val id: String,
    val label: String,
    val backgroundColor: Color,
    val surfaceColor: Color,
    val isDark: Boolean
) {
    PORCELAIN(
        id = "porcelain",
        label = "Porselen Medis",
        backgroundColor = Color(0xFFF4F8F8),
        surfaceColor = Color(0xFFFFFFFF),
        isDark = false
    ),
    MINT(
        id = "mint",
        label = "Hijau Mint",
        backgroundColor = Color(0xFFE6F5EF),
        surfaceColor = Color(0xFFFAFEFC),
        isDark = false
    ),
    SKY(
        id = "sky",
        label = "Biru Langit",
        backgroundColor = Color(0xFFE9F2FC),
        surfaceColor = Color(0xFFFAFDFE),
        isDark = false
    ),
    CREAM(
        id = "cream",
        label = "Krem Hangat",
        backgroundColor = Color(0xFFFBF4E6),
        surfaceColor = Color(0xFFFFFDF9),
        isDark = false
    ),
    LAVENDER(
        id = "lavender",
        label = "Lavender",
        backgroundColor = Color(0xFFF2ECFA),
        surfaceColor = Color(0xFFFDFBFF),
        isDark = false
    ),
    PEACH(
        id = "peach",
        label = "Persik Cerah",
        backgroundColor = Color(0xFFFCEEE6),
        surfaceColor = Color(0xFFFFFBF8),
        isDark = false
    ),
    ROSE(
        id = "rose",
        label = "Merah Muda",
        backgroundColor = Color(0xFFFCECF1),
        surfaceColor = Color(0xFFFFFBFD),
        isDark = false
    ),
    DARK_TEAL(
        id = "dark_teal",
        label = "Gelap Nyaman",
        backgroundColor = Color(0xFF0B1517),
        surfaceColor = Color(0xFF132327),
        isDark = true
    );

    companion object {
        fun fromId(id: String?): BackgroundPreset =
            entries.firstOrNull { it.id == id } ?: PORCELAIN
    }
}

data class BackgroundThemePreference(
    val preset: BackgroundPreset = BackgroundPreset.PORCELAIN,
    val customColorArgb: Int? = null
) {
    val isCustom: Boolean
        get() = customColorArgb != null

    fun resolvedBackgroundColor(): Color =
        customColorArgb?.let { Color(it) } ?: preset.backgroundColor

    fun resolvedIsDark(): Boolean {
        val argb = customColorArgb ?: return preset.isDark
        return ColorUtils.calculateLuminance(argb) < 0.32
    }

    fun resolvedSurfaceColor(): Color {
        val argb = customColorArgb ?: return preset.surfaceColor
        return if (resolvedIsDark()) {
            val blended = ColorUtils.blendARGB(argb, AndroidColor.WHITE, 0.08f)
            Color(blended)
        } else {
            val blended = ColorUtils.blendARGB(argb, AndroidColor.WHITE, 0.72f)
            Color(blended)
        }
    }

    fun displayName(): String = if (isCustom) "Warna Kustom" else preset.label
}

object BackgroundThemeStorage {
    private const val PREFS_NAME = "cerdas_dabetes_background_theme_prefs"
    private const val KEY_PRESET_ID = "preset_id"
    private const val KEY_IS_CUSTOM = "is_custom"
    private const val KEY_CUSTOM_ARGB = "custom_argb"

    fun load(context: Context): BackgroundThemePreference {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val preset = BackgroundPreset.fromId(prefs.getString(KEY_PRESET_ID, BackgroundPreset.PORCELAIN.id))
        val isCustom = prefs.getBoolean(KEY_IS_CUSTOM, false)
        val customArgb = if (isCustom && prefs.contains(KEY_CUSTOM_ARGB)) {
            prefs.getInt(KEY_CUSTOM_ARGB, BackgroundPreset.PORCELAIN.backgroundColor.toArgb())
        } else {
            null
        }
        return BackgroundThemePreference(preset = preset, customColorArgb = customArgb)
    }

    fun save(context: Context, preference: BackgroundThemePreference) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString(KEY_PRESET_ID, preference.preset.id)
            putBoolean(KEY_IS_CUSTOM, preference.isCustom)
            if (preference.customColorArgb != null) {
                putInt(KEY_CUSTOM_ARGB, preference.customColorArgb)
            } else {
                remove(KEY_CUSTOM_ARGB)
            }
            apply()
        }
    }
}
