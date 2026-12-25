package com.example.kmp_odd_scroll.showcase.cardwallet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val black = Color(0xFF101012)
private val paper = Color(0xFFFAF7ED)
private val pink = Color(0xFFF7A5D5)
private val grape = Color(0xFF500C2C)
private val red = Color(0xFFE83022)
private val purple = Color(0xFFA48BED)
private val orange = Color(0xFFFD5021)

@Composable
internal fun CardFace(card: BusinessCard, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.clip(RoundedCornerShape(6)).semantics {
        contentDescription = "${card.person}, ${card.role} at ${card.company}"
    }) {
        scale(size.width / 700f, size.height / 400f, Offset.Zero) {
            Artwork(this, measurer, card).draw()
        }
    }
}

/** Fixed print coordinates keep the lettering in register on every card size. */
private class Artwork(
    scope: DrawScope,
    private val measurer: TextMeasurer,
    private val card: BusinessCard,
) : DrawScope by scope {
    private fun fill(color: Color) = drawRect(color, Offset.Zero, Size(700f, 400f))

    // Position by baseline and fit display type to the mark's width across platform fonts.
    private fun type(
        text: String, x: Int, baseline: Int, height: Int, color: Color = black,
        weight: FontWeight = FontWeight.Bold, width: Int? = null,
        italic: Boolean = false, serif: Boolean = false, right: Boolean = false,
    ) {
        val label = measurer.measure(text, TextStyle(
            color = color, fontSize = height.toFloat().toSp(), fontWeight = weight,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = if (serif) FontFamily.Serif else FontFamily.SansSerif,
        ), softWrap = false)
        val origin = Offset(x.toFloat() - if (right) label.size.width else 0, baseline - label.firstBaseline)
        scale(width?.let { it.toFloat() / label.size.width } ?: 1f, 1f, origin) {
            drawText(label, topLeft = origin)
        }
    }

    private fun signature(color: Color = black) {
        type(card.person, 44, 304, 31, color)
        type(card.role, 44, 335, 23, color, FontWeight.Normal)
        type(card.domain, 44, 371, 20, color, FontWeight.Normal)
    }

    fun draw() {
        when (card) {
            BusinessCard.Halcyon -> halcyon()
            BusinessCard.Fieldnote -> fieldnote()
            BusinessCard.Greco -> confetti()
            BusinessCard.Ito -> ribbon()
            BusinessCard.North -> {
                fill(paper)
                type("NORTH", 12, 151, 185, red, FontWeight.Black, 490, italic = true)
                type("WIND", 12, 300, 185, red, FontWeight.Black, 402, italic = true)
                drawLine(red, Offset(590f, 112f), Offset(649f, 53f), 12f)
                drawLine(red, Offset(590f, 53f), Offset(649f, 53f), 12f)
                drawLine(red, Offset(649f, 47f), Offset(649f, 112f), 12f)
                type(card.person, 656, 318, 29, right = true)
                type("${card.role} · ${card.email}", 656, 356, 22, weight = FontWeight.Normal, right = true)
            }
            BusinessCard.TallGrass -> {
                fill(Color(0xFFFCFAFE))
                val inks = listOf(Color(0xFFEC388D), Color(0xFFFFDA28), Color(0xFFCACBD0))
                inks.forEachIndexed { i, ink ->
                    val x = 340f + 106f * i
                    drawLine(ink, Offset(x, -10f), Offset(x + 135f, 284f), 80f)
                    drawLine(ink, Offset(x + 264f, -30f), Offset(x - 45f, 423f), 82f)
                }
                type("Tall Grass", 45, 80, 40)
                type("Films", 45, 123, 40)
                signature()
            }
            BusinessCard.Mesa -> {
                fill(paper)
                val ink = Color(0xFFB32D23)
                repeat(13) {
                    drawRect(ink, Offset(it * 60f, 0f), Size(31f, 400f), alpha = 0.39f)
                    drawRect(ink, Offset(0f, it * 60f), Size(700f, 31f), alpha = 0.39f)
                }
                drawRoundRect(paper, Offset(87f, 65f), Size(526f, 270f), CornerRadius(135f))
                type("Mesa", 230, 187, 105, ink, FontWeight.Normal, 240, italic = true, serif = true)
                type("K I T C H E N   ·   E S T .   2 0 1 8", 208, 228, 17, ink, width = 284)
                type("${card.person} · ${card.role}", 173, 274, 21, width = 354)
                type(card.phone, 253, 306, 21, weight = FontWeight.Normal, width = 194)
            }
            BusinessCard.Lantern -> {
                fill(red)
                type("L A N T E R N   V E N T U R E S", 45, 64, 18, paper)
                val pivot = Offset(525f, 201f)
                for (i in 0..2) rotate(i * 60f - 18f, pivot) {
                    drawOval(if (i == 2) Color(0xFF4891FF) else pink,
                        Offset(345f, 129f), Size(360f, 144f), alpha = 0.85f)
                }
                drawPath(Path().apply {
                    moveTo(296f, 382f)
                    cubicTo(371f, 244f, 690f, 348f, 592f, 107f)
                    cubicTo(526f, -44f, 381f, 129f, 485f, 306f)
                    cubicTo(562f, 434f, 737f, 349f, 694f, 210f)
                }, Color.Yellow, style = Stroke(4f))
                signature(paper)
            }
            BusinessCard.Tidepool -> {
                fill(Color(0xFFD6A0F0))
                val inks = listOf(pink, red, Color(0xFF296B42), Color(0xFF666FE3), Color(0xFFFC919B))
                repeat(25) {
                    val column = it % 5
                    val row = it / 5
                    drawOval(inks[(column + row * row) % 5], Offset(314f + 76f * column, 99f * row - 46f),
                        Size(44f + column * 9f, 94f))
                }
                type("tidepool", 42, 87, 52)
                signature()
            }
            BusinessCard.Quinn -> {
                fill(purple)
                type("Words people", 45, 120, 71, weight = FontWeight.Normal, serif = true)
                type("actually", 45, 209, 71, weight = FontWeight.Normal, serif = true)
                type("finish.", 310, 209, 71, weight = FontWeight.Normal, serif = true, italic = true)
                drawPath(Path().apply {
                    moveTo(-10f, 366f)
                    cubicTo(170f, 302f, 297f, 83f, 454f, 165f)
                    cubicTo(538f, 216f, 306f, 261f, 300f, 199f)
                    cubicTo(323f, 267f, 522f, 256f, 722f, 151f)
                }, orange, style = Stroke(10f))
                type("${card.person} — ${card.role}", 43, 329, 25)
                type(card.domain, 43, 363, 21, weight = FontWeight.Normal)
            }
            BusinessCard.Ramos -> ramos()
            BusinessCard.Common -> {
                fill(Color(0xFF561E2A))
                drawRect(Color(0xFFF05526), Offset(350f, 0f), Size(350f, 400f))
                type("COMMON✳", 40, 85, 43, paper)
                type("PLACE", 40, 132, 43, paper)
                flower(525f, 200f, 137f, 5, paper)
                drawCircle(orange, 35f, Offset(525f, 200f))
                signature(paper)
            }
            BusinessCard.Frame -> {
                drawRect(Brush.verticalGradient(listOf(black, black, Color(0xFF5355FA), pink), endY = 400f),
                    Offset.Zero, Size(700f, 400f))
                type("Frame & Co", 44, 72, 30, Color.White)
                type("&", 295, 300, 558, Color.White)
                signature(Color.White)
            }
            BusinessCard.Vidal -> {
                fill(pink)
                type("VIDAL", 35, 122, 102, grape, FontWeight.Black)
                type("FLOWERS", 35, 219, 102, grape, FontWeight.Black, 427)
                flower(636f, 191f, 216f, 3, Color.White, Stroke(16f))
                type("${card.person} · ${card.role}", 43, 324, 26, grape)
                type(card.domain, 43, 359, 21, grape, FontWeight.Normal)
            }
            BusinessCard.Spoken -> spoken()
            BusinessCard.LowTide -> lowTide()
            BusinessCard.Personal -> {
                fill(Color(0xFFB9FA30))
                repeat(9) {
                    rotate(-32f, Offset(510f, 195f)) {
                        drawOval(black, Offset(375f, -25f + it * 49f), Size(297f, 109f), style = Stroke(12f))
                    }
                }
                type("Odd", 35, 109, 113, weight = FontWeight.Black)
                type("Scroll", 35, 205, 113, weight = FontWeight.Black)
                signature()
            }
        }
    }

    private fun halcyon() {
        fill(orange)
        type("Halc", -32, 225, 358, black, FontWeight.Black, 657)
        rotate(7f, Offset(430f, 135f)) {
            drawRect(paper, Offset(342f, 29f), Size(171f, 214f))
            repeat(10) {
                for (y in listOf(29f, 243f)) drawCircle(paper, 7f, Offset(347f + it * 18f, y))
            }
            repeat(12) {
                for (x in listOf(342f, 513f)) drawCircle(paper, 7f, Offset(x, 35f + it * 18f))
            }
            repeat(3) { row ->
                val y = 96f + row * 30f
                drawPath(Path().apply {
                    moveTo(382f, y)
                    repeat(3) {
                        val x = 382f + 30f * it
                        cubicTo(x + 13f, y - 25f, x + 17f, y + 22f, x + 30f, y)
                    }
                }, black, style = Stroke(10f, cap = StrokeCap.Round))
            }
            this@Artwork.type("H A L C Y O N   ·   0 1", 354, 219, 12, width = 142)
        }
        type(card.role, 44, 312, 22, weight = FontWeight.Normal)
        type("Halcyon→${card.person}", 44, 354, 26)
        type(card.domain, 655, 354, 26, right = true)
    }

    private fun fieldnote() {
        fill(Color(0xFFF3EDDD))
        drawRect(Color(0xFF103C31), Offset(24f, 23f), Size(652f, 354f))
        repeat(2) { row ->
            val y = 271f + 61f * row
            drawPath(Path().apply {
                moveTo(24f, y)
                cubicTo(340f, y + 77f, 459f, y - 85f, 676f, y - 29f)
                lineTo(676f, 377f)
                lineTo(24f, 377f)
            }, if (row == 0) Color(0xFF17503F) else Color(0xFF266B54))
        }
        type("F I E L D N O T E", 64, 79, 20, paper)
        type("07", 61, 218, 140, paper, FontWeight.Black)
        repeat(3) { row ->
            val y = 84f + row * 32f
            drawPath(Path().apply {
                moveTo(330f, y)
                repeat(2) {
                    val x = 330f + it * 75f
                    cubicTo(x + 33f, y - 28f, x + 43f, y + 27f, x + 75f, y)
                }
            }, paper, style = Stroke(2f))
        }
        for (r in listOf(56f, 66f)) drawCircle(paper, r, Offset(571f, 122f), style = Stroke(2f))
        type("NYC", 548, 130, 20, paper)
        type("${card.person} · ${card.role}", 60, 315, 25, paper)
        type(card.email, 60, 348, 21, paper, FontWeight.Normal)
    }

    private fun confetti() {
        fill(paper)
        val inks = listOf(black, Color(0xFF03B3C9), Color(0xFFFDA52E), Color(0xFF89BBEE))
        repeat(46) {
            val point = Offset((it * 163 % 707).toFloat(), (it * 91 % 401).toFloat())
            rotate(it * 49f, point) {
                drawArc(inks[it % 4], 192f, 98f, false, point - Offset(36f, 24f),
                    Size(86f, 72f), style = Stroke(6f + it % 11, cap = StrokeCap.Round))
            }
        }
        drawRoundRect(Color(0xFF1EADC0), Offset(34f, 175f), Size(390f, 188f), CornerRadius(24f))
        type("G R E C O   D R A W S", 65, 244, 17, paper)
        type(card.person, 65, 298, 40, paper)
        type("${card.role} · ${card.domain}", 65, 327, 19, paper, FontWeight.Normal)
    }

    private fun ribbon() {
        fill(Color(0xFFEF6423))
        val curve = Path().apply {
            moveTo(-40f, 69f)
            cubicTo(162f, 74f, 424f, 392f, 500f, 126f)
            cubicTo(545f, -11f, 263f, 46f, 391f, 200f)
            cubicTo(462f, 300f, 598f, 340f, 742f, 242f)
        }
        drawPath(curve, grape, style = Stroke(65f))
        val path = PathMeasure().apply { setPath(curve, false) }
        val text = "ITO TYPE  ✦  "
        repeat((path.length / 15f).toInt()) {
            val at = it * 15f
            val point = path.getPosition(at)
            val direction = path.getTangent(at)
            rotate(atan2(direction.y, direction.x) * 180f / PI.toFloat(), point) {
                this@Artwork.type(text[it % text.length].toString(), point.x.toInt(), point.y.toInt() + 8, 21, orange)
            }
        }
        type("${card.person} · ${card.role}", 44, 324, 25)
        type(card.email, 44, 359, 21, weight = FontWeight.Normal)
    }

    private fun flower(x: Float, y: Float, r: Float, petals: Int, ink: Color,
                       style: DrawStyle = Fill) {
        repeat(petals) {
            rotate(it * 180f / petals, Offset(x, y)) {
                drawOval(ink, Offset(x - r, y - r * 0.28f), Size(2 * r, r * 0.56f), style = style)
            }
        }
    }

    private fun ramos() {
        fill(black)
        type("RAMOS", 40, 94, 51, paper, FontWeight.Black)
        type("TRIO", 40, 148, 51, paper, FontWeight.Black)
        signature(paper)
        val colors = listOf(orange, Color(0xFF7659FF), Color(0xFF18BB75), pink)
        colors.forEachIndexed { i, color ->
            drawRect(color, Offset(300f + 200f * (i % 2), 200f * (i / 2)), Size(200f, 200f))
        }
        type("♫", 323, 161, 159, Color(0xFFFFEA51), FontWeight.Black)
        val wave = Path().apply {
            moveTo(526f, 111f)
            cubicTo(594f, -47f, 582f, 256f, 671f, 76f)
        }
        for (s in listOf(37f, 23f)) drawPath(wave, if (s > 30f) black else Color(0xFF94FEB1),
            style = Stroke(s, cap = StrokeCap.Round))
        rotate(36f, Offset(398f, 300f)) {
            drawOval(pink, Offset(350f, 234f), Size(96f, 132f), style = Stroke(21f))
            drawLine(pink, Offset(397f, 216f), Offset(397f, 379f), 21f)
        }
        star(600f, 300f, 80f, 5, Color(0xFF4625DE))
        star(600f, 300f, 32f, 5, orange)
    }

    private fun star(x: Float, y: Float, r: Float, points: Int, ink: Color) {
        drawPath(Path().apply {
            repeat(points * 2) {
                val a = it * PI.toFloat() / points
                val radius = if (it % 2 == 0) r else r * 0.63f
                val px = x + sin(a) * radius
                val py = y - cos(a) * radius
                if (it == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }, ink)
    }

    private fun spoken() {
        fill(grape)
        val inks = listOf(Color(0xFFA20C4F), pink, Color(0xFFE61B81))
        repeat(24) {
            val x = it % 8 * 87.5f
            val y = it / 8 * 80f
            drawRect(inks[(it * 7 + it / 4) % 3], Offset(x, y), Size(88f, 81f))
            drawPath(Path().apply {
                moveTo(x, y)
                lineTo(x + 88f, y + 80f)
                if (it % 3 == 0) lineTo(x, y + 80f) else lineTo(x + 88f, y)
            }, inks[(it + 1) % 3])
        }
        type("Plain", 44, 293, 32, pink, italic = true)
        type("SPOKEN", 41, 360, 72, pink, FontWeight.Black, 414)
        type(card.person, 656, 296, 22, pink, right = true)
        type(card.role, 656, 325, 20, pink, FontWeight.Normal, right = true)
        type(card.email, 656, 351, 19, pink, FontWeight.Normal, right = true)
    }

    private fun lowTide() {
        fill(Color(0xFFFDFBF2))
        type("Low Tide°", 42, 91, 62, weight = FontWeight.Black, width = 265)
        type(card.person, 657, 58, 23, right = true)
        type(card.role, 657, 89, 23, weight = FontWeight.Normal, right = true)
        type(card.phone, 657, 120, 22, right = true)
        star(119f, 311f, 128f, 11, Color(0xFFBAF32B))
        val blue = Color(0xFF7EC5FD)
        drawCircle(blue, 104f, Offset(357f, 283f))
        drawRect(blue, Offset(253f, 283f), Size(208f, 124f))
        drawCircle(Color(0xFFFF792E), 100f, Offset(595f, 348f))
        for ((x, y) in listOf(119f to 281f, 357f to 256f, 595f to 320f)) {
            for (dx in listOf(-27f, 27f)) {
                drawCircle(Color.White, 19f, Offset(x + dx, y))
                drawCircle(black, 10.5f, Offset(x + dx - 3f, y + 3f))
            }
        }
        drawArc(black, 26f, 128f, false, Offset(336f, 268f), Size(42f, 33f), style = Stroke(6f))
    }
}
