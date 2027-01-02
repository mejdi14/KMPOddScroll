package com.example.kmp_odd_scroll.showcase.floatingedgearc

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class OrbStyleKind {
    SolarCorona,
    AuroraDrift,
    AbyssalPulse,
    PrismRing,
    NebulaBloom,
    EmberCore,
    CryoLattice,
    EclipseHalo,
    PlasmaTide,
    ZenithMist,
}

data class OrbStyleSpec(
    val kind: OrbStyleKind,
    val title: String,
    val durationLabel: String,
    val accentColor: Color,
    val coreColor: Color,
    val secondaryColor: Color,
    val backdropTint: Color,
)

val orbStyles: List<OrbStyleSpec> = listOf(
    OrbStyleSpec(
        kind = OrbStyleKind.SolarCorona,
        title = "Solar Corona",
        durationLabel = "4.2s",
        accentColor = Color(0xFFFFB830),
        coreColor = Color(0xFFFFF4C2),
        secondaryColor = Color(0xFFE85D04),
        backdropTint = Color(0xFF3D1E0E),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.AuroraDrift,
        title = "Aurora Drift",
        durationLabel = "6.0s",
        accentColor = Color(0xFF2EE6A6),
        coreColor = Color(0xFFD0FFF1),
        secondaryColor = Color(0xFF00A8E8),
        backdropTint = Color(0xFF092B30),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.AbyssalPulse,
        title = "Abyssal Pulse",
        durationLabel = "5.4s",
        accentColor = Color(0xFF4285FF),
        coreColor = Color(0xFFC9E0FF),
        secondaryColor = Color(0xFF2434A6),
        backdropTint = Color(0xFF0A1436),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.PrismRing,
        title = "Prism Ring",
        durationLabel = "3.8s",
        accentColor = Color(0xFF8BE9FD),
        coreColor = Color(0xFFFFFFFF),
        secondaryColor = Color(0xFFFF79C6),
        backdropTint = Color(0xFF1B1536),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.NebulaBloom,
        title = "Nebula Bloom",
        durationLabel = "7.2s",
        accentColor = Color(0xFFE056FD),
        coreColor = Color(0xFFF7DAFF),
        secondaryColor = Color(0xFF6C3CE9),
        backdropTint = Color(0xFF251038),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.EmberCore,
        title = "Ember Core",
        durationLabel = "4.6s",
        accentColor = Color(0xFFFF4D2E),
        coreColor = Color(0xFFFFD166),
        secondaryColor = Color(0xFF9E1B1B),
        backdropTint = Color(0xFF301013),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.CryoLattice,
        title = "Cryo Lattice",
        durationLabel = "5.0s",
        accentColor = Color(0xFF67E8F9),
        coreColor = Color(0xFFE6FDFF),
        secondaryColor = Color(0xFF2563EB),
        backdropTint = Color(0xFF0B203B),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.EclipseHalo,
        title = "Eclipse Halo",
        durationLabel = "6.4s",
        accentColor = Color(0xFFF5D08A),
        coreColor = Color(0xFFFFF8E7),
        secondaryColor = Color(0xFF161926),
        backdropTint = Color(0xFF151722),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.PlasmaTide,
        title = "Plasma Tide",
        durationLabel = "3.5s",
        accentColor = Color(0xFFFF2E93),
        coreColor = Color(0xFFE8FAFF),
        secondaryColor = Color(0xFF00E5FF),
        backdropTint = Color(0xFF240F30),
    ),
    OrbStyleSpec(
        kind = OrbStyleKind.ZenithMist,
        title = "Zenith Mist",
        durationLabel = "5.8s",
        accentColor = Color(0xFF93C5FD),
        coreColor = Color(0xFFF8FAFC),
        secondaryColor = Color(0xFFC4B5FD),
        backdropTint = Color(0xFF17223B),
    ),
)

@Composable
fun OrbPreviewThumbnail(
    spec: OrbStyleSpec,
    isVisible: Boolean,
    elapsedSeconds: () -> Float,
    modifier: Modifier = Modifier,
) {
    val clock = rememberUpdatedState(elapsedSeconds)
    val scratch = remember { OrbScratchPaths() }

    Canvas(modifier = modifier) {
        val radius = size.minDimension * 0.5f
        if (radius <= 0f) return@Canvas
        val t = if (isVisible) clock.value() else 0f
        drawOrbSphere(
            kind = spec.kind,
            center = center,
            radius = radius,
            accent = spec.accentColor,
            core = spec.coreColor,
            secondary = spec.secondaryColor,
            time = t,
            highDetail = false,
            scratch = scratch,
        )
    }
}

@Composable
fun OrbLiveStage(
    spec: OrbStyleSpec,
    elapsedSeconds: () -> Float,
    modifier: Modifier = Modifier,
) {
    val clock = rememberUpdatedState(elapsedSeconds)
    val scratch = remember { OrbScratchPaths() }

    val colorAnim = tween<Color>(durationMillis = 320)
    val accentState = animateColorAsState(spec.accentColor, colorAnim, label = "orbAccent")
    val coreState = animateColorAsState(spec.coreColor, colorAnim, label = "orbCore")
    val secondaryState = animateColorAsState(spec.secondaryColor, colorAnim, label = "orbSecondary")
    val backdropState = animateColorAsState(spec.backdropTint, colorAnim, label = "orbBackdrop")

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val t = clock.value()
        val accent = accentState.value
        val core = coreState.value
        val secondary = secondaryState.value
        val backdropTint = backdropState.value

        val isWide = size.width > size.height * 1.05f
        val orbRadius = (size.minDimension * if (isWide) 0.25f else 0.27f)
            .coerceIn(56f, 260f)
        val breatheY = sin(t * 1.15f) * orbRadius * 0.055f
        val orbCenter = Offset(
            x = size.width * (if (isWide) 0.42f else 0.44f),
            y = size.height * (if (isWide) 0.46f else 0.43f) + breatheY,
        )

        drawTwilightBackdrop(
            orbCenter = orbCenter,
            orbRadius = orbRadius,
            accent = accent,
            secondary = secondary,
            backdropTint = backdropTint,
            time = t,
            scratch = scratch,
        )

        drawOrbAmbientBloom(
            kind = spec.kind,
            center = orbCenter,
            radius = orbRadius,
            accent = accent,
            core = core,
            secondary = secondary,
            time = t,
        )

        drawOrbSphere(
            kind = spec.kind,
            center = orbCenter,
            radius = orbRadius,
            accent = accent,
            core = core,
            secondary = secondary,
            time = t,
            highDetail = true,
            scratch = scratch,
        )
    }
}

private class OrbScratchPaths {
    val clipCircle = Path()
    val workA = Path()
    val workB = Path()
}

private fun DrawScope.drawTwilightBackdrop(
    orbCenter: Offset,
    orbRadius: Float,
    accent: Color,
    secondary: Color,
    backdropTint: Color,
    time: Float,
    scratch: OrbScratchPaths,
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.74f

    val zenithColor = lerp(Color(0xFF04060D), backdropTint, 0.26f)
    val midSkyColor = lerp(Color(0xFF0A0F1F), backdropTint, 0.65f)
    val horizonColor = lerp(backdropTint, accent, 0.24f)
    val groundColor = lerp(Color(0xFF05070E), backdropTint, 0.28f)

    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to zenithColor,
                0.48f to midSkyColor,
                0.76f to horizonColor.copy(alpha = 0.95f),
                1.0f to groundColor,
            ),
            startY = 0f,
            endY = h,
        ),
    )

    // Wide atmospheric sky glow behind the centerpiece orb.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = 0.24f),
                secondary.copy(alpha = 0.12f),
                Color.Transparent,
            ),
            center = orbCenter,
            radius = maxOf(w, h) * 0.62f,
        ),
        radius = maxOf(w, h) * 0.62f,
        center = orbCenter,
    )

    // Subtle distant stars in the upper twilight sky.
    for (i in starField.indices) {
        val star = starField[i]
        val sx = star.x * w
        val sy = star.y * horizonY
        val twinkle = 0.45f + 0.55f * sin(time * star.speed + star.phase)
        val alpha = star.alpha * twinkle
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = star.radius,
            center = Offset(sx, sy),
        )
    }

    // Soft horizon mist band so backdrop blur picks up a crisp horizontal light gradient.
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                accent.copy(alpha = 0.18f),
                secondary.copy(alpha = 0.10f),
                Color.Transparent,
            ),
            startY = horizonY - h * 0.12f,
            endY = horizonY + h * 0.10f,
        ),
        topLeft = Offset(0f, horizonY - h * 0.12f),
        size = Size(w, h * 0.22f),
    )

    // Distant architectural skyline silhouette (back layer).
    val backSkyline = scratch.workA.apply {
        reset()
        moveTo(0f, h)
        var x = 0f
        for (i in backBuildings.indices) {
            val b = backBuildings[i]
            val bw = b.widthFraction * w
            val bh = b.heightFraction * h
            val top = horizonY - bh
            lineTo(x, top)
            lineTo(x + bw, top)
            x += bw
        }
        lineTo(w, horizonY)
        lineTo(w, h)
        close()
    }
    drawPath(backSkyline, color = lerp(Color(0xFF070B16), backdropTint, 0.35f).copy(alpha = 0.72f))

    // Closer architectural silhouette (front layer) with subtle rim highlights.
    val frontSkyline = scratch.workB.apply {
        reset()
        moveTo(0f, h)
        var x = 0f
        for (i in frontBuildings.indices) {
            val b = frontBuildings[i]
            val bw = b.widthFraction * w
            val bh = b.heightFraction * h
            val top = horizonY + h * 0.03f - bh
            lineTo(x, top)
            lineTo(x + bw, top)
            x += bw
        }
        lineTo(w, horizonY + h * 0.03f)
        lineTo(w, h)
        close()
    }
    drawPath(frontSkyline, color = lerp(Color(0xFF05070E), backdropTint, 0.18f).copy(alpha = 0.90f))

    // Faint horizon & architectural depth lines for crisp depth cues behind blur.
    val lineColor = accent.copy(alpha = 0.20f)
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, lineColor, lineColor.copy(alpha = 0.06f)),
            startX = 0f,
            endX = w,
        ),
        start = Offset(0f, horizonY + h * 0.03f),
        end = Offset(w, horizonY + h * 0.03f),
        strokeWidth = 1.25f,
    )

    // Subtle vertical light mullions on select skyline towers.
    var cursorX = 0f
    for (i in frontBuildings.indices) {
        val b = frontBuildings[i]
        val bw = b.widthFraction * w
        val bh = b.heightFraction * h
        if (b.lit) {
            val top = horizonY + h * 0.03f - bh + 6f
            val bottom = (horizonY + h * 0.03f).coerceAtMost(h)
            val lineX = cursorX + bw * 0.5f
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                    startY = top,
                    endY = bottom,
                ),
                start = Offset(lineX, top),
                end = Offset(lineX, bottom),
                strokeWidth = 1.2f,
            )
        }
        cursorX += bw
    }

    // Soft ambient floor reflection beneath the floating centerpiece orb.
    val floorY = (orbCenter.y + orbRadius * 1.48f).coerceAtMost(h * 0.91f)
    val reflectionRx = orbRadius * 1.35f
    val reflectionRy = orbRadius * 0.22f
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = 0.30f),
                secondary.copy(alpha = 0.10f),
                Color.Transparent,
            ),
            center = Offset(orbCenter.x, floorY),
            radius = reflectionRx,
        ),
        topLeft = Offset(orbCenter.x - reflectionRx, floorY - reflectionRy),
        size = Size(reflectionRx * 2f, reflectionRy * 2f),
    )
}

private fun DrawScope.drawOrbAmbientBloom(
    kind: OrbStyleKind,
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
) {
    val pulse = 1f + 0.045f * sin(time * 1.8f)
    val outerRadius = radius * 1.85f * pulse
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to core.copy(alpha = 0.34f),
                0.42f to accent.copy(alpha = 0.24f),
                0.74f to secondary.copy(alpha = 0.09f),
                1.0f to Color.Transparent,
            ),
            center = center,
            radius = outerRadius,
        ),
        radius = outerRadius,
        center = center,
    )

    // Delicate external orbital halo for styles with outward energy.
    if (kind == OrbStyleKind.SolarCorona || kind == OrbStyleKind.PrismRing || kind == OrbStyleKind.EclipseHalo) {
        val ringR = radius * 1.18f
        rotate(degrees = time * 14f, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        accent.copy(alpha = 0.42f),
                        core.copy(alpha = 0.65f),
                        Color.Transparent,
                    ),
                    center = center,
                ),
                startAngle = 0f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(center.x - ringR, center.y - ringR),
                size = Size(ringR * 2f, ringR * 2f),
                style = Stroke(width = (radius * 0.028f).coerceAtLeast(1.5f), cap = StrokeCap.Round),
            )
        }
    }
}

private fun DrawScope.drawOrbSphere(
    kind: OrbStyleKind,
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    highDetail: Boolean,
    scratch: OrbScratchPaths,
) {
    val clip = scratch.clipCircle.apply {
        reset()
        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }

    clipPath(clip) {
        // Rich spherical base gradient with off-center internal illumination.
        val lightCenter = Offset(center.x - radius * 0.24f, center.y - radius * 0.26f)
        val baseDark = lerp(Color(0xFF060812), secondary, 0.35f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to lerp(core, accent, 0.35f),
                    0.46f to lerp(accent, secondary, 0.55f),
                    0.85f to lerp(secondary, baseDark, 0.55f),
                    1.0f to baseDark,
                ),
                center = lightCenter,
                radius = radius * 1.38f,
            ),
            radius = radius,
            center = center,
        )

        // Style-specific procedural animated interior.
        when (kind) {
            OrbStyleKind.SolarCorona -> drawSolarCorona(center, radius, accent, core, secondary, time, highDetail)
            OrbStyleKind.AuroraDrift -> drawAuroraDrift(center, radius, accent, core, secondary, time, scratch)
            OrbStyleKind.AbyssalPulse -> drawAbyssalPulse(center, radius, accent, core, secondary, time, highDetail)
            OrbStyleKind.PrismRing -> drawPrismRing(center, radius, accent, core, secondary, time, highDetail)
            OrbStyleKind.NebulaBloom -> drawNebulaBloom(center, radius, accent, core, secondary, time, highDetail)
            OrbStyleKind.EmberCore -> drawEmberCore(center, radius, accent, core, secondary, time, highDetail)
            OrbStyleKind.CryoLattice -> drawCryoLattice(center, radius, accent, core, secondary, time, scratch)
            OrbStyleKind.EclipseHalo -> drawEclipseHalo(center, radius, accent, core, secondary, time)
            OrbStyleKind.PlasmaTide -> drawPlasmaTide(center, radius, accent, core, secondary, time, scratch)
            OrbStyleKind.ZenithMist -> drawZenithMist(center, radius, accent, core, secondary, time, scratch)
        }

        // Subtle inner edge vignette for spherical volume.
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.62f to Color.Transparent,
                    0.88f to Color.Black.copy(alpha = 0.24f),
                    1.0f to Color.Black.copy(alpha = 0.45f),
                ),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )

        // Crisp glass specular highlight (upper-left crescent glow).
        val specCenter = Offset(center.x - radius * 0.34f, center.y - radius * 0.36f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (kind == OrbStyleKind.PrismRing) 0.72f else 0.48f),
                    Color.White.copy(alpha = 0.14f),
                    Color.Transparent,
                ),
                center = specCenter,
                radius = radius * 0.46f,
            ),
            radius = radius * 0.46f,
            center = specCenter,
        )

        // Subtle Fresnel rim light so borderless thumbnails read clearly against dark blur.
        drawCircle(
            color = lerp(accent, Color.White, 0.45f).copy(alpha = 0.34f),
            radius = radius - (radius * 0.025f).coerceAtLeast(1f),
            center = center,
            style = Stroke(width = (radius * 0.045f).coerceAtLeast(1.2f)),
        )
    }
}

private fun DrawScope.drawSolarCorona(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    highDetail: Boolean,
) {
    val pulse = 1f + 0.06f * sin(time * 2.4f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(core, accent.copy(alpha = 0.85f), secondary.copy(alpha = 0.15f), Color.Transparent),
            center = center,
            radius = radius * 0.76f * pulse,
        ),
        radius = radius * 0.76f * pulse,
        center = center,
    )

    // Rotating coronal flare arcs.
    val arcCount = if (highDetail) 4 else 3
    for (i in 0 until arcCount) {
        val dir = if (i % 2 == 0) 1f else -1f
        val r = radius * (0.48f + i * 0.14f)
        val strokeW = (radius * (0.075f - i * 0.012f)).coerceAtLeast(1.6f)
        rotate(degrees = time * (26f + i * 11f) * dir + i * 72f, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        secondary.copy(alpha = 0.65f),
                        accent,
                        core.copy(alpha = 0.92f),
                        Color.Transparent,
                    ),
                    center = center,
                ),
                startAngle = 0f,
                sweepAngle = 155f,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
        }
    }
}

private fun DrawScope.drawAuroraDrift(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    scratch: OrbScratchPaths,
) {
    // Deep polar base.
    drawCircle(
        color = Color(0xFF041C24).copy(alpha = 0.55f),
        radius = radius,
        center = center,
    )

    // Three sweeping aurora ribbons.
    val colors = arrayOf(secondary, accent, core)
    for (layer in 0 until 3) {
        val path = scratch.workA.apply {
            reset()
            val yBase = center.y + (layer - 1) * radius * 0.28f
            val amp = radius * (0.20f + layer * 0.04f)
            val phase = time * (0.9f + layer * 0.32f) + layer * 1.7f
            val steps = 14
            for (s in 0..steps) {
                val frac = s / steps.toFloat()
                val x = center.x - radius * 1.1f + frac * radius * 2.2f
                val y = yBase + sin(frac * PI.toFloat() * 2.1f + phase) * amp
                if (s == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        val strokeW = (radius * (0.22f - layer * 0.04f)).coerceAtLeast(3f)
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    colors[layer].copy(alpha = 0.72f),
                    core.copy(alpha = 0.60f),
                    Color.Transparent,
                ),
                startX = center.x - radius,
                endX = center.x + radius,
            ),
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawAbyssalPulse(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    highDetail: Boolean,
) {
    drawCircle(
        color = Color(0xFF050B24).copy(alpha = 0.58f),
        radius = radius,
        center = center,
    )

    // Expanding concentric sonar rings.
    val rings = 3
    for (i in 0 until rings) {
        val phase = ((time * 0.42f + i / rings.toFloat()) % 1f)
        val r = radius * (0.16f + phase * 0.86f)
        val alpha = (1f - phase) * 0.85f
        drawCircle(
            color = lerp(core, accent, phase).copy(alpha = alpha),
            radius = r,
            center = center,
            style = Stroke(width = (radius * 0.055f * (1f - phase * 0.5f)).coerceAtLeast(1.4f)),
        )
    }

    // Glowing bioluminescent core.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(core, accent.copy(alpha = 0.65f), Color.Transparent),
            center = center,
            radius = radius * 0.36f,
        ),
        radius = radius * 0.36f,
        center = center,
    )

    // Drifting deep-sea sparks.
    val sparkCount = if (highDetail) 10 else 6
    for (i in 0 until sparkCount) {
        val angle = time * (0.35f + (i % 3) * 0.14f) + i * (2f * PI.toFloat() / sparkCount)
        val dist = radius * (0.38f + 0.42f * ((sin(time * 0.7f + i * 1.3f) + 1f) * 0.5f))
        val sx = center.x + cos(angle) * dist
        val sy = center.y + sin(angle) * dist
        val sparkR = (radius * (0.025f + (i % 2) * 0.014f)).coerceAtLeast(1.2f)
        drawCircle(
            color = lerp(core, secondary, (i % 3) * 0.25f).copy(alpha = 0.82f),
            radius = sparkR,
            center = Offset(sx, sy),
        )
    }
}

private fun DrawScope.drawPrismRing(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    highDetail: Boolean,
) {
    val spectrum = listOf(
        Color(0xFF7DF9FF),
        Color(0xFFA78BFA),
        secondary,
        Color(0xFFFFD166),
        accent,
        Color(0xFF7DF9FF),
    )

    val ringCount = if (highDetail) 3 else 2
    for (i in 0 until ringCount) {
        val rx = radius * (0.86f - i * 0.10f)
        val ry = radius * (0.34f + i * 0.10f)
        val angle = time * (28f + i * 14f) * (if (i % 2 == 0) 1f else -1f) + i * 58f
        rotate(degrees = angle, pivot = center) {
            drawOval(
                brush = Brush.sweepGradient(colors = spectrum, center = center),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = (radius * 0.07f).coerceAtLeast(2f)),
            )
        }
    }

    // Crisp luminous white nucleus.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(core, accent.copy(alpha = 0.55f), Color.Transparent),
            center = center,
            radius = radius * 0.42f,
        ),
        radius = radius * 0.42f,
        center = center,
    )
}

private fun DrawScope.drawNebulaBloom(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    highDetail: Boolean,
) {
    // Swirling gas cloud lobes.
    val lobes = if (highDetail) 5 else 4
    for (i in 0 until lobes) {
        val angle = time * (0.48f + i * 0.12f) + i * (2f * PI.toFloat() / lobes)
        val orbit = radius * (0.28f + 0.12f * sin(time * 0.7f + i))
        val cx = center.x + cos(angle) * orbit
        val cy = center.y + sin(angle) * orbit
        val lobeR = radius * (0.56f + (i % 2) * 0.14f)
        val lobeColor = if (i % 2 == 0) accent else secondary
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lobeColor.copy(alpha = 0.62f), lobeColor.copy(alpha = 0.18f), Color.Transparent),
                center = Offset(cx, cy),
                radius = lobeR,
            ),
            radius = lobeR,
            center = Offset(cx, cy),
            blendMode = BlendMode.Screen,
        )
    }

    // Luminous lavender core.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(core, accent.copy(alpha = 0.55f), Color.Transparent),
            center = center,
            radius = radius * 0.48f,
        ),
        radius = radius * 0.48f,
        center = center,
    )
}

private fun DrawScope.drawEmberCore(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    highDetail: Boolean,
) {
    // Dark volcanic shell contrast.
    drawCircle(
        color = Color(0xFF1A0507).copy(alpha = 0.52f),
        radius = radius,
        center = center,
    )

    // Swirling molten magma ribbons.
    for (i in 0 until 3) {
        val r = radius * (0.36f + i * 0.21f)
        rotate(degrees = time * (22f + i * 15f) * if (i == 1) -1f else 1f, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        secondary,
                        accent,
                        core,
                        Color.Transparent,
                    ),
                    center = center,
                ),
                startAngle = i * 95f,
                sweepAngle = 200f,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = (radius * 0.10f).coerceAtLeast(2.2f), cap = StrokeCap.Round),
            )
        }
    }

    // Rising ember motes.
    val motes = if (highDetail) 9 else 5
    for (i in 0 until motes) {
        val progress = ((time * (0.35f + (i % 3) * 0.12f) + i * 0.19f) % 1f)
        val xJitter = sin(progress * PI.toFloat() * 3f + i * 1.4f) * radius * 0.14f
        val mx = center.x + ((i / (motes - 1f)) - 0.5f) * radius * 1.15f + xJitter
        val my = center.y + radius * (0.85f - progress * 1.7f)
        val alpha = sin(progress * PI.toFloat()).coerceIn(0f, 1f) * 0.9f
        val mr = (radius * (0.028f + (i % 2) * 0.014f)).coerceAtLeast(1.2f)
        drawCircle(
            color = lerp(accent, core, 1f - progress * 0.5f).copy(alpha = alpha),
            radius = mr,
            center = Offset(mx, my),
        )
    }
}

private fun DrawScope.drawCryoLattice(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    scratch: OrbScratchPaths,
) {
    val strokeW = (radius * 0.036f).coerceAtLeast(1.3f)
    val rot = time * 12f

    // Two counter-rotating crystalline hexagonal shells.
    for (tier in 0 until 2) {
        val r = radius * if (tier == 0) 0.74f else 0.44f
        val angleDeg = if (tier == 0) rot else -rot * 1.35f + 30f
        val hex = scratch.workA.apply {
            reset()
            for (v in 0 until 6) {
                val a = (v * 60f) * (PI.toFloat() / 180f)
                val x = center.x + cos(a) * r
                val y = center.y + sin(a) * r
                if (v == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        rotate(degrees = angleDeg, pivot = center) {
            drawPath(
                path = hex,
                color = lerp(core, accent, tier * 0.45f).copy(alpha = 0.78f),
                style = Stroke(width = strokeW),
            )
            if (tier == 0) {
                // Radial facet spokes.
                for (v in 0 until 6) {
                    val a = (v * 60f) * (PI.toFloat() / 180f)
                    val end = Offset(center.x + cos(a) * r, center.y + sin(a) * r)
                    drawLine(
                        color = core.copy(alpha = 0.45f),
                        start = center,
                        end = end,
                        strokeWidth = strokeW * 0.75f,
                    )
                    drawCircle(
                        color = core.copy(alpha = 0.9f),
                        radius = strokeW * 1.15f,
                        center = end,
                    )
                }
            }
        }
    }

    // Icy center prism core.
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(core, accent.copy(alpha = 0.5f), secondary.copy(alpha = 0.12f), Color.Transparent),
            center = center,
            radius = radius * 0.45f,
        ),
        radius = radius * 0.45f,
        center = center,
    )
}

private fun DrawScope.drawEclipseHalo(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
) {
    // Blazing silver-gold corona behind the eclipse disc.
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.48f to core.copy(alpha = 0.95f),
                0.68f to accent.copy(alpha = 0.78f),
                0.92f to accent.copy(alpha = 0.22f),
                1.0f to Color.Transparent,
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )

    // Obsidian occluding dark core.
    val darkR = radius * 0.62f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF06070B), secondary),
            center = center,
            radius = darkR,
        ),
        radius = darkR,
        center = center,
    )

    // Razor-bright rim ring + orbiting diamond-ring flare.
    drawCircle(
        color = core.copy(alpha = 0.85f),
        radius = darkR,
        center = center,
        style = Stroke(width = (radius * 0.032f).coerceAtLeast(1.4f)),
    )

    val flareAngle = time * 0.65f - 0.7f
    val fx = center.x + cos(flareAngle) * darkR
    val fy = center.y + sin(flareAngle) * darkR
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White, core.copy(alpha = 0.85f), accent.copy(alpha = 0.35f), Color.Transparent),
            center = Offset(fx, fy),
            radius = radius * 0.34f,
        ),
        radius = radius * 0.34f,
        center = Offset(fx, fy),
        blendMode = BlendMode.Screen,
    )
}

private fun DrawScope.drawPlasmaTide(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    scratch: OrbScratchPaths,
) {
    // Counter-orbiting electric magenta and cyan wave filaments.
    val waveColors = arrayOf(accent, secondary)
    for (w in 0 until 2) {
        val dir = if (w == 0) 1f else -1f
        val path = scratch.workA.apply {
            reset()
            val steps = 20
            for (s in 0..steps) {
                val frac = s / steps.toFloat()
                val x = center.x - radius * 1.05f + frac * radius * 2.1f
                val envelope = sin(frac * PI.toFloat())
                val wave = sin(frac * PI.toFloat() * 3.0f + time * 3.2f * dir + w * PI.toFloat())
                val y = center.y + wave * envelope * radius * 0.48f
                if (s == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        rotate(degrees = (if (w == 0) 24f else -24f) + sin(time * 0.9f) * 14f, pivot = center) {
            drawPath(
                path = path,
                color = waveColors[w].copy(alpha = 0.88f),
                style = Stroke(width = (radius * 0.085f).coerceAtLeast(2f), cap = StrokeCap.Round),
                blendMode = BlendMode.Screen,
            )
            drawPath(
                path = path,
                color = core.copy(alpha = 0.72f),
                style = Stroke(width = (radius * 0.028f).coerceAtLeast(1f), cap = StrokeCap.Round),
                blendMode = BlendMode.Screen,
            )
        }
    }

    // Charged central plasma nucleus.
    val pulse = 1f + 0.08f * sin(time * 4.2f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(core, accent.copy(alpha = 0.55f), Color.Transparent),
            center = center,
            radius = radius * 0.36f * pulse,
        ),
        radius = radius * 0.36f * pulse,
        center = center,
    )
}

private fun DrawScope.drawZenithMist(
    center: Offset,
    radius: Float,
    accent: Color,
    core: Color,
    secondary: Color,
    time: Float,
    scratch: OrbScratchPaths,
) {
    // Upper-hemisphere serene pearl-sky luminescence.
    drawCircle(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to core.copy(alpha = 0.92f),
                0.46f to accent.copy(alpha = 0.72f),
                0.80f to secondary.copy(alpha = 0.65f),
                1.0f to Color(0xFF1A2242),
            ),
            startY = center.y - radius,
            endY = center.y + radius,
        ),
        radius = radius,
        center = center,
    )

    // Soft drifting horizon mist bands.
    for (band in 0 until 3) {
        val drift = sin(time * (0.55f + band * 0.18f) + band * 2.1f) * radius * 0.22f
        val y = center.y + (band - 0.8f) * radius * 0.28f
        val path = scratch.workA.apply {
            reset()
            moveTo(center.x - radius * 1.1f + drift, y)
            cubicTo(
                center.x - radius * 0.35f + drift,
                y - radius * 0.10f,
                center.x + radius * 0.35f + drift,
                y + radius * 0.10f,
                center.x + radius * 1.1f + drift,
                y,
            )
        }
        drawPath(
            path = path,
            color = core.copy(alpha = 0.36f - band * 0.06f),
            style = Stroke(width = (radius * (0.16f - band * 0.025f)).coerceAtLeast(2.5f), cap = StrokeCap.Round),
        )
    }
}

private data class StarPoint(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
    val speed: Float,
    val phase: Float,
)

private data class BuildingBlock(
    val widthFraction: Float,
    val heightFraction: Float,
    val lit: Boolean = false,
)

private val starField = listOf(
    StarPoint(0.08f, 0.14f, 1.3f, 0.45f, 1.1f, 0.4f),
    StarPoint(0.17f, 0.29f, 1.1f, 0.36f, 1.6f, 1.9f),
    StarPoint(0.24f, 0.11f, 1.6f, 0.55f, 0.9f, 3.1f),
    StarPoint(0.31f, 0.38f, 1.0f, 0.32f, 1.8f, 0.8f),
    StarPoint(0.41f, 0.18f, 1.4f, 0.48f, 1.2f, 2.4f),
    StarPoint(0.52f, 0.09f, 1.2f, 0.40f, 1.5f, 4.2f),
    StarPoint(0.61f, 0.26f, 1.7f, 0.58f, 1.0f, 1.1f),
    StarPoint(0.69f, 0.15f, 1.1f, 0.35f, 1.9f, 5.0f),
    StarPoint(0.76f, 0.34f, 1.5f, 0.50f, 1.3f, 2.8f),
    StarPoint(0.84f, 0.12f, 1.2f, 0.42f, 1.7f, 0.3f),
    StarPoint(0.91f, 0.24f, 1.4f, 0.46f, 1.1f, 3.7f),
    StarPoint(0.12f, 0.52f, 1.0f, 0.28f, 1.4f, 2.2f),
    StarPoint(0.82f, 0.54f, 1.2f, 0.34f, 1.5f, 4.8f),
    StarPoint(0.56f, 0.46f, 1.1f, 0.30f, 1.2f, 1.5f),
)

private val backBuildings = listOf(
    BuildingBlock(0.09f, 0.08f),
    BuildingBlock(0.07f, 0.15f),
    BuildingBlock(0.08f, 0.11f),
    BuildingBlock(0.06f, 0.20f),
    BuildingBlock(0.10f, 0.09f),
    BuildingBlock(0.07f, 0.16f),
    BuildingBlock(0.09f, 0.12f),
    BuildingBlock(0.08f, 0.19f),
    BuildingBlock(0.07f, 0.10f),
    BuildingBlock(0.11f, 0.14f),
    BuildingBlock(0.08f, 0.17f),
    BuildingBlock(0.10f, 0.09f),
)

private val frontBuildings = listOf(
    BuildingBlock(0.11f, 0.06f),
    BuildingBlock(0.08f, 0.12f, lit = true),
    BuildingBlock(0.09f, 0.07f),
    BuildingBlock(0.07f, 0.14f, lit = true),
    BuildingBlock(0.12f, 0.05f),
    BuildingBlock(0.08f, 0.10f),
    BuildingBlock(0.10f, 0.08f, lit = true),
    BuildingBlock(0.09f, 0.13f),
    BuildingBlock(0.08f, 0.06f),
    BuildingBlock(0.09f, 0.11f, lit = true),
    BuildingBlock(0.09f, 0.07f),
)
