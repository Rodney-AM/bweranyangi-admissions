package ug.bweranyangi.shared.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import ug.bweranyangi.shared.model.ApiError

/**
 * Office app document preview: fetches a file, and asks the server to turn a Word, Excel, PowerPoint or text file
 * into a PDF that the app can show in its own preview.
 */
object PreviewApi {
    private val client by lazy { HttpClient { expectSuccess = false } }

    /** File types the server can turn into a PDF (lower case, without the dot) */
    val convertible = setOf("doc", "docx", "docm", "dot", "dotx", "xls", "xlsx", "xlsm", "ppt", "pptx", "pps", "ppsx", "pptm", "txt", "csv", "md", "log")

    private fun abs(baseUrl: String, url: String) = if (url.startsWith("http")) url else baseUrl.trimEnd('/') + "/" + url.trimStart('/')

    /** The file at [url] (absolute, or a path on the school's server) */
    suspend fun download(baseUrl: String, url: String, token: String? = null): ByteArray {
        val r = client.get(abs(baseUrl, url)) { token?.takeIf { it.isNotBlank() }?.let { header(HttpHeaders.Authorization, "Bearer $it") } }
        if (!r.status.isSuccess()) throw ApiException(if (r.status.value == 404) "The file is no longer on the server." else "Could not fetch the file (error ${r.status.value}).")
        return r.body()
    }

    /** The document as a PDF */
    suspend fun toPdf(baseUrl: String, token: String, bytes: ByteArray, fileName: String): ByteArray {
        val r = client.post(baseUrl.trimEnd('/') + "/api/v1/preview") {
            header(HttpHeaders.Authorization, "Bearer $token")
            parameter("name", fileName)
            contentType(ContentType.Application.OctetStream)
            setBody(bytes)
        }
        if (!r.status.isSuccess()) {
            val text = r.bodyAsText()
            throw ApiException(runCatching { BwerasJson.decodeFromString(ApiError.serializer(), text).message }.getOrNull() ?: "The preview could not be made (error ${r.status.value}).")
        }
        return r.body()
    }
}
