package ug.bweranyangi.server.notify

import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.shared.school.School

/**
 * Sends email to parents through the school's mail account (SMTP): a laid-out HTML message with a plain-text copy
 * inside the same email for mail apps that cannot show HTML.
 * Turned on by SMTP_HOST, SMTP_USER and SMTP_PASSWORD (SMTP_PORT 587 = STARTTLS, 465 = SSL).
 * For Gmail / Google Workspace use smtp.gmail.com with an app password.
 */
open class EmailService(private val config: AppConfig) {
    private val log = LoggerFactory.getLogger("Email")

    open val enabled: Boolean get() = config.emailEnabled

    private val session: Session by lazy {
        val props = Properties().apply {
            put("mail.smtp.host", config.smtpHost!!)
            put("mail.smtp.port", config.smtpPort.toString())
            put("mail.smtp.auth", "true")
            if (config.smtpPort == 465) put("mail.smtp.ssl.enable", "true") else put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "20000")
            put("mail.smtp.writetimeout", "20000")
        }
        Session.getInstance(
            props,
            object : Authenticator() {
                override fun getPasswordAuthentication() = PasswordAuthentication(config.smtpUser!!, config.smtpPassword!!)
            },
        )
    }

    /** [images]: pictures carried inside the email, by content id (the HTML shows them with "cid:<id>") */
    open suspend fun send(to: String, subject: String, body: String, html: String? = null, images: Map<String, ByteArray> = emptyMap()): SmsService.Result {
        if (!enabled) return SmsService.Result(false, "Email is not set up on the server")
        // A failure that may pass (mail server unreachable or busy) is tried again twice, after 2 and 5 seconds
        var last = SmsService.Result(false, "The email could not be sent")
        for ((attempt, wait) in listOf(0L, 2_000L, 5_000L).withIndex()) {
            if (wait > 0) kotlinx.coroutines.delay(wait)
            val (result, mayPass) = sendOnce(to, subject, body, html, images)
            if (result.sent || !mayPass) return result
            last = result
            log.info("Email to {} failed (attempt {} of 3): {}", to, attempt + 1, result.error)
        }
        return last
    }

    private suspend fun sendOnce(to: String, subject: String, body: String, html: String?, images: Map<String, ByteArray>): Pair<SmsService.Result, Boolean> {
        return withContext(Dispatchers.IO) {
            try {
                val message = MimeMessage(session).apply {
                    setFrom(InternetAddress(config.mailFrom ?: config.smtpUser!!, "${School.SHORT_NAME} Admissions", "UTF-8"))
                    setRecipients(Message.RecipientType.TO, InternetAddress.parse(to.trim(), true))
                    fill(this, subject, body, html, images)
                }
                Transport.send(message)
                SmsService.Result(true, null) to false
            } catch (e: Exception) {
                log.warn("Email to {} failed: {}", to, e.message)
                // A wrong address will not get better by trying again
                val badAddress = e is jakarta.mail.internet.AddressException ||
                    (e is jakarta.mail.SendFailedException && !e.invalidAddresses.isNullOrEmpty())
                SmsService.Result(false, "The email could not be sent (${e.javaClass.simpleName})") to !badAddress
            }
        }
    }

    companion object {
        /** Subject and content: plain text, and when [html] is given an HTML copy with its pictures (see [send]) */
        fun fill(message: MimeMessage, subject: String, body: String, html: String?, images: Map<String, ByteArray>) = with(message) {
            setSubject(subject, "UTF-8")
            if (html == null) {
                setText(body, "UTF-8")
            } else {
                // Plain text first, HTML last: mail apps show the last version they can display
                setContent(
                    jakarta.mail.internet.MimeMultipart("alternative").apply {
                        addBodyPart(jakarta.mail.internet.MimeBodyPart().apply { setText(body, "UTF-8") })
                        val htmlPart = jakarta.mail.internet.MimeBodyPart().apply { setContent(html, "text/html; charset=UTF-8") }
                        val pictures = images.filterValues { it.isNotEmpty() }
                        if (pictures.isEmpty()) {
                            addBodyPart(htmlPart)
                        } else {
                            // HTML and its pictures travel together ("related"), so the badge shows without downloading anything
                            val related = jakarta.mail.internet.MimeMultipart("related").apply {
                                addBodyPart(htmlPart)
                                pictures.forEach { (id, bytes) ->
                                    addBodyPart(
                                        jakarta.mail.internet.MimeBodyPart().apply {
                                            dataHandler = jakarta.activation.DataHandler(jakarta.mail.util.ByteArrayDataSource(bytes, "image/png"))
                                            contentID = "<$id>"
                                            disposition = jakarta.mail.Part.INLINE
                                            fileName = "$id.png"
                                        },
                                    )
                                }
                            }
                            addBodyPart(jakarta.mail.internet.MimeBodyPart().apply { setContent(related) })
                        }
                    },
                )
            }
        }
    }
}
