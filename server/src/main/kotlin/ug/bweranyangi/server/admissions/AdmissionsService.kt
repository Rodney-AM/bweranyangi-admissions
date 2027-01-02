package ug.bweranyangi.server.admissions

import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.shared.api.ApplicantGroup
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStats
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.DormHouse
import ug.bweranyangi.shared.model.DormRoom
import ug.bweranyangi.shared.model.Dormitories
import ug.bweranyangi.shared.model.DormitoriesRequest
import ug.bweranyangi.shared.model.DormitoryReport
import ug.bweranyangi.shared.model.HouseOccupancy
import ug.bweranyangi.shared.model.RoomOccupancy
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.notify.ParentNotifier
import org.slf4j.LoggerFactory
import kotlinx.coroutines.withTimeoutOrNull
import ug.bweranyangi.shared.model.NoticeKind
import ug.bweranyangi.shared.model.ApplicationSource
import ug.bweranyangi.shared.model.BalanceResult
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.Streams
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.model.WalkInDetails
import ug.bweranyangi.shared.model.WalkInRequest
import ug.bweranyangi.shared.model.AdmissionMetrics
import ug.bweranyangi.shared.model.ClassMetrics
import ug.bweranyangi.shared.model.CloseOutResult
import ug.bweranyangi.shared.model.DayCount
import ug.bweranyangi.shared.model.MessageCount
import ug.bweranyangi.server.website.WebItemsTable
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.CommitmentFee
import ug.bweranyangi.shared.model.FeeReceiptRequest
import ug.bweranyangi.shared.model.FeeStatus
import ug.bweranyangi.shared.model.NoticeChannel
import ug.bweranyangi.shared.model.ParentMessages
import kotlinx.coroutines.sync.withLock
import ug.bweranyangi.shared.model.ParentNotice
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.validation.ApplicationValidator
import ug.bweranyangi.shared.validation.SimpleDate
import ug.bweranyangi.shared.validation.ValidationResult

class UploadedFile(val originalName: String, val contentType: String?, val bytes: ByteArray)

class AdmissionsService(
    private val repo: ApplicationRepository,
    private val config: AppConfig,
    private val db: Database,
    private val notifier: ParentNotifier,
) {
    private val log = LoggerFactory.getLogger("Admissions")


    val trackUrl: String get() = config.publicUrl.trimEnd('/') + "/track"

    private val uploadsDir = File(config.dataDir, "uploads").apply { mkdirs() }

    fun today(): SimpleDate = ug.bweranyangi.server.common.SchoolTime.today().let { SimpleDate(it.year, it.monthValue, it.dayOfMonth) }

    fun now(): String = Instant.now().toString()

    fun newId(cls: EntryClass): String =
        "${cls.slug}-${Admissions.INTAKE_YEAR}-" + UUID.randomUUID().toString().replace("-", "").take(8)

    /** Validates and stores a new application. Returns the saved application or the validation errors. */
    /**
     * Set by the full platform: whether an S.5 applicant really is in S.4 at Bweranyangi (students register: same
     * admission number, in S.4, with the same LIN or date of birth). Null here: the office confirms it by hand.
     */
    var returningCheck: ((Application) -> Boolean)? = null

    // ------------------------------------------------------------------ admission letters

    /** The learner's letter code, made now for learners admitted before letters existed. Null when no letter can be given */
    fun ensureLetter(id: String): Application? {
        val app = repo.find(id) ?: return null
        if (!AdmissionLetters.canIssue(app)) return null
        if (app.letter != null) return app
        return repo.save(app.copy(letter = ug.bweranyangi.shared.model.AdmissionLetter(AdmissionLetters.newCode(), now())), history = true)
    }

    /** The application whose admission letter has this code (typed in any form, or a scanned /verify/... address) */
    fun findByLetter(raw: String): Application? {
        val code = ug.bweranyangi.shared.model.LetterCodes.normalise(raw)
        if (code.length != 10) return null
        return repo.list(EntryClass.entries).firstOrNull { it.letter?.code == code }
    }

    /** One learner's admission letter (PDF), or null when she has no place */
    fun letterPdf(id: String): ByteArray? {
        val app = ensureLetter(id) ?: return null
        return AdmissionLetters.pdf(listOf(app), settings(), config.publicUrl, ListBuilder.logo)
    }

    /** Every admission letter of a class in one PDF (admitted, place not released), in admission number order */
    fun lettersPdf(cls: EntryClass): ByteArray {
        val apps = repo.list(listOf(cls)).filter(AdmissionLetters::canIssue).sortedBy { it.admissionNumber }.mapNotNull { ensureLetter(it.id) }
        return AdmissionLetters.pdf(apps, settings(), config.publicUrl, ListBuilder.logo)
    }

    /** The fees structure or requirements list of a level, as a headed document */
    fun schoolDocumentPdf(kind: ug.bweranyangi.shared.model.SchoolDocumentKind, level: ug.bweranyangi.shared.model.SchoolLevel): ByteArray =
        AdmissionLetters.documentPdf(kind, level, settings(), ListBuilder.logo)

    /** Director of Studies: the fees structure and the requirements list (saved on their own, like the houses) */
    fun saveSchoolDocuments(r: ug.bweranyangi.shared.model.SchoolDocumentsRequest, by: UserProfile): AdmissionSettings {
        if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can change the fees structure and the requirements list")
        val f = r.fees
        if (f.year !in 2020..2100) throw BadRequestException("Enter the year the fees are for, e.g. ${Admissions.INTAKE_YEAR}")
        if (f.items.any { it.oLevelUgx < 0 || it.aLevelUgx < 0 || it.oLevelUgx > 50_000_000 || it.aLevelUgx > 50_000_000 }) {
            throw BadRequestException("Fee amounts must be between 0 and UGX 50,000,000")
        }
        val fees = f.copy(
            items = f.items.map { it.copy(name = it.name.trim().take(80)) }.filter { it.name.isNotEmpty() }.take(60),
            paymentNote = f.paymentNote.trim().take(800), accounts = f.accounts.trim().take(600), notes = f.notes.trim().take(800),
        )
        val req = r.requirements.copy(
            items = r.requirements.items.map { it.copy(item = it.item.trim().take(100), quantity = it.quantity.trim().take(30), group = it.group.trim().take(40)) }
                .filter { it.item.isNotEmpty() }.take(150),
            notes = r.requirements.notes.trim().take(800),
        )
        val clean = settings().copy(fees = fees, requirements = req)
        store(clean)
        return clean
    }

    /** The office records the parent's NIN (or passport number) once it is brought in, e.g. for "ID to follow" */
    fun setParentId(id: String, nin: String, passport: String, by: UserProfile): Application? {
        val app = repo.find(id) ?: return null
        val v = ug.bweranyangi.shared.validation.ApplicationValidator
        val n = v.normaliseNin(nin)
        val p = v.normaliseNin(passport)
        v.parentIdError(n, p)?.let { (_, message) -> throw BadRequestException(message) }
        log.info("{} recorded the parent's ID on {}", by.username, app.id)
        val g = app.guardian.copy(nin = n.ifEmpty { null }, passport = if (n.isEmpty()) p else null)
        return repo.save(app.copy(guardian = g, updatedAt = now()), history = true)
    }

    /**
     * The office corrects the parent's phone numbers and email (every change is in the history). With [ContactRequest.resendLastSms]
     * the last SMS the school sent is sent again, word for word, to the corrected number.
     */
    suspend fun updateContact(id: String, r: ug.bweranyangi.shared.model.ContactRequest, by: UserProfile): Application? {
        val app = repo.find(id) ?: return null
        val v = ug.bweranyangi.shared.validation.ApplicationValidator
        val phone = v.normalisePhone(r.phone.trim())
        val alt = r.altPhone.trim().takeIf { it.isNotEmpty() }?.let { v.normalisePhone(it) }.orEmpty()
        val mail = r.email.trim()
        v.contactError(phone, alt, mail)?.let { throw BadRequestException(it) }
        val g = app.guardian.copy(phone = phone, altPhone = alt.ifEmpty { null }, email = mail.ifEmpty { null })
        val last = app.notices.filter { it.channel == NoticeChannel.Sms }.maxByOrNull { it.at }
        if (r.resendLastSms) {
            if (last == null) throw BadRequestException("No SMS has been sent to this parent yet, so there is nothing to send again")
            if (!notifier.smsEnabled) throw BadRequestException("SMS is not set up on the server yet. Save the number, then call or text the parent.")
        }
        if (g == app.guardian && !r.resendLastSms) throw BadRequestException("Nothing was changed")
        var saved = if (g != app.guardian) {
            log.info("{} corrected the parent's contact details on {}", by.username, app.id)
            repo.save(app.copy(guardian = g, updatedAt = now()), history = true)
        } else app
        if (r.resendLastSms && last != null) {
            val n = notifier.smsAgain(saved, last.kind, last.message, by.fullName)
                ?: throw BadRequestException("The number was saved, but SMS is not set up on the server, so nothing was sent")
            saved = addNotices(saved.id, listOf(n)) ?: saved
        }
        return saved
    }

    /** The office confirms (or clears) that an S.5 applicant is in S.4 at Bweranyangi now */
    fun setReturningVerified(id: String, verified: Boolean, by: UserProfile): Application? {
        val app = repo.find(id) ?: return null
        val r = app.returning ?: throw BadRequestException("She did not say she is in S.4 at Bweranyangi")
        log.info("{} {} {} as a Bweranyangi S.4 girl", by.username, if (verified) "confirmed" else "cleared", app.id)
        return repo.save(app.copy(returning = r.copy(verified = verified, verifiedBy = if (verified) by.fullName else null), updatedAt = now()), history = true)
    }

    fun submit(submitted: Application, document: UploadedFile?): Pair<Application?, ValidationResult> {
        // The combination's subjects come from the school's own list, whatever the app sent
        // and her UCE grades are cleaned (capital letters, known subjects only)
        val app = (submitted.aLevel?.let { a ->
            School.combination(a.combinationCode)?.let { c -> submitted.copy(aLevel = ug.bweranyangi.shared.model.ALevelChoice(c.code, c.section, c.principals, c.subsidiary)) }
        } ?: submitted).let { a -> a.uce?.let { u -> a.copy(uce = u.copy(grades = ug.bweranyangi.shared.model.Uce.clean(u.grades))) } ?: a }
            .let { a -> if (a.entryClass == EntryClass.S5) a else a.copy(returning = null) }
            .let { a ->
                // Only the server decides whether she is verified
                a.returning?.let { r0 ->
                    val r = r0.copy(admissionNumber = r0.admissionNumber.uppercase().replace(Regex("\\s+"), ""))
                    val ok = runCatching { returningCheck?.invoke(a.copy(returning = r)) }.getOrNull() == true
                    val number = r.admissionNumber.uppercase().replace(Regex("\\s+"), "")
                    a.copy(returning = r.copy(admissionNumber = number, verified = ok, verifiedBy = if (ok) "Students register" else null))
                } ?: a
            }
        val errors = ApplicationValidator.validate(app, today()).errors.toMutableMap()
        if (document == null || document.bytes.isEmpty()) {
            errors["document"] = if (app.entryClass.isTransfer) "Upload the latest report card" else "Upload the result slip"
        } else {
            // PDF only: the name must end in .pdf and the file must really be a PDF (a renamed photo is refused)
            val isPdf = document.originalName.lowercase().endsWith(".pdf") &&
                document.bytes.size > 4 && String(document.bytes, 0, 5, Charsets.ISO_8859_1) == "%PDF-"
            if (!isPdf) errors["document"] = "Only PDF files are accepted. Scan the document or save it as a PDF"
            if (document.bytes.size > 5 * 1024 * 1024) errors["document"] = "The file must be 5 MB or smaller"
        }
        if (errors.isNotEmpty()) return null to ValidationResult(errors)

        // The same learner (LIN) applying twice to the same intake. On a slow connection a parent often presses
        // Submit again: same phone number = the same application, so it is returned as-is (no second record or SMS).
        findSameLearner(app)?.let { existing ->
            if (existing.guardian.phone == app.guardian.phone) return existing to ValidationResult(emptyMap())
            return null to ValidationResult(
                mapOf(
                    "learner.lin" to "An application for this learner (same LIN) has already been received for this intake. " +
                        "Use the reference in the SMS to track it, or call the school.",
                ),
            )
        }

        // The same exam index number (and year) twice for the same intake: the same rule as the LIN above
        findSameIndex(app)?.let { existing ->
            if (existing.guardian.phone == app.guardian.phone) return existing to ValidationResult(emptyMap())
            val field = if (app.ple != null) "ple.indexNumber" else if (app.uce != null) "uce.indexNumber" else "learner.lin"
            return null to ValidationResult(
                mapOf(
                    field to "An application with this index number has already been received for this intake. " +
                        "Use the reference in the SMS to track it, or call the school.",
                ),
            )
        }

        val storedPath = storeDocument(app.id, document!!)
        val saved = repo.save(app.copy(documentPath = storedPath, late = settings().isLate(app.entryClass, ug.bweranyangi.server.common.SchoolTime.today().toString())))
        return saved to ValidationResult(emptyMap())
    }

    /** An earlier application for the same learner (LIN) in the same class and intake year */
    private fun findSameLearner(app: Application): Application? {
        val lin = app.learner.lin.trim().uppercase()
        if (lin.isEmpty()) return null
        val intake = app.id.substringBeforeLast('-')
        return repo.list(listOf(app.entryClass)).firstOrNull {
            it.id != app.id && it.id.substringBeforeLast('-') == intake && it.learner.lin.trim().uppercase() == lin
        }
    }

    /** An earlier application in the same class and intake with the same exam index number and exam year */
    private fun findSameIndex(app: Application): Application? {
        val index = app.examIndex ?: return null
        val year = app.ple?.examYear ?: app.uce?.examYear
        val intake = app.id.substringBeforeLast('-')
        return repo.list(listOf(app.entryClass)).firstOrNull {
            it.id != app.id && it.id.substringBeforeLast('-') == intake && it.examIndex == index &&
                (year == null || (it.ple?.examYear ?: it.uce?.examYear) == year)
        }
    }

    /**
     * SMS + email to the parent confirming the application was received. Called by the submit routes
     * BEFORE they answer the parent: on serverless hosting (Cloud Run) the server gets almost no CPU
     * once a reply has gone out, so work left running in the background could be delayed for hours.
     * A slow SMS / email provider is cut off after 15 seconds; the application itself is already saved.
     */
    suspend fun sendApplicationReceived(id: String) {
        try {
            withTimeoutOrNull(15_000) {
                val app = repo.find(id) ?: return@withTimeoutOrNull
                val notices = notifier.applicationReceived(app, trackUrl)
                if (notices.isNotEmpty()) addNotices(id, notices)
            } ?: log.warn("Application-received message for {} timed out", id)
        } catch (e: Exception) {
            log.warn("Could not send the application-received message for {}", id, e)
        }
    }

    @Synchronized
    fun addNotices(id: String, notices: List<ug.bweranyangi.shared.model.ParentNotice>): Application? {
        val app = repo.find(id) ?: return null
        return repo.save(app.copy(notices = app.notices + notices, updatedAt = now()))
    }

    /**
     * Africa's Talking delivery report for one SMS. "Success" marks it delivered; a failure marks it not delivered,
     * so it shows on the office's "SMS not delivered" list and is tried again automatically. Reports for messages
     * still on their way are ignored. Returns false when no SMS has that id.
     */
    @Synchronized
    fun recordDelivery(providerId: String, status: String, reason: String?): Boolean {
        val id = providerId.trim().takeIf { it.isNotEmpty() && it.length <= 100 } ?: return false
        val failed = when (status.trim()) {
            "Success" -> false
            "Failed", "Rejected", "AbsentSubscriber", "Expired" -> true
            else -> return false
        }
        val app = repo.list(EntryClass.entries).firstOrNull { a -> a.notices.any { it.providerId == id } } ?: return false
        val why = deliveryFailure(status.trim(), reason?.trim().orEmpty())
        val notices = app.notices.map { n ->
            if (n.providerId != id) n
            else if (failed) n.copy(delivered = false, error = "Not delivered: $why", deliveryStatus = "Failed", deliveredAt = null)
            else n.copy(delivered = true, error = null, deliveryStatus = "Delivered", deliveredAt = now())
        }
        repo.save(app.copy(notices = notices))
        log.info("SMS {} for {}: {}", id, app.id, if (failed) "not delivered ($why)" else "delivered")
        return true
    }

    /** The provider's reason in words the office understands */
    private fun deliveryFailure(status: String, reason: String): String = when {
        status == "AbsentSubscriber" -> "the phone was off or out of network coverage"
        status == "Expired" -> "the phone could not be reached in time"
        reason == "InsufficientCredit" -> "the school's SMS account has no credit"
        reason in listOf("UserDoesNotExist", "NotNetworkSubcriber", "NotNetworkSubscriber") -> "the number does not exist on the network"
        reason in listOf("UserInBlackList", "UserNotSubscribedToProduct") -> "the number has blocked messages from senders like the school"
        reason in listOf("UserIsInactive", "UserAccountSuspended") -> "the number is inactive or suspended"
        reason.isNotEmpty() -> reason.replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase()
        else -> "the network did not deliver it"
    }

    private fun storeDocument(appId: String, file: UploadedFile): String {
        val safeName = file.originalName.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)
        val dir = File(uploadsDir, appId).apply { mkdirs() }
        val target = File(dir, safeName)
        target.writeBytes(file.bytes)
        ug.bweranyangi.server.db.FileMirror.saved(target)
        return target.relativeTo(File(config.dataDir)).invariantSeparatorsPath
    }

    /**
     * Deletes applications for good: the record, its uploaded files and its change history. Used by the clean-out of
     * applications that did not end in a place. Returns how many were deleted.
     */
    fun deleteApplications(ids: Collection<String>): Int {
        if (ids.isEmpty()) return 0
        val n = repo.delete(ids)
        ChangeHistory.forget(db, ids)
        ids.forEach { id ->
            val dir = File(uploadsDir, id)
            if (dir.exists() && dir.canonicalPath.startsWith(uploadsDir.canonicalPath + File.separator)) {
                dir.deleteRecursively()
                ug.bweranyangi.server.db.FileMirror.deleted(dir)
            }
        }
        return n
    }

    fun documentFile(app: Application): File? =
        app.documentPath?.let { File(config.dataDir, it) }?.takeIf { it.exists() }

    fun find(id: String): Application? = repo.find(id)

    fun list(group: ApplicantGroup): List<Application> {
        val first = settings().returningFirst
        return repo.list(listOf(group.entryClass))
            .sortedWith(compareBy<Application> { !(first && it.returning != null) }.thenBy { it.score ?: 99 }.thenBy { it.createdAt })
    }

    fun stats(group: ApplicantGroup): ApplicationStats {
        val apps = list(group)
        val admitted = apps.filter { it.status == ApplicationStatus.Admitted }
        val awaiting = admitted.filter { it.commitmentFee?.received != true }
        val todayIso = ug.bweranyangi.server.common.SchoolTime.today().toString()
        return ApplicationStats(
            total = apps.size,
            pendingReview = apps.count { it.status == ApplicationStatus.Submitted || it.status == ApplicationStatus.UnderReview },
            admitted = admitted.size,
            confirmed = admitted.count { it.placeConfirmed },
            awaitingFee = awaiting.size,
            overdue = awaiting.count { (it.commitmentFee?.dueDate ?: "9999") < todayIso },
            notNotified = admitted.count { !it.parentNotified },
            waitlisted = apps.count { it.status == ApplicationStatus.Waitlisted },
            notAdmitted = apps.count { it.status == ApplicationStatus.Rejected },
            late = apps.count { it.late },
            places = settings().placesFor(group.entryClass),
            reported = admitted.count { it.reported },
            interviewsPending = apps.count { it.interview != null && it.interview?.done != true &&
                (it.status == ApplicationStatus.Submitted || it.status == ApplicationStatus.UnderReview) },
        )
    }

    /** Admit / decline / review. Admitting sets the commitment fee and (if set up) texts the parent. */
    suspend fun decide(id: String, status: ApplicationStatus, note: String?, by: UserProfile?, notifyParent: Boolean = true): Application? {
        // One decision at a time: two staff admitting at the same moment must not get the same admission number,
        // the same last place or the same bed. The messages to the parent go out after, outside the lock.
        val (app, saved0) = decisionLock.withLock { decideLocked(id, status, note) } ?: return null
        var saved = saved0
        val s = settings()
        val newlyAdmitted = status == ApplicationStatus.Admitted && app.status != ApplicationStatus.Admitted
        if (newlyAdmitted && notifyParent && s.autoNotify && notifier.anyEnabled && !saved.parentNotified) {
            // Admission is saved even if the message cannot go out; the dashboard then shows "not yet told"
            saved = try { notify(saved.id, send = true, by = by) ?: saved } catch (e: BadRequestException) { saved }
        }
        // Waiting list and "not admitted" are told too (once per outcome)
        val newOutcome = status != app.status && (status == ApplicationStatus.Waitlisted || status == ApplicationStatus.Rejected)
        if (newOutcome && notifyParent && s.autoNotify && notifier.anyEnabled && !saved.toldAbout(kindFor(status))) {
            saved = try { notify(saved.id, send = true, by = by) ?: saved } catch (e: BadRequestException) { saved }
        }
        return saved
    }

    /** Serialises decisions (see [decide]) */
    private val decisionLock = kotlinx.coroutines.sync.Mutex()

    /**
     * The next free admission number for a class, e.g. BGS/S1/2027/138: one more than the highest number given so far
     * in this intake. Numbers are never reused, also when a place is released.
     */
    fun nextAdmissionNumber(cls: EntryClass): String {
        val prefix = "BGS/${cls.name}/${Admissions.INTAKE_YEAR}/"
        val highest = repo.admissionNumbers(cls).filter { it.startsWith(prefix) }
            .mapNotNull { it.removePrefix(prefix).toIntOrNull() }.maxOrNull() ?: 0
        return prefix + (highest + 1).toString().padStart(3, '0')
    }

    private fun decideLocked(id: String, status: ApplicationStatus, note: String?): Pair<Application, Application>? {
        val app = repo.find(id) ?: return null
        if (app.placeConfirmed && status != ApplicationStatus.Admitted) {
            throw BadRequestException("The commitment fee for this learner has been received. Undo the fee receipt first.")
        }
        if (status == ApplicationStatus.Admitted && app.status != ApplicationStatus.Admitted) {
            val places = settings().placesFor(app.entryClass)
            val taken = repo.list(listOf(app.entryClass)).count { it.status == ApplicationStatus.Admitted }
            if (places in 1..taken) {
                throw BadRequestException(
                    "All $places ${app.entryClass.label} places are taken. Put her on the waiting list, " +
                        "or increase the number of places in Settings if the school has more room.",
                )
            }
        }
        val admissionNumber = if (status == ApplicationStatus.Admitted && app.admissionNumber == null) {
            nextAdmissionNumber(app.entryClass)
        } else {
            app.admissionNumber
        }
        val s = settings()
        val fee = when {
            status != ApplicationStatus.Admitted -> app.commitmentFee?.takeIf { it.received }
            app.commitmentFee != null -> app.commitmentFee
            else -> CommitmentFee(amountUgx = s.feeFor(app.entryClass), dueDate = dueDate(s))
        }
        val admitted = status == ApplicationStatus.Admitted
        var saved = repo.save(
            app.copy(
                status = status, admissionNumber = admissionNumber, reviewNote = note ?: app.reviewNote, commitmentFee = fee,
                stream = if (admitted) app.stream else null, house = if (admitted) app.house else null,
                room = if (admitted) app.room else null,
                updatedAt = now(),
            ),
        )
        if (admitted) saved = placeIfMissing(saved.id) ?: saved
        return app to saved
    }

    // ------------------------------------------------------------------ streams and houses

    /** Every admitted learner of this intake, all classes */
    fun admittedAll(): List<Application> =
        repo.list(EntryClass.entries).filter { it.status == ApplicationStatus.Admitted }

    /**
     * Full platform: beds used by continuing students, counted per house from the students register.
     * Unset (admissions only): the Director of Studies enters them each term.
     */
    var continuingBeds: (() -> Map<String, Int>)? = null

    val takenCounted: Boolean get() = continuingBeds != null

    /** The settings, with the beds taken counted from the students register when the platform provides it */
    private fun live(): AdmissionSettings {
        val s = settings()
        val count = counted() ?: return s
        return s.copy(dormitories = s.dormitories.map { it.copy(takenBeds = (count[it.name] ?: 0).coerceAtMost(it.beds)) })
    }

    // Counting the register reads every learner, so one count serves a burst of placements (10 seconds)
    private var countedAt = 0L
    private var lastCount: Map<String, Int>? = null
    private fun counted(): Map<String, Int>? {
        val source = continuingBeds ?: return null
        val now = System.currentTimeMillis()
        if (lastCount == null || now - countedAt > 10_000) { lastCount = source(); countedAt = now }
        return lastCount
    }

    /** Houses as they stand now (beds taken counted where the platform can) */
    fun liveDormitories(): List<DormHouse> = live().dormitories

    /** True when the learner's house and room both exist in the current houses */
    private fun hasBed(app: Application, s: AdmissionSettings): Boolean = s.house(app.house)?.room(app.room) != null

    /** Learners already in [room] of [house], counting continuing students' share of the beds */
    private fun used(house: DormHouse, room: DormRoom, others: List<Application>): Int =
        house.takenIn(room) + others.count { it.house == house.name && it.room == room.label }

    /**
     * The house and room for a newly admitted learner, or null when no house that takes her class has a free bed.
     * Each class is spread across the houses in proportion to their free beds (so every house gets a similar mix
     * of S.1, S.2 ...), then the emptiest house; in the house, the emptiest room.
     */
    private fun chooseBed(app: Application, others: List<Application>, s: AdmissionSettings): Pair<String, String>? {
        val open = s.dormitories.withIndex().filter { (_, h) ->
            h.takes(app.entryClass) && h.bedsForNew > 0 && h.rooms.any { r -> used(h, r, others) < r.beds }
        }
        val house = open.minWithOrNull(
            compareBy<IndexedValue<DormHouse>> { (_, h) -> others.count { it.house == h.name && it.entryClass == app.entryClass }.toDouble() / h.bedsForNew }
                .thenBy { (_, h) -> others.count { it.house == h.name }.toDouble() / h.bedsForNew }
                .thenBy { it.index },
        )?.value ?: return null
        val room = house.rooms.filter { used(house, it, others) < it.beds }
            .minWithOrNull(
                compareBy<DormRoom> { used(house, it, others).toDouble() / it.beds }
                    .thenBy { r -> others.count { it.house == house.name && it.room == r.label && it.entryClass == app.entryClass } },
            ) ?: return null
        return house.name to room.label
    }

    /**
     * Places an admitted learner:
     * - stream: as many streams as her class needs so none exceeds the stream size limit (100 by default);
     *   she goes to the emptiest of those, so stream A fills to the limit before B opens. "Balance streams"
     *   later shares everyone evenly once the numbers are known.
     * - house and room: a free bed, see [chooseBed]. With no free bed she stays on the "without a bed" list.
     * Keeps a stream / bed already set. Synchronized so two admissions at once cannot both take the last bed.
     */
    @Synchronized
    fun placeIfMissing(id: String): Application? {
        val app = repo.find(id) ?: return null
        if (app.status != ApplicationStatus.Admitted) return app
        val s = live()
        if (app.stream != null && hasBed(app, s)) return app
        val others = admittedAll().filter { it.id != app.id }
        val sameClass = others.filter { it.entryClass == app.entryClass }
        val stream = app.stream ?: comboStream(app) ?: run {
            val cap = s.capacityFor(app.entryClass)
            val count = sameClass.groupingBy { it.stream }.eachCount()
            val n = Streams.needed(sameClass.size + 1, cap)
            (0 until n).map(Streams::name)
                .filter { (count[it] ?: 0) < cap }
                .minWithOrNull(compareBy<String> { count[it] ?: 0 }.then(Streams.order))
                ?: generateSequence(n) { it + 1 }.map(Streams::name).first { (count[it] ?: 0) < cap }
        }
        val bed = if (hasBed(app, s)) app.house!! to app.room!! else chooseBed(app, others, s)
        return repo.save(app.copy(stream = stream, house = bed?.first, room = bed?.second, updatedAt = now()))
    }

    /** Beds per house and room, and who is still without one */
    fun dormitoryReport(): DormitoryReport {
        val s = live()
        val admitted = admittedAll()
        val houses = s.dormitories.map { h ->
            val here = admitted.filter { it.house == h.name && h.room(it.room) != null }
            val rooms = h.rooms.map { r ->
                val placed = here.count { it.room == r.label }
                val taken = h.takenIn(r)
                RoomOccupancy(r.label, r.beds, taken, placed, (r.beds - taken - placed).coerceAtLeast(0))
            }
            HouseOccupancy(
                name = h.name, abbreviation = h.abbreviation, beds = h.beds, takenBeds = h.takenBeds.coerceIn(0, h.beds),
                placed = here.size, free = rooms.sumOf { it.free }, classes = h.classes,
                byClass = here.groupingBy { it.entryClass.label }.eachCount(), rooms = rooms,
            )
        }
        val without = admitted.filter { !hasBed(it, s) }
        return DormitoryReport(houses, without.size, without.count { it.house != null })
    }

    /** The Director of Studies changes the houses, rooms, beds or beds taken by continuing students */
    fun saveDormitories(r: DormitoriesRequest, by: UserProfile): DormitoryReport {
        if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can change the houses and beds")
        val stored = settings().dormitories
        val clean = r.houses.map { h ->
            h.copy(
                // Counted from the students register on the full platform: keep what was stored
                takenBeds = if (takenCounted) stored.firstOrNull { it.name == h.name }?.takenBeds ?: 0 else h.takenBeds,
                name = h.name.trim().take(40), abbreviation = h.abbreviation.trim().uppercase().take(6),
                rooms = h.rooms.map { it.copy(label = it.label.trim().take(12)) },
                classes = h.classes.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            )
        }
        Dormitories.problems(clean).takeIf { it.isNotEmpty() }?.let { throw BadRequestException(it.joinToString("; ")) }
        store(settings().copy(dormitories = clean))
        log.info("{} saved {} houses, {} beds", by.username, clean.size, clean.sumOf { it.beds })
        return dormitoryReport()
    }

    /** S.5: the stream follows the combination (humanities A, combinations with Biology B, Physics / Mathematics C) */
    private fun comboStream(app: Application): String? =
        if (app.entryClass != EntryClass.S5) null
        else School.combination(app.aLevel?.combinationCode ?: app.walkIn?.combination)?.stream

    /** Places every admitted learner still without a stream or a bed (all classes), in admission order */
    fun allocateAllMissing(): Int = EntryClass.entries.sumOf { allocateMissing(it) }

    /**
     * Shares the admitted learners of a class evenly across the streams the numbers need
     * (e.g. 430 learners, limit 100 -> 5 streams of 86). Learners are dealt out in merit order,
     * snake fashion (A B C C B A …), so every stream gets a similar mix of results.
     */
    @Synchronized
    fun balanceStreams(cls: EntryClass, by: UserProfile): BalanceResult {
        if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can rebalance streams")
        val learners = repo.list(listOf(cls))
            .filter { it.status == ApplicationStatus.Admitted }
            .sortedWith(compareBy<Application> { it.score ?: 99 }.thenBy { it.learner.fullName.lowercase() })
        if (cls == EntryClass.S5) {
            // S.5 streams follow the combinations, not the numbers
            var moved = 0
            val placed = learners.map { a ->
                val st = comboStream(a) ?: a.stream ?: "A"
                if (a.stream != st) { moved++; repo.save(a.copy(stream = st, updatedAt = now())) }
                st
            }
            log.info("{} set {} streams by combination: {} learners, {} moved", by.username, cls.label, learners.size, moved)
            return BalanceResult(cls.label, placed.groupingBy { it }.eachCount().toSortedMap(Streams.order), moved)
        }
        val n = Streams.needed(learners.size, settings().capacityFor(cls))
        var moved = 0
        val placed = learners.mapIndexed { i, a ->
            val pos = i % n
            val st = Streams.name(if ((i / n) % 2 == 0) pos else n - 1 - pos)
            if (a.stream != st) {
                moved++
                repo.save(a.copy(stream = st, updatedAt = now()))
            }
            st
        }
        log.info("{} balanced {} streams: {} learners in {} streams, {} moved", by.username, cls.label, learners.size, n, moved)
        val counts = placed.groupingBy { it }.eachCount().toSortedMap(Streams.order)
        return BalanceResult(cls.label, counts, moved)
    }

    /** Learner entered by the office (did not apply online); admitted straight away unless asked otherwise */
    suspend fun addWalkIn(r: WalkInRequest, by: UserProfile): Application {
        val e = mutableListOf<String>()
        if (r.fullName.trim().length < 3) e += "the learner's full name"
        if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(r.dateOfBirth.trim())) e += "date of birth (YYYY-MM-DD)"
        if (r.guardianName.trim().length < 3) e += "the parent / guardian's name"
        val phone = ug.bweranyangi.shared.validation.ApplicationValidator.normalisePhone(r.phone)
        if (!Regex("""\+256\d{9}""").matches(phone)) e += "a Ugandan phone number"
        if (r.district.isBlank()) e += "district"
        if (ug.bweranyangi.shared.validation.ApplicationValidator.parentIdError(r.guardianNin, r.guardianPassport, r.guardianIdToFollow) != null) {
            e += "the parent's NIN (14 characters starting CM or CF) or, if they have none, a passport number (or tick \"ID to follow\")"
        }
        if (r.previousSchool.isBlank()) e += "former school"
        if (r.email.isNotBlank() && !r.email.contains('@')) e += "a valid email (or leave it blank)"
        if (e.isNotEmpty()) throw BadRequestException("Please enter " + e.joinToString(", "))

        val time = now()
        val app = Application(
            id = newId(r.entryClass),
            entryClass = r.entryClass,
            learner = Learner(fullName = r.fullName.trim(), dateOfBirth = r.dateOfBirth.trim(), lin = r.lin.trim(), religion = r.religion.trim()),
            guardian = Guardian(
                fullName = r.guardianName.trim(), relationship = r.relationship.trim().ifBlank { "Parent" }, phone = phone,
                altPhone = r.altPhone.trim().takeIf { it.isNotEmpty() }?.let(ug.bweranyangi.shared.validation.ApplicationValidator::normalisePhone),
                email = r.email.trim().takeIf { it.isNotEmpty() }, district = r.district.trim(), address = r.address.trim(),
                nin = ug.bweranyangi.shared.validation.ApplicationValidator.normaliseNin(r.guardianNin).ifEmpty { null },
                passport = ug.bweranyangi.shared.validation.ApplicationValidator.normaliseNin(r.guardianPassport).ifEmpty { null },
                idToFollow = r.guardianIdToFollow,
            ),
            residence = ug.bweranyangi.shared.model.Residence.Boarding, // full boarding school
            status = ApplicationStatus.UnderReview,
            source = ApplicationSource.WalkIn,
            late = settings().isLate(r.entryClass, ug.bweranyangi.server.common.SchoolTime.today().toString()),
            walkIn = WalkInDetails(
                previousSchool = r.previousSchool.trim(), indexNumber = r.indexNumber.trim().takeIf { it.isNotEmpty() },
                aggregate = r.aggregate, division = r.division.trim().takeIf { it.isNotEmpty() },
                combination = r.combination.trim().takeIf { it.isNotEmpty() }, enteredBy = by.fullName,
            ),
            reviewNote = "Walk-in entered by ${by.fullName}",
            createdAt = time,
            updatedAt = time,
        )
        repo.save(app)
        log.info("{} entered walk-in {} for {}", by.username, app.id, app.entryClass.label)
        return if (r.admitNow) decide(app.id, ApplicationStatus.Admitted, null, by, notifyParent = r.notifyParent) ?: app else app
    }

    /** Places every admitted learner of the class who has no stream or house yet (e.g. admitted before the houses were set) */
    fun allocateMissing(cls: EntryClass): Int {
        val missing = repo.list(listOf(cls))
            .let { list -> val s = live(); list.filter { it.status == ApplicationStatus.Admitted && (it.stream == null || !hasBed(it, s)) } }
            .sortedBy { it.admissionNumber ?: it.id }
        missing.forEach { placeIfMissing(it.id) }
        return missing.size
    }

    /**
     * The office moves a learner to another stream, house or room. A house without a room takes its emptiest room.
     * A full room or a house that does not take her class is refused; no house = back on the "without a bed" list.
     */
    @Synchronized
    fun setPlacement(id: String, stream: String?, house: String?, room: String?, by: UserProfile): Application? {
        val app = repo.find(id) ?: return null
        if (app.status != ApplicationStatus.Admitted) throw BadRequestException("Only admitted learners are placed in streams and houses")
        val s = live()
        val st = stream?.trim()?.takeIf { it.isNotEmpty() }
        if (st != null && !Streams.isValid(st)) throw BadRequestException("A stream is a letter, e.g. A")
        val h = house?.trim()?.takeIf { it.isNotEmpty() }?.let { s.house(it) ?: throw BadRequestException("$it is not one of the houses") }
        var rm: String? = null
        if (h != null) {
            if (!h.takes(app.entryClass)) throw BadRequestException("${h.name} takes ${h.classes.joinToString(", ")} only")
            val others = admittedAll().filter { it.id != app.id }
            val wanted = room?.trim()?.takeIf { it.isNotEmpty() }
            val r = if (wanted != null) {
                h.room(wanted) ?: throw BadRequestException("${h.name} has no room $wanted")
            } else {
                h.rooms.filter { used(h, it, others) < it.beds }.minByOrNull { used(h, it, others).toDouble() / it.beds }
                    ?: throw BadRequestException("${h.name} is full")
            }
            val already = app.house == h.name && app.room == r.label
            if (!already && used(h, r, others) >= r.beds) throw BadRequestException("Room ${r.label} of ${h.name} is full (${r.beds} beds)")
            rm = r.label
        }
        log.info("{} moved {} to stream {} / house {} room {}", by.username, app.id, st, h?.name, rm)
        return repo.save(app.copy(stream = st, house = h?.name, room = rm, updatedAt = now()))
    }

    private fun dueDate(s: AdmissionSettings): String =
        s.deadline.takeIf { it.length == 10 && it > ug.bweranyangi.server.common.SchoolTime.today().toString() }
            ?: ug.bweranyangi.server.common.SchoolTime.today().plusDays(s.daysToPay.coerceIn(1, 120).toLong()).toString()

    /** Records (or undoes) the bank receipt for the commitment fee - this confirms the place */
    fun recordFee(id: String, r: FeeReceiptRequest, by: UserProfile): Application? = synchronized(feeLock) { recordFeeLocked(id, r, by) }

    /**
     * Two officers recording the same slip number for two girls at the same moment: the check for a reused slip and
     * the save happen one at a time, so the second is refused (on this server; the live site normally runs one).
     */
    private val feeLock = Any()

    private fun recordFeeLocked(id: String, r: FeeReceiptRequest, by: UserProfile): Application? {
        val app = repo.find(id) ?: return null
        if (app.status != ApplicationStatus.Admitted) throw BadRequestException("Only admitted learners pay the commitment fee")
        val fee = app.commitmentFee ?: CommitmentFee(settings().feeFor(app.entryClass), dueDate(settings()))
        val updated = if (r.received) {
            val receipt = r.receiptNumber.trim()
            if (receipt.isEmpty()) throw BadRequestException("Enter the bank receipt / deposit slip number")
            if (r.amountPaidUgx <= 0) throw BadRequestException("Enter the amount paid")
            if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(r.paidOn) || r.paidOn > ug.bweranyangi.server.common.SchoolTime.today().toString()) {
                throw BadRequestException("Enter the date paid (not in the future)")
            }
            // One bank slip pays for one learner: the same receipt number twice is a typing mistake or a reused slip
            receiptUsedBy(receipt, except = app.id)?.let { other ->
                throw BadRequestException(
                    "Receipt $receipt is already recorded for ${other.learner.fullName} (${other.entryClass.label}" +
                        (other.admissionNumber?.let { ", $it" } ?: "") + "). Check the number on the bank slip. " +
                        "If it was recorded for her by mistake, the Director of Studies can undo it there first.",
                )
            }
            fee.copy(
                status = FeeStatus.Received, receiptNumber = receipt, amountPaidUgx = r.amountPaidUgx, paidOn = r.paidOn,
                recordedBy = by.fullName, recordedAt = now(),
            )
        } else {
            if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can undo a fee receipt")
            fee.copy(status = FeeStatus.Awaiting, receiptNumber = null, amountPaidUgx = null, paidOn = null, recordedBy = by.fullName, recordedAt = now())
        }
        return repo.save(app.copy(commitmentFee = updated, updatedAt = now()))
    }

    /** The change history of an application, or of the settings ([ChangeHistory.SETTINGS]), newest first */
    fun history(subject: String): List<ug.bweranyangi.shared.model.HistoryEntry> = ChangeHistory.list(db, subject)

    /**
     * The parent's full ID number, for the Director of Studies only. Every look is written in the application's
     * history (who and when), so it can be checked later.
     */
    fun revealParentId(id: String, by: UserProfile): ug.bweranyangi.shared.model.ParentIdView? {
        if (by.role != ug.bweranyangi.shared.account.Role.Admin) {
            throw ForbiddenException("Only the Director of Studies can see a parent's full ID number")
        }
        val app = repo.find(id) ?: return null
        val g = app.guardian
        if (g.nin.isNullOrBlank() && g.passport.isNullOrBlank()) throw BadRequestException("This application has no parent's ID number")
        if (ug.bweranyangi.server.common.IdVault.isEncrypted(g.nin) || ug.bweranyangi.server.common.IdVault.isEncrypted(g.passport) || (g.nin == null && g.passport == null)) {
            throw BadRequestException("The ID number cannot be read: the server's data key (BWERAS_DATA_KEY) has changed")
        }
        ChangeHistory.note(db, id, by.fullName, "Parent's ID number viewed")
        log.info("{} viewed the parent's ID number on {}", by.username, id)
        return ug.bweranyangi.shared.model.ParentIdView(g.nin, g.passport)
    }

    /** The learner whose commitment fee was already recorded with this receipt number (spaces, dashes and case ignored) */
    fun receiptUsedBy(receipt: String, except: String? = null): Application? {
        val key = receiptKey(receipt).takeIf { it.isNotEmpty() } ?: return null
        return repo.list(EntryClass.entries).firstOrNull { a ->
            a.id != except && a.commitmentFee?.received == true && a.commitmentFee?.receiptNumber?.let(::receiptKey) == key
        }
    }

    private fun receiptKey(r: String) = r.filter { it.isLetterOrDigit() }.uppercase()

    /** Which message goes with an outcome */
    private fun kindFor(status: ApplicationStatus): NoticeKind? = when (status) {
        ApplicationStatus.Admitted -> NoticeKind.Admission
        ApplicationStatus.Waitlisted -> NoticeKind.Waitlisted
        ApplicationStatus.Rejected -> NoticeKind.Regret
        else -> null
    }

    private fun Application.toldAbout(kind: NoticeKind?) = kind != null && notices.any { it.kind == kind && it.delivered }

    /**
     * Tells the parent the outcome (admitted / waiting list / not admitted) by SMS + email,
     * or records that the office told them itself.
     */
    suspend fun notify(id: String, send: Boolean, by: UserProfile?): Application? {
        val app = repo.find(id) ?: return null
        val kind = kindFor(app.status) ?: throw BadRequestException("Decide first (admit, waiting list or not admitted), then tell the parent")
        val settings = settings()
        val notices = if (send) {
            if (!notifier.anyEnabled) {
                throw BadRequestException("SMS and email are not set up on the server yet. Call or text the parent, then press \"Mark as told\".")
            }
            when (kind) {
                NoticeKind.Admission -> notifier.admitted(app, settings, trackUrl, by?.fullName)
                NoticeKind.Waitlisted -> notifier.waitlisted(app, trackUrl, by?.fullName)
                else -> notifier.regret(app, by?.fullName)
            }.ifEmpty {
                throw BadRequestException("Nothing could be sent: SMS is not set up and the parent gave no email address.")
            }
        } else {
            val text = when (kind) {
                NoticeKind.Admission -> ParentMessages.admission(app, settings, trackUrl)
                NoticeKind.Waitlisted -> ParentMessages.waitlistSms(app, trackUrl)
                else -> ParentMessages.regretSms(app)
            }
            listOf(ParentNotice(NoticeChannel.Manual, kind, app.guardian.phone, text, now(), by?.fullName))
        }
        return addNotices(app.id, notices)
    }

    /**
     * When a class is full: everyone still waiting for a decision (and the waiting list) becomes
     * "not admitted", and each parent is told by SMS + email. Director of Studies only.
     */
    suspend fun closeOut(cls: EntryClass, send: Boolean, by: UserProfile): CloseOutResult {
        if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can close a class")
        val open = repo.list(listOf(cls)).filter {
            it.status == ApplicationStatus.Submitted || it.status == ApplicationStatus.UnderReview || it.status == ApplicationStatus.Waitlisted
        }
        var notified = 0
        open.forEach { a ->
            val u = decide(a.id, ApplicationStatus.Rejected, "Places full - closed by ${by.fullName}", by, notifyParent = send)
            if (u != null && u.toldAbout(NoticeKind.Regret)) notified++
        }
        log.info("{} closed {}: {} not admitted, {} told", by.username, cls.label, open.size, notified)
        return CloseOutResult(cls.label, open.size, notified)
    }

    /** Figures for the admissions overview dashboard */
    fun metrics(): AdmissionMetrics {
        val all = repo.list(EntryClass.entries)
        val s = settings()
        fun of(label: String, apps: List<Application>, places: Int) = ClassMetrics(
            classLabel = label,
            applied = apps.size,
            onTime = apps.count { !it.late },
            late = apps.count { it.late },
            walkIns = apps.count { it.source == ApplicationSource.WalkIn },
            pending = apps.count { it.status == ApplicationStatus.Submitted || it.status == ApplicationStatus.UnderReview },
            admitted = apps.count { it.status == ApplicationStatus.Admitted },
            confirmed = apps.count { it.placeConfirmed },
            waitlisted = apps.count { it.status == ApplicationStatus.Waitlisted },
            notAdmitted = apps.count { it.status == ApplicationStatus.Rejected },
            places = places,
        )
        val classes = EntryClass.entries.map { c -> of(c.label, all.filter { it.entryClass == c }, s.placesFor(c)) }
        val since = ug.bweranyangi.server.common.SchoolTime.today().minusDays(60).toString()
        val perDay = all.filter { it.createdAt.take(10) >= since }
            .groupBy { it.createdAt.take(10) }
            .toSortedMap()
            .map { (d, list) -> DayCount(d, list.count { !it.late }, list.count { it.late }) }
        val notices = all.flatMap { it.notices }.filter { it.channel != NoticeChannel.Manual }
        val messages = NoticeKind.entries.map { k ->
            MessageCount(k.label, notices.count { it.kind == k && it.delivered }, notices.count { it.kind == k && !it.delivered })
        }
        return AdmissionMetrics(
            total = of("All classes", all, classes.sumOf { it.places }),
            classes = classes,
            perDay = perDay,
            messages = messages,
            closingDate = s.closingDate,
            generatedAt = now(),
        )
    }

    // ------------------------------------------------------------------ settings (stored in web_items)

    private val settingsId = "admission-settings"

    fun settings(): AdmissionSettings = transaction(db) {
        WebItemsTable.selectAll().where { WebItemsTable.id eq settingsId }.firstOrNull()
            ?.let { BwerasJson.decodeFromString(AdmissionSettings.serializer(), it[WebItemsTable.payload]) }
    } ?: AdmissionSettings()

    fun saveSettings(s: AdmissionSettings, by: UserProfile): AdmissionSettings {
        if (by.role != Role.Admin) throw ForbiddenException("Only the Director of Studies can change the commitment fee settings")
        if (s.oLevelFeeUgx < 0 || s.aLevelFeeUgx < 0) throw BadRequestException("Fees cannot be negative")
        if (s.deadline.isNotBlank() && !Regex("""\d{4}-\d{2}-\d{2}""").matches(s.deadline)) throw BadRequestException("Deadline must be a date like 2026-12-15")
        if (s.daysToPay !in 1..120) throw BadRequestException("Days to pay must be between 1 and 120")
        if (s.deleteUnsuccessfulAfterMonths !in 0..60) throw BadRequestException("Keep old applications for 0 to 60 months (0 = keep them)")
        ug.bweranyangi.shared.validation.ApplicationValidator.let { v ->
            val p = s.smsTopUpPhone.trim().takeIf { it.isNotEmpty() }?.let { v.normalisePhone(it) }.orEmpty()
            if (p.isNotEmpty() || s.smsTopUpEmail.isNotBlank()) {
                v.contactError(p.ifEmpty { "+256700000000" }, "", s.smsTopUpEmail.trim())
                    ?.let { throw BadRequestException("Who tops up SMS credit: " + it.replaceFirstChar { c -> c.lowercase() }) }
            }
        }
        if (s.closingDate.isNotBlank() && !Regex("""\d{4}-\d{2}-\d{2}""").matches(s.closingDate)) throw BadRequestException("Closing date must be a date like 2026-12-15")
        val clean = s.copy(
            bankName = s.bankName.trim().take(80), accountName = s.accountName.trim().take(120),
            accountNumber = s.accountNumber.trim().take(40), branch = s.branch.trim().take(80),
            instructions = s.instructions.trim().take(400),
            collectionInstructions = s.collectionInstructions.trim().take(400),
            // Houses and beds, and the fees structure and requirements list, are saved on their own, so an older
            // settings screen cannot undo them
            dormitories = settings().dormitories,
            fees = settings().fees,
            requirements = settings().requirements,
            streamCapacity = s.streamCapacity.mapValues { (_, v) -> v.coerceIn(10, 500) },
            places = s.places.mapValues { (_, v) -> v.coerceIn(0, 5000) },
        )
        store(clean)
        return clean
    }

    private fun store(clean: AdmissionSettings) {
        val json = BwerasJson.encodeToString(AdmissionSettings.serializer(), clean)
        transaction(db) {
            val before = WebItemsTable.selectAll().where { WebItemsTable.id eq settingsId }.firstOrNull()?.get(WebItemsTable.payload)
            val exists = before != null
            // Changes made by a person go in the change history (not the demo set-up at start-up)
            ChangeHistory.Actor.current.get()?.let { who ->
                ChangeHistory.record(
                    ChangeHistory.SETTINGS, before?.let { BwerasJson.parseToJsonElement(it) }, BwerasJson.parseToJsonElement(json), who,
                    first = "Settings saved",
                )
            }
            if (exists) {
                WebItemsTable.update({ WebItemsTable.id eq settingsId }) { it[payload] = json; it[sortKey] = now() }
            } else {
                WebItemsTable.insert {
                    it[id] = settingsId; it[kind] = "ADMISSIONS"; it[sortKey] = now(); it[payload] = json; it[createdAt] = now()
                }
            }
        }
    }

    /**
     * Demo only: beds taken by continuing students (about 85% of each house), so the sample intake fills the rest.
     * Only while no house has any beds marked taken.
     */
    fun seedDemoDormitories() {
        if (takenCounted) return
        val s = settings()
        if (s.dormitories.any { it.takenBeds > 0 }) return
        store(s.copy(dormitories = s.dormitories.map { it.copy(takenBeds = (it.beds * 0.85).toInt()) }))
    }

    /** Demo only: example fee settings so the flow can be tried (the school must replace them) */
    fun seedDemoSettings() {
        if (transaction(db) { WebItemsTable.selectAll().where { WebItemsTable.id eq settingsId }.count() } > 0) return
        val demo = AdmissionSettings(
            daysToPay = 14,
            bankName = "Example Bank (demo)", accountNumber = "0000000000", branch = "Bushenyi",
        )
        val json = BwerasJson.encodeToString(AdmissionSettings.serializer(), demo)
        transaction(db) { WebItemsTable.insert { it[id] = settingsId; it[kind] = "ADMISSIONS"; it[sortKey] = now(); it[payload] = json; it[createdAt] = now() } }
    }
}
