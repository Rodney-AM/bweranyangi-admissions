package ug.bweranyangi.portal.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ug.bweranyangi.portal.AppSignals
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.DocumentViewer
import ug.bweranyangi.portal.FieldPair
import ug.bweranyangi.portal.FormField
import ug.bweranyangi.portal.Pill
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.portal.PrintPreview
import ug.bweranyangi.portal.SelectField
import ug.bweranyangi.portal.formatUgx
import ug.bweranyangi.portal.friendlyError
import ug.bweranyangi.portal.staff.ActionButton
import ug.bweranyangi.portal.staff.ActionStyle
import ug.bweranyangi.portal.staff.Chip
import ug.bweranyangi.portal.staff.InfoStrip
import ug.bweranyangi.portal.staff.SectionCard
import ug.bweranyangi.portal.staff.Ws
import ug.bweranyangi.shared.api.ApplicantGroup
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.AdmissionsReport
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.CountRow
import ug.bweranyangi.shared.model.DuplicateHint
import ug.bweranyangi.shared.model.GroupAudience
import ug.bweranyangi.shared.model.GroupMessageLog
import ug.bweranyangi.shared.model.GroupMessagePreview
import ug.bweranyangi.shared.model.GroupMessageRequest
import ug.bweranyangi.shared.model.InterviewKind
import ug.bweranyangi.shared.model.InterviewOutcome
import ug.bweranyangi.shared.model.InterviewRequest
import ug.bweranyangi.shared.model.InterviewResultRequest
import ug.bweranyangi.shared.model.ListColumn
import ug.bweranyangi.shared.model.ListFormat
import ug.bweranyangi.shared.model.ListGrouping
import ug.bweranyangi.shared.model.ListOnly
import ug.bweranyangi.shared.model.ListOptions
import ug.bweranyangi.shared.model.ListSort
import ug.bweranyangi.shared.model.NoticeKind
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.ReleaseOverdueRequest
import ug.bweranyangi.shared.model.ReleaseReason
import ug.bweranyangi.shared.model.ReleaseRequest
import ug.bweranyangi.shared.model.Sms
import ug.bweranyangi.shared.model.WaitingListView

// ============================================================================
// Admissions dashboard: what happens after the decision. Sorting, possible
// duplicates, interviews, releasing places and the waiting list, reporting day,
// messages to a group and the admissions report.
// ============================================================================

/** How the applicant list is ordered */
enum class ApplicantSort(val label: String) {
    Results("Best results"),
    Name("Name A-Z"),
    Newest("Newest"),
    Oldest("Oldest"),
}

fun sortApplicants(list: List<Application>, sort: ApplicantSort, waitingOrder: List<String> = emptyList()): List<Application> = when (sort) {
    ApplicantSort.Results -> list.sortedWith(compareBy<Application> { it.score ?: 99 }.thenBy { it.createdAt })
    ApplicantSort.Name -> list.sortedWith(compareBy<Application> { it.learner.fullName.trim().lowercase() }.thenBy { it.createdAt })
    ApplicantSort.Newest -> list.sortedByDescending { it.createdAt }
    ApplicantSort.Oldest -> list.sortedBy { it.createdAt }
}.let { sorted ->
    // On the waiting list, "Best results" means the order places are offered in
    if (sort == ApplicantSort.Results && waitingOrder.isNotEmpty() && sorted.all { it.status == ApplicationStatus.Waitlisted }) {
        sorted.sortedBy { waitingOrder.indexOf(it.id).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    } else sorted
}

@Composable
fun SortChips(sort: ApplicantSort, onSort: (ApplicantSort) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Sort", color = Ws.Soft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        ApplicantSort.entries.forEach { s ->
            Text(
                s.label,
                color = if (s == sort) Color.White else Brand.Navy900,
                fontSize = 12.sp, fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (s == sort) Brand.Fill else Brand.Navy50)
                    .clickable { onSort(s) }.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- in the applicant's record

/** "This application looks like …" with the other application and why */
@Composable
fun DuplicateWarning(hints: List<DuplicateHint>) {
    if (hints.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Gold50).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Possible duplicate", color = Brand.Navy900, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        hints.forEach { h ->
            Text("${h.otherName} (${h.otherClass}, ref ${h.otherId}): ${h.reason.replaceFirstChar { it.lowercase() }}", color = Brand.Navy900, fontSize = 12.sp)
        }
        Text("Check both before deciding. Search for the reference to open the other application.", color = Ws.Soft, fontSize = 12.sp)
    }
}

/** Interview or placement test: set it (the parent is told), then record the result */
@Composable
fun InterviewSection(app: Application, busy: Boolean, today: String, defaultPlace: String, defaultNote: String, onSchedule: (InterviewRequest) -> Unit, onResult: (InterviewResultRequest) -> Unit) {
    val i = app.interview
    val undecided = app.status == ApplicationStatus.Submitted || app.status == ApplicationStatus.UnderReview || app.status == ApplicationStatus.Waitlisted
    if (i == null && !undecided) return
    var editing by remember(app.id, i?.scheduledAt) { mutableStateOf(false) }
    var kind by remember(app.id) { mutableStateOf(InterviewKind.Interview) }
    var date by remember(app.id) { mutableStateOf(addDays(today, 7)) }
    var time by remember(app.id) { mutableStateOf("9:00 am") }
    var place by remember(app.id) { mutableStateOf(defaultPlace) }
    var note by remember(app.id) { mutableStateOf(defaultNote) }
    var tell by remember(app.id) { mutableStateOf(true) }
    var recording by remember(app.id, i?.recordedAt) { mutableStateOf(false) }
    var outcome by remember(app.id) { mutableStateOf(InterviewOutcome.Passed) }
    var score by remember(app.id) { mutableStateOf("") }
    var remarks by remember(app.id) { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Interview or test", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (i != null && !editing) {
            Text(
                "${i.kind.label} on ${ParentMessages.prettyDate(i.date)} at ${i.time}, ${i.place}. Set by ${i.scheduledBy}." +
                    if (app.notices.any { it.kind == NoticeKind.Interview && it.delivered }) " The parent was told." else "",
                color = Brand.Navy900, fontSize = 13.sp,
            )
            if (i.outcome != null) {
                Text(
                    "Result: ${i.outcome!!.label}" + (i.score?.let { ", $it" } ?: "") + (i.remarks?.let { ". $it" } ?: "") + (i.recordedBy?.let { " (${it})" } ?: ""),
                    color = if (i.outcome == InterviewOutcome.Passed) Brand.Ok else Brand.Err, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            if (!recording) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(shape = Ws.Btn, onClick = { recording = true }, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White)) {
                        Text(if (i.outcome == null) "Record the result" else "Change the result")
                    }
                    if (undecided) TextButton(onClick = { editing = true }, enabled = !busy) { Text("Change the date", color = Brand.Navy900) }
                }
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InterviewOutcome.entries.forEach { o -> Chip(o.label, o == outcome) { outcome = o } }
                }
                FieldPair(false, { m -> FormField("Marks or score", score, { score = it.take(20) }, null, m, required = false, placeholder = "e.g. 68%") }, { m -> FormField("Remarks", remarks, { remarks = it.take(300) }, null, m, required = false) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(shape = Ws.Btn, onClick = { onResult(InterviewResultRequest(outcome, score, remarks)); recording = false }, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White)) { Text("Save the result") }
                    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { recording = false }) { Text("Cancel", color = Brand.Navy900) }
                }
            }
        } else if (!editing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { editing = true }, enabled = !busy) { Text("Set an interview or test", color = Brand.Navy900) }
                if (app.entryClass.isTransfer) Text("Usual for transfers", color = Ws.Soft, fontSize = 12.sp)
            }
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InterviewKind.entries.forEach { k -> Chip(k.label, k == kind) { kind = k } }
            }
            FieldPair(false, { m -> FormField("Date", date, { date = it.take(10) }, null, m, placeholder = "YYYY-MM-DD") }, { m -> FormField("Time", time, { time = it.take(30) }, null, m) })
            FormField("Place", place, { place = it.take(80) }, null)
            FormField("What to bring / note for the parent", note, { note = it.take(240) }, null, required = false, singleLine = false)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(tell, { tell = it })
                Text("Tell the parent by SMS and email", color = Brand.Navy900, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    shape = Ws.Btn, enabled = !busy && date.length == 10 && time.isNotBlank() && place.isNotBlank(),
                    onClick = { onSchedule(InterviewRequest(kind, date.trim(), time.trim(), place.trim(), note.trim(), tell)); editing = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
                ) { Text(if (tell) "Save and tell the parent" else "Save") }
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { editing = false }) { Text("Cancel", color = Brand.Navy900) }
            }
        }
    }
}

/** Release an admitted learner's place (fee not paid, parent withdrew); optionally offer it to the waiting list */
@Composable
fun ReleasePlaceButton(app: Application, busy: Boolean, today: String, onRelease: (ReleaseRequest) -> Unit) {
    if (app.status != ApplicationStatus.Admitted || app.placeConfirmed) return
    var open by remember(app.id) { mutableStateOf(false) }
    val overdue = (app.commitmentFee?.dueDate ?: "9999") < today
    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { open = true }, enabled = !busy) {
        Text(if (overdue) "Release the place (fee overdue)" else "Release the place", color = Brand.Err)
    }
    if (open) {
        var reason by remember { mutableStateOf(if (overdue) ReleaseReason.FeeNotPaid else ReleaseReason.Withdrawn) }
        var note by remember { mutableStateOf("") }
        var tell by remember { mutableStateOf(true) }
        var offer by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Release the place of ${app.learner.fullName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Her ${app.entryClass.label} place, stream and bed are freed. Her admission number ${app.admissionNumber ?: ""} is not given to anyone else.", fontSize = 13.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReleaseReason.entries.forEach { r -> Chip(r.label.substringBefore(" by").replace("Commitment fee not paid", "Fee not paid"), r == reason) { reason = r } }
                    }
                    FormField("Note (optional)", note, { note = it.take(200) }, null, required = false)
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(tell, { tell = it }); Text("Tell the parent by SMS and email", fontSize = 13.sp) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(offer, { offer = it }); Text("Offer the place to the next learner on the waiting list", fontSize = 13.sp) }
                }
            },
            confirmButton = {
                Button(onClick = { open = false; onRelease(ReleaseRequest(reason, note.ifBlank { null }, tell, offer)) }, colors = ButtonDefaults.buttonColors(containerColor = Brand.ErrFill, contentColor = Color.White)) { Text("Release the place") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}

/** Reporting day: arrived or not (only once the place is confirmed) */
@Composable
fun ReportedRow(app: Application, busy: Boolean, onReported: (Boolean) -> Unit) {
    if (!app.placeConfirmed) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (app.reportedAt != null) {
            Pill("Reported " + app.reportedAt!!.take(10).let(ParentMessages::prettyDate), Brand.OkBg, Brand.Ok)
            app.reportedBy?.let { Text("ticked by $it", color = Ws.Soft, fontSize = 12.sp) }
            TextButton(onClick = { onReported(false) }, enabled = !busy) { Text("Undo", color = Brand.Err) }
        } else {
            Button(shape = Ws.Btn, onClick = { onReported(true) }, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White)) { Text("Mark as reported") }
            Text("On reporting day, when she arrives", color = Ws.Soft, fontSize = 12.sp)
        }
    }
}

/** Released places, reminders, interview invitations and messages to a group, as sent to the parent */
@Composable
fun OtherMessages(app: Application) {
    val kinds = setOf(NoticeKind.FeeReminder, NoticeKind.Confirmed, NoticeKind.PlaceReleased, NoticeKind.Interview, NoticeKind.Group)
    val list = app.notices.filter { it.kind in kinds }
    app.released?.let { r ->
        Text("Place released ${r.at.take(10).let(ParentMessages::prettyDate)} by ${r.by}: ${r.reason.label}" + (r.note?.let { " ($it)" } ?: ""), color = Brand.Err, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    if (list.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Other messages to the parent", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        list.sortedBy { it.at }.forEach { n ->
            Text(
                "${n.at.take(10).let(ParentMessages::prettyDate)}: ${n.kind.label} by ${n.channel.label}" + (if (n.delivered) "" else " - not delivered" + (n.error?.let { " ($it)" } ?: "")) + if (n.simulated) " (demo)" else "",
                color = if (n.delivered) Brand.Navy900 else Brand.Err, fontSize = 12.sp,
            )
        }
    }
}

// ---------------------------------------------------------------- above the list

/** Waiting list: who is next, free places, and "Offer the next place" */
@Composable
fun WaitingListBanner(api: BwerasApi, group: ApplicantGroup, view: WaitingListView?, apps: List<Application>, onDone: (String) -> Unit, onError: (String) -> Unit) {
    if (view == null || view.order.isEmpty()) return
    val next = apps.firstOrNull { it.id == view.order.first() }
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    val free = view.freePlaces
    InfoStrip(
        "Next in line: ${next?.learner?.fullName ?: view.order.first()}" + (next?.score?.let { " (aggregate $it)" } ?: "") + ". " +
            when {
                free == null -> "No number of places is set for ${view.classLabel}: offer a place whenever one is free."
                free == 0 -> "All ${view.places} places are taken: release an unpaid place first, or increase the places in Settings."
                else -> "$free free place${if (free == 1) "" else "s"} out of ${view.places}."
            },
        Brand.Gold50, Brand.Navy900,
    ) {
        if (free != 0) ActionButton("Offer the next place", Icons.Outlined.Check, ActionStyle.Primary) { confirm = true }
    }
    if (confirm && next != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Admit ${next.learner.fullName} from the waiting list?") },
            text = { Text("She gets an admission number, a stream and a bed, and her parent is told about the commitment fee (as for any admission).", fontSize = 13.sp) },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    scope.launch {
                        try {
                            val r = api.offerNext(group, 1)
                            onDone(if (r.offered.isEmpty()) "Nobody was admitted." else "${next.learner.fullName} admitted from the waiting list.")
                        } catch (e: Throwable) { onError(friendlyError(e)) }
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White)) { Text("Admit her") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

/** Fee overdue / awaiting fee: send reminders now, and (Director of Studies) release all overdue places */
@Composable
fun FeeFollowUpBanner(api: BwerasApi, group: ApplicantGroup, overdue: Int, awaiting: Int, isAdmin: Boolean, onDone: (String) -> Unit, onError: (String) -> Unit) {
    if (awaiting == 0) return
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var tell by remember { mutableStateOf(true) }
    var offer by remember { mutableStateOf(true) }
    InfoStrip(
        "$awaiting admitted, fee not yet received" + (if (overdue > 0) "; $overdue past the deadline." else ".") +
            " Reminders go by SMS a few days before the deadline and on the day (set in Fees & settings).",
        if (overdue > 0) Brand.ErrBg else Brand.Gold50, if (overdue > 0) Brand.Err else Brand.Navy900,
    ) {
        ActionButton("Send due reminders now", null) {
            scope.launch {
                try {
                    val n = api.sendReminders().sent
                    onDone(if (n == 0) "No reminders were due (each parent gets at most two, between 8 am and 7 pm)." else "$n reminder(s) sent.")
                } catch (e: Throwable) { onError(friendlyError(e)) }
            }
        }
        if (isAdmin && overdue > 0) ActionButton("Release $overdue overdue place${if (overdue == 1) "" else "s"}", null, ActionStyle.Accent) { confirm = true }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Release $overdue ${group.entryClass.label} place${if (overdue == 1) "" else "s"}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Every admitted learner whose commitment fee is past the deadline loses her place, stream and bed. Admission numbers are not reused.", fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(tell, { tell = it }); Text("Tell each parent by SMS and email", fontSize = 13.sp) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(offer, { offer = it }); Text("Offer the freed places to the waiting list", fontSize = 13.sp) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    scope.launch {
                        try {
                            val r = api.releaseOverdue(group, ReleaseOverdueRequest(tell, offer))
                            onDone("${r.released.size} place(s) released" + if (r.offered.isNotEmpty()) "; ${r.offered.size} learner(s) admitted from the waiting list." else ".")
                        } catch (e: Throwable) { onError(friendlyError(e)) }
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Brand.ErrFill, contentColor = Color.White)) { Text("Release them") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- reporting day

/** Reporting day checklist: confirmed learners A-Z, tick each as she arrives */
@Composable
fun ReportingDayTab(api: BwerasApi, platform: PortalPlatform, group: ApplicantGroup, apps: List<Application>, reportingDate: String, onChanged: (String) -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var q by remember(group) { mutableStateOf("") }
    var filter by remember(group) { mutableStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }
    val confirmed = apps.filter { it.placeConfirmed }.sortedBy { it.learner.fullName.trim().lowercase() }
    val unpaid = apps.count { it.status == ApplicationStatus.Admitted && !it.placeConfirmed }
    val reported = confirmed.count { it.reportedAt != null }
    val shown = confirmed.filter { a ->
        (filter == 0 || (filter == 1 && a.reportedAt == null) || (filter == 2 && a.reportedAt != null)) &&
            (q.isBlank() || listOfNotNull(a.learner.fullName, a.admissionNumber, a.id, a.house).any { it.contains(q.trim(), ignoreCase = true) })
    }

    fun printRegister(only: ListOnly) = scope.launch {
        try {
            val options = ListOptions(
                grouping = ListGrouping.None, classLabel = group.entryClass.label, only = only, sort = ListSort.Name,
                columns = listOf(ListColumn.Number, ListColumn.AdmissionNo, ListColumn.Name, ListColumn.Class, ListColumn.House, ListColumn.Room, ListColumn.Phone, ListColumn.Reported, ListColumn.Signature),
                title = if (only == ListOnly.NotReported) "Not yet reported" else "Reporting day register",
            )
            val link = api.printLink()
            if (platform.isDesktopApp) {
                val pdf = api.download(api.listUrl(link, options, ListFormat.Pdf))
                val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
                if (pages.isNullOrEmpty()) platform.openInNewTab(api.listUrl(link, options, ListFormat.Print))
                else AppSignals.printPreview = PrintPreview(title = options.title, fileName = listFileName(options, ListFormat.Pdf, platform), pdf = pdf, pages = pages)
            } else {
                platform.openInNewTab(api.listUrl(link, options, ListFormat.Print))
            }
        } catch (e: Throwable) { onError(friendlyError(e)) }
    }

    SectionCard(
        title = "Reporting day, ${group.entryClass.label}",
        subtitle = (if (reportingDate.isNotBlank()) "Reporting on ${ParentMessages.prettyDate(reportingDate)}. " else "No reporting date set yet (Fees & settings). ") +
            "$reported of ${confirmed.size} confirmed learners have reported" + if (unpaid > 0) "; $unpaid admitted learner(s) have not paid the commitment fee." else ".",
        action = {
            ActionButton("Print register", null) { printRegister(ListOnly.Confirmed) }
            if (reported in 1 until confirmed.size) ActionButton("Print who has not reported", null) { printRegister(ListOnly.NotReported) }
        },
    ) {
        LetterCheck(api, onChanged, onError)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                q, { q = it }, singleLine = true, modifier = Modifier.width(320.dp),
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Ws.Soft) },
                placeholder = { Text("Name, admission no. or house", color = Ws.Soft, fontSize = 13.sp) },
                shape = RoundedCornerShape(12.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("All ${confirmed.size}", filter == 0) { filter = 0 }
                Chip("Not yet ${confirmed.size - reported}", filter == 1) { filter = 1 }
                Chip("Reported $reported", filter == 2) { filter = 2 }
            }
        }
        if (confirmed.isEmpty()) {
            Text("No ${group.entryClass.label} places are confirmed yet. Learners appear here once their commitment fee is recorded.", color = Ws.Soft, fontSize = 13.sp)
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, Ws.Line, RoundedCornerShape(10.dp))) {
            shown.forEachIndexed { i, a ->
                if (i > 0) HorizontalDivider(color = Ws.Line)
                Row(Modifier.fillMaxWidth().background(if (a.reportedAt != null) Brand.OkBg else Brand.Surface).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${i + 1}", color = Ws.Soft, fontSize = 12.sp, modifier = Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.learner.fullName, color = Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(a.admissionNumber, a.classAndStream, a.house?.let { "$it, room ${a.room}" }).joinToString(", "), color = Ws.Soft, fontSize = 12.sp, fontFamily = FontFamily.Default)
                    }
                    if (a.reportedAt != null) {
                        Text("Reported", color = Brand.Ok, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        TextButton(onClick = {
                            busy = a.id
                            scope.launch { try { api.markReported(a.id, false); onChanged("${a.learner.fullName}: reporting undone.") } catch (e: Throwable) { onError(friendlyError(e)) } finally { busy = null } }
                        }, enabled = busy == null) { Text("Undo", color = Brand.Err) }
                    } else {
                        Button(shape = Ws.Btn, enabled = busy == null, colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White), onClick = {
                            busy = a.id
                            scope.launch { try { api.markReported(a.id, true); onChanged("${a.learner.fullName} has reported.") } catch (e: Throwable) { onError(friendlyError(e)) } finally { busy = null } }
                        }) { Text(if (busy == a.id) "Saving…" else "Arrived") }
                    }
                }
            }
        }
    }
}

/**
 * At the gate: type the code on the admission letter, or scan its QR code with a scanner (it types the address and
 * presses Enter). Shows whether the letter is genuine and lets the office tick her in.
 */
@Composable
private fun LetterCheck(api: BwerasApi, onChanged: (String) -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<Application?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun check() {
        if (code.isBlank() || busy) return
        busy = true; problem = null; found = null
        scope.launch {
            try { found = api.lookupLetter(code) } catch (e: Throwable) { problem = friendlyError(e) } finally { busy = false }
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Navy50).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Check an admission letter", color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                code, { v ->
                    // A QR scanner types the whole address and then Enter
                    if (v.endsWith("\n")) { code = v.trim(); check() } else code = v
                },
                singleLine = true, modifier = Modifier.width(320.dp),
                placeholder = { Text("Code on the letter, e.g. K7Q4-9MXT-2P", color = Ws.Soft, fontSize = 13.sp) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { check() }, onDone = { check() }),
                shape = RoundedCornerShape(12.dp),
            )
            Button(shape = Ws.Btn, enabled = !busy && code.isNotBlank(), onClick = { check() }) { Text(if (busy) "Checking…" else "Check") }
        }
        problem?.let { Text(it, color = Brand.Err, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        found?.let { a ->
            val (bg, fg, line) = when {
                a.status != ApplicationStatus.Admitted || a.released != null -> Triple(Brand.ErrBg, Brand.Err, "NOT VALID: her place was released or withdrawn.")
                a.reportedAt != null -> Triple(Brand.OkBg, Brand.Ok, "Genuine. Already reported.")
                a.placeConfirmed -> Triple(Brand.OkBg, Brand.Ok, "Genuine. Place confirmed: she can report.")
                else -> Triple(Brand.Gold50, Brand.Navy900, "Genuine, but the commitment fee is not recorded. Check the bank slip at the Admissions Office.")
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(bg).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(a.learner.fullName, a.admissionNumber, a.entryClass.label).joinToString(", "), color = Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(line, color = fg, fontSize = 13.sp)
                }
                if (a.placeConfirmed && a.reportedAt == null) {
                    Button(shape = Ws.Btn, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White), onClick = {
                        busy = true
                        scope.launch {
                            try { found = api.markReported(a.id, true); code = ""; onChanged("${a.learner.fullName} has reported.") }
                            catch (e: Throwable) { onError(friendlyError(e)) } finally { busy = false }
                        }
                    }) { Text("Arrived") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- messages to a group

@Composable
fun GroupMessagesTab(api: BwerasApi, group: ApplicantGroup, isAdmin: Boolean, smsCostUgx: Long, onDone: (String) -> Unit, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var allClasses by remember { mutableStateOf(false) }
    var audience by remember { mutableStateOf(GroupAudience.Confirmed) }
    var text by remember { mutableStateOf("Bweranyangi Girls' S.S: Dear parent of {name}, ") }
    var sms by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf(true) }
    var preview by remember { mutableStateOf<GroupMessagePreview?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var log by remember { mutableStateOf<List<GroupMessageLog>>(emptyList()) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { log = runCatching { api.groupMessages() }.getOrDefault(emptyList()) }
    val request = GroupMessageRequest(if (allClasses) null else group.entryClass.label, audience, text.trim(), sms, email)
    // A changed choice needs a new check
    LaunchedEffect(request) { preview = null }
    // Length with a long name filled in: every SMS must fit in one SMS (160 characters)
    val used = Sms.length(Sms.clean(text.replace("{name}", "TUMWESIGYE Gloria Ainembabazi").replace("{ref}", "s1-2027-ab12cd34").replace("{adm}", "BGS/S1/2027/123").replace("{class}", "S.1")))
    val overSms = sms && used > Sms.LIMIT

    SectionCard(
        title = "Message a group of parents",
        subtitle = "One SMS (and email, if the parent gave one) to every parent in a group. " +
            if (isAdmin) "Check the group first: it shows how many parents and the SMS cost." else "Only the Director of Studies can send; you can check a group.",
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("${group.entryClass.label} only", !allClasses) { allClasses = false }
            Chip("All classes", allClasses) { allClasses = true }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GroupAudience.entries.forEach { a -> Chip(a.label, a == audience) { audience = a } }
        }
        FormField(
            "Message", text, { text = it.take(1000) }, null, singleLine = false,
            hint = (if (sms) "$used of ${Sms.LIMIT} characters with a long name (one SMS). " else "") +
                "{name} = the learner's name, {ref} = the reference, {adm} = the admission number.",
        )
        if (overSms) {
            Text(
                "Too long for one SMS: shorten the message by about ${used - Sms.LIMIT} characters, or send it by email only.",
                color = Brand.Err, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(sms, { sms = it }); Text("SMS", fontSize = 13.sp) }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(email, { email = it }); Text("Email (free)", fontSize = 13.sp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, enabled = text.trim().length >= 10 && !sending, onClick = {
                scope.launch { try { preview = api.previewGroupMessage(request) } catch (e: Throwable) { onError(friendlyError(e)) } }
            }) { Text("Check the group", color = Brand.Navy900) }
            if (isAdmin) Button(
                shape = Ws.Btn, enabled = preview != null && preview!!.recipients > 0 && !sending && !(sms && preview!!.tooLong.isNotEmpty()),
                onClick = { confirm = true }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
            ) { Text(if (sending) "Sending…" else "Send to ${preview?.recipients ?: 0} parent(s)") }
        }
        preview?.let { p ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Navy50).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${p.recipients} parent(s), ${p.withEmail} with an email address. " +
                        if (sms) "One SMS each (longest ${p.longest} of ${Sms.LIMIT} characters), about ${formatUgx(p.estimatedCostUgx)} in all at ${formatUgx(smsCostUgx)} an SMS." else "Email only: no SMS cost.",
                    color = Brand.Navy900, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
                if (sms && p.tooLong.isNotEmpty()) {
                    Text(
                        "Too long for one SMS for: " + p.tooLong.joinToString(", ") + ". Shorten the message before sending.",
                        color = Brand.Err, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
                if (p.sample.isNotEmpty()) Text("Including: " + p.sample.joinToString(", ") + if (p.recipients > p.sample.size) " and ${p.recipients - p.sample.size} more" else "", color = Ws.Soft, fontSize = 12.sp)
                Text("Example: ${p.example}", color = Brand.Navy900, fontSize = 12.sp)
            }
        }
        if (log.isNotEmpty()) {
            HorizontalDivider(color = Ws.Line)
            Text("Sent before", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            log.forEach { m ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        "${m.at.take(10).let(ParentMessages::prettyDate)}: ${m.classLabel ?: "All classes"}, ${m.audience.label.lowercase()}, ${m.recipients} parent(s), " +
                            "${m.smsSent} SMS sent" + (if (m.smsFailed > 0) ", ${m.smsFailed} failed" else "") + ", ${m.emailsSent} email(s). By ${m.by}.",
                        color = if (m.smsFailed > 0) Brand.Err else Brand.Navy900, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(m.text, color = Ws.Soft, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (confirm && preview != null) {
        val p = preview!!
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Send to ${p.recipients} parent(s)?") },
            text = { Text((if (sms) "About ${formatUgx(p.estimatedCostUgx)} of SMS. " else "") + "This cannot be undone.\n\nExample: ${p.example}", fontSize = 13.sp) },
            confirmButton = {
                Button(onClick = {
                    confirm = false; sending = true
                    scope.launch {
                        try {
                            val r = api.sendGroupMessage(request)
                            onDone("Message sent to ${r.recipients} parent(s): ${r.smsSent} SMS" + (if (r.smsFailed > 0) " (${r.smsFailed} failed)" else "") + ", ${r.emailsSent} email(s).")
                            preview = null; reload++
                        } catch (e: Throwable) { onError(friendlyError(e)) } finally { sending = false }
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White)) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- admissions report

@Composable
fun AdmissionsReportCard(api: BwerasApi, platform: PortalPlatform) {
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<AdmissionsReport?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { try { report = api.admissionsReport() } catch (e: Throwable) { error = friendlyError(e) } }

    fun open(format: String) = scope.launch {
        try {
            val link = api.printLink()
            val url = api.reportUrl(link, format)
            if (platform.isDesktopApp) {
                val bytes = api.download(url)
                DocumentViewer.show(platform, platform.apiBaseUrl, api.token, bytes, fileName = "Admissions report ${report?.intakeYear ?: ""}.$format", title = "Admissions report", eyebrow = if (format == "pdf") "PDF" else "Excel")?.let { note = it }
            } else platform.openInNewTab(url)
        } catch (e: Throwable) { error = friendlyError(e) }
    }

    SectionCard(
        title = "Admissions report",
        subtitle = "Applications and places by class, places not taken up, and where applicants come from (districts, primary and O-level schools), for the board or the head teacher.",
        action = {
            ActionButton("PDF", null) { open("pdf") }
            ActionButton("Excel", null) { open("xlsx") }
        },
    ) {
        error?.let { Text(it, color = Brand.Err, fontSize = 13.sp) }
        note?.let { Text(it, color = Ws.Soft, fontSize = 12.sp) }
        val r = report
        if (r == null) {
            if (error == null) Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Crimson) }
            return@SectionCard
        }
        val head = listOf("Class", "Applied", "Admitted", "Paid", "Reported", "Waiting", "Not admitted", "Released", "Fees (UGX)")
        val rows = (r.classes + r.total).map { c ->
            listOf(c.classLabel, "${c.applied}", "${c.admitted}", "${c.confirmed}", "${c.reported}", "${c.waitlisted}", "${c.notAdmitted}", "${c.released}", formatUgx(c.feeCollectedUgx).removePrefix("UGX "))
        }
        SimpleTable(head, rows, boldLast = true)
        if (r.notTakenUp.isNotEmpty()) {
            Text("Places not taken up", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            SimpleTable(
                listOf("Class", "Offered", "Paid", "Fee not paid", "Withdrew", "Other", "Still unpaid", "Did not report"),
                r.notTakenUp.map { n -> listOf(n.classLabel, "${n.offered}", "${n.confirmed}", "${n.feeNotPaid}", "${n.withdrew}", "${n.otherReason}", "${n.stillUnpaid}", "${n.didNotReport}") },
                boldLast = true,
            )
        }
        Text("Where applicants come from (Paid = commitment fee received)", color = Brand.Navy900, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Top districts", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                CountTable(r.districts.take(10))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Top primary schools (S.1)", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                CountTable(r.primarySchools.take(10))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Top O-level schools (S.5)", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                CountTable(r.oLevelSchools.take(10))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
            r.grades.filter { it.rows.isNotEmpty() }.forEach { g ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${g.classLabel} by ${g.exam}", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    CountTable(g.rows)
                }
            }
        }
    }
}

@Composable
private fun CountTable(rows: List<CountRow>) =
    if (rows.isEmpty()) Text("None yet", color = Brand.Muted, fontSize = 12.sp)
    else SimpleTable(listOf("", "Applied", "Admitted", "Paid"), rows.map { listOf(it.label, "${it.count}", "${it.admitted}", "${it.confirmed}") }, firstWeight = 2.6f)

@Composable
private fun SimpleTable(head: List<String>, rows: List<List<String>>, boldLast: Boolean = false, firstWeight: Float = 2f) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, Ws.Line, RoundedCornerShape(8.dp))) {
        Row(Modifier.fillMaxWidth().background(Brand.Navy50).padding(horizontal = 10.dp, vertical = 6.dp)) {
            head.forEachIndexed { i, h -> Text(h, Modifier.weight(if (i == 0) firstWeight else 1f), color = Brand.Navy900, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        rows.forEachIndexed { ri, row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)) {
                row.forEachIndexed { i, v ->
                    Text(v, Modifier.weight(if (i == 0) firstWeight else 1f).padding(end = if (i == 0) 8.dp else 0.dp), color = Ws.Ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (boldLast && ri == rows.lastIndex) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- change history

/**
 * "Change history": who changed this application (or the settings), when, and each field before and after.
 * Opened on request; [reloadKey] reloads it after a change.
 */
@Composable
fun ChangeHistorySection(title: String, reloadKey: Any?, load: suspend () -> List<ug.bweranyangi.shared.model.HistoryEntry>) {
    var open by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<ug.bweranyangi.shared.model.HistoryEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(open, reloadKey) {
        if (open) try { entries = load(); error = null } catch (e: Throwable) { error = friendlyError(e) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (open) "Hide" else "Show", color = Brand.Navy900, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        if (!open) return@Column
        error?.let { Text(it, color = Brand.Err, fontSize = 12.sp) }
        val list = entries
        if (list == null && error == null) Text("Loading…", color = Ws.Soft, fontSize = 12.sp)
        if (list != null && list.isEmpty()) Text("No changes recorded yet.", color = Ws.Soft, fontSize = 12.sp)
        list?.forEach { h ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, Ws.Line, RoundedCornerShape(8.dp)).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(h.action, color = Brand.Navy900, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("${historyTime(h.at)} - ${h.by}", color = Ws.Soft, fontSize = 12.sp)
                h.changes.forEach { c ->
                    Text(
                        "${c.label}: ${c.before ?: "(none)"}  →  ${c.after ?: "(none)"}",
                        color = Ws.Ink, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** "15 Dec 2026, 10:42" in Kampala time from a UTC timestamp */
private fun historyTime(iso: String): String = runCatching {
    val date = iso.take(10)
    val h = iso.substring(11, 13).toInt() + 3
    val m = iso.substring(14, 16)
    // Past midnight in Kampala: the next day (rare; shown with the UTC date otherwise)
    if (h < 24) "${ParentMessages.prettyDate(date)}, ${h.toString().padStart(2, '0')}:$m" else "${ParentMessages.prettyDate(date)} ${iso.substring(11, 16)} UTC"
}.getOrDefault(iso)
