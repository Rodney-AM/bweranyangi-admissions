package ug.bweranyangi.server.auth

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Codes from an authenticator app (Google Authenticator, Microsoft Authenticator): 6 digits that change every
 * 30 seconds, worked out from a shared key (RFC 6238). The app needs no network or SMS on the phone.
 */
object Totp {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private val random = SecureRandom()

    /** A new 160-bit key, in base 32 (what the apps take) */
    fun newSecret(): String = base32(ByteArray(20).also(random::nextBytes))

    fun base32(bytes: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                sb.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
        }
        if (bits > 0) sb.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        return sb.toString()
    }

    private fun decode(secret: String): ByteArray {
        val clean = secret.uppercase().filter { it in ALPHABET }
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in clean) {
            buffer = (buffer shl 5) or ALPHABET.indexOf(c)
            bits += 5
            if (bits >= 8) {
                out.write((buffer shr (bits - 8)) and 0xff)
                bits -= 8
            }
        }
        return out.toByteArray()
    }

    /** The code for a 30-second step */
    fun code(secret: String, step: Long): String {
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(decode(secret), "HmacSHA1")) }
        val h = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array())
        val o = h.last().toInt() and 0x0f
        val n = ((h[o].toInt() and 0x7f) shl 24) or ((h[o + 1].toInt() and 0xff) shl 16) or ((h[o + 2].toInt() and 0xff) shl 8) or (h[o + 3].toInt() and 0xff)
        return (n % 1_000_000).toString().padStart(6, '0')
    }

    /** Right now, or 30 seconds either side (a phone clock a little off) */
    fun matches(secret: String, code: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val c = code.filter { it.isDigit() }
        if (c.length != 6) return false
        val step = nowMillis / 30_000
        return (-1..1).any { java.security.MessageDigest.isEqual(code(secret, step + it).toByteArray(), c.toByteArray()) }
    }

    /** What the app reads from the QR code */
    fun uri(secret: String, account: String): String {
        val issuer = "Bweranyangi Admissions"
        fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")
        return "otpauth://totp/${enc("$issuer:$account")}?secret=$secret&issuer=${enc(issuer)}&algorithm=SHA1&digits=6&period=30"
    }

    /** The QR code as rows of '1' (dark) and '0', with a quiet border, for the app to draw */
    fun qr(text: String): List<String> {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2))
        return (0 until m.height).map { y -> buildString { for (x in 0 until m.width) append(if (m[x, y]) '1' else '0') } }
    }

    /** "ABCD EFGH …" for typing by hand */
    fun grouped(secret: String) = secret.chunked(4).joinToString(" ")

    /** Ten one-time recovery codes like 4K7Q-9MXT (no 0/O or 1/I to mix up) */
    fun recoveryCodes(): List<String> {
        val letters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return List(10) { (1..8).map { letters[random.nextInt(letters.length)] }.joinToString("").let { "${it.take(4)}-${it.drop(4)}" } }
    }

    fun normaliseRecovery(code: String) = code.uppercase().filter { it.isLetterOrDigit() }
}

/** Sign-ins waiting for the code: the password was right a moment ago (kept 5 minutes, 5 tries) */
class TwoStepChallenges {
    data class Pending(val userId: String, val setupSecret: String?, val expires: Long, var tries: Int = 0)

    private val pending = ConcurrentHashMap<String, Pending>()

    fun open(userId: String, setupSecret: String?, now: Long = System.currentTimeMillis()): String {
        pending.entries.removeIf { it.value.expires < now }
        val id = Passwords.token()
        pending[id] = Pending(userId, setupSecret, now + MINUTES * 60_000L)
        return id
    }

    fun get(id: String, now: Long = System.currentTimeMillis()): Pending? = pending[id]?.takeIf { it.expires >= now }

    fun close(id: String) {
        pending.remove(id)
    }

    companion object {
        const val MINUTES = 5
        const val TRIES = 5
    }
}
