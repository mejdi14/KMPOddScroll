package com.example.kmp_odd_scroll.demos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.example.kmp_odd_scroll.showcase.hangerrail.Order
import com.example.kmp_odd_scroll.showcase.hangerrail.orderTicket
import io.github.mejdi14.oddscroll.hangerrail.HangerRailItem
import io.github.mejdi14.oddscroll.hangerrail.HangerRailScroll
import io.github.mejdi14.oddscroll.hangerrail.rememberHangerRailScrollState

private val BLUE = Color(0xFFD0E0F6)
private val YELLOW = Color(0xFFF3EBA6)
private val VIOLET = Color(0xFFE2D3F8)
private val PINK = Color(0xFFF3D6C9)
private val GREEN = Color(0xFFCDEBCB)

private val orders = listOf(
    Order(1001, "ESSAY", "PAPER MOON", "ACTIVE · HIGH PRIORITY", "06/04/26", "MAYA BELL", "LUNA PRESS", "12/12/26", "MAYA, LEO, AVA", 5, 3, "62% DONE", "\$18K", YELLOW),
    Order(1002, "PROJECT", "TIDE TABLES", "ACTIVE · CRITICAL PRIORITY", "06/16/26", "OMAR REED", "HARBOR CO", "11/28/26", "OMAR, IVY", 5, 4, "RUSH!", "\$31K", VIOLET),
    Order(1003, "RESEARCH", "GLASS ATLAS", "IN REVIEW · HIGH PRIORITY", "03/02/26", "SOFIA LANE", "MERIDIAN", "11/20/26", "SOFIA, KEN, SAM", 4, 5, "94% DONE", "\$45K", BLUE),
    Order(1004, "LAB REPORT", "SLOW MAGNETS", "ACTIVE · HIGH PRIORITY", "07/21/26", "JONAS FERN", "FIELD LAB", "02/27/27", "JONAS, PRIYA", 5, 2, "38% DONE", "\$26K", GREEN),
    Order(1005, "PRESENTATION", "NINE BRIDGES", "PLANNING · MEDIUM PRIORITY", "09/30/26", "HARPER COLE", "SPAN & CO", "03/06/27", "HARPER, ELI", 5, 1, "8% DONE", "\$9K", PINK),
    Order(1006, "ESSAY", "ORCHARD WALK", "ACTIVE · MEDIUM PRIORITY", "08/11/26", "DIEGO PIKE", "GREENWAY", "01/15/27", "DIEGO, MIA, TOM", 4, 2, "47% DONE", "\$14K", YELLOW),
    Order(1007, "PROJECT", "NIGHT BUS", "COMPLETE · HIGH PRIORITY", "02/09/26", "GRACE WELLS", "LINE 24", "09/30/26", "GRACE, NOAH", 2, 5, "DONE!", "\$28K", VIOLET),
    Order(1008, "RESEARCH", "COLD HARBOR", "ON HOLD · LOW PRIORITY", "05/04/26", "BEN FROST", "NORTHLIGHT", "01/29/27", "BEN", 4, 1, "ON HOLD", "\$5K", BLUE),
    Order(1009, "LAB REPORT", "SALT GARDEN", "ACTIVE · CRITICAL PRIORITY", "08/25/26", "PRIYA STONE", "BRINE LAB", "12/19/26", "PRIYA, LUCAS", 5, 3, "RUSH!", "\$22K", GREEN),
    Order(1010, "PRESENTATION", "FOLDED CITY", "IN REVIEW · HIGH PRIORITY", "04/18/26", "ETHAN MOSS", "KITE STUDIO", "11/30/26", "ETHAN, LINA", 0, 4, "88% DONE", "\$17K", PINK),
    Order(1011, "ESSAY", "WIND ALMANAC", "ACTIVE · MEDIUM PRIORITY", "05/29/26", "NADIA ROOK", "VANE & SON", "04/10/27", "NADIA, FELIX", 5, 2, "24% DONE", "\$19K", YELLOW),
    Order(1012, "PROJECT", "COPPER ROOF", "ACTIVE · HIGH PRIORITY", "07/07/26", "ELI MARSH", "SLATE WORKS", "12/05/26", "ELI, CHLOE, RYAN", 5, 3, "72% DONE", "\$23K", VIOLET),
)

/** The ticket the demo opens on, after the rail has run a few round to it. */
private const val OPENS_ON = 7
private const val RUN_IN = 3

/**
 * A dry cleaner's rail of work orders: every ticket here is printed and then
 * written on by code, one a frame while the curtain is still over the demo,
 * so there is no art to ship. The room stays pale in either theme — it is
 * what the clear bags and the chrome are seen against.
 */
@Composable
fun HangerRailDemoScreen() {
    val fonts = LocalFontFamilyResolver.current
    val items by produceState(emptyList<HangerRailItem>(), fonts) {
        val measurer = TextMeasurer(fonts, Density(1f), LayoutDirection.Ltr, cacheSize = 0)
        value = orders.map { order ->
            withFrameNanos { }
            HangerRailItem(orderTicket(order, measurer), title = "${order.number} ${order.title} · ${order.kind}")
        }
    }

    val state = rememberHangerRailScrollState(initialIndex = OPENS_ON + RUN_IN)
    val ready = items.isNotEmpty()
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        // The rail learns how many tickets it carries as it is first drawn.
        withFrameNanos { }
        state.animateScrollTo(OPENS_ON)
    }

    HangerRailScroll(items = items, modifier = Modifier.fillMaxSize(), state = state)
}
