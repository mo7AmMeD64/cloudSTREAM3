package com.kodastream.app.ui.community

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kodastream.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What moves around a frame. */
internal enum class FrameEffect { COMET, RED_PETALS, EMBERS, PINK_PETALS, DRIPS, SNOW }

/**
 * [id] is the name the server knows the frame by. [hole] is the width of the
 * space for the picture, as a part of the whole frame image.
 */
internal class AvatarFrame(
    val id: String,
    val image: Int,
    val name: Int,
    val hole: Float,
    val color: Color,
    val effect: FrameEffect,
)

internal val AvatarFrameList = listOf(
    AvatarFrame("ink", R.drawable.frame_ink, R.string.frame_ink, 0.774f, Color(0xFFFF1F3D), FrameEffect.COMET),
    AvatarFrame("lilies", R.drawable.frame_lilies, R.string.frame_lilies, 0.596f, Color(0xFFFF2A2A), FrameEffect.RED_PETALS),
    AvatarFrame("thorns", R.drawable.frame_thorns, R.string.frame_thorns, 0.694f, Color(0xFFD5101F), FrameEffect.EMBERS),
    AvatarFrame("sakura", R.drawable.frame_sakura, R.string.frame_sakura, 0.636f, Color(0xFFFF6FB5), FrameEffect.PINK_PETALS),
    AvatarFrame("redcat", R.drawable.frame_redcat, R.string.frame_redcat, 0.632f, Color(0xFFE5001F), FrameEffect.DRIPS),
    AvatarFrame("wolf", R.drawable.frame_wolf, R.string.frame_wolf, 0.575f, Color(0xFFBFE3FF), FrameEffect.SNOW),
)

private const val PLAIN_HOLE = 0.78f
private const val TWO_PI = (2 * PI).toFloat()

/**
 * A round picture inside an optional frame. [size] is the whole square, so rows
 * stay aligned whichever frame is worn. An unknown [frameId] is drawn as no frame.
 */
@Composable
internal fun FramedAvatar(
    avatarUrl: String?,
    name: String,
    frameId: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
) {
    val frame = AvatarFrameList.firstOrNull { it.id == frameId }
    // The picture tucks slightly under the frame, so no gap shows between them.
    val picture = size * (frame?.hole?.times(1.03f) ?: PLAIN_HOLE)
    val time = if (frame != null && !locked) loopingTime() else null

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (frame != null && time != null) {
            Canvas(Modifier.fillMaxSize()) { drawGlow(frame, time.value) }
        }
        Box(
            Modifier.size(picture).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.trim().take(1).uppercase(),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                fontSize = (picture.value * 0.42f).sp,
            )
            if (avatarUrl != null) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (frame != null) {
            Image(
                painter = painterResource(frame.image),
                contentDescription = null,
                alpha = if (locked) 0.45f else 1f,
                colorFilter = if (locked) {
                    ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
                } else {
                    null
                },
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    // Read here, the value redraws the layer without recomposing.
                    val breath = time?.let { 1f + 0.018f * sin(it.value * TWO_PI * 2) } ?: 1f
                    scaleX = breath
                    scaleY = breath
                },
            )
            if (time != null) {
                Canvas(Modifier.fillMaxSize()) { drawParticles(frame, time.value) }
            }
        }
        if (locked) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size((size.value * 0.3f).dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f)),
            )
        }
    }
}

/** 0 to 1 over and over. Every movement below repeats a whole number of times in it. */
@Composable
private fun loopingTime(): State<Float> = rememberInfiniteTransition(label = "frame").animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
    label = "frameTime",
)

/** A pulsing light behind the frame. */
private fun DrawScope.drawGlow(frame: AvatarFrame, time: Float) {
    val radius = size.minDimension / 2f
    val pulse = 0.5f + 0.5f * sin(time * TWO_PI * 3)
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.Transparent,
            frame.hole * 0.8f to Color.Transparent,
            frame.hole + 0.05f to frame.color.copy(alpha = 0.25f + 0.3f * pulse),
            1f to Color.Transparent,
            center = center,
            radius = radius,
        ),
        radius = radius,
    )
}

private fun DrawScope.drawParticles(frame: AvatarFrame, time: Float) {
    when (frame.effect) {
        FrameEffect.COMET -> drawComet(frame, time)
        FrameEffect.RED_PETALS -> drawDrifting(frame.color, time, count = 8, rising = true, petal = true)
        FrameEffect.EMBERS -> drawDrifting(Color(0xFFFF7A29), time, count = 10, rising = true, petal = false)
        FrameEffect.PINK_PETALS -> drawDrifting(Color(0xFFFF9ECF), time, count = 10, rising = false, petal = true)
        FrameEffect.DRIPS -> drawDrips(frame.color, time)
        FrameEffect.SNOW -> drawDrifting(Color.White, time, count = 14, rising = false, petal = false)
    }
}

/** Two streaks of light chasing each other around the ring. */
private fun DrawScope.drawComet(frame: AvatarFrame, time: Float) {
    val side = size.minDimension
    val inset = side * (1f - frame.hole - 0.1f) / 2f
    val box = Size(side - inset * 2, side - inset * 2)
    val corner = Offset(inset, inset)
    for (half in 0..1) {
        rotate(degrees = time * 720f + half * 180f) {
            // Short arcs that grow brighter towards the head make the tail.
            for (step in 0 until 8) {
                drawArc(
                    color = frame.color.copy(alpha = (step + 1) / 9f),
                    startAngle = step * 9f,
                    sweepAngle = 10f,
                    useCenter = false,
                    topLeft = corner,
                    size = box,
                    style = Stroke(width = side * (0.008f + 0.003f * step), cap = StrokeCap.Round),
                )
            }
            val head = Math.toRadians(73.0)
            drawCircle(
                color = Color.White,
                radius = side * 0.018f,
                center = Offset(
                    center.x + box.width / 2 * cos(head).toFloat(),
                    center.y + box.height / 2 * sin(head).toFloat(),
                ),
            )
        }
    }
}

/** Petals, embers and snow: each follows its own path, set by its number. */
private fun DrawScope.drawDrifting(color: Color, time: Float, count: Int, rising: Boolean, petal: Boolean) {
    val side = size.minDimension
    for (i in 0 until count) {
        val speed = 1 + i % 3
        val progress = (time * speed + i * 0.618f) % 1f
        val lane = (i * 0.381f + 0.07f) % 1f
        // Kept to the two sides, so the face stays clear.
        val across = if (lane < 0.5f) 0.02f + lane * 0.5f else 0.73f + (lane - 0.5f) * 0.5f
        val sway = sin(progress * TWO_PI + i) * 0.05f
        val x = (across + sway) * side
        val y = (if (rising) 1f - progress else progress) * side
        val alpha = sin(progress * PI.toFloat()).coerceAtLeast(0f)
        val length = side * (if (petal) 0.065f else 0.03f) * (0.7f + 0.15f * (i % 3))
        if (petal) {
            rotate(degrees = progress * 360f + i * 47f, pivot = Offset(x, y)) {
                drawOval(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(x - length / 2, y - length / 4),
                    size = Size(length, length / 2),
                )
            }
        } else {
            drawCircle(color.copy(alpha = alpha * 0.35f), radius = length, center = Offset(x, y))
            drawCircle(color.copy(alpha = alpha), radius = length / 2, center = Offset(x, y))
        }
    }
}

/** Drops that swell on the lower half of the ring and fall. */
private fun DrawScope.drawDrips(color: Color, time: Float) {
    val side = size.minDimension
    val starts = listOf(0.17f to 0.64f, 0.3f to 0.8f, 0.71f to 0.8f, 0.83f to 0.62f, 0.9f to 0.45f)
    starts.forEachIndexed { i, (x, y) ->
        val progress = (time * (2 + i % 2) + i * 0.29f) % 1f
        val fall = progress * progress * (1f - y)
        val alpha = if (progress < 0.8f) 1f else (1f - progress) / 0.2f
        val radius = side * 0.018f * (0.5f + progress.coerceAtMost(0.5f))
        val drop = Offset(x * side, (y + fall) * side)
        drawLine(
            color = color.copy(alpha = alpha * 0.6f),
            start = Offset(drop.x, drop.y - radius * 3 * progress),
            end = drop,
            strokeWidth = radius,
            cap = StrokeCap.Round,
        )
        drawCircle(color.copy(alpha = alpha), radius = radius, center = drop)
    }
}
