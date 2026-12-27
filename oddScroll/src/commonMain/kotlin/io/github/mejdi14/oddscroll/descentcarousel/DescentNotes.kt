package io.github.mejdi14.oddscroll.descentcarousel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mejdi14.oddscroll.internal.smoothstep

@Composable
internal fun BoxScope.DescentNotes(
    item: DescentCarouselItem,
    state: DescentCarouselScrollState,
    fit: DescentFit,
) {
    val wide = fit.sideBySide
    val top = if (wide) 64.dp else fit.detailY + fit.detailSize / 2 + 20.dp
    val width = minOf(if (wide) fit.width * 0.44f else fit.width - 44.dp, 520.dp).coerceAtLeast(0.dp)
    val left = (if (wide) fit.width * 0.74f else fit.width / 2) - width / 2
    val height = (fit.height - top - 12.dp).coerceAtLeast(0.dp)
    val body = TextStyle(color = Color(0xFFE0EFF4), fontSize = 17.sp, lineHeight = 26.sp)
    val label = body.copy(color = Color(0xFFA8DEEA), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    Column(
        Modifier.absoluteOffset(left, top).size(width, height)
            .graphicsLayer {
                alpha = smoothstep(0.65f, 1f, state.flood)
                translationY = 16.dp.toPx() * (1f - alpha)
            }
            .verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        BasicText("${item.depthMeters} m   /   ${item.zone.uppercase()}", style = label)
        BasicText(
            item.title,
            modifier = Modifier.semantics { heading() },
            style = TextStyle(color = Color.White, fontWeight = FontWeight.Light, fontSize = if (fit.compact) 34.sp else 44.sp),
        )
        BasicText(item.introduction, style = body)
        BasicText(item.observation, style = body)
        item.facts.forEach { (name, value) ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.24f)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(name.uppercase(), Modifier.weight(0.4f), style = label)
                BasicText(value, Modifier.weight(0.6f), style = body.copy(textAlign = TextAlign.End))
            }
        }
    }
    Box(
        Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 6.dp)
            .graphicsLayer { alpha = smoothstep(0f, 0.32f, state.flood) }
            .height(48.dp).width(106.dp).clip(CircleShape).background(Color(0xFF103547))
            .clickable(role = Role.Button, onClick = state::closeDetail),
        contentAlignment = Alignment.Center,
    ) {
        BasicText("Close  ×", style = body.copy(color = Color.White, fontWeight = FontWeight.Medium))
    }
}
