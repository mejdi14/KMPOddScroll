package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal val musiciansCanvas = Size(768f, 1120f)

private data class Note(val ms: Int, val pitch: Int, val strength: Float)

/** Pose at the sound head. Each stroke winds up before contact and settles after it. */
private class Duet(score: String) {
    private val duration: Int
    private val parts = List(2) { mutableListOf<Note>() }

    init {
        val lines = score.trim().lines()
        duration = lines.first().toInt()
        for (line in lines.drop(1)) {
            val (ms, part, pitch, strength) = line.split(' ').map(String::toInt)
            parts[part] += Note(ms, pitch, strength / 100f)
        }
    }

    var pick = 0f
    var fret = 0f
    var press = 0f
    var finger = 0
    var drum = 0f
    var jingle = 0f
    var lift = 0f
    var reach = 0f
    var standingLean = 0f
    var sittingLean = 0f
    var standingNod = 0f
    var sittingNod = 0f
    var breath = 0f

    fun update(seconds: Double, motion: Float) {
        val ms = (seconds * 1000 % duration).toFloat()
        for ((part, notes) in parts.withIndex()) {
            val found = notes.binarySearchBy(ms.toInt()) { it.ms }
            val i = if (found >= 0) found else (-found - 2).mod(notes.size)
            val note = notes[i]
            val next = notes[(i + 1) % notes.size]
            val age = (ms - note.ms + duration) % duration
            val remaining = (next.ms - ms + duration) % duration
            val direction = if (i % 2 == 0) 1f else -1f
            if (part == 0) {
                val attack = sin(age * .029f) * exp(-age / 83f) * smoothstep(0f, 18f, remaining)
                val pickup = sin(PI.toFloat() * (remaining / 70f).coerceAtMost(1f))
                pick = direction * (.22f * note.strength * attack + .115f * next.strength * pickup) * motion
                // Arrive at the new fret just before the pick crosses the strings.
                fret = lerp(note.pitch.toFloat(), next.pitch.toFloat(), 1f - smoothstep(5f, 95f, remaining))
                fret = (5f - fret) * 1.7f * motion
                finger = note.pitch % 3
                press = (1f - smoothstep(12f, 120f, age)) * note.strength * motion
            } else {
                val shake = note.pitch == 2
                val ring = sin(age * if (shake) .057f else .029f)
                val rebound = note.strength * ring * exp(-age / if (shake) 116f else 84f)
                val prepare = next.strength * sin(PI.toFloat() * (remaining / 105f).coerceAtMost(1f))
                jingle = note.strength * sin(age * .074f) * exp(-age / 95f) * motion
                drum = (.15f * rebound - .040f * prepare) * motion
                lift = (-5.6f * prepare - 2.1f * abs(rebound)) * motion
                reach = (3.4f * rebound - 1.8f * prepare) * motion
            }
        }
        // Whole cycles of breathing and phrasing keep the last bar joined to the first.
        val phase = (2 * PI * ms / duration).toFloat()
        breath = sin(phase * 4f + .35f) * motion
        standingLean = (.008f * sin(phase * 3f) + .003f * sin(phase * 8f)) * motion
        sittingLean = (.014f * sin(phase * 3f + .9f) - .005f * sin(phase * 8f)) * motion
        standingNod = (.019f * sin(phase * 2f) + .009f * sin(phase * 8f - .25f)) * motion
        sittingNod = (.024f * sin(phase * 4f + .7f) + .011f * sin(phase * 8f)) * motion
    }
}

private enum class Part { FIGURES, PICK, FRET, DRUM }

private val bells = listOf(
    Offset(309f, 786f), Offset(254f, 838f), Offset(370f, 848f),
    Offset(258f, 908f), Offset(337f, 930f),
)

/** Skin weights in the coordinates of the original scan, computed once at load time. */
private class Joint(val x: Float, val y: Float, part: Part) {
    private val sitting = part == Part.DRUM || (y > 565f && x > 408f)
    private val upper = if (sitting) 1f - smoothstep(774f, 854f, y) else 1f - smoothstep(571f, 697f, y)
    private val head = if (sitting) {
        (1f - smoothstep(652f, 688f, y)) * smoothstep(394f, 417f, x)
    } else {
        (1f - smoothstep(355f, 390f, y)) * (1f - smoothstep(292f, 318f, x))
    }
    private val arm = if (sitting) {
        (1f - smoothstep(375f, 470f, x)) * (1f - smoothstep(18f, 68f, abs(y - 793f)))
    } else 0f

    // The brass discs have a little play in the rim after the grip changes direction.
    val brass = if (part == Part.DRUM) {
        bells.maxOf { 1f - smoothstep(2f, 15f, (it - Offset(x, y)).getDistance()) }
    } else 0f

    fun displacement(pose: Duet, walk: Float): Offset {
        val angle = (if (sitting) pose.sittingLean else pose.standingLean) * upper
        val nod = (if (sitting) pose.sittingNod else pose.standingNod) * head
        val hipX = if (sitting) 477f else 254f
        val hipY = if (sitting) 848f else 689f
        val neckX = if (sitting) 449f else 252f
        val neckY = if (sitting) 666f else 363f
        // A short forward step separates the upper silhouettes from the still latticework.
        val depth = walk * upper * if (sitting) .010f else .007f
        return Offset(
            (hipY - y) * angle + (neckY - y) * nod + (x - 384f) * depth + arm * pose.reach,
            (x - hipX) * angle + (x - neckX) * nod + (y - hipY) * depth +
                (if (sitting) .75f else -1.1f) * pose.breath * upper + arm * pose.lift,
        )
    }
}

/** One textured triangle mesh per moving piece, with fixed UVs and reusable positions. */
private class PaintedPart(
    image: ImageBitmap, private val part: Part, left: Int, top: Int, spacing: Int,
) {
    private val cols = (image.width + spacing - 1) / spacing
    private val rows = (image.height + spacing - 1) / spacing
    private val uv = List((cols + 1) * (rows + 1)) { i ->
        Offset((i % (cols + 1)) * image.width.toFloat() / cols, (i / (cols + 1)) * image.height.toFloat() / rows)
    }
    private val joints = uv.map { Joint(left + it.x, top + it.y, part) }
    private val grip = Joint(369f, 789f, Part.DRUM)
    private val vertices = Vertices(VertexMode.Triangles, uv, uv, List(uv.size) { Color.White }, buildList {
        repeat(rows) { row ->
            repeat(cols) { col ->
                val a = row * (cols + 1) + col
                val b = a + cols + 1
                add(a); add(a + 1); add(b + 1)
                add(a); add(b + 1); add(b)
            }
        }
    })
    private val paint = Paint().apply {
        filterQuality = FilterQuality.Medium
        shader = ImageShader(image)
    }

    fun draw(scope: DrawScope, pose: Duet, walk: Float) {
        val pivotShift = grip.displacement(pose, walk)
        val sinDrum = sin(pose.drum)
        val cosDrum = cos(pose.drum) - 1f
        for (i in joints.indices) {
            val joint = joints[i]
            val x = joint.x
            val y = joint.y
            var delta = joint.displacement(pose, walk)
            when (part) {
                Part.FIGURES -> Unit
                Part.PICK -> {
                    val dx = x - 124f
                    val dy = y - 525f
                    val curl = smoothstep(150f, 182f, x) * pose.press
                    delta += Offset(-dy * pose.pick - .9f * curl, dx * pose.pick + 1.8f * curl)
                }
                Part.FRET -> {
                    // The palm and fingers move down the neck for a higher note. The cuff is anchored.
                    val free = smoothstep(440f, 484f, x)
                    val fingerX = 489f + 10f * pose.finger
                    val tip = (1f - smoothstep(3f, 11f, abs(x - fingerX))) * (1f - smoothstep(348f, 360f, y))
                    val slide = pose.fret * free
                    delta += Offset(slide, -.544f * slide + 2.2f * pose.press * tip)
                }
                Part.DRUM -> {
                    val dx = x - 346f
                    val dy = y - 787f
                    val free = 1f - smoothstep(353f, 376f, x) * (1f - smoothstep(801f, 823f, y))
                    delta = pivotShift + Offset(
                        cosDrum * dx - sinDrum * dy,
                        sinDrum * dx + cosDrum * dy + 1.8f * joint.brass * pose.jingle,
                    ) * free
                }
            }
            vertices.positions[2 * i] = x + delta.x
            vertices.positions[2 * i + 1] = y + delta.y
        }
        scope.drawIntoCanvas { it.drawVertices(vertices, BlendMode.Modulate, paint) }
    }
}

internal class MusiciansPerformance(
    room: ImageBitmap, figures: ImageBitmap, pick: ImageBitmap, fret: ImageBitmap,
    drum: ImageBitmap, score: String,
) {
    private val pose = Duet(score)
    private val parts = listOf(
        PaintedPart(figures, Part.FIGURES, 80, 248, 13),
        PaintedPart(pick, Part.PICK, 116, 495, 5),
        PaintedPart(fret, Part.FRET, 437, 328, 5),
        PaintedPart(drum, Part.DRUM, 234, 769, 7),
    )
    private val backdrop = Paint().apply {
        filterQuality = FilterQuality.Medium
        shader = ImageShader(room, TileMode.Mirror, TileMode.Mirror)
    }

    fun draw(scope: DrawScope, aperture: Rect, walk: Float, seconds: Double) = with(scope) {
        val scale = lerp(aperture.width / musiciansCanvas.width, minOf(size.height / 925f, size.width / 607f), walk)
        val center = Offset(lerp(384f, 367f, walk), lerp(560f, 606f, walk))
        val half = size.center / scale
        pose.update(seconds, smoothstep(0f, .55f, walk))
        withTransform({
            translate(aperture.center.x, aperture.center.y)
            scale(scale, scale, Offset.Zero)
            translate(-center.x, -center.y)
        }) {
            withTransform({ translate(-727f, -39f) }) {
                val origin = center + Offset(727f, 39f)
                drawIntoCanvas { it.drawRect(Rect(origin - half, origin + half), backdrop) }
            }
            parts.forEach { it.draw(this, pose, walk) }
        }
    }
}
