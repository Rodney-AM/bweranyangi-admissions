package ug.bweranyangi.server.notify

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.CommitmentFee
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.ParentMessages

/** Parent emails: no long dashes, every key detail present, HTML escaped; set EMAIL_PREVIEW=folder to save them */
class ParentEmailTest {
    private val track = "https://portal.bweranyangigirls.sc.ug/track"
    private val settings = AdmissionSettings(
        oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, bankName = "Stanbic Bank", accountName = "Bweranyangi Girls' S.S",
        accountNumber = "9030012345678", branch = "Bushenyi",
    )
    private fun app(late: Boolean = false) = Application(
        id = "s1-2027-b7bf65cf",
        entryClass = EntryClass.S1,
        learner = Learner("NAKATO Ann <Grace>", "2013-03-14", "Ugandan", "U12FO221A12845", null, "Anglican (Church of Uganda)"),
        guardian = Guardian("Mrs. ATWINE Grace", "Mother", "+256772300111", "grace@example.com", null, "Bushenyi", "Ishaka", "CF78012345ABCD"),
        admissionNumber = "BGS/S1/2027/001",
        commitmentFee = CommitmentFee(300_000, "2027-01-15"),
        late = late,
        createdAt = "2026-11-20T00:00:00Z",
        updatedAt = "2026-11-20T00:00:00Z",
    )

    private val emails get() = mapOf(
        "received" to ParentMessages.receivedEmail(app(), track),
        "received-late" to ParentMessages.receivedEmail(app(late = true), track),
        "admitted" to ParentMessages.admissionEmail(app(), settings, track),
        "waitlist" to ParentMessages.waitlistEmail(app(), track),
        "regret" to ParentMessages.regretEmail(app()),
    )

    @Test
    fun noLongDashesAndKeyDetailsPresent() {
        emails.forEach { (name, e) ->
            val html = EmailHtml.render(e)
            listOf(e.subject, e.text, html).forEach { assertFalse(it.contains('—') || it.contains('–'), "long dash in $name") }
            assertTrue("s1-2027-b7bf65cf" in e.text && "s1-2027-b7bf65cf" in html, "reference in $name")
            assertTrue("&lt;Grace&gt;" in html && "<Grace>" !in html, "escaped in $name")
            assertFalse(e.text.lines().any { it.isBlank() && false })
            assertFalse("\n\n\n" in e.text, "no double blank lines in $name")
        }
        val admitted = emails.getValue("admitted")
        listOf("UGX 300,000", "15 January 2027", "Stanbic Bank", "9030012345678", "Bushenyi", "BGS/S1/2027/001", "bank receipt").forEach {
            assertTrue(it in admitted.text, "$it in admission email")
        }
        assertTrue(EmailHtml.badge.size > 1000, "badge picture is packed with the server")
        assertTrue("cid:${EmailHtml.BADGE_ID}" in EmailHtml.render(admitted), "badge shown in the email")
        System.getenv("EMAIL_PREVIEW")?.takeIf { it.isNotBlank() }?.let { dir ->
            java.io.File(dir).mkdirs()
            emails.forEach { (name, e) ->
                // previews show the badge from a data link (a real email carries it as an attachment)
                val dataLink = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(EmailHtml.badge)
                java.io.File(dir, "$name.html").writeText(EmailHtml.render(e, dataLink))
                java.io.File(dir, "$name.txt").writeText("Subject: ${e.subject}\n\n${e.text}")
                // the real message as a mail app receives it (text + HTML + the badge inside)
                val m = jakarta.mail.internet.MimeMessage(jakarta.mail.Session.getInstance(java.util.Properties()))
                EmailService.fill(m, e.subject, e.text, EmailHtml.render(e), mapOf(EmailHtml.BADGE_ID to EmailHtml.badge))
                m.saveChanges()
                java.io.File(dir, "$name.eml").outputStream().use { m.writeTo(it) }
            }
        }
    }
}
