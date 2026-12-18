package ug.bweranyangi.server.admissions

import ug.bweranyangi.shared.model.ALevelChoice
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationSource
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.CommitmentFee
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.FeeStatus
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.NoticeChannel
import ug.bweranyangi.shared.model.NoticeKind
import ug.bweranyangi.shared.model.ParentNotice
import ug.bweranyangi.shared.model.Ple
import ug.bweranyangi.shared.model.PleResults
import ug.bweranyangi.shared.model.Residence
import ug.bweranyangi.shared.model.TransferDetails
import ug.bweranyangi.shared.model.UceResults
import ug.bweranyangi.shared.model.WalkInDetails
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School
import java.time.LocalDate
import kotlin.random.Random

/**
 * A full intake of fictional applicants for demo mode: about 350 for S.1, 150 for S.5 and a few
 * dozen transfers, with the mix of results and decisions a real admissions season has.
 *
 * Made the same way every time (fixed seed), so the ids never change and a demo database that
 * already has some of them only gets the missing ones. Online S.1 applicants all have C4 or better in
 * every subject, as the online form requires; [retiredIds] are an earlier S.1 set without that rule. Admission numbers are given when saved.
 * Names, phone numbers and NINs are made up; emails use example.com, which can never reach anyone.
 */
internal object DemoApplicants {
    private const val OFFICE = "Admissions Office (Demo)"

    private val given = listOf(
        "Precious", "Joan", "Gloria", "Mercy", "Patience", "Ruth", "Faith", "Esther", "Doreen", "Brenda",
        "Shillah", "Peace", "Annet", "Juliet", "Rachel", "Phiona", "Immaculate", "Agnes", "Charity", "Prossy",
        "Sharon", "Winnie", "Martha", "Lydia", "Hope", "Grace", "Deborah", "Rebecca", "Sylvia", "Christine",
        "Mary", "Edith", "Angella", "Hellen", "Judith", "Irene", "Allen", "Vanessa", "Bridget", "Daphine",
        "Elizabeth", "Racheal", "Sandra", "Gift", "Blessing", "Mariam", "Naomi", "Priscilla", "Tracy", "Keren",
    )
    private val surnames = listOf(
        "ATUHAIRE", "KYOMUGISHA", "NINSIIMA", "TUMUSIIME", "AKANKWASA", "MUHUMUZA", "NATUKUNDA", "AINEMBABAZI",
        "ARINAITWE", "ASIIMWE", "AYEBARE", "KEMIGISHA", "KYARIMPA", "MBABAZI", "NABASA", "NAHURIRA",
        "NIWAGABA", "ORISHABA", "TWINOMUJUNI", "AHEREZA", "AKAMPURIRA", "ATWIJUKIRE", "BIRUNGI", "KOBUSINGYE",
        "KUSHABA", "MUGISHA", "NAMARA", "TUMWEBAZE", "TWESIGYE", "AKATUKUNDA", "ATUKUNDA", "KANSIIME",
        "NAMUKASA", "NAKATO", "NAMULINDWA", "NALUBEGA", "NANTONGO", "ACHIENG", "AKELLO", "ATIM",
        "KATUSIIME", "BAINOMUGISHA", "AMPEIRE", "KABASIITA", "MUHWEZI", "AKANDWANAHO", "TUKAMUSHABA", "BYAMUKAMA",
    )
    private val fathers = listOf(
        "Alex", "Moses", "Robert", "Peter", "John", "Samuel", "David", "Charles", "Godfrey", "Fred",
        "Emmanuel", "Joseph", "Richard", "Henry", "Patrick", "Julius", "Nelson", "Edgar", "Stephen", "Ronald",
    )
    private val mothers = listOf(
        "Edith", "Annet", "Grace", "Jane", "Margaret", "Florence", "Rose", "Betty", "Jovia", "Harriet",
        "Specioza", "Olivia", "Constance", "Beatrice", "Lillian", "Esther",
    )
    private val titlesMen = listOf("Mr.", "Mr.", "Mr.", "Mr.", "Dr.", "Rev.", "Eng.", "Canon")
    private val titlesWomen = listOf("Mrs.", "Mrs.", "Mrs.", "Ms.", "Dr.")

    /** District with its weight: most applicants come from the south west */
    private val districts = listOf(
        "Bushenyi" to 14, "Mbarara" to 12, "Sheema" to 8, "Rubirizi" to 4, "Mitooma" to 5, "Buhweju" to 3,
        "Ntungamo" to 6, "Rukungiri" to 6, "Ibanda" to 5, "Isingiro" to 4, "Kiruhura" to 3, "Kabale" to 4,
        "Kanungu" to 3, "Kasese" to 3, "Kabarole" to 2, "Kampala" to 6, "Wakiso" to 5, "Mukono" to 2,
        "Masaka" to 2, "Jinja" to 1, "Hoima" to 1,
    )
    private val primaryKinds = listOf(
        "%s Junior School", "%s Parents' Primary School", "%s Mixed Primary School", "St. Mary's Primary School, %s",
        "%s Demonstration School", "%s Model Primary School", "Christ the King Primary School, %s", "%s Hill Primary School",
    )
    private val secondaryKinds = listOf(
        "%s High School", "%s Modern S.S", "%s Girls' S.S", "%s Seed S.S", "St. Paul's College, %s", "%s Standard S.S",
    )

    private fun <T> Random.pick(list: List<T>): T = list[nextInt(list.size)]
    private fun Random.district(): String {
        val total = districts.sumOf { it.second }
        var r = nextInt(total)
        for ((d, w) in districts) { if (r < w) return d; r -= w }
        return districts.first().first
    }
    private fun Random.phone(): String = "+2567" + pick(listOf("0", "5", "7", "8")) + (1000000 + nextInt(8999999)).toString()
    private fun Random.chance(p: Double) = nextDouble() < p

    private fun email(name: String): String =
        name.replace(Regex("^(Mr|Mrs|Ms|Dr|Rev|Canon|Eng)\\.?\\s+"), "").lowercase()
            .split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.joinToString(".") + "@example.com"

    private fun nin(n: Int) = "CF8" + n.toString().padStart(7, '0') + "DEMO"

    /** The season runs from 1 October to 12 December 2026 */
    private val seasonStart = LocalDate.of(2026, 10, 1)
    private fun at(day: LocalDate, r: Random) = "${day}T%02d:%02d:00Z".format(5 + r.nextInt(11), r.nextInt(60))

    /** Four PLE grades from D1 to C4, the range that can apply online */
    private fun Random.onlineGrades(): List<String> = List(4) {
        val x = nextInt(100)
        when { x < 18 -> "D1"; x < 50 -> "D2"; x < 80 -> "C3"; else -> "C4" }
    }

    /** A walk-in entered by the office with one subject below C4 */
    private fun Random.gradesWithOneWeak(): List<String> =
        onlineGrades().toMutableList().also { it[nextInt(4)] = pick(listOf("C5", "C5", "C6", "P7")) }

    private fun Random.guardian(surname: String, district: String, n: Int): Guardian {
        val mother = chance(0.45)
        val name = if (mother) "${pick(titlesWomen)} ${pick(surnames)} ${pick(mothers)}" else "${pick(titlesMen)} $surname ${pick(fathers)}"
        val rel = when { chance(0.08) -> "Guardian"; mother -> "Mother"; else -> "Father" }
        val town = if (chance(0.6)) "$district Municipality" else "${pick(listOf("Kizinda", "Ishaka", "Kitagata", "Kabwohe", "Rwentuha", "Nyakabirizi", "Kakoba", "Ruharo", "Nyamitanga", "Kyamuhunga"))}, $district"
        return Guardian(
            fullName = name, relationship = rel, phone = phone(), altPhone = if (chance(0.3)) phone() else null,
            email = if (chance(0.75)) email(name) else null, district = district, address = town, nin = nin(n),
        )
    }

    private fun Random.religion() = if (chance(0.72)) School.religions[0] else pick(School.religions.drop(1).dropLast(1))

    private fun notice(kind: NoticeKind, to: String, message: String, at: String, by: String? = null) =
        ParentNotice(NoticeChannel.Sms, kind, to, message, at, by, simulated = true)

    /** What happened to the application, with the matching messages and fee */
    private fun decide(app: Application, status: ApplicationStatus, created: LocalDate, r: Random, slip: () -> String): Application {
        val createdAt = at(created, r)
        val learner = app.learner.fullName
        val phone = app.guardian.phone
        val notices = mutableListOf(notice(NoticeKind.Received, phone, "We have received the application for $learner. (Demo message)", createdAt))
        val decidedOn = minOf(created.plusDays(3L + r.nextInt(18)), LocalDate.of(2026, 12, 12))
        val decidedAt = at(decidedOn, r)
        var fee: CommitmentFee? = null
        var note: String? = null
        when (status) {
            ApplicationStatus.Admitted -> {
                notices += notice(NoticeKind.Admission, phone, "$learner has been admitted. Please pay the commitment fee. (Demo message)", decidedAt, OFFICE)
                val due = decidedOn.plusDays(14).toString()
                val paid = r.chance(if (decidedOn < LocalDate.of(2026, 11, 25)) 0.88 else 0.4)
                fee = if (paid) {
                    val paidOn = minOf(decidedOn.plusDays(1L + r.nextInt(12)), LocalDate.of(2026, 12, 12))
                    CommitmentFee(Admissions.COMMITMENT_FEE_UGX, due, FeeStatus.Received, slip(), Admissions.COMMITMENT_FEE_UGX, paidOn.toString(), OFFICE, at(paidOn, r))
                } else CommitmentFee(Admissions.COMMITMENT_FEE_UGX, due)
            }
            ApplicationStatus.Waitlisted -> {
                notices += notice(NoticeKind.Waitlisted, phone, "$learner is on the waiting list. We will contact you if a place opens. (Demo message)", decidedAt, OFFICE)
                note = "Good results; on the waiting list until places are confirmed."
            }
            ApplicationStatus.Rejected -> {
                notices += notice(NoticeKind.Regret, phone, "We are sorry, we could not offer $learner a place this year. (Demo message)", decidedAt, OFFICE)
                note = r.pick(listOf("Results below this year's cut-off.", "Places in this combination are full.", "Documents incomplete after two reminders."))
            }
            ApplicationStatus.UnderReview -> note = r.pick(listOf("Checking the results slip.", "Waiting for the recommendation letter.", "To discuss at the admissions meeting.", null))
            else -> {}
        }
        val updated = if (status == ApplicationStatus.Submitted) createdAt else decidedAt
        return app.copy(status = status, commitmentFee = fee, reviewNote = note, notices = notices, createdAt = createdAt, updatedAt = updated)
    }

    /** Day the application came in: busier in the middle of the season */
    private fun Random.day(late: Boolean): LocalDate =
        if (late) LocalDate.of(2026, 12, 1).plusDays(nextInt(12).toLong())
        else seasonStart.plusDays(((nextInt(61) + nextInt(61)) / 2).toLong())

    /** Normal-ish whole number between lo and hi */
    private fun Random.around(mean: Double, sd: Double, lo: Int, hi: Int): Int {
        val g = (1..6).sumOf { nextDouble() } - 3.0
        return (mean + g * sd * 1.41).toInt().coerceIn(lo, hi)
    }

    val all: List<Application> by lazy { build() }

    /** First S.1 sample set (before the C4 rule), removed from demo databases that still have it */
    val retiredIds: List<String> = (1..350).map { "demo-s1-g" + it.toString().padStart(3, '0') }

    private fun build(): List<Application> {
        val r = Random(20261213)
        var slips = 1
        val slip = { "DEMO-SLIP-" + (++slips).toString().padStart(4, '0') }
        val out = mutableListOf<Application>()
        var person = 100

        // ---------------------------------------------------------------- S.1: about 350
        for (n in 1..350) {
            person++
            val surname = r.pick(surnames)
            val name = "$surname ${r.pick(given)}"
            val district = r.district()
            val town = if (r.chance(0.5)) district else r.pick(listOf("Ishaka", "Kabwohe", "Kitagata", "Rwashamaire", "Kihihi", "Ruhinda", "Kyabugimbi", "Bugongi", "Kagango", "Nyakashaka"))
            val walkIn = n % 29 == 0
            // Online applicants need C4 or better in every subject; the office may enter a walk-in with a weaker grade
            val grades = if (walkIn && r.chance(0.4)) r.gradesWithOneWeak() else r.onlineGrades()
            val agg = grades.sumOf { Ple.points(it) }
            val late = !walkIn && n % 17 == 0
            val centre = (100000 + r.nextInt(899999)).toString()
            val school = r.pick(primaryKinds).format(town)
            val created = r.day(late)
            val status = when {
                walkIn -> if (agg <= 12) ApplicationStatus.Admitted else ApplicationStatus.UnderReview
                late -> if (r.chance(0.6)) ApplicationStatus.Submitted else ApplicationStatus.UnderReview
                created > LocalDate.of(2026, 12, 5) -> if (r.chance(0.7)) ApplicationStatus.Submitted else ApplicationStatus.UnderReview
                agg <= 8 -> if (r.chance(0.92)) ApplicationStatus.Admitted else ApplicationStatus.UnderReview
                agg <= 10 -> r.pick(listOf(ApplicationStatus.Admitted, ApplicationStatus.Admitted, ApplicationStatus.UnderReview, ApplicationStatus.Submitted))
                agg <= 12 -> r.pick(listOf(ApplicationStatus.Waitlisted, ApplicationStatus.Waitlisted, ApplicationStatus.UnderReview, ApplicationStatus.Submitted, ApplicationStatus.Admitted))
                agg <= 14 -> r.pick(listOf(ApplicationStatus.Rejected, ApplicationStatus.Waitlisted, ApplicationStatus.Submitted))
                else -> if (r.chance(0.8)) ApplicationStatus.Rejected else ApplicationStatus.Submitted
            }
            val dob = LocalDate.of(2012, 9, 1).plusDays(r.nextInt(600).toLong()).toString()
            var app = Application(
                id = "demo-s1-p" + n.toString().padStart(3, '0'),
                entryClass = EntryClass.S1,
                learner = Learner(name, dob, "Ugandan", "LIN2026S1P" + n.toString().padStart(4, '0'), null, r.religion()),
                guardian = r.guardian(surname, district, person),
                residence = Residence.Boarding.also { r.nextDouble() }, // full boarding; the draw keeps the same sample learners as before
                ple = PleResults(school, centre, "$centre/" + (1 + r.nextInt(180)).toString().padStart(3, '0'), 2025, Ple.subjects.zip(grades).toMap()),
                status = ApplicationStatus.Submitted,
                late = late,
                createdAt = "", updatedAt = "",
            )
            if (walkIn) app = app.copy(source = ApplicationSource.WalkIn, walkIn = WalkInDetails(school, app.ple!!.indexNumber, agg, Ple.division(agg), null, OFFICE))
            out += decide(app, status, created, r, slip)
        }

        // ---------------------------------------------------------------- S.5: about 150
        val combos = listOf("PCM/ICT" to 14, "BCM/ICT" to 16, "PEM/ICT" to 8, "BAC/SM" to 8, "MEE/ICT" to 12, "HLD/ICT" to 10, "HEG/SM" to 8, "HED/SM" to 12, "GEE/SM" to 12)
            .filter { School.combination(it.first) != null }
        fun combo(): String { var x = r.nextInt(combos.sumOf { it.second }); for ((c, w) in combos) { if (x < w) return c; x -= w }; return combos[0].first }
        for (n in 1..150) {
            person++
            val surname = r.pick(surnames)
            val name = "$surname ${r.pick(given)}"
            val district = r.district()
            val agg = r.around(20.0, 7.0, 8, 52)
            val walkIn = n % 31 == 0
            val late = !walkIn && n % 19 == 0
            val c = School.combination(combo())!!
            val ownStudent = r.chance(0.3)
            val school = if (ownStudent) School.NAME else r.pick(secondaryKinds).format(r.pick(listOf(district, "Ishaka", "Kabwohe", "Kitagata", "Rushere", "Kinoni")))
            val centre = "U" + (1000 + r.nextInt(3000))
            val created = r.day(late)
            val status = when {
                walkIn -> if (agg <= 24) ApplicationStatus.Admitted else ApplicationStatus.UnderReview
                late -> ApplicationStatus.Submitted
                created > LocalDate.of(2026, 12, 5) -> ApplicationStatus.Submitted
                agg <= 18 -> if (r.chance(0.9)) ApplicationStatus.Admitted else ApplicationStatus.UnderReview
                agg <= 24 -> r.pick(listOf(ApplicationStatus.Admitted, ApplicationStatus.UnderReview, ApplicationStatus.Waitlisted, ApplicationStatus.Submitted))
                agg <= 32 -> r.pick(listOf(ApplicationStatus.Waitlisted, ApplicationStatus.Rejected, ApplicationStatus.Submitted))
                else -> ApplicationStatus.Rejected
            }
            val division = when { agg <= 32 -> "1"; agg <= 45 -> "2"; else -> "3" }
            var app = Application(
                id = "demo-s5-g" + n.toString().padStart(3, '0'),
                entryClass = EntryClass.S5,
                learner = Learner(name, LocalDate.of(2008, 9, 1).plusDays(r.nextInt(600).toLong()).toString(), "Ugandan", "LIN2022S5G" + n.toString().padStart(4, '0'), null, r.religion()),
                guardian = r.guardian(surname, district, person),
                residence = Residence.Boarding.also { r.nextDouble() }, // full boarding; the draw keeps the same sample learners as before
                uce = demoUce(school, centre, "$centre/" + (1 + r.nextInt(250)).toString().padStart(3, '0'), c, agg, n),
                aLevel = ALevelChoice(c.code, c.section, c.principals, c.subsidiary),
                status = ApplicationStatus.Submitted,
                late = late,
                createdAt = "", updatedAt = "",
            )
            if (walkIn) app = app.copy(source = ApplicationSource.WalkIn, walkIn = WalkInDetails(school, app.uce!!.indexNumber, agg, division, c.code, OFFICE))
            out += decide(app, status, created, r, slip)
        }

        // ---------------------------------------------------------------- transfers: S.2, S.3, S.4 and S.6
        val reasons = listOf(
            "Family relocated to the area; looking for a boarding place.",
            "Parent transferred at work.",
            "Seeking a girls' boarding school with a strong Christian foundation.",
            "Wants better science facilities for her chosen subjects.",
            "Closer to her guardian after a change at home.",
            "Her current school does not offer the combination she needs.",
        )
        val transferPlan = listOf(EntryClass.S2 to 10, EntryClass.S3 to 10, EntryClass.S4 to 6, EntryClass.S6 to 10)
        for ((cls, count) in transferPlan) {
            for (n in 1..count) {
                person++
                val surname = r.pick(surnames)
                val name = "$surname ${r.pick(given)}"
                val district = r.district()
                val from = r.pick(secondaryKinds).format(r.pick(listOf(district, "Ishaka", "Kabwohe", "Rushere", "Kinoni", "Ntungamo")))
                val prev = EntryClass.entries[cls.ordinal - 1].label
                val created = r.day(false)
                val status = r.pick(listOf(ApplicationStatus.Submitted, ApplicationStatus.UnderReview, ApplicationStatus.UnderReview, ApplicationStatus.Admitted, ApplicationStatus.Waitlisted, ApplicationStatus.Rejected))
                val c = if (cls == EntryClass.S6) School.combination(combo())!! else null
                val birthYear = 2014 - (cls.ordinal + 1)
                val app = Application(
                    id = "demo-${cls.name.lowercase()}-t" + n.toString().padStart(2, '0'),
                    entryClass = cls,
                    learner = Learner(name, LocalDate.of(birthYear, 1, 1).plusDays(r.nextInt(360).toLong()).toString(), "Ugandan", "LIN20${26 - cls.ordinal}T${cls.name}" + n.toString().padStart(3, '0'), null, r.religion()),
                    guardian = r.guardian(surname, district, person),
                    residence = Residence.Boarding.also { r.nextDouble() }, // full boarding; the draw keeps the same sample learners as before
                    aLevel = c?.let { ALevelChoice(it.code, it.section, it.principals, it.subsidiary) },
                    transfer = TransferDetails(
                        currentSchool = from, currentClass = prev, reason = r.pick(reasons),
                        currentCombination = c?.code,
                        lastResults = if (c != null) "$prev Term 2: ${r.pick(listOf("B", "C", "B", "A", "D"))}${r.pick(listOf("B", "C", "D"))}${r.pick(listOf("C", "B", "D"))} in principals"
                        else "$prev Term 2 average: ${55 + r.nextInt(38)}%",
                    ),
                    status = ApplicationStatus.Submitted,
                    createdAt = "", updatedAt = "",
                )
                out += decide(app, status, created, r, slip)
            }
        }
        return out
    }
}

/** Sample new-UCE marks: every compulsory subject plus the optional subjects her combination needs, about as strong as the old aggregate [agg] (8 best) */
internal fun demoUceMarks(c: School.Combination, agg: Int, salt: Int): Map<String, Int> {
    val U = ug.bweranyangi.shared.model.Uce
    val base = (93 - (agg - 8) * 1.3).toInt()
    val optional = U.subjectsFor(c).filter { it in U.electives }.ifEmpty { listOf(U.electives[(salt % U.electives.size)]) }.take(U.MAX_ELECTIVES)
    return (U.compulsory + optional).mapIndexed { i, s -> s to (base - ((i * 3 + salt) % 9)).coerceIn(20, 99) }.toMap()
}

internal fun demoUce(school: String, centre: String, index: String, c: School.Combination, agg: Int, salt: Int): UceResults {
    // Grades as on a result slip: A 80+, B 70+, C 60+, D 50+, E below
    val grades = demoUceMarks(c, agg, salt).mapValues { (_, m) -> when { m >= 80 -> "A"; m >= 70 -> "B"; m >= 60 -> "C"; m >= 50 -> "D"; else -> "E" } }
    return UceResults(school, centre, index, 2025, grades = grades)
}
