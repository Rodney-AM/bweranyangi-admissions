package ug.bweranyangi.server

/**
 * Runtime settings, read from environment variables.
 * With nothing set, the server runs in DEMO mode: an embedded H2 database in ./data,
 * sample applications and demo staff accounts - for previewing on a laptop.
 * Using PostgreSQL (DATABASE_URL) switches to LIVE mode unless BWERAS_DEMO=true.
 */
data class AppConfig(
    val port: Int,
    val publicUrl: String,
    /** e.g. jdbc:postgresql://localhost:5432/bweras - empty means embedded H2 */
    val databaseUrl: String,
    val databaseUser: String,
    val databasePassword: String,
    val dataDir: String,
    /** Optional legacy shared code for the admissions API (unset = personal accounts only) */
    val staffToken: String?,
    /** Signs the 30-minute list / result-slip links (Secret Manager in production; random when unset) */
    val signingKey: String? = null,
    /** BWERAS_DEMO=true/false; unset = demo with the embedded database, live with PostgreSQL */
    val demoSetting: Boolean?,
    /** Africa's Talking SMS (https://africastalking.com) - unset = no automatic SMS */
    val smsUsername: String?,
    val smsApiKey: String?,
    /** Registered sender name, e.g. BWERANYANGI (optional) */
    val smsSenderId: String?,
    /** Outgoing email (SMTP), e.g. smtp.gmail.com port 587 with an app password - unset = no email */
    val smtpHost: String? = null,
    val smtpPort: Int = 587,
    val smtpUser: String? = null,
    val smtpPassword: String? = null,
    /** Sender address, e.g. bweranyangisss@gmail.com, the school's email (defaults to the SMTP user) */
    val mailFrom: String? = null,
    /** BWERAS_FILES_IN_DB=true: keep a copy of uploaded files in the database (hosting whose disk is wiped on restart) */
    val filesInDb: Boolean = false,
    /**
     * BWERAS_ALERT_PHONES / BWERAS_ALERT_EMAILS: who is told when the server needs attention (disk filling up, the
     * database not answering, many errors, SMS failing), comma-separated. Unset = the Director of Studies accounts'
     * phone numbers.
     */
    val alertPhones: List<String> = emptyList(),
    val alertEmails: List<String> = emptyList(),
    /** BWERAS_RESET_TWO_STEP=username: clears that account's authenticator at start-up (lost phone and codes) */
    val resetTwoStep: String? = null,
    /**
     * AT_CALLBACK_KEY: the secret part of the delivery-report address given to Africa's Talking
     * (PUBLIC_URL/api/v1/sms/delivery/KEY). Unset = delivery reports are not taken.
     */
    val smsCallbackKey: String? = null,
    /** BWERAS_BACKUP_DIR: where the nightly backup job writes (to report on it); default /data/backups when it exists */
    val backupDir: String? = null,
    /**
     * BWERAS_DATA_KEY: encrypts parents' ID numbers in the database (Secret Manager / the host's settings; at least 16
     * characters). Keep it safe and unchanged: without it the stored ID numbers cannot be read.
     */
    val dataKey: String? = null,
) {
    val emailEnabled: Boolean get() = !smtpHost.isNullOrBlank() && !smtpUser.isNullOrBlank() && !smtpPassword.isNullOrBlank()
    val usesEmbeddedDb: Boolean get() = databaseUrl.startsWith("jdbc:h2:")
    val isDemo: Boolean get() = demoSetting ?: usesEmbeddedDb
    val smsEnabled: Boolean get() = !smsUsername.isNullOrBlank() && !smsApiKey.isNullOrBlank()

    companion object {
        /** postgresql://user:password@host[:port]/db?params -> (jdbc url, user, password); null for anything else */
        fun parsePostgresUri(uri: String): Triple<String, String, String>? {
            val m = Regex("^postgres(?:ql)?://([^:/@]+):([^@]*)@([^/?]+)/([^?]+)(\\?.*)?$").matchEntire(uri.trim()) ?: return null
            val (user, password, host, db) = m.destructured
            val params = m.groupValues[5].removePrefix("?").split('&').filter { it.isNotBlank() && !it.startsWith("channel_binding") }
            val query = (if (params.none { it.startsWith("sslmode") }) params + "sslmode=require" else params).joinToString("&")
            fun dec(v: String) = java.net.URLDecoder.decode(v, Charsets.UTF_8)
            return Triple("jdbc:postgresql://$host/$db?$query", dec(user), dec(password))
        }

        fun fromEnv(): AppConfig {
            fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
            val dataDir = env("BWERAS_DATA_DIR") ?: "data"
            val port = env("PORT")?.toIntOrNull() ?: 8080
            // A Neon / Render style connection string (postgresql://user:password@host/db?sslmode=require)
            // is accepted as it is, so it can be pasted in one piece.
            val neon = env("DATABASE_URL")?.let { parsePostgresUri(it) }
            return AppConfig(
                port = port,
                // Render sets RENDER_EXTERNAL_URL to the site's own https address
                publicUrl = env("PUBLIC_URL") ?: env("RENDER_EXTERNAL_URL") ?: "http://localhost:$port",
                databaseUrl = neon?.first ?: env("DATABASE_URL")
                    ?: "jdbc:h2:file:${java.io.File(dataDir, "admissions").absolutePath.replace('\\', '/')};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE",
                databaseUser = env("DATABASE_USER") ?: neon?.second ?: "sa",
                databasePassword = env("DATABASE_PASSWORD") ?: neon?.third ?: "",
                dataDir = dataDir,
                staffToken = env("STAFF_TOKEN"),
                signingKey = env("BWERAS_SIGNING_KEY"),
                demoSetting = env("BWERAS_DEMO")?.lowercase()?.let { it == "true" || it == "1" || it == "yes" },
                smsUsername = env("AT_USERNAME"),
                smsApiKey = env("AT_API_KEY"),
                smsSenderId = env("AT_SENDER_ID"),
                smtpHost = env("SMTP_HOST"),
                smtpPort = env("SMTP_PORT")?.toIntOrNull() ?: 587,
                smtpUser = env("SMTP_USER"),
                smtpPassword = env("SMTP_PASSWORD"),
                mailFrom = env("MAIL_FROM"),
                filesInDb = env("BWERAS_FILES_IN_DB")?.lowercase().let { it == "true" || it == "1" || it == "yes" },
                alertPhones = env("BWERAS_ALERT_PHONES")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
                alertEmails = env("BWERAS_ALERT_EMAILS")?.split(',')?.map { it.trim() }?.filter { it.contains('@') }.orEmpty(),
                resetTwoStep = env("BWERAS_RESET_TWO_STEP"),
                smsCallbackKey = env("AT_CALLBACK_KEY")?.takeIf { it.length >= 16 },
                dataKey = env("BWERAS_DATA_KEY"),
                backupDir = env("BWERAS_BACKUP_DIR") ?: java.io.File(dataDir).absoluteFile.parentFile?.resolve("backups")?.takeIf { it.isDirectory }?.path,
            )
        }
    }
}
