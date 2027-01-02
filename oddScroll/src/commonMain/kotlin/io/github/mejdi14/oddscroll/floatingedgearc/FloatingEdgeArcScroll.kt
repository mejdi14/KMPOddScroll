package io.github.mejdi14.oddscroll.floatingedgearc

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

private const val HERO_SCALE = 1.34f
private const val BASE_DIAMETER_DP = 58f
private const val ARC_RADIUS_DP = 420f
private const val ORB_PADDING_DP = 12f
private const val VISIBLE_NEIGHBORS = 4
private const val CENTER_TAP_THRESHOLD = 0.35f
private const val RADIANS = (PI / 180.0).toFloat()

/**
 * Applies a subtle live backdrop blur via [BlurEffect] on a graphics layer.
 *
 * [progress] is read inside the layer block so animating the blur does not recompose the blurred
 * content. Values below 0.5 px skip the render effect to keep resting frames crisp.
 */
fun Modifier.floatingEdgeArcBackdropBlur(
    radius: Dp = 10.dp,
    progress: () -> Float = { 1f },
): Modifier = graphicsLayer {
    val px = radius.toPx() * progress().coerceIn(0f, 1f)
    renderEffect = if (px >= 0.5f) BlurEffect(px, px, TileMode.Clamp) else null
}

/**
 * A floating curved vertical picker anchored along the trailing edge over a live blurred backdrop.
 *
 * Circular orbs follow an arc whose center sits off the right edge, bowing inward at vertical
 * center where the active item grows into focus with a luminous ring and ambient halo. A compact
 * smoked-glass label pill floats beside the focused orb, and an optional circular close button
 * rests at the bottom-right corner.
 *
 * Drag vertically or scroll the wheel to browse. Tapping a neighbor orb smoothly centers it;
 * tapping the centered orb or label pill invokes [onItemClick]; tapping the dimmed backdrop or
 * close button invokes [onDismiss]. [onPreview] fires whenever the centered item changes.
 */
@Composable
fun <T> FloatingEdgeArcScroll(
    items: List<T>,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    subtitle: (T) -> String? = { null },
    accentColor: (T) -> Color = { Color(0xFF7DE8FF) },
    state: FloatingEdgeArcScrollState = rememberFloatingEdgeArcScrollState(),
    infinite: Boolean = true,
    backdropBlurRadius: Dp = 10.dp,
    scrimColor: Color = Color.Black.copy(alpha = 0.14f),
    stepDegrees: Float = 12.2f,
    reducedMotion: Boolean = false,
    userScrollEnabled: Boolean = true,
    showCloseButton: Boolean = true,
    onPreview: ((index: Int) -> Unit)? = null,
    onItemClick: ((index: Int) -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    background: (@Composable () -> Unit)? = null,
    itemContent: @Composable (item: T, isVisible: Boolean) -> Unit,
) {
    require(stepDegrees.isFinite() && stepDegrees > 0f) { "stepDegrees must be positive and finite" }

    SideEffect { state.updateConfig(items.size, infinite, reducedMotion) }
    LaunchedEffect(state) { state.runSnaps() }

    val haptic = LocalHapticFeedback.current
    val currentOnPreview by rememberUpdatedState(onPreview)
    val currentItemCount by rememberUpdatedState(items.size)
    LaunchedEffect(state) {
        snapshotFlow { state.currentIndex }
            .distinctUntilChanged()
            .drop(1)
            .collect { index ->
                if (currentItemCount > 0) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnPreview?.invoke(index)
                }
            }
    }

    val effectiveInfinite = infinite && items.size > 1
    val nearestSlot = state.nearestSlot
    val activeIndex = when {
        items.isEmpty() -> -1
        effectiveInfinite -> nearestSlot.mod(items.size)
        else -> nearestSlot.coerceIn(0, items.lastIndex)
    }
    val activeItem = items.getOrNull(activeIndex)
    val activeLabel = activeItem?.let(label).orEmpty()
    val activeSubtitle = activeItem?.let(subtitle)?.takeIf { it.isNotBlank() }
    val accessibilityState = when {
        activeLabel.isEmpty() -> ""
        activeSubtitle != null -> "$activeLabel, $activeSubtitle"
        else -> activeLabel
    }

    BoxWithConstraints(
        modifier = modifier
            .clipToBounds()
            .semantics {
                if (accessibilityState.isNotEmpty()) {
                    stateDescription = accessibilityState
                }
                if (userScrollEnabled && items.isNotEmpty()) {
                    scrollBy { _, y ->
                        val direction = y.sign.toInt()
                        if (direction != 0) state.step(direction)
                        direction != 0
                    }
                }
            },
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        // Optional live backdrop rendered beneath the scrim with subtle hardware blur.
        if (background != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .floatingEdgeArcBackdropBlur(backdropBlurRadius),
            ) {
                background()
            }
        }

        if (!widthPx.isFinite() || !heightPx.isFinite() || widthPx <= 0f || heightPx <= 0f) {
            return@BoxWithConstraints
        }

        val metrics = remember(widthPx, heightPx, density.density, stepDegrees, showCloseButton) {
            computeArcMetrics(
                widthPx = widthPx,
                heightPx = heightPx,
                density = density.density,
                stepDegrees = stepDegrees,
                showCloseButton = showCloseButton,
            )
        }
        val currentPitchPx by rememberUpdatedState(metrics.pitchPx)

        val visibleSlots = remember(nearestSlot, items.size, effectiveInfinite) {
            if (items.isEmpty()) {
                emptyList()
            } else if (items.size == 1) {
                listOf(0)
            } else {
                val rawStart = nearestSlot - VISIBLE_NEIGHBORS
                val rawEnd = nearestSlot + VISIBLE_NEIGHBORS
                if (effectiveInfinite) {
                    (rawStart..rawEnd).toList()
                } else {
                    val start = rawStart.coerceAtLeast(0)
                    val end = rawEnd.coerceAtMost(items.lastIndex)
                    if (start <= end) (start..end).toList() else emptyList()
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (userScrollEnabled && items.isNotEmpty()) {
                        Modifier.arcInput(state = state, pitchPx = { currentPitchPx })
                    } else {
                        Modifier
                    },
                ),
        ) {
            // Dismiss scrim sits behind interactive foreground elements so only empty space
            // taps trigger onDismiss while drags anywhere still drive the wheel.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = onDismiss != null,
                        onClick = { onDismiss?.invoke() },
                    ),
            )

            // Curved right-edge orb track with ambient focus halo and top/bottom edge fade mask.
            if (items.isNotEmpty()) {
                val heroDiameterDp = with(density) { metrics.heroDiameterPx.toDp() }
                val orbPaddingDp = with(density) { metrics.orbPaddingPx.toDp() }

                Layout(
                    modifier = Modifier
                        .fillMaxSize()
                        .arcEdgeFadeMask(showCloseButton = showCloseButton)
                        .drawBehind {
                            val pos = state.position
                            val nearest = pos.roundToInt()
                            val focus = focusStrength(abs(nearest - pos))
                            if (focus <= 0.005f || items.isEmpty()) return@drawBehind
                            val idx = if (effectiveInfinite) {
                                nearest.mod(items.size)
                            } else {
                                nearest.coerceIn(0, items.lastIndex)
                            }
                            val tint = accentColor(items[idx])
                            val haloCenter = Offset(metrics.centerOrbX, metrics.centerY)
                            val haloRadius = metrics.heroDiameterPx * 1.15f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.0f to tint.copy(alpha = 0.34f * focus),
                                        0.48f to tint.copy(alpha = 0.12f * focus),
                                        1.0f to Color.Transparent,
                                    ),
                                    center = haloCenter,
                                    radius = haloRadius,
                                ),
                                radius = haloRadius,
                                center = haloCenter,
                            )
                        },
                    content = {
                        visibleSlots.forEach { slot ->
                            key(slot) {
                                val itemIndex = if (effectiveInfinite) {
                                    slot.mod(items.size)
                                } else {
                                    slot.coerceIn(0, items.lastIndex)
                                }
                                val item = items[itemIndex]
                                val itemTitle = label(item)
                                val itemAccent = accentColor(item)
                                FloatingEdgeArcOrb(
                                    slot = slot,
                                    title = itemTitle,
                                    heroDiameterDp = heroDiameterDp,
                                    orbPaddingDp = orbPaddingDp,
                                    orbPaddingPx = metrics.orbPaddingPx.toFloat(),
                                    scale = metrics.scale,
                                    accentColor = itemAccent,
                                    positionProvider = { state.position },
                                    onClick = {
                                        val distance = abs(slot - state.position)
                                        if (slot == state.nearestSlot && distance < CENTER_TAP_THRESHOLD) {
                                            onItemClick?.invoke(itemIndex)
                                        } else {
                                            state.animateScrollToSlot(slot)
                                        }
                                    },
                                    content = { itemContent(item, true) },
                                )
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val slotConstraints = Constraints.fixed(metrics.slotSizePx, metrics.slotSizePx)
                    val placeables = measurables.map { it.measure(slotConstraints) }
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val position = state.position
                        val stepRad = stepDegrees * RADIANS
                        val halfSlot = metrics.slotSizePx / 2f
                        val count = minOf(placeables.size, visibleSlots.size)
                        for (i in 0 until count) {
                            val slot = visibleSlots[i]
                            val offset = slot - position
                            val distance = abs(offset)
                            val opacity = orbAlpha(distance)
                            if (opacity <= 0.001f) continue
                            val itemScale = orbScale(distance) / HERO_SCALE
                            val angleRad = offset * stepRad
                            val orbCenterX = metrics.arcCenterX - metrics.arcRadiusPx * cos(angleRad)
                            val orbCenterY = metrics.centerY + metrics.arcRadiusPx * sin(angleRad)
                            placeables[i].placeWithLayer(0, 0, zIndex = 10f - distance) {
                                transformOrigin = TransformOrigin.Center
                                translationX = orbCenterX - halfSlot
                                translationY = orbCenterY - halfSlot
                                scaleX = itemScale
                                scaleY = itemScale
                                alpha = opacity
                            }
                        }
                    }
                }
            }

            // Compact floating smoked-glass pill positioned beside the centered orb.
            if (activeItem != null) {
                LabelPillOverlay(
                    activeIndex = activeIndex,
                    items = items,
                    label = label,
                    subtitle = subtitle,
                    metrics = metrics,
                    reducedMotion = reducedMotion,
                    onClick = onItemClick?.let { callback -> { callback(activeIndex) } },
                )
            }

            // Bottom-right circular close button.
            if (showCloseButton) {
                CloseButton(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 20.dp),
                    onClick = { onDismiss?.invoke() },
                )
            }
        }
    }
}

@Composable
private fun FloatingEdgeArcOrb(
    slot: Int,
    title: String,
    heroDiameterDp: Dp,
    orbPaddingDp: Dp,
    orbPaddingPx: Float,
    scale: Float,
    accentColor: Color,
    positionProvider: () -> Float,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(heroDiameterDp + orbPaddingDp * 2)
            .drawWithContent {
                val orbRadius = (size.minDimension / 2f - orbPaddingPx).coerceAtLeast(1f)
                val shadowOffsetY = 3.dp.toPx() * scale
                val shadowSpread = 8.dp.toPx() * scale
                val shadowCenter = Offset(center.x, center.y + shadowOffsetY)

                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.42f),
                            0.62f to Color.Black.copy(alpha = 0.22f),
                            1.0f to Color.Transparent,
                        ),
                        center = shadowCenter,
                        radius = orbRadius + shadowSpread,
                    ),
                    radius = orbRadius + shadowSpread,
                    center = shadowCenter,
                )

                drawContent()

                val focus = focusStrength(abs(slot - positionProvider()))
                if (focus > 0.005f) {
                    val glowWidth = 4.5.dp.toPx() * scale
                    val ringWidth = 1.5.dp.toPx() * scale
                    drawCircle(
                        color = accentColor.copy(alpha = 0.30f * focus),
                        radius = orbRadius + 1.25.dp.toPx() * scale,
                        center = center,
                        style = Stroke(width = glowWidth),
                    )
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colorStops = arrayOf(
                                0.0f to Color.White,
                                0.32f to accentColor,
                                0.68f to Color.White.copy(alpha = 0.92f),
                                1.0f to Color.White,
                            ),
                            center = center,
                        ),
                        radius = orbRadius + ringWidth * 0.5f,
                        center = center,
                        alpha = focus,
                        style = Stroke(width = ringWidth),
                    )
                }
            },
    ) {
        Box(
            modifier = Modifier
                .size(heroDiameterDp)
                .clip(CircleShape)
                .semantics {
                    contentDescription = title
                    role = Role.Button
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
            propagateMinConstraints = true,
        ) {
            content()
        }
    }
}

@Composable
private fun <T> LabelPillOverlay(
    activeIndex: Int,
    items: List<T>,
    label: (T) -> String,
    subtitle: (T) -> String?,
    metrics: ArcMetrics,
    reducedMotion: Boolean,
    onClick: (() -> Unit)?,
) {
    val pillShape = RoundedCornerShape(50)
    val interactionSource = remember { MutableInteractionSource() }

    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            Box(
                modifier = Modifier
                    .shadow(
                        elevation = 10.dp,
                        shape = pillShape,
                        ambientColor = Color.Black.copy(alpha = 0.45f),
                        spotColor = Color.Black.copy(alpha = 0.45f),
                    )
                    .clip(pillShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(width = 1.dp, color = Color.White.copy(alpha = 0.18f), shape = pillShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = if (onClick != null) Role.Button else null,
                        onClick = { onClick?.invoke() },
                    )
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                if (reducedMotion) {
                    val item = items.getOrNull(activeIndex)
                    if (item != null) {
                        LabelPillText(
                            title = label(item),
                            subtitle = subtitle(item),
                            scale = metrics.scale,
                        )
                    }
                } else {
                    AnimatedContent(
                        targetState = activeIndex,
                        transitionSpec = {
                            val enter = fadeIn(tween(150)) + scaleIn(
                                initialScale = 0.96f,
                                animationSpec = tween(150),
                            )
                            val exit = fadeOut(tween(110)) + scaleOut(
                                targetScale = 0.96f,
                                animationSpec = tween(110),
                            )
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        },
                        contentAlignment = Alignment.CenterEnd,
                        label = "FloatingEdgeArcLabel",
                    ) { index ->
                        val item = items.getOrNull(index)
                        if (item != null) {
                            LabelPillText(
                                title = label(item),
                                subtitle = subtitle(item),
                                scale = metrics.scale,
                            )
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val pillRightX = metrics.centerOrbX - metrics.heroDiameterPx / 2f - metrics.pillGapPx
        val leadingInset = metrics.leadingInsetPx
        val maxPillWidth = (pillRightX - leadingInset).roundToInt().coerceAtLeast(1)
        val maxPillHeight = (constraints.maxHeight * 0.4f).roundToInt().coerceAtLeast(1)
        val pill = measurables.first().measure(
            Constraints(
                minWidth = 0,
                maxWidth = maxPillWidth,
                minHeight = 0,
                maxHeight = maxPillHeight,
            ),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            val x = (pillRightX - pill.width)
                .roundToInt()
                .coerceAtLeast(leadingInset.roundToInt())
            val y = (metrics.centerY - pill.height / 2f)
                .roundToInt()
                .coerceIn(0, (constraints.maxHeight - pill.height).coerceAtLeast(0))
            pill.place(x, y)
        }
    }
}

@Composable
private fun LabelPillText(
    title: String,
    subtitle: String?,
    scale: Float,
) {
    val titleSize = (15f * scale.coerceIn(0.9f, 1.12f)).sp
    val subtitleSize = (11.5f * scale.coerceIn(0.9f, 1.1f)).sp
    Column(horizontalAlignment = Alignment.End) {
        BasicText(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = Color.White,
                fontSize = titleSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
            ),
        )
        if (!subtitle.isNullOrBlank()) {
            BasicText(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = subtitleSize,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    textAlign = TextAlign.End,
                ),
            )
        }
    }
}

@Composable
private fun CloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .semantics {
                contentDescription = "Close"
                role = Role.Button
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.52f))
                .border(width = 1.dp, color = Color.White.copy(alpha = 0.22f), shape = CircleShape),
        ) {
            Canvas(modifier = Modifier.size(12.dp)) {
                val stroke = 1.8.dp.toPx()
                val color = Color.White.copy(alpha = 0.9f)
                drawLine(
                    color = color,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(size.width, 0f),
                    end = Offset(0f, size.height),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun Modifier.arcEdgeFadeMask(showCloseButton: Boolean): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            if (size.height <= 0f) return@drawWithContent
            val topOpaqueStop = (64.dp.toPx().coerceAtMost(size.height * 0.16f) / size.height)
                .coerceIn(0.04f, 0.20f)
            val bottomClearPx = if (showCloseButton) {
                84.dp.toPx().coerceAtMost(size.height * 0.28f)
            } else {
                0f
            }
            val bottomFadePx = 72.dp.toPx().coerceAtMost(size.height * 0.22f)
            val bottomTransparentStop = ((size.height - bottomClearPx) / size.height)
                .coerceIn(0.60f, 1f)
            val bottomOpaqueStop = ((size.height - bottomClearPx - bottomFadePx) / size.height)
                .coerceIn(topOpaqueStop.coerceAtLeast(0.45f), bottomTransparentStop)
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        topOpaqueStop to Color.Black,
                        bottomOpaqueStop to Color.Black,
                        bottomTransparentStop to Color.Transparent,
                        1.0f to Color.Transparent,
                    ),
                ),
                blendMode = BlendMode.DstIn,
            )
        }

private fun Modifier.arcInput(
    state: FloatingEdgeArcScrollState,
    pitchPx: () -> Float,
): Modifier = pointerInput(state) {
    val slopPx = 6.dp.toPx()
    try {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)
            var dragStarted = false
            var cancelled = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.isConsumed) {
                    cancelled = true
                    break
                }
                if (!change.pressed) {
                    break
                }
                for (historical in change.historical) {
                    velocityTracker.addPosition(historical.uptimeMillis, historical.position)
                }
                velocityTracker.addPosition(change.uptimeMillis, change.position)

                val dy = change.positionChange().y
                if (!dragStarted) {
                    val totalDy = change.position.y - down.position.y
                    val totalDx = change.position.x - down.position.x
                    if (abs(totalDy) >= slopPx && abs(totalDy) >= abs(totalDx) * 0.75f) {
                        dragStarted = true
                        state.startDrag()
                        val pitch = pitchPx()
                        val excess = totalDy - sign(totalDy) * slopPx
                        if (pitch > 0f && excess != 0f) {
                            state.dragBy(-excess / pitch)
                        }
                        change.consume()
                    }
                } else {
                    val pitch = pitchPx()
                    if (pitch > 0f && dy != 0f) {
                        state.dragBy(-dy / pitch)
                    }
                    change.consume()
                }
            }

            if (dragStarted) {
                if (cancelled) {
                    state.cancelDrag()
                } else {
                    val velocityY = velocityTracker.calculateVelocity().y
                    val pitch = pitchPx()
                    val stepVelocity = if (pitch > 0f) -velocityY / pitch else 0f
                    state.endDrag(stepVelocity)
                }
            }
        }
    } finally {
        state.cancelDrag()
    }
}.pointerInput(state) {
    awaitPointerEventScope {
        var remainder = 0f
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll) continue
            val change = event.changes.firstOrNull() ?: continue
            val delta = change.scrollDelta.y
            if (change.isConsumed || delta == 0f) continue
            remainder += delta.coerceIn(-1f, 1f)
            val steps = remainder.roundToInt()
            if (steps != 0) {
                state.step(steps)
                remainder -= steps
            }
            change.consume()
        }
    }
}

private data class ArcMetrics(
    val scale: Float,
    val heroDiameterPx: Int,
    val orbPaddingPx: Int,
    val slotSizePx: Int,
    val arcRadiusPx: Float,
    val centerOrbX: Float,
    val arcCenterX: Float,
    val centerY: Float,
    val pitchPx: Float,
    val pillGapPx: Float,
    val leadingInsetPx: Float,
)

private fun computeArcMetrics(
    widthPx: Float,
    heightPx: Float,
    density: Float,
    stepDegrees: Float,
    showCloseButton: Boolean,
): ArcMetrics {
    val widthDp = widthPx / density
    val heightDp = heightPx / density
    val isCompactHeight = heightDp < 500f
    val scale = minOf(widthDp / 390f, heightDp / 844f).coerceIn(0.78f, 1.18f)

    val baseDiameterPx = BASE_DIAMETER_DP * scale * density
    val heroDiameterPx = (baseDiameterPx * HERO_SCALE).roundToInt().coerceAtLeast(1)
    val orbPaddingPx = (ORB_PADDING_DP * scale * density).roundToInt().coerceAtLeast(1)
    val slotSizePx = heroDiameterPx + orbPaddingPx * 2

    val trailingPaddingDp = if (widthDp >= 600f) 26f else 20f
    val trailingPaddingPx = (trailingPaddingDp * scale * density)
        .coerceAtMost((widthPx - heroDiameterPx).coerceAtLeast(0f) * 0.5f)
    val arcRadiusPx = ARC_RADIUS_DP * scale * density
    val centerOrbX = widthPx - trailingPaddingPx - heroDiameterPx / 2f
    val arcCenterX = centerOrbX + arcRadiusPx
    val centerYFraction = when {
        showCloseButton && isCompactHeight -> 0.45f
        showCloseButton -> 0.475f
        else -> 0.50f
    }
    val centerY = heightPx * centerYFraction
    val pitchPx = arcRadiusPx * stepDegrees * RADIANS
    val pillGapPx = 14f * scale * density
    val leadingInsetPx = 16f * scale * density

    return ArcMetrics(
        scale = scale,
        heroDiameterPx = heroDiameterPx,
        orbPaddingPx = orbPaddingPx,
        slotSizePx = slotSizePx,
        arcRadiusPx = arcRadiusPx,
        centerOrbX = centerOrbX,
        arcCenterX = arcCenterX,
        centerY = centerY,
        pitchPx = pitchPx,
        pillGapPx = pillGapPx,
        leadingInsetPx = leadingInsetPx,
    )
}

private fun focusStrength(distance: Float): Float =
    (1f - smoothstep(0f, 0.85f, distance)).coerceIn(0f, 1f)

private fun orbScale(distance: Float): Float = if (distance <= 1f) {
    lerp(HERO_SCALE, 1f, smoothstep(0f, 1f, distance))
} else {
    lerp(1f, 0.76f, smoothstep(1f, 4f, distance))
}

private fun orbAlpha(distance: Float): Float = if (distance <= 4f) {
    lerp(1f, 0.28f, smoothstep(0.35f, 4f, distance))
} else {
    lerp(0.28f, 0f, smoothstep(4f, 4.5f, distance))
}
