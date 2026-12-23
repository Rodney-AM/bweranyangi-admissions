package ug.bweranyangi.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.Ple
import ug.bweranyangi.shared.model.PleResults
import ug.bweranyangi.shared.validation.ApplicationValidator
import ug.bweranyangi.shared.validation.SimpleDate

class ValidatorTest {
    private val today = SimpleDate(2026, 10, 30)

    private fun s1(grades: List<String> = listOf("D1", "D2", "D1", "C3")) = Application(
        id = "t1",
        entryClass = EntryClass.S1,
        learner = Learner("ATUHAIRE Precious", "2013-03-14", "Ugandan", "LIN2026S100001", null, "Anglican (Church of Uganda)"),
        guardian = Guardian("Mr. TUMUSIIME Alex", "Father", "+256772300111", null, null, "Bushenyi", "Kizinda Village, Ishaka", "CM80012345ABCD"),
        ple = PleResults("Bushenyi Junior School", "012345", "012345/007", 2025, Ple.subjects.zip(grades).toMap()),
        createdAt = "2026-10-30T00:00:00Z",
        updatedAt = "2026-10-30T00:00:00Z",
    )

    @Test fun pleAggregateAndDivision() {
        val app = s1()
        assertEquals(7, app.ple!!.aggregate)
        assertEquals("1", app.ple!!.division)
    }

    @Test fun validS1Passes() = assertTrue(ApplicationValidator.validate(s1(), today).isValid)

    @Test
    fun s1OnlineNeedsC4OrBetterInEverySubject() {
        assertTrue(ApplicationValidator.validate(s1(listOf("C4", "C4", "C4", "C4")), today).isValid)
        listOf("C5", "C6", "P7", "P8", "F9").forEach { weak ->
            val result = ApplicationValidator.validate(s1(listOf("D1", "D1", weak, "D2")), today)
            assertFalse(result.isValid, "$weak should stop the application")
            assertTrue(result["ple.grades"]!!.contains("Integrated Science ($weak)"))
        }
        assertEquals(listOf("Mathematics", "Social Studies with RE"), Ple.belowOnlineLimit(Ple.subjects.zip(listOf("D1", "C5", "C3", "F9")).toMap()))
    }

    @Test fun badPhoneFails() {
        val app = s1().let { it.copy(guardian = it.guardian.copy(phone = "0772")) }
        assertFalse(ApplicationValidator.validate(app, today).isValid)
    }

    @Test fun phoneNormalised() = assertEquals("+256772123456", ApplicationValidator.normalisePhone("0772 123 456"))

    @Test
    fun linIsExactly14LettersAndNumbers() {
        fun withLin(lin: String) = s1().let { it.copy(learner = it.learner.copy(lin = lin)) }
        fun linError(lin: String) = ApplicationValidator.validate(withLin(lin), today)["learner.lin"]
        assertEquals(null, linError("U12FO221A12845"))
        assertEquals(null, linError("u12fo221a12845"))
        assertTrue(linError("U12FO221A1284") != null) // 13 characters
        assertTrue(linError("U12FO221A128456") != null) // 15 characters
        assertTrue(linError("U12FO221-12845") != null) // hyphen
    }

    @Test
    fun parentNinIsRequiredAndStrict() {
        fun withNin(nin: String?) = s1().let { it.copy(guardian = it.guardian.copy(nin = nin)) }
        fun ninError(nin: String?) = ApplicationValidator.validate(withNin(nin), today)["guardian.nin"]
        assertEquals(null, ninError("CM80012345ABCD"))
        assertEquals(null, ninError("cf 8001 2345 abcd")) // spaces and small letters are tidied
        assertTrue(ninError(null) != null) // required
        assertTrue(ninError("") != null)
        assertTrue(ninError("CX80012345ABCD") != null) // must start CM or CF
        assertTrue(ninError("CM80012345ABC") != null) // 13 characters
    }

    @Test
    fun passportOnlyWhenNoNin() {
        fun withIds(nin: String?, passport: String?) = s1().let { it.copy(guardian = it.guardian.copy(nin = nin, passport = passport)) }
        fun errors(nin: String?, passport: String?) = ApplicationValidator.validate(withIds(nin, passport), today).errors
        assertTrue(errors(null, "A00123456").keys.none { it.startsWith("guardian.") })      // passport instead of NIN
        assertTrue(errors(null, "pc 123456").keys.none { it.startsWith("guardian.") })      // tidied
        assertTrue("guardian.passport" in errors(null, "A1"))                                // too short
        assertTrue("guardian.nin" in errors(null, null))                                     // one of them is required
        assertTrue("guardian.nin" in errors("CM123", "A00123456"))                           // a typed NIN must still be valid
    }

    @Test
    fun idToFollowLetsAParentWithoutIdApply() {
        fun app(nin: String?, passport: String?, later: Boolean) =
            s1().let { it.copy(guardian = it.guardian.copy(nin = nin, passport = passport, idToFollow = later)) }
        fun errors(nin: String?, passport: String?, later: Boolean) = ApplicationValidator.validate(app(nin, passport, later), today).errors
        assertTrue(errors(null, null, true).keys.none { it.startsWith("guardian.") })        // no ID yet, ticked "ID to follow"
        assertTrue("guardian.nin" in errors(null, null, false))                              // not ticked: still required
        assertTrue("guardian.nin" in errors("CM123", null, true))                            // anything typed must still be valid
        val pending = app(null, null, true).guardian
        assertTrue(pending.idPending)
        assertEquals("ID to follow", pending.idText)
        val recorded = app("CM85012345ABCD", null, true).guardian
        assertFalse(recorded.idPending)                                                      // once recorded, no longer pending
        assertEquals("NIN CM85012345ABCD", recorded.idText)
    }

    @Test
    fun idToFollowComesFromTheForm() {
        val form = ug.bweranyangi.shared.form.ApplicationForm
        assertTrue(form.build(EntryClass.S1, mapOf(ug.bweranyangi.shared.form.ApplicationForm.Keys.G_ID_TO_FOLLOW to "on")).guardian.idToFollow)
        assertFalse(form.build(EntryClass.S1, emptyMap()).guardian.idToFollow)
    }

    @Test
    fun parentIdsAreShownInPart() {
        assertEquals("CM••••••••ABCD", ug.bweranyangi.shared.model.ParentIds.mask("CM85012345ABCD"))
        assertEquals("A•••••456", ug.bweranyangi.shared.model.ParentIds.mask("A00123456"))
        assertEquals("P••••456", ug.bweranyangi.shared.model.ParentIds.mask("PC123456"))
        assertEquals(null, ug.bweranyangi.shared.model.ParentIds.mask(null))
        assertEquals("CM••••••••ABCD", ug.bweranyangi.shared.model.ParentIds.mask("CM••••••••ABCD"))   // never masked twice
    }

    @Test
    fun letterCodesAreReadHoweverTheyAreTyped() {
        val c = ug.bweranyangi.shared.model.LetterCodes
        assertEquals("K7Q49MXT2P", c.normalise(" k7q4-9mxt-2p "))
        assertEquals("K7Q49MXT2P", c.normalise("https://bweranyangigirls.sc.ug/verify/K7Q49MXT2P"))
        assertEquals("K7Q4-9MXT-2P", c.pretty("k7q49mxt2p"))
    }
}
