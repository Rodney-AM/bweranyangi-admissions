package ug.bweranyangi.shared.model

import ug.bweranyangi.shared.school.School

/**
 * New UCE results (competence-based curriculum, first sat in 2024): each subject gets an achievement
 * level, A (best) to E. S.5 entry rules, as set by the school:
 * - sciences: B or better in each subject of the combination; humanities: C or better;
 * - she offers only subjects she took at O' Level, except Economics, which needs C or better in Mathematics.
 */
object Uce {
    val levels = listOf("A", "B", "C", "D", "E")

    /** First year of the new UCE results; older results go to the Admissions Office */
    const val FIRST_NEW_YEAR = 2024

    /** O' Level subjects asked on the form (those any combination needs) */
    val subjects = listOf(
        "Mathematics",
        "Physics",
        "Chemistry",
        "Biology",
        "Agriculture",
        "Art and Design",
        "Nutrition and Food Technology",
        "Geography",
        "History and Political Education",
        "Christian Religious Education",
        "Literature in English",
        "Performing Arts",
        "Entrepreneurship",
    )

    /** The O' Level subject an A' Level principal subject needs; null for Economics (not an O' Level subject) */
    fun oLevelFor(principal: String): String? = when (principal) {
        "Economics" -> null
        "Fine Art" -> "Art and Design"
        "Food and Nutrition" -> "Nutrition and Food Technology"
        "History" -> "History and Political Education"
        "Divinity" -> "Christian Religious Education"
        "Music" -> "Performing Arts"
        else -> principal
    }

    fun points(level: String?): Int = levels.indexOf(level?.trim()?.uppercase()).let { if (it < 0) 9 else it + 1 }

    /** Weakest level accepted in each subject of the combination */
    fun minLevel(section: UaceSection): String = if (section == UaceSection.Sciences) "B" else "C"

    const val ECONOMICS_MATHS_LEVEL = "C"

    /** The O' Level subjects whose levels decide a combination, in order (Mathematics added for Economics) */
    fun subjectsFor(c: School.Combination): List<String> =
        (c.principals.mapNotNull(::oLevelFor) + if ("Economics" in c.principals) listOf("Mathematics") else emptyList()).distinct()

    fun subjectsFor(code: String?): List<String> = School.combination(code)?.let(::subjectsFor).orEmpty()

    /** Why she cannot take the combination online (empty = she meets the entry rules) */
    fun problems(c: School.Combination, grades: Map<String, String>): List<String> {
        val min = minLevel(c.section)
        val out = mutableListOf<String>()
        c.principals.forEach { p ->
            val o = oLevelFor(p) ?: return@forEach
            val g = grades[o]?.trim()?.uppercase().orEmpty()
            when {
                g !in levels -> out += "$p needs $o at O' Level, which she did not take"
                points(g) > points(min) -> out += "$o is $g ($min or better needed" + (if (o == p) ")" else " for $p)")
            }
        }
        if ("Economics" in c.principals) {
            val m = grades["Mathematics"]?.trim()?.uppercase().orEmpty()
            if (m !in levels || points(m) > points(ECONOMICS_MATHS_LEVEL)) {
                out += "Economics needs $ECONOMICS_MATHS_LEVEL or better in Mathematics" + (if (m in levels) " (she has $m)" else "")
            }
        }
        return out.distinct()
    }

    /** Message for the parent when [problems] is not empty */
    fun limitMessage(code: String?, grades: Map<String, String>): String? {
        val c = School.combination(code) ?: return null
        val p = problems(c, grades).takeIf { it.isNotEmpty() } ?: return null
        return "She cannot apply online for ${c.code}: ${p.joinToString("; ")}. " +
            "Please choose another combination, or contact the school's Admissions Office."
    }

    /** Merit score: the levels behind the three principal subjects (Economics counts Mathematics), 3 best to 15 */
    fun score(code: String?, grades: Map<String, String>): Int? {
        val c = School.combination(code) ?: return null
        if (grades.isEmpty()) return null
        return c.principals.sumOf { p -> points(grades[oLevelFor(p) ?: "Mathematics"]).coerceAtMost(5) }
    }

    /** "Physics B, Chemistry A, Mathematics B" for her combination's subjects (all subjects when none chosen) */
    fun summary(code: String?, grades: Map<String, String>): String {
        val keys = subjectsFor(code).ifEmpty { grades.keys.toList() }
        return keys.mapNotNull { k -> grades[k]?.let { "${short(k)} $it" } }.joinToString(", ")
    }

    /** Shorter subject names for lists */
    fun short(subject: String): String = when (subject) {
        "Art and Design" -> "Art"
        "Nutrition and Food Technology" -> "Nutrition"
        "History and Political Education" -> "History"
        "Christian Religious Education" -> "CRE"
        "Literature in English" -> "Literature"
        "Performing Arts" -> "Perf. Arts"
        "Entrepreneurship" -> "Ent."
        else -> subject
    }
}
