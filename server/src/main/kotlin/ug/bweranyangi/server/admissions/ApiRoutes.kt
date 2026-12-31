package ug.bweranyangi.server.admissions

import ug.bweranyangi.server.common.clientIp
import io.ktor.server.response.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.auth.AuthService
import ug.bweranyangi.server.auth.SignInSource
import ug.bweranyangi.shared.account.AccessArea
import ug.bweranyangi.shared.account.Role
import io.ktor.server.plugins.origin
import ug.bweranyangi.server.auth.bearerToken
import ug.bweranyangi.server.auth.currentUser
import ug.bweranyangi.shared.api.ApplicantGroup
import ug.bweranyangi.shared.model.ApiError
import ug.bweranyangi.shared.model.DormitoriesRequest
import ug.bweranyangi.shared.model.DormitoriesView
import ug.bweranyangi.shared.model.DecisionRequest
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.AdmissionSettingsView
import ug.bweranyangi.shared.model.FeeReceiptRequest
import ug.bweranyangi.shared.model.NotifyRequest
import ug.bweranyangi.shared.model.PlacementRequest
import ug.bweranyangi.shared.model.PrintLink
import ug.bweranyangi.shared.model.AllocateResult
import ug.bweranyangi.shared.model.WalkInRequest
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.notify.ParentNotifier
import io.ktor.server.application.application
import kotlinx.coroutines.launch
import ug.bweranyangi.shared.model.GroupMessageRequest
import ug.bweranyangi.shared.model.InterviewRequest
import ug.bweranyangi.shared.model.InterviewResultRequest
import ug.bweranyangi.shared.model.OfferNextRequest
import ug.bweranyangi.shared.model.ReleaseOverdueRequest
import ug.bweranyangi.shared.model.ReleaseRequest
import ug.bweranyangi.shared.model.ReleaseResult
import ug.bweranyangi.shared.model.ReminderResult
import ug.bweranyangi.shared.model.ReportedRequest
import ug.bweranyangi.shared.model.ParentIds
import io.ktor.server.response.respondBytes

/**
 * Admissions office REST API used by the Compose apps (Desktop, Web, Android, iOS).
 * Only signed-in staff with the Admin (Director of Studies) or Admissions officer role may use it.
 */
fun Route.admissionsApi(service: AdmissionsService, followUp: FollowUpService, config: AppConfig, auth: AuthService, notifier: ParentNotifier) {

    route("/api/v1/applications") {
        get {
            if (!call.isStaff(config, auth)) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            // Parents' ID numbers are shown only in part on staff screens
            call.respond(service.list(call.group()).map(ParentIds::masked))
        }

        get("/stats") {
            if (!call.isStaff(config, auth)) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            // Staff opening the dashboard also sends any commitment fee reminders that are due (at most every 30 minutes)
            call.application.launch {
                runCatching { followUp.sendFeeReminders() }
                runCatching { followUp.sendReportingReminders() }
            }
            call.respond(service.stats(call.group()))
        }

        /** Applications that look like another one (same LIN, index number, name and birth date, or parent phone) */
        get("/duplicates") {
            if (!call.isStaff(config, auth)) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.respond(followUp.duplicates(call.group().entryClass))
        }

        /** The waiting list in the order places are offered, and the free places */
        get("/waiting-list") {
            if (!call.isStaff(config, auth)) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.respond(followUp.waitingList(call.group().entryClass))
        }

        /** Offer the next place(s) to the waiting list */
        post("/offer-next") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<OfferNextRequest>()
            call.answer { ReleaseResult(emptyList(), followUp.offerNext(call.group().entryClass, user, body.count.coerceIn(1, 50))) }
        }

        /** Release every place in the class whose commitment fee is past the deadline (Director of Studies) */
        post("/release-overdue") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ReleaseOverdueRequest>()
            call.answer { followUp.releaseOverdue(call.group().entryClass, body, user) }
        }

        get("/{id}") {
            if (!call.isStaff(config, auth)) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val app = service.find(call.parameters["id"].orEmpty())
                ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("Application not found"))
            call.respond(ParentIds.masked(app))
        }

        /** The parent's full NIN / passport number: Director of Studies only, written in the application's history */
        get("/{id}/parent-id") {
            val user = call.staffUser(config, auth) ?: return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.answer { service.revealParentId(call.parameters["id"].orEmpty(), user) }
        }

        /** One learner's admission letter (PDF). Signed-in staff, or a 30-minute link key (?t=…) so a browser tab can open it */
        get("/{id}/letter") {
            val allowed = call.isStaff(config, auth) || PrintTokens.user(call.request.queryParameters["t"]) != null
            if (!allowed) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val pdf = service.letterPdf(call.parameters["id"].orEmpty())
                ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("No admission letter: she is not admitted, or her place was released"))
            call.pdfInline(pdf, "Admission letter.pdf")
        }

        /** Every admission letter of a class, one per page, for printing */
        get("/letters") {
            val allowed = call.isStaff(config, auth) || PrintTokens.user(call.request.queryParameters["t"]) != null
            if (!allowed) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val group = call.group()
            call.pdfInline(service.lettersPdf(group.entryClass), "Admission letters ${group.entryClass.label}.pdf")
        }

        /** The fees structure or requirements list of a level (?level=OLevel / ALevel), as a headed PDF */
        get("/documents/{kind}") {
            val allowed = call.isStaff(config, auth) || PrintTokens.user(call.request.queryParameters["t"]) != null
            if (!allowed) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val kind = ug.bweranyangi.shared.model.SchoolDocumentKind.entries.firstOrNull { it.slug == call.parameters["kind"] }
                ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("No such document"))
            val level = ug.bweranyangi.shared.model.SchoolLevel.entries.firstOrNull { it.name == call.request.queryParameters["level"] } ?: ug.bweranyangi.shared.model.SchoolLevel.OLevel
            call.pdfInline(service.schoolDocumentPdf(kind, level), "${kind.title} ${level.short}.pdf")
        }

        /** Reporting day: find the learner by the code on her admission letter (typed, or a scanned QR address) */
        post("/letter-lookup") {
            call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ug.bweranyangi.shared.model.LetterLookupRequest>()
            val app = service.findByLetter(body.code)
                ?: return@post call.respond(HttpStatusCode.NotFound, ApiError("No admission letter has this code. Check the code; if it is right, the letter is not genuine."))
            call.respond(ParentIds.masked(app))
        }

        // Change history of one application, newest first
        get("/{id}/history") {
            if (!call.isStaff(config, auth)) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val id = call.parameters["id"].orEmpty()
            service.find(id) ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("Application not found"))
            call.respond(service.history(id))
        }

        // The uploaded result slip / report card. Signed-in staff, or a 30-minute link key (?t=…) so a browser tab can open it
        get("/{id}/document") {
            val allowed = call.isStaff(config, auth) || PrintTokens.user(call.request.queryParameters["t"]) != null
            if (!allowed) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val app = service.find(call.parameters["id"].orEmpty())
                ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("Application not found"))
            val file = service.documentFile(app)
                ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("No document uploaded"))
            // Shown in the browser (PDF viewer / picture), not downloaded
            call.response.header(
                io.ktor.http.HttpHeaders.ContentDisposition,
                io.ktor.http.ContentDisposition.Inline.withParameter(io.ktor.http.ContentDisposition.Parameters.FileName, file.name).toString(),
            )
            call.response.header(io.ktor.http.HttpHeaders.CacheControl, "private, no-store")
            call.respondFile(file)
        }

        post("/{id}/decision") {
            if (!call.isStaff(config, auth)) return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<DecisionRequest>()
            val by = call.currentUser(auth)?.fullName
            val note = listOfNotNull(body.note?.takeIf { it.isNotBlank() }, by?.let { "Decision by $it" }).joinToString(" - ").ifBlank { null }
            call.answer { service.decide(call.parameters["id"].orEmpty(), body.status, note, call.currentUser(auth), notifyParent = body.notifyParent) }
        }

        /** Record the bank receipt for the commitment fee (confirms the place) */
        post("/{id}/fee") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<FeeReceiptRequest>()
            call.answer { service.recordFee(call.parameters["id"].orEmpty(), body, user)?.let { followUp.afterFeeRecorded(it, user) } }
        }

        /** Give up an admitted learner's place (fee not paid, parent withdrew) */
        post("/{id}/release") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ReleaseRequest>()
            call.answer { followUp.release(call.parameters["id"].orEmpty(), body, user) }
        }

        /** Reporting day: tick a learner in (or undo) */
        post("/{id}/reported") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ReportedRequest>()
            call.answer { followUp.markReported(call.parameters["id"].orEmpty(), body.reported, user) }
        }

        /** Set an interview or placement test (the parent is told) */
        post("/{id}/interview") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<InterviewRequest>()
            call.answer { followUp.scheduleInterview(call.parameters["id"].orEmpty(), body, user) }
        }

        /** Record how the interview or test went */
        post("/{id}/interview/result") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<InterviewResultRequest>()
            call.answer { followUp.recordInterview(call.parameters["id"].orEmpty(), body, user) }
        }

        /** Move an admitted learner to another stream or house */
        post("/{id}/placement") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<PlacementRequest>()
            call.answer { service.setPlacement(call.parameters["id"].orEmpty(), body.stream, body.house, body.room, user) }
        }

        /** The office confirms that an S.5 applicant is in S.4 at Bweranyangi now (or clears it) */
        post("/{id}/returning") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ug.bweranyangi.shared.model.ReturningRequest>()
            call.answer { service.setReturningVerified(call.parameters["id"].orEmpty(), body.verified, user) }
        }

        /** The office records the parent's NIN or passport number (applications marked "ID to follow") */
        post("/{id}/parent-id") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ug.bweranyangi.shared.model.ParentIdRequest>()
            call.answer { service.setParentId(call.parameters["id"].orEmpty(), body.nin, body.passport, user) }
        }

        /** The office corrects the parent's phone numbers and email, and can send the last SMS again to the new number */
        post("/{id}/contact") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ug.bweranyangi.shared.model.ContactRequest>()
            call.answer { service.updateContact(call.parameters["id"].orEmpty(), body, user) }
        }

        /** Walk-in: a learner entered by the office, admitted straight away by default */
        post("/walk-in") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<WalkInRequest>()
            call.answer { service.addWalkIn(body, user) }
        }

        /** Share the admitted learners of a class evenly across the streams the numbers need (Director of Studies) */
        post("/balance-streams") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.answer { service.balanceStreams(call.group().entryClass, user) }
        }

        /** Places full: everyone still waiting in the class becomes "not admitted" and is told (Director of Studies) */
        post("/close-out") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<NotifyRequest>()
            call.answer { service.closeOut(call.group().entryClass, body.send, user) }
        }

        /** Place every admitted learner of the class who has no stream or house yet */
        post("/allocate") {
            call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.respond(AllocateResult(service.allocateMissing(call.group().entryClass)))
        }

        /** Send the admission SMS and email to the parent, or record that the office told them */
        post("/{id}/notify") {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<NotifyRequest>()
            call.answer { service.notify(call.parameters["id"].orEmpty(), body.send, user) }
        }
    }

    /** Send the commitment fee reminders that are due now */
    post("/api/v1/admissions/reminders") {
        call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        call.respond(ReminderResult(followUp.sendFeeReminders(force = true)))
    }

    /** Messages to a group of parents: how many and the cost, then send (Director of Studies); and the recent ones */
    post("/api/v1/admissions/messages/preview") {
        call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        val body = call.receive<GroupMessageRequest>()
        call.answer { followUp.previewGroup(body) }
    }
    post("/api/v1/admissions/messages") {
        val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        val body = call.receive<GroupMessageRequest>()
        call.answer { followUp.sendGroup(body, user) }
    }
    get("/api/v1/admissions/messages") {
        call.staffUser(config, auth) ?: return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        call.respond(followUp.groupLog())
    }

    /** The admissions report (on screen); PDF and Excel come from /staff/admissions-report */
    get("/api/v1/admissions/report") {
        call.staffUser(config, auth) ?: return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        call.respond(followUp.report())
    }

    /** The clean-out of old applications: what it will delete next; and running it now (Director of Studies) */
    get("/api/v1/admissions/cleanup") {
        call.staffUser(config, auth) ?: return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        call.respond(followUp.cleanupInfo())
    }
    post("/api/v1/admissions/cleanup") {
        val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        call.answer {
            if (user.role != ug.bweranyangi.shared.account.Role.Admin) throw ForbiddenException("Only the Director of Studies can delete old applications")
            followUp.cleanOut(user.fullName, force = true)
            followUp.cleanupInfo()
        }
    }

    /** Admissions overview dashboard figures */
    get("/api/v1/admissions/metrics") {
        call.staffUser(config, auth) ?: return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        call.respond(service.metrics())
    }

    /** A short-lived key for opening printable lists in a new browser tab */
    post("/api/v1/lists/token") {
        val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
        call.respond(PrintLink(PrintTokens.issue(user), PrintTokens.VALID_MINUTES))
    }

    /** Houses, rooms and beds: how full each is, and who is still without a bed */
    route("/api/v1/dormitories") {
        get {
            call.staffUser(config, auth) ?: return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.respond(DormitoriesView(service.liveDormitories(), service.dormitoryReport(), service.takenCounted))
        }
        put {
            val user = call.staffUser(config, auth) ?: return@put call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<DormitoriesRequest>()
            call.answer { service.saveDormitories(body, user); DormitoriesView(service.liveDormitories(), service.dormitoryReport(), service.takenCounted) }
        }
        /** Give a bed to every admitted learner still without one (all classes) */
        post("/allocate") {
            call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.respond(AllocateResult(service.allocateAllMissing()))
        }
    }

    route("/api/v1/admission-settings") {
        // Who changed the fees, deadlines, places and bank details, and when (Director of Studies)
        get("/history") {
            val user = call.staffUser(config, auth) ?: return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            if (user.role != Role.Admin) return@get call.respond(HttpStatusCode.Forbidden, ApiError("Only the Director of Studies can see the settings history"))
            call.respond(service.history(ChangeHistory.SETTINGS))
        }
        get {
            if (!call.isStaff(config, auth)) return@get call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            call.respond(settingsView(service.settings(), service, notifier, config))
        }
        /** The fees structure and the requirements list (Director of Studies) */
        put("/documents") {
            val user = call.staffUser(config, auth) ?: return@put call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<ug.bweranyangi.shared.model.SchoolDocumentsRequest>()
            call.answer { settingsView(service.saveSchoolDocuments(body, user), service, notifier, config) }
        }
        post {
            val user = call.staffUser(config, auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in with an admissions staff account"))
            val body = call.receive<AdmissionSettings>()
            call.answer { settingsView(service.saveSettings(body, user), service, notifier, config) }
        }
    }
}

/** Responds with the result, 404 when nothing was found, or 400 / 403 with a readable message */
private suspend inline fun <reified T : Any> ApplicationCall.answer(block: () -> T?) {
    val result = try {
        block()
    } catch (e: BadRequestException) {
        return respond(HttpStatusCode.BadRequest, ApiError(e.message ?: "Not allowed"))
    } catch (e: ForbiddenException) {
        return respond(HttpStatusCode.Forbidden, ApiError(e.message ?: "Not allowed"))
    }
    when (result) {
        null -> respond(HttpStatusCode.NotFound, ApiError("Application not found"))
        // Parents' ID numbers are shown only in part on staff screens
        is ug.bweranyangi.shared.model.Application -> respond(ParentIds.masked(result))
        else -> respond(result)
    }
}

/** A PDF shown in the browser (not downloaded), never cached */
private suspend fun ApplicationCall.pdfInline(bytes: ByteArray, fileName: String) {
    response.header(HttpHeaders.CacheControl, "private, no-store")
    response.header(
        HttpHeaders.ContentDisposition,
        io.ktor.http.ContentDisposition.Inline.withParameter(io.ktor.http.ContentDisposition.Parameters.FileName, fileName).toString(),
    )
    respondBytes(bytes, io.ktor.http.ContentType.Application.Pdf)
}

/** A signed-in admissions staff account (the legacy shared code has no user, so it cannot record fees) */
private fun ApplicationCall.staffUser(config: AppConfig, auth: AuthService): UserProfile? =
    if (isStaff(config, auth)) currentUser(auth)?.takeIf { it.isAdmissionsStaff } else null

private fun ApplicationCall.group(): ApplicantGroup =
    ApplicantGroup.entries.firstOrNull { it.query == request.queryParameters["group"] } ?: ApplicantGroup.SeniorOne

private fun ApplicationCall.isStaff(config: AppConfig, auth: AuthService): Boolean {
    val token = bearerToken() ?: return false
    if (!config.staffToken.isNullOrBlank() && token == config.staffToken) return true
    val user = currentUser(auth) ?: return false
    if (user.isAdmissionsStaff) return true
    // A signed-in account without permission tried to reach applications: keep a record
    if (request.local.uri.substringBefore('?') == "/api/v1/applications") {
        auth.recordAccess(user, AccessArea.Admissions, SignInSource(clientIp(), request.headers[HttpHeaders.UserAgent]))
    }
    return false
}

private fun settingsView(s: AdmissionSettings, service: AdmissionsService, notifier: ParentNotifier, config: AppConfig) = AdmissionSettingsView(
    settings = s,
    smsEnabled = notifier.smsEnabled,
    emailEnabled = notifier.emailEnabled,
    trackUrl = service.trackUrl,
    simulated = notifier.simulated,
    demoMessagesUrl = if (notifier.simulated) config.publicUrl.trimEnd('/') + "/demo/messages" else null,
    smsCreditLow = ug.bweranyangi.server.common.SmsCredit.low,
)
