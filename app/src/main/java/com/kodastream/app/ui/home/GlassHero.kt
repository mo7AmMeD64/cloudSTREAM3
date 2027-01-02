package com.kodastream.app.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kodastream.app.R
import com.kodastream.app.ui.components.RemoteImage
import com.kodastream.app.ui.components.glassRim
import com.lagradost.cloudstream3.SearchResponse
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeGlass
import dev.liquiddroid.portable.runeSource
import kotlin.math.absoluteValue

private const val HERO_LIMIT = 12

/** The Liquid Glass hero: tall artwork cards, each naming itself on a pane of real glass. */
@Composable
internal fun GlassHero(items: List<SearchResponse>, onOpen: (SearchResponse) -> Unit) {
    if (items.isEmpty()) return
    val shown = items.take(HERO_LIMIT)
    val state = rememberPagerState { shown.size }
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // A card is never wider than a phone, and the neighbours peek in.
            val side = ((maxWidth - 420.dp) / 2).coerceAtLeast(30.dp)
            val height = minOf((maxWidth - side * 2) * 1.38f, 500.dp, screenHeight * 0.72f)
                .coerceAtLeast(260.dp)
            HorizontalPager(
                state = state,
                contentPadding = PaddingValues(horizontal = side),
                pageSpacing = 12.dp,
                modifier = Modifier.fillMaxWidth().height(height),
            ) { page ->
                GlassHeroCard(
                    item = shown[page],
                    onOpen = { onOpen(shown[page]) },
                    modifier = Modifier.graphicsLayer {
                        val away = ((state.currentPage - page) + state.currentPageOffsetFraction)
                            .absoluteValue.coerceIn(0f, 1f)
                        scaleX = 1f - 0.07f * away
                        scaleY = 1f - 0.07f * away
                        alpha = 1f - 0.3f * away
                    },
                )
            }
        }
        if (shown.size > 1) {
            Row(
                modifier = Modifier.padding(top = 10.dp).clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(shown.size) { index ->
                    val active = index == state.currentPage
                    val width by animateDpAsState(if (active) 18.dp else 6.dp, label = "heroDot")
                    Box(
                        Modifier
                            .size(width = width, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassHeroCard(item: SearchResponse, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    // The artwork is recorded; the pane lies beside it, never inside it.
    val backdrop = rememberRuneBackdrop()
    val shape = RoundedCornerShape(34.dp)
    val pane = RoundedCornerShape(24.dp)
    val score = item.score?.toFloat(10)?.takeIf { it > 0f }
    val details = listOfNotNull(
        typeLabel(item.type),
        score?.let { "★ %.1f".format(it) },
        item.quality?.name,
    ).joinToString("  ·  ")
    Box(modifier.fillMaxSize().clip(shape).clickable(onClick = onOpen)) {
        RemoteImage(
            url = item.posterUrl,
            headers = item.posterHeaders,
            modifier = Modifier.fillMaxSize().runeSource(backdrop),
        )
        Box(Modifier.fillMaxSize().border(1.dp, glassRim(), shape))
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(10.dp)
                .fillMaxWidth()
                .runeGlass(
                    backdrop = backdrop,
                    shape = pane,
                    tint = Color.Black.copy(alpha = 0.38f),
                    fallback = Color(0xFF1C1C1E),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (details.isNotEmpty()) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Button(
                onClick = onOpen,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.glass_watch), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
