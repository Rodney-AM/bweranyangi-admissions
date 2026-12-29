package ug.bweranyangi.server.admissions

import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import ug.bweranyangi.server.common.IdVault
import ug.bweranyangi.server.db.ApplicationsTable
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.EntryClass

class ApplicationRepository(private val db: Database) {

    /**
     * Saves an application, with a line in the change history ([ChangeHistory]) in the same transaction.
     * [history] = false only for demo data loaded at start-up.
     */
    fun save(app: Application, history: Boolean = true): Application = transaction(db) {
        val before = ApplicationsTable.select(ApplicationsTable.payload).where { ApplicationsTable.id eq app.id }.firstOrNull()?.get(ApplicationsTable.payload)
        val exists = before != null
        // The history compares plain values (ID numbers are hidden there); the database keeps them encrypted
        val plain = BwerasJson.encodeToString(Application.serializer(), IdVault.open(app))
        val json = BwerasJson.encodeToString(Application.serializer(), IdVault.seal(app))
        if (history) {
            val old = before?.let { BwerasJson.encodeToString(Application.serializer(), IdVault.open(BwerasJson.decodeFromString(Application.serializer(), it))) }
            ChangeHistory.record(
                app.id, old?.let { BwerasJson.parseToJsonElement(it) }, BwerasJson.parseToJsonElement(plain),
                ChangeHistory.whoForApplication(isNew = !exists),
            )
        }
        if (exists) {
            ApplicationsTable.update({ ApplicationsTable.id eq app.id }) {
                it[entryClass] = app.entryClass.label
                it[status] = app.status.name
                it[feeStatus] = app.commitmentFee?.status?.name ?: "None"
                it[fullName] = app.learner.fullName
                it[district] = app.guardian.district
                it[score] = app.score
                it[admissionNumber] = app.admissionNumber
                it[payload] = json
                it[updatedAt] = app.updatedAt
            }
        } else {
            ApplicationsTable.insert {
                it[id] = app.id
                it[entryClass] = app.entryClass.label
                it[status] = app.status.name
                it[feeStatus] = app.commitmentFee?.status?.name ?: "None"
                it[fullName] = app.learner.fullName
                it[district] = app.guardian.district
                it[score] = app.score
                it[admissionNumber] = app.admissionNumber
                it[payload] = json
                it[createdAt] = app.createdAt
                it[updatedAt] = app.updatedAt
            }
        }
        app
    }

    fun find(id: String): Application? = transaction(db) {
        ApplicationsTable.selectAll().where { ApplicationsTable.id eq id }.firstOrNull()?.toApplication()
    }

    fun list(classes: Collection<EntryClass>): List<Application> = transaction(db) {
        val labels = classes.map { it.label }
        ApplicationsTable.selectAll()
            .where { ApplicationsTable.entryClass inList labels }
            .map { it.toApplication() }
    }

    /** Demo mode only: removes retired sample applicants by id. Returns how many were removed. */
    fun deleteDemo(ids: Collection<String>): Int = transaction(db) {
        ids.filter { it.startsWith("demo-") }.chunked(500).sumOf { part -> ApplicationsTable.deleteWhere { ApplicationsTable.id inList part } }
    }

    /** Deletes applications for good (the clean-out). Returns how many were removed. */
    fun delete(ids: Collection<String>): Int = transaction(db) {
        ids.toList().chunked(500).sumOf { part -> ApplicationsTable.deleteWhere { ApplicationsTable.id inList part } }
    }

    fun count(): Long = transaction(db) { ApplicationsTable.selectAll().count() }

    /** Every admission number given in a class (admitted, released or not admitted later) */
    fun admissionNumbers(cls: EntryClass): List<String> = transaction(db) {
        ApplicationsTable.select(ApplicationsTable.admissionNumber)
            .where { (ApplicationsTable.entryClass eq cls.label) and (ApplicationsTable.admissionNumber.isNotNull()) }
            .mapNotNull { it[ApplicationsTable.admissionNumber] }
    }

    fun countAdmitted(cls: EntryClass): Int = transaction(db) {
        ApplicationsTable.selectAll()
            .where { (ApplicationsTable.entryClass eq cls.label) and (ApplicationsTable.admissionNumber.isNotNull()) }
            .count().toInt()
    }

    private fun ResultRow.toApplication(): Application =
        IdVault.open(BwerasJson.decodeFromString(Application.serializer(), this[ApplicationsTable.payload]))

    /**
     * Start-up: encrypts parents' ID numbers saved before encryption was switched on (no history line).
     * Returns how many applications were updated.
     */
    fun sealStoredIds(): Int {
        if (!IdVault.enabled) return 0
        val rows = transaction(db) { ApplicationsTable.select(ApplicationsTable.id, ApplicationsTable.payload).map { it[ApplicationsTable.id] to it[ApplicationsTable.payload] } }
        var n = 0
        rows.forEach { (id, payload) ->
            val app = BwerasJson.decodeFromString(Application.serializer(), payload)
            val g = app.guardian
            val plainNin = !g.nin.isNullOrBlank() && !IdVault.isEncrypted(g.nin)
            val plainPassport = !g.passport.isNullOrBlank() && !IdVault.isEncrypted(g.passport)
            if (plainNin || plainPassport) {
                val json = BwerasJson.encodeToString(Application.serializer(), IdVault.seal(app))
                transaction(db) { ApplicationsTable.update({ ApplicationsTable.id eq id }) { it[ApplicationsTable.payload] = json } }
                n++
            }
        }
        return n
    }
}
