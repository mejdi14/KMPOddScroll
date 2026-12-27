package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import io.github.mejdi14.oddscroll.fanbook.FanBookPage
import io.github.mejdi14.oddscroll.fanbook.FanBookScroll
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.museum_almond
import kmpoddscroll.shared.generated.resources.museum_armchair
import kmpoddscroll.shared.generated.resources.museum_automat
import kmpoddscroll.shared.generated.resources.museum_boating
import kmpoddscroll.shared.generated.resources.museum_boating_party
import kmpoddscroll.shared.generated.resources.museum_bridge
import kmpoddscroll.shared.generated.resources.museum_june
import kmpoddscroll.shared.generated.resources.museum_pasture
import kmpoddscroll.shared.generated.resources.museum_roses
import kmpoddscroll.shared.generated.resources.museum_sunflowers
import org.jetbrains.compose.resources.imageResource

@Composable
fun FanBookDemoScreen() {
    // Five pairs, from solitude to a crowded lunch on the river.
    val pages = listOf(
        FanBookPage(imageResource(Res.drawable.museum_june), "Flaming June, Frederic Leighton"),
        FanBookPage(imageResource(Res.drawable.museum_automat), "Automat, Edward Hopper"),
        FanBookPage(imageResource(Res.drawable.museum_sunflowers), "Sunflowers, Vincent van Gogh"),
        FanBookPage(imageResource(Res.drawable.museum_almond), "Almond Blossoms, Vincent van Gogh"),
        FanBookPage(imageResource(Res.drawable.museum_roses), "The Roses of Heliogabalus, Lawrence Alma-Tadema"),
        FanBookPage(imageResource(Res.drawable.museum_bridge), "Water Lilies and Japanese Bridge, Claude Monet"),
        FanBookPage(imageResource(Res.drawable.museum_armchair), "Little Girl in a Blue Armchair, Mary Cassatt"),
        FanBookPage(imageResource(Res.drawable.museum_pasture), "Boys in a Pasture, Winslow Homer"),
        FanBookPage(imageResource(Res.drawable.museum_boating), "Boating, Édouard Manet"),
        FanBookPage(imageResource(Res.drawable.museum_boating_party), "Luncheon of the Boating Party, Pierre-Auguste Renoir"),
    )
    val focus = remember { FocusRequester() }
    FanBookScroll(items = pages, modifier = Modifier.fillMaxSize().focusRequester(focus))
    LaunchedEffect(focus) { focus.requestFocus() }
}
