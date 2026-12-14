package ug.bweranyangi.server.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2-SHA256 password hashing (JDK only, no extra libraries). Format: pbkdf2$iterations$salt$hash */
object Passwords {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private val random = SecureRandom()
    private val b64 = Base64.getEncoder()
    private val b64d = Base64.getDecoder()

    fun hash(password: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        return "pbkdf2$" + ITERATIONS + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(derive(password, salt, ITERATIONS))
    }

    fun verify(password: String, stored: String): Boolean {
        val parts = stored.split('$')
        if (parts.size != 4 || parts[0] != "pbkdf2") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { b64d.decode(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { b64d.decode(parts[3]) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, derive(password, salt, iterations))
    }

    private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS))
            .encoded

    /** Easy-to-read temporary password (no 0/O, 1/l confusion) */
    fun temporary(length: Int = 8): String {
        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        return (1..length).map { chars[random.nextInt(chars.length)] }.joinToString("")
    }

    /** What is stored for a session: the SHA-256 of its token, in hex (64 characters) */
    fun tokenHash(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    fun token(): String {
        val bytes = ByteArray(32).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    /** Password rule for new passwords chosen by users */
    fun problemWith(password: String): String? = when {
        password.length < 8 -> "Use at least 8 characters"
        password.none { it.isDigit() } || password.none { it.isLetter() } -> "Use both letters and numbers"
        else -> null
    }
}
