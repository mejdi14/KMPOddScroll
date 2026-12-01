package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

internal class CourtyardBirds(private val eye: Offset, private val focal: Float) {
    companion object {
        // Both circuits, including the near pass with the wings fully spread, in study pixels.
        val bounds = Rect(82f, -174f, 818f, 136f)
    }

    private val birds = arrayOf(
        Swallow(Offset(442f, 0f), Offset(294f, 213f), lapSeconds = 6.8, phase = .07, beatsPerSecond = 5.3),
        Swallow(Offset(486f, -54f), Offset(223f, 171f), lapSeconds = -5.7, phase = .70, beatsPerSecond = 4.8),
    )

    fun draw(scope: DrawScope, seconds: Double) {
        for (bird in birds) bird.pose(seconds, eye, focal)
        val nearer = if (birds[0].depth > birds[1].depth) 0 else 1
        birds[1 - nearer].draw(scope)
        birds[nearer].draw(scope)
    }
}

private const val TAU = 2.0 * PI
private val mantle = Color(0xFF394651)
private val primaries = Color(0xFF353C44)
private val wingLining = Color(0xFF776F64)
private val bill = Color(0xFF302F2D)
private val bodyPaint = Brush.verticalGradient(
    0f to Color(0xFF52606A), .40f to mantle, .59f to Color(0xFF625C58),
    .76f to Color(0xFFBEAA8C), 1f to Color(0xFF998168), startY = -2.9f, endY = 2.9f,
)
private val headPaint = Brush.verticalGradient(
    0f to mantle, .54f to Color(0xFF303940), .76f to Color(0xFF98654B),
    1f to Color(0xFF795847), startY = -2.3f, endY = 2.3f,
)

private class Swallow(
    val center: Offset, val radius: Offset, val lapSeconds: Double, val phase: Double, val beatsPerSecond: Double,
) {
    private val path = Path()
    var depth = 0f
        private set
    private var position = Offset.Zero
    private var scale = 1f
    private var forward = Offset.Zero
    private var right = Offset.Zero
    private var up = Offset.Zero
    private var shoulderAngle = 0f
    private var wristAngle = 0f
    private var fold = 0f
    private var tailSpread = 0f

    fun pose(seconds: Double, eye: Offset, focal: Float) {
        val turn = TAU * (seconds / lapSeconds + phase)
        val across = cos(turn).toFloat()
        val around = sin(turn).toFloat()
        val climb = turn + phase
        val swoop = 2.0 * turn - .7
        val drift = .73 * seconds + phase * TAU
        val x = center.x + radius.x * across
        val y = center.y + (41.0 * sin(climb) + 17.0 * sin(swoop) + 9.0 * sin(drift)).toFloat()
        depth = radius.y * around
        scale = focal / (focal - depth)
        position = eye + (Offset(x, y) - eye) * scale

        // Derive pitch and yaw from the same curve as position, including the slow change in altitude.
        val angularSpeed = (TAU / lapSeconds).toFloat()
        val vx = -radius.x * around * angularSpeed
        val vz = radius.y * across * angularSpeed
        val lift = -(41.0 * cos(climb) + 34.0 * cos(swoop)).toFloat() * angularSpeed -
            (9.0 * .73 * cos(drift)).toFloat()
        val speed = hypot(vx, vz)
        val headingX = vx / speed
        val headingZ = vz / speed
        val pitch = atan2(lift, speed)
        val bank = (.20f + .46f * across * across) * if (lapSeconds > 0) 1f else -1f

        // Local axes projected onto the fountain study. A wing pointing at the eye foreshortens naturally.
        val depthAxis = (position - eye) / focal
        fun project(x: Float, height: Float, z: Float) = Offset(x, -height) + depthAxis * z
        forward = project(headingX * cos(pitch), sin(pitch), headingZ * cos(pitch))
        val levelRight = project(-headingZ, 0f, headingX)
        val levelUp = project(-headingX * sin(pitch), cos(pitch), -headingZ * sin(pitch))
        right = levelRight * cos(bank) - levelUp * sin(bank)
        up = levelUp * cos(bank) + levelRight * sin(bank)

        // Short volleys of strokes last longer on a climb. On recovery the wrist folds and the tips trail.
        val bout = sin(seconds * (2.9 + phase) + phase * TAU).toFloat() + 1.6f * sin(pitch)
        val effort = smoothstep(-.30f, .52f, bout)
        val beat = TAU * (seconds * beatsPerSecond + phase) + .27 * sin(drift)
        shoulderAngle = .10f + effort * (.13f + .97f * sin(beat).toFloat())
        val tipStroke = sin(beat - .78).toFloat()
        wristAngle = .04f + effort * (.06f + .91f * tipStroke)
        fold = effort * (.5f + .5f * cos(beat).toFloat())
        tailSpread = 3.2f + 2.0f * across * across + .6f * fold
        position += Offset(0f, .70f * scale * effort * tipStroke)
    }

    fun draw(scope: DrawScope) = scope.withTransform({
        translate(position.x, position.y)
        scale(scale, scale, Offset.Zero)
    }) {
        val nearWing = if (cross(forward, up) < 0f) 1f else -1f
        drawWing(-nearWing)
        drawTail()
        // As the bird turns away the shoulders gradually hide the throat.
        val face = smoothstep(-.85f, -.35f, cross(right, up))
        if (face < 1f) drawHead()
        drawPlumage(-forward * .7f, 8.8f, 2.9f, bodyPaint)
        if (face > 0f) drawHead(face)
        drawWing(nearWing)
    }

    private fun DrawScope.drawWing(side: Float) {
        val outward = right * side
        val arm = outward * cos(shoulderAngle) + up * sin(shoulderAngle)
        val hand = outward * cos(wristAngle) + up * sin(wristAngle)
        val root = forward * .9f + outward * 1.45f + up * .65f
        val wrist = root + arm * 10.4f + forward * (2.9f - 3.4f * fold)
        val tip = wrist + hand * (14.2f - 2.7f * fold) - forward * (6.6f + 5.1f * fold)
        val elbow = root + arm * 5.3f - forward * 5.4f - up * .65f
        val leading = root + forward * 2.7f
        val knuckle = wrist + hand * 1.6f + up * .85f

        path.rewind()
        path.move(leading)
        path.quad(wrist + forward * 2.4f + up * 1.25f, knuckle)
        path.quad(wrist + (tip - wrist) * .63f + forward * 1.8f + up * .7f, tip)
        path.quad(wrist + (tip - wrist) * .43f - forward * 3.1f - up * .45f, wrist - forward * 3.7f)
        path.quad(elbow - forward * 1.5f, root - forward * 4.6f)
        path.close()
        drawPath(path, primaries)

        // The coverts catch the light as the wing turns, leaving the pointed flight feathers dark.
        path.rewind()
        path.move(leading)
        path.quad(wrist + forward * 1.9f + up * 1.1f, wrist + (tip - wrist) * .34f + up * .5f)
        path.quad(wrist - forward * 1.9f, elbow)
        path.quad(root - forward * 3.2f, leading)
        path.close()
        val upperSurface = smoothstep(-.48f, .48f, side * cross(forward, arm))
        drawPath(path, lerp(wingLining, mantle, upperSurface))
    }

    private fun DrawScope.drawTail() {
        val rump = forward * -5.5f + up * .4f
        val tip = rump - forward * 12.6f + up * .95f
        val fan = right * tailSpread
        path.rewind()
        path.move(rump + right * 1.6f)
        path.quad(tip + forward * 4.4f + fan * .73f, tip + fan)
        path.quad(tip + forward * 4.8f + fan * .36f - up * .8f, tip + forward * 5.8f - up * 1.15f)
        path.quad(tip + forward * 4.8f - fan * .36f - up * .8f, tip - fan)
        path.quad(tip + forward * 4.4f - fan * .73f, rump - right * 1.6f)
        path.close()
        drawPath(path, primaries)
    }

    private fun DrawScope.drawHead(alpha: Float = 1f) {
        val head = forward * 6.2f + up * .8f
        val beak = head + forward * 2.8f
        path.rewind()
        path.move(beak + up * .65f)
        path.line(beak + right * .9f)
        path.line(beak + forward * 2.4f - up * .18f)
        path.line(beak - up * .55f)
        path.line(beak - right * .9f)
        path.close()
        drawPath(path, bill, alpha)
        drawPlumage(head, 3.2f, 2.3f, headPaint, alpha)
    }

    // Keep the chest round when seen head-on, with a tapered rump in profile.
    private fun DrawScope.drawPlumage(center: Offset, length: Float, radius: Float, paint: Brush, alpha: Float = 1f) {
        val reach = forward.getDistance()
        val axis = if (reach > .0001f) forward / reach else Offset(1f, 0f)
        val along = axis * sqrt(radius * radius + (length * length - radius * radius) * reach * reach)
        val across = Offset(-axis.y, axis.x) * radius
        val taper = .55f - .28f * reach
        path.rewind()
        path.move(along)
        path.curve(along + across * .55f, across + along * .55f, across)
        path.curve(across - along * .54f, -along + across * taper, -along)
        path.curve(-along - across * taper, -across - along * .54f, -across)
        path.curve(-across + along * .55f, along - across * .55f, along)
        path.close()
        translate(center.x, center.y) {
            drawPath(path, paint, alpha)
        }
    }
}

private fun cross(a: Offset, b: Offset) = a.x * b.y - a.y * b.x
private fun Path.move(p: Offset) = moveTo(p.x, p.y)
private fun Path.line(p: Offset) = lineTo(p.x, p.y)
private fun Path.quad(control: Offset, end: Offset) = quadraticTo(control.x, control.y, end.x, end.y)
private fun Path.curve(a: Offset, b: Offset, end: Offset) = cubicTo(a.x, a.y, b.x, b.y, end.x, end.y)
