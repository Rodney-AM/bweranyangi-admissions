package ug.bweranyangi.server.preview

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ug.bweranyangi.server.auth.AuthService
import ug.bweranyangi.server.auth.currentUser
import ug.bweranyangi.shared.model.ApiError

/**
 * POST /api/v1/preview?name=file.docx with the file as the body: the same document as a PDF, for the office app's
 * own preview. Any signed-in account; nothing is stored.
 */
fun Route.previewRoutes(auth: AuthService) {
    post("/api/v1/preview") {
        call.currentUser(auth) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Please sign in again"))
        val name = call.request.queryParameters["name"].orEmpty().take(200)
        if (!DocumentPreview.canConvert(name)) return@post call.respond(HttpStatusCode.BadRequest, ApiError("This kind of file cannot be previewed. Save it and open it in its usual program."))
        val declared = call.request.headers["Content-Length"]?.toLongOrNull() ?: 0L
        if (declared > DocumentPreview.MAX_BYTES) return@post call.respond(HttpStatusCode.PayloadTooLarge, ApiError("The file is too large to preview (more than 25 MB)."))
        val bytes = call.receive<ByteArray>()
        if (bytes.size > DocumentPreview.MAX_BYTES) return@post call.respond(HttpStatusCode.PayloadTooLarge, ApiError("The file is too large to preview (more than 25 MB)."))
        try {
            val pdf = withContext(Dispatchers.IO) { DocumentPreview.toPdf(bytes, name) }
            call.respondBytes(pdf, ContentType.Application.Pdf)
        } catch (e: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, ApiError(e.message ?: "This file could not be previewed"))
        }
    }
}
