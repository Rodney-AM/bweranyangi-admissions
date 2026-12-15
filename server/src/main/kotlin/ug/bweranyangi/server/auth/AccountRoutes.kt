package ug.bweranyangi.server.auth

import ug.bweranyangi.server.common.clientIp
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.common.NotFoundException
import ug.bweranyangi.shared.account.AccessArea
import ug.bweranyangi.shared.account.AccessReport
import ug.bweranyangi.shared.account.UpdateAccessRequest
import ug.bweranyangi.shared.account.ChangePasswordRequest
import ug.bweranyangi.shared.account.CreateUserRequest
import ug.bweranyangi.shared.account.LoginRequest
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.ApiError

/** Runs [block] and turns rule violations into clean JSON errors */
private suspend fun ApplicationCall.guard(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: AuthException) {
        respond(HttpStatusCode.BadRequest, ApiError(e.message ?: "Not allowed"))
    } catch (e: ForbiddenException) {
        respond(HttpStatusCode.Forbidden, ApiError(e.message ?: "Not allowed"))
    } catch (e: NotFoundException) {
        respond(HttpStatusCode.NotFound, ApiError(e.message ?: "Not found"))
    } catch (e: BadRequestException) {
        respond(HttpStatusCode.UnprocessableEntity, ApiError(e.message ?: "Invalid request"))
    }
}

/** Signed-in user, or responds 401 and returns null */
private suspend fun ApplicationCall.userOr401(auth: AuthService): UserProfile? {
    val user = currentUser(auth)
    if (user == null) respond(HttpStatusCode.Unauthorized, ApiError("Please sign in"))
    return user
}

private fun ApplicationCall.source() = SignInSource(clientIp(), request.headers[HttpHeaders.UserAgent])

private fun requireAdmin(user: UserProfile, what: String) {
    if (user.role != Role.Admin) throw ForbiddenException("Only the Director of Studies / Admin can $what")
}

/** Staff sign-in, own password, access reporting, and staff account management */
fun Route.accountApi(auth: AuthService) {
    route("/api/v1/auth") {
        post("/login") {
            call.guard {
                val body = call.receive<LoginRequest>()
                call.respond(auth.login(body.username, body.password, call.source()))
            }
        }
        // Second step for the Director of Studies: the authenticator code (or a recovery code)
        post("/login/code") {
            call.guard {
                val body = call.receive<ug.bweranyangi.shared.account.TwoStepCodeRequest>()
                call.respond(auth.loginCode(body.challenge, body.code, call.source()))
            }
        }
        get("/me") {
            val user = call.userOr401(auth) ?: return@get
            call.respond(auth.me(user, call.bearerToken().orEmpty()))
        }
        post("/password") {
            val user = call.userOr401(auth) ?: return@post
            call.guard {
                val body = call.receive<ChangePasswordRequest>()
                auth.changePassword(user, body.currentPassword, body.newPassword)
                call.respond(HttpStatusCode.NoContent)
            }
        }
        // The portal reports each section a user opens (shown in the access log)
        post("/access") {
            val user = call.userOr401(auth) ?: return@post
            call.guard {
                val body = call.receive<AccessReport>()
                val allowed = auth.recordAccess(user, body.area, call.source())
                if (allowed) call.respond(HttpStatusCode.NoContent)
                else call.respond(HttpStatusCode.Forbidden, ApiError("Your account cannot open ${body.area.label}"))
            }
        }
        post("/logout") {
            call.bearerToken()?.let(auth::logout)
            call.respond(HttpStatusCode.NoContent)
        }
    }

    route("/api/v1/staff") {
        get("/users") {
            val user = call.userOr401(auth) ?: return@get
            call.guard {
                requireAdmin(user, "manage accounts")
                call.respond(auth.list())
            }
        }
        post("/users") {
            val user = call.userOr401(auth) ?: return@post
            call.guard {
                requireAdmin(user, "manage accounts")
                val request = call.receive<CreateUserRequest>()
                if (request.role !in Role.available) {
                    throw BadRequestException("Only Director of Studies, Admissions officer and Website manager accounts can be created")
                }
                call.respond(auth.create(request))
            }
        }
        post("/users/{id}/access") {
            val user = call.userOr401(auth) ?: return@post
            call.guard {
                requireAdmin(user, "change staff access")
                val body = call.receive<UpdateAccessRequest>()
                call.respond(auth.updateAccess(user, call.parameters["id"].orEmpty(), body.role, body.access, body.active))
            }
        }
        post("/users/{id}/reset") {
            val user = call.userOr401(auth) ?: return@post
            call.guard {
                requireAdmin(user, "reset passwords")
                call.respond(auth.resetPassword(call.parameters["id"].orEmpty()))
            }
        }
        get("/access-log") {
            val user = call.userOr401(auth) ?: return@get
            call.guard {
                if (!user.can(AccessArea.AccessLog)) throw ForbiddenException("Your account cannot see the access log")
                call.respond(auth.accessLog())
            }
        }
        get("/signins") {
            val user = call.userOr401(auth) ?: return@get
            call.guard {
                if (!user.can(AccessArea.AccessLog)) throw ForbiddenException("Your account cannot see the sign-in log")
                call.respond(auth.signInLog())
            }
        }
    }
}
