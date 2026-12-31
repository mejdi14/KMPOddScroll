package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kmp_odd_scroll.PlatformFamily
import com.example.kmp_odd_scroll.platformFamily
import com.example.kmp_odd_scroll.showcase.yeardial.YearDialBadge
import io.github.mejdi14.oddscroll.yeardial.YearDialScroll
import io.github.mejdi14.oddscroll.yeardial.YearDialScrollState
import io.github.mejdi14.oddscroll.yeardial.rememberYearDialScrollState

private val months = listOf(
    "JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE",
    "JULY", "AUGUST", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER",
)

@Composable
internal fun YearDialDemoScreen() {
    val dial = rememberYearDialScrollState()
    val playback = remember { Playback() }
    LaunchedEffect(dial) { playback.play(dial) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        YearDialScroll(
            labels = months,
            modifier = Modifier.fillMaxSize(),
            state = dial,
            radialOffset = playback::offset,
        ) { month ->
            YearDialBadge(month, elapsedSeconds = { playback.seconds(month) })
        }

        // Leave the upper left clear for the catalog's back chip on compact desktop and web.
        val inset = (minOf(maxWidth / 720f, maxHeight / 1280f) * 13f).coerceIn(8.dp, 18.dp)
        val type = TextStyle(
            color = Color.White,
            fontFamily = FontFamily.SansSerif,
            fontSize = (inset.value * 1.08f).coerceIn(9f, 13f).sp,
        )
        if (platformFamily == PlatformFamily.Mobile || maxWidth >= 840.dp) {
            BasicText(
                "ODD SCROLL", Modifier.align(Alignment.TopStart).padding(inset),
                style = type.copy(fontWeight = FontWeight.Bold),
            )
        }
        BasicText("YEAR DIAL", Modifier.align(Alignment.TopEnd).padding(inset), style = type)
        BasicText("KMP", Modifier.align(Alignment.BottomStart).padding(inset), style = type)
        BasicText("MOTION", Modifier.align(Alignment.BottomCenter).padding(inset), style = type)
        BasicText("12 MONTHS", Modifier.align(Alignment.BottomEnd).padding(inset), style = type)
    }
}

private const val FPS = 30f
private const val STEP = 25
private const val LOOP = 12 * STEP

private class Playback {
    private var frame by mutableFloatStateOf(0f)
    private var artFrame by mutableFloatStateOf(0f)
    private var bounce by mutableFloatStateOf(1f)

    // The overlapping discs spread on arrival. The other illustrations keep moving during input.
    fun seconds(month: Int) = (if (month == 2 || month == 10) frame else artFrame) / FPS

    fun offset(month: Int): Float {
        val step = (month - 1).mod(12)
        // The first sample can be nonzero, notably on January's approach from frame 274.
        val local = (frame - step * STEP + 1f).mod(LOOP.toFloat()) - 1f
        val samples = offsets[step]
        if (local >= samples.lastIndex) return 0f
        if (local < 0f) return samples[0] * (1f + local) * bounce
        val i = local.toInt()
        return interpolate(samples[i], samples[i + 1], local - i) * bounce
    }

    suspend fun play(dial: YearDialScrollState) {
        var last = withFrameNanos { it }
        var interrupted = false
        var pause = 0f
        while (true) {
            withFrameNanos { now ->
                val delta = (now - last) * (FPS / 1_000_000_000f)
                last = now
                artFrame = (artFrame + delta) % LOOP
                if (dial.isScrollInProgress) {
                    interrupted = true
                    // Let any active spread close without starting another one under the finger.
                    val hold = (frame.toInt() / STEP + 1) * STEP - 1f
                    frame = minOf(frame + delta, maxOf(hold, frame))
                    bounce = (bounce - delta / 4f).coerceAtLeast(0f)
                } else if (interrupted) {
                    // Rejoin a flat section of the selected month's track, including January.
                    frame = (dial.currentIndex * STEP - 6).mod(LOOP).toFloat()
                    bounce = 1f
                    pause = FPS
                    interrupted = false
                } else {
                    val advance = (delta - pause).coerceAtLeast(0f)
                    pause = (pause - delta).coerceAtLeast(0f)
                    frame = (frame + advance) % LOOP
                    val i = frame.toInt()
                    dial.seek(interpolate(position(i), position(i + 1), frame - i))
                }
            }
        }
    }
}

private fun interpolate(a: Float, b: Float, fraction: Float) = a + (b - a) * fraction

private fun position(frame: Int): Float {
    if (frame == LOOP) return 12f
    val step = frame / STEP
    return step + (travel[step].getOrNull(frame % STEP) ?: 1f)
}

// One row per arrival, February through January. Preserve the measured phase drift between
// 25-frame windows. The remaining samples in each window are a stationary hold.
private val travel = arrayOf(
    floatArrayOf(0f, .4788f, .7381f, .8988f, .9942f, 1.0409f, 1.0494f, 1.0376f, 1.023f, 1.0124f, 1.0057f, 1.002f),
    floatArrayOf(.0245f, .4889f, .7444f, .9028f, .9965f, 1.042f, 1.0497f, 1.0375f, 1.0229f, 1.0125f, 1.0059f, 1.0022f),
    floatArrayOf(.0675f, .5083f, .7565f, .9104f, 1.0008f, 1.0438f, 1.0496f, 1.0369f, 1.0225f, 1.0124f, 1.006f, 1.0024f),
    floatArrayOf(.0875f, .518f, .7626f, .9142f, 1.0031f, 1.0447f, 1.0498f, 1.0367f, 1.0225f, 1.0125f, 1.0062f, 1.0027f),
    floatArrayOf(.1422f, .5455f, .7797f, .9248f, 1.0089f, 1.0467f, 1.0493f, 1.0355f, 1.0216f, 1.012f, 1.006f, 1.0027f),
    floatArrayOf(.1758f, .5631f, .7908f, .9315f, 1.0126f, 1.048f, 1.0488f, 1.0348f, 1.0211f, 1.0117f, 1.0059f, 1.0028f),
    floatArrayOf(.192f, .572f, .796f, .9348f, 1.0141f, 1.0485f, 1.0486f, 1.0345f, 1.0209f, 1.0116f, 1.0059f, 1.0028f),
    floatArrayOf(.2074f, .5803f, .8015f, .938f, 1.0158f, 1.0487f, 1.0482f, 1.0339f, 1.0205f, 1.0113f, 1.0057f, 1.0027f),
    floatArrayOf(.2372f, .5965f, .8114f, .944f, 1.0188f, 1.0492f, 1.0474f, 1.0328f, 1.0196f, 1.0107f, 1.0053f, 1.0024f),
    floatArrayOf(.2513f, .6043f, .8162f, .9467f, 1.02f, 1.0493f, 1.0468f, 1.0321f, 1.019f, 1.0102f, 1.0048f, 1.002f),
    floatArrayOf(.2923f, .6276f, .8304f, .9549f, 1.0239f, 1.0497f, 1.0454f, 1.0303f, 1.0176f, 1.0092f, 1.0041f, 1.0015f),
    floatArrayOf(.3179f, .642f, .8391f, .96f, 1.0262f, 1.0499f, 1.0443f, 1.0291f, 1.0167f, 1.0084f, 1.0036f, 1.0011f),
)

// Shared radial displacement of the label and the leading badge, in dial units.
private val offsets = arrayOf(
    floatArrayOf(.04f, .94f, 6.12f, 22.85f, 21.94f, 7.88f, 1.18f, -1.74f, -1.95f, -1.07f, -.44f, -.1f, 0f),
    floatArrayOf(.06f, .7f, 3.55f, 14.8f, 26.14f, 18.12f, 7.66f, 1.91f, -1.06f, -2.03f, -1.67f, -.99f, -.49f, -.15f, 0f),
    floatArrayOf(.06f, .8f, 3.9f, 15.81f, 26.63f, 17.29f, 7.16f, 1.68f, -1.13f, -2.04f, -1.66f, -.92f, -.4f, -.15f, 0f),
    floatArrayOf(.04f, .83f, 4.03f, 16.22f, 26.85f, 16.94f, 6.99f, 1.54f, -1.22f, -2.02f, -1.56f, -.95f, -.38f, -.13f, 0f),
    floatArrayOf(.06f, .97f, 4.63f, 17.76f, 27.34f, 15.79f, 6.35f, 1.14f, -1.32f, -2.04f, -1.52f, -.88f, -.36f, -.14f, 0f),
    floatArrayOf(.06f, 1.25f, 6.9f, 22.48f, 25.12f, 10.12f, 2.84f, -.91f, -2.09f, -1.63f, -.88f, -.39f, -.14f, 0f),
    floatArrayOf(.07f, 1.1f, 5.17f, 18.98f, 27.92f, 14.67f, 5.84f, .88f, -1.5f, -1.99f, -1.44f, -.88f, -.34f, -.15f, 0f),
    floatArrayOf(.06f, .85f, 3.38f, 11.85f, 23.76f, 26.82f, 13.17f, 5.9f, 1.37f, -1.02f, -1.98f, -1.89f, -1.24f, -.76f, -.36f, -.11f, -.06f, 0f),
    floatArrayOf(.09f, 1.26f, 5.97f, 20.19f, 28.35f, 13.68f, 5.17f, .56f, -1.66f, -1.99f, -1.35f, -.8f, -.28f, -.12f, 0f),
    floatArrayOf(.11f, 1.33f, 6.2f, 20.6f, 28.57f, 13.19f, 4.99f, .44f, -1.71f, -1.99f, -1.35f, -.8f, -.26f, -.1f, 0f),
    floatArrayOf(.14f, 1.62f, 7.09f, 21.68f, 28.28f, 12.27f, 4.45f, .16f, -1.78f, -1.96f, -1.28f, -.77f, -.24f, -.09f, 0f),
    floatArrayOf(14.54f, 28.01f, 35.14f, 38.67f, 27.49f, 12.11f, 3.73f, -.5f, -1.84f, -1.34f, -.72f, -.23f, 0f),
)
