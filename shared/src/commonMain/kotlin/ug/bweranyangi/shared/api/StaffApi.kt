package ug.bweranyangi.shared.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import ug.bweranyangi.shared.account.AccessArea
import ug.bweranyangi.shared.account.UpdateAccessRequest
import ug.bweranyangi.shared.account.AccessEvent
import ug.bweranyangi.shared.account.AccessReport
import ug.bweranyangi.shared.account.ChangePasswordRequest
import ug.bweranyangi.shared.account.CreateUserRequest
import ug.bweranyangi.shared.account.CreatedUser
import ug.bweranyangi.shared.account.LoginRequest
import ug.bweranyangi.shared.account.LoginResponse
import ug.bweranyangi.shared.account.SignInEvent
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.ApiError

class AuthException(message: String) : ApiException(message)

/**
 * Client for the staff portal: sign-in, staff accounts, sign-in and access logs,
 * and website management. One instance per signed-in staff member (holds the session token).
 */
class StaffApi(
    private val baseUrl: String,
    val token: String,
    private val client: HttpClient = defaultClient(),
) {
    private val api get() = baseUrl.trimEnd('/') + "/api/v1"

    /** Public website content (Director of Studies / Admin) */
    val website: WebsiteApi by lazy { WebsiteApi(baseUrl, token, client) }

    companion object {
        fun defaultClient() = HttpClient {
            install(ContentNegotiation) { json(BwerasJson) }
            expectSuccess = false
        }

        /** Signs in. Throws [AuthException] with a friendly message on wrong details. */
        suspend fun login(baseUrl: String, username: String, password: String): Pair<StaffApi, LoginResponse> {
            val client = defaultClient()
            val response = client.post(baseUrl.trimEnd('/') + "/api/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(LoginRequest(username.trim(), password))
            }
            if (!response.status.isSuccess()) {
                val message = runCatching { response.body<ApiError>().message }.getOrNull()
                client.close()
                throw AuthException(message ?: "Sign-in failed")
            }
            val body = response.body<LoginResponse>()
            return StaffApi(baseUrl, body.token, client) to body
        }

        /** Second step (Director of Studies): the authenticator code, or a recovery code */
        suspend fun loginCode(baseUrl: String, challenge: String, code: String): Pair<StaffApi, LoginResponse> {
            val client = defaultClient()
            val response = client.post(baseUrl.trimEnd('/') + "/api/v1/auth/login/code") {
                contentType(ContentType.Application.Json)
                setBody(ug.bweranyangi.shared.account.TwoStepCodeRequest(challenge, code.trim()))
            }
            if (!response.status.isSuccess()) {
                val message = runCatching { response.body<ApiError>().message }.getOrNull()
                client.close()
                throw AuthException(message ?: "Sign-in failed")
            }
            val body = response.body<LoginResponse>()
            return StaffApi(baseUrl, body.token, client) to body
        }
    }

    private fun HttpRequestBuilder.auth() {
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    private suspend fun HttpResponse.orThrow(): HttpResponse {
        if (status == HttpStatusCode.Unauthorized) throw AuthException("Your session has ended. Please sign in again.")
        if (!status.isSuccess()) {
            val message = runCatching { BwerasJson.decodeFromString(ApiError.serializer(), bodyAsText()).message }.getOrNull()
            throw ApiException(message ?: "Server error ${status.value}")
        }
        return this
    }

    // ---------------- Own account ----------------
    suspend fun me(): LoginResponse = client.get("$api/auth/me") { auth() }.orThrow().body()

    suspend fun changePassword(current: String, new: String) {
        client.post("$api/auth/password") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(ChangePasswordRequest(current, new))
        }.orThrow()
    }

    suspend fun logout() {
        runCatching { client.post("$api/auth/logout") { auth() } }
        client.close()
    }

    /** Tells the server which section was opened (for the access log). Never throws. */
    suspend fun reportAccess(area: AccessArea) {
        runCatching {
            client.post("$api/auth/access") {
                auth()
                contentType(ContentType.Application.Json)
                setBody(AccessReport(area))
            }
        }
    }

    // ---------------- Staff accounts (Director of Studies / Admin) ----------------
    suspend fun users(): List<UserProfile> = client.get("$api/staff/users") { auth() }.orThrow().body()

    suspend fun createUser(request: CreateUserRequest): CreatedUser =
        client.post("$api/staff/users") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.orThrow().body()

    /** Director of Studies: change a staff member's role and sections, or switch the account off / on */
    suspend fun updateAccess(userId: String, request: UpdateAccessRequest): UserProfile =
        client.post("$api/staff/users/$userId/access") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.orThrow().body()

    suspend fun resetPassword(userId: String): CreatedUser =
        client.post("$api/staff/users/$userId/reset") { auth() }.orThrow().body()

    /** Sections opened by staff (Director of Studies / Admin) */
    suspend fun accessLog(): List<AccessEvent> = client.get("$api/staff/access-log") { auth() }.orThrow().body()

    /** Recent sign-ins (Director of Studies / Admin) */
    suspend fun signInLog(): List<SignInEvent> = client.get("$api/staff/signins") { auth() }.orThrow().body()
}
