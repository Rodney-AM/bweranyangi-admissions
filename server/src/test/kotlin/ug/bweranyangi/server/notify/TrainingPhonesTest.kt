package ug.bweranyangi.server.notify

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.shared.model.*

/** Training: real SMS and emails reach only the participants who joined; every message shows on their phone's page */
class TrainingPhonesTest {
    private val dir = Files.createTempDirectory("training").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "http://localhost:8081", databaseUrl = "jdbc:h2:mem:x", databaseUser = "sa", databasePassword = "",
        dataDir = dir.absolutePath, staffToken = null, demoSetting = true, smsUsername = null, smsApiKey = null, smsSenderId = null,
    )

    /** Pretends the SMS and mail accounts are set up, and remembers where each real message went */
    private class FakeSms(config: AppConfig) : SmsService(config) {
        val sent = mutableListOf<String>()
        override val enabled = true
        override suspend fun send(to: String, text: String, retry: Boolean): Result { sent += to; return Result(true, null, "m${sent.size}") }
    }
    private class FakeEmail(config: AppConfig) : EmailService(config) {
        val sent = mutableListOf<String>()
        override val enabled = true
        override suspend fun send(to: String, subject: String, body: String, html: String?, images: Map<String, ByteArray>): SmsService.Result { sent += to; return SmsService.Result(true, null) }
    }

    private fun app(id: String, phone: String, email: String?) = Application(
        id = id, entryClass = EntryClass.S1,
        learner = Learner("KYOMUHENDO ALICE", "2014-02-02", "Ugandan", "U12FO221A12841", null, "Anglican"),
        guardian = Guardian("Tumwine Godfrey", "Father", phone, null, email, "Bushenyi", "Ishaka", "CM85012345ABCD"),
        ple = PleResults("Ishaka Primary", "001234", "001234/001", 2026, Ple.subjects.associateWith { "D1" }),
        createdAt = "2026-11-01T08:00:00Z", updatedAt = "2026-11-01T08:00:00Z",
    )

    @Test fun `only participants get real messages, sample applicants stay on the demo phone`() = runBlocking<Unit> {
        DemoOutbox.clear()
        val roster = TrainingRoster(dir.absolutePath)
        val sms = FakeSms(config)
        val mail = FakeEmail(config)
        val n = ParentNotifier(sms, mail, simulate = true, roster = roster)
        assertTrue(roster.join("Rodney", "0772 111 222", "Rodney@Example.com").isSuccess)

        val mine = n.applicationReceived(app("s1-a", "+256772111222", "rodney@example.com"), "http://x/track")
        val sample = n.applicationReceived(app("demo-s1-1", "+256772300111", "parent@example.com"), "http://x/track")

        assertEquals(listOf("+256772111222"), sms.sent)                         // the sample parent's number got no real SMS
        assertEquals(listOf("rodney@example.com"), mail.sent)
        assertTrue(mine.all { !it.simulated && it.delivered })
        assertTrue(sample.all { it.simulated })
        // Both show on the demo phone; the participant's are marked as really sent, for their phone's page
        val out = DemoOutbox.list()
        assertTrue(out.filter { it.to == "+256772111222" || it.to == "rodney@example.com" }.all { it.real })
        assertTrue(out.filter { it.to == "+256772300111" }.none { it.real })

        // Sending again (a corrected number, an automatic retry) obeys the same list
        n.smsAgain(app("demo-s1-1", "+256772300111", null), NoticeKind.Received, "again", "Officer")
        assertEquals(1, sms.sent.size)
        n.smsAgain(app("s1-a", "+256772111222", null), NoticeKind.Received, "again", "Officer")
        assertEquals(2, sms.sent.size)
    }

    @Test fun `without SMS or mail accounts everything is shown on the phones' pages only`() = runBlocking<Unit> {
        DemoOutbox.clear()
        val roster = TrainingRoster(dir.absolutePath)
        roster.join("Joan", "0701 333 444", null)
        val n = ParentNotifier(SmsService(config), EmailService(config), simulate = true, roster = roster)
        val r = n.applicationReceived(app("s1-b", "+256701333444", null), "http://x/track")
        assertTrue(r.single().simulated)
        assertEquals("+256701333444", DemoOutbox.list().single().to)
    }

    @Test fun `the live site ignores the list and sends to every parent`() = runBlocking<Unit> {
        val sms = FakeSms(config)
        val n = ParentNotifier(sms, FakeEmail(config), simulate = false, roster = null)
        n.applicationReceived(app("s1-c", "+256772300111", null), "http://x/track")
        assertEquals(listOf("+256772300111"), sms.sent)
    }

    @Test fun `joining checks the details, keeps one entry per phone and survives a restart`() {
        val roster = TrainingRoster(dir.absolutePath)
        assertFalse(roster.join("", "0772111222", null).isSuccess)
        assertFalse(roster.join("Ann", "12345", null).isSuccess)
        assertFalse(roster.join("Ann", "0772111222", "not-an-email").isSuccess)
        val a = roster.join("Ann", "0772111222", null).getOrThrow()
        val b = roster.join("Ann K", "+256772111222", "ann@example.com").getOrThrow()
        assertEquals(a.id, b.id)
        assertEquals(1, roster.list().size)
        assertTrue(roster.allowsPhone("0772 111 222"))
        assertTrue(roster.allowsEmail("ANN@example.com"))
        val again = TrainingRoster(dir.absolutePath)
        assertNotNull(again.find(a.id))
        again.remove(a.id)
        assertFalse(TrainingRoster(dir.absolutePath).allowsPhone("0772111222"))
    }
}
