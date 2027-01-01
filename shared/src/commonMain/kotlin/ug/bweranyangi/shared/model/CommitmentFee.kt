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
    /** Sent on admission: pay the commitment fee, then collect the admission letter */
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
    /** Reporting day is near: the date, the time and what to bring */
    ReportingReminder("Reporting day reminder"),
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
    /** The SMS provider's id for the message, to match its delivery report */
    val providerId: String? = null,
    /** From the provider's delivery report: "Delivered", "Failed" or blank while waiting */
    val deliveryStatus: String? = null,
    val deliveredAt: String? = null,
)

/**
 * Set by the Director of Studies in the admissions dashboard. Amounts and bank details are
 * placeholders until the school confirms them - [isComplete] is false until they are filled in.
 */
@Serializable
data class AdmissionSettings(
    /** Commitment fee for O' Level (S.1-S.4) */
    val oLevelFeeUgx: Long = Admissions.COMMITMENT_FEE_UGX,
    /** Commitment fee for A' Level (S.5-S.6) */
    val aLevelFeeUgx: Long = Admissions.COMMITMENT_FEE_UGX,
    /** Fixed deadline (YYYY-MM-DD). When blank, the deadline is [daysToPay] after admission. */
    val deadline: String = "",
    val daysToPay: Int = 14,
    val bankName: String = "",
    val accountName: String = School.NAME,
    val accountNumber: String = "",
    val branch: String = "",
    /** Extra instructions shown on the track page, e.g. what to write on the deposit slip */
    val instructions: String = "Write the learner's name and admission number on the bank deposit slip.",
    /** After paying: where and when to collect the admission letter */
    val collectionInstructions: String = "After paying, come to the school's Admissions Office (Monday to Friday, 8:00 am to 5:00 pm) with the bank receipt to collect the admission letter.",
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
    val whatToBring: String = "The admission form, filled in and signed\nThe result slip or last report card\nA copy of the birth certificate\nTwo passport photographs\nThe school uniform and the items on the requirements list",
    /** Interviews and placement tests for transfers */
    val interviewPlace: String = "Admissions Office",
    val interviewNote: String = "Please bring the latest report card, a pen, a pencil and a mathematical set.",
    /** Cost of one SMS page, used to price messages to a group */
    val smsCostUgx: Long = 30,
    /** Warn the Director of Studies (SMS, email, dashboard) when the Africa's Talking credit falls below this (0 = never) */
    val smsLowCreditUgx: Long = 30_000,
    /** Who tops up the SMS credit: the low-credit warning goes to this phone and email (blank = the Director of Studies) */
    val smsTopUpPhone: String = "",
    val smsTopUpEmail: String = "",
    /** S.5: girls in S.4 at Bweranyangi now come first on the waiting list and in lists sorted by results */
    val returningFirst: Boolean = false,
    /** The fees structure and the requirements list, printed with each admission letter (saved on their own) */
    val fees: FeesStructure = FeesStructure(),
    val requirements: RequirementsList = RequirementsList(),
    /** Remind the parents of confirmed girls 7 days and 2 days before reporting day (SMS and email) */
    val reportingReminders: Boolean = true,
    /** Applications that did not end in a place are deleted this many months after the last change (0 = keep them) */
    val deleteUnsuccessfulAfterMonths: Int = 12,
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

/** The office confirms (or clears) that an S.5 applicant is in S.4 at Bweranyangi now */
@Serializable
data class ReturningRequest(val verified: Boolean)

/** The office records the parent's ID once it is brought in (for applications marked "ID to follow") */
@Serializable
data class ParentIdRequest(val nin: String = "", val passport: String = "")

/** The office corrects the parent's phone numbers and email (POST /api/v1/applications/{id}/contact) */
@Serializable
data class ContactRequest(
    val phone: String,
    val altPhone: String = "",
    val email: String = "",
    /** Send the last SMS again to the corrected number */
    val resendLastSms: Boolean = false,
)

/** What the clean-out of old applications will delete next, and what it did last */
@Serializable
data class CleanupInfo(
    /** 0 = switched off */
    val months: Int,
    /** Applications that would be deleted if it ran now */
    val due: Int,
    val dueByClass: List<CountRow> = emptyList(),
    val lastRunAt: String? = null,
    val lastDeleted: Int = 0,
)

/** Reporting day: the code on an admission letter, typed or from a QR scanner */
@Serializable
data class LetterLookupRequest(val code: String)

/** The parent's full ID number, for the Director of Studies (each look is logged) */
@Serializable
data class ParentIdView(val nin: String? = null, val passport: String? = null)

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
    /** Set when the Africa's Talking credit is below the Director's warning amount, e.g. "UGX 21,400 (checked 01 Jan 09:10)" */
    val smsCreditLow: String? = null,
)

/**
 * The messages sent to parents at each step of an application.
 * SMS: one SMS each (160 characters, see [Sms]); each is written from the fullest wording to the shortest, and the
 * first that fits is sent. Email: the full details, laid out like a school letter (see [ParentEmail]).
 */
object ParentMessages {
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val MONTHS_LONG = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    /** "8 Feb 2027" (SMS and screens) */
    fun prettyDate(iso: String): String {
        val m = iso.substring(5, 7).toIntOrNull() ?: return iso
        val d = iso.substring(8, 10).toIntOrNull() ?: return iso
        return "$d ${MONTHS[m - 1]} ${iso.take(4)}"
    }

    /** "8 February 2027" (emails) */
    fun longDate(iso: String): String {
        val m = iso.substring(5, 7).toIntOrNull()?.takeIf { it in 1..12 } ?: return iso
        val d = iso.substring(8, 10).toIntOrNull() ?: return iso
        return "$d ${MONTHS_LONG[m - 1]} ${iso.take(4)}"
    }

    fun ugx(amount: Long): String = "UGX " + amount.toString().reversed().chunked(3).joinToString(",").reversed()

    private val P = Sms.SIGN
    private fun cls(app: Application) = app.entryClass.label
    private fun name(app: Application) = app.learner.fullName.trim().replace(Regex("\\s+"), " ")

    /**
     * The one-SMS text: each wording (fullest first) is tried with the full name, then with the shorter name,
     * so a long name is shortened before any detail is left out.
     */
    internal fun fitSms(app: Application, wordings: (name: String) -> List<String>): String = Sms.fitNamed(name(app), wordings)

    /** " to Stanbic Bank A/C 9030012345678" when the bank is set */
    internal fun bankShort(s: AdmissionSettings): String =
        if (s.accountNumber.isNotBlank()) " to ${s.bankName.trim().ifEmpty { "the bank" }} A/C ${s.accountNumber.trim()}" else ""

    // ---------------------------------------------------------------- on submission

    fun receivedSms(app: Application, trackUrl: String): String {
        val ref = app.id
        val c = cls(app)
        return if (app.late) {
            fitSms(app) { n ->
                listOf(
                    "$P The $c application for $n was received after the closing date. It will be considered only if places remain. Ref $ref.",
                    "$P Late $c application for $n received. It will be considered only if places remain. Ref $ref.",
                    "$P Late $c application for $n received; considered only if places remain. Ref $ref.",
                )
            }
        } else {
            fitSms(app) { n ->
                listOf(
                    "$P We have received the $c application for $n. Ref $ref. There is no application fee. Track: $trackUrl",
                    "$P $c application for $n received. Ref $ref. There is no application fee. Track: $trackUrl",
                    "$P $c application for $n received. Ref $ref. Track: $trackUrl",
                    "$P $c application for $n received. Ref $ref. Tel ${School.PHONE}.",
                )
            }
        }
    }

    fun receivedEmailSubject(app: Application) =
        (if (app.late) "Late application received" else "Application received") + " - ${name(app)} (${cls(app)})"

    fun receivedEmail(app: Application, trackUrl: String): ParentEmail = ParentEmail(
        subject = receivedEmailSubject(app),
        title = (if (app.late) "Late application" else "Application") + " for ${cls(app)} ${Admissions.INTAKE_YEAR}: ${name(app)}",
        greeting = ParentEmail.greeting(app.guardian.fullName),
        parts = listOfNotNull(
            EmailPart.Paragraph("Thank you for applying to ${School.NAME}. We acknowledge receipt of the ${cls(app)} application for ${name(app)}."),
            if (app.late) EmailPart.Note(
                "This application reached us after the closing date. Late applications are considered only if places remain after all applications received on time have been processed.",
            ) else null,
            EmailPart.Details(listOf("Reference number" to app.id, "Phone number" to app.guardian.phone, "Class applied for" to cls(app))),
            EmailPart.Paragraph("Please keep the reference number safe. You will need it, together with the phone number above, to track the application."),
            EmailPart.Paragraph("There is no application fee. The Admissions Office will review the application and contact you by SMS, email or telephone."),
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    // ---------------------------------------------------------------- waiting list / not admitted

    fun waitlistSms(app: Application, trackUrl: String): String {
        val c = cls(app)
        return fitSms(app) { n ->
            listOf(
                "$P Thank you for applying. $c places are full, so $n is on the WAITING LIST. We will contact you if a place becomes available. Ref ${app.id}.",
                "$P $c places are full, so $n is on the WAITING LIST. We will contact you if a place becomes available. Ref ${app.id}.",
                "$P $n is on the $c WAITING LIST. We will contact you if a place becomes available. Ref ${app.id}.",
            )
        }
    }

    fun waitlistEmailSubject(app: Application) = "Waiting list - ${name(app)} (${cls(app)})"

    fun waitlistEmail(app: Application, trackUrl: String): ParentEmail = ParentEmail(
        subject = waitlistEmailSubject(app),
        title = "Application for ${cls(app)} ${Admissions.INTAKE_YEAR}: ${name(app)}",
        greeting = ParentEmail.greeting(app.guardian.fullName),
        parts = listOf(
            EmailPart.Paragraph("Thank you for applying to ${School.NAME} for ${name(app)}."),
            EmailPart.Paragraph(
                "We received many more applications for ${cls(app)} than there are places. As all places are currently taken, " +
                    "${name(app)} has been placed on our waiting list.",
                strong = true,
            ),
            EmailPart.Paragraph("Should a place become available, we will contact you by SMS, email or telephone with the next steps. You do not need to do anything now, and there is nothing to pay."),
            EmailPart.Details(listOf("Reference number" to app.id)),
            EmailPart.Link("Track the application", trackUrl),
        ),
    )

    fun regretSms(app: Application): String {
        val c = cls(app)
        val y = Admissions.INTAKE_YEAR
        return fitSms(app) { n ->
            listOf(
                "$P Thank you for applying. We regret that $n could not be offered a place in $c $y, as all places have been taken. We wish her every success.",
                "$P We regret that $n could not be offered a place in $c $y, as all places have been taken. We wish her every success.",
                "$P We regret that $n could not be offered a place in $c $y, as all places have been taken. Ref ${app.id}.",
            )
        }
    }

    fun regretEmailSubject(app: Application) = "Outcome of your application - ${name(app)} (${cls(app)})"

    fun regretEmail(app: Application): ParentEmail = ParentEmail(
        subject = regretEmailSubject(app),
        title = "Application for ${cls(app)} ${Admissions.INTAKE_YEAR}: ${name(app)}",
        greeting = ParentEmail.greeting(app.guardian.fullName),
        parts = listOf(
            EmailPart.Paragraph("Thank you for choosing ${School.NAME} and for applying on behalf of ${name(app)}."),
            EmailPart.Paragraph(
                "We received many more applications for ${cls(app)} ${Admissions.INTAKE_YEAR} than there are places, and we regret to inform you that we are unable to offer her a place" +
                    (if (app.late) ", as the application reached us after the closing date and all places had been taken." else ", as all places have now been taken."),
            ),
            EmailPart.Paragraph("This decision is no reflection on her abilities. We wish her every success in her studies, and she is welcome to apply for a transfer place in future should vacancies arise."),
            EmailPart.Details(listOf("Reference number" to app.id)),
        ),
    )

    // ---------------------------------------------------------------- on admission

    /**
     * The admission SMS, in one SMS: admitted, the commitment fee, the deadline and where to pay. The admission
     * number and the full bank details are in the email and on the tracking page; they are left out of the SMS
     * first when a long name needs the room.
     */
    fun admission(app: Application, s: AdmissionSettings, trackUrl: String): String {
        val fee = app.commitmentFee
        val c = cls(app)
        val amount = fee?.takeIf { it.amountUgx > 0 }?.let { ugx(it.amountUgx) }
        val due = fee?.let { prettyDate(it.dueDate) }
        val pay = when {
            amount != null && due != null -> "Pay $amount by $due"
            due != null -> "Pay the commitment fee by $due"
            else -> "Pay the commitment fee"
        }
        val bank = bankShort(s)
        val adm = app.admissionNumber
        val nr = "$pay (non-refundable)"
        return fitSms(app) { n ->
            listOfNotNull(
                adm?.let { "$P Congratulations! $n is ADMITTED to $c, adm. no. $it. $nr$bank to confirm the place." },
                "$P Congratulations! $n is ADMITTED to $c. $nr$bank to confirm the place.",
                "$P Congratulations! $n is ADMITTED to $c. $nr$bank.",
                "$P $n is ADMITTED to $c. $nr$bank to confirm the place.",
                adm?.let { "$P Congratulations! $n is ADMITTED to $c, adm. no. $it. $pay$bank to confirm the place." },
                "$P Congratulations! $n is ADMITTED to $c. $pay$bank and bring the bank receipt to school.",
                "$P Congratulations! $n is ADMITTED to $c. $pay$bank to confirm the place.",
                "$P $n is ADMITTED to $c. $pay$bank and bring the bank receipt to school.",
                "$P $n is ADMITTED to $c. $pay$bank to confirm the place.",
                "$P $n is ADMITTED to $c. $pay$bank.",
                "$P $n is ADMITTED to $c. $pay. Bank details: $trackUrl",
                "$P $n is ADMITTED to $c. $pay. Tel ${School.PHONE}.",
            )
        }
    }

    fun admissionEmailSubject(app: Application) = "Offer of admission to ${cls(app)} - ${name(app)}"

    fun admissionEmail(app: Application, s: AdmissionSettings, trackUrl: String): ParentEmail {
        val fee = app.commitmentFee
        val payment = buildList {
            add("Amount" to (fee?.takeIf { it.amountUgx > 0 }?.let { ugx(it.amountUgx) } ?: "Please ask the school office"))
            add("Pay by" to (fee?.let { longDate(it.dueDate) } ?: "Please ask the school office"))
            if (s.accountNumber.isNotBlank()) {
                add("Bank" to s.bankName)
                add("Account name" to s.accountName)
                add("Account number" to s.accountNumber)
                if (s.branch.isNotBlank()) add("Branch" to s.branch)
            }
            add("Payment reference" to listOfNotNull(name(app), app.admissionNumber).joinToString(", "))
        }
        return ParentEmail(
            subject = admissionEmailSubject(app),
            title = "Offer of admission to ${cls(app)} ${Admissions.INTAKE_YEAR}: ${name(app)}",
            greeting = ParentEmail.greeting(app.guardian.fullName),
            parts = listOfNotNull(
                EmailPart.Paragraph("Congratulations! We are pleased to inform you that ${name(app)} has been offered admission to ${cls(app)} at ${School.NAME}.", strong = true),
                EmailPart.Details(listOfNotNull(app.admissionNumber?.let { "Admission number" to it }, "Class" to cls(app), "Reference number" to app.id)),
                EmailPart.Heading("1. Pay the commitment fee"),
                EmailPart.Details(payment),
                if (s.accountNumber.isBlank()) EmailPart.Paragraph("For the bank details, please call the school office on ${School.PHONE}.") else null,
                s.instructions.trim().takeIf { it.isNotEmpty() }?.let { EmailPart.Paragraph(ParentEmail.tidy(it)) },
                EmailPart.Paragraph(Admissions.COMMITMENT_FEE_POLICY + " Online payment is not available; please pay at the bank and keep the deposit slip."),
                EmailPart.Heading("2. Collect the admission letter"),
                s.collectionInstructions.trim().takeIf { it.isNotEmpty() }?.let { EmailPart.Paragraph(ParentEmail.tidy(it)) },
                EmailPart.Paragraph("Please bring the bank receipt (deposit slip). The admission letter is issued only on presentation of the receipt.", strong = true),
                EmailPart.Note("If the commitment fee is not paid by the deadline, the place may be offered to another applicant."),
                EmailPart.Link("Track the application", trackUrl),
            ),
        )
    }
}
