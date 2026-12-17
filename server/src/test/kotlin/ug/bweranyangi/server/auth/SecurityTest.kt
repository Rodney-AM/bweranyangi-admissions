package ug.bweranyangi.server.auth

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.common.ContentPolicy
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.shared.account.CreateUserRequest
import ug.bweranyangi.shared.account.Role

class SecurityTest {
    private fun db(): Database {
        val dir = Files.createTempDirectory("sec").toFile()
        val cfg = AppConfig(
            port = 0, publicUrl = "http://localhost",
            databaseUrl = "jdbc:h2:file:${File(dir, "db").absolutePath.replace('\\', '/')};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
            databaseUser = "sa", databasePassword = "", dataDir = dir.absolutePath, staffToken = null, demoSetting = false,
            smsUsername = null, smsApiKey = null, smsSenderId = null,
        )
        return DatabaseFactory.init(cfg)
    }

    private fun storedTokens(db: Database) = transaction(db) { SessionsTable.selectAll().map { it[SessionsTable.token] } }

    @Test fun `the database keeps only a fingerprint of each sign-in, never the key itself`() {
        val db = db()
        val auth = AuthService(db)
        auth.create(CreateUserRequest("admissions", "Admissions", Role.Admissions), "pw-12345678")
        val token = auth.login("admissions", "pw-12345678").token
        val stored = storedTokens(db)
        assertEquals(listOf(Passwords.tokenHash(token)), stored)
        assertFalse(stored.contains(token))
        assertEquals(64, stored.single().length)
        // The key works; the fingerprint copied from the database does not
        assertEquals("admissions", auth.userForToken(token)?.username)
        assertNull(auth.userForToken(stored.single()))
        auth.logout(token)
        assertNull(auth.userForToken(token))
        assertTrue(storedTokens(db).isEmpty())
    }

    @Test fun `a session saved before this change keeps working and is switched to a fingerprint`() {
        val db = db()
        val auth = AuthService(db)
        auth.create(CreateUserRequest("0772000111", "Parent", Role.Parent), "pw-12345678")
        val user = auth.byUsername("+256772000111") ?: auth.byUsername("0772000111")
        assertNotNull(user)
        val old = Passwords.token()
        transaction(db) {
            SessionsTable.insert {
                it[token] = old
                it[userId] = user.id
                it[expiresAt] = System.currentTimeMillis() + 60_000
            }
        }
        assertEquals(user.id, auth.userForToken(old)?.id)
        assertEquals(listOf(Passwords.tokenHash(old)), storedTokens(db))
        assertEquals(user.id, auth.userForToken(old)?.id)
    }

    @Test fun `pages may run only the site's own scripts, and only the gate scanner may use the camera`() {
        for (path in listOf("/", "/apply/s1", "/basic/apply/s1", "/portal/", "/portal/portal.js", "/api/v1/admissions")) {
            val csp = ContentPolicy.forPath(path)
            assertTrue("script-src 'self' 'wasm-unsafe-eval'" in csp, path)
            assertFalse("'unsafe-inline'" in csp.substringAfter("script-src"), path)
            assertTrue("object-src 'none'" in csp && "frame-ancestors 'self'" in csp, path)
            assertTrue("camera=()" in ContentPolicy.permissionsForPath(path), path)
        }
        assertFalse("'unsafe-eval'" in ContentPolicy.forPath("/apply/s1"))
        assertTrue("'unsafe-eval'" in ContentPolicy.forPath("/portal/"))
        assertTrue("script-src 'self' 'unsafe-inline'" in ContentPolicy.forPath("/gate-kiosk"))
        assertTrue("camera=(self)" in ContentPolicy.permissionsForPath("/gate-kiosk"))
        assertTrue("camera=()" in ContentPolicy.permissionsForPath("/pass/abc"))
    }
}
