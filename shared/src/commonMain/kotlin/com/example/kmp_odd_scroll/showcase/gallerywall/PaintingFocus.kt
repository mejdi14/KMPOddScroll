package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer

@Composable
internal fun rememberPaintingFocus(): PaintingFocus {
    val scene = rememberGraphicsLayer()
    val background = rememberGraphicsLayer()
    return remember(scene, background) { PaintingFocus(scene, background) }
}

/** Record the room once. Replay the sharp frame over the frosted room as its perspective changes. */
internal class PaintingFocus(private val scene: GraphicsLayer, private val background: GraphicsLayer) {
    private val outline = Path()

    fun draw(scope: DrawScope, amount: Float, frame: Rect, projection: Matrix, room: DrawScope.() -> Unit) {
        val radius = scope.size.minDimension * .038f * amount
        if (radius < .5f) {
            scope.room()
            return
        }
        with(scope) {
            scene.record { room() }
            background.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            background.record { drawLayer(scene) }
            drawLayer(background)
            drawRect(Color.White, alpha = .12f * amount)

            outline.reset()
            val start = projection.map(frame.topLeft)
            outline.moveTo(start.x, start.y)
            projection.map(frame.topRight).let { outline.lineTo(it.x, it.y) }
            projection.map(frame.bottomRight).let { outline.lineTo(it.x, it.y) }
            projection.map(frame.bottomLeft).let { outline.lineTo(it.x, it.y) }
            outline.close()
            clipPath(outline) { drawLayer(scene) }
        }
    }
}
