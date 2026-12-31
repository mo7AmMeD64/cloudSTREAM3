package com.kodastream.app.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.preference.PreferenceManager
import com.kodastream.app.R
import com.kodastream.app.manga.translate.TranslationProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small app settings that are not part of the theme. */
object AppPrefs {
    private const val PREFS = "kodastream_prefs"
    private const val KEY_PROVIDER = "selected_provider"
    private const val KEY_PINNED_PROVIDERS = "pinned_providers"
    private const val KEY_APP_FONT_FILE = "app_font_file"
    private const val KEY_APP_FONT_NAME = "app_font_name"
    private const val KEY_DOWNLOADS_NEWEST_FIRST = "downloads_newest_first"
    private const val KEY_AUTO_UPDATE = "auto_update_extensions"
    private const val KEY_NAV_POSITION = "nav_position"
    private const val KEY_NAV_BAR_STYLE = "nav_bar_style"
    private const val KEY_HIDE_STATUS_BAR = "hide_status_bar"
    internal const val KEY_HIDE_POSTER_TITLES = "hide_poster_titles"
    internal const val KEY_ANIMATED_BACKGROUND = "animated_background"
    private const val KEY_SPLASH_ENABLED = "splash_enabled"
    private const val KEY_PROFILE_NAME = "profile_name"
    private const val KEY_PROFILE_AVATAR = "profile_avatar"
    private const val KEY_PROFILE_BANNER = "profile_banner"
    internal const val KEY_TRANSLATION_API_KEY = "translation_api_key"
    internal const val KEY_TRANSLATION_TARGET = "translation_target"
    internal const val KEY_TRANSLATION_MODEL = "translation_model"
    private const val KEY_TRANSLATION_PROVIDER = "translation_provider"
    private const val KEY_TRANSLATION_BASE_URL = "translation_base_url"
    const val TRANSLATION_TARGET_ARABIC = "ar"
    const val TRANSLATION_TARGET_ENGLISH = "en"
    const val DEFAULT_TRANSLATION_MODEL = "gemini-2.5-flash"
    private const val KEY_NAV_BAR_ICON_SIZE = "nav_bar_icon_size"
    private const val KEY_NAV_BAR_WIDTH = "nav_bar_width"
    private const val KEY_NAV_BAR_HEIGHT = "nav_bar_height"
    const val KEY_UI_STYLE = "ui_style"
    private const val KEY_APP_MODE = "app_mode"
    private const val KEY_HOME_HERO_STYLE = "home_hero_style"
    private const val KEY_SPEED = "playback_speed"
    private const val KEY_PAUSE_HISTORY = "pause_history"
    private const val KEY_WATCH_STATISTICS_ENABLED = "watch_statistics_enabled"
    private const val KEY_PLAYER_PROGRESS_STYLE = "player_progress_style"
    private const val KEY_PLAYER_SHOW_SOURCE = "player_show_source_control"
    private const val KEY_PLAYER_SHOW_LOCK = "player_show_lock_control"
    private const val KEY_PLAYER_SHOW_ROTATE = "player_show_rotate_control"
    private const val KEY_PLAYER_SHOW_RESIZE = "player_show_resize_control"
    private const val KEY_PLAYER_SHOW_SUBTITLE_OFFSET = "player_show_subtitle_offset_control"
    private const val KEY_PLAYER_COMPACT_CONTROLS = "player_compact_controls"
    private const val KEY_DL_TREE = "download_tree_uri"
    const val KEY_DL_WIFI = "download_wifi_only"
    const val KEY_DL_MAX = "download_max_concurrent"
    private const val KEY_DL_SERVER = "download_last_server"
    private const val KEY_DL_FOLDERS_DONE = "download_folders_migrated"
    private const val KEY_EXTERNAL_MANAGER = "external_download_manager"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    const val KEY_ALLOW_INVALID_SSL = "allow_invalid_ssl"
    private const val KEY_POSTER_SIZE = "poster_size_step"
    private const val KEY_SETUP_DONE = "setup_done"
    internal const val KEY_NOTIFICATIONS = "notifications_enabled"
    internal const val KEY_NOTIFICATIONS_PROMPT = "notifications_prompt_shown"
    private const val KEY_APP_LANGUAGE = "app_language"
    private const val KEY_UPDATE_CHECK = "update_last_check"
    private const val KEY_UPDATE_SKIPPED = "update_skipped_version"
    private const val KEY_UPDATE_VERSION = "update_version"
    private const val KEY_UPDATE_URL = "update_url"
    private const val KEY_UPDATE_NOTES = "update_notes"
    private const val KEY_UPDATE_ETAG = "update_etag"
    private const val POSITION_PREFIX = "pos_"
    private const val DURATION_PREFIX = "dur_"

    const val NAV_SIDE = "side"
    const val NAV_BOTTOM = "bottom"
    const val NAV_BAR_CLOUD = "cloud"
    const val NAV_BAR_NUVIO = "nuvio"
    const val UI_STYLE_MATERIAL = "material"
    const val UI_STYLE_GLASS = "glass"
    const val LANGUAGE_SYSTEM = "system"

    private val _navPosition = MutableStateFlow<String?>(null)
    private val _uiStyle = MutableStateFlow<String?>(null)

    /** The bar position, as a flow so the shell can switch layouts the moment it changes. */
    val navPosition: StateFlow<String?> = _navPosition.asStateFlow()

    /** The UI style ("material" or "glass"), as a flow so the shell can update immediately. */
    val uiStyle: StateFlow<String?> = _uiStyle.asStateFlow()

    /** Where the navigation bar sits. Bottom is the default. */
    fun navPosition(context: Context): String =
        _navPosition.value
            ?: prefs(context).getString(KEY_NAV_POSITION, null)?.also { _navPosition.value = it }
            ?: NAV_BOTTOM

    fun setNavPosition(context: Context, value: String) {
        _navPosition.value = value
        prefs(context).edit { putString(KEY_NAV_POSITION, value) }
    }

    private val _navBarStyle = MutableStateFlow<String?>(null)

    /** The bottom bar style, as a flow so the shell swaps it the moment it changes. */
    val navBarStyle: StateFlow<String?> = _navBarStyle.asStateFlow()

    /** "cloud" (the Material floating pill) or "nuvio" (the jelly bar). */
    fun navBarStyle(context: Context): String =
        _navBarStyle.value
            ?: prefs(context).getString(KEY_NAV_BAR_STYLE, null)?.also { _navBarStyle.value = it }
            ?: NAV_BAR_CLOUD

    fun setNavBarStyle(context: Context, value: String) {
        _navBarStyle.value = value
        prefs(context).edit { putString(KEY_NAV_BAR_STYLE, value) }
    }

    /** Nuvio bar tuning: icon dp (20-34), bar width dp (240-480), expanded height dp (48-84). */
    fun navBarIconSize(context: Context): Int =
        prefs(context).getInt(KEY_NAV_BAR_ICON_SIZE, 28)

    fun setNavBarIconSize(context: Context, value: Int) {
        prefs(context).edit { putInt(KEY_NAV_BAR_ICON_SIZE, value) }
    }

    fun navBarWidth(context: Context): Int =
        prefs(context).getInt(KEY_NAV_BAR_WIDTH, 400)

    fun setNavBarWidth(context: Context, value: Int) {
        prefs(context).edit { putInt(KEY_NAV_BAR_WIDTH, value) }
    }

    fun navBarHeight(context: Context): Int =
        prefs(context).getInt(KEY_NAV_BAR_HEIGHT, 64)

    fun setNavBarHeight(context: Context, value: Int) {
        prefs(context).edit { putInt(KEY_NAV_BAR_HEIGHT, value) }
    }

    private val _hideStatusBar = MutableStateFlow<Boolean?>(null)

    /** Hiding the system status bar, as a flow so the window applies it immediately. */
    val hideStatusBar: StateFlow<Boolean?> = _hideStatusBar.asStateFlow()

    fun hideStatusBar(context: Context): Boolean =
        _hideStatusBar.value
            ?: prefs(context).getBoolean(KEY_HIDE_STATUS_BAR, false).also { _hideStatusBar.value = it }

    fun setHideStatusBar(context: Context, value: Boolean) {
        _hideStatusBar.value = value
        prefs(context).edit { putBoolean(KEY_HIDE_STATUS_BAR, value) }
    }

    private val _hidePosterTitles = MutableStateFlow<Boolean?>(null)

    /** Hiding the movie and TV titles under posters, as a flow so grids update at once. */
    val hidePosterTitles: StateFlow<Boolean?> = _hidePosterTitles.asStateFlow()

    fun hidePosterTitles(context: Context): Boolean =
        _hidePosterTitles.value
            ?: prefs(context).getBoolean(KEY_HIDE_POSTER_TITLES, false)
                .also { _hidePosterTitles.value = it }

    fun setHidePosterTitles(context: Context, value: Boolean) {
        _hidePosterTitles.value = value
        prefs(context).edit { putBoolean(KEY_HIDE_POSTER_TITLES, value) }
    }

    private val _animatedBackground = MutableStateFlow<Boolean?>(null)

    /** The particles behind every screen, as a flow so turning them off applies at once. */
    val animatedBackground: StateFlow<Boolean?> = _animatedBackground.asStateFlow()

    fun animatedBackground(context: Context): Boolean =
        _animatedBackground.value
            ?: prefs(context).getBoolean(KEY_ANIMATED_BACKGROUND, true)
                .also { _animatedBackground.value = it }

    fun setAnimatedBackground(context: Context, value: Boolean) {
        _animatedBackground.value = value
        prefs(context).edit { putBoolean(KEY_ANIMATED_BACKGROUND, value) }
    }

    /** The launch intro; read once in onCreate, so no flow is needed. */
    fun splashEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SPLASH_ENABLED, true)

    fun setSplashEnabled(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_SPLASH_ENABLED, value) }
    }

    /** The local display name; never uploaded. */
    fun profileName(context: Context): String =
        prefs(context).getString(KEY_PROFILE_NAME, "").orEmpty()

    fun setProfileName(context: Context, value: String) {
        prefs(context).edit { putString(KEY_PROFILE_NAME, value.trim().take(40)) }
    }

    /** Absolute path of the copied avatar inside app storage, or null. */
    fun profileAvatar(context: Context): String? =
        prefs(context).getString(KEY_PROFILE_AVATAR, null)?.takeIf { it.isNotBlank() }

    fun setProfileAvatar(context: Context, path: String?) {
        prefs(context).edit {
            if (path == null) remove(KEY_PROFILE_AVATAR) else putString(KEY_PROFILE_AVATAR, path)
        }
    }

    fun profileBanner(context: Context): String? =
        prefs(context).getString(KEY_PROFILE_BANNER, null)?.takeIf { it.isNotBlank() }

    fun setProfileBanner(context: Context, path: String?) {
        prefs(context).edit {
            if (path == null) remove(KEY_PROFILE_BANNER) else putString(KEY_PROFILE_BANNER, path)
        }
    }

    /** The selected backend; existing installs keep Gemini. */
    fun translationProvider(context: Context): TranslationProvider =
        TranslationProvider.fromId(prefs(context).getString(KEY_TRANSLATION_PROVIDER, null))

    fun setTranslationProvider(context: Context, value: TranslationProvider) {
        prefs(context).edit { putString(KEY_TRANSLATION_PROVIDER, value.id) }
    }

    // Gemini keeps the original pref names so an existing key and model survive the update.
    private fun apiKeyPref(provider: TranslationProvider): String =
        if (provider.isGemini) KEY_TRANSLATION_API_KEY
        else "${KEY_TRANSLATION_API_KEY}_${provider.id}"

    private fun modelPref(provider: TranslationProvider): String =
        if (provider.isGemini) KEY_TRANSLATION_MODEL
        else "${KEY_TRANSLATION_MODEL}_${provider.id}"

    private fun baseUrlPref(provider: TranslationProvider): String =
        "${KEY_TRANSLATION_BASE_URL}_${provider.id}"

    /** Keys are stored encrypted and never go into data export. */
    fun translationApiKey(context: Context, provider: TranslationProvider): String? =
        prefs(context).getString(apiKeyPref(provider), null)?.let(SecretCipher::decrypt)

    fun setTranslationApiKey(
        context: Context,
        provider: TranslationProvider,
        value: String?,
    ): Boolean {
        val name = apiKeyPref(provider)
        if (value.isNullOrBlank()) {
            prefs(context).edit { remove(name) }
            return true
        }
        val encrypted = SecretCipher.encrypt(value) ?: return false
        prefs(context).edit { putString(name, encrypted) }
        return true
    }

    fun translationTarget(context: Context): String =
        prefs(context).getString(KEY_TRANSLATION_TARGET, TRANSLATION_TARGET_ARABIC)
            ?.takeIf {
                it == TRANSLATION_TARGET_ARABIC || it == TRANSLATION_TARGET_ENGLISH
            }
            ?: TRANSLATION_TARGET_ARABIC

    fun setTranslationTarget(context: Context, value: String) {
        val target = if (value == TRANSLATION_TARGET_ENGLISH) {
            TRANSLATION_TARGET_ENGLISH
        } else {
            TRANSLATION_TARGET_ARABIC
        }
        prefs(context).edit { putString(KEY_TRANSLATION_TARGET, target) }
    }

    fun translationModel(context: Context, provider: TranslationProvider): String =
        prefs(context).getString(modelPref(provider), null)
            ?.takeIf { it.isNotBlank() }
            ?: if (provider.isGemini) DEFAULT_TRANSLATION_MODEL else provider.defaultModel

    fun setTranslationModel(context: Context, provider: TranslationProvider, value: String) {
        val fallback = if (provider.isGemini) DEFAULT_TRANSLATION_MODEL else provider.defaultModel
        prefs(context).edit {
            putString(modelPref(provider), value.trim().ifBlank { fallback })
        }
    }

    fun translationBaseUrl(context: Context, provider: TranslationProvider): String =
        prefs(context).getString(baseUrlPref(provider), null)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: provider.defaultBaseUrl

    fun setTranslationBaseUrl(context: Context, provider: TranslationProvider, value: String) {
        val name = baseUrlPref(provider)
        val trimmed = value.trim()
        prefs(context).edit {
            if (trimmed.isBlank()) remove(name) else putString(name, trimmed)
        }
    }

    internal const val KEY_APP_ICON = "app_icon"

    private val _appIcon = MutableStateFlow<String?>(null)

    /** The launcher icon id, as a flow so the picker's tick follows the change. */
    val appIcon: StateFlow<String?> = _appIcon.asStateFlow()

    fun appIcon(context: Context): String =
        _appIcon.value
            ?: prefs(context).getString(KEY_APP_ICON, null)?.also { _appIcon.value = it }
            ?: AppIcons.DEFAULT_ID

    fun setAppIcon(context: Context, value: String) {
        _appIcon.value = value
        prefs(context).edit { putString(KEY_APP_ICON, value) }
    }

    /** The navigation UI style: "material" (default) or "glass". */
    fun uiStyle(context: Context): String =
        _uiStyle.value
            ?: prefs(context).getString(KEY_UI_STYLE, null)?.also { _uiStyle.value = it }
            ?: UI_STYLE_MATERIAL

    fun setUiStyle(context: Context, value: String) {
        _uiStyle.value = value
        prefs(context).edit { putString(KEY_UI_STYLE, value) }
    }

    /** "carousel", "cinematic" or "off"; unknown values are resolved by the caller. */
    fun homeHeroStyle(context: Context): String =
        prefs(context).getString(KEY_HOME_HERO_STYLE, null) ?: "carousel"

    fun setHomeHeroStyle(context: Context, value: String) {
        prefs(context).edit { putString(KEY_HOME_HERO_STYLE, value) }
    }

    /** The player's chosen speed, remembered between episodes. */
    fun playbackSpeed(context: Context): Float = prefs(context).getFloat(KEY_SPEED, 1f)

    fun setPlaybackSpeed(context: Context, value: Float) {
        prefs(context).edit { putFloat(KEY_SPEED, value) }
    }

    /**
     * Hold-to-speed-up lives in the port's default preferences, the file its
     * gesture helper reads. [ensureHoldToSpeedUp] seeds the default once, so a
     * later "off" choice is not overwritten.
     */
    fun holdToSpeedUp(context: Context): Boolean =
        playerPrefs(context).getBoolean(context.getString(R.string.speedup_key), true)

    fun setHoldToSpeedUp(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(context.getString(R.string.speedup_key), value) }
    }

    fun ensureHoldToSpeedUp(context: Context) {
        val prefs = playerPrefs(context)
        val key = context.getString(R.string.speedup_key)
        if (!prefs.contains(key)) prefs.edit { putBoolean(key, true) }
    }

    /** Multipliers the hold gesture can use while the finger is down. */
    val PLAYER_HOLD_SPEED_OPTIONS = listOf(2f, 2.5f, 3f, 3.5f)
    const val PLAYER_HOLD_SPEED_DEFAULT = 2f

    /** Pref value is written by us, so this only guards against stale/foreign values. */
    fun sanitizePlayerHoldSpeed(value: Float): Float =
        value.takeIf { it in PLAYER_HOLD_SPEED_OPTIONS } ?: PLAYER_HOLD_SPEED_DEFAULT

    fun playerHoldSpeed(context: Context): Float =
        sanitizePlayerHoldSpeed(
            playerPrefs(context).getFloat(
                context.getString(R.string.speedup_speed_key),
                PLAYER_HOLD_SPEED_DEFAULT,
            )
        )

    fun setPlayerHoldSpeed(context: Context, value: Float) {
        playerPrefs(context).edit {
            putFloat(
                context.getString(R.string.speedup_speed_key),
                sanitizePlayerHoldSpeed(value),
            )
        }
    }

    private fun playerPrefs(context: Context) =
        PreferenceManager.getDefaultSharedPreferences(context)

    // ---- Player gestures and controls ----
    //
    // These live in the ported player's own preference file, so the gesture helper and
    // the player view read the very same values on the next playback. Every default
    // here equals the default the player itself falls back to, so a user who never
    // opens the Player settings page sees no change in behavior.

    /** Vertical swipe: brightness on the left half, volume on the right half. */
    fun playerVerticalSwipeEnabled(context: Context): Boolean =
        playerPrefs(context).getBoolean(context.getString(R.string.swipe_vertical_enabled_key), true)

    fun setPlayerVerticalSwipeEnabled(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(context.getString(R.string.swipe_vertical_enabled_key), value) }
    }

    /** Horizontal swipe: seek through the video. */
    fun playerHorizontalSwipeEnabled(context: Context): Boolean =
        playerPrefs(context).getBoolean(context.getString(R.string.swipe_enabled_key), true)

    fun setPlayerHorizontalSwipeEnabled(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(context.getString(R.string.swipe_enabled_key), value) }
    }

    /** Double-tap the left or right side to seek back or forward. */
    fun playerDoubleTapEnabled(context: Context): Boolean =
        playerPrefs(context).getBoolean(context.getString(R.string.double_tap_enabled_key), false)

    fun setPlayerDoubleTapEnabled(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(context.getString(R.string.double_tap_enabled_key), value) }
    }

    /** Double-tap the middle to pause or resume. */
    fun playerDoubleTapPauseEnabled(context: Context): Boolean =
        playerPrefs(context).getBoolean(context.getString(R.string.double_tap_pause_enabled_key), false)

    fun setPlayerDoubleTapPauseEnabled(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(context.getString(R.string.double_tap_pause_enabled_key), value) }
    }

    /** Seconds one double-tap seek moves; one of [PLAYER_SEEK_SECONDS_OPTIONS]. */
    fun playerSeekSeconds(context: Context): Int =
        playerPrefs(context).getInt(context.getString(R.string.double_tap_seek_time_key), 10)
            .coerceIn(PLAYER_SEEK_SECONDS_MIN, PLAYER_SEEK_SECONDS_MAX)

    fun setPlayerSeekSeconds(context: Context, seconds: Int) {
        playerPrefs(context).edit {
            putInt(
                context.getString(R.string.double_tap_seek_time_key),
                seconds.coerceIn(PLAYER_SEEK_SECONDS_MIN, PLAYER_SEEK_SECONDS_MAX),
            )
        }
    }

    const val PLAYER_SEEK_SECONDS_MIN = 5
    const val PLAYER_SEEK_SECONDS_MAX = 20
    val PLAYER_SEEK_SECONDS_OPTIONS = listOf(5, 10, 15, 20)

    const val PLAYER_PROGRESS_SLIM = "slim"
    const val PLAYER_PROGRESS_STANDARD = "standard"
    const val PLAYER_PROGRESS_BOLD = "bold"

    /** Thickness of the progress bar: slim, standard (default) or bold. */
    fun playerProgressStyle(context: Context): String =
        playerPrefs(context).getString(KEY_PLAYER_PROGRESS_STYLE, PLAYER_PROGRESS_STANDARD)
            ?.takeIf { it == PLAYER_PROGRESS_SLIM || it == PLAYER_PROGRESS_BOLD }
            ?: PLAYER_PROGRESS_STANDARD

    fun setPlayerProgressStyle(context: Context, value: String) {
        playerPrefs(context).edit { putString(KEY_PLAYER_PROGRESS_STYLE, value) }
    }

    // Control visibility. All are on by default and are read when a playback screen opens.
    fun playerShowSourceControl(context: Context): Boolean =
        playerPrefs(context).getBoolean(KEY_PLAYER_SHOW_SOURCE, true)

    fun setPlayerShowSourceControl(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(KEY_PLAYER_SHOW_SOURCE, value) }
    }

    fun playerShowLockControl(context: Context): Boolean =
        playerPrefs(context).getBoolean(KEY_PLAYER_SHOW_LOCK, true)

    fun setPlayerShowLockControl(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(KEY_PLAYER_SHOW_LOCK, value) }
    }

    fun playerShowRotateControl(context: Context): Boolean =
        playerPrefs(context).getBoolean(KEY_PLAYER_SHOW_ROTATE, true)

    fun setPlayerShowRotateControl(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(KEY_PLAYER_SHOW_ROTATE, value) }
    }

    fun playerShowResizeControl(context: Context): Boolean =
        playerPrefs(context).getBoolean(KEY_PLAYER_SHOW_RESIZE, true)

    fun setPlayerShowResizeControl(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(KEY_PLAYER_SHOW_RESIZE, value) }
    }

    fun playerShowSubtitleOffsetControl(context: Context): Boolean =
        playerPrefs(context).getBoolean(KEY_PLAYER_SHOW_SUBTITLE_OFFSET, true)

    fun setPlayerShowSubtitleOffsetControl(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(KEY_PLAYER_SHOW_SUBTITLE_OFFSET, value) }
    }

    /** Smaller control icons with the same touch targets. On by default. */
    fun playerCompactControls(context: Context): Boolean =
        playerPrefs(context).getBoolean(KEY_PLAYER_COMPACT_CONTROLS, true)

    fun setPlayerCompactControls(context: Context, value: Boolean) {
        playerPrefs(context).edit { putBoolean(KEY_PLAYER_COMPACT_CONTROLS, value) }
    }

    // ---- Watch statistics ----

    /** Counting viewing time. Turning it off stops counting; stored numbers stay. */
    fun watchStatisticsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WATCH_STATISTICS_ENABLED, true)

    fun setWatchStatisticsEnabled(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_WATCH_STATISTICS_ENABLED, value) }
    }

    /** True when nothing new should be written to the watch history. Existing entries stay. */
    fun pauseHistory(context: Context): Boolean = prefs(context).getBoolean(KEY_PAUSE_HISTORY, false)

    fun setPauseHistory(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_PAUSE_HISTORY, value) }
    }

    // ---- Downloads ----

    /** The SAF tree the user picked, or null for the app's default folder. */
    fun downloadTreeUri(context: Context): String? = prefs(context).getString(KEY_DL_TREE, null)

    fun setDownloadTreeUri(context: Context, uri: String?) {
        prefs(context).edit { if (uri == null) remove(KEY_DL_TREE) else putString(KEY_DL_TREE, uri) }
    }

    fun downloadWifiOnly(context: Context): Boolean = prefs(context).getBoolean(KEY_DL_WIFI, false)

    fun setDownloadWifiOnly(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_DL_WIFI, value) }
    }

    fun downloadMaxConcurrent(context: Context): Int = prefs(context).getInt(KEY_DL_MAX, 2).coerceIn(1, 3)

    fun setDownloadMaxConcurrent(context: Context, value: Int) {
        prefs(context).edit { putInt(KEY_DL_MAX, value.coerceIn(1, 3)) }
    }

    /** True once the one-time move into per-title folders has run. */
    fun downloadsFolderMigrated(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DL_FOLDERS_DONE, false)

    fun setDownloadsFolderMigrated(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_DL_FOLDERS_DONE, value) }
    }

    /** Keep the screen awake while the player plays. On by default. */
    fun keepScreenOn(context: Context): Boolean = prefs(context).getBoolean(KEY_KEEP_SCREEN_ON, true)

    fun setKeepScreenOn(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_KEEP_SCREEN_ON, value) }
    }

    /** Allow the player to accept invalid SSL certificates. Off by default for security. */
    fun allowInvalidSsl(context: Context): Boolean = prefs(context).getBoolean(KEY_ALLOW_INVALID_SSL, false)

    fun setAllowInvalidSsl(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_ALLOW_INVALID_SSL, value) }
    }

    /** The server name last picked in the download card, preselected next time. */
    fun lastDownloadServer(context: Context): String? = prefs(context).getString(KEY_DL_SERVER, null)

    fun setLastDownloadServer(context: Context, value: String) {
        prefs(context).edit { putString(KEY_DL_SERVER, value) }
    }

    /** The poster size step shared by History and the Library grids. */
    fun posterSizeStep(context: Context): Int =
        posterStepOrFallback(prefs(context).getInt(KEY_POSTER_SIZE, POSTER_SIZE_DEFAULT_STEP))

    fun setPosterSizeStep(context: Context, step: Int) {
        prefs(context).edit { putInt(KEY_POSTER_SIZE, posterStepOrFallback(step)) }
    }

    /** Package name of the external download manager used last, if any. */
    fun externalDownloadManager(context: Context): String? =
        prefs(context).getString(KEY_EXTERNAL_MANAGER, null)

    fun setExternalDownloadManager(context: Context, packageName: String?) {
        prefs(context).edit { putString(KEY_EXTERNAL_MANAGER, packageName) }
    }

    internal fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun selectedProvider(context: Context): String? = prefs(context).getString(KEY_PROVIDER, null)

    const val MODE_WATCH = "watch"
    const val MODE_MANGA = "manga"

    /** Watch or manga; the navigation remembers which one was open. */
    fun appMode(context: Context): String =
        prefs(context).getString(KEY_APP_MODE, MODE_WATCH)
            .takeIf { it == MODE_MANGA } ?: MODE_WATCH

    fun setAppMode(context: Context, mode: String) {
        prefs(context).edit { putString(KEY_APP_MODE, mode) }
    }

    fun setSelectedProvider(context: Context, name: String?) {
        prefs(context).edit { if (name == null) remove(KEY_PROVIDER) else putString(KEY_PROVIDER, name) }
    }

    /** The font file picked from the phone, inside the app's own storage. */
    fun appFontFile(context: Context): String? = prefs(context).getString(KEY_APP_FONT_FILE, null)

    fun appFontName(context: Context): String? = prefs(context).getString(KEY_APP_FONT_NAME, null)

    fun setAppFont(context: Context, file: String?, name: String?) {
        prefs(context).edit {
            if (file == null) {
                remove(KEY_APP_FONT_FILE)
                remove(KEY_APP_FONT_NAME)
            } else {
                putString(KEY_APP_FONT_FILE, file)
                putString(KEY_APP_FONT_NAME, name)
            }
        }
    }

    /** The order of episodes inside a download folder. */
    fun downloadsNewestFirst(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DOWNLOADS_NEWEST_FIRST, false)

    fun setDownloadsNewestFirst(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_DOWNLOADS_NEWEST_FIRST, value) }
    }

    /** Extensions pinned to the top of the source switcher, in the order they were pinned. */
    fun pinnedProviders(context: Context): List<String> =
        prefs(context).getString(KEY_PINNED_PROVIDERS, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    fun setPinnedProviders(context: Context, names: List<String>) {
        prefs(context).edit { putString(KEY_PINNED_PROVIDERS, names.joinToString("\n")) }
    }

    /**
     * Keys that are safe to export/import. Provider selection, download paths,
     * security overrides and update state stay local to this device.
     */
    fun isExportablePrefKey(key: String): Boolean {
        if (key == KEY_PROVIDER) return false
        // The font file itself is not part of a backup.
        if (key == KEY_APP_FONT_FILE || key == KEY_APP_FONT_NAME) return false
        if (key == KEY_TRANSLATION_API_KEY) return false
        if (key.startsWith("download_")) return false
        if (key == KEY_ALLOW_INVALID_SSL) return false
        if (key.startsWith("update_")) return false
        return true
    }

    fun getExportablePrefs(context: Context): Map<String, Any?> =
        prefs(context).all.filter { (key, _) -> isExportablePrefKey(key) }

    fun restorePrefs(context: Context, newPrefs: Map<String, Any?>, replace: Boolean) {
        val p = prefs(context)
        p.edit {
            if (replace) {
                p.all.keys.filter { isExportablePrefKey(it) }.forEach { remove(it) }
            }
            newPrefs.filter { (k, _) -> isExportablePrefKey(k) }.forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is String -> putString(key, value)
                    is Float -> putFloat(key, value)
                    is Double -> {
                        if (key == KEY_SPEED) putFloat(key, value.toFloat())
                        else putLong(key, value.toLong())
                    }
                    is Int -> {
                        if (key.startsWith(POSITION_PREFIX) || key.startsWith(DURATION_PREFIX) || key == KEY_UPDATE_CHECK) {
                            putLong(key, value.toLong())
                        } else {
                            putInt(key, value)
                        }
                    }
                    is Long -> putLong(key, value)
                    is Number -> {
                        if (key == KEY_SPEED) {
                            putFloat(key, value.toFloat())
                        } else if (key.startsWith(POSITION_PREFIX) || key.startsWith(DURATION_PREFIX) || key == KEY_UPDATE_CHECK) {
                            putLong(key, value.toLong())
                        } else if (key == KEY_POSTER_SIZE) {
                            putInt(key, value.toInt())
                        } else {
                            putLong(key, value.toLong())
                        }
                    }
                }
            }
        }
        _navPosition.value = p.getString(KEY_NAV_POSITION, null)
        _uiStyle.value = p.getString(KEY_UI_STYLE, null)
        _animatedBackground.value = p.getBoolean(KEY_ANIMATED_BACKGROUND, true)
    }

    fun autoUpdate(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_UPDATE, true)

    fun setAutoUpdate(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_AUTO_UPDATE, value) }
    }

    /** Where playback stopped, in milliseconds. 0 when unknown. */
    fun position(context: Context, key: String): Long =
        prefs(context).getLong(POSITION_PREFIX + key.hashCode(), 0L)

    fun setPosition(context: Context, key: String, positionMs: Long) {
        prefs(context).edit { putLong(POSITION_PREFIX + key.hashCode(), positionMs) }
    }

    /** The last known length of one episode, in milliseconds. 0 when unknown. */
    fun duration(context: Context, key: String): Long =
        prefs(context).getLong(DURATION_PREFIX + key.hashCode(), 0L)

    fun setDuration(context: Context, key: String, durationMs: Long) {
        prefs(context).edit { putLong(DURATION_PREFIX + key.hashCode(), durationMs) }
    }

    // ---- First-run setup ----

    fun setupDone(context: Context): Boolean = prefs(context).getBoolean(KEY_SETUP_DONE, false)

    fun setSetupDone(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_SETUP_DONE, value) }
    }

    // ---- Announcements ----

    fun notificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS, false)

    fun setNotificationsEnabled(context: Context, value: Boolean) {
        prefs(context).edit { putBoolean(KEY_NOTIFICATIONS, value) }
    }

    fun notificationsPromptShown(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS_PROMPT, false)

    fun setNotificationsPromptShown(context: Context) {
        prefs(context).edit { putBoolean(KEY_NOTIFICATIONS_PROMPT, true) }
    }

    /** "system" or a BCP 47 language tag such as "en" / "ar". */
    fun appLanguage(context: Context): String =
        prefs(context).getString(KEY_APP_LANGUAGE, null) ?: LANGUAGE_SYSTEM

    fun setAppLanguage(context: Context, tag: String) {
        prefs(context).edit { putString(KEY_APP_LANGUAGE, tag) }
    }

    /** Applies the saved language; called from Application before any activity exists. */
    fun applyAppLanguage(context: Context) {
        val locales = appLanguage(context).takeIf { it != LANGUAGE_SYSTEM }
            ?.let { LocaleListCompat.forLanguageTags(it) }
            ?: LocaleListCompat.getEmptyLocaleList()
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    // ---- App updates ----

    /** When the GitHub release check last completed, in epoch millis. */
    fun lastUpdateCheck(context: Context): Long = prefs(context).getLong(KEY_UPDATE_CHECK, 0L)

    fun setLastUpdateCheck(context: Context, timeMs: Long) {
        prefs(context).edit { putLong(KEY_UPDATE_CHECK, timeMs) }
    }

    /** The version the user chose to stop being reminded about. */
    fun skippedUpdateVersion(context: Context): String? =
        prefs(context).getString(KEY_UPDATE_SKIPPED, null)

    fun setSkippedUpdateVersion(context: Context, version: String?) {
        prefs(context).edit {
            if (version == null) remove(KEY_UPDATE_SKIPPED) else putString(KEY_UPDATE_SKIPPED, version)
        }
    }

    /** The last official release found, offered again without a network call. */
    fun storedUpdate(context: Context): AppUpdate? {
        val prefs = prefs(context)
        val version = prefs.getString(KEY_UPDATE_VERSION, null) ?: return null
        val url = prefs.getString(KEY_UPDATE_URL, null) ?: return null
        return AppUpdate(version, prefs.getString(KEY_UPDATE_NOTES, null), url)
    }

    fun setStoredUpdate(context: Context, update: AppUpdate?) {
        prefs(context).edit {
            if (update == null) {
                remove(KEY_UPDATE_VERSION)
                remove(KEY_UPDATE_URL)
                remove(KEY_UPDATE_NOTES)
            } else {
                putString(KEY_UPDATE_VERSION, update.version)
                putString(KEY_UPDATE_URL, update.url)
                putString(KEY_UPDATE_NOTES, update.notes)
            }
        }
    }

    /** The GitHub ETag of the last successful release response. */
    fun updateEtag(context: Context): String? = prefs(context).getString(KEY_UPDATE_ETAG, null)

    fun setUpdateEtag(context: Context, etag: String?) {
        prefs(context).edit {
            if (etag == null) remove(KEY_UPDATE_ETAG) else putString(KEY_UPDATE_ETAG, etag)
        }
    }
}
