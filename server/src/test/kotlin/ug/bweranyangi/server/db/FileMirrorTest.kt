package ug.bweranyangi.server.db

import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import ug.bweranyangi.server.AppConfig
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Uploaded files survive a wiped disk (Render's free plan) when BWERAS_FILES_IN_DB=true. */
class FileMirrorTest {
    private fun config(dataDir: File, pgUrl: String?) = AppConfig(
        port = 0, publicUrl = "http://localhost",
        databaseUrl = pgUrl ?: "jdbc:h2:file:${File(dataDir, "db").absolutePath.replace('\\', '/')};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        databaseUser = if (pgUrl != null) (System.getenv("TEST_PG_USER") ?: "postgres") else "sa",
        databasePassword = if (pgUrl != null) (System.getenv("TEST_PG_PASSWORD") ?: "") else "",
        dataDir = File(dataDir, "files").absolutePath, staffToken = null, demoSetting = false,
        smsUsername = null, smsApiKey = null, smsSenderId = null, filesInDb = true,
    )

    private fun roundTrip(pgUrl: String?) {
        val dir = Files.createTempDirectory("mirror").toFile()
        val cfg = config(dir, pgUrl)
        val db = DatabaseFactory.init(cfg)
        FileMirror.init(db, cfg)
        val slip = File(cfg.dataDir, "uploads/s1-2027-abc/result-slip.pdf").apply { parentFile.mkdirs() }
        val bytes = ByteArray(300_000) { (it % 251).toByte() }
        slip.writeBytes(bytes)
        FileMirror.saved(slip)
        val photo = File(cfg.dataDir, "website/news-0123456789ab/photo.jpg").apply { parentFile.mkdirs(); writeBytes(byteArrayOf(1, 2, 3)) }
        FileMirror.saved(photo)

        // The host restarts with an empty disk: files come back from the database
        File(cfg.dataDir).deleteRecursively()
        assertFalse(slip.exists())
        FileMirror.init(db, cfg)
        assertTrue(slip.exists())
        assertContentEquals(bytes, slip.readBytes())
        assertContentEquals(byteArrayOf(1, 2, 3), photo.readBytes())

        // Deleting a website item removes its stored copies too
        photo.parentFile.deleteRecursively()
        FileMirror.deleted(photo.parentFile)
        val left = transaction(db) { StoredFilesTable.selectAll().map { it[StoredFilesTable.path] } }
        assertEquals(listOf("uploads/s1-2027-abc/result-slip.pdf"), left)
        // A file outside the data folder is never stored
        FileMirror.saved(File(dir, "outside.txt").apply { writeText("x") })
        assertEquals(1, transaction(db) { StoredFilesTable.selectAll().count() })
    }

    @Test fun `ignored with the embedded database (its disk is permanent)`() {
        val dir = Files.createTempDirectory("mirror").toFile()
        val cfg = config(dir, null)
        val db = DatabaseFactory.init(cfg)
        FileMirror.init(db, cfg)
        val f = File(cfg.dataDir, "uploads/x/a.pdf").apply { parentFile.mkdirs(); writeBytes(byteArrayOf(9)) }
        FileMirror.saved(f)
        assertEquals(0, transaction(db) { StoredFilesTable.selectAll().count() })
    }

    @Test fun `files survive a wiped disk (PostgreSQL, when TEST_PG_URL is set)`() {
        val url = System.getenv("TEST_PG_URL") ?: return
        roundTrip(url)
    }
}
