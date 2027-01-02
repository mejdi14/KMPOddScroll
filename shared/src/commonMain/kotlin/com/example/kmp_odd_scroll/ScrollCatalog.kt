package com.example.kmp_odd_scroll

import androidx.compose.runtime.Composable
import com.example.kmp_odd_scroll.demos.CardSphereDemoScreen
import com.example.kmp_odd_scroll.demos.CardWalletDemoScreen
import com.example.kmp_odd_scroll.demos.CartwheelDemoScreen
import com.example.kmp_odd_scroll.demos.CdRackDemoScreen
import com.example.kmp_odd_scroll.demos.DarkroomDemoScreen
import com.example.kmp_odd_scroll.demos.EdgeDistortionDemoScreen
import com.example.kmp_odd_scroll.demos.FlexCarouselDemoScreen
import com.example.kmp_odd_scroll.demos.FloatingEdgeArcDemoScreen
import com.example.kmp_odd_scroll.demos.GalleryWallDemoScreen
import com.example.kmp_odd_scroll.demos.InfiniteMenuDemoScreen
import com.example.kmp_odd_scroll.demos.InfiniteSpiralDemoScreen
import com.example.kmp_odd_scroll.demos.LiftStackDemoScreen
import com.example.kmp_odd_scroll.demos.RunwayDemoScreen
import com.example.kmp_odd_scroll.demos.TerraceDemoScreen
import com.example.kmp_odd_scroll.demos.YearDialDemoScreen

/**
 * One entry per scroll style. Drives both the home menu and the navigation
 * state, so adding a style is a single addition here plus its screen.
 *
 * The menu shows the style's [category] and its rendering [tech] under the subtitle.
 *
 * Only [ready] styles appear in the menu; the rest stay listed here but can't
 * be opened until they're finished.
 */
data class ScrollDemo(
    val route: String,
    val category: String,
    val title: String,
    val subtitle: String,
    val tech: String,
    val ready: Boolean = false,
    val screen: @Composable () -> Unit,
)

internal const val GALLERY_WALL_ROUTE = "gallery_wall"

private val allScrollDemos: List<ScrollDemo> = listOf(
    ScrollDemo(
        route = "infinite_spiral",
        category = "Spatial",
        title = "Infinite Spiral",
        subtitle = "A column of cards wound onto a spiral, turning endlessly",
        tech = "Canvas transforms",
        screen = { InfiniteSpiralDemoScreen() },
    ),
    ScrollDemo(
        route = "edge_distortion",
        category = "Infinite",
        title = "Edge Distortion",
        subtitle = "An endless card lattice that bends away at the borders",
        tech = "Border warp",
        screen = { EdgeDistortionDemoScreen() },
    ),
    ScrollDemo(
        route = "flex_carousel",
        category = "Optical",
        title = "Flex Carousel",
        subtitle = "An infinite picture row flowing through invisible liquid glass",
        tech = "Runtime shader",
        ready = true,
        screen = { FlexCarouselDemoScreen() },
    ),
    ScrollDemo(
        route = "infinite_menu",
        category = "Spherical",
        title = "Infinite Menu",
        subtitle = "A sphere of tiles, dragged any way, that faces up the nearest",
        tech = "Sphere projection",
        screen = { InfiniteMenuDemoScreen() },
    ),
    ScrollDemo(
        route = "cartwheel",
        category = "Mechanical",
        title = "Cartwheel",
        subtitle = "A column of cards riding the rim of a wheel that rolls past the frame",
        tech = "Canvas transforms",
        screen = { CartwheelDemoScreen() },
    ),
    ScrollDemo(
        route = "card_sphere",
        category = "Graphic",
        title = "Card Sphere",
        subtitle = "A field of drawn cards that coasts and settles one at the front",
        tech = "Sphere projection",
        screen = { CardSphereDemoScreen() },
    ),
    ScrollDemo(
        route = "lift_stack",
        category = "Isometric",
        title = "Lift Stack",
        subtitle = "A deck of pictures that runs up through itself and stands up the one it stops past",
        tech = "Projective transforms",
        screen = { LiftStackDemoScreen() },
    ),
    ScrollDemo(
        route = "cd_rack",
        category = "Oblique",
        title = "CD Rack",
        subtitle = "A row of clear CD cases on edge; tap one to take it out, turn it and open it",
        tech = "Projective transforms",
        ready = true,
        screen = { CdRackDemoScreen() },
    ),
    ScrollDemo(
        route = GALLERY_WALL_ROUTE,
        category = "Architectural",
        title = "Gallery Wall",
        subtitle = "Paintings hung round the inside of a room, sliding along its walls past you",
        tech = "Projective transforms",
        ready = true,
        screen = { GalleryWallDemoScreen() },
    ),
    ScrollDemo(
        route = "darkroom",
        category = "Suspended",
        title = "Darkroom",
        subtitle = "Stop the rail to develop a photograph. Pull the cord to see which prints survive daylight",
        tech = "Projective transforms",
        ready = true,
        screen = { DarkroomDemoScreen() },
    ),
    ScrollDemo(
        route = "card_wallet",
        category = "Interactive",
        title = "Card Wallet",
        subtitle = "Browse business cards in five layouts, pick one up and open its contact",
        tech = "Layer transforms",
        ready = true,
        screen = { CardWalletDemoScreen() },
    ),
    ScrollDemo(
        route = "year_dial",
        category = "Circular",
        title = "Year Dial",
        subtitle = "Turn a year of illustrated badges one month at a time",
        tech = "Canvas and layer transforms",
        ready = true,
        screen = { YearDialDemoScreen() },
    ),
    ScrollDemo(
        route = "floating_edge_arc",
        category = "Arc",
        title = "Floating Edge Arc",
        subtitle = "Glowing orbs on a right-edge arc floating over a softly blurred live stage",
        tech = "Layer transforms & blur",
        ready = true,
        screen = { FloatingEdgeArcDemoScreen() },
    ),
    ScrollDemo(
        route = "terrace",
        category = "Stepped",
        title = "Terrace",
        subtitle = "A deck stacked back both ways from the front card, its neighbours stepping out as narrowing bands",
        tech = "Canvas transforms",
        screen = { TerraceDemoScreen() },
    ),
    ScrollDemo(
        route = "runway",
        category = "Pop-up",
        title = "Runway",
        subtitle = "A perspective runway of papercraft dioramas whose cutouts flip upright as you scroll past",
        tech = "Projective transforms",
        screen = { RunwayDemoScreen() },
    ),
)

val scrollDemos: List<ScrollDemo> = allScrollDemos.filter { it.ready }
