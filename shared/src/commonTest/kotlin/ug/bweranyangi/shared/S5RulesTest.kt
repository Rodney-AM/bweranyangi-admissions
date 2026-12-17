package ug.bweranyangi.shared

import ug.bweranyangi.shared.form.ApplicationForm
import ug.bweranyangi.shared.form.ApplicationForm.Keys
import ug.bweranyangi.shared.model.ALevelChoice
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.UaceSection
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.model.UceResults
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.validation.ApplicationValidator
import ug.bweranyangi.shared.validation.SimpleDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class S5RulesTest {
    private val today = SimpleDate(2026, 12, 17)

    /** All compulsory subjects at [base], with [changes] and the optional subjects on top */
    private fun marks(base: Int = 75, vararg changes: Pair<String, Int>): Map<String, Int> =
        Uce.compulsory.associateWith { base } + changes

    private fun s5(code: String?, marks: Map<String, Int>, year: Int = 2026): Application {
        val c = School.combination(code)
        return Application(
            id = "t5",
            entryClass = EntryClass.S5,
            learner = Learner("KYOMUHENDO Joan", "2010-03-14", "Ugandan", "LIN2026S500001", null, "Anglican (Church of Uganda)"),
            guardian = Guardian("Mrs. KYOMUHENDO Ruth", "Mother", "+256772300222", null, null, "Bushenyi", "Kizinda Village, Ishaka", "CF80012345ABCD"),
            uce = UceResults("Bushenyi High School", "U0555", "U0555/001", year, grades = Uce.gradesFrom(marks), marks = marks),
            aLevel = c?.let { ALevelChoice(it.code, it.section, it.principals, it.subsidiary) },
            createdAt = "2026-12-17T00:00:00Z",
            updatedAt = "2026-12-17T00:00:00Z",
        )
    }

    private fun errors(code: String?, marks: Map<String, Int>) = ApplicationValidator.validate(s5(code, marks), today)
    private fun comboError(code: String?, marks: Map<String, Int>) = errors(code, marks)["aLevel.combinationCode"]

    @Test fun gradesFromMarks() {
        assertEquals(listOf("A", "A", "B", "B", "C", "D", "E", "E"), listOf(100, 80, 79, 70, 60, 50, 49, 0).map(Uce::levelFor))
    }

    @Test fun theSchoolsCombinations() {
        assertEquals(22, School.combinations.size)
        assertEquals(10, School.combinations.count { it.section == UaceSection.Sciences })
        assertEquals(12, School.combinations.count { it.section == UaceSection.Arts })
        assertEquals(School.combinations.size, School.combinations.map { it.code }.distinct().size)
        assertTrue(School.combinations.filter { "Mathematics" in it.principals }.all { it.subsidiary.label == "Sub-ICT" })
        // Every subject a combination needs can be entered on the form
        assertTrue(School.combinations.all { c -> Uce.subjectsFor(c).all { it in Uce.subjects } })
    }

    @Test fun streamsFollowTheCombination() {
        val stream = School.combinations.associate { it.code to it.stream }
        listOf("GEE/SM", "HLD/ICT", "HDM/ICT", "GEntA/ICT").forEach { assertEquals("A", stream[it], it) }
        listOf("PCB/SM", "BCM/ICT", "BAC/SM", "BCFN/SM").forEach { assertEquals("B", stream[it], it) }
        listOf("PCM/ICT", "PEM/ICT", "PEntM/ICT", "PAM/ICT", "MEG/ICT", "MEE/ICT").forEach { assertEquals("C", stream[it], it) }
    }

    @Test fun eligibleCombinationsAreListedFromHerMarks() {
        // B in every compulsory subject and in Entrepreneurship: every science or humanities combination she has the subjects for
        val g = Uce.gradesFrom(marks(72, "Entrepreneurship" to 71))
        val codes = Uce.eligible(g).map { it.code }
        assertTrue(listOf("PCM/ICT", "PEM/ICT", "PEntM/ICT", "MEG/ICT", "MEE/ICT", "PCB/SM", "BCM/ICT", "GEE/SM", "HEE/SM", "HEG/SM", "HEntG/ICT").all { it in codes }, codes.toString())
        // No Agriculture, Art, Food, Literature, CRE or Performing Arts at O' Level
        listOf("BAC/SM", "PAM/ICT", "BCFN/SM", "HLD/ICT", "HDM/ICT", "DEG/SM", "GEA/SM").forEach { assertFalse(it in codes, it) }
        // Physics C: no Physics science combination, but the humanities stay open
        val weakPhysics = Uce.eligible(Uce.gradesFrom(marks(72, "Physics" to 65, "Entrepreneurship" to 71))).map { it.code }
        assertFalse("PCM/ICT" in weakPhysics)
        assertTrue("HEG/SM" in weakPhysics)
    }

    @Test fun sciencesNeedBOrBetter() {
        assertTrue(errors("PCM/ICT", marks(75, "ICT" to 70)).isValid)
        val e = comboError("PCM/ICT", marks(75, "Physics" to 65, "ICT" to 70))!!
        assertTrue(e.contains("Physics is C (B or better needed)"), e)
        assertTrue(e.contains("With these results she can choose:"), e)
    }

    @Test fun humanitiesNeedCOrBetter() {
        val m = marks(62, "Literature in English" to 60, "Christian Religious Education" to 61)
        assertTrue(errors("HLD/ICT", m).isValid)
        assertTrue(comboError("HLD/ICT", m + ("History and Political Education" to 55))!!.contains("History and Political Education is D"))
    }

    @Test fun economicsNeedsCInMathematics() {
        assertTrue(errors("HEG/SM", marks(65, "ICT" to 70)).isValid)
        assertTrue(comboError("HEG/SM", marks(65, "Mathematics" to 55, "Entrepreneurship" to 70))!!.contains("Economics needs C or better in Mathematics (she has D)"))
        // With principal Mathematics in a science combination, Mathematics still needs B
        assertTrue(comboError("PEM/ICT", marks(75, "Mathematics" to 65, "ICT" to 70))!!.contains("Mathematics is C (B or better needed)"))
    }

    @Test fun noSubjectSheDidNotTake() {
        val e = comboError("HDM/ICT", marks(80, "Christian Religious Education" to 80))!!
        assertTrue(e.contains("Music needs Performing Arts at O' Level, which she did not take"), e)
    }

    @Test fun marksAreRequired() {
        val r = errors("PCM/ICT", marks(75) - "Biology")
        assertTrue(r["uce.marks"]!!.contains("Biology"))
        assertTrue(errors("PCM/ICT", marks(75))["uce.marks"]!!.contains("optional subject"))
    }

    @Test fun noneEligibleAndNoneChosen() {
        assertEquals(Uce.NONE_ELIGIBLE, comboError("HLD/ICT", marks(45, "ICT" to 40)))
        assertTrue(comboError(null, marks(75, "ICT" to 70))!!.startsWith("Choose a combination. She qualifies for: PCM/ICT"))
    }

    @Test fun onlyNewUceResultsOnline() {
        val r = ApplicationValidator.validate(s5("PCM/ICT", marks(75, "ICT" to 70), year = 2022), today)
        assertFalse(r.isValid)
        assertTrue(r["uce.examYear"]!!.contains("2024"))
    }

    @Test fun formFieldsBecomeMarksAndGrades() {
        val f = buildMap {
            Uce.compulsory.indices.forEach { put(Keys.uceMark(it), "71") }
            put(Keys.uceMark(Uce.compulsory.indexOf("Chemistry")), "84")
            put(Keys.uceOptSubject(0), "ICT"); put(Keys.uceOptMark(0), "66")
            put(Keys.uceOptSubject(1), ""); put(Keys.uceOptMark(1), "90")
        }
        val m = ApplicationForm.uceMarks(f)
        assertEquals(8, m.size)
        assertEquals("A", Uce.gradesFrom(m)["Chemistry"])
        assertEquals("C", Uce.gradesFrom(m)["ICT"])
    }

    @Test fun scoreAndSummary() {
        val g = mapOf("Physics" to "B", "Chemistry" to "A", "Mathematics" to "B")
        assertEquals(5, Uce.score("PCM/ICT", g))
        assertEquals("Physics B, Chemistry A, Mathematics B", Uce.summary("PCM/ICT", g))
        assertNull(Uce.limitMessage("PCM/ICT", g))
    }
}
