package ug.bweranyangi.shared.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Classes a girl can apply to join. S.1 and S.5 are the main intakes; others are transfers. */
@Serializable
enum class EntryClass(val label: String, val level: String) {
    @SerialName("S.1") S1("S.1", "O' Level"),
    @SerialName("S.2") S2("S.2", "O' Level"),
    @SerialName("S.3") S3("S.3", "O' Level"),
    @SerialName("S.4") S4("S.4", "O' Level"),
    @SerialName("S.5") S5("S.5", "A' Level"),
    @SerialName("S.6") S6("S.6", "A' Level");

    val isMainIntake: Boolean get() = this == S1 || this == S5
    val isTransfer: Boolean get() = !isMainIntake

    /** URL-friendly code, e.g. "s1" */
    val slug: String get() = name.lowercase()

    /** The class a transfer applicant is currently in */
    val previousClass: String
        get() = when (this) {
            S1 -> "P.7"
            S2 -> "S.1"
            S3 -> "S.2"
            S4 -> "S.3"
            S5 -> "S.4"
            S6 -> "S.5"
        }

    companion object {
        fun fromSlug(value: String?): EntryClass? =
            entries.firstOrNull { it.slug == value?.lowercase() || it.label.equals(value, ignoreCase = true) }
    }
}

@Serializable
enum class ApplicationStatus(val label: String) {
    Draft("Draft"),
    Submitted("Submitted"),
    UnderReview("Under review"),
    Admitted("Admitted"),
    /** Places full for now: offered a place if one becomes free */
    Waitlisted("Waiting list"),
    /** Not offered a place (places full, or did not meet the requirements) */
    Rejected("Not admitted"),
}

@Serializable
enum class Residence(val label: String) {
    Boarding("Boarding"),
    Day("Day scholar"),
}

@Serializable
enum class UaceSection(val label: String) {
    Sciences("Sciences"),
    /** Stored as "Arts"; shown as Humanities */
    Arts("Humanities"),
}

@Serializable
enum class Subsidiary(val label: String) {
    SubICT("Sub-ICT"),
    SubMath("Sub-Math"),
}

@Serializable
data class Learner(
    val fullName: String,
    /** ISO date YYYY-MM-DD */
    val dateOfBirth: String,
    val nationality: String = "Ugandan",
    /** Ministry of Education Learner Identification Number */
    val lin: String,
    val nin: String? = null,
    val religion: String,
)

@Serializable
data class Guardian(
    val fullName: String,
    val relationship: String,
    /** E.164, e.g. +256772123456 */
    val phone: String,
    val altPhone: String? = null,
    val email: String? = null,
    val district: String,
    val address: String,
    /** Parent's National Identification Number, e.g. CM12345678ABCD (null on applications made before it was asked) */
    val nin: String? = null,
    /** Passport number, only for a parent without a Ugandan national ID */
    val passport: String? = null,
    /**
     * The parent has neither a NIN nor a passport yet and will bring an ID to the school
     * (at the latest on reporting day). The office records it with "Record the parent's ID".
     */
    val idToFollow: Boolean = false,
    /** Set on what staff screens receive: the NIN / passport above are shown only in part (see [ParentIds]) */
    val idHidden: Boolean = false,
) {
    /** True while the parent's ID is still to come: they chose "ID to follow" and nothing has been recorded */
    val idPending: Boolean
        get() = idToFollow && nin.isNullOrBlank() && passport.isNullOrBlank()

    /** "NIN CM…", "Passport …" or "ID to follow" (blank on applications made before IDs were asked) */
    val idText: String
        get() = nin?.takeIf { it.isNotBlank() }?.let { "NIN $it" }
            ?: passport?.takeIf { it.isNotBlank() }?.let { "Passport $it" }
            ?: if (idToFollow) "ID to follow" else ""
}

/** Primary Leaving Examination results - S.1 applicants */
@Serializable
data class PleResults(
    val primarySchool: String,
    val centreNumber: String,
    val indexNumber: String,
    val examYear: Int,
    /** Subject -> grade (D1…F9) */
    val grades: Map<String, String>,
) {
    val aggregate: Int get() = Ple.aggregate(grades)
    val division: String get() = Ple.division(aggregate)
}

/** Uganda Certificate of Education results - S.5 applicants */
@Serializable
data class UceResults(
    val previousSchool: String,
    val centreNumber: String,
    val indexNumber: String,
    val examYear: Int,
    /** Old UCE (before 2024): aggregate and division. Kept for applications made before the new results */
    val aggregate: Int? = null,
    val division: String? = null,
    /** New UCE (competence-based): O' Level subject -> grade A-E as on her result slip (compulsory and optional subjects) */
    val grades: Map<String, String> = emptyMap(),
)

/** S.5 subject combination */
@Serializable
data class ALevelChoice(
    val combinationCode: String,
    val section: UaceSection,
    val principals: List<String>,
    val subsidiary: Subsidiary,
)

/**
 * An S.5 applicant who is in S.4 at Bweranyangi now. On the full platform she is [verified] against the students
 * register (same admission number, in S.4, with the same LIN or date of birth); the office can also tick it.
 */
@Serializable
data class ReturningStudent(
    val admissionNumber: String,
    val verified: Boolean = false,
    /** How it was confirmed, e.g. "Students register" or the name of the officer who checked */
    val verifiedBy: String? = null,
)

/** S.2-S.4 and S.6 transfer requests */
@Serializable
data class TransferDetails(
    val currentSchool: String,
    val currentClass: String,
    val reason: String,
    val currentCombination: String? = null,
    val lastResults: String? = null,
)

/** One application, for any class. Exactly one of [ple], [uce] or [transfer] is filled. */
@Serializable
data class Application(
    val id: String,
    val entryClass: EntryClass,
    val learner: Learner,
    val guardian: Guardian,
    val residence: Residence = Residence.Boarding,
    val ple: PleResults? = null,
    val uce: UceResults? = null,
    val aLevel: ALevelChoice? = null,
    /** S.5 only: she is in S.4 at Bweranyangi now */
    val returning: ReturningStudent? = null,
    val transfer: TransferDetails? = null,
    /** Stored path of the uploaded result slip / report card */
    val documentPath: String? = null,
    val status: ApplicationStatus = ApplicationStatus.Submitted,
    val admissionNumber: String? = null,
    val reviewNote: String? = null,
    /** Set automatically on admission (balanced), can be changed by the office: e.g. "C" for S.1 C */
    val stream: String? = null,
    /** House (dormitory), set automatically on admission within its free beds */
    val house: String? = null,
    /** Room in the house, e.g. "A" */
    val room: String? = null,
    /** Set when admitted: the commitment fee the parent must pay to confirm the place */
    val commitmentFee: CommitmentFee? = null,
    /** Admission messages sent to (or calls made to) the parent */
    val notices: List<ParentNotice> = emptyList(),
    /** Online application, or a walk-in entered by the admissions office */
    val source: ApplicationSource = ApplicationSource.Online,
    /** Submitted after the closing date for the class (S.1 / S.5 main intakes) */
    val late: Boolean = false,
    val walkIn: WalkInDetails? = null,
    /** Interview or placement test (usually for transfers) */
    val interview: Interview? = null,
    /** Reporting day: when she arrived at school, and who ticked her in */
    val reportedAt: String? = null,
    val reportedBy: String? = null,
    /** Set when an admitted learner's place was given up (fee not paid, parent withdrew) */
    val released: ReleasedPlace? = null,
    /** The admission letter: made automatically on admission, checked by its code / QR code */
    val letter: AdmissionLetter? = null,
    /** Reporting day reminders already sent ("7" and "2": days before) */
    val reportingReminders: List<String> = emptyList(),
    val createdAt: String,
    val updatedAt: String,
) {
    /** Merit score used for ranking (lower is better): PLE aggregate, or for S.5 the UCE levels of her combination (3-15) */
    val score: Int? get() = ple?.aggregate ?: uce?.let { Uce.score(aLevel?.combinationCode, it.grades) ?: it.aggregate } ?: walkIn?.aggregate

    /** Admitted and the commitment fee has been received */
    val placeConfirmed: Boolean get() = status == ApplicationStatus.Admitted && commitmentFee?.received == true

    /** "S.1 C" once a stream is set */
    val classAndStream: String get() = entryClass.label + (stream?.let { " $it" } ?: "")

    /** Place confirmed and she has arrived at school */
    val reported: Boolean get() = placeConfirmed && reportedAt != null

    /** The exam index number she applied with (PLE, UCE or a walk-in's) */
    val examIndex: String? get() = (ple?.indexNumber ?: uce?.indexNumber ?: walkIn?.indexNumber)?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

    /** The parent has been told about the admission (by SMS, email or the office) */
    val parentNotified: Boolean get() = notices.any { it.kind == NoticeKind.Admission && it.delivered }
}

/** Body of POST /api/v1/applications/{id}/decision */
@Serializable
data class DecisionRequest(
    val status: ApplicationStatus,
    val note: String? = null,
    /** False = record the decision without sending the parent an SMS / email (staff chose so in the confirmation) */
    val notifyParent: Boolean = true,
)

@Serializable
data class ApplicationStats(
    val total: Int,
    val pendingReview: Int,
    val admitted: Int,
    /** Admitted and commitment fee received */
    val confirmed: Int = 0,
    /** Admitted, fee not yet received */
    val awaitingFee: Int = 0,
    val waitlisted: Int = 0,
    val notAdmitted: Int = 0,
    val late: Int = 0,
    /** Places for the class (0 = not set) */
    val places: Int = 0,
    /** Awaiting fee and past the deadline */
    val overdue: Int = 0,
    /** Admitted but the parent has not yet been told */
    val notNotified: Int = 0,
    /** Place confirmed and arrived on reporting day */
    val reported: Int = 0,
    /** Interview or test set, no result yet */
    val interviewsPending: Int = 0,
)

@Serializable
data class ApiError(val message: String)

/**
 * The admission letter of an admitted learner. [code] is printed on the letter and in its QR code; anyone can check
 * it at /verify. It is long and random, so letters cannot be guessed or made up.
 */
@Serializable
data class AdmissionLetter(
    /** e.g. K7Q4-9MXT-2P (no 0/O or 1/I to mix up) */
    val code: String,
    /** When the letter was first made (ISO time) */
    val issuedAt: String,
)

/** Parents' ID numbers on staff screens: only the start and the end are shown */
object ParentIds {
    private const val DOT = '•'

    /** CM85012345ABCD -> CM••••••••ABCD; A00123456 -> A•••••456 */
    fun mask(value: String?): String? {
        val v = value?.trim()?.takeIf { it.isNotEmpty() } ?: return value
        if (DOT in v) return v
        return if (v.length >= 10) v.take(2) + DOT.toString().repeat(v.length - 6) + v.takeLast(4)
        else v.take(1) + DOT.toString().repeat((v.length - 4).coerceAtLeast(1)) + v.takeLast(3)
    }

    fun isMasked(value: String?): Boolean = value?.contains(DOT) == true

    /** The application as staff screens receive it: parent's ID shown in part */
    fun masked(app: Application): Application =
        if (app.guardian.nin.isNullOrBlank() && app.guardian.passport.isNullOrBlank()) app
        else app.copy(guardian = app.guardian.copy(nin = mask(app.guardian.nin), passport = mask(app.guardian.passport), idHidden = true))
}

/** Letter codes are typed without dashes or spaces too, and in small letters */
object LetterCodes {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** The bare code: capitals and numbers only (accepts a whole /verify/... address from a scanner too) */
    fun normalise(raw: String): String = raw.trim().substringAfterLast('/').substringBefore('?').uppercase().filter { it in ALPHABET }

    /** K7Q49MXT2P -> K7Q4-9MXT-2P */
    fun pretty(code: String): String = normalise(code).chunked(4).joinToString("-")
}
