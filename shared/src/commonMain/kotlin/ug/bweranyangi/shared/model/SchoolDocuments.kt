package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable
import ug.bweranyangi.shared.school.Admissions

/**
 * The fees structure and the requirements list. The Director of Studies fills them in under Fees & settings; the
 * system builds them as headed school documents and prints them with each admission letter (the admission pack).
 */

/** O-Level and A-Level have their own fees and requirements */
@Serializable
enum class SchoolLevel(val label: String, val short: String) {
    OLevel("O-Level (S.1 to S.4)", "O-Level"),
    ALevel("A-Level (S.5 and S.6)", "A-Level"),
    ;

    companion object {
        fun of(cls: EntryClass): SchoolLevel = if (cls == EntryClass.S5 || cls == EntryClass.S6) ALevel else OLevel
    }
}

/** When a fee is paid */
@Serializable
enum class FeeWhen(val label: String) {
    EveryTerm("Every term"),
    OnAdmission("Once, on admission"),
    EveryYear("Once a year"),
}

@Serializable
data class FeeItem(
    val name: String,
    /** 0 = not charged at this level */
    val oLevelUgx: Long = 0,
    val aLevelUgx: Long = 0,
    val whenPaid: FeeWhen = FeeWhen.EveryTerm,
) {
    fun amount(level: SchoolLevel) = if (level == SchoolLevel.OLevel) oLevelUgx else aLevelUgx
}

@Serializable
data class FeesStructure(
    /** The year the fees are for, shown in the heading */
    val year: Int = Admissions.INTAKE_YEAR,
    val items: List<FeeItem> = emptyList(),
    /** Where fees are paid: the school's rule, shown on the document */
    val paymentNote: String = DEFAULT_PAYMENT_NOTE,
    /** The school's account numbers and the SchoolPay code, one per line, e.g. "Stanbic Bank, Bushenyi: 9030 ..." */
    val accounts: String = "",
    /** Anything else, e.g. "Fees are paid before the start of each term." */
    val notes: String = "",
) {
    fun itemsFor(level: SchoolLevel) = items.filter { it.name.isNotBlank() && it.amount(level) > 0 }

    fun total(level: SchoolLevel, whenPaid: FeeWhen) = itemsFor(level).filter { it.whenPaid == whenPaid }.sumOf { it.amount(level) }

    /** What a new learner pays for her first term: the termly fees, the yearly ones and the one-off admission ones */
    fun firstTerm(level: SchoolLevel) = FeeWhen.entries.sumOf { total(level, it) }

    fun isFilledFor(level: SchoolLevel) = itemsFor(level).isNotEmpty()

    companion object {
        const val DEFAULT_PAYMENT_NOTE =
            "School fees are paid only to the school's accounts at Stanbic Bank or Jubilee SACCO, or by MTN or Airtel Mobile Money through SchoolPay. " +
                "The school does not accept cash, and no member of staff may receive fees on a personal phone or account. Keep every bank slip or SchoolPay receipt."
    }
}

/** Which learners an item on the requirements list is for */
@Serializable
enum class RequirementFor(val label: String) {
    Everyone("Everyone"),
    OLevel("O-Level only"),
    ALevel("A-Level only"),
    ;

    fun covers(level: SchoolLevel) = this == Everyone || (this == OLevel && level == SchoolLevel.OLevel) || (this == ALevel && level == SchoolLevel.ALevel)
}

@Serializable
data class RequirementItem(
    val item: String,
    /** e.g. "2", "1 pair", "4 reams" */
    val quantity: String = "",
    /** A heading the item is listed under, e.g. "Scholastic", "Bedding", "Uniform" (blank = "Other items") */
    val group: String = "",
    val forWhom: RequirementFor = RequirementFor.Everyone,
)

@Serializable
data class RequirementsList(
    val items: List<RequirementItem> = emptyList(),
    /** e.g. "All items should be clearly labelled with the learner's name." */
    val notes: String = "Label every item with the learner's name and class.",
) {
    fun itemsFor(level: SchoolLevel) = items.filter { it.item.isNotBlank() && it.forWhom.covers(level) }

    /** Items under their headings, in the order the headings first appear */
    fun groupedFor(level: SchoolLevel): List<Pair<String, List<RequirementItem>>> =
        itemsFor(level).groupBy { it.group.trim().ifEmpty { "Other items" } }.toList()

    fun isFilledFor(level: SchoolLevel) = itemsFor(level).isNotEmpty()
}

/** Body of PUT /api/v1/admission-settings/documents (Director of Studies) */
@Serializable
data class SchoolDocumentsRequest(val fees: FeesStructure, val requirements: RequirementsList)

/** The two documents, for the links that open them */
@Serializable
enum class SchoolDocumentKind(val slug: String, val title: String) {
    Fees("fees", "Fees structure"),
    Requirements("requirements", "Requirements list"),
}
