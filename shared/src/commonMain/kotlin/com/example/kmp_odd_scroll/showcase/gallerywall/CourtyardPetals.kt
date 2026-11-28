package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
        val paint: PetalPaint,
    )

    private class PetalPaint(shadow: Color, body: Color, light: Color) {
        val front = Brush.linearGradient(
            0f to shadow, .45f to body, .78f to light, 1f to body,
            start = Offset(-.38f, .26f), end = Offset(.42f, -.30f),
        )
        val back = Brush.linearGradient(
            0f to body, .55f to shadow, 1f to body,
            start = Offset(-.38f, .26f), end = Offset(.42f, -.30f),
        )
        val dryStroke = light
    }

    private class Throw(val toss: BalconyToss, val petals: List<Petal>) {
        val flight = CourtyardProjection.flight(toss.releasePoint.y)
    }

    // Rose and ochre tones from the sleeve, carpet motifs and petals on the painted floor.
    private val paints = listOf(
        PetalPaint(Color(0xFF6D3227), Color(0xFFA95746), Color(0xFFCD9273)),
        PetalPaint(Color(0xFF773A31), Color(0xFFB5705D), Color(0xFFD6A187)),
        PetalPaint(Color(0xFF844932), Color(0xFFC28366), Color(0xFFDDB291)),
    )

    private val throws = listOf(
        makeThrow(BalconyToss.Rose, seed = 427),
        makeThrow(BalconyToss.Blue, seed = 631),
    )

    private val silhouette = Path().apply {
        moveTo(-.48f, .29f)
        cubicTo(-.49f, .14f, -.38f, -.02f, -.29f, -.16f)
        cubicTo(-.14f, -.35f, .04f, -.40f, .18f, -.34f)
        cubicTo(.23f, -.41f, .38f, -.37f, .44f, -.31f)
        cubicTo(.56f, -.22f, .42f, -.01f, .31f, .07f)
        cubicTo(.17f, .18f, .06f, .22f, -.08f, .24f)
        cubicTo(-.24f, .25f, -.39f, .32f, -.48f, .29f)
        close()
    }

    private val dryStroke = Path().apply {
        moveTo(-.21f, .06f)
        cubicTo(-.08f, -.10f, .17f, -.28f, .37f, -.25f)
        cubicTo(.24f, -.22f, .17f, -.13f, .07f, -.11f)
        cubicTo(-.02f, -.06f, -.12f, .02f, -.21f, .06f)
        close()
        moveTo(.04f, -.04f)
        quadraticTo(.12f, -.10f, .20f, -.12f)
        quadraticTo(.16f, -.07f, .04f, -.04f)
        close()
    }

    /** Elapsed seconds are relative to the first look up at the balcony. */
    fun draw(scope: DrawScope, camera: PaintedRoomCamera, gallery: PaintedPlane, elapsed: Double, opacity: Float) {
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
                            transform(gallery.matrix)
                            translate(hand.x + (i - 1) * 2.2f, hand.y - 1.5f)
                            rotate((i - 1) * 38f, Offset.Zero)
                            scale(5.8f, 4.4f, Offset.Zero)
                        }) { drawPetal(throwing.petals[i].paint, face = 1f, alpha = opacity * handful) }
                    }
                }
            }
            if (sinceFirstThrow < 0.0) continue
            val sinceRelease = (sinceFirstThrow % TOSS_PERIOD).toFloat()
            throwing.flight.project(camera)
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
                val scale = petal.size * (.38f + .62f * progress)
                val alpha = opacity * smoothstep(0f, .12f, age) * (1f - settle) * (.73f + .27f * abs(face))
                scope.withTransform({
                    transform(throwing.flight.matrix)
                    translate(x, y)
                    rotate(angle, Offset.Zero)
                    scale(scale, scale * lerp(.18f + .82f * abs(face), .26f, settle), Offset.Zero)
                }) { drawPetal(petal.paint, face, alpha) }
            }
        }
    }

    private fun DrawScope.drawPetal(paint: PetalPaint, face: Float, alpha: Float) {
        drawPath(silhouette, if (face >= 0f) paint.front else paint.back, alpha)
        if (face > 0f) drawPath(dryStroke, paint.dryStroke, alpha * face * .35f)
    }

    private fun makeThrow(toss: BalconyToss, seed: Int): Throw {
        val random = Random(seed)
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
                paint = paints[index % paints.size],
            )
        }
        return Throw(toss, petals)
    }
}
