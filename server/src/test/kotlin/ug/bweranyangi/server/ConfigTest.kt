package ug.bweranyangi.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ConfigTest {
    @Test fun `a Neon connection string is accepted in one piece`() {
        val (url, user, pw) = AppConfig.parsePostgresUri(
            "postgresql://neondb_owner:p%40ss@ep-cool-name-123.eu-central-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require")!!
        assertEquals("jdbc:postgresql://ep-cool-name-123.eu-central-1.aws.neon.tech/neondb?sslmode=require", url)
        assertEquals("neondb_owner", user)
        assertEquals("p@ss", pw)
    }

    @Test fun `ssl is required when the string does not say`() {
        assertEquals("jdbc:postgresql://db.example.com:5432/bweras?sslmode=require",
            AppConfig.parsePostgresUri("postgres://u:p@db.example.com:5432/bweras")!!.first)
    }

    @Test fun `a JDBC address is left alone`() {
        assertNull(AppConfig.parsePostgresUri("jdbc:postgresql://localhost:5432/bweras"))
    }
}
