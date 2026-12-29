package ug.bweranyangi.server.admissions

import kotlinx.coroutines.asContextElement
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.update
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.model.FieldChange
import ug.bweranyangi.shared.model.HistoryEntry
import java.time.Instant

/** V14 (V22 in the full platform): one row per change */
object HistoryTable : Table("application_history") {
    val id = long("id").autoIncrement()
    val subject = varchar("subject", 64)
    val at = varchar("changed_at", 40)
    val by = varchar("by_who", 160)
    val action = varchar("summary", 300)
    val changes = text("changes")
    override val primaryKey = PrimaryKey(id)
}

/**
 * The change history: every saved change to an application, and to the admission settings, with who made it, when,
 * and each field's value before and after. Written in the same transaction as the change, so nothing is saved
 * without its history line. Kept for good; never edited.
 *
 * Who made a change is taken from the signed-in person handling the request ([Actor], set for every API call),
 * so no part of the code can forget to pass it.
 */
object ChangeHistory {
    /** The person behind the current request ("Agnes Byaruhanga (dos)"); null for the public form */
    object Actor {
        val current = ThreadLocal<String?>()
        fun element(name: String?) = current.asContextElement(name)
    }

    const val SETTINGS = "settings:admissions"
    private const val PUBLIC = "Parent (online form)"
    private const val SYSTEM = "Automatic"

    fun who(): String = Actor.current.get() ?: SYSTEM

    /** Who changed it when nobody is signed in: the parent on the public form, or the server itself */
    fun whoForApplication(isNew: Boolean): String = Actor.current.get() ?: if (isNew) PUBLIC else SYSTEM

    /** Field names as the office knows them; anything not listed is spelled out from its name */
    private val labels = mapOf(
        "status" to "Decision",
        "admissionNumber" to "Admission number",
        "decisionNote" to "Decision note",
        "stream" to "Stream", "house" to "House", "room" to "Room", "bed" to "Bed",
        "residence" to "Residence",
        "commitmentFee.status" to "Commitment fee",
        "commitmentFee.amountUgx" to "Commitment fee amount",
        "commitmentFee.dueDate" to "Fee deadline",
        "commitmentFee.receiptNumber" to "Receipt number",
        "commitmentFee.amountPaidUgx" to "Amount paid",
        "commitmentFee.paidOn" to "Date paid",
        "commitmentFee.recordedBy" to "Fee recorded by",
        "learner.fullName" to "Learner's name",
        "learner.dateOfBirth" to "Date of birth",
        "learner.lin" to "LIN",
        "guardian.fullName" to "Parent's name",
        "guardian.phone" to "Parent's phone",
        "guardian.email" to "Parent's email",
        "guardian.nin" to "Parent's NIN",
        "guardian.passport" to "Parent's passport number",
        "guardian.idToFollow" to "Parent's ID to follow",
        "ple.indexNumber" to "PLE index number",
        "uce.indexNumber" to "UCE index number",
        "reportedAt" to "Reported on",
        "released.reason" to "Place released",
        "interview.date" to "Interview date",
        "interview.outcome" to "Interview result",
        "parentNotified" to "Parent told",
        // Admission settings
        "oLevelFeeUgx" to "O-level commitment fee", "aLevelFeeUgx" to "A-level commitment fee",
        "daysToPay" to "Days to pay", "deadline" to "Fee deadline (fixed date)", "closingDate" to "Closing date",
        "bankName" to "Bank", "accountName" to "Account name", "accountNumber" to "Account number", "branch" to "Branch",
        "autoNotify" to "Tell parents automatically", "reminderDaysBefore" to "Reminder days before the deadline",
        "smsCostUgx" to "SMS price",
    )

    /** Not shown: when the record was saved (the history line has the time) and the message log (summarised) */
    private val skipped = setOf("updatedAt", "notices", "documentPath", "documentName", "documentType")

    private fun words(camel: String) = camel.replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase()

    private fun label(path: String): String =
        labels[path] ?: path.split('.').joinToString(" - ") { words(it) }.replaceFirstChar { it.uppercase() }

    private fun flatten(e: JsonElement?, prefix: String, out: MutableMap<String, String?>) {
        when (e) {
            null, JsonNull -> if (prefix.isNotEmpty()) out[prefix] = null
            is JsonObject -> e.forEach { (k, v) -> flatten(v, if (prefix.isEmpty()) k else "$prefix.$k", out) }
            is JsonArray -> out[prefix] = e.joinToString(", ") { (it as? JsonPrimitive)?.content ?: it.toString() }.take(200)
            is JsonPrimitive -> out[prefix] = e.content.take(200)
        }
    }

    /** Parents' ID numbers: the history shows only the start and end (like staff screens) */
    private val hiddenIds = setOf("guardian.nin", "guardian.passport")

    private fun hideIds(m: MutableMap<String, String?>) = hiddenIds.forEach { k -> if (m.containsKey(k)) m[k] = ug.bweranyangi.shared.model.ParentIds.mask(m[k]) }

    /** Field by field: what changed between two saved versions (null old = new record) */
    fun diff(old: JsonElement?, new: JsonElement): List<FieldChange> {
        val a = mutableMapOf<String, String?>().also { flatten(old, "", it) }.also(::hideIds)
        val b = mutableMapOf<String, String?>().also { flatten(new, "", it) }.also(::hideIds)
        return (a.keys + b.keys).distinct()
            .filter { k -> skipped.none { k == it || k.startsWith("$it.") } }
            .filter { k -> (a[k] ?: "") != (b[k] ?: "") }
            .sortedBy { k -> labels.keys.indexOf(k).let { if (it < 0) Int.MAX_VALUE else it } }
            .map { k -> FieldChange(label(k), a[k]?.takeIf { it.isNotEmpty() }, b[k]?.takeIf { it.isNotEmpty() }) }
    }

    private fun count(e: JsonElement?, field: String) = ((e as? JsonObject)?.get(field) as? JsonArray)?.size ?: 0

    /** The one-line summary of a change */
    fun summary(old: JsonElement?, new: JsonElement, changes: List<FieldChange>, first: String = "Application received"): String {
        if (old == null) return first
        val status = changes.firstOrNull { it.label == "Decision" }
        val fee = changes.firstOrNull { it.label == "Commitment fee" }
        val sent = count(new, "notices") - count(old, "notices")
        val parts = buildList {
            status?.let { add("Decision: ${value(it.before)} to ${value(it.after)}") }
            fee?.let { add("Commitment fee: ${value(it.before)} to ${value(it.after)}") }
            changes.filter { it !== status && it !== fee }.map { it.label }.distinct().takeIf { it.isNotEmpty() }?.let {
                add((if (it.size > 4) it.take(4) + "${it.size - 4} more" else it).joinToString(", ") + " changed")
            }
            if (sent > 0) add("$sent message${if (sent == 1) "" else "s"} to the parent")
        }
        return parts.joinToString("; ").ifEmpty { "Saved, no change" }.take(300)
    }

    private fun value(v: String?) = when (v) {
        null -> "none"
        "UnderReview" -> "Under review"
        "Rejected" -> "Not admitted"
        "Waitlisted" -> "Waiting list"
        "NotDue", "None" -> "not due"
        else -> v.replace(Regex("([a-z])([A-Z])"), "$1 $2")
    }

    /** Called inside the transaction that saves the change */
    fun record(subject: String, old: JsonElement?, new: JsonElement, by: String, first: String = "Application received") {
        val changes = diff(old, new)
        val action = summary(old, new, changes, first)
        if (old != null && changes.isEmpty() && count(new, "notices") == count(old, "notices")) return
        HistoryTable.insert {
            it[HistoryTable.subject] = subject
            it[at] = Instant.now().toString()
            it[HistoryTable.by] = by.take(160)
            it[HistoryTable.action] = action
            it[HistoryTable.changes] = BwerasJson.encodeToString(ListSerializer(FieldChange.serializer()), changes.take(60))
        }
    }

    /** Newest first */
    /** A history line with no field change, e.g. "Parent's ID number viewed" */
    fun note(db: Database, subject: String, by: String, action: String) = transaction(db) {
        HistoryTable.insert {
            it[HistoryTable.subject] = subject
            it[at] = Instant.now().toString()
            it[HistoryTable.by] = by.take(160)
            it[HistoryTable.action] = action.take(300)
            it[HistoryTable.changes] = "[]"
        }
    }

    /** Removes the history of deleted applications */
    fun forget(db: Database, subjects: Collection<String>) = transaction(db) {
        subjects.toList().chunked(500).forEach { part -> HistoryTable.deleteWhere { HistoryTable.subject inList part } }
    }

    fun list(db: Database, subject: String, limit: Int = 300): List<HistoryEntry> = transaction(db) {
        HistoryTable.selectAll().where { HistoryTable.subject eq subject }
            .orderBy(HistoryTable.id, SortOrder.DESC).limit(limit)
            .map {
                HistoryEntry(
                    it[HistoryTable.at], it[HistoryTable.by], it[HistoryTable.action],
                    runCatching { BwerasJson.decodeFromString(ListSerializer(FieldChange.serializer()), it[HistoryTable.changes]) }.getOrDefault(emptyList()),
                )
            }
    }
}

/**
 * Start-up: hides parents' ID numbers in history lines written before they were hidden (only the start and end are
 * kept). Returns how many lines were changed.
 */
fun hideIdsInOldHistory(db: org.jetbrains.exposed.sql.Database): Int {
    val labels = setOf("Parent's NIN", "Parent's passport number", "Guardian - nin", "Guardian - passport")
    val rows = org.jetbrains.exposed.sql.transactions.transaction(db) {
        HistoryTable.select(HistoryTable.id, HistoryTable.changes)
            .where { (HistoryTable.changes like "%Parent's NIN%") or (HistoryTable.changes like "%Guardian - nin%") or (HistoryTable.changes like "%passport%") }
            .map { it[HistoryTable.id] to it[HistoryTable.changes] }
    }
    var n = 0
    rows.forEach { (id, text) ->
        val changes = runCatching { BwerasJson.decodeFromString(ListSerializer(FieldChange.serializer()), text) }.getOrNull() ?: return@forEach
        val hidden = changes.map { c ->
            if (c.label in labels) c.copy(before = ug.bweranyangi.shared.model.ParentIds.mask(c.before), after = ug.bweranyangi.shared.model.ParentIds.mask(c.after)) else c
        }
        if (hidden != changes) {
            org.jetbrains.exposed.sql.transactions.transaction(db) {
                HistoryTable.update({ HistoryTable.id eq id }) { it[HistoryTable.changes] = BwerasJson.encodeToString(ListSerializer(FieldChange.serializer()), hidden) }
            }
            n++
        }
    }
    return n
}
