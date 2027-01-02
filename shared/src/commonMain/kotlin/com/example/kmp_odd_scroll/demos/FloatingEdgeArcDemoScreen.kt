package com.example.kmp_odd_scroll.demos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kmp_odd_scroll.showcase.floatingedgearc.OrbLiveStage
import com.example.kmp_odd_scroll.showcase.floatingedgearc.OrbPreviewThumbnail
import com.example.kmp_odd_scroll.showcase.floatingedgearc.orbStyles
import io.github.mejdi14.oddscroll.floatingedgearc.FloatingEdgeArcScroll
import io.github.mejdi14.oddscroll.floatingedgearc.floatingEdgeArcBackdropBlur
import io.github.mejdi14.oddscroll.floatingedgearc.rememberFloatingEdgeArcScrollState

@Composable
internal fun FloatingEdgeArcDemoScreen() {
    var elapsedSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                elapsedSeconds = (now - startNanos) / 1_000_000_000f
            }
        }
    }

    var pickerOpen by remember { mutableStateOf(true) }
    val scrollState = rememberFloatingEdgeArcScrollState(initialIndex = 0, infinite = true)
    var activeIndex by remember { mutableIntStateOf(0) }
    val blurProgress = animateFloatAsState(
        targetValue = if (pickerOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "FloatingEdgeArcBackdropBlur",
    )
    val activeSpec = orbStyles[activeIndex.coerceIn(0, orbStyles.lastIndex)]
    val stageInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF04060D)),
    ) {
        OrbLiveStage(
            spec = activeSpec,
            elapsedSeconds = { elapsedSeconds },
            modifier = Modifier
                .fillMaxSize()
                .floatingEdgeArcBackdropBlur(
                    radius = 9.dp,
                    progress = { blurProgress.value },
                )
                .clickable(
                    interactionSource = stageInteraction,
                    indication = null,
                    enabled = !pickerOpen,
                    onClick = { pickerOpen = true },
                ),
        )

        AnimatedVisibility(
            visible = !pickerOpen,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .systemBarsPadding()
                .padding(end = 20.dp, bottom = 20.dp),
        ) {
            ChangeOrbPill(
                title = activeSpec.title,
                accentColor = activeSpec.accentColor,
                onClick = { pickerOpen = true },
            )
        }

        AnimatedVisibility(
            visible = pickerOpen,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            FloatingEdgeArcScroll(
                items = orbStyles,
                label = { it.title },
                modifier = Modifier.fillMaxSize(),
                subtitle = { it.durationLabel },
                accentColor = { it.accentColor },
                state = scrollState,
                infinite = true,
                scrimColor = Color.Black.copy(alpha = 0.14f),
                background = null,
                onPreview = { index -> activeIndex = index },
                onItemClick = { index ->
                    activeIndex = index
                    pickerOpen = false
                },
                onDismiss = {
                    activeIndex = scrollState.currentIndex
                    pickerOpen = false
                },
                itemContent = { spec, isVisible ->
                    OrbPreviewThumbnail(
                        spec = spec,
                        isVisible = isVisible,
                        elapsedSeconds = { elapsedSeconds },
                        modifier = Modifier.fillMaxSize(),
                    )
                },
            )
        }
    }
}

@Composable
private fun ChangeOrbPill(
    title: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(50)
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = pillShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.45f),
            )
            .clip(pillShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .border(width = 1.dp, color = Color.White.copy(alpha = 0.20f), shape = pillShape)
            .semantics {
                contentDescription = "Change orb style, current $title"
                role = Role.Button
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        BasicText(
            text = title,
            style = TextStyle(
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        BasicText(
            text = "Change",
            style = TextStyle(
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}
