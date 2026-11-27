package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.example.kmp_odd_scroll.showcase.internal.clamped
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/*
 * Entering a painting that has been rebuilt as a place: the coast, the meadow
 * and the figures laid out in the world as meshes, each textured with the
 * painting's own paint where it shows and with paint carried on from round it
 * where it does not, and seen through a camera fitted to the painting — so
 * from where it was painted the scene is the painting, and from anywhere else
 * it is the place.
 *
 * The step in: the room goes dark, the painting gives way to the scene behind
 * it with nothing moving, and the eye then walks a set route in. The frame
 * stays where it was in the scene, a window a little way ahead, so the scene
 * is only ever seen through it until the walk has carried the eye through —
 * it grows because the eye goes up to it, not because it is blown up. A drag
 * turns the head within set bounds, or all the way round where the place is
 * built all the way round, a scroll walks on or back along the route, and the
 * sea's brushwork drifts once in.
 *
 * Each layer is one textured triangle mesh, drawn back to front, its arrays
 * written in place each frame.
 */

/**
 * A painting rebuilt as a place to walk into, for [GalleryWallItem.scene]:
 * the camera it was painted from, a route in, and textured meshes laid out
 * back to front.
 *
 * [geometry] is the scene file, little-endian: `PSC1`; the horizontal field of
 * view, the entry tilt, the turn either way (180 or more turns all the way
 * round) and the tilt down and up, in degrees; the route's point count and its
 * points; then the layer count and for each its kind (0 sky directions, 1
 * solid, 2 card, 3 water, 4 the painting laid over solid ground, giving way
 * by each vertex's weight as the walk goes in, 5 the musicians artwork's
 * four-corner marker), its index into [textures], its
 * vertex and index counts, the positions (x, y, z with y up and -z ahead), the
 * texture coordinates in texture pixels, a weight per vertex and the triangle
 * indices, padded to four bytes.
 */
class GalleryWallScene(
    geometry: ByteArray,
    internal val textures: List<ImageBitmap>,
    chessPlate: ImageBitmap? = null,
    chessPieces: ImageBitmap? = null,
    internal val chessRoom: GalleryWallScene? = null,
    internal val musiciansPortrait: ImageBitmap? = null,
) {
    internal val hFov: Float
    internal val tilt: Float
    internal val yawMax: Float
    internal val pitchDown: Float
    internal val pitchUp: Float
    internal val route: FloatArray
    internal val layers: List<SceneLayer>
    internal val chessFrameLayer: SceneLayer?
    internal val chessPicture: ScenePicture?

    init {
        val r = LittleEndian(geometry)
        require(r.int() == 0x31435350) { "Not a scene file" } // "PSC1"
        hFov = r.float().radians()
        tilt = r.float().radians()
        yawMax = r.float().radians()
        pitchDown = r.float().radians()
        pitchUp = r.float().radians()
        route = FloatArray(3 * r.int()) { r.float() }
        layers = List(r.int()) {
            val kind = r.int()
            val texture = r.int()
            val n = r.int()
            val ni = r.int()
            val positions = FloatArray(3 * n) { r.float() }
            val uv = FloatArray(2 * n) { r.float() }
            val weight = FloatArray(n) { r.float() }
            val indices = ShortArray(ni) { r.short() }
            if (ni % 2 == 1) r.short()
            SceneLayer(kind, texture, positions, uv, weight, indices)
        }
        chessFrameLayer = if (chessPlate != null && chessPieces != null) layers.firstOrNull { it.texture == VERMEER_WALL_TEXTURE } else null
        chessPicture = chessFrameLayer?.let { layer ->
            val atlas = textures.getOrNull(layer.texture)
            val first = layer.weight.size - CHESS_FRAME_VERTICES
            if (atlas == null || chessPlate == null || chessPieces == null || first < 0) null else {
                // Wall atlas UVs point to the centers of the first and last pixels.
                val x = layer.uv[2 * first].toInt()
                val y = layer.uv[2 * first + 1].toInt()
                val width = layer.uv[layer.uv.size - 2].toInt() - x + 1
                val height = layer.uv.last().toInt() - y + 1
                ScenePicture(atlas, IntOffset(x, y), IntSize(width, height), chessPlate, chessPieces)
            }
        }
    }
}

internal class ScenePicture(
    val atlas: ImageBitmap,
    val origin: IntOffset,
    val size: IntSize,
    val plate: ImageBitmap,
    val pieces: ImageBitmap,
) {
    // Prepare the masks alongside the decoded painting, before the room animates.
    val clarity = ChessClarity(plate, pieces)
}

internal class SceneLayer(
    val kind: Int,
    val texture: Int,
    val positions: FloatArray,
    val uv: FloatArray,
    val weight: FloatArray,
    val indices: ShortArray,
)

private const val SKY = 0
private const val SOLID = 1
private const val WATER = 3
private const val MUSICIANS_FRAME = 5

// The final surface in the Vermeer wall batch is the frame face, from _chess_frame in walls.py.
private const val VERMEER_WALL_TEXTURE = 1
private const val CHESS_FRAME_COLS = 15
private const val CHESS_FRAME_ROWS = 10
private const val CHESS_FRAME_VERTICES = CHESS_FRAME_COLS * CHESS_FRAME_ROWS

/**
 * The painting laid back over the ground from where it was painted. Seen from
 * further in, its pixels would be blown up, so where a vertex's weight says
 * so it gives way to the ground's own paint under it over this stretch of the
 * walk, linear in time.
 */
private const val DECAL = 4
private const val DECAL_FROM = 0.1f
private const val DECAL_TO = 0.7f

/** Nothing nearer the eye than this is drawn, in metres. */
private const val NEAR_CLIP = 0.05f

/** Where on the way in, linear in time, the painting gives way to the scene, and the head is free to turn. */
private const val REVEAL_FROM = 0.08f
private const val REVEAL_TO = 0.22f
private const val FREE_TO = 0.7f

/** How far ahead the frame stands in the scene, as a part of the route's length straight ahead. */
private const val WINDOW = 0.35f

/** The frame is never nearer than this, in metres, however short the route. */
private const val WINDOW_MIN = 0.5f

/** This close to the frame, in metres, the eye counts as through it. */
private const val THROUGH = 4f * NEAR_CLIP

/** The sea's brushwork: how much of it over the painted sea, and how far it drifts, in texture pixels. */
private const val WATER_STRENGTH = 0.3f
private const val WATER_DRIFT = 5f

/** Draws a [GalleryWallScene], one mesh per layer. */
internal class EnterPainting {
    private var forScene: GalleryWallScene? = null
    private var meshes: List<Mesh> = emptyList()
    private val eye = FloatArray(3)
    private var fx = 0f
    private var fy = 0f
    private var fz = -1f
    private var rx = 1f
    private var rz = 0f
    private var ux = 0f
    private var uy = 1f
    private var uz = 0f
    private var revisedChessPosition: ChessPosition? = null
    private var revisedChessImage: ImageBitmap? = null
    private val chessFrameQuad = FloatArray(8)
    private val chessFrameTransform = Matrix()
    private val musiciansFrameQuad = FloatArray(8)
    private val musiciansFrameTransform = Matrix()

    /** Frame corners from the last draw in image order, clockwise from the top left. */
    var chessFrame: List<Offset>? = null
        private set

    var chessFrameVisible by mutableStateOf(false)
        private set

    /** Artwork corners from the last draw, clockwise from the top left. */
    var musiciansFrame: List<Offset>? = null
        private set

    var musiciansFrameVisible by mutableStateOf(false)
        private set

    /** The focal length the scene was last drawn with, in pixels, so a drag turns it pixel for pixel. */
    var focal = 1f
        private set

    /** The frame's corners ahead of the eye, x, y, z, clipped to what is in front of it; and the outline they make. */
    private val corner = FloatArray(12)
    private val window = FloatArray(24)
    private val outline = Path()

    private class Mesh(val layer: SceneLayer, val vertices: Vertices, val paint: Paint) {
        val z = FloatArray(layer.weight.size)
    }

    fun prepare(scene: GalleryWallScene) {
        if (scene === forScene) return
        chessFrame = null
        chessFrameVisible = false
        musiciansFrame = null
        musiciansFrameVisible = false
        revisedChessPosition = null
        revisedChessImage = null
        forScene = scene
        meshes = scene.layers.mapNotNull { layer ->
            val texture = scene.textures.getOrNull(layer.texture) ?: return@mapNotNull null
            val n = layer.weight.size
            val uv = layer.uv
            val vertices = Vertices(
                VertexMode.Triangles,
                List(n) { Offset.Zero },
                List(n) { Offset(uv[2 * it], uv[2 * it + 1]) },
                List(n) { Color.White },
                layer.indices.map { it.toInt() },
            )
            val tile = if (layer.kind == WATER) TileMode.Repeated else TileMode.Clamp
            val paint = Paint().apply {
                filterQuality = FilterQuality.Medium
                shader = ImageShader(texture, tile, tile)
            }
            Mesh(layer, vertices, paint)
        }
    }

    private fun placeCamera(scene: GalleryWallScene, route: Float, yaw: Float, pitch: Float) {
        path(scene.route, smoothstep(0f, 1f, route.clamped(0f, 1f)), eye)
        val cp = cos(scene.tilt + pitch)
        val sp = sin(scene.tilt + pitch)
        rx = cos(yaw)
        rz = sin(yaw)
        fx = rz * cp
        fy = sp
        fz = -rx * cp
        ux = -rz * sp
        uy = cp
        uz = rx * sp
    }

    /** Measure the destination of the approach using the same lens as the room. */
    fun projectBoard(scene: GalleryWallScene, bounds: Rect, route: Float, yaw: Float, pitch: Float): List<Offset>? {
        val marker = meshes.lastOrNull() ?: return null
        if (marker.z.size != 4 || marker.layer.indices.isNotEmpty()) return null
        placeCamera(scene, route, yaw, pitch)
        project(marker, bounds.width / (2f * tan(scene.hFov / 2f)), bounds.center.x, bounds.center.y, 0f, 0f, 0f)
        return boardCorners()
    }

    /** An indexless four-vertex grid marks the board in the baked chess room. */
    fun boardCorners(): List<Offset>? {
        val marker = meshes.lastOrNull() ?: return null
        if (marker.z.size != 4 || marker.layer.indices.isNotEmpty()) return null
        return markerCorners(marker)
    }

    private fun markerCorners(marker: Mesh): List<Offset>? {
        val tl = screenCorner(marker, 0) ?: return null
        val tr = screenCorner(marker, 1) ?: return null
        val br = screenCorner(marker, 3) ?: return null
        val bl = screenCorner(marker, 2) ?: return null
        return listOf(tl, tr, br, bl)
    }

    /**
     * The scene, its painting lying on screen from [left], [top] to [right],
     * [bottom]: [progress] of the way stepped in, linear in time; [route] of
     * the way along the walk in, linear; the head turned [yaw] and tilted
     * [pitch] from the entry pose, in radians; [time] seconds inside.
     */
    fun draw(
        scope: DrawScope,
        scene: GalleryWallScene,
        image: ImageBitmap?,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        progress: Float,
        route: Float,
        yaw: Float,
        pitch: Float,
        time: Float,
        chessPosition: ChessPosition?,
    ) {
        chessFrame = null
        musiciansFrame = null
        val e = progress.clamped(0f, 1f)
        val reveal = smoothstep(REVEAL_FROM, REVEAL_TO, e)
        // Nothing moves until the painting has given way to the scene.
        val free = smoothstep(REVEAL_TO, FREE_TO, e)

        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val focal = (right - left) / 2f / tan(scene.hFov / 2f)
        this.focal = focal
        placeCamera(scene, route, yaw * free, pitch * free)
        val water = WATER_STRENGTH * smoothstep(0f, 0.3f, route)
        val walked = smoothstep(DECAL_FROM, DECAL_TO, route)

        // In a nested room the outer painting has already supplied the entry frame.
        val through = image == null || frame(scene, left, top, right, bottom, cx, cy, focal)
        val canEnterFrame = through && reveal == 1f
        val layers: DrawScope.() -> Unit = {
            for (mesh in meshes) {
                val layer = mesh.layer
                if (layer.kind == WATER && water <= 0.001f) continue
                project(mesh, focal, cx, cy, water, walked, time)
                if (layer.kind == MUSICIANS_FRAME && scene.musiciansPortrait != null) {
                    val corners = markerCorners(mesh)
                    if (corners != null && cross(corners[0], corners[1], corners[3]) > 0f) {
                        drawMusiciansFrame(scene.musiciansPortrait, corners)
                        if (canEnterFrame) musiciansFrame = corners
                    }
                }
                if (layer.indices.isEmpty()) continue
                drawIntoCanvas { it.drawVertices(mesh.vertices, BlendMode.Modulate, mesh.paint) }
                if (layer === scene.chessFrameLayer && (canEnterFrame || chessPosition != null)) {
                    val corners = chessFrameCorners(mesh)
                    if (canEnterFrame) chessFrame = corners
                    val picture = scene.chessPicture
                    if (corners != null && picture != null && chessPosition != null) {
                        drawRevisedChessFrame(picture, chessPosition, corners)
                    }
                }
            }
            // The painting itself over the scene until it gives way.
            if (image != null && reveal < 1f) {
                drawImage(
                    image = image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize((right - left).roundToInt(), (bottom - top).roundToInt()),
                    alpha = 1f - reveal,
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
        // Seen through the frame until the eye has gone through it.
        if (through) scope.layers() else scope.clipPath(outline, block = layers)
        chessFrameVisible = frameCenterVisible(chessFrame, scope.size)
        musiciansFrameVisible = frameCenterVisible(musiciansFrame, scope.size)
    }

    private fun frameCenterVisible(corners: List<Offset>?, viewport: Size): Boolean {
        if (corners == null) return false
        // The projected center is the intersection of the diagonals.
        val (topLeft, topRight, bottomRight, bottomLeft) = corners
        val start = cross(topRight, bottomLeft, topLeft)
        val along = start / (start - cross(topRight, bottomLeft, bottomRight))
        val x = lerp(topLeft.x, bottomRight.x, along)
        val y = lerp(topLeft.y, bottomRight.y, along)
        return x >= 0f && x < viewport.width && y >= 0f && y < viewport.height
    }

    private fun DrawScope.drawMusiciansFrame(image: ImageBitmap, corners: List<Offset>) {
        for (i in corners.indices) {
            musiciansFrameQuad[2 * i] = corners[i].x
            musiciansFrameQuad[2 * i + 1] = corners[i].y
        }
        if (!quadMatrix(musiciansFrameQuad, image.width.toFloat(), image.height.toFloat(), musiciansFrameTransform)) return
        withTransform({ transform(musiciansFrameTransform) }) {
            drawImage(image, dstSize = IntSize(image.width, image.height), filterQuality = FilterQuality.Medium)
        }
    }

    private fun DrawScope.drawRevisedChessFrame(
        picture: ScenePicture,
        position: ChessPosition,
        corners: List<Offset>,
    ) {
        for (i in corners.indices) {
            chessFrameQuad[2 * i] = corners[i].x
            chessFrameQuad[2 * i + 1] = corners[i].y
        }
        val width = picture.size.width.toFloat()
        val height = picture.size.height.toFloat()
        if (!quadMatrix(chessFrameQuad, width, height, chessFrameTransform)) return
        val frame = revisedChessImage?.takeIf { revisedChessPosition === position }
            ?: ImageBitmap(picture.size.width, picture.size.height).also { bitmap ->
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(width, height)) {
                    drawChessFrame(picture, Matrix(), position)
                }
                revisedChessPosition = position
                revisedChessImage = bitmap
            }
        withTransform({ transform(chessFrameTransform) }) {
            drawImage(frame, dstSize = picture.size, filterQuality = FilterQuality.Medium)
        }
    }

    fun hitChessFrame(position: Offset): List<Offset>? = hitFrame(chessFrame, position)

    fun hitMusiciansFrame(position: Offset): List<Offset>? = hitFrame(musiciansFrame, position)

    private fun hitFrame(corners: List<Offset>?, position: Offset): List<Offset>? {
        if (corners == null) return null
        for (i in corners.indices) {
            val a = corners[i]
            val b = corners[(i + 1) % corners.size]
            if (cross(a, b, position) < 0f) return null
        }
        return corners
    }

    private fun chessFrameCorners(mesh: Mesh): List<Offset>? {
        val first = mesh.z.size - CHESS_FRAME_VERTICES
        if (first < 0) return null
        val last = mesh.z.lastIndex
        val topLeft = screenCorner(mesh, first) ?: return null
        val topRight = screenCorner(mesh, first + CHESS_FRAME_COLS - 1) ?: return null
        val bottomRight = screenCorner(mesh, last) ?: return null
        val bottomLeft = screenCorner(mesh, last - CHESS_FRAME_COLS + 1) ?: return null
        if (cross(topLeft, topRight, bottomLeft) <= 0f) return null
        return listOf(topLeft, topRight, bottomRight, bottomLeft)
    }

    private fun screenCorner(mesh: Mesh, vertex: Int): Offset? {
        if (mesh.z[vertex] < NEAR_CLIP) return null
        val positions = mesh.vertices.positions
        return Offset(positions[2 * vertex], positions[2 * vertex + 1])
    }

    private fun cross(a: Offset, b: Offset, p: Offset): Float =
        (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)

    /**
     * Outlines in [outline] the frame as the eye now sees it: the painting's
     * rectangle from [left], [top] to [right], [bottom] as seen from the start
     * of the route, laid at [WINDOW] of the way along it, and seen from where
     * the eye is now, looking along [fx], [fy], [fz] with [rx], [rz] to its
     * right and [ux], [uy], [uz] up. True once the eye is through it, with the
     * outline left empty.
     */
    private fun frame(
        scene: GalleryWallScene,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cx: Float,
        cy: Float,
        focal: Float,
    ): Boolean {
        outline.reset()
        val route = scene.route
        // The entry pose: at the start of the route, not turned, tilted as painted.
        val cp = cos(scene.tilt)
        val sp = sin(scene.tilt)
        val f0y = sp; val f0z = -cp
        val u0y = cp; val u0z = sp
        val ahead = if (route.size >= 6) {
            val n = route.size - 3
            (route[n + 1] - route[1]) * f0y + (route[n + 2] - route[2]) * f0z
        } else {
            0f
        }
        val distance = max(WINDOW_MIN, WINDOW * ahead)
        // How far the eye has come towards it. Within a hair of it, the frame
        // already fills the view — and any nearer, its corners would all fall
        // behind the near clip and leave nothing to see through for a frame.
        val gone = (eye[1] - route[1]) * f0y + (eye[2] - route[2]) * f0z
        if (gone >= distance - THROUGH) return true

        // The corners clockwise from the top left, in the world, then about the eye as it is now.
        for (k in 0..3) {
            val sx = (if (k == 0 || k == 3) left else right) - cx
            val sy = cy - (if (k < 2) top else bottom)
            val wx = route[0] + distance * sx / focal
            val wy = route[1] + distance * (f0y + u0y * sy / focal)
            val wz = route[2] + distance * (f0z + u0z * sy / focal)
            val dx = wx - eye[0]
            val dy = wy - eye[1]
            val dz = wz - eye[2]
            corner[3 * k] = dx * rx + dz * rz
            corner[3 * k + 1] = dx * ux + dy * uy + dz * uz
            corner[3 * k + 2] = dx * fx + dy * fy + dz * fz
        }
        // Cut to what is in front of the eye, then laid on screen.
        var count = 0
        for (k in 0..3) {
            val a = 3 * k
            val b = 3 * ((k + 1) % 4)
            val za = corner[a + 2]
            val zb = corner[b + 2]
            if (za >= NEAR_CLIP) {
                window[3 * count] = corner[a]; window[3 * count + 1] = corner[a + 1]; window[3 * count + 2] = za
                count++
            }
            if ((za >= NEAR_CLIP) != (zb >= NEAR_CLIP)) {
                val t = (NEAR_CLIP - za) / (zb - za)
                window[3 * count] = lerp(corner[a], corner[b], t)
                window[3 * count + 1] = lerp(corner[a + 1], corner[b + 1], t)
                window[3 * count + 2] = NEAR_CLIP
                count++
            }
        }
        for (k in 0 until count) {
            val x = cx + focal * window[3 * k] / window[3 * k + 2]
            val y = cy - focal * window[3 * k + 1] / window[3 * k + 2]
            if (k == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
        }
        // Nothing of it left in front of the eye: as good as through.
        if (count < 3) {
            outline.reset()
            return true
        }
        outline.close()
        return false
    }

    private fun project(
        mesh: Mesh,
        focal: Float,
        cx: Float,
        cy: Float,
        water: Float,
        walked: Float,
        time: Float,
    ) {
        val layer = mesh.layer
        val p = layer.positions
        val out = mesh.vertices.positions
        val colors = mesh.vertices.colors
        val z = mesh.z
        val sky = layer.kind == SKY
        val ex = if (sky) 0f else eye[0]
        val ey = if (sky) 0f else eye[1]
        val ez = if (sky) 0f else eye[2]
        val clip = if (sky) 1e-3f else NEAR_CLIP
        for (n in z.indices) {
            val dx = p[3 * n] - ex
            val dy = p[3 * n + 1] - ey
            val dz = p[3 * n + 2] - ez
            val zc = dx * fx + dy * fy + dz * fz
            z[n] = zc
            val zz = if (zc < clip) clip else zc
            out[2 * n] = cx + focal * (dx * rx + dz * rz) / zz
            out[2 * n + 1] = cy - focal * (dx * ux + dy * uy + dz * uz) / zz
        }
        if (layer.kind == WATER) {
            // A small drift of the brushwork over the fixed sea, faded at the shore and the horizon.
            val uv = layer.uv
            val tex = mesh.vertices.textureCoordinates
            for (n in z.indices) {
                val u = uv[2 * n]
                val v = uv[2 * n + 1]
                tex[2 * n] = u + WATER_DRIFT * (sin(v * 0.021f + time * 0.7f) + 0.6f * sin(u * 0.013f - time * 0.45f))
                tex[2 * n + 1] = v + WATER_DRIFT * 0.6f * sin(u * 0.017f + time * 0.6f)
                colors[n] = alphaWhite(layer.weight[n] * water)
            }
        } else if (layer.kind == DECAL) {
            for (n in z.indices) colors[n] = alphaWhite(1f - walked * layer.weight[n])
        }

        // Triangles behind the eye, and the backs of solid ones, are left out.
        val src = layer.indices
        val dst = mesh.vertices.indices
        val solid = layer.kind == SOLID || layer.kind == DECAL
        var t = 0
        while (t < src.size) {
            val a = src[t].toInt()
            val b = src[t + 1].toInt()
            val c = src[t + 2].toInt()
            var drop = z[a] < clip || z[b] < clip || z[c] < clip
            if (!drop && solid) {
                val area = (out[2 * b] - out[2 * a]) * (out[2 * c + 1] - out[2 * a + 1]) -
                    (out[2 * c] - out[2 * a]) * (out[2 * b + 1] - out[2 * a + 1])
                drop = area > 0f
            }
            dst[t] = if (drop) 0 else src[t]
            dst[t + 1] = if (drop) 0 else src[t + 1]
            dst[t + 2] = if (drop) 0 else src[t + 2]
            t += 3
        }
    }
}

/** The point [t] of the way along a Catmull-Rom route through [points], x, y, z into [out]. */
private fun path(points: FloatArray, t: Float, out: FloatArray) {
    val count = points.size / 3
    if (count == 0) return
    if (count == 1) { points.copyInto(out, 0, 0, 3); return }
    val segments = count - 1
    val s = t.clamped(0f, 1f) * segments
    val i = s.toInt().coerceAtMost(segments - 1)
    val f = s - i
    val i0 = (i - 1).coerceAtLeast(0)
    val i3 = (i + 2).coerceAtMost(segments)
    for (k in 0..2) {
        val p0 = points[3 * i0 + k]
        val p1 = points[3 * i + k]
        val p2 = points[3 * (i + 1) + k]
        val p3 = points[3 * i3 + k]
        out[k] = 0.5f * (2f * p1 + (-p0 + p2) * f + (2f * p0 - 5f * p1 + 4f * p2 - p3) * f * f +
            (-p0 + 3f * p1 - 3f * p2 + p3) * f * f * f)
    }
}

private fun alphaWhite(alpha: Float): Int = ((alpha.clamped(0f, 1f) * 255f).roundToInt() shl 24) or 0xFFFFFF

private fun Float.radians(): Float = this * (PI.toFloat() / 180f)

private class LittleEndian(private val bytes: ByteArray) {
    private var at = 0

    fun int(): Int {
        val v = (bytes[at].toInt() and 0xFF) or
            ((bytes[at + 1].toInt() and 0xFF) shl 8) or
            ((bytes[at + 2].toInt() and 0xFF) shl 16) or
            ((bytes[at + 3].toInt() and 0xFF) shl 24)
        at += 4
        return v
    }

    fun float(): Float = Float.fromBits(int())

    fun short(): Short {
        val v = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)
        at += 2
        return v.toShort()
    }
}
