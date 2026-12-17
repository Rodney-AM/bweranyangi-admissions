package ug.bweranyangi.server.website

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.imageio.ImageIO
import kotlinx.serialization.KSerializer
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.server.admissions.UploadedFile
import ug.bweranyangi.server.common.BadRequestException
import ug.bweranyangi.server.common.ForbiddenException
import ug.bweranyangi.server.common.NotFoundException
import ug.bweranyangi.shared.api.BwerasJson
import ug.bweranyangi.shared.account.AccessArea
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.website.ContactMessage
import ug.bweranyangi.shared.website.DownloadDoc
import ug.bweranyangi.shared.website.GalleryPhoto
import ug.bweranyangi.shared.website.EventCategory
import ug.bweranyangi.shared.website.NewsCategory
import ug.bweranyangi.shared.website.NewsPost
import ug.bweranyangi.shared.website.SchoolEvent
import ug.bweranyangi.shared.website.SiteSettings
import ug.bweranyangi.shared.website.WebsiteOverview
import ug.bweranyangi.shared.website.WebsiteRules

object WebItemsTable : Table("web_items") {
    val id = varchar("id", 64)
    val kind = varchar("kind", 16)
    val slug = varchar("slug", 80).nullable()
    val sortKey = varchar("sort_key", 40)
    val filePath = varchar("file_path", 300).nullable()
    val payload = text("payload")
    val createdAt = varchar("created_at", 40)
    override val primaryKey = PrimaryKey(id)
}

private enum class Kind { NEWS, EVENT, PHOTO, DOWNLOAD, MESSAGE, SETTINGS }

/** A file kept for the website: [path] is relative to the data folder */
data class MediaFile(val file: File, val name: String)

class WebsiteService(private val db: Database, private val config: AppConfig) {
    private val mediaRoot = File(config.dataDir, "website").apply { mkdirs() }
    private fun now() = Instant.now().toString()
    private fun newId(prefix: String) = "$prefix-" + UUID.randomUUID().toString().replace("-", "").take(12)

    private fun requireAdmin(user: UserProfile) {
        if (!user.can(AccessArea.Website)) throw ForbiddenException("Your account cannot update the website. Ask the Director of Studies for website access.")
    }

    // ------------------------------------------------------------------ storage
    private fun <T> save(kind: Kind, id: String, value: T, ser: KSerializer<T>, sortKey: String, slug: String? = null, filePath: String? = null) =
        transaction(db) {
            val json = BwerasJson.encodeToString(ser, value)
            val exists = WebItemsTable.selectAll().where { WebItemsTable.id eq id }.count() > 0
            if (exists) {
                WebItemsTable.update({ WebItemsTable.id eq id }) {
                    it[payload] = json
                    it[WebItemsTable.sortKey] = sortKey
                    it[WebItemsTable.slug] = slug
                    if (filePath != null) it[WebItemsTable.filePath] = filePath
                }
            } else {
                WebItemsTable.insert {
                    it[WebItemsTable.id] = id
                    it[WebItemsTable.kind] = kind.name
                    it[WebItemsTable.slug] = slug
                    it[WebItemsTable.sortKey] = sortKey
                    it[WebItemsTable.filePath] = filePath
                    it[payload] = json
                    it[createdAt] = now()
                }
            }
        }

    private fun <T> list(kind: Kind, ser: KSerializer<T>): List<T> = transaction(db) {
        WebItemsTable.selectAll().where { WebItemsTable.kind eq kind.name }
            .sortedByDescending { it[WebItemsTable.sortKey] }
            .map { BwerasJson.decodeFromString(ser, it[WebItemsTable.payload]) }
    }

    private fun row(id: String) = transaction(db) { WebItemsTable.selectAll().where { WebItemsTable.id eq id }.firstOrNull() }

    private fun slugTaken(slug: String, exceptId: String) = transaction(db) {
        WebItemsTable.selectAll().where { (WebItemsTable.kind eq Kind.NEWS.name) and (WebItemsTable.slug eq slug) }
            .any { it[WebItemsTable.id] != exceptId }
    }

    private fun isEmpty(kind: Kind) = transaction(db) { WebItemsTable.selectAll().where { WebItemsTable.kind eq kind.name }.count() == 0L }

    // ------------------------------------------------------------------ files
    private fun safeName(name: String) = name.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "file" }

    private fun storeRaw(id: String, file: UploadedFile, maxMb: Int, allowed: Set<String>): Pair<File, String> {
        if (file.bytes.size > maxMb * 1024 * 1024) throw BadRequestException("The file is too large (maximum $maxMb MB)")
        val name = safeName(file.originalName)
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in allowed) throw BadRequestException("This type of file is not allowed (.$ext)")
        val dir = File(mediaRoot, id).apply { mkdirs() }
        val target = File(dir, name)
        target.writeBytes(file.bytes)
        ug.bweranyangi.server.db.FileMirror.saved(target)
        return target to name
    }

    private fun scaled(src: BufferedImage, maxW: Int, maxH: Int, crop: Boolean): BufferedImage {
        val scale = if (crop) maxOf(maxW.toDouble() / src.width, maxH.toDouble() / src.height)
        else minOf(1.0, minOf(maxW.toDouble() / src.width, maxH.toDouble() / src.height))
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        val outW = if (crop) maxW else w
        val outH = if (crop) maxH else h
        val out = BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.color = java.awt.Color.WHITE
        g.fillRect(0, 0, outW, outH)
        g.drawImage(src, (outW - w) / 2, (outH - h) / 2, w, h, null)
        g.dispose()
        return out
    }

    /** Saves a web-sized photo (and a thumbnail); returns (full, thumb) relative paths */
    private fun storePhoto(id: String, file: UploadedFile): Pair<String, String> {
        if (file.bytes.size > WebsiteRules.MAX_PHOTO_MB * 1024 * 1024) throw BadRequestException("The photo is too large (maximum ${WebsiteRules.MAX_PHOTO_MB} MB)")
        val img = runCatching { ImageIO.read(ByteArrayInputStream(file.bytes)) }.getOrNull()
            ?: throw BadRequestException("Upload a JPG or PNG photo")
        val dir = File(mediaRoot, id).apply { mkdirs() }
        ImageIO.write(scaled(img, 1600, 1200, crop = false), "jpg", File(dir, "photo.jpg"))
        ImageIO.write(scaled(img, 480, 360, crop = true), "jpg", File(dir, "thumb.jpg"))
        ug.bweranyangi.server.db.FileMirror.saved(File(dir, "photo.jpg"))
        ug.bweranyangi.server.db.FileMirror.saved(File(dir, "thumb.jpg"))
        return "/media/$id/photo.jpg" to "/media/$id/thumb.jpg"
    }

    /** Public file lookup for /media/{id}/{name} */
    fun media(id: String, name: String): MediaFile? {
        if (!id.matches(Regex("[a-z]+-[a-f0-9]{12}"))) return null
        val f = File(File(mediaRoot, id), safeName(name))
        return if (f.isFile && f.canonicalPath.startsWith(mediaRoot.canonicalPath)) MediaFile(f, f.name) else null
    }

    // ------------------------------------------------------------------ public reads
    fun settings(): SiteSettings = list(Kind.SETTINGS, SiteSettings.serializer()).firstOrNull() ?: SiteSettings()

    fun publishedNews(): List<NewsPost> = list(Kind.NEWS, NewsPost.serializer()).filter { it.published }

    fun newsBySlug(slug: String): NewsPost? = transaction(db) {
        WebItemsTable.selectAll().where { (WebItemsTable.kind eq Kind.NEWS.name) and (WebItemsTable.slug eq slug) }.firstOrNull()
            ?.let { BwerasJson.decodeFromString(NewsPost.serializer(), it[WebItemsTable.payload]) }
    }?.takeIf { it.published }

    fun upcomingEvents(): List<SchoolEvent> {
        val today = ug.bweranyangi.server.common.SchoolTime.today().toString()
        return list(Kind.EVENT, SchoolEvent.serializer()).filter { (it.endDate ?: it.date) >= today }.sortedBy { it.date }
    }

    fun pastEvents(): List<SchoolEvent> {
        val today = ug.bweranyangi.server.common.SchoolTime.today().toString()
        return list(Kind.EVENT, SchoolEvent.serializer()).filter { (it.endDate ?: it.date) < today }.take(20)
    }

    fun uploadedPhotos(): List<GalleryPhoto> = list(Kind.PHOTO, GalleryPhoto.serializer())

    fun downloads(): List<DownloadDoc> = list(Kind.DOWNLOAD, DownloadDoc.serializer())

    /** Contact form. Returns an error message for the visitor, or null when saved. */
    fun receiveMessage(input: ContactMessage): String? {
        val name = input.name.trim()
        val message = input.message.trim()
        val phone = input.phone.trim()
        val email = input.email.trim()
        when {
            name.length < 2 -> return "Please enter your name"
            phone.isBlank() && email.isBlank() -> return "Please give a phone number or an email address so that we can reply"
            email.isNotBlank() && !email.matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) -> return "Please check the email address"
            message.length < 5 -> return "Please write your message"
            message.length > 4000 -> return "Please keep the message under 4,000 characters"
        }
        // simple flood protection: at most 200 unhandled messages kept
        if (list(Kind.MESSAGE, ContactMessage.serializer()).count { !it.handled } >= 200) return "We are receiving many messages right now. Please call the school instead."
        val id = newId("msg")
        val msg = ContactMessage(id, name.take(120), phone.take(30), email.take(120), input.subject.trim().take(150), message, now())
        save(Kind.MESSAGE, id, msg, ContactMessage.serializer(), msg.createdAt)
        return null
    }

    // ------------------------------------------------------------------ admin
    fun overview(user: UserProfile): WebsiteOverview {
        requireAdmin(user)
        return WebsiteOverview(
            news = list(Kind.NEWS, NewsPost.serializer()),
            events = list(Kind.EVENT, SchoolEvent.serializer()).sortedByDescending { it.date },
            gallery = uploadedPhotos(),
            downloads = downloads(),
            messages = list(Kind.MESSAGE, ContactMessage.serializer()),
            settings = settings(),
        )
    }

    private fun validDate(d: String, what: String) {
        runCatching { LocalDate.parse(d.trim()) }.getOrNull() ?: throw BadRequestException("$what must look like 2026-11-15")
    }

    fun saveNews(user: UserProfile, input: NewsPost, photo: UploadedFile?): NewsPost {
        requireAdmin(user)
        if (input.title.isBlank()) throw BadRequestException("Enter a headline")
        if (input.body.isBlank()) throw BadRequestException("Write the story")
        validDate(input.date, "The date")
        val existing = input.id.takeIf { it.isNotBlank() }?.let { row(it) }
        val id = if (existing != null) input.id else newId("news")
        var slug = WebsiteRules.slugify(input.title)
        if (slugTaken(slug, id)) slug = "$slug-${input.date.take(4)}"
        if (slugTaken(slug, id)) slug = "$slug-${id.takeLast(4)}"
        val image = photo?.let { storePhoto(id, it).first } ?: input.image
        val post = input.copy(
            id = id, slug = slug, title = input.title.trim(), body = input.body.trim(), date = input.date.trim(),
            summary = input.summary.trim().ifBlank { input.body.trim().substringBefore("\n").take(220) },
            image = image, authorName = input.authorName.ifBlank { user.fullName }, createdAt = input.createdAt.ifBlank { now() },
        )
        save(Kind.NEWS, id, post, NewsPost.serializer(), post.date + post.createdAt, slug = slug)
        return post
    }

    fun saveEvent(user: UserProfile, input: SchoolEvent): SchoolEvent {
        requireAdmin(user)
        if (input.title.isBlank()) throw BadRequestException("Enter the event name")
        validDate(input.date, "The date")
        input.endDate?.takeIf { it.isNotBlank() }?.let {
            validDate(it, "The end date")
            if (it < input.date) throw BadRequestException("The end date is before the start date")
        }
        val id = input.id.takeIf { it.isNotBlank() && row(it) != null } ?: newId("event")
        val ev = input.copy(id = id, title = input.title.trim(), endDate = input.endDate?.trim()?.ifBlank { null }, createdAt = input.createdAt.ifBlank { now() })
        save(Kind.EVENT, id, ev, SchoolEvent.serializer(), ev.date)
        return ev
    }

    fun addPhoto(user: UserProfile, input: GalleryPhoto, file: UploadedFile?): GalleryPhoto {
        requireAdmin(user)
        if (file == null) throw BadRequestException("Choose a photo")
        val id = newId("photo")
        val (full, thumb) = storePhoto(id, file)
        val p = input.copy(id = id, image = full, thumb = thumb, caption = input.caption.trim().take(160), createdAt = now())
        save(Kind.PHOTO, id, p, GalleryPhoto.serializer(), p.createdAt)
        return p
    }

    fun addDownload(user: UserProfile, input: DownloadDoc, file: UploadedFile?): DownloadDoc {
        requireAdmin(user)
        if (input.title.isBlank()) throw BadRequestException("Give the document a title")
        if (file == null) throw BadRequestException("Choose the file to upload")
        val id = newId("doc")
        val (stored, name) = storeRaw(id, file, WebsiteRules.MAX_DOWNLOAD_MB, setOf("pdf", "doc", "docx", "xls", "xlsx", "jpg", "jpeg", "png"))
        val d = input.copy(id = id, title = input.title.trim(), fileName = name, url = "/media/$id/$name", sizeBytes = stored.length(), createdAt = now())
        save(Kind.DOWNLOAD, id, d, DownloadDoc.serializer(), d.createdAt, filePath = stored.path)
        return d
    }

    fun markHandled(user: UserProfile, id: String, handled: Boolean) {
        requireAdmin(user)
        val r = row(id) ?: throw NotFoundException("Message not found")
        if (r[WebItemsTable.kind] != Kind.MESSAGE.name) throw NotFoundException("Message not found")
        val m = BwerasJson.decodeFromString(ContactMessage.serializer(), r[WebItemsTable.payload]).copy(handled = handled)
        save(Kind.MESSAGE, id, m, ContactMessage.serializer(), r[WebItemsTable.sortKey])
    }

    fun saveSettings(user: UserProfile, s: SiteSettings): SiteSettings {
        requireAdmin(user)
        listOf(s.facebook, s.youtube, s.xTwitter, s.instagram, s.announcementLink).filter { it.isNotBlank() }.forEach {
            if (!it.startsWith("https://") && !it.startsWith("/")) throw BadRequestException("Links must start with https:// ($it)")
        }
        val number = s.whatsapp.filter { it.isDigit() }
        if (number.isNotEmpty() && number.length !in 9..15) throw BadRequestException("Enter the WhatsApp number with the country code, e.g. 256772000000 (or leave it blank)")
        s.homeSlides.forEach {
            if (!it.startsWith("/static/site/") && !it.startsWith("/media/")) throw BadRequestException("Slideshow photos must come from the gallery")
        }
        val clean = s.copy(
            announcement = s.announcement.trim().take(200),
            welcomeMessage = s.welcomeMessage.trim().take(3000),
            whatsapp = number,
            whatsappGreeting = s.whatsappGreeting.trim().take(200),
            homeSlides = s.homeSlides.distinct().take(12),
            slideSeconds = s.slideSeconds.coerceIn(3, 20),
        )
        save(Kind.SETTINGS, "settings-site", clean, SiteSettings.serializer(), "settings")
        return clean
    }

    fun delete(user: UserProfile, id: String) {
        requireAdmin(user)
        row(id) ?: throw NotFoundException("Item not found")
        transaction(db) { WebItemsTable.deleteWhere { WebItemsTable.id eq id } }
        File(mediaRoot, id).takeIf { it.isDirectory && id.matches(Regex("[a-z]+-[a-f0-9]{12}")) }?.let { it.deleteRecursively(); ug.bweranyangi.server.db.FileMirror.deleted(it) }
    }

    // ------------------------------------------------------------------ first-run content
    /**
     * Real school news taken from the old website, so the new site is not empty on day one.
     * The school can edit or delete these from the portal.
     */
    fun seedIfEmpty() {
        if (!isEmpty(Kind.NEWS)) return
        val seeds = listOf(
            NewsPost(
                title = "New St. Paul Chapel dedicated and consecrated", date = "2025-04-12", category = NewsCategory.Chaplaincy,
                summary = "The school's new St. Paul Chapel on Bweranyangi Hill was dedicated and consecrated on 12 April 2025.",
                body = "The school community gathered on 12 April 2025 for the dedication and consecration of the new St. Paul Chapel on Bweranyangi Hill.\n\n" +
                    "The chapel is the home of the school's daily fellowships, Sunday services and the annual Scripture Union conference, continuing the Christian foundation on which the school was started in 1912.",
                image = "/static/site/campus/aerial.jpg", imageCaption = "Bweranyangi Hill from the air",
            ),
            NewsPost(
                title = "UACE 2023: our A' Level academic giants", date = "2024-03-01", category = NewsCategory.Academics,
                summary = "Three candidates scored the maximum 20 points and six more scored 19 points across science and arts combinations.",
                body = "We congratulate the 2023 UACE class on an excellent set of results.\n\n" +
                    "20 points: Nahurira Ruth (PCM/ICT), Atukunda Shibah (HLD/ICT) and Atwijukire Desire (HLD).\n\n" +
                    "19 points: Arinanye Patricia (BCM), Tumwebaze Vialence (HEntK), Akampurira Patience (HEntD), Kushaba Adrona (HEntD), Tumweheire Desire (PEM/ICT) and Abaine Shivan (MEE).\n\n" +
                    "Well done to the students, their teachers and parents. Sow to reap!",
                image = "/static/site/academics/library-study.jpg", imageCaption = "A' Level students in the library",
            ),
            NewsPost(
                title = "Patriotism pass-out parade", date = "2023-04-23", category = NewsCategory.Clubs,
                summary = "Students showed drill and self-defence skills at the Patriotism Club pass-out on 23 April 2023.",
                body = "On 23 April 2023 the Patriotism Club held its pass-out parade at the school. The parade was inspected by the Bushenyi District leadership and students demonstrated drill and self-defence skills.",
                image = "/static/site/life/patriotism.jpg", imageCaption = "Students demonstrating self-defence skills at the pass-out",
            ),
            NewsPost(
                title = "Archbishop of the Church of Uganda visits the school", date = "2023-06-18", category = NewsCategory.Chaplaincy,
                summary = "His Grace Dr. Samuel Stephen Kazimba Mugalu visited the school community at Bweranyangi.",
                body = "On 18 June 2023 the Archbishop of the Church of Uganda, His Grace Dr. Samuel Stephen Kazimba Mugalu, visited Bweranyangi Girls' S.S and shared with the school community.",
            ),
        )
        seeds.forEach { post ->
            val id = newId("news")
            val p = post.copy(id = id, slug = WebsiteRules.slugify(post.title), authorName = "School office", createdAt = now())
            save(Kind.NEWS, id, p, NewsPost.serializer(), p.date + p.createdAt, slug = p.slug)
        }
    }

    /**
     * Demo mode only: a few upcoming events, admissions notices and visitor messages so the website
     * screens have something to show. Fixed ids, so each is added once and never duplicated; the
     * office can edit or delete them like any other item.
     */
    fun seedDemoExtras() {
        val stamp = "2026-12-01T08:00:00Z"
        val events = listOf(
            SchoolEvent("event-demo-01", "S.1 and S.5 reporting day", "2027-02-02", null, "8:00 am", "School main gate", "New learners report with the items on the admission form. Parents are welcome to stay for the welcome service.", EventCategory.TermDates),
            SchoolEvent("event-demo-02", "Term 1 begins", "2027-02-03", null, "", "", "All classes start lessons.", EventCategory.TermDates),
            SchoolEvent("event-demo-03", "Interviews for S.5 walk-in applicants", "2027-01-20", "2027-01-22", "9:00 am", "Admissions Office", "Bring the UCE results slip and a recommendation letter from the previous school.", EventCategory.Admissions),
            SchoolEvent("event-demo-04", "Parents' welcome meeting for new learners", "2027-02-06", null, "10:00 am", "School hall", "Meet the Head Teacher, the class teachers and the matrons.", EventCategory.Meetings),
            SchoolEvent("event-demo-05", "First visiting day of the year", "2027-03-07", null, "10:00 am - 4:00 pm", "School grounds", "Parents and guardians may visit their daughters.", EventCategory.Visiting),
            SchoolEvent("event-demo-06", "Christmas carol service", "2026-12-06", null, "4:00 pm", "St. Paul Chapel", "Carols and readings by the school choir.", EventCategory.Chapel),
        )
        events.filter { row(it.id) == null }.forEach { save(Kind.EVENT, it.id, it.copy(createdAt = stamp), SchoolEvent.serializer(), it.date) }

        val news = listOf(
            NewsPost(
                id = "news-demo-01", title = "Admission list for S.1 2027 (sample)", date = "2026-12-05", category = NewsCategory.Admissions,
                summary = "The first admission list for S.1 is out. Parents can track the application with the reference number.",
                body = "The first admission list for S.1 2027 is out. Parents can check the decision on the website with the application's reference number, or call the Admissions Office.\n\n" +
                    "Admitted learners should pay the commitment fee within 14 days to confirm the place. This is sample text for the demo.",
                image = "/static/site/academics/class.jpg", imageCaption = "Learners in class",
            ),
            NewsPost(
                id = "news-demo-02", title = "S.5 applications open for 2027 (sample)", date = "2026-11-10", category = NewsCategory.Admissions,
                summary = "Girls who sat UCE in 2025 can apply online for S.5 in science and arts combinations.",
                body = "Applications for S.5 2027 are open. Choose a combination on the application form and attach the UCE results slip.\n\n" +
                    "Learners from other schools are welcome. This is sample text for the demo.",
                image = "/static/site/academics/lab.jpg", imageCaption = "In the laboratory",
            ),
        )
        news.filter { row(it.id) == null }.forEach { post ->
            val p = post.copy(slug = WebsiteRules.slugify(post.title), authorName = "Admissions Office (Demo)", createdAt = stamp)
            save(Kind.NEWS, p.id, p, NewsPost.serializer(), p.date + p.createdAt, slug = p.slug)
        }

        val messages = listOf(
            ContactMessage("msg-demo-01", "TUMUSIIME Alex", "+256772300111", "", "S.1 admission", "Good morning. When will the second S.1 admission list come out? My daughter applied in October.", "2026-12-08T07:41:00Z"),
            ContactMessage("msg-demo-02", "NATUKUNDA Edith", "", "edith.natukunda@example.com", "Commitment fee", "I paid the commitment fee at the bank yesterday. Do I bring the slip to school or send a photo?", "2026-12-09T13:12:00Z", handled = true),
            ContactMessage("msg-demo-03", "BYARUHANGA Moses", "+256782440555", "moses.byaruhanga@example.com", "Transfer to S.3", "Is there a place in S.3 next year? We are moving to Bushenyi in January.", "2026-12-10T18:05:00Z"),
            ContactMessage("msg-demo-04", "KEMIGISHA Annet", "+256753118822", "", "Visiting day", "Please share the dates of visiting days for Term 1.", "2026-12-11T09:30:00Z"),
        )
        messages.filter { row(it.id) == null }.forEach { save(Kind.MESSAGE, it.id, it, ContactMessage.serializer(), it.createdAt) }
    }
}
