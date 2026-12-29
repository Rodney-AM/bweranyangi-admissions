package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable

/** Stream names are letters in order: A, B, … Z, then AA, AB … */
object Streams {
    fun name(index: Int): String = if (index < 26) ('A' + index).toString() else name(index / 26 - 1) + ('A' + index % 26)

    /** Streams needed so that none has more than [capacity] learners */
    fun needed(learners: Int, capacity: Int): Int = if (learners <= 0) 1 else (learners + capacity - 1) / capacity

    /** A, B, … sorted in stream order (B before AA) */
    val order: Comparator<String> = compareBy<String> { it.length }.thenBy { it }

    fun isValid(name: String) = Regex("[A-Z]{1,2}").matches(name)
}

/** Result of "Balance streams": how many learners ended up in each stream */
@Serializable
data class BalanceResult(val classLabel: String, val streams: Map<String, Int>, val moved: Int)

@Serializable
enum class ApplicationSource(val label: String) {
    Online("Applied online"),
    WalkIn("Walk-in (entered by the office)"),
}

/** Results and former school of a learner entered by the office (walk-in) */
@Serializable
data class WalkInDetails(
    val previousSchool: String,
    val indexNumber: String? = null,
    /** PLE / UCE aggregate if known */
    val aggregate: Int? = null,
    val division: String? = null,
    val combination: String? = null,
    val enteredBy: String,
)

/** Body of POST /api/v1/applications/walk-in */
@Serializable
data class WalkInRequest(
    val entryClass: EntryClass,
    val fullName: String,
    /** YYYY-MM-DD */
    val dateOfBirth: String,
    val lin: String = "",
    val religion: String = "",
    val residence: Residence = Residence.Boarding,
    val guardianName: String,
    val relationship: String = "Parent",
    val phone: String,
    val altPhone: String = "",
    val email: String = "",
    /** Parent's NIN (required, unless a passport number is given) */
    val guardianNin: String = "",
    /** Passport number, for a parent without a Ugandan national ID */
    val guardianPassport: String = "",
    /** No NIN or passport yet: the parent will bring the ID to the school */
    val guardianIdToFollow: Boolean = false,
    val district: String,
    val address: String = "",
    val previousSchool: String,
    val indexNumber: String = "",
    val aggregate: Int? = null,
    val division: String = "",
    val combination: String = "",
    /** Admit straight away (admission number, stream, house, commitment fee) */
    val admitNow: Boolean = true,
    /** Send the admission SMS / email when admitting */
    val notifyParent: Boolean = true,
)
