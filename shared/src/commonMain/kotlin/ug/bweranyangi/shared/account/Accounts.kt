package ug.bweranyangi.shared.account

import kotlinx.serialization.Serializable

// ============================================================================
// Staff accounts, roles, sign-in log and access log.
// The account model matches the full Bweras platform (e-learning and library roles exist),
// so those modules can be added later without changing the database. In this edition
// Director of Studies (Admin), Admissions officer and Website manager accounts can be created, and the
// Director of Studies can give any staff account its own mix of sections (see UserProfile.access).
// ============================================================================

@Serializable
enum class Role(val label: String) {
    Admin("Director of Studies / Admin"),
    Teacher("Teacher"),
    Student("Student"),
    Parent("Parent / Guardian"),
    Librarian("Librarian"),
    Admissions("Admissions officer"),
    WebsiteManager("Website manager"),
    ;

    companion object {
        /** Account types that can be created in this edition (website + admissions) */
        val available = listOf(Admin, Admissions, WebsiteManager)

        /** Staff roles that sign in to the staff portal */
        val staff = setOf(Admin, Admissions, WebsiteManager)
    }
}

@Serializable
data class UserProfile(
    val id: String,
    /** Students: admission number (e.g. BGS/S1/2027/001). Parents: phone (+2567…). Staff: chosen username. */
    val username: String,
    val fullName: String,
    val role: Role,
    /** Students only: S.1 … S.6 */
    val classLabel: String? = null,
    /** Parents only: ids of their daughters' student accounts */
    val childIds: List<String> = emptyList(),
    /** Teachers: subjects taught (informational) */
    val subjects: List<String> = emptyList(),
    val phone: String? = null,
    val mustChangePassword: Boolean = false,
    val active: Boolean = true,
    /**
     * Staff other than the Director of Studies: the sections this person may open, chosen by the Director of
     * Studies. Empty = the usual sections for the role (Admissions officer: admissions; Website manager: website).
     */
    val access: List<AccessArea> = emptyList(),
) {
    /** The sections this account may open (the server checks every request against this) */
    val areas: Set<AccessArea>
        get() = when {
            role == Role.Admin -> AccessArea.entries.toSet()
            role !in Role.staff -> emptySet()
            access.isNotEmpty() -> access.toSet().intersect(AccessArea.assignable.toSet())
            else -> AccessArea.defaultFor(role)
        }

    fun can(area: AccessArea): Boolean = area in areas

    /** A staff account (may sign in to the staff portal) */
    val isStaff: Boolean get() = role in Role.staff

    /** Can open the admissions dashboard (review applications, admit, reject) */
    val isAdmissionsStaff: Boolean get() = can(AccessArea.Admissions)

    /** The Director of Studies: everything, including staff accounts and the admission settings */
    val isDirector: Boolean get() = role == Role.Admin

    /** Staff accounts get short sessions: signed out after inactivity and when the browser closes */
    val usesShortSessions: Boolean get() = role != Role.Student && role != Role.Parent
}

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
)

@Serializable
data class LoginResponse(
    val token: String,
    val user: UserProfile,
    /** Parents: their daughters' accounts */
    val children: List<UserProfile> = emptyList(),
    /** The password was right but a code from the authenticator app is needed (Director of Studies); no token yet */
    val twoStep: TwoStepChallenge? = null,
    /** Shown once, when the authenticator is first set up: one-time codes for when the phone is lost */
    val recoveryCodes: List<String> = emptyList(),
)

/**
 * Second step of signing in, for the Director of Studies: a 6-digit code from an authenticator app
 * (Google Authenticator, Microsoft Authenticator). [setup] = first time: scan [qr] (or type [secret]) into the app.
 */
@Serializable
data class TwoStepChallenge(
    val id: String,
    val setup: Boolean,
    /** Setup only: the key to type in by hand, in groups of four */
    val secret: String? = null,
    /** Setup only: the QR code, one string per row, '1' = dark square */
    val qr: List<String> = emptyList(),
    /** Minutes before the password must be typed again */
    val minutes: Int = 5,
)

@Serializable
data class TwoStepCodeRequest(val challenge: String, val code: String)

/** One row of the sign-in log */
@Serializable
data class SignInEvent(
    val id: String,
    val username: String,
    val fullName: String? = null,
    val role: Role? = null,
    val success: Boolean,
    /** Why a sign-in failed, e.g. "Wrong password" */
    val reason: String? = null,
    val ip: String? = null,
    /** Browser / device summary, e.g. "Chrome on Android" */
    val device: String? = null,
    val at: String,
)

/** Sections of the staff portal, recorded in the access log when opened */
@Serializable
enum class AccessArea(val label: String) {
    Admissions("Admissions dashboard"),
    Website("Website management"),
    Accounts("Accounts"),
    AccessLog("Access log"),
    ;

    /** Every section of this edition is a staff area */
    val restricted: Boolean get() = true

    /** What the section lets a person do (shown when choosing someone's access) */
    val explanation: String
        get() = when (this) {
            Admissions -> "Overview figures, applications, admitting, placement, admission lists, messages to parents"
            Website -> "News, events, gallery, downloads, visitors' messages and the home page"
            Accounts -> "Creating staff accounts, choosing their access, resetting passwords"
            AccessLog -> "Who signed in and which sections they opened"
        }

    companion object {
        /** Sections the Director of Studies can give to other staff ("Accounts" stays with the Director only) */
        val assignable = listOf(Admissions, Website, AccessLog)

        /** The usual sections for each kind of account */
        fun defaultFor(role: Role): Set<AccessArea> = when (role) {
            Role.Admin -> entries.toSet()
            Role.Admissions -> setOf(Admissions)
            Role.WebsiteManager -> setOf(Website)
            else -> emptySet()
        }

        /** Which sections each kind of account may open by default */
        fun allowedFor(role: Role): Set<AccessArea> = defaultFor(role)
    }
}

/** One entry in the access log: a section opened by a signed-in user */
@Serializable
data class AccessEvent(
    val id: String,
    val username: String,
    val fullName: String? = null,
    val role: Role? = null,
    val area: AccessArea,
    /** false = the account tried to open a section it is not allowed to use */
    val allowed: Boolean,
    val ip: String? = null,
    val device: String? = null,
    val at: String,
)

@Serializable
data class AccessReport(val area: AccessArea)

/** Staff are signed out after this many minutes without activity */
const val STAFF_IDLE_MINUTES = 30

@Serializable
data class ChangePasswordRequest(val currentPassword: String, val newPassword: String)

@Serializable
data class CreateUserRequest(
    val username: String,
    val fullName: String,
    val role: Role,
    /** Staff: the sections this person may open (empty = the usual ones for the role) */
    val access: List<AccessArea> = emptyList(),
    val classLabel: String? = null,
    /** For parents: usernames (admission numbers) of their daughters */
    val childUsernames: List<String> = emptyList(),
    val subjects: List<String> = emptyList(),
    val phone: String? = null,
)

/** Returned when an account is created or a password reset - the temporary password is shown ONCE */
@Serializable
data class CreatedUser(val user: UserProfile, val temporaryPassword: String)

/** Director of Studies: change what a staff member may open, or switch the account off / on */
@Serializable
data class UpdateAccessRequest(
    val role: Role,
    val access: List<AccessArea> = emptyList(),
    val active: Boolean = true,
)
