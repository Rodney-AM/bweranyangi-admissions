package ug.bweranyangi.server

import io.ktor.http.ContentType
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.compression.gzip
import io.ktor.server.plugins.compression.matchContentType
import io.ktor.server.plugins.compression.minimumSize
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticResources
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readRemaining
import kotlinx.html.a
import kotlinx.html.code
import kotlinx.html.h1
import kotlinx.html.li
import kotlinx.html.ol
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.io.readByteArray
import org.slf4j.LoggerFactory
import kotlinx.coroutines.launch
import ug.bweranyangi.server.admissions.AdmissionsService
import ug.bweranyangi.server.admissions.ApplicationRepository
import ug.bweranyangi.server.admissions.DemoApplicants
import ug.bweranyangi.server.admissions.DemoData
import ug.bweranyangi.server.admissions.UploadedFile
import ug.bweranyangi.server.desktop.desktopApp
import ug.bweranyangi.server.admissions.admissionsApi
import ug.bweranyangi.server.preview.previewRoutes
import ug.bweranyangi.server.db.DatabaseFactory
import ug.bweranyangi.server.notify.EmailService
import ug.bweranyangi.server.admissions.admissionLists
import ug.bweranyangi.server.notify.ParentNotifier
import ug.bweranyangi.server.notify.demoMessages
import ug.bweranyangi.server.notify.trainingPages
import ug.bweranyangi.server.notify.SmsService
import ug.bweranyangi.server.web.FormState
import ug.bweranyangi.server.web.aboutPage
import ug.bweranyangi.server.web.admissionsPage
import ug.bweranyangi.server.web.applicationDonePage
import ug.bweranyangi.server.web.applicationFormPage
import ug.bweranyangi.server.web.applyPickerPage
import ug.bweranyangi.server.web.PORTAL
import ug.bweranyangi.server.web.PORTAL_APPLY
import ug.bweranyangi.server.web.PORTAL_STAFF
import ug.bweranyangi.server.web.PORTAL_TRACK
import ug.bweranyangi.server.web.portalApply
import ug.bweranyangi.server.admissions.publicApi
import ug.bweranyangi.server.admissions.PrintTokens
import ug.bweranyangi.server.auth.AuthService
import ug.bweranyangi.server.auth.currentUser
import ug.bweranyangi.server.auth.accountApi
import ug.bweranyangi.server.common.PublicLimits
import ug.bweranyangi.server.common.clientIp
import ug.bweranyangi.server.common.securityHeaders
import ug.bweranyangi.shared.account.CreateUserRequest
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.form.ApplicationForm
import ug.bweranyangi.server.web.ContactFormState
import ug.bweranyangi.server.web.SiteContent
import ug.bweranyangi.server.web.academicsPage
import ug.bweranyangi.server.web.contactPage
import ug.bweranyangi.server.web.downloadsPage
import ug.bweranyangi.server.web.eventsPage
import ug.bweranyangi.server.web.faqPage
import ug.bweranyangi.server.web.galleryPage
import ug.bweranyangi.server.web.newsArticlePage
import ug.bweranyangi.server.web.newsListPage
import ug.bweranyangi.server.web.oldGirlsPage
import ug.bweranyangi.server.web.studentLifePage
import ug.bweranyangi.server.website.WebsiteService
import ug.bweranyangi.server.website.websiteAdminApi
import ug.bweranyangi.server.website.websiteMedia
import ug.bweranyangi.shared.website.ContactMessage
import ug.bweranyangi.shared.website.NewsCategory
import io.ktor.server.request.receiveParameters
import io.ktor.server.response.respondText
import ug.bweranyangi.server.web.homePage
import ug.bweranyangi.server.web.notFoundPage
import ug.bweranyangi.server.web.respondPage
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.model.ApiError
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.validation.ApplicationValidator

private val log = LoggerFactory.getLogger("Bweras")

fun main() {
    // Dates and times follow Uganda, whatever the host's clock is set to
    java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(ug.bweranyangi.server.common.SchoolTime.ZONE))
    // Photos uploaded through the website are resized on the server without a screen
    System.setProperty("java.awt.headless", "true")
    val config = AppConfig.fromEnv()
    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        bwerasModule(config)
    }.start(wait = true)
}

fun Application.bwerasModule(config: AppConfig) {
    val db = DatabaseFactory.init(config)
    ug.bweranyangi.server.db.FileMirror.init(db, config)
    val repo = ApplicationRepository(db)
    // Parents' ID numbers: encrypted in the database (BWERAS_DATA_KEY), hidden in old history lines
    ug.bweranyangi.server.common.IdVault.configure(config.dataKey, config.dataDir, config.isDemo)
    runCatching {
        val sealed = repo.sealStoredIds()
        if (sealed > 0) log.info("Encrypted the parent's ID number on {} applications", sealed)
        val hidden = ug.bweranyangi.server.admissions.hideIdsInOldHistory(db)
        if (hidden > 0) log.info("Hid parents' ID numbers in {} history lines", hidden)
    }.onFailure { log.warn("Could not protect stored ID numbers", it) }
    val smsService = SmsService(config)
    val emailService = EmailService(config)
    // Demo and training copies: real SMS and emails go only to training participants who joined from their phones
    val trainingRoster = if (config.isDemo) ug.bweranyangi.server.notify.TrainingRoster(config.dataDir) else null
    val notifier = ParentNotifier(smsService, emailService, simulate = config.isDemo, roster = trainingRoster)
    val admissions = AdmissionsService(repo, config, db, notifier)
    val followUp = ug.bweranyangi.server.admissions.FollowUpService(repo, admissions, notifier, db)
    // The Director of Studies signs in with a code from an authenticator app too (live site; not the demo)
    val auth = AuthService(db, twoStepFor = { it.role == Role.Admin && !config.isDemo })
    config.resetTwoStep?.let { name ->
        if (auth.resetTwoStep(name)) log.warn("Two-step sign-in cleared for {} (BWERAS_RESET_TWO_STEP): set it up again at the next sign-in, then remove the setting", name)
    }
    // Alerts when the server needs attention (disk, database, errors, SMS failing); see docs/ALERTS.md
    ug.bweranyangi.server.common.ErrorCounter.install()
    val health = ug.bweranyangi.server.common.HealthWatch(
        config, db, smsService, emailService,
        { auth.list().filter { it.role == Role.Admin && it.active }.mapNotNull { it.phone } },
        lowCreditUgx = { runCatching { admissions.settings().smsLowCreditUgx }.getOrDefault(0) },
        topUpContact = {
            runCatching { admissions.settings() }.getOrNull()?.let { s ->
                val p = s.smsTopUpPhone.trim().takeIf { it.isNotEmpty() }?.let(ug.bweranyangi.shared.validation.ApplicationValidator::normalisePhone).orEmpty()
                p to s.smsTopUpEmail.trim()
            } ?: ("" to "")
        },
    )
    launch {
        while (true) {
            kotlinx.coroutines.delay(10 * 60_000L)
            runCatching { health.check() }.onFailure { log.warn("Health check failed", it) }
        }
    }
    PrintTokens.configure(config.signingKey, auth::byId)
    // Demo staff accounts (demo mode only - never on the live site)
    if (config.isDemo) {
        if (auth.byUsername("dos") == null) auth.create(CreateUserRequest("dos", "Director of Studies (Demo)", Role.Admin), "demo1234")
        if (auth.byUsername("admissions") == null) auth.create(CreateUserRequest("admissions", "Admissions Office (Demo)", Role.Admissions), "demo1234")
        if (auth.byUsername("website") == null) auth.create(CreateUserRequest("website", "Website Manager (Demo)", Role.WebsiteManager), "demo1234")
    } else if (auth.count() == 0L) {
        // First start of the live site: one Director of Studies account with a one-time password
        val first = auth.create(CreateUserRequest("dos", "Director of Studies", Role.Admin))
        log.warn("First Director of Studies account created: username 'dos', temporary password '{}' - sign in and change it now.", first.temporaryPassword)
    }
    val website = WebsiteService(db, config)
    website.seedIfEmpty()
    if (config.isDemo) website.seedDemoExtras()
    SiteContent.settings = { website.settings() }

    // Demo mode: add any sample applicants the database does not have yet (keeps everything already there)
    if (config.isDemo) {
        repo.deleteDemo(DemoApplicants.retiredIds).takeIf { it > 0 }?.let { log.info("Removed {} older demo applications", it) }
        val missing = DemoData.applications.filter { repo.find(it.id) == null }
        missing.forEach { app ->
            val numbered = if (app.status == ug.bweranyangi.shared.model.ApplicationStatus.Admitted && app.admissionNumber == null) {
                val seq = repo.countAdmitted(app.entryClass) + 1
                app.copy(admissionNumber = "BGS/${app.entryClass.name}/${ug.bweranyangi.shared.school.Admissions.INTAKE_YEAR}/" + seq.toString().padStart(3, '0'))
            } else app
            repo.save(numbered, history = false)
        }
        if (missing.isNotEmpty()) log.info("Added {} demo applications", missing.size)
        // Full boarding: earlier sample learners marked as day scholars become boarders
        repo.list(ug.bweranyangi.shared.model.EntryClass.entries)
            .filter { it.id.startsWith("demo-") && it.residence != ug.bweranyangi.shared.model.Residence.Boarding }
            .forEach { repo.save(it.copy(residence = ug.bweranyangi.shared.model.Residence.Boarding), history = false) }
    }
    if (config.isDemo) {
        admissions.seedDemoSettings()
        admissions.seedDemoDormitories()
        // Demo learners admitted before the houses and beds existed (or in a house that is gone) get a bed too
        admissions.allocateAllMissing().takeIf { it > 0 }?.let { log.info("Checked {} demo learners for a bed", it) }
    }

    log.info("")
    log.info("==============================================================")
    log.info("  Bweranyangi Girls' S.S portal running at {}", config.publicUrl)
    log.info("  Database : {}", if (config.usesEmbeddedDb) "embedded H2 (./${config.dataDir})" else "PostgreSQL")
    log.info("  Mode     : {}", if (config.isDemo) "DEMO (sample data, demo logins)" else "LIVE")
    log.info("  Parent SMS  : {}", if (config.smsEnabled) "Africa's Talking (${config.smsUsername})" else if (config.isDemo) "SIMULATED - see ${config.publicUrl}/demo/messages" else "not set up (messages are written to this log instead)")
    log.info("  Parent email: {}", if (config.emailEnabled) "SMTP ${config.smtpHost} as ${config.mailFrom ?: config.smtpUser}" else if (config.isDemo) "SIMULATED - see ${config.publicUrl}/demo/messages" else "not set up (messages are written to this log instead)")
    log.info("  Admissions dashboard: staff sign-in at /portal/#/admissions (Admin or Admissions officer accounts){}", if (config.staffToken.isNullOrBlank()) "" else " - legacy STAFF_TOKEN also accepted")
    if (config.isDemo) log.info("  Demo staff logins (password demo1234): dos, admissions")
    log.info("==============================================================")

    // Commitment fee reminders: checked every hour (sent between 8 am and 7 pm Kampala time)
    launch {
        while (true) {
            kotlinx.coroutines.delay(5 * 60_000L)
            runCatching { followUp.sendFeeReminders() }.onFailure { log.warn("Fee reminders failed", it) }
            runCatching { followUp.retryFailedSms() }.onFailure { log.warn("SMS retries failed", it) }
            runCatching { followUp.sendReportingReminders() }.onFailure { log.warn("Reporting day reminders failed", it) }
            runCatching { followUp.cleanOut("Automatic clean-out") }.onFailure { log.warn("Clean-out of old applications failed", it) }
            kotlinx.coroutines.delay(55 * 60_000L)
        }
    }

    install(CallLogging)
    // Compress text, scripts, JSON and the portal's WebAssembly (images are already compressed)
    install(Compression) {
        gzip {
            priority = 1.0
            minimumSize(1024)
            matchContentType(
                ContentType.Text.Any, ContentType.Application.JavaScript, ContentType.Application.Json,
                ContentType("application", "wasm"), ContentType.Image.SVG,
            )
        }
    }
    install(ContentNegotiation) { json(BwerasJson) }
    install(securityHeaders(httpsSite = config.publicUrl.startsWith("https://")))
    install(CORS) {
        // The web portal is served from the site itself and the desktop app is not a browser, so the live site
        // only accepts its own address; demo / development builds run the portal from other local ports.
        if (config.isDemo) anyHost() else allowHost(config.publicUrl.substringAfter("://").trimEnd('/'), schemes = listOf(config.publicUrl.substringBefore("://")))
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowMethod(HttpMethod.Post)
    }
    install(StatusPages) {
        // A request the server cannot read (wrong JSON, wrong form type, too large) is the caller's mistake, not a crash
        exception<io.ktor.server.plugins.BadRequestException> { call, cause ->
            log.warn("Bad request on {}: {}", call.request.local.uri, generateSequence(cause as Throwable) { it.cause }.last().message)
            call.respond(HttpStatusCode.BadRequest, ApiError("The request could not be read. Please refresh the page and try again."))
        }
        exception<io.ktor.server.plugins.UnsupportedMediaTypeException> { call, _ ->
            call.respond(HttpStatusCode.UnsupportedMediaType, ApiError("Unsupported request format"))
        }
        exception<io.ktor.server.plugins.PayloadTooLargeException> { call, _ ->
            call.respond(HttpStatusCode.PayloadTooLarge, ApiError("The file is too large"))
        }
        exception<Throwable> { call, cause ->
            log.error("Unhandled error on ${call.request.local.uri}", cause)
            if (call.request.local.uri.startsWith("/api/")) {
                call.respond(HttpStatusCode.InternalServerError, ApiError("Something went wrong"))
            } else {
                call.respondPage("Error", HttpStatusCode.InternalServerError) {
                    section("section container center") {
                        h1("h2") { +"Sorry, something went wrong" }
                        p("muted") { +"Please try again, or call the school if the problem continues." }
                    }
                }
            }
        }
        status(HttpStatusCode.NotFound) { call, _ ->
            if (!call.request.local.uri.startsWith("/api/")) call.respondPage("Page not found", HttpStatusCode.NotFound) { notFoundPage() }
        }
    }

    // Change history: every change made through the API is recorded under the signed-in person's name
    intercept(io.ktor.server.application.ApplicationCallPipeline.Call) {
        val c = context
        if (!c.request.local.uri.startsWith("/api/") || c.request.local.method == io.ktor.http.HttpMethod.Get) return@intercept proceed()
        val who = c.currentUser(auth)?.let { "${it.fullName} (${it.username})" }
        kotlinx.coroutines.withContext(ug.bweranyangi.server.admissions.ChangeHistory.Actor.element(who)) { proceed() }
    }

    routing {
        staticResources("/static", "static") {
            // Photos rarely change: browsers keep them a week; styles and scripts an hour
            cacheControl { url ->
                val photo = url.path.endsWith(".jpg") || url.path.endsWith(".png") || url.path.endsWith(".webp")
                listOf(io.ktor.http.CacheControl.MaxAge(if (photo) 7 * 24 * 3600 else 3600))
            }
        }

        // ---------------- Public website ----------------
        get("/") {
            val news = website.publishedNews()
            val events = website.upcomingEvents()
            val settings = website.settings()
            call.respondPage(null) { homePage(news, events, settings) }
        }
        get("/about") {
            call.respondPage("About Us", description = "History, headteachers, foundation body, chaplaincy and staff of ${ug.bweranyangi.shared.school.School.NAME}.") { aboutPage() }
        }
        get("/academics") { call.respondPage("Academics", image = "/static/site/academics/class.jpg") { academicsPage() } }
        get("/student-life") { call.respondPage("Student life", image = "/static/site/life/celebration.jpg") { studentLifePage() } }
        get("/old-girls") { call.respondPage("Old Girls - the Egrets") { oldGirlsPage() } }
        get("/faq") { call.respondPage("Questions & answers") { faqPage() } }
        get("/news") {
            val category = call.request.queryParameters["category"]?.let { c -> NewsCategory.entries.firstOrNull { it.name == c } }
            val news = website.publishedNews()
            call.respondPage("News") { newsListPage(news, category) }
        }
        get("/news/{slug}") {
            val post = website.newsBySlug(call.parameters["slug"].orEmpty())
            if (post == null) {
                call.respondPage("Page not found", HttpStatusCode.NotFound) { notFoundPage() }
            } else {
                val more = website.publishedNews().filter { it.id != post.id }
                call.respondPage(post.title, description = post.summary.ifBlank { post.title }, image = post.image ?: "/static/site/campus/aerial.jpg") {
                    newsArticlePage(post, more)
                }
            }
        }
        get("/events") {
            val up = website.upcomingEvents()
            val past = website.pastEvents()
            val category = call.request.queryParameters["category"]?.let { c -> ug.bweranyangi.shared.website.EventCategory.entries.firstOrNull { it.name == c } }
            call.respondPage("School calendar") { eventsPage(up, past, category) }
        }
        get("/gallery") {
            val photos = website.uploadedPhotos()
            val album = call.request.queryParameters["album"]?.takeIf { it.isNotBlank() }
            call.respondPage("Gallery") { galleryPage(photos, album) }
        }
        get("/downloads") {
            val docs = website.downloads()
            call.respondPage("Downloads") { downloadsPage(docs) }
        }
        get("/contact") {
            val subject = call.request.queryParameters["subject"].orEmpty().take(150)
            call.respondPage("Contact") { contactPage(ContactFormState(subject = subject)) }
        }
        post("/contact") {
            val p = call.receiveParameters()
            val state = ContactFormState(
                name = p["name"].orEmpty(), phone = p["phone"].orEmpty(), email = p["email"].orEmpty(),
                subject = p["subject"].orEmpty(), message = p["message"].orEmpty(),
            )
            // Bots fill the hidden "website" field; pretend success and drop it (also when one address sends too many)
            if (!p["website"].isNullOrBlank() || !PublicLimits.contact.allow(call.clientIp())) {
                call.respondPage("Contact") { contactPage(state.copy(sent = true)) }
                return@post
            }
            val error = website.receiveMessage(ContactMessage(name = state.name, phone = state.phone, email = state.email, subject = state.subject, message = state.message))
            call.respondPage("Contact") { contactPage(if (error == null) ContactFormState(sent = true) else state.copy(error = error)) }
        }
        websiteMedia(website)
        get("/robots.txt") {
            call.respondText("User-agent: *\nDisallow: /api/\nDisallow: /portal/\nDisallow: /basic/\nDisallow: /staff/\nSitemap: ${config.publicUrl}/sitemap.xml\n", ContentType.Text.Plain)
        }
        get("/sitemap.xml") {
            val base = config.publicUrl.trimEnd('/')
            val pages = listOf("/", "/about", "/academics", "/admissions", "/student-life", "/news", "/events", "/gallery", "/old-girls", "/downloads", "/faq", "/contact") +
                website.publishedNews().map { "/news/${it.slug}" }
            val xml = buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n")
                pages.forEach { append("  <url><loc>$base$it</loc></url>\n") }
                append("</urlset>\n")
            }
            call.respondText(xml, ContentType.Application.Xml)
        }
        get("/admissions") {
            // Admission dates the school has put in the calendar (recent and coming)
            val since = ug.bweranyangi.server.common.SchoolTime.today().minusDays(180).toString()
            val dates = (website.pastEvents() + website.upcomingEvents())
                .filter { it.category == ug.bweranyangi.shared.website.EventCategory.Admissions && (it.endDate ?: it.date) >= since }
                .sortedBy { it.date }
            call.respondPage("Admissions") { admissionsPage(dates) }
        }

        // ---------------- Online applications ----------------
        // Main experience: the Compose Multiplatform web portal (shared with future Android/iOS apps)
        get("/apply") {
            val cls = EntryClass.fromSlug(call.request.queryParameters["class"])
            call.respondRedirect(if (cls != null) portalApply(cls.slug) else PORTAL_APPLY)
        }
        get("/apply/{cls}") {
            val cls = EntryClass.fromSlug(call.parameters["cls"])
            call.respondRedirect(if (cls != null) portalApply(cls.slug) else PORTAL_APPLY)
        }

        // Basic HTML forms: automatic fallback for older phones/browsers without WebAssembly GC
        get("/basic/apply") { call.respondPage("Apply Online") { applyPickerPage() } }

        get("/basic/apply/{cls}") {
            val cls = EntryClass.fromSlug(call.parameters["cls"]) ?: return@get call.respondRedirect("/basic/apply")
            call.respondPage("${cls.label} Application") {
                applicationFormPage(cls, FormState(ApplicationForm.defaults(cls, admissions.today().year)))
            }
        }

        post("/basic/apply/{cls}") {
            val cls = EntryClass.fromSlug(call.parameters["cls"]) ?: return@post call.respondRedirect("/basic/apply")
            val ip = call.clientIp()
            if (PublicLimits.applications.isBlocked(ip)) {
                return@post call.respondPage("${cls.label} Application", HttpStatusCode.TooManyRequests) {
                    section("section container center") {
                        h1("h2") { +"Please wait a little" }
                        p("muted") { +PublicLimits.BUSY_MESSAGE }
                    }
                }
            }

            val fields = mutableMapOf<String, String>()
            var document: UploadedFile? = null
            call.receiveMultipart(formFieldLimit = 6L * 1024 * 1024).forEachPart { part ->
                when (part) {
                    is PartData.FormItem -> fields[part.name.orEmpty()] = part.value
                    is PartData.FileItem -> {
                        val bytes = part.provider().readRemaining().readByteArray()
                        if (bytes.isNotEmpty()) {
                            document = UploadedFile(part.originalFileName ?: "document", part.contentType?.toString(), bytes)
                        }
                    }
                    else -> Unit
                }
                part.dispose()
            }

            val now = admissions.now()
            val app = ApplicationForm.build(cls, fields, admissions.newId(cls), now)

            if (fields["consent"] != "on") {
                val errors = ApplicationValidator.validate(app, admissions.today()).errors +
                    ("consent" to "Please tick to confirm the information is true")
                return@post call.respondPage("${cls.label} Application", HttpStatusCode.UnprocessableEntity) {
                    applicationFormPage(cls, FormState(fields, errors))
                }
            }

            val (saved, result) = admissions.submit(app, document)
            if (saved == null) {
                return@post call.respondPage("${cls.label} Application", HttpStatusCode.UnprocessableEntity) {
                    applicationFormPage(cls, FormState(fields, result.errors))
                }
            }
            // A repeated submission returns the application already received: no second count or message
            if (saved.id == app.id) {
                PublicLimits.applications.record(ip)
                admissions.sendApplicationReceived(saved.id)
            }

            call.respondRedirect("/apply/done/${saved.id}")
        }

        get("/apply/done/{id}") {
            val app = admissions.find(call.parameters["id"].orEmpty()) ?: return@get call.respondRedirect("/apply")
            call.respondPage("Application received") { applicationDonePage(app) }
        }

        // ---------------- Staff ----------------
        get("/staff") { call.respondRedirect(PORTAL_STAFF) }
        get("/track") { call.respondRedirect(PORTAL_TRACK) }

        // Compose web portal build (copied in by Gradle). .wasm must be served as application/wasm.
        staticResources("/portal", "portal") {
            contentType { url -> if (url.path.endsWith(".wasm")) ContentType("application", "wasm") else null }
            // .wasm files have a content hash in their name, so they can be kept for long
            cacheControl { url -> listOf(io.ktor.http.CacheControl.MaxAge(if (url.path.endsWith(".wasm")) 30 * 24 * 3600 else 600)) }
        }

        admissionsApi(admissions, followUp, config, auth, notifier)
        admissionLists(admissions, followUp)
        if (config.isDemo) demoMessages()
        if (trainingRoster != null) trainingPages(trainingRoster, config.port, config.publicUrl, { smsService.enabled }, { emailService.enabled })
        publicApi(admissions, config)
        accountApi(auth)
        previewRoutes(auth)
        websiteAdminApi(auth, website)

        // For an uptime monitor (UptimeRobot): 200 when all is well, 503 when the server needs attention
        get("/health") {
            val r = health.report()
            call.respond(if (r.database) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable, r)
        }
        desktopApp(config)
    }
}
