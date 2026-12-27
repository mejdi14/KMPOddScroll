package io.github.mejdi14.oddscroll.tiltedstackcarousel

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.ceil

/** Pictures fill a square. Only photographs opt into a deeper crop and parallax. */
data class TiltedStackCarouselItem(
    val image: ImageBitmap,
    val title: String,
    val family: String,
    val isPhoto: Boolean = false,
)

internal const val PITCH = 0.83f

/**
 * A looping vertical stack. Swipe, scroll, use the arrows or tap an exposed
 * picture to move to it. Tap the middle picture to inspect it in place.
 *
 * [autoplayMillis] is the dwell time between steps. Set [active] to false
 * when another surface covers the carousel. Focus loss and clipping out of
 * the window already pause it. [reducedMotion] or a zero system animation
 * scale skips the deal, springs and hover movement, and turns autoplay off.
 */
@Composable
fun TiltedStackCarouselScroll(
    items: List<TiltedStackCarouselItem>,
    modifier: Modifier = Modifier,
    background: Color = Color.White,
    contentColor: Color = Color(0xFF151515),
    autoplayMillis: Int = 3200,
    active: Boolean = true,
    reducedMotion: Boolean = false,
    state: TiltedStackCarouselScrollState = rememberTiltedStackCarouselScrollState(),
) {
    SideEffect { state.bind(items.size) }
    if (items.isEmpty()) {
        Box(modifier.background(background))
        return
    }

    val surface = remember(state, items.size) { StackSurface() }
    val focus = remember { FocusRequester() }
    var visible by remember { mutableStateOf(false) }
    val running = active && visible && LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(state, reducedMotion) {
        val scale = coroutineContext[MotionDurationScale]
        snapshotFlow { reducedMotion || scale?.scaleFactor == 0f }.collect { state.setReducedMotion(it) }
    }
    LaunchedEffect(state, running, autoplayMillis, surface) {
        if (!running) return@LaunchedEffect
        var previous = 0L
        while (true) {
            if (!state.needsFrame) {
                previous = 0L
                snapshotFlow { state.needsFrame }.first { it }
            }
            withFrameNanos { now ->
                val ms = if (previous == 0L) 16f else (now - previous) / 1_000_000f
                previous = now
                state.advance(ms.coerceIn(0f, 50f), autoplayMillis)
                // A keyboard or wheel step can move another card under a stationary mouse.
                if (!state.pressed) surface.refreshHover(state)
            }
        }
    }

    BoxWithConstraints(
        modifier.background(background).clipToBounds()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
            .onPreviewKeyEvent { event ->
                if (!running || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp, Key.DirectionLeft -> state.step(-1)
                    Key.DirectionDown, Key.DirectionRight -> state.step()
                    Key.Escape -> if (state.isExpanded) state.toggleExpanded() else return@onPreviewKeyEvent false
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        val compact = maxWidth < 640.dp || maxWidth < maxHeight * 0.68f + 380.dp
        val footer = if (compact) 90.dp else 0.dp
        val stageHeight = (maxHeight - footer).coerceAtLeast(1.dp)
        val side = minOf(maxWidth * 0.73f, stageHeight * 0.57f).coerceAtLeast(1.dp)
        val sidePx = with(LocalDensity.current) { side.toPx() }
        val radius = if (items.size == 1) 0 else
            ceil((stageHeight / side * 0.5f + 0.62f) / PITCH).toInt().coerceIn(1, 5) + 1
        val anchor = state.anchor
        val current = items[state.currentIndex.mod(items.size)]
        Box(
            Modifier.fillMaxSize().padding(bottom = footer).clipToBounds()
                .onPlaced { surface.stage = it }
                .focusRequester(focus)
                .onPreviewKeyEvent { event ->
                    if (running && event.type == KeyEventType.KeyDown &&
                        (event.key == Key.Enter || event.key == Key.Spacebar)
                    ) {
                        state.toggleExpanded()
                        true
                    } else false
                }
                .focusable()
                .semantics {
                    contentDescription = "${current.title}, ${current.family}"
                    onClick(if (state.isExpanded) "Close" else "Enlarge") {
                        state.toggleExpanded()
                        true
                    }
                }
                .stackInput(surface, state, focus, sidePx, items.size, running),
            contentAlignment = Alignment.Center,
        ) {
            LaunchedEffect(focus) { focus.requestFocus() }
            for (slot in anchor - radius..anchor + radius) key(slot) {
                StackPicture(
                    items[slot.mod(items.size)], slot, side, stageHeight / side,
                    state, surface,
                )
            }
            CursorLabel(state, surface, Modifier.align(Alignment.TopStart).zIndex(2f))
        }
        StackFooter(
            items, state, compact, background, contentColor,
            Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun StackPicture(
    item: TiltedStackCarouselItem,
    slot: Int,
    side: Dp,
    heightInCards: Float,
    state: TiltedStackCarouselScrollState,
    surface: StackSurface,
) {
    val centre = slot == state.nearest
    val raised = slot == state.frontSlot
    val hover by animateFloatAsState(
        if (state.hovered == slot && !state.pressed && !state.isScrollInProgress &&
            state.frontSlot == null && !state.reduced
        ) 1f else 0f,
        animationSpec = if (state.reduced) snap() else tween(170),
    )
    val shape = RoundedCornerShape(side * 0.038f)
    DisposableEffect(surface, slot) { onDispose { surface.cards.remove(slot) } }

    Box(
        Modifier.size(side).zIndex(if (raised) 1f else 0f)
            .graphicsLayer {
                val gap = slot - state.anchor - state.travel
                val inspect = if (raised) smoothstep(0f, 1f, state.expansion) else 0f
                val tilt = if (centre) hover else 0f
                val lift = if (centre) 0f else hover
                val pointer = surface.light
                // The lower edge comes towards the viewer. During a step
                // the whole column briefly squares up, then banks again.
                val distance = abs(state.travel).coerceAtMost(1f)
                val flight = if (state.reduced) 0f else 4f * distance * (1f - distance)
                val lean = (1f - 0.86f * flight) * (1f - inspect)
                rotationZ = -(9.5f + gap * 0.85f) * lean
                rotationX = (11f + gap * 4f).coerceIn(2f, 29f) * lean - pointer.y * 8f * tilt
                rotationY = -3f * lean + pointer.x * 9f * tilt
                cameraDistance = (size.width * 6.5f).coerceAtLeast(1f)
                scaleX = 1f + inspect * 0.29f + lift * 0.035f
                scaleY = scaleX

                val y = gap * PITCH
                val order = (0.5f + y / heightInCards).coerceIn(0f, 1f)
                val arrival = smoothstep(0f, 0.65f, state.deal - order * 0.35f)
                val below = heightInCards * 0.5f + 0.75f
                translationY = size.height * (y + (below - y).coerceAtLeast(0f) * (1f - arrival) - lift * 0.045f)
            }
            .dropShadow(
                shape,
                Shadow(
                    radius = side * 0.065f,
                    color = Color(0x38000000),
                    offset = DpOffset(0.dp, side * 0.023f),
                ),
            )
            .clip(shape)
            .onPlaced { surface.cards[slot] = it }
            .drawWithContent {
                drawContent()
                if (centre && hover > 0f) {
                    val light = center + surface.light * (size.width / 2f)
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.25f * hover), Color.Transparent),
                            center = light, radius = size.width * 0.74f,
                        ),
                    )
                }
            },
    ) {
        Image(
            item.image, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                if (item.isPhoto && !state.reduced) {
                    val depth = 1f - if (raised) smoothstep(0f, 1f, state.expansion) else 0f
                    scaleX = 1f + 0.18f * depth
                    scaleY = scaleX
                    translationY = (state.anchor - slot + state.travel).coerceIn(-1f, 1f) *
                        size.height * 0.087f * depth
                }
            },
        )
    }
}
