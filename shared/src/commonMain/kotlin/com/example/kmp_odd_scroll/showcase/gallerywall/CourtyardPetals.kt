package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

internal class CourtyardPetals(private val atlas: ImageBitmap) {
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
        val sprite: IntOffset,
    )

    private class Throw(val toss: BalconyToss, val petals: List<Petal>) {
        val lastArrival = petals.maxOf { it.slipTime + it.fallTime }
    }

    // Three shades down the sheet, three silhouettes across. Cycle shades first.
    private val cell = atlas.width / 3
    private val cellSize = IntSize(cell, cell)
    private val topLeft = IntOffset(-cell / 2, -cell / 2)

    private val throws = listOf(
        makeThrow(BalconyToss.Rose, seed = 427),
        makeThrow(BalconyToss.Blue, seed = 631),
    )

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

            val pose = toss.petalPose(time)
            // Replenish the basket during the approach, well before contact.
            val heldAlpha = opacity * smoothstep(-TOSS_WINDUP.toFloat(), -2.15f, time)
            for (petal in throwing.petals) {
                if (time < petal.slipTime) {
                    val slot = toss.handPoint(petal.handfulOffset, pose) + handShift
                    if (heldAlpha > 0f && gallery.inFront(slot)) {
                        scope.withTransform({
                            transform(gallery.matrix)
                            translate(slot.x, slot.y)
                            rotate(petal.heldAngle + pose.handDegrees, Offset.Zero)
                            scale(5.8f, 4.4f, Offset.Zero)
                        }) { drawPetal(petal, face = 1f, alpha = heldAlpha) }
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
        }) { drawPetal(petal, face, alpha) }
    }

    private fun DrawScope.drawPetal(petal: Petal, face: Float, alpha: Float) {
        // Flip the painted lip as the petal turns edge-on.
        val scale = 1f / cell
        withTransform({ scale(scale, if (face < 0f) -scale else scale, Offset.Zero) }) {
            drawImage(atlas, petal.sprite, cellSize, topLeft, cellSize, alpha = alpha, filterQuality = FilterQuality.Medium)
        }
    }

    private fun makeThrow(toss: BalconyToss, seed: Int): Throw {
        val random = Random(seed)
        val petals = List(9) { index ->
            val sprinkle = toss == BalconyToss.Blue
            val spacing = if (sprinkle) .044f else .019f
            val slipTime = -.065f + index * spacing + random.nextFloat() * .016f
            val column = index % 3 - 1
            val row = index / 3
            val slot = Offset(toss.direction * (column * 8f - row * 2f), -2f - row * 4f)
            val heldAngle = column * 38f + (row - 1) * 12f
            val releasePose = toss.pose(slipTime)
            val sampleStep = .002f
            val releaseVelocity = (toss.handPoint(slot, toss.pose(slipTime + sampleStep)) -
                toss.handPoint(slot, toss.pose(slipTime - sampleStep))) / (2f * sampleStep)
            val fan = random.nextFloat()
            val impulse = if (sprinkle) Offset(-12f - 52f * fan, 16f) else
                Offset(42f + 135f * fan, -35f - random.nextFloat() * 105f)
            Petal(
                slipTime = slipTime,
                handfulOffset = slot,
                heldAngle = heldAngle,
                releaseAngle = heldAngle + releasePose.handDegrees,
                origin = toss.handPoint(slot, releasePose),
                releaseVelocity = releaseVelocity + impulse,
                fallTime = 7.2f + random.nextFloat() * 1.35f,
                landing = Offset(
                    x = 265f + index * 28f + random.nextFloat() * 18f,
                    y = 1060f + random.nextFloat() * 39f,
                ),
                size = 11f + random.nextFloat() * 10f,
                phase = random.nextFloat() * 6.28f,
                flutter = 4.4f + random.nextFloat() * 3.2f,
                drift = 12f + random.nextFloat() * 27f,
                sprite = IntOffset(index / 3 % 3 * cell, index % 3 * cell),
            )
        }
        return Throw(toss, petals)
    }
}
