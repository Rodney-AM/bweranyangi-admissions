package db.migration

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import org.slf4j.LoggerFactory

/**
 * No two applications may share an admission number: the database refuses a second one, on top of the server
 * giving out numbers one decision at a time.
 *
 * Written in code rather than SQL so a database that already holds a repeated number still starts: the rule is
 * then left off and the repeated numbers are named in the log for the office to correct.
 */
@Suppress("ClassName")
class V13__Unique_admission_numbers : BaseJavaMigration() {
    override fun migrate(context: Context) {
        val log = LoggerFactory.getLogger("Bweras")
        val repeated = mutableListOf<String>()
        context.connection.createStatement().use { st ->
            st.executeQuery(
                "SELECT admission_number FROM applications WHERE admission_number IS NOT NULL " +
                    "GROUP BY admission_number HAVING COUNT(*) > 1",
            ).use { rs -> while (rs.next()) repeated += rs.getString(1) }
        }
        if (repeated.isNotEmpty()) {
            log.warn("Admission numbers given twice, so the database rule was not added: {}. Correct them, then add the rule.", repeated.joinToString(", "))
            return
        }
        context.connection.createStatement().use { it.execute("CREATE UNIQUE INDEX applications_admission_number_uq ON applications (admission_number)") }
    }
}
