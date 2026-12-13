package ug.bweranyangi.shared.school

import ug.bweranyangi.shared.model.Subsidiary
import ug.bweranyangi.shared.model.UaceSection

/**
 * Bweranyangi Girls' Secondary School - single source of truth for school facts,
 * shared by the website, staff apps and every future module.
 * Collected from https://bweranyangigirls.sc.ug (Oct 2026). Items marked TODO need
 * confirmation from the school administration before going live.
 */
object School {
    const val NAME = "Bweranyangi Girls' Secondary School"
    const val SHORT_NAME = "Bweranyangi Girls' S.S"
    const val NICKNAME = "Bweras"
    const val MOTTO = "Sow To Reap"
    const val FOUNDED = 1912
    const val FOUNDATION_BODY = "Church of Uganda - Diocese of West Ankole"
    const val HEADTEACHER = "Ms. Molly Buhwairoha"
    const val HEADTEACHER_SINCE = 2024

    const val CAMPUS = "Bweranyangi Hill"
    const val TOWN = "Bushenyi"
    const val DISTRICT = "Bushenyi District"
    const val DIRECTIONS = "About 5 km by road south of Bushenyi town centre and about 65 km west of Mbarara city."
    const val THEME_VERSE = "“Seek ye first the kingdom of God and his righteousness” - Matthew 6:33"
    const val CORE_VALUE = "The fear of God - “the beginning of all wisdom” (Proverbs 1:7)"

    const val PHONE = "0485 443460"
    const val PHONE_E164 = "+256485443460"
    // TODO confirm: the website shows info@bweranyangigirls.sc.ug and info@bweranyangi.sc.ug
    const val EMAIL = "info@bweranyangigirls.sc.ug"
    const val POSTAL = "P.O. Box 72, Bushenyi - Uganda"
    const val WEBSITE = "https://bweranyangigirls.sc.ug"
    const val UNEB_CENTRE = "TODO" // not published on the website

    data class Milestone(val year: Int, val event: String)

    val history = listOf(
        Milestone(1912, "Founded in Mbarara by CMS missionary Miss Mabel Baker with a handful of girls."),
        Milestone(1914, "School moved from Kamukuzi to Ruharo; enrolment grew from about 8 to 30."),
        Milestone(1928, "Girl Guide Company started."),
        Milestone(1940, "Became a demonstration school."),
        Milestone(1954, "Moved to Bweranyangi Hill, Bushenyi."),
        Milestone(1962, "Golden Jubilee."),
        Milestone(1964, "Attained secondary school status."),
        Milestone(2012, "Centenary celebration - 100 years of girl-child education."),
        Milestone(2025, "Dedication & consecration of the new St. Paul Chapel (12 April 2025)."),
    )

    /**
     * [photo]: portrait under /static/site/headteachers/ - only photos that the old school website
     * itself labelled with the person's name. [groupPhoto]: a labelled photo that shows several people.
     * TODO: add the missing portraits once the school supplies them.
     */
    data class Headteacher(
        val name: String,
        val from: Int,
        val to: Int?,
        val photo: String? = null,
        val groupPhoto: Boolean = false,
    ) {
        val initials: String get() = name.split(' ', '.').filter { it.length > 2 && it[0].isUpperCase() }.let { p ->
            ((p.getOrNull(0)?.take(1) ?: "") + (p.lastOrNull()?.take(1) ?: "")).uppercase()
        }
        val years: String get() = if (to == null) "$from - present" else "$from - $to"
    }

    val headteachers = listOf(
        Headteacher("Ms. Molly Buhwairoha", 2024, null),
        Headteacher("Mrs. Juliet Atuhaire Muzoora", 2017, 2024),
        // spelt "Jennifer" on her portrait and "Jenipher" in the school's list - TODO confirm
        Headteacher("Mrs. Jennifer Mwesigwa", 2010, 2016, "/static/site/headteachers/mwesigwa.jpg"),
        Headteacher("Mrs. Peace Tindyebwa", 2008, 2009, "/static/site/headteachers/tindyebwa.jpg"),
        Headteacher("Mrs. Jane Tumusimirwa", 2003, 2007, "/static/site/headteachers/tumusimirwa.jpg"),
        Headteacher("Mrs. Ruth K. Sande", 1992, 2003, "/static/site/headteachers/sande.jpg"),
        Headteacher("Mr. Humphrey K.B. Ahimbisibwe", 1990, 1991),
        Headteacher("Mrs. Ida K. Tarinyeba", 1985, 1989),
        Headteacher("Ms. Faith Beyaka", 1974, 1984, "/static/site/headteachers/beyaka-group.jpg", groupPhoto = true),
        Headteacher("Ms. Joan Hall", 1965, 1973),
    )

    data class EarlyLeader(val name: String, val period: String, val note: String)

    /** Leaders before the secondary era, as told in the school's own history ("Our Journey") */
    val earlyLeaders = listOf(
        EarlyLeader("Miss Mabel Baker", "1912", "CMS missionary who started teaching girls in Mbarara"),
        EarlyLeader("Miss Hogbin", "1927 - 1939", "Built the chapel and the first big dormitory (1934)"),
        EarlyLeader("Miss R. Douglas", "1939 - 1940", "Headmistress; later principal of Mbarara TTC"),
        EarlyLeader("Miss Jones", "1945 - 1947", "Headmistress from the second term of 1945"),
        EarlyLeader("Miss Mawer", "1947 - 1959", "Moved the school to Bweranyangi (1952) and started Junior Secondary"),
        EarlyLeader("Miss Chase", "to 1963", "Led the school through the 1962 Golden Jubilee"),
    )

    /** Social media pages - fill in when the school confirms them (null = hidden) */
    val facebook: String? = null
    val youtube: String? = null
    val xTwitter: String? = null
    val instagram: String? = null

    data class Combination(
        val code: String,
        val section: UaceSection,
        val principals: List<String>,
        val subsidiary: Subsidiary,
    )

    /** A' Level combinations seen in the school's published UACE results. TODO: confirm full list. */
    val combinations = listOf(
        Combination("PCM/ICT", UaceSection.Sciences, listOf("Physics", "Chemistry", "Mathematics"), Subsidiary.SubICT),
        Combination("PEM/ICT", UaceSection.Sciences, listOf("Physics", "Economics", "Mathematics"), Subsidiary.SubICT),
        Combination("BCM/ICT", UaceSection.Sciences, listOf("Biology", "Chemistry", "Mathematics"), Subsidiary.SubICT),
        Combination("BCA/SM", UaceSection.Sciences, listOf("Biology", "Chemistry", "Agriculture"), Subsidiary.SubMath),
        Combination("MEE/ICT", UaceSection.Arts, listOf("Mathematics", "Economics", "Entrepreneurship"), Subsidiary.SubICT),
        Combination("HLD/ICT", UaceSection.Arts, listOf("History", "Literature in English", "Divinity"), Subsidiary.SubICT),
        Combination("HLD/SM", UaceSection.Arts, listOf("History", "Literature in English", "Divinity"), Subsidiary.SubMath),
        Combination("HEntD/SM", UaceSection.Arts, listOf("History", "Entrepreneurship", "Divinity"), Subsidiary.SubMath),
        Combination("HEntK/SM", UaceSection.Arts, listOf("History", "Entrepreneurship", "Kiswahili"), Subsidiary.SubMath),
    )

    fun combination(code: String?): Combination? = combinations.firstOrNull { it.code == code }

    val religions = listOf(
        "Anglican (Church of Uganda)",
        "Catholic",
        "Born Again / Pentecostal",
        "Seventh-day Adventist",
        "Orthodox",
        "Muslim",
        "Other",
    )
}

/** Admission settings. `null` cut-offs are shown as "To be announced". */
object Admissions {
    const val INTAKE_YEAR = 2027
    // No application fee: parents pay a commitment fee only after admission (see model/CommitmentFee.kt)

    val s1PleCutOff: Int? = null // TODO e.g. 8
    val s5UceCutOff: Int? = null // TODO

    val s1Requirements = listOf(
        "PLE result slip (or index number while awaiting the slip)",
        "C4 or better in every PLE subject to apply online",
        "Learner Identification Number (LIN), if available",
        "Recent passport photo of the learner",
        "Parent / guardian's phone number and National ID",
        "Recommendation letter from the primary school headteacher (optional)",
    )

    val s5Requirements = listOf(
        "UCE result slip (or UNEB index number)",
        "Choice of subject combination",
        "Learner Identification Number (LIN)",
        "S.4 leaving testimonial / recommendation letter",
        "Parent / guardian's phone number and National ID",
    )

    const val TRANSFER_NOTE =
        "Places in S.2, S.3, S.4 and S.6 are offered only when vacancies arise. Applications are reviewed by the Admissions Office and shortlisted learners may be invited for an interview."

    val transferRequirements = listOf(
        "Latest school report card",
        "Recommendation / transfer letter from the current school",
        "PLE or UCE result slip (whichever applies)",
        "Parent / guardian's phone number and National ID",
    )
}
