package ug.bweranyangi.server.common

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.slf4j.LoggerFactory
import ug.bweranyangi.shared.model.Application

/**
 * Parents' ID numbers (NIN / passport) are kept encrypted in the database (AES-256-GCM), so a copy of the database or
 * a backup on its own does not show them.
 *
 * The key comes from BWERAS_DATA_KEY (Secret Manager / the host's settings, never in the code). Keep it safe and the
 * same across deploys: without it the stored ID numbers cannot be read again. In demo mode with no key, a key file is
 * made in the data folder. On the live site with no key, IDs are stored as before and the health check warns.
 */
object IdVault {
    private const val PREFIX = "enc1:"
    private val log = LoggerFactory.getLogger(IdVault::class.java)
    private val random = SecureRandom()
    private var key: SecretKeySpec? = null

    val enabled: Boolean get() = key != null

    fun configure(secret: String?, dataDir: String, demo: Boolean) {
        val text = secret?.takeIf { it.length >= 16 } ?: if (demo) demoKey(dataDir) else null
        key = text?.let { SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()), "AES") }
        if (key == null) log.warn("BWERAS_DATA_KEY is not set: parents' ID numbers are stored without encryption. Set it in the host's settings (Secret Manager).")
    }

    /** For tests */
    fun configureForTest(secret: String?) {
        key = secret?.let { SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()), "AES") }
    }

    private fun demoKey(dataDir: String): String {
        val f = File(dataDir, "id-key.txt")
        if (f.isFile) return f.readText().trim()
        val k = Base64.getEncoder().encodeToString(ByteArray(32).also(random::nextBytes))
        f.parentFile?.mkdirs()
        f.writeText(k)
        return k
    }

    fun isEncrypted(value: String?): Boolean = value?.startsWith(PREFIX) == true

    fun encrypt(value: String?): String? {
        val k = key ?: return value
        if (value.isNullOrBlank() || isEncrypted(value)) return value
        val iv = ByteArray(12).also(random::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)) }
        return PREFIX + Base64.getEncoder().withoutPadding().encodeToString(iv + c.doFinal(value.toByteArray()))
    }

    /** The plain value; a value that cannot be read (the key changed) comes back as null with a warning */
    fun decrypt(value: String?): String? {
        if (!isEncrypted(value)) return value
        val k = key ?: return null.also { log.warn("A parent's ID number is encrypted but BWERAS_DATA_KEY is not set") }
        return runCatching {
            val raw = Base64.getDecoder().decode(value!!.removePrefix(PREFIX))
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, raw, 0, 12)) }
            String(c.doFinal(raw, 12, raw.size - 12))
        }.getOrElse { log.warn("A parent's ID number could not be read: BWERAS_DATA_KEY differs from the one it was saved with"); null }
    }

    /** As stored in the database */
    fun seal(app: Application): Application =
        if (!enabled) app else app.copy(guardian = app.guardian.copy(nin = encrypt(app.guardian.nin), passport = encrypt(app.guardian.passport)))

    /** As read from the database */
    fun open(app: Application): Application =
        if (!isEncrypted(app.guardian.nin) && !isEncrypted(app.guardian.passport)) app
        else app.copy(guardian = app.guardian.copy(nin = decrypt(app.guardian.nin), passport = decrypt(app.guardian.passport)))
}
