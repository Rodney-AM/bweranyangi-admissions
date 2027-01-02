package ug.bweranyangi.server.notify

import java.time.Instant
import org.slf4j.LoggerFactory
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.NoticeChannel
import ug.bweranyangi.shared.model.NoticeKind
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.ParentNotice

/**
 * Sends the two parent messages by SMS and (when the parent gave an address) email:
 * 1. application received - the moment the application is submitted;
 * 2. admitted - pay the commitment fee at the bank, then bring the receipt to collect the admission letter.
 * Returns one [ParentNotice] per message attempted, so the dashboard shows what went out.
 */
class ParentNotifier(
    private val sms: SmsService,
    private val email: EmailService,
    /**
     * Demo mode: every message is shown on the demo phone / inbox page. Real SMS and emails go only to the training
     * participants on [roster] (and only when an SMS or mail account is set up); never to the sample applicants.
     */
    private val simulate: Boolean = false,
    private val roster: TrainingRoster? = null,
) {
    private val log = LoggerFactory.getLogger("ParentNotifier")

    private val simulateSms get() = simulate
    private val simulateEmail get() = simulate

    /** May this message really be sent? Live: yes. Demo: only to a training participant. */
    private fun realSms(phone: String) = sms.enabled && (!simulate || roster?.allowsPhone(phone) == true)
    private fun realEmail(address: String) = email.enabled && (!simulate || roster?.allowsEmail(address) == true)

    /** True when anything is simulated (shown as a banner on the dashboard) */
    val simulated get() = simulateSms || simulateEmail
    val smsEnabled get() = sms.enabled || simulateSms
    val emailEnabled get() = email.enabled || simulateEmail
    val anyEnabled get() = smsEnabled || emailEnabled

    suspend fun applicationReceived(app: Application, trackUrl: String): List<ParentNotice> =
        send(
            app, NoticeKind.Received,
            smsText = ParentMessages.receivedSms(app, trackUrl),
            message = ParentMessages.receivedEmail(app, trackUrl),
            by = null,
        )

    suspend fun admitted(app: Application, settings: AdmissionSettings, trackUrl: String, by: String?): List<ParentNotice> =
        send(
            app, NoticeKind.Admission,
            smsText = ParentMessages.admission(app, settings, trackUrl),
            message = ParentMessages.admissionEmail(app, settings, trackUrl),
            by = by,
        )

    suspend fun waitlisted(app: Application, trackUrl: String, by: String?): List<ParentNotice> =
        send(
            app, NoticeKind.Waitlisted,
            smsText = ParentMessages.waitlistSms(app, trackUrl),
            message = ParentMessages.waitlistEmail(app, trackUrl),
            by = by,
        )

    suspend fun regret(app: Application, by: String?): List<ParentNotice> =
        send(
            app, NoticeKind.Regret,
            smsText = ParentMessages.regretSms(app),
            message = ParentMessages.regretEmail(app),
            by = by,
        )

    /** Any other message (reminders, place confirmed or released, interviews, messages to a group); either channel can be left out */
    suspend fun custom(
        app: Application, kind: NoticeKind, smsText: String, message: ug.bweranyangi.shared.model.ParentEmail, by: String?,
        sms: Boolean = true, email: Boolean = true,
    ): List<ParentNotice> = send(app, kind, smsText, message, by, sms, email)

    /** The same SMS again (an automatic retry of one that was not delivered); null when SMS is not set up */
    suspend fun smsAgain(app: Application, kind: NoticeKind, text: String, by: String): ParentNotice? {
        val phone = app.guardian.phone
        val now = Instant.now().toString()
        if (realSms(phone)) {
            val r = sms.send(phone, text)
            if (simulate) DemoOutbox.add("sms", phone, app.guardian.fullName, null, text, now, kind.label, app.id, real = true, realError = r.error)
            return ParentNotice(NoticeChannel.Sms, kind, phone, text, now, by, r.sent, r.error, providerId = r.messageId)
        }
        if (simulateSms) {
            DemoOutbox.add("sms", phone, app.guardian.fullName, null, text, now, kind.label, app.id)
            return ParentNotice(NoticeChannel.Sms, kind, phone, text, now, by, delivered = true, simulated = true)
        }
        return null
    }

    private suspend fun send(
        app: Application, kind: NoticeKind, smsText: String, message: ug.bweranyangi.shared.model.ParentEmail, by: String?,
        useSms: Boolean = true, useEmail: Boolean = true,
    ): List<ParentNotice> {
        // Every SMS is one SMS (160 characters); the messages are written to fit, this is the last check
        val smsIn = smsText
        @Suppress("NAME_SHADOWING") val smsText = ug.bweranyangi.shared.model.Sms.limit(smsIn)
        if (smsText != ug.bweranyangi.shared.model.Sms.clean(smsIn)) log.warn("{} SMS for {} was cut to one SMS", kind, app.id)
        val subject = message.subject
        val emailText = message.text
        val now = Instant.now().toString()
        val out = mutableListOf<ParentNotice>()
        if (!useSms) {
            // this message goes by email only
        } else if (realSms(app.guardian.phone)) {
            val r = sms.send(app.guardian.phone, smsText)
            if (simulate) DemoOutbox.add("sms", app.guardian.phone, app.guardian.fullName, null, smsText, now, kind.label, app.id, real = true, realError = r.error)
            out += ParentNotice(NoticeChannel.Sms, kind, app.guardian.phone, smsText, now, by, r.sent, r.error, providerId = r.messageId)
        } else if (simulateSms) {
            DemoOutbox.add("sms", app.guardian.phone, app.guardian.fullName, null, smsText, now, kind.label, app.id)
            out += ParentNotice(NoticeChannel.Sms, kind, app.guardian.phone, smsText, now, by, delivered = true, simulated = true)
        } else {
            log.info("[SMS not set up] {} for {} would go to {}: {}", kind, app.id, app.guardian.phone, smsText)
        }
        val address = app.guardian.email?.trim()?.takeIf { it.contains('@') && useEmail }
        if (address != null) {
            if (realEmail(address)) {
                val r = email.send(address, subject, emailText, EmailHtml.render(message), mapOf(EmailHtml.BADGE_ID to EmailHtml.badge))
                if (simulate) DemoOutbox.add("email", address, app.guardian.fullName, subject, emailText, now, kind.label, app.id, EmailHtml.render(message, badgeSrc = "/static/brand/email-badge.png"), real = true, realError = r.error)
                out += ParentNotice(NoticeChannel.Email, kind, address, subject, now, by, r.sent, r.error)
            } else if (simulateEmail) {
                DemoOutbox.add("email", address, app.guardian.fullName, subject, emailText, now, kind.label, app.id, EmailHtml.render(message, badgeSrc = "/static/brand/email-badge.png"))
                out += ParentNotice(NoticeChannel.Email, kind, address, subject, now, by, delivered = true, simulated = true)
            } else {
                log.info("[Email not set up] {} for {} would go to {}: {}", kind, app.id, address, subject)
            }
        }
        return out
    }
}
