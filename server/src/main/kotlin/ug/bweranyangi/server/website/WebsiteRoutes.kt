package ug.bweranyangi.server.website

import io.ktor.http.ContentDisposition
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.serialization.KSerializer
import ug.bweranyangi.server.admissions.UploadedFile
import ug.bweranyangi.server.auth.AuthService
import ug.bweranyangi.server.auth.currentUser
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.common.NotFoundException
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.ApiError
import ug.bweranyangi.shared.website.DownloadDoc
import ug.bweranyangi.shared.website.GalleryPhoto
import ug.bweranyangi.shared.website.NewsPost
import ug.bweranyangi.shared.website.SchoolEvent
import ug.bweranyangi.shared.website.SiteSettings

/** Reads a multipart request: a JSON "item" plus an optional "file" */
private suspend fun <T> ApplicationCall.receiveItemAndFile(serializer: KSerializer<T>): Pair<T, UploadedFile?> {
    var json: String? = null
    var file: UploadedFile? = null
    receiveMultipart(formFieldLimit = 25L * 1024 * 1024).forEachPart { part ->
        when (part) {
            is PartData.FormItem -> if (part.name == "item") json = part.value
            is PartData.FileItem -> {
                val bytes = part.provider().readRemaining().readByteArray()
                if (bytes.isNotEmpty()) file = UploadedFile(part.originalFileName ?: "file", part.contentType?.toString(), bytes)
            }
            else -> Unit
        }
        part.dispose()
    }
    val item = json?.let { runCatching { BwerasJson.decodeFromString(serializer, it) }.getOrNull() }
        ?: throw BadRequestException("Missing or invalid data")
    return item to file
}

/** Uploaded website photos and documents (public) */
fun Route.websiteMedia(web: WebsiteService) {
    get("/media/{id}/{name}") {
        val media = web.media(call.parameters["id"].orEmpty(), call.parameters["name"].orEmpty())
        if (media == null) {
            call.respond(HttpStatusCode.NotFound)
            return@get
        }
        val inline = media.name.endsWith(".jpg") || media.name.endsWith(".jpeg") || media.name.endsWith(".png") || media.name.endsWith(".pdf")
        call.response.header(
            HttpHeaders.ContentDisposition,
            (if (inline) ContentDisposition.Inline else ContentDisposition.Attachment)
                .withParameter(ContentDisposition.Parameters.FileName, media.name).toString(),
        )
        call.response.header(HttpHeaders.CacheControl, "public, max-age=86400")
        call.respondFile(media.file)
    }
}

/** Website content management - Admin accounts only (checked in [WebsiteService]) */
fun Route.websiteAdminApi(auth: AuthService, web: WebsiteService) {
    route("/api/v1/web") {
        suspend fun ApplicationCall.withAdmin(block: suspend (UserProfile) -> Unit) {
            val user = currentUser(auth)
            if (user == null) {
                respond(HttpStatusCode.Unauthorized, ApiError("Please sign in"))
                return
            }
            try {
                block(user)
            } catch (e: ForbiddenException) {
                respond(HttpStatusCode.Forbidden, ApiError(e.message ?: "Not allowed"))
            } catch (e: NotFoundException) {
                respond(HttpStatusCode.NotFound, ApiError(e.message ?: "Not found"))
            } catch (e: BadRequestException) {
                respond(HttpStatusCode.UnprocessableEntity, ApiError(e.message ?: "Invalid request"))
            }
        }

        get("/overview") { call.withAdmin { call.respond(web.overview(it)) } }
        post("/news") {
            call.withAdmin {
                val (post, photo) = call.receiveItemAndFile(NewsPost.serializer())
                call.respond(web.saveNews(it, post, photo))
            }
        }
        post("/events") { call.withAdmin { call.respond(web.saveEvent(it, call.receive<SchoolEvent>())) } }
        post("/gallery") {
            call.withAdmin {
                val (photo, file) = call.receiveItemAndFile(GalleryPhoto.serializer())
                call.respond(web.addPhoto(it, photo, file))
            }
        }
        post("/downloads") {
            call.withAdmin {
                val (doc, file) = call.receiveItemAndFile(DownloadDoc.serializer())
                call.respond(web.addDownload(it, doc, file))
            }
        }
        post("/messages/{id}/handled") {
            call.withAdmin {
                web.markHandled(it, call.parameters["id"].orEmpty(), call.receive<Boolean>())
                call.respond(HttpStatusCode.NoContent)
            }
        }
        get("/photo-choices") { call.withAdmin { call.respond(ug.bweranyangi.server.web.allPhotoChoices(web.uploadedPhotos())) } }
        put("/settings") { call.withAdmin { call.respond(web.saveSettings(it, call.receive<SiteSettings>())) } }
        delete("/items/{id}") {
            call.withAdmin {
                web.delete(it, call.parameters["id"].orEmpty())
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
