package ug.bweranyangi.server

import java.nio.file.Files
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import ug.bweranyangi.server.admissions.AdmissionsService
import ug.bweranyangi.server.admissions.ApplicationRepository
import ug.bweranyangi.server.admissions.ChangeHistory
import ug.bweranyangi.server.auth.AuthService
import ug.bweranyangi.server.auth.Totp
import ug.bweranyangi.server.common.ErrorCounter
import ug.bweranyangi.server.common.HealthWatch
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.server.auth.AuthException
import ug.bweranyangi.shared.account.CreateUserRequest
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.*

/** Alerts, two-step sign-in for the Director of Studies, and the change history */
class OversightTest {
    private val dir = Files.createTempDirectory("oversight").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "http://localhost", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null, dataKey = "a-test-key-of-enough-length",
    )
    private val db = DatabaseFactory.init(config)

    // ---------------------------------------------------------------- two-step sign-in

    @Test fun `authenticator codes match the standard (RFC 6238)`() {
        val secret = Totp.base32("12345678901234567890".toByteArray())
        assertEquals("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", secret)
        assertEquals("287082", Totp.code(secret, 59L / 30))
        assertEquals("081804", Totp.code(secret, 1111111109L / 30))
        assertTrue(Totp.matches(secret, "287 082", nowMillis = 59_000))
        assertTrue(!Totp.matches(secret, "287083", nowMillis = 59_000))
        assertTrue(Totp.qr(Totp.uri(secret, "dos")).size > 20)
    }

    @Test fun `the Director of Studies needs the authenticator code but other staff do not`() {
        val auth = AuthService(db, twoStepFor = { it.role == Role.Admin })
        auth.create(CreateUserRequest("headdos", "Director of Studies", Role.Admin), "Bwera#2027!")
        auth.create(CreateUserRequest("officer", "Admissions Officer", Role.Admissions), "Bwera#2027!")

        // Other staff: signed in after the password, as before
        assertTrue(auth.login("officer", "Bwera#2027!").token.isNotEmpty())

        // First sign-in: no token yet, set up the app from the QR code
        val first = auth.login("headdos", "Bwera#2027!")
        assertEquals("", first.token)
        val step = assertNotNull(first.twoStep)
        assertTrue(step.setup && step.qr.isNotEmpty())
        val secret = step.secret!!.replace(" ", "")
        assertFailsWith<AuthException> { auth.loginCode(step.id, "000000") }
        val done = auth.loginCode(step.id, Totp.code(secret, System.currentTimeMillis() / 30_000))
        assertTrue(done.token.isNotEmpty())
        assertEquals(10, done.recoveryCodes.size)
        assertNotNull(auth.userForToken(done.token))

        // Next sign-ins: the code from the app
        val next = auth.login("headdos", "Bwera#2027!")
        assertEquals(false, next.twoStep!!.setup)
        assertNull(next.twoStep!!.secret)
        assertTrue(auth.loginCode(next.twoStep!!.id, Totp.code(secret, System.currentTimeMillis() / 30_000)).token.isNotEmpty())

        // A recovery code works once
        val lost = auth.login("headdos", "Bwera#2027!")
        assertTrue(auth.loginCode(lost.twoStep!!.id, done.recoveryCodes[3].lowercase()).token.isNotEmpty())
        val again = auth.login("headdos", "Bwera#2027!")
        assertFailsWith<AuthException> { auth.loginCode(again.twoStep!!.id, done.recoveryCodes[3]) }

        // Lost phone and codes: the server operator clears it, and it is set up again
        auth.loginCode(again.twoStep!!.id, Totp.code(secret, System.currentTimeMillis() / 30_000))
        assertTrue(auth.resetTwoStep("headdos"))
        val fresh = auth.login("headdos", "Bwera#2027!")
        assertTrue(fresh.twoStep!!.setup)
        val secret2 = fresh.twoStep!!.secret!!.replace(" ", "")
        auth.loginCode(fresh.twoStep!!.id, Totp.code(secret2, System.currentTimeMillis() / 30_000))

        // Guessing codes: the attempt ends after a few tries, then the account is locked like for wrong passwords
        val guess = auth.login("headdos", "Bwera#2027!")
        val wrong = (0 until 5).map { n -> runCatching { auth.loginCode(guess.twoStep!!.id, "12345$n") }.exceptionOrNull()?.message.orEmpty() }
        assertTrue("password again" in wrong.last(), wrong.toString())
        // A second round reaches the lock-out (8 failures): even the right password and code are refused for 15 minutes
        val round2 = auth.login("headdos", "Bwera#2027!")
        val locked = assertFailsWith<AuthException> {
            repeat(5) { n -> runCatching { auth.loginCode(round2.twoStep!!.id, "99999$n") }.exceptionOrNull()?.let { if ("Wait 15 minutes" in it.message.orEmpty()) throw it } }
        }
        assertTrue("Wait 15 minutes" in locked.message!!, locked.message)
        assertFailsWith<AuthException> { auth.login("headdos", "Bwera#2027!") }
    }

    // ---------------------------------------------------------------- change history

    @Test fun `every change is recorded with who, when, and the values before and after`() = runBlocking<Unit> {
        val repo = ApplicationRepository(db)
        val service = AdmissionsService(repo, config, db, ParentNotifier(SmsService(config), EmailService(config), simulate = true))
        val dos = UserProfile("u1", "dos", "Director of Studies", Role.Admin)
        val app = ug.bweranyangi.server.admissions.DemoData.applications.first { it.entryClass == EntryClass.S1 && it.ple != null }.copy(
            id = "s1-2027-hist", status = ApplicationStatus.Submitted, admissionNumber = null, commitmentFee = null, notices = emptyList(),
        )
        repo.save(app)
        withContext(ChangeHistory.Actor.element("Agnes Byaruhanga (dos)")) {
            service.saveSettings(AdmissionSettings(oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, bankName = "Stanbic", accountNumber = "9030001", autoNotify = false), dos)
            service.decide(app.id, ApplicationStatus.Admitted, null, dos, notifyParent = false)
            service.recordFee(app.id, FeeReceiptRequest("STB-777", 300_000, java.time.LocalDate.now().toString()), dos)
            service.saveSettings(service.settings().copy(oLevelFeeUgx = 350_000), dos)
        }
        val h = service.history(app.id)
        assertEquals("Parent (online form)", h.last().by)
        assertEquals("Application received", h.last().action)
        assertTrue(h.dropLast(1).all { it.by == "Agnes Byaruhanga (dos)" }, h.map { it.by }.toString())
        val admit = h.first { it.action.startsWith("Decision: Submitted to Admitted") }
        assertTrue(admit.changes.any { it.label == "Admission number" && it.before == null && it.after == "BGS/S1/2027/001" }, admit.changes.toString())
        assertTrue(h.any { e -> e.changes.any { it.label == "House" && it.after != null } }, "placement recorded")
        val fee = h.first()
        assertTrue(fee.action.startsWith("Commitment fee: Awaiting to Received"), fee.action)
        assertTrue(fee.changes.any { it.label == "Receipt number" && it.after == "STB-777" }, fee.changes.toString())

        val settings = service.history(ChangeHistory.SETTINGS)
        assertEquals(2, settings.size)
        assertTrue(settings[0].changes.any { it.label == "O-level commitment fee" && it.before == "300000" && it.after == "350000" }, settings[0].changes.toString())
    }

    // ---------------------------------------------------------------- alerts

    @Test fun `alerts are sent once, repeated only after six hours, and when back to normal`() = runBlocking<Unit> {
        var now = Instant.parse("2026-12-15T08:00:00Z")
        var free = 500L * 1024 * 1024
        ErrorCounter.clear()
        val watch = HealthWatch(config, db, SmsService(config), EmailService(config), { listOf("+256772000001") }, { now }, { free })
        watch.check()
        assertEquals(1, watch.sent.size)
        assertTrue("500 MB of disk space" in watch.sent[0], watch.sent[0])
        now = now.plusSeconds(3600)
        watch.check()
        assertEquals(1, watch.sent.size, "not repeated within six hours")
        now = now.plusSeconds(6 * 3600)
        watch.check()
        assertEquals(2, watch.sent.size, "repeated after six hours")
        free = 20L * 1024 * 1024 * 1024
        watch.check()
        assertTrue(watch.sent.last().contains("Back to normal"), watch.sent.last())
        assertEquals("ok", watch.report().status)

        // Many errors in an hour
        repeat(25) { ErrorCounter.add(now.minusSeconds(60), "Database timeout $it") }
        watch.check()
        assertTrue(watch.sent.last().contains("25 errors in the last hour"), watch.sent.last())
        assertTrue(watch.sent.all { Sms.length(Sms.limit(it)) <= Sms.LIMIT })
        ErrorCounter.clear()
    }
}
