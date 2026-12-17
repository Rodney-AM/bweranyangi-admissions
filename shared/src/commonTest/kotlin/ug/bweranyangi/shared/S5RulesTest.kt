package ug.bweranyangi.shared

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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class S5RulesTest {
    private val today = SimpleDate(2026, 12, 17)

    private fun s5(code: String, grades: Map<String, String>, year: Int = 2026): Application {
        val c = School.combination(code)!!
        return Application(
            id = "t5",
            entryClass = EntryClass.S5,
            learner = Learner("KYOMUHENDO Joan", "2010-03-14", "Ugandan", "LIN2026S500001", null, "Anglican (Church of Uganda)"),
            guardian = Guardian("Mrs. KYOMUHENDO Ruth", "Mother", "+256772300222", null, null, "Bushenyi", "Kizinda Village, Ishaka", "CF80012345ABCD"),
            uce = UceResults("Bushenyi High School", "U0555", "U0555/001", year, grades = grades),
            aLevel = ALevelChoice(c.code, c.section, c.principals, c.subsidiary),
            createdAt = "2026-12-17T00:00:00Z",
            updatedAt = "2026-12-17T00:00:00Z",
        )
    }

    private fun ok(code: String, grades: Map<String, String>) = ApplicationValidator.validate(s5(code, grades), today).isValid
    private fun error(code: String, grades: Map<String, String>) = ApplicationValidator.validate(s5(code, grades), today)["uce.grades"]

    @Test fun theSchoolsCombinations() {
        assertEquals(22, School.combinations.size)
        assertEquals(10, School.combinations.count { it.section == UaceSection.Sciences })
        assertEquals(12, School.combinations.count { it.section == UaceSection.Arts })
        assertEquals(School.combinations.size, School.combinations.map { it.code }.distinct().size)
        // Principal Mathematics is always taken with Sub-ICT
        assertTrue(School.combinations.filter { "Mathematics" in it.principals }.all { it.subsidiary.label == "Sub-ICT" })
        assertEquals("PEntM/ICT", School.combination(" pentm/ict ")?.code)
    }

    @Test fun streamsFollowTheCombination() {
        val stream = School.combinations.associate { it.code to it.stream }
        listOf("GEE/SM", "HLD/ICT", "HDM/ICT", "GEntA/ICT").forEach { assertEquals("A", stream[it], it) }
        listOf("PCB/SM", "BCM/ICT", "BAC/SM", "BCFN/SM").forEach { assertEquals("B", stream[it], it) }
        listOf("PCM/ICT", "PEM/ICT", "PEntM/ICT", "PAM/ICT", "MEG/ICT", "MEE/ICT").forEach { assertEquals("C", stream[it], it) }
    }

    @Test fun sciencesNeedBOrBetter() {
        val good = mapOf("Physics" to "B", "Chemistry" to "A", "Mathematics" to "B")
        assertTrue(ok("PCM/ICT", good))
        assertTrue(error("PCM/ICT", good + ("Physics" to "C"))!!.contains("Physics is C (B or better needed)"))
        // Fine Art needs Art and Design at O' Level; Food and Nutrition needs Nutrition and Food Technology
        assertTrue(ok("PAM/ICT", mapOf("Physics" to "A", "Art and Design" to "B", "Mathematics" to "A")))
        assertTrue(ok("BCFN/SM", mapOf("Biology" to "B", "Chemistry" to "B", "Nutrition and Food Technology" to "A")))
    }

    @Test fun humanitiesNeedCOrBetter() {
        val hld = mapOf("History and Political Education" to "C", "Literature in English" to "C", "Christian Religious Education" to "C")
        assertTrue(ok("HLD/ICT", hld))
        assertNotNull(error("HLD/ICT", hld + ("Literature in English" to "D")))
    }

    @Test fun economicsNeedsCInMathematics() {
        val heg = mapOf("History and Political Education" to "B", "Geography" to "C")
        assertTrue(ok("HEG/SM", heg + ("Mathematics" to "C")))
        assertTrue(error("HEG/SM", heg + ("Mathematics" to "D"))!!.contains("Economics needs C or better in Mathematics"))
        assertNotNull(error("HEG/SM", heg))
        // In a science combination with principal Mathematics, Mathematics still needs B
        assertNotNull(error("PEM/ICT", mapOf("Physics" to "B", "Mathematics" to "C")))
        assertTrue(ok("PEM/ICT", mapOf("Physics" to "B", "Mathematics" to "B")))
    }

    @Test fun noSubjectSheDidNotTake() {
        val e = error("HDM/ICT", mapOf("History and Political Education" to "A", "Christian Religious Education" to "A"))
        assertTrue(e!!.contains("Music needs Performing Arts at O' Level, which she did not take"))
    }

    @Test fun onlyNewUceResultsOnline() {
        val good = mapOf("Physics" to "B", "Chemistry" to "A", "Mathematics" to "B")
        val r = ApplicationValidator.validate(s5("PCM/ICT", good, year = 2022), today)
        assertFalse(r.isValid)
        assertTrue(r["uce.examYear"]!!.contains("2024"))
    }

    @Test fun scoreAndSummary() {
        val g = mapOf("Physics" to "B", "Chemistry" to "A", "Mathematics" to "B")
        assertEquals(5, Uce.score("PCM/ICT", g))
        assertEquals(5, s5("PCM/ICT", g).score)
        assertEquals("Physics B, Chemistry A, Mathematics B", Uce.summary("PCM/ICT", g))
        assertNull(Uce.limitMessage("PCM/ICT", g))
    }
}
