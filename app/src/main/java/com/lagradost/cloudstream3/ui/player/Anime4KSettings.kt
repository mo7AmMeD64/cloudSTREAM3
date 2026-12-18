package com.lagradost.cloudstream3.ui.player

import android.content.Context
import com.kodastream.app.data.AppPrefs

enum class Anime4KMode {
    OFF,
    A,
    B,
    C,
    A_PLUS,
    B_PLUS,
    C_PLUS;

    val label: String
        get() = if (this == OFF) "OFF" else name.replace("_PLUS", "+")
}

enum class Anime4KQuality(val suffix: String) {
    FAST("S"),
    BALANCED("M"),
    HIGH("L"),
}

/**
 * Anime4K upscaling settings, matching AniZen's mode and quality choices.
 */
data class Anime4KSettings(
    val enabled: Boolean = false,
    val mode: Anime4KMode = Anime4KMode.OFF,
    val quality: Anime4KQuality = Anime4KQuality.BALANCED,
) {
    val isActive: Boolean
        get() = enabled && mode != Anime4KMode.OFF

    companion object {
        private const val KEY_ENABLED = "player_anime4k_enabled"
        private const val KEY_MODE = "player_anime4k_mode"
        private const val KEY_QUALITY = "player_anime4k_quality"

        fun load(context: Context): Anime4KSettings {
            val prefs = AppPrefs.prefs(context)
            val modeName = prefs.getString(KEY_MODE, null)
            val qualityName = prefs.getString(KEY_QUALITY, null)
            return Anime4KSettings(
                enabled = prefs.getBoolean(KEY_ENABLED, false),
                mode = Anime4KMode.entries.firstOrNull { it.name == modeName } ?: Anime4KMode.OFF,
                quality = Anime4KQuality.entries.firstOrNull { it.name == qualityName }
                    ?: Anime4KQuality.BALANCED,
            )
        }

        fun save(context: Context, settings: Anime4KSettings) {
            AppPrefs.prefs(context).edit()
                .putBoolean(KEY_ENABLED, settings.enabled)
                .putString(KEY_MODE, settings.mode.name)
                .putString(KEY_QUALITY, settings.quality.name)
                .apply()
        }
    }
}
