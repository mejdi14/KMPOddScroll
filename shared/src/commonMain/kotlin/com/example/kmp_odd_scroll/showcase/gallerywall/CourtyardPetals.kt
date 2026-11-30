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
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

internal class CourtyardPetals {
    private data class Petal(
        val slipTime: Float,
        val handfulOffset: Offset,
        val heldAngle: Float,
        val releaseAngle: Float,
        val origin: Offset,
        val releaseVelocity: Offset,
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
        val lastArrival = petals.maxOf { it.slipTime + it.fallTime }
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
    fun draw(scope: DrawScope, gallery: PaintedPlane, elapsed: Double, opacity: Float, handShift: Offset) {
        if (opacity <= 0f) return
        for (throwing in throws) {
            val toss = throwing.toss
            val sinceFirstWindup = elapsed - toss.releaseTime + TOSS_WINDUP
            if (sinceFirstWindup < 0.0) continue
            val time = toss.timeFromRelease(elapsed)
            // The previous throw can still be settling during this windup.
            val previousTime = time + TOSS_PERIOD.toFloat()
            if (sinceFirstWindup >= TOSS_PERIOD && previousTime < throwing.lastArrival) {
                for (petal in throwing.petals) {
                    drawReleasedPetal(scope, gallery, petal, previousTime - petal.slipTime, opacity, handShift)
                }
            }

            val pose = if (time < throwing.petals.last().slipTime) toss.pose(time) else null
            val heldAlpha = opacity * smoothstep(-TOSS_WINDUP.toFloat(), -.62f, time)
            for (petal in throwing.petals) {
                if (time < petal.slipTime) {
                    val slot = toss.handPoint(petal.handfulOffset, pose) + handShift
                    if (heldAlpha > 0f && gallery.inFront(slot)) {
                        scope.withTransform({
                            transform(gallery.matrix)
                            translate(slot.x, slot.y)
                            rotate(petal.heldAngle + (pose?.handDegrees ?: 0f), Offset.Zero)
                            scale(5.8f, 4.4f, Offset.Zero)
                        }) { drawPetal(petal.paint, face = 1f, alpha = heldAlpha) }
                    }
                } else {
                    drawReleasedPetal(scope, gallery, petal, time - petal.slipTime, opacity, handShift)
                }
            }
        }
    }

    private fun drawReleasedPetal(
        scope: DrawScope,
        gallery: PaintedPlane,
        petal: Petal,
        age: Float,
        opacity: Float,
        handShift: Offset,
    ) {
        val progress = age / petal.fallTime
        if (progress >= 1f) return

        // Drag dissipates the impulse from the wrist. The fall approaches a steady speed.
        val dragTime = .36f
        val launchTravel = dragTime * (1f - exp(-age / dragTime))
        val descent = (age - launchTravel) / (petal.fallTime - dragTime)
        val settle = smoothstep(.88f, 1f, progress)
        val gust = smoothstep(0f, .65f, age) * (1f - settle)
        val origin = petal.origin + handShift + petal.releaseVelocity * launchTravel
        val x = lerp(origin.x, petal.landing.x, smoothstep(0f, 1f, progress)) +
            gust * (petal.drift * sin(age * 1.7f + petal.phase) + 7f * sin(age * 3.2f))
        val y = lerp(origin.y, petal.landing.y, descent) + 6f * gust * sin(age * 2.8f + petal.phase)
        if (!gallery.inFront(Offset(x, y))) return

        val rollIn = smoothstep(0f, .22f, age)
        val face = lerp(1f, cos(age * petal.flutter + petal.phase), rollIn)
        val angle = lerp(petal.releaseAngle, 42f * sin(age * 2.6f + petal.phase), rollIn) * (1f - settle)
        val scale = lerp(5.8f, petal.size * (.38f + .62f * progress), rollIn)
        val thickness = lerp(4.4f / 5.8f, .18f + .82f * abs(face), rollIn)
        val alpha = opacity * (1f - settle) * (.73f + .27f * abs(face))
        scope.withTransform({
            transform(gallery.matrix)
            translate(x, y)
            rotate(angle, Offset.Zero)
            scale(scale, scale * lerp(thickness, .26f, settle), Offset.Zero)
        }) { drawPetal(petal.paint, face, alpha) }
    }

    private fun DrawScope.drawPetal(paint: PetalPaint, face: Float, alpha: Float) {
        drawPath(silhouette, if (face >= 0f) paint.front else paint.back, alpha)
        if (face > 0f) drawPath(dryStroke, paint.dryStroke, alpha * face * .35f)
    }

    private fun makeThrow(toss: BalconyToss, seed: Int): Throw {
        val random = Random(seed)
        val petals = List(9) { index ->
            val slipTime = -.05f + index * .016f + random.nextFloat() * .012f
            val column = index % 3 - 1
            val row = index / 3
            val slot = Offset(toss.direction * (column * 8f - row * 2f), -2f - row * 4f)
            val heldAngle = column * 38f + (row - 1) * 12f
            val releasePose = toss.pose(slipTime)
            val sampleStep = .002f
            val releaseVelocity = (toss.handPoint(slot, toss.pose(slipTime + sampleStep)) -
                toss.handPoint(slot, toss.pose(slipTime - sampleStep))) / (2f * sampleStep)
            Petal(
                slipTime = slipTime,
                handfulOffset = slot,
                heldAngle = heldAngle,
                releaseAngle = heldAngle + (releasePose?.handDegrees ?: 0f),
                origin = toss.handPoint(slot, releasePose),
                releaseVelocity = releaseVelocity,
                fallTime = 7.2f + random.nextFloat() * 1.35f,
                landing = Offset(
                    x = 265f + index * 28f + random.nextFloat() * 18f,
                    y = 1060f + random.nextFloat() * 39f,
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
