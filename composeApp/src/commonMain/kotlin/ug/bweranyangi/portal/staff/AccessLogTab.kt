package ug.bweranyangi.portal.staff

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.FormField
import ug.bweranyangi.portal.Pill
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.STAFF_IDLE_MINUTES
import ug.bweranyangi.shared.account.SignInEvent
import ug.bweranyangi.shared.account.AccessArea
import ug.bweranyangi.shared.account.AccessEvent

private enum class Period(val label: String, val days: Int?) {
    Today("Today", 0), Week("Last 7 days", 6), Month("Last 30 days", 29), All("All (3 months)", null),
}

/** School time (East Africa Time, UTC+3) from an ISO instant: date "2026-10-31" and time "09:05" */
private fun eat(iso: String): Pair<String, String> {
    if (iso.length < 16) return iso.take(10) to ""
    var y = iso.substring(0, 4).toIntOrNull() ?: return iso.take(10) to ""
    var m = iso.substring(5, 7).toIntOrNull() ?: return iso.take(10) to ""
    var d = iso.substring(8, 10).toIntOrNull() ?: return iso.take(10) to ""
    var h = (iso.substring(11, 13).toIntOrNull() ?: 0) + 3
    val min = iso.substring(14, 16)
    if (h >= 24) {
        h -= 24
        d++
        val inMonth = when (m) {
            2 -> if ((y % 4 == 0 && y % 100 != 0) || y % 400 == 0) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        if (d > inMonth) { d = 1; m++; if (m > 12) { m = 1; y++ } }
    }
    return isoDate(y, m, d) to "${h.toString().padStart(2, '0')}:$min"
}

private enum class LogView(val label: String) { Pages("Pages opened"), SignIns("Sign-ins") }

/** Kinds of account, for the "Who" filter */
private enum class Who(val label: String, val roles: Set<Role>) {
    AdmissionsStaff("Admissions officers", setOf(Role.Admissions)),
    WebsiteStaff("Website managers", setOf(Role.WebsiteManager)),
    Admin("Director of Studies", setOf(Role.Admin)),
}

/**
 * Access log (Director of Studies / Admin): which sections each person opened, with blocked attempts,
 * plus the sign-in history. Categorised, filterable and searchable.
 */
@Composable
fun AccessLogTab(ctx: StaffCtx) {
    var view by remember { mutableStateOf(LogView.Pages) }
    var who by remember { mutableStateOf<Who?>(null) }
    var area by remember { mutableStateOf<AccessArea?>(null) }
    var blockedOnly by remember { mutableStateOf(false) }
    var failedOnly by remember { mutableStateOf(false) }
    var period by remember { mutableStateOf(Period.Week) }
    var search by remember { mutableStateOf("") }
    var shownCount by remember { mutableIntStateOf(100) }
    val pages = load(ctx) { ctx.api.accessLog() }
    val signIns = load(ctx) { ctx.api.signInLog() }

    val today = todayIso(ctx)
    val fromDate = period.days?.let { datePlusDays(ctx, -it) }
    fun inPeriod(at: String) = fromDate == null || eat(at).first >= fromDate
    val q = search.trim().lowercase()

    // ---- summary
    val pagesToday = pages.value.orEmpty().filter { eat(it.at).first == today }
    val signInsToday = signIns.value.orEmpty().filter { eat(it.at).first == today }
    val blockedToday = pagesToday.count { !it.allowed }
    val failedToday = signInsToday.count { !it.success }
    TileGrid(
        listOf(
            Tile(pagesToday.size.toString(), "Pages opened today") { view = LogView.Pages; period = Period.Today },
            Tile(pagesToday.count { it.area.restricted && it.allowed }.toString(), "Staff areas opened today") { view = LogView.Pages; period = Period.Today },
            Tile(blockedToday.toString(), "Blocked attempts today", alert = blockedToday > 0) { view = LogView.Pages; blockedOnly = true; period = Period.Today },
            Tile(failedToday.toString(), "Failed sign-ins today", alert = failedToday >= 5) { view = LogView.SignIns; failedOnly = true; period = Period.Today },
        ),
        ctx.compact,
    )
    if (blockedToday > 0) ErrorNotice("$blockedToday attempt(s) today to open a section the account is not allowed to use. See \"Blocked attempts\".")

    // ---- filters
    Card {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LogView.entries.forEach { v -> Chip(v.label, view == v) { view = v; shownCount = 100 } }
        }
        FormField("Search name, username, device or IP address", search, { search = it; shownCount = 100 }, null, required = false)
        FilterRow("Who") {
            Chip("Everyone", who == null) { who = null }
            Who.entries.forEach { w -> Chip(w.label, who == w) { who = w; shownCount = 100 } }
        }
        if (view == LogView.Pages) {
            FilterRow("Page opened") {
                Chip("All pages", area == null && !blockedOnly) { area = null; blockedOnly = false }
                Chip("Blocked attempts", blockedOnly) { blockedOnly = !blockedOnly }
                AccessArea.entries.forEach { a -> Chip(a.label, area == a) { area = if (area == a) null else a; shownCount = 100 } }
            }
        } else {
            FilterRow("Result") {
                Chip("All sign-ins", !failedOnly) { failedOnly = false }
                Chip("Failed attempts", failedOnly) { failedOnly = true }
            }
        }
        FilterRow("When") {
            Period.entries.forEach { p -> Chip(p.label, period == p) { period = p; shownCount = 100 } }
        }
        MetaLine("Times are East Africa Time. History is kept for three months. Staff are signed out after $STAFF_IDLE_MINUTES minutes without activity.")
    }

    // ---- results grouped by day
    when (view) {
        LogView.Pages -> Loading(pages) { all ->
            val results = all.filter { e ->
                inPeriod(e.at) &&
                    (who == null || e.role in who!!.roles) &&
                    (area == null || e.area == area) &&
                    (!blockedOnly || !e.allowed) &&
                    (q.isEmpty() || listOfNotNull(e.fullName, e.username, e.device, e.ip, e.area.label).any { it.lowercase().contains(q) })
            }
            DayGroups(results.size, if (blockedOnly) "blocked attempt" else "page opened", "pages opened", results.take(shownCount), { it.at }, { it.id }, today) { e -> PageRow(e) }
            if (results.size > shownCount) SecondaryButton("Show more (${results.size - shownCount} left)") { shownCount += 100 }
        }
        LogView.SignIns -> Loading(signIns) { all ->
            val results = all.filter { e ->
                inPeriod(e.at) &&
                    (who == null || e.role in who!!.roles) &&
                    (!failedOnly || !e.success) &&
                    (q.isEmpty() || listOfNotNull(e.fullName, e.username, e.device, e.ip, e.reason).any { it.lowercase().contains(q) })
            }
            DayGroups(results.size, if (failedOnly) "failed sign-in" else "sign-in", if (failedOnly) "failed sign-ins" else "sign-ins", results.take(shownCount), { it.at }, { it.id }, today) { e -> LogRow(e) }
            if (results.size > shownCount) SecondaryButton("Show more (${results.size - shownCount} left)") { shownCount += 100 }
        }
    }
}

@Composable
private fun <T> DayGroups(
    total: Int,
    one: String,
    many: String,
    items: List<T>,
    at: (T) -> String,
    id: (T) -> String,
    today: String,
    row: @Composable (T) -> Unit,
) {
    Card {
        SectionTitle("$total ${if (total == 1) one else many}")
        if (items.isEmpty()) EmptyNote("Nothing matches these filters.")
        items.groupBy { eat(at(it)).first }.forEach { (day, events) ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).background(Brand.Navy50).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (day == today) "Today" else prettyDate(day), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Brand.Navy900, modifier = Modifier.weight(1f))
                Text("${events.size}", fontSize = 13.sp, color = Brand.Muted)
            }
            events.forEachIndexed { i, e ->
                key(id(e)) {
                    if (i > 0) HorizontalDivider(color = Brand.Navy100)
                    row(e)
                }
            }
        }
    }
}

@Composable
private fun PageRow(e: AccessEvent) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(eat(e.at).second, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Brand.Navy900)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(e.fullName ?: e.username, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Brand.Navy900)
            MetaLine(listOfNotNull(e.username.takeIf { e.fullName != null }, e.role?.label).joinToString(" • "))
            MetaLine(listOfNotNull(e.device, e.ip).joinToString(" • "))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                !e.allowed -> Pill("Blocked: ${e.area.label}", Brand.ErrBg, Brand.Err)
                e.area.restricted -> Pill(e.area.label, Brand.Gold50, Brand.Navy900)
                else -> Pill(e.area.label, Brand.Navy50, Brand.Navy900)
            }
        }
    }
}

@Composable
private fun FilterRow(label: String, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Brand.Muted, letterSpacing = 1.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
    }
}

@Composable
private fun LogRow(e: SignInEvent) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(eat(e.at).second, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Brand.Navy900, modifier = Modifier.padding(end = 2.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(e.fullName ?: e.username, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Brand.Navy900)
            MetaLine(listOfNotNull(e.username.takeIf { e.fullName != null }, e.role?.label).joinToString(" • "))
            MetaLine(listOfNotNull(e.device, e.ip).joinToString(" • "))
        }
        if (e.success) Pill("Signed in", Brand.OkBg, Brand.Ok) else Pill(e.reason ?: "Failed", Brand.ErrBg, Brand.Err)
    }
}
