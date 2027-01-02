package dev.liquiddroid.portable

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/** A single source shared by glass surfaces in the same Compose window. */
@Stable
public class RuneBackdrop internal constructor(internal val layer: GraphicsLayer?) {
    internal var owner: Modifier.Node? = null
    internal var origin: Offset? by mutableStateOf(null)
    internal var recording = false
}

@Composable
public fun rememberRuneBackdrop(): RuneBackdrop {
    val layer = if (Build.VERSION.SDK_INT >= 31) rememberGraphicsLayer() else null
    return remember(layer) { RuneBackdrop(layer) }
}

/** Record only the content behind the glass. Place foreground controls in a separate sibling. */
public fun Modifier.runeSource(backdrop: RuneBackdrop): Modifier =
    if (backdrop.layer == null) this else then(SourceElement(backdrop))

private data class SourceElement(val backdrop: RuneBackdrop) : ModifierNodeElement<SourceNode>() {
    override fun create() = SourceNode(backdrop)
    override fun update(node: SourceNode) = node.replace(backdrop)
    override fun InspectorInfo.inspectableProperties() {
        name = "runeSource"
        properties["backdrop"] = backdrop
    }
}

private class SourceNode(private var backdrop: RuneBackdrop) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var position: Offset? = null
    private var ready = false

    fun replace(next: RuneBackdrop) {
        clear()
        backdrop = next
    }

    private fun clear() {
        if (backdrop.owner === this) {
            backdrop.origin = null
            backdrop.owner = null
        }
        ready = false
    }

    private fun release() {
        clear()
        position = null
    }

    override fun onReset() = release()
    override fun onDetach() = release()

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        position = coordinates.positionInWindow()
        if (ready && backdrop.owner === this) backdrop.origin = position
    }

    override fun ContentDrawScope.draw() {
        val source = backdrop.layer
        if (source == null || size.isEmpty() || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            clear()
            drawContent()
            return
        }
        check(backdrop.owner == null || backdrop.owner === this@SourceNode) { "A RuneBackdrop needs a single runeSource" }
        backdrop.owner = this@SourceNode
        backdrop.recording = true
        try {
            source.record { this@draw.drawContent() }
        } finally {
            backdrop.recording = false
        }
        drawLayer(source)
        // Later frames reuse the recorded layer reference, even when only a list child changes.
        if (!ready) {
            ready = true
            backdrop.origin = position
        }
    }
}

// Keep a fine grid for clear glass. For frosted surfaces the blur suppresses fine detail
// before compositing. Only the intermediate image and its shader use this smaller grid.
internal class GlassSample(width: Float, height: Float, radius: Float) {
    val step = when {
        radius >= 24f -> 3f
        radius >= 8f -> 2f
        else -> 1f
    }
    val blur = radius / step
    val pad = ceil(blur * 1.5f).toInt()
    val size = IntSize(ceil(width / step).toInt() + 2 * pad, ceil(height / step).toInt() + 2 * pad)
    val extent = Size(width / step, height / step)
    private var lastOffset = Offset.Unspecified

    fun sourcePosition(offset: Offset) = Offset(offset.x / step + pad, offset.y / step + pad)

    // A nested display list holds a live reference to its source. Re-record only when
    // the alignment changes. A size or effect change creates a new sample via drawWithCache.
    inline fun recordAt(offset: Offset, record: () -> Unit) {
        if (lastOffset != offset) {
            record()
            lastOffset = offset
        }
    }

    fun invalidate() { lastOffset = Offset.Unspecified }
}

/** Frost a bounded portion of [backdrop]. The foreground remains sharp and receives normal input. */
@Composable
public fun Modifier.runeGlass(
    backdrop: RuneBackdrop?,
    shape: Shape,
    tint: Color,
    fallback: Color,
    blur: Dp = 18.dp,
): Modifier {
    val source = backdrop?.layer
    // Read tint during drawing, so animating it keeps the sample, shader and blur intact.
    val currentTint = rememberUpdatedState(tint)
    val position = if (source != null) remember { mutableStateOf<Offset?>(null) } else null
    // Keep shader compilation independent of changing panel height during typing and IME motion.
    val optics = if (source != null && Build.VERSION.SDK_INT >= 33) remember { Lens() } else null
    val tracked = if (position == null) this else onGloballyPositioned { position.value = it.positionInWindow() }
    return tracked.clip(shape).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val shine = Brush.linearGradient(
            0f to Color.White.copy(alpha = .38f),
            .36f to Color.White.copy(alpha = .08f),
            .7f to Color.Black.copy(alpha = .055f),
            1f to Color.White.copy(alpha = .22f),
            end = Offset(size.width, size.height),
        )
        val border = Stroke(width = 1.dp.toPx())
        val solid = fallback.copy(alpha = 1f)
        if (source == null || position == null || size.isEmpty()) {
            return@drawWithCache onDrawWithContent {
                drawRect(solid)
                drawOutline(outline, brush = shine, style = border)
                drawContent()
            }
        }
        val radius = blur.toPx().coerceIn(0f, 48.dp.toPx())
        val grid = GlassSample(size.width, size.height, radius)
        val step = grid.step
        val pad = grid.pad.toFloat()
        val lens = if (optics != null && Build.VERSION.SDK_INT >= 33) {
            val corner = when (outline) {
                is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                else -> 0f
            }
            if (corner > 0f) optics.refract(grid.extent, corner / step, pad, grid.blur) else null
        } else null
        val sample = obtainGraphicsLayer().apply {
            clip = true
            renderEffect = lens ?: if (radius > 0f) BlurEffect(grid.blur, grid.blur, TileMode.Clamp) else null
        }
        onDrawWithContent {
            val origin = backdrop.origin
            val target = position.value
            if (origin != null && target != null &&
                !backdrop.recording && drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                val offset = origin - target
                grid.recordAt(offset) {
                    val start = grid.sourcePosition(offset)
                    sample.record(this, layoutDirection, grid.size) {
                        drawRect(solid)
                        translate(start.x, start.y) {
                            scale(1f / step, 1f / step, pivot = Offset.Zero) { drawLayer(source) }
                        }
                    }
                }
                // Android 12 uses mild optical magnification in place of the runtime shader.
                scale(if (lens == null) 1.025f else 1f) {
                    scale(step, step, pivot = Offset.Zero) {
                        translate(-pad, -pad) { drawLayer(sample) }
                    }
                }
                drawRect(currentTint.value)
            } else {
                grid.invalidate()
                drawRect(solid)
            }
            drawOutline(outline, brush = shine, style = border)
            drawContent()
        }
    }
}

@RequiresApi(33)
private class Lens {
    private val shader = try {
        RuntimeShader(LENS)
    } catch (_: IllegalArgumentException) {
        null
    }

    fun refract(size: Size, corner: Float, pad: Float, blur: Float): RenderEffect? {
        val input = shader ?: return null
        input.setFloatUniform("extent", size.width / 2f, size.height / 2f)
        input.setFloatUniform("corner", corner)
        input.setFloatUniform("pad", pad)
        val lens = android.graphics.RenderEffect.createRuntimeShaderEffect(input, "scene")
        if (blur == 0f) return lens.asComposeRenderEffect()
        val frost = android.graphics.RenderEffect.createBlurEffect(blur, blur, android.graphics.Shader.TileMode.CLAMP)
        return android.graphics.RenderEffect.createChainEffect(lens, frost).asComposeRenderEffect()
    }
}

private const val LENS = """
uniform shader scene;
uniform float2 extent;
uniform float corner;
uniform float pad;
half4 main(float2 uv) {
    float2 p = uv - float2(pad) - extent;
    float2 edge = max(abs(p) - extent + float2(corner), float2(0.0));
    float len = length(edge);
    float band = corner * 0.58;
    float rim = 1.0 - smoothstep(0.0, band, max(corner - len, 0.0));
    float2 normal = sign(p) * edge / max(len, 0.001);
    return scene.eval(uv - normal * (rim * band * 0.31));
}
"""
