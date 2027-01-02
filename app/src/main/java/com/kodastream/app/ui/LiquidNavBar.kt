package com.kodastream.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kodastream.app.ui.components.glassRim
import com.kodastream.app.ui.components.liquidGlass
import dev.liquiddroid.portable.RuneBackdrop
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * The Liquid Glass tab bar: a floating capsule of real glass with a lens that
 * slides to the open tab. A finger can also drag the lens and let go on a tab.
 */
@Composable
internal fun LiquidNavBar(
    destinations: List<TopLevel>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    backdrop: RuneBackdrop,
    modifier: Modifier = Modifier,
) {
    val count = destinations.size
    if (count == 0) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The lens moves in screen positions: 0 is the leftmost tab in both directions.
    fun mirrored(index: Int) = if (rtl) count - 1 - index else index
    // The bar is still sliding away when a page without a tab opens: keep the lens put.
    val match = destinations.indexOfFirst { it.route == selectedRoute }
    val lastMatch = remember { intArrayOf(0) }
    if (match >= 0) lastMatch[0] = match
    val selected = lastMatch[0].coerceAtMost(count - 1)
    val position = remember(count, rtl) { Animatable(mirrored(selected).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentDestinations by rememberUpdatedState(destinations)
    val currentSelected by rememberUpdatedState(selected)
    val currentSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(selected, dragging, position) {
        if (!dragging) {
            position.animateTo(
                mirrored(selected).toFloat(),
                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }
    val lift by animateFloatAsState(if (dragging) 1f else 0f, label = "lensLift")
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val lens = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f)
    val rim = glassRim()

    Row(
        modifier = modifier
            .padding(horizontal = 20.dp)
            .widthIn(max = 76.dp * count + 12.dp)
            .fillMaxWidth()
            .height(64.dp)
            .liquidGlass(backdrop, CircleShape)
            .padding(6.dp)
            .drawBehind {
                val slot = size.width / count
                // The drop stretches along its path and settles round.
                val stretch = (abs(position.velocity) * 0.035f).coerceAtMost(0.3f)
                val grow = 1f + 0.08f * lift
                val width = slot * (1f + stretch) * grow
                val height = size.height * (1f - stretch * 0.3f) * grow
                val topLeft = Offset(slot * (position.value + 0.5f) - width / 2f, (size.height - height) / 2f)
                val corner = CornerRadius(height / 2f)
                drawRoundRect(lens, topLeft, Size(width, height), corner)
                drawRoundRect(rim, topLeft, Size(width, height), corner, style = Stroke(1.dp.toPx()))
            }
            .pointerInput(count, rtl) {
                var x = 0f
                fun follow() {
                    val slot = size.width.toFloat() / count
                    val target = (x / slot - 0.5f).coerceIn(0f, count - 1f)
                    scope.launch { position.snapTo(target) }
                }
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        dragging = true
                        x = start.x
                        follow()
                    },
                    onDragEnd = {
                        val slot = size.width.toFloat() / count
                        val tab = mirrored((x / slot).toInt().coerceIn(0, count - 1))
                        dragging = false
                        if (tab != currentSelected) currentSelect(currentDestinations[tab].route)
                    },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        x = change.position.x
                        follow()
                    },
                )
            }
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.forEachIndexed { index, destination ->
            val isSelected = index == selected
            val label = stringResource(destination.labelRes)
            val tint by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "navTint",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .selectable(selected = isSelected, role = Role.Tab) { onSelect(destination.route) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isSelected) destination.filledIcon else destination.outlinedIcon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}
