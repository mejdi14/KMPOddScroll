package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.cos
import kotlin.math.sin

// The arm, wristwatch and fingers are traced from the player on the right.
// The second half of the atlas fills the place her arm normally covers.
internal class ChessReplyHand(private val atlas: ImageBitmap) {
    private val origin = IntOffset(1378, 578)
    private val crop = IntSize(atlas.width / 2, atlas.height)
    private val rest = Arm(Offset(1417f, 610f), Offset(1502f, 768f),
        Offset(1521f, 954f), Offset(1474f, 1047f))
    private val curlOffset = Offset(4f, -13f)
    // The bare shoulder turns in the armhole. Only the tambourine player's
    // sewn sleeve needs to keep a strip of fabric pinned to the bodice.
    private val arm = PaintedArm(atlas, origin.x, origin.y, rest,
        IntRect(0, 0, crop.width, crop.height), spacing = 8, curlOffset = curlOffset, pinnedShoulderLength = 0f)

    fun draw(scope: DrawScope, contact: Offset, reach: Float, grip: Float) {
        if (reach <= 0f) return
        scope.drawImage(atlas, srcOffset = IntOffset(crop.width, 0), srcSize = crop,
            dstOffset = origin, dstSize = crop, filterQuality = FilterQuality.Medium)

        // The fingertips clear the standing pieces on the way in and out. Once
        // in contact, the curl and wrist turn pivot around the piece's neck.
        val fingers = lerp(rest.fingers, contact, reach) - Offset(0f, 240f * reach * (1f - reach))
        val angle = .56f * reach
        val axis = Offset(cos(angle), sin(angle)) * (1f - .12f * reach)
        fun turn(v: Offset) = axis * v.x + Offset(-axis.y, axis.x) * v.y
        val openFingers = fingers - turn(curlOffset) * grip
        val wrist = openFingers - turn(rest.fingers - rest.wrist)
        // Both segments come out of foreshortening as she reaches across the rug.
        val length = maxOf(1f, (wrist - rest.shoulder).getDistance() / (.99f * (rest.upper + rest.forearm)))
        val elbow = armElbow(rest.shoulder, wrist, rest.upper * length, rest.forearm * length)
        arm.draw(scope, 1f, rest.shoulder, elbow, wrist, openFingers, curl = grip)
    }
}
