package com.example.kmp_odd_scroll.showcase.yeardial

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.midnight_roll
import kmpoddscroll.shared.generated.resources.movie_wings
import kmpoddscroll.shared.generated.resources.wide_falls
import org.jetbrains.compose.resources.imageResource
import kotlin.math.PI
import kotlin.math.sin

internal typealias BadgeDrawing = DrawScope.() -> Unit

/** January is zero. Only the artwork moves here, the dial positions and turns the whole box. */
@Composable
internal fun YearDialBadge(month: Int, elapsedSeconds: () -> Float, modifier: Modifier = Modifier) {
    val clock = rememberUpdatedState(elapsedSeconds)
    val type = rememberTextMeasurer()
    val image = when (month) {
        3 -> imageResource(Res.drawable.wide_falls)
        7 -> imageResource(Res.drawable.movie_wings)
        10 -> imageResource(Res.drawable.midnight_roll)
        else -> null
    }
    val drawBadge: BadgeDrawing = remember(month, type, image) {
        // Keep the paths and type in design units even when the dial resizes.
        val time = { clock.value().mod(10f) }
        when (month) {
            0 -> free(type)
            1 -> { -> smile() }
            2 -> discs(type, time)
            3 -> runner(requireNotNull(image), time)
            4 -> underline(type, time)
            5 -> folder()
            6 -> rings()
            7 -> sunglasses(requireNotNull(image), time)
            8 -> streak(time)
            9 -> heart(type)
            10 -> initials(type, requireNotNull(image), time)
            11 -> smallPrint(type)
            else -> error("Expected a month index in 0..11")
        }
    }
    Canvas(modifier.size(240.dp, 120.dp)) {
        val unit = minOf(size.width / 240f, size.height / 120f)
        if (unit > 0f) translate(top = (size.height - 120f * unit) / 2f) {
            scale(unit, unit, Offset.Zero) { drawBadge() }
        }
    }
}

// Measure at double resolution for the tiny copy. Baselines and widths stay fixed across fonts.
internal fun TextMeasurer.lettering(
    text: String,
    height: Float,
    color: Color = Color.White,
    weight: FontWeight = FontWeight.Normal,
    italic: Boolean = false,
) = measure(
    text,
    TextStyle(
        color = color,
        fontSize = (height * 2f).sp,
        fontWeight = weight,
        fontFamily = if (italic) FontFamily.Serif else FontFamily.SansSerif,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    ),
    softWrap = false,
    density = Density(1f),
    layoutDirection = LayoutDirection.Ltr,
)

internal fun DrawScope.printAt(label: TextLayoutResult, x: Float, baseline: Float, width: Float) {
    translate(x, baseline) {
        scale(width / label.size.width.coerceAtLeast(1), 0.5f, Offset.Zero) {
            drawText(label, topLeft = Offset(0f, -label.firstBaseline))
        }
    }
}

private fun free(type: TextMeasurer): BadgeDrawing {
    val text = type.lettering("FREE", 48f)
    val line = Stroke(3.2f)
    return {
        drawRoundRect(Color.White, Offset(1.6f, 16.6f), Size(207f, 86.8f), CornerRadius(44f), line)
        printAt(text, 47f, 77f, 116f)
    }
}

private fun DrawScope.smile() {
    drawCircle(Color(0xFFFFCF00), 52f, Offset(52f, 60f))
    drawRect(Color.Black, Offset(33f, 39f), Size(4f, 15f))
    drawRect(Color.Black, Offset(67f, 39f), Size(4f, 15f))
    drawArc(Color.Black, 0f, 180f, false, Offset(19f, 27f), Size(66f, 66f), style = Stroke(4f))
}

// Offsets are relative to the front disc. The dial supplies the shared radial bounce.
internal fun FloatArray.displacement(frame: Float): Float {
    if (frame < 0f || frame >= lastIndex) return 0f
    val i = frame.toInt()
    return this[i] + (this[i + 1] - this[i]) * (frame - i)
}

private fun discs(type: TextMeasurer, time: () -> Float): BadgeDrawing {
    val red = Color(0xFFF50009)
    val first = type.lettering("YA", 65f, red, FontWeight.Black)
    val middle = type.lettering("OH", 65f, Color.White, FontWeight.Black)
    val last = type.lettering("OUCH!", 65f, red, FontWeight.Black)
    val second = floatArrayOf(0f, 0f, 9f, 15f, 18f, 19.6f, 11.5f, 4.8f, 1f, -0.5f, -1f, -0.6f, 0f)
    val third = floatArrayOf(0f, 0f, 0f, 15f, 29f, 36f, 39f, 19.5f, 7f, 0.5f, -1.7f, -1.4f, -0.7f, 0f)
    return {
        val frame = time() * 30f - 25f
        // Reserve room for the delayed extension of the last disc inside the 240-unit slot.
        scale(0.95f, 0.95f, Offset(0f, 60f)) {
            translate(left = 124f + third.displacement(frame) * 0.4f) {
                drawCircle(Color.White, 56f, Offset(56f, 60f))
                printAt(last, 17f, 83f, 87f)
            }
            translate(left = 62f + second.displacement(frame) * 0.4f) {
                drawCircle(red, 56f, Offset(56f, 60f))
                printAt(middle, 36f, 83f, 45f)
                drawRect(Color.White, Offset(41f, 27f), Size(6f, 6f))
                drawRect(Color.White, Offset(50f, 27f), Size(6f, 6f))
            }
            drawCircle(Color.White, 56f, Offset(56f, 60f))
            printAt(first, 34f, 83f, 44f)
            drawRect(red, Offset(63f, 86f), Size(6f, 6f))
        }
    }
}

private fun underline(type: TextMeasurer, time: () -> Float): BadgeDrawing {
    val text = type.lettering("Sattel", 70f)
    val wave = Path().apply {
        moveTo(0f, 90f)
        repeat(8) { i ->
            val x = i * 27f
            cubicTo(x + 4f, 84.5f, x + 9.5f, 84.5f, x + 13.5f, 90f)
            cubicTo(x + 17.5f, 95.5f, x + 23f, 95.5f, x + 27f, 90f)
        }
    }
    val stroke = Stroke(5f)
    return {
        printAt(text, 0f, 76f, 170f)
        clipRect(0f, 80f, 164f, 100f) {
            translate(left = 27f * (time() % 2f / 2f - 1f)) {
                drawPath(wave, Color(0xFFFF482E), style = stroke)
            }
        }
    }
}

private fun folder(): BadgeDrawing {
    val tab = Path().apply {
        moveTo(0f, 46f)
        lineTo(0f, 25f)
        cubicTo(0f, 19f, 3f, 17f, 9f, 17f)
        lineTo(29f, 17f)
        cubicTo(37f, 17f, 37f, 25f, 46f, 25f)
        lineTo(95f, 25f)
        cubicTo(101f, 25f, 103f, 28f, 103f, 34f)
        lineTo(103f, 46f)
        close()
    }
    val back = Brush.verticalGradient(listOf(Color(0xFF61B7E9), Color(0xFF1263A5)), 17f, 36f)
    val front = Brush.verticalGradient(listOf(Color(0xFF77D7FF), Color(0xFF62C1F2)), 31f, 103f)
    val edge = Brush.horizontalGradient(
        listOf(Color(0x301476B9), Color.Transparent, Color.Transparent, Color(0x301476B9)), 0f, 103f,
    )
    return {
        drawPath(tab, back)
        drawRoundRect(front, Offset(0f, 31f), Size(103f, 72f), CornerRadius(7f))
        drawRoundRect(edge, Offset(0f, 31f), Size(103f, 72f), CornerRadius(7f))
        drawLine(Color(0x26718EB8), Offset(5f, 96f), Offset(98f, 96f))
        drawLine(Color(0x33718EB8), Offset(5f, 99f), Offset(98f, 99f))
    }
}

private fun rings(): BadgeDrawing {
    val stroke = Stroke(4f)
    val centers = listOf(Offset(27f, 50f), Offset(46f, 70f), Offset(85f, 50f))
    return {
        for (c in centers) rotate(-30f, c) {
            drawOval(Color.White, c - Offset(27f, 17f), Size(54f, 34f), style = stroke)
        }
    }
}

private fun streak(time: () -> Float): BadgeDrawing {
    val comet = Path().apply {
        moveTo(0f, 70f)
        lineTo(15f, 53f)
        lineTo(32f, 54f)
        lineTo(60f, 47f)
        lineTo(58f, 51f)
        lineTo(108f, 38f)
        lineTo(77f, 52f)
        lineTo(79f, 54f)
        lineTo(39f, 70f)
        lineTo(43f, 72f)
        lineTo(12f, 82f)
        close()
    }
    return {
        // Eight brief splits per revolution.
        val split = ((time() + 0.99f) % 1.25f).coerceAtMost(0.36f) / 0.36f
        if (split == 1f) {
            drawPath(comet, Color.White)
        } else {
            val shift = sin(PI.toFloat() * split)
            repeat(4) { i ->
                translate(shift * (3 - i) * 5f, shift * (i - 1.5f) * 8f) {
                    clipRect(0f, 38f + i * 11f, 109f, 49f + i * 11f) {
                        drawPath(comet, Color.White)
                    }
                }
            }
        }
    }
}

private fun heart(type: TextMeasurer): BadgeDrawing {
    val script = type.lettering("Life Happens", 34f, italic = true)
    val shape = Path().apply {
        moveTo(16f, 76f)
        cubicTo(12f, 70f, 0f, 62f, 0f, 53f)
        cubicTo(0f, 42f, 12f, 42f, 16f, 50f)
        cubicTo(20f, 42f, 32f, 42f, 32f, 53f)
        cubicTo(32f, 62f, 20f, 70f, 16f, 76f)
        close()
    }
    val fill = Brush.verticalGradient(
        listOf(Color(0xFFFFADA1), Color(0xFFFF312D), Color(0xFFD80010)), 45f, 73f,
    )
    val glints = listOf(8f, 24f).map {
        Brush.radialGradient(listOf(Color(0xCCFFFFFF), Color.Transparent), Offset(it, 48f), 5f)
    }
    return {
        drawPath(shape, fill)
        for (glint in glints) drawPath(shape, glint)
        printAt(script, 41f, 71f, 178f)
    }
}

private fun smallPrint(type: TextMeasurer): BadgeDrawing {
    val lines = listOf(
        "A year in motion," to 84f, "twelve moments" to 79f, "on a single dial." to 75f,
        "— Every turn takes" to 90f, "us back to the" to 68f, "beginning with" to 71f,
        "a new point of" to 67f, "view." to 24f,
    ).map { (text, width) -> type.lettering(text, 10f) to width }
    return {
        lines.forEachIndexed { index, (text, width) ->
            val row = if (index < 3) index else index + 1
            printAt(text, 0f, 24f + 10f * row, width)
        }
    }
}
