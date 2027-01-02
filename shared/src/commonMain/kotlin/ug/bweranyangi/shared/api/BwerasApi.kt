package ug.bweranyangi.shared.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import ug.bweranyangi.shared.model.DesktopAppRelease
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.AdmissionSettingsView
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.FeeReceiptRequest
import ug.bweranyangi.shared.model.NotifyRequest
import ug.bweranyangi.shared.model.PlacementRequest
import ug.bweranyangi.shared.model.DormHouse
import ug.bweranyangi.shared.model.DormitoriesRequest
import ug.bweranyangi.shared.model.DormitoriesView
import ug.bweranyangi.shared.model.PrintLink
import ug.bweranyangi.shared.model.CloseOutResult
import ug.bweranyangi.shared.model.AdmissionMetrics
import ug.bweranyangi.shared.model.WalkInRequest
import ug.bweranyangi.shared.model.BalanceResult
import ug.bweranyangi.shared.model.ListFormat
import ug.bweranyangi.shared.model.ListOptions
import ug.bweranyangi.shared.model.AllocateResult
import ug.bweranyangi.shared.model.ApplicationStats
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.DecisionRequest
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.SubmitResponse
import ug.bweranyangi.shared.model.TrackResponse
import ug.bweranyangi.shared.model.ValidationErrorResponse

/**
 * Categories in the admissions dashboard: the two main intakes (S.1 after PLE, S.5 after UCE)
 * and each transfer class on its own.
 */
enum class ApplicantGroup(val label: String, val query: String, val entryClass: EntryClass, val note: String) {
    SeniorOne("Senior One", "s1", EntryClass.S1, "PLE applicants"),
    SeniorFive("Senior Five", "s5", EntryClass.S5, "UCE applicants"),
    SeniorTwo("Senior Two", "s2", EntryClass.S2, "Transfers"),
    SeniorThree("Senior Three", "s3", EntryClass.S3, "Transfers"),
    SeniorFour("Senior Four", "s4", EntryClass.S4, "Transfers • UCE class"),
    SeniorSix("Senior Six", "s6", EntryClass.S6, "Transfers • UACE class"),
    ;

    val isMainIntake: Boolean get() = entryClass.isMainIntake

    companion object {
        val mainIntakes get() = entries.filter { it.isMainIntake }
        val transfers get() = entries.filter { !it.isMainIntake }
    }
}

val BwerasJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

open class ApiException(message: String) : Exception(message)

/** The server rejected the form; [errors] maps field keys to messages */
class ValidationException(val errors: Map<String, String>) : ApiException("Please correct the highlighted fields")

/** A document chosen by the user (result slip / report card) */
class PickedFile(val name: String, val mimeType: String, val bytes: ByteArray)

/**
 * Typed client for the Bweranyangi server API, used by the Desktop, Web, Android and iOS apps.
 * The HTTP engine is picked automatically per platform (CIO on JVM, Fetch in the browser, Darwin on iOS).
 */
class BwerasApi(
    private val baseUrl: String,
    private val staffToken: String = "",
    private val client: HttpClient = HttpClient {
        install(ContentNegotiation) { json(BwerasJson) }
        expectSuccess = false
    },
) {
    private val api get() = baseUrl.trimEnd('/') + "/api/v1"

    /** The session token (the office app's document preview uses it) */
    val token: String get() = staffToken

    suspend fun applications(group: ApplicantGroup): List<Application> =
        cached("applications/${group.query}") {
            client.get("$api/applications") {
                parameter("group", group.query)
                auth()
            }
        }

    suspend fun stats(group: ApplicantGroup): ApplicationStats =
        cached("stats/${group.query}") {
            client.get("$api/applications/stats") {
                parameter("group", group.query)
                auth()
            }
        }

    suspend fun decide(id: String, status: ApplicationStatus, note: String? = null, notifyParent: Boolean = true): Application =
        client.post("$api/applications/$id/decision") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(DecisionRequest(status, note, notifyParent))
        }.orThrow().body()

    suspend fun recordFee(id: String, request: FeeReceiptRequest): Application =
        client.post("$api/applications/$id/fee") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.orThrow().body()

    suspend fun notifyParent(id: String, sendSms: Boolean): Application =
        client.post("$api/applications/$id/notify") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(NotifyRequest(sendSms))
        }.orThrow().body()

    suspend fun setPlacement(id: String, stream: String?, house: String?, room: String? = null): Application =
        client.post("$api/applications/$id/placement") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(PlacementRequest(stream, house, room))
        }.orThrow().body()

    /** Confirms (or clears) that an S.5 applicant is in S.4 at Bweranyangi now */
    suspend fun setReturning(id: String, verified: Boolean): Application =
        client.post("$api/applications/$id/returning") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(ug.bweranyangi.shared.model.ReturningRequest(verified))
        }.orThrow().body()

    /** Records the parent's NIN or passport number on an application marked "ID to follow" */
    suspend fun setParentId(id: String, nin: String, passport: String): Application =
        client.post("$api/applications/$id/parent-id") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(ug.bweranyangi.shared.model.ParentIdRequest(nin, passport))
        }.orThrow().body()

    /** The office corrects the parent's phone numbers and email; optionally sends the last SMS again to the new number */
    suspend fun updateContact(id: String, request: ug.bweranyangi.shared.model.ContactRequest): Application =
        client.post("$api/applications/$id/contact") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.orThrow().body()

    /** The clean-out of old applications: what is due, when it last ran */
    suspend fun cleanupInfo(): ug.bweranyangi.shared.model.CleanupInfo =
        client.get("$api/admissions/cleanup") { auth() }.orThrow().body()

    /** Director of Studies: delete the applications that are due now */
    suspend fun runCleanup(): ug.bweranyangi.shared.model.CleanupInfo =
        client.post("$api/admissions/cleanup") { auth() }.orThrow().body()

    /** Reporting day: the admitted learner whose admission letter has this code (typed, or a scanned QR address) */
    suspend fun lookupLetter(code: String): Application =
        client.post("$api/applications/letter-lookup") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(ug.bweranyangi.shared.model.LetterLookupRequest(code))
        }.orThrow().body()

    /** The parent's full NIN / passport number (Director of Studies only; each look is logged) */
    suspend fun revealParentId(id: String): ug.bweranyangi.shared.model.ParentIdView =
        client.get("$api/applications/$id/parent-id") { auth() }.orThrow().body()

    /** Opens one learner's admission letter (PDF) in a browser tab for 30 minutes (key from [printLink]) */
    fun letterUrl(link: PrintLink, id: String): String = "$api/applications/$id/letter?t=${link.token}"

    /** The fees structure or requirements list of a level as a headed document (key from [printLink]) */
    fun schoolDocumentUrl(link: PrintLink, kind: ug.bweranyangi.shared.model.SchoolDocumentKind, level: ug.bweranyangi.shared.model.SchoolLevel): String =
        "$api/applications/documents/${kind.slug}?level=${level.name}&t=${link.token}"

    /** Director of Studies: saves the fees structure and the requirements list */
    suspend fun saveSchoolDocuments(fees: ug.bweranyangi.shared.model.FeesStructure, requirements: ug.bweranyangi.shared.model.RequirementsList): AdmissionSettingsView =
        client.put("$api/admission-settings/documents") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(ug.bweranyangi.shared.model.SchoolDocumentsRequest(fees, requirements))
        }.orThrow().body()

    /** Every admission letter of a class in one PDF, for printing (key from [printLink]) */
    fun lettersUrl(link: PrintLink, group: ApplicantGroup): String = "$api/applications/letters?group=${group.query}&t=${link.token}"

    /** Places every admitted learner of the group who has no stream or house yet */
    suspend fun allocateMissing(group: ApplicantGroup): AllocateResult =
        client.post("$api/applications/allocate") {
            parameter("group", group.query)
            auth()
        }.orThrow().body()

    /** Houses, rooms and beds, and how full they are */
    suspend fun dormitories(): DormitoriesView =
        client.get("$api/dormitories") { auth() }.orThrow().body()

    /** Director of Studies: save houses, rooms, beds and beds taken by continuing students */
    suspend fun saveDormitories(houses: List<DormHouse>): DormitoriesView =
        client.put("$api/dormitories") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(DormitoriesRequest(houses))
        }.orThrow().body()

    /** Give a bed to every admitted learner still without one */
    suspend fun allocateBeds(): AllocateResult =
        client.post("$api/dormitories/allocate") { auth() }.orThrow().body()

    /** Walk-in learner entered by the office (admitted straight away unless admitNow = false) */
    suspend fun addWalkIn(request: WalkInRequest): Application =
        client.post("$api/applications/walk-in") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.orThrow().body()

    /** Director of Studies: share a class evenly across the streams its numbers need */
    suspend fun balanceStreams(group: ApplicantGroup): BalanceResult =
        client.post("$api/applications/balance-streams") {
            parameter("group", group.query)
            auth()
        }.orThrow().body()

    /** Places full: everyone still waiting in the class becomes "not admitted" (and is told if [send]) */
    suspend fun closeOut(group: ApplicantGroup, send: Boolean): CloseOutResult =
        client.post("$api/applications/close-out") {
            parameter("group", group.query)
            auth()
            contentType(ContentType.Application.Json)
            setBody(NotifyRequest(send))
        }.orThrow().body()

    /** Admissions overview dashboard */
    suspend fun metrics(): AdmissionMetrics = cached("metrics") { client.get("$api/admissions/metrics") { auth() } }

    /** The uploaded result slip / report card (signed-in staff) */
    suspend fun document(id: String): ByteArray = client.get("$api/applications/$id/document") { auth() }.orThrow().body()

    /** Address that opens the uploaded document in a browser tab for 30 minutes (key from [printLink]) */
    fun documentUrl(link: PrintLink, id: String): String = "$api/applications/$id/document?t=${link.token}"

    suspend fun printLink(): PrintLink = client.post("$api/lists/token") { auth() }.orThrow().body()

    /** Admission list in the chosen format (print page, PDF, Word or Excel), opened in a new tab */
    fun listUrl(link: PrintLink, options: ListOptions, format: ListFormat): String =
        baseUrl.trimEnd('/') + "/staff/lists?" + options.toQuery() + "&format=${format.key}&t=${link.token}"

    // ------------------------------------------------------------------ after the decision

    /** Applications that look like another one, by application id */
    suspend fun duplicates(group: ApplicantGroup): Map<String, List<ug.bweranyangi.shared.model.DuplicateHint>> =
        cached("duplicates/${group.query}") { client.get("$api/applications/duplicates") { parameter("group", group.query); auth() } }

    /** Who changed an application, when, and what (newest first) */
    suspend fun applicationHistory(id: String): List<ug.bweranyangi.shared.model.HistoryEntry> =
        client.get("$api/applications/$id/history") { auth() }.orThrow().body()

    /** Who changed the admission settings (Director of Studies) */
    suspend fun settingsHistory(): List<ug.bweranyangi.shared.model.HistoryEntry> =
        client.get("$api/admission-settings/history") { auth() }.orThrow().body()

    suspend fun waitingList(group: ApplicantGroup): ug.bweranyangi.shared.model.WaitingListView =
        client.get("$api/applications/waiting-list") { parameter("group", group.query); auth() }.orThrow().body()

    suspend fun offerNext(group: ApplicantGroup, count: Int = 1): ug.bweranyangi.shared.model.ReleaseResult =
        client.post("$api/applications/offer-next") {
            parameter("group", group.query); auth(); contentType(ContentType.Application.Json)
            setBody(ug.bweranyangi.shared.model.OfferNextRequest(count))
        }.orThrow().body()

    suspend fun release(id: String, request: ug.bweranyangi.shared.model.ReleaseRequest): ug.bweranyangi.shared.model.ReleaseResult =
        client.post("$api/applications/$id/release") { auth(); contentType(ContentType.Application.Json); setBody(request) }.orThrow().body()

    suspend fun releaseOverdue(group: ApplicantGroup, request: ug.bweranyangi.shared.model.ReleaseOverdueRequest): ug.bweranyangi.shared.model.ReleaseResult =
        client.post("$api/applications/release-overdue") {
            parameter("group", group.query); auth(); contentType(ContentType.Application.Json); setBody(request)
        }.orThrow().body()

    suspend fun markReported(id: String, reported: Boolean): Application =
        client.post("$api/applications/$id/reported") {
            auth(); contentType(ContentType.Application.Json); setBody(ug.bweranyangi.shared.model.ReportedRequest(reported))
        }.orThrow().body()

    suspend fun scheduleInterview(id: String, request: ug.bweranyangi.shared.model.InterviewRequest): Application =
        client.post("$api/applications/$id/interview") { auth(); contentType(ContentType.Application.Json); setBody(request) }.orThrow().body()

    suspend fun recordInterview(id: String, request: ug.bweranyangi.shared.model.InterviewResultRequest): Application =
        client.post("$api/applications/$id/interview/result") { auth(); contentType(ContentType.Application.Json); setBody(request) }.orThrow().body()

    suspend fun sendReminders(): ug.bweranyangi.shared.model.ReminderResult =
        client.post("$api/admissions/reminders") { auth() }.orThrow().body()

    suspend fun previewGroupMessage(request: ug.bweranyangi.shared.model.GroupMessageRequest): ug.bweranyangi.shared.model.GroupMessagePreview =
        client.post("$api/admissions/messages/preview") { auth(); contentType(ContentType.Application.Json); setBody(request) }.orThrow().body()

    suspend fun sendGroupMessage(request: ug.bweranyangi.shared.model.GroupMessageRequest): ug.bweranyangi.shared.model.GroupMessageLog =
        client.post("$api/admissions/messages") { auth(); contentType(ContentType.Application.Json); setBody(request.copy(preview = false)) }.orThrow().body()

    suspend fun groupMessages(): List<ug.bweranyangi.shared.model.GroupMessageLog> =
        client.get("$api/admissions/messages") { auth() }.orThrow().body()

    suspend fun admissionsReport(): ug.bweranyangi.shared.model.AdmissionsReport =
        cached("admissions-report") { client.get("$api/admissions/report") { auth() } }

    /** The admissions report as a PDF or Excel file (format "pdf" or "xlsx") */
    fun reportUrl(link: PrintLink, format: String): String =
        baseUrl.trimEnd('/') + "/staff/admissions-report?format=$format&t=${link.token}"

    suspend fun admissionSettings(): AdmissionSettingsView =
        cached("admission-settings") { client.get("$api/admission-settings") { auth() } }

    /** Director of Studies only */
    suspend fun saveAdmissionSettings(settings: AdmissionSettings): AdmissionSettingsView =
        client.post("$api/admission-settings") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(settings)
        }.orThrow().body()

    // ------------------------------------------------------------------
    // Public (parents) - no staff token needed
    // ------------------------------------------------------------------

    /** Submits a new application with its document. Throws [ValidationException] on invalid input. */
    suspend fun submitApplication(app: Application, document: PickedFile): SubmitResponse {
        val response = client.submitFormWithBinaryData(
            url = "$api/public/applications",
            formData = formData {
                append("application", BwerasJson.encodeToString(Application.serializer(), app))
                append(
                    "document",
                    document.bytes,
                    Headers.build {
                        append(HttpHeaders.ContentDisposition, "filename=\"${document.name.replace("\"", "")}\"")
                        append(HttpHeaders.ContentType, document.mimeType)
                    },
                )
            },
        )
        if (response.status == HttpStatusCode.UnprocessableEntity) {
            throw ValidationException(response.body<ValidationErrorResponse>().errors)
        }
        return response.orThrow().body()
    }

    /** Looks up an application by reference + the parent's phone number */
    suspend fun track(reference: String, phone: String): TrackResponse? {
        val response = client.get("$api/public/applications/${reference.trim()}") {
            parameter("phone", phone)
        }
        if (response.status == HttpStatusCode.NotFound) return null
        return response.orThrow().body()
    }

    /** Throws if the school website cannot be reached (used for the connection indicator and "Test connection") */
    suspend fun ping() {
        client.get(baseUrl.trimEnd('/') + "/health").orThrow()
    }

    /** A file from a full address, e.g. an admission list from [listUrl] (desktop app: saved with "Save as") */
    suspend fun download(url: String): ByteArray = client.get(url).orThrow().body()

    /** The newest office app the school has published (for "A new version is available") */
    suspend fun desktopRelease(): DesktopAppRelease = client.get("$api/desktop-app").orThrow().body()

    /** Raw bytes of a server file, e.g. "/static/brand/badge.png" */
    suspend fun bytes(path: String): ByteArray = client.get(baseUrl.trimEnd('/') + path).orThrow().body()

    fun documentUrl(id: String): String = "$api/applications/$id/document?token=$staffToken"

    private fun io.ktor.client.request.HttpRequestBuilder.auth() {
        header(HttpHeaders.Authorization, "Bearer $staffToken")
    }

    /**
     * A staff reading that is remembered in [OfflineCache]: if the server cannot be reached, the last copy is
     * returned instead (server refusals such as "not allowed" are never replaced by the copy).
     */
    private suspend inline fun <reified T> cached(key: String, fetch: () -> HttpResponse): T {
        val cacheKey = "$baseUrl|$staffToken|$key"
        val text = try {
            fetch().orThrow().bodyAsText().also { if (staffToken.isNotBlank()) OfflineCache.put(cacheKey, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            (if (staffToken.isNotBlank()) OfflineCache.get(cacheKey) else null) ?: throw e
        }
        return BwerasJson.decodeFromString<T>(text)
    }

    private suspend fun HttpResponse.orThrow(): HttpResponse {
        if (!status.isSuccess()) {
            val text = bodyAsText()
            val msg = runCatching { BwerasJson.decodeFromString(ug.bweranyangi.shared.model.ApiError.serializer(), text).message }.getOrNull()
            throw ApiException(msg ?: "Server error ${status.value}: ${text.take(200)}")
        }
        return this
    }

    fun close() = client.close()

    companion object {
        fun groupOf(cls: EntryClass): ApplicantGroup = ApplicantGroup.entries.first { it.entryClass == cls }
    }
}
