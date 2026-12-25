package com.example.kmp_odd_scroll.showcase.cardwallet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kmp_odd_scroll.LocalPalette

@Composable
internal fun ContactDetails(card: BusinessCard, onBack: () -> Unit, face: @Composable () -> Unit) {
    val palette = LocalPalette.current
    val tile = RoundedCornerShape(20.dp)
    var action by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(top = 10.dp, bottom = 36.dp)) {
            Box(Modifier.padding(bottom = 22.dp).size(44.dp).clip(CircleShape)
                .background(palette.tile).semantics { contentDescription = "Back to cards" }.clickable(onClick = onBack),
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(18.dp)) {
                    drawPath(Path().apply {
                        moveTo(size.width * 0.65f, size.height * 0.1f)
                        lineTo(size.width * 0.26f, size.height * 0.5f)
                        lineTo(size.width * 0.65f, size.height * 0.9f)
                    }, palette.ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            face()
            Text(card.person, Modifier.padding(top = 20.dp), color = palette.ink, fontSize = 29.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
            Text("${card.role} · ${card.company}", color = palette.muted, fontSize = 16.sp)
            Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Call", "Message", "Mail").forEach { label ->
                    Column(Modifier.weight(1f).height(76.dp).clip(tile).background(palette.tile)
                        .clickable { action = label }, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        ContactIcon(label, palette.ink, palette.tile)
                        Text(label, color = palette.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Text("Contact", Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp),
                color = palette.muted, fontSize = 14.sp)
            SelectionContainer {
                Column(Modifier.fillMaxWidth().background(palette.tile, tile).padding(horizontal = 18.dp)) {
                    listOf("Mobile" to card.phone, "Email" to card.email, "Website" to card.domain)
                        .forEachIndexed { index, (label, value) ->
                            if (index != 0) Box(Modifier.fillMaxWidth().height(1.dp).background(palette.muted.copy(alpha = 0.12f)))
                            Text(label, Modifier.padding(top = 10.dp), color = palette.muted, fontSize = 13.sp)
                            Text(value, Modifier.padding(bottom = 10.dp), color = palette.ink, fontSize = 17.sp)
                        }
                }
            }
            if (card != BusinessCard.Personal) {
                Text("How you met", Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
                    color = palette.muted, fontSize = 14.sp)
                Row(Modifier.fillMaxWidth().background(palette.tile, tile).padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(Color(0xFF91C4DB), CircleShape))
                    Column {
                        Text(card.note, color = palette.ink, fontSize = 17.sp)
                        Text("Saved ${11 + card.ordinal} Sep", color = palette.muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    // The address book is fictional. Preview the destination without launching another app.
    action?.let { label ->
        AlertDialog(
            onDismissRequest = { action = null },
            title = { Text("$label ${card.person}") },
            text = {
                SelectionContainer {
                    val destination = if (label == "Mail") card.email else card.phone
                    Text("$destination\n\nThis is a demo contact. No call or message will be sent.")
                }
            },
            confirmButton = { TextButton(onClick = { action = null }) { Text("Done") } },
        )
    }
}

@Composable
private fun ContactIcon(label: String, ink: Color, surface: Color) {
    Canvas(Modifier.size(20.dp)) {
        scale(size.width / 24f, Offset.Zero) {
            when (label) {
                "Call" -> drawPath(Path().apply {
                    moveTo(2f, 4f)
                    lineTo(7f, 2f)
                    lineTo(10f, 8f)
                    lineTo(7f, 10f)
                    quadraticTo(9f, 15f, 14f, 17f)
                    lineTo(16f, 14f)
                    lineTo(22f, 17f)
                    lineTo(20f, 22f)
                    quadraticTo(4f, 22f, 2f, 4f)
                }, ink)
                "Message" -> {
                    drawOval(ink, Offset(1f, 2f), Size(22f, 18f))
                    drawPath(Path().apply { moveTo(6f, 16f); lineTo(3f, 22f); lineTo(13f, 18f) }, ink)
                }
                else -> {
                    drawRoundRect(ink, Offset(1f, 4f), Size(22f, 16f),
                        CornerRadius(3f))
                    drawPath(Path().apply { moveTo(1f, 6f); lineTo(12f, 13f); lineTo(23f, 6f) },
                        surface, style = Stroke(1.7f))
                }
            }
        }
    }
}
