package com.lagradost.cloudstream3.ui.player

import android.content.Context
import com.kodastream.app.data.AppPrefs

/**
 * The six video filters AniZen exposes, in the same ranges as its mpv sliders.
 * Values are percentages (-100..100) except sharpen (-5..5).
 */
data class VideoFilterSettings(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val gamma: Int = 0,
    val hue: Int = 0,
    val sharpen: Int = 0,
) {
    val isDefault: Boolean
        get() = brightness == 0 && contrast == 0 && saturation == 0 &&
            gamma == 0 && hue == 0 && sharpen == 0

    companion object {
        private const val KEY_BRIGHTNESS = "player_filter_brightness"
        private const val KEY_CONTRAST = "player_filter_contrast"
        private const val KEY_SATURATION = "player_filter_saturation"
        private const val KEY_GAMMA = "player_filter_gamma"
        private const val KEY_HUE = "player_filter_hue"
        private const val KEY_SHARPEN = "player_filter_sharpen"

        fun load(context: Context): VideoFilterSettings {
            val prefs = AppPrefs.prefs(context)
            return VideoFilterSettings(
                brightness = prefs.getInt(KEY_BRIGHTNESS, 0).coerceIn(-100, 100),
                contrast = prefs.getInt(KEY_CONTRAST, 0).coerceIn(-100, 100),
                saturation = prefs.getInt(KEY_SATURATION, 0).coerceIn(-100, 100),
                gamma = prefs.getInt(KEY_GAMMA, 0).coerceIn(-100, 100),
                hue = prefs.getInt(KEY_HUE, 0).coerceIn(-100, 100),
                sharpen = prefs.getInt(KEY_SHARPEN, 0).coerceIn(-5, 5),
            )
        }

        fun save(context: Context, settings: VideoFilterSettings) {
            AppPrefs.prefs(context).edit()
                .putInt(KEY_BRIGHTNESS, settings.brightness)
                .putInt(KEY_CONTRAST, settings.contrast)
                .putInt(KEY_SATURATION, settings.saturation)
                .putInt(KEY_GAMMA, settings.gamma)
                .putInt(KEY_HUE, settings.hue)
                .putInt(KEY_SHARPEN, settings.sharpen)
                .apply()
        }
    }
}

/** Preset values copied from AniZen's VideoFilterTheme. */
enum class VideoFilterPreset(val settings: VideoFilterSettings) {
    DEFAULT(VideoFilterSettings()),
    ANIME(VideoFilterSettings(contrast = 5, saturation = 20, sharpen = 1)),
    CINEMA(VideoFilterSettings(brightness = -5, contrast = 15, saturation = -10, gamma = -5)),
    WARM(VideoFilterSettings(hue = -5, saturation = 5)),
    COLD(VideoFilterSettings(hue = 5, saturation = -5)),
    NIGHT(VideoFilterSettings(brightness = -20, contrast = -10, gamma = -10)),
    GRAYSCALE(VideoFilterSettings(saturation = -100)),
    VIBRANT(VideoFilterSettings(contrast = 10, saturation = 30)),
    VINTAGE(VideoFilterSettings(contrast = 10, saturation = -30, gamma = -10, hue = -5)),
    HIGH_CONTRAST(VideoFilterSettings(brightness = -10, contrast = 30));

    companion object {
        fun matching(settings: VideoFilterSettings): VideoFilterPreset? =
            entries.firstOrNull { it.settings == settings }
    }
}
