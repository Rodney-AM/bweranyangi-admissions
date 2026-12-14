package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School

// ============================================================================
// Commitment fee.
// Bweranyangi charges NO application fee. Only after a girl is admitted is the parent
// asked to pay a commitment fee, which is counted toward the term's school fees.
// Parents pay at the bank (no online payment); the school records the bank receipt,
// which confirms the place.
// ============================================================================

@Serializable
enum class FeeStatus(val label: String) {
    Awaiting("Awaiting commitment fee"),
    Received("Place confirmed"),
}

/** Created when an application is admitted, using the admission settings in force at that moment */
@Serializable
data class CommitmentFee(
    val amountUgx: Long,
    /** ISO date YYYY-MM-DD */
    val dueDate: String,
    val status: FeeStatus = FeeStatus.Awaiting,
    val receiptNumber: String? = null,
    val amountPaidUgx: Long? = null,
    /** ISO date the parent paid at the bank */
    val paidOn: String? = null,
    val recordedBy: String? = null,
    val recordedAt: String? = null,
    /** Reminders already sent: "before" (a few days before the deadline) and "due" (on the day) */
    val reminders: List<String> = emptyList(),
) {
    val received: Boolean get() = status == FeeStatus.Received
}

@Serializable
enum class NoticeChannel(val label: String) {
    Sms("SMS"),
    Email("Email"),
    Manual("Told by the office"),
}

@Serializable
enum class NoticeKind(val label: String) {
    /** Sent the moment the application is submitted */
    Received("Application received"),
    /** Sent on admission: pay the commitment fee, then collect the admission form */
    Admission("Admission and commitment fee"),
    /** Places full for now: on the waiting list */
    Waitlisted("Waiting list"),
    /** Not offered a place */
    Regret("Not admitted"),
    /** The commitment fee is due soon, or today */
    FeeReminder("Commitment fee reminder"),
    /** The commitment fee was received: place confirmed, with the reporting date */
    Confirmed("Place confirmed"),
    /** The place was given up (fee not paid, parent withdrew) */
    PlaceReleased("Place released"),
    /** Invited for an interview or placement test */
    Interview("Interview or test"),
    /** A message the school sent to a group of parents */
    Group("Message from the school"),
}

/** A message sent to the parent (or a note that the office told them itself) */
@Serializable
data class ParentNotice(
    val channel: NoticeChannel,
    val kind: NoticeKind = NoticeKind.Admission,
    val to: String,
    val message: String,
    val at: String,
    val by: String? = null,
    /** false when the SMS / email provider did not accept the message */
    val delivered: Boolean = true,
    val error: String? = null,
    /** Demo mode: shown in the demo phone / inbox instead of really being sent */
    val simulated: Boolean = false,
)

/**
 * Set by the Director of Studies in the admissions dashboard. Amounts and bank details are
 * placeholders until the school confirms them - [isComplete] is false until they are filled in.
 */
@Serializable
data class AdmissionSettings(
    /** Commitment fee for O' Level (S.1-S.4) */
    val oLevelFeeUgx: Long = 0,
    /** Commitment fee for A' Level (S.5-S.6) */
    val aLevelFeeUgx: Long = 0,
    /** Fixed deadline (YYYY-MM-DD). When blank, the deadline is [daysToPay] after admission. */
    val deadline: String = "",
    val daysToPay: Int = 14,
    val bankName: String = "",
    val accountName: String = School.NAME,
    val accountNumber: String = "",
    val branch: String = "",
    /** Extra instructions shown on the track page, e.g. what to write on the deposit slip */
    val instructions: String = "Write the learner's name and admission number on the bank deposit slip.",
    /** After paying: where and when to collect the admission form */
    val collectionInstructions: String = "After paying, come to the school's Admissions Office (Monday to Friday, 8:00 am to 5:00 pm) with the bank receipt to collect the admission form.",
    /** Send the SMS and email automatically as soon as a learner is admitted */
    val autoNotify: Boolean = true,
    /** Houses (dormitories) with their rooms and beds; every learner is a boarder */
    val dormitories: List<DormHouse> = Dormitories.bweranyangi,
    /**
     * Most learners in one stream, per class label ("S.1" -> 100). Streams are not fixed: a new stream
     * (A, B, C…) opens when the others are full, and "Balance streams" shares learners evenly across
     * as many streams as the numbers need.
     */
    val streamCapacity: Map<String, Int> = EntryClass.entries.associate { it.label to 100 },
    /**
     * Closing date for online applications to the main intakes (S.1 and S.5), YYYY-MM-DD.
     * Applications after it are still received but marked LATE and told so. Blank = no closing date.
     */
    val closingDate: String = "",
    /** Places available per class label ("S.1" -> 400); 0 or missing = no limit set */
    val places: Map<String, Int> = emptyMap(),
    /** Commitment fee reminder this many days before the deadline (0 = none) */
    val reminderDaysBefore: Int = 3,
    /** Another reminder on the morning of the deadline */
    val remindOnDueDay: Boolean = true,
    /** When a place is released, admit the next learner on the waiting list at once (otherwise staff do it in one click) */
    val autoOfferWaitlist: Boolean = false,
    /** Text the parent when the commitment fee is recorded (place confirmed, reporting date) */
    val notifyOnFee: Boolean = true,
    /** Reporting date per class label ("S.1" -> "2027-02-08") */
    val reportingDates: Map<String, String> = emptyMap(),
    val reportingTime: String = "8:00 am to 5:00 pm",
    /** What to bring on reporting day, one item per line */
    val whatToBring: String = "The admission form, filled in and signed\nThe bank receipt for the commitment fee\nThe result slip or last report card\nA copy of the birth certificate\nTwo passport photographs\nThe school uniform and the items on the requirements list",
    /** Interviews and placement tests for transfers */
    val interviewPlace: String = "Admissions Office",
    val interviewNote: String = "Please bring the latest report card, a pen, a pencil and a mathematical set.",
    /** Cost of one SMS page, used to price messages to a group */
    val smsCostUgx: Long = 30,
) {
    /** The reporting details for a class, blank date when not set */
    fun reportingFor(cls: EntryClass): ReportingInfo = ReportingInfo(
        date = reportingDates[cls.label].orEmpty(),
        time = reportingTime,
        whatToBring = whatToBring.lines().map { it.trim().trimStart('-', '•', '*').trim() }.filter { it.isNotEmpty() },
    )

    /** House names in the school's order */
    val houses: List<String> get() = dormitories.map { it.name }

    fun house(name: String?): DormHouse? = dormitories.firstOrNull { it.name == name }

    fun placesFor(cls: EntryClass): Int = places[cls.label] ?: 0

    /** Late only applies to the main intakes; transfers are taken whenever vacancies arise */
    fun isLate(cls: EntryClass, submittedOn: String): Boolean =
        closingDate.length == 10 && cls.isMainIntake && submittedOn.take(10) > closingDate

    fun capacityFor(cls: EntryClass): Int = (streamCapacity[cls.label] ?: 100).coerceIn(10, 500)

    fun feeFor(cls: EntryClass): Long = if (cls.level == "A' Level") aLevelFeeUgx else oLevelFeeUgx

    val isComplete: Boolean get() = oLevelFeeUgx > 0 && aLevelFeeUgx > 0 && bankName.isNotBlank() && accountNumber.isNotBlank()
}

/** What the parent sees on the track page once the learner is admitted */
@Serializable
data class FeeNotice(
    val amountUgx: Long,
    val dueDate: String,
    val status: FeeStatus,
    val receiptNumber: String? = null,
    val bankName: String,
    val accountName: String,
    val accountNumber: String,
    val branch: String,
    val instructions: String,
    val collectionInstructions: String = "",
)

/** Body of POST /api/v1/applications/{id}/fee */
@Serializable
data class FeeReceiptRequest(
    val receiptNumber: String,
    val amountPaidUgx: Long,
    val paidOn: String,
    /** false = undo a receipt recorded by mistake (Director of Studies only) */
    val received: Boolean = true,
)

/** Body of POST /api/v1/applications/{id}/placement - change stream and/or house */
@Serializable
data class PlacementRequest(val stream: String?, val house: String?, val room: String? = null)

/** Short-lived link key for printable lists (so the session token never appears in a URL) */
@Serializable
data class PrintLink(val token: String, val validMinutes: Int)

/** Body of POST /api/v1/applications/allocate?group=… */
@Serializable
data class AllocateResult(val placed: Int)

/** Body of POST /api/v1/applications/{id}/notify */
@Serializable
data class NotifyRequest(
    /** true = send the SMS and email now; false = record that the office told the parent themselves */
    val send: Boolean,
)

/** GET /api/v1/admission-settings - settings plus whether SMS sending is set up on the server */
@Serializable
data class AdmissionSettingsView(
    val settings: AdmissionSettings,
    val smsEnabled: Boolean,
    val emailEnabled: Boolean = false,
    val trackUrl: String,
    /** Demo mode: SMS and email go to the demo phone / inbox at [demoMessagesUrl] */
    val simulated: Boolean = false,
    val demoMessagesUrl: String? = null,
)

object ParentMessages {
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun prettyDate(iso: String): String {
        val m = iso.substring(5, 7).toIntOrNull() ?: return iso
        val d = iso.substring(8, 10).toIntOrNull() ?: return iso
        return "$d ${MONTHS[m - 1]} ${iso.take(4)}"
    }

    fun ugx(amount: Long): String = "UGX " + amount.toString().reversed().chunked(3).joinToString(",").reversed()

    /** Short form used in SMS: "S.1 2027" */
    private fun cls(app: Application) = "${app.entryClass.label}"

    // ---------------------------------------------------------------- on submission

    fun receivedSms(app: Application, trackUrl: String): String =
        if (app.late) {
            "${School.SHORT_NAME}: We have received the ${cls(app)} application for ${app.learner.fullName.trim()}, " +
                "but AFTER the closing date. It will be considered only if places remain. Ref ${app.id}. " +
                "Track: $trackUrl (ref + this phone). Tel ${School.PHONE}"
        } else {
            "${School.SHORT_NAME}: We have received the ${cls(app)} application for ${app.learner.fullName.trim()}. " +
                "Ref ${app.id}. There is no application fee. We will contact you after review. " +
                "Track: $trackUrl (ref + this phone). Tel ${School.PHONE}"
        }

    fun receivedEmailSubject(app: Application) =
        (if (app.late) "Late application received: " else "Application received: ") +
            "${app.learner.fullName.trim()} (${cls(app)}) - ref ${app.id}"

    fun receivedEmail(app: Application, trackUrl: String): ParentEmail = ParentEmail(
        subject = receivedEmailSubject(app),
        greeting = "Dear ${app.guardian.fullName.trim()},",
        parts = listOfNotNull(
            EmailPart.Paragraph("Thank you for applying to ${School.NAME}. We have received the ${cls(app)} application for ${app.learner.fullName.trim()}."),
            if (app.late) EmailPart.Note(
                "Please note that this application reached us after the closing date. Late applications are considered only if places remain once the applications received on time have been processed.",
            ) else null,
            EmailPart.Details(listOf("Reference number" to app.id, "Phone number used" to app.guardian.phone)),
            EmailPart.Paragraph("Please keep the reference number. You need it, with the phone number above, to track the application."),
            EmailPart.Paragraph("There is no application fee. The Admissions Office will review the application and contact you by SMS, email or phone."),
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    // ---------------------------------------------------------------- waiting list / not admitted

    fun waitlistSms(app: Application, trackUrl: String): String =
        "${School.SHORT_NAME}: Thank you for applying. Because places in ${cls(app)} are currently full, " +
            "${app.learner.fullName.trim()} has been placed on the WAITING LIST. We will contact you if a place becomes available. " +
            "Ref ${app.id}. Track: $trackUrl Tel ${School.PHONE}"

    fun waitlistEmailSubject(app: Application) = "Waiting list: ${app.learner.fullName.trim()} (${cls(app)}) - ref ${app.id}"

    fun waitlistEmail(app: Application, trackUrl: String): ParentEmail = ParentEmail(
        subject = waitlistEmailSubject(app),
        greeting = "Dear ${app.guardian.fullName.trim()},",
        parts = listOf(
            EmailPart.Paragraph("Thank you for applying to ${School.NAME} for ${app.learner.fullName.trim()}."),
            EmailPart.Paragraph(
                "We received many more applications for ${cls(app)} than there are places. All places are currently taken, " +
                    "so ${app.learner.fullName.trim()} has been placed on our waiting list.",
                strong = true,
            ),
            EmailPart.Paragraph("If a place becomes available, we will contact you by SMS, email or phone with the next steps. You do not need to do anything now, and there is nothing to pay."),
            EmailPart.Details(listOf("Reference number" to app.id)),
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    fun regretSms(app: Application): String =
        "${School.SHORT_NAME}: Thank you for applying. We regret that we are unable to offer ${app.learner.fullName.trim()} " +
            "a place in ${cls(app)} ${Admissions.INTAKE_YEAR}, as all places have been taken. We wish her every success. " +
            "Ref ${app.id}. Tel ${School.PHONE}"

    fun regretEmailSubject(app: Application) = "Your application to ${School.SHORT_NAME}: ${app.learner.fullName.trim()} (${cls(app)})"

    fun regretEmail(app: Application): ParentEmail = ParentEmail(
        subject = regretEmailSubject(app),
        greeting = "Dear ${app.guardian.fullName.trim()},",
        parts = listOf(
            EmailPart.Paragraph("Thank you for choosing ${School.NAME} and for applying for ${app.learner.fullName.trim()}."),
            EmailPart.Paragraph(
                "We received many more applications for ${cls(app)} ${Admissions.INTAKE_YEAR} than there are places, and we regret that we are unable to offer her a place this time" +
                    (if (app.late) ", as the application reached us after the closing date and all places had been taken." else ", as all places have now been taken."),
            ),
            EmailPart.Paragraph("This is no reflection on her abilities. We wish her every success in her studies, and she is welcome to apply again for a transfer place in future if vacancies arise."),
            EmailPart.Details(listOf("Reference number" to app.id)),
        ),
    )

    // ---------------------------------------------------------------- on admission

    /** Longest SMS that is still billed as 2 pages (2 × 153 characters) */
    const val TWO_SMS_PAGES = 306

    /**
     * The admission SMS, kept to 2 SMS pages. The bank details are in the email and on the tracking page;
     * the admission number is left out (then "Congratulations!") only when a long name would need a third page.
     */
    fun admission(app: Application, s: AdmissionSettings, trackUrl: String): String {
        val fee = app.commitmentFee
        val pay = if (fee != null && fee.amountUgx > 0) {
            "Pay commitment fee ${ugx(fee.amountUgx)} by ${prettyDate(fee.dueDate)} (part of term fees)."
        } else {
            "Pay the commitment fee (amount from the school office; part of term fees)."
        }
        fun build(admNo: Boolean, greeting: Boolean) = buildString {
            append("${School.SHORT_NAME}: ")
            if (greeting) append("Congratulations! ")
            append("${app.learner.fullName.trim()} is ADMITTED to ${cls(app)}")
            if (admNo) app.admissionNumber?.let { append(" (adm. no. $it)") }
            append(". $pay Bring the BANK RECEIPT to school for the ADMISSION FORM. ")
            append(if (s.accountNumber.isNotBlank()) "Bank details: " else "Details: ")
            append("$trackUrl Ref ${app.id} Tel ${School.PHONE}")
        }
        return listOf(build(true, true), build(false, true), build(false, false)).firstOrNull { it.length <= TWO_SMS_PAGES }
            ?: build(false, false)
    }

    fun admissionEmailSubject(app: Application) =
        "Admitted to ${cls(app)}: ${app.learner.fullName.trim()} - please pay the commitment fee and collect the admission form"

    fun admissionEmail(app: Application, s: AdmissionSettings, trackUrl: String): ParentEmail {
        val fee = app.commitmentFee
        val payment = buildList {
            add("Amount" to (fee?.takeIf { it.amountUgx > 0 }?.let { ugx(it.amountUgx) } ?: "Please ask the school office"))
            add("Pay by" to (fee?.let { prettyDate(it.dueDate) } ?: "Please ask the school office"))
            if (s.accountNumber.isNotBlank()) {
                add("Bank" to s.bankName)
                add("Account name" to s.accountName)
                add("Account number" to s.accountNumber)
                if (s.branch.isNotBlank()) add("Branch" to s.branch)
            }
        }
        return ParentEmail(
            subject = admissionEmailSubject(app),
            greeting = "Dear ${app.guardian.fullName.trim()},",
            parts = listOfNotNull(
                EmailPart.Paragraph("Congratulations! We are pleased to inform you that ${app.learner.fullName.trim()} has been admitted to ${cls(app)} at ${School.NAME}.", strong = true),
                app.admissionNumber?.let { EmailPart.Details(listOf("Admission number" to it)) },
                EmailPart.Heading("What to do next"),
                EmailPart.Heading("1. Pay the commitment fee at the bank"),
                EmailPart.Details(payment),
                if (s.accountNumber.isBlank()) EmailPart.Paragraph("For the bank details, please call the school office on ${School.PHONE}.") else null,
                s.instructions.trim().takeIf { it.isNotEmpty() }?.let { EmailPart.Paragraph(it) },
                EmailPart.Paragraph("The commitment fee confirms her place and is counted toward the first term's school fees. Online payment is not available."),
                EmailPart.Heading("2. Collect the admission form"),
                s.collectionInstructions.trim().takeIf { it.isNotEmpty() }?.let { EmailPart.Paragraph(it) },
                EmailPart.Paragraph("Bring the bank receipt (deposit slip). The admission form is given only on presenting it.", strong = true),
                EmailPart.Note("If the commitment fee is not paid by the deadline, the place may be offered to another applicant."),
                EmailPart.Details(listOf("Reference number" to app.id)),
                EmailPart.Link("Track the application", trackUrl),
            ),
        )
    }
}
