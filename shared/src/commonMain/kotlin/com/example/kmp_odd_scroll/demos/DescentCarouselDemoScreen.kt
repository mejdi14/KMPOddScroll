package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import io.github.mejdi14.oddscroll.descentcarousel.DescentCarouselItem
import io.github.mejdi14.oddscroll.descentcarousel.DescentCarouselScroll
import io.github.mejdi14.oddscroll.descentcarousel.rememberDescentCarouselScrollState
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.wide_basalt
import kmpoddscroll.shared.generated.resources.wide_falls
import kmpoddscroll.shared.generated.resources.wide_forest
import kmpoddscroll.shared.generated.resources.wide_peaks
import kmpoddscroll.shared.generated.resources.wide_sounds
import org.jetbrains.compose.resources.imageResource

/** An imagined dive, using the silhouettes of the landscape photographs as landmarks. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DescentCarouselDemoScreen() {
    val sounds = imageResource(Res.drawable.wide_sounds)
    val forest = imageResource(Res.drawable.wide_forest)
    val falls = imageResource(Res.drawable.wide_falls)
    val peaks = imageResource(Res.drawable.wide_peaks)
    val basalt = imageResource(Res.drawable.wide_basalt)
    val levels = remember(sounds, forest, falls, peaks, basalt) {
        listOf(
            DescentCarouselItem(
                image = sounds,
                title = "Rose channel",
                depthMeters = 0,
                zone = "Surface",
                introduction = "At dawn a pink ribbon winds between the headlands. From the deck I can follow it " +
                    "all the way to the bend where we set the buoy last night.",
                observation = "I lower the camera until the lens is half under. Each small wave folds the hills " +
                    "over themselves. A comb jelly turns once in the reflection and disappears.",
                facts = listOf("Time" to "05:42", "Tide" to "Rising", "Sighting" to "Comb jelly"),
            ),
            DescentCarouselItem(
                image = forest,
                title = "Kelp aisle",
                depthMeters = 18,
                zone = "Sunlight",
                introduction = "The kelp stands in two rows like the trees along a path. A gap in the canopy " +
                    "lets a shaft of gold through to the sand.",
                observation = "I hold the camera still for three swells. Each time the blades lean apart, " +
                    "a small shoal crosses the bright patch in the same direction.",
                facts = listOf("Bottom" to "Fine sand", "Swell" to "Slow", "Visibility" to "12 m"),
            ),
            DescentCarouselItem(
                image = falls,
                title = "Amber veil",
                depthMeters = 450,
                zone = "Twilight",
                introduction = "A curtain of plankton drops past the port window. The low beam catches " +
                    "its edge and turns a thin strip the colour of a waterfall at sunset.",
                observation = "We cut the lamps. Against the last of the blue, the curtain separates into " +
                    "hundreds of little commas. Some are swimming up through the falling grains.",
                facts = listOf("Bearing" to "West", "Light" to "Faint blue", "Drift" to "Downward"),
            ),
            DescentCarouselItem(
                image = peaks,
                title = "Hidden ridge",
                depthMeters = 1500,
                zone = "Midnight",
                introduction = "The sonar traces three teeth above a flat floor. Close up, the middle peak " +
                    "has a narrow ledge with a row of white fans along its lip.",
                observation = "A bank of silt rolls across the saddle like low cloud. We back away and watch " +
                    "the tips of the fans emerge one by one.",
                facts = listOf("Relief" to "86 m", "Rock" to "Fractured lava", "Sighting" to "Sea fans"),
            ),
            DescentCarouselItem(
                image = basalt,
                title = "Stone wells",
                depthMeters = 4000,
                zone = "Abyss",
                introduction = "The lander settles beside a pavement of dark basalt. Each block has a shallow " +
                    "hollow that holds a lens of pale sediment.",
                observation = "On the last pass a brittle star stretches one arm across the seam between two " +
                    "blocks. Its trail is the only mark in the nearest hollow.",
                facts = listOf("Station" to "05", "Seabed" to "Basalt blocks", "Sighting" to "Brittle star"),
            ),
        )
    }

    val state = rememberDescentCarouselScrollState()
    BackHandler(enabled = state.isDetailOpen, onBack = state::closeDetail)
    DescentCarouselScroll(items = levels, modifier = Modifier.fillMaxSize(), state = state)
}
