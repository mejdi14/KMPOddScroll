package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.mejdi14.oddscroll.tiltedstackcarousel.TiltedStackCarouselItem
import io.github.mejdi14.oddscroll.tiltedstackcarousel.TiltedStackCarouselScroll
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.art_cowherd
import kmpoddscroll.shared.generated.resources.art_cypresses
import kmpoddscroll.shared.generated.resources.art_farmhouse
import kmpoddscroll.shared.generated.resources.art_night
import kmpoddscroll.shared.generated.resources.art_village
import kmpoddscroll.shared.generated.resources.art_wheatfield
import kmpoddscroll.shared.generated.resources.grid_basalt
import kmpoddscroll.shared.generated.resources.grid_falls
import kmpoddscroll.shared.generated.resources.grid_forest
import kmpoddscroll.shared.generated.resources.grid_peaks
import kmpoddscroll.shared.generated.resources.grid_sounds
import kmpoddscroll.shared.generated.resources.grid_towers
import org.jetbrains.compose.resources.imageResource

@Composable
fun TiltedStackCarouselDemoScreen() {
    val items = listOf(
        TiltedStackCarouselItem(imageResource(Res.drawable.grid_sounds), "Tidal Blue", "Coastlines", true),
        TiltedStackCarouselItem(imageResource(Res.drawable.art_wheatfield), "Wind in the Wheat", "Pastorals"),
        TiltedStackCarouselItem(imageResource(Res.drawable.grid_towers), "Glass Meridian", "City Studies", true),
        TiltedStackCarouselItem(imageResource(Res.drawable.art_village), "Harbour Light", "Coastlines"),
        TiltedStackCarouselItem(imageResource(Res.drawable.grid_peaks), "Thin Air", "Highlands", true),
        TiltedStackCarouselItem(imageResource(Res.drawable.art_farmhouse), "Southern Sun", "Pastorals"),
        TiltedStackCarouselItem(imageResource(Res.drawable.grid_basalt), "Stone Organ", "Landforms", true),
        TiltedStackCarouselItem(imageResource(Res.drawable.art_cypresses), "Green Spires", "Pastorals"),
        TiltedStackCarouselItem(imageResource(Res.drawable.grid_falls), "Amber Mist", "Water Studies", true),
        TiltedStackCarouselItem(imageResource(Res.drawable.art_cowherd), "Last Pasture", "Pastorals"),
        TiltedStackCarouselItem(imageResource(Res.drawable.grid_forest), "Fern Tunnel", "Woodlands", true),
        TiltedStackCarouselItem(imageResource(Res.drawable.art_night), "Indigo Hour", "Nocturnes"),
    )
    TiltedStackCarouselScroll(items = items, modifier = Modifier.fillMaxSize())
}
