package ug.bweranyangi.server.auth

import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall
import java.time.Instant
import java.util.UUID
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.account.CreateUserRequest
import ug.bweranyangi.shared.account.CreatedUser
import ug.bweranyangi.shared.account.LoginResponse
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.STAFF_IDLE_MINUTES
import ug.bweranyangi.shared.account.SignInEvent
import ug.bweranyangi.shared.account.AccessArea
import ug.bweranyangi.shared.account.AccessEvent
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.account.TwoStepChallenge
import ug.bweranyangi.shared.validation.ApplicationValidator

object UsersTable : Table("users") {
    val id = varchar("id", 64)
    val username = varchar("username", 80)
    val passwordHash = varchar("password_hash", 255)
    val role = varchar("role", 20)
    val fullName = varchar("full_name", 200)
    val classLabel = varchar("class_label", 8).nullable()
    val active = bool("active")
    val mustChangePassword = bool("must_change_password")
    val payload = text("payload")
    val createdAt = varchar("created_at", 40)
    /** Two-step sign-in (V15): the authenticator key, and fingerprints of the unused recovery codes */
    val totpSecret = varchar("totp_secret", 64).nullable()
    val recoveryCodes = text("recovery_codes").nullable()
    override val primaryKey = PrimaryKey(id)
}

object SessionsTable : Table("sessions") {
    val token = varchar("token", 100)
    val userId = varchar("user_id", 64)
    val expiresAt = long("expires_at")
    override val primaryKey = PrimaryKey(token)
}

object SignInLogTable : Table("signin_log") {
    val id = varchar("id", 64)
    val userId = varchar("user_id", 64).nullable()
    val username = varchar("username", 80)
    val fullName = varchar("full_name", 200).nullable()
    val role = varchar("role", 20).nullable()
    val success = bool("success")
    val reason = varchar("reason", 120).nullable()
    val ip = varchar("ip", 64).nullable()
    val device = varchar("device", 200).nullable()
    val at = varchar("at", 40)
    override val primaryKey = PrimaryKey(id)
}

object AccessLogTable : Table("access_log") {
    val id = varchar("id", 64)
    val userId = varchar("user_id", 64)
    val username = varchar("username", 80)
    val fullName = varchar("full_name", 200).nullable()
    val role = varchar("role", 20).nullable()
    val area = varchar("area", 30)
    val allowed = bool("allowed")
    val ip = varchar("ip", 64).nullable()
    val device = varchar("device", 200).nullable()
    val at = varchar("at", 40)
    override val primaryKey = PrimaryKey(id)
}

class AuthException(message: String) : Exception(message)

/** Where a sign-in came from (for the sign-in log) */
data class SignInSource(val ip: String?, val userAgent: String?)

/**
 * Accounts and sessions for the whole platform. Passwords are PBKDF2-hashed; sessions are random
 * bearer tokens: 30 days for students and parents, and for staff only until they have been
 * inactive for STAFF_IDLE_MINUTES. Every sign-in attempt is written to the sign-in log. Parents sign in with their phone number, students with their
 * admission number, staff with a username.
 */
/** Sign-in guessing protection (see AuthService.lockoutMessage) */
const val MAX_FAILURES_PER_ACCOUNT = 8
const val MAX_FAILURES_PER_ADDRESS = 30
const val LOCK_MINUTES = 15
private const val LOCKED_REASON = "Blocked: too many attempts"

class AuthService(
    private val db: Database,
    /** Accounts that need a code from an authenticator app after the password (the Director of Studies, live site) */
    private val twoStepFor: (UserProfile) -> Boolean = { false },
) {
    private val challenges = TwoStepChallenges()

    /** Students and parents stay signed in on their own phones */
    private val longSessionMillis = 30L * 24 * 60 * 60 * 1000
    /** Staff are signed out after a short time without activity (shared office / library computers) */
    private val staffIdleMillis = STAFF_IDLE_MINUTES * 60_000L

    private fun sessionLength(user: UserProfile) = if (user.usesShortSessions) staffIdleMillis else longSessionMillis

    /** Parents may type 0772…; stored usernames for parents are +256… */
    fun normaliseUsername(raw: String): String {
        val t = raw.trim()
        val digits = t.filter { it.isDigit() }
        return if (t.isNotEmpty() && t.all { it.isDigit() || it == '+' || it == ' ' } && digits.length in 9..12) {
            ApplicationValidator.normalisePhone(t)
        } else {
            t.uppercase().takeIf { it.startsWith("BGS/") } ?: t.lowercase()
        }
    }

    fun login(username: String, password: String, source: SignInSource = SignInSource(null, null)): LoginResponse {
        val name = normaliseUsername(username)
        lockoutMessage(name, source.ip)?.let { message ->
            logSignIn(null, name, false, LOCKED_REASON, source)
            throw AuthException(message)
        }
        val row = transaction(db) {
            UsersTable.selectAll().where { UsersTable.username eq name }.firstOrNull()
        }
        if (row == null) {
            logSignIn(null, name, false, "Unknown username", source)
            throw AuthException("Wrong username or password")
        }
        val user = row.toProfile()
        if (!Passwords.verify(password, row[UsersTable.passwordHash])) {
            logSignIn(user, name, false, "Wrong password", source)
            throw AuthException("Wrong username or password")
        }
        if (!row[UsersTable.active]) {
            logSignIn(user, name, false, "Account disabled", source)
            throw AuthException("This account has been switched off. Please ask the Director of Studies.")
        }
        if (twoStepFor(user)) {
            // The password is right; the code from the authenticator app comes next. Logged as not yet signed in,
            // so trying codes counts towards the lock-out like wrong passwords do.
            val setup = row[UsersTable.totpSecret] == null
            val secret = if (setup) Totp.newSecret() else null
            val id = challenges.open(user.id, secret)
            logSignIn(user, name, false, if (setup) "Password right, setting up the authenticator" else "Password right, waiting for the code", source)
            return LoginResponse(
                "", user,
                twoStep = TwoStepChallenge(
                    id, setup, secret?.let(Totp::grouped), secret?.let { Totp.qr(Totp.uri(it, user.username)) }.orEmpty(), TwoStepChallenges.MINUTES,
                ),
            )
        }
        return startSession(user, name, source)
    }

    /**
     * The second step: the 6-digit code from the authenticator app, or one of the recovery codes. The first time,
     * the code confirms the app was set up; the key is then saved and ten recovery codes are given, once.
     */
    fun loginCode(challengeId: String, code: String, source: SignInSource = SignInSource(null, null)): LoginResponse {
        val pending = challenges.get(challengeId) ?: throw AuthException("This sign-in has expired. Please enter your password again.")
        val row = transaction(db) { UsersTable.selectAll().where { UsersTable.id eq pending.userId }.firstOrNull() }
            ?: throw AuthException("This sign-in has expired. Please enter your password again.")
        val user = row.toProfile()
        val name = user.username
        lockoutMessage(name, source.ip)?.let { message ->
            challenges.close(challengeId)
            logSignIn(user, name, false, LOCKED_REASON, source)
            throw AuthException(message)
        }
        val setupSecret = pending.setupSecret
        if (setupSecret != null) {
            if (!Totp.matches(setupSecret, code)) return wrongCode(challengeId, pending, user, source, setup = true)
            val codes = Totp.recoveryCodes()
            transaction(db) {
                UsersTable.update({ UsersTable.id eq user.id }) {
                    it[totpSecret] = setupSecret
                    it[recoveryCodes] = codes.joinToString(",") { c -> Passwords.tokenHash(Totp.normaliseRecovery(c)) }
                }
            }
            challenges.close(challengeId)
            return startSession(user, name, source, "Authenticator set up").copy(recoveryCodes = codes)
        }
        val secret = row[UsersTable.totpSecret] ?: throw AuthException("This sign-in has expired. Please enter your password again.")
        if (Totp.matches(secret, code)) {
            challenges.close(challengeId)
            return startSession(user, name, source)
        }
        // A recovery code (used once)
        val stored = row[UsersTable.recoveryCodes].orEmpty().split(',').filter { it.isNotBlank() }
        val given = Passwords.tokenHash(Totp.normaliseRecovery(code))
        if (Totp.normaliseRecovery(code).length == 8 && given in stored) {
            transaction(db) { UsersTable.update({ UsersTable.id eq user.id }) { it[recoveryCodes] = (stored - given).joinToString(",") } }
            challenges.close(challengeId)
            return startSession(user, name, source, "Signed in with a recovery code (${stored.size - 1} left)")
        }
        return wrongCode(challengeId, pending, user, source, setup = false)
    }

    private fun wrongCode(id: String, pending: TwoStepChallenges.Pending, user: UserProfile, source: SignInSource, setup: Boolean): Nothing {
        pending.tries++
        logSignIn(user, user.username, false, "Wrong code", source)
        if (pending.tries >= TwoStepChallenges.TRIES) {
            challenges.close(id)
            throw AuthException("Too many wrong codes. Please enter your password again.")
        }
        throw AuthException(
            if (setup) "That code does not match. Scan the QR code again, then type the 6 digits the app shows now."
            else "Wrong code. Type the 6 digits the authenticator app shows now (they change every 30 seconds), or a recovery code.",
        )
    }

    /** Whether an account has the authenticator set up */
    fun hasTwoStep(userId: String): Boolean = transaction(db) {
        UsersTable.selectAll().where { UsersTable.id eq userId }.firstOrNull()?.get(UsersTable.totpSecret) != null
    }

    /** Clears the authenticator (lost phone and recovery codes): set up again at the next sign-in */
    fun resetTwoStep(username: String): Boolean = transaction(db) {
        UsersTable.update({ UsersTable.username eq normaliseUsername(username) }) {
            it[totpSecret] = null
            it[recoveryCodes] = null
        } > 0
    }

    private fun startSession(user: UserProfile, name: String, source: SignInSource, note: String? = null): LoginResponse {
        val token = Passwords.token()
        transaction(db) {
            SessionsTable.deleteWhere { SessionsTable.expiresAt less System.currentTimeMillis() }
            SessionsTable.insert {
                // Only a SHA-256 fingerprint is kept: a copy of the database cannot be used to sign in as anyone
                it[SessionsTable.token] = Passwords.tokenHash(token)
                it[userId] = user.id
                it[expiresAt] = System.currentTimeMillis() + sessionLength(user)
            }
        }
        logSignIn(user, name, true, note, source)
        return LoginResponse(token, user, children(user))
    }

    // ------------------------------------------------------------------ guessing protection
    /**
     * Stops password guessing, using the sign-in log (so it works across server instances and restarts):
     * after [MAX_FAILURES_PER_ACCOUNT] wrong passwords for one username, or [MAX_FAILURES_PER_ADDRESS] from one
     * internet address, within [LOCK_MINUTES] minutes, sign-in is refused until the oldest of them is that old.
     * Blocked attempts are logged but not counted, so the wait never grows. A correct sign-in clears the count.
     */
    private fun lockoutMessage(name: String, ip: String?): String? = transaction(db) {
        val since = Instant.now().minusSeconds(LOCK_MINUTES * 60L).toString()
        val recent = SignInLogTable.selectAll()
            .where { (SignInLogTable.username eq name) and (SignInLogTable.at greater since) }
            .orderBy(SignInLogTable.at, SortOrder.DESC)
            .limit(MAX_FAILURES_PER_ACCOUNT * 3)
            .map { it[SignInLogTable.success] to it[SignInLogTable.reason] }
        val accountFailures = recent.takeWhile { !it.first }.count { it.second != LOCKED_REASON }
        if (accountFailures >= MAX_FAILURES_PER_ACCOUNT) {
            return@transaction "Too many wrong passwords for this account. Wait $LOCK_MINUTES minutes and try again. " +
                "If the password is forgotten, the Director of Studies can reset it."
        }
        if (ip.isNullOrBlank()) return@transaction null
        val addressFailures = SignInLogTable.selectAll()
            .where {
                (SignInLogTable.ip eq ip) and (SignInLogTable.at greater since) and (SignInLogTable.success eq false) and
                    (SignInLogTable.reason neq LOCKED_REASON)
            }
            .count()
        if (addressFailures >= MAX_FAILURES_PER_ADDRESS) "Too many wrong sign-ins from this connection. Wait $LOCK_MINUTES minutes and try again." else null
    }

    // ------------------------------------------------------------------ sign-in log
    private fun deviceSummary(ua: String?): String? {
        if (ua.isNullOrBlank()) return null
        val browser = when {
            "Edg/" in ua -> "Edge"
            "OPR/" in ua || "Opera" in ua -> "Opera"
            "Chrome/" in ua -> "Chrome"
            "Firefox/" in ua -> "Firefox"
            "Safari/" in ua -> "Safari"
            else -> "Browser"
        }
        val os = when {
            "Android" in ua -> "Android"
            "iPhone" in ua || "iPad" in ua -> "iPhone/iPad"
            "Windows" in ua -> "Windows"
            "Mac OS" in ua -> "Mac"
            "Linux" in ua -> "Linux"
            else -> "unknown device"
        }
        return "$browser on $os"
    }

    private fun logSignIn(user: UserProfile?, username: String, success: Boolean, reason: String?, source: SignInSource) {
        runCatching {
            transaction(db) {
                SignInLogTable.insert {
                    it[id] = "si-" + UUID.randomUUID().toString().replace("-", "").take(14)
                    it[userId] = user?.id
                    it[SignInLogTable.username] = username.take(80)
                    it[fullName] = user?.fullName?.take(200)
                    it[role] = user?.role?.name
                    it[SignInLogTable.success] = success
                    it[SignInLogTable.reason] = reason
                    it[ip] = source.ip?.take(64)
                    it[device] = deviceSummary(source.userAgent)?.take(200)
                    it[at] = Instant.now().toString()
                }
                // keep about three months of history
                val cutoff = Instant.now().minusSeconds(92L * 24 * 3600).toString()
                SignInLogTable.deleteWhere { SignInLogTable.at less cutoff }
            }
        }
    }

    // ------------------------------------------------------------------ access log
    /** Records a section opened by a signed-in user; returns whether the account may use it */
    fun recordAccess(user: UserProfile, area: AccessArea, source: SignInSource): Boolean {
        val allowed = user.can(area)
        runCatching {
            transaction(db) {
                AccessLogTable.insert {
                    it[id] = "ax-" + UUID.randomUUID().toString().replace("-", "").take(14)
                    it[userId] = user.id
                    it[username] = user.username
                    it[fullName] = user.fullName.take(200)
                    it[role] = user.role.name
                    it[AccessLogTable.area] = area.name
                    it[AccessLogTable.allowed] = allowed
                    it[ip] = source.ip?.take(64)
                    it[device] = deviceSummary(source.userAgent)?.take(200)
                    it[at] = Instant.now().toString()
                }
                val cutoff = Instant.now().minusSeconds(92L * 24 * 3600).toString()
                AccessLogTable.deleteWhere { AccessLogTable.at less cutoff }
            }
        }
        return allowed
    }

    fun accessLog(limit: Int = 5000): List<AccessEvent> = transaction(db) {
        AccessLogTable.selectAll().toList()
    }.sortedByDescending { it[AccessLogTable.at] }.take(limit).mapNotNull {
        val area = runCatching { AccessArea.valueOf(it[AccessLogTable.area]) }.getOrNull() ?: return@mapNotNull null
        AccessEvent(
            id = it[AccessLogTable.id],
            username = it[AccessLogTable.username],
            fullName = it[AccessLogTable.fullName],
            role = it[AccessLogTable.role]?.let { r -> runCatching { Role.valueOf(r) }.getOrNull() },
            area = area,
            allowed = it[AccessLogTable.allowed],
            ip = it[AccessLogTable.ip],
            device = it[AccessLogTable.device],
            at = it[AccessLogTable.at],
        )
    }

    /** Recent sign-ins, newest first (Director of Studies / Admin) */
    fun signInLog(limit: Int = 3000): List<SignInEvent> = transaction(db) {
        SignInLogTable.selectAll().toList()
    }.sortedByDescending { it[SignInLogTable.at] }.take(limit).map {
        SignInEvent(
            id = it[SignInLogTable.id],
            username = it[SignInLogTable.username],
            fullName = it[SignInLogTable.fullName],
            role = it[SignInLogTable.role]?.let { r -> runCatching { Role.valueOf(r) }.getOrNull() },
            success = it[SignInLogTable.success],
            reason = it[SignInLogTable.reason],
            ip = it[SignInLogTable.ip],
            device = it[SignInLogTable.device],
            at = it[SignInLogTable.at],
        )
    }

    fun logout(token: String) = transaction(db) {
        val hashed = Passwords.tokenHash(token)
        SessionsTable.deleteWhere { (SessionsTable.token eq hashed) or (SessionsTable.token eq token) }
    }

    fun userForToken(token: String?): UserProfile? {
        if (token.isNullOrBlank()) return null
        return transaction(db) {
            val hashed = Passwords.tokenHash(token)
            val session = SessionsTable.selectAll().where { SessionsTable.token eq hashed }.firstOrNull() ?: run {
                // A session from before fingerprints were kept: switch it over the first time it is used. Old keys are
                // 43 characters; a 64-character value is a fingerprint copied from the database and is never accepted.
                if (token.length == 64) return@transaction null
                SessionsTable.selectAll().where { SessionsTable.token eq token }.firstOrNull() ?: return@transaction null
                SessionsTable.update({ SessionsTable.token eq token }) { it[SessionsTable.token] = hashed }
                SessionsTable.selectAll().where { SessionsTable.token eq hashed }.firstOrNull()
            } ?: return@transaction null
            val now = System.currentTimeMillis()
            if (session[SessionsTable.expiresAt] < now) {
                SessionsTable.deleteWhere { SessionsTable.token eq hashed }
                return@transaction null
            }
            val user = UsersTable.selectAll().where { UsersTable.id eq session[SessionsTable.userId] }.firstOrNull()
                ?.takeIf { it[UsersTable.active] }?.toProfile() ?: return@transaction null
            // Staff: every request keeps the session alive for another STAFF_IDLE_MINUTES
            // (written at most once a minute to keep the database quiet)
            if (user.usesShortSessions && session[SessionsTable.expiresAt] - now < staffIdleMillis - 60_000) {
                SessionsTable.update({ SessionsTable.token eq hashed }) { it[expiresAt] = now + staffIdleMillis }
            }
            user
        }
    }

    fun me(user: UserProfile, token: String) = LoginResponse(token, user, children(user))

    fun children(user: UserProfile): List<UserProfile> =
        if (user.role == Role.Parent) user.childIds.mapNotNull { byId(it) } else emptyList()

    fun byId(id: String): UserProfile? = transaction(db) {
        UsersTable.selectAll().where { UsersTable.id eq id }.firstOrNull()?.toProfile()
    }

    fun byUsername(username: String): UserProfile? = transaction(db) {
        UsersTable.selectAll().where { UsersTable.username eq normaliseUsername(username) }.firstOrNull()?.toProfile()
    }

    fun list(): List<UserProfile> = transaction(db) {
        UsersTable.selectAll().map { it.toProfile() }
    }.sortedWith(compareBy<UserProfile> { it.role.ordinal }.thenBy { it.classLabel ?: "" }.thenBy { it.fullName })

    fun count(): Long = transaction(db) { UsersTable.selectAll().count() }

    fun changePassword(user: UserProfile, current: String, new: String) {
        val row = transaction(db) { UsersTable.selectAll().where { UsersTable.id eq user.id }.first() }
        if (!Passwords.verify(current, row[UsersTable.passwordHash])) throw AuthException("The current password is not correct")
        Passwords.problemWith(new)?.let { throw AuthException(it) }
        if (new == current) throw AuthException("Choose a new password different from the current one")
        transaction(db) {
            UsersTable.update({ UsersTable.id eq user.id }) {
                it[passwordHash] = Passwords.hash(new)
                it[mustChangePassword] = false
                it[payload] = BwerasJson.encodeToString(UserProfile.serializer(), user.copy(mustChangePassword = false))
            }
        }
    }

    /** Creates an account with a temporary password (must be changed at first sign-in). */
    fun create(request: CreateUserRequest, fixedPassword: String? = null): CreatedUser {
        val username = normaliseUsername(request.username)
        if (username.length < 3) throw AuthException("Username is too short")
        if (byUsername(username) != null) throw AuthException("The username $username is already in use")
        if (request.role == Role.Student && request.classLabel == null) throw AuthException("Choose the student's class")
        val childIds = request.childUsernames.map { child ->
            byUsername(child)?.takeIf { it.role == Role.Student }?.id ?: throw AuthException("No student account $child")
        }
        val password = fixedPassword ?: Passwords.temporary()
        val profile = UserProfile(
            id = "u-" + UUID.randomUUID().toString().replace("-", "").take(12),
            username = username,
            fullName = request.fullName.trim(),
            role = request.role,
            classLabel = request.classLabel.takeIf { request.role == Role.Student },
            childIds = childIds,
            subjects = request.subjects,
            phone = request.phone,
            mustChangePassword = fixedPassword == null,
            access = cleanAccess(request.role, request.access),
        )
        if (profile.isStaff && profile.areas.isEmpty()) throw AuthException("Choose at least one section this person may open")
        transaction(db) {
            UsersTable.insert {
                it[id] = profile.id
                it[UsersTable.username] = username
                it[passwordHash] = Passwords.hash(password)
                it[role] = profile.role.name
                it[fullName] = profile.fullName
                it[classLabel] = profile.classLabel
                it[active] = true
                it[mustChangePassword] = profile.mustChangePassword
                it[payload] = BwerasJson.encodeToString(UserProfile.serializer(), profile)
                it[createdAt] = Instant.now().toString()
            }
        }
        return CreatedUser(profile, password)
    }

    fun addChild(parentId: String, childId: String) {
        val parent = byId(parentId) ?: return
        if (childId in parent.childIds) return
        val updated = parent.copy(childIds = parent.childIds + childId)
        transaction(db) {
            UsersTable.update({ UsersTable.id eq parentId }) {
                it[payload] = BwerasJson.encodeToString(UserProfile.serializer(), updated)
            }
        }
    }

    /** Only the sections that can be given, and none for the Director of Studies (who has everything) */
    private fun cleanAccess(role: Role, access: List<AccessArea>): List<AccessArea> =
        if (role == Role.Admin) emptyList() else AccessArea.assignable.filter { it in access }

    /**
     * Director of Studies: change a staff member's role and sections, or switch the account off / on.
     * Nobody can change their own account here, and the school always keeps at least one active Director of Studies.
     */
    fun updateAccess(by: UserProfile, userId: String, role: Role, access: List<AccessArea>, active: Boolean): UserProfile {
        val user = byId(userId) ?: throw AuthException("Account not found")
        if (user.id == by.id) throw AuthException("You cannot change your own access. Ask another Director of Studies.")
        if (!user.isStaff) throw AuthException("Only staff accounts are managed here")
        if (role !in Role.available) throw AuthException("Choose Director of Studies, Admissions officer or Website manager")
        val updated = user.copy(role = role, access = cleanAccess(role, access), active = active)
        if (updated.areas.isEmpty()) throw AuthException("Choose at least one section this person may open")
        transaction(db) {
            val removesDirector = user.role == Role.Admin && (role != Role.Admin || !active)
            if (removesDirector) {
                val directors = UsersTable.selectAll().where { (UsersTable.role eq Role.Admin.name) and (UsersTable.active eq true) }.count()
                if (directors <= 1) throw AuthException("The school must keep at least one active Director of Studies account")
            }
            UsersTable.update({ UsersTable.id eq userId }) {
                it[UsersTable.role] = role.name
                it[UsersTable.active] = active
                it[payload] = BwerasJson.encodeToString(UserProfile.serializer(), updated)
            }
            // Switched off: signed out everywhere at once
            if (!active) SessionsTable.deleteWhere { SessionsTable.userId eq userId }
        }
        return updated
    }

    fun resetPassword(userId: String): CreatedUser {
        val user = byId(userId) ?: throw AuthException("Account not found")
        val password = Passwords.temporary()
        transaction(db) {
            UsersTable.update({ UsersTable.id eq userId }) {
                it[passwordHash] = Passwords.hash(password)
                it[mustChangePassword] = true
                it[payload] = BwerasJson.encodeToString(UserProfile.serializer(), user.copy(mustChangePassword = true))
            }
            SessionsTable.deleteWhere { SessionsTable.userId eq userId }
        }
        return CreatedUser(user.copy(mustChangePassword = true), password)
    }

    private fun ResultRow.toProfile(): UserProfile =
        BwerasJson.decodeFromString(UserProfile.serializer(), this[UsersTable.payload]).copy(active = this[UsersTable.active])
            .copy(mustChangePassword = this[UsersTable.mustChangePassword], active = this[UsersTable.active])
}

/** Reads the bearer token from the Authorization header or ?token= (for file links) */
fun ApplicationCall.bearerToken(): String? =
    request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")?.trim()?.takeIf { it.isNotEmpty() }
        ?: request.queryParameters["token"]

fun ApplicationCall.currentUser(auth: AuthService): UserProfile? =
    auth.userForToken(bearerToken())?.takeIf { !it.mustChangePassword || request.local.uri.substringBefore('?') in PENDING_PASSWORD_PATHS }

/**
 * An account still on its temporary password may only read itself, choose a new password or sign out;
 * everything else answers as if signed out until the password is changed.
 */
val PENDING_PASSWORD_PATHS = setOf("/api/v1/auth/me", "/api/v1/auth/password", "/api/v1/auth/logout")
