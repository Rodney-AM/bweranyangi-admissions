package ug.bweranyangi.server.common

import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.plugins.origin
import java.util.concurrent.ConcurrentHashMap

/**
 * The visitor's real address. On Google Cloud Run the request arrives through Google's front end, which
 * appends the caller's address as the LAST entry of X-Forwarded-For (earlier entries can be typed by anyone).
 * Elsewhere (a laptop, the office PC) the direct connection address is used.
 */
fun ApplicationCall.clientIp(): String {
    if (BehindCloudRun) {
        request.headers[HttpHeaders.XForwardedFor]?.split(',')?.map { it.trim() }?.lastOrNull { it.isNotEmpty() }?.let { return it }
    }
    return request.origin.remoteHost
}

/** Cloud Run sets K_SERVICE for every container it runs */
val BehindCloudRun: Boolean = !System.getenv("K_SERVICE").isNullOrBlank()

/**
 * Counts requests per key (usually the visitor's address) in a sliding window.
 * Kept in memory: each server instance counts on its own, which is enough at the school's size
 * (Cloud Run runs at most 3 instances) and costs no database calls.
 */
class RateLimiter(private val max: Int, private val windowMillis: Long) {
    private val hits = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun allow(key: String, now: Long = System.currentTimeMillis()): Boolean {
        if (hits.size > 20_000) prune(now)
        val q = hits.computeIfAbsent(key) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && now - q.first() > windowMillis) q.removeFirst()
            if (q.size >= max) return false
            q.addLast(now)
            return true
        }
    }

    /** True when [key] has used up its allowance (without counting this check) */
    fun isBlocked(key: String, now: Long = System.currentTimeMillis()): Boolean {
        val q = hits[key] ?: return false
        synchronized(q) {
            while (q.isNotEmpty() && now - q.first() > windowMillis) q.removeFirst()
            return q.size >= max
        }
    }

    /** Counts one use for [key], e.g. after an application was actually saved */
    fun record(key: String, now: Long = System.currentTimeMillis()) {
        if (hits.size > 20_000) prune(now)
        val q = hits.computeIfAbsent(key) { ArrayDeque() }
        synchronized(q) { q.addLast(now) }
    }

    private fun prune(now: Long) {
        hits.entries.removeIf { (_, q) -> synchronized(q) { q.isEmpty() || now - q.last() > windowMillis } }
    }
}

/** Limits for the public forms. A school café or office shares one address, so these are generous. */
object PublicLimits {
    /** Online and basic-phone applications: each one can send an SMS, which costs money */
    val applications = RateLimiter(max = 20, windowMillis = 60 * 60_000L)
    /** Application tracking (reference + phone) */
    val tracking = RateLimiter(max = 40, windowMillis = 10 * 60_000L)
    /** Contact form */
    val contact = RateLimiter(max = 10, windowMillis = 60 * 60_000L)
    const val BUSY_MESSAGE = "Too many attempts from this connection. Please wait a few minutes and try again, or call the school."
}

/** Standard browser protections on every response */
fun securityHeaders(httpsSite: Boolean) = createApplicationPlugin("SecurityHeaders") {
    onCall { call ->
        val h = call.response.headers
        h.append("X-Content-Type-Options", "nosniff")
        h.append("Referrer-Policy", "strict-origin-when-cross-origin")
        h.append("X-Frame-Options", "SAMEORIGIN")
        h.append("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()")
        if (httpsSite) h.append("Strict-Transport-Security", "max-age=31536000")
    }
}
