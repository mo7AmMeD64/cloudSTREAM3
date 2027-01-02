package com.kodastream.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kodastream.app.data.AppPrefs
import dev.liquiddroid.portable.RuneBackdrop
import dev.liquiddroid.portable.runeGlass

/*
 * The Liquid Glass style. Things that float above the content (bars, the hero's
 * title pane) are real glass that blurs and bends what is behind them. Things
 * that scroll with the content only take the tint and the rim of light: a live
 * blur on every card would make lists stutter.
 */

/** Whether the Liquid Glass style is chosen. */
@Composable
fun rememberLiquidGlass(): Boolean {
    val context = LocalContext.current
    val style by AppPrefs.uiStyle.collectAsState(initial = AppPrefs.uiStyle(context))
    return (style ?: AppPrefs.uiStyle(context)) == AppPrefs.UI_STYLE_GLASS
}

/** Follows the page, not the system: the app has its own theme choice. */
@Composable
private fun darkPage(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Light catching the edge of a pane: bright at one corner, faint across the middle. */
@Composable
fun glassRim(): Brush = if (darkPage()) {
    Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.34f),
        0.45f to Color.White.copy(alpha = 0.05f),
        1f to Color.White.copy(alpha = 0.18f),
    )
} else {
    Brush.linearGradient(
        0f to Color.White.copy(alpha = 0.95f),
        0.45f to Color.Black.copy(alpha = 0.06f),
        1f to Color.Black.copy(alpha = 0.12f),
    )
}

@Composable
fun glassFill(): Color = Color.White.copy(alpha = if (darkPage()) 0.07f else 0.55f)

/** The pane for things that scroll: tint and rim, no live blur. */
@Composable
fun Modifier.glassSurface(shape: Shape): Modifier =
    clip(shape).background(glassFill()).border(1.dp, glassRim(), shape)

/** A settings card in glass style; unchanged otherwise. */
@Composable
fun Modifier.glassGroup(): Modifier {
    if (!rememberLiquidGlass()) return this
    val shape = RoundedCornerShape(20.dp)
    return clip(shape).border(1.dp, glassRim(), shape)
}

/** Real glass over whatever [backdrop] recorded. Opaque below Android 12. */
@Composable
fun Modifier.liquidGlass(backdrop: RuneBackdrop?, shape: Shape): Modifier {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val tint = surface.copy(alpha = if (darkPage()) 0.46f else 0.58f)
    return runeGlass(backdrop, shape, tint = tint, fallback = surface)
}

/** Soft colour from the theme behind every page: glass needs something to bend. */
@Composable
fun GlassWallpaper(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Canvas(modifier.fillMaxSize()) {
        if (size.minDimension <= 0f) return@Canvas
        fun glow(color: Color, x: Float, y: Float, reach: Float, alpha: Float) {
            drawRect(
                Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                    center = Offset(size.width * x, size.height * y),
                    radius = size.maxDimension * reach,
                ),
            )
        }
        glow(scheme.primary, 0.05f, 0.08f, 0.55f, 0.28f)
        glow(scheme.tertiary, 1f, 0.38f, 0.50f, 0.22f)
        glow(scheme.secondary, 0.15f, 0.95f, 0.55f, 0.24f)
    }
}
