package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.mejdi14.oddscroll.darkroom.DarkroomItem
import io.github.mejdi14.oddscroll.darkroom.DarkroomScroll
import io.github.mejdi14.oddscroll.darkroom.rememberDarkroomScrollState
import kmpoddscroll.shared.generated.resources.Res
import kmpoddscroll.shared.generated.resources.grid_basalt
import kmpoddscroll.shared.generated.resources.grid_falls
import kmpoddscroll.shared.generated.resources.grid_forest
import kmpoddscroll.shared.generated.resources.grid_peaks
import kmpoddscroll.shared.generated.resources.grid_sounds
import kmpoddscroll.shared.generated.resources.grid_towers
import kmpoddscroll.shared.generated.resources.wide_basalt
import kmpoddscroll.shared.generated.resources.wide_falls
import kmpoddscroll.shared.generated.resources.wide_forest
import kmpoddscroll.shared.generated.resources.wide_peaks
import kmpoddscroll.shared.generated.resources.wide_sounds
import kmpoddscroll.shared.generated.resources.wide_towers
import org.jetbrains.compose.resources.imageResource

/** How many prints the wheel runs in over before it stops on the first. */
private const val RUN_IN = 3

private const val PRINT_RATIO = 0.8f

/**
 * Twelve prints off six negatives: each photograph whole, and then, on the
 * far side of the wheel from it, a tighter frame from its wide version. The
 * room is as dark in either theme.
 */
@Composable
fun DarkroomDemoScreen() {
    val whole = listOf(
        imageResource(Res.drawable.grid_peaks),
        imageResource(Res.drawable.grid_sounds),
        imageResource(Res.drawable.grid_forest),
        imageResource(Res.drawable.grid_towers),
        imageResource(Res.drawable.grid_basalt),
        imageResource(Res.drawable.grid_falls),
    )
    val wide = listOf(
        imageResource(Res.drawable.wide_peaks),
        imageResource(Res.drawable.wide_sounds),
        imageResource(Res.drawable.wide_forest),
        imageResource(Res.drawable.wide_towers),
        imageResource(Res.drawable.wide_basalt),
        imageResource(Res.drawable.wide_falls),
    )
    // On the web they arrive one by one; the wheel is hung once they all have.
    val ready = (whole + wide).all { it.width > 1 }
    val items = remember(whole, wide) {
        if (!ready) return@remember emptyList()
        whole.mapIndexed { i, image -> DarkroomItem(image, TITLES[i]) } +
            wide.mapIndexed { i, image -> DarkroomItem(image.frame(FRAMES[i]), "${TITLES[i]}, second frame") }
    }

    val state = rememberDarkroomScrollState(initialIndex = RUN_IN)
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        // The wheel learns how many prints it carries as it is first drawn.
        withFrameNanos { }
        state.animateScrollTo(0)
    }

    DarkroomScroll(items = items, modifier = Modifier.fillMaxSize(), printRatio = PRINT_RATIO, state = state)
}

private val TITLES = listOf(
    "Above the Clouds", "The Sounds", "Last Light", "Towers", "Basalt", "Behind the Falls",
)

/** How far across each wide photograph its second frame starts. */
private val FRAMES = listOf(0.36f, 0.5f, 0.1f, 0.28f, 0.56f, 0.46f)

/** A frame of a wide photograph as high as it is, starting [from] of the way across. */
private fun ImageBitmap.frame(from: Float): ImageBitmap {
    val wide = (height * PRINT_RATIO).toInt()
    val left = (width * from).toInt().coerceAtMost(width - wide)
    val out = ImageBitmap(wide, height)
    Canvas(out).drawImageRect(
        this, IntOffset(left, 0), IntSize(wide, height), IntOffset.Zero, IntSize(wide, height),
        Paint().apply { filterQuality = FilterQuality.Medium },
    )
    return out
}
