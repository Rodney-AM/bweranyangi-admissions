package ug.bweranyangi.shared

import kotlin.test.Test
import kotlin.test.assertTrue
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.CommitmentFee
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.ParentMessages

class MessagesTest {
    private val liveTrack = "https://portal.bweranyangigirls.sc.ug/track"
    private val settings = AdmissionSettings(oLevelFeeUgx = 300_000, aLevelFeeUgx = 300_000, bankName = "Stanbic Bank", accountNumber = "9030012345678")

    private fun admitted(name: String) = Application(
        id = "s1-2027-b7bf65cf",
        entryClass = EntryClass.S1,
        learner = Learner(name, "2013-03-14", "Ugandan", "U12FO221A12845", null, "Anglican (Church of Uganda)"),
        guardian = Guardian("Parent", "Mother", "+256772300111", null, null, "Bushenyi", "Ishaka", "CF78012345ABCD"),
        admissionNumber = "BGS/S1/2027/001",
        commitmentFee = CommitmentFee(300_000, "2027-01-15"),
        createdAt = "2026-11-20T00:00:00Z",
        updatedAt = "2026-11-20T00:00:00Z",
    )

    @Test
    fun admissionSmsIsTwoPagesAtMost() {
        listOf("NAKATO ANN", "KAMUKAMA ARIA PRECIOUS", "TUMWESIGYE NIWAGABA ARINAITWE KOBUSINGYE").forEach { name ->
            val sms = ParentMessages.admission(admitted(name), settings, liveTrack)
            assertTrue(sms.length <= ParentMessages.TWO_SMS_PAGES, "${sms.length} characters for $name: $sms")
            assertTrue("BANK RECEIPT" in sms && "ADMISSION FORM" in sms && "UGX 300,000" in sms)
        }
    }
}
