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

    fun today(): SimpleDate = LocalDate.now().let { SimpleDate(it.year, it.monthValue, it.dayOfMonth) }

    fun now(): String = Instant.now().toString()

    fun newId(cls: EntryClass): String =
        "${cls.slug}-${Admissions.INTAKE_YEAR}-" + UUID.randomUUID().toString().replace("-", "").take(8)

    /** Validates and stores a new application. Returns the saved application or the validation errors. */
    fun submit(app: Application, document: UploadedFile?): Pair<Application?, ValidationResult> {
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

        val storedPath = storeDocument(app.id, document!!)
        val saved = repo.save(app.copy(documentPath = storedPath, late = settings().isLate(app.entryClass, LocalDate.now().toString())))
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
    private fun addNotices(id: String, notices: List<ug.bweranyangi.shared.model.ParentNotice>): Application? {
        val app = repo.find(id) ?: return null
        return repo.save(app.copy(notices = app.notices + notices, updatedAt = now()))
    }

    private fun storeDocument(appId: String, file: UploadedFile): String {
        val safeName = file.originalName.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)
        val dir = File(uploadsDir, appId).apply { mkdirs() }
        val target = File(dir, safeName)
        target.writeBytes(file.bytes)
        ug.bweranyangi.server.db.FileMirror.saved(target)
        return target.relativeTo(File(config.dataDir)).invariantSeparatorsPath
    }

    fun documentFile(app: Application): File? =
        app.documentPath?.let { File(config.dataDir, it) }?.takeIf { it.exists() }

    fun find(id: String): Application? = repo.find(id)

    fun list(group: ApplicantGroup): List<Application> {
        return repo.list(listOf(group.entryClass)).sortedWith(compareBy<Application> { it.score ?: 99 }.thenBy { it.createdAt })
    }

    fun stats(group: ApplicantGroup): ApplicationStats {
        val apps = list(group)
        val admitted = apps.filter { it.status == ApplicationStatus.Admitted }
        val awaiting = admitted.filter { it.commitmentFee?.received != true }
        val todayIso = LocalDate.now().toString()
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
        )
    }

    /** Admit / decline / review. Admitting sets the commitment fee and (if set up) texts the parent. */
    suspend fun decide(id: String, status: ApplicationStatus, note: String?, by: UserProfile?, notifyParent: Boolean = true): Application? {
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
            val seq = repo.countAdmitted(app.entryClass) + 1
            "BGS/${app.entryClass.name}/${Admissions.INTAKE_YEAR}/" + seq.toString().padStart(3, '0')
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
                updatedAt = now(),
            ),
        )
        if (admitted) saved = placeIfMissing(saved.id) ?: saved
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

    // ------------------------------------------------------------------ streams and houses

    /** Every admitted learner of this intake, all classes */
    fun admittedAll(): List<Application> =
        repo.list(EntryClass.entries).filter { it.status == ApplicationStatus.Admitted }

    /**
     * Places an admitted learner:
     * - stream: as many streams as her class needs so none exceeds the stream size limit (100 by default);
     *   she goes to the emptiest of those, so stream A fills to the limit before B opens. "Balance streams"
     *   later shares everyone evenly once the numbers are known.
     * - house: the house with the fewest learners of her class, then the fewest overall.
     * Keeps a stream / house already set. Synchronized so two admissions at once cannot both take the last place.
     */
    @Synchronized
    fun placeIfMissing(id: String): Application? {
        val app = repo.find(id) ?: return null
        if (app.status != ApplicationStatus.Admitted) return app
        if (app.stream != null && app.house != null) return app
        val s = settings()
        val others = admittedAll().filter { it.id != app.id }
        val sameClass = others.filter { it.entryClass == app.entryClass }
        val stream = app.stream ?: run {
            val cap = s.capacityFor(app.entryClass)
            val count = sameClass.groupingBy { it.stream }.eachCount()
            val n = Streams.needed(sameClass.size + 1, cap)
            (0 until n).map(Streams::name)
                .filter { (count[it] ?: 0) < cap }
                .minWithOrNull(compareBy<String> { count[it] ?: 0 }.then(Streams.order))
                ?: generateSequence(n) { it + 1 }.map(Streams::name).first { (count[it] ?: 0) < cap }
        }
        val house = app.house ?: s.houses.filter { it.isNotBlank() }.withIndex()
            .minWithOrNull(
                compareBy<IndexedValue<String>> { (_, h) -> sameClass.count { it.house == h } }
                    .thenBy { (_, h) -> others.count { it.house == h } }
                    .thenBy { it.index },
            )?.value
        return repo.save(app.copy(stream = stream, house = house, updatedAt = now()))
    }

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
        if (ug.bweranyangi.shared.validation.ApplicationValidator.parentIdError(r.guardianNin, r.guardianPassport) != null) {
            e += "the parent's NIN (14 characters starting CM or CF) or, if they have none, a passport number"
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
            ),
            residence = ug.bweranyangi.shared.model.Residence.Boarding, // full boarding school
            status = ApplicationStatus.UnderReview,
            source = ApplicationSource.WalkIn,
            late = settings().isLate(r.entryClass, LocalDate.now().toString()),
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
            .filter { it.status == ApplicationStatus.Admitted && (it.stream == null || it.house == null) }
            .sortedBy { it.admissionNumber ?: it.id }
        missing.forEach { placeIfMissing(it.id) }
        return missing.size
    }

    /** The office moves a learner to another stream or house */
    fun setPlacement(id: String, stream: String?, house: String?, by: UserProfile): Application? {
        val app = repo.find(id) ?: return null
        if (app.status != ApplicationStatus.Admitted) throw BadRequestException("Only admitted learners are placed in streams and houses")
        val s = settings()
        val st = stream?.trim()?.takeIf { it.isNotEmpty() }
        val h = house?.trim()?.takeIf { it.isNotEmpty() }
        if (st != null && !Streams.isValid(st)) throw BadRequestException("A stream is a letter, e.g. A")
        if (h != null && h !in s.houses) throw BadRequestException("$h is not one of the houses")
        log.info("{} moved {} to stream {} / house {}", by.username, app.id, st, h)
        return repo.save(app.copy(stream = st, house = h, updatedAt = now()))
    }

    private fun dueDate(s: AdmissionSettings): String =
        s.deadline.takeIf { it.length == 10 && it > LocalDate.now().toString() }
            ?: LocalDate.now().plusDays(s.daysToPay.coerceIn(1, 120).toLong()).toString()

    /** Records (or undoes) the bank receipt for the commitment fee - this confirms the place */
    fun recordFee(id: String, r: FeeReceiptRequest, by: UserProfile): Application? {
        val app = repo.find(id) ?: return null
        if (app.status != ApplicationStatus.Admitted) throw BadRequestException("Only admitted learners pay the commitment fee")
        val fee = app.commitmentFee ?: CommitmentFee(settings().feeFor(app.entryClass), dueDate(settings()))
        val updated = if (r.received) {
            val receipt = r.receiptNumber.trim()
            if (receipt.isEmpty()) throw BadRequestException("Enter the bank receipt / deposit slip number")
            if (r.amountPaidUgx <= 0) throw BadRequestException("Enter the amount paid")
            if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(r.paidOn) || r.paidOn > LocalDate.now().toString()) {
                throw BadRequestException("Enter the date paid (not in the future)")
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
        val since = LocalDate.now().minusDays(60).toString()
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
        if (s.houses.none { it.isNotBlank() }) throw BadRequestException("Enter at least one house")
        if (s.closingDate.isNotBlank() && !Regex("""\d{4}-\d{2}-\d{2}""").matches(s.closingDate)) throw BadRequestException("Closing date must be a date like 2026-12-15")
        val clean = s.copy(
            bankName = s.bankName.trim().take(80), accountName = s.accountName.trim().take(120),
            accountNumber = s.accountNumber.trim().take(40), branch = s.branch.trim().take(80),
            instructions = s.instructions.trim().take(400),
            collectionInstructions = s.collectionInstructions.trim().take(400),
            houses = s.houses.map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinct(),
            streamCapacity = s.streamCapacity.mapValues { (_, v) -> v.coerceIn(10, 500) },
            places = s.places.mapValues { (_, v) -> v.coerceIn(0, 5000) },
        )
        val json = BwerasJson.encodeToString(AdmissionSettings.serializer(), clean)
        transaction(db) {
            val exists = WebItemsTable.selectAll().where { WebItemsTable.id eq settingsId }.count() > 0
            if (exists) {
                WebItemsTable.update({ WebItemsTable.id eq settingsId }) { it[payload] = json; it[sortKey] = now() }
            } else {
                WebItemsTable.insert {
                    it[id] = settingsId; it[kind] = "ADMISSIONS"; it[sortKey] = now(); it[payload] = json; it[createdAt] = now()
                }
            }
        }
        return clean
    }

    /** Demo only: example fee settings so the flow can be tried (the school must replace them) */
    fun seedDemoSettings() {
        if (transaction(db) { WebItemsTable.selectAll().where { WebItemsTable.id eq settingsId }.count() } > 0) return
        val demo = AdmissionSettings(
            oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, daysToPay = 14,
            bankName = "Example Bank (demo)", accountNumber = "0000000000", branch = "Bushenyi",
        )
        val json = BwerasJson.encodeToString(AdmissionSettings.serializer(), demo)
        transaction(db) { WebItemsTable.insert { it[id] = settingsId; it[kind] = "ADMISSIONS"; it[sortKey] = now(); it[payload] = json; it[createdAt] = now() } }
    }
}
