package ug.bweranyangi.shared.model

import kotlinx.serialization.Serializable

// ============================================================================
// Houses (dormitories), their rooms and beds. Bweranyangi is full boarding, so
// every admitted learner gets a house and a room. A triple bed sleeps 3 and a
// double bed 2. Beds used by continuing students are entered by the office each
// term (the full platform counts them from the student records).
// ============================================================================

/** One room of a house */
@Serializable
data class DormRoom(
    /** As written on the door, e.g. "A", "B", "Ex 1" */
    val label: String,
    val tripleBeds: Int = 0,
    val doubleBeds: Int = 0,
) {
    /** Learners the room sleeps */
    val beds: Int get() = tripleBeds.coerceAtLeast(0) * 3 + doubleBeds.coerceAtLeast(0) * 2
}

/** One house (dormitory) */
@Serializable
data class DormHouse(
    val name: String,
    val abbreviation: String = "",
    val rooms: List<DormRoom> = emptyList(),
    /** Beds already used by continuing students this term */
    val takenBeds: Int = 0,
    /** Class labels this house takes ("S.1"); empty = every class */
    val classes: List<String> = emptyList(),
) {
    val beds: Int get() = rooms.sumOf { it.beds }

    /** Beds left for newly admitted learners */
    val bedsForNew: Int get() = (beds - takenBeds.coerceAtLeast(0)).coerceAtLeast(0)

    fun takes(cls: EntryClass): Boolean = classes.isEmpty() || cls.label in classes

    fun room(label: String?): DormRoom? = rooms.firstOrNull { it.label == label }

    /**
     * Beds in [room] already used by continuing students. The office enters one number per house, so it is
     * shared across the rooms in proportion to their beds (the last room takes what rounding leaves).
     */
    fun takenIn(room: DormRoom): Int {
        val taken = takenBeds.coerceIn(0, beds)
        if (beds == 0 || taken == 0) return 0
        var left = taken
        rooms.forEachIndexed { i, r ->
            val share = if (i == rooms.lastIndex) left else (taken.toLong() * r.beds / beds).toInt().coerceAtMost(left)
            if (r.label == room.label) return share
            left -= share
        }
        return 0
    }
}

/** How full one house is with the learners admitted so far */
@Serializable
data class HouseOccupancy(
    val name: String,
    val abbreviation: String,
    val beds: Int,
    val takenBeds: Int,
    /** Newly admitted learners placed here */
    val placed: Int,
    val free: Int,
    val classes: List<String>,
    /** Placed learners per class label */
    val byClass: Map<String, Int>,
    val rooms: List<RoomOccupancy>,
)

@Serializable
data class RoomOccupancy(val label: String, val beds: Int, val takenBeds: Int, val placed: Int, val free: Int)

/** GET /api/v1/dormitories */
@Serializable
data class DormitoryReport(
    val houses: List<HouseOccupancy>,
    /** Admitted learners still without a house and room */
    val withoutBed: Int,
    /** Admitted learners whose house or room no longer exists (renamed or removed) */
    val inUnknownHouse: Int = 0,
) {
    val beds: Int get() = houses.sumOf { it.beds }
    val taken: Int get() = houses.sumOf { it.takenBeds }
    val placed: Int get() = houses.sumOf { it.placed }
    val free: Int get() = houses.sumOf { it.free }
}

/** GET /api/v1/dormitories: the houses as set, and how full they are */
@Serializable
data class DormitoriesView(
    val houses: List<DormHouse>,
    val report: DormitoryReport,
    /** True on the full platform: beds taken are counted from the students register, not entered */
    val takenCounted: Boolean = false,
)

/** Body of PUT /api/v1/dormitories */
@Serializable
data class DormitoriesRequest(val houses: List<DormHouse>)

/** True when the learner's house and room both exist in the current houses */
fun AdmissionSettings.hasBed(app: Application): Boolean = house(app.house)?.room(app.room) != null

object Dormitories {
    private fun h(name: String, abbr: String, vararg rooms: Triple<String, Int, Int>) =
        DormHouse(name, abbr, rooms.map { (l, t, d) -> DormRoom(l, t, d) })
    private fun r(label: String, triples: Int, doubles: Int) = Triple(label, triples, doubles)

    /** Houses, rooms and beds as the school filled them in (13 December 2026): 20 houses, 45 rooms, 2,348 beds */
    val bweranyangi: List<DormHouse> = listOf(
        h("Rwenzori", "RW", r("A", 11, 11), r("B", 12, 11)),
        h("Luther King", "LK", r("A", 12, 10), r("B", 12, 11)),
        h("Balya", "BA", r("A", 12, 10), r("B", 11, 12)),
        h("Crested Crane", "CC", r("A", 12, 10), r("B", 13, 7)),
        h("Apollo", "AP", r("A", 12, 10), r("B", 12, 10)),
        h("Nile", "NL", r("A", 0, 29), r("B", 0, 30)),
        h("Sylvia Morris", "SM", r("A", 3, 23), r("B", 0, 29)),
        h("Beyaka", "BE", r("A", 0, 23), r("B", 0, 23)),
        h("Keino", "KE", r("A", 19, 0), r("B", 12, 8)),
        h("Independence", "IND", r("A", 17, 1), r("B", 16, 2)),
        h("Atlas", "AT", r("A", 0, 39), r("B", 0, 36)),
        h("Joan Hall", "JH", r("A", 1, 36), r("B", 1, 33)),
        h("Elgon", "EL", r("A", 23, 11), r("B", 19, 23)),
        h("Kilima", "KL", r("A", 0, 23), r("B", 0, 36)),
        h("White House", "WH", r("A", 0, 9), r("B", 0, 9)),
        h("Annex", "ANN", r("A", 0, 44), r("Ex 1", 0, 4)),
        h("Kagumire", "KG", r("A", 0, 23), r("B", 0, 26), r("C", 0, 25)),
        h("Equator", "EQ", r("A", 0, 17), r("B", 0, 16), r("C", 0, 17)),
        h("Africa", "AF", r("A", 0, 29), r("B", 3, 28), r("EXT", 0, 4)),
        h("Nganwa", "NG", r("A", 0, 17), r("B", 1, 16), r("C", 0, 16), r("D", 0, 16)),
    )

    /**
     * Problems that stop the houses being saved, in plain words (empty = fine).
     * Names must be unique; every house needs at least one room with beds; room labels unique within a house.
     */
    fun problems(houses: List<DormHouse>): List<String> = buildList {
        if (houses.isEmpty()) add("Enter at least one house")
        houses.groupBy { it.name.trim().lowercase() }.filter { it.value.size > 1 }.keys.forEach { add("Two houses are called \"$it\"") }
        houses.filter { it.abbreviation.isNotBlank() }.groupBy { it.abbreviation.trim().uppercase() }.filter { it.value.size > 1 }
            .forEach { (a, list) -> add("${list.joinToString(" and ") { it.name }} use the same abbreviation, $a") }
        houses.forEach { h ->
            if (h.name.isBlank()) add("A house has no name")
            if (h.rooms.isEmpty()) add("${h.name}: add at least one room")
            if (h.rooms.any { it.label.isBlank() }) add("${h.name}: a room has no number")
            h.rooms.groupBy { it.label.trim().lowercase() }.filter { it.value.size > 1 }.keys.forEach { add("${h.name}: two rooms are called \"$it\"") }
            if (h.rooms.any { it.tripleBeds < 0 || it.doubleBeds < 0 }) add("${h.name}: bed numbers cannot be negative")
            if (h.beds == 0 && h.rooms.isNotEmpty()) add("${h.name}: enter the beds in its rooms")
            if (h.takenBeds < 0) add("${h.name}: beds taken cannot be negative")
            if (h.takenBeds > h.beds) add("${h.name}: ${h.takenBeds} beds taken, but it only has ${h.beds}")
            h.classes.filter { c -> EntryClass.entries.none { it.label == c } }.forEach { add("${h.name}: \"$it\" is not a class") }
        }
    }
}
