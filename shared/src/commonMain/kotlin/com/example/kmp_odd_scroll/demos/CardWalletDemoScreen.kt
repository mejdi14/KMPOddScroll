package com.example.kmp_odd_scroll.demos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kmp_odd_scroll.LocalPalette
import com.example.kmp_odd_scroll.PlatformFamily
import com.example.kmp_odd_scroll.platformFamily
import com.example.kmp_odd_scroll.showcase.cardwallet.BusinessCard
import com.example.kmp_odd_scroll.showcase.cardwallet.CardFace
import com.example.kmp_odd_scroll.showcase.cardwallet.ContactDetails
import com.example.kmp_odd_scroll.showcase.cardwallet.contacts
import io.github.mejdi14.oddscroll.cardwallet.CardWalletLayout
import io.github.mejdi14.oddscroll.cardwallet.CardWalletScroll
import io.github.mejdi14.oddscroll.cardwallet.CardWalletScrollState
import io.github.mejdi14.oddscroll.cardwallet.rememberCardWalletScrollState

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CardWalletDemoScreen() {
    val palette = LocalPalette.current
    val page = if (palette.dark) Color(0xFF17171A) else Color(0xFFF0F0F4)
    val wallet = rememberCardWalletScrollState()
    var layout by remember { mutableStateOf(CardWalletLayout.Deck) }
    var personal by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<BusinessCard?>(null) }
    BackHandler(enabled = opened != null || personal) {
        if (opened != null) opened = null else personal = false
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(page).safeDrawingPadding()) {
        // The narrow desktop/web pane has the catalog's own back chip at top left.
        val inset = if (platformFamily != PlatformFamily.Mobile && maxWidth < 840.dp) 50.dp else 0.dp
        SharedTransitionLayout(Modifier.fillMaxSize().padding(top = inset)) {
            AnimatedContent(
                targetState = opened,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "Contact",
            ) { detail ->
                @Composable fun shared(card: BusinessCard): Modifier = Modifier.sharedElement(
                    rememberSharedContentState(card), this,
                )
                if (detail != null) {
                    ContactDetails(detail, onBack = { opened = null }) {
                        CardFace(detail, shared(detail).fillMaxWidth().aspectRatio(1.75f))
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(
                                Modifier.widthIn(max = 660.dp).fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(if (personal) "My card" else "Cards", color = palette.ink,
                                    fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                                if (!personal) LayoutPicker(layout) { layout = it }
                            }
                            if (personal) {
                                Box(Modifier.fillMaxSize().padding(bottom = 78.dp), contentAlignment = Alignment.Center) {
                                    val mine = BusinessCard.Personal
                                    CardFace(mine, shared(mine).widthIn(max = 500.dp).fillMaxWidth(0.86f)
                                        .aspectRatio(1.75f).clickable { opened = mine })
                                }
                            } else {
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    CardWalletScroll(
                                        items = contacts,
                                        modifier = Modifier.fillMaxSize(),
                                        layout = layout,
                                        state = wallet,
                                        onItemClick = { opened = contacts[it] },
                                    ) { card -> CardFace(card, shared(card).fillMaxSize()) }
                                    if (layout != CardWalletLayout.Helix && layout != CardWalletLayout.Scatter) {
                                        val indexWidth = minOf(maxWidth, 620.dp, maxHeight * 0.8f)
                                        AlphabetIndex(wallet, Modifier.padding(end = (maxWidth - indexWidth) / 2))
                                    }
                                }
                            }
                        }
                        WalletTabs(personal) { personal = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayoutPicker(layout: CardWalletLayout, select: (CardWalletLayout) -> Unit) {
    val palette = LocalPalette.current
    val target = animateFloatAsState(layout.ordinal.toFloat(), spring(0.8f, 450f), label = "Layout")
    BoxWithConstraints(Modifier.widthIn(max = 200.dp).clip(CircleShape).background(palette.tile).padding(3.dp)) {
        val step = minOf(38.dp, maxWidth / CardWalletLayout.entries.size)
        Box(Modifier.size(step).graphicsLayer { translationX = step.toPx() * target.value }
            .background(palette.ink, CircleShape))
        Row(Modifier.selectableGroup()) {
            CardWalletLayout.entries.forEach { mode ->
                val selected = layout == mode
                val ink = if (selected) palette.tile else palette.muted
                Canvas(Modifier.size(step).clip(CircleShape)
                    .semantics { contentDescription = mode.name }
                    .selectable(selected, role = Role.Tab) { select(mode) }.padding(step * 0.26f)) {
                    val unit = size.width / 20
                    val line = Stroke(1.5f * unit)
                    fun bar(x: Int, y: Int, length: Int) = drawLine(ink,
                        Offset(x * unit, y * unit), Offset((x + length) * unit, y * unit), line.width, StrokeCap.Round)
                    fun rect(x: Int, y: Int, w: Int, h: Int) = drawRoundRect(ink, Offset(x * unit, y * unit),
                        Size(w * unit, h * unit), CornerRadius(1.7f * unit), style = line)
                    when (mode) {
                        CardWalletLayout.Deck -> {
                            bar(6, 3, 8)
                            bar(4, 6, 12)
                            rect(2, 9, 16, 9)
                        }
                        CardWalletLayout.Stack -> {
                            rect(2, 2, 16, 16)
                            bar(2, 7, 16)
                            bar(2, 12, 16)
                        }
                        CardWalletLayout.Helix -> repeat(4) { bar(4 + it % 2 * 3, 2 + it * 5, 9) }
                        CardWalletLayout.Scatter -> {
                            rotate(-18f, Offset(5f, 5f) * unit) { rect(1, 3, 8, 6) }
                            rotate(18f, Offset(15f, 6f) * unit) { rect(11, 4, 8, 6) }
                            rotate(8f, Offset(9f, 15f) * unit) { rect(5, 12, 8, 6) }
                        }
                        CardWalletLayout.List -> {
                            rect(2, 1, 16, 8)
                            rect(2, 12, 16, 7)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.WalletTabs(personal: Boolean, select: (Boolean) -> Unit) {
    val palette = LocalPalette.current
    val offset = animateFloatAsState(if (personal) 0f else 1f, spring(0.8f, 450f), label = "Tab")
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)
        .clip(CircleShape).background(palette.tile.copy(alpha = 0.87f)).padding(3.dp)) {
        Spacer(Modifier.size(106.dp, 48.dp).graphicsLayer { translationX = size.width * offset.value }
            .background(palette.ink, CircleShape))
        Row(Modifier.selectableGroup()) {
            listOf("My card", "Cards").forEachIndexed { index, label ->
                val selected = personal == (index == 0)
                Box(Modifier.size(106.dp, 48.dp).clip(CircleShape)
                    .selectable(selected, role = Role.Tab) { select(index == 0) }, contentAlignment = Alignment.Center) {
                    Text(label, color = if (selected) palette.tile else palette.ink, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.AlphabetIndex(state: CardWalletScrollState, modifier: Modifier) {
    val palette = LocalPalette.current
    Column(
        modifier.align(BiasAlignment(1f, -0.32f)).padding(vertical = 12.dp).width(32.dp).height(264.dp)
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var change = down
                    var last = -1
                    while (change.pressed) {
                        val index = (change.position.y * contacts.size / size.height).toInt().coerceIn(contacts.indices)
                        if (last != index) state.animateScrollTo(index)
                        last = index
                        change.consume()
                        change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    }
                }
            },
    ) {
        contacts.forEachIndexed { i, card ->
            val selected = state.currentIndex == i
            Box(Modifier.weight(1f).fillMaxWidth().clickable { state.animateScrollTo(i) },
                contentAlignment = Alignment.Center) {
                Text(card.initial.toString(), color = if (selected) palette.ink else palette.muted.copy(alpha = 0.6f),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, fontSize = 10.sp, lineHeight = 11.sp)
            }
        }
    }
}
