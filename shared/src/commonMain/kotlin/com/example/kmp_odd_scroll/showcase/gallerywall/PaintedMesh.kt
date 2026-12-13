package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntRect

/** A cropped piece of paint with registration in the full portrait and fixed texture coordinates. */
internal class PaintedMesh(
    image: ImageBitmap, left: Int, top: Int, spacing: Int,
    source: IntRect = IntRect(0, 0, image.width, image.height),
    colorFilter: ColorFilter? = null,
) {
    private val cols = (source.width + spacing - 1) / spacing
    private val rows = (source.height + spacing - 1) / spacing
    val points = List((cols + 1) * (rows + 1)) { i ->
        Offset(
            left + (i % (cols + 1)) * source.width.toFloat() / cols,
            top + (i / (cols + 1)) * source.height.toFloat() / rows,
        )
    }
    private val uv = points.map { Offset(it.x - left + source.left, it.y - top + source.top) }
    private val vertices = Vertices(VertexMode.Triangles, points, uv, List(uv.size) { Color.White }, buildList {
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
        this.colorFilter = colorFilter
    }

    inline fun draw(
        scope: DrawScope, alpha: Float = 1f, blend: BlendMode = BlendMode.SrcOver,
        position: (Int, Offset) -> Offset,
    ) {
        if (alpha <= 0f) return
        paint.alpha = alpha
        paint.blendMode = blend
        val positions = vertices.positions
        for (i in points.indices) {
            val p = position(i, points[i])
            positions[2 * i] = p.x
            positions[2 * i + 1] = p.y
        }
        scope.drawIntoCanvas { it.drawVertices(vertices, BlendMode.Modulate, paint) }
    }
}
