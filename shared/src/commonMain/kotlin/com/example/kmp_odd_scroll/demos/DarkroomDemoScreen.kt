package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.mejdi14.oddscroll.darkroom.DarkroomItem
import io.github.mejdi14.oddscroll.darkroom.DarkroomScroll
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.midnight_roll
import kmpoddscroll.shared.generated.resources.midnight_room
import org.jetbrains.compose.resources.imageResource

private val titles = listOf(
    "The last train", "The viaduct", "Rear-view mirror", "Streetlight",
    "The suitcase", "Hotel entrance", "Under the umbrella", "The call",
    "Pocket watch", "The lighthouse", "The passage", "The car",
)

// Start halfway through a roll. The last train has just developed under the lamp.
private val exposures = List(titles.size) { index ->
    when (index) {
        0 -> 1f
        1 -> 0.12f
        titles.lastIndex -> 0.69f
        else -> 0.35f
    }
}

@Composable
fun DarkroomDemoScreen() {
    val room = imageResource(Res.drawable.midnight_room)
    val roll = imageResource(Res.drawable.midnight_roll)
    val items = remember(roll) {
        // On the web the resource starts as a one-pixel placeholder.
        if (roll.width <= 1) emptyList() else roll.prints()
    }
    DarkroomScroll(
        items = if (room.width > 1) items else emptyList(),
        backdrop = room,
        modifier = Modifier.fillMaxSize(),
        initialDevelopment = exposures,
    )
}

/** Cut the 4 × 3 contact sheet once. Inset each frame to exclude the black film dividers. */
private fun ImageBitmap.prints(): List<DarkroomItem> {
    val frame = IntSize(width / 4 - 6, height / 3 - 18)
    val paint = Paint()
    return titles.mapIndexed { index, title ->
        val origin = IntOffset(index % 4 * width / 4 + 3, index / 4 * height / 3 + 9)
        val image = ImageBitmap(frame.width, frame.height)
        Canvas(image).drawImageRect(this, origin, frame, IntOffset.Zero, frame, paint)
        DarkroomItem(image, title)
    }
}
