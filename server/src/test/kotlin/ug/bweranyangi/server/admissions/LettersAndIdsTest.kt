package ug.bweranyangi.server.admissions

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.common.IdVault
import ug.bweranyangi.server.db.ApplicationsTable
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.*

class LettersAndIdsTest {
    private val dir = Files.createTempDirectory("letters").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "https://bweranyangigirls.sc.ug", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null,
    )
    private val db = DatabaseFactory.init(config)
    private val repo = ApplicationRepository(db)
    private val notifier = ParentNotifier(SmsService(config), EmailService(config), simulate = true)
    private val service = AdmissionsService(repo, config, db, notifier)
    private val follow = FollowUpService(repo, service, notifier, db)
    private val dos = UserProfile("u1", "dos", "Director of Studies", Role.Admin)
    private val officer = UserProfile("u2", "admissions", "Admissions Officer", Role.Admissions)

    @AfterTest fun noKey() = IdVault.configureForTest(null)

    private fun app(n: Int, nin: String? = "CM85012345ABCD") = Application(
        id = "s1-2027-l$n", entryClass = EntryClass.S1,
        learner = Learner("NAMARA PRECIOUS $n", "2014-02-02", "Ugandan", "U12FO221A1284$n", null, "Anglican"),
        guardian = Guardian("Tumwine Godfrey", "Father", "+25677200010$n", null, null, "Bushenyi", "Ishaka", nin),
        ple = PleResults("Ishaka Primary", "001234", "001234/00$n", 2026, Ple.subjects.associateWith { "D1" }),
        createdAt = "2026-11-01T08:00:00Z", updatedAt = "2026-11-01T08:00:00Z",
    )

    private fun stored(id: String): String = transaction(db) {
        ApplicationsTable.selectAll().where { ApplicationsTable.id eq id }.first()[ApplicationsTable.payload]
    }

    private fun today() = java.time.LocalDate.now().toString()

    @Test fun `the letter is printed only after the commitment fee, and its code checks out`() = runBlocking<Unit> {
        repo.save(app(1))
        val admitted = service.decide("s1-2027-l1", ApplicationStatus.Admitted, null, dos, notifyParent = false)!!
        assertNull(admitted.letter)
        assertNull(service.letterPdf(admitted.id))                                    // fee not paid: no letter yet
        assertTrue(service.lettersPdf(EntryClass.S1).isNotEmpty())                    // the class PDF says there is none yet

        service.recordFee(admitted.id, FeeReceiptRequest("SLIP-1", 500_000, today()), officer)
        val pdf = assertNotNull(service.letterPdf(admitted.id))
        assertEquals("%PDF", String(pdf.copyOfRange(0, 4)))
        val code = assertNotNull(repo.find(admitted.id)!!.letter).code
        assertEquals(10, code.length)
        assertEquals(code, service.ensureLetter(admitted.id)?.letter?.code)          // kept when printed again

        // Found however the code is typed, or from the scanned QR address
        assertEquals(admitted.id, service.findByLetter(LetterCodes.pretty(code).lowercase())?.id)
        assertEquals(admitted.id, service.findByLetter("https://bweranyangigirls.sc.ug/verify/$code")?.id)
        assertNull(service.findByLetter("AAAA-BBBB-CC"))
        val confirmed = service.findByLetter(code)!!
        assertEquals(AdmissionLetters.Standing.Confirmed, AdmissionLetters.standing(confirmed))
        assertEquals(AdmissionLetters.Standing.NotValid, AdmissionLetters.standing(confirmed.copy(released = ReleasedPlace(ReleaseReason.FeeNotPaid, null, null, "2027-01-01", "DOS"))))
    }

    @Test fun `the letter does not mention the commitment fee, and the pack adds the fees structure and requirements list`() = runBlocking<Unit> {
        (2..3).forEach {
            repo.save(app(it)); service.decide("s1-2027-l$it", ApplicationStatus.Admitted, null, dos, notifyParent = false)
            service.recordFee("s1-2027-l$it", FeeReceiptRequest("SLIP-$it", 500_000, today()), officer)
        }
        val letterOnly = text(service.letterPdf("s1-2027-l2")!!)
        assertFalse(letterOnly.contains("commitment fee", ignoreCase = true))
        assertFalse(letterOnly.contains("500,000"))

        service.saveSchoolDocuments(
            SchoolDocumentsRequest(
                FeesStructure(items = listOf(FeeItem("Tuition", 900_000, 1_000_000), FeeItem("Uniform", 250_000, 250_000, FeeWhen.OnAdmission)), accounts = "Stanbic Bank: 9030001"),
                RequirementsList(listOf(RequirementItem("Mattress", "1", "Bedding"), RequirementItem("Scientific calculator", "1", "Scholastic", RequirementFor.ALevel))),
            ),
            dos,
        )
        val pack = text(service.letterPdf("s1-2027-l2")!!)
        assertTrue("FEES STRUCTURE" in pack && "REQUIREMENTS LIST" in pack)
        assertTrue("1,150,000" in pack)                                               // first term: 900,000 + 250,000
        assertTrue("Mattress" in pack)
        assertFalse("Scientific calculator" in pack)                                 // A-Level only item
        assertTrue(text(service.lettersPdf(EntryClass.S1)).windowed(14).count { it == "FEES STRUCTURE" } >= 2)

        // The ordinary settings screen does not wipe them
        service.saveSettings(service.settings().copy(fees = FeesStructure(), requirements = RequirementsList()), dos)
        assertEquals(2, service.settings().fees.items.size)
        assertFailsWith<ForbiddenException> { service.saveSchoolDocuments(SchoolDocumentsRequest(FeesStructure(), RequirementsList()), officer) }
        val alone = text(service.schoolDocumentPdf(SchoolDocumentKind.Fees, SchoolLevel.ALevel))
        assertTrue("1,250,000" in alone)                                             // A-Level first term
    }

    private fun text(pdf: ByteArray): String {
        val r = com.lowagie.text.pdf.PdfReader(pdf)
        val x = com.lowagie.text.pdf.parser.PdfTextExtractor(r)
        return (1..r.numberOfPages).joinToString("\n") { x.getTextFromPage(it) }
    }

    @Test fun `parents' ID numbers are encrypted in the database and hidden in the history and on staff screens`() {
        IdVault.configureForTest("a-test-key-of-enough-length")
        repo.save(app(5))
        assertFalse("CM85012345ABCD" in stored("s1-2027-l5"))                         // not readable in the database
        assertEquals("CM85012345ABCD", repo.find("s1-2027-l5")!!.guardian.nin)       // read back as it was

        val staff = ParentIds.masked(repo.find("s1-2027-l5")!!)
        assertEquals("CM••••••••ABCD", staff.guardian.nin)
        assertTrue(staff.guardian.idHidden)
        assertTrue(service.history("s1-2027-l5").flatMap { it.changes }.none { "CM85012345ABCD" in (it.after ?: "") })

        // Saved earlier without encryption: sealed at start-up
        IdVault.configureForTest(null)
        repo.save(app(6, nin = "CF79034567EFGH"))
        assertTrue("CF79034567EFGH" in stored("s1-2027-l6"))
        IdVault.configureForTest("a-test-key-of-enough-length")
        assertEquals(1, repo.sealStoredIds())
        assertFalse("CF79034567EFGH" in stored("s1-2027-l6"))
        assertEquals("CF79034567EFGH", repo.find("s1-2027-l6")!!.guardian.nin)
    }

    @Test fun `only the Director of Studies sees the full ID, and each look is written in the history`() {
        repo.save(app(7))
        assertFailsWith<ForbiddenException> { service.revealParentId("s1-2027-l7", officer) }
        assertEquals("CM85012345ABCD", service.revealParentId("s1-2027-l7", dos)?.nin)
        assertTrue(service.history("s1-2027-l7").any { it.action == "Parent's ID number viewed" })
    }

    @Test fun `the live site warns when no data key is set`() {
        val health = ug.bweranyangi.server.common.HealthWatch(config, db, SmsService(config), EmailService(config), { emptyList() })
        assertTrue(health.report().problems.any { "BWERAS_DATA_KEY" in it })
        val withKey = ug.bweranyangi.server.common.HealthWatch(config.copy(dataKey = "a-test-key-of-enough-length"), db, SmsService(config), EmailService(config), { emptyList() })
        assertTrue(withKey.report().problems.none { "BWERAS_DATA_KEY" in it })
    }
}
