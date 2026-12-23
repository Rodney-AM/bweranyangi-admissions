package ug.bweranyangi.server.admissions

import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpHeaders
import io.ktor.http.ContentType
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import ug.bweranyangi.server.web.respondPage
import ug.bweranyangi.server.web.verifyPage
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.request.receiveMultipart
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.common.PublicLimits
import ug.bweranyangi.server.common.clientIp
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.model.ApiError
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.FeeNotice
import ug.bweranyangi.shared.model.SubmitResponse
import ug.bweranyangi.shared.model.TrackResponse
import ug.bweranyangi.shared.model.ValidationErrorResponse
import ug.bweranyangi.shared.validation.ApplicationValidator

/**
 * Public API used by the Compose web portal (and later the Android/iOS apps) for parents:
 * submit an application (no application fee) and track it. No staff token required.
 */
fun Route.publicApi(service: AdmissionsService, config: AppConfig) {
    // Africa's Talking calls this for each SMS with its delivery report. The secret key in the address keeps others out;
    // without a key set up on the server the address does not exist. Always answers 200 so the provider does not resend.
    post("/api/v1/sms/delivery/{key}") {
        val key = config.smsCallbackKey
        val given = call.parameters["key"].orEmpty()
        if (key == null || !java.security.MessageDigest.isEqual(key.toByteArray(), given.toByteArray())) {
            return@post call.respond(HttpStatusCode.NotFound, ApiError("Not found"))
        }
        val p = call.receiveParameters()
        service.recordDelivery(p["id"].orEmpty(), p["status"].orEmpty(), p["failureReason"])
        call.respond(HttpStatusCode.OK, mapOf("ok" to true))
    }

    route("/api/v1/public/applications") {

        post {
            val ip = call.clientIp()
            if (PublicLimits.applications.isBlocked(ip)) {
                return@post call.respond(HttpStatusCode.TooManyRequests, ApiError(PublicLimits.BUSY_MESSAGE))
            }
            var json: String? = null
            var document: UploadedFile? = null
            call.receiveMultipart(formFieldLimit = 6L * 1024 * 1024).forEachPart { part ->
                when (part) {
                    is PartData.FormItem -> if (part.name == "application") json = part.value
                    is PartData.FileItem -> {
                        val bytes = part.provider().readRemaining().readByteArray()
                        if (bytes.isNotEmpty()) document = UploadedFile(part.originalFileName ?: "document", part.contentType?.toString(), bytes)
                    }
                    else -> Unit
                }
                part.dispose()
            }

            val submitted = json?.let { runCatching { BwerasJson.decodeFromString(Application.serializer(), it) }.getOrNull() }
                ?: return@post call.respond(HttpStatusCode.BadRequest, ApiError("Missing or invalid application"))

            // Never trust identity, fee or status fields sent by the client
            val now = service.now()
            val app = submitted.copy(
                id = service.newId(submitted.entryClass),
                status = ApplicationStatus.Submitted,
                admissionNumber = null,
                reviewNote = null,
                commitmentFee = null,
                residence = ug.bweranyangi.shared.model.Residence.Boarding,
                notices = emptyList(),
                documentPath = null,
                createdAt = now,
                updatedAt = now,
            )

            val (saved, result) = service.submit(app, document)
            if (saved == null) {
                return@post call.respond(
                    HttpStatusCode.UnprocessableEntity,
                    ValidationErrorResponse("Please correct the highlighted fields", result.errors),
                )
            }
            // A repeated submission returns the application already received: no second count or message
            if (saved.id == app.id) {
                PublicLimits.applications.record(ip)
                service.sendApplicationReceived(saved.id)
            }

            call.respond(SubmitResponse(saved.id, saved.entryClass, demo = config.isDemo))
        }

        /** Parents track by reference + the phone number used on the form */
        get("/{id}") {
            if (!PublicLimits.tracking.allow(call.clientIp())) {
                return@get call.respond(HttpStatusCode.TooManyRequests, ApiError(PublicLimits.BUSY_MESSAGE))
            }
            val app = service.find(call.parameters["id"].orEmpty())
            val phone = ApplicationValidator.normalisePhone(call.request.queryParameters["phone"].orEmpty())
            if (app == null || phone.isBlank() || (app.guardian.phone != phone && app.guardian.altPhone != phone)) {
                return@get call.respond(HttpStatusCode.NotFound, ApiError("No application matches that reference and phone number"))
            }
            call.respond(
                TrackResponse(
                    id = app.id,
                    entryClass = app.entryClass,
                    learnerName = app.learner.fullName,
                    status = app.status,
                    admissionNumber = app.admissionNumber,
                    // Stream and house are not shown to parents: streams can change when the school rebalances them
                    submittedAt = app.createdAt,
                    fee = feeNotice(service, app),
                    reporting = if (app.status == ApplicationStatus.Admitted) service.settings().reportingFor(app.entryClass) else null,
                    interview = app.interview?.takeIf { !it.done && app.status != ApplicationStatus.Admitted && app.status != ApplicationStatus.Rejected }
                        ?.let { ug.bweranyangi.shared.model.InterviewNotice(it.kind, it.date, it.time, it.place, it.note) },
                    placeReleased = app.released != null,
                    letterUrl = service.parentLetterUrl(app),
                ),
            )
        }
    }

    /** The parent's admission letter (PDF): the link from the admission email or the tracking page */
    get("/letter/{file}") {
        if (!PublicLimits.tracking.allow(call.clientIp())) {
            return@get call.respond(HttpStatusCode.TooManyRequests, ApiError(PublicLimits.BUSY_MESSAGE))
        }
        val id = call.parameters["file"].orEmpty().removeSuffix(".pdf")
        val app = service.find(id)
        val code = app?.letter?.code
        if (app == null || code == null || !PrintTokens.isLetterKey(id, code, call.request.queryParameters["k"])) {
            return@get call.respond(HttpStatusCode.NotFound, ApiError("This letter link is not valid. Track the application to get a new one, or call the school."))
        }
        val pdf = service.letterPdf(id)
            ?: return@get call.respond(HttpStatusCode.Gone, ApiError("There is no admission letter for this application: the place is not (or no longer) held. Please call the school."))
        call.response.header(HttpHeaders.CacheControl, "private, no-store")
        call.response.header(
            HttpHeaders.ContentDisposition,
            io.ktor.http.ContentDisposition.Inline.withParameter(io.ktor.http.ContentDisposition.Parameters.FileName, "Admission letter ${app.learner.fullName}.pdf").toString(),
        )
        call.respondBytes(pdf, ContentType.Application.Pdf)
    }

    /** Anyone checks an admission letter: the QR code opens /verify/CODE; /verify?code=... from the form */
    get("/verify") {
        val typed = call.request.queryParameters["code"]?.takeIf { it.isNotBlank() }
        if (typed != null) return@get call.respondRedirect("/verify/" + ug.bweranyangi.shared.model.LetterCodes.normalise(typed).ifEmpty { "-" })
        call.respondPage("Check an admission letter") { verifyPage(null, null) }
    }
    get("/verify/{code}") {
        if (!PublicLimits.tracking.allow(call.clientIp())) {
            return@get call.respond(HttpStatusCode.TooManyRequests, ApiError(PublicLimits.BUSY_MESSAGE))
        }
        val typed = call.parameters["code"].orEmpty()
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.response.header("X-Robots-Tag", "noindex")
        call.respondPage("Check an admission letter") { verifyPage(typed, service.findByLetter(typed)) }
    }
}

/** Commitment fee details for the parent - only once the learner is admitted */
fun feeNotice(service: AdmissionsService, app: Application): FeeNotice? {
    val fee = app.commitmentFee ?: return null
    if (app.status != ApplicationStatus.Admitted) return null
    val s = service.settings()
    return FeeNotice(
        amountUgx = fee.amountUgx, dueDate = fee.dueDate, status = fee.status, receiptNumber = fee.receiptNumber,
        bankName = s.bankName, accountName = s.accountName, accountNumber = s.accountNumber, branch = s.branch,
        instructions = s.instructions,
        collectionInstructions = s.collectionInstructions,
    )
}
