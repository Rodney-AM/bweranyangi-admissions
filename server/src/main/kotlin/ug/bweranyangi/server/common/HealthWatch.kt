package ug.bweranyangi.server.common

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.shared.model.Sms
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentLinkedDeque

/** What /health reports: "ok", or "attention" with the reasons (an uptime monitor checks this address) */
@Serializable
data class HealthReport(
    val status: String,
    val database: Boolean,
    val diskFreeMb: Long,
    val errorsLastHour: Int,
    val problems: List<String> = emptyList(),
    /** The nightly backups and the weekly test restore, e.g. "last backup 5 h ago; test restore OK on 2026-12-14" */
    val backups: String? = null,
    /** SMS credit left at Africa's Talking, e.g. "UGX 145,320 (checked 01 Jan 09:10)" */
    val smsCredit: String? = null,
)

/**
 * Watches the server and tells people when it needs attention, before parents notice:
 * - the disk is filling up (uploaded result slips, the database),
 * - the database does not answer,
 * - many errors in a short time,
 * - SMS keep failing (told by email, as SMS may be the thing that is down),
 * - the nightly backup has not run for a day and a half, or the weekly test restore failed or stopped.
 * Each kind of alert is sent at most once every [REPEAT_HOURS] hours, and "back to normal" once it clears.
 *
 * A server cannot report that it is switched off: for that, an uptime monitor outside (UptimeRobot, free) checks
 * [HealthReport] at /health every 5 minutes; see docs/ALERTS.md.
 */
class HealthWatch(
    private val config: AppConfig,
    private val db: Database,
    private val sms: SmsService,
    private val email: EmailService,
    /** Phone numbers of the Director of Studies accounts, used when BWERAS_ALERT_PHONES is not set */
    private val directorPhones: () -> List<String>,
    private val clock: () -> Instant = { Instant.now() },
    private val diskFree: () -> Long = { File(config.dataDir).absoluteFile.let { it.mkdirs(); it.usableSpace } },
    /** The Director's "warn me below" amount for the SMS credit, UGX (0 = never) */
    private val lowCreditUgx: () -> Long = { 0 },
    /** Who tops up the SMS credit (phone, email): the low-credit warning goes to them; blank = the usual alert contacts */
    private val topUpContact: () -> Pair<String, String> = { "" to "" },
) {
    private val log = LoggerFactory.getLogger("Bweras")
    private val lastSent = mutableMapOf<String, Instant>()
    private val active = mutableSetOf<String>()

    /** Alerts sent (newest last; kept for the tests and the log) */
    val sent = mutableListOf<String>()

    /** The last SMS credit read from Africa's Talking, and when (read at most every [CREDIT_CHECK_HOURS] hours) */
    @Volatile private var credit: SmsService.Balance? = null
    @Volatile private var creditAt: Instant? = null

    private suspend fun refreshCredit() {
        if (!sms.enabled) { credit = null; return }
        val at = creditAt
        if (at != null && at.isAfter(clock().minusSeconds(CREDIT_CHECK_HOURS * 3600))) return
        creditAt = clock()
        sms.balance()?.let { credit = it }
    }

    /** The credit is below the Director's amount (only compared in Uganda shillings) */
    private fun creditLow(): Boolean {
        val c = credit ?: return false
        val limit = lowCreditUgx()
        return limit > 0 && c.currency == "UGX" && c.amount < limit
    }

    private fun creditText(): String? = credit?.let { c ->
        val time = creditAt?.let { ZonedDateTime.ofInstant(it, KAMPALA).format(DateTimeFormatter.ofPattern("dd MMM HH:mm")) }
        "${c.currency} ${"%,d".format(c.amount.toLong())}" + (time?.let { " (checked $it)" } ?: "")
    }

    fun report(): HealthReport {
        val dbOk = runCatching { transaction(db) { exec("SELECT 1") { it.next() } } }.isSuccess
        val freeMb = runCatching { diskFree() / (1024 * 1024) }.getOrDefault(-1)
        val errors = ErrorCounter.since(clock().minusSeconds(3600))
        val backup = backupState()
        val problems = buildList {
            if (!dbOk) add("The database does not answer")
            if (freeMb in 0 until DISK_LOW_MB) add("Only $freeMb MB of disk space left")
            if (errors.size >= ERRORS_PER_HOUR) add("${errors.size} errors in the last hour")
            backup?.problem?.let { add(it) }
            if (!config.isDemo && config.dataKey.isNullOrBlank()) add("Parents' ID numbers are not encrypted: set BWERAS_DATA_KEY in the host's settings")
            if (creditLow()) add("SMS credit is low: ${creditText()}. Top up the Africa's Talking account")
        }
        return HealthReport(if (problems.isEmpty()) "ok" else "attention", dbOk, freeMb, errors.size, problems, backup?.summary, creditText())
    }

    /** What the nightly backup job left in the backups folder; null when this server cannot see it */
    data class BackupState(val summary: String, val problem: String?)

    fun backupState(): BackupState? {
        val dir = config.backupDir?.let(::File)?.takeIf { it.isDirectory } ?: return null
        val now = clock()
        val backups = dir.listFiles { f -> f.name.startsWith("bweras-") && f.name.endsWith(".sql.gz") }.orEmpty()
        val newest = backups.maxOfOrNull { it.lastModified() }
        val oldest = backups.minOfOrNull { it.lastModified() }
        val check = File(dir, "restore-check.txt").takeIf { it.isFile }
        val checkLine = check?.let { runCatching { it.readText().trim() }.getOrNull() }.orEmpty()
        fun hoursSince(ms: Long) = (now.toEpochMilli() - ms) / 3_600_000
        val backupHours = newest?.let(::hoursSince)
        val checkDays = check?.lastModified()?.let { hoursSince(it) / 24 }
        val restoreOk = checkLine.split(' ').getOrNull(1) == "OK"
        val summary = buildString {
            append(if (backupHours == null) "no backup yet" else "last backup $backupHours h ago")
            append("; ")
            append(
                when {
                    check == null -> "no test restore yet"
                    restoreOk -> "test restore OK on ${checkLine.substringBefore(' ')}" +
                        (Regex("applications=(\\d+)").find(checkLine)?.let { " (${it.groupValues[1]} applications)" } ?: "")
                    else -> "last test restore FAILED on ${checkLine.substringBefore(' ')}"
                },
            )
        }
        val problem = when {
            backupHours == null -> null // the backup job has not been set up on this server
            backupHours > BACKUP_MAX_HOURS -> "No database backup for ${backupHours / 24} days (the last was $backupHours hours ago)"
            check != null && !restoreOk -> "The weekly test restore of the backup failed: ${checkLine.substringAfter(' ').take(120)}"
            check != null && checkDays != null && checkDays > RESTORE_MAX_DAYS -> "No test restore of the backup for $checkDays days"
            check == null && oldest != null && hoursSince(oldest) / 24 > RESTORE_MAX_DAYS -> "The backups have never been test-restored"
            else -> null
        }
        return BackupState(summary, problem)
    }

    /** One check (every 10 minutes from Main) */
    suspend fun check() {
        val r = report()
        consider("database", !r.database, "the database is not answering. Applications cannot be saved until it is back.")
        consider("disk", r.diskFreeMb in 0 until DISK_LOW_MB, "only ${r.diskFreeMb} MB of disk space is left. Uploads will fail when it is full.")
        val errors = ErrorCounter.since(clock().minusSeconds(3600))
        consider(
            "errors", errors.size >= ERRORS_PER_HOUR,
            "${errors.size} errors in the last hour. Latest: ${errors.lastOrNull()?.take(80) ?: "-"}",
        )
        val backup = backupState()?.problem
        consider("backup", backup != null, "${backup ?: ""}. Open the backup job (Google Cloud > Cloud Run > Jobs) to see why.", emailOnly = false)
        refreshCredit()
        SmsCredit.low = if (creditLow()) creditText() else null
        consider(
            "credit", creditLow(),
            "SMS credit is low: ${creditText()} left (warning below UGX ${"%,d".format(lowCreditUgx())}). Top up the Africa's Talking account so messages to parents keep going.",
        )
        consider("sms", sms.enabled && SmsHealth.failingSince(clock().minusSeconds(3600)),
            "SMS to parents have been failing for the last hour (${SmsHealth.lastError ?: "no answer from the provider"}). Check the Africa's Talking account balance.",
            emailOnly = true)
    }

    private suspend fun consider(kind: String, problem: Boolean, text: String, emailOnly: Boolean = false) {
        val now = clock()
        if (problem) {
            val last = lastSent[kind]
            val repeat = if (kind == "credit") 24L else REPEAT_HOURS
            if (last != null && last.isAfter(now.minusSeconds(repeat * 3600))) return
            lastSent[kind] = now
            active += kind
            send("Server needs attention: $text", emailOnly, kind)
        } else if (kind in active) {
            active -= kind
            lastSent.remove(kind)
            send(if (kind == "credit") "Back to normal: the SMS credit has been topped up (${creditText()})." else "Back to normal: the ${if (kind == "sms") "SMS" else kind} problem has cleared.", emailOnly, kind)
        }
    }

    private suspend fun send(text: String, emailOnly: Boolean, kind: String = "") {
        val time = ZonedDateTime.ofInstant(clock(), KAMPALA).format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
        val message = "Bweranyangi admissions ($time): $text"
        sent += message
        log.warn("ALERT {}", message)
        if (config.isDemo) return
        // The SMS credit warning goes to whoever tops up the credit, when the Director of Studies has named them
        val (topUpPhone, topUpEmail) = if (kind == "credit") topUpContact() else ("" to "")
        if (topUpPhone.isNotBlank() || topUpEmail.isNotBlank()) {
            if (topUpPhone.isNotBlank() && sms.enabled) sms.send(topUpPhone, Sms.limit(message), retry = false)
            if (topUpEmail.isNotBlank() && email.enabled) email.send(topUpEmail, "Bweranyangi admissions: SMS credit", "$message\n\nServer: ${config.publicUrl}")
            return
        }
        if (!emailOnly && sms.enabled) {
            val phones = config.alertPhones.ifEmpty { directorPhones() }
            phones.distinct().forEach { sms.send(it, Sms.limit(message), retry = false) }
        }
        if (email.enabled) {
            config.alertEmails.distinct().forEach { to ->
                email.send(to, "Bweranyangi admissions: " + text.substringBefore(':'), "$message\n\nServer: ${config.publicUrl}\nHealth: ${config.publicUrl}/health")
            }
        }
    }

    companion object {
        val KAMPALA: ZoneId = ZoneId.of("Africa/Kampala")
        const val DISK_LOW_MB = 1024L
        const val ERRORS_PER_HOUR = 20
        const val REPEAT_HOURS = 6L
        /** The SMS credit is read from Africa's Talking at most this often */
        const val CREDIT_CHECK_HOURS = 6L
        /** The backup runs nightly: a day and a half without one means it stopped */
        const val BACKUP_MAX_HOURS = 36L
        /** The test restore runs weekly */
        const val RESTORE_MAX_DAYS = 9L
    }
}

/** The SMS credit warning the staff portal shows (set by [HealthWatch]; null when the credit is fine or unknown) */
object SmsCredit {
    @Volatile var low: String? = null
}

/** Counts ERROR lines in the log (the last 500), for [HealthWatch] */
object ErrorCounter {
    private val events = ConcurrentLinkedDeque<Pair<Instant, String>>()

    fun add(at: Instant, message: String) {
        events.addLast(at to message)
        while (events.size > 500) events.pollFirst()
    }

    fun since(from: Instant): List<String> = events.filter { it.first.isAfter(from) }.map { it.second }

    fun clear() = events.clear()

    /** Adds the counter to the server's log (once, at start-up) */
    fun install() {
        val ctx = LoggerFactory.getILoggerFactory() as? LoggerContext ?: return
        val appender = object : AppenderBase<ILoggingEvent>() {
            override fun append(e: ILoggingEvent) {
                if (e.level.isGreaterOrEqual(Level.ERROR)) add(Instant.ofEpochMilli(e.timeStamp), e.formattedMessage ?: "")
            }
        }
        appender.context = ctx
        appender.name = "health-errors"
        appender.start()
        ctx.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).addAppender(appender)
    }
}

/** Whether SMS keep failing: recent results of SMS sends (filled by SmsService) */
object SmsHealth {
    private val results = ConcurrentLinkedDeque<Pair<Instant, Boolean>>()
    @Volatile var lastError: String? = null

    fun record(ok: Boolean, error: String?) {
        results.addLast(Instant.now() to ok)
        if (!ok) lastError = error
        while (results.size > 200) results.pollFirst()
    }

    /** At least 5 SMS since [from], and none of them went through */
    fun failingSince(from: Instant): Boolean {
        val recent = results.filter { it.first.isAfter(from) }
        return recent.size >= 5 && recent.none { it.second }
    }

    fun clear() = results.clear()
}
