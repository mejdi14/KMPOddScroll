package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.kmp_odd_scroll.LocalPalette
import io.github.mejdi14.oddscroll.darkroom.DarkroomArchive
import io.github.mejdi14.oddscroll.darkroom.DarkroomItem
import io.github.mejdi14.oddscroll.darkroom.rememberDarkroomScrollState
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.midnight_roll
import org.jetbrains.compose.resources.imageResource

private val titles = listOf(
    "The last train", "The viaduct", "Rear-view mirror", "Streetlight",
    "The suitcase", "Hotel entrance", "Under the umbrella", "The call",
    "Pocket watch", "The lighthouse", "The passage", "The car",
)

// From the station, clockwise. The car and umbrella flank the train in both lights.
private val rollOrder = listOf(0, 6, 10, 9, 3, 4, 5, 7, 8, 2, 1, 11)

@Composable
fun DarkroomDemoScreen() {
    val daylight = !LocalPalette.current.dark
    val state = rememberDarkroomScrollState(initialLightOn = daylight)
    LaunchedEffect(daylight) {
        if (state.isLightOn != daylight) state.toggleLight()
    }
    val roll = imageResource(Res.drawable.midnight_roll)
    val items = remember(roll) {
        // On the web the resource starts as a one-pixel placeholder.
        if (roll.width <= 1) emptyList() else roll.prints()
    }
    DarkroomArchive(items = items, modifier = Modifier.fillMaxSize(), state = state)
}

/** Cut the 4 × 3 contact sheet once. Inset each frame to exclude the black film dividers. */
private fun ImageBitmap.prints(): List<DarkroomItem> {
    val frame = IntSize(width / 4 - 6, height / 3 - 18)
    val paint = Paint()
    return rollOrder.map { index ->
        val origin = IntOffset(index % 4 * width / 4 + 3, index / 4 * height / 3 + 9)
        val image = ImageBitmap(frame.width, frame.height)
        Canvas(image).drawImageRect(this, origin, frame, IntOffset.Zero, frame, paint)
        DarkroomItem(image, titles[index])
    }
}
