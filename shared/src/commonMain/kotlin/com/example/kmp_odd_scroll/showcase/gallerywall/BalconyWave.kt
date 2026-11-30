package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntRect
import com.example.kmp_odd_scroll.showcase.internal.lerp
import com.example.kmp_odd_scroll.showcase.internal.smoothstep
import kotlin.math.cos
import kotlin.math.sin

// Registered crops in the forearm strip packed by scripts/musicians/balcony.py.
internal enum class BalconyWave(
    val left: Int, val top: Int, width: Int, height: Int,
    val cuff: Offset, val wrist: Offset, val delay: Double, val speed: Double,
) {
    Boy(363, 225, 63, 144, Offset(401f, 356f), Offset(397f, 294f), 1.1, 1.05),
    Friend(319, 106, 92, 135, Offset(375f, 226f), Offset(367f, 207f), 2.6, .85),
    Child(229, 256, 53, 132, Offset(261f, 372f), Offset(258f, 317f), .05, 1.21),
    Woman(353, 191, 67, 159, Offset(391f, 335f), Offset(386f, 274f), 4.2, .94);

    private val x = ordinal * 448 + 3
    val source = IntRect(x, 1027, x + width, 1027 + height)
}

private val wavePoses = floatArrayOf(0f, -.34f, .73f, -.82f, 1f, -.91f, .71f, -.55f, .20f, 0f)

private fun waveAt(time: Float): Float {
    val frame = (time / .38f).coerceIn(0f, wavePoses.lastIndex.toFloat())
    val i = frame.toInt()
    return lerp(wavePoses[i], wavePoses[minOf(i + 1, wavePoses.lastIndex)], smoothstep(0f, 1f, frame - i))
}

internal class WavingArm(atlas: ImageBitmap, val wave: BalconyWave) {
    private val mesh = PaintedMesh(atlas, wave.left, wave.top, spacing = 9, source = wave.source)
    // Blend into the painted cuff and the heel of the palm. Fingers keep their silhouette.
    private val forearm = mesh.points.map { smoothstep(0f, 25f, wave.cuff.y - it.y) }
    private val hand = mesh.points.map { smoothstep(-8f, 14f, wave.wrist.y - it.y) }

    inline fun draw(scope: DrawScope, elapsed: Double, place: (Offset) -> Offset) {
        val t = (((elapsed - wave.delay).coerceAtLeast(0.0) * wave.speed) % 8.2).toFloat()
        val armAngle = .20f * waveAt(t)
        val wristAngle = .24f * waveAt(t - .075f)
        val armSin = sin(armAngle)
        val armCos = cos(armAngle) - 1f
        val wristSin = sin(wristAngle)
        val wristCos = cos(wristAngle) - 1f
        mesh.draw(scope) { i, p ->
            val finger = p - wave.wrist
            val bent = p + Offset(wristCos * finger.x - wristSin * finger.y,
                wristSin * finger.x + wristCos * finger.y) * hand[i]
            val sleeve = bent - wave.cuff
            place(bent + Offset(armCos * sleeve.x - armSin * sleeve.y,
                armSin * sleeve.x + armCos * sleeve.y) * forearm[i])
        }
    }
}
