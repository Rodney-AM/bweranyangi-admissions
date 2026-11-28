package ug.bweranyangi.server.db

import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.upsert
import org.slf4j.LoggerFactory
import ug.bweranyangi.server.AppConfig
import java.io.File
import java.time.Instant

object StoredFilesTable : Table("stored_files") {
    val path = varchar("path", 400)
    val bytes = binary("bytes")
    val updatedAt = varchar("updated_at", 40)
    override val primaryKey = PrimaryKey(path)
}

/**
 * Keeps a copy of every uploaded file in the database (BWERAS_FILES_IN_DB=true), for hosting whose disk is
 * wiped on every restart (Render's free plan). Files are still read from the data folder as usual; on start-up
 * any file that is missing there is written back from the database. Off (does nothing) by default.
 */
object FileMirror {
    private val log = LoggerFactory.getLogger("Bweras")
    private var db: Database? = null
    private var root: File = File("data")

    fun init(database: Database, config: AppConfig) {
        root = File(config.dataDir).absoluteFile
        // Only with PostgreSQL: the embedded database keeps its files on the same (permanent) disk anyway
        db = if (config.filesInDb && !config.usesEmbeddedDb) database else null
        if (db != null) restore()
    }

    private fun key(file: File): String? {
        val rel = file.absoluteFile.relativeToOrNull(root)?.invariantSeparatorsPath ?: return null
        return rel.takeIf { it.isNotBlank() && !it.startsWith("..") }
    }

    /** Call after writing [file] (under the data folder). */
    fun saved(file: File) {
        val database = db ?: return
        val k = key(file) ?: return
        val data = file.readBytes()
        transaction(database) {
            StoredFilesTable.upsert {
                it[path] = k
                it[bytes] = data
                it[updatedAt] = Instant.now().toString()
            }
        }
    }

    /** Call after deleting [fileOrFolder] (and everything in it). */
    fun deleted(fileOrFolder: File) {
        val database = db ?: return
        val k = key(fileOrFolder) ?: return
        transaction(database) {
            StoredFilesTable.deleteWhere { (StoredFilesTable.path eq k) or (StoredFilesTable.path like "$k/%") }
        }
    }

    private fun restore() {
        var written = 0
        transaction(db!!) {
            StoredFilesTable.selectAll().forEach { row ->
                val target = File(root, row[StoredFilesTable.path])
                if (!target.canonicalPath.startsWith(root.canonicalPath)) return@forEach
                if (!target.exists()) {
                    target.parentFile.mkdirs()
                    target.writeBytes(row[StoredFilesTable.bytes])
                    written++
                }
            }
        }
        log.info("Uploaded files kept in the database: {} restored to {}", written, root)
    }
}
