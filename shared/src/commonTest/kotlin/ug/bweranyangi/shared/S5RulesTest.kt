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

    /** All compulsory subjects at grade [base], with [changes] and the optional subjects on top */
    private fun grades(base: String = "B", vararg changes: Pair<String, String>): Map<String, String> =
        Uce.compulsory.associateWith { base } + changes

    private fun s5(code: String?, grades: Map<String, String>, year: Int = 2026): Application {
        val c = School.combination(code)
        return Application(
            id = "t5",
            entryClass = EntryClass.S5,
            learner = Learner("KYOMUHENDO Joan", "2010-03-14", "Ugandan", "LIN2026S500001", null, "Anglican (Church of Uganda)"),
            guardian = Guardian("Mrs. KYOMUHENDO Ruth", "Mother", "+256772300222", null, null, "Bushenyi", "Kizinda Village, Ishaka", "CF80012345ABCD"),
            uce = UceResults("Bushenyi High School", "U0555", "U0555/001", year, grades = grades),
            aLevel = c?.let { ALevelChoice(it.code, it.section, it.principals, it.subsidiary) },
            createdAt = "2026-12-17T00:00:00Z",
            updatedAt = "2026-12-17T00:00:00Z",
        )
    }

    private fun errors(code: String?, grades: Map<String, String>) = ApplicationValidator.validate(s5(code, grades), today)
    private fun comboError(code: String?, grades: Map<String, String>) = errors(code, grades)["aLevel.combinationCode"]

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

    @Test fun eligibleCombinationsAreListedFromHerGrades() {
        // B in every compulsory subject and in Entrepreneurship: every science or humanities combination she has the subjects for
        val g = grades("B", "Entrepreneurship" to "B")
        val codes = Uce.eligible(g).map { it.code }
        assertTrue(listOf("PCM/ICT", "PEM/ICT", "PEntM/ICT", "MEG/ICT", "MEE/ICT", "PCB/SM", "BCM/ICT", "GEE/SM", "HEE/SM", "HEG/SM", "HEntG/ICT").all { it in codes }, codes.toString())
        // No Agriculture, Art, Food, Literature, CRE or Performing Arts at O' Level
        listOf("BAC/SM", "PAM/ICT", "BCFN/SM", "HLD/ICT", "HDM/ICT", "DEG/SM", "GEA/SM").forEach { assertFalse(it in codes, it) }
        // Physics C: no Physics science combination, but the humanities stay open
        val weakPhysics = Uce.eligible((grades("B", "Physics" to "C", "Entrepreneurship" to "B"))).map { it.code }
        assertFalse("PCM/ICT" in weakPhysics)
        assertTrue("HEG/SM" in weakPhysics)
    }

    @Test fun sciencesNeedBOrBetter() {
        assertTrue(errors("PCM/ICT", grades("B", "ICT" to "B")).isValid)
        val e = comboError("PCM/ICT", grades("B", "Physics" to "C", "ICT" to "B"))!!
        assertTrue(e.contains("Physics is C (B or better needed)"), e)
        assertTrue(e.contains("With these results she can choose:"), e)
    }

    @Test fun humanitiesNeedCOrBetter() {
        val m = grades("C", "Literature in English" to "C", "Christian Religious Education" to "C")
        assertTrue(errors("HLD/ICT", m).isValid)
        assertTrue(comboError("HLD/ICT", m + ("History and Political Education" to "D"))!!.contains("History and Political Education is D"))
    }

    @Test fun economicsNeedsCInMathematics() {
        assertTrue(errors("HEG/SM", grades("C", "ICT" to "B")).isValid)
        assertTrue(comboError("HEG/SM", grades("C", "Mathematics" to "D", "Entrepreneurship" to "B"))!!.contains("Economics needs C or better in Mathematics (she has D)"))
        // With principal Mathematics in a science combination, Mathematics still needs B
        assertTrue(comboError("PEM/ICT", grades("B", "Mathematics" to "C", "ICT" to "B"))!!.contains("Mathematics is C (B or better needed)"))
    }

    @Test fun noSubjectSheDidNotTake() {
        val e = comboError("HDM/ICT", grades("A", "Christian Religious Education" to "A"))!!
        assertTrue(e.contains("Music needs Performing Arts at O' Level, which she did not take"), e)
    }

    @Test fun gradesAreRequired() {
        val r = errors("PCM/ICT", grades("B") - "Biology")
        assertTrue(r["uce.grades"]!!.contains("Biology"))
        assertTrue(errors("PCM/ICT", grades("B"))["uce.grades"]!!.contains("optional subject"))
    }

    @Test fun noneEligibleAndNoneChosen() {
        assertEquals(Uce.NONE_ELIGIBLE, comboError("HLD/ICT", grades("E", "ICT" to "E")))
        assertTrue(comboError(null, grades("B", "ICT" to "B"))!!.startsWith("Choose a combination. She qualifies for: PCM/ICT"))
    }

    @Test fun onlyNewUceResultsOnline() {
        val r = ApplicationValidator.validate(s5("PCM/ICT", grades("B", "ICT" to "B"), year = 2022), today)
        assertFalse(r.isValid)
        assertTrue(r["uce.examYear"]!!.contains("2024"))
    }

    @Test fun formFieldsBecomeGrades() {
        val f = buildMap {
            Uce.compulsory.indices.forEach { put(Keys.uceGrade(it), "b") }
            put(Keys.uceGrade(Uce.compulsory.indexOf("Chemistry")), "A")
            put(Keys.uceOptSubject(0), "ICT"); put(Keys.uceOptGrade(0), "C")
            put(Keys.uceOptSubject(1), ""); put(Keys.uceOptGrade(1), "A")
        }
        val g = ApplicationForm.uceGrades(f)
        assertEquals(8, g.size)
        assertEquals("A", g["Chemistry"])
        assertEquals("B", g["Physics"])
        assertEquals("C", g["ICT"])
    }

    @Test fun scoreAndSummary() {
        val g = mapOf("Physics" to "B", "Chemistry" to "A", "Mathematics" to "B")
        assertEquals(5, Uce.score("PCM/ICT", g))
        assertEquals("Physics B, Chemistry A, Mathematics B", Uce.summary("PCM/ICT", g))
        assertNull(Uce.limitMessage("PCM/ICT", g))
    }
}
