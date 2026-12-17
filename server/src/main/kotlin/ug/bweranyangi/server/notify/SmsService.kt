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
class SmsService(private val config: AppConfig) {
    private val log = LoggerFactory.getLogger("Sms")
    private val client by lazy { HttpClient(CIO) { expectSuccess = false } }

    val enabled: Boolean get() = config.smsEnabled

    /** Result of one send: [error] is null when the provider accepted the message */
    data class Result(val sent: Boolean, val error: String?)

    suspend fun send(to: String, text: String): Result {
        if (!enabled) return Result(false, "SMS is not set up on the server")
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
                Result(true, null)
            } else {
                log.warn("SMS to {} not accepted: {} {}", to, response.status, body.take(300))
                Result(false, "The SMS provider did not accept the message (${response.status.value})")
            }
        } catch (e: Exception) {
            log.warn("SMS to {} failed", to, e)
            Result(false, "Could not reach the SMS provider")
        }
    }
}
