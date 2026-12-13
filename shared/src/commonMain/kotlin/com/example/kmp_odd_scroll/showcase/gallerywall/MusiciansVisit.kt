package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.musicians_balcony
import kmpoddscroll.shared.generated.resources.musicians_courtyard_cube
import kmpoddscroll.shared.generated.resources.musicians_figures
import kmpoddscroll.shared.generated.resources.musicians_fret
import kmpoddscroll.shared.generated.resources.musicians_galata
import kmpoddscroll.shared.generated.resources.musicians_pick
import kmpoddscroll.shared.generated.resources.musicians_petals
import kmpoddscroll.shared.generated.resources.musicians_songbirds
import kmpoddscroll.shared.generated.resources.musicians_sultan
import kmpoddscroll.shared.generated.resources.musicians_room
import kmpoddscroll.shared.generated.resources.musicians_tambourine_rest_drum
import kmpoddscroll.shared.generated.resources.musicians_tambourine_rest_arm
import kmpoddscroll.shared.generated.resources.musicians_tambourine_far_arm
import kmpoddscroll.shared.generated.resources.musicians_tambourine_raised
import kmpoddscroll.shared.generated.resources.musicians_tambourine_near_arm
import kmpoddscroll.shared.generated.resources.musicians_tulips
import kmpoddscroll.shared.generated.resources.musicians_garden
import kmpoddscroll.shared.generated.resources.musicians_pool
import kmpoddscroll.shared.generated.resources.musicians_window
import kmpoddscroll.shared.generated.resources.musicians_wall_fountain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import kotlin.math.PI

internal class MusiciansVisit(private val sound: MusiciansSound, startInside: Boolean) {
    var inside by mutableStateOf(startInside)
        private set
    var performance by mutableStateOf<MusiciansPerformance?>(null)
    val gaze = RoomGaze(-.03f, PI.toFloat() / 2f, -.40f, 1.16f, sensitivity = 1.3f)
    var seconds by mutableDoubleStateOf(0.0)
        private set
    var courtyardSeconds by mutableDoubleStateOf(0.0)
        private set
    var audienceSeconds by mutableDoubleStateOf(-1.0)
        private set
    var tossSeconds by mutableDoubleStateOf(-1.0)
        private set

    // Start audio in the painting tap or button click while browser user activation is available.
    fun enter() {
        inside = true
        gaze.faceForward()
        seconds = 0.0
        courtyardSeconds = 0.0
        audienceSeconds = -1.0
        tossSeconds = -1.0
        sound.play()
    }

    fun leave() {
        if (!inside) return
        inside = false
        gaze.hold()
        sound.stop()
    }

    suspend fun followScore() {
        var previous = withFrameNanos { it }
        while (true) {
            withFrameNanos { frame ->
                val dt = (frame - previous) / 1e9
                seconds = sound.positionSeconds() ?: (seconds + dt)
                courtyardSeconds += dt
                // Looking up wakes the listeners. Start the throws once either girl is in view.
                if (audienceSeconds >= 0.0) audienceSeconds += dt
                else if (gaze.direction.y > .35f) audienceSeconds = 0.0
                if (tossSeconds >= 0.0) tossSeconds += dt
                else if (performance?.throwerVisible == true) tossSeconds = 0.0
                previous = frame
            }
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun rememberMusiciansVisit(startInside: Boolean): MusiciansVisit {
    val sound = rememberMusiciansSound()
    val visit = remember(sound) { MusiciansVisit(sound, startInside) }
    LaunchedEffect(visit) {
        // Warm the score and rig while looking around the chess room.
        val environment = getSystemResourceEnvironment()
        visit.performance = coroutineScope {
            fun load(resource: DrawableResource) = async {
                val bytes = getDrawableResourceBytes(environment, resource)
                withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() }
            }
            val courtyard = load(Res.drawable.musicians_courtyard_cube)
            val galata = load(Res.drawable.musicians_galata)
            val sultan = load(Res.drawable.musicians_sultan)
            val garden = load(Res.drawable.musicians_garden)
            val window = load(Res.drawable.musicians_window)
            val pool = load(Res.drawable.musicians_pool)
            val wallFountain = load(Res.drawable.musicians_wall_fountain)
            val tulips = load(Res.drawable.musicians_tulips)
            val balcony = load(Res.drawable.musicians_balcony)
            val petals = load(Res.drawable.musicians_petals)
            val songbirds = load(Res.drawable.musicians_songbirds)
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
                    pick.await(), fret.await(), player, score, CourtyardFountain(pool.await(), songbirds.await()),
                    CourtyardPetals(petals.await()), tulips.await(), wallFountain.await(),
                    garden.await(), window.await(), galata.await(), CourtyardSultan(sultan.await()),
                )
            }
        }
    }
    LaunchedEffect(visit, visit.inside) {
        if (visit.inside) visit.followScore()
    }
    LaunchedEffect(visit) { visit.gaze.follow() }
    return visit
}
