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
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.mejdi14.oddscroll.internal.clamped
import io.github.mejdi14.oddscroll.internal.lerp
import io.github.mejdi14.oddscroll.internal.smoothstep
import kotlin.math.PI
import kotlin.math.abs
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
import kotlin.random.Random

/*
 * The wheel and its room, in print widths, y up, the hoop at 0 and the middle
 * of the room under the lamp.
 */
private const val SHEETS = 12
private const val PITCH = 1.95f
private const val HOOP_R = 0.042f

/** From the eye to the front of the wheel, and the height it looks at. */
private const val FRONT = 4.25f
private const val LOOK_Y = -0.98f

/** How much nearer the front it looks for each radian it is raised. */
private const val LOOK_IN = 4.2f

/** Focal length, in frame heights — or widths, where the frame is a tall one. */
private const val FOCAL_HEIGHTS = 1.45f
private const val FOCAL_WIDTHS = 2.25f

/** Nothing nearer the eye than this is drawn. */
private const val NEAR = 0.35f

// The line slung under the hoop, and the sheet pegged to it.
private const val EYELET = -0.075f
private const val SAG = 0.13f
private const val LINE_R = 0.0095f
private const val SPOKE_R = 0.021f
private const val SHEET_TOP = -0.025f

// The lamp on the hub, and where the spokes are let into it.
private const val LAMP_Y = 0.06f
private const val SPOKE_Y = LAMP_Y + 0.155f
private const val HUB_R = 0.3f
private const val SPOKE_NODES = 7

// The bath, which is as much wider than the wheel as this.
private const val BATH_OVER = 1.08f
private const val RIM_Y = -1.6f
private const val RIM_R = 0.052f
private const val LIQUID_Y = -1.72f

/** From the hoop to the walls. */
private const val ROOM_OVER = 8.6f

private const val GREYS = 40
private const val STAGES = 48

internal const val NO_PRINT = Int.MIN_VALUE
private const val NOT_DRAWN = Float.MAX_VALUE

/**
 * Everything on screen, worked out in the world and drawn back to front.
 *
 * It is all drawn in the colours it has by the white light, and the light goes
 * down once over the finished frame. Under the safelight that leaves only what
 * each colour has of red in it, which is what a darkroom does to a photograph,
 * and it costs one rectangle.
 *
 * The wheel is round and the eye outside it, so a line of sight crosses it
 * twice at most: its far side, whole, then the hub, then its near one. That is
 * the only sorting the scene needs.
 */
internal class DarkroomScene(private val studio: Studio? = null, private val archive: ArchiveRail? = null) {
    private var width = -1f
    private var height = -1f
    private var zoom = 1f
    private var yaw = Float.NaN
    private var pitch = Float.NaN
    private var ratio = 0.8f

    private var slots = SHEETS
    private var radius = 1f
    private var bath = 1f

    /** The angle between one sheet and the next. */
    private var apart = 1f

    // The eye: where it is, and its right, up and forward.
    private var ex = 0f; private var ey = 0f; private var ez = 0f
    private var rx = 1f; private var rz = 0f
    private var ux = 0f; private var uy = 1f; private var uz = 0f
    private var fx = 0f; private var fy = 0f; private var fz = -1f
    private var focal = 1f
    private var cx = 0f
    private var cy = 0f
    private var horizon = 0f

    // Last projected point.
    private var px = 0f
    private var py = 0f

    /** Pixels of drag to a radian round the wheel that keep the scene under the finger. */
    val orbitPx: Float get() = max(focal, 1f)

    // Kept until the eye moves.
    private val farHoop = Mesh()
    private val nearHoop = Mesh()
    private val bathInside = Mesh()
    private val bathOutside = Mesh()
    private val farRim = Mesh()
    private val nearRim = Mesh()
    private val floorShade = Mesh()
    private val walls = ArrayList<WallPiece>()
    private val floorLines = ArrayList<Offset>()
    private val liquid = Path()
    private var liquidTop = 0f
    private var liquidFoot = 0f

    /** Stand-ins for the still meshes, where the screen does not take them. */
    private val flats = HashMap<Mesh, ImageBitmap>()

    // Where each sheet was last drawn, for taps.
    private var quads = FloatArray(0)
    private var depths = FloatArray(0)
    private var order = IntArray(0)
    private var sheets = emptyArray<Sheet>()

    private val room by lazy { roomPieces() }
    private val lamp by lazy { paintLamp().finished() }
    private val lampLit by lazy { paintLampLit().finished() }
    private val knob by lazy { paintKnob().finished() }
    private val knobGlow = Brush.radialGradient(
        listOf(Color(0x66FFD9A0), Color(0x1CFFB080), Color(0x00FF9060)), Offset.Zero, KNOB_H.toFloat(),
    )

    private val drops = Array(DROPS) { Drop() }
    private val random = Random(5)
    private var untilDrop = 0.4f
    private var drawnAt = 0f

    private val rods = Mesh()
    private val xs = FloatArray(8)
    private val ys = FloatArray(8)
    private val halves = FloatArray(8)
    private val matrix = Matrix()
    private val corners = FloatArray(8)
    private val scratch = Path()

    private val greys = Array(GREYS) {
        val k = it / (GREYS - 1f)
        ColorFilter.tint(Color(k, k, k), BlendMode.Modulate)
    }

    /**
     * How a picture comes up: what is darkest shows first, and the paler tones
     * after it, each lifted to white until its turn. The last stage is the
     * picture itself.
     */
    private val stageCount = if (studio == null) STAGES else 128
    private val coloured = if (archive == null) stages(red = false) else emptyArray()

    /** The same by the safelight, which has nothing but red in it to show a picture with. */
    private val reddened = if (studio == null && archive == null) stages(red = true) else coloured

    private fun stages(red: Boolean) = Array(stageCount) {
        val exposure = it / (stageCount - 1f)
        val lift = 255f * (1f - exposure)
        val gain = if (studio == null) 1f else exposure
        val own = if (red) 0.15f else gain
        val of = gain - own
        if (it == stageCount - 1 && !red) null else ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    gain, 0f, 0f, 0f, lift,
                    of, own, 0f, 0f, lift,
                    of, 0f, own, 0f, lift,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }

    /** How many sheets it takes to carry [items] and still go all the way round. */
    fun sheetsFor(items: Int): Int = items * ceil(SHEETS / items.toFloat()).toInt()

    fun fit(w: Float, h: Float, state: DarkroomScrollState, zoom: Float, ratio: Float) {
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
            if (archive == null) sheets = Array(count) { Sheet() }
            drops.forEach { it.phase = Phase.None }
        }
        if (archive != null) {
            archive.fit(w, h)
            return
        }
        // More prints make a wider wheel, not a tighter one.
        apart = 2f * PI.toFloat() / count
        if (studio != null) {
            studio.fit(w, h, count)
            // A level camera above the hub, shifted down the frame. The hoop,
            // the hanging prints and their hit quads share the same projection.
            radius = studio.radius / studio.unit
            ez = radius / studio.perspective
            ey = studio.rise / (studio.perspective * studio.unit)
            focal = ez * studio.unit
            cx = w / 2f
            cy = studio.hubY - studio.rise / studio.perspective
            return
        }
        radius = count * PITCH / (2f * PI.toFloat())
        bath = radius + BATH_OVER

        focal = min(h * FOCAL_HEIGHTS, w * FOCAL_WIDTHS) * zoom
        cx = w / 2f
        cy = h / 2f
        // It looks at the middle of a wheel of a dozen. A wider one is looked at
        // nearer its edge, and so is any wheel from higher up, or the prints at
        // the front would go out of the foot of the frame.
        val dozen = SHEETS * PITCH / (2f * PI.toFloat())
        val away = dozen + FRONT
        val level = away * cos(pitch) + (radius - dozen) + LOOK_IN * (pitch - START_PITCH)
        ex = level * sin(yaw)
        ey = LOOK_Y + away * sin(pitch)
        ez = level * cos(yaw)
        fx = -cos(pitch) * sin(yaw); fy = -sin(pitch); fz = -cos(pitch) * cos(yaw)
        val rl = hypot(fx, fz)
        rx = -fz / rl; rz = fx / rl
        ux = -rz * fy; uy = rz * fx - rx * fz; uz = rx * fy

        horizon = cy - focal * tan(pitch)
        flats.clear()
        farHoop.clear()
        nearHoop.clear()
        tube(nearHoop, farHoop, radius, 0f, HOOP_R, BRASS)
        buildBath()
        buildRoom()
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

    /** Whether the outside of a ring [r] across faces the eye at [angle] round it. */
    private fun facing(angle: Float, r: Float): Boolean = sin(angle) * ex + cos(angle) * ez > r

    // --- round things ------------------------------------------------------------

    /**
     * A hoop of round bar, as the half of it that faces the eye. Where the
     * ring turns away from the eye it passes from one side's mesh to the
     * other's at the same points, so there is no join to see.
     */
    private fun tube(near: Mesh, far: Mesh, ring: Float, y: Float, r: Float, tone: Tone) {
        val rows = BAR_ROWS + 2
        val turn = 2f * PI.toFloat() / RING_CUTS
        // End on, the halves that face the eye do not quite meet, so the two
        // sides overlap, the far one by more, as it is behind.
        fun onSide(i: Int, wants: Boolean): Boolean {
            val past = if (wants) 1 else 4
            for (k in -past..past) if (facing((i + k) * turn, ring) == wants) return true
            return false
        }
        var lastNear = -1
        var lastFar = -1
        for (i in 0..RING_CUTS) {
            val a = i * turn
            val lx = ring * sin(a)
            val lz = ring * cos(a)
            if (project(lx, y, lz) < NEAR * 2f) {
                lastNear = -1
                lastFar = -1
                continue
            }
            val mx = px
            val my = py
            val tx = cos(a)
            val tz = -sin(a)
            // Towards the eye, square to the bar; and the way across it.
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

            fun row(mesh: Mesh): Int {
                val start = mesh.size
                for (k in 0 until rows) {
                    // The outermost two on either side sit on the outline.
                    val across = (k - 1).coerceIn(0, BAR_ROWS - 1) / (BAR_ROWS - 1f) * 2f - 1f
                    val b = across * PI.toFloat() / 2f
                    val c = cos(b)
                    val s = sin(b)
                    val ny = vy * c + wy * s
                    // What it reflects goes by how far it faces up, seen from whichever side.
                    val color = tone.facing(-ny)
                    project(lx + (vx * c + wx * s) * r, y + ny * r, lz + (vz * c + wz * s) * r)
                    if (k == 0 || k == rows - 1) {
                        val l = max(hypot(px - mx, py - my), 1e-3f)
                        mesh.point(px + (px - mx) / l * FEATHER, py + (py - my) / l * FEATHER, color.copy(alpha = 0f))
                    } else {
                        mesh.point(px, py, color)
                    }
                }
                return start
            }
            lastNear = if (onSide(i, true)) {
                row(near).also { if (lastNear >= 0) near.join(lastNear, it, rows) }
            } else -1
            lastFar = if (onSide(i, false)) {
                row(far).also { if (lastFar >= 0) far.join(lastFar, it, rows) }
            } else -1
        }
    }

    /** The round bath under the wheel: the wall of it seen from outside, the far inside, and its rim. */
    private fun buildBath() {
        bathInside.clear()
        bathOutside.clear()
        farRim.clear()
        nearRim.clear()
        floorShade.clear()
        skirt(floorShade, SHADE_R, SHADE_Y, inside = null) { row, _ -> SHADE[row] }
        skirt(bathInside, INSIDE_R, INSIDE_Y, inside = true) { row, a ->
            lerp(INSIDE[row], Color(0xFF101A22), 0.35f - 0.35f * cos(a - yaw + 0.7f))
        }
        skirt(bathOutside, OUTSIDE_R, OUTSIDE_Y, inside = false) { row, a ->
            val light = 0.5f + 0.5f * cos(a - yaw + 0.75f)
            val glint = smoothstep(0.965f, 1f, cos(a - yaw + 0.5f)) * (if (row in 1..2) 0.6f else 0.2f)
            lerp(lerp(OUTSIDE_DARK[row], OUTSIDE[row], light * light), Color.White, glint)
        }
        tube(nearRim, farRim, bath, RIM_Y, RIM_R, RIM)

        liquid.rewind()
        liquidTop = Float.MAX_VALUE
        liquidFoot = -Float.MAX_VALUE
        for (i in 0 until 96) {
            val a = i * 2f * PI.toFloat() / 96
            val r = bath - 0.04f
            if (project(r * sin(a), LIQUID_Y, r * cos(a)) < NEAR) continue
            if (liquid.isEmpty) liquid.moveTo(px, py) else liquid.lineTo(px, py)
            liquidTop = min(liquidTop, py)
            liquidFoot = max(liquidFoot, py)
        }
        liquid.close()
    }

    /**
     * A band round the middle of the room, through rings [over] wider than the
     * bath and at heights [at]. [inside] keeps the part whose inside faces the
     * eye, or its outside; null keeps it all.
     */
    private fun skirt(mesh: Mesh, over: FloatArray, at: FloatArray, inside: Boolean?, color: (Int, Float) -> Color) {
        val rows = at.size
        val turn = 2f * PI.toFloat() / RING_CUTS
        fun shown(i: Int) = inside == null || facing(i * turn, bath) != inside
        var last = -1
        for (i in 0..RING_CUTS) {
            val edge = !shown(i)
            if (edge && !shown(i - 1) && !shown(i + 1)) {
                last = -1
                continue
            }
            val a = i * turn
            val start = mesh.size
            var whole = true
            for (row in 0 until rows) {
                val r = bath + over[row]
                if (project(r * sin(a), at[row], r * cos(a)) < NEAR) whole = false
                // One cut past where it turns away, it fades out.
                mesh.point(px, py, color(row, a).let { if (edge) it.copy(alpha = 0f) else it })
            }
            if (whole && last >= 0) mesh.join(last, start, rows)
            last = if (whole) start else -1
        }
    }

    // --- the room ------------------------------------------------------------------

    private class WallPiece(val picture: Int, val corners: FloatArray)

    private fun buildRoom() {
        walls.clear()
        val far = radius + ROOM_OVER
        val turn = 2f * PI.toFloat() / WALL_PIECES
        val out = far / cos(turn / 2f)
        for (k in 0 until WALL_PIECES) {
            val q = FloatArray(8)
            var seen = true
            for (c in 0 until 4) {
                // Looked at from inside, the angle runs to the left. Each
                // laps over the next by a hair, or the join would show.
                val a = if (c == 0 || c == 3) (k + 1.002f) * turn else (k - 0.002f) * turn
                val y = if (c < 2) FLOOR_Y + WALL_HIGH else FLOOR_Y
                if (project(out * sin(a), y, out * cos(a)) < 1f) {
                    seen = false
                    break
                }
                q[c * 2] = px
                q[c * 2 + 1] = py
            }
            if (seen && max(q[2], q[4]) > 0f && min(q[0], q[6]) < width) walls.add(WallPiece(k % 4, q))
        }
        floorLines.clear()
        val reach = ceil(far).toInt()
        for (i in -reach..reach) {
            floorLine(i.toFloat(), -far, i.toFloat(), far)
            floorLine(-far, i.toFloat(), far, i.toFloat())
        }
    }

    /** A line across the floor, cut off where it passes the eye. */
    private fun floorLine(x0: Float, z0: Float, x1: Float, z1: Float) {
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

    private fun DrawScope.drawRoom(white: Float) {
        drawRect(WALL_COLOR)
        val top = max(horizon, 0f)
        if (top < height) {
            val shade = Brush.verticalGradient(
                0f to Color(0xFF39443F), 1f to Color(0xFF6E7D73), startY = horizon, endY = max(height, horizon + 1f),
            )
            drawRect(shade, Offset(0f, top), Size(width, height - top))
            drawPoints(
                floorLines, PointMode.Lines,
                Brush.verticalGradient(
                    0f to Color(0x00182019), 0.25f to Color(0x30182019), 1f to Color(0x70182019),
                    startY = horizon, endY = max(height, horizon + 1f),
                ),
                max(1f, density),
            )
        }
        for (piece in walls) drawImageOn(piece.corners, room[piece.picture])
        // The safelight barely reaches the walls.
        if (white < 1f) drawRect(Color(0xFF100505), alpha = 0.56f * (1f - white))
        drawMesh(floorShade)
        drawMesh(bathOutside)
        drawMesh(bathInside)
    }

    /** Draws a still mesh, or a picture of it where the screen would leave it out. */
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

    // --- rods that move --------------------------------------------------------------

    /** Sets point [i] of the next rod, [r] thick to either side; false if it is at the eye. */
    private fun node(i: Int, x: Float, y: Float, z: Float, r: Float): Boolean {
        val d = project(x, y, z)
        if (d < NEAR) return false
        xs[i] = px
        ys[i] = py
        halves[i] = r * focal / d
        return true
    }

    /** Adds the rod through the first [n] points to [rods], or draws it there and then. */
    private fun DrawScope.rod(n: Int, tone: Tone) {
        if (meshesOnScreen) {
            rods.rod(xs, ys, halves, n, tone)
        } else {
            for (i in 1 until n) drawLine(
                tone.plain, Offset(xs[i - 1], ys[i - 1]), Offset(xs[i], ys[i]),
                max(halves[i - 1] + halves[i], 1f), StrokeCap.Round,
            )
        }
    }

    private fun DrawScope.drawRods() {
        if (meshesOnScreen) drawIntoCanvas { rods.draw(it) }
        rods.clear()
    }

    /** The spokes on one side of the hub, and the line slung between their ends. */
    private fun DrawScope.drawWheel(near: Boolean, position: Float) {
        if (studio != null) studio.drawWheel(this, near, position, slots) else drawSpokes(near, position)
        drawLines(near, position)
    }

    private fun DrawScope.drawSpokes(near: Boolean, position: Float) {
        for (slot in 0 until slots) {
            val a = (slot + 0.5f - position % slots) * apart
            val s = sin(a)
            val c = cos(a)
            if (facing(a, radius) != near) continue
            var whole = node(0, radius * s, 0f, radius * c, SPOKE_R * 0.8f)
            for (k in 1 until SPOKE_NODES) {
                // Sprung up to the hub in a shallow arch.
                val t = k / (SPOKE_NODES - 1f)
                val r = lerp(radius, HUB_R, t)
                whole = node(k, r * s, SPOKE_Y * (1f - (1f - t) * (1f - t)), r * c, SPOKE_R) && whole
            }
            if (whole) rod(SPOKE_NODES, STEEL)
            // The eyelet under the hoop that the line runs through.
            if (node(0, radius * s, 0f, radius * c, 0.016f) && node(1, radius * s, EYELET - 0.02f, radius * c, 0.02f)) rod(2, BRASS)
        }
        drawRods()
        drawMesh(if (near) nearHoop else farHoop)
    }

    private fun DrawScope.drawLines(near: Boolean, position: Float) {
        val eyelet = if (studio != null) -0.03f else EYELET
        for (slot in 0 until slots) {
            val sheet = sheets[slot]
            if (sheet.near != near) continue
            val a = (slot - position % slots) * apart
            var whole = node(0, radius * sin(a - apart / 2f), eyelet, radius * cos(a - apart / 2f), LINE_R)
            sheet.place(-PEG_AT, 0f, 0f)
            whole = node(1, sheet.x, sheet.y, sheet.z, LINE_R) && whole
            sheet.place(PEG_AT, 0f, 0f)
            whole = node(2, sheet.x, sheet.y, sheet.z, LINE_R) && whole
            whole = node(3, radius * sin(a + apart / 2f), eyelet, radius * cos(a + apart / 2f), LINE_R) && whole
            if (!whole) continue
            if (studio != null) studio.thread(this, xs, ys, halves, near) else rod(4, COTTON)
        }
        if (studio == null) drawRods()
    }

    // --- the sheets --------------------------------------------------------------------

    /** How one sheet hangs this frame. */
    private class Sheet {
        // Where its line is, which way that runs, and how it leans along it and flies out from it.
        var hx = 0f
        var hy = 0f
        var hz = 0f
        var ax = 1f
        var az = 0f
        var leanC = 1f
        var leanS = 0f
        var flareC = 1f
        var flareS = 0f
        var near = true
        var depth = 0f

        var x = 0f
        var y = 0f
        var z = 0f

        /** Puts a point [a] along the sheet, [up] from the line and [out] from its face in the world. */
        fun place(a: Float, up: Float, out: Float) {
            val across = a * leanC - up * leanS
            val rise = a * leanS + up * leanC
            val far = out * flareC - rise * flareS
            y = hy + rise * flareC + out * flareS
            x = hx + ax * across - az * far
            z = hz + az * across + ax * far
        }
    }

    private val sheetFoot: Float get() = SHEET_TOP - 1f / ratio

    private fun hang(state: DarkroomScrollState) {
        val position = state.position
        val line = if (studio != null) radius else radius * cos(apart / 2f)
        for (slot in 0 until slots) {
            val sheet = sheets[slot]
            val a = (slot - position % slots) * apart
            sheet.hx = line * sin(a)
            sheet.hz = line * cos(a)
            sheet.hy = state.bob(slot) + if (studio == null) EYELET - SAG else
                -0.144f - max(0f, -cos(a)) * 0.44f
            // Along the wheel, square to the way out from its middle.
            sheet.ax = cos(a)
            sheet.az = -sin(a)
            val lean = state.lean(slot)
            sheet.leanC = cos(lean)
            sheet.leanS = sin(lean)
            val flare = state.flare(slot)
            sheet.flareC = cos(flare)
            sheet.flareS = sin(flare)
            sheet.near = facing(a, line)
            sheet.depth = (sheet.hx - ex) * fx + (sheet.hy - ey) * fy + (sheet.hz - ez) * fz
            depths[slot] = NOT_DRAWN
            order[slot] = slot
        }
        // Furthest first. The order hardly changes between frames and there
        // are few of them, so this is all the sorting it needs.
        for (i in 1 until slots) {
            val at = order[i]
            var j = i - 1
            while (j >= 0 && sheets[order[j]].depth < sheets[at].depth) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = at
        }
    }

    /** The four corners of a piece of the sheet, into [corners]; [over] hangs it upside down below the liquid. */
    private fun place(sheet: Sheet, left: Float, right: Float, top: Float, foot: Float, over: Boolean = false): Boolean {
        for (k in 0 until 4) {
            sheet.place(if (k == 0 || k == 3) left else right, if (k < 2) top else foot, 0f)
            val y = if (over) 2f * LIQUID_Y - sheet.y else sheet.y
            if (project(sheet.x, y, sheet.z) < NEAR) return false
            corners[k * 2] = px
            corners[k * 2 + 1] = py
        }
        return true
    }

    /** How squarely the sheet faces the eye: 1 straight on, 0 edge on, less than 0 from behind. */
    private fun square(sheet: Sheet): Float {
        sheet.place(0f, -0.65f, 0f)
        val vx = ex - sheet.x
        val vy = ey - sheet.y
        val vz = ez - sheet.z
        val nx = -sheet.az * sheet.flareC
        val nz = sheet.ax * sheet.flareC
        return (nx * vx + sheet.flareS * vy + nz * vz) / sqrt(vx * vx + vy * vy + vz * vz)
    }

    private fun offScreen(sheet: Sheet, scale: Float): Boolean {
        project(sheet.hx, sheet.hy - 0.65f, sheet.hz)
        val reach = scale * 1.1f
        return px + reach < 0f || px - reach > width || py + reach < 0f || py - reach > height
    }

    private fun grey(sheet: Sheet, square: Float, fog: Float): ColorFilter {
        val far = (sheet.depth - FRONT) / (2f * radius)
        val lit = (0.52f + 0.48f * smoothstep(0.05f, 0.85f, abs(square))) * (1f - 0.2f * far.clamped(0f, 1f))
        return greys[(lit * lerp(1f, 0.11f, fog) * (GREYS - 1)).roundToInt().coerceIn(0, GREYS - 1)]
    }

    private fun stage(state: DarkroomScrollState, slot: Int): Int {
        val amount = state.developedAt(slot)
        val exposure = if (studio == null) amount.clamped(0f, 1f) else smoothstep(0.18f, 0.98f, amount)
        return (exposure * (stageCount - 1)).roundToInt()
    }

    private fun tint(state: DarkroomScrollState, stage: Int): ColorFilter? =
        (if (state.whiteness > 0.5f) coloured else reddened)[stage]

    private fun DrawScope.drawSheet(state: DarkroomScrollState, slot: Int, picture: MipImage, art: SheetArt) {
        val sheet = sheets[slot]
        if (sheet.depth < NEAR * 2f) return
        val scale = focal / sheet.depth
        if (offScreen(sheet, scale)) return
        val square = square(sheet)
        val flip = if (square < 0f) -1f else 1f
        val size = scale * max(abs(square), 0.45f)
        val foot = sheetFoot
        val fog = state.fogAt(slot)
        val shade = studio?.shade(sheet.ax, fog) ?: grey(sheet, square, fog)

        // Prints hang in pairs, back to back, so there is one to see whichever
        // side is seen, and it reads the right way round.
        if (place(sheet, -0.5f * flip, 0.5f * flip, SHEET_TOP, foot)) {
            corners.copyInto(quads, slot * 8)
            depths[slot] = sheet.depth
            drawImageOn(corners, art.paper.at(size), shade)
            if (studio != null && state.developedAt(slot) < 0.35f && state.whiteness < 1f) {
                val ink = (1f - smoothstep(0.22f, 0.35f, state.developedAt(slot))) * (1f - state.whiteness)
                drawImageOn(corners, studio.marks, shade, ink)
            }
            val stage = stage(state, slot)
            if (stage > 0) {
                val inside = 0.5f - BORDER
                val top = SHEET_TOP - BORDER
                place(sheet, -inside * flip, inside * flip, top, top - 2f * inside / ratio)
                drawImageOn(corners, picture.at(size), tint(state, stage), 1f, BlendMode.Modulate)
            }
        }
        val edgeOn = 1f - smoothstep(0.03f, 0.14f, abs(square))
        if (edgeOn > 0f) {
            sheet.place(0f, SHEET_TOP, 0f)
            project(sheet.x, sheet.y, sheet.z)
            val from = Offset(px, py)
            sheet.place(0f, foot, 0f)
            project(sheet.x, sheet.y, sheet.z)
            drawLine(EDGE, from, Offset(px, py), max(0.008f * scale, 1f), alpha = edgeOn)
        }

        // Wet paper flashes as it turns through the light.
        val shine = 0.08f + 0.6f * smoothstep(0.3f, 1f, abs(sin(2.2f * atan2(sheet.az, sheet.ax) - 2.2f * yaw + 1.1f + sheet.flareS * 2.4f)))
        val wet = shine * smoothstep(0.2f, 0.6f, abs(square)) * (1f - 0.8f * fog)
        if (wet > 0.02f && scale > 60f && place(sheet, -0.5f * flip, 0.5f * flip, SHEET_TOP, foot)) {
            drawImageOn(corners, art.gloss.at(size), if (studio != null) shade else null, wet)
        }

        // A peg is as thick from the side as it is from the front.
        if (studio == null && abs(square) < 0.6f) {
            for (side in -1..1 step 2) {
                sheet.place(PEG_AT * side, 0.14f, 0f)
                if (!node(0, sheet.x, sheet.y, sheet.z, 0.02f)) continue
                sheet.place(PEG_AT * side, 0f, 0f)
                node(1, sheet.x, sheet.y, sheet.z, 0.033f)
                sheet.place(PEG_AT * side, -0.155f, 0f)
                node(2, sheet.x, sheet.y, sheet.z, 0.024f)
                rod(3, PEG_SIDE)
            }
            drawRods()
        }
        if (abs(square) > 0.12f && place(sheet, -0.5f * flip, 0.5f * flip, PEG_TOP, PEG_FOOT)) {
            drawImageOn(corners, art.pegs.at(size), studio?.shade(sheet.ax, 0f))
        }
    }

    // --- the bath ------------------------------------------------------------------------

    private fun DrawScope.drawLiquid(state: DarkroomScrollState, pictures: List<MipImage>, art: SheetArt) {
        drawPath(
            liquid,
            Brush.verticalGradient(
                0f to Color(0xFF6A7C7F), 0.35f to Color(0xFF384A50), 1f to Color(0xFF18242A),
                startY = liquidTop, endY = max(liquidFoot, liquidTop + 1f),
            ),
        )
        if (liquidTop > height) return
        clipPath(liquid) {
            // The lamp, drawn out down the water and smeared up it.
            val far = project(0f, 2f * LIQUID_Y + 0.3f, 0f)
            if (far > NEAR) {
                val r = 0.55f * focal / far
                val at = Offset(px, py)
                withTransform({ scale(1f, 2.6f, at) }) {
                    drawCircle(Brush.radialGradient(listOf(Color(0xA0FFFFFF), Color(0x38FFFFFF), Color(0x00FFFFFF)), at, r), r, at)
                }
            }
            for (slot in order) {
                val sheet = sheets[slot]
                if (sheet.depth < NEAR * 2f) continue
                val scale = focal / sheet.depth
                if (offScreen(sheet, scale)) continue
                val square = square(sheet)
                if (abs(square) < 0.06f) continue
                val flip = if (square < 0f) -1f else 1f
                // The surface is never quite still, so neither is what is in it.
                val sway = 0.012f * sin(state.clock * 1.6f + slot * 1.3f)
                if (!place(sheet, -0.5f * flip + sway, 0.5f * flip + sway, SHEET_TOP, sheetFoot, over = true)) continue
                // A soft copy does: nothing is sharp in moving water.
                val size = scale * 0.3f
                drawImageOn(corners, art.paper.at(size), grey(sheet, square, state.fogAt(slot)), 0.6f)
                val stage = stage(state, slot)
                if (stage > 0) {
                    val inside = 0.5f - BORDER
                    val top = SHEET_TOP - BORDER
                    place(sheet, -inside * flip + sway, inside * flip + sway, top, top - 2f * inside / ratio, over = true)
                    drawImageOn(corners, pictures[slot % pictures.size].at(size), tint(state, stage), 1f, BlendMode.Modulate)
                }
            }
            for (drop in drops) if (drop.phase == Phase.Ring) drawRing(drop)
        }
    }

    private fun DrawScope.drawRing(drop: Drop) {
        for (k in 0..2) {
            val age = drop.age - k * 0.17f
            if (age <= 0f || age > RING_SECONDS) continue
            val r = 0.05f + 0.5f * age
            val fade = (1f - age / RING_SECONDS)
            scratch.rewind()
            for (i in 0..RING_STEPS) {
                val a = i * 2f * PI.toFloat() / RING_STEPS
                if (project(drop.x + r * sin(a), LIQUID_Y, drop.z + r * cos(a)) < NEAR) return
                if (i == 0) scratch.moveTo(px, py) else scratch.lineTo(px, py)
            }
            val wide = max(0.016f * drop.scale * (0.4f + 0.6f * fade), 1f)
            withTransform({ translate(0f, wide * 0.8f) }) {
                drawPath(scratch, Color(0xFF05090B), alpha = 0.4f * fade, style = Stroke(wide))
            }
            drawPath(scratch, Color.White, alpha = 0.55f * fade * fade, style = Stroke(wide))
        }
    }

    // --- what drips ------------------------------------------------------------------------

    private enum class Phase { None, Bead, Fall, Ring }

    private class Drop {
        var phase = Phase.None
        var age = 0f
        var slot = 0
        var side = 1f
        var x = 0f
        var y = 0f
        var z = 0f
        var speed = 0f
        var scale = 1f
    }

    private fun drip(state: DarkroomScrollState) {
        val dt = (state.clock - drawnAt).clamped(0f, 0.05f)
        drawnAt = state.clock
        untilDrop -= dt
        if (untilDrop <= 0f) {
            // A sheet shaken about sheds more.
            untilDrop = (0.25f + 0.75f * random.nextFloat()) / (1f + abs(state.flare(wrapPrint(state.currentSlot, slots))) * 4f)
            val free = drops.firstOrNull { it.phase == Phase.None }
            if (free != null) {
                free.slot = wrapPrint(state.currentSlot + random.nextInt(-2, 3), slots)
                free.side = if (random.nextBoolean()) 1f else -1f
                free.phase = Phase.Bead
                free.age = 0f
            }
        }
        for (drop in drops) {
            if (drop.phase == Phase.None) continue
            drop.age += dt
            when (drop.phase) {
                Phase.Bead -> {
                    val sheet = sheets[drop.slot]
                    sheet.place(0.485f * drop.side, sheetFoot, 0f)
                    drop.x = sheet.x
                    drop.y = sheet.y
                    drop.z = sheet.z
                    drop.speed = 0f
                    if (drop.age > BEAD_SECONDS) {
                        drop.phase = Phase.Fall
                        drop.age = 0f
                    }
                }
                Phase.Fall -> {
                    drop.speed += GRAVITY * dt
                    drop.y -= drop.speed * dt
                    if (drop.y <= LIQUID_Y) {
                        drop.phase = if (hypot(drop.x, drop.z) < bath - 0.1f) Phase.Ring else Phase.None
                        drop.age = 0f
                    }
                }
                Phase.Ring -> if (drop.age > RING_SECONDS + 0.4f) drop.phase = Phase.None
                Phase.None -> Unit
            }
            val d = project(drop.x, drop.y, drop.z)
            if (d < NEAR) drop.phase = Phase.None else drop.scale = focal / d
        }
    }

    private fun DrawScope.drawDrops() {
        for (drop in drops) {
            if (drop.phase != Phase.Bead && drop.phase != Phase.Fall) continue
            if (project(drop.x, drop.y, drop.z) < NEAR) continue
            val full = if (drop.phase == Phase.Bead) smoothstep(0f, BEAD_SECONDS, drop.age) else 1f
            val r = 0.015f * drop.scale * full
            val long = r * (1f + 0.5f * full) + 0.014f * drop.speed * drop.scale
            drawLine(Color(0x99FFFFFF), Offset(px, py + r * 0.4f - long + r), Offset(px, py + r * 0.4f), r * 1.2f, StrokeCap.Round)
            drawCircle(Color(0xFFDDE6E8), r, Offset(px, py + r * 0.5f))
            drawCircle(Color(0xFF27343A), r * 0.55f, Offset(px + r * 0.15f, py + r * 0.3f), alpha = 0.6f)
            drawCircle(Color.White, r * 0.35f, Offset(px - r * 0.3f, py + r * 0.15f))
        }
    }

    // --- the light ---------------------------------------------------------------------------

    /** Puts the hub and its lamp at its place, as [picture]. */
    private fun DrawScope.drawLamp(picture: ImageBitmap, alpha: Float, blend: BlendMode) {
        val d = project(0f, LAMP_Y, 0f)
        if (d < NEAR) return
        val scale = focal / d
        // It is turned, and so the same from all round, but not from above.
        val high = LAMP_HIGH * scale * cos(pitch)
        val half = LAMP_HALF * scale
        drawImage(
            image = picture,
            dstOffset = IntOffset((px - half).roundToInt(), (py - high).roundToInt()),
            dstSize = IntSize((2f * half).roundToInt().coerceAtLeast(1), high.roundToInt().coerceAtLeast(1)),
            alpha = alpha,
            blendMode = blend,
            filterQuality = FilterQuality.Medium,
        )
    }

    private fun DrawScope.drawLight(white: Float) {
        val d = project(0f, LAMP_Y + 0.65f, 0f)
        val at = if (d > NEAR) Offset(px, py) else Offset(cx, 0f)
        // Brightest between the lamp and the front of the wheel.
        val middle = Offset(at.x, lerp(at.y, cy + 0.12f * height, 0.62f))
        drawRect(
            Brush.radialGradient(
                0f to lerp(Color(0xFFFF6B55), Color(0xFFFFFCF4), white),
                0.42f to lerp(Color(0xFFF03A2A), Color(0xFFF6F2E8), white),
                0.75f to lerp(Color(0xFF8E1511), Color(0xFFC9C6BC), white),
                1f to lerp(Color(0xFF3D0607), Color(0xFF8F8D86), white),
                center = middle, radius = hypot(width, height) * 0.6f,
            ),
            blendMode = BlendMode.Modulate,
        )
        val dark = 1f - white
        if (dark > 0.01f && d > NEAR) {
            drawLamp(lampLit, dark, BlendMode.Screen)
            val r = 3.1f * focal / d
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xB3FF5A30), 0.16f to Color(0x66FF3018), 0.45f to Color(0x24E01808), 1f to Color(0x00C01008),
                    center = at, radius = r,
                ),
                r, at, alpha = dark, blendMode = BlendMode.Plus,
            )
        }
    }

    // --- the cord -----------------------------------------------------------------------------

    // The knob's middle, and where the cord comes down from.
    private var knobX = 0f
    private var knobY = 0f
    private var cordX = 0f

    private fun DrawScope.drawCord(state: DarkroomScrollState) {
        val white = state.whiteness
        cordX = when {
            archive != null -> min(archive.switchX, width - 24.dp.toPx())
            studio != null -> width - (width * 0.056f).clamped(40.dp.toPx(), 96.dp.toPx())
            else -> width - (width * 0.13f).clamped(40.dp.toPx(), 120.dp.toPx())
        }
        val rest = when {
            archive != null -> archive.switchY + 14.dp.toPx()
            studio != null -> height * (if (width < height) 0.175f else 0.22f) + 14.dp.toPx()
            else -> (height * 0.19f).clamped(92.dp.toPx(), 190.dp.toPx())
        }
        val long = rest + state.cordPull * CORD_TRAVEL.dp.toPx()
        val from = Offset(cordX, -14.dp.toPx())
        knobX = cordX + sin(state.cordSway) * long
        knobY = from.y + cos(state.cordSway) * long
        val high = if (archive == null) 46.dp.toPx() else (height * 0.083f).clamped(42.dp.toPx(), 90.dp.toPx())
        val wide = high * KNOB_W / KNOB_H
        val top = Offset(
            knobX - sin(state.cordSway) * high * 0.45f,
            knobY - cos(state.cordSway) * high * 0.45f,
        )
        if (archive != null) {
            archive.twine(this, from, top, high * 0.052f)
        } else {
            drawLine(lerp(Color(0xFF2A0605), Color(0xFF6D6653), white), from + Offset(0.8.dp.toPx(), 0f), top + Offset(0.8.dp.toPx(), 0f), 2.4.dp.toPx())
            drawLine(lerp(Color(0xFFD9604A), Color(0xFFF2EBD8), white), from, top, 1.3.dp.toPx())
        }
        val at = Offset(knobX, knobY)
        if (archive == null && white < 1f) withTransform({
            translate(at.x, at.y)
            scale(high / KNOB_H, high / KNOB_H, Offset.Zero)
        }) {
            drawCircle(knobGlow, KNOB_H.toFloat(), Offset.Zero, alpha = 1f - white)
        }
        withTransform({
            rotate(-state.cordSway * 180f / PI.toFloat(), at)
            translate(knobX - wide / 2f, knobY - high / 2f)
            scale(wide / KNOB_W, high / KNOB_H, Offset.Zero)
        }) {
            drawImage(knob, colorFilter = if (archive != null || white > 0.5f) null else KNOB_DARK, filterQuality = FilterQuality.Medium)
        }
    }

    /** Whether a finger at a point has hold of the cord, with [slack] pixels to spare. */
    fun onCord(x: Float, y: Float, slack: Float): Boolean =
        hypot(x - knobX, y - knobY) < slack * 1.5f || (abs(x - cordX) < slack * 0.7f && y < knobY)

    // --- the frame ------------------------------------------------------------------------------

    fun draw(
        scope: DrawScope, state: DarkroomScrollState, pictures: List<MipImage>, art: SheetArt?, cord: Boolean,
    ) = with(scope) {
        if (archive != null) {
            depths.fill(NOT_DRAWN)
            archive.draw(this, state, pictures, quads, depths)
            if (cord) drawCord(state)
            return@with
        }
        requireNotNull(art)
        hang(state)
        if (studio == null) drawBath(state, pictures, art) else studio.drawRoom(this, state.whiteness)
        for (side in 0..1) {
            val near = side == 1
            if (near && studio == null) drawLamp(lamp, 1f, BlendMode.SrcOver)
            drawWheel(near, state.position)
            for (slot in order) if (sheets[slot].near == near) drawSheet(state, slot, pictures[slot % pictures.size], art)
        }
        if (studio == null) {
            drawDrops()
            drawLight(state.whiteness)
        }
        if (cord) drawCord(state)
    }

    private fun DrawScope.drawBath(state: DarkroomScrollState, pictures: List<MipImage>, art: SheetArt) {
        drip(state)
        drawRoom(state.whiteness)
        drawLiquid(state, pictures, art)
        // The rim stands over the liquid all the way round.
        drawMesh(farRim)
        drawMesh(nearRim)
        // What the lamp hangs from.
        if (node(0, 0f, LAMP_Y + 1.02f, 0f, 0.035f) && node(1, 0f, 12f, 0f, 0.035f)) {
            rod(2, STEEL)
            drawRods()
        }
    }

    private fun DrawScope.drawImageOn(
        q: FloatArray, image: ImageBitmap, filter: ColorFilter? = null, alpha: Float = 1f,
        blend: BlendMode = BlendMode.SrcOver,
    ) {
        if (!quadMatrix(q, image.width.toFloat(), image.height.toFloat(), matrix)) return
        withTransform({ transform(matrix) }) {
            drawImage(image, alpha = alpha, colorFilter = filter, blendMode = blend, filterQuality = FilterQuality.Low)
        }
    }

    // --- touch ------------------------------------------------------------------------------------

    /** The sheet under a point, nearest the eye first, or [NO_PRINT]. */
    fun hit(x: Float, y: Float): Int {
        var best = NO_PRINT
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
     * How many prints the wheel has to turn for the one at [slot] to follow a
     * finger that moved by ([dx], [dy]) — back for one on the far side, which
     * goes the other way across the screen.
     */
    fun dragged(slot: Int, position: Float, dx: Float, dy: Float): Float {
        if (archive != null) return -dx / archive.stride
        if (studio != null) return -dx * (1f - studio.perspective) / (studio.radius * apart)
        val a = (slot - position % slots) * apart
        val e = 0.05f * apart
        if (project(radius * sin(a - e), -0.8f, radius * cos(a - e)) < NEAR) return 0f
        val x0 = px
        val y0 = py
        if (project(radius * sin(a + e), -0.8f, radius * cos(a + e)) < NEAR) return 0f
        val gx = (px - x0) / 0.1f
        val gy = (py - y0) / 0.1f
        // Where the wheel turns straight at the eye it hardly moves on screen,
        // and the finger would fling it; nothing is taken as shorter than this.
        val least = 0.3f * focal * PITCH / (FRONT + radius)
        return -(dx * gx + dy * gy) / max(gx * gx + gy * gy, least * least)
    }
}

/** How far the cord pulls down, in dp. */
internal const val CORD_TRAVEL = 34f

/** Cuts to a round thing, once round. */
private const val RING_CUTS = 144

/** Points across the half of a round bar that is seen. */
private const val BAR_ROWS = 19

private const val DROPS = 12
private const val BEAD_SECONDS = 0.55f
private const val RING_SECONDS = 1.5f
private const val RING_STEPS = 36
private const val GRAVITY = 14f

private val EDGE = Color(0xFFE9E4D6)
private val KNOB_DARK = ColorFilter.tint(Color(0xFFFFC08C), BlendMode.Modulate)

// The bath's skirts, from the rim down: how far each ring of them is from its radius, and how high.
private val OUTSIDE_R = floatArrayOf(0f, 0.005f, -0.03f, -0.13f, -0.26f, -0.3f)
private val OUTSIDE_Y = floatArrayOf(RIM_Y, RIM_Y - 0.08f, RIM_Y - 0.22f, RIM_Y - 0.5f, FLOOR_Y + 0.08f, FLOOR_Y)
private val OUTSIDE = arrayOf(
    Color(0xFFB9BDB8), Color(0xFFF1EFE6), Color(0xFFE9E7DD), Color(0xFFC5C6BE), Color(0xFF7E8480), Color(0xFF39403D),
)
private val OUTSIDE_DARK = arrayOf(
    Color(0xFF5B615F), Color(0xFF8C918D), Color(0xFF828884), Color(0xFF616865), Color(0xFF3A413F), Color(0xFF1C2220),
)
private val INSIDE_R = floatArrayOf(-0.03f, -0.04f, -0.045f)
private val INSIDE_Y = floatArrayOf(RIM_Y, (RIM_Y + LIQUID_Y) / 2f, LIQUID_Y - 0.01f)
private val INSIDE = arrayOf(Color(0xFFD9DAD2), Color(0xFFBFC5C1), Color(0xFF6C787A))
private val SHADE_R = floatArrayOf(-0.6f, -0.2f, 0.25f, 0.9f, 1.7f)
private val SHADE_Y = FloatArray(5) { FLOOR_Y }
private val SHADE = arrayOf(0.7f, 0.62f, 0.4f, 0.13f, 0f).map { Color(0xFF0A0F0D).copy(alpha = it) }

/**
 * The projective map taking a [w] by [h] picture onto four screen corners,
 * written into [out] — Compose's `Matrix` has the perspective terms in its
 * fourth column, and every target honours them.
 */
internal fun quadMatrix(q: FloatArray, w: Float, h: Float, out: Matrix): Boolean {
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
