package ug.bweranyangi.shared.model

/** UNEB Primary Leaving Examination helpers */
object Ple {
    val subjects = listOf(
        "English Language",
        "Mathematics",
        "Integrated Science",
        "Social Studies with RE",
    )

    val grades = listOf("D1", "D2", "C3", "C4", "C5", "C6", "P7", "P8", "F9")

    fun points(grade: String?): Int = grade?.filter { it.isDigit() }?.toIntOrNull()?.takeIf { it in 1..9 } ?: 9

    /** Sum of the four subject grades: 4 (best) to 36 */
    fun aggregate(gradesBySubject: Map<String, String>): Int = subjects.sumOf { points(gradesBySubject[it]) }

    /** Weakest grade accepted in any one subject when applying online for S.1 */
    const val ONLINE_WEAKEST_GRADE = "C4"
    private const val ONLINE_MAX_POINTS = 4

    /** Subjects graded below [ONLINE_WEAKEST_GRADE] (C5 to F9), which stop an online S.1 application */
    fun belowOnlineLimit(gradesBySubject: Map<String, String>): List<String> =
        subjects.filter { gradesBySubject[it] in grades && points(gradesBySubject[it]) > ONLINE_MAX_POINTS }

    /** Message for the parent when [belowOnlineLimit] is not empty */
    fun onlineLimitMessage(gradesBySubject: Map<String, String>): String? {
        val low = belowOnlineLimit(gradesBySubject).takeIf { it.isNotEmpty() } ?: return null
        val which = low.joinToString(", ") { "$it (${gradesBySubject[it]})" }
        return "To apply online for S.1, every PLE subject must be $ONLINE_WEAKEST_GRADE or better. Below $ONLINE_WEAKEST_GRADE: $which. " +
            "Please contact the school's Admissions Office."
    }

    /** Approximate UNEB division from aggregate - UNEB also applies subject rules. */
    fun division(aggregate: Int): String = when {
        aggregate <= 12 -> "1"
        aggregate <= 23 -> "2"
        aggregate <= 29 -> "3"
        aggregate <= 34 -> "4"
        else -> "U"
    }
}
