package ug.bweranyangi.server.admissions

import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.DormHouse
import ug.bweranyangi.shared.model.DormRoom
import ug.bweranyangi.shared.model.DormitoriesRequest
import ug.bweranyangi.shared.model.Dormitories
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DormitoryAllocationTest {
    private val dir = Files.createTempDirectory("dorm-test").toFile()
    private val config = AppConfig(
        port = 0, publicUrl = "http://localhost", databaseUrl = "jdbc:h2:file:${dir.absolutePath}/test;MODE=PostgreSQL",
        databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null,
    )
    private val db = DatabaseFactory.init(config)
    private val repo = ApplicationRepository(db)
    private val service = AdmissionsService(repo, config, db, ParentNotifier(SmsService(config), EmailService(config)))
    private val dos = UserProfile("u1", "dos", "Director of Studies", Role.Admin)

    private fun admitted(n: Int, cls: EntryClass) = Application(
        id = "t-${cls.name}-$n", entryClass = cls,
        learner = Learner("LEARNER $n", "2013-01-01", "Ugandan", "LIN$n", null, "Anglican"),
        guardian = Guardian("Parent $n", "Mother", "+256772000000", null, null, "Bushenyi", "Ishaka"),
        status = ApplicationStatus.Admitted, admissionNumber = "BGS/${cls.name}/2027/$n",
        createdAt = "2026-11-01T08:00:00Z", updatedAt = "2026-11-01T08:00:00Z",
    )

    private fun houses(vararg h: DormHouse) = service.saveDormitories(DormitoriesRequest(h.toList()), dos)

    @Test
    fun `the school's houses add up to 45 rooms and 2348 beds`() {
        assertEquals(20, Dormitories.bweranyangi.size)
        assertEquals(45, Dormitories.bweranyangi.sumOf { it.rooms.size })
        assertEquals(2348, Dormitories.bweranyangi.sumOf { it.beds })
        assertTrue(Dormitories.problems(Dormitories.bweranyangi).isEmpty())
        assertEquals(56, Dormitories.bweranyangi.first { it.name == "Balya" }.rooms[0].beds)
    }

    @Test
    fun `learners fill free beds only, spread across houses, and the rest wait without a bed`() {
        // Two houses, 10 beds each; 6 beds of Big are used by continuing students -> 4 + 10 free
        houses(
            DormHouse("Big", "BG", listOf(DormRoom("A", 2, 2)), takenBeds = 6),
            DormHouse("Small", "SM", listOf(DormRoom("A", 0, 3), DormRoom("B", 0, 2))),
        )
        (1..16).forEach { repo.save(admitted(it, EntryClass.S1)) }
        service.allocateAllMissing()
        val report = service.dormitoryReport()
        assertEquals(4, report.houses.first { it.name == "Big" }.placed)
        assertEquals(10, report.houses.first { it.name == "Small" }.placed)
        assertEquals(0, report.free)
        assertEquals(2, report.withoutBed)
        // No room holds more than its beds
        val small = report.houses.first { it.name == "Small" }
        assertEquals(listOf(6, 4), small.rooms.map { it.placed })
    }

    @Test
    fun `a house for certain classes only takes those classes`() {
        houses(
            DormHouse("Seniors", "SE", listOf(DormRoom("A", 0, 5)), classes = listOf("S.5", "S.6")),
            DormHouse("Juniors", "JU", listOf(DormRoom("A", 0, 5))),
        )
        repo.save(admitted(1, EntryClass.S1)); repo.save(admitted(2, EntryClass.S5))
        service.allocateAllMissing()
        assertEquals("Juniors", repo.find("t-S1-1")!!.house)
        assertEquals("Seniors", repo.find("t-S5-2")!!.house)
    }

    @Test
    fun `the office cannot put a learner in a full room or a house for other classes`() {
        houses(
            DormHouse("One", "ON", listOf(DormRoom("A", 0, 1))),
            DormHouse("Seniors", "SE", listOf(DormRoom("A", 0, 5)), classes = listOf("S.5")),
        )
        // One double bed = 2 places, for 3 learners
        (1..3).forEach { repo.save(admitted(it, EntryClass.S1)) }
        service.allocateAllMissing()
        assertEquals("One", repo.find("t-S1-1")!!.house)
        assertEquals("One", repo.find("t-S1-2")!!.house)
        assertNull(repo.find("t-S1-3")!!.house)
        assertFailsWith<Exception> { service.setPlacement("t-S1-3", "A", "One", "A", dos) }
        assertFailsWith<Exception> { service.setPlacement("t-S1-3", "A", "Seniors", null, dos) }
        // Moving the first learner out frees her bed for the third
        service.setPlacement("t-S1-1", "A", null, null, dos)
        assertEquals("A", service.setPlacement("t-S1-3", "A", "One", null, dos)!!.room)
    }

    @Test
    fun `a renamed house sends its learners back to the without a bed list`() {
        houses(DormHouse("Old", "OL", listOf(DormRoom("A", 0, 5))))
        repo.save(admitted(1, EntryClass.S2))
        service.allocateAllMissing()
        houses(DormHouse("New", "NE", listOf(DormRoom("A", 0, 5))))
        assertEquals(1, service.dormitoryReport().inUnknownHouse)
        service.allocateAllMissing()
        assertEquals("New", repo.find("t-S2-1")!!.house)
        assertEquals(0, service.dormitoryReport().withoutBed)
    }

    @Test
    fun `houses with mistakes are refused`() {
        assertFailsWith<Exception> { houses(DormHouse("A", "", listOf(DormRoom("1", 0, 2)), takenBeds = 9)) }
        assertFailsWith<Exception> { houses(DormHouse("A", "", listOf(DormRoom("1", 0, 2))), DormHouse("a", "", listOf(DormRoom("1", 0, 2)))) }
        assertFailsWith<Exception> { service.saveDormitories(DormitoriesRequest(Dormitories.bweranyangi), dos.copy(role = Role.Teacher)) }
    }
}
