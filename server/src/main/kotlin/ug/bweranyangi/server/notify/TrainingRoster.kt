package ug.bweranyangi.server.notify

import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import org.slf4j.LoggerFactory
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.validation.ApplicationValidator

/**
 * Demo and training copies only: the people taking part in a training session. Each joins from their own phone
 * (/training) with a name, phone number and (optionally) email.
 *
 * In a demo copy, real SMS and emails go ONLY to the phones and addresses on this list, and only when an SMS
 * account or mail account is set up. Every other message (the sample applicants' made-up numbers, which may
 * belong to real people) stays on the demo phone. Every message to a participant also shows on their phone's
 * training page, so the session works before any SMS or mail account exists.
 *
 * Kept in training-people.json in the data folder, so a restart keeps the list.
 */
class TrainingRoster(dataDir: String?) {
    @Serializable
    data class Person(val id: String, val name: String, val phone: String, val email: String? = null, val joinedAt: String)

    private val log = LoggerFactory.getLogger("Training")
    private val file: File? = dataDir?.let { File(it, "training-people.json") }
    private val people = CopyOnWriteArrayList<Person>()
    private val serializer = ListSerializer(Person.serializer())

    init {
        file?.takeIf { it.exists() }?.let { f ->
            runCatching { people.addAll(BwerasJson.decodeFromString(serializer, f.readText())) }
                .onFailure { log.warn("Could not read {}: {}", f.name, it.message) }
        }
    }

    fun list(): List<Person> = people.toList()

    fun find(id: String?): Person? = id?.let { i -> people.firstOrNull { it.id == i } }

    /**
     * Adds a participant (or updates the one with the same phone number). Returns the person, or an error message
     * for the join page.
     */
    fun join(name: String, phone: String, email: String?): Result<Person> {
        val n = name.trim().take(60)
        val p = ApplicationValidator.normalisePhone(phone.trim())
        val e = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (n.length < 2) return Result.failure(IllegalArgumentException("Please type your name"))
        ApplicationValidator.contactError(p, "", e.orEmpty())?.let { return Result.failure(IllegalArgumentException(it)) }
        if (people.size >= MAX && people.none { it.phone == p }) return Result.failure(IllegalArgumentException("The training list is full ($MAX people)"))
        val existing = people.firstOrNull { it.phone == p }
        val person = Person(existing?.id ?: UUID.randomUUID().toString(), n, p, e, existing?.joinedAt ?: java.time.Instant.now().toString())
        if (existing != null) people.remove(existing)
        people += person
        save()
        log.info("Training: {} joined ({} people)", n, people.size)
        return Result.success(person)
    }

    fun remove(id: String): Boolean = people.removeIf { it.id == id }.also { if (it) save() }

    fun clear() { people.clear(); save() }

    /** May a real SMS go to this number? */
    fun allowsPhone(phone: String): Boolean {
        val p = ApplicationValidator.normalisePhone(phone.trim())
        return people.any { it.phone == p }
    }

    /** May a real email go to this address? */
    fun allowsEmail(address: String): Boolean {
        val a = address.trim().lowercase()
        return people.any { it.email == a }
    }

    private fun save() {
        val f = file ?: return
        runCatching { f.parentFile?.mkdirs(); f.writeText(BwerasJson.encodeToString(serializer, people.toList())) }
            .onFailure { log.warn("Could not save {}: {}", f.name, it.message) }
    }

    companion object {
        const val MAX = 60
    }
}
