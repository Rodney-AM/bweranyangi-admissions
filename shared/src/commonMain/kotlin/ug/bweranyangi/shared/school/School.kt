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
    /** Cropped from the 2027 school calendar (Headmistress and members of the PTA Executive Committee) */
    const val HEADTEACHER_PHOTO = "/static/site/headteachers/buhwairoha.jpg"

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
     * [photo]: portrait under /static/site/headteachers/ - only photos labelled with the person's name
     * (the old school website, or the school's 2027 calendar). [groupPhoto]: a labelled photo that shows several people.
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
        Headteacher("Ms. Molly Buhwairoha", 2024, null, HEADTEACHER_PHOTO),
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
    ) {
        /** S.5 stream: humanities A, combinations with Biology B, the other sciences (Physics / Mathematics) C */
        val stream: String
            get() = when {
                section == UaceSection.Arts -> "A"
                "Biology" in principals -> "B"
                else -> "C"
            }

        /** "Physics, Chemistry, Mathematics + Sub-ICT" */
        val subjectsText: String get() = principals.joinToString(", ") + " + " + subsidiary.label
    }

    private fun sci(code: String, sub: Subsidiary, vararg p: String) = Combination(code, UaceSection.Sciences, p.toList(), sub)
    private fun hum(code: String, sub: Subsidiary, vararg p: String) = Combination(code, UaceSection.Arts, p.toList(), sub)

    /** The school's A' Level combinations (confirmed by the school, December 2026) */
    val combinations = listOf(
        sci("PCM/ICT", Subsidiary.SubICT, "Physics", "Chemistry", "Mathematics"),
        sci("PEM/ICT", Subsidiary.SubICT, "Physics", "Economics", "Mathematics"),
        sci("PEntM/ICT", Subsidiary.SubICT, "Physics", "Entrepreneurship", "Mathematics"),
        sci("PAM/ICT", Subsidiary.SubICT, "Physics", "Fine Art", "Mathematics"),
        sci("MEG/ICT", Subsidiary.SubICT, "Mathematics", "Economics", "Geography"),
        sci("MEE/ICT", Subsidiary.SubICT, "Mathematics", "Economics", "Entrepreneurship"),
        sci("PCB/SM", Subsidiary.SubMath, "Physics", "Chemistry", "Biology"),
        sci("BCM/ICT", Subsidiary.SubICT, "Biology", "Chemistry", "Mathematics"),
        sci("BAC/SM", Subsidiary.SubMath, "Biology", "Agriculture", "Chemistry"),
        sci("BCFN/SM", Subsidiary.SubMath, "Biology", "Chemistry", "Food and Nutrition"),
        hum("GEE/SM", Subsidiary.SubMath, "Geography", "Economics", "Entrepreneurship"),
        hum("HEE/SM", Subsidiary.SubMath, "History", "Economics", "Entrepreneurship"),
        hum("HEG/SM", Subsidiary.SubMath, "History", "Economics", "Geography"),
        hum("HEntG/ICT", Subsidiary.SubICT, "History", "Entrepreneurship", "Geography"),
        hum("DEG/SM", Subsidiary.SubMath, "Divinity", "Economics", "Geography"),
        hum("HED/SM", Subsidiary.SubMath, "History", "Economics", "Divinity"),
        hum("HEL/SM", Subsidiary.SubMath, "History", "Economics", "Literature in English"),
        hum("HLD/ICT", Subsidiary.SubICT, "History", "Literature in English", "Divinity"),
        hum("LED/SM", Subsidiary.SubMath, "Literature in English", "Economics", "Divinity"),
        hum("HDM/ICT", Subsidiary.SubICT, "History", "Divinity", "Music"),
        hum("GEA/SM", Subsidiary.SubMath, "Geography", "Economics", "Agriculture"),
        hum("GEntA/ICT", Subsidiary.SubICT, "Geography", "Entrepreneurship", "Agriculture"),
    )

    fun combination(code: String?): Combination? = code?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { c -> combinations.firstOrNull { it.code.equals(c, ignoreCase = true) } }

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

    /** Commitment fee for every class (the Director of Studies can change it in the admission settings) */
    const val COMMITMENT_FEE_UGX = 500_000L

    /** The school's rule on the commitment fee, for every class */
    const val COMMITMENT_FEE_POLICY =
        "The commitment fee confirms her place and becomes part of her school fees. It is not refundable: " +
            "if she does not report, or changes school, it is forfeited."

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
        "UCE result slip (new curriculum, 2024 or later)",
        "Choice of subject combination",
        "Sciences: B or better at UCE in each subject of the combination",
        "Humanities: C or better at UCE in each subject of the combination",
        "Only subjects taken at O' Level, except Economics (needs C or better in Mathematics)",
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
