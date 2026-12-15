package com.example.kmp_odd_scroll.showcase.hangerrail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlin.math.sin
import kotlin.random.Random

/** What is filled in on one ticket. */
internal class Order(
    val number: Int,
    val kind: String,
    val title: String,
    val status: String,
    val started: String,
    val lead: String,
    val client: String,
    val due: String,
    val team: String,
    /** The day crossed off, from Monday. */
    val day: Int,
    /** How many of the five stages are ticked through. */
    val stages: Int,
    /** Written across it. */
    val note: String,
    val amount: String,
    val paper: Color,
)

private val INK = Color(0xFF2A2EB4)
private val NUMBER = Color(0xFFCB1738)
private val MARKER = Color(0xFF17181B)

/** The ticket is laid out at this size and drawn at [TICKET_SCALE] times it. */
private const val W = 600f
private const val H = 750f
private const val TICKET_SCALE = 1.2f

private val DAYS = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN", "CALL", "DEL")
private val STAGES = listOf("DISCOVERY", "DESIGN", "DEVELOPMENT", "QA / TESTING", "LAUNCH")

private const val LEFT = 24f
private const val RIGHT = 576f
private const val QTY_END = 76f
private const val DESC_END = 246f
private const val TICKS_END = 404f
private const val AMOUNT_SPLIT = 514f

/**
 * Prints [order] on its paper and fills it in by hand: a dry cleaner's
 * three-part form, in one blue and one red, under a felt marker.
 */
internal fun orderTicket(order: Order, measurer: TextMeasurer): ImageBitmap {
    val w = (W * TICKET_SCALE).toInt()
    val h = (H * TICKET_SCALE).toInt()
    val bitmap = ImageBitmap(w, h)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(w.toFloat(), h.toFloat()),
    ) {
        scale(TICKET_SCALE, TICKET_SCALE, Offset.Zero) {
            drawRect(order.paper, size = Size(W, H))
            drawFibres(order.number)
            Print(this, measurer).run {
                heading(order)
                form()
            }
            fillIn(order)
        }
    }
    return bitmap
}

/** Cheap paper: a few flecks, and no two tickets' the same. */
private fun DrawScope.drawFibres(seed: Int) {
    val random = Random(seed)
    repeat(150) {
        val at = Offset(random.nextFloat() * W, random.nextFloat() * H)
        val by = Offset((random.nextFloat() - 0.5f) * 9f, (random.nextFloat() - 0.5f) * 9f)
        drawLine(if (it % 2 == 0) Color.White else Color(0xFF50505A), at, at + by, 0.7f, alpha = 0.10f)
    }
}

/** The printed part, text set by its middle height so any platform's sans lines up. */
private class Print(private val scope: DrawScope, private val measurer: TextMeasurer) {

    private fun set(text: String, size: Float, weight: FontWeight, color: Color, tracking: Float): TextLayoutResult =
        measurer.measure(
            text = text,
            style = TextStyle(
                color = color, fontSize = size.sp, fontWeight = weight,
                fontFamily = FontFamily.SansSerif, letterSpacing = tracking.sp,
            ),
            softWrap = false,
            maxLines = 1,
        )

    /** [align] is the share of the text left of [x]: 0 starts there, 0.5 centres, 1 ends. */
    private fun text(
        text: String, x: Float, y: Float, size: Float,
        weight: FontWeight = FontWeight.Normal, color: Color = INK,
        align: Float = 0f, tracking: Float = 0f, fit: Float = Float.MAX_VALUE,
    ) {
        val set = set(text, size, weight, color, tracking)
        val k = (fit / set.size.width).coerceAtMost(1f)
        scope.scale(k, k, Offset(x, y)) {
            drawText(set, topLeft = Offset(x - set.size.width * align, y - set.size.height / 2f))
        }
    }

    private fun rule(x0: Float, y0: Float, x1: Float, y1: Float, w: Float = 1.1f) =
        scope.drawLine(INK, Offset(x0, y0), Offset(x1, y1), w)

    fun heading(order: Order) {
        scope.drawOval(INK, Offset(LEFT + 2f, 22f), Size(154f, 42f))
        text(order.kind, LEFT + 79f, 43f, 20f, FontWeight.Bold, Color(0xFFF6F7FB), align = 0.5f, fit = 132f)
        for ((i, line) in listOf("WORK ORDER", "CLIENT COPY", "FORM 2026").withIndex()) {
            text(line, 192f, 31f + i * 11.5f, 9f)
        }
        scope.drawLine(
            INK, Offset(LEFT - 10f, 79f), Offset(RIGHT + 10f, 79f), 1.2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 4.4f)), alpha = 0.6f,
        )
        text("P", 206f, 153f, 30f, FontWeight.Bold, align = 0.5f)
        text(order.number.toString(), 312f, 147f, 68f, FontWeight.Bold, NUMBER, align = 0.5f, tracking = -1f, fit = 172f)
        text(order.title, W / 2f, 207f, 39f, FontWeight.Bold, align = 0.5f, fit = 470f)
        text(order.status, W / 2f, 259f, 17f, align = 0.5f, fit = 420f)
        text("STARTED ${order.started}", W / 2f, 280f, 17f, align = 0.5f)
        text("LEAD ${order.lead}", W / 2f, 301f, 17f, FontWeight.Bold, align = 0.5f)
    }

    fun form() {
        text("NAME", LEFT, 340f, 12f)
        text("DATE", 348f, 340f, 12f)
        rule(LEFT, 349f, RIGHT, 349f)
        text("TEAM", LEFT, 375f, 12f)
        rule(LEFT, 385f, RIGHT, 385f)

        // The week, and what it ends in.
        val day = (RIGHT - LEFT) / DAYS.size
        for ((i, name) in DAYS.withIndex()) {
            text(name, LEFT + day * (i + 0.5f), 401f, 13f, align = 0.5f)
            if (i > 0) rule(LEFT + day * i, 385f, LEFT + day * i, 417f)
        }
        rule(LEFT, 417f, RIGHT, 417f)

        text("QTY", (LEFT + QTY_END) / 2f, 446f, 13f, align = 0.5f)
        text("DESCRIPTION", (QTY_END + DESC_END) / 2f, 446f, 13f, align = 0.5f)
        text("AMOUNT", (TICKS_END + RIGHT) / 2f, 446f, 13f, align = 0.5f)

        val foot = rowY(8)
        for (i in 0..8) rule(LEFT, rowY(i), RIGHT, rowY(i))
        for ((i, name) in STAGES.withIndex()) text(name, QTY_END + 8f, rowY(i) + 13f, 13.5f, FontWeight.Bold)
        text("TAG 1", QTY_END + 8f, rowY(6) + 13f, 13.5f, FontWeight.Bold)
        text("TAG 2", QTY_END + 8f, rowY(7) + 13f, 13.5f, FontWeight.Bold)
        rule(QTY_END, 417f, QTY_END, foot + 48f)
        rule(DESC_END, 417f, DESC_END, foot)
        for (i in 1..7) {
            val x = DESC_END + (TICKS_END - DESC_END) * i / 7f
            rule(x, 417f, x, foot)
        }
        rule(AMOUNT_SPLIT, rowY(0), AMOUNT_SPLIT, foot)

        text("SCOPE", QTY_END + 8f, foot + 26f, 15f, FontWeight.Bold)
        text("TIMELINE", W / 2f - 4f, foot + 26f, 15f, FontWeight.Bold, align = 0.5f)
        text("BUDGET", RIGHT - 58f, foot + 26f, 15f, FontWeight.Bold, align = 0.5f)
        rule(LEFT, foot + 48f, RIGHT, foot + 48f)
    }
}

private fun rowY(row: Int): Float = 473f + row * 24.6f

/** The written part. */
private fun DrawScope.fillIn(order: Order) {
    val wide = markerWidth(order.lead.substringBefore(' '), 21f)
    marker(order.lead.substringBefore(' '), RIGHT - wide - 8f, 66f, 21f, 4.6f, INK, tilt = -2f)

    marker(order.client, 66f, 344f, 24.5f, 4.8f, MARKER, tilt = -1.2f)
    marker(order.due, 388f, 344f, 24f, 4.6f, MARKER, tilt = -1.5f)
    marker(order.team, 66f, 380f, 18f, 3.4f, MARKER)

    val day = (RIGHT - LEFT) / DAYS.size
    val x = LEFT + day * (order.day + 0.5f)
    nib(smooth(floatArrayOf(x - 17f, 384f, x, 400f, x + 18f, 420f), 1f), 3.8f, MARKER)
    nib(smooth(floatArrayOf(x + 15f, 382f, x + 1f, 399f, x - 18f, 421f), 1f), 3.8f, MARKER)

    for (i in 0 until order.stages) {
        val y = rowY(i)
        val lean = sin(i * 2.3f + order.number)
        nib(smooth(floatArrayOf(48f + lean, y + 5f, 49f, y + 12f, 47f - lean, y + 20f), 1f), 3.6f, MARKER)
        // Ticked off a column further on each stage, more or less.
        val column = DESC_END + (TICKS_END - DESC_END) * ((i + order.number) % 5 + 0.5f) / 7f
        nib(
            smooth(floatArrayOf(column - 7f, y + 13f, column - 2f, y + 19f, column - 2f, y + 19f, column + 9f, y + 4f), 1f),
            2.6f, MARKER,
        )
    }

    // The note goes across everything, as large as it will go.
    val height = minOf(62f, 62f * 400f / markerWidth(order.note, 62f))
    val noteWidth = markerWidth(order.note, height)
    val left = (W - noteWidth) / 2f + 14f
    marker(order.note, left, 628f + 8f, height, height * 0.235f, MARKER, tilt = -4f)
    marker(order.amount, RIGHT - markerWidth(order.amount, 19f) - 34f, 655f, 19f, 3.8f, MARKER, tilt = -3f)
}
