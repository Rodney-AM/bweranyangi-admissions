package ug.bweranyangi.server.admissions

import java.nio.file.Files
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.sql.transactions.transaction
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.*

/** Busy days: two staff at once, a reused bank slip, SMS that do not go through the first time */
class RobustnessTest {
    private val dir = Files.createTempDirectory("robust").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "http://localhost", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null,
    )
    private val db = DatabaseFactory.init(config)
    private val repo = ApplicationRepository(db)
    private val notifier = ParentNotifier(SmsService(config), EmailService(config), simulate = true)
    private val service = AdmissionsService(repo, config, db, notifier)
    private val today: LocalDate = LocalDate.now(FollowUpService.KAMPALA)
    private val dos = UserProfile("u1", "dos", "Director of Studies", Role.Admin)
    private val officer = UserProfile("u2", "admissions", "Admissions Officer", Role.Admissions)

    private fun app(n: Int) = Application(
        id = "s1-2027-r$n", entryClass = EntryClass.S1,
        learner = Learner("LEARNER $n", "2013-01-01", "Ugandan", "LIN" + n.toString().padStart(11, '0'), null, "Anglican"),
        guardian = Guardian("Parent $n", "Mother", "+2567720" + n.toString().padStart(5, '0'), null, null, "Bushenyi", "Ishaka"),
        ple = PleResults("Ishaka Primary", "001234", "001234/" + n.toString().padStart(3, '0'), 2026, Ple.subjects.associateWith { "D1" }),
        status = ApplicationStatus.UnderReview, createdAt = "2026-11-01T08:00:00Z", updatedAt = "2026-11-01T08:00:00Z",
    )

    init {
        service.saveSettings(AdmissionSettings(oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, bankName = "Stanbic", accountNumber = "9030001", autoNotify = false), dos)
    }

    @Test fun `staff admitting at the same moment never get the same admission number`() = runBlocking<Unit> {
        (1..30).forEach { repo.save(app(it)) }
        val admitted = (1..30).map { n ->
            async(Dispatchers.Default) { service.decide("s1-2027-r$n", ApplicationStatus.Admitted, null, officer, notifyParent = false)!! }
        }.awaitAll()
        val numbers = admitted.map { it.admissionNumber!! }
        assertEquals(30, numbers.toSet().size, "repeated numbers: $numbers")
        assertEquals((1..30).map { "BGS/S1/2027/" + it.toString().padStart(3, '0') }.toSet(), numbers.toSet())
    }

    @Test fun `a released number is never given again, and the database refuses a repeated number`() = runBlocking<Unit> {
        (1..3).forEach { repo.save(app(it)) }
        service.decide("s1-2027-r1", ApplicationStatus.Admitted, null, officer, notifyParent = false)
        service.decide("s1-2027-r2", ApplicationStatus.Admitted, null, officer, notifyParent = false)
        // The first place is given up: she keeps BGS/S1/2027/001
        service.decide("s1-2027-r1", ApplicationStatus.Rejected, "Place released", officer, notifyParent = false)
        val third = service.decide("s1-2027-r3", ApplicationStatus.Admitted, null, officer, notifyParent = false)!!
        assertEquals("BGS/S1/2027/003", third.admissionNumber)
        // The database rule: a second application with an existing number cannot be saved
        repo.save(app(4))
        assertFailsWith<Exception> {
            transaction(db) { repo.save(repo.find("s1-2027-r4")!!.copy(admissionNumber = "BGS/S1/2027/002")) }
        }
    }

    @Test fun `one bank slip cannot confirm two places`() = runBlocking<Unit> {
        (1..2).forEach { repo.save(app(it)); service.decide("s1-2027-r$it", ApplicationStatus.Admitted, null, officer, notifyParent = false) }
        service.recordFee("s1-2027-r1", FeeReceiptRequest("STB-0042", 300_000, today.toString()), officer)
        val e = assertFailsWith<BadRequestException> {
            service.recordFee("s1-2027-r2", FeeReceiptRequest("stb 0042", 300_000, today.toString()), officer)
        }
        assertTrue("LEARNER 1" in e.message!!, e.message)
        // Recording the same slip again for the same learner is fine
        service.recordFee("s1-2027-r1", FeeReceiptRequest("STB-0042", 300_000, today.toString()), officer)
    }

    @Test fun `an SMS that was not delivered is sent again, at most three times`() = runBlocking<Unit> {
        repo.save(app(1))
        val failed = ParentNotice(NoticeChannel.Sms, NoticeKind.Admission, "+256772000001", "Bweranyangi Girls' S.S: admitted", ZonedDateTime.now().toInstant().toString(), "Office", delivered = false, error = "provider down")
        service.addNotices("s1-2027-r1", listOf(failed))
        var tries = 0
        var works = false
        val follow = FollowUpService(repo, service, notifier, db, { ZonedDateTime.now(FollowUpService.KAMPALA).withHour(10) }) { a, kind, text, by ->
            tries++
            ParentNotice(NoticeChannel.Sms, kind, a.guardian.phone, text, ZonedDateTime.now().toInstant().toString(), by, delivered = works)
        }
        assertEquals(0, follow.retryFailedSms())
        assertEquals(0, follow.retryFailedSms())
        assertEquals(0, follow.retryFailedSms())
        assertEquals(3, tries)
        // Three retries used: no fourth
        assertEquals(0, follow.retryFailedSms())
        assertEquals(3, tries)

        // Another failed SMS that goes through on the first retry, then nothing more
        repo.save(app(2))
        service.addNotices("s1-2027-r2", listOf(failed.copy(to = "+256772000002")))
        works = true
        assertEquals(1, follow.retryFailedSms())
        assertEquals(4, tries)
        assertEquals(0, follow.retryFailedSms())
        assertEquals(4, tries)
        assertEquals("Automatic retry", repo.find("s1-2027-r2")!!.notices.last().by)
    }

    @Test fun `no retries at night`() = runBlocking<Unit> {
        repo.save(app(1))
        service.addNotices("s1-2027-r1", listOf(ParentNotice(NoticeChannel.Sms, NoticeKind.Admission, "x", "t", ZonedDateTime.now().toInstant().toString(), delivered = false)))
        var tries = 0
        val follow = FollowUpService(repo, service, notifier, db, { ZonedDateTime.now(FollowUpService.KAMPALA).withHour(22) }) { _, _, _, _ -> tries++; null }
        assertEquals(0, follow.retryFailedSms())
        assertEquals(0, tries)
    }
}
