package ug.bweranyangi.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.CommitmentFee
import ug.bweranyangi.shared.model.EmailPart
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.FollowUpMessages
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Interview
import ug.bweranyangi.shared.model.InterviewKind
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.ParentEmail
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.ReleaseReason
import ug.bweranyangi.shared.model.ReportingInfo
import ug.bweranyangi.shared.model.Sms

class MessagesTest {
    private val liveTrack = "https://portal.bweranyangigirls.sc.ug/track"
    private val settings = AdmissionSettings(
        oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, bankName = "Stanbic Bank Uganda", accountName = "Bweranyangi Girls' Secondary School",
        accountNumber = "9030012345678", branch = "Bushenyi",
    )
    private val names = listOf("NAKATO Ann", "KAMUKAMA Aria Precious", "TUMWESIGYE Niwagaba Arinaitwe Kobusingye Mbabazi")

    private fun app(name: String, late: Boolean = false) = Application(
        id = "s1-2027-b7bf65cf",
        entryClass = EntryClass.S1,
        learner = Learner(name, "2013-03-14", "Ugandan", "U12FO221A12845", null, "Anglican (Church of Uganda)"),
        guardian = Guardian("Mrs. Agnes Tumwesigye Kobusingye", "Mother", "+256772300111", null, null, "Bushenyi", "Ishaka", "CF78012345ABCD"),
        status = ApplicationStatus.Admitted,
        admissionNumber = "BGS/S1/2027/001",
        commitmentFee = CommitmentFee(300_000, "2027-01-15"),
        late = late,
        createdAt = "2026-11-20T00:00:00Z",
        updatedAt = "2026-11-20T00:00:00Z",
    )

    private fun allSms(a: Application): List<String> = listOf(
        ParentMessages.receivedSms(a, liveTrack),
        ParentMessages.receivedSms(a.copy(late = true), liveTrack),
        ParentMessages.waitlistSms(a, liveTrack),
        ParentMessages.regretSms(a),
        ParentMessages.admission(a, settings, liveTrack),
        ParentMessages.admission(a, AdmissionSettings(), liveTrack),
        FollowUpMessages.feeReminderSms(a, settings, liveTrack, today = false),
        FollowUpMessages.feeReminderSms(a, settings, liveTrack, today = true),
        FollowUpMessages.confirmedSms(a, ReportingInfo("2027-02-08", "8:00 am to 5:00 pm", listOf("Bank receipt")), liveTrack),
        FollowUpMessages.confirmedSms(a, ReportingInfo("", "8:00 am to 5:00 pm", emptyList()), liveTrack),
        FollowUpMessages.releasedSms(a, ReleaseReason.FeeNotPaid),
        FollowUpMessages.releasedSms(a, ReleaseReason.Withdrawn),
        FollowUpMessages.releasedSms(a, ReleaseReason.Other),
        FollowUpMessages.interviewSms(a, interview("Please bring the latest report card, a pen, a pencil and a mathematical set.")),
        FollowUpMessages.interviewSms(a, interview("")),
    )

    private fun interview(note: String) = Interview(
        InterviewKind.Both, "2026-12-22", "9:00 am", "Admissions Office, Main Block", note, "Director of Studies", "2026-12-15T00:00:00Z",
    )

    @Test
    fun theFeeConfirmationAlwaysSaysToCollectTheLetter() {
        names.forEach { n ->
            listOf("2027-02-08", "").forEach { d ->
                val sms = FollowUpMessages.confirmedSms(app(n), ReportingInfo(d, "8:00 am to 5:00 pm", emptyList()), liveTrack)
                assertTrue("CONFIRMED" in sms && "collect the admission letter" in sms && "bank receipt" in sms, "for $n: $sms")
            }
        }
        val mail = FollowUpMessages.confirmedEmail(app(names.first()), ReportingInfo("2027-02-08", "8:00 am", emptyList()), liveTrack, settings)
        assertTrue(mail.parts.any { it is EmailPart.Paragraph && "collect the admission letter" in it.text && !it.text.startsWith("After") }, mail.text)
    }

    @Test
    fun everySmsFitsInOneSms() {
        names.forEach { n ->
            allSms(app(n)).forEach { sms ->
                assertTrue(Sms.length(sms) <= Sms.LIMIT, "${Sms.length(sms)} characters for $n: $sms")
                assertEquals(Sms.clean(sms), sms, "Not in the SMS alphabet: $sms")
                assertTrue(sms.startsWith(Sms.SIGN), sms)
                assertTrue(!sms.endsWith("..."), "Cut instead of reworded: $sms")
            }
        }
    }

    @Test
    fun admissionSmsKeepsWhatTheParentNeeds() {
        names.forEach { n ->
            val sms = ParentMessages.admission(app(n), settings, liveTrack)
            assertTrue("ADMITTED" in sms && "UGX 300,000" in sms && "15 Jan 2027" in sms, sms)
            assertTrue("9030012345678" in sms, "Account number missing: $sms")
        }
        // Short names keep the congratulations
        val short = ParentMessages.admission(app("NAKATO Ann"), settings.copy(bankName = "Stanbic Bank"), liveTrack)
        assertTrue("Congratulations!" in short, short)
    }

    @Test
    fun smsAlphabetAndCutting() {
        assertEquals("Tom's \"test\" - ok...", Sms.clean("Tom’s “test” — ok…"))
        val long = "word ".repeat(60)
        val cut = Sms.limit(long)
        assertTrue(Sms.length(cut) <= Sms.LIMIT && cut.endsWith("..."))
        assertEquals(2, Sms.length("€"))
    }

    @Test
    fun emailsAreTidy() {
        assertEquals("Please come on Monday.", ParentEmail.tidy("${Sms.SIGN} Dear parent of NAKATO Ann,  please come on Monday "))
        assertEquals("Reporting is on Monday 8 February.", ParentEmail.tidy("reporting is on monday 8 february ."))
        val e = ParentMessages.admissionEmail(app("NAKATO Ann"), settings, liveTrack)
        assertTrue(e.text.contains("Yours faithfully,") && e.text.contains("Account number:"), e.text)
        assertTrue(e.greeting == "Dear Mrs. Agnes Tumwesigye Kobusingye,", e.greeting)
        listOf(e.subject, e.text).forEach { assertTrue('—' !in it && '–' !in it, "Long dash in: $it") }
    }
}
