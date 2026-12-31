package ug.bweranyangi.server.notify

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import org.slf4j.LoggerFactory
import ug.bweranyangi.server.AppConfig

/**
 * Sends SMS through Africa's Talking (works with MTN and Airtel numbers in Uganda).
 * Turned on by the AT_USERNAME and AT_API_KEY environment variables; AT_SENDER_ID is optional.
 * The username "sandbox" uses the free test environment (messages appear in the simulator only).
 * Without keys nothing is sent and the admissions office tells parents themselves.
 */
open class SmsService(private val config: AppConfig) {
    private val log = LoggerFactory.getLogger("Sms")
    private val client by lazy { HttpClient(CIO) { expectSuccess = false } }

    open val enabled: Boolean get() = config.smsEnabled

    /** Result of one send: [error] is null when the provider accepted the message; [messageId] matches its delivery report */
    data class Result(val sent: Boolean, val error: String?, val messageId: String? = null)

    /**
     * Sends one SMS. With [retry], a failure that may pass (no connection, the provider busy or down) is tried again
     * twice, after 1 and 3 seconds; a refusal of the message itself (a wrong number) is not. Texts sent while someone
     * waits at the gate go without retries.
     */
    open suspend fun send(to: String, text: String, retry: Boolean = true): Result {
        var last = Result(false, "SMS is not set up on the server")
        for ((attempt, wait) in (if (retry) listOf(0L, 1_000L, 3_000L) else listOf(0L)).withIndex()) {
            if (wait > 0) kotlinx.coroutines.delay(wait)
            val (result, mayPass) = sendOnce(to, text)
            if (enabled) ug.bweranyangi.server.common.SmsHealth.record(result.sent, result.error)
            if (result.sent || !mayPass) return result
            last = result
            log.info("SMS to {} failed (attempt {} of 3): {}", to, attempt + 1, result.error)
        }
        return last
    }

    /** {"SMSMessageData":{"Recipients":[{"status":"Success","messageId":"ATXid_..."}]}} -> ATXid_... */
    internal fun messageId(body: String): String? = Regex("\"messageId\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)

    private suspend fun sendOnce(to: String, text: String): Pair<Result, Boolean> {
        if (!enabled) return Result(false, "SMS is not set up on the server") to false
        // One SMS each: at most 160 characters of the SMS alphabet (see Sms)
        val message = ug.bweranyangi.shared.model.Sms.limit(text)
        val username = config.smsUsername!!
        val host = if (username == "sandbox") "api.sandbox.africastalking.com" else "api.africastalking.com"
        return try {
            val response = client.submitForm(
                url = "https://$host/version1/messaging",
                formParameters = parameters {
                    append("username", username)
                    append("to", to)
                    append("message", message)
                    config.smsSenderId?.let { append("from", it) }
                },
            ) {
                header("apiKey", config.smsApiKey!!)
                header(HttpHeaders.Accept, "application/json")
            }
            val body = response.bodyAsText()
            // Accepted messages report "Success" for the recipient
            if (response.status.isSuccess() && body.contains("\"Success\"")) {
                Result(true, null, messageId(body)) to false
            } else {
                log.warn("SMS to {} not accepted: {} {}", to, response.status, body.take(300))
                val busy = response.status.value == 429 || response.status.value >= 500
                Result(false, "The SMS provider did not accept the message (${response.status.value})") to busy
            }
        } catch (e: Exception) {
            log.warn("SMS to {} failed: {}", to, e.message)
            Result(false, "Could not reach the SMS provider") to true
        }
    }
}
