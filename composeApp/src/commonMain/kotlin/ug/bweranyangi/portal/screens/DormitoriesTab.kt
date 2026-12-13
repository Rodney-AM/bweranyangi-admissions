package ug.bweranyangi.portal.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ug.bweranyangi.portal.AppSignals
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Notice
import ug.bweranyangi.portal.OnAppRefresh
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.portal.PrintPreview
import ug.bweranyangi.portal.SerifFont
import ug.bweranyangi.portal.friendlyError
import ug.bweranyangi.portal.staff.ActionButton
import ug.bweranyangi.portal.staff.ActionStyle
import ug.bweranyangi.portal.staff.Chip
import ug.bweranyangi.portal.staff.InfoStrip
import ug.bweranyangi.portal.staff.PageHeader
import ug.bweranyangi.portal.staff.SectionCard
import ug.bweranyangi.portal.staff.Stat
import ug.bweranyangi.portal.staff.StatStrip
import ug.bweranyangi.portal.staff.Ws
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.DormHouse
import ug.bweranyangi.shared.model.DormRoom
import ug.bweranyangi.shared.model.Dormitories
import ug.bweranyangi.shared.model.DormitoriesView
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.HouseOccupancy
import ug.bweranyangi.shared.model.ListColumn
import ug.bweranyangi.shared.model.ListFormat
import ug.bweranyangi.shared.model.ListGrouping
import ug.bweranyangi.shared.model.ListOptions

/**
 * Dormitories: every house with its rooms and beds, how many beds continuing students use, how many newly
 * admitted learners are placed and how many beds are free. Learners still without a bed can be placed in one
 * click, and house lists, room lists and the "without a bed" list print straight from here.
 * The Director of Studies edits houses, rooms, beds and the beds taken each term.
 */
@Composable
fun DormitoriesTab(platform: PortalPlatform, sessionToken: String, compact: Boolean, isAdmin: Boolean) {
    val api = remember(sessionToken) { BwerasApi(platform.apiBaseUrl, sessionToken) }
    DisposableEffect(api) { onDispose { api.close() } }
    var refresh by remember { mutableIntStateOf(0) }
    var view by remember { mutableStateOf<DormitoriesView?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    OnAppRefresh { refresh++ }

    LaunchedEffect(refresh) {
        try {
            view = api.dormitories()
            error = null
        } catch (e: Throwable) {
            error = friendlyError(e, "Could not load the houses")
        }
    }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        message = null
        scope.launch {
            try {
                block()
            } catch (e: Throwable) {
                error = friendlyError(e)
            } finally {
                busy = false
            }
        }
    }

    // House lists, room lists and the "without a bed" list: the office app shows its own print preview
    fun printList(options: ListOptions) = run {
        val link = api.printLink()
        if (platform.isDesktopApp) {
            val pdf = api.download(api.listUrl(link, options, ListFormat.Pdf))
            val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
            if (pages.isNullOrEmpty()) platform.openInNewTab(api.listUrl(link, options, ListFormat.Print))
            else AppSignals.printPreview = PrintPreview(
                title = options.title.ifBlank { options.grouping.label },
                fileName = listFileName(options, ListFormat.Pdf, platform),
                pdf = pdf,
                pages = pages,
            )
        } else {
            platform.openInNewTab(api.listUrl(link, options, ListFormat.Print))
        }
    }
    val listColumns = listOf(ListColumn.Number, ListColumn.AdmissionNo, ListColumn.Name, ListColumn.Class, ListColumn.House, ListColumn.Room, ListColumn.Phone)

    val v = view
    val report = v?.report
    PageHeader(
        "Admissions", "Dormitories",
        "Beds in every house and room. Newly admitted learners get a free bed automatically; the rest wait on the \"without a bed\" list.",
        compact,
    ) {
        ActionButton("Refresh", Icons.Outlined.Refresh, enabled = !busy) { refresh++ }
        if (isAdmin && v != null && !editing && !adding) {
            ActionButton("Add a house", Icons.Outlined.Add, ActionStyle.Primary, enabled = !busy) { adding = true }
            ActionButton("Edit houses and beds", Icons.Outlined.Create, enabled = !busy) { editing = true }
        }
    }
    error?.let { Notice(it, Brand.ErrBg, Brand.Err) }
    message?.let { Notice(it, Brand.OkBg, Brand.Ok) }
    if (v == null || report == null) {
        if (error == null) Text("Loading the houses…", color = Brand.Muted, fontSize = 14.sp)
        return
    }

    if (adding) {
        AddHouseForm(v.houses, v.takenCounted, busy, compact, onCancel = { adding = false }) { house ->
            run {
                view = api.saveDormitories(v.houses + house)
                adding = false
                message = "${house.name} added with ${house.rooms.size} room${if (house.rooms.size == 1) "" else "s"} and ${house.beds} beds. " +
                    if ((view?.report?.withoutBed ?: 0) > 0) "Use \"Place them now\" to give its beds to learners still without one." else ""
            }
        }
        return
    }

    if (editing) {
        DormitoryEditor(v.houses, v.takenCounted, busy, compact, onCancel = { editing = false }) { houses ->
            run {
                view = api.saveDormitories(houses)
                editing = false
                message = "Houses and beds saved."
            }
        }
        return
    }

    StatStrip(
        listOf(
            Stat(report.beds.fmt(), "Beds in ${report.houses.size} houses"),
            Stat(report.taken.fmt(), "Used by continuing students"),
            Stat(report.placed.fmt(), "New learners placed"),
            Stat(report.free.fmt(), "Beds free"),
            Stat(report.withoutBed.fmt(), "Without a bed", alert = report.withoutBed > 0),
        ),
        compact,
    )

    if (report.withoutBed > 0) {
        val why = if (report.inUnknownHouse > 0) " ${report.inUnknownHouse} of them are in a house or room that no longer exists." else ""
        InfoStrip(
            "${report.withoutBed} admitted learner(s) without a bed.$why " +
                (if (report.free > 0) "Place them now to give each the emptiest free bed in a house that takes her class." else "Every bed is full: add beds or lower the beds used by continuing students."),
            Brand.Crimson50, Brand.Crimson,
        ) {
            if (report.free > 0) ActionButton("Place them now", Icons.Outlined.Check, ActionStyle.Primary, enabled = !busy) {
                run {
                    api.allocateBeds()
                    view = api.dormitories()
                    val left = view?.report?.withoutBed ?: 0
                    message = if (left == 0) "Every admitted learner now has a bed." else "Placed as many as the free beds allow; $left still without a bed."
                }
            }
            ActionButton("Print the list", Icons.Outlined.List, enabled = !busy) {
                printList(ListOptions(grouping = ListGrouping.None, withoutBedOnly = true, columns = listColumns - ListColumn.House - ListColumn.Room, title = "Learners without a bed"))
            }
        }
    }

    SectionCard(
        "Lists for the matrons",
        "One page per house or per room, with every newly admitted learner. Choose more columns or Word and Excel in Admissions, Lists & printing.",
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton("House lists", Icons.Outlined.List, enabled = !busy) {
                printList(ListOptions(grouping = ListGrouping.House, columns = listColumns - ListColumn.House, title = "House allocation"))
            }
            ActionButton("Room lists", Icons.Outlined.List, enabled = !busy) {
                printList(ListOptions(grouping = ListGrouping.Room, columns = listColumns - ListColumn.House - ListColumn.Room, title = "Room allocation"))
            }
            ActionButton("Learners without a bed", Icons.Outlined.List, enabled = !busy) {
                printList(ListOptions(grouping = ListGrouping.None, withoutBedOnly = true, columns = listColumns - ListColumn.House - ListColumn.Room, title = "Learners without a bed"))
            }
        }
    }

    HouseGrid(report.houses, compact, open) { open = if (open == it) null else it }
}

private fun Int.fmt(): String = toString().reversed().chunked(3).joinToString(",").reversed()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HouseGrid(houses: List<HouseOccupancy>, compact: Boolean, open: String?, onToggle: (String) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val perRow = when {
        compact || maxWidth < 620.dp -> 1
        maxWidth < 980.dp -> 2
        maxWidth < 1320.dp -> 3
        else -> 4
    }
    val gap = 12.dp
    val cardWidth = (maxWidth - gap * (perRow - 1)) / perRow
    FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
        houses.forEach { h -> HouseCard(h, open == h.name, Modifier.width(cardWidth)) { onToggle(h.name) } }
    }
}

/** One house: a bar of beds (continuing students, new learners, free), its rooms, and per class when opened */
@Composable
private fun HouseCard(h: HouseOccupancy, expanded: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val full = h.free == 0
    Column(
        modifier.clip(RoundedCornerShape(Ws.Radius)).background(Brand.Surface)
            .border(1.dp, if (full) Brand.Crimson.copy(alpha = .45f) else Ws.Line, RoundedCornerShape(Ws.Radius))
            .clickable(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(h.name, color = Ws.Ink, fontFamily = SerifFont, fontSize = 19.sp)
                Text(
                    listOfNotNull(h.abbreviation.takeIf { it.isNotBlank() }, "${h.rooms.size} rooms", "${h.beds} beds",
                        h.classes.takeIf { it.isNotEmpty() }?.joinToString("/", postfix = " only")).joinToString(", "),
                    color = Ws.Soft, fontSize = 12.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(h.free.toString(), color = if (full) Brand.Crimson else Brand.Ok, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(if (h.free == 1) "bed free" else "beds free", color = Ws.Soft, fontSize = 11.sp)
            }
        }
        BedBar(h.beds, h.takenBeds, h.placed)
        Text(
            "${h.takenBeds} continuing, ${h.placed} new" + if (h.byClass.isNotEmpty() && !expanded) ": " + h.byClass.entries.sortedBy { it.key }.joinToString(", ") { "${it.key} ${it.value}" } else "",
            color = Ws.Soft, fontSize = 12.sp,
        )
        if (expanded) {
            h.rooms.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Room ${r.label}", color = Ws.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(78.dp))
                    Box(Modifier.weight(1f)) { BedBar(r.beds, r.takenBeds, r.placed, thin = true) }
                    Text("${r.free} of ${r.beds} free", color = if (r.free == 0) Brand.Crimson else Ws.Soft, fontSize = 12.sp)
                }
            }
            if (h.byClass.isNotEmpty()) {
                Text("New learners: " + h.byClass.entries.sortedBy { it.key }.joinToString(", ") { "${it.key} ${it.value}" }, color = Ws.Ink, fontSize = 12.sp)
            }
        }
    }
}

/** Beds as one bar: continuing students (dark), newly admitted (wine), free (light) */
@Composable
private fun BedBar(beds: Int, taken: Int, placed: Int, thin: Boolean = false) {
    val total = beds.coerceAtLeast(1).toFloat()
    val t = taken.coerceIn(0, beds) / total
    val p = placed.coerceIn(0, beds - taken.coerceIn(0, beds)) / total
    Row(Modifier.fillMaxWidth().height(if (thin) 8.dp else 12.dp).clip(RoundedCornerShape(50)).background(Brand.Navy100)) {
        if (t > 0f) Box(Modifier.weight(t).height(if (thin) 8.dp else 12.dp).background(Brand.Fill))
        if (p > 0f) Box(Modifier.weight(p).height(if (thin) 8.dp else 12.dp).background(Brand.Crimson))
        if (1f - t - p > 0.0001f) Box(Modifier.weight(1f - t - p))
    }
}

/**
 * Director of Studies: houses, rooms, triple and double beds, the beds continuing students use this term,
 * and which classes a house takes. Checked by the same rules as the server before saving.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DormitoryEditor(start: List<DormHouse>, takenCounted: Boolean, busy: Boolean, compact: Boolean, onCancel: () -> Unit, onSave: (List<DormHouse>) -> Unit) {
    var houses by remember(start) { mutableStateOf(start) }
    val problems = Dormitories.problems(houses)
    fun update(i: Int, f: (DormHouse) -> DormHouse) { houses = houses.mapIndexed { j, h -> if (j == i) f(h) else h } }

    InfoStrip(
        (if (takenCounted) "Beds used by continuing students are counted from the students register. "
        else "Each term, enter the beds continuing students use in each house; the rest are free for newly admitted learners. ") +
            "A triple bed sleeps 3 and a double bed 2. Leave the classes empty for a house that takes every class.",
        Brand.Gold50, Brand.Navy900,
    )
    val buttons: @Composable () -> Unit = {
        if (problems.isNotEmpty()) Notice(problems.take(6).joinToString("\n"), Brand.ErrBg, Brand.Err)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(if (busy) "Saving…" else "Save houses and beds", Icons.Outlined.Check, ActionStyle.Primary, enabled = !busy && problems.isEmpty()) { onSave(houses) }
            ActionButton("Cancel", enabled = !busy) { onCancel() }
        }
    }
    buttons()
    houses.forEachIndexed { i, h ->
        SectionCard(
            title = h.name.ifBlank { "New house" },
            subtitle = "${h.beds} beds, ${h.bedsForNew} free for new learners",
            action = {
                IconButton(onClick = { houses = houses.filterIndexed { j, _ -> j != i } }, enabled = !busy) {
                    Icon(Icons.Outlined.Delete, "Remove ${h.name}", tint = Brand.Crimson)
                }
            },
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallField("House", h.name, 220) { v -> update(i) { it.copy(name = v.take(40)) } }
                SmallField("Abbreviation", h.abbreviation, 120) { v -> update(i) { it.copy(abbreviation = v.uppercase().take(6)) } }
                if (takenCounted) {
                    Text("${h.takenBeds} beds used by continuing students (from the students register)", color = Ws.Soft, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp))
                } else {
                    SmallField("Beds used by continuing students", if (h.takenBeds == 0) "" else h.takenBeds.toString(), 260, number = true) { v ->
                        update(i) { it.copy(takenBeds = v.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) }
                    }
                }
            }
            Text("Classes (none = every class)", color = Ws.Soft, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EntryClass.entries.forEach { c ->
                    Chip(c.label, c.label in h.classes) {
                        update(i) { it.copy(classes = if (c.label in it.classes) it.classes - c.label else EntryClass.entries.map { e -> e.label }.filter { l -> l in it.classes || l == c.label }) }
                    }
                }
            }
            h.rooms.forEachIndexed { k, r ->
                fun updateRoom(f: (DormRoom) -> DormRoom) = update(i) { it.copy(rooms = it.rooms.mapIndexed { j, x -> if (j == k) f(x) else x }) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallField("Room", r.label, 90) { v -> updateRoom { it.copy(label = v.take(12)) } }
                    SmallField("Triple beds", r.tripleBeds.toString(), 110, number = true) { v -> updateRoom { it.copy(tripleBeds = v.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) } }
                    SmallField("Double beds", r.doubleBeds.toString(), 110, number = true) { v -> updateRoom { it.copy(doubleBeds = v.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) } }
                    Text("${r.beds} learners", color = Ws.Ink, fontSize = 13.sp, modifier = Modifier.width(if (compact) 70.dp else 96.dp))
                    IconButton(onClick = { update(i) { it.copy(rooms = it.rooms.filterIndexed { j, _ -> j != k }) } }, enabled = !busy) {
                        Icon(Icons.Outlined.Close, "Remove room ${r.label}", tint = Brand.Muted)
                    }
                }
            }
            ActionButton("Add a room", Icons.Outlined.Add, enabled = !busy) {
                val next = ('A'..'Z').map { it.toString() }.firstOrNull { l -> h.rooms.none { it.label == l } } ?: "${h.rooms.size + 1}"
                update(i) { it.copy(rooms = it.rooms + DormRoom(next)) }
            }
        }
    }
    ActionButton("Add a house", Icons.Outlined.Add, enabled = !busy) { houses = houses + DormHouse("", rooms = listOf(DormRoom("A"))) }
    buttons()
}

/**
 * A new house (for example a new block): its name and abbreviation, the classes it takes, and each room with its
 * triple and double beds. The room and house capacity add up as the beds are entered.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddHouseForm(existing: List<DormHouse>, takenCounted: Boolean, busy: Boolean, compact: Boolean, onCancel: () -> Unit, onSave: (DormHouse) -> Unit) {
    var house by remember { mutableStateOf(DormHouse("", rooms = listOf(DormRoom("A"), DormRoom("B")))) }
    // Checked with the other houses, so a name or abbreviation already in use is caught
    val problems = Dormitories.problems(existing + house).filter { p -> existing.none { p.startsWith(it.name + ":") } }
    fun updateRoom(k: Int, f: (DormRoom) -> DormRoom) { house = house.copy(rooms = house.rooms.mapIndexed { j, x -> if (j == k) f(x) else x }) }

    SectionCard(
        "Add a house",
        "For a new block or dormitory. Enter each room with its triple beds (3 learners each) and double beds (2 each).",
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallField("House name", house.name, 240) { v -> house = house.copy(name = v.take(40)) }
            SmallField("Abbreviation", house.abbreviation, 130) { v -> house = house.copy(abbreviation = v.uppercase().take(6)) }
            if (!takenCounted) {
                SmallField("Beds already used (if any)", if (house.takenBeds == 0) "" else house.takenBeds.toString(), 220, number = true) { v ->
                    house = house.copy(takenBeds = v.filter(Char::isDigit).take(4).toIntOrNull() ?: 0)
                }
            }
        }
        Text("Classes it takes (none = every class)", color = Ws.Soft, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EntryClass.entries.forEach { c ->
                Chip(c.label, c.label in house.classes) {
                    house = house.copy(classes = if (c.label in house.classes) house.classes - c.label else EntryClass.entries.map { it.label }.filter { it in house.classes || it == c.label })
                }
            }
        }
        Text("Rooms", color = Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        house.rooms.forEachIndexed { k, r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallField("Room no.", r.label, 96) { v -> updateRoom(k) { it.copy(label = v.take(12)) } }
                SmallField("Triple beds", if (r.tripleBeds == 0) "" else r.tripleBeds.toString(), 116, number = true) { v -> updateRoom(k) { it.copy(tripleBeds = v.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) } }
                SmallField("Double beds", if (r.doubleBeds == 0) "" else r.doubleBeds.toString(), 116, number = true) { v -> updateRoom(k) { it.copy(doubleBeds = v.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) } }
                Text("Capacity ${r.beds}", color = Ws.Ink, fontSize = 13.sp, modifier = Modifier.width(if (compact) 80.dp else 100.dp))
                if (house.rooms.size > 1) IconButton(onClick = { house = house.copy(rooms = house.rooms.filterIndexed { j, _ -> j != k }) }, enabled = !busy) {
                    Icon(Icons.Outlined.Close, "Remove room ${r.label}", tint = Brand.Muted)
                }
            }
        }
        ActionButton("Add a room", Icons.Outlined.Add, enabled = !busy) {
            val next = ('A'..'Z').map { it.toString() }.firstOrNull { l -> house.rooms.none { it.label == l } } ?: "${house.rooms.size + 1}"
            house = house.copy(rooms = house.rooms + DormRoom(next))
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Navy50).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Total capacity", color = Ws.Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                "${house.beds} learners in ${house.rooms.size} room${if (house.rooms.size == 1) "" else "s"} " +
                    "(${house.rooms.sumOf { it.tripleBeds }} triple, ${house.rooms.sumOf { it.doubleBeds }} double beds)",
                color = Ws.Ink, fontSize = 14.sp,
            )
        }
        if (problems.isNotEmpty() && house.name.isNotBlank()) Notice(problems.take(5).joinToString("\n"), Brand.ErrBg, Brand.Err)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(if (busy) "Saving…" else "Add the house", Icons.Outlined.Check, ActionStyle.Primary, enabled = !busy && problems.isEmpty() && house.name.isNotBlank()) {
                onSave(house.copy(name = house.name.trim(), abbreviation = house.abbreviation.trim()))
            }
            ActionButton("Cancel", enabled = !busy) { onCancel() }
        }
    }
}

@Composable
private fun SmallField(label: String, value: String, width: Int, number: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        label = { Text(label, fontSize = 12.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
        modifier = Modifier.width(width.dp),
    )
}
