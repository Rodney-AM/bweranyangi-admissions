package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable

/** Returned after a parent submits an application */
@Serializable
data class SubmitResponse(
    val id: String,
    val entryClass: EntryClass,
    val demo: Boolean = false,
)

/** 422 response: field key -> message (same keys as [ug.bweranyangi.shared.form.ApplicationForm.Keys]) */
@Serializable
data class ValidationErrorResponse(
    val message: String,
    val errors: Map<String, String>,
)

/** What a parent sees when tracking an application (no sensitive details) */
@Serializable
data class TrackResponse(
    val id: String,
    val entryClass: EntryClass,
    val learnerName: String,
    val status: ApplicationStatus,
    val admissionNumber: String? = null,
    /** Once admitted */
    val stream: String? = null,
    val house: String? = null,
    val submittedAt: String,
    /** Only once admitted: the commitment fee, deadline and where to pay */
    val fee: FeeNotice? = null,
    /** Once admitted: reporting date, time and what to bring */
    val reporting: ReportingInfo? = null,
    /** An interview or placement test the school has set */
    val interview: InterviewNotice? = null,
    /** True when an admitted learner's place was later released */
    val placeReleased: Boolean = false,
    /** Once admitted (place not released): where the parent downloads the admission letter (PDF) */
    val letterUrl: String? = null,
)
