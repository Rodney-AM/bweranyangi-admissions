package ug.bweranyangi.server

import java.io.File
import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import ug.bweranyangi.server.admissions.AdmissionsService
import ug.bweranyangi.server.admissions.ApplicationRepository
import ug.bweranyangi.server.common.HealthWatch
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.shared.model.*

/** SMS delivery reports from Africa's Talking, and the watch on the nightly backups */
class DeliveryAndBackupTest {
    private val dir = Files.createTempDirectory("delivery").toFile()
    private val backups = File(dir, "backups").apply { mkdirs() }
    private val config = AppConfig(
        port = 0, publicUrl = "http://localhost", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null, backupDir = backups.path, dataKey = "a-test-key-of-enough-length",
    )
    private val db = DatabaseFactory.init(config)
    private val repo = ApplicationRepository(db)
    private val service = AdmissionsService(repo, config, db, ParentNotifier(SmsService(config), EmailService(config), simulate = true))

    private fun appWithSms(id: String, providerId: String) = Application(
        id = id, entryClass = EntryClass.S1,
        learner = Learner("LEARNER", "2013-01-01", "Ugandan", "LIN00000000001", null, "Anglican"),
        guardian = Guardian("Parent", "Mother", "+256772000001", null, null, "Bushenyi", "Ishaka"),
        ple = PleResults("Ishaka Primary", "001234", "001234/001", 2026, Ple.subjects.associateWith { "D1" }),
        notices = listOf(ParentNotice(NoticeChannel.Sms, NoticeKind.Received, "+256772000001", "Received", "2026-12-17T08:00:00Z", providerId = providerId)),
        createdAt = "2026-12-17T08:00:00Z", updatedAt = "2026-12-17T08:00:00Z",
    )

    @Test fun `the provider's message id is read from its answer`() {
        val body = """{"SMSMessageData":{"Message":"Sent to 1/1 Total Cost: UGX 30","Recipients":[{"statusCode":101,"number":"+256772000001","status":"Success","cost":"UGX 30.0000","messageId":"ATXid_1a2b3c"}]}}"""
        assertEquals("ATXid_1a2b3c", SmsService(config).messageId(body))
        assertNull(SmsService(config).messageId("""{"SMSMessageData":{"Recipients":[]}}"""))
    }

    @Test fun `a delivered report marks the SMS delivered`() {
        repo.save(appWithSms("s1-2027-d1", "ATXid_ok"))
        assertTrue(service.recordDelivery("ATXid_ok", "Success", null))
        val n = repo.find("s1-2027-d1")!!.notices.single()
        assertTrue(n.delivered)
        assertEquals("Delivered", n.deliveryStatus)
        assertNotNull(n.deliveredAt)
    }

    @Test fun `a failed report shows the reason in plain words, so the office sees it and it is tried again`() {
        repo.save(appWithSms("s1-2027-d2", "ATXid_off"))
        assertTrue(service.recordDelivery("ATXid_off", "AbsentSubscriber", null))
        val n = repo.find("s1-2027-d2")!!.notices.single()
        assertFalse(n.delivered)
        assertEquals("Failed", n.deliveryStatus)
        assertEquals("Not delivered: the phone was off or out of network coverage", n.error)

        repo.save(appWithSms("s1-2027-d3", "ATXid_credit"))
        service.recordDelivery("ATXid_credit", "Failed", "InsufficientCredit")
        assertEquals("Not delivered: the school's SMS account has no credit", repo.find("s1-2027-d3")!!.notices.single().error)
    }

    @Test fun `reports for messages still on their way, or for unknown messages, change nothing`() {
        repo.save(appWithSms("s1-2027-d4", "ATXid_wait"))
        assertFalse(service.recordDelivery("ATXid_wait", "Buffered", null))
        assertNull(repo.find("s1-2027-d4")!!.notices.single().deliveryStatus)
        assertFalse(service.recordDelivery("ATXid_nobody", "Success", null))
        assertFalse(service.recordDelivery("", "Success", null))
    }

    // ---------------------------------------------------------------- backups

    private val now = Instant.parse("2026-12-20T09:00:00Z")
    private fun watch() = HealthWatch(config, db, SmsService(config), EmailService(config), { emptyList() }, { now }, { 50_000L * 1024 * 1024 })
    private fun backupFile(name: String, hoursAgo: Long) = File(backups, name).apply { writeText("x"); setLastModified(now.toEpochMilli() - hoursAgo * 3_600_000) }
    private fun restoreCheck(text: String, daysAgo: Long) = File(backups, "restore-check.txt").apply { writeText(text); setLastModified(now.toEpochMilli() - daysAgo * 86_400_000) }

    @Test fun `fresh backups and a good test restore are reported on the health page`() {
        backupFile("bweras-2026-12-19.sql.gz", 7)
        restoreCheck("2026-12-16 OK bweras-2026-12-16.sql.gz applications=812 tables=9 skipped_statements=0", 4)
        val r = watch().report()
        assertEquals("ok", r.status)
        assertEquals("last backup 7 h ago; test restore OK on 2026-12-16 (812 applications)", r.backups)
    }

    @Test fun `no backup for a day and a half is a problem`() {
        backupFile("bweras-2026-12-17.sql.gz", 50)
        restoreCheck("2026-12-16 OK x applications=1 tables=9", 4)
        val r = watch().report()
        assertEquals("attention", r.status)
        assertTrue(r.problems.any { it.startsWith("No database backup for 2 days") }, r.problems.toString())
    }

    @Test fun `a failed or overdue test restore is a problem`() {
        backupFile("bweras-2026-12-19.sql.gz", 7)
        restoreCheck("2026-12-16 FAILED x the applications table did not come back", 4)
        assertTrue(watch().report().problems.any { it.startsWith("The weekly test restore of the backup failed") })
        restoreCheck("2026-12-06 OK x applications=1 tables=9", 14)
        assertTrue(watch().report().problems.any { it == "No test restore of the backup for 14 days" })
    }

    @Test fun `a server without the backup folder reports nothing about backups`() {
        val c = config.copy(backupDir = null)
        val r = HealthWatch(c, db, SmsService(c), EmailService(c), { emptyList() }, { now }, { 50_000L * 1024 * 1024 }).report()
        assertNull(r.backups)
        assertEquals("ok", r.status)
    }
}
