package com.kodastream.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.kodastream.app.R
import com.lagradost.cloudstream3.CommonActivity
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin
import com.lagradost.cloudstream3.plugins.PluginManager

/** The settings action of a loaded extension, or null when it declares none. */
internal fun pluginSettingsAction(plugin: BasePlugin?): ((Context) -> Unit)? =
    (plugin as? Plugin)?.openSettings

/** The settings action of the loaded extension at [pluginFilePath]. */
internal fun loadedPluginSettings(pluginFilePath: String?): ((Context) -> Unit)? =
    pluginSettingsAction(pluginFilePath?.let(PluginManager::getPlugin))

/**
 * Runs an extension's settings action on the current Activity, because
 * extensions that open a DialogFragment need an Activity (usually a
 * FragmentActivity) rather than an application context. Extension exceptions
 * are logged and toasted instead of crashing the screen.
 */
internal fun Context.openExtensionSettings(open: (Context) -> Unit) {
    val activity = currentActivity()
    if (activity == null) {
        CommonActivity.showToast(R.string.extension_settings_failed)
        return
    }
    try {
        open(activity)
    } catch (t: Throwable) {
        Log.e("ExtensionSettings", "Could not open extension settings", t)
        CommonActivity.showToast(R.string.extension_settings_failed)
    }
}

private fun Context.currentActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return CommonActivity.activity
}
