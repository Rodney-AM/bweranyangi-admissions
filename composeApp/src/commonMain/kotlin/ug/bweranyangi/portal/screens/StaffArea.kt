package ug.bweranyangi.portal.screens

import ug.bweranyangi.portal.SerifFont
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.ui.text.style.TextOverflow
import ug.bweranyangi.portal.staff.ActionButton
import ug.bweranyangi.portal.staff.ActionStyle
import ug.bweranyangi.portal.staff.Badge
import ug.bweranyangi.portal.staff.CountBadge
import ug.bweranyangi.portal.staff.InfoStrip
import ug.bweranyangi.portal.staff.LocalWorkspaceHeight
import ug.bweranyangi.portal.staff.PageHeader
import ug.bweranyangi.portal.staff.SectionCard
import ug.bweranyangi.portal.staff.Stat
import ug.bweranyangi.portal.staff.StatStrip
import ug.bweranyangi.portal.staff.SubTabs
import ug.bweranyangi.portal.staff.Ws
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.model.CommitmentFee
import androidx.compose.foundation.layout.Spacer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ug.bweranyangi.portal.PrintPreview
import ug.bweranyangi.portal.DocumentViewer
import androidx.compose.runtime.key
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import ug.bweranyangi.portal.AppSignals
import ug.bweranyangi.portal.OnAppRefresh
import ug.bweranyangi.portal.friendlyError
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.Eyebrow
import ug.bweranyangi.portal.FieldPair
import ug.bweranyangi.portal.FormField
import ug.bweranyangi.portal.Heading
import ug.bweranyangi.portal.Notice
import ug.bweranyangi.portal.Pill
import ug.bweranyangi.portal.SelectField
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.portal.formatUgx
import ug.bweranyangi.portal.staff.Chip
import ug.bweranyangi.portal.staff.Tile
import ug.bweranyangi.portal.staff.TileGrid
import ug.bweranyangi.portal.staff.isoDate
import ug.bweranyangi.shared.api.ApplicantGroup
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.hasBed
import ug.bweranyangi.shared.model.AdmissionSettingsView
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStats
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.FeeReceiptRequest
import ug.bweranyangi.shared.model.NoticeChannel
import ug.bweranyangi.shared.model.NoticeKind
import ug.bweranyangi.shared.model.ParentNotice
import ug.bweranyangi.shared.model.PrintLink
import ug.bweranyangi.shared.model.ListColumn
import ug.bweranyangi.shared.model.ListFormat
import ug.bweranyangi.shared.model.ListGrouping
import ug.bweranyangi.shared.model.ListOnly
import ug.bweranyangi.shared.model.ListLayout
import ug.bweranyangi.shared.model.ListOptions
import ug.bweranyangi.shared.model.ListSort
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Residence
import ug.bweranyangi.shared.model.Streams
import ug.bweranyangi.shared.model.WalkInRequest
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.DuplicateHint
import ug.bweranyangi.shared.model.WaitingListView

/** Which applicants are listed */
private enum class View(val label: String) {
    All("All"),
    ToReview("To review"),
    AwaitingFee("Admitted, awaiting fee"),
    Overdue("Fee overdue"),
    NotTold("Parent not yet told"),
    Undelivered("Message not delivered"),
    Confirmed("Places confirmed"),
    Waitlisted("Waiting list"),
    NotAdmitted("Not admitted"),
    Late("Late applications"),
    Interviews("Interviews and tests"),
    Duplicates("Possible duplicates"),
    NotReported("Not yet reported"),
    Reported("Reported"),
    Released("Places released"),
    OwnStudents("Bweranyangi S.4 girls"),
    IdToFollow("Parent ID to follow"),
}

/**
 * Admissions office dashboard. Shown only inside the staff sign-in (portal → Admissions tab)
 * to Director of Studies / Admin and Admissions officer accounts; the server checks the role too.
 *
 * Flow: review → admit (admission number + commitment fee due) → parent told by SMS or phone
 * → bank receipt recorded → place confirmed. There is no application fee.
 */
@Composable
fun AdmissionsDashboard(platform: PortalPlatform, sessionToken: String, compact: Boolean, isAdmin: Boolean) {
    val api = remember(sessionToken) { BwerasApi(platform.apiBaseUrl, sessionToken) }
    DisposableEffect(api) { onDispose { api.close() } }
    Dashboard(api, platform, compact, isAdmin)
}

@Composable
private fun Dashboard(api: BwerasApi, platform: PortalPlatform, compact: Boolean, isAdmin: Boolean) {
    var group by remember { mutableStateOf(ApplicantGroup.SeniorOne) }
    var view by remember { mutableStateOf(View.All) }
    var sort by remember(group) { mutableStateOf(if (group.isMainIntake) ApplicantSort.Results else ApplicantSort.Oldest) }
    var duplicates by remember { mutableStateOf<Map<String, List<DuplicateHint>>>(emptyMap()) }
    var waiting by remember { mutableStateOf<WaitingListView?>(null) }
    var apps by remember { mutableStateOf<List<Application>>(emptyList()) }
    var stats by remember { mutableStateOf<ApplicationStats?>(null) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var counts by remember { mutableStateOf<Map<ApplicantGroup, ApplicationStats>>(emptyMap()) }
    var settings by remember { mutableStateOf<AdmissionSettingsView?>(null) }
    var editingSettings by remember { mutableStateOf(false) }
    var printLink by remember { mutableStateOf<PrintLink?>(null) }
    var addingWalkIn by remember { mutableStateOf(false) }
    // "Save and add another" in the walk-in form starts a fresh form for the same class
    var walkInRound by remember { mutableIntStateOf(0) }
    var walkInClass by remember(group) { mutableStateOf(group.entryClass) }
    val searchFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val today = platform.today().let { isoDate(it.year, it.month, it.day) }

    // F5, or the connection coming back: reload
    OnAppRefresh { refresh++ }

    /**
     * The parent's uploaded result slip / report card. Office app: shown inside the app (PDF pages or the photo),
     * with Print and Save. Website: opened in a new browser tab with a 30-minute link key.
     */
    fun viewDocument(app: Application) {
        error = null
        scope.launch {
            try {
                val label = documentLabel(app).replaceFirstChar { it.uppercase() }
                if (platform.isDesktopApp) {
                    val bytes = api.download(api.documentUrl(api.printLink(), app.id))
                    val ext = app.documentPath?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() } ?: "pdf"
                    DocumentViewer.show(
                        platform, platform.apiBaseUrl, api.token, bytes,
                        fileName = "$label - ${app.learner.fullName}.$ext",
                        title = "${app.learner.fullName} - ${app.entryClass.label}",
                        eyebrow = label,
                    )?.let { message = it }
                } else {
                    platform.openInNewTab(api.documentUrl(api.printLink(), app.id))
                }
            } catch (e: Throwable) {
                error = "Could not open the ${documentLabel(app)}. ${friendlyError(e)}"
            }
        }
    }
    /** The learner's admission letter (PDF): office app preview, or a new browser tab with a 30-minute link key */
    fun openLetter(app: Application) {
        error = null
        scope.launch {
            try {
                val url = api.letterUrl(api.printLink(), app.id)
                if (platform.isDesktopApp) {
                    val pdf = api.download(url)
                    val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
                    if (pages.isNullOrEmpty()) platform.openInNewTab(url)
                    else AppSignals.printPreview = PrintPreview(title = "Admission letter - ${app.learner.fullName}", fileName = "Admission letter - ${app.learner.fullName}.pdf", pdf = pdf, pages = pages)
                } else {
                    platform.openInNewTab(url)
                }
            } catch (e: Throwable) {
                error = "Could not open the admission letter. ${friendlyError(e)}"
            }
        }
    }

    // Ctrl+F: cursor into the search box
    LaunchedEffect(AppSignals.focusSearch) {
        if (AppSignals.focusSearch) {
            delay(150)
            runCatching { searchFocus.requestFocus() }
            AppSignals.focusSearch = false
        }
    }

    // Key for opening printable lists in a new tab (renewed regularly so a click opens the list at once)
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { api.printLink() }.getOrNull()?.let { printLink = it }
            delay(20 * 60_000L)
        }
    }

    LaunchedEffect(refresh) {
        settings = runCatching { api.admissionSettings() }.getOrNull()
        // Counts for every category (shown on the category buttons)
        counts = ApplicantGroup.entries.mapNotNull { g -> runCatching { g to api.stats(g) }.getOrNull() }.toMap()
    }

    LaunchedEffect(group, refresh) {
        loading = true
        try {
            apps = api.applications(group)
            stats = api.stats(group)
            duplicates = runCatching { api.duplicates(group) }.getOrDefault(emptyMap())
            waiting = runCatching { api.waitingList(group) }.getOrNull()
        } catch (e: Throwable) {
            error = "Could not load applications. ${friendlyError(e)}"
        } finally {
            loading = false
        }
    }

    /** Runs one change on one application, then reloads */
    fun act(app: Application, done: (Application) -> String, call: suspend () -> Application) {
        busyId = app.id
        message = null
        error = null
        scope.launch {
            try {
                message = done(call())
                refresh++
            } catch (e: Throwable) {
                error = e.message ?: "Update failed"
            } finally {
                busyId = null
            }
        }
    }

    fun decide(app: Application, status: ApplicationStatus, send: Boolean = true) = act(app, { u ->
        "${u.learner.fullName}: ${u.status.label}" + (u.admissionNumber?.let { " - admission no. $it" } ?: "") +
            if (u.status == ApplicationStatus.Admitted && !u.parentNotified) ". Now tell the parent about the commitment fee." else ""
    }) { api.decide(app.id, status, notifyParent = send) }

    // Admit / Waiting list / Not admitted first show a confirmation with the messages the parent will get
    var pending by remember { mutableStateOf<Pair<Application, ApplicationStatus>?>(null) }
    pending?.let { (app, status) ->
        DecisionConfirmDialog(
            app = app,
            status = status,
            settings = settings,
            today = today,
            onConfirm = { send ->
                pending = null
                decide(app, status, send)
            },
            onCancel = { pending = null },
        )
    }

    val streamsInUse = apps.filter { it.status == ApplicationStatus.Admitted }.mapNotNull { it.stream }.distinct().sortedWith(Streams.order)

    fun inView(a: Application, v: View): Boolean {
        val fee = a.commitmentFee
        val admitted = a.status == ApplicationStatus.Admitted
        return when (v) {
            View.All -> true
            View.ToReview -> a.status == ApplicationStatus.Submitted || a.status == ApplicationStatus.UnderReview
            View.AwaitingFee -> admitted && fee?.received != true
            View.Overdue -> admitted && fee != null && !fee.received && fee.dueDate < today
            View.NotTold -> (admitted && !a.parentNotified) ||
                (a.status == ApplicationStatus.Waitlisted && a.notices.none { it.kind == NoticeKind.Waitlisted && it.delivered }) ||
                (a.status == ApplicationStatus.Rejected && a.notices.none { it.kind == NoticeKind.Regret && it.delivered })
            View.Undelivered -> a.hasUndelivered()
            View.Confirmed -> a.placeConfirmed
            View.Waitlisted -> a.status == ApplicationStatus.Waitlisted
            View.NotAdmitted -> a.status == ApplicationStatus.Rejected
            View.Late -> a.late
            View.Interviews -> a.interview != null
            View.Duplicates -> duplicates.containsKey(a.id)
            View.NotReported -> a.placeConfirmed && a.reportedAt == null
            View.Reported -> a.reported
            View.Released -> a.released != null
            View.OwnStudents -> a.returning != null
            View.IdToFollow -> a.guardian.idPending
        }
    }
    val viewCounts = View.entries.associateWith { v -> apps.count { inView(it, v) } }
    val shown = sortApplicants(apps.filter { a ->
        val fee = a.commitmentFee
        inView(a, view) && (
            query.isBlank() || listOfNotNull(
                a.learner.fullName, a.id, a.guardian.district, a.ple?.indexNumber, a.uce?.indexNumber, a.admissionNumber,
                a.ple?.primarySchool, a.uce?.previousSchool, a.transfer?.currentSchool, a.aLevel?.combinationCode, fee?.receiptNumber,
            ).any { it.contains(query.trim(), ignoreCase = true) }
            )
    }, sort, waiting?.order.orEmpty())

    // Parts of the page: 0 Applications, 1 Placement, 2 Lists & printing, 3 Fees & settings (Director of Studies)
    var sub by remember { mutableIntStateOf(0) }
    var selectedId by remember(group) { mutableStateOf<String?>(null) }
    LaunchedEffect(AppSignals.focusSearch) { if (AppSignals.focusSearch) sub = 0 }
    LaunchedEffect(AppSignals.printList) { if (AppSignals.printList) sub = 2 }
    val sv = settings
    val st = stats

    PageHeader(
        eyebrow = "Admissions office",
        title = "Admissions",
        subtitle = "${group.entryClass.label} - ${group.label}" + (if (group.isMainIntake) ", main intake" else ", transfers when vacancies arise") +
            if (sv?.simulated == true) ", demo mode: messages go to the demo phone and inbox" else "",
        compact = compact,
    ) {
        if (sv?.simulated == true) sv.demoMessagesUrl?.let { url -> ActionButton("Demo phone & inbox", Icons.Outlined.Email) { platform.openInNewTab(url) } }
        ActionButton(if (platform.isDesktopApp) "Refresh (F5)" else "Refresh", Icons.Outlined.Refresh) { refresh++ }
        ActionButton(if (addingWalkIn) "Close walk-in form" else "Walk-in admission", if (addingWalkIn) Icons.Outlined.Close else Icons.Filled.Add, ActionStyle.Accent) {
            addingWalkIn = !addingWalkIn
            sub = 0
        }
    }

    if (sv != null && !sv.settings.isComplete) {
        InfoStrip(
            if (isAdmin) "Set the commitment fee and the school's bank details before admitting learners, so parents are told the right amount and where to pay."
            else "The commitment fee and bank details have not been set yet. Ask the Director of Studies to set them before admitting learners.",
            Brand.ErrBg, Brand.Err,
        ) {
            if (isAdmin) ActionButton("Set them now", Icons.Outlined.Settings) { sub = 6 }
        }
    }

    sv?.smsCreditLow?.let { credit ->
        InfoStrip(
            "SMS credit is low: $credit left. Top up the school's Africa's Talking account, or messages to parents will stop.",
            Brand.ErrBg, Brand.Err,
        )
    }

    ClassSwitcher(group, counts) { g ->
        group = g
        query = ""
    }

    // Key figures: tap one to list those applicants
    StatStrip(
        listOf(
            Stat(st?.total?.toString() ?: "-", "Applications", selected = view == View.All && sub == 0) { view = View.All; sub = 0 },
            Stat(st?.pendingReview?.toString() ?: "-", "Awaiting review", selected = view == View.ToReview) { view = View.ToReview; sub = 0 },
            Stat(st?.admitted?.toString() ?: "-", "Admitted" + (st?.places?.takeIf { it > 0 }?.let { " of $it places" } ?: "")) { view = View.All; sub = 0 },
            Stat(
                st?.awaitingFee?.toString() ?: "-",
                "Awaiting fee" + (st?.overdue?.takeIf { it > 0 }?.let { ", $it overdue" } ?: ""),
                alert = (st?.overdue ?: 0) > 0,
                selected = view == View.AwaitingFee || view == View.Overdue,
            ) { view = if ((st?.overdue ?: 0) > 0) View.Overdue else View.AwaitingFee; sub = 0 },
            Stat(st?.confirmed?.toString() ?: "-", "Places confirmed", selected = view == View.Confirmed) { view = View.Confirmed; sub = 0 },
            Stat(st?.waitlisted?.toString() ?: "-", "Waiting list", selected = view == View.Waitlisted) { view = View.Waitlisted; sub = 0 },
            Stat(st?.notAdmitted?.toString() ?: "-", "Not admitted", selected = view == View.NotAdmitted) { view = View.NotAdmitted; sub = 0 },
            Stat(st?.late?.toString() ?: "-", "Applied late", selected = view == View.Late) { view = View.Late; sub = 0 },
        ),
        compact,
    )


    val unplaced = apps.count { it.status == ApplicationStatus.Admitted && (it.stream == null || sv?.settings?.hasBed(it) != true) }
    SubTabs(
        listOfNotNull(
            "Applications" to (st?.total ?: apps.size),
            "Placement" to unplaced.takeIf { it > 0 },
            "Lists & printing" to null,
            "Reporting day" to (st?.confirmed?.minus(st.reported))?.takeIf { it > 0 },
            "Messages" to null,
            "Report" to null,
            if (isAdmin) "Fees & settings" to null else null,
        ),
        selected = sub,
        onSelect = { sub = it },
    )

    message?.let { Notice(it, Brand.OkBg, Brand.Ok) }
    error?.let { Notice(it, Brand.ErrBg, Brand.Err) }

    // The full record of one applicant, with every action (decide, place, fee, parent messages, document)
    val detailFor: @Composable (Application) -> Unit = { app ->
        ApplicationRow(
            app = app,
            compact = compact,
            busy = busyId == app.id,
            isAdmin = isAdmin,
            today = today,
            settings = sv,
            streamsInUse = streamsInUse,
            onDecide = { s -> if (s == ApplicationStatus.UnderReview) decide(app, s) else pending = app to s },
            onPlace = { stv, h, rm ->
                act(app, { u -> "${u.learner.fullName}: ${u.classAndStream}, " + (u.house?.let { "$it, room ${u.room}" } ?: "no bed") + "." }) { api.setPlacement(app.id, stv, h, rm) }
            },
            onFee = { req ->
                act(app, { u -> if (u.placeConfirmed) "${u.learner.fullName}: commitment fee recorded - place confirmed." else "${u.learner.fullName}: fee receipt removed." }) {
                    api.recordFee(app.id, req)
                }
            },
            onNotify = { send ->
                act(app, { u ->
                    val new = u.notices.drop(app.notices.size)
                    when {
                        new.isEmpty() -> "Saved."
                        new.all { it.channel == NoticeChannel.Manual } -> "Recorded that the parent has been told."
                        new.all { it.delivered } -> new.joinToString(" ") { "${it.channel.label} sent to ${it.to}." }
                        else -> new.joinToString(" ") { noticeText(it) + "." } + " Please call the parent."
                    }
                }) { api.notifyParent(app.id, send) }
            },
            onViewDocument = { viewDocument(app) },
            onLetter = { openLetter(app) },
            revealId = { api.revealParentId(app.id) },
            duplicates = duplicates[app.id].orEmpty(),
            followUp = {
                val b = busyId == app.id
                ReturningRow(app, b) { yes ->
                    act(app, { u -> if (u.returning?.verified == true) "${u.learner.fullName}: confirmed as a Bweranyangi S.4 girl." else "${u.learner.fullName}: confirmation cleared." }) { api.setReturning(app.id, yes) }
                }
                ParentIdRow(app, b) { nin, passport ->
                    act(app, { u -> "${u.learner.fullName}: parent's ID recorded (${u.guardian.idText})." }) { api.setParentId(app.id, nin, passport) }
                }
                ContactRow(app, b, sv?.smsEnabled == true) { r ->
                    act(app, { u ->
                        val sent = u.notices.drop(app.notices.size).firstOrNull()
                        "${u.learner.fullName}: contact details saved." + when {
                            sent == null -> ""
                            sent.delivered -> " SMS sent again to ${sent.to}."
                            else -> " The SMS to ${sent.to} was not delivered either (${noticeText(sent)}). Please call the parent."
                        }
                    }) { api.updateContact(app.id, r) }
                }
                InterviewSection(
                    app, b, today, sv?.settings?.interviewPlace ?: "Admissions Office", sv?.settings?.interviewNote.orEmpty(),
                    onSchedule = { r -> act(app, { u -> "${u.learner.fullName}: ${u.interview?.kind?.label?.lowercase() ?: "interview"} set for ${u.interview?.date?.let(ParentMessages::prettyDate) ?: ""}" + if (r.notifyParent) ", parent told." else "." }) { api.scheduleInterview(app.id, r) } },
                    onResult = { r -> act(app, { u -> "${u.learner.fullName}: result saved (${r.outcome.label})." }) { api.recordInterview(app.id, r) } },
                )
                ReportedRow(app, b) { yes -> act(app, { u -> if (u.reportedAt != null) "${u.learner.fullName} has reported." else "${u.learner.fullName}: reporting undone." }) { api.markReported(app.id, yes) } }
                ReleasePlaceButton(app, b, today) { r ->
                    busyId = app.id; message = null; error = null
                    scope.launch {
                        try {
                            val res = api.release(app.id, r)
                            message = "${app.learner.fullName}: place released." + if (res.offered.isNotEmpty()) " ${res.offered.size} learner(s) admitted from the waiting list." else ""
                            refresh++
                        } catch (e: Throwable) { error = friendlyError(e) } finally { busyId = null }
                    }
                }
                OtherMessages(app)
                ChangeHistorySection("Change history", app.updatedAt) { api.applicationHistory(app.id) }
            },
        )
    }

    when (sub) {
        // ------------------------------------------------------------ Applications
        0 -> {
            if (addingWalkIn) {
                fun added(u: Application) {
                    message = "${u.learner.fullName} added" + (u.admissionNumber?.let { " and admitted: $it, ${u.classAndStream}, ${u.house ?: "no house"}" } ?: " for review") + "."
                    query = ""
                    selectedId = u.id
                    refresh++
                }
                key(walkInRound) {
                    WalkInForm(
                        api, walkInClass, compact,
                        focusFirst = walkInRound > 0,
                        onDone = { u ->
                            addingWalkIn = false
                            if (u != null) added(u)
                        },
                        onSavedNext = { u ->
                            added(u)
                            walkInClass = u.entryClass
                            walkInRound++
                        },
                    )
                }
            }

            // Search and filters (the search box sits right above the applicant list on wide screens)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wideBar = maxWidth >= 980.dp
                val search: @Composable (Modifier) -> Unit = { m ->
                    OutlinedTextField(
                        query, { query = it }, singleLine = true, modifier = m.focusRequester(searchFocus),
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Ws.Soft) },
                        placeholder = { Text("Search name, index, admission no., school, district, receipt" + if (platform.isDesktopApp) " (Ctrl+F)" else "", color = Ws.Soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(12.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                    )
                }
                val chips: @Composable (Modifier) -> Unit = { m ->
                    Row(m.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        View.entries.forEach { v ->
                            val n = viewCounts[v] ?: 0
                            val label = if (v == View.All) v.label else "${v.label} $n"
                            if (v == View.All || n > 0 || v == view) {
                                FilterChip(label, v == view, alert = n > 0 && (v == View.Overdue || v == View.NotTold || v == View.Undelivered)) { view = v }
                            }
                        }
                    }
                }
                if (wideBar) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        search(Modifier.width(360.dp))
                        chips(Modifier.weight(1f))
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        search(Modifier.fillMaxWidth())
                        chips(Modifier.fillMaxWidth())
                    }
                }
            }

            SortChips(sort) { sort = it }
            if (view == View.Waitlisted) {
                WaitingListBanner(api, group, waiting, apps, onDone = { message = it; refresh++ }, onError = { error = it })
            }
            if (view == View.AwaitingFee || view == View.Overdue) {
                FeeFollowUpBanner(api, group, viewCounts[View.Overdue] ?: 0, viewCounts[View.AwaitingFee] ?: 0, isAdmin, onDone = { message = it; refresh++ }, onError = { error = it })
            }

            when {
                loading -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Crimson) }
                shown.isEmpty() -> SectionCard {
                    Text("No applications to show.", color = Ws.Ink, fontWeight = FontWeight.SemiBold)
                    Text("Try another class, another filter, or clear the search.", color = Ws.Soft, fontSize = 13.sp)
                }
                else -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val order = when (sort) {
                        ApplicantSort.Results -> if (view == View.Waitlisted) "in waiting-list order" else "best results first"
                        ApplicantSort.Name -> "A-Z by name"
                        ApplicantSort.Newest -> "newest first"
                        ApplicantSort.Oldest -> "oldest first"
                    }
                    if (maxWidth >= 980.dp) {
                        // Two panes: the list on the left, the chosen applicant's full record on the right
                        val selected = shown.firstOrNull { it.id == selectedId } ?: shown.first()
                        val listHeight = (LocalWorkspaceHeight.current - 140.dp).coerceAtLeast(460.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
                            Column(
                                Modifier.width(360.dp).height(listHeight).clip(RoundedCornerShape(Ws.Radius)).background(Brand.Surface)
                                    .border(1.dp, Ws.Line, RoundedCornerShape(Ws.Radius)),
                            ) {
                                Text(
                                    "${shown.size} applicant${if (shown.size == 1) "" else "s"}, $order",
                                    color = Ws.Soft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.fillMaxWidth().background(Ws.Page).padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                                    shown.forEach { app ->
                                        ApplicantListItem(app, app.id == selected.id, today, duplicates.containsKey(app.id)) { selectedId = app.id }
                                    }
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { detailFor(selected) }
                        }
                    } else {
                        // One column: tap an applicant to open the full record under it
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${shown.size} applicant${if (shown.size == 1) "" else "s"}, $order", color = Ws.Soft, fontSize = 12.sp)
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Ws.Radius)).background(Brand.Surface).border(1.dp, Ws.Line, RoundedCornerShape(Ws.Radius))) {
                                shown.forEach { app ->
                                    val open = app.id == selectedId
                                    ApplicantListItem(app, open, today, duplicates.containsKey(app.id)) { selectedId = if (open) null else app.id }
                                    if (open) Box(Modifier.fillMaxWidth().background(Ws.Page).padding(10.dp)) { detailFor(app) }
                                }
                            }
                        }
                    }
                }
            }
        }
        // ------------------------------------------------------------ Placement
        1 -> {
            if (unplaced > 0) {
                InfoStrip("$unplaced admitted learner(s) without a stream or a bed. Learners stay without a bed when the houses that take their class are full: see Dormitories.", Brand.Crimson50, Brand.Crimson) {
                    ActionButton("Place them now", Icons.Outlined.Check, ActionStyle.Primary) {
                        scope.launch {
                            try {
                                message = "${api.allocateMissing(group).placed} learner(s) checked; those with a free bed were placed."
                                refresh++
                            } catch (e: Throwable) {
                                error = e.message
                            }
                        }
                    }
                }
            }
            val places: @Composable () -> Unit = { ClassPlaces(api, group, st, isAdmin, onDone = { message = it; refresh++ }, onError = { error = it }) }
            val streams: @Composable () -> Unit = { StreamSummary(api, group, apps, sv?.settings, isAdmin, onDone = { message = it; refresh++ }, onError = { error = it }) }
            if (compact) {
                places()
                streams()
            } else {
                // Places on the left, streams on the right
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { places() }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { streams() }
                }
            }
        }
        // ------------------------------------------------------------ Lists & printing
        2 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AdmissionLettersCard(api, platform, group, apps, onError = { error = it })
            ListsCard(api, platform, printLink, group, sv?.settings, streamsInUse, compact)
        }
        // ------------------------------------------------------------ Reporting day
        3 -> ReportingDayTab(
            api, platform, group, apps, sv?.settings?.reportingFor(group.entryClass)?.date.orEmpty(),
            onChanged = { message = it; refresh++ }, onError = { error = it },
        )
        // ------------------------------------------------------------ Messages to a group
        4 -> GroupMessagesTab(api, group, isAdmin, sv?.settings?.smsCostUgx ?: 30, onDone = { message = it; refresh++ }, onError = { error = it })
        // ------------------------------------------------------------ Admissions report
        5 -> key(refresh) { AdmissionsReportCard(api, platform) }
        // ------------------------------------------------------------ Fees & settings
        else -> if (isAdmin) {
            if (sv != null) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SettingsEditor(api, sv, compact, onSaved = { settings = it; message = "Settings saved." }, onClose = { sub = 0 })
                    SchoolDocumentsEditor(api, platform, sv, compact, onSaved = { settings = it })
                }
            } else {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Crimson) }
            }
        }
    }
}

/** Filter for the applicant list, with its number; "alert" filters (fee overdue, parent not told) show in crimson */
@Composable
private fun FilterChip(label: String, selected: Boolean, alert: Boolean, onClick: () -> Unit) {
    val fg = when {
        selected -> Color.White
        alert -> Brand.Crimson
        else -> Ws.Ink
    }
    Text(
        label,
        color = fg, fontSize = 13.sp, fontWeight = if (selected || alert) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Brand.Fill else if (alert) Brand.Crimson50 else Brand.Surface)
            .border(1.dp, if (selected) Brand.Fill else if (alert) Brand.Crimson.copy(alpha = .35f) else Ws.Line, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Class switcher: the two main intakes first, then each transfer class, with their numbers */
@Composable
private fun ClassSwitcher(group: ApplicantGroup, counts: Map<ApplicantGroup, ApplicationStats>, onSelect: (ApplicantGroup) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ApplicantGroup.mainIntakes.forEach { g -> ClassPill(g, g == group, counts[g], main = true) { onSelect(g) } }
        Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(30.dp).background(Ws.Line))
        Text("Transfers", color = Ws.Soft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        ApplicantGroup.transfers.forEach { g -> ClassPill(g, g == group, counts[g], main = false) { onSelect(g) } }
    }
}

@Composable
private fun ClassPill(g: ApplicantGroup, selected: Boolean, stats: ApplicationStats?, main: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(if (selected) Brand.Fill else Brand.Surface)
            .border(1.dp, if (selected) Brand.Fill else Ws.Line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = if (main) 16.dp else 12.dp, vertical = if (main) 9.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(g.entryClass.label, color = if (selected) Color.White else Ws.Ink, fontWeight = FontWeight.Bold, fontSize = if (main) 15.sp else 13.sp)
        stats?.let { CountBadge(it.total, strong = false) }
        val toReview = stats?.pendingReview ?: 0
        if (main && toReview > 0) Text("$toReview to review", color = if (selected) Brand.Gold else Brand.Crimson, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Colours of an application status badge */
private fun statusColors(status: ApplicationStatus): Pair<Color, Color> = when (status) {
    ApplicationStatus.Admitted -> Brand.OkFill to Color.White
    ApplicationStatus.Rejected -> Brand.ErrFill to Color.White
    ApplicationStatus.Waitlisted -> Brand.Gold to Brand.Navy950
    ApplicationStatus.UnderReview -> Brand.Gold50 to Brand.Navy900
    else -> Brand.Navy50 to Brand.Navy900
}

/** One applicant in the list: name, class and district, aggregate, status and fee */
@Composable
private fun ApplicantListItem(app: Application, selected: Boolean, today: String, duplicate: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (selected) Brand.Navy50 else Brand.Surface).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(58.dp).background(if (selected) Brand.Crimson else Color.Transparent))
        Column(Modifier.weight(1f).padding(start = 11.dp, top = 9.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(app.learner.fullName, color = Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    app.entryClass.label, app.guardian.district.takeIf { it.isNotBlank() },
                    app.uce?.grades?.takeIf { it.isNotEmpty() }?.let { g -> "UCE " + Uce.subjectsFor(app.aLevel?.combinationCode).mapNotNull { g[it] }.joinToString(" ") }
                        ?: app.score?.let { "Agg $it" },
                    app.returning?.let { if (it.verified) "Bweranyangi S.4" else "Bweranyangi S.4?" },
                    if (app.walkIn != null) "Walk-in" else null, if (app.late) "Late" else null,
                    if (app.guardian.idPending) "ID to follow" else null,
                )
                    .joinToString(", "),
                color = Ws.Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(Modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val (bg, fg) = statusColors(app.status)
            Badge(app.status.label, bg, fg)
            app.commitmentFee?.takeIf { app.status == ApplicationStatus.Admitted }?.let { fee ->
                val overdue = !fee.received && fee.dueDate < today
                Badge(
                    if (app.reportedAt != null) "Reported" else if (fee.received) "Fee paid" else if (overdue) "Fee overdue" else "Fee due",
                    if (fee.received) Brand.OkBg else if (overdue) Brand.ErrBg else Brand.Gold50, if (fee.received) Brand.Ok else if (overdue) Brand.Err else Brand.Navy900,
                )
            }
            app.released?.let { Badge("Place released", Brand.ErrBg, Brand.Err) }
            if (app.hasUndelivered()) Badge("Not delivered", Brand.ErrBg, Brand.Err)
            app.interview?.takeIf { !it.done }?.let { Badge(it.kind.label + " " + it.date.takeLast(5), Brand.Gold50, Brand.Navy900) }
            if (duplicate) Badge("Duplicate?", Brand.Gold50, Brand.Err)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ws.Line))
}

@Composable
private fun ApplicationRow(
    app: Application,
    compact: Boolean,
    busy: Boolean,
    isAdmin: Boolean,
    today: String,
    settings: AdmissionSettingsView?,
    streamsInUse: List<String>,
    onDecide: (ApplicationStatus) -> Unit,
    onPlace: (stream: String?, house: String?, room: String?) -> Unit,
    onFee: (FeeReceiptRequest) -> Unit,
    onNotify: (send: Boolean) -> Unit,
    onViewDocument: () -> Unit,
    onLetter: () -> Unit = {},
    revealId: (suspend () -> ug.bweranyangi.shared.model.ParentIdView)? = null,
    duplicates: List<DuplicateHint> = emptyList(),
    followUp: @Composable () -> Unit = {},
) {
    Card(padding = 16) {
        DuplicateWarning(duplicates)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(app.learner.fullName, fontWeight = FontWeight.SemiBold, color = Brand.Navy900, fontSize = 16.sp)
                Text("${app.entryClass.label}, ${app.guardian.district}", color = Brand.Muted, fontSize = 12.sp)
                ParentLine(app, isAdmin, revealId)
                val detail = when {
                    app.ple != null -> "PLE ${app.ple!!.indexNumber}, ${app.ple!!.primarySchool}"
                    app.uce != null -> "UCE ${app.uce!!.indexNumber}, ${app.uce!!.previousSchool}, ${app.aLevel?.combinationCode ?: ""}" +
                        Uce.summary(app.aLevel?.combinationCode, app.uce!!.grades).takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                    app.transfer != null -> "From ${app.transfer!!.currentSchool} (${app.transfer!!.currentClass}) - ${app.transfer!!.reason}"
                    app.walkIn != null -> "Walk-in, ${app.walkIn!!.previousSchool}" + (app.walkIn!!.aggregate?.let { ", Agg $it" } ?: "") + ", entered by ${app.walkIn!!.enteredBy}"
                    else -> ""
                }
                Text(detail, color = Brand.Navy900, fontSize = 13.sp)
                app.guardian.email?.takeIf { it.isNotBlank() }?.let { Text(it, color = Brand.Muted, fontSize = 12.sp) }
                // Confirmation of receipt sent to the parent when the application was submitted
                app.notices.filter { it.kind == NoticeKind.Received }.forEach { n ->
                    Text("Receipt: ${noticeText(n)}", color = if (n.delivered) Brand.Ok else Brand.Err, fontSize = 12.sp)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val uceLevels = app.uce?.grades?.takeIf { it.isNotEmpty() }?.let { g -> Uce.subjectsFor(app.aLevel?.combinationCode).mapNotNull { g[it] }.joinToString(" ") }
                when {
                    !uceLevels.isNullOrEmpty() -> Pill("UCE $uceLevels", Brand.Fill, Brand.Gold, mono = true)
                    else -> app.score?.let { s -> Pill(if (app.ple != null) "Agg $s, Div ${app.ple!!.division}" else "Agg $s", Brand.Fill, Brand.Gold, mono = true) }
                }
                Pill(
                    app.status.label,
                    when (app.status) {
                        ApplicationStatus.Admitted -> Brand.OkFill
                        ApplicationStatus.Rejected -> Brand.ErrFill
                        ApplicationStatus.Waitlisted -> Brand.Gold
                        ApplicationStatus.UnderReview -> Brand.Gold50
                        else -> Brand.Navy50
                    },
                    if (app.status == ApplicationStatus.Admitted || app.status == ApplicationStatus.Rejected) Color.White else if (app.status == ApplicationStatus.Waitlisted) Brand.Navy950 else Brand.Navy900,
                )
                app.commitmentFee?.takeIf { app.status == ApplicationStatus.Admitted }?.let { fee ->
                    val overdue = !fee.received && fee.dueDate < today
                    Pill(
                        if (overdue) "Fee overdue" else fee.status.label,
                        if (fee.received) Brand.OkBg else if (overdue) Brand.ErrBg else Brand.Gold50,
                        if (fee.received) Brand.Ok else if (overdue) Brand.Err else Brand.Navy900,
                    )
                }
                app.admissionNumber?.let { Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Brand.Ok) }
                if (app.late) Pill("LATE", Brand.ErrBg, Brand.Err)
            }
        }

        if (app.status == ApplicationStatus.Admitted && app.released == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (app.placeConfirmed) {
                    ActionButton("Print admission letter", null) { onLetter() }
                    Text(
                        app.letter?.let { "Letter code ${ug.bweranyangi.shared.model.LetterCodes.pretty(it.code)}" } ?: "Letter, fees structure and requirements list",
                        color = Brand.Muted, fontSize = 12.sp, fontFamily = if (app.letter != null) FontFamily.Monospace else FontFamily.Default,
                    )
                } else {
                    Text("Admission letter: printed once the commitment fee is recorded", color = Brand.Muted, fontSize = 12.sp)
                }
            }
        }
        if (app.status == ApplicationStatus.Admitted) {
            HorizontalDivider(color = Brand.Navy100)
            PlacementSection(app, busy, settings?.settings, streamsInUse, compact, onPlace)
            HorizontalDivider(color = Brand.Navy100)
            FeeSection(app, busy, isAdmin, today, onFee)
            HorizontalDivider(color = Brand.Navy100)
            ParentSection(app, busy, settings, onNotify)
        }
        if (app.status == ApplicationStatus.Waitlisted || app.status == ApplicationStatus.Rejected) {
            HorizontalDivider(color = Brand.Navy100)
            ParentSection(app, busy, settings, onNotify)
        }
        HorizontalDivider(color = Brand.Navy100)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { followUp() }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, if (compact) Alignment.Start else Alignment.End)) {
            // The result slip / report card the parent uploaded (walk-ins have none)
            if (app.documentPath != null) {
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = onViewDocument) { Text("View ${documentLabel(app)}", color = Brand.Navy900) }
                if (!compact) Spacer(Modifier.weight(1f))
            }
            if (app.status != ApplicationStatus.UnderReview && app.status != ApplicationStatus.Admitted) {
                TextButton(onClick = { onDecide(ApplicationStatus.UnderReview) }, enabled = !busy) { Text("Mark under review", color = Brand.Navy900) }
            }
            Button(shape = Ws.Btn,
                onClick = { onDecide(ApplicationStatus.Admitted) },
                enabled = !busy && app.status != ApplicationStatus.Admitted,
                colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White),
            ) { Text("Admit") }
            OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, 
                onClick = { onDecide(ApplicationStatus.Waitlisted) },
                enabled = !busy && app.status != ApplicationStatus.Waitlisted && !app.placeConfirmed,
            ) { Text("Waiting list", color = Brand.Navy900) }
            OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, 
                onClick = { onDecide(ApplicationStatus.Rejected) },
                enabled = !busy && app.status != ApplicationStatus.Rejected && !app.placeConfirmed,
            ) { Text("Not admitted", color = Brand.Err) }
        }
    }
}

/** Commitment fee for an admitted learner: amount and deadline, then the bank receipt once paid */
@Composable
private fun FeeSection(app: Application, busy: Boolean, isAdmin: Boolean, today: String, onFee: (FeeReceiptRequest) -> Unit) {
    val fee = app.commitmentFee ?: return
    var recording by remember(app.id, fee.status) { mutableStateOf(false) }
    var receipt by remember(app.id) { mutableStateOf("") }
    var amount by remember(app.id) { mutableStateOf(fee.amountUgx.toString()) }
    var paidOn by remember(app.id) { mutableStateOf(today) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Commitment fee", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (fee.received) {
            Text(
                "Received ${formatUgx(fee.amountPaidUgx ?: fee.amountUgx)} on ${fee.paidOn?.let(ParentMessages::prettyDate) ?: "-"}, receipt ${fee.receiptNumber ?: "-"}" +
                    (fee.recordedBy?.let { ", recorded by $it" } ?: ""),
                color = Brand.Ok, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
            if (isAdmin) {
                TextButton(onClick = { onFee(FeeReceiptRequest("", 0, today, received = false)) }, enabled = !busy) { Text("Undo (recorded by mistake)", color = Brand.Err) }
            }
        } else {
            Text("${formatUgx(fee.amountUgx)} due by ${ParentMessages.prettyDate(fee.dueDate)}", color = if (fee.dueDate < today) Brand.Err else Brand.Navy900, fontSize = 13.sp)
            if (!recording) {
                Button(shape = Ws.Btn, onClick = { recording = true }, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White)) { Text("Record fee received") }
            } else {
                FieldPair(
                    false,
                    { m -> FormField("Bank receipt / slip no.", receipt, { receipt = it }, null, m) },
                    { m -> FormField("Amount paid (UGX)", amount, { amount = it.filter(Char::isDigit) }, null, m, keyboardType = KeyboardType.Number) },
                )
                FormField("Date paid", paidOn, { paidOn = it.take(10) }, null, placeholder = "YYYY-MM-DD", hint = "As on the bank slip, e.g. $today")
                val paid = amount.toLongOrNull() ?: 0
                if (paid in 1 until fee.amountUgx) Text("Less than the ${formatUgx(fee.amountUgx)} due - check the slip before saving.", color = Brand.Err, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(shape = Ws.Btn,
                        onClick = { onFee(FeeReceiptRequest(receipt.trim(), paid, paidOn.trim())) },
                        enabled = !busy && receipt.isNotBlank() && paid > 0 && paidOn.length == 10,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White),
                    ) { Text("Save - confirm place") }
                    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { recording = false }) { Text("Cancel", color = Brand.Navy900) }
                }
            }
        }
    }
}

/** Stream, house and room, set automatically on admission; the office can move a learner */
@Composable
private fun PlacementSection(app: Application, busy: Boolean, settings: AdmissionSettings?, streamsInUse: List<String>, compact: Boolean, onPlace: (String?, String?, String?) -> Unit) {
    var editing by remember(app.id, app.stream, app.house, app.room) { mutableStateOf(false) }
    var stream by remember(app.id, app.stream) { mutableStateOf(app.stream.orEmpty()) }
    var house by remember(app.id, app.house) { mutableStateOf(app.house.orEmpty()) }
    var room by remember(app.id, app.room) { mutableStateOf(app.room.orEmpty()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Stream, house and room", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (!editing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(if (app.stream != null) app.classAndStream else "No stream", Brand.Navy50, Brand.Navy900)
                val hasBed = settings?.hasBed(app) == true
                Pill(if (hasBed) "${app.house}, room ${app.room}" else "No bed yet", if (hasBed) Brand.Gold50 else Brand.Crimson50, if (hasBed) Brand.Navy900 else Brand.Crimson)
                if (settings != null) TextButton(onClick = { editing = true }, enabled = !busy) { Text("Change", color = Brand.Navy900) }
            }
        } else if (settings != null) {
            FieldPair(
                compact,
                { m ->
                    // Streams in use, plus the next letter to open a new stream
                    val next = generateSequence(0) { it + 1 }.map(Streams::name).first { it !in streamsInUse }
                    SelectField("Stream", (streamsInUse + next).map { it to "${app.entryClass.label} $it" + if (it == next) " (new)" else "" }, stream, { stream = it }, m)
                },
                { m ->
                    val houses = settings.dormitories.filter { it.takes(app.entryClass) }
                    SelectField("House", listOf("" to "No bed (without a bed list)") + houses.map { it.name to it.name }, house, { house = it; room = "" }, m)
                },
            )
            settings.house(house)?.let { h ->
                SelectField("Room", listOf("" to "The emptiest room") + h.rooms.map { it.label to "Room ${it.label} (${it.beds} beds)" }, room, { room = it }, Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(shape = Ws.Btn,
                    onClick = { onPlace(stream.ifBlank { null }, house.ifBlank { null }, room.ifBlank { null }) },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
                ) { Text("Save") }
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { editing = false }) { Text("Cancel", color = Brand.Navy900) }
            }
        }
    }
}

/**
 * Places for the class: admitted out of places, vacancies, waiting list, and (Director of Studies) the
 * "places full" close-out that tells everyone still waiting that they were not admitted.
 */
@Composable
private fun ClassPlaces(api: BwerasApi, group: ApplicantGroup, st: ApplicationStats?, isAdmin: Boolean, onDone: (String) -> Unit, onError: (String) -> Unit) {
    if (st == null) return
    val waiting = st.pendingReview + st.waitlisted
    var confirming by remember(group) { mutableStateOf(false) }
    var tell by remember(group) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val cls = group.entryClass.label
    Card(padding = 14) {
        Text("$cls places", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 16.sp)
        Text(
            if (st.places > 0) {
                val free = (st.places - st.admitted).coerceAtLeast(0)
                "${st.admitted} of ${st.places} places taken, $free vacanc${if (free == 1) "y" else "ies"}, ${st.waitlisted} on the waiting list, ${st.pendingReview} not yet decided"
            } else {
                "Number of places not set (Settings). ${st.admitted} admitted, ${st.waitlisted} on the waiting list, ${st.pendingReview} not yet decided"
            },
            color = Brand.Muted, fontSize = 12.sp,
        )
        if (st.places > 0) {
            val frac = (st.admitted.toFloat() / st.places).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(6.dp)).background(Brand.Navy50)) {
                Box(Modifier.fillMaxWidth(frac).padding(vertical = 5.dp).background(if (frac >= 1f) Brand.CrimsonFill else Brand.OkFill)) {}
            }
        }
        if (isAdmin && waiting > 0) {
            if (!confirming) {
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { confirming = true }, enabled = !busy) { Text((if (st.places > 0 && st.admitted >= st.places) "Places full: " else "Selection finished: ") + "tell the remaining $waiting they were not admitted", color = Brand.Err) }
            } else {
                Notice(
                    "All $waiting $cls applicants still waiting (not yet decided or on the waiting list) will be marked NOT ADMITTED. " +
                        "Admitted learners are not affected. Do this only when the class is full.",
                    Brand.ErrBg, Brand.Err,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = tell, onCheckedChange = { tell = it })
                    Text("Send each parent the \"not admitted\" SMS and email", fontSize = 13.sp, color = Brand.Navy900)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(shape = Ws.Btn,
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    val r = api.closeOut(group, tell)
                                    onDone("$cls: ${r.updated} marked not admitted" + if (tell) ", ${r.notified} parents told." else ".")
                                } catch (e: Throwable) {
                                    onError(e.message ?: "Could not update")
                                } finally {
                                    busy = false
                                    confirming = false
                                }
                            }
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.CrimsonFill, contentColor = Color.White),
                    ) { Text(if (busy) "Updating…" else "Yes, mark $waiting not admitted") }
                    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { confirming = false }) { Text("Cancel", color = Brand.Navy900) }
                }
            }
        }
    }
}

/** Learners per stream for the class shown, the number of streams the numbers need, and "Balance streams" */
@Composable
private fun StreamSummary(api: BwerasApi, group: ApplicantGroup, apps: List<Application>, settings: AdmissionSettings?, isAdmin: Boolean, onDone: (String) -> Unit, onError: (String) -> Unit) {
    val admitted = apps.filter { it.status == ApplicationStatus.Admitted }
    if (admitted.isEmpty() || settings == null) return
    val cls = group.entryClass
    val cap = settings.capacityFor(cls)
    val counts = admitted.groupingBy { it.stream ?: "-" }.eachCount()
    val needed = Streams.needed(admitted.size, cap)
    var confirming by remember(group) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Card(padding = 14) {
        Text("${cls.label} streams", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 16.sp)
        Text(
            "${admitted.size} admitted, at most $cap per stream, $needed stream${if (needed == 1) "" else "s"} needed" +
                (if (needed > 0) " (about ${(admitted.size + needed - 1) / needed} each when balanced)" else ""),
            color = Brand.Muted, fontSize = 12.sp,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            counts.keys.filter { it != "-" }.sortedWith(Streams.order).forEach { st ->
                val n = counts[st] ?: 0
                Pill("${cls.label} $st: $n", if (n > cap) Brand.ErrBg else Brand.Navy50, if (n > cap) Brand.Err else Brand.Navy900)
            }
            counts["-"]?.let { Pill("No stream: $it", Brand.Gold50, Brand.Navy900) }
        }
        if (isAdmin) {
            if (!confirming) {
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { confirming = true }, enabled = !busy) { Text("Balance streams", color = Brand.Navy900) }
            } else {
                Notice(
                    "This shares all ${admitted.size} admitted ${cls.label} learners evenly across $needed stream${if (needed == 1) "" else "s"}, " +
                        "mixing results so every stream gets a similar spread. Learners may change stream. Best done once admissions close.",
                    Brand.Gold50, Brand.Navy900,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(shape = Ws.Btn,
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    val r = api.balanceStreams(group)
                                    onDone("${cls.label} balanced: " + r.streams.entries.joinToString(", ") { "${it.key} ${it.value}" } + " (${r.moved} moved).")
                                } catch (e: Throwable) {
                                    onError(e.message ?: "Could not balance the streams")
                                } finally {
                                    busy = false
                                    confirming = false
                                }
                            }
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
                    ) { Text(if (busy) "Balancing…" else "Yes, balance $needed streams") }
                    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { confirming = false }) { Text("Cancel", color = Brand.Navy900) }
                }
            }
        }
    }
}

/** Walk-in: the office enters a learner who did not apply online; admitted straight away by default */
@Composable
private fun WalkInForm(
    api: BwerasApi,
    initialClass: EntryClass,
    compact: Boolean,
    focusFirst: Boolean,
    onDone: (Application?) -> Unit,
    onSavedNext: (Application) -> Unit,
) {
    var cls by remember { mutableStateOf(initialClass) }
    var name by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var lin by remember { mutableStateOf("") }
    var religion by remember { mutableStateOf("") }
    var school by remember { mutableStateOf("") }
    var index by remember { mutableStateOf("") }
    var aggregate by remember { mutableStateOf("") }
    var division by remember { mutableStateOf("") }
    var combination by remember { mutableStateOf("") }
    var parent by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("Parent") }
    var phone by remember { mutableStateOf("") }
    var altPhone by remember { mutableStateOf("") }
    var parentNin by remember { mutableStateOf("") }
    var parentPassport by remember { mutableStateOf("") }
    var parentIdLater by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var admitNow by remember { mutableStateOf(true) }
    var notify by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (focusFirst) {
            delay(150)
            runCatching { nameFocus.requestFocus() }
        }
    }

    /** Saves the learner; [next] keeps the form open, empty, for the next learner */
    fun save(next: Boolean) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val saved = api.addWalkIn(
                    WalkInRequest(
                        entryClass = cls, fullName = name, dateOfBirth = dob, lin = lin, religion = religion,
                        guardianName = parent, relationship = relationship, phone = phone, altPhone = altPhone, email = email, guardianNin = parentNin, guardianPassport = parentPassport, guardianIdToFollow = parentIdLater,
                        district = district, address = address, previousSchool = school, indexNumber = index,
                        aggregate = aggregate.toIntOrNull(), division = division, combination = combination,
                        admitNow = admitNow, notifyParent = notify,
                    ),
                )
                if (next) onSavedNext(saved) else onDone(saved)
            } catch (e: Throwable) {
                error = friendlyError(e, "Could not save")
            } finally {
                busy = false
            }
        }
    }

    Card(
        modifier = Modifier.onPreviewKeyEvent { e ->
            // Enter saves and starts the next learner (quick entry at the admissions desk)
            if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter) && !e.isShiftPressed) {
                save(next = true); true
            } else false
        },
        background = Brand.Gold50,
    ) {
        Text("Walk-in admission", fontFamily = SerifFont, fontSize = 20.sp, color = Brand.Navy900)
        Text(
            "For a learner who did not apply online. When admitted she gets an admission number, a stream, a house and the commitment fee, like everyone else.",
            color = Brand.Navy900, fontSize = 13.sp,
        )
        FieldPair(
            compact,
            { m -> SelectField("Class", EntryClass.entries.map { it.name to it.label }, cls.name, { cls = EntryClass.valueOf(it) }, m) },
            { m -> FormField("Residence", "Boarding (full boarding school)", {}, null, m, required = false) },
        )
        FieldPair(
            compact,
            { m -> FormField("Learner's full name", name, { name = it }, null, m.focusRequester(nameFocus)) },
            { m -> FormField("Date of birth", dob, { dob = it.take(10) }, null, m, placeholder = "YYYY-MM-DD") },
        )
        FieldPair(
            compact,
            { m -> FormField("LIN", lin, { lin = it }, null, m, required = false) },
            { m -> FormField("Religion", religion, { religion = it }, null, m, required = false) },
        )
        FieldPair(
            compact,
            { m -> FormField("Former school", school, { school = it }, null, m) },
            { m -> FormField("Index number", index, { index = it }, null, m, required = false) },
        )
        FieldPair(
            compact,
            { m -> FormField("Aggregate", aggregate, { aggregate = it.filter(Char::isDigit).take(2) }, null, m, required = false, keyboardType = KeyboardType.Number) },
            { m -> FormField(if (cls.level == "A' Level") "Combination" else "Division", if (cls.level == "A' Level") combination else division, { if (cls.level == "A' Level") combination = it else division = it }, null, m, required = false) },
        )
        FieldPair(
            compact,
            { m -> FormField("Parent / guardian", parent, { parent = it }, null, m) },
            { m -> FormField("Relationship", relationship, { relationship = it }, null, m, required = false) },
        )
        FieldPair(
            compact,
            { m -> FormField("Parent's NIN", parentNin, { parentNin = it }, null, m, placeholder = "CM12345678ABCD", hint = "14 characters, starting CM or CF") },
            { m -> FormField("Passport number", parentPassport, { parentPassport = it }, null, m, required = false, hint = "Only if the parent has no Ugandan national ID") },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = parentIdLater, onCheckedChange = { parentIdLater = it })
            Text("ID to follow (the parent has no NIN or passport yet)", fontSize = 13.sp, color = Brand.Navy900)
        }
        FieldPair(
            compact,
            { m -> FormField("Phone", phone, { phone = it }, null, m, placeholder = "07XX XXX XXX", keyboardType = KeyboardType.Phone) },
            { m -> FormField("Other phone", altPhone, { altPhone = it }, null, m, required = false, keyboardType = KeyboardType.Phone) },
        )
        FieldPair(
            compact,
            { m -> FormField("Email", email, { email = it }, null, m, required = false, keyboardType = KeyboardType.Email) },
            { m -> FormField("District", district, { district = it }, null, m) },
        )
        FormField("Address / village", address, { address = it }, null, required = false)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = admitNow, onCheckedChange = { admitNow = it })
            Text("Admit now (admission number, stream, house, commitment fee)", fontSize = 13.sp, color = Brand.Navy900)
        }
        if (admitNow) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = notify, onCheckedChange = { notify = it })
                Text("Send the admission SMS / email to the parent", fontSize = 13.sp, color = Brand.Navy900)
            }
        }
        error?.let { Notice(it, Brand.ErrBg, Brand.Err) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(shape = Ws.Btn,
                onClick = { save(next = false) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Brand.OkFill, contentColor = Color.White),
            ) { Text(if (busy) "Saving…" else if (admitNow) "Save and admit" else "Save for review") }
            OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { save(next = true) }, enabled = !busy) { Text("Save and add another", color = Brand.Navy900) }
            OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { onDone(null) }) { Text("Cancel", color = Brand.Navy900) }
        }
        Text("Tip: press Enter to save and start the next learner.", color = Brand.Muted, fontSize = 12.sp)
    }
}

/**
 * List builder: which learners (class, streams, houses, confirmed only), how they are grouped
 * (general list, one page per stream, one page per house), which columns, then print / PDF / Word / Excel.
 * Few columns print portrait, many print landscape with the text sized to stay readable.
 */
@Composable
private fun ListsCard(api: BwerasApi, platform: PortalPlatform, link: PrintLink?, group: ApplicantGroup, settings: AdmissionSettings?, streamsInUse: List<String>, compact: Boolean) {
    var open by remember { mutableStateOf(false) }
    var grouping by remember { mutableStateOf(ListGrouping.None) }
    var allClasses by remember { mutableStateOf(false) }
    var streams by remember(group) { mutableStateOf(emptySet<String>()) }
    var houses by remember { mutableStateOf(emptySet<String>()) }
    var only by remember { mutableStateOf(ListOnly.All) }
    var withoutBedOnly by remember { mutableStateOf(false) }
    var columns by remember { mutableStateOf(ListColumn.defaults.toSet()) }
    var sort by remember { mutableStateOf(ListSort.Name) }
    var title by remember { mutableStateOf("") }
    var signOff by remember { mutableStateOf(true) }

    val cls = group.entryClass
    val ordered = ListColumn.entries.filter { it in columns }
    val options = ListOptions(
        grouping = grouping,
        classLabel = if (allClasses) null else cls.label,
        streams = if (allClasses) emptyList() else streams.toList().sorted(),
        houses = settings?.houses?.filter { it in houses }.orEmpty(),
        only = only,
        withoutBedOnly = withoutBedOnly,
        columns = ordered,
        sort = sort,
        title = title,
        signOff = signOff,
    )
    val layout = ListLayout.of(ordered)
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf<ListFormat?>(null) }
    var savedPath by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var printNote by remember { mutableStateOf<String?>(null) }

    fun go(format: ListFormat) {
        link?.let {
            val url = api.listUrl(it, options, format)
            if (platform.isDesktopApp && format != ListFormat.Print) {
                // Office app: the list's pages in the app's own preview, with a button to save the PDF, Word or Excel file
                saving = format
                savedPath = null
                saveError = null
                printNote = null
                scope.launch {
                    try {
                        val pdf = api.download(api.listUrl(it, options, ListFormat.Pdf))
                        val file = if (format == ListFormat.Pdf) null else api.download(url)
                        val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
                        if (pages.isNullOrEmpty()) {
                            platform.saveFile(listFileName(options, format, platform), file ?: pdf)?.let { path -> savedPath = path }
                        } else {
                            AppSignals.printPreview = PrintPreview(
                                title = options.title.ifBlank { options.grouping.label } + " - " + (options.classLabel ?: "All classes"),
                                fileName = listFileName(options, ListFormat.Pdf, platform),
                                pdf = pdf,
                                pages = pages,
                                eyebrow = if (file == null) "PDF" else "${format.label} file",
                                original = file,
                                originalName = file?.let { listFileName(options, format, platform) },
                                originalLabel = file?.let { "${format.label} file" },
                            )
                        }
                    } catch (e: Throwable) {
                        saveError = friendlyError(e, "Could not make the file")
                    } finally {
                        saving = null
                    }
                }
            } else if (format == ListFormat.Print && platform.isDesktopApp) {
                // Office app: the list's PDF pages in the app's own print preview (the browser only if that fails)
                saving = format
                saveError = null
                scope.launch {
                    try {
                        val pdf = api.download(api.listUrl(it, options, ListFormat.Pdf))
                        val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
                        if (pages.isNullOrEmpty()) {
                            platform.openInNewTab(url)
                        } else {
                            AppSignals.printPreview = PrintPreview(
                                title = options.title.ifBlank { options.grouping.label } + " - " + (options.classLabel ?: "All classes"),
                                fileName = listFileName(options, ListFormat.Pdf, platform),
                                pdf = pdf,
                                pages = pages,
                            )
                        }
                    } catch (e: Throwable) {
                        saveError = friendlyError(e, "Could not prepare the print preview")
                    } finally {
                        saving = null
                    }
                }
            } else if (format == ListFormat.Print) {
                platform.openInNewTab(url)
            } else {
                platform.openUrl(url)
            }
        }
    }

    // Ctrl+P: print preview of the list as chosen here
    LaunchedEffect(AppSignals.printList, link) {
        if (AppSignals.printList && link != null) {
            AppSignals.printList = false
            if (ordered.isNotEmpty()) go(ListFormat.Print)
        }
    }

    Card(padding = 14) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Admission lists", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 16.sp)
                Text("General list, stream lists or house lists - choose who and which columns, then print or export.", color = Brand.Muted, fontSize = 12.sp)
            }
            TextButton(onClick = { open = !open }) { Text(if (open) "Hide options" else "Choose options", color = Brand.Navy900) }
        }

        if (open) {
            Label("List")
            ChipRow { ListGrouping.entries.forEach { g -> Chip(g.label, g == grouping) { grouping = g } } }

            Label("Class")
            ChipRow {
                Chip(cls.label, !allClasses) { allClasses = false }
                Chip("All classes", allClasses) { allClasses = true }
            }
            if (!allClasses && streamsInUse.isNotEmpty()) {
                Label("Streams (none ticked = all)")
                ChipRow {
                    streamsInUse.forEach { st ->
                        Chip("${cls.label} $st", st in streams) { streams = if (st in streams) streams - st else streams + st }
                    }
                }
            }
            if (settings != null) {
                Label("Houses (none ticked = all)")
                ChipRow { settings.houses.forEach { h -> Chip(h, h in houses) { houses = if (h in houses) houses - h else houses + h } } }
            }
            Label("Learners")
            ChipRow {
                ListOnly.entries.forEach { o -> Chip(o.label, o == only) { only = o } }
            }
            ChipRow {
                Chip("Only learners without a bed", withoutBedOnly) { withoutBedOnly = !withoutBedOnly }
            }
            Label("Sort by")
            ChipRow { ListSort.entries.forEach { o -> Chip(o.label, o == sort) { sort = o } } }

            Label("Columns on the list")
            val cols = ListColumn.entries
            (if (compact) cols.chunked(2) else cols.chunked(4)).forEach { rowCols ->
                Row(Modifier.fillMaxWidth()) {
                    rowCols.forEach { c ->
                        Row(Modifier.weight(1f).clickable { columns = if (c in columns) columns - c else columns + c }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = c in columns, onCheckedChange = { columns = if (c in columns) columns - c else columns + c })
                            Text(if (c == ListColumn.Number) "Number (#)" else c.label, fontSize = 13.sp, color = Brand.Navy900)
                        }
                    }
                    repeat((if (compact) 2 else 4) - rowCols.size) { Box(Modifier.weight(1f)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { columns = ListColumn.defaults.toSet() }) { Text("Usual columns", color = Brand.Navy900) }
                TextButton(onClick = { columns = setOf(ListColumn.Number, ListColumn.AdmissionNo, ListColumn.Name, ListColumn.Class, ListColumn.Signature) }) { Text("Reporting register", color = Brand.Navy900) }
                TextButton(onClick = { columns = setOf(ListColumn.Number, ListColumn.Name, ListColumn.Class, ListColumn.House, ListColumn.Parent, ListColumn.Phone) }) { Text("House list", color = Brand.Navy900) }
            }
            FormField("Heading (optional)", title, { title = it }, null, required = false, placeholder = "e.g. Reporting day register")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = signOff, onCheckedChange = { signOff = it })
                Text("Signature lines for the Director of Studies", fontSize = 13.sp, color = Brand.Navy900)
            }
        }

        Text(
            "${ordered.size} columns, prints A4 ${layout.orientationLabel}" +
                (if (layout.fontPt < 10f) " with smaller text (${(layout.fontPt * 10).toInt() / 10.0} pt)" else "") +
                (if (ordered.isEmpty()) ", tick at least one column" else ""),
            color = Brand.Muted, fontSize = 12.sp,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val ready = link != null && ordered.isNotEmpty()
            Button(shape = Ws.Btn, onClick = { go(ListFormat.Print) }, enabled = ready && saving == null, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White)) {
                Text(if (saving == ListFormat.Print) "Preparing…" else if (platform.isDesktopApp) "Print preview (Ctrl+P)" else "Print preview")
            }
            listOf(ListFormat.Pdf, ListFormat.Word, ListFormat.Excel).forEach { f ->
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { go(f) }, enabled = ready && saving == null) {
                    Text(if (saving == f) "Preparing…" else f.label, color = Brand.Navy900)
                }
            }
        }
        saveError?.let { Notice(it, Brand.ErrBg, Brand.Err) }
        savedPath?.let { path ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.OkBg).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Saved: $path", color = Brand.Ok, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { platform.openFile(path) }) { Text("Open", color = Brand.Navy900, fontWeight = FontWeight.Bold) }
                TextButton(onClick = {
                    printNote = if (platform.printFile(path)) "Sent to the printer." else {
                        platform.openFile(path)
                        "This computer could not print it directly, so it was opened - print it from there."
                    }
                }) { Text("Print", color = Brand.Navy900, fontWeight = FontWeight.Bold) }
                TextButton(onClick = { platform.showInFolder(path) }) { Text("Show in folder", color = Brand.Navy900) }
            }
            printNote?.let { Text(it, color = Brand.Muted, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

private fun noticeText(n: ParentNotice): String = when {
    n.channel == NoticeChannel.Manual -> "told by the office (call / own SMS)"
    n.delivered && n.deliveryStatus == "Delivered" -> "${n.channel.label} delivered to ${n.to}"
    n.delivered -> "${n.channel.label} sent to ${n.to}" + if (n.simulated) " (demo)" else ""
    n.deliveryStatus == "Failed" -> "${n.channel.label} to ${n.to} ${n.error?.replaceFirstChar { it.lowercase() } ?: "not delivered"}"
    else -> "${n.channel.label} to ${n.to} failed: ${n.error ?: "unknown error"}"
}

/**
 * The parent's name, phone and ID. The ID is shown only in part; the Director of Studies can show it in full for a
 * minute (each look is written in the application's history).
 */
@Composable
private fun ParentLine(app: Application, isAdmin: Boolean, revealId: (suspend () -> ug.bweranyangi.shared.model.ParentIdView)?) {
    val scope = rememberCoroutineScope()
    var full by remember(app.id) { mutableStateOf<String?>(null) }
    var problem by remember(app.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(full) { if (full != null) { delay(60_000); full = null } }
    val id = full ?: app.guardian.idText
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("${app.guardian.fullName}, ${app.guardian.phone}" + (id.takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ""), color = Brand.Muted, fontSize = 12.sp)
        if (isAdmin && revealId != null && app.guardian.idHidden && full == null) {
            Text(
                "Show ID", color = Brand.Navy900, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    scope.launch {
                        problem = null
                        runCatching { revealId() }
                            .onSuccess { v -> full = v.nin?.let { "NIN $it" } ?: v.passport?.let { "Passport $it" } }
                            .onFailure { problem = friendlyError(it) }
                    }
                },
            )
        }
    }
    problem?.let { Text(it, color = Brand.Err, fontSize = 12.sp) }
}

/** Every admission letter of the class in one PDF, for printing */
@Composable
private fun AdmissionLettersCard(api: BwerasApi, platform: PortalPlatform, group: ApplicantGroup, apps: List<Application>, onError: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val withPlace = apps.count { it.placeConfirmed && it.released == null }
    Card(padding = 14) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Admission letters", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 16.sp)
                Text(
                    "Printed for learners whose commitment fee is recorded ($withPlace in ${group.entryClass.label}), with the fees structure and the requirements list. " +
                        "Each letter has a QR code anyone can scan to check it is genuine.",
                    color = Brand.Muted, fontSize = 12.sp,
                )
            }
            ActionButton(if (busy) "Opening…" else "All ${group.entryClass.label} letters (PDF)", null, enabled = !busy && withPlace > 0) {
                busy = true
                scope.launch {
                    try {
                        val url = api.lettersUrl(api.printLink(), group)
                        if (platform.isDesktopApp) {
                            val pdf = api.download(url)
                            val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
                            if (pages.isNullOrEmpty()) platform.openInNewTab(url)
                            else AppSignals.printPreview = PrintPreview(title = "Admission letters - ${group.entryClass.label}", fileName = "Admission letters ${group.entryClass.label}.pdf", pdf = pdf, pages = pages)
                        } else platform.openInNewTab(url)
                    } catch (e: Throwable) { onError(friendlyError(e)) } finally { busy = false }
                }
            }
        }
    }
}

/** The parent chose "ID to follow": the office types the NIN (or passport number) in when it is brought to the school */
@Composable
private fun ParentIdRow(app: Application, busy: Boolean, onSave: (String, String) -> Unit) {
    if (!app.guardian.idPending) return
    var nin by remember(app.id) { mutableStateOf("") }
    var passport by remember(app.id) { mutableStateOf("") }
    val problem = ug.bweranyangi.shared.validation.ApplicationValidator.parentIdError(nin, passport)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Gold50).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Parent's ID to follow", color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(
            "${app.guardian.fullName} has no NIN or passport on this application yet. Ask for the ID before or on reporting day and record it here.",
            color = Brand.Navy900, fontSize = 12.sp,
        )
        FormField("Parent's NIN", nin, { nin = it }, null, required = false, placeholder = "CM12345678ABCD", hint = "14 characters, starting CM or CF")
        FormField("Or passport number", passport, { passport = it }, null, required = false, hint = "Only if the parent has no Ugandan national ID")
        if ((nin.isNotBlank() || passport.isNotBlank()) && problem != null) Text(problem.second, color = Brand.Err, fontSize = 12.sp)
        Button(onClick = { onSave(nin, passport) }, enabled = !busy && problem == null) { Text("Record the ID") }
    }
}

/**
 * Correct the parent's phone numbers and email (a mistyped number means no SMS reaches the parent). Opens by itself when
 * the last SMS was not delivered; can send that SMS again to the corrected number.
 */
@Composable
private fun ContactRow(app: Application, busy: Boolean, smsEnabled: Boolean, onSave: (ug.bweranyangi.shared.model.ContactRequest) -> Unit) {
    val lastSms = app.notices.filter { it.channel == NoticeChannel.Sms }.maxByOrNull { it.at }
    val failed = lastSms != null && !lastSms.delivered
    var open by remember(app.id, app.updatedAt) { mutableStateOf(failed) }
    var phone by remember(app.id, app.updatedAt) { mutableStateOf(app.guardian.phone) }
    var alt by remember(app.id, app.updatedAt) { mutableStateOf(app.guardian.altPhone.orEmpty()) }
    var email by remember(app.id, app.updatedAt) { mutableStateOf(app.guardian.email.orEmpty()) }
    var resend by remember(app.id, app.updatedAt) { mutableStateOf(failed) }
    val v = ug.bweranyangi.shared.validation.ApplicationValidator
    val problem = v.contactError(v.normalisePhone(phone.trim()), alt.trim().takeIf { it.isNotEmpty() }?.let { v.normalisePhone(it) }.orEmpty(), email.trim())
    if (!open) {
        Text(
            "Correct the parent's phone or email", color = Brand.Navy900, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { open = true },
        )
        return
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (failed) Brand.ErrBg else Brand.Navy50).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Parent's phone and email", color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(
            if (failed) "The last SMS to ${lastSms!!.to} was not delivered (${noticeText(lastSms)}). Check the number with the parent, correct it here and send the SMS again."
            else "Correct a number or email the parent gave wrongly. Each change is written in the change history.",
            color = Brand.Navy900, fontSize = 12.sp,
        )
        FormField("Phone number", phone, { phone = it.take(20) }, null, keyboardType = KeyboardType.Phone, placeholder = "0772 123456")
        FormField("Other phone number", alt, { alt = it.take(20) }, null, required = false, keyboardType = KeyboardType.Phone)
        FormField("Email", email, { email = it.take(120) }, null, required = false, keyboardType = KeyboardType.Email)
        if (lastSms != null && smsEnabled) Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = resend, onCheckedChange = { resend = it })
            Text("Send the last SMS (${lastSms.kind.label.lowercase()}) again to the number above", fontSize = 12.sp, color = Brand.Navy900)
        }
        problem?.let { Text(it, color = Brand.Err, fontSize = 12.sp) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSave(ug.bweranyangi.shared.model.ContactRequest(phone.trim(), alt.trim(), email.trim(), resendLastSms = resend && lastSms != null && smsEnabled)) },
                enabled = !busy && problem == null,
            ) { Text(if (resend && lastSms != null && smsEnabled) "Save and send again" else "Save") }
            TextButton(onClick = { open = false }) { Text("Cancel") }
        }
    }
}

/** S.5: she says she is in S.4 at Bweranyangi now. Confirmed by the students register (full platform) or by the office */
@Composable
private fun ReturningRow(app: Application, busy: Boolean, onSet: (Boolean) -> Unit) {
    val r = app.returning ?: return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (r.verified) Brand.OkBg else Brand.Gold50).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("In S.4 at Bweranyangi now, admission number ${r.admissionNumber}", color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(
                if (r.verified) "Confirmed" + (r.verifiedBy?.let { " by $it" } ?: "") else "Not yet confirmed: check her admission number against the S.4 register",
                color = if (r.verified) Brand.Ok else Brand.Navy900, fontSize = 12.sp,
            )
        }
        if (r.verified) TextButton(onClick = { onSet(false) }, enabled = !busy) { Text("Clear") }
        else Button(onClick = { onSet(true) }, enabled = !busy) { Text("Confirm") }
    }
}

/** Telling the parent the outcome (admitted / waiting list / not admitted): SMS + email if set up, otherwise the office */
@Composable
private fun ParentSection(app: Application, busy: Boolean, settings: AdmissionSettingsView?, onNotify: (Boolean) -> Unit) {
    var showMessage by remember(app.id) { mutableStateOf(false) }
    val kind = when (app.status) {
        ApplicationStatus.Admitted -> NoticeKind.Admission
        ApplicationStatus.Waitlisted -> NoticeKind.Waitlisted
        ApplicationStatus.Rejected -> NoticeKind.Regret
        else -> return
    }
    val told = app.notices.any { it.kind == kind && it.delivered }
    val canSend = settings != null && (settings.smsEnabled || (settings.emailEnabled && !app.guardian.email.isNullOrBlank()))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Message to the parent (${kind.label})", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        app.notices.filter { it.kind == kind }.forEach { n ->
            Text(
                noticeText(n).replaceFirstChar { it.uppercase() } + ", ${ParentMessages.prettyDate(n.at)}" + (n.by?.let { ", $it" } ?: ""),
                color = if (n.delivered) Brand.Ok else Brand.Err, fontSize = 13.sp,
            )
        }
        if (!told) {
            Text(
                when (kind) {
                    NoticeKind.Admission -> "Not yet told to pay the commitment fee and collect the admission letter."
                    NoticeKind.Waitlisted -> "Not yet told that she is on the waiting list."
                    else -> "Not yet told that she was not admitted."
                },
                color = Brand.Crimson, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (canSend) {
                val what = listOfNotNull("SMS".takeIf { settings?.smsEnabled == true }, "email".takeIf { settings?.emailEnabled == true && !app.guardian.email.isNullOrBlank() }).joinToString(" & ")
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { onNotify(true) }, enabled = !busy) { Text(if (told) "Send $what again" else "Send $what", color = Brand.Navy900) }
            }
            if (!told) {
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { onNotify(false) }, enabled = !busy) { Text("Mark as told", color = Brand.Navy900) }
            }
            TextButton(onClick = { showMessage = !showMessage }) { Text(if (showMessage) "Hide message" else "Show message", color = Brand.Navy900) }
        }
        if (showMessage && settings != null) {
            val (sms, subject, email) = when (kind) {
                NoticeKind.Admission -> Triple(
                    ParentMessages.admission(app, settings.settings, settings.trackUrl),
                    ParentMessages.admissionEmailSubject(app),
                    ParentMessages.admissionEmail(app, settings.settings, settings.trackUrl).text,
                )
                NoticeKind.Waitlisted -> Triple(
                    ParentMessages.waitlistSms(app, settings.trackUrl),
                    ParentMessages.waitlistEmailSubject(app),
                    ParentMessages.waitlistEmail(app, settings.trackUrl).text,
                )
                else -> Triple(ParentMessages.regretSms(app), ParentMessages.regretEmailSubject(app), ParentMessages.regretEmail(app).text)
            }
            Text("SMS", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            MessageBox(sms)
            Text("Email: $subject", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            MessageBox(email)
            if (!canSend) {
                Text(
                    "Automatic SMS / email is not set up. Send this from the office phone or email, or read it out on a call, then press \"Mark as told\".",
                    color = Brand.Muted, fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun MessageBox(text: String) {
    SelectionContainer {
        Text(
            text, color = Brand.Navy900, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Navy50).padding(12.dp),
        )
    }
}

/** Director of Studies: commitment fee amounts, deadline and bank details */
@Composable
private fun SettingsEditor(api: BwerasApi, view: AdmissionSettingsView, compact: Boolean, onSaved: (AdmissionSettingsView) -> Unit, onClose: () -> Unit) {
    val s = view.settings
    var oLevel by remember(s) { mutableStateOf(s.oLevelFeeUgx.takeIf { it > 0 }?.toString().orEmpty()) }
    var aLevel by remember(s) { mutableStateOf(s.aLevelFeeUgx.takeIf { it > 0 }?.toString().orEmpty()) }
    var deadline by remember(s) { mutableStateOf(s.deadline) }
    var days by remember(s) { mutableStateOf(s.daysToPay.toString()) }
    var bank by remember(s) { mutableStateOf(s.bankName) }
    var accountName by remember(s) { mutableStateOf(s.accountName) }
    var accountNumber by remember(s) { mutableStateOf(s.accountNumber) }
    var branch by remember(s) { mutableStateOf(s.branch) }
    var instructions by remember(s) { mutableStateOf(s.instructions) }
    var autoNotify by remember(s) { mutableStateOf(s.autoNotify) }
    var collection by remember(s) { mutableStateOf(s.collectionInstructions) }
    var capacity by remember(s) { mutableStateOf(EntryClass.entries.associate { it.label to s.capacityFor(it).toString() }) }
    var closing by remember(s) { mutableStateOf(s.closingDate) }
    var places by remember(s) { mutableStateOf(EntryClass.entries.associate { it.label to (s.placesFor(it).takeIf { n -> n > 0 }?.toString() ?: "") }) }
    var reminderDays by remember(s) { mutableStateOf(s.reminderDaysBefore.toString()) }
    var remindOnDay by remember(s) { mutableStateOf(s.remindOnDueDay) }
    var autoOffer by remember(s) { mutableStateOf(s.autoOfferWaitlist) }
    var returningFirst by remember(s) { mutableStateOf(s.returningFirst) }
    var notifyOnFee by remember(s) { mutableStateOf(s.notifyOnFee) }
    var reportingDates by remember(s) { mutableStateOf(EntryClass.entries.associate { it.label to s.reportingDates[it.label].orEmpty() }) }
    var reportingTime by remember(s) { mutableStateOf(s.reportingTime) }
    var whatToBring by remember(s) { mutableStateOf(s.whatToBring) }
    var interviewPlace by remember(s) { mutableStateOf(s.interviewPlace) }
    var interviewNote by remember(s) { mutableStateOf(s.interviewNote) }
    var smsCost by remember(s) { mutableStateOf(s.smsCostUgx.toString()) }
    var lowCredit by remember(s) { mutableStateOf(s.smsLowCreditUgx.toString()) }
    var topUpPhone by remember(s) { mutableStateOf(s.smsTopUpPhone) }
    var topUpEmail by remember(s) { mutableStateOf(s.smsTopUpEmail) }
    var reportingReminders by remember(s) { mutableStateOf(s.reportingReminders) }
    var keepMonths by remember(s) { mutableStateOf(s.deleteUnsuccessfulAfterMonths.toString()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Card {
        Text("Commitment fee settings", fontFamily = SerifFont, fontSize = 20.sp, color = Brand.Navy900)
        Text(
            "There is no application fee. When a learner is admitted, the parent is asked to pay this commitment fee at the bank. " +
                "It is counted toward the first term's fees. Changes apply to learners admitted from now on.",
            color = Brand.Navy900, fontSize = 13.sp,
        )
        FieldPair(
            compact,
            { m -> FormField("O' Level fee (S.1-S.4), UGX", oLevel, { oLevel = it.filter(Char::isDigit) }, null, m, keyboardType = KeyboardType.Number) },
            { m -> FormField("A' Level fee (S.5-S.6), UGX", aLevel, { aLevel = it.filter(Char::isDigit) }, null, m, keyboardType = KeyboardType.Number) },
        )
        FieldPair(
            compact,
            { m -> FormField("Pay by (fixed date)", deadline, { deadline = it.take(10) }, null, m, placeholder = "YYYY-MM-DD", required = false, hint = "Leave blank to use the number of days") },
            { m -> FormField("Or days after admission", days, { days = it.filter(Char::isDigit).take(3) }, null, m, keyboardType = KeyboardType.Number) },
        )
        FieldPair(
            compact,
            { m -> FormField("Bank", bank, { bank = it }, null, m, placeholder = "e.g. Stanbic Bank") },
            { m -> FormField("Branch", branch, { branch = it }, null, m, required = false) },
        )
        FieldPair(
            compact,
            { m -> FormField("Account name", accountName, { accountName = it }, null, m) },
            { m -> FormField("Account number", accountNumber, { accountNumber = it }, null, m) },
        )
        FormField("Payment instructions", instructions, { instructions = it }, null, required = false, singleLine = false)
        FormField("Collecting the admission letter", collection, { collection = it }, null, required = false, singleLine = false, hint = "Where and when parents bring the bank receipt to collect the admission letter")
        Text("Closing date and places", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 15.sp)
        Text(
            "S.1 and S.5 applications after the closing date are still received, but marked LATE and the parent is told so. " +
                "When a class has as many admitted learners as places, more cannot be admitted - use the waiting list.",
            color = Brand.Navy900, fontSize = 13.sp,
        )
        FormField("Closing date for S.1 and S.5 applications", closing, { closing = it.take(10) }, null, required = false, placeholder = "YYYY-MM-DD", hint = "Leave blank for no closing date")
        EntryClass.entries.chunked(2).forEach { pair ->
            FieldPair(
                compact,
                { m -> FormField("${pair[0].label} places", places[pair[0].label].orEmpty(), { v -> places = places + (pair[0].label to v.filter(Char::isDigit).take(4)) }, null, m, required = false, keyboardType = KeyboardType.Number, hint = "Blank = no limit") },
                { m -> FormField("${pair[1].label} places", places[pair[1].label].orEmpty(), { v -> places = places + (pair[1].label to v.filter(Char::isDigit).take(4)) }, null, m, required = false, keyboardType = KeyboardType.Number, hint = "Blank = no limit") },
            )
        }

        Text("Streams", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 15.sp)
        Text(
            "Admitted learners get a stream, a house and a room automatically (houses, rooms and beds are set in Dormitories). " +
                "Streams are not fixed - a new stream (A, B, C…) opens when the others reach the maximum below. " +
                "When admissions close, use \"Balance streams\" to share the class evenly.",
            color = Brand.Navy900, fontSize = 13.sp,
        )
        EntryClass.entries.chunked(2).forEach { pair ->
            FieldPair(
                compact,
                { m -> FormField("${pair[0].label}: most learners per stream", capacity[pair[0].label].orEmpty(), { v -> capacity = capacity + (pair[0].label to v.filter(Char::isDigit).take(3)) }, null, m, keyboardType = KeyboardType.Number) },
                { m -> FormField("${pair[1].label}: most learners per stream", capacity[pair[1].label].orEmpty(), { v -> capacity = capacity + (pair[1].label to v.filter(Char::isDigit).take(3)) }, null, m, keyboardType = KeyboardType.Number) },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = autoNotify, onCheckedChange = { autoNotify = it })
            Text(
                if (view.smsEnabled || view.emailEnabled) "Send the SMS and email to the parent automatically when a learner is admitted"
                else "Send the SMS and email automatically when admitting (not set up on the server yet, so the office tells parents)",
                fontSize = 13.sp, color = Brand.Navy900,
            )
        }

        Text("Reminders and the waiting list", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 15.sp)
        Text(
            "Parents who have not paid the commitment fee get an SMS reminder before the deadline and on the day (between 8 am and 7 pm, at most one of each). " +
                "After the deadline the Director of Studies can release unpaid places and offer them to the waiting list.",
            color = Brand.Navy900, fontSize = 13.sp,
        )
        FieldPair(
            compact,
            { m -> FormField("Remind this many days before the deadline", reminderDays, { reminderDays = it.filter(Char::isDigit).take(2) }, null, m, keyboardType = KeyboardType.Number, hint = "0 = no early reminder") },
            { m -> FormField("SMS price per page, UGX", smsCost, { smsCost = it.filter(Char::isDigit).take(4) }, null, m, keyboardType = KeyboardType.Number, hint = "Used to show what a group message costs") },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = remindOnDay, onCheckedChange = { remindOnDay = it })
            Text("Also remind on the deadline day", fontSize = 13.sp, color = Brand.Navy900)
        }
        FieldPair(
            compact,
            { m -> FormField("Warn when SMS credit falls below, UGX", lowCredit, { lowCredit = it.filter(Char::isDigit).take(8) }, null, m, keyboardType = KeyboardType.Number, hint = "An SMS and email to whoever tops up Africa's Talking, and a notice on this dashboard; 0 = never") },
            { _ -> },
        )
        FieldPair(
            compact,
            { m -> FormField("Who tops up SMS credit: phone", topUpPhone, { topUpPhone = it.take(20) }, null, m, required = false, keyboardType = KeyboardType.Phone, hint = "Blank = the Director of Studies") },
            { m -> FormField("Who tops up SMS credit: email", topUpEmail, { topUpEmail = it.take(120) }, null, m, required = false, keyboardType = KeyboardType.Email) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = notifyOnFee, onCheckedChange = { notifyOnFee = it })
            Text("When the fee is recorded, tell the parent the place is confirmed, with the reporting date and what to bring", fontSize = 13.sp, color = Brand.Navy900)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = autoOffer, onCheckedChange = { autoOffer = it })
            Text("When a place is released, admit the next learner on the waiting list automatically", fontSize = 13.sp, color = Brand.Navy900)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = returningFirst, onCheckedChange = { returningFirst = it })
            Text("S.5: girls in S.4 at Bweranyangi now come first on the waiting list and in lists sorted by results", fontSize = 13.sp, color = Brand.Navy900)
        }

        Text("Reporting day", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 15.sp)
        Text("Parents see this on the tracking page and in the message that confirms the place.", color = Brand.Navy900, fontSize = 13.sp)
        EntryClass.entries.chunked(2).forEach { pair ->
            FieldPair(
                compact,
                { m -> FormField("${pair[0].label} reporting date", reportingDates[pair[0].label].orEmpty(), { v -> reportingDates = reportingDates + (pair[0].label to v.take(10)) }, null, m, required = false, placeholder = "YYYY-MM-DD") },
                { m -> FormField("${pair[1].label} reporting date", reportingDates[pair[1].label].orEmpty(), { v -> reportingDates = reportingDates + (pair[1].label to v.take(10)) }, null, m, required = false, placeholder = "YYYY-MM-DD") },
            )
        }
        FormField("Reporting time", reportingTime, { reportingTime = it.take(60) }, null, required = false)
        FormField("What to bring (one item per line)", whatToBring, { whatToBring = it.take(1500) }, null, required = false, singleLine = false)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = reportingReminders, onCheckedChange = { reportingReminders = it })
            Text(
                "Remind the parents of confirmed girls 7 days and 2 days before reporting day, with the date, the time and her own list of what to bring",
                fontSize = 13.sp, color = Brand.Navy900,
            )
        }

        Text("Interviews and tests", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 15.sp)
        FieldPair(
            compact,
            { m -> FormField("Usual place", interviewPlace, { interviewPlace = it.take(80) }, null, m, required = false) },
            { m -> FormField("Usual note for the parent", interviewNote, { interviewNote = it.take(240) }, null, m, required = false) },
        )

        Text("Old applications", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 15.sp)
        Text(
            "Applications that did not end in a place (not admitted, waiting list, released places, unsent drafts) are deleted with their " +
                "uploaded result slips, parents' ID numbers and history, this many months after they last changed. Girls who were admitted are never deleted.",
            color = Brand.Navy900, fontSize = 13.sp,
        )
        FieldPair(
            compact,
            { m -> FormField("Delete them after (months)", keepMonths, { keepMonths = it.filter(Char::isDigit).take(2) }, null, m, keyboardType = KeyboardType.Number, hint = "0 = keep them; 12 is usual") },
            { m -> CleanupStatus(api, s, m) },
        )

        error?.let { Notice(it, Brand.ErrBg, Brand.Err) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(shape = Ws.Btn,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            onSaved(
                                api.saveAdmissionSettings(
                                    s.copy(
                                        oLevelFeeUgx = oLevel.toLongOrNull() ?: 0, aLevelFeeUgx = aLevel.toLongOrNull() ?: 0,
                                        deadline = deadline.trim(), daysToPay = days.toIntOrNull() ?: 14,
                                        bankName = bank, accountName = accountName, accountNumber = accountNumber, branch = branch,
                                        instructions = instructions, collectionInstructions = collection, autoNotify = autoNotify,
                                        streamCapacity = capacity.mapValues { (_, v) -> (v.toIntOrNull() ?: 100).coerceIn(10, 500) },
                                        closingDate = closing.trim(),
                                        places = places.mapValues { (_, v) -> v.toIntOrNull() ?: 0 }.filterValues { it > 0 },
                                        reminderDaysBefore = (reminderDays.toIntOrNull() ?: 3).coerceIn(0, 30),
                                        remindOnDueDay = remindOnDay, autoOfferWaitlist = autoOffer, notifyOnFee = notifyOnFee, returningFirst = returningFirst,
                                        reportingDates = reportingDates.mapValues { (_, v) -> v.trim() }.filterValues { it.isNotEmpty() },
                                        reportingTime = reportingTime.trim().ifEmpty { "8:00 am to 5:00 pm" },
                                        whatToBring = whatToBring.trim(), interviewPlace = interviewPlace.trim().ifEmpty { "Admissions Office" },
                                        interviewNote = interviewNote.trim(), smsCostUgx = smsCost.toLongOrNull() ?: 30,
                                        smsLowCreditUgx = (lowCredit.toLongOrNull() ?: 30_000).coerceIn(0, 10_000_000),
                                        smsTopUpPhone = topUpPhone.trim(), smsTopUpEmail = topUpEmail.trim(),
                                        reportingReminders = reportingReminders,
                                        deleteUnsuccessfulAfterMonths = (keepMonths.toIntOrNull() ?: 12).coerceIn(0, 60),
                                    ),
                                ),
                            )
                        } catch (e: Throwable) {
                            error = e.message ?: "Could not save"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
            ) { Text(if (busy) "Saving…" else "Save settings") }
            if (s.isComplete) OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = onClose) { Text("Close", color = Brand.Navy900) }
        }
        HorizontalDivider(color = Brand.Navy100)
        ChangeHistorySection("Settings history: who changed fees, deadlines, places and bank details", s) { api.settingsHistory() }
    }
}

/** What the clean-out of old applications will delete next, when it last ran, and "Delete them now" */
@Composable
private fun CleanupStatus(api: BwerasApi, settings: AdmissionSettings, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    var info by remember(settings) { mutableStateOf<ug.bweranyangi.shared.model.CleanupInfo?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(settings) { runCatching { api.cleanupInfo() }.onSuccess { info = it }.onFailure { problem = friendlyError(it) } }
    Column(modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val i = info
        when {
            i == null -> Text(problem ?: "Checking…", color = if (problem != null) Brand.Err else Brand.Muted, fontSize = 12.sp)
            i.months == 0 -> Text("Switched off: nothing is deleted.", color = Brand.Muted, fontSize = 12.sp)
            i.due == 0 -> Text("Nothing is due for deletion now (checked once a day).", color = Brand.Muted, fontSize = 12.sp)
            else -> Text(
                "${i.due} application${if (i.due == 1) " is" else "s are"} due for deletion (" + i.dueByClass.joinToString(", ") { "${it.label}: ${it.count}" } + "). They are deleted automatically within a day.",
                color = Brand.Navy900, fontSize = 12.sp,
            )
        }
        i?.lastRunAt?.let { Text("Last deleted: ${i.lastDeleted} on ${ParentMessages.prettyDate(it)}", color = Brand.Muted, fontSize = 12.sp) }
        if (i != null && i.due > 0) {
            if (!confirm) Text("Delete them now", color = Brand.Err, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { confirm = true })
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Delete ${i.due} for good? This cannot be undone.", color = Brand.Err, fontSize = 12.sp)
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        runCatching { api.runCleanup() }.onSuccess { info = it; confirm = false }.onFailure { problem = friendlyError(it) }
                        busy = false
                    }
                }) { Text(if (busy) "Deleting…" else "Delete", color = Brand.Err) }
                TextButton(onClick = { confirm = false }) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun GroupHeading(text: String) {
    Text(text, color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

/** One category button: class, name, and how many applications (waiting for review) */
@Composable
private fun GroupButton(g: ApplicantGroup, selected: Boolean, stats: ApplicationStats?, large: Boolean, compact: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(if (selected) Brand.Fill else if (large) Brand.Navy50 else Brand.Surface)
            .border(1.dp, if (selected) Brand.Fill else Brand.Navy100, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = if (large) 14.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                g.entryClass.label,
                color = if (selected) Brand.Gold else Brand.Navy900,
                fontFamily = SerifFont,
                fontSize = if (large) 26.sp else 18.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                stats?.total?.toString() ?: "-",
                color = if (selected) Color.White else Brand.Navy900,
                fontWeight = FontWeight.Bold, fontSize = if (large) 20.sp else 15.sp,
            )
        }
        if (large || !compact) {
            Text(if (large) "${g.label}, ${g.note}" else g.label, color = if (selected) Brand.Navy100 else Brand.Muted, fontSize = 12.sp)
        }
        val waiting = stats?.pendingReview ?: 0
        if (waiting > 0) {
            Text("$waiting to review", color = if (selected) Brand.Gold else Brand.Crimson, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        val admitted = stats?.admitted ?: 0
        if (admitted > 0) {
            Text("${stats?.confirmed ?: 0} of $admitted places confirmed", color = if (selected) Brand.Navy100 else Brand.Ok, fontSize = 12.sp)
        }
    }
}

/** e.g. "Stream lists - S.1 - 2026-11-19.pdf" */
internal fun listFileName(options: ListOptions, format: ListFormat, platform: PortalPlatform): String {
    val today = platform.today().let { isoDate(it.year, it.month, it.day) }
    val title = options.title.ifBlank { options.grouping.label }
    val cls = options.classLabel ?: "All classes"
    val safe = "$title - $cls - $today".replace(Regex("""[\\/:*?"<>|]"""), "-").replace(Regex("\\s+"), " ").trim()
    return "$safe.${format.key}"
}

/** "result slip" (S.1, S.5) or "report card" (transfers) */
private fun documentLabel(app: Application): String = if (app.entryClass.isTransfer) "report card" else "result slip"

/**
 * "Are you sure?" before a decision that reaches the parent: who, what happens, and the exact SMS / email
 * that will go out. Staff can confirm with or without sending; nothing is sent until they press confirm.
 */
@Composable
private fun DecisionConfirmDialog(
    app: Application,
    status: ApplicationStatus,
    settings: AdmissionSettingsView?,
    today: String,
    onConfirm: (send: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val s = settings?.settings ?: AdmissionSettings()
    val track = settings?.trackUrl ?: "/track"
    val name = app.learner.fullName.trim()
    val canSend = settings != null && s.autoNotify && (settings.smsEnabled || settings.emailEnabled || settings.simulated)
    var send by remember { mutableStateOf(canSend) }

    val (title, verb, colour) = when (status) {
        ApplicationStatus.Admitted -> Triple("Admit $name?", "Admit", Brand.OkFill)
        ApplicationStatus.Waitlisted -> Triple("Put $name on the waiting list?", "Put on waiting list", Brand.Fill)
        else -> Triple("Mark $name as not admitted?", "Mark not admitted", Brand.ErrFill)
    }
    // The real message text (for admission: the fee and deadline as they will be set now)
    val due = s.deadline.ifBlank { addDays(today, s.daysToPay) }
    val sms = when (status) {
        ApplicationStatus.Admitted -> ParentMessages.admission(app.copy(commitmentFee = CommitmentFee(s.feeFor(app.entryClass), due)), s, track)
        ApplicationStatus.Waitlisted -> ParentMessages.waitlistSms(app, track)
        else -> ParentMessages.regretSms(app)
    }
    val subject = when (status) {
        ApplicationStatus.Admitted -> ParentMessages.admissionEmailSubject(app)
        ApplicationStatus.Waitlisted -> ParentMessages.waitlistEmailSubject(app)
        else -> ParentMessages.regretEmailSubject(app)
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title, color = Brand.Navy900, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${app.entryClass.label}, Ref ${app.id}" + (app.ple?.aggregate?.let { ", Aggregate $it" } ?: "") +
                        ", Parent: ${app.guardian.fullName}",
                    color = Brand.Muted, fontSize = 13.sp,
                )
                when (status) {
                    ApplicationStatus.Admitted -> Text(
                        "She gets an admission number, a stream and a house. Commitment fee: ${ParentMessages.ugx(s.feeFor(app.entryClass))}, due ${ParentMessages.prettyDate(due)}.",
                        color = Brand.Navy900, fontSize = 14.sp,
                    )
                    ApplicationStatus.Waitlisted -> Text("She can be admitted later if a place becomes free.", color = Brand.Navy900, fontSize = 14.sp)
                    else -> Text("The application is closed as not admitted.", color = Brand.Navy900, fontSize = 14.sp)
                }
                if (canSend) {
                    Row(Modifier.clickable { send = !send }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = send, onCheckedChange = { send = it })
                        Text("Send the parent an SMS and email now", color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    if (send) {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Gold50).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("SMS to ${app.guardian.phone} (${sms.length} characters):", color = Brand.Muted, fontSize = 12.sp)
                            Text(sms, color = Brand.Navy900, fontSize = 13.sp)
                            Text(
                                app.guardian.email?.takeIf { it.isNotBlank() }?.let { "Email to $it - \"$subject\"" } ?: "No email address given: SMS only.",
                                color = Brand.Muted, fontSize = 12.sp,
                            )
                            if (settings?.simulated == true) Text("Demo: messages go to the demo phone and inbox, not to the parent.", color = Brand.Muted, fontSize = 12.sp)
                        }
                    } else {
                        Text("Nothing will be sent. You can send the message later from the parent section.", color = Brand.Muted, fontSize = 13.sp)
                    }
                } else {
                    Text(
                        "Messages are not sent automatically (SMS / email are switched off in Settings). You can tell the parent later from the parent section.",
                        color = Brand.Muted, fontSize = 13.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(shape = Ws.Btn, onClick = { onConfirm(canSend && send) }, colors = ButtonDefaults.buttonColors(containerColor = colour, contentColor = Color.White)) {
                Text(if (canSend && send) "$verb and send" else verb)
            }
        },
        dismissButton = { OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = onCancel) { Text("Cancel", color = Brand.Navy900) } },
        containerColor = Brand.Surface,
    )
}

/** YYYY-MM-DD plus [days] (calendar arithmetic without a date library) */
internal fun addDays(iso: String, days: Int): String {
    val p = iso.split("-").mapNotNull { it.toIntOrNull() }
    if (p.size != 3) return iso
    var (y, m, d) = Triple(p[0], p[1], p[2])
    fun len(y: Int, m: Int) = when (m) { 2 -> if (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
    repeat(days.coerceAtLeast(0)) {
        d++
        if (d > len(y, m)) { d = 1; m++; if (m > 12) { m = 1; y++ } }
    }
    return isoDate(y, m, d)
}

/**
 * A message to the parent that has not reached them: the last SMS or email of some kind was not delivered and none
 * of that kind went through after it (the server tries an SMS again by itself for two days).
 */
internal fun Application.hasUndelivered(): Boolean =
    notices.filter { !it.simulated && it.channel != NoticeChannel.Manual }.groupBy { it.kind to it.channel }.values
        .any { list -> !list.maxBy { it.at }.delivered }
