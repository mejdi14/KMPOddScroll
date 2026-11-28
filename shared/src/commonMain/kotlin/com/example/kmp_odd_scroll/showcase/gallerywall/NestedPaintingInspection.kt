package com.example.kmp_odd_scroll.showcase.gallerywall

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.AnalysisCache
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.LabGrid
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.LocalInspectionLens
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.PaintingAnalysis
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.PaintingInspection
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.ease
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.inspectionHover
import com.example.kmp_odd_scroll.showcase.gallerywall.inspection.rememberInspectionLens

/** An inspection reached from inside another painting instead of from the gallery hang. */
internal class NestedPaintingInspectionState {
    internal val study = GalleryWallScrollState(walkIn = false)
    var active by mutableStateOf(false)
        private set

    var stepIn by mutableFloatStateOf(0f)
        private set
    val inside: Boolean get() = study.inside

    fun open() {
        if (active) return
        study.startInspection()
        active = true
    }

    fun stepOut() {
        if (inside) study.leave()
    }

    internal fun advance(deltaMs: Float): Boolean {
        study.advance(deltaMs)
        stepIn = study.stepIn
        if (study.inspected || study.lift > 0f) return false
        active = false
        return true
    }
}

/** The host draws the canvas at [frame] and uses [NestedPaintingInspectionState.stepIn] to cross it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun NestedPaintingInspection(
    item: GalleryWallItem,
    state: NestedPaintingInspectionState,
    frame: () -> Rect,
    background: Color,
    contentColor: Color,
    canEnter: Boolean,
    onStep: () -> Unit,
    onClose: () -> Unit,
) {
    val cache = remember { AnalysisCache() }
    if (!state.active) return

    val study = state.study
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(state) {
        var previous = withFrameNanos { it }
        while (state.active) {
            val now = withFrameNanos { it }
            val done = state.advance(((now - previous) / 1_000_000f).coerceIn(1f, 50f))
            if (done) close()
            previous = now
        }
    }

    val analysis by produceState<PaintingAnalysis?>(
        null, item.image, item.depth, item.inspectionMask, item.inspectionMaskResource,
    ) {
        value = cache.get(item)
    }
    val lens = rememberInspectionLens()
    DisposableEffect(lens) { onDispose(lens::clear) }
    var effectDrawn by remember(item.image) { mutableStateOf(false) }

    BackHandler(enabled = !study.showingInspection) {
        if (state.inside) state.stepOut()
    }
    Box(Modifier.fillMaxSize().onPlaced { lens.viewport = it }
        .inspectionHover(lens, study.showingInspection && !study.inside)) {
        LabGrid(
            frame, study::lift, study::entryWave, lens, background, contentColor,
            Modifier.matchParentSize().graphicsLayer { alpha = 1f - ease(state.stepIn * 8f) },
            cutout = { if (effectDrawn) Rect.Zero else frame() },
        )
        if (study.showingInspection) {
            CompositionLocalProvider(
                LocalInspectionLens provides lens,
                LocalContentColor provides contentColor,
            ) {
                PaintingInspection(
                    item, analysis, frame, "Chess room", null, "Step inside", study,
                    onEffect = { effectDrawn = it },
                    entryReady = canEnter, onStep = {
                        study.stepInside()
                        onStep()
                    },
                    drawFold = { _, _, _ -> },
                )
            }
        }
    }
}
