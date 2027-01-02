package ug.bweranyangi.server.notify

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.CommitmentFee
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.FollowUpMessages
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Interview
import ug.bweranyangi.shared.model.InterviewKind
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.ReleaseReason

/** Every parent email laid out the same way; the HTML is written to build/email-preview to look at */
class EmailLayoutTest {
    private val track = "https://portal.bweranyangigirls.sc.ug/track"
    private val s = AdmissionSettings(
        oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, bankName = "Stanbic Bank", accountName = "Bweranyangi Girls' Secondary School",
        accountNumber = "9030012345678", branch = "Bushenyi", collectionInstructions = "collect the admission letter from the school office, monday to friday, 8 am to 5 pm",
    )
    private val app = Application(
        id = "s1-2027-b7bf65cf", entryClass = EntryClass.S1,
        learner = Learner("NAMUKASA Gloria Ainembabazi", "2013-03-14", "Ugandan", "U12FO221A12845", null, "Anglican (Church of Uganda)"),
        guardian = Guardian("Mrs. Agnes Tumwesigye", "Mother", "+256772300111", null, "agnes@example.com", "Bushenyi", "Ishaka", "CF78012345ABCD"),
        status = ApplicationStatus.Admitted, admissionNumber = "BGS/S1/2027/001", commitmentFee = CommitmentFee(300_000, "2027-01-15"),
        createdAt = "2026-11-20T00:00:00Z", updatedAt = "2026-11-20T00:00:00Z",
    )

    @Test
    fun everyEmailHasTheSameShape() {
        val r = s.reportingFor(EntryClass.S1).copy(date = "2027-02-08")
        val i = Interview(InterviewKind.Both, "2026-12-22", "9:00 am", "Admissions Office", "Please bring the latest report card, a pen, a pencil and a mathematical set", "DOS", "2026-12-15")
        val emails = mapOf(
            "1-received" to ParentMessages.receivedEmail(app, track),
            "2-late" to ParentMessages.receivedEmail(app.copy(late = true), track),
            "3-waitlist" to ParentMessages.waitlistEmail(app, track),
            "4-regret" to ParentMessages.regretEmail(app),
            "5-admission" to ParentMessages.admissionEmail(app, s, track),
            "6-reminder" to FollowUpMessages.feeReminderEmail(app, s, track, false),
            "7-confirmed" to FollowUpMessages.confirmedEmail(app, r, track, s),
            "8-released" to FollowUpMessages.releasedEmail(app, ReleaseReason.FeeNotPaid),
            "9-interview" to FollowUpMessages.interviewEmail(app, i, track),
            "10-group" to FollowUpMessages.groupEmail(app, "Bweranyangi Girls' S.S: Dear parent of {name}, the reporting date has moved to monday 15 february  2027 ."),
        )
        val dir = File("build/email-preview").apply { mkdirs() }
        emails.forEach { (key, e) ->
            // The preview shows the badge from a data link; a sent email carries it inside the email (cid:school-badge)
            val html = EmailHtml.render(e, badgeSrc = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(EmailHtml.badge))
            assertTrue("cid:${EmailHtml.BADGE_ID}" in EmailHtml.render(e), "badge in the sent email: $key")
            File(dir, "$key.html").writeText(html)
            File(dir, "$key.txt").writeText("Subject: ${e.subject}\n\n${e.text}")
            assertTrue("Yours faithfully," in html && "Yours faithfully," in e.text, key)
            assertTrue(e.greeting.startsWith("Dear ") && e.greeting.endsWith(","), key)
            listOf(e.subject, e.text).forEach { t -> assertTrue('—' !in t && '–' !in t, "$key: $t") }
            assertTrue("  " !in e.subject, e.subject)
            e.text.split("\n\n").filter { it.isNotBlank() && !it.startsWith("Dear") }.forEach { p ->
                val last = p.trimEnd().last()
                // Paragraphs end with a full stop; label rows, lists, headings and the signature do not need one
                if (!p.contains(":") && !p.contains("\n") && p != p.uppercase() && !p.startsWith("Yours")) {
                    assertTrue(last in ".!?", "$key: \"$p\"")
                    assertTrue("  " !in p, "$key: \"$p\"")
                }
            }
        }
    }
}
