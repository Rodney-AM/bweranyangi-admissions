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
)

/**
 * Watches the server and tells people when it needs attention, before parents notice:
 * - the disk is filling up (uploaded result slips, the database),
 * - the database does not answer,
 * - many errors in a short time,
 * - SMS keep failing (told by email, as SMS may be the thing that is down).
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
) {
    private val log = LoggerFactory.getLogger("Bweras")
    private val lastSent = mutableMapOf<String, Instant>()
    private val active = mutableSetOf<String>()

    /** Alerts sent (newest last; kept for the tests and the log) */
    val sent = mutableListOf<String>()

    fun report(): HealthReport {
        val dbOk = runCatching { transaction(db) { exec("SELECT 1") { it.next() } } }.isSuccess
        val freeMb = runCatching { diskFree() / (1024 * 1024) }.getOrDefault(-1)
        val errors = ErrorCounter.since(clock().minusSeconds(3600))
        val problems = buildList {
            if (!dbOk) add("The database does not answer")
            if (freeMb in 0 until DISK_LOW_MB) add("Only $freeMb MB of disk space left")
            if (errors.size >= ERRORS_PER_HOUR) add("${errors.size} errors in the last hour")
        }
        return HealthReport(if (problems.isEmpty()) "ok" else "attention", dbOk, freeMb, errors.size, problems)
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
        consider("sms", sms.enabled && SmsHealth.failingSince(clock().minusSeconds(3600)),
            "SMS to parents have been failing for the last hour (${SmsHealth.lastError ?: "no answer from the provider"}). Check the Africa's Talking account balance.",
            emailOnly = true)
    }

    private suspend fun consider(kind: String, problem: Boolean, text: String, emailOnly: Boolean = false) {
        val now = clock()
        if (problem) {
            val last = lastSent[kind]
            if (last != null && last.isAfter(now.minusSeconds(REPEAT_HOURS * 3600))) return
            lastSent[kind] = now
            active += kind
            send("Server needs attention: $text", emailOnly)
        } else if (kind in active) {
            active -= kind
            lastSent.remove(kind)
            send("Back to normal: the ${if (kind == "sms") "SMS" else kind} problem has cleared.", emailOnly)
        }
    }

    private suspend fun send(text: String, emailOnly: Boolean) {
        val time = ZonedDateTime.ofInstant(clock(), KAMPALA).format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
        val message = "Bweranyangi admissions ($time): $text"
        sent += message
        log.warn("ALERT {}", message)
        if (config.isDemo) return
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
    }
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
