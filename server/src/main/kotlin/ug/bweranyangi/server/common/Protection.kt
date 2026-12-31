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

/**
 * Content-Security-Policy: which sources a page may load. Every page may load only the school's own scripts, so a
 * script slipped into a page (for example through text someone typed) does not run. The portal's WebAssembly needs
 * 'wasm-unsafe-eval'; Google Fonts and the Google Maps embed on the contact page are the only outside sources.
 */
object ContentPolicy {
    private const val COMMON = "default-src 'self'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; " +
        "font-src 'self' https://fonts.gstatic.com data:; img-src 'self' data: blob: https:; media-src 'self' blob:; " +
        "connect-src 'self'; frame-src 'self' https://www.google.com; worker-src 'self' blob:; object-src 'none'; " +
        "base-uri 'self'; form-action 'self'; frame-ancestors 'self'"

    /** Every page: only scripts from the site itself, never inline */
    const val STRICT = "$COMMON; script-src 'self' 'wasm-unsafe-eval'"

    /** The portal app (Compose for Web): its generated JavaScript glue needs eval; inline scripts stay forbidden */
    const val PORTAL = "$COMMON; script-src 'self' 'wasm-unsafe-eval' 'unsafe-eval'"

    /** Staff-only and demo pages that still carry their script in the page itself */
    const val INLINE = "$COMMON; script-src 'self' 'unsafe-inline'"

    /** Pages whose script is written into the page: the gate scanner and pass check, printable lists, the demo outbox */
    private val inlinePaths = listOf("/gate-kiosk", "/pass/", "/staff/lists", "/demo/messages", "/training")

    fun forPath(path: String): String = when {
        inlinePaths.any { path == it || path.startsWith(it) } -> INLINE
        path == "/portal" || path.startsWith("/portal/") -> PORTAL
        else -> STRICT
    }

    /** Only the gate scanner page may ask for the camera (to read QR passes) */
    fun permissionsForPath(path: String): String =
        if (path == "/gate-kiosk") "camera=(self), microphone=(), geolocation=(), payment=()"
        else "camera=(), microphone=(), geolocation=(), payment=()"
}

/** Standard browser protections on every response */
fun securityHeaders(httpsSite: Boolean) = createApplicationPlugin("SecurityHeaders") {
    onCall { call ->
        val h = call.response.headers
        val path = call.request.local.uri.substringBefore('?')
        h.append("X-Content-Type-Options", "nosniff")
        h.append("Referrer-Policy", "strict-origin-when-cross-origin")
        h.append("X-Frame-Options", "SAMEORIGIN")
        h.append("Permissions-Policy", ContentPolicy.permissionsForPath(path))
        h.append("Content-Security-Policy", ContentPolicy.forPath(path))
        if (httpsSite) h.append("Strict-Transport-Security", "max-age=31536000")
    }
}
