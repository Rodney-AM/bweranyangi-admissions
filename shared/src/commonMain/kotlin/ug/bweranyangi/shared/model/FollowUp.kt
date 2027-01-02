package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable

// ============================================================================
// Follow-up after the decision: commitment fee reminders, releasing a place and
// offering it to the waiting list, possible duplicates, reporting day, interviews
// for transfers, messages to a group of parents and the admissions report.
// ============================================================================

// ---------------------------------------------------------------- releasing a place

@Serializable
enum class ReleaseReason(val label: String) {
    FeeNotPaid("Commitment fee not paid by the deadline"),
    Withdrawn("The parent withdrew"),
    Other("Other reason"),
}

/** Kept on the application when an admitted learner's place is given up (her admission number is not reused) */
@Serializable
data class ReleasedPlace(
    val reason: ReleaseReason,
    val note: String? = null,
    val admissionNumber: String? = null,
    val at: String,
    val by: String,
)

/** Body of POST /api/v1/applications/{id}/release */
@Serializable
data class ReleaseRequest(
    val reason: ReleaseReason = ReleaseReason.FeeNotPaid,
    val note: String? = null,
    /** Tell the parent by SMS / email that the place has been released */
    val notifyParent: Boolean = true,
    /** Offer the freed place to the next learner on the waiting list straight away */
    val offerNext: Boolean = false,
)

/** Body of POST /api/v1/applications/release-overdue?group=… */
@Serializable
data class ReleaseOverdueRequest(val notifyParent: Boolean = true, val offerNext: Boolean = false)

@Serializable
data class ReleaseResult(
    val released: List<String>,
    /** Learners admitted from the waiting list into the freed places */
    val offered: List<String> = emptyList(),
)

/** GET /api/v1/applications/waiting-list?group=… - the waiting list in the order places are offered */
@Serializable
data class WaitingListView(
    val classLabel: String,
    /** Application ids, next in line first */
    val order: List<String>,
    /** Places set for the class (0 = not set) */
    val places: Int,
    val admitted: Int,
) {
    /** Free places when the number of places is set; null when it is not */
    val freePlaces: Int? get() = if (places > 0) (places - admitted).coerceAtLeast(0) else null
}

// ---------------------------------------------------------------- possible duplicates

@Serializable
data class DuplicateHint(val otherId: String, val otherName: String, val otherClass: String, val reason: String)

// ---------------------------------------------------------------- reporting day

/** What the parent is told about reporting, once the place is confirmed */
@Serializable
data class ReportingInfo(
    /** YYYY-MM-DD, blank when the school has not set it yet */
    val date: String,
    val time: String,
    val whatToBring: List<String>,
)

/** Body of POST /api/v1/applications/{id}/reported */
@Serializable
data class ReportedRequest(val reported: Boolean = true)

// ---------------------------------------------------------------- interviews and tests

@Serializable
enum class InterviewKind(val label: String) {
    Interview("Interview"),
    Test("Placement test"),
    Both("Interview and test"),
}

@Serializable
enum class InterviewOutcome(val label: String) {
    Passed("Passed"),
    Failed("Did not pass"),
    Absent("Did not come"),
}

@Serializable
data class Interview(
    val kind: InterviewKind = InterviewKind.Interview,
    /** YYYY-MM-DD */
    val date: String,
    /** e.g. "9:00 am" */
    val time: String,
    val place: String,
    /** What to bring / anything the parent should know */
    val note: String = "",
    val scheduledBy: String,
    val scheduledAt: String,
    val outcome: InterviewOutcome? = null,
    /** Marks or a short score, e.g. "68%" */
    val score: String? = null,
    val remarks: String? = null,
    val recordedBy: String? = null,
    val recordedAt: String? = null,
) {
    val done: Boolean get() = outcome != null
}

/** Body of POST /api/v1/applications/{id}/interview */
@Serializable
data class InterviewRequest(
    val kind: InterviewKind = InterviewKind.Interview,
    val date: String,
    val time: String,
    val place: String,
    val note: String = "",
    val notifyParent: Boolean = true,
)

/** Body of POST /api/v1/applications/{id}/interview/result */
@Serializable
data class InterviewResultRequest(val outcome: InterviewOutcome, val score: String? = null, val remarks: String? = null)

/** What the parent sees while tracking, once an interview or test is set */
@Serializable
data class InterviewNotice(val kind: InterviewKind, val date: String, val time: String, val place: String, val note: String)

// ---------------------------------------------------------------- messages to a group

@Serializable
enum class GroupAudience(val label: String) {
    All("Every applicant"),
    ToReview("Awaiting a decision"),
    Admitted("Admitted (paid or not)"),
    FeeNotPaid("Admitted, fee not paid"),
    Confirmed("Places confirmed"),
    NotReported("Confirmed, not yet reported"),
    Interview("Interview or test set, no result yet"),
    Waitlisted("Waiting list"),
    NotAdmitted("Not admitted"),
}

/** Body of POST /api/v1/admissions/messages (preview = true counts and prices without sending) */
@Serializable
data class GroupMessageRequest(
    /** Class label ("S.1") or null for every class */
    val classLabel: String? = null,
    val audience: GroupAudience,
    /** The SMS text. {name} = the learner's name, {ref} = the reference, {adm} = the admission number */
    val text: String,
    val sms: Boolean = true,
    val email: Boolean = true,
    val preview: Boolean = true,
)

@Serializable
data class GroupMessagePreview(
    val recipients: Int,
    val withEmail: Int,
    /** SMS pages for the longest message: 1 when every message fits in one SMS (160 characters) */
    val smsPages: Int,
    val estimatedCostUgx: Long,
    /** First names of the group, alphabetical (at most 12) */
    val sample: List<String>,
    /** The first message as it will be sent */
    val example: String,
    /** Characters in the longest SMS of the group (with the longest name) */
    val longest: Int = 0,
    /** Learners whose SMS would be longer than one SMS (at most 12): shorten the message before sending */
    val tooLong: List<String> = emptyList(),
)

@Serializable
data class GroupMessageLog(
    val id: String,
    val classLabel: String?,
    val audience: GroupAudience,
    val text: String,
    val recipients: Int,
    val smsSent: Int,
    val smsFailed: Int,
    val emailsSent: Int,
    val by: String,
    val at: String,
)

object SmsPages {
    /** Billed pages: one page is 160 characters; a longer message is split into pages of 153 */
    fun count(text: String): Int = when {
        text.isEmpty() -> 0
        text.length <= 160 -> 1
        else -> (text.length + 152) / 153
    }

    /** Fills {name}, {ref}, {adm} and {class} for one application, in the SMS alphabet */
    fun fill(text: String, app: Application): String = Sms.clean(
        text
            .replace("{name}", app.learner.fullName.trim())
            .replace("{ref}", app.id)
            .replace("{adm}", app.admissionNumber ?: app.id)
            .replace("{class}", app.entryClass.label),
    )
}

// ---------------------------------------------------------------- admissions report

@Serializable
data class ReportClassRow(
    val classLabel: String,
    val applied: Int,
    val onTime: Int,
    val late: Int,
    val walkIns: Int,
    val admitted: Int,
    val confirmed: Int,
    val reported: Int,
    val waitlisted: Int,
    val notAdmitted: Int,
    val released: Int,
    val feeCollectedUgx: Long,
)

@Serializable
data class CountRow(
    val label: String,
    val count: Int,
    val admitted: Int = 0,
    /** Commitment fee paid (place confirmed) */
    val confirmed: Int = 0,
    val reported: Int = 0,
)

/** Places offered in a class that were not taken up, and why */
@Serializable
data class NotTakenUpRow(
    val classLabel: String,
    /** Admitted, including places later released */
    val offered: Int,
    val confirmed: Int,
    val feeNotPaid: Int,
    val withdrew: Int,
    val otherReason: Int,
    /** Admitted, fee not received yet, place not released */
    val stillUnpaid: Int,
    /** Place confirmed but she has not reported (after reporting day) */
    val didNotReport: Int = 0,
)

/** Results spread for one class: S.1 by PLE division, S.5 by combination */
@Serializable
data class GradeSpread(val classLabel: String, val exam: String, val rows: List<CountRow>)

@Serializable
data class AdmissionsReport(
    val intakeYear: Int,
    val classes: List<ReportClassRow>,
    val total: ReportClassRow,
    /** Applications by the parent's district, most first */
    val districts: List<CountRow>,
    /** Applications by previous school, most first */
    val schools: List<CountRow>,
    val grades: List<GradeSpread>,
    /** S.1 applicants by primary school, most first */
    val primarySchools: List<CountRow> = emptyList(),
    /** S.5 applicants by O-level school, most first */
    val oLevelSchools: List<CountRow> = emptyList(),
    val notTakenUp: List<NotTakenUpRow> = emptyList(),
    val generatedAt: String,
)

// ---------------------------------------------------------------- the parent messages for these steps

object FollowUpMessages {
    private val S = ug.bweranyangi.shared.school.School
    private val P = Sms.SIGN
    private fun name(app: Application) = app.learner.fullName.trim().replace(Regex("\\s+"), " ")
    private fun date(iso: String) = ParentMessages.prettyDate(iso)
    private fun longDate(iso: String) = ParentMessages.longDate(iso)
    private fun greeting(app: Application) = ParentEmail.greeting(app.guardian.fullName)

    // ---------------------------------------------------------------- commitment fee reminder ([today]: the deadline itself)

    fun feeReminderSms(app: Application, s: AdmissionSettings, trackUrl: String, today: Boolean): String {
        val fee = app.commitmentFee
        val amount = fee?.takeIf { it.amountUgx > 0 }?.let { ParentMessages.ugx(it.amountUgx) } ?: "the commitment fee"
        val due = fee?.let { date(it.dueDate) }.orEmpty()
        val c = app.entryClass.label
        val bank = ParentMessages.bankShort(s)
        return ParentMessages.fitSms(app) { n ->
            val start = if (today) "$P TODAY is the last day to pay $amount for $n ($c)" else "$P Reminder: please pay $amount for $n ($c) by $due"
            listOf(
                "$start$bank. Unpaid places may be offered to other applicants.",
                "$start$bank, or the place may be released.",
                "$start$bank.",
                "$start, or the place may be released. Tel ${S.PHONE}.",
                "$start. Tel ${S.PHONE}.",
            )
        }
    }

    fun feeReminderEmail(app: Application, s: AdmissionSettings, trackUrl: String, today: Boolean): ParentEmail {
        val fee = app.commitmentFee
        return ParentEmail(
            subject = (if (today) "Commitment fee due today" else "Reminder: commitment fee") + " - ${name(app)} (${app.entryClass.label})",
            title = "Commitment fee for ${name(app)}, ${app.entryClass.label}",
            greeting = greeting(app),
            parts = listOfNotNull(
                EmailPart.Paragraph(
                    if (today) "Today is the last day to pay the commitment fee that confirms the place of ${name(app)} in ${app.entryClass.label}."
                    else "This is a kind reminder that the commitment fee for ${name(app)} (${app.entryClass.label}) is due by ${fee?.let { longDate(it.dueDate) }.orEmpty()}.",
                    strong = true,
                ),
                EmailPart.Details(buildList {
                    add("Amount" to (fee?.takeIf { it.amountUgx > 0 }?.let { ParentMessages.ugx(it.amountUgx) } ?: "Please ask the school office"))
                    fee?.let { add("Pay by" to longDate(it.dueDate)) }
                    if (s.accountNumber.isNotBlank()) {
                        add("Bank" to s.bankName)
                        add("Account name" to s.accountName)
                        add("Account number" to s.accountNumber)
                    }
                    add("Reference number" to app.id)
                }),
                EmailPart.Paragraph("Once you have paid, please bring the bank receipt to the school to collect the admission letter. If you have already paid, kindly disregard this reminder."),
                EmailPart.Note("If the commitment fee is not paid by the deadline, the place may be offered to another applicant."),
                EmailPart.Link("Track the application", trackUrl),
            ),
        )
    }

    // ---------------------------------------------------------------- place confirmed (fee received), with the reporting date

    /**
     * The fee is recorded: the place is confirmed and the admission letter (only printed now) is ready. The parent is
     * told to come to the school to collect it, with the bank receipt - that comes first; the reporting date is added
     * when it fits (it is on the letter, and the reminders give it too).
     */
    fun confirmedSms(app: Application, r: ReportingInfo, trackUrl: String): String {
        val c = app.entryClass.label
        val collect = "Please come to the school with the bank receipt to collect the admission letter."
        val collect2 = "Come to the school with the bank receipt to collect the admission letter."
        val collect3 = "Collect the admission letter at the school."
        return ParentMessages.fitSms(app) { n ->
            val when1 = if (r.date.isNotBlank()) " Reporting: ${date(r.date)}." else ""
            listOfNotNull(
                "$P Fee received. The $c place of $n is CONFIRMED. $collect$when1",
                "$P Fee received. The $c place of $n is CONFIRMED. $collect2$when1",
                "$P Fee received. $c place of $n CONFIRMED. $collect2$when1",
                "$P Fee received. The $c place of $n is CONFIRMED. $collect",
                "$P Fee received. The $c place of $n is CONFIRMED. $collect2",
                "$P Fee received. $c place of $n CONFIRMED. $collect2",
                "$P Fee received. $c place of $n CONFIRMED. Come to the school to collect the admission letter.",
                "$P Fee received. $c place of $n CONFIRMED. $collect3",
            )
        }
    }

    /** Where and when to collect the letter, from the school's own collection instructions (without "After paying,") */
    internal fun collectionSentence(s: AdmissionSettings): String {
        val own = s.collectionInstructions.trim().replace(Regex("""^after paying,?\s*""", RegexOption.IGNORE_CASE), "")
            .replaceFirstChar { it.uppercase() }
        return own.ifEmpty { "Please come to the school's Admissions Office with the bank receipt to collect the admission letter." }
    }

    fun confirmedEmail(app: Application, r: ReportingInfo, trackUrl: String, s: AdmissionSettings = AdmissionSettings()): ParentEmail = ParentEmail(
        subject = "Place confirmed: collect the admission letter - ${name(app)} (${app.entryClass.label})",
        title = "Confirmation of admission to ${app.entryClass.label}: ${name(app)}",
        greeting = greeting(app),
        parts = listOfNotNull(
            EmailPart.Paragraph("We acknowledge receipt of the commitment fee for ${name(app)}. Her place in ${app.entryClass.label} at ${S.NAME} is now confirmed.", strong = true),
            EmailPart.Heading("Collect the admission letter"),
            EmailPart.Paragraph(ParentEmail.tidy(collectionSentence(s).let { if (it.contains("receipt", ignoreCase = true)) it else "$it Please bring the bank receipt." })),
            EmailPart.Paragraph("You will receive the admission letter together with the fees structure and the requirements list. Please collect them before the reporting day."),
            EmailPart.Details(listOfNotNull(
                app.admissionNumber?.let { "Admission number" to it },
                "Reporting date" to (if (r.date.isNotBlank()) longDate(r.date) else "To be communicated"),
                "Reporting time" to r.time,
                "Reference number" to app.id,
            )),
            if (r.whatToBring.isNotEmpty()) EmailPart.Heading("What to bring on the reporting day") else null,
            if (r.whatToBring.isNotEmpty()) EmailPart.Bullets(r.whatToBring.map { ParentEmail.tidy(it).removeSuffix(".") }) else null,
            EmailPart.Paragraph("We look forward to welcoming her to ${S.NAME}."),
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    // ---------------------------------------------------------------- reporting day reminder (7 and 2 days before)

    /** What she brings: the admission letter first, the parent's ID when the school does not have it yet, then the school's list */
    fun reportingChecklist(app: Application, r: ReportingInfo): List<String> = buildList {
        add("The admission letter")
        if (app.guardian.idPending) add("The parent's National ID or passport (the school has not recorded it yet)")
        r.whatToBring.map { ParentEmail.tidy(it).removeSuffix(".") }
            .filterNot { it.contains("admission letter", ignoreCase = true) || it.contains("commitment fee", ignoreCase = true) }
            .forEach { add(it) }
    }

    fun reportingReminderSms(app: Application, r: ReportingInfo): String {
        val c = app.entryClass.label
        val id = app.guardian.idPending
        return ParentMessages.fitSms(app) { n ->
            val start = "$P Reminder: $n reports to $c on ${date(r.date)}, ${r.time}."
            val start2 = "$P Reminder: $n reports to $c on ${date(r.date)}."
            listOfNotNull(
                if (id) "$start Bring the admission letter, the requirements and the parent's ID." else "$start Bring the admission letter and the items on the requirements list.",
                if (id) "$start Bring the admission letter and the parent's ID." else "$start Bring the admission letter and the requirements.",
                if (id) "$start2 Bring the admission letter and the parent's ID." else "$start2 Bring the admission letter and the requirements.",
                "$start2 Bring the admission letter.",
                start2,
            )
        }
    }

    fun reportingReminderEmail(app: Application, r: ReportingInfo, s: AdmissionSettings): ParentEmail {
        val level = SchoolLevel.of(app.entryClass)
        val needs = s.requirements.itemsFor(level)
        return ParentEmail(
            subject = "Reporting day ${date(r.date)} - ${name(app)} (${app.entryClass.label})",
            title = "Reporting day reminder: ${name(app)}",
            greeting = greeting(app),
            parts = listOfNotNull(
                EmailPart.Paragraph("This is a reminder that ${name(app)} reports to ${S.NAME} for ${app.entryClass.label} on ${longDate(r.date)}.", strong = true),
                EmailPart.Details(listOfNotNull(
                    "Reporting date" to longDate(r.date),
                    "Reporting time" to r.time,
                    app.admissionNumber?.let { "Admission number" to it },
                    app.house?.takeIf { it.isNotBlank() }?.let { "House" to it },
                    app.stream?.takeIf { it.isNotBlank() }?.let { "Stream" to it },
                )),
                EmailPart.Heading("Please bring"),
                EmailPart.Bullets(reportingChecklist(app, r)),
                if (needs.isNotEmpty()) EmailPart.Heading("From the requirements list (${level.short})") else null,
                if (needs.isNotEmpty()) EmailPart.Bullets(needs.map { if (it.quantity.isBlank()) it.item.trim() else "${it.item.trim()} (${it.quantity.trim()})" }) else null,
                if (needs.isNotEmpty() && s.requirements.notes.isNotBlank()) EmailPart.Paragraph(s.requirements.notes.trim()) else null,
                EmailPart.Paragraph("If you have not yet collected the admission letter, please collect it from the school's Admissions Office before the reporting day. For any questions, please call ${S.PHONE}."),
            ),
        )
    }

    // ---------------------------------------------------------------- place released

    fun releasedSms(app: Application, reason: ReleaseReason): String {
        val c = app.entryClass.label
        return ParentMessages.fitSms(app) { n ->
            when (reason) {
                ReleaseReason.FeeNotPaid -> listOf(
                    "$P The commitment fee for $n ($c) was not received by the deadline, so her place has been released. If you have paid, please call ${S.PHONE}.",
                    "$P The fee for $n ($c) was not received by the deadline, so her place has been released. If you have paid, call ${S.PHONE}.",
                    "$P The fee for $n ($c) was not received by the deadline, so her place has been released. Tel ${S.PHONE}.",
                )
                ReleaseReason.Withdrawn -> listOf(
                    "$P As you requested, the $c place of $n has been released. For any questions, please call ${S.PHONE}.",
                    "$P As you requested, the $c place of $n has been released. Tel ${S.PHONE}.",
                )
                ReleaseReason.Other -> listOf(
                    "$P The $c place of $n has been released. For any questions, please call ${S.PHONE}.",
                    "$P The $c place of $n has been released. Tel ${S.PHONE}.",
                )
            }
        }
    }

    fun releasedEmail(app: Application, reason: ReleaseReason): ParentEmail = ParentEmail(
        subject = "Place released - ${name(app)} (${app.entryClass.label})",
        title = "Admission to ${app.entryClass.label}: ${name(app)}",
        greeting = greeting(app),
        parts = listOf(
            EmailPart.Paragraph(
                when (reason) {
                    ReleaseReason.FeeNotPaid -> "We regret to inform you that the commitment fee for ${name(app)} was not received by the deadline. Her place in ${app.entryClass.label} has therefore been released and may be offered to another applicant."
                    ReleaseReason.Withdrawn -> "As you requested, the place of ${name(app)} in ${app.entryClass.label} has been released."
                    ReleaseReason.Other -> "This is to inform you that the place of ${name(app)} in ${app.entryClass.label} has been released."
                },
            ),
            EmailPart.Paragraph("If you have already paid, please bring the bank receipt to the school as soon as possible, or call the school office on ${S.PHONE}."),
            EmailPart.Details(listOf("Reference number" to app.id)),
        ),
    )

    // ---------------------------------------------------------------- interview or placement test

    private fun what(kind: InterviewKind) = when (kind) {
        InterviewKind.Interview -> "an interview"
        InterviewKind.Test -> "a placement test"
        InterviewKind.Both -> "an interview and placement test"
    }

    fun interviewSms(app: Application, i: Interview): String {
        val c = app.entryClass.label
        val w = what(i.kind)
        val note = ParentEmail.tidy(i.note)
        return ParentMessages.fitSms(app) { n ->
            val start = "$P $n ($c) is invited for $w on ${date(i.date)} at ${i.time}"
            listOfNotNull(
                note.takeIf { it.isNotEmpty() }?.let { "$start, ${i.place}. $it" },
                "$start, ${i.place}. If she cannot attend, please call ${S.PHONE}.",
                "$start, ${i.place}.",
                "$start. Tel ${S.PHONE}.",
            )
        }
    }

    fun interviewEmail(app: Application, i: Interview, trackUrl: String): ParentEmail = ParentEmail(
        subject = "Invitation for ${what(i.kind).substringAfter(' ')} on ${date(i.date)} - ${name(app)} (${app.entryClass.label})",
        title = "Invitation for ${what(i.kind).substringAfter(' ')}: ${name(app)}, ${app.entryClass.label}",
        greeting = greeting(app),
        parts = listOfNotNull(
            EmailPart.Paragraph("${name(app)} is invited for ${what(i.kind)} for a place in ${app.entryClass.label} at ${S.NAME}.", strong = true),
            EmailPart.Details(listOf("Date" to longDate(i.date), "Time" to i.time, "Venue" to i.place, "Reference number" to app.id)),
            ParentEmail.tidy(i.note).takeIf { it.isNotEmpty() }?.let { EmailPart.Paragraph(it) },
            EmailPart.Paragraph("If she is unable to attend on this day, please call the school office on ${S.PHONE} to arrange another date."),
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    // ---------------------------------------------------------------- a message to a group

    fun groupEmail(app: Application, text: String): ParentEmail = ParentEmail(
        subject = "Message from ${S.SHORT_NAME} - ${name(app)} (${app.entryClass.label})",
        title = "${name(app)}, ${app.entryClass.label}",
        greeting = greeting(app),
        parts = ParentEmail.tidy(text).split(Regex("\\n{1,}")).filter { it.isNotBlank() }.map { EmailPart.Paragraph(it.trim()) } +
            EmailPart.Details(listOf("Reference number" to app.id)),
    )
}

/** Body of POST /api/v1/applications/offer-next?group=… */
@Serializable
data class OfferNextRequest(val count: Int = 1)

/** Answer of POST /api/v1/admissions/reminders */
@Serializable
data class ReminderResult(val sent: Int)
