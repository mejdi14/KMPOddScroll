package io.github.mejdi14.oddscroll.hangerrail

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import io.github.mejdi14.oddscroll.internal.softCopy
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/*
 * The rail and its camera, in ticket widths, y up and the hooks at 0. Fitted
 * to the clamps in four frames of the reference, forty of them, which it
 * places within a pixel or two: twelve hangers round a loop with two half
 * turns at the ends, seen from 9.37 widths off a point below the rail.
 */
private const val HANGERS = 12
private const val PITCH = 1.95f
private const val BEND = 2.187f
private const val STRAIGHT = 4.828f
private const val EYE_DISTANCE = 9.372f
private const val LOOK_Y = -1.21f

/** Off to the side the eye starts on, so the loop fills the frame either way of its front. */
private const val LOOK_X = 0.79f

/** Focal length, in frame heights — or widths, where the frame is a tall one. */
private const val FOCAL_HEIGHTS = 1.307f
private const val FOCAL_WIDTHS = 1.62f

/** Nothing nearer the eye than this is drawn. */
private const val NEAR = 0.35f

// The two tubes, the hangers riding the lower one.
private const val CHROME_Y = 0.252f
private const val CHROME_R = 0.07f
private const val BLACK_Y = 0.12f
private const val BLACK_R = 0.043f
private const val POLE_TOP = 8f

// The hanger and the ticket, down from the hook.
internal const val RING_R = 0.093f
internal const val APEX_Y = -0.334f
internal const val BAR_Y = -0.612f
internal const val ARM = 0.525f
internal const val WIRE = 0.023f
private const val TICKET_TOP = -0.645f
private const val BAG_OVER = 0.085f

/** The bag-and-wire picture's box, either side of the hook and above it. */
internal const val COVER_HALF = 0.66f
internal const val COVER_TOP = 0.03f

// The floor, and which way the light throws a shadow onto it.
private const val FLOOR_Y = -5f
private const val SHADE_X = -0.6f
private const val SHADE_Z = 0.22f
private const val GRID_Y = 3f

/** How dark a ticket is on the side away from the light. */
private const val SHADE = 0.855f
private const val SHADES = 9

/** How far out from the ticket the bag stands, by how far down it is. */
private val BAG_ROWS = floatArrayOf(0f, 0.012f, 0.035f, 0.065f, 0.1f, 0.14f, 0.185f, 0.24f, 0.42f, 0.65f, 0.88f, 1f)
private val BAG_HALF =
    floatArrayOf(0.07f, 0.115f, 0.18f, 0.258f, 0.342f, 0.428f, 0.505f, 0.55f, 0.57f, 0.578f, 0.585f, 0.59f)
private val BAG_DEEP =
    floatArrayOf(0.012f, 0.018f, 0.028f, 0.039f, 0.05f, 0.06f, 0.068f, 0.075f, 0.088f, 0.085f, 0.05f, 0.012f)

internal const val NO_HANGER = Int.MIN_VALUE

/** The half width of the bag [t] of the way down it, for the picture of it. */
internal fun bagHalf(t: Float): Float {
    for (i in 1 until BAG_ROWS.size) {
        if (t <= BAG_ROWS[i]) {
            val k = (t - BAG_ROWS[i - 1]) / (BAG_ROWS[i] - BAG_ROWS[i - 1])
            return BAG_HALF[i - 1] + (BAG_HALF[i] - BAG_HALF[i - 1]) * k
        }
    }
    return BAG_HALF.last()
}

internal fun ticketBottom(ratio: Float): Float = TICKET_TOP - 1f / ratio
internal fun bagBottom(ratio: Float): Float = ticketBottom(ratio) - BAG_OVER

/**
 * Everything on screen, worked out in the world and drawn back to front.
 *
 * The loop is convex and the eye outside it, so a line of sight crosses it
 * twice at most: its far wall, whole, then its near one. That is the only
 * sorting the scene needs — far rail, far hangers, near rail, near hangers.
 *
 * The rail, the poles and their shadows only change with the eye, so their
 * paths are kept until it moves.
 */
internal class HangerRailScene {
    private var width = -1f
    private var height = -1f
    private var zoom = 1f
    private var yaw = Float.NaN
    private var pitch = Float.NaN
    private var ratio = 0.8f

    /** Length of each straight, and once round. */
    private var straight = STRAIGHT
    private var around = HANGERS * PITCH
    private var slots = HANGERS
    private var pitchWorld = PITCH

    // The eye: where it is, and its right, up and forward.
    private var ex = 0f; private var ey = 0f; private var ez = 0f
    private var rx = 1f; private var rz = 0f
    private var ux = 0f; private var uy = 1f; private var uz = 0f
    private var fx = 0f; private var fy = 0f; private var fz = -1f
    private var focal = 1f
    private var cx = 0f
    private var cy = 0f

    // Last projected point.
    private var px = 0f
    private var py = 0f

    /** Pixels of drag to a radian round the rail that keep the scene under the finger. */
    val orbitPx: Float get() = max(focal, 1f)

    // Last point looked up along the loop: where, and which way the rail runs.
    private var lx = 0f; private var lz = 0f
    private var tx = 1f; private var tz = 0f

    // Kept until the eye moves.
    private val farRail = Mesh()
    private val nearRail = Mesh()
    private val farPoles = Poles()
    private val nearPoles = Poles()
    private val posts = Poles()
    private val floorLines = ArrayList<Offset>()
    private val floorMatrix = Matrix()

    // The floor's shadow, in the floor's own plane: painted when the rail
    // changes length, and only looked at from somewhere else after that.
    private var floorShade: ImageBitmap? = null
    private var ticketShade: ImageBitmap? = null
    private var shadeColor = Color.Unspecified
    private var shadeFilter: ColorFilter? = null
    private var shadeFor = -1f
    private var shadeUnit = 1f
    private var shadeX0 = 0f
    private var shadeZ0 = 0f

    // Stand-ins for the meshes, where the screen does not take them.
    private val flats = HashMap<Any, ImageBitmap>()

    private var horizon = 0f

    // Where each hanger's ticket was last drawn, for taps.
    private var quads = FloatArray(0)
    private var depths = FloatArray(0)
    private var order = IntArray(0)
    private var frames = emptyArray<HangerFrame>()

    private val matrix = Matrix()
    private val corners = FloatArray(8)
    private val scratch = Path()
    private val shades = Array(SHADES) {
        val k = SHADE + (1f - SHADE) * it / (SHADES - 1)
        if (it == SHADES - 1) null else ColorFilter.tint(Color(k, k, min(1f, k * 1.01f)), BlendMode.Modulate)
    }

    /** How many hangers it takes to carry [items] and still go all the way round. */
    fun hangersFor(items: Int): Int = items * ceil(HANGERS / items.toFloat()).toInt()

    fun fit(w: Float, h: Float, state: HangerRailScrollState, zoom: Float, ratio: Float) {
        val count = state.slotCount
        if (w == width && h == height && zoom == this.zoom && ratio == this.ratio &&
            state.yaw == yaw && state.pitch == pitch && count == slots && quads.isNotEmpty()
        ) return
        width = w
        height = h
        this.zoom = zoom
        this.ratio = ratio
        yaw = state.yaw
        pitch = state.pitch
        if (count != slots || quads.isEmpty()) {
            slots = count
            quads = FloatArray(count * 8)
            depths = FloatArray(count)
            order = IntArray(count)
            frames = Array(count) { HangerFrame() }
        }
        // More hangers make the straights longer; fewer than a loop's worth
        // never happens, since the items are hung again to fill it.
        around = count * PITCH
        straight = max((around - 2f * PI.toFloat() * BEND) / 2f, 0f)
        pitchWorld = around / count

        focal = min(h * FOCAL_HEIGHTS, w * FOCAL_WIDTHS) * zoom
        cx = w / 2f
        cy = h / 2f
        // A longer rail is looked at nearer its end, so the front of it stays
        // where it is however many hangers stretch away behind.
        val extra = (straight - STRAIGHT) / 2f * cos(yaw)
        ex = LOOK_X + EYE_DISTANCE * cos(pitch) * sin(yaw)
        ey = LOOK_Y + EYE_DISTANCE * sin(pitch)
        ez = extra + EYE_DISTANCE * cos(pitch) * cos(yaw)
        fx = -cos(pitch) * sin(yaw); fy = -sin(pitch); fz = -cos(pitch) * cos(yaw)
        val rl = hypot(fx, fz)
        rx = -fz / rl; rz = fx / rl
        ux = -rz * fy; uy = rz * fx - rx * fz; uz = rx * fy

        horizon = cy - focal * tan(pitch)
        flats.clear()
        buildRail()
        buildPoles()
        buildFloor()
    }

    /** Puts a world point at ([px], [py]), and returns how far in front of the eye it is. */
    private fun project(x: Float, y: Float, z: Float): Float {
        val vx = x - ex
        val vy = y - ey
        val vz = z - ez
        val d = vx * fx + vy * fy + vz * fz
        if (d < NEAR) return d
        px = cx + focal * (vx * rx + vz * rz) / d
        py = cy - focal * (vx * ux + vy * uy + vz * uz) / d
        return d
    }

    /**
     * The point [s] along the loop from the front of it, the near end, going
     * off to the right. The rail's outward side is always on its left.
     */
    private fun along(s: Float) {
        var d = s % around
        if (d < 0f) d += around
        val half = straight / 2f
        val quarter = PI.toFloat() * BEND / 2f
        if (d >= around - quarter) d -= around
        when {
            d < quarter -> bend(d / BEND, half)
            d < quarter + straight -> {
                lx = BEND; lz = half - (d - quarter)
                tx = 0f; tz = -1f
            }
            d < 3f * quarter + straight -> bend(PI.toFloat() / 2f + (d - quarter - straight) / BEND, -half)
            else -> {
                lx = -BEND; lz = -half + (d - 3f * quarter - straight)
                tx = 0f; tz = 1f
            }
        }
    }

    private fun bend(a: Float, z: Float) {
        lx = BEND * sin(a); lz = z + BEND * cos(a)
        tx = cos(a); tz = -sin(a)
    }

    /** Whether the rail at the last point looked up has its outward side to the eye. */
    private fun facing(): Boolean = -tz * (ex - lx) + tx * (ez - lz) > 0f

    // --- the rail --------------------------------------------------------------

    /**
     * Both tubes, all the way round, as the half of each that faces the eye.
     * Where the loop turns away from the eye it passes from one wall's mesh to
     * the other's at the same points, so there is no join to see.
     */
    private fun buildRail() {
        nearRail.clear()
        farRail.clear()
        stations()
        tube(CHROME_Y, CHROME_R, CHROME, lively = true)
        tube(BLACK_Y, BLACK_R, BLACK, lively = false)
    }

    /** Distances along the loop to cut the rail at: often round the bends, seldom along the straights. */
    private fun stations() {
        val quarter = PI.toFloat() * BEND / 2f
        val ends = floatArrayOf(-quarter, quarter, quarter + straight, 3f * quarter + straight, around - quarter)
        cuts.clear()
        for (part in 0 until 4) {
            val length = ends[part + 1] - ends[part]
            val n = if (part % 2 == 0) BEND_CUTS else max(ceil(length / 1.2f).toInt(), 1)
            for (i in 0 until n) cuts.add(ends[part] + length * i / n)
        }
        cuts.add(ends[4])
        cutsNear = BooleanArray(cuts.size) {
            along(cuts[it])
            facing()
        }
    }

    /**
     * Whether the cut at [i] belongs to a wall. Where the loop turns away the
     * two overlap, the far one by more, as it is behind: end on, the halves of
     * the tube that face the eye do not quite meet.
     */
    private fun onWall(i: Int, near: Boolean): Boolean {
        val n = cuts.size - 1
        val past = if (near) 1 else 5
        for (k in -past..past) if (cutsNear[(i + k + n) % n] == near) return true
        return false
    }

    private val cuts = ArrayList<Float>()
    private var cutsNear = BooleanArray(0)

    private fun tube(y: Float, r: Float, shine: Shine, lively: Boolean) {
        val rows = shine.size + 2
        val half = PI.toFloat() / 2f
        var lastNear = -1
        var lastFar = -1
        for (i in cuts.indices) {
            along(cuts[i])
            val d = project(lx, y, lz)
            if (d < NEAR * 2f) {
                lastNear = -1
                lastFar = -1
                continue
            }
            val mx = px
            val my = py
            // Towards the eye, square to the tube; and the way across it.
            var vx = ex - lx
            var vy = ey - y
            var vz = ez - lz
            val down = vx * tx + vz * tz
            vx -= down * tx
            vz -= down * tz
            val vl = sqrt(vx * vx + vy * vy + vz * vz)
            vx /= vl; vy /= vl; vz /= vl
            val wx = -tz * vy
            val wy = tz * vx - tx * vz
            val wz = tx * vy

            // The bands are fixed to how far the surface faces up, so which
            // way round the tube each falls depends on how it is looked at.
            val round = atan2(vx, vz)
            val sway = if (lively) chromeSway(round) else 0f
            val dim = if (lively) chromeDim(round) else 0f

            fun row(mesh: Mesh): Int {
                val start = mesh.size
                // Up is the other way across the tube on the other wall.
                val up = if (mesh === nearRail) -1f else 1f
                val tilt = atan2(vy, wy * up)
                for (k in 0 until rows) {
                    val band = (k - 1).coerceIn(0, shine.size - 1)
                    val edge = k == 0 || k == rows - 1
                    val rise = 1f - 2f * (shine.at[band] - sway)
                    // Both ends of it sit on the outline, whatever is there.
                    val a = when {
                        k <= 1 -> half
                        k >= rows - 2 -> -half
                        else -> (asin(rise.coerceIn(-1f, 1f)) - tilt).coerceIn(-half, half)
                    }
                    val c = cos(a)
                    val s = sin(a) * up
                    val nx = vx * c + wx * s
                    val ny = vy * c + wy * s
                    val nz = vz * c + wz * s
                    project(lx + nx * r, y + ny * r, lz + nz * r)
                    if (edge) {
                        val l = max(hypot(px - mx, py - my), 1e-3f)
                        mesh.point(px + (px - mx) / l * FEATHER, py + (py - my) / l * FEATHER, shine.edge(band, dim))
                    } else {
                        mesh.point(px, py, shine.color(band, dim))
                    }
                }
                return start
            }
            if (onWall(i, near = true)) {
                val at = row(nearRail)
                if (lastNear >= 0) nearRail.join(lastNear, at, rows)
                lastNear = at
            } else {
                lastNear = -1
            }
            if (onWall(i, near = false)) {
                val at = row(farRail)
                if (lastFar >= 0) farRail.join(lastFar, at, rows)
                lastFar = at
            } else {
                lastFar = -1
            }
        }
    }

    /** Draws a mesh, or a picture of it where the screen would leave it out. */
    private fun DrawScope.drawMesh(mesh: Mesh) {
        if (meshesOnScreen) {
            drawIntoCanvas { mesh.draw(it) }
        } else {
            val flat = flats.getOrPut(mesh) {
                paint(ceil(width).toInt().coerceAtLeast(1), ceil(height).toInt().coerceAtLeast(1)) {
                    drawIntoCanvas { mesh.draw(it) }
                }
            }
            drawImage(flat)
        }
    }

    // --- what holds it up ------------------------------------------------------

    /**
     * Poles, and the plates at their feet. Each plate keeps its faces to itself:
     * a path of one convex face is filled on the GPU, one of many is not.
     */
    private class Poles {
        val shafts = Mesh()
        val plates = ArrayList<List<Path>>()
        private var used = 0

        fun plate(): List<Path> {
            if (used == plates.size) plates.add(List(PLATE_TONES.size) { Path() })
            return plates[used++]
        }

        fun rewind() {
            shafts.clear()
            for (plate in plates) plate.forEach { it.rewind() }
            used = 0
        }
    }

    private fun buildPoles() {
        farPoles.rewind()
        nearPoles.rewind()
        posts.rewind()
        val foot = CHROME_Y + CHROME_R
        eachPole { s ->
            along(s)
            val into = if (facing()) nearPoles else farPoles
            pole(into, lx - tx * 0.045f, lz - tz * 0.045f, foot, 0.036f)
            pole(into, lx + tx * 0.05f, lz + tz * 0.05f, foot, 0.022f)
            box(into.plate(), lx, foot + 0.012f, lz, tx, tz, 0.17f, 0.018f, 0.075f)
        }
        // The two the drive hangs from, inside the loop and clear of the rail.
        for (side in POSTS.indices step 2) {
            val x = POSTS[side]
            val z = POSTS[side + 1]
            pole(posts, x, z, 0.95f, 0.085f)
            pole(posts, x + 0.15f, z, 0.95f, 0.034f)
            box(posts.plate(), x + 0.1f, 0.93f, z, 0.94f, -0.34f, 0.3f, 0.032f, 0.12f)
        }
    }

    /** Poles stand where the straights meet the bends, and along a longer rail between. */
    private inline fun eachPole(at: (Float) -> Unit) {
        val quarter = PI.toFloat() * BEND / 2f
        val spans = max((straight / STRAIGHT).roundToInt(), 1)
        for (i in 0..spans) {
            at(quarter + straight * i / spans)
            at(3f * quarter + straight + straight * i / spans)
        }
    }

    private fun pole(into: Poles, x: Float, z: Float, from: Float, r: Float) {
        val d0 = project(x, from, z)
        if (d0 < NEAR) return
        val x0 = px
        val y0 = py
        val d1 = project(x, POLE_TOP, z)
        if (d1 < NEAR) return
        val x1 = px
        val y1 = py
        val w0 = r * focal / d0
        val w1 = r * focal / d1
        // Both ends alike, so the shine runs straight up it.
        val mesh = into.shafts
        val rows = POLE.size + 2
        val start = mesh.size
        for (end in 0..1) {
            val x = if (end == 0) x0 else x1
            val w = if (end == 0) w0 else w1
            for (k in 0 until rows) {
                val band = (k - 1).coerceIn(0, POLE.size - 1)
                val turn = POLE.at[band] * 2f - 1f
                val past = if (k == 0) -FEATHER else if (k == rows - 1) FEATHER else 0f
                mesh.point(x + w * turn + past, if (end == 0) y0 else y1, if (past == 0f) POLE.color(band, 0f) else POLE.edge(band, 0f))
            }
        }
        mesh.join(start, start + rows, rows)
    }

    /**
     * A box lined up with the rail, its faces towards the eye added to
     * [into]: top and bottom, along, and across.
     */
    private fun box(
        into: List<Path>, x: Float, y: Float, z: Float, ax: Float, az: Float,
        long: Float, tall: Float, deep: Float,
    ) {
        val ox = -az
        val oz = ax
        val vx = ex - x
        val vz = ez - z
        // Top or bottom, whichever is seen.
        if (abs(ey - y) > tall) {
            val v = if (ey > y) tall else -tall
            face(into[0], x, y, z, ax * long, 0f, az * long, ox * deep, 0f, oz * deep, 0f, v, 0f)
        }
        val across = vx * ax + vz * az
        if (abs(across) > long) {
            val s = if (across > 0f) long else -long
            face(into[2], x, y, z, ox * deep, 0f, oz * deep, 0f, tall, 0f, ax * s, 0f, az * s)
        }
        val out = vx * ox + vz * oz
        if (abs(out) > deep) {
            val s = if (out > 0f) deep else -deep
            face(into[1], x, y, z, ax * long, 0f, az * long, 0f, tall, 0f, ox * s, 0f, oz * s)
        }
    }

    private fun face(
        into: Path, x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, ox: Float, oy: Float, oz: Float,
    ) {
        for (k in 0 until 4) {
            val a = if (k == 0 || k == 3) -1f else 1f
            val b = if (k < 2) -1f else 1f
            if (project(x + ox + ax * a + bx * b, y + oy + ay * a + by * b, z + oz + az * a + bz * b) < NEAR) return
            corners[k * 2] = px
            corners[k * 2 + 1] = py
        }
        into.quad(corners)
    }

    private fun DrawScope.drawPoles(poles: Poles) {
        drawMesh(poles.shafts)
        for (plate in poles.plates) for ((k, tone) in PLATE_TONES.withIndex()) drawPath(plate[k], tone)
    }

    // --- the floor -------------------------------------------------------------

    private fun buildFloor() {
        floorLines.clear()
        val from = -FLOOR_REACH
        for (i in 0..(2 * FLOOR_REACH)) {
            val at = (from + i).toFloat()
            line(at, -FLOOR_REACH.toFloat(), at, FLOOR_REACH.toFloat())
            line(-FLOOR_REACH.toFloat(), at, FLOOR_REACH.toFloat(), at)
        }
    }

    /**
     * Paints the shadow of everything that keeps still, seen from straight
     * above and softened. It never depends on the eye, so a frame only has to
     * lay one picture on the floor. Painted white and given its colour as it
     * is drawn, or the sums of the blur would round it off its hue.
     */
    private fun paintShade() {
        val color = Color.White
        val endZ = straight / 2f + 1.9f
        val margin = 0.6f
        shadeX0 = shadeX(-GRID_HALF, GRID_Y) - margin
        shadeZ0 = min(shadeZ(-endZ, GRID_Y), shadeZ(-straight / 2f - BEND, CHROME_Y)) - margin
        val wide = shadeX(BEND, CHROME_Y) + margin - shadeX0
        val deep = shadeZ(endZ, GRID_Y) + margin - shadeZ0
        val unit = min(SHADE_UNIT, SHADE_MOST / max(wide, deep))
        shadeUnit = unit
        val w = ceil(wide * unit).toInt()
        val h = ceil(deep * unit).toInt()

        fun DrawScope.beam(x0: Float, z0: Float, x1: Float, z1: Float, half: Float) = drawLine(
            color, Offset((x0 - shadeX0) * unit, (z0 - shadeZ0) * unit),
            Offset((x1 - shadeX0) * unit, (z1 - shadeZ0) * unit), half * 2f * unit,
        )
        val sharp = paint(w, h) {
            // The rail is the shape it is, only moved.
            val at = Offset((shadeX(-BEND, CHROME_Y) - shadeX0) * unit, (shadeZ(-straight / 2f - BEND, CHROME_Y) - shadeZ0) * unit)
            drawRoundRect(
                color = color,
                topLeft = at,
                size = Size(2f * BEND * unit, (straight + 2f * BEND) * unit),
                cornerRadius = CornerRadius(BEND * unit),
                style = Stroke(0.16f * unit),
            )
            // What holds it up, and the lattice overhead that holds that.
            eachPole { s ->
                along(s)
                beam(
                    shadeX(lx, CHROME_Y), shadeZ(lz, CHROME_Y), shadeX(lx, GRID_Y), shadeZ(lz, GRID_Y), 0.055f,
                )
            }
            for (i in 0..3) {
                val x = shadeX((-1f + 2f * i / 3f) * (GRID_HALF - 0.5f), GRID_Y)
                beam(x, shadeZ(-endZ, GRID_Y), x, shadeZ(endZ, GRID_Y), 0.065f)
            }
            val bars = max((2f * endZ / 1.25f).roundToInt(), 2)
            for (i in 0..bars) {
                val z = shadeZ((-1f + 2f * i / bars) * (endZ - 0.5f), GRID_Y)
                beam(shadeX(-GRID_HALF, GRID_Y), z, shadeX(GRID_HALF, GRID_Y), z, 0.065f)
            }
        }
        floorShade = soften(sharp, unit)

        // A ticket's, with room round it for its own edge to fade.
        val tw = ((1f + 2f * TICKET_FADE) * SHADE_UNIT).roundToInt()
        val th = ((1f / ratio + 2f * TICKET_FADE) * SHADE_UNIT).roundToInt()
        val inset = TICKET_FADE * SHADE_UNIT
        val hard = paint(tw, th) {
            drawRect(color, Offset(inset, inset), Size(tw - 2f * inset, th - 2f * inset))
        }
        ticketShade = soften(hard, SHADE_UNIT)
    }

    /** A few small blurs over each other come out smooth where one large one shows its steps. */
    private fun soften(source: ImageBitmap, unit: Float): ImageBitmap {
        var at = source
        for (share in SOFTENS) at = softCopy(at, source.width, source.height, SHADE_SOFT * unit * share)
        return at.finished()
    }

    /** The map from a pixel of the floor's shadow to the screen, straight from the camera. */
    private fun floorTo(out: Matrix) {
        val u = 1f / shadeUnit
        out.reset()
        // Across the picture is x in the world, and down it z.
        for (axis in 0..1) {
            val dx = if (axis == 0) u else 0f
            val dz = if (axis == 0) 0f else u
            val d = dx * fx + dz * fz
            out[axis, 0] = cx * d + focal * (dx * rx + dz * rz)
            out[axis, 1] = cy * d - focal * (dx * ux + dz * uz)
            out[axis, 3] = d
        }
        val vx = shadeX0 - ex
        val vy = FLOOR_Y - ey
        val vz = shadeZ0 - ez
        val d = vx * fx + vy * fy + vz * fz
        out[3, 0] = cx * d + focal * (vx * rx + vz * rz)
        out[3, 1] = cy * d - focal * (vx * ux + vy * uy + vz * uz)
        out[3, 3] = d
    }

    private fun shadeX(x: Float, y: Float) = x + SHADE_X * (y - FLOOR_Y)
    private fun shadeZ(z: Float, y: Float) = z + SHADE_Z * (y - FLOOR_Y)

    /** A line across the floor, cut off where it passes the eye. */
    private fun line(x0: Float, z0: Float, x1: Float, z1: Float) {
        val d0 = (x0 - ex) * fx + (FLOOR_Y - ey) * fy + (z0 - ez) * fz
        val d1 = (x1 - ex) * fx + (FLOOR_Y - ey) * fy + (z1 - ez) * fz
        val least = NEAR * 2f
        if (d0 < least && d1 < least) return
        val a = if (d0 < least) (least - d0) / (d1 - d0) else 0f
        val b = if (d1 < least) (least - d0) / (d1 - d0) else 1f
        project(x0 + (x1 - x0) * a, FLOOR_Y, z0 + (z1 - z0) * a)
        floorLines.add(Offset(px, py))
        project(x0 + (x1 - x0) * b, FLOOR_Y, z0 + (z1 - z0) * b)
        floorLines.add(Offset(px, py))
    }

    private fun DrawScope.drawFloor(background: Color, shadow: Color) {
        val lines = lerp(background, shadow, 0.4f)
        drawPoints(
            points = floorLines,
            pointMode = PointMode.Lines,
            brush = Brush.verticalGradient(
                0f to lines.copy(alpha = 0f), 1f to lines,
                startY = horizon + (height - horizon) * 0.06f, endY = max(height, horizon + 1f),
            ),
            strokeWidth = max(1f, density * 0.6f),
        )
        if (shadeFor != around || shadeColor != shadow || ticketShade == null) {
            shadeFor = around
            shadeColor = shadow
            shadeFilter = ColorFilter.tint(shadow)
            paintShade()
        }
        floorShade?.let { shade ->
            floorTo(floorMatrix)
            withTransform({ transform(floorMatrix) }) { drawImage(shade, colorFilter = shadeFilter, filterQuality = FilterQuality.Low) }
        }
        ticketShade?.let { shade ->
            for (slot in 0 until slots) {
                if (onFloor(frames[slot])) drawImageOn(corners, shade, shadeFilter)
            }
        }
    }

    /** Where a ticket's shadow falls, with the room round it, into [corners]. */
    private fun onFloor(frame: HangerFrame): Boolean {
        val top = TICKET_TOP + TICKET_FADE
        val foot = ticketBottom(ratio) - TICKET_FADE
        val half = 0.5f + TICKET_FADE
        for (k in 0 until 4) {
            frame.place(if (k == 0 || k == 3) -half else half, if (k < 2) top else foot, 0f)
            if (project(shadeX(frame.x, frame.y), FLOOR_Y, shadeZ(frame.z, frame.y)) < NEAR * 3f) return false
            corners[k * 2] = px
            corners[k * 2 + 1] = py
        }
        return true
    }

    // --- the hangers -----------------------------------------------------------

    /** How one hanger stands this frame. */
    private class HangerFrame {
        // The hook, the way the hanger runs, and the lean.
        var hx = 0f
        var hz = 0f
        var ax = 1f
        var az = 0f
        var c = 1f
        var s = 0f

        // Which way the rail runs, for the clamp, which neither leans nor turns.
        var railX = 1f
        var railZ = 0f
        var near = true
        var depth = 0f

        var x = 0f
        var y = 0f
        var z = 0f

        /** Puts a point [a] along the hanger, [down] from the hook and [out] from its face in the world. */
        fun place(a: Float, down: Float, out: Float) {
            val across = a * c - down * s
            y = a * s + down * c
            x = hx + ax * across - az * out
            z = hz + az * across + ax * out
        }
    }

    fun draw(
        scope: DrawScope,
        state: HangerRailScrollState,
        tickets: List<MipImage>,
        edges: List<Color>,
        cover: HangerCover,
        background: Color,
        shadow: Color,
    ) = with(scope) {
        val position = state.position
        for (slot in 0 until slots) {
            val frame = frames[slot]
            along((slot - position % slots) * pitchWorld)
            frame.hx = lx
            frame.hz = lz
            frame.railX = tx
            frame.railZ = tz
            frame.near = facing()
            val twist = state.twist(slot)
            frame.ax = tx * cos(twist) - tz * sin(twist)
            frame.az = tx * sin(twist) + tz * cos(twist)
            val lean = state.lean(slot)
            frame.c = cos(lean)
            frame.s = sin(lean)
            frame.depth = (lx - ex) * fx - ey * fy + (lz - ez) * fz
            depths[slot] = NOT_DRAWN
            order[slot] = slot
        }
        // Furthest first. The order hardly changes between frames and there
        // are few of them, so this is all the sorting it needs.
        for (i in 1 until slots) {
            val at = order[i]
            var j = i - 1
            while (j >= 0 && frames[order[j]].depth < frames[at].depth) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = at
        }

        drawFloor(background, shadow)
        for (wall in 0..1) {
            val near = wall == 1
            if (near) drawPoles(posts)
            drawPoles(if (near) nearPoles else farPoles)
            drawMesh(if (near) nearRail else farRail)
            for (slot in order) {
                if (frames[slot].near != near) continue
                val item = slot % tickets.size
                drawHanger(slot, frames[slot], tickets[item], edges[item], cover, background)
            }
        }
    }

    private fun DrawScope.drawHanger(
        slot: Int,
        frame: HangerFrame,
        ticket: MipImage,
        edge: Color,
        cover: HangerCover,
        background: Color,
    ) {
        if (frame.depth < NEAR * 2f) return
        val scale = focal / frame.depth
        project(frame.hx, -1.2f, frame.hz)
        val reach = scale * 1.6f
        if (px + reach < 0f || px - reach > width || py + reach < 0f || py - reach > height) return

        drawClamp(frame, scale)

        // Which face is to the eye, and how squarely.
        frame.place(0f, -1.25f, 0f)
        val vx = ex - frame.x
        val vy = ey - frame.y
        val vz = ez - frame.z
        val square = (-frame.az * vx + frame.ax * vz) / sqrt(vx * vx + vy * vy + vz * vz)
        val flip = if (square < 0f) -1f else 1f
        val edgeOn = 1f - smoothstep(0.03f, 0.16f, abs(square))

        drawBag(frame, background, edgeOn, scale)

        // The ticket, print the right way round on whichever face is seen.
        val top = TICKET_TOP
        val foot = ticketBottom(ratio)
        if (place(frame, -0.5f * flip, 0.5f * flip, top, foot)) {
            corners.copyInto(quads, slot * 8)
            depths[slot] = frame.depth
            val lit = flip * (-frame.az * LIGHT_X + frame.ax * LIGHT_Z)
            val shade = (smoothstep(-0.1f, 0.75f, lit) * (SHADES - 1)).roundToInt()
            drawImageOn(corners, ticket.at(scale * max(abs(square), 0.4f)), shades[shade])
            if (edgeOn > 0f) {
                frame.place(0f, top, 0f)
                project(frame.x, frame.y, frame.z)
                val x0 = px
                val y0 = py
                frame.place(0f, foot, 0f)
                project(frame.x, frame.y, frame.z)
                drawLine(edge, Offset(x0, y0), Offset(px, py), max(0.009f * scale, 1f), alpha = edgeOn)
            }
        }

        // Square on, the wire is a picture. Turned away that would go as thin
        // as the turn makes it, where wire is as thick from any side, so it
        // is bent there in lines of its own.
        val flat = smoothstep(0.42f, 0.6f, abs(square))
        if (flat < 1f) drawWire(frame, scale)
        if (!place(frame, -COVER_HALF * flip, COVER_HALF * flip, COVER_TOP, bagBottom(ratio) - 0.02f)) return
        val size = scale * max(abs(square), 0.45f)
        if (flat > 0f) drawImageOn(corners, cover.wire.at(size), null, flat)
        drawImageOn(corners, cover.bag.at(size), null)

        // The plastic flashes as it turns through the light.
        val l = sqrt(vx * vx + vz * vz)
        val nx = -frame.az * flip
        val nz = frame.ax * flip
        val back = 2f * (nx * vx + nz * vz) / l
        val toLight = (back * nx - vx / l) * SHEEN_X + (back * nz - vz / l) * SHEEN_Z
        val sheen = smoothstep(0.55f, 1f, toLight) * smoothstep(0.1f, 0.4f, abs(square))
        if (sheen > 0.01f) drawImageOn(corners, cover.sheen.at(size), null, sheen)
    }

    /** The hanger as wire: the hook, the shank and the arms, followed through the world. */
    private fun DrawScope.drawWire(frame: HangerFrame, scale: Float) {
        fun to(i: Int, a: Float, y: Float) {
            frame.place(a, y, 0f)
            project(frame.x, frame.y, frame.z)
            hookX[i] = px
            hookY[i] = py
        }
        wire.clear()
        scratch.rewind()
        val w = WIRE * scale
        for (arm in 0 until 3) {
            to(0, if (arm == 2) -ARM else 0f, if (arm == 2) BAR_Y else APEX_Y)
            to(1, if (arm == 1) -ARM else ARM, BAR_Y)
            strand(2, w, 0.4f * w)
        }
        val r = RING_R - WIRE / 2f
        for (i in 0..HOOK_STEPS) {
            val a = (172f + 278f * i / HOOK_STEPS) * PI.toFloat() / 180f
            to(i, r * cos(a), -RING_R - r * sin(a))
        }
        to(HOOK_STEPS + 1, 0f, APEX_Y)
        strand(HOOK_STEPS + 2, w, 0f)
        if (meshesOnScreen) {
            drawIntoCanvas { wire.draw(it) }
        } else {
            drawPath(scratch, WIRE_DARK, style = Stroke(w, join = StrokeJoin.Round))
            drawPath(scratch, WIRE_MID, style = Stroke(w * 0.68f, join = StrokeJoin.Round))
            drawPath(scratch, WIRE_LIGHT, style = Stroke(w * 0.24f, join = StrokeJoin.Round))
        }
    }

    /** A length of wire [w] thick through the first [n] hook points, run on by [past] at both ends. */
    private fun strand(n: Int, w: Float, past: Float) {
        if (!meshesOnScreen) {
            for (i in 0 until n) if (i == 0) scratch.moveTo(hookX[0], hookY[0]) else scratch.lineTo(hookX[i], hookY[i])
            return
        }
        val half = max(w / 2f, 0.6f)
        val rows = STRAND_AT.size + 2
        for (i in 0 until n) {
            // Square to the wire, and at a corner halfway between its two sides.
            val a = max(i - 1, 0)
            val b = min(i + 1, n - 1)
            val inX = hookX[i] - hookX[a]
            val inY = hookY[i] - hookY[a]
            val outX = hookX[b] - hookX[i]
            val outY = hookY[b] - hookY[i]
            val inL = max(hypot(inX, inY), 1e-3f)
            val outL = max(hypot(outX, outY), 1e-3f)
            var dx = inX / inL + outX / outL
            var dy = inY / inL + outY / outL
            val l = max(hypot(dx, dy), 1e-3f)
            dx /= l
            dy /= l
            val wide = if (i == 0 || i == n - 1) 1f else min(2f / l, 1.6f)
            val on = if (i == 0) -past else if (i == n - 1) past else 0f
            val x = hookX[i] + dx * on
            val y = hookY[i] + dy * on
            for (k in 0 until rows) {
                val band = (k - 1).coerceIn(0, STRAND_AT.lastIndex)
                val edge = if (k == 0) -FEATHER else if (k == rows - 1) FEATHER else 0f
                val off = STRAND_AT[band] * half * wide + edge
                wire.point(x - dy * off, y + dx * off, if (edge == 0f) STRAND[band] else STRAND[band].copy(alpha = 0f))
            }
            if (i > 0) wire.join(wire.size - 2 * rows, wire.size - rows, rows)
        }
    }

    /** The four corners of a piece of the hanger's plane, into [corners]. */
    private fun place(frame: HangerFrame, left: Float, right: Float, top: Float, foot: Float): Boolean {
        for (k in 0 until 4) {
            frame.place(if (k == 0 || k == 3) left else right, if (k < 2) top else foot, 0f)
            if (project(frame.x, frame.y, frame.z) < NEAR) return false
            corners[k * 2] = px
            corners[k * 2 + 1] = py
        }
        return true
    }

    private fun DrawScope.drawImageOn(q: FloatArray, image: ImageBitmap, filter: ColorFilter?, alpha: Float = 1f) {
        if (!quadMatrix(q, image.width.toFloat(), image.height.toFloat(), matrix)) return
        withTransform({ transform(matrix) }) {
            drawImage(image, alpha = alpha, colorFilter = filter, filterQuality = FilterQuality.Low)
        }
    }

    /** The block that grips the lower tube, and the stem under it. */
    private fun DrawScope.drawClamp(frame: HangerFrame, scale: Float) {
        val stemTop = project(frame.hx, 0.06f, frame.hz)
        if (stemTop < NEAR) return
        val x0 = px
        val y0 = py
        project(frame.hx, -0.006f, frame.hz)
        drawLine(Color(0xFF0B0E12), Offset(x0, y0), Offset(px, py), 0.034f * scale)
        for (face in clampFaces) face.rewind()
        box(clampFaces, frame.hx, 0.122f, frame.hz, frame.railX, frame.railZ, 0.096f, 0.068f, 0.066f)
        // The face along the rail takes the light as a ticket there would.
        val out = if (frame.near) 1f else -1f
        val lit = smoothstep(0.15f, 1f, out * (-frame.railZ * LIGHT_X + frame.railX * LIGHT_Z))
        drawPath(clampFaces[0], Color(0xFF22262B))
        drawPath(clampFaces[2], Color(0xFF15181D))
        drawPath(clampFaces[1], lerp(CLAMP_DARK, CLAMP_LIT, lit))
    }

    private val clampFaces = List(3) { Path() }

    /**
     * The bag's body, behind the ticket: the outline of two sheets that stand
     * off each other, so that edge on, where the ticket is a line, there is
     * still a bag round it.
     */
    private fun DrawScope.drawBag(frame: HangerFrame, background: Color, edgeOn: Float, scale: Float) {
        val foot = bagBottom(ratio)
        var n = 0
        for (row in BAG_ROWS.indices) {
            val y = APEX_Y + 0.03f + (foot - APEX_Y - 0.03f) * BAG_ROWS[row]
            for (k in 0 until 8) {
                frame.place(BAG_HALF[row] * RING_COS[k], y, BAG_DEEP[row] * RING_SIN[k])
                if (project(frame.x, frame.y, frame.z) < NEAR) return
                hullX[n] = px
                hullY[n] = py
                n++
            }
        }
        val m = hull(n)
        scratch.rewind()
        for (i in 0 until m) {
            val at = hullAt[i]
            if (i == 0) scratch.moveTo(hullX[at], hullY[at]) else scratch.lineTo(hullX[at], hullY[at])
        }
        scratch.close()
        val body = lerp(background, Color.White, 0.45f).copy(alpha = 0.34f + 0.16f * edgeOn)
        if (meshesOnScreen) drawBody(m, body) else drawPath(scratch, body)
        if (edgeOn > 0f) drawPath(
            scratch, BAG_LINE, alpha = 0.32f * edgeOn,
            style = Stroke(max(0.007f * scale, 1f), join = StrokeJoin.Round),
        )
        if (edgeOn > 0f) {
            // A crease down each sheet, which only shows from the side.
            scratch.rewind()
            for (side in -1..1 step 2) for (row in BAG_ROWS.indices) {
                val y = APEX_Y + 0.03f + (foot - APEX_Y - 0.03f) * BAG_ROWS[row]
                frame.place(0.1f, y, BAG_DEEP[row] * 0.58f * side)
                project(frame.x, frame.y, frame.z)
                if (row == 0) scratch.moveTo(px, py) else scratch.lineTo(px, py)
            }
            drawPath(scratch, BAG_LINE, alpha = 0.22f * edgeOn, style = Stroke(max(0.005f * scale, 1f)))
        }
    }

    /** The first [m] points of the hull, filled out from the middle. */
    private fun DrawScope.drawBody(m: Int, color: Color) {
        if (m < 3) return
        var mx = 0f
        var my = 0f
        for (i in 0 until m) {
            mx += hullX[hullAt[i]] / m
            my += hullY[hullAt[i]] / m
        }
        val clear = color.copy(alpha = 0f)
        body.clear()
        for (ring in 0..2) for (i in 0..m) {
            val x = hullX[hullAt[i % m]]
            val y = hullY[hullAt[i % m]]
            val l = max(hypot(x - mx, y - my), 1e-3f)
            when (ring) {
                0 -> body.point(mx, my, color)
                1 -> body.point(x, y, color)
                else -> body.point(x + (x - mx) / l * FEATHER, y + (y - my) / l * FEATHER, clear)
            }
        }
        body.join(0, m + 1, m + 1)
        body.join(m + 1, 2 * (m + 1), m + 1)
        drawIntoCanvas { body.draw(it) }
    }

    private val body = Mesh()
    private val wire = Mesh()
    private val hookX = FloatArray(HOOK_STEPS + 2)
    private val hookY = FloatArray(HOOK_STEPS + 2)

    private val hullX = FloatArray(BAG_ROWS.size * 8)
    private val hullY = FloatArray(BAG_ROWS.size * 8)
    private val hullSort = IntArray(BAG_ROWS.size * 8)
    private val hullAt = IntArray(BAG_ROWS.size * 16 + 2)

    /** The outline of the first [n] hull points, into [hullAt]; returns how many it took. */
    private fun hull(n: Int): Int {
        for (i in 0 until n) {
            var j = i - 1
            while (j >= 0 && (hullX[hullSort[j]] > hullX[i] ||
                    hullX[hullSort[j]] == hullX[i] && hullY[hullSort[j]] > hullY[i])
            ) {
                hullSort[j + 1] = hullSort[j]
                j--
            }
            hullSort[j + 1] = i
        }
        var m = 0
        fun add(at: Int, floor: Int) {
            while (m >= floor + 2) {
                val a = hullAt[m - 2]
                val b = hullAt[m - 1]
                val cross = (hullX[b] - hullX[a]) * (hullY[at] - hullY[a]) -
                    (hullY[b] - hullY[a]) * (hullX[at] - hullX[a])
                if (cross > 0f) break
                m--
            }
            hullAt[m++] = at
        }
        for (i in 0 until n) add(hullSort[i], 0)
        val lower = m - 1
        for (i in n - 2 downTo 0) add(hullSort[i], lower)
        return m - 1
    }

    // --- touch -----------------------------------------------------------------

    /** The hanger whose ticket is under a point, nearest the eye first, or [NO_HANGER]. */
    fun hit(x: Float, y: Float): Int {
        var best = NO_HANGER
        var bestDepth = NOT_DRAWN
        for (slot in depths.indices) {
            if (depths[slot] < bestDepth && inside(slot * 8, x, y)) {
                best = slot
                bestDepth = depths[slot]
            }
        }
        return best
    }

    private fun inside(at: Int, x: Float, y: Float): Boolean {
        // Inside a convex quad is on the same side of all four edges.
        var sign = 0f
        for (k in 0 until 4) {
            val ax = quads[at + k * 2]
            val ay = quads[at + k * 2 + 1]
            val bx = quads[at + (k + 1) % 4 * 2]
            val by = quads[at + (k + 1) % 4 * 2 + 1]
            val cross = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
            if (cross == 0f) continue
            if (sign == 0f) sign = cross else if (sign * cross < 0f) return false
        }
        return true
    }

    /**
     * How many hangers the rail has to run on for the one at [slot] to follow
     * a finger that moved by ([dx], [dy]) — back for one on the far side,
     * which runs the other way across the screen.
     */
    fun dragged(slot: Int, position: Float, dx: Float, dy: Float): Float {
        val s = (slot - position % slots) * pitchWorld
        val e = 0.05f * pitchWorld
        along(s - e)
        if (project(lx, -1f, lz) < NEAR) return 0f
        val x0 = px
        val y0 = py
        along(s + e)
        if (project(lx, -1f, lz) < NEAR) return 0f
        val gx = (px - x0) / 0.1f
        val gy = (py - y0) / 0.1f
        // Where the rail runs straight at the eye it hardly moves on screen,
        // and the finger would fling it; nothing is taken as shorter than this.
        val least = 0.16f * focal * PITCH / EYE_DISTANCE
        return -(dx * gx + dy * gy) / max(gx * gx + gy * gy, least * least)
    }
}

private const val NOT_DRAWN = Float.MAX_VALUE

/** Pixels to a width the floor's shadow is painted at, the most it comes to, and its soft edge. */
private const val SHADE_UNIT = 64f
private const val SHADE_MOST = 1400f
private const val SHADE_SOFT = 0.075f
private const val TICKET_FADE = 0.2f
private val SOFTENS = floatArrayOf(0.4f, 0.75f, 1f)

/** Pixels the edge of a mesh fades out over. */
private const val FEATHER = 1.1f

/** Cuts to each half turn of the loop. */
private const val BEND_CUTS = 52

private const val FLOOR_REACH = 16
private const val GRID_HALF = 3.4f

/** Where the light is, across the floor. */
private const val LIGHT_X = 0.98f
private const val LIGHT_Z = -0.12f

/** Where the window is that the bags catch, across the floor. */
private const val SHEEN_X = 0.42f
private const val SHEEN_Z = 0.91f

private val POSTS = floatArrayOf(-1.25f, 1.7f, 1.0f, -1.6f)

/** A plate's top or bottom, long side and end. */
private val PLATE_TONES = listOf(Color(0xFF55575A), Color(0xFF77797B), Color(0xFF8C8E90))

private val CLAMP_DARK = Color(0xFF05080C)
private val CLAMP_LIT = Color(0xFF474A4F)

/** How finely the hook is bent, and the tones across a wire from side to side. */
private const val HOOK_STEPS = 18
private val STRAND_AT = floatArrayOf(-1f, -0.6f, -0.1f, 0.15f, 0.65f, 1f)

internal val WIRE_DARK = Color(0xFF55575C)
internal val WIRE_MID = Color(0xFFA2A4A9)
internal val WIRE_LIGHT = Color(0xFFF1F2F3)
private val STRAND = arrayOf(WIRE_DARK, WIRE_MID, WIRE_LIGHT, WIRE_LIGHT, WIRE_MID, WIRE_DARK)
private val BAG_LINE = Color(0xFF8D918F)

private val RING_COS = FloatArray(8) { cos(it * PI.toFloat() / 4f) }
private val RING_SIN = FloatArray(8) { sin(it * PI.toFloat() / 4f) }

/**
 * Adds four corners as a closed outline, always the same way round, so that
 * shapes laid over one another in a path join rather than cut each other out.
 */
private fun Path.quad(q: FloatArray) {
    var area = 0f
    for (k in 0 until 4) {
        val n = (k + 1) % 4
        area += q[k * 2] * q[n * 2 + 1] - q[n * 2] * q[k * 2 + 1]
    }
    moveTo(q[0], q[1])
    if (area >= 0f) {
        lineTo(q[2], q[3]); lineTo(q[4], q[5]); lineTo(q[6], q[7])
    } else {
        lineTo(q[6], q[7]); lineTo(q[4], q[5]); lineTo(q[2], q[3])
    }
    close()
}

/**
 * The projective map taking a [w] by [h] picture onto four screen corners,
 * written into [out] — Compose's `Matrix` has the perspective terms in its
 * fourth column, and every target honours them.
 */
private fun quadMatrix(q: FloatArray, w: Float, h: Float, out: Matrix): Boolean {
    val x0 = q[0]; val y0 = q[1]
    val x1 = q[2]; val y1 = q[3]
    val x2 = q[4]; val y2 = q[5]
    val x3 = q[6]; val y3 = q[7]
    val sx = x0 - x1 + x2 - x3
    val sy = y0 - y1 + y2 - y3
    val dx1 = x1 - x2
    val dx2 = x3 - x2
    val dy1 = y1 - y2
    val dy2 = y3 - y2
    val den = dx1 * dy2 - dx2 * dy1
    // Edge on there is nothing to draw.
    if (abs(den) < 0.5f) return false
    val g = (sx * dy2 - dx2 * sy) / den
    val k = (dx1 * sy - sx * dy1) / den
    out.reset()
    out[0, 0] = (x1 - x0 + g * x1) / w
    out[0, 1] = (y1 - y0 + g * y1) / w
    out[0, 3] = g / w
    out[1, 0] = (x3 - x0 + k * x3) / h
    out[1, 1] = (y3 - y0 + k * y3) / h
    out[1, 3] = k / h
    out[3, 0] = x0
    out[3, 1] = y0
    out[3, 3] = 1f
    return true
}

/**
 * A picture at a few sizes, each half the last, [unit] pixels to a ticket
 * width at the largest. A ticket on the far side of the loop is drawn at a
 * quarter of the front one's size, and print shrunk that far in one go
 * shimmers as it moves.
 */
internal class MipImage(full: ImageBitmap, private val unit: Float) {
    private val levels = buildList {
        add(full.finished())
        repeat(3) {
            val last = last()
            if (min(last.width, last.height) < 48) return@buildList
            add(scaled(last, (last.width + 1) / 2, (last.height + 1) / 2).finished())
        }
    }

    /** The smallest that is still no smaller than it is drawn, at [scale] pixels to a width. */
    fun at(scale: Float): ImageBitmap {
        var level = 0
        var px = unit / 2f
        while (level < levels.lastIndex && px >= scale * 0.94f) {
            level++
            px /= 2f
        }
        return levels[level]
    }
}

internal fun scaled(source: ImageBitmap, w: Int, h: Int): ImageBitmap =
    paint(w, h) {
        val by = Size(w / source.width.toFloat(), h / source.height.toFloat())
        withTransform({ scale(by.width, by.height, Offset.Zero) }) {
            drawImage(source, filterQuality = FilterQuality.Medium)
        }
    }
