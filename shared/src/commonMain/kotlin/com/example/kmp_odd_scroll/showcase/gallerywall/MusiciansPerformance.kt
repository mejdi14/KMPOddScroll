package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp as lerpPoint
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

internal val musiciansCanvas = Size(768f, 1120f)

internal data class MusicNote(val ms: Int, val pitch: Int, val strength: Float)

/** Pose at the sound head. Each stroke winds up before contact and settles after it. */
private class Duet(score: String) {
    private val duration: Int
    private val parts = List(2) { mutableListOf<MusicNote>() }

    init {
        val lines = score.trim().lines()
        duration = lines.first().toInt()
        for (line in lines.drop(1)) {
            val (ms, part, pitch, strength) = line.split(' ').map(String::toInt)
            parts[part] += MusicNote(ms, pitch, strength / 100f)
        }
    }

    var pick = 0f
    var fret = 0f
    var press = 0f
    var finger = 0
    val beat = TambourineBeat()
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
                beat.update(note, next, age, remaining)
            }
        }
        // Whole cycles of breathing and phrasing keep the last bar joined to the first.
        val phase = (2 * PI * ms / duration).toFloat()
        breath = sin(phase * 4f + .35f) * motion
        standingLean = (.008f * sin(phase * 3f) + .003f * sin(phase * 8f)) * motion
        sittingLean = (.014f * sin(phase * 3f + .9f) - .005f * sin(phase * 8f) + .009f * beat.recoil) * motion
        standingNod = (.019f * sin(phase * 2f) + .009f * sin(phase * 8f - .25f)) * motion
        sittingNod = (.024f * sin(phase * 4f + .7f) + .011f * sin(phase * 8f)) * motion
    }
}

private enum class Part { FIGURES, PICK, FRET }

/** Skin weights in the coordinates of the original scan, computed once at load time. */
private class Joint(val x: Float, val y: Float) {
    private val sitting = y > 565f && x > 408f
    private val upper = if (sitting) 1f - smoothstep(774f, 854f, y) else 1f - smoothstep(571f, 697f, y)
    private val head = if (sitting) {
        (1f - smoothstep(652f, 688f, y)) * smoothstep(394f, 417f, x)
    } else {
        (1f - smoothstep(355f, 390f, y)) * (1f - smoothstep(292f, 318f, x))
    }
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
            (hipY - y) * angle + (neckY - y) * nod + (x - 384f) * depth,
            (x - hipX) * angle + (x - neckX) * nod + (y - hipY) * depth +
                (if (sitting) .75f else -1.1f) * pose.breath * upper,
        )
    }
}

/** One textured triangle mesh per moving piece, with fixed UVs and reusable positions. */
private class PaintedPart(
    image: ImageBitmap, private val part: Part, left: Int, top: Int, spacing: Int,
) {
    private val mesh = PaintedMesh(image, left, top, spacing)
    private val joints = mesh.points.map { Joint(it.x, it.y) }

    fun draw(scope: DrawScope, pose: Duet, walk: Float) {
        mesh.draw(scope) { i, point ->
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
            }
            point + delta
        }
    }
}

// Registration of the original 768 × 1120 portrait in the supplied 1191 × 1321 study.
private val portraitInCourtyard = Offset(489f, 899f)
private const val PORTRAIT_SCALE = 1f / 3.1f

/** The opaque center replaces the painted-in duet with the clean plate under the moving figures. */
private class PortraitBackdrop(room: ImageBitmap) {
    private val paint = Paint().apply {
        filterQuality = FilterQuality.Medium
        shader = ImageShader(room)
    }
    private val outer = Rect(Offset.Zero, musiciansCanvas)
    private val inner = Rect(65f, 235f, 666f, 975f)
    private val points = listOf(
        outer.topLeft, outer.topRight, outer.bottomRight, outer.bottomLeft,
        inner.topLeft, inner.topRight, inner.bottomRight, inner.bottomLeft,
    )
    private val mesh = Vertices(
        VertexMode.Triangles, points,
        points.map { it + Offset(727f, 39f) }, // Portrait origin in musicians_room.
        List(points.size) { Color.White },
        listOf(
            0, 1, 5, 0, 5, 4, // Top.
            1, 2, 6, 1, 6, 5, // Right.
            2, 3, 7, 2, 7, 6, // Bottom.
            3, 0, 4, 3, 4, 7, // Left.
            4, 5, 6, 4, 6, 7, // Center.
        ),
    )

    fun draw(scope: DrawScope, walk: Float) {
        val edgeAlpha = ((1f - smoothstep(0f, .55f, walk)) * 255f).toInt()
        for (i in 0..3) mesh.colors[i] = (edgeAlpha shl 24) or 0xFFFFFF
        scope.drawIntoCanvas { it.drawVertices(mesh, BlendMode.Modulate, paint) }
    }
}

/** Coordinates shared with the courtyard cube. The gallery leans out over the courtyard. */
internal object CourtyardProjection {
    val eye = Offset(613f, 1055f)
    const val FOCAL = 445f
    private const val LEDGE = 315f
    private const val RISE = .80f
    private const val REACH = .65f

    fun balcony() = PaintedPlane.overhang(eye, FOCAL, LEDGE, RISE, REACH)

    fun flight(releaseY: Float): PaintedPlane {
        // In the air the petal travels directly from the projecting rail to the
        // musicians' rug, independent of the angle between the two painted walls.
        val rug = 1200f
        val fraction = (LEDGE - releaseY) / (rug - releaseY)
        return PaintedPlane.overhang(eye, FOCAL, rug, 1f + (RISE - 1f) * fraction, REACH * fraction)
    }
}

internal class MusiciansPerformance(
    courtyard: ImageBitmap, private val audience: BalconyAudience,
    room: ImageBitmap, figures: ImageBitmap, pick: ImageBitmap, fret: ImageBitmap,
    private val tambourine: TambourinePlayer, score: String,
) {
    private val pose = Duet(score)
    private val parts = listOf(
        PaintedPart(figures, Part.FIGURES, 80, 248, 13),
        PaintedPart(pick, Part.PICK, 116, 495, 5),
        PaintedPart(fret, Part.FRET, 437, 328, 5),
    )
    private val nearShoulder = Joint(479f, 701f)
    private val farShoulder = Joint(430f, 693f)
    private val backdrop = PortraitBackdrop(room)
    private val petals = CourtyardPetals()
    private val camera = PaintedRoomCamera(courtyard)
    private val wall = PaintedPlane.study(CourtyardProjection.eye.x, CourtyardProjection.eye.y, CourtyardProjection.FOCAL)
    private val gallery = CourtyardProjection.balcony()
    private val portrait = Rect(portraitInCourtyard, Size(musiciansCanvas.width * PORTRAIT_SCALE, musiciansCanvas.height * PORTRAIT_SCALE))
    private val balcony = Rect(370f, 130f, 1055f, 253f)
    val focal get() = camera.focal

    fun draw(
        scope: DrawScope, aperture: Rect, walk: Float, seconds: Double, entrySeconds: Float,
        direction: Offset, audienceSeconds: Double,
    ) = with(scope) {
        // The first rays register the original canvas exactly. Once through it, the
        // eye is level with the players. The balcony is overhead on that very same wall.
        val entryScale = aperture.width / portrait.width
        val entryCenter = aperture.center + (CourtyardProjection.eye - portrait.center) * entryScale
        camera.place(
            lerpPoint(entryCenter, size.center, walk),
            lerp(CourtyardProjection.FOCAL * entryScale, maxOf(size.width * .49f, size.height * 1.20f), walk),
            direction.x * walk, direction.y * walk,
        )
        camera.draw(this)
        wall.project(camera)
        gallery.project(camera)
        if (audienceSeconds >= 0.0 && gallery.visible(balcony, size)) withTransform({ transform(gallery.matrix) }) {
            audience.draw(this, audienceSeconds)
        }
        if (wall.visible(portrait, size)) withTransform({
            transform(wall.matrix)
            translate(portraitInCourtyard.x, portraitInCourtyard.y)
            scale(PORTRAIT_SCALE, PORTRAIT_SCALE, Offset.Zero)
        }) {
            pose.update(seconds, smoothstep(0f, .55f, walk))
            backdrop.draw(this, walk)
            parts.forEach { it.draw(this, pose, walk) }
            val rise = minOf(smoothstep(.84f, 2.11f, entrySeconds), smoothstep(0f, .94f, walk))
            tambourine.draw(this, rise, pose.beat, nearShoulder.displacement(pose, walk), farShoulder.displacement(pose, walk))
        }
        if (audienceSeconds >= 0.0) petals.draw(this, camera, gallery, audienceSeconds, smoothstep(.25f, .85f, walk))
    }
}
