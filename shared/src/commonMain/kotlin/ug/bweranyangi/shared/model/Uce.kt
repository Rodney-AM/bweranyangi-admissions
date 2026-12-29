package ug.bweranyangi.shared.model

import ug.bweranyangi.shared.school.School

/**
 * New UCE results (competence-based curriculum, first sat in 2024). The parent enters the grade (A-E) on her result
 * slip for each compulsory subject and for the optional subjects she took.
 *
 * S.5 entry rules, as set by the school:
 * - sciences: B or better in each subject of the combination; humanities: C or better;
 * - she offers only subjects she took at O' Level, except Economics, which needs C or better in Mathematics.
 * The form then lists only the combinations she qualifies for.
 */
object Uce {
    val levels = listOf("A", "B", "C", "D", "E")

    /** First year of the new UCE results; older results go to the Admissions Office */
    const val FIRST_NEW_YEAR = 2024

    /** Subjects every learner sits at UCE */
    val compulsory = listOf(
        "English Language",
        "Mathematics",
        "Physics",
        "Chemistry",
        "Biology",
        "Geography",
        "History and Political Education",
    )

    /** Optional subjects she may have taken (one to three) */
    val electives = listOf(
        "Agriculture",
        "Art and Design",
        "Christian Religious Education",
        "Islamic Religious Education",
        "Entrepreneurship",
        "ICT",
        "Kiswahili",
        "Literature in English",
        "Nutrition and Food Technology",
        "Performing Arts",
        "Physical Education",
        "Technology and Design",
    )

    const val MIN_ELECTIVES = 1
    const val MAX_ELECTIVES = 3

    val subjects: List<String> = compulsory + electives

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

    /** Her grades with the subject names and letters cleaned (unknown subjects and letters left out) */
    fun clean(grades: Map<String, String>): Map<String, String> =
        grades.mapValues { it.value.trim().uppercase() }.filter { (k, v) -> k in subjects && v in levels }

    /**
     * What a combination asks for: O' Level subject -> weakest level accepted. Mathematics is asked for Economics
     * (C or better), or more when it is also a principal subject of a science combination.
     */
    fun requirements(c: School.Combination): Map<String, String> {
        val min = minLevel(c.section)
        val out = LinkedHashMap<String, String>()
        c.principals.mapNotNull(::oLevelFor).forEach { out[it] = min }
        if ("Economics" in c.principals) {
            val cur = out["Mathematics"]
            if (cur == null || points(cur) > points(ECONOMICS_MATHS_LEVEL)) out["Mathematics"] = ECONOMICS_MATHS_LEVEL
        }
        return out
    }

    /** The O' Level subjects whose levels decide a combination, in order */
    fun subjectsFor(c: School.Combination): List<String> = requirements(c).keys.toList()

    fun subjectsFor(code: String?): List<String> = School.combination(code)?.let(::subjectsFor).orEmpty()

    /** Why she cannot take the combination (empty = she qualifies) */
    fun problems(c: School.Combination, grades: Map<String, String>): List<String> {
        val econMathsOnly = "Economics" in c.principals && "Mathematics" !in c.principals
        return requirements(c).mapNotNull { (subject, min) ->
            val g = grades[subject]?.trim()?.uppercase().orEmpty()
            val forEcon = subject == "Mathematics" && econMathsOnly
            when {
                g !in levels && forEcon -> "Economics needs $min or better in Mathematics"
                g !in levels -> "${c.principals.firstOrNull { oLevelFor(it) == subject } ?: subject} needs $subject at O' Level, which she did not take"
                points(g) <= points(min) -> null
                forEcon -> "Economics needs $min or better in Mathematics (she has $g)"
                else -> "$subject is $g ($min or better needed)"
            }
        }
    }

    /** The combinations she qualifies for, in the school's order */
    fun eligible(grades: Map<String, String>): List<School.Combination> = School.combinations.filter { problems(it, grades).isEmpty() }

    /** Message when she chose a combination she does not qualify for */
    fun limitMessage(code: String?, grades: Map<String, String>): String? {
        val c = School.combination(code) ?: return null
        val p = problems(c, grades).takeIf { it.isNotEmpty() } ?: return null
        val others = eligible(grades)
        return "She does not qualify for ${c.code}: ${p.joinToString("; ")}. " + if (others.isEmpty()) NONE_ELIGIBLE
        else "With these results she can choose: ${others.joinToString(", ") { it.code }}."
    }

    const val NONE_ELIGIBLE = "With these results she does not qualify for any combination online. Please contact the school's Admissions Office."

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
        "English Language" -> "English"
        "Art and Design" -> "Art"
        "Nutrition and Food Technology" -> "Nutrition"
        "History and Political Education" -> "History"
        "Christian Religious Education" -> "CRE"
        "Islamic Religious Education" -> "IRE"
        "Literature in English" -> "Literature"
        "Performing Arts" -> "Perf. Arts"
        "Entrepreneurship" -> "Ent."
        "Physical Education" -> "PE"
        "Technology and Design" -> "Tech. Design"
        else -> subject
    }
}
