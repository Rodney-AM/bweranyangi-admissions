package ug.bweranyangi.shared.model

// ============================================================================
// Admission list builder: which learners, grouped how, with which columns.
// Shared by the dashboard (to build the link) and the server (to make the
// print page, PDF, Word and Excel files). Page orientation and text size are
// chosen from the columns, so few columns print portrait and many landscape.
// ============================================================================

/** A column that can appear on a list. [width] is a relative width in characters at normal size. */
enum class ListColumn(val key: String, val label: String, val width: Int, val defaultOn: Boolean = false) {
    Number("no", "#", 4, true),
    AdmissionNo("adm", "Adm. no.", 15, true),
    Name("name", "Name", 24, true),
    Lin("lin", "LIN", 13),
    DateOfBirth("dob", "Date of birth", 11),
    Religion("rel", "Religion", 12),
    Class("class", "Class", 8, true),
    House("house", "House", 12, true),
    Room("room", "Room", 6, true),
    Results("results", "Results", 12),
    Combination("comb", "Combination", 9),
    IndexNo("index", "Index no.", 14),
    FormerSchool("school", "Former school", 22),
    Parent("parent", "Parent / guardian", 20),
    Relationship("relation", "Relationship", 10),
    Phone("phone", "Phone", 15, true),
    AltPhone("phone2", "Other phone", 15),
    ParentNin("pnin", "Parent NIN / passport (part)", 18),
    Email("email", "Email", 22),
    District("district", "District", 12),
    Fee("fee", "Commitment fee", 12),
    Receipt("receipt", "Receipt no.", 13),
    Signature("sign", "Signature", 16),
    Remarks("remarks", "Remarks", 18),
    Reported("reported", "Reported", 11),
    ;

    companion object {
        fun byKey(key: String) = entries.firstOrNull { it.key == key }
        val defaults get() = entries.filter { it.defaultOn }
    }
}

enum class ListGrouping(val key: String, val label: String) {
    None("none", "General admission list"),
    Stream("stream", "Stream lists"),
    House("house", "House lists"),
    Room("room", "Room lists (one page per room)"),
}

enum class ListSort(val key: String, val label: String) {
    Name("name", "Name (A-Z)"),
    AdmissionNo("adm", "Admission number"),
    Results("results", "Best results first"),
}

/** Which admitted learners a list includes */
enum class ListOnly(val key: String, val label: String) {
    All("all", "Every admitted learner"),
    Confirmed("confirmed", "Places confirmed (fee received)"),
    Unpaid("unpaid", "Commitment fee not yet received"),
    Overdue("overdue", "Fee overdue (past the deadline)"),
    NotReported("notreported", "Confirmed, not yet reported"),
    Reported("reported", "Reported"),
}

enum class ListFormat(val key: String, val label: String) {
    Print("html", "Print"),
    Pdf("pdf", "PDF"),
    Word("docx", "Word"),
    Excel("xlsx", "Excel"),
}

data class ListOptions(
    val grouping: ListGrouping = ListGrouping.None,
    /** Class label ("S.1") or null for every class */
    val classLabel: String? = null,
    /** Only these streams (empty = all) */
    val streams: List<String> = emptyList(),
    /** Only these houses (empty = all) */
    val houses: List<String> = emptyList(),
    val only: ListOnly = ListOnly.All,
    /** Only admitted learners still without a house and room */
    val withoutBedOnly: Boolean = false,
    val columns: List<ListColumn> = ListColumn.defaults,
    val sort: ListSort = ListSort.Name,
    /** Optional heading, e.g. "Reporting day register" */
    val title: String = "",
    /** Signature lines for the Director of Studies at the end */
    val signOff: Boolean = true,
) {
    /** Query string (without "?") - the same text the server reads back with [parse] */
    fun toQuery(): String = buildList {
        add("group=${grouping.key}")
        classLabel?.let { add("class=${enc(it)}") }
        if (streams.isNotEmpty()) add("streams=${enc(streams.joinToString(","))}")
        if (houses.isNotEmpty()) add("houses=${enc(houses.joinToString("|"))}")
        if (only != ListOnly.All) add("only=${only.key}")
        if (withoutBedOnly) add("nobed=1")
        add("cols=${columns.joinToString(",") { it.key }}")
        add("sort=${sort.key}")
        if (title.isNotBlank()) add("title=${enc(title)}")
        if (!signOff) add("sign=no")
    }.joinToString("&")

    companion object {
        fun parse(q: (String) -> String?): ListOptions = ListOptions(
            grouping = ListGrouping.entries.firstOrNull { it.key == q("group") } ?: ListGrouping.None,
            classLabel = q("class")?.takeIf { it.isNotBlank() && it != "all" },
            streams = q("streams")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            houses = q("houses")?.split("|")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
            only = ListOnly.entries.firstOrNull { it.key == q("only") } ?: ListOnly.All,
            withoutBedOnly = q("nobed") == "1",
            columns = q("cols")?.split(",")?.mapNotNull { ListColumn.byKey(it.trim()) }?.distinct()?.ifEmpty { null } ?: ListColumn.defaults,
            sort = ListSort.entries.firstOrNull { it.key == q("sort") } ?: ListSort.Name,
            title = q("title").orEmpty().take(120),
            signOff = q("sign") != "no",
        )

        private fun enc(s: String): String = buildString {
            s.encodeToByteArray().forEach { b ->
                val c = b.toInt().toChar()
                if (c.isLetterOrDigit() && b >= 0 || c in "-_.~") append(c) else append("%" + (b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
            }
        }
    }
}

/**
 * Page layout for a set of columns: portrait when they fit at a comfortable size, landscape when there are
 * many, and smaller text (never below 7.5 pt) only when even landscape is too narrow.
 */
data class ListLayout(val landscape: Boolean, val fontPt: Float, val widths: List<Float>) {
    val orientationLabel: String get() = if (landscape) "landscape" else "portrait"

    companion object {
        /** Characters that fit across A4 at 10 pt with 12 mm margins */
        private const val PORTRAIT_CHARS = 100f
        private const val LANDSCAPE_CHARS = 148f

        fun of(columns: List<ListColumn>): ListLayout {
            val total = columns.sumOf { it.width }.toFloat().coerceAtLeast(1f)
            val widths = columns.map { it.width / total }
            return when {
                total <= PORTRAIT_CHARS * 0.85f -> ListLayout(false, 11f, widths)
                total <= PORTRAIT_CHARS -> ListLayout(false, 10f, widths)
                total <= LANDSCAPE_CHARS -> ListLayout(true, 10f, widths)
                else -> ListLayout(true, (10f * LANDSCAPE_CHARS / total).coerceAtLeast(7.5f), widths)
            }
        }
    }
}
