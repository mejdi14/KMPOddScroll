package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal class PaintingTarget {
    var visible by mutableStateOf(false)
        private set
    var center by mutableStateOf(Offset.Zero)
        private set

    fun place(point: Offset?) {
        visible = point != null
        // Keep the last position during fade-out.
        if (point != null) center = point
    }
}

@Composable
internal fun PaintingTapHint(target: PaintingTarget, label: String, activate: () -> Unit) {
    PaintingAction(target, label, activate) {
        val cycle by rememberInfiniteTransition().animateFloat(
            0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)),
        )
        // Local origin is the fingertip, shared by both expanding rings.
        val hand = remember {
            Path().apply {
                moveTo(-2f, 18f)
                lineTo(-8f, 10f)
                cubicTo(-9.5f, 7f, -6.5f, 6f, -5f, 7.5f)
                lineTo(-2f, 10f)
                lineTo(-2f, 0f)
                cubicTo(-2f, -2.8f, 2f, -2.8f, 2f, 0f)
                lineTo(2f, 6f)
                cubicTo(2f, 3f, 6f, 3f, 6f, 6f)
                lineTo(6f, 7f)
                cubicTo(6f, 4f, 10f, 4f, 10f, 7f)
                lineTo(10f, 8.5f)
                cubicTo(10f, 6f, 14f, 6f, 14f, 9f)
                lineTo(14f, 12f)
                lineTo(11f, 18f)
                close()
            }
        }
        Canvas(Modifier.size(48.dp)) {
            val phase = cycle
            val origin = center
            val pixels = density
            withTransform({
                translate(origin.x, origin.y)
                scale(pixels, pixels, Offset.Zero)
            }) {
                repeat(2) { ring ->
                    val t = (phase - ring * .12f) / .68f
                    if (t in 0f..1f) {
                        val alpha = (t * 10f).coerceAtMost(1f) * (1f - t)
                        drawCircle(Color.White, 3f + 19f * t, Offset.Zero, alpha, Stroke(1f))
                    }
                }
                val press = 1f - .08f * (1f - kotlin.math.abs(phase - .06f) / .06f).coerceAtLeast(0f)
                withTransform({ scale(press, press, Offset.Zero) }) {
                    drawPath(hand, Color.Black, .25f, Stroke(2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(hand, Color.White, style = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
internal fun PaintingAction(
    target: PaintingTarget,
    label: String,
    activate: () -> Unit,
    content: @Composable () -> Unit = {},
) {
    AnimatedVisibility(
        visible = target.visible,
        modifier = Modifier.absoluteOffset {
            val half = 24.dp.toPx()
            IntOffset((target.center.x - half).roundToInt(), (target.center.y - half).roundToInt())
        },
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(150)),
    ) {
        // Leave pointer input to the painting so a drag can start over the target.
        Box(Modifier.size(48.dp).semantics {
            role = Role.Button
            contentDescription = label
            onClick { activate(); true }
        }.onKeyEvent {
            if (it.key != Key.Enter && it.key != Key.Spacebar) return@onKeyEvent false
            if (it.type == KeyEventType.KeyUp) activate()
            true
        }.focusable()) {
            content()
        }
    }
}
