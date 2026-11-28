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

    /** Approximate UNEB division from aggregate - UNEB also applies subject rules. */
    fun division(aggregate: Int): String = when {
        aggregate <= 12 -> "1"
        aggregate <= 23 -> "2"
        aggregate <= 29 -> "3"
        aggregate <= 34 -> "4"
        else -> "U"
    }
}
