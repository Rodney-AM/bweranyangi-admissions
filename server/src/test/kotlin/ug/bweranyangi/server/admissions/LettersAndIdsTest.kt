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

    @Test fun `an admitted learner gets a letter whose code checks out, and it stops being valid when the place is released`() = runBlocking<Unit> {
        repo.save(app(1))
        val admitted = service.decide("s1-2027-l1", ApplicationStatus.Admitted, null, dos, notifyParent = false)!!
        val code = assertNotNull(admitted.letter).code
        assertEquals(10, code.length)

        // Found however the code is typed, or from the scanned QR address
        assertEquals(admitted.id, service.findByLetter(LetterCodes.pretty(code).lowercase())?.id)
        assertEquals(admitted.id, service.findByLetter("https://bweranyangigirls.sc.ug/verify/$code")?.id)
        assertNull(service.findByLetter("AAAA-BBBB-CC"))
        assertEquals(AdmissionLetters.Standing.AwaitingFee, AdmissionLetters.standing(admitted))

        val pdf = assertNotNull(service.letterPdf(admitted.id))
        assertEquals("%PDF", String(pdf.copyOfRange(0, 4)))

        // The parent's link is signed: changing the id or the key fails
        val url = assertNotNull(service.parentLetterUrl(admitted))
        val key = url.substringAfter("k=")
        assertTrue(PrintTokens.isLetterKey(admitted.id, code, key))
        assertFalse(PrintTokens.isLetterKey("s1-2027-other", code, key))
        assertFalse(PrintTokens.isLetterKey(admitted.id, code, key.dropLast(1) + "x"))

        // The code stays the same when the letter is opened again
        assertEquals(code, service.ensureLetter(admitted.id)?.letter?.code)

        follow.release(admitted.id, ReleaseRequest(notifyParent = false), dos)
        val released = service.findByLetter(code)!!
        assertEquals(AdmissionLetters.Standing.NotValid, AdmissionLetters.standing(released))
        assertNull(service.letterPdf(admitted.id))
        assertNull(service.parentLetterUrl(released))
    }

    @Test fun `a class's letters come in one PDF`() = runBlocking<Unit> {
        (2..4).forEach { repo.save(app(it)); service.decide("s1-2027-l$it", ApplicationStatus.Admitted, null, dos, notifyParent = false) }
        val pdf = service.lettersPdf(EntryClass.S1)
        assertEquals("%PDF", String(pdf.copyOfRange(0, 4)))
        assertTrue(repo.list(listOf(EntryClass.S1)).all { it.letter != null })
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
