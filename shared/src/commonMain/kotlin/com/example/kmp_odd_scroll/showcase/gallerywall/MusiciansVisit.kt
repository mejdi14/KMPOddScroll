package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.musicians_drum
import kmpoddscroll.shared.generated.resources.musicians_figures
import kmpoddscroll.shared.generated.resources.musicians_fret
import kmpoddscroll.shared.generated.resources.musicians_pick
import kmpoddscroll.shared.generated.resources.musicians_room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import kotlin.math.abs

internal class MusiciansVisit(private val sound: MusiciansSound) {
    var performance by mutableStateOf<MusiciansPerformance?>(null)
    private var corners by mutableStateOf<List<Offset>?>(null)
    private var entryViewport = IntSize.Zero
    private val travel = Animatable(0f)
    private var seconds by mutableDoubleStateOf(0.0)
    var entering by mutableStateOf(false)
        private set
    val active get() = corners != null

    fun enter(frame: List<Offset>?, viewport: IntSize): Boolean {
        if (frame == null || active || performance == null || viewport == IntSize.Zero) return false
        registerFrame(frame, viewport)
        seconds = 0.0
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
                seconds = sound.positionSeconds() ?: (seconds + (frame - previous) / 1e9)
                previous = frame
            }
        }
    }

    fun draw(
        scope: DrawScope, portal: PaintingEntry, viewport: IntSize, renderer: EnterPainting,
        drawChess: DrawScope.() -> Unit,
    ) {
        if (!active) {
            scope.drawChess()
            return
        }
        if (entryViewport != viewport) {
            // The same framed picture projects differently after rotation or a window resize.
            scope.drawChess()
            renderer.musiciansFrame?.let { registerFrame(it, viewport) }
        }
        val opening = corners ?: return
        portal.drawOuter(scope, opening, travel.value, drawChess)
        portal.draw(scope, travel.value) { photo, walk -> performance?.draw(this, photo, walk, seconds) }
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
        val images = coroutineScope {
            listOf(Res.drawable.musicians_room, Res.drawable.musicians_figures, Res.drawable.musicians_pick,
                Res.drawable.musicians_fret, Res.drawable.musicians_drum).map {
                async {
                    val bytes = getDrawableResourceBytes(environment, it)
                    withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() }
                }
            }.awaitAll()
        }
        val score = Res.readBytes("files/musicians_score.txt").decodeToString()
        visit.performance = withContext(Dispatchers.Default) {
            MusiciansPerformance(images[0], images[1], images[2], images[3], images[4], score)
        }
    }
    LaunchedEffect(visit, visit.entering, visit.active) { visit.walk() }
    LaunchedEffect(visit, visit.entering) { if (visit.entering) visit.followScore() }
    return visit
}
