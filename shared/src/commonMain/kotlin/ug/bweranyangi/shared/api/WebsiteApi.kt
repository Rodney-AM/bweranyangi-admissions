package ug.bweranyangi.shared.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.KSerializer
import ug.bweranyangi.shared.model.ApiError
import ug.bweranyangi.shared.website.DownloadDoc
import ug.bweranyangi.shared.website.GalleryPhoto
import ug.bweranyangi.shared.website.NewsPost
import ug.bweranyangi.shared.website.SchoolEvent
import ug.bweranyangi.shared.website.SiteSettings
import ug.bweranyangi.shared.website.PhotoChoice
import ug.bweranyangi.shared.website.WebsiteOverview

/** Website content management (Director of Studies / Admin accounts). Same staff sign-in as the admissions dashboard. */
class WebsiteApi(baseUrl: String, private val token: String, private val client: HttpClient) {
    private val api = baseUrl.trimEnd('/') + "/api/v1/web"
    private val baseUrlRoot = baseUrl.trimEnd('/')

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

    private suspend fun <T> multipart(path: String, serializer: KSerializer<T>, item: T, file: PickedFile?): HttpResponse =
        client.submitFormWithBinaryData(
            url = "$api$path",
            formData = formData {
                append("item", BwerasJson.encodeToString(serializer, item))
                if (file != null) {
                    append(
                        "file",
                        file.bytes,
                        Headers.build {
                            append(HttpHeaders.ContentDisposition, "filename=\"${file.name.replace("\"", "")}\"")
                            append(HttpHeaders.ContentType, file.mimeType)
                        },
                    )
                }
            },
        ) { auth() }.orThrow()

    suspend fun overview(): WebsiteOverview = client.get("$api/overview") { auth() }.orThrow().body()

    // ---- news
    suspend fun saveNews(post: NewsPost, photo: PickedFile?): NewsPost = multipart("/news", NewsPost.serializer(), post, photo).body()

    // ---- events
    suspend fun saveEvent(event: SchoolEvent): SchoolEvent =
        client.post("$api/events") { auth(); contentType(ContentType.Application.Json); setBody(event) }.orThrow().body()

    // ---- gallery
    suspend fun addPhoto(photo: GalleryPhoto, file: PickedFile): GalleryPhoto = multipart("/gallery", GalleryPhoto.serializer(), photo, file).body()

    // ---- downloads
    suspend fun addDownload(doc: DownloadDoc, file: PickedFile): DownloadDoc = multipart("/downloads", DownloadDoc.serializer(), doc, file).body()

    // ---- messages
    suspend fun markHandled(messageId: String, handled: Boolean) {
        client.post("$api/messages/$messageId/handled") { auth(); contentType(ContentType.Application.Json); setBody(handled) }.orThrow()
    }

    // ---- settings
    /** Every gallery photo (old website + uploaded) that can go in the home page slideshow */
    suspend fun photoChoices(): List<PhotoChoice> = client.get("$api/photo-choices") { auth() }.orThrow().body()

    /** Raw bytes of a picture on the website (for thumbnails in the admin panel) */
    suspend fun imageBytes(path: String): ByteArray = client.get(baseUrlRoot + path).orThrow().body()

    suspend fun saveSettings(settings: SiteSettings): SiteSettings =
        client.put("$api/settings") { auth(); contentType(ContentType.Application.Json); setBody(settings) }.orThrow().body()

    /** Deletes a news post, event, photo, download or message */
    suspend fun delete(id: String) {
        client.delete("$api/items/$id") { auth() }.orThrow()
    }
}
