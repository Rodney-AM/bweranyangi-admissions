package ug.bweranyangi.server

import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import ug.bweranyangi.server.common.HealthWatch
import ug.bweranyangi.server.common.SmsCredit
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.SmsService

/** The Director of Studies is told before the Africa's Talking credit runs out */
class SmsCreditTest {
    private val dir = Files.createTempDirectory("credit").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "http://localhost", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null, dataKey = "a-test-key-of-enough-length",
    )
    private val db = DatabaseFactory.init(config)
    private var now = Instant.parse("2027-02-01T07:00:00Z")

    private class FakeSms(config: AppConfig, var left: Double) : SmsService(config) {
        val sent = mutableListOf<String>()
        val to = mutableListOf<String>()
        var asked = 0
        override val enabled = true
        override suspend fun balance(): Balance { asked++; return Balance("UGX", left) }
        override suspend fun send(to: String, text: String, retry: Boolean): Result { sent += text; this.to += to; return Result(true, null) }
    }

    @Test fun `low credit warns the Director once a day, shows on the dashboard, and clears after a top-up`() = runBlocking<Unit> {
        val sms = FakeSms(config, 150_000.0)
        val watch = HealthWatch(config, db, sms, EmailService(config), { listOf("+256772000001") }, { now }, { 50_000L * 1024 * 1024 }, { 30_000 })
        watch.check()
        assertTrue(watch.sent.isEmpty())
        assertNull(SmsCredit.low)
        assertEquals("UGX 150,000", watch.report().smsCredit?.substringBefore(" (checked"))

        sms.left = 21_400.0
        now = now.plusSeconds(7 * 3600)                                     // read again after 6 hours
        watch.check()
        assertEquals(1, watch.sent.size)
        assertTrue("SMS credit is low: UGX 21,400" in watch.sent[0], watch.sent[0])
        assertTrue(sms.sent.single().contains("credit is low"))             // the Director's phone
        assertTrue(SmsCredit.low!!.startsWith("UGX 21,400"))
        assertTrue(watch.report().problems.any { "SMS credit is low" in it })

        now = now.plusSeconds(7 * 3600)
        watch.check()
        assertEquals(1, watch.sent.size)                                    // not again the same day

        sms.left = 300_000.0
        now = now.plusSeconds(7 * 3600)
        watch.check()
        assertTrue(watch.sent.last().startsWith("Bweranyangi admissions") && "topped up" in watch.sent.last(), watch.sent.last())
        assertNull(SmsCredit.low)
    }

    @Test fun `the credit is read at most every six hours, and 0 switches the warning off`() = runBlocking<Unit> {
        val sms = FakeSms(config, 1_000.0)
        val watch = HealthWatch(config, db, sms, EmailService(config), { emptyList() }, { now }, { 50_000L * 1024 * 1024 }, { 0 })
        watch.check(); watch.check()
        assertEquals(1, sms.asked)
        assertTrue(watch.sent.isEmpty())
    }

    @Test fun `the warning goes to whoever tops up the credit, not the Director, when they are named`() = runBlocking<Unit> {
        val sms = FakeSms(config, 5_000.0)
        val watch = HealthWatch(
            config, db, sms, EmailService(config), { listOf("+256772000001") }, { now }, { 50_000L * 1024 * 1024 }, { 30_000 },
            { "+256701999888" to "" },
        )
        watch.check()
        assertEquals(1, sms.sent.size)
        assertEquals(listOf("+256701999888"), sms.to)
    }

    @Test fun `the balance answer from Africa's Talking is read`() {
        val s = SmsService(config)
        assertEquals(SmsService.Balance("UGX", 145320.0), s.parseBalance("""{"UserData":{"balance":"UGX 145320.0000"}}"""))
        assertNull(s.parseBalance("""{"UserData":{}}"""))
    }
}
