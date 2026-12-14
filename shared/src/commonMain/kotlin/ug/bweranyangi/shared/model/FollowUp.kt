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
    /** SMS pages for the longest message (a page is 160 characters, or 153 when the message needs several) */
    val smsPages: Int,
    val estimatedCostUgx: Long,
    /** First names of the group, alphabetical (at most 12) */
    val sample: List<String>,
    /** The first message as it will be sent */
    val example: String,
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

    /** Fills {name}, {ref}, {adm} and {class} for one application */
    fun fill(text: String, app: Application): String = text
        .replace("{name}", app.learner.fullName.trim())
        .replace("{ref}", app.id)
        .replace("{adm}", app.admissionNumber ?: app.id)
        .replace("{class}", app.entryClass.label)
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
data class CountRow(val label: String, val count: Int, val admitted: Int = 0)

/** Results spread for one class: S.1 by PLE division, S.5 by UCE division */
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
    val generatedAt: String,
)

// ---------------------------------------------------------------- the parent messages for these steps

object FollowUpMessages {
    private val S = ug.bweranyangi.shared.school.School
    private fun name(app: Application) = app.learner.fullName.trim()
    private fun date(iso: String) = ParentMessages.prettyDate(iso)

    // Commitment fee reminder: [today] true on the deadline itself
    fun feeReminderSms(app: Application, s: AdmissionSettings, trackUrl: String, today: Boolean): String {
        val fee = app.commitmentFee
        val amount = fee?.takeIf { it.amountUgx > 0 }?.let { ParentMessages.ugx(it.amountUgx) } ?: "the commitment fee"
        val due = fee?.let { date(it.dueDate) }.orEmpty()
        val bank = if (s.accountNumber.isNotBlank()) " at ${s.bankName}, acc ${s.accountNumber}" else ""
        val text = (if (today) "${S.SHORT_NAME}: TODAY is the last day to pay $amount" else "${S.SHORT_NAME}: Reminder: please pay $amount by $due") +
            " for ${name(app)} (${app.entryClass.label}$bank) and bring the bank receipt to school. " +
            "Unpaid places may be offered to others. Ref ${app.id} Tel ${S.PHONE}"
        return if (text.length <= ParentMessages.TWO_SMS_PAGES) text else text.replace(bank, "") + " Details: $trackUrl"
    }

    fun feeReminderEmail(app: Application, s: AdmissionSettings, trackUrl: String, today: Boolean): ParentEmail {
        val fee = app.commitmentFee
        return ParentEmail(
            subject = (if (today) "Today is the deadline: " else "Reminder: ") + "commitment fee for ${name(app)} (${app.entryClass.label})",
            greeting = "Dear ${app.guardian.fullName.trim()},",
            parts = listOfNotNull(
                EmailPart.Paragraph(
                    if (today) "Today is the last day to pay the commitment fee that confirms the place of ${name(app)} in ${app.entryClass.label}."
                    else "This is a reminder that the commitment fee for ${name(app)} (${app.entryClass.label}) is due by ${fee?.let { date(it.dueDate) }.orEmpty()}.",
                    strong = true,
                ),
                EmailPart.Details(buildList {
                    add("Amount" to (fee?.takeIf { it.amountUgx > 0 }?.let { ParentMessages.ugx(it.amountUgx) } ?: "Please ask the school office"))
                    fee?.let { add("Pay by" to date(it.dueDate)) }
                    if (s.accountNumber.isNotBlank()) {
                        add("Bank" to s.bankName); add("Account name" to s.accountName); add("Account number" to s.accountNumber)
                    }
                    add("Reference number" to app.id)
                }),
                EmailPart.Paragraph("Bring the bank receipt to the school to collect the admission form."),
                EmailPart.Note("If the commitment fee is not paid by the deadline, the place may be offered to another applicant."),
                EmailPart.Link("Track the application", trackUrl),
            ),
        )
    }

    // Place confirmed (fee received), with the reporting date
    fun confirmedSms(app: Application, r: ReportingInfo, trackUrl: String): String =
        "${S.SHORT_NAME}: Commitment fee received for ${name(app)} (${app.entryClass.label}). Her place is CONFIRMED. " +
            (if (r.date.isNotBlank()) "Reporting: ${date(r.date)}, ${r.time}. " else "We will tell you the reporting date. ") +
            "What to bring: $trackUrl Ref ${app.id} Tel ${S.PHONE}"

    fun confirmedEmail(app: Application, r: ReportingInfo, trackUrl: String): ParentEmail = ParentEmail(
        subject = "Place confirmed: ${name(app)} (${app.entryClass.label})",
        greeting = "Dear ${app.guardian.fullName.trim()},",
        parts = listOfNotNull(
            EmailPart.Paragraph("We have received the commitment fee for ${name(app)}. Her place in ${app.entryClass.label} at ${S.NAME} is confirmed.", strong = true),
            EmailPart.Details(listOfNotNull(
                app.admissionNumber?.let { "Admission number" to it },
                "Reporting date" to (if (r.date.isNotBlank()) date(r.date) else "To be announced"),
                "Reporting time" to r.time,
            )),
            if (r.whatToBring.isNotEmpty()) EmailPart.Heading("What to bring") else null,
            if (r.whatToBring.isNotEmpty()) EmailPart.Paragraph(r.whatToBring.joinToString("\n") { "- $it" }) else null,
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    // Place released
    fun releasedSms(app: Application, reason: ReleaseReason): String =
        "${S.SHORT_NAME}: " + when (reason) {
            ReleaseReason.FeeNotPaid -> "As the commitment fee for ${name(app)} (${app.entryClass.label}) was not received by the deadline, her place has been released."
            ReleaseReason.Withdrawn -> "As you asked, the ${app.entryClass.label} place for ${name(app)} has been released."
            ReleaseReason.Other -> "The ${app.entryClass.label} place for ${name(app)} has been released."
        } + " If you have paid, please bring the bank receipt to the school at once. Ref ${app.id} Tel ${S.PHONE}"

    fun releasedEmail(app: Application, reason: ReleaseReason): ParentEmail = ParentEmail(
        subject = "Place released: ${name(app)} (${app.entryClass.label})",
        greeting = "Dear ${app.guardian.fullName.trim()},",
        parts = listOf(
            EmailPart.Paragraph(
                when (reason) {
                    ReleaseReason.FeeNotPaid -> "We did not receive the commitment fee for ${name(app)} by the deadline, so her place in ${app.entryClass.label} has been released and may be offered to another applicant."
                    ReleaseReason.Withdrawn -> "As you asked, the place of ${name(app)} in ${app.entryClass.label} has been released."
                    ReleaseReason.Other -> "The place of ${name(app)} in ${app.entryClass.label} has been released."
                },
            ),
            EmailPart.Paragraph("If you have already paid, please bring the bank receipt to the school as soon as possible, or call ${S.PHONE}."),
            EmailPart.Details(listOf("Reference number" to app.id)),
        ),
    )

    // Interview or placement test
    fun interviewSms(app: Application, i: Interview): String {
        val what = when (i.kind) {
            InterviewKind.Interview -> "an interview"
            InterviewKind.Test -> "a placement test"
            InterviewKind.Both -> "an interview and placement test"
        }
        val text = "${S.SHORT_NAME}: ${name(app)} (${app.entryClass.label}) is invited for $what on ${date(i.date)} at ${i.time}, ${i.place}. " +
            i.note.trim().let { if (it.isEmpty()) "" else "$it " } + "Ref ${app.id} Tel ${S.PHONE}"
        return if (text.length <= ParentMessages.TWO_SMS_PAGES) text
        else "${S.SHORT_NAME}: ${name(app)} (${app.entryClass.label}) is invited for $what on ${date(i.date)} at ${i.time}, ${i.place}. Ref ${app.id} Tel ${S.PHONE}"
    }

    fun interviewEmail(app: Application, i: Interview, trackUrl: String): ParentEmail = ParentEmail(
        subject = "${i.kind.label}: ${name(app)} (${app.entryClass.label}) on ${date(i.date)}",
        greeting = "Dear ${app.guardian.fullName.trim()},",
        parts = listOfNotNull(
            EmailPart.Paragraph("${name(app)} is invited for ${i.kind.label.lowercase()} for a place in ${app.entryClass.label} at ${S.NAME}.", strong = true),
            EmailPart.Details(listOf("Date" to date(i.date), "Time" to i.time, "Place" to i.place, "Reference number" to app.id)),
            i.note.trim().takeIf { it.isNotEmpty() }?.let { EmailPart.Paragraph(it) },
            EmailPart.Paragraph("If she cannot come on this day, please call the school on ${S.PHONE}."),
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    // A message to a group
    fun groupEmail(app: Application, text: String): ParentEmail = ParentEmail(
        subject = "Message from ${S.SHORT_NAME} about ${name(app)} (${app.entryClass.label})",
        greeting = "Dear ${app.guardian.fullName.trim()},",
        parts = listOf(EmailPart.Paragraph(text), EmailPart.Details(listOf("Reference number" to app.id))),
    )
}

/** Body of POST /api/v1/applications/offer-next?group=… */
@Serializable
data class OfferNextRequest(val count: Int = 1)

/** Answer of POST /api/v1/admissions/reminders */
@Serializable
data class ReminderResult(val sent: Int)
