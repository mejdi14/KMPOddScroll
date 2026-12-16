package io.github.mejdi14.oddscroll.darkroom

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fixed-camera studio. The room and the circular rail stay still as the spokes and prints turn. */
internal class Studio(private val room: ImageBitmap) {
    // At hub depth, in screen pixels. Perspective is the radius divided by camera distance.
    var radius = 0f
        private set
    var perspective = 0f
        private set
    var rise = 0f
        private set
    var hubY = 0f
        private set
    var unit = 0f
        private set

    private var centre = 0f
    private var scale = 1f
    private val rear = Path()
    private val front = Path()
    private lateinit var rim: Brush
    private lateinit var hub: Brush
    private lateinit var rearStroke: Stroke
    private lateinit var frontStroke: Stroke
    private lateinit var highlight: Stroke
    private var light = -1f
    private var shadow = Color.Black
    private var metal = Color.Black
    private var glint = Color.White

    // The registration marks on a blank sheet disappear as the image comes up.
    val marks = paint(320, 400) {
        val ink = Color(0x94470400)
        for (x in 19..301 step 282) for (y in 21..379 step 358) {
            val corner = Offset(x.toFloat(), y.toFloat())
            drawLine(ink, corner, corner + Offset(if (x < 160) 18f else -18f, 0f), 1.6f)
            drawLine(ink, corner, corner + Offset(0f, if (y < 200) 18f else -18f), 1.6f)
        }
    }.finished()

    // A tall viewport needs both the overhead lamp and a wider view of the bench at the foot.
    // Blend those crops once, at resource resolution. The moving wheel needs one backdrop draw.
    private val tall by lazy {
        val bench = paint(480, 1024) {
            drawImage(room, dstOffset = IntOffset(-60, 323),
                dstSize = IntSize(600, 701), filterQuality = FilterQuality.Medium)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 580f, 812f),
                blendMode = BlendMode.DstIn)
        }
        paint(480, 1024) {
            drawImage(room, dstOffset = IntOffset(-278, 0),
                dstSize = IntSize(1036, 1024), filterQuality = FilterQuality.Medium)
            drawImage(bench)
        }.finished()
    }

    private val inspection = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        0.48f, 1.58f, 0.16f, 0f, 0f,
        0.45f, 1.48f, 0.15f, 0f, 0f,
        0.40f, 1.33f, 0.13f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )))

    // Keep filters for the two resting light levels. Only the brief transition needs new ones.
    private val red = arrayOfNulls<ColorFilter>(128)
    private val white = arrayOfNulls<ColorFilter>(128)

    fun shade(facing: Float, fog: Float): ColorFilter {
        val near = max(0f, (facing + 0.15f) / 1.15f)
        val brightness = (0.17f + 0.83f * near * near * near * near) * (1f - 0.89f * fog)
        val cache = when (light) {
            0f -> red
            1f -> white
            else -> null
        }
        val index = (brightness * 127f).roundToInt().coerceIn(0, 127)
        cache?.get(index)?.let { return it }
        val k = index / 127f
        val color = Color(k, k * lerp(0.38f, 1f, light), k * lerp(0.32f, 1f, light))
        return ColorFilter.tint(color, BlendMode.Modulate).also { cache?.set(index, it) }
    }

    fun fit(width: Float, height: Float, count: Int) {
        centre = width / 2f
        val portrait = 1f - smoothstep(0.48f, 1.28f, width / height)
        val print = min(width * 0.567f, height * 0.341f)
        scale = print / 307f
        perspective = lerp(0.41f, 0.32f, portrait)
        unit = print * (1f - perspective)
        radius = max(print * 1.44f, min(width * 0.436f, height * 0.64f)) * (count / 12f)
        hubY = height * lerp(0.228f, 0.255f, portrait)
        rise = height * lerp(0.043f, 0.062f, portrait)
        val tangent = acos(perspective)
        arc(rear, tangent, 2f * PI.toFloat() - tangent)
        arc(front, -tangent, tangent)
        rearStroke = Stroke(4f * scale)
        frontStroke = Stroke(12f * scale)
        highlight = Stroke(2.2f * scale)
        light = -1f
    }

    private fun point(a: Float): Offset {
        val z = cos(a)
        val mag = 1f / (1f - perspective * z)
        return Offset(centre + radius * sin(a) * mag, hubY + rise * z * mag)
    }

    private fun arc(path: Path, start: Float, end: Float) {
        path.rewind()
        for (i in 0..144) {
            val at = point(lerp(start, end, i / 144f))
            if (i == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
        }
    }

    private fun lighting(white: Float) {
        if (light == white) return
        light = white
        shadow = lerp(Color(0xFF1C0302), Color(0xFF251D14), white)
        metal = lerp(Color(0xFF933229), Color(0xFF927A57), white)
        glint = lerp(Color(0xFFFF9376), Color(0xFFFCE5B5), white)
        rim = Brush.horizontalGradient(listOf(shadow, metal, shadow, metal, glint, metal, shadow, metal, shadow))
        hub = Brush.horizontalGradient(listOf(shadow, metal, glint, metal, shadow),
            centre - 30f * scale, centre + 30f * scale)
    }

    fun drawRoom(scope: DrawScope, white: Float) = with(scope) {
        lighting(white)
        val picture = if (size.width < size.height * 0.76f) tall else room
        val target = IntSize(size.width.roundToInt(), size.height.roundToInt())
        if (white < 1f) drawImage(picture, dstSize = target, filterQuality = FilterQuality.Low)
        if (white > 0f) drawImage(picture, dstSize = target, colorFilter = inspection, alpha = white,
            filterQuality = FilterQuality.Low)
        for (side in -1..1 step 2) {
            val bottom = point(1.04f * side)
            val top = Offset(centre + (bottom.x - centre) * 0.7f, 0f)
            drawLine(shadow, top, bottom, 2.5f * scale)
            drawLine(metal, top, bottom, 1f * scale)
        }
    }

    /** A few fine lines avoid rebuilding a triangle mesh for every spoke on every frame. */
    fun drawWheel(scope: DrawScope, near: Boolean, position: Float, count: Int) = with(scope) {
        val middle = Offset(centre, hubY - 8f * scale)
        val step = 2f * PI.toFloat() / count
        for (i in 0 until count) {
            val angle = (i + 0.5f - position % count) * step
            val depth = cos(angle)
            if ((depth > perspective) != near) continue
            val end = point(angle)
            val stroke = scale * 2.7f / (1f - perspective * depth)
            drawLine(shadow, middle, end, stroke + scale)
            val offset = Offset(0f, -stroke * 0.28f)
            drawLine(metal, middle + offset, end + offset, max(0.8f, stroke * 0.5f))
        }
        if (near) {
            val top = size.height * 0.163f
            drawRect(shadow, Offset(centre - 6f * scale, top), Size(12f * scale, middle.y - top))
            drawRect(hub, middle - Offset(29f, 11f) * scale, Size(58f, 22f) * scale)
            drawRect(metal, middle + Offset(-21f, 10f) * scale, Size(42f, 5f) * scale)
        }
        val path = if (near) front else rear
        val stroke = if (near) frontStroke else rearStroke
        drawPath(path, shadow, style = stroke)
        withTransform({ translate(0f, -stroke.width * 0.34f) }) {
            drawPath(path, rim, style = highlight)
        }
    }

    fun thread(scope: DrawScope, xs: FloatArray, ys: FloatArray, half: FloatArray, near: Boolean) = with(scope) {
        for (i in 1..3) {
            val a = Offset(xs[i - 1], ys[i - 1])
            val b = Offset(xs[i], ys[i])
            val width = max(1f, (half[i] + half[i - 1]) * 0.55f)
            drawLine(if (near) metal else shadow, a, b, width)
            if (near) drawLine(glint, a, b, width * 0.3f)
        }
    }
}
