package ug.bweranyangi.server.admissions

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.website.WebItemsTable
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.model.AdmissionsReport
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationSource
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.CountRow
import ug.bweranyangi.shared.model.CleanupInfo
import ug.bweranyangi.shared.model.NotTakenUpRow
import ug.bweranyangi.shared.model.DuplicateHint
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.FollowUpMessages
import ug.bweranyangi.shared.model.GradeSpread
import ug.bweranyangi.shared.model.GroupAudience
import ug.bweranyangi.shared.model.GroupMessageLog
import ug.bweranyangi.shared.model.GroupMessagePreview
import ug.bweranyangi.shared.model.GroupMessageRequest
import ug.bweranyangi.shared.model.Interview
import ug.bweranyangi.shared.model.InterviewRequest
import ug.bweranyangi.shared.model.InterviewResultRequest
import ug.bweranyangi.shared.model.NoticeKind
import ug.bweranyangi.shared.model.ReleaseOverdueRequest
import ug.bweranyangi.shared.model.ReleaseReason
import ug.bweranyangi.shared.model.ReleaseRequest
import ug.bweranyangi.shared.model.ReleaseResult
import ug.bweranyangi.shared.model.ReleasedPlace
import ug.bweranyangi.shared.model.ReportClassRow
import ug.bweranyangi.shared.model.SmsPages
import ug.bweranyangi.shared.model.Sms
import ug.bweranyangi.shared.model.WaitingListView
import ug.bweranyangi.shared.school.Admissions

/**
 * What happens after the decision: commitment fee reminders, releasing unpaid places and offering them to the
 * waiting list, possible duplicates, reporting day, interviews for transfers, messages to a group of parents and
 * the admissions report.
 */
class FollowUpService(
    private val repo: ApplicationRepository,
    private val service: AdmissionsService,
    private val notifier: ParentNotifier,
    private val db: Database,
    /** The time in Kampala (changeable in tests) */
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now(KAMPALA) },
    /** Sends one SMS again (tests replace it); the parent notifier when not given */
    private val resendSms: (suspend (Application, NoticeKind, String, String) -> ug.bweranyangi.shared.model.ParentNotice?)? = null,
) {
    private val log = LoggerFactory.getLogger("AdmissionsFollowUp")

    private fun today(): String = clock().toLocalDate().toString()
    private fun now(): String = Instant.now().toString()
    private fun all(): List<Application> = repo.list(EntryClass.entries)

    // ======================================================================== commitment fee reminders

    @Volatile private var lastReminderRun = 0L

    /**
     * Sends the reminders that are due: [AdmissionSettings.reminderDaysBefore] days before the deadline, and on the day.
     * Only between 8 am and 7 pm Kampala time, once per reminder per learner. Runs every hour and when staff open the
     * dashboard ([force] = false: at most every 30 minutes). Returns how many parents were reminded.
     */
    /**
     * SMS that were not delivered (no network, provider down) are sent again with the same text: once an hour,
     * 8 am to 7 pm, at most 3 more times, for two days after the first failure. A later delivered SMS of the same
     * kind (sent again by the office) stops the retries. Returns how many went through.
     */
    suspend fun retryFailedSms(): Int {
        if (clock().hour !in 8..18) return 0
        val cutoff = clock().minusHours(48).toInstant().toString()
        var delivered = 0
        for (app in all()) {
            val sms = app.notices.filter { it.channel == ug.bweranyangi.shared.model.NoticeChannel.Sms && !it.simulated }
            for ((kind, list) in sms.groupBy { it.kind }) {
                val lastOk = list.filter { it.delivered }.maxOfOrNull { it.at } ?: ""
                val failed = list.filter { !it.delivered && it.at > lastOk }
                if (failed.isEmpty() || failed.minOf { it.at } < cutoff || failed.count { it.by == RETRY_BY } >= 3) continue
                val last = failed.maxBy { it.at }
                val n = (resendSms ?: notifier::smsAgain)(app, kind, last.message, RETRY_BY) ?: return delivered
                service.addNotices(app.id, listOf(n))
                if (n.delivered) delivered++
            }
        }
        if (delivered > 0) log.info("{} SMS delivered on an automatic retry", delivered)
        return delivered
    }

    suspend fun sendFeeReminders(force: Boolean = false): Int {
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastReminderRun < 30 * 60_000L) return 0
        lastReminderRun = nowMs
        if (!notifier.anyEnabled) return 0
        val hour = clock().hour
        if (hour !in 8..18) return 0
        val s = service.settings()
        val today = today()
        var sent = 0
        for (app in all().filter { it.status == ApplicationStatus.Admitted && !it.placeConfirmed }) {
            val fee = app.commitmentFee ?: continue
            val due = fee.dueDate.takeIf { it.length == 10 } ?: continue
            val key = when {
                s.remindOnDueDay && today == due && "due" !in fee.reminders -> "due"
                s.reminderDaysBefore > 0 && today < due && "before" !in fee.reminders && "due" !in fee.reminders &&
                    LocalDate.parse(due).minusDays(s.reminderDaysBefore.toLong()).toString() <= today &&
                    !toldRecently(app) -> "before"
                else -> null
            } ?: continue
            val notices = notifier.custom(
                app, NoticeKind.FeeReminder,
                FollowUpMessages.feeReminderSms(app, s, service.trackUrl, today = key == "due"),
                FollowUpMessages.feeReminderEmail(app, s, service.trackUrl, today = key == "due"),
                by = null,
            )
            val latest = repo.find(app.id) ?: continue
            repo.save(
                latest.copy(
                    commitmentFee = latest.commitmentFee?.copy(reminders = latest.commitmentFee!!.reminders + key),
                    notices = latest.notices + notices,
                    updatedAt = now(),
                ),
            )
            if (notices.any { it.delivered }) sent++
        }
        if (sent > 0) log.info("Sent {} commitment fee reminder(s)", sent)
        return sent
    }

    /** The admission message went out less than 2 days ago: no "before" reminder yet */
    private fun toldRecently(app: Application): Boolean {
        val told = app.notices.filter { it.kind == NoticeKind.Admission }.maxOfOrNull { it.at } ?: return false
        return runCatching { Instant.parse(told).isAfter(Instant.now().minusSeconds(2 * 24 * 3600)) }.getOrDefault(false)
    }

    // ======================================================================== reporting day reminders

    @Volatile private var lastReportingRun = 0L

    /**
     * Reminds the parents of confirmed girls who have not reported: 7 days before reporting day (not when the place was
     * confirmed in the last 2 days, since that message had the date) and 2 days before. SMS and email, 8 am to 7 pm,
     * once each per reporting date (a new date brings new reminders). Returns how many parents were reminded.
     */
    suspend fun sendReportingReminders(force: Boolean = false): Int {
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastReportingRun < 30 * 60_000L) return 0
        lastReportingRun = nowMs
        val s = service.settings()
        if (!s.reportingReminders || !notifier.anyEnabled) return 0
        if (clock().hour !in 8..18) return 0
        val today = clock().toLocalDate()
        var sent = 0
        for (app in all().filter { it.placeConfirmed && it.reportedAt == null && it.released == null }) {
            val r = s.reportingFor(app.entryClass)
            val day = runCatching { LocalDate.parse(r.date) }.getOrNull() ?: continue
            val left = java.time.temporal.ChronoUnit.DAYS.between(today, day)
            val k7 = "${r.date}:7"
            val k2 = "${r.date}:2"
            val key = when {
                left in 0..2 && k2 !in app.reportingReminders -> k2
                left in 3..7 && k7 !in app.reportingReminders && k2 !in app.reportingReminders && !confirmedRecently(app) -> k7
                else -> null
            } ?: continue
            val notices = notifier.custom(
                app, NoticeKind.ReportingReminder,
                FollowUpMessages.reportingReminderSms(app, r),
                FollowUpMessages.reportingReminderEmail(app, r, s),
                by = null,
            )
            val latest = repo.find(app.id) ?: continue
            repo.save(latest.copy(reportingReminders = latest.reportingReminders + key, notices = latest.notices + notices, updatedAt = now()))
            if (notices.any { it.delivered }) sent++
        }
        if (sent > 0) log.info("Sent {} reporting day reminder(s)", sent)
        return sent
    }

    /** The place-confirmed message (with the reporting date) went out less than 2 days ago */
    private fun confirmedRecently(app: Application): Boolean {
        val told = app.notices.filter { it.kind == NoticeKind.Confirmed }.maxOfOrNull { it.at } ?: return false
        return runCatching { Instant.parse(told).isAfter(Instant.now().minusSeconds(2 * 24 * 3600)) }.getOrDefault(false)
    }

    // ======================================================================== clean-out of old applications

    @Volatile private var lastCleanupRun = 0L

    /** Did not end in a place: not admitted, on the waiting list, a released place, or a draft never sent */
    private fun unsuccessful(a: Application) =
        a.released != null || a.status == ApplicationStatus.Rejected || a.status == ApplicationStatus.Waitlisted || a.status == ApplicationStatus.Draft

    /** Applications the clean-out would delete now: unsuccessful, and last changed more than [months] months ago */
    fun cleanupDue(months: Int = service.settings().deleteUnsuccessfulAfterMonths): List<Application> {
        if (months <= 0) return emptyList()
        val cutoff = clock().minusMonths(months.toLong()).toInstant()
        return all().filter { a -> unsuccessful(a) && runCatching { Instant.parse(a.updatedAt).isBefore(cutoff) }.getOrDefault(false) }
    }

    fun cleanupInfo(): CleanupInfo {
        val months = service.settings().deleteUnsuccessfulAfterMonths
        val due = cleanupDue(months)
        val last = ChangeHistory.list(db, CLEANUP_SUBJECT, 1).firstOrNull()
        return CleanupInfo(
            months = months,
            due = due.size,
            dueByClass = due.groupBy { it.entryClass }.toSortedMap().map { (c, v) -> CountRow(c.label, v.size) },
            lastRunAt = last?.at,
            lastDeleted = last?.action?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() } ?: 0,
        )
    }

    /**
     * Deletes the applications that are due (records, uploaded files and history), and notes how many in the clean-out
     * history (no names). Automatic runs ([force] = false) happen at most once a day. Returns how many were deleted.
     */
    fun cleanOut(by: String, force: Boolean = false): Int {
        val nowMs = System.currentTimeMillis()
        if (!force && nowMs - lastCleanupRun < 20 * 3600_000L) return 0
        lastCleanupRun = nowMs
        val months = service.settings().deleteUnsuccessfulAfterMonths
        val due = cleanupDue(months)
        if (due.isEmpty()) return 0
        val n = service.deleteApplications(due.map { it.id })
        val byClass = due.groupBy { it.entryClass }.toSortedMap().entries.joinToString(", ") { (c, v) -> "${c.label}: ${v.size}" }
        ChangeHistory.note(db, CLEANUP_SUBJECT, by, "Deleted $n application${if (n == 1) "" else "s"} that did not end in a place ($byClass), last changed more than $months months ago")
        log.info("Clean-out: deleted {} old applications ({})", n, byClass)
        return n
    }

    // ======================================================================== releasing a place, the waiting list

    /** The waiting list in the order places are offered: on time before late, best results first (transfers: first come) */
    fun waitingOrder(cls: EntryClass): List<Application> {
        val waiting = repo.list(listOf(cls)).filter { it.status == ApplicationStatus.Waitlisted }
        return if (cls.isMainIntake) {
            waiting.sortedWith(
                compareBy<Application> { it.late }
                    .thenBy { !(service.settings().returningFirst && it.returning != null) }
                    .thenBy { it.score ?: 99 }.thenBy { it.createdAt },
            )
        } else {
            waiting.sortedWith(compareBy<Application> { it.late }.thenBy { it.createdAt })
        }
    }

    fun waitingList(cls: EntryClass): WaitingListView {
        val apps = repo.list(listOf(cls))
        return WaitingListView(
            classLabel = cls.label,
            order = waitingOrder(cls).map { it.id },
            places = service.settings().placesFor(cls),
            admitted = apps.count { it.status == ApplicationStatus.Admitted },
        )
    }

    /** Gives up an admitted learner's place (fee not paid, parent withdrew). Her bed and stream are freed. */
    suspend fun release(id: String, r: ReleaseRequest, by: UserProfile): ReleaseResult {
        val app = repo.find(id) ?: throw BadRequestException("Application not found")
        if (app.status != ApplicationStatus.Admitted) throw BadRequestException("Only an admitted learner's place can be released")
        if (app.placeConfirmed) throw BadRequestException("The commitment fee has been received. The Director of Studies must undo the receipt first.")
        val reasonText = listOfNotNull(r.reason.label, r.note?.trim()?.takeIf { it.isNotEmpty() }).joinToString(": ")
        service.decide(id, ApplicationStatus.Rejected, "Place released - $reasonText (${by.fullName})", by, notifyParent = false)
        val freed = repo.find(id)!!
        var saved = repo.save(
            freed.copy(
                released = ReleasedPlace(r.reason, r.note?.trim()?.takeIf { it.isNotEmpty() }, app.admissionNumber, now(), by.fullName),
                updatedAt = now(),
            ),
        )
        if (r.notifyParent && notifier.anyEnabled) {
            val notices = notifier.custom(saved, NoticeKind.PlaceReleased, FollowUpMessages.releasedSms(saved, r.reason), FollowUpMessages.releasedEmail(saved, r.reason), by.fullName)
            saved = service.addNotices(saved.id, notices) ?: saved
        }
        log.info("{} released the {} place of {} ({})", by.username, app.entryClass.label, app.id, r.reason)
        val offered = if (r.offerNext || service.settings().autoOfferWaitlist) offerNext(app.entryClass, by, 1) else emptyList()
        return ReleaseResult(listOf(saved.id), offered)
    }

    /** Releases every place in the class whose fee is past the deadline (Director of Studies) */
    suspend fun releaseOverdue(cls: EntryClass, r: ReleaseOverdueRequest, by: UserProfile): ReleaseResult {
        if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can release overdue places")
        val today = today()
        val overdue = repo.list(listOf(cls)).filter {
            it.status == ApplicationStatus.Admitted && !it.placeConfirmed && (it.commitmentFee?.dueDate ?: "9999") < today
        }
        val released = overdue.map { release(it.id, ReleaseRequest(ReleaseReason.FeeNotPaid, null, r.notifyParent, offerNext = false), by).released }.flatten()
        val offered = if ((r.offerNext || service.settings().autoOfferWaitlist) && released.isNotEmpty()) offerNext(cls, by, released.size) else emptyList()
        return ReleaseResult(released, offered)
    }

    /**
     * Admits the next learner(s) on the waiting list. With places set for the class, never more than the free places;
     * without, [count] learners. The parent is told as for any admission.
     */
    suspend fun offerNext(cls: EntryClass, by: UserProfile, count: Int = 1): List<String> {
        val view = waitingList(cls)
        val n = minOf(count, view.freePlaces ?: count)
        if (n <= 0) {
            if (view.freePlaces == 0) throw BadRequestException("There is no free ${cls.label} place: all ${view.places} places are taken.")
            return emptyList()
        }
        val next = waitingOrder(cls).take(n)
        if (next.isEmpty()) throw BadRequestException("Nobody is on the ${cls.label} waiting list.")
        return next.mapNotNull { a ->
            service.decide(a.id, ApplicationStatus.Admitted, "Offered a place from the waiting list by ${by.fullName}", by, notifyParent = true)?.id
        }.also { log.info("{} offered {} {} place(s) from the waiting list", by.username, it.size, cls.label) }
    }

    // ======================================================================== possible duplicates

    /**
     * Applications in [cls] that look like another application in the same intake: same LIN, same exam index number,
     * same name and date of birth, or same parent phone and date of birth. Shown to staff; nothing is refused here.
     */
    fun duplicates(cls: EntryClass): Map<String, List<DuplicateHint>> {
        val everyone = all()
        fun intake(a: Application) = a.id.substringBeforeLast('-')
        fun nameKey(a: Application) = a.learner.fullName.uppercase().split(Regex("[^A-Z]+")).filter { it.length > 1 }.sorted().joinToString(" ")
        val keys: List<Pair<String, (Application) -> String?>> = listOf(
            "Same LIN" to { a -> a.learner.lin.trim().uppercase().takeIf { it.length >= 6 && it.any(Char::isDigit) } },
            "Same exam index number" to { a -> a.examIndex?.let { it + "|" + (a.ple?.examYear ?: a.uce?.examYear ?: "") } },
            "Same name and date of birth" to { a -> nameKey(a).takeIf { it.isNotEmpty() }?.let { it + "|" + a.learner.dateOfBirth } },
            "Same parent phone and date of birth" to { a -> a.guardian.phone.takeIf { it.length > 6 }?.let { it + "|" + a.learner.dateOfBirth } },
        )
        val result = mutableMapOf<String, MutableMap<String, DuplicateHint>>()
        for ((reason, key) in keys) {
            everyone.groupBy { intake(it) + "#" + (key(it) ?: "") }
                .filterKeys { !it.endsWith("#") }
                .values.filter { it.size > 1 }
                .forEach { same ->
                    same.filter { it.entryClass == cls }.forEach { a ->
                        same.filter { it.id != a.id }.forEach { o ->
                            val hints = result.getOrPut(a.id) { mutableMapOf() }
                            val old = hints[o.id]
                            hints[o.id] = DuplicateHint(o.id, o.learner.fullName, o.entryClass.label, old?.let { it.reason + ", " + reason.lowercase() } ?: reason)
                        }
                    }
                }
        }
        return result.mapValues { it.value.values.sortedBy { h -> h.otherName.lowercase() } }
    }

    // ======================================================================== reporting day

    fun markReported(id: String, reported: Boolean, by: UserProfile): Application {
        val app = repo.find(id) ?: throw BadRequestException("Application not found")
        if (reported && !app.placeConfirmed) throw BadRequestException("Only learners whose place is confirmed (commitment fee received) report")
        return repo.save(app.copy(reportedAt = if (reported) now() else null, reportedBy = if (reported) by.fullName else null, updatedAt = now()))
    }

    /** After the fee is recorded: tell the parent the place is confirmed, with the reporting date (once) */
    suspend fun afterFeeRecorded(app: Application, by: UserProfile): Application {
        if (!app.placeConfirmed) return app
        val s = service.settings()
        if (!s.notifyOnFee || !notifier.anyEnabled || app.notices.any { it.kind == NoticeKind.Confirmed && it.delivered }) return app
        val r = s.reportingFor(app.entryClass)
        val notices = notifier.custom(app, NoticeKind.Confirmed, FollowUpMessages.confirmedSms(app, r, service.trackUrl), FollowUpMessages.confirmedEmail(app, r, service.trackUrl, s), by.fullName)
        return service.addNotices(app.id, notices) ?: app
    }

    // ======================================================================== interviews and tests

    suspend fun scheduleInterview(id: String, r: InterviewRequest, by: UserProfile): Application {
        val app = repo.find(id) ?: throw BadRequestException("Application not found")
        if (app.status == ApplicationStatus.Admitted || app.status == ApplicationStatus.Rejected) {
            throw BadRequestException("A decision has been made already: interviews are for applications still being considered")
        }
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(r.date) || r.date < today()) throw BadRequestException("Enter the date (today or later), like 2027-01-20")
        if (r.time.isBlank()) throw BadRequestException("Enter the time, e.g. 9:00 am")
        if (r.place.isBlank()) throw BadRequestException("Enter where she should come")
        val interview = Interview(r.kind, r.date, r.time.trim().take(30), r.place.trim().take(80), r.note.trim().take(240), by.fullName, now())
        var saved = repo.save(
            app.copy(
                interview = interview,
                status = if (app.status == ApplicationStatus.Submitted) ApplicationStatus.UnderReview else app.status,
                updatedAt = now(),
            ),
        )
        if (r.notifyParent && notifier.anyEnabled) {
            val notices = notifier.custom(saved, NoticeKind.Interview, FollowUpMessages.interviewSms(saved, interview), FollowUpMessages.interviewEmail(saved, interview, service.trackUrl), by.fullName)
            saved = service.addNotices(saved.id, notices) ?: saved
        }
        return saved
    }

    fun recordInterview(id: String, r: InterviewResultRequest, by: UserProfile): Application {
        val app = repo.find(id) ?: throw BadRequestException("Application not found")
        val i = app.interview ?: throw BadRequestException("Set the interview or test first")
        return repo.save(
            app.copy(
                interview = i.copy(
                    outcome = r.outcome, score = r.score?.trim()?.takeIf { it.isNotEmpty() }?.take(20),
                    remarks = r.remarks?.trim()?.takeIf { it.isNotEmpty() }?.take(300), recordedBy = by.fullName, recordedAt = now(),
                ),
                updatedAt = now(),
            ),
        )
    }

    // ======================================================================== messages to a group

    private fun inAudience(a: Application, audience: GroupAudience): Boolean = when (audience) {
        GroupAudience.All -> true
        GroupAudience.ToReview -> a.status == ApplicationStatus.Submitted || a.status == ApplicationStatus.UnderReview
        GroupAudience.Admitted -> a.status == ApplicationStatus.Admitted
        GroupAudience.FeeNotPaid -> a.status == ApplicationStatus.Admitted && !a.placeConfirmed
        GroupAudience.Confirmed -> a.placeConfirmed
        GroupAudience.NotReported -> a.placeConfirmed && a.reportedAt == null
        GroupAudience.Interview -> a.interview != null && a.interview?.done != true && a.status != ApplicationStatus.Admitted && a.status != ApplicationStatus.Rejected
        GroupAudience.Waitlisted -> a.status == ApplicationStatus.Waitlisted
        GroupAudience.NotAdmitted -> a.status == ApplicationStatus.Rejected
    }

    fun recipients(classLabel: String?, audience: GroupAudience): List<Application> =
        all().filter { (classLabel == null || it.entryClass.label == classLabel) && inAudience(it, audience) }
            .sortedBy { it.learner.fullName.lowercase() }

    fun previewGroup(r: GroupMessageRequest): GroupMessagePreview {
        val text = r.text.trim()
        val to = recipients(r.classLabel, r.audience)
        val filled = to.map { it to SmsPages.fill(text, it) }
        val longest = filled.maxOfOrNull { Sms.length(it.second) } ?: Sms.length(Sms.clean(text))
        val pages = filled.maxOfOrNull { SmsPages.count(it.second) } ?: SmsPages.count(text)
        val totalPages = if (r.sms) filled.sumOf { SmsPages.count(it.second) } else 0
        return GroupMessagePreview(
            recipients = to.size,
            withEmail = to.count { it.guardian.email?.contains('@') == true },
            smsPages = pages,
            estimatedCostUgx = totalPages * service.settings().smsCostUgx,
            sample = to.take(12).map { it.learner.fullName },
            example = to.firstOrNull()?.let { SmsPages.fill(text, it) } ?: Sms.clean(text),
            longest = longest,
            tooLong = filled.filter { Sms.length(it.second) > Sms.LIMIT }.take(12).map { it.first.learner.fullName },
        )
    }

    /** Sends the message to everyone in the group (Director of Studies). 8 at a time, each recorded on the application. */
    suspend fun sendGroup(r: GroupMessageRequest, by: UserProfile): GroupMessageLog {
        if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can send a message to a group")
        val text = r.text.trim()
        if (text.length < 10) throw BadRequestException("Write the message (at least 10 characters)")
        if (!r.sms && !r.email) throw BadRequestException("Choose SMS, email or both")
        if (text.length > 1000) throw BadRequestException("The message is too long: keep it to 1,000 characters")
        if (!notifier.anyEnabled) throw BadRequestException("SMS and email are not set up on the server yet")
        val to = recipients(r.classLabel, r.audience)
        if (to.isEmpty()) throw BadRequestException("Nobody is in this group")
        if (r.sms) {
            val over = to.map { it to Sms.length(SmsPages.fill(text, it)) }.filter { it.second > Sms.LIMIT }
            if (over.isNotEmpty()) {
                throw BadRequestException(
                    "Every SMS must fit in one SMS (${Sms.LIMIT} characters). With the longest name the message is ${over.maxOf { it.second }} characters " +
                        "(for ${over.size} learner${if (over.size == 1) "" else "s"}). Please shorten it, or send it by email only.",
                )
            }
        }
        val gate = Semaphore(8)
        val results = coroutineScope {
            to.map { a ->
                async {
                    gate.withPermit {
                        val msg = SmsPages.fill(text, a)
                        val notices = notifier.custom(a, NoticeKind.Group, msg, FollowUpMessages.groupEmail(a, msg), by.fullName, sms = r.sms, email = r.email)
                        service.addNotices(a.id, notices)
                        notices
                    }
                }
            }.awaitAll()
        }.flatten()
        val sms = results.filter { it.channel == ug.bweranyangi.shared.model.NoticeChannel.Sms }
        val entry = GroupMessageLog(
            id = "msg-" + UUID.randomUUID().toString().take(8), classLabel = r.classLabel, audience = r.audience, text = text,
            recipients = to.size, smsSent = sms.count { it.delivered }, smsFailed = sms.count { !it.delivered },
            emailsSent = results.count { it.channel == ug.bweranyangi.shared.model.NoticeChannel.Email && it.delivered },
            by = by.fullName, at = now(),
        )
        transaction(db) {
            WebItemsTable.insert {
                it[id] = entry.id; it[kind] = LOG_KIND; it[sortKey] = entry.at
                it[payload] = BwerasJson.encodeToString(GroupMessageLog.serializer(), entry); it[createdAt] = entry.at
            }
        }
        log.info("{} sent a message to {} ({} {}): {} SMS, {} failed", by.username, to.size, r.classLabel ?: "all classes", r.audience, entry.smsSent, entry.smsFailed)
        return entry
    }

    fun groupLog(): List<GroupMessageLog> = transaction(db) {
        WebItemsTable.selectAll().where { WebItemsTable.kind eq LOG_KIND }
            .orderBy(WebItemsTable.sortKey, SortOrder.DESC).limit(30)
            .mapNotNull { runCatching { BwerasJson.decodeFromString(GroupMessageLog.serializer(), it[WebItemsTable.payload]) }.getOrNull() }
    }

    // ======================================================================== admissions report

    fun report(): AdmissionsReport {
        val apps = all()
        fun row(label: String, list: List<Application>) = ReportClassRow(
            classLabel = label,
            applied = list.size,
            onTime = list.count { !it.late },
            late = list.count { it.late },
            walkIns = list.count { it.source == ApplicationSource.WalkIn },
            admitted = list.count { it.status == ApplicationStatus.Admitted },
            confirmed = list.count { it.placeConfirmed },
            reported = list.count { it.reported },
            waitlisted = list.count { it.status == ApplicationStatus.Waitlisted },
            notAdmitted = list.count { it.status == ApplicationStatus.Rejected && it.released == null },
            released = list.count { it.released != null },
            feeCollectedUgx = list.filter { it.placeConfirmed }.sumOf { it.commitmentFee?.amountPaidUgx ?: 0L },
        )
        fun counts(list: List<Application> = apps, key: (Application) -> String): List<CountRow> = list.groupBy { key(it).trim().ifEmpty { "Not given" } }
            .map { (k, v) -> CountRow(k, v.size, v.count { it.status == ApplicationStatus.Admitted }, v.count { it.placeConfirmed }, v.count { it.reported }) }
            .sortedWith(compareByDescending<CountRow> { it.count }.thenBy { it.label.lowercase() })
        val school: (Application) -> String = { a ->
            (a.ple?.primarySchool ?: a.uce?.previousSchool ?: a.transfer?.currentSchool ?: a.walkIn?.previousSchool).orEmpty()
                .trim().split(Regex("\\s+")).joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
        }
        val s1 = apps.filter { it.entryClass == EntryClass.S1 }
        val s1Division: (Application) -> String = { a ->
            (a.ple?.division ?: a.walkIn?.division)?.trim()?.removePrefix("Division")?.trim()?.uppercase()
                ?.takeIf { it.isNotEmpty() }?.let { if (it == "U" || it == "9") "Ungraded (U)" else "Division $it" } ?: "Not given"
        }
        val s5 = apps.filter { it.entryClass == EntryClass.S5 }
        val s5Combination: (Application) -> String = { a -> (a.aLevel?.combinationCode ?: a.walkIn?.combination).orEmpty().ifBlank { "Not given" } }
        val grades = listOf(
            GradeSpread(EntryClass.S1.label, "PLE division", s1.groupBy(s1Division).map { (k, v) -> CountRow(k, v.size, v.count { it.status == ApplicationStatus.Admitted }, v.count { it.placeConfirmed }, v.count { it.reported }) }.sortedBy { it.label }),
            GradeSpread(EntryClass.S5.label, "Combination", s5.groupBy(s5Combination).map { (k, v) -> CountRow(k, v.size, v.count { it.status == ApplicationStatus.Admitted }, v.count { it.placeConfirmed }, v.count { it.reported }) }.sortedBy { it.label }),
        )
        val classes = EntryClass.entries.map { c -> row(c.label, apps.filter { it.entryClass == c }) }
        val settings = service.settings()
        val todayIso = today()
        fun notTaken(label: String, list: List<Application>, reportingDate: String?) = NotTakenUpRow(
            classLabel = label,
            offered = list.count { it.status == ApplicationStatus.Admitted || it.released != null },
            confirmed = list.count { it.placeConfirmed },
            feeNotPaid = list.count { it.released?.reason == ReleaseReason.FeeNotPaid },
            withdrew = list.count { it.released?.reason == ReleaseReason.Withdrawn },
            otherReason = list.count { it.released?.reason == ReleaseReason.Other },
            stillUnpaid = list.count { it.status == ApplicationStatus.Admitted && !it.placeConfirmed && it.released == null },
            didNotReport = list.count { a ->
                val d = reportingDate ?: settings.reportingDates[a.entryClass.label].orEmpty()
                a.placeConfirmed && !a.reported && d.length == 10 && d < todayIso
            },
        )
        val notTakenUp = EntryClass.entries.map { c -> notTaken(c.label, apps.filter { it.entryClass == c }, settings.reportingDates[c.label].orEmpty()) }
            .filter { it.offered > 0 }
            .let { rows -> if (rows.isEmpty()) rows else rows + notTaken("All classes", apps, null) }
        return AdmissionsReport(
            intakeYear = Admissions.INTAKE_YEAR,
            classes = classes,
            total = row("All classes", apps),
            districts = counts { it.guardian.district },
            schools = counts(key = school).take(40),
            grades = grades,
            primarySchools = counts(s1, school).take(40),
            oLevelSchools = counts(s5, school).take(40),
            notTakenUp = notTakenUp,
            generatedAt = now(),
        )
    }

    companion object {
        val KAMPALA: ZoneId = ZoneId.of("Africa/Kampala")
        const val LOG_KIND = "ADMISSIONS-MSG"
        /** The history subject of the clean-out's notes */
        const val CLEANUP_SUBJECT = "admissions-cleanout"
    }
}

/** Who sent an SMS that went out on an automatic retry */
const val RETRY_BY = "Automatic retry"
