package ug.bweranyangi.server.admissions

import java.nio.file.Files
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.*

class FollowUpTest {
    private val dir = Files.createTempDirectory("followup").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "http://localhost", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null,
    )
    private val db = DatabaseFactory.init(config)
    private val repo = ApplicationRepository(db)
    // Simulated SMS and email, as in demo mode
    private val notifier = ParentNotifier(SmsService(config), EmailService(config), simulate = true)
    private val service = AdmissionsService(repo, config, db, notifier)
    private val today: LocalDate = LocalDate.now(FollowUpService.KAMPALA)
    private val follow = FollowUpService(repo, service, notifier, db, clock = { ZonedDateTime.now(FollowUpService.KAMPALA).withHour(10) })
    private val dos = UserProfile("u1", "dos", "Director of Studies", Role.Admin)
    private val officer = UserProfile("u2", "admissions", "Admissions Officer", Role.Admissions)

    private fun app(
        n: Int, cls: EntryClass = EntryClass.S1, status: ApplicationStatus = ApplicationStatus.Submitted, name: String = "LEARNER $n",
        dob: String = "2013-01-01", phone: String = "+2567720000" + n.toString().padStart(2, '0'), agg: Int = 10, index: String = "001234/0$n",
    ) = Application(
        id = "${cls.slug}-2027-t$n", entryClass = cls,
        learner = Learner(name, dob, "Ugandan", "LIN00000$n", null, "Anglican"),
        guardian = Guardian("Parent $n", "Mother", phone, null, if (n % 2 == 0) "parent$n@example.com" else null, "Bushenyi", "Ishaka"),
        ple = if (cls == EntryClass.S1) PleResults("Ishaka Primary", "001234", index, 2026, Ple.subjects.associateWith { "D1" }) else null,
        status = status, walkIn = if (cls == EntryClass.S1) null else WalkInDetails(previousSchool = "Mbarara High", aggregate = agg, enteredBy = "Office"),
        createdAt = "2026-11-0${n % 9 + 1}T08:00:00Z", updatedAt = "2026-11-01T08:00:00Z",
    ).let { if (cls == EntryClass.S1) it.copy(ple = it.ple!!.copy(grades = it.ple!!.grades.toMutableMap().also { g -> g[g.keys.first()] = if (agg > 10) "C3" else "D1" })) else it }

    private fun settings(f: (AdmissionSettings) -> AdmissionSettings) {
        service.saveSettings(f(AdmissionSettings(oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, bankName = "Stanbic", accountNumber = "9030001")), dos)
    }

    private fun admitWithFee(n: Int, due: LocalDate): Application {
        val a = repo.save(app(n, status = ApplicationStatus.Admitted).copy(admissionNumber = "BGS/S1/2027/00$n", commitmentFee = CommitmentFee(300_000, due.toString())))
        return a
    }

    @Test fun `fee reminders go a few days before the deadline and on the day, once each`() = runBlocking<Unit> {
        settings { it.copy(reminderDaysBefore = 3, remindOnDueDay = true) }
        admitWithFee(1, today.plusDays(2))
        admitWithFee(2, today)
        admitWithFee(3, today.plusDays(10))
        assertEquals(2, follow.sendFeeReminders(force = true))
        assertEquals(listOf("before"), repo.find("s1-2027-t1")!!.commitmentFee!!.reminders)
        assertEquals(listOf("due"), repo.find("s1-2027-t2")!!.commitmentFee!!.reminders)
        assertTrue(repo.find("s1-2027-t3")!!.commitmentFee!!.reminders.isEmpty())
        assertTrue(repo.find("s1-2027-t1")!!.notices.any { it.kind == NoticeKind.FeeReminder && it.message.contains("Reminder") })
        assertTrue(repo.find("s1-2027-t2")!!.notices.any { it.kind == NoticeKind.FeeReminder && it.message.contains("TODAY") })
        // Nothing twice
        assertEquals(0, follow.sendFeeReminders(force = true))
        // A paid place gets no reminder
        service.recordFee("s1-2027-t3", FeeReceiptRequest("R1", 300_000, today.toString()), officer)
        assertEquals(0, follow.sendFeeReminders(force = true))
    }

    @Test fun `a released place goes to the next on the waiting list, best results first`() = runBlocking<Unit> {
        settings { it.copy(places = mapOf("S.1" to 2)) }
        admitWithFee(1, today.minusDays(1))
        admitWithFee(2, today.plusDays(5))
        repo.save(app(3, status = ApplicationStatus.Waitlisted, agg = 20))
        repo.save(app(4, status = ApplicationStatus.Waitlisted, agg = 8))
        assertEquals(listOf("s1-2027-t4", "s1-2027-t3"), follow.waitingList(EntryClass.S1).order)
        assertEquals(0, follow.waitingList(EntryClass.S1).freePlaces)
        assertFailsWith<BadRequestException> { follow.offerNext(EntryClass.S1, officer) }

        val r = follow.release("s1-2027-t1", ReleaseRequest(ReleaseReason.FeeNotPaid, notifyParent = true, offerNext = true), officer)
        assertEquals(listOf("s1-2027-t4"), r.offered)
        val released = repo.find("s1-2027-t1")!!
        assertEquals(ApplicationStatus.Rejected, released.status)
        assertEquals(ReleaseReason.FeeNotPaid, released.released?.reason)
        assertEquals("BGS/S1/2027/001", released.admissionNumber)
        assertNull(released.house)
        assertTrue(released.notices.any { it.kind == NoticeKind.PlaceReleased })
        val offered = repo.find("s1-2027-t4")!!
        assertEquals(ApplicationStatus.Admitted, offered.status)
        assertNotNull(offered.admissionNumber)
        assertTrue(offered.admissionNumber != released.admissionNumber)
        assertEquals(0, follow.waitingList(EntryClass.S1).freePlaces)
        // A confirmed place cannot be released
        service.recordFee("s1-2027-t2", FeeReceiptRequest("R2", 300_000, today.toString()), officer)
        assertFailsWith<BadRequestException> { follow.release("s1-2027-t2", ReleaseRequest(), officer) }
    }

    @Test fun `overdue places are released together by the Director of Studies only`() = runBlocking<Unit> {
        settings { it }
        admitWithFee(1, today.minusDays(2))
        admitWithFee(2, today.minusDays(1))
        admitWithFee(3, today.plusDays(3))
        assertFailsWith<ForbiddenException> { follow.releaseOverdue(EntryClass.S1, ReleaseOverdueRequest(), officer) }
        val r = follow.releaseOverdue(EntryClass.S1, ReleaseOverdueRequest(notifyParent = false), dos)
        assertEquals(setOf("s1-2027-t1", "s1-2027-t2"), r.released.toSet())
        assertEquals(ApplicationStatus.Admitted, repo.find("s1-2027-t3")!!.status)
    }

    @Test fun `possible duplicates are flagged for staff`() {
        repo.save(app(1, name = "NAMARA Grace", dob = "2013-05-05"))
        repo.save(app(2, name = "Grace Namara", dob = "2013-05-05"))
        repo.save(app(3, cls = EntryClass.S2, name = "Other Girl", dob = "2012-01-01", phone = "+256772000001"))
        repo.save(app(4, name = "Someone Else", dob = "2013-07-07"))
        val d = follow.duplicates(EntryClass.S1)
        assertEquals("Same name and date of birth", d["s1-2027-t2"]!!.single().reason)
        assertEquals("s1-2027-t1", d["s1-2027-t2"]!!.single().otherId)
        assertNull(d["s1-2027-t4"])
        // Same parent phone and date of birth would match; here the birth dates differ
        assertTrue(d["s1-2027-t1"]!!.none { it.otherId == "s1-2027-t3" })
    }

    @Test fun `interviews are set, told to the parent and recorded`() = runBlocking<Unit> {
        settings { it }
        repo.save(app(1, cls = EntryClass.S3))
        assertFailsWith<BadRequestException> { follow.scheduleInterview("s3-2027-t1", InterviewRequest(date = today.minusDays(1).toString(), time = "9:00 am", place = "Office"), officer) }
        val a = follow.scheduleInterview("s3-2027-t1", InterviewRequest(InterviewKind.Both, today.plusDays(4).toString(), "9:00 am", "Admissions Office", "Bring the report card."), officer)
        assertEquals(ApplicationStatus.UnderReview, a.status)
        assertTrue(a.notices.any { it.kind == NoticeKind.Interview && it.message.contains("interview and placement test") })
        assertEquals(1, service.stats(ug.bweranyangi.shared.api.ApplicantGroup.SeniorThree).interviewsPending)
        val done = follow.recordInterview("s3-2027-t1", InterviewResultRequest(InterviewOutcome.Passed, "72%", "Good"), officer)
        assertEquals(InterviewOutcome.Passed, done.interview?.outcome)
        assertEquals(0, service.stats(ug.bweranyangi.shared.api.ApplicantGroup.SeniorThree).interviewsPending)
    }

    @Test fun `the fee confirms the place, the parent gets the reporting date, and arrivals are ticked`() = runBlocking<Unit> {
        settings { it.copy(reportingDates = mapOf("S.1" to "2027-02-08"), notifyOnFee = true) }
        admitWithFee(1, today.plusDays(5))
        assertFailsWith<BadRequestException> { follow.markReported("s1-2027-t1", true, officer) }
        val paid = service.recordFee("s1-2027-t1", FeeReceiptRequest("R1", 300_000, today.toString()), officer)!!
        val told = follow.afterFeeRecorded(paid, officer)
        // The parent is told to come to the school, with the bank receipt, to collect the admission letter
        assertTrue(told.notices.any { it.kind == NoticeKind.Confirmed && it.message.contains("CONFIRMED") && it.message.contains("collect the admission letter") })
        // ...and the email gives the reporting date
        val rep = service.settings().reportingFor(told.entryClass)
        assertTrue(ug.bweranyangi.shared.model.FollowUpMessages.confirmedEmail(told, rep, "t", service.settings()).text.contains("8 February 2027"))
        // Recording again does not text again
        assertEquals(told.notices.size, follow.afterFeeRecorded(told, officer).notices.size)
        val r = follow.markReported("s1-2027-t1", true, officer)
        assertTrue(r.reported)
        assertEquals(1, service.stats(ug.bweranyangi.shared.api.ApplicantGroup.SeniorOne).reported)
        assertNull(follow.markReported("s1-2027-t1", false, officer).reportedAt)
    }

    @Test fun `a message to a group is counted, priced and sent by the Director of Studies only`() = runBlocking<Unit> {
        settings { it.copy(smsCostUgx = 30) }
        repo.save(app(1, status = ApplicationStatus.Waitlisted))
        repo.save(app(2, status = ApplicationStatus.Waitlisted))
        repo.save(app(3))
        val req = GroupMessageRequest("S.1", GroupAudience.Waitlisted, "Bweranyangi: Dear parent of {name}, interviews are on Monday. Ref {ref}")
        val p = follow.previewGroup(req)
        assertEquals(2, p.recipients)
        assertEquals(1, p.withEmail)
        assertEquals(60, p.estimatedCostUgx)
        assertTrue(p.example.contains("LEARNER 1") && p.example.contains("s1-2027-t1"))
        assertFailsWith<ForbiddenException> { follow.sendGroup(req.copy(preview = false), officer) }
        val log = follow.sendGroup(req.copy(preview = false), dos)
        assertEquals(2, log.recipients)
        assertEquals(2, log.smsSent)
        assertEquals(1, log.emailsSent)
        assertEquals(1, follow.groupLog().size)
        assertTrue(repo.find("s1-2027-t2")!!.notices.any { it.kind == NoticeKind.Group && it.message.contains("LEARNER 2") })
        assertTrue(repo.find("s1-2027-t3")!!.notices.none { it.kind == NoticeKind.Group })
    }

    @Test fun `a walk-in parent without an ID can be entered, and the office records the ID later`() = runBlocking<Unit> {
        val req = ug.bweranyangi.shared.model.WalkInRequest(
            entryClass = EntryClass.S1, fullName = "Ainembabazi Joan", dateOfBirth = "2014-03-02",
            guardianName = "Tumwine Godfrey", phone = "0772123456", district = "Bushenyi", previousSchool = "Kizinda P/S",
            admitNow = false, notifyParent = false,
        )
        assertFailsWith<Exception> { service.addWalkIn(req, officer) }               // no NIN, no passport, not ticked
        val walkIn = service.addWalkIn(req.copy(guardianIdToFollow = true), officer)
        assertTrue(walkIn.guardian.idPending)
        assertEquals("ID to follow", walkIn.guardian.idText)

        assertFailsWith<Exception> { service.setParentId(walkIn.id, "CM12", "", officer) } // a wrong NIN is refused
        val done = service.setParentId(walkIn.id, "cm85 0123 45ab cd", "", officer)!!
        assertEquals("CM85012345ABCD", done.guardian.nin)
        assertFalse(done.guardian.idPending)
        assertEquals("NIN CM85012345ABCD", repo.find(walkIn.id)!!.guardian.idText)
    }

    @Test fun `the admissions report counts every class`() {
        admitWithFee(1, today)
        repo.save(app(2, status = ApplicationStatus.Waitlisted))
        repo.save(app(3, cls = EntryClass.S5, status = ApplicationStatus.Submitted).copy(walkIn = WalkInDetails(previousSchool = "mbarara high", division = "1", enteredBy = "Office")))
        val r = follow.report()
        assertEquals(3, r.total.applied)
        assertEquals(1, r.classes.first { it.classLabel == "S.1" }.admitted)
        assertEquals(1, r.classes.first { it.classLabel == "S.1" }.waitlisted)
        assertEquals(3, r.districts.single().count)
        assertTrue(r.schools.any { it.label == "Mbarara High" })
        assertTrue(r.grades.first { it.classLabel == "S.1" }.rows.any { it.label == "Division 1" })
        assertTrue(ReportExport.pdf(r, "Tester").size > 1000)
        assertTrue(ReportExport.xlsx(r, "Tester").size > 1000)
    }

    @Test fun `a second application with the same index number is refused, or returned to the same parent`() {
        val first = DemoData.applications.first { it.entryClass == EntryClass.S1 && it.ple != null }.copy(id = "s1-2027-first", status = ApplicationStatus.Submitted)
        repo.save(first)
        val pdf = UploadedFile("slip.pdf", "application/pdf", "%PDF-1.4 test".toByteArray())
        // Another parent, another LIN, the same PLE index number and year
        val other = first.copy(id = "s1-2027-second", learner = first.learner.copy(lin = "U12FO221A12999"), guardian = first.guardian.copy(phone = "+256701999999"))
        val (refused, errors) = service.submit(other, pdf)
        assertNull(refused)
        assertTrue(errors.errors["ple.indexNumber"].orEmpty().contains("index number"), errors.errors.toString())
        // The same parent pressing Submit again gets the first application back
        val (same, ok) = service.submit(other.copy(guardian = first.guardian), pdf)
        assertTrue(ok.errors.isEmpty(), ok.errors.toString())
        assertEquals(first.id, same?.id)
    }
}
