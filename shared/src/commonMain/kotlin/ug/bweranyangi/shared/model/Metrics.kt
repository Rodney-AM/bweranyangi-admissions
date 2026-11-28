package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable

/** Admissions figures for one class (or the total) */
@Serializable
data class ClassMetrics(
    val classLabel: String,
    val applied: Int = 0,
    val onTime: Int = 0,
    val late: Int = 0,
    val walkIns: Int = 0,
    /** Submitted or under review: no decision yet */
    val pending: Int = 0,
    val admitted: Int = 0,
    /** Admitted and the commitment fee received */
    val confirmed: Int = 0,
    val waitlisted: Int = 0,
    val notAdmitted: Int = 0,
    /** Places available (0 = not set) */
    val places: Int = 0,
) {
    /** Places not yet taken by an admission (null when places are not set) */
    val vacancies: Int? get() = if (places > 0) (places - admitted).coerceAtLeast(0) else null
}

/** Applications received on one day */
@Serializable
data class DayCount(val date: String, val onTime: Int, val late: Int)

/** Parent messages sent, by kind (SMS + email together) */
@Serializable
data class MessageCount(val kind: String, val sent: Int, val failed: Int)

/** GET /api/v1/admissions/metrics - the admissions overview dashboard */
@Serializable
data class AdmissionMetrics(
    val total: ClassMetrics,
    val classes: List<ClassMetrics>,
    /** Last 60 days with at least one application, oldest first */
    val perDay: List<DayCount>,
    val messages: List<MessageCount>,
    val closingDate: String,
    val generatedAt: String,
)

/** Result of "Not admitted: tell everyone still waiting" for a class */
@Serializable
data class CloseOutResult(val classLabel: String, val updated: Int, val notified: Int)

/**
 * GET /api/v1/desktop-app - the newest office (desktop) app the school has published, so older copies
 * can show "A new version is available". [version] is null when none has been published.
 */
@Serializable
data class DesktopAppRelease(
    val version: String? = null,
    val downloadUrl: String? = null,
    val notes: String? = null,
) {
    /** True when this release is newer than [installed] ("1.2.0" > "1.1.3") */
    fun isNewerThan(installed: String?): Boolean {
        val latest = version ?: return false
        val have = installed ?: return false
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(latest)
        val b = parts(have)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
