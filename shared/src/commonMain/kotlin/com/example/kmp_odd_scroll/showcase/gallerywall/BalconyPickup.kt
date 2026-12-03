package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntRect
import com.example.kmp_odd_scroll.showcase.internal.smoothstep

/** Register each painted view at the cuff and palm. As the forearm turns toward
 * the viewer its projected length changes, but its thickness stays constant. */
private class ArmView(atlas: ImageBitmap, crop: IntRect, base: Offset, palm: Offset) {
    private val mesh = PaintedMesh(atlas, 0, 0, spacing = 7, source = crop)
    private val axis = palm - base
    private val length = axis.getDistance()
    private val coordinates = mesh.points.map {
        val d = it - base
        Offset((d.x * axis.x + d.y * axis.y) / (length * length),
            (axis.x * d.y - axis.y * d.x) / length)
    }

    fun draw(scope: DrawScope, pose: ThrowPose, shift: Offset, alpha: Float) {
        if (alpha <= 0f) return
        val along = pose.hand - pose.cuff
        val across = Offset(-along.y, along.x) / along.getDistance()
        mesh.draw(scope, alpha) { i, _ ->
            val uv = coordinates[i]
            val p = pose.cuff + along * uv.x + across * uv.y
            BalconyGroup.Rose.point(p.x, p.y) + shift
        }
    }
}

internal class BasketReach(atlas: ImageBitmap) {
    // Registered crops from pickup_parts in scripts/musicians/balcony.py.
    private val raised = ArmView(atlas, IntRect(676, 772, 832, 930), Offset(27f, 116f), Offset(102f, 36f))
    private val front = ArmView(atlas, IntRect(452, 772, 512, 906), Offset(32f, 115f), Offset(31f, 28f))
    private val cupped = ArmView(atlas, IntRect(676, 516, 840, 648), Offset(142f, 106f), Offset(42f, 26f))
    private val picking = ArmView(atlas, IntRect(452, 516, 648, 602), Offset(180f, 26f), Offset(21f, 73f))

    fun draw(scope: DrawScope, pose: ThrowPose, shift: Offset) {
        val turn = smoothstep(.19f, .25f, pose.reach)
        val cup = smoothstep(.46f, .52f, pose.reach)
        val dip = smoothstep(.75f, .81f, pose.reach)
        raised.draw(scope, pose, shift, 1f - turn)
        front.draw(scope, pose, shift, turn - cup)
        cupped.draw(scope, pose, shift, cup - dip)
        picking.draw(scope, pose, shift, dip)
    }
}
