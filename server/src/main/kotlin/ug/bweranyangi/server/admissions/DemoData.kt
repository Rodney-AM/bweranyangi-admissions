package ug.bweranyangi.server.admissions

import ug.bweranyangi.shared.model.ALevelChoice
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.CommitmentFee
import ug.bweranyangi.shared.model.FeeStatus
import ug.bweranyangi.shared.model.NoticeChannel
import ug.bweranyangi.shared.model.ParentNotice
import ug.bweranyangi.shared.model.Ple
import ug.bweranyangi.shared.model.PleResults
import ug.bweranyangi.shared.model.Residence
import ug.bweranyangi.shared.model.TransferDetails
import ug.bweranyangi.shared.model.UceResults
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School

/** Fictional sample applicants so the staff dashboard has something to show in demo mode. */
object DemoData {
    /** Example addresses (example.com is reserved, so nothing can ever reach a real person) */
    private fun demoEmail(name: String): String =
        name.replace(Regex("^(Mr|Mrs|Ms|Dr|Rev|Canon)\\.?\\s+"), "").lowercase()
            .split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.joinToString(".") + "@example.com"

    private const val ANGLICAN = "Anglican (Church of Uganda)"
    private const val T = "2026-10-27T09:00:00Z"


    private fun s1(n: Int, name: String, dob: String, school: String, centre: String, grades: List<String>, status: ApplicationStatus, parent: String, district: String, phone: String) =
        Application(
            id = "demo-s1-$n",
            entryClass = EntryClass.S1,
            learner = Learner(name, dob, "Ugandan", "LIN2026S10000$n", null, ANGLICAN),
            guardian = Guardian(parent, "Parent", phone, null, demoEmail(parent), district, "$district Municipality", demoNin(n)),
            residence = Residence.Boarding,
            ple = PleResults(school, centre, "$centre/00$n", 2025, Ple.subjects.zip(grades).toMap()),
            status = status,
            createdAt = T,
            updatedAt = T,
        )

    private fun s5(n: Int, name: String, dob: String, school: String, centre: String, agg: Int, combo: String, status: ApplicationStatus, parent: String, district: String, phone: String): Application {
        val c = School.combination(combo)!!
        return Application(
            id = "demo-s5-$n",
            entryClass = EntryClass.S5,
            learner = Learner(name, dob, "Ugandan", "LIN2022S50000$n", null, ANGLICAN),
            guardian = Guardian(parent, "Parent", phone, null, demoEmail(parent), district, "$district Municipality", demoNin(n + 5)),
            residence = Residence.Boarding,
            uce = demoUce(school, centre, "$centre/01$n", c, agg, n),
            aLevel = ALevelChoice(c.code, c.section, c.principals, c.subsidiary),
            status = status,
            createdAt = T,
            updatedAt = T,
        )
    }

    /** One admitted learner still awaiting the fee, and one whose place is confirmed */
    private fun admitted(app: Application, number: String, fee: CommitmentFee): Application = app.copy(
        status = ApplicationStatus.Admitted,
        admissionNumber = number,
        commitmentFee = fee,
        notices = listOf(ParentNotice(NoticeChannel.Manual, to = app.guardian.phone, message = "Phoned the parent (demo)", at = T, by = "Admissions Office (Demo)")),
    )

    val applications: List<Application> get() = base.map { a ->
        when (a.id) {
            "demo-s1-1" -> admitted(a, "BGS/S1/${Admissions.INTAKE_YEAR}/001", CommitmentFee(Admissions.COMMITMENT_FEE_UGX, "2026-12-15"))
            "demo-s5-1" -> admitted(
                a, "BGS/S5/${Admissions.INTAKE_YEAR}/001",
                CommitmentFee(Admissions.COMMITMENT_FEE_UGX, "2026-12-15", FeeStatus.Received, "DEMO-SLIP-0001", Admissions.COMMITMENT_FEE_UGX, "2026-11-10", "Admissions Office (Demo)", T),
            )
            else -> a
        }
    } + DemoApplicants.all

    private val base: List<Application> = listOf(
        s1(1, "ATUHAIRE Precious", "2013-03-14", "Bushenyi Junior School", "010101", listOf("D1", "D1", "D1", "D2"), ApplicationStatus.Submitted, "Mr. TUMUSIIME Alex", "Bushenyi", "+256772300111"),
        s1(2, "KYOMUGISHA Joan", "2013-07-02", "Mbarara Mixed Primary School", "020202", listOf("D1", "D2", "D2", "D1"), ApplicationStatus.UnderReview, "Mrs. NATUKUNDA Edith", "Mbarara", "+256701220333"),
        s1(3, "NINSIIMA Gloria", "2012-12-21", "Ishaka Parents Primary School", "030303", listOf("D2", "C3", "D2", "C3"), ApplicationStatus.Submitted, "Mr. BYARUHANGA Moses", "Bushenyi", "+256782440555"),
        s5(1, "NAMUKASA Sarah", "2009-04-12", "Gayaza High School", "U0009", 10, "PCM/ICT", ApplicationStatus.Submitted, "Eng. MUKASA Peter", "Kampala", "+256772410982"),
        s5(2, "AKANKWASA Daniella", "2008-11-03", "Bushenyi Modern S.S", "U0004", 13, "BAC/SM", ApplicationStatus.UnderReview, "Mrs. ACHIENG Grace", "Mbarara", "+256752883910"),
        s5(3, "TUMUSIIME Mercy", "2009-07-21", "Maryhill High School", "U0023", 15, "HLD/ICT", ApplicationStatus.Submitted, "Mr. TUMUSIIME Robert", "Mbarara", "+256782114509"),
        Application(
            id = "demo-s3-1",
            entryClass = EntryClass.S3,
            learner = Learner("MUHUMUZA Faith", "2011-05-30", "Ugandan", "LIN2024S300001", null, ANGLICAN),
            guardian = Guardian("Mrs. KEMIGISHA Annet", "Mother", "+256753118822", null, "annet.kemigisha@example.com", "Rukungiri", "Rukungiri Municipality", "CF78051230DEMO"),
            transfer = TransferDetails("Rukungiri Modern S.S", "S.2", "Family relocated to Bushenyi; seeking a boarding place in S.3.", null, "S.2 Term 2 average: 78%"),
            status = ApplicationStatus.Submitted,
            createdAt = T,
            updatedAt = T,
        ),
    )
}

/** Made-up but well-formed parent NIN for demo applicants */
private fun demoNin(n: Int): String = "CF7" + (n.toString().padStart(7, '0')) + "DEMO"
