package ug.bweranyangi.server.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.Table
import ug.bweranyangi.server.AppConfig

object ApplicationsTable : Table("applications") {
    val id = varchar("id", 64)
    val entryClass = varchar("entry_class", 8)
    val status = varchar("status", 20)
    /** Commitment fee after admission: None, Awaiting or Received */
    val feeStatus = varchar("fee_status", 20)
    val fullName = varchar("full_name", 200)
    val district = varchar("district", 100)
    val score = integer("score").nullable()
    val admissionNumber = varchar("admission_number", 60).nullable()
    val payload = text("payload")
    val createdAt = varchar("created_at", 40)
    val updatedAt = varchar("updated_at", 40)

    override val primaryKey = PrimaryKey(id)
}

/** Opens the connection pool, runs Flyway migrations and connects Exposed. */
object DatabaseFactory {
    fun init(config: AppConfig): Database {
        java.io.File(config.dataDir).mkdirs()
        val dataSource = HikariDataSource(
            HikariConfig().apply {
                jdbcUrl = config.databaseUrl
                username = config.databaseUser
                password = config.databasePassword
                maximumPoolSize = if (config.usesEmbeddedDb) 4 else 5
                if (!config.usesEmbeddedDb) {
                    // Serverless Postgres (Neon) sleeps after 5 idle minutes: keep no idle connections so it can,
                    // allow time for it to wake up, and replace connections before it closes them.
                    minimumIdle = 0
                    idleTimeout = 60_000
                    maxLifetime = 240_000
                    connectionTimeout = 20_000
                }
                isAutoCommit = false
                transactionIsolation = "TRANSACTION_READ_COMMITTED"
            },
        )
        val flyway = Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .load()
        // Migrations V1 and V9 must stay byte-for-byte as first applied (the database checks each file's checksum).
        // For a few hours in November 2026 a test copy had a long dash in their first comment changed to a short
        // hyphen; a test database that applied that copy is accepted. Any other mismatch still stops the start.
        val mismatched = runCatching { flyway.validateWithResult().invalidMigrations.orEmpty() }.getOrDefault(emptyList())
            .filter { it.errorDetails?.errorCode == org.flywaydb.core.api.CoreErrorCode.CHECKSUM_MISMATCH }
        if (mismatched.isNotEmpty() && mismatched.all { it.version == "1" || it.version == "9" }) flyway.repair()
        flyway.migrate()
        return Database.connect(dataSource)
    }
}
