package com.example.kmp_odd_scroll.showcase.yeardial

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val Turn = (2 * PI).toFloat()
private val discCenter = Offset(56f, 60f)

private fun circle() = Path().apply { addOval(Rect(discCenter, 56f)) }

// Coordinates are fractions of the source. Clip in badge space so the image can move underneath.
private fun DrawScope.crop(image: ImageBitmap, x: Float, y: Float, span: Float) {
    val zoom = 112f / (image.width * span)
    translate(discCenter.x, discCenter.y) {
        scale(zoom, zoom, Offset.Zero) {
            drawImage(image, Offset(-image.width * x, -image.height * y))
        }
    }
}

internal fun runner(image: ImageBitmap, time: () -> Float): BadgeDrawing {
    val mask = circle()
    val track = Brush.verticalGradient(
        listOf(Color(0x885B3827), Color(0xFFB09883), Color(0xFF695346)), 28f, 60f,
    )
    val shoe = Path().apply {
        moveTo(-6f, -3f)
        lineTo(5f, -4f)
        cubicTo(8f, 0f, 12f, 2f, 20f, 3f)
        cubicTo(25f, 4f, 26f, 8f, 21f, 9f)
        lineTo(-5f, 9f)
        close()
    }
    return {
        val t = time()
        val stride = Turn * (1.7f * t)
        clipPath(mask) {
            crop(image, 0.63f + 0.08f * sin(Turn * t), 0.60f, 0.36f)
            drawRect(track, Offset.Zero, Size(112f, 120f))
            drawLine(Color(0x99432E24), Offset(0f, 53f), Offset(112f, 48f), 3f)
            drawOval(Color(0x990F0A07), Offset(-14f, 94f), Size(140f, 8f))
            val hip = Offset(53f, -15f + 3f * sin(2f * stride))
            leg(hip, stride + PI.toFloat(), Color(0xFF38231F), shoe)
            leg(hip, stride, Color(0xFF644132), shoe)
        }
    }
}

private fun DrawScope.leg(hip: Offset, phase: Float, ink: Color, shoe: Path) {
    // The lower leg trails the thigh, folding back as the foot leaves the track.
    val thigh = 0.26f + 0.77f * cos(phase)
    val shin = -0.61f + 0.96f * cos(phase - 1.1f)
    val knee = hip + Offset(sin(thigh), cos(thigh)) * 54f
    val ankle = knee + Offset(sin(shin), cos(shin)) * 54f
    drawLine(ink, hip, knee, 21f, StrokeCap.Round)
    drawLine(ink, knee, ankle, 13f, StrokeCap.Round)
    drawLine(ink, knee, knee + (ankle - knee) * 0.43f, 16f, StrokeCap.Round)
    drawLine(Color(0x55FFD6A7), knee + Offset(4f, 0f), ankle + Offset(3f, 0f), 2f)
    drawLine(Color.White, ankle + (knee - ankle) * 0.42f, ankle, 13f)
    translate(ankle.x, ankle.y) {
        rotate((-shin * 49f).coerceIn(-9f, 77f), Offset.Zero) {
            drawPath(shoe, Color(0xFFFFF8EE))
            drawLine(Color(0xFF463631), Offset(-6f, 7f), Offset(22f, 7f), 2f)
            drawLine(Color(0xFFA09080), Offset(8f, 0f), Offset(4f, 4f), 2f)
        }
    }
}

internal fun sunglasses(image: ImageBitmap, time: () -> Float): BadgeDrawing {
    val mask = circle()
    val rim = Color(0xFFFFEF98)
    val stroke = Stroke(3f)
    val glass = Brush.verticalGradient(listOf(Color(0xD6B91100), Color(0xEAFF6600)), 45f, 72f)
    val collar = Brush.linearGradient(
        listOf(Color(0xFF319006), Color(0xFF95EC0B), Color(0xFFF9FF85)),
        Offset(25f, 105f), Offset(45f, 73f),
    )
    val lens = Path().apply {
        moveTo(-17f, -8f)
        cubicTo(-13f, -13f, 13f, -13f, 17f, -7f)
        cubicTo(19f, 5f, 11f, 13f, 1f, 13f)
        cubicTo(-11f, 13f, -19f, 5f, -17f, -8f)
        close()
    }
    return {
        val phase = Turn * 0.7f * time()
        clipPath(mask) {
            rotate(4f + 5f * sin(phase), discCenter) {
                val zoom = 1.02f + 0.04f * cos(phase)
                scale(zoom, zoom, discCenter) {
                    crop(image, 0.40f, 0.31f, 0.48f)
                    drawLine(rim, Offset(5f, 42f), Offset(22f, 54f), 5f)
                    drawLine(rim, Offset(53f, 55f), Offset(63f, 55f), 4f)
                    repeat(2) { i ->
                        translate(38f + 40f * i, 59f) {
                            drawPath(lens, glass)
                            drawPath(lens, rim, style = stroke)
                            drawOval(Color(0x82FFE199), Offset(-10f + 3f * sin(phase), -7f), Size(9f, 3f))
                        }
                    }
                }
            }
            rotate(32f, Offset(30f, 108f)) {
                drawOval(collar, Offset(-49f, 88f), Size(160f, 72f))
            }
        }
    }
}

internal fun initials(type: TextMeasurer, image: ImageBitmap, time: () -> Float): BadgeDrawing {
    val mask = circle()
    // One cut every tenth of a second, with accented alternates between the capitals.
    val alphabet = "AÁĂĮĨJĴKĶL" + "ĹĽĻŁMNŃŇŅO" + "ÓŎÔỘÖỌŐØPR" + "ŔŘSŚŠŞŜTŦŤ" + "ŢUÜỤÛÙŰŪŲŮ"
    val letters = alphabet.map { type.lettering(it.toString(), 70f, Color.Black, FontWeight.Black) }
    val spread = floatArrayOf(0f, 3f, 12f, 16f, 18.6f, 18.4f, 8.2f, 3f, 0f, -1.2f, -1.2f, -0.8f, -0.6f, 0f)
    return {
        val t = time()
        translate(left = 68f + spread.displacement(t * 30f - 225f)) {
            clipPath(mask) {
                // Top row, third frame of the darkroom contact sheet.
                crop(image, 0.591f + 0.008f * sin(Turn * t * 0.4f), 0.15f, 0.115f)
            }
        }
        drawCircle(Color.White, 56f, discCenter)
        val label = letters[(t * 10f).toInt() % letters.size]
        val width = label.size.width * 0.5f
        printAt(label, 56f - width / 2f, 85f, width)
    }
}
