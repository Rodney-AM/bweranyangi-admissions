package ug.bweranyangi.server.admissions

import ug.bweranyangi.server.common.BadRequestException
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.*

/** Correcting the parent's contact details, reporting day reminders, the clean-out of old applications and the report */
class ContactsRemindersCleanupTest {
    private val dir = Files.createTempDirectory("contacts").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "https://bweranyangigirls.sc.ug", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null,
    )
    private val db = DatabaseFactory.init(config)
    private val repo = ApplicationRepository(db)
    private val notifier = ParentNotifier(SmsService(config), EmailService(config), simulate = true)
    private val service = AdmissionsService(repo, config, db, notifier)
    private val today: LocalDate = LocalDate.now(FollowUpService.KAMPALA)
    private val follow = FollowUpService(repo, service, notifier, db, clock = { ZonedDateTime.of(today, LocalTime.of(10, 0), FollowUpService.KAMPALA) })
    private val dos = UserProfile("u1", "dos", "Director of Studies", Role.Admin)
    private val officer = UserProfile("u2", "admissions", "Admissions Officer", Role.Admissions)

    private fun app(n: Int, cls: EntryClass = EntryClass.S1, idToFollow: Boolean = false, updated: String = "2026-11-01T08:00:00Z") = Application(
        id = "${cls.name.lowercase()}-2027-c$n", entryClass = cls,
        learner = Learner("KYOMUHENDO ALICE $n", "2014-02-02", "Ugandan", "U12FO221A1284$n", null, "Anglican"),
        guardian = Guardian("Tumwine Godfrey", "Father", "+25677200010$n", null, null, "Bushenyi", "Ishaka", if (idToFollow) null else "CM85012345ABCD", idToFollow = idToFollow),
        ple = if (cls == EntryClass.S1) PleResults("Ishaka Primary", "001234", "001234/00$n", 2026, Ple.subjects.associateWith { "D1" }) else null,
        uce = if (cls == EntryClass.S5) UceResults("Kitabi Seminary", "U0012", "U0012/00$n", 2026) else null,
        createdAt = "2026-11-01T08:00:00Z", updatedAt = updated,
    )

    private suspend fun confirmed(n: Int, idToFollow: Boolean = false): Application {
        repo.save(app(n, idToFollow = idToFollow))
        val a = service.decide("s1-2027-c$n", ApplicationStatus.Admitted, null, dos, notifyParent = false)!!
        return service.recordFee(a.id, FeeReceiptRequest("SLIP-$n", 500_000, today.toString()), officer)!!
    }

    // ---------------------------------------------------------------- contact details

    @Test fun `the office corrects the phone, and the change is in the history`() = runBlocking<Unit> {
        repo.save(app(1))
        val u = service.updateContact("s1-2027-c1", ContactRequest(phone = "0782 555 123", altPhone = "", email = " parent@example.com "), officer)!!
        assertEquals("+256782555123", u.guardian.phone)
        assertEquals("parent@example.com", u.guardian.email)
        val history = ChangeHistory.list(db, "s1-2027-c1")
        assertTrue(history.first().changes.any { it.label.contains("phone", ignoreCase = true) }, history.first().toString())

        assertFailsWith<BadRequestException> { service.updateContact("s1-2027-c1", ContactRequest(phone = "12345"), officer) }
        assertFailsWith<BadRequestException> { service.updateContact("s1-2027-c1", ContactRequest(phone = "0782555123", altPhone = "0782555123"), officer) }
        assertFailsWith<BadRequestException> { service.updateContact("s1-2027-c1", ContactRequest(phone = "0782555123", email = "not-an-email"), officer) }
        assertFailsWith<BadRequestException> { service.updateContact("s1-2027-c1", ContactRequest(phone = "+256782555123", email = "parent@example.com"), officer) } // nothing changed
        assertFailsWith<BadRequestException> { service.updateContact("s1-2027-c1", ContactRequest(phone = "0772000000", resendLastSms = true), officer) } // no SMS yet
        assertEquals("+256782555123", repo.find("s1-2027-c1")!!.guardian.phone)                                                         // refused: nothing saved
        assertNull(service.updateContact("nobody", ContactRequest(phone = "0772000000"), officer))
    }

    @Test fun `the last SMS is sent again, word for word, to the corrected number`() = runBlocking<Unit> {
        repo.save(app(2))
        service.decide("s1-2027-c2", ApplicationStatus.Admitted, null, dos, notifyParent = true)
        val before = repo.find("s1-2027-c2")!!
        val lastSms = before.notices.last { it.channel == NoticeChannel.Sms }
        val u = service.updateContact("s1-2027-c2", ContactRequest(phone = "0701234567", resendLastSms = true), officer)!!
        val again = u.notices.last()
        assertEquals("+256701234567", again.to)
        assertEquals(lastSms.message, again.message)
        assertEquals(lastSms.kind, again.kind)
        assertEquals(officer.fullName, again.by)
    }

    @Test fun `the same bank slip recorded for two girls at the same moment is accepted only once`() = runBlocking<Unit> {
        repeat(10) { round ->
            val a = "s1-2027-c${100 + round * 2}"; val b = "s1-2027-c${101 + round * 2}"
            repo.save(app(100 + round * 2)); repo.save(app(101 + round * 2))
            service.decide(a, ApplicationStatus.Admitted, null, dos, notifyParent = false)
            service.decide(b, ApplicationStatus.Admitted, null, dos, notifyParent = false)
            val slip = FeeReceiptRequest("SAME-$round", 500_000, today.toString())
            val start = java.util.concurrent.CountDownLatch(1)
            val results = listOf(a, b).map { id ->
                java.util.concurrent.CompletableFuture.supplyAsync {
                    start.await()
                    runCatching { service.recordFee(id, slip, officer) }.isSuccess
                }
            }
            start.countDown()
            assertEquals(1, results.count { it.get() }, "round $round: exactly one of the two is accepted")
        }
    }

    // ---------------------------------------------------------------- reporting day reminders

    @Test fun `parents are reminded 7 and 2 days before reporting day, once each`() = runBlocking<Unit> {
        confirmed(3)
        confirmed(4, idToFollow = true)
        repo.save(app(5))                                                                       // not admitted: no reminder
        val s = service.settings()
        service.saveSettings(s.copy(reportingDates = mapOf(EntryClass.S1.label to today.plusDays(6).toString()), reportingTime = "8:00 am to 5:00 pm"), dos)

        assertEquals(2, follow.sendReportingReminders(force = true))
        val a3 = repo.find("s1-2027-c3")!!
        val sms = a3.notices.last { it.kind == NoticeKind.ReportingReminder && it.channel == NoticeChannel.Sms }.message
        assertTrue(sms.length <= 160, sms)
        assertTrue(sms.contains("Reminder") && sms.contains("S.1"), sms)
        val idSms = repo.find("s1-2027-c4")!!.notices.last { it.kind == NoticeKind.ReportingReminder && it.channel == NoticeChannel.Sms }.message
        assertTrue(idSms.contains("ID"), idSms)                                                   // the parent with "ID to follow" is asked for it
        assertEquals(0, follow.sendReportingReminders(force = true))                             // once only

        // She reports early: no more reminders for her; the date moves to 2 days away: the 2-day reminder for the other
        follow.markReported("s1-2027-c3", true, officer)
        service.saveSettings(service.settings().copy(reportingDates = mapOf(EntryClass.S1.label to today.plusDays(2).toString())), dos)
        assertEquals(1, follow.sendReportingReminders(force = true))
        assertEquals(1, repo.find("s1-2027-c3")!!.notices.count { it.kind == NoticeKind.ReportingReminder && it.channel == NoticeChannel.Sms })

        // Switched off: nothing is sent
        service.saveSettings(service.settings().copy(reportingReminders = false, reportingDates = mapOf(EntryClass.S1.label to today.plusDays(1).toString())), dos)
        assertEquals(0, follow.sendReportingReminders(force = true))
    }

    @Test fun `the reminder email lists the girl's own things to bring`() {
        val a = app(6, idToFollow = true)
        val s = AdmissionSettings(
            requirements = RequirementsList(listOf(RequirementItem("Mattress", "1"), RequirementItem("Graph book", "2", forWhom = RequirementFor.ALevel))),
        )
        val r = s.reportingFor(EntryClass.S1).copy(date = "2027-02-07")
        val list = FollowUpMessages.reportingChecklist(a, r)
        assertEquals("The admission letter", list.first())
        assertTrue(list.any { it.contains("National ID") })
        val text = FollowUpMessages.reportingReminderEmail(a, r, s).text
        assertTrue(text.contains("Mattress"), text)
        assertFalse(text.contains("Graph book"), text)                                            // A-level only
    }

    // ---------------------------------------------------------------- clean-out

    @Test fun `old applications that did not end in a place are deleted with their files and history`() = runBlocking<Unit> {
        repo.save(app(7, updated = "2025-01-10T08:00:00Z").copy(status = ApplicationStatus.Rejected))
        repo.save(app(8, updated = "2025-01-10T08:00:00Z").copy(status = ApplicationStatus.Admitted, admissionNumber = "BGS/S1/2027/008"))
        repo.save(app(9).copy(status = ApplicationStatus.Rejected))                                // recent: kept
        repo.save(app(10, updated = "2025-02-10T08:00:00Z").copy(status = ApplicationStatus.Waitlisted))
        val files = File(dir, "uploads/s1-2027-c7").apply { mkdirs() }
        File(files, "slip.pdf").writeText("x")

        val info = follow.cleanupInfo()
        assertEquals(12, info.months)
        assertEquals(2, info.due)
        assertEquals(listOf(CountRow(EntryClass.S1.label, 2)), info.dueByClass)

        assertEquals(2, follow.cleanOut("Automatic clean-out"))
        assertNull(repo.find("s1-2027-c7"))
        assertNull(repo.find("s1-2027-c10"))
        assertNotNull(repo.find("s1-2027-c8"))                                                    // admitted: never deleted
        assertNotNull(repo.find("s1-2027-c9"))
        assertFalse(files.exists())
        assertTrue(ChangeHistory.list(db, "s1-2027-c7").isEmpty())
        val after = follow.cleanupInfo()
        assertEquals(0, after.due)
        assertEquals(2, after.lastDeleted)
        assertNotNull(after.lastRunAt)

        // At most once a day automatically; 0 months switches it off
        repo.save(app(11, updated = "2025-01-10T08:00:00Z").copy(status = ApplicationStatus.Rejected))
        assertEquals(0, follow.cleanOut("Automatic clean-out"))
        service.saveSettings(service.settings().copy(deleteUnsuccessfulAfterMonths = 0), dos)
        assertEquals(0, follow.cleanOut(dos.fullName, force = true))
        assertNotNull(repo.find("s1-2027-c11"))
    }

    // ---------------------------------------------------------------- report

    @Test fun `the report shows feeder schools by level and places not taken up`() = runBlocking<Unit> {
        confirmed(12)
        repo.save(app(13))
        service.decide("s1-2027-c13", ApplicationStatus.Admitted, null, dos, notifyParent = false)
        follow.release("s1-2027-c13", ReleaseRequest(ReleaseReason.FeeNotPaid, notifyParent = false), dos)
        repo.save(app(14, EntryClass.S5))
        val r = follow.report()
        assertEquals("Ishaka Primary", r.primarySchools.first().label)
        assertEquals(2, r.primarySchools.first().count)
        assertEquals(1, r.primarySchools.first().confirmed)
        assertEquals("Kitabi Seminary", r.oLevelSchools.first().label)
        val s1 = r.notTakenUp.first { it.classLabel == EntryClass.S1.label }
        assertEquals(2, s1.offered)
        assertEquals(1, s1.confirmed)
        assertEquals(1, s1.feeNotPaid)
        assertEquals("All classes", r.notTakenUp.last().classLabel)
        assertTrue(ReportExport.tables(r).any { it.title == "Places not taken up" })
        assertTrue(ReportExport.pdf(r, "test").isNotEmpty())
    }

    @Test fun `only the Director of Studies can change settings for the clean-out`() {
        assertFailsWith<ForbiddenException> { service.saveSettings(service.settings().copy(deleteUnsuccessfulAfterMonths = 1), officer) }
    }
}
