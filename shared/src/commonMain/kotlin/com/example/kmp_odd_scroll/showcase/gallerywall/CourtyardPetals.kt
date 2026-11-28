package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal class CourtyardPetals {
    private data class Petal(
        val delay: Float,
        val fallTime: Float,
        val landing: Offset,
        val size: Float,
        val phase: Float,
        val flutter: Float,
        val drift: Float,
        val color: Color,
    )

    private data class Throw(val toss: BalconyToss, val petals: List<Petal>)

    private val throws = listOf(
        makeThrow(BalconyToss.Rose, seed = 427),
        makeThrow(BalconyToss.Blue, seed = 631),
    )

    private val silhouette = Path().apply {
        moveTo(-.55f, .32f)
        cubicTo(-.66f, -.05f, -.35f, -.53f, .06f, -.33f)
        cubicTo(.30f, -.52f, .66f, -.31f, .54f, -.02f)
        cubicTo(.35f, .32f, -.16f, .50f, -.55f, .32f)
        close()
    }

    private val fold = Path().apply {
        moveTo(-.55f, .32f)
        cubicTo(-.05f, .36f, .38f, .03f, .54f, -.02f)
        cubicTo(.35f, .32f, -.16f, .50f, -.55f, .32f)
        close()
    }

    /** Elapsed seconds are relative to the first look up at the balcony. */
    fun draw(scope: DrawScope, elapsed: Double, opacity: Float) {
        if (opacity <= 0f) return
        for (throwing in throws) {
            val toss = throwing.toss
            val sinceFirstThrow = elapsed - toss.releaseTime
            val windup = sinceFirstThrow + .8
            if (windup >= 0.0) {
                val t = (windup % TOSS_PERIOD).toFloat()
                val handful = smoothstep(0f, .32f, t) * (1f - smoothstep(.8f, 1.13f, t))
                if (handful > 0f) {
                    val hand = toss.handAt(toss.angle(elapsed))
                    for (i in 0..2) {
                        scope.withTransform({
                            translate(hand.x + (i - 1) * 2.2f, hand.y - 1.5f)
                            rotate((i - 1) * 38f, Offset.Zero)
                            scale(5.8f, 4.4f, Offset.Zero)
                        }) { drawPath(silhouette, throwing.petals[i].color, opacity * handful) }
                    }
                }
            }
            if (sinceFirstThrow < 0.0) continue
            val sinceRelease = (sinceFirstThrow % TOSS_PERIOD).toFloat()
            for (petal in throwing.petals) {
                val age = sinceRelease - petal.delay
                val progress = age / petal.fallTime
                if (age <= 0f || progress >= 1f) continue

                // Give each petal a small upward toss before the fall takes over.
                val lift = 22f * smoothstep(0f, .12f, age) * (1f - smoothstep(.12f, .65f, age))
                val descent = progress * (1.10f - .10f * progress)
                val settle = smoothstep(.88f, 1f, progress)
                val gust = smoothstep(0f, .65f, age) * (1f - settle)
                val x = lerp(toss.releasePoint.x, petal.landing.x, smoothstep(0f, 1f, progress)) +
                    gust * (petal.drift * sin(age * 1.7f + petal.phase) + 7f * sin(age * 3.2f))
                val y = lerp(toss.releasePoint.y, petal.landing.y, descent) - lift +
                    6f * gust * sin(age * 2.8f + petal.phase)
                val face = cos(age * petal.flutter + petal.phase)
                val angle = 42f * sin(age * 2.6f + petal.phase) * (1f - settle)
                val scale = petal.size * (.55f + .45f * progress)
                val alpha = opacity * smoothstep(0f, .12f, age) * (1f - settle) * (.73f + .27f * abs(face))
                val tint = if (face >= 0f) Color(0xFFF5BBC0) else Color(0xFFC66C80)
                scope.withTransform({
                    translate(x, y)
                    rotate(angle, Offset.Zero)
                    scale(scale, scale * lerp(.18f + .82f * abs(face), .26f, settle), Offset.Zero)
                }) {
                    drawPath(silhouette, petal.color, alpha)
                    drawPath(fold, tint, alpha * .72f)
                }
            }
        }
    }

    private fun makeThrow(toss: BalconyToss, seed: Int): Throw {
        val random = Random(seed)
        val colors = listOf(Color(0xFFD68996), Color(0xFFE3A0A9), Color(0xFFF0B2B9))
        val petals = List(9) { index ->
            Petal(
                delay = index * .038f + random.nextFloat() * .035f,
                fallTime = 7.2f + random.nextFloat() * 1.35f,
                landing = Offset(
                    x = 514f + index * 21f + random.nextFloat() * 24f,
                    y = 1158f + random.nextFloat() * 91f,
                ),
                size = 11f + random.nextFloat() * 10f,
                phase = random.nextFloat() * 6.28f,
                flutter = 4.4f + random.nextFloat() * 3.2f,
                drift = 12f + random.nextFloat() * 27f,
                color = colors[index % colors.size],
            )
        }
        return Throw(toss, petals)
    }
}
