package com.kodastream.app.ui.components

import android.content.Context
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.Plugin
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ExtensionSettingsTest {
    private class PlainPlugin : BasePlugin()
    private class AndroidPlugin : Plugin()

    @Test
    fun aPluginThatIsNotAnAndroidPluginHasNoSettings() {
        assertNull(pluginSettingsAction(null))
        assertNull(pluginSettingsAction(PlainPlugin()))
    }

    @Test
    fun anAndroidPluginWithoutSettingsReturnsNull() {
        assertNull(pluginSettingsAction(AndroidPlugin()))
    }

    @Test
    fun aDeclaredSettingsActionIsReturnedAsIs() {
        val action: (Context) -> Unit = {}
        val plugin = AndroidPlugin().apply { openSettings = action }
        assertSame(action, pluginSettingsAction(plugin))
    }
}
