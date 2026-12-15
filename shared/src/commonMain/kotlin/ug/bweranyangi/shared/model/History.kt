package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable

/** One change to an application (or to the admission settings): who, when, what, and each field before and after */
@Serializable
data class HistoryEntry(
    val at: String,
    /** "Agnes Byaruhanga (dos)", "Parent (online form)", "Automatic" */
    val by: String,
    /** One line: "Decision: Under review to Admitted", "Commitment fee recorded" */
    val action: String,
    val changes: List<FieldChange> = emptyList(),
)

@Serializable
data class FieldChange(
    /** Friendly name: "Decision", "Receipt number", "Parent's phone" */
    val label: String,
    val before: String? = null,
    val after: String? = null,
)
