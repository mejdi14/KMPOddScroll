package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp as lerpPoint
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.sign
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

// The 2388 × 3763 front contains the native portrait at (748, 2266).
// The camera and audience rig use one scene unit per three study pixels.
internal const val PORTRAIT_SCALE = 1f / 3f
private val portraitInCourtyard = Offset(748f, 2266f) * PORTRAIT_SCALE
internal val courtyardEye = Offset(1132f, 2784f) * PORTRAIT_SCALE
internal const val COURTYARD_FOCAL = 1410f * PORTRAIT_SCALE

private const val LEFT_WALL_X = -2311f / 1410f
private const val RIGHT_WALL_X = 2429f / 1410f
private const val REAR_WALL_Z = -1.40f
// The screen and the stair lip are on one horizontal rug. The ratio of their
// distances below the horizon gives the screen depth with the lip at Z = 1.
private const val LANDING_LIP = 2964f
private const val SCREEN_Z = (LANDING_LIP - 2784f) / (2878f - 2784f)
// The rail projects 60% of the way from the walls towards the stair lip.
// Match the front and side planes in build_room_cubes.py.
private const val RAIL_INSET = .40f * (SCREEN_Z - 1f)
internal const val BALCONY_Z = 1f + RAIL_INSET
internal const val BALCONY_WIDTH_SCALE =
    (RIGHT_WALL_X - LEFT_WALL_X + 2f * RAIL_INSET) / ((RIGHT_WALL_X - LEFT_WALL_X) * BALCONY_Z)
private const val DIVAN_X = LEFT_WALL_X - (SCREEN_Z - 1f)
private const val DIVAN_REAR_Z = REAR_WALL_Z * DIVAN_X / LEFT_WALL_X
internal const val DIVAN_CONTACT = 890f

private fun courtyardFocal(width: Float, height: Float) = maxOf(width * .52f, height * .86f)

internal fun RoomGaze.fitCourtyard(viewport: IntSize) {
    if (viewport.width == 0 || viewport.height == 0) return
    // Let even the widest view face the divan squarely. A narrow view
    // can keep turning until the sultan or the window is in frame.
    val focal = courtyardFocal(viewport.width.toFloat(), viewport.height.toFloat())
    val halfView = atan2(viewport.width * .5f, focal)
    setYawLimits(
        (atan2(LEFT_WALL_X, REAR_WALL_Z) + halfView).coerceIn(-1.95f, -PI.toFloat() / 2f),
        minOf(2.06f, atan2(RIGHT_WALL_X, REAR_WALL_Z) - halfView),
    )
}

// On the right wall increasing image X runs toward the rear, on the left
// toward the musicians. Anchor each painting at the centre of its base.
private class SideWallPainting(
    private val image: ImageBitmap, x: Float, z: Float, baseHeight: Float,
    bottomPadding: Float, pixelsPerUnit: Float,
    private val colorFilter: ColorFilter? = null,
) {
    private val plane = PaintedPlane.study(
        cx = image.width / 2f + sign(x) * z * pixelsPerUnit,
        cy = image.height - bottomPadding + (baseHeight - 370f / 1410f) * pixelsPerUnit,
        focal = abs(x) * pixelsPerUnit, yaw = sign(x) * PI.toFloat() / 2f,
    )
    private val bounds = Rect(0f, 0f, image.width.toFloat(), image.height.toFloat())

    inline fun draw(scope: DrawScope, camera: PaintedRoomCamera, details: DrawScope.() -> Unit = {}) {
        plane.project(camera)
        if (plane.visible(bounds, scope.size)) scope.withTransform({ transform(plane.matrix) }) {
            drawImage(image, colorFilter = colorFilter)
            details()
        }
    }
}

internal class MusiciansPerformance(
    courtyard: ImageBitmap, private val audience: BalconyAudience,
    private val room: ImageBitmap, figures: ImageBitmap, pick: ImageBitmap, fret: ImageBitmap,
    private val tambourine: TambourinePlayer, score: String, private val fountain: CourtyardFountain,
    private val petals: CourtyardPetals, private val tulips: ImageBitmap,
    private val wallFountain: ImageBitmap, garden: ImageBitmap, window: ImageBitmap, galata: ImageBitmap,
    private val sultan: CourtyardSultan,
) {
    private val pose = Duet(score)
    private val parts = listOf(
        PaintedPart(figures, Part.FIGURES, 80, 248, 13),
        PaintedPart(pick, Part.PICK, 116, 495, 5),
        PaintedPart(fret, Part.FRET, 437, 328, 5),
    )
    private val nearShoulder = Joint(479f, 701f)
    private val farShoulder = Joint(430f, 693f)
    private val backdrop = Rect(Offset.Zero, musiciansCanvas).let { canvas ->
        // PaintingEntry fades the full scan into the courtyard. Keep the clean plate
        // opaque under the moving figures and leave the repaired join visible.
        PaintingBackdrop(canvas, canvas.deflate(16f), Rect(65f, 235f, 666f, 975f), Offset(727f, 39f))
    }
    private val camera = PaintedRoomCamera(courtyard)
    private val wall = PaintedPlane.study(courtyardEye.x, courtyardEye.y, COURTYARD_FOCAL)
    private val portrait = Rect(portraitInCourtyard, Size(musiciansCanvas.width * PORTRAIT_SCALE, musiciansCanvas.height * PORTRAIT_SCALE))
    // The wide elevation's ledge at (3440, 2970) is (2126, 2970) in this study.
    // build_wall_layer centres the pots and leaves 128 px below their feet for shadow.
    private val tulipScale = .78f * PORTRAIT_SCALE
    private val tulipBounds = Rect(
        Offset(2126f, 2970f) * PORTRAIT_SCALE -
            Offset(tulips.width / 2f, tulips.height - 128f) * tulipScale,
        Size(tulips.width * tulipScale, tulips.height * tulipScale),
    )
    // On the rear wall screen-right runs along -X. Keep the fountain at
    // X = -1.06, just clear of the wall at Z = -1.40. The pots meet the
    // floor 36 px above the projecting step.
    private val fountainPixelsPerUnit = 1000f / .70f
    private val fountainWall = PaintedPlane.study(
        cx = wallFountain.width / 2f - 1.06f * fountainPixelsPerUnit,
        cy = wallFountain.height - 128f - 36f - fountainPixelsPerUnit * (3154f - 2784f) / 1410f,
        focal = 1.34f * fountainPixelsPerUnit, yaw = PI.toFloat(),
    )
    private val fountainBounds = Rect(0f, 0f, wallFountain.width.toFloat(), wallFountain.height.toFloat())
    // The cube carries the entire carpet. Set the divan on its outer edge
    // and leave both half posts clear, as in build_room_cubes.py.
    private val alcove = SideWallPainting(
        galata, x = DIVAN_X, z = (SCREEN_Z + DIVAN_REAR_Z) / 2f,
        baseHeight = (3154f - LANDING_LIP) / 1410f,
        bottomPadding = galata.height - DIVAN_CONTACT,
        pixelsPerUnit = galata.width / (SCREEN_Z - DIVAN_REAR_Z - 2f * .024f * SCREEN_Z),
        colorFilter = galataPalette,
    )
    private val carpetScale = (galata.height - DIVAN_CONTACT) / 80f
    // The sill clears the stone course. The bench and pots stand 0.11 units
    // in front of the tiles, at their original height and floor contact.
    private val rightWindow = SideWallPainting(
        window, x = RIGHT_WALL_X, z = -.91f, baseHeight = .17f, bottomPadding = 48f, pixelsPerUnit = 1200f,
    )
    private val rightGarden = SideWallPainting(
        garden, x = 1.613f, z = .12f, baseHeight = 0f, bottomPadding = 128f, pixelsPerUnit = 984f / .94f,
    )
    val focal get() = camera.focal
    var throwerVisible = false
        private set

    fun draw(
        scope: DrawScope, aperture: Rect, walk: Float, seconds: Double, courtyardSeconds: Double,
        direction: Offset, audienceSeconds: Double, tossSeconds: Double,
    ) = with(scope) {
        // The first rays register the original canvas exactly. Once through it, the
        // eye is level with the players, looking into the recessed gallery.
        val entryScale = aperture.width / portrait.width
        val entryCenter = aperture.center + (courtyardEye - portrait.center) * entryScale
        camera.place(
            lerpPoint(entryCenter, size.center, walk),
            lerp(COURTYARD_FOCAL * entryScale, courtyardFocal(size.width, size.height), walk),
            direction.x * walk, direction.y * walk,
        )
        camera.draw(this)
        alcove.draw(this, camera) { sultan.draw(this, courtyardSeconds, carpetScale) }
        rightWindow.draw(this, camera)
        rightGarden.draw(this, camera)
        fountainWall.project(camera)
        if (fountainWall.visible(fountainBounds, size)) withTransform({
            transform(fountainWall.matrix)
        }) {
            drawImage(wallFountain)
            fountain.drawWallFountainDetails(this, courtyardSeconds)
        }
        fountain.draw(this, camera, courtyardSeconds)
        wall.project(camera)
        // A small eye shift around the neck gives relief to the listeners against
        // the fixed rail as the visitor turns. Held petals follow the same hand.
        val lookShift = Offset(-camera.sinYaw * camera.cosPitch, camera.sinPitch) * (COURTYARD_FOCAL * .045f * walk)
        throwerVisible = BalconyToss.entries.any { wall.visibleCenter(it.group.bounds, size) }
        audience.draw(this, wall, audienceSeconds.coerceAtLeast(0.0), tossSeconds.coerceAtLeast(0.0), lookShift)
        if (wall.visible(tulipBounds, size)) withTransform({
            transform(wall.matrix)
            translate(tulipBounds.left, tulipBounds.top)
            scale(tulipScale, tulipScale, Offset.Zero)
        }) {
            drawImage(tulips)
        }
        if (wall.visible(portrait, size)) withTransform({
            transform(wall.matrix)
            translate(portraitInCourtyard.x, portraitInCourtyard.y)
            scale(PORTRAIT_SCALE, PORTRAIT_SCALE, Offset.Zero)
        }) {
            pose.update(seconds, smoothstep(0f, .55f, walk))
            backdrop.draw(this, room, edgeAlpha = 0f)
            parts.forEach { it.draw(this, pose, walk) }
            val rise = minOf(smoothstep(.84f, 2.11f, courtyardSeconds.toFloat()), smoothstep(0f, .94f, walk))
            tambourine.draw(this, rise, pose.beat, nearShoulder.displacement(pose, walk), farShoulder.displacement(pose, walk))
        }
        if (tossSeconds >= 0.0) {
            petals.draw(this, wall, tossSeconds, smoothstep(.25f, .85f, walk),
                lookShift * THROW_HAND_RELIEF)
        }
    }
}
