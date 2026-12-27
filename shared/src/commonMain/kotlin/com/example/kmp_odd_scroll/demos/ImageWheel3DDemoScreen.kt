package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import io.github.mejdi14.oddscroll.imagewheel3d.ImageWheel3DItem
import io.github.mejdi14.oddscroll.imagewheel3d.ImageWheel3DScroll
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.movie_battleship_potemkin
import kmpoddscroll.shared.generated.resources.movie_faust
import kmpoddscroll.shared.generated.resources.movie_greed
import kmpoddscroll.shared.generated.resources.movie_intolerance
import kmpoddscroll.shared.generated.resources.movie_metropolis
import kmpoddscroll.shared.generated.resources.movie_sherlock_jr
import kmpoddscroll.shared.generated.resources.movie_spies
import kmpoddscroll.shared.generated.resources.movie_sunrise_a_song_of_two_humans
import kmpoddscroll.shared.generated.resources.movie_the_beloved_rogue
import kmpoddscroll.shared.generated.resources.movie_the_big_parade
import kmpoddscroll.shared.generated.resources.movie_the_black_pirate
import kmpoddscroll.shared.generated.resources.movie_the_blue_angel
import kmpoddscroll.shared.generated.resources.movie_the_broadway_melody
import kmpoddscroll.shared.generated.resources.movie_the_cameraman
import kmpoddscroll.shared.generated.resources.movie_the_cat_and_the_canary
import kmpoddscroll.shared.generated.resources.movie_the_circus
import kmpoddscroll.shared.generated.resources.movie_the_freshman
import kmpoddscroll.shared.generated.resources.movie_the_gold_rush
import kmpoddscroll.shared.generated.resources.movie_the_jazz_singer
import kmpoddscroll.shared.generated.resources.movie_the_kid
import kmpoddscroll.shared.generated.resources.movie_the_last_command
import kmpoddscroll.shared.generated.resources.movie_the_last_laugh
import kmpoddscroll.shared.generated.resources.movie_the_love_parade
import kmpoddscroll.shared.generated.resources.movie_the_navigator
import kmpoddscroll.shared.generated.resources.movie_the_passion_of_joan_of_arc
import kmpoddscroll.shared.generated.resources.movie_the_sheik
import kmpoddscroll.shared.generated.resources.movie_the_ten_commandments
import kmpoddscroll.shared.generated.resources.movie_the_thief_of_bagdad
import kmpoddscroll.shared.generated.resources.movie_the_wedding_march
import kmpoddscroll.shared.generated.resources.movie_wings
import org.jetbrains.compose.resources.imageResource

@Composable
fun ImageWheel3DDemoScreen() {
    val posters = listOf(
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_kid), "The Kid"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_last_laugh), "The Last Laugh"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_metropolis), "Metropolis"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_wings), "Wings"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_broadway_melody), "The Broadway Melody"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_sunrise_a_song_of_two_humans), "Sunrise: A Song of Two Humans"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_jazz_singer), "The Jazz Singer"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_big_parade), "The Big Parade"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_gold_rush), "The Gold Rush"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_greed), "Greed"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_sherlock_jr), "Sherlock Jr."),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_thief_of_bagdad), "The Thief of Bagdad"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_love_parade), "The Love Parade"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_battleship_potemkin), "Battleship Potemkin"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_black_pirate), "The Black Pirate"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_circus), "The Circus"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_intolerance), "Intolerance"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_last_command), "The Last Command"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_passion_of_joan_of_arc), "The Passion of Joan of Arc"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_wedding_march), "The Wedding March"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_beloved_rogue), "The Beloved Rogue"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_sheik), "The Sheik"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_faust), "Faust"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_blue_angel), "The Blue Angel"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_ten_commandments), "The Ten Commandments"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_freshman), "The Freshman"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_navigator), "The Navigator"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_cat_and_the_canary), "The Cat and the Canary"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_spies), "Spies"),
        ImageWheel3DItem(imageResource(Res.drawable.movie_the_cameraman), "The Cameraman"),
    )
    // Keep 39 places on the ring. Put each repeat roughly opposite its original.
    val items = remember(posters) {
        buildList {
            posters.forEachIndexed { index, poster ->
                add(poster)
                if (index % 3 == 1 && index < 27) add(posters[(index + 15) % posters.size])
            }
        }
    }
    val focus = remember { FocusRequester() }
    ImageWheel3DScroll(items, Modifier.fillMaxSize().focusRequester(focus))
    LaunchedEffect(focus) { focus.requestFocus() }
}
