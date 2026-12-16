package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Layout of the eight carriers around the rail. The return passes behind the foremost print. */
internal class ArchiveRail(private val zoom: Float) {
    private val night = archiveBackdrop(false, zoom)
    private val day = archiveBackdrop(true, zoom)
    private val darkRail = archiveTrack(false)
    private val lightRail = archiveTrack(true)
    private val blank = archivePrint()
    private val fogged = archivePrint(fogged = true)
    private val shade = Array(48) { i ->
        val k = i / 47f
        ColorFilter.tint(Color(0.7f + 0.3f * k, 0.63f + 0.37f * k, 0.61f + 0.39f * k), BlendMode.Modulate)
    }
    private val shadow = Brush.radialGradient(
        0f to Color(0xB0000000), 0.55f to Color(0x76000000), 0.82f to Color(0x21000000),
        1f to Color.Transparent, center = Offset.Zero, radius = 1f,
    )
    private val matrix = Matrix()
    private val corners = FloatArray(8)
    private var sx = 1f
    private var sy = 1f
    private var left = 0f
    private var top = 0f
    private var paper = 1f
    private var portrait = 0f
    var switchX = 0f
        private set
    var switchY = 0f
        private set
    val stride get() = min(680f * sx, 1.48f * paper)

    fun fit(width: Float, height: Float) {
        portrait = 1f - smoothstep(0.48f, 1.12f, width / height)
        // Frame the wheel around the centre of the pane. The pull stays within reach.
        val fullWidth = min(width * (1f - portrait * 0.10f), height * 1.55f)
        switchX = (width - fullWidth) * 0.5f + (1284f + 73f * portrait) * fullWidth / STAGE_W
        switchY = 392f * height / STAGE_H
        sx = fullWidth * zoom / STAGE_W
        sy = height * zoom / STAGE_H
        left = (width - STAGE_W * sx) * 0.5f
        top = (height - STAGE_H * sy) * 0.5f
        paper = min(width * 0.57f * zoom, 430f * sy)
    }

    private fun DrawScope.layer(bitmap: ImageBitmap, x: Float, scaleX: Float, scaleY: Float, alpha: Float) {
        if (alpha <= 0f) return
        withTransform({
            translate(x, 0f)
            scale(scaleX, scaleY, Offset.Zero)
        }) { drawImage(bitmap, alpha = alpha, filterQuality = FilterQuality.Low) }
    }

    fun draw(
        scope: DrawScope, state: DarkroomScrollState, pictures: List<MipImage>,
        quads: FloatArray, depths: FloatArray,
    ) = with(scope) {
        val light = smoothstep(0f, 1f, state.whiteness)
        if (light < 1f) layer(night, 0f, size.width / night.width, size.height / night.height, 1f)
        layer(day, 0f, size.width / day.width, size.height / day.height, light)
        withTransform({ translate(0f, top - POST_EXTENSION * sy) }) {
            if (light < 1f) layer(darkRail, left, sx, sy, 1f)
            layer(lightRail, left, sx, sy, light)
        }

        // Front and back of the wheel can cross in projection. Draw the more
        // distant carrier first in every pair, including during a backwards flick.
        val base = floor(state.position).toInt()
        val fraction = state.position - base
        for (pair in 3 downTo 0) {
            for (pass in 0..1) {
                val index = if ((pass == 0) == (fraction > 0.5f)) -pair else pair + 1
                val slot = wrapPrint(base + index, state.slotCount)
                val d = index - fraction
                val picture = pictures[slot % pictures.size]
                drawCarrier(state, slot, d, picture, light)
                corners.copyInto(quads, slot * 8)
                depths[slot] = abs(d)
            }
        }
    }

    // Measured positions along the projected ellipse. Hermite interpolation keeps tangential
    // speed continuous at the sides, where the photos turn edge-on and recede very quickly.
    private fun angle(d: Float): Float {
        val t = abs(d)
        val i = min(3, t.toInt())
        val u = t - i
        val v = 1f - u
        val a = lerp(angles[i], angles[i + 1], u * u * (3f - 2f * u)) +
            u * v * (v * slopes[i] - u * slopes[i + 1])
        return if (d < 0f) -a else a
    }

    private fun DrawScope.drawCarrier(
        state: DarkroomScrollState, slot: Int, d: Float, picture: MipImage, light: Float,
    ) {
        val a = angle(d)
        val z = cos(a)
        val side = sin(a)
        val front = (1f + z) * 0.5f
        val turn = abs(z)
        val x = left + (TRACK_X + TRACK_R * side) * sx
        val bob = state.bob(slot)
        val flare = state.flare(slot)
        val lean = state.lean(slot)
        val scale = 0.30f + 0.70f * front
        // Keep the side prints inside the phone viewport while giving the front print more room.
        val natural = paper * scale * (1f - 0.22f * portrait * smoothstep(0f, 1f, abs(d)))
        val tall = natural / 0.75f * cos(flare)
        val y = top + (500f - 61f * front + 54f * portrait) * sy - natural * bob
        val foreshorten = turn * (1f + 0.54f * (1f - turn))
        val span = natural * foreshorten * lerp(0.74f, 1f, smoothstep(-1f, 0f, z))
        val wide = max(1f, span)
        val skew = side * tall * (if (z > 0f) 0.033f else -0.024f) * smoothstep(0f, 0.18f, turn)
        val upperTilt = skew - wide * lean * 0.5f
        val bottom = -skew * 1.8f - wide * lean * 0.5f
        val drift = tall * (sin(lean) * z + sin(flare) * side * 0.66f)
        val toe = 0.52f * wide
        val head = 0.49f * wide
        // The texture has a 72px transparent strip above 480px of paper for the pegs.
        corners[0] = x - head - drift * 0.15f
        corners[1] = y - tall * 0.15f - upperTilt
        corners[2] = x + head - drift * 0.15f
        corners[3] = y - tall * 0.15f + upperTilt
        corners[4] = x + toe + drift
        corners[5] = y + tall + bottom
        corners[6] = x - toe + drift
        corners[7] = y + tall - bottom

        val floor = top + (991f + 112f * front) * sy
        withTransform({
            translate(x + drift * 0.6f, floor)
            scale(max(wide * 0.8f, natural * 0.3f), (19f + 26f * front) * sy, Offset.Zero)
        }) { drawCircle(shadow, 1f, Offset.Zero, alpha = lerp(0.95f, 0.31f, light) * scale) }

        val rope = max(1f, natural * 0.011f)
        val lineY = y - tall * 0.032f
        val spread = min(0.42f, natural * 0.515f / (TRACK_R * sx))
        val middle = Offset(x, lineY + rope)
        for (sign in -1..1 step 2) {
            val attach = a + sign * spread
            val start = Offset(left + (TRACK_X + TRACK_R * sin(attach)) * sx,
                top + (TRACK_Y - TRACK_RISE * cos(attach)) * sy)
            val direction = if (z < 0f) -sign else sign
            val end = Offset(x + direction * wide * 0.52f, lineY + direction * upperTilt)
            twine(this, start, end, rope)
            twine(this, end, middle, rope)
            drawCircle(Color(0xFF956033), rope * 1.12f, start)
            drawCircle(Color(0xFFFFD798), rope * 0.52f, start - Offset(rope * 0.3f, 0f))
        }

        val pixels = max(wide, natural * 0.56f)
        val image = picture.at(pixels)
        if (!quadMatrix(corners, image.width.toFloat(), image.height.toFloat(), matrix)) return
        val level = (47f * lerp(0.22f + 0.61f * front, 0.82f + 0.18f * front, light)).roundToInt()
        val tint = shade[level.coerceIn(0, shade.lastIndex)]
        val exposure = smoothstep(0.18f, 0.98f, state.developedAt(slot))
        val fog = state.fogAt(slot)
        // Each layer has the same mip sizes and projected corners. Only a sheet in
        // transition needs multiple draws. The pegs keep their colour even when fogged.
        withTransform({ transform(matrix) }) {
            if (fog < 1f) {
                if (exposure < 1f) drawImage(blank.at(pixels), colorFilter = tint, filterQuality = FilterQuality.Low)
                if (exposure > 0f) drawImage(image, alpha = exposure, colorFilter = tint, filterQuality = FilterQuality.Low)
            }
            if (fog > 0f) drawImage(fogged.at(pixels), alpha = fog, colorFilter = tint, filterQuality = FilterQuality.Low)
        }
    }

    fun twine(scope: DrawScope, from: Offset, to: Offset, width: Float) = with(scope) {
        val rim = Offset(-width * 0.18f, -width * 0.18f)
        drawLine(Color(0xFF80502A), from, to, width * 1.18f, StrokeCap.Round)
        drawLine(Color(0xFFE0A458), from, to, width * 0.78f, StrokeCap.Round)
        drawLine(Color(0xFFFFDCA0), from + rim, to + rim, width * 0.27f, StrokeCap.Round)
    }

    private companion object {
        val angles = floatArrayOf(0f, 1.26f, 2.31f, 2.59f, PI.toFloat())
        val slopes = floatArrayOf(1.34f, 1.22f, 0.46f, 0.36f, 0.64f)
    }
}
