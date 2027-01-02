package com.kodastream.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class SectionTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/**
 * Equal-width tabs in one rounded bar, with the selection sliding between them.
 * Every section stays on screen, so none has to be scrolled to.
 */
@Composable
fun SectionTabs(
    tabs: List<SectionTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sectionTabs",
    )
    val glass = rememberLiquidGlass()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val indicator = when {
        !glass -> MaterialTheme.colorScheme.secondaryContainer
        dark -> Color.White.copy(alpha = 0.14f)
        else -> Color.White.copy(alpha = 0.9f)
    }
    val outer = RoundedCornerShape(if (glass) 32.dp else 22.dp)
    val inner = if (glass) 28.dp else 18.dp
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (glass) Modifier.glassSurface(outer) else Modifier),
        shape = outer,
        color = if (glass) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .padding(4.dp)
                .selectableGroup()
                .drawBehind {
                    val width = size.width / tabs.size
                    val slot = if (layoutDirection == LayoutDirection.Rtl) tabs.size - 1 - position else position
                    drawRoundRect(
                        color = indicator,
                        topLeft = Offset(width * slot, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(inner.toPx()),
                    )
                },
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val color by animateColorAsState(
                    targetValue = when {
                        !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                        glass -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    label = "sectionTabColor",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(inner))
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                        .padding(horizontal = 2.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.icon,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
