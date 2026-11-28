package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.musicians_balcony
import kmpoddscroll.shared.generated.resources.musicians_courtyard
import kmpoddscroll.shared.generated.resources.musicians_figures
import kmpoddscroll.shared.generated.resources.musicians_fret
import kmpoddscroll.shared.generated.resources.musicians_pick
import kmpoddscroll.shared.generated.resources.musicians_room
import kmpoddscroll.shared.generated.resources.musicians_tambourine_rest_drum
import kmpoddscroll.shared.generated.resources.musicians_tambourine_rest_arm
import kmpoddscroll.shared.generated.resources.musicians_tambourine_far_arm
import kmpoddscroll.shared.generated.resources.musicians_tambourine_raised
import kmpoddscroll.shared.generated.resources.musicians_tambourine_near_arm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import kotlin.math.abs
import kotlin.math.exp

internal class MusiciansVisit(private val sound: MusiciansSound) {
    var performance by mutableStateOf<MusiciansPerformance?>(null)
    private var corners by mutableStateOf<List<Offset>?>(null)
    private var entryViewport = IntSize.Zero
    private val travel = Animatable(0f)
    private var seconds by mutableDoubleStateOf(0.0)
    private var entrySeconds by mutableFloatStateOf(0f)
    var balconyTarget by mutableFloatStateOf(0f)
        private set
    private var balconyLook by mutableFloatStateOf(0f)
    private var audienceSeconds by mutableDoubleStateOf(-1.0)
    var entering by mutableStateOf(false)
        private set
    val active get() = corners != null

    val canLook by derivedStateOf { entering && travel.value == 1f }

    fun lookAtBalcony(amount: Float) {
        if (!canLook) return
        balconyTarget = amount.coerceIn(0f, 1f)
        if (audienceSeconds < 0.0 && balconyTarget > .025f) audienceSeconds = 0.0
    }

    fun enter(frame: List<Offset>?, viewport: IntSize): Boolean {
        if (frame == null || active || performance == null || viewport == IntSize.Zero) return false
        registerFrame(frame, viewport)
        seconds = 0.0
        balconyTarget = 0f
        balconyLook = 0f
        audienceSeconds = -1.0
        entrySeconds = 0f
        entering = true
        sound.play()
        return true
    }

    private fun registerFrame(frame: List<Offset>, viewport: IntSize) {
        corners = frame.map { Offset(it.x / viewport.width, it.y / viewport.height) }
        entryViewport = viewport
    }

    fun leave() {
        entering = false
        sound.stop()
    }

    suspend fun walk() {
        if (!active) return
        val goal = if (entering) 1f else 0f
        travel.animateTo(goal, tween((abs(goal - travel.value) * 1450).toInt(), easing = LinearEasing))
        if (!entering) corners = null
    }

    suspend fun followScore() {
        var previous = withFrameNanos { it }
        while (true) {
            withFrameNanos { frame ->
                val dt = (frame - previous) / 1e9
                seconds = sound.positionSeconds() ?: (seconds + dt)
                // Petals already in the air keep falling when the duet loops or the gaze returns.
                if (audienceSeconds >= 0.0) audienceSeconds += dt
                balconyLook += (balconyTarget - balconyLook) * (1.0 - exp(-dt * 10.0)).toFloat()
                entrySeconds = maxOf(entrySeconds, seconds.toFloat()).coerceAtMost(3f)
                previous = frame
            }
        }
    }

    fun draw(
        scope: DrawScope, portal: PaintingEntry, viewport: IntSize, musiciansFrame: () -> List<Offset>?,
        drawChess: DrawScope.() -> Unit,
    ) {
        if (!active) {
            scope.drawChess()
            return
        }
        if (entryViewport != viewport) {
            // The same framed picture projects differently after rotation or a window resize.
            scope.drawChess()
            musiciansFrame()?.let { registerFrame(it, viewport) }
        }
        val opening = corners ?: return
        portal.drawOuter(scope, opening, travel.value, drawChess)
        portal.draw(scope, travel.value) { photo, walk ->
            performance?.draw(this, photo, walk, seconds, entrySeconds, balconyLook, audienceSeconds)
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun rememberMusiciansVisit(): MusiciansVisit {
    val sound = rememberMusiciansSound()
    val visit = remember(sound) { MusiciansVisit(sound) }
    LaunchedEffect(visit) {
        // Warm the score and rig while looking around the chess room.
        val environment = getSystemResourceEnvironment()
        visit.performance = coroutineScope {
            fun load(resource: DrawableResource) = async {
                val bytes = getDrawableResourceBytes(environment, resource)
                withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() }
            }
            val courtyard = load(Res.drawable.musicians_courtyard)
            val balcony = load(Res.drawable.musicians_balcony)
            val room = load(Res.drawable.musicians_room)
            val figures = load(Res.drawable.musicians_figures)
            val pick = load(Res.drawable.musicians_pick)
            val fret = load(Res.drawable.musicians_fret)
            val restDrum = load(Res.drawable.musicians_tambourine_rest_drum)
            val restArm = load(Res.drawable.musicians_tambourine_rest_arm)
            val farArm = load(Res.drawable.musicians_tambourine_far_arm)
            val raisedDrum = load(Res.drawable.musicians_tambourine_raised)
            val nearArm = load(Res.drawable.musicians_tambourine_near_arm)
            val score = Res.readBytes("files/musicians_score.txt").decodeToString()
            withContext(Dispatchers.Default) {
                val player = TambourinePlayer(restDrum.await(), restArm.await(), farArm.await(), raisedDrum.await(), nearArm.await())
                MusiciansPerformance(
                    courtyard.await(), BalconyAudience(balcony.await()), room.await(), figures.await(),
                    pick.await(), fret.await(), player, score,
                )
            }
        }
    }
    LaunchedEffect(visit, visit.entering, visit.active) { visit.walk() }
    LaunchedEffect(visit, visit.entering) { if (visit.entering) visit.followScore() }
    return visit
}
