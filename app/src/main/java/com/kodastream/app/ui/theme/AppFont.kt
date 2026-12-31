package com.kodastream.app.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.kodastream.app.data.AppPrefs
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The font the user picked from the phone. The file is copied into the app's
 * own storage, so it keeps working after the original is moved or deleted.
 */
object AppFont {
    private const val FOLDER = "fonts"
    private const val MAX_BYTES = 30L * 1024 * 1024

    /** Null is the system font. */
    private val chosen = MutableStateFlow<FontFamily?>(null)
    private var loaded = false

    /** The chosen family, read from storage the first time it is asked for. */
    @Synchronized
    fun family(context: Context): StateFlow<FontFamily?> {
        if (!loaded) {
            loaded = true
            AppPrefs.appFontFile(context)
                ?.let { File(folder(context), it) }
                ?.takeIf { isFont(it) }
                ?.let { chosen.value = familyOf(it) }
        }
        return chosen
    }

    /**
     * Makes the picked file the app's font. Returns its display name, or null
     * when the file is not a usable font, leaving the current one in place.
     * Reads the file: call off the main thread.
     */
    fun import(context: Context, uri: Uri): String? {
        val folder = folder(context).apply { mkdirs() }
        val temp = File(folder, "import.tmp")
        val valid = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_BYTES)
                        output.write(buffer, 0, read)
                    }
                }
            }
            isFont(temp)
        }.getOrDefault(false)
        // A new name each time: a font cached for the old path is never reused.
        val target = File(folder, "font_${System.currentTimeMillis()}")
        if (!valid || !temp.renameTo(target)) {
            temp.delete()
            return null
        }
        val name = displayName(context, uri)
        AppPrefs.setAppFont(context, target.name, name)
        chosen.value = familyOf(target)
        folder.listFiles()?.filter { it.name != target.name }?.forEach { it.delete() }
        return name
    }

    /** Back to the system font. */
    fun reset(context: Context) {
        AppPrefs.setAppFont(context, null, null)
        chosen.value = null
        folder(context).listFiles()?.forEach { it.delete() }
    }

    private fun folder(context: Context) = File(context.filesDir, FOLDER)

    private fun familyOf(file: File) = FontFamily(Font(file))

    /** TrueType, OpenType or a collection, and one Android can actually open. */
    private fun isFont(file: File): Boolean = runCatching {
        val header = ByteArray(4)
        val length = file.inputStream().use { it.read(header) }
        val tag = String(header, Charsets.ISO_8859_1)
        val known = tag == "OTTO" || tag == "true" || tag == "ttcf" ||
            header.contentEquals(byteArrayOf(0, 1, 0, 0))
        length == 4 && known && Typeface.Builder(file).build() != null
    }.getOrDefault(false)

    private fun displayName(context: Context, uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        return (name ?: uri.lastPathSegment ?: "font")
            .substringAfterLast('/')
            .substringBeforeLast('.')
    }
}

/** The app's type scale in the chosen family. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun typographyFor(family: FontFamily?): androidx.compose.material3.Typography {
    val base = Typography
    if (family == null) return base
    fun TextStyle.inFamily() = copy(fontFamily = family)
    return base.copy(
        displayLarge = base.displayLarge.inFamily(),
        displayMedium = base.displayMedium.inFamily(),
        displaySmall = base.displaySmall.inFamily(),
        headlineLarge = base.headlineLarge.inFamily(),
        headlineMedium = base.headlineMedium.inFamily(),
        headlineSmall = base.headlineSmall.inFamily(),
        titleLarge = base.titleLarge.inFamily(),
        titleMedium = base.titleMedium.inFamily(),
        titleSmall = base.titleSmall.inFamily(),
        bodyLarge = base.bodyLarge.inFamily(),
        bodyMedium = base.bodyMedium.inFamily(),
        bodySmall = base.bodySmall.inFamily(),
        labelLarge = base.labelLarge.inFamily(),
        labelMedium = base.labelMedium.inFamily(),
        labelSmall = base.labelSmall.inFamily(),
        displayLargeEmphasized = base.displayLargeEmphasized.inFamily(),
        displayMediumEmphasized = base.displayMediumEmphasized.inFamily(),
        displaySmallEmphasized = base.displaySmallEmphasized.inFamily(),
        headlineLargeEmphasized = base.headlineLargeEmphasized.inFamily(),
        headlineMediumEmphasized = base.headlineMediumEmphasized.inFamily(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.inFamily(),
        titleLargeEmphasized = base.titleLargeEmphasized.inFamily(),
        titleMediumEmphasized = base.titleMediumEmphasized.inFamily(),
        titleSmallEmphasized = base.titleSmallEmphasized.inFamily(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.inFamily(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.inFamily(),
        bodySmallEmphasized = base.bodySmallEmphasized.inFamily(),
        labelLargeEmphasized = base.labelLargeEmphasized.inFamily(),
        labelMediumEmphasized = base.labelMediumEmphasized.inFamily(),
        labelSmallEmphasized = base.labelSmallEmphasized.inFamily(),
    )
}
