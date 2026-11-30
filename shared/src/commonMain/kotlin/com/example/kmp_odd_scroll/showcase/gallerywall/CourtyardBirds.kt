package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal class CourtyardBirds {
    companion object {
        // Includes the wings at full extension in the fountain study's pixel coordinates.
        val bounds = Rect(114f, -138f, 854f, 236f)
    }

    private data class Flight(
        val center: Offset,
        val radius: Offset,
        val crownClearance: Float,
        val period: Double,
        val phase: Double,
        val direction: Double,
        val size: Float,
    )

    // The wider circuit rises over the central jet. The other stays beside the upper basin.
    private val flights = listOf(
        Flight(Offset(410f, 118f), Offset(270f, 32f), 196f, 8.4, .075, 1.0, 1f),
        Flight(Offset(712f, 96f), Offset(108f, 67f), 26f, 6.7, .77, -1.0, .87f),
    )
    private val wingPaint = Brush.linearGradient(
        colors = listOf(Color(0xFF675648), Color(0xFF38383B), Color(0xFF302D30)),
        start = Offset(1f, 0f),
        end = Offset(-9f, -13f),
    )
    private val bodyPaint = Brush.verticalGradient(
        colors = listOf(Color(0xFF343139), Color(0xFF49434A), Color(0xFF9C8265)),
        startY = -3f,
        endY = 3f,
    )
    private val body = Path().apply {
        moveTo(12f, -.1f)
        lineTo(8.8f, .6f)
        cubicTo(7.7f, 2.7f, 3.2f, 3.6f, -3.4f, 1.4f)
        lineTo(-14f, 3.7f)
        lineTo(-9.9f, .3f)
        lineTo(-15f, -1.8f)
        cubicTo(-6.2f, -.3f, -3.2f, -3.1f, 2.9f, -2.5f)
        cubicTo(5.3f, -4.1f, 8f, -3.3f, 9.4f, -1.2f)
        close()
    }
    private val wing = Path().apply {
        moveTo(2.8f, .5f)
        cubicTo(3.4f, -3.7f, .1f, -10.3f, -3.9f, -13.1f)
        quadraticTo(-6.5f, -15.3f, -10.9f, -16f)
        cubicTo(-7.1f, -12f, -6.2f, -8.4f, -5.6f, -5.6f)
        lineTo(-7.0f, -6.5f)
        quadraticTo(-5.8f, -3.6f, -3.4f, -.4f)
        quadraticTo(-.5f, 1.3f, 2.8f, .5f)
        close()
    }
    private val shoulder = Path().apply {
        moveTo(2f, -.6f)
        quadraticTo(1.2f, -6.2f, -3.8f, -10.8f)
        quadraticTo(-1.3f, -5.7f, .2f, -.9f)
        close()
    }

    fun draw(scope: DrawScope, seconds: Double) {
        for (flight in flights) {
            val turn = 2.0 * PI * ((seconds % flight.period) / flight.period * flight.direction + flight.phase)
            val across = cos(turn).toFloat()
            val rise = sin(turn).toFloat()
            val x = flight.center.x + flight.radius.x * across
            val y = flight.center.y + flight.radius.y * rise - flight.crownClearance * rise * rise
            val dx = -flight.radius.x * rise
            val dy = (flight.radius.y - 2f * flight.crownClearance * rise) * across
            val heading = (atan2(.82 * dy * flight.direction, dx * flight.direction) * 180.0 / PI).toFloat()
            val bank = across

            // Alternating bouts of quick wingbeats and level glides, with a soft transition.
            val flapping = ((cos(turn - .6) + .15) * 2.2).toFloat().coerceIn(0f, 1f)
            val beat = sin(2.0 * PI * (seconds * 4.4 + flight.phase)).toFloat()
            val stroke = .47f + .74f * beat * flapping
            val scale = flight.size * (1f + .06f * rise)
            // Roll through the turn so the breast faces down on both crossings.
            val roll = (-rise * flight.direction.toFloat() * 4f).coerceIn(-1f, 1f)
            scope.withTransform({
                translate(x, y)
                rotate(heading, Offset.Zero)
                scale(scale, scale * roll, Offset.Zero)
            }) {
                withTransform({
                    translate(1.7f, -.5f)
                    scale(.78f, -.35f - .20f * bank - .36f * beat * flapping, Offset.Zero)
                }) {
                    drawPath(wing, Color(0xFF51454A), alpha = .83f)
                }
                drawPath(body, bodyPaint, alpha = .97f)
                withTransform({ scale(1f, stroke + .14f * bank, Offset.Zero) }) {
                    drawPath(wing, wingPaint, alpha = .96f)
                    drawPath(shoulder, Color(0xFFC0A27C), alpha = .38f)
                }
            }
        }
    }
}
