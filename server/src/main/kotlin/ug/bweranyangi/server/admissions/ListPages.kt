package ug.bweranyangi.server.admissions

import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import java.security.SecureRandom
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Base64
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ParentIds
import ug.bweranyangi.shared.model.ListColumn
import ug.bweranyangi.shared.model.ListOnly
import ug.bweranyangi.shared.model.ListFormat
import ug.bweranyangi.shared.model.ListGrouping
import ug.bweranyangi.shared.model.DormHouse
import ug.bweranyangi.shared.model.DormRoom
import ug.bweranyangi.shared.model.ListLayout
import ug.bweranyangi.shared.model.ListOptions
import ug.bweranyangi.shared.model.ListSort
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.Residence
import ug.bweranyangi.shared.school.Admissions

/**
 * Short-lived keys for the lists and result slips. The staff app asks for one, then opens /staff/lists?...&t=KEY in a
 * new tab, so the sign-in token never appears in a URL or the browser history.
 * A key is signed (HMAC-SHA256: account id + expiry), not stored, so it stays valid when the server sleeps and wakes
 * (serverless hosting) or runs on several instances. Keep BWERAS_SIGNING_KEY the same across deploys.
 */
object PrintTokens {
    const val VALID_MINUTES = 30
    private var key: ByteArray = ByteArray(32).also(SecureRandom()::nextBytes)
    private var lookup: (String) -> UserProfile? = { null }

    /** Called once at start-up: the signing key (from Secret Manager) and how to load an account */
    fun configure(signingKey: String?, findUser: (String) -> UserProfile?) {
        signingKey?.takeIf { it.length >= 16 }?.let { key = it.toByteArray() }
        lookup = findUser
    }

    private fun sign(text: String): String {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(text.toByteArray()))
    }

    /** The key in a parent's admission letter link: it does not expire, and only this server can make it */
    fun letterKey(id: String, code: String): String = sign("letter.$id.$code").take(24)

    fun isLetterKey(id: String, code: String, key: String?): Boolean =
        key != null && java.security.MessageDigest.isEqual(letterKey(id, code).toByteArray(), key.toByteArray())

    fun issue(user: UserProfile): String {
        val body = "${user.id}.${System.currentTimeMillis() + VALID_MINUTES * 60_000L}"
        return "$body.${sign(body)}"
    }

    /** The account behind a key, if the key is genuine, not expired, and the account may still see admissions */
    fun user(token: String?): UserProfile? {
        val parts = token?.split('.') ?: return null
        if (parts.size != 3) return null
        val body = "${parts[0]}.${parts[1]}"
        if (!java.security.MessageDigest.isEqual(sign(body).toByteArray(), parts[2].toByteArray())) return null
        if ((parts[1].toLongOrNull() ?: return null) < System.currentTimeMillis()) return null
        return lookup(parts[0])?.takeIf { it.active && it.isAdmissionsStaff }
    }
}

/** One page group: a stream, a house, or the whole list */
class ListGroup(val title: String, val subtitle: String, val rows: List<List<String>>)

/** Everything a renderer needs; the same for print, PDF, Word and Excel */
class ListDoc(
    val heading: String,
    val scope: String,
    val printedLine: String,
    val columns: List<ListColumn>,
    val layout: ListLayout,
    val groups: List<ListGroup>,
    val signOff: Boolean,
    val logo: ByteArray?,
) {
    val total: Int get() = groups.sumOf { it.rows.size }
}

object ListBuilder {
    val logo: ByteArray? by lazy { ListBuilder::class.java.getResourceAsStream("/static/brand/badge.png")?.use { it.readBytes() } }

    fun build(all: List<Application>, settings: AdmissionSettings, o: ListOptions, user: UserProfile): ListDoc {
        // A house or room that no longer exists counts as no bed
        fun bed(a: Application): Pair<DormHouse, DormRoom>? = settings.house(a.house)?.let { h -> h.room(a.room)?.let { h to it } }
        val learners = all
            .filter { o.classLabel == null || it.entryClass.label == o.classLabel }
            .filter { o.streams.isEmpty() || it.stream in o.streams }
            .filter { o.houses.isEmpty() || it.house in o.houses }
            .filter { a ->
                when (o.only) {
                    ListOnly.All -> true
                    ListOnly.Confirmed -> a.placeConfirmed
                    ListOnly.Unpaid -> !a.placeConfirmed
                    ListOnly.Overdue -> !a.placeConfirmed && (a.commitmentFee?.dueDate ?: "9999") < ug.bweranyangi.server.common.SchoolTime.today().toString()
                    ListOnly.NotReported -> a.placeConfirmed && a.reportedAt == null
                    ListOnly.Reported -> a.reported
                }
            }
            .filter { !o.withoutBedOnly || bed(it) == null }
            .sortedWith(sorter(o.sort, settings.returningFirst))

        val groups: List<Pair<String, List<Application>>> = when (o.grouping) {
            ListGrouping.None -> listOf("" to learners)
            ListGrouping.Stream -> learners.groupBy { it.entryClass to it.stream }.entries
                .sortedWith(
                    compareBy<Map.Entry<Pair<ug.bweranyangi.shared.model.EntryClass, String?>, List<Application>>> { it.key.first.ordinal }
                        .thenBy { it.key.second == null }
                        .thenBy { it.key.second?.length ?: 9 }
                        .thenBy { it.key.second ?: "" },
                )
                .map { (k, v) -> (if (k.second == null) "${k.first.label} - no stream yet" else "${k.first.label} ${k.second}") to v }
            ListGrouping.House -> learners.groupBy { bed(it)?.first?.name }.entries
                .sortedWith(
                    compareBy<Map.Entry<String?, List<Application>>> { e -> e.key?.let { settings.houses.indexOf(it).takeIf { i -> i >= 0 } } ?: 999 }
                        .thenBy { it.key ?: "~" },
                )
                .map { (k, v) ->
                    val title = k?.let { n -> settings.house(n)?.let { h -> if (h.abbreviation.isBlank()) h.name else "${h.name} (${h.abbreviation})" } } ?: "Without a bed yet"
                    title to v.sortedWith(compareBy<Application> { a -> bed(a)?.second?.let { r -> bed(a)!!.first.rooms.indexOf(r) } ?: 99 }.thenBy { it.entryClass.ordinal }.then(sorter(o.sort, settings.returningFirst)))
                }
            ListGrouping.Room -> learners.groupBy { bed(it)?.let { (h, r) -> h.name to r.label } }.entries
                .sortedWith(
                    compareBy<Map.Entry<Pair<String, String>?, List<Application>>> { e -> e.key?.let { settings.houses.indexOf(it.first) } ?: 999 }
                        .thenBy { e -> e.key?.let { k -> settings.house(k.first)?.rooms?.indexOfFirst { it.label == k.second } } ?: 999 },
                )
                .map { (k, v) ->
                    val title = k?.let { (h, r) -> "$h - Room $r" } ?: "Without a bed yet"
                    title to v.sortedWith(compareBy<Application> { it.entryClass.ordinal }.then(sorter(o.sort, settings.returningFirst)))
                }
        }

        val heading = o.title.ifBlank {
            when (o.grouping) {
                ListGrouping.None -> if (o.withoutBedOnly) "Learners without a bed" else "Admission list"
                ListGrouping.Stream -> "Stream lists"
                ListGrouping.House -> if (o.withoutBedOnly) "Learners without a bed" else "House allocation"
                ListGrouping.Room -> "Room allocation"
            }
        }
        val scope = buildList {
            add(o.classLabel ?: "All classes")
            if (o.streams.isNotEmpty()) add("stream${if (o.streams.size > 1) "s" else ""} ${o.streams.joinToString(", ")}")
            if (o.houses.isNotEmpty()) add(o.houses.joinToString(", "))
            if (o.only != ListOnly.All) add(o.only.label.replaceFirstChar { it.lowercase() })
            if (o.withoutBedOnly) add("without a bed")
            add("${Admissions.INTAKE_YEAR} intake")
        }.joinToString(" • ")

        return ListDoc(
            heading = heading,
            scope = scope,
            printedLine = "Printed ${ug.bweranyangi.server.common.SchoolTime.today().format(DateTimeFormatter.ofPattern("d MMM yyyy"))} by ${user.fullName}",
            columns = o.columns,
            layout = ListLayout.of(o.columns),
            groups = groups.map { (title, list) ->
                ListGroup(
                    title = title,
                    subtitle = "${list.size} learner${if (list.size == 1) "" else "s"}",
                    rows = list.mapIndexed { i, a -> o.columns.map { c -> cell(c, a, i + 1) } },
                )
            },
            signOff = o.signOff,
            logo = logo,
        )
    }

    private fun sorter(sort: ListSort, returningFirst: Boolean = false): Comparator<Application> = when (sort) {
        ListSort.Name -> compareBy { it.learner.fullName.lowercase() }
        ListSort.AdmissionNo -> compareBy<Application> { it.entryClass.ordinal }.thenBy { it.admissionNumber ?: "~" }
        ListSort.Results -> compareBy<Application> { !(returningFirst && it.returning != null) }.thenBy { it.score ?: 99 }.thenBy { it.learner.fullName.lowercase() }
    }

    fun cell(c: ListColumn, a: Application, n: Int): String = when (c) {
        ListColumn.Number -> n.toString()
        ListColumn.AdmissionNo -> a.admissionNumber.orEmpty()
        ListColumn.Name -> a.learner.fullName
        ListColumn.Lin -> a.learner.lin
        ListColumn.DateOfBirth -> a.learner.dateOfBirth.takeIf { it.length == 10 }?.let(ParentMessages::prettyDate) ?: a.learner.dateOfBirth
        ListColumn.Religion -> a.learner.religion
        ListColumn.Class -> a.classAndStream
        ListColumn.House -> a.house.orEmpty()
        ListColumn.Room -> a.room.orEmpty()
        ListColumn.Results -> when {
            a.walkIn != null -> a.walkIn!!.aggregate?.let { agg -> "Agg $agg" + (a.walkIn!!.division?.let { " (Div $it)" } ?: "") } ?: "Walk-in"
            a.ple != null -> "Agg ${a.ple!!.aggregate} (Div ${a.ple!!.division})"
            a.uce != null -> a.uce!!.let { u ->
                Uce.summary(a.aLevel?.combinationCode, u.grades).takeIf { it.isNotEmpty() }
                    ?: u.aggregate?.let { agg -> "Agg $agg" + (u.division?.let { d -> " (Div $d)" } ?: "") } ?: "UCE"
            }
            a.transfer != null -> a.transfer!!.lastResults ?: "Transfer"
            else -> ""
        }
        ListColumn.Combination -> a.aLevel?.combinationCode ?: a.transfer?.currentCombination ?: a.walkIn?.combination.orEmpty()
        ListColumn.IndexNo -> a.ple?.indexNumber ?: a.uce?.indexNumber ?: a.walkIn?.indexNumber.orEmpty()
        ListColumn.FormerSchool -> a.ple?.primarySchool ?: a.uce?.previousSchool ?: a.transfer?.currentSchool ?: a.walkIn?.previousSchool.orEmpty()
        ListColumn.Parent -> a.guardian.fullName
        ListColumn.Relationship -> a.guardian.relationship
        ListColumn.Phone -> a.guardian.phone
        ListColumn.AltPhone -> a.guardian.altPhone.orEmpty()
        ListColumn.ParentNin -> ParentIds.masked(a).guardian.idText // shown in part, like staff screens
        ListColumn.Email -> a.guardian.email.orEmpty()
        ListColumn.District -> a.guardian.district
        ListColumn.Fee -> if (a.placeConfirmed) "Paid" else "Awaiting"
        ListColumn.Receipt -> a.commitmentFee?.receiptNumber.orEmpty()
        ListColumn.Signature, ListColumn.Remarks -> ""
        ListColumn.Reported -> a.reportedAt?.let { LocalDate.parse(it.take(10)).format(DateTimeFormatter.ofPattern("d MMM")) }.orEmpty()
    }
}

/** Admission lists: print page, PDF, Word and Excel - the dashboard's list builder opens these */
fun Route.admissionLists(service: AdmissionsService, followUp: FollowUpService) {
    /** The admissions report as PDF or Excel (?format=pdf|xlsx), opened with a short-lived link key */
    get("/staff/admissions-report") {
        val user = PrintTokens.user(call.request.queryParameters["t"])
            ?: return@get call.respondText("This link has expired. Go back to the admissions dashboard and open the report again.", ContentType.Text.Plain, HttpStatusCode.Unauthorized)
        val report = followUp.report()
        val excel = call.request.queryParameters["format"] == "xlsx"
        val name = "admissions-report-${report.intakeYear}-${ug.bweranyangi.server.common.SchoolTime.today()}." + if (excel) "xlsx" else "pdf"
        call.response.header(HttpHeaders.ContentDisposition, ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, name).toString())
        if (excel) call.respondBytes(ReportExport.xlsx(report, user.fullName), ContentType("application", "vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        else call.respondBytes(ReportExport.pdf(report, user.fullName), ContentType.Application.Pdf)
    }

    get("/staff/lists") {
        val user = PrintTokens.user(call.request.queryParameters["t"])
            ?: return@get call.respondText(
                "This link has expired. Go back to the admissions dashboard and open the list again.",
                ContentType.Text.Plain, HttpStatusCode.Unauthorized,
            )
        val options = ListOptions.parse { call.request.queryParameters[it] }
        val format = ListFormat.entries.firstOrNull { it.key == call.request.queryParameters["format"] } ?: ListFormat.Print
        val doc = ListBuilder.build(service.admittedAll(), service.settings(), options, user)

        val base = "/staff/lists?" + options.toQuery() + "&t=" + call.request.queryParameters["t"]
        val fileName = (doc.heading + " " + (options.classLabel ?: "all classes") + " " + ug.bweranyangi.server.common.SchoolTime.today())
            .replace(Regex("[^A-Za-z0-9.]+"), "-").trim('-').lowercase()

        suspend fun download(bytes: ByteArray, ext: String, type: ContentType) {
            call.response.header(
                HttpHeaders.ContentDisposition,
                ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, "$fileName.$ext").toString(),
            )
            call.respondBytes(bytes, type)
        }

        when (format) {
            ListFormat.Print -> call.respondText(ListExport.html(doc, base), ContentType.Text.Html.withParameter("charset", "utf-8"))
            ListFormat.Pdf -> download(ListExport.pdf(doc), "pdf", ContentType.Application.Pdf)
            ListFormat.Word -> download(ListExport.docx(doc), "docx", ContentType("application", "vnd.openxmlformats-officedocument.wordprocessingml.document"))
            ListFormat.Excel -> download(ListExport.xlsx(doc), "xlsx", ContentType("application", "vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        }
    }
}
