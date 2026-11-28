package ug.bweranyangi.portal.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.compositeOver
import ug.bweranyangi.shared.model.DayCount
import ug.bweranyangi.portal.OnAppRefresh
import ug.bweranyangi.portal.friendlyError
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import ug.bweranyangi.portal.staff.ActionButton
import ug.bweranyangi.portal.staff.Badge
import ug.bweranyangi.portal.staff.PageHeader
import ug.bweranyangi.portal.staff.SectionCard
import ug.bweranyangi.portal.staff.Stat
import ug.bweranyangi.portal.staff.StatStrip
import ug.bweranyangi.portal.staff.Ws
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.Eyebrow
import ug.bweranyangi.portal.Heading
import ug.bweranyangi.portal.Notice
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.portal.staff.Tile
import ug.bweranyangi.portal.staff.TileGrid
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.AdmissionMetrics
import ug.bweranyangi.shared.model.ClassMetrics
import ug.bweranyangi.shared.model.ParentMessages

/**
 * Admissions overview: how many applied (on time / late), how many were admitted, confirmed their place,
 * are on the waiting list or were not admitted - for the whole intake and per class, with applications per day.
 * Refreshes itself every minute.
 */
@Composable
fun AdmissionsOverview(platform: PortalPlatform, sessionToken: String, compact: Boolean) {
    val api = remember(sessionToken) { BwerasApi(platform.apiBaseUrl, sessionToken) }
    DisposableEffect(api) { onDispose { api.close() } }
    var metrics by remember { mutableStateOf<AdmissionMetrics?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    // F5, or the connection coming back
    OnAppRefresh { refresh++ }

    LaunchedEffect(refresh) {
        while (true) {
            try {
                metrics = api.metrics()
                error = null
            } catch (e: Throwable) {
                error = "Could not load the figures. ${friendlyError(e)}"
            }
            delay(60_000)
        }
    }

    val m0 = metrics
    PageHeader(
        eyebrow = "Admissions office",
        title = "Overview",
        subtitle = m0?.let { m ->
            (if (m.closingDate.isNotBlank()) "Closing date for S.1 and S.5: ${ParentMessages.prettyDate(m.closingDate)}" else "No closing date set yet") +
                " • updated ${m.generatedAt.take(16).replace('T', ' ')} • refreshes every minute"
        } ?: "All classes, this intake",
        compact = compact,
    ) {
        ActionButton(if (platform.isDesktopApp) "Refresh (F5)" else "Refresh", Icons.Outlined.Refresh) { refresh++ }
    }
    error?.let { Notice(it, Brand.ErrBg, Brand.Err) }
    val m = m0 ?: run {
        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Crimson) }
        return
    }
    val t = m.total

    StatStrip(
        listOf(
            Stat(t.applied.toString(), "Applied"),
            Stat(t.onTime.toString(), "On time"),
            Stat(t.late.toString(), "Late", alert = t.late > 0),
            Stat(t.pending.toString(), "Not yet decided"),
            Stat(t.admitted.toString(), "Admitted" + (if (t.places > 0) " of ${t.places}" else "")),
            Stat(t.confirmed.toString(), "Places confirmed"),
            Stat(t.waitlisted.toString(), "Waiting list"),
            Stat(t.notAdmitted.toString(), "Not admitted"),
        ),
        compact,
    )

    val outcome: @Composable (Modifier) -> Unit = { mod ->
        SectionCard("Outcome of all applications", "Where every application has ended up so far", modifier = mod) {
            StackedBar(
                listOf(
                    Triple("Admitted", t.admitted, Brand.Ok),
                    Triple("Waiting list", t.waitlisted, Brand.Gold),
                    Triple("Not admitted", t.notAdmitted, Brand.Crimson),
                    Triple("Not yet decided", t.pending, Brand.Navy100),
                ),
            )
            HorizontalDivider(color = Ws.Line)
            Text("From application to confirmed place", color = Ws.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Funnel(
                listOf(
                    "Applied" to t.applied,
                    "Decided" to (t.applied - t.pending),
                    "Admitted" to t.admitted,
                    "Place confirmed" to t.confirmed,
                ),
            )
        }
    }
    val perDay: @Composable (Modifier) -> Unit = { mod ->
        SectionCard("Applications per day", "Last 60 days", modifier = mod) {
            if (m.perDay.isEmpty()) {
                Text("No applications in the last 60 days.", color = Ws.Soft, fontSize = 13.sp)
            } else {
                DayChart(m)
            }
        }
    }
    if (compact) {
        outcome(Modifier)
        perDay(Modifier)
    } else {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            outcome(Modifier.weight(1.1f).fillMaxHeight())
            perDay(Modifier.weight(1f).fillMaxHeight())
        }
    }

    // Per class
    SectionCard("By class", if (m.classes.none { it.places > 0 }) "Set the number of places per class in Admissions → Fees & settings to see vacancies." else null) {
        ClassTable(m.classes.filter { it.applied > 0 || it.places > 0 } + t, compact)
    }

    // Messages
    SectionCard("Messages to parents", "SMS and email sent by the admissions office") {
        m.messages.forEachIndexed { i, mc ->
            if (i > 0) HorizontalDivider(color = Ws.Line)
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(mc.kind, color = Ws.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Badge("${mc.sent} sent", Brand.OkBg, Brand.Ok)
                if (mc.failed > 0) Badge("${mc.failed} failed", Brand.ErrBg, Brand.Err)
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(text, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Brand.Navy900)
}

/** One bar split into coloured parts, with a legend */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StackedBar(parts: List<Triple<String, Int, Color>>) {
    val total = parts.sumOf { it.second }
    if (total == 0) {
        Text("No applications yet.", color = Brand.Muted, fontSize = 13.sp)
        return
    }
    Row(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(8.dp)).background(Brand.Navy50)) {
        parts.filter { it.second > 0 }.forEach { (_, n, c) ->
            Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(c))
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        parts.forEach { (label, n, c) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(c))
                Text("$label: $n (${pct(n, total)})", fontSize = 13.sp, color = Brand.Navy900)
            }
        }
    }
}

/** Horizontal bars, each as a share of the first */
@Composable
private fun Funnel(steps: List<Pair<String, Int>>) {
    val top = steps.firstOrNull()?.second ?: 0
    steps.forEach { (label, n) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, fontSize = 13.sp, color = Brand.Navy900, modifier = Modifier.width(120.dp))
            Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(6.dp)).background(Brand.Navy50)) {
                if (top > 0 && n > 0) Box(Modifier.fillMaxWidth(n.toFloat() / top).fillMaxHeight().background(Brand.Fill))
            }
            Text("$n • ${pct(n, top)}", fontSize = 13.sp, color = Brand.Navy900, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(96.dp), textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun ClassTable(rows: List<ClassMetrics>, compact: Boolean) {
    val headers = listOf("Class", "Applied", "On time", "Late", "Undecided", "Admitted", "Places", "Vacancies", "Waiting", "Not admitted", "Confirmed")
    val widths = listOf(110, 76, 76, 60, 96, 84, 70, 90, 76, 110, 92)
    // Wide screens: the columns share the full width; phones: fixed widths and a sideways swipe
    fun RowScope.cell(i: Int): Modifier = (if (compact) Modifier.width(widths[i].dp) else Modifier.weight(widths[i].toFloat())).padding(horizontal = 8.dp)
    Column(if (compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
        Row((if (compact) Modifier else Modifier.fillMaxWidth()).clip(RoundedCornerShape(8.dp)).background(Ws.Page).padding(vertical = 10.dp)) {
            headers.forEachIndexed { i, h ->
                Text(
                    h, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ws.Soft, maxLines = 1,
                    textAlign = if (i == 0) TextAlign.Start else TextAlign.End, modifier = cell(i),
                )
            }
        }
        rows.forEach { r ->
            val isTotal = r.classLabel == "All classes"
            if (isTotal) HorizontalDivider(color = Ws.Ink.copy(alpha = .25f))
            Row((if (compact) Modifier else Modifier.fillMaxWidth()).background(if (isTotal) Brand.Gold50 else Brand.Surface).padding(vertical = 10.dp)) {
                val cells = listOf(
                    r.classLabel, r.applied, r.onTime, r.late, r.pending, r.admitted,
                    if (r.places > 0) r.places else "-", r.vacancies ?: "-", r.waitlisted, r.notAdmitted, r.confirmed,
                )
                cells.forEachIndexed { i, v ->
                    Text(
                        v.toString(), fontSize = 13.sp, maxLines = 1,
                        fontWeight = if (isTotal || i == 0) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == 3 && r.late > 0) Brand.Err else Ws.Ink,
                        textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                        modifier = cell(i),
                    )
                }
            }
            if (!isTotal) HorizontalDivider(color = Ws.Line)
        }
    }
    if (compact) Text("Swipe the table sideways to see every column.", color = Brand.Muted, fontSize = 11.sp)
}

/** Vertical bars per day: on time (navy) with late (crimson) on top */
@Composable
private fun DayChart(m: AdmissionMetrics) {
    val days = m.perDay
    val busiest = days.maxOf { it.onTime + it.late }
    // A rounded scale (5, 10, 20, 50…) with three gridlines
    val top = listOf(4, 5, 10, 20, 25, 50, 100, 200, 500, 1000).firstOrNull { it >= busiest } ?: busiest
    // At least 30 slots, so a few days of data still show as slim bars (newest on the right)
    val gap = (30 - days.size).coerceAtLeast(0)
    // The day under the mouse (or last tapped); otherwise the latest day
    var pointed by remember(m) { mutableStateOf<DayCount?>(null) }
    val shownDay = pointed ?: days.last()

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Ws.Page).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ParentMessages.prettyDate(shownDay.date), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ws.Ink, modifier = Modifier.weight(1f))
        Text("${shownDay.onTime} on time", fontSize = 13.sp, color = Ws.Ink)
        if (shownDay.late > 0) Text("  •  ${shownDay.late} late", fontSize = 13.sp, color = Brand.Crimson, fontWeight = FontWeight.SemiBold)
    }
    Row(Modifier.fillMaxWidth().height(170.dp)) {
        // Scale on the left
        Column(Modifier.width(30.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
            listOf(top, top / 2, 0).forEach { Text(it.toString(), fontSize = 10.sp, color = Ws.Soft, modifier = Modifier.padding(end = 6.dp)) }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = 7.dp)) {
            // Gridlines at the top, middle and bottom
            Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.SpaceBetween) {
                repeat(3) { Box(Modifier.fillMaxWidth().height(1.dp).background(Ws.Line)) }
            }
            Row(Modifier.matchParentSize(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(gap) { Spacer(Modifier.weight(1f)) }
                days.forEach { d ->
                    val hover = remember { MutableInteractionSource() }
                    val over by hover.collectIsHoveredAsState()
                    LaunchedEffect(over) { if (over) pointed = d }
                    val on = d == pointed
                    Column(
                        Modifier.weight(1f).fillMaxHeight().hoverable(hover)
                            .clickable(interactionSource = hover, indication = null) { pointed = d }
                            .background(if (on) Ws.Ink.copy(alpha = .06f) else Color.Transparent),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        val total = d.onTime + d.late
                        // Empty space first, so the bar stands on the bottom line
                        val empty = 1f - total.toFloat() / top
                        if (empty > 0f) Box(Modifier.weight(empty))
                        if (d.late > 0) Box(Modifier.fillMaxWidth().weight(d.late.toFloat() / top, fill = true).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(Brand.Crimson))
                        if (d.onTime > 0) {
                            val shape = if (d.late > 0) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                            Box(Modifier.fillMaxWidth().weight(d.onTime.toFloat() / top, fill = true).clip(shape).background(if (on) Brand.Crimson.copy(alpha = .35f).compositeOver(Brand.Fill) else Brand.Fill))
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 30.dp)) {
        Text(if (gap > 0) "" else ParentMessages.prettyDate(days.first().date), fontSize = 11.sp, color = Ws.Soft, modifier = Modifier.weight(1f))
        Text("Busiest day: $busiest", fontSize = 11.sp, color = Ws.Soft)
        Text(ParentMessages.prettyDate(days.last().date), fontSize = 11.sp, color = Ws.Soft, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
    }
    Row(Modifier.padding(start = 30.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Brand.Fill)); Text("On time", fontSize = 12.sp, color = Ws.Ink)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Brand.Crimson)); Text("Late", fontSize = 12.sp, color = Ws.Ink)
        }
        Text("Point at a bar to see that day", fontSize = 11.sp, color = Ws.Soft)
    }
}

private fun pct(n: Int, of: Int): String = if (of <= 0) "0%" else "${(n * 100.0 / of).let { kotlin.math.round(it).toInt() }}%"
