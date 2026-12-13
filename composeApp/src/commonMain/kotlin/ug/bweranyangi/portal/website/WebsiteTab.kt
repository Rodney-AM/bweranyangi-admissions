package ug.bweranyangi.portal.website

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import ug.bweranyangi.portal.staff.ActionButton
import ug.bweranyangi.portal.staff.PageHeader
import ug.bweranyangi.portal.staff.SubTabs
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.FieldPair
import ug.bweranyangi.portal.FormField
import ug.bweranyangi.portal.Pill
import ug.bweranyangi.portal.SelectField
import ug.bweranyangi.portal.staff.Chip
import ug.bweranyangi.portal.staff.EmptyNote
import ug.bweranyangi.portal.staff.ErrorNotice
import ug.bweranyangi.portal.staff.FilePickRow
import ug.bweranyangi.portal.staff.StaffCtx
import ug.bweranyangi.portal.staff.Runner
import ug.bweranyangi.portal.staff.LinkText
import ug.bweranyangi.portal.staff.Loading
import ug.bweranyangi.portal.staff.MetaLine
import ug.bweranyangi.portal.staff.PrimaryButton
import ug.bweranyangi.portal.staff.SecondaryButton
import ug.bweranyangi.portal.staff.SectionTitle
import ug.bweranyangi.portal.staff.SuccessNotice
import ug.bweranyangi.portal.staff.load
import ug.bweranyangi.portal.staff.prettyDate
import ug.bweranyangi.portal.staff.rememberRunner
import ug.bweranyangi.portal.staff.todayIso
import ug.bweranyangi.shared.api.PickedFile
import ug.bweranyangi.shared.website.ContactMessage
import ug.bweranyangi.shared.website.DownloadDoc
import ug.bweranyangi.shared.website.GalleryPhoto
import ug.bweranyangi.shared.website.NewsCategory
import ug.bweranyangi.shared.website.NewsPost
import ug.bweranyangi.shared.website.SchoolEvent
import ug.bweranyangi.shared.website.SiteSettings
import ug.bweranyangi.shared.website.WebsiteOverview
import ug.bweranyangi.shared.website.WebsiteRules
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import ug.bweranyangi.shared.website.EventCategory
import ug.bweranyangi.shared.website.PhotoChoice
import ug.bweranyangi.shared.school.School

private enum class WebSection(val label: String) {
    News("News"), Events("Events"), Gallery("Gallery"), Downloads("Downloads"), Messages("Messages"), Settings("Home page & links"),
}

/** Public website content - Director of Studies / Admin */
@Composable
fun WebsiteTab(ctx: StaffCtx) {
    var section by remember { mutableStateOf(WebSection.News) }
    val state = load(ctx) { ctx.api.website.overview() }

    PageHeader(
        eyebrow = "Public website",
        title = "Website",
        subtitle = "News, events, photos, downloads and messages from visitors. Changes appear on the website straight away.",
        compact = ctx.compact,
    ) {
        ActionButton("Open the website", Icons.Outlined.Home) { ctx.platform.openInNewTab("/") }
    }
    val unread = state.value?.messages?.count { !it.handled } ?: 0
    SubTabs(
        WebSection.entries.map { s -> s.label to (if (s == WebSection.Messages && unread > 0) unread else null) },
        selected = section.ordinal,
        onSelect = { section = WebSection.entries[it] },
    )
    Loading(state) { o ->
        when (section) {
            WebSection.News -> NewsSection(ctx, o)
            WebSection.Events -> EventsSection(ctx, o)
            WebSection.Gallery -> GallerySection(ctx, o)
            WebSection.Downloads -> DownloadsSection(ctx, o)
            WebSection.Messages -> MessagesSection(ctx, o)
            WebSection.Settings -> SettingsSection(ctx, o.settings)
        }
    }
}

// =====================================================================================
// News
// =====================================================================================

@Composable
private fun NewsSection(ctx: StaffCtx, o: WebsiteOverview) {
    var editing by remember { mutableStateOf<NewsPost?>(null) }
    var creating by remember { mutableStateOf(false) }
    val current = editing
    when {
        current != null -> NewsForm(ctx, current, onDone = { editing = null; ctx.bump() }, onCancel = { editing = null })
        creating -> NewsForm(ctx, null, onDone = { creating = false; ctx.bump() }, onCancel = { creating = false })
        else -> PrimaryButton("+ Write a news story") { creating = true }
    }
    Card {
        SectionTitle("News stories (${o.news.size})")
        if (o.news.isEmpty()) EmptyNote("No stories yet.")
        o.news.forEach { n ->
            key(n.id) {
                HorizontalDivider(color = Brand.Navy100)
                val runner = rememberRunner(ctx)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Pill(n.category.label, Brand.Navy50, Brand.Navy900)
                            if (!n.published) Pill("Draft", Brand.Gold50, Brand.Navy900)
                            MetaLine(prettyDate(n.date))
                        }
                        Text(n.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Brand.Navy900)
                    }
                    LinkText("View", Brand.Navy900) { ctx.platform.openInNewTab("/news/${n.slug}") }
                    LinkText("Edit", Brand.Navy900) { editing = n }
                    LinkText("Delete") { runner.run { ctx.api.website.delete(n.id); ctx.bump() } }
                }
                ErrorNotice(runner.error)
            }
        }
    }
}

@Composable
private fun NewsForm(ctx: StaffCtx, existing: NewsPost?, onDone: () -> Unit, onCancel: () -> Unit) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var date by remember { mutableStateOf(existing?.date ?: todayIso(ctx)) }
    var category by remember { mutableStateOf(existing?.category ?: NewsCategory.General) }
    var summary by remember { mutableStateOf(existing?.summary.orEmpty()) }
    var body by remember { mutableStateOf(existing?.body.orEmpty()) }
    var caption by remember { mutableStateOf(existing?.imageCaption.orEmpty()) }
    var published by remember { mutableStateOf(existing?.published ?: true) }
    var photo by remember { mutableStateOf<PickedFile?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    val runner = rememberRunner(ctx)

    Card {
        SectionTitle(if (existing == null) "New story" else "Edit story")
        FormField("Headline", title, { title = it }, null)
        FieldPair(
            ctx.compact,
            { m -> FormField("Date", date, { date = it }, null, m, placeholder = "YYYY-MM-DD") },
            { m -> SelectField("Category", NewsCategory.entries.map { it.name to it.label }, category.name, { category = NewsCategory.valueOf(it) }, m) },
        )
        FormField("Short summary", summary, { summary = it }, null, required = false, hint = "One or two sentences shown on news cards. Leave empty to use the first paragraph.")
        FormField("Story", body, { body = it }, null, singleLine = false, hint = "Leave an empty line between paragraphs.")
        FilePickRow(ctx.platform, photo, WebsiteRules.PHOTO_TYPES, if (existing?.image != null) "Replace photo" else "Add a photo") { photo = it; if (it != null) removePhoto = false }
        if (existing?.image != null && photo == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(removePhoto, { removePhoto = it }, colors = CheckboxDefaults.colors(checkedColor = Brand.Crimson))
                Text("Remove the current photo", fontSize = 14.sp)
            }
        }
        FormField("Photo caption", caption, { caption = it }, null, required = false)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(published, { published = it }, colors = CheckboxDefaults.colors(checkedColor = Brand.Navy900))
            Text("Published (untick to keep as a draft)", fontSize = 14.sp)
        }
        MetaLine("Photos: JPG or PNG, up to ${WebsiteRules.MAX_PHOTO_MB} MB. They are resized automatically.")
        ErrorNotice(runner.error)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(if (published) "Publish" else "Save draft", busy = runner.busy) {
                runner.run {
                    val post = (existing ?: NewsPost(title = "", date = "", body = "")).copy(
                        title = title, date = date.trim(), category = category, summary = summary, body = body,
                        imageCaption = caption.trim(), published = published,
                        image = if (removePhoto) null else existing?.image,
                    )
                    ctx.api.website.saveNews(post, photo)
                    onDone()
                }
            }
            SecondaryButton("Cancel", onClick = onCancel)
        }
    }
}

// =====================================================================================
// Events
// =====================================================================================

@Composable
private fun EventsSection(ctx: StaffCtx, o: WebsiteOverview) {
    var editing by remember { mutableStateOf<SchoolEvent?>(null) }
    var creating by remember { mutableStateOf(false) }
    val current = editing
    when {
        current != null -> EventForm(ctx, current, onDone = { editing = null; ctx.bump() }, onCancel = { editing = null })
        creating -> EventForm(ctx, null, onDone = { creating = false; ctx.bump() }, onCancel = { creating = false })
        else -> PrimaryButton("+ Add an event") { creating = true }
    }
    val today = todayIso(ctx)
    Card {
        SectionTitle("Calendar (${o.events.size})")
        if (o.events.isEmpty()) EmptyNote("No events yet. Add admission dates, term dates, visiting days, exams, sports days…")
        o.events.forEach { e ->
            key(e.id) {
                HorizontalDivider(color = Brand.Navy100)
                val runner = rememberRunner(ctx)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Pill(prettyDate(e.date), if ((e.endDate ?: e.date) >= today) Brand.Gold50 else Brand.Navy50, Brand.Navy900)
                            if (e.category != EventCategory.General) Pill(e.category.label, if (e.category == EventCategory.Admissions) Brand.ErrBg else Brand.Navy50, if (e.category == EventCategory.Admissions) Brand.Err else Brand.Navy900)
                            if (e.venue.isNotBlank()) MetaLine(e.venue)
                        }
                        Text(e.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Brand.Navy900)
                    }
                    LinkText("Edit", Brand.Navy900) { editing = e }
                    LinkText("Delete") { runner.run { ctx.api.website.delete(e.id); ctx.bump() } }
                }
                ErrorNotice(runner.error)
            }
        }
    }
}

@Composable
private fun EventForm(ctx: StaffCtx, existing: SchoolEvent?, onDone: () -> Unit, onCancel: () -> Unit) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var date by remember { mutableStateOf(existing?.date ?: todayIso(ctx)) }
    var endDate by remember { mutableStateOf(existing?.endDate.orEmpty()) }
    var time by remember { mutableStateOf(existing?.time.orEmpty()) }
    var venue by remember { mutableStateOf(existing?.venue.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: EventCategory.General) }
    val runner = rememberRunner(ctx)
    Card {
        SectionTitle(if (existing == null) "New event" else "Edit event")
        FieldPair(
            ctx.compact,
            { m -> FormField("Event", title, { title = it }, null, m, placeholder = "e.g. S.1 applications close") },
            { m -> SelectField("Type", EventCategory.entries.map { it.name to it.label }, category.name, { category = EventCategory.valueOf(it) }, m) },
        )
        if (category == EventCategory.Admissions) MetaLine("Admissions dates also appear on the Admissions page under \"Key dates\".")
        FieldPair(
            ctx.compact,
            { m -> FormField("Date", date, { date = it }, null, m, placeholder = "YYYY-MM-DD") },
            { m -> FormField("End date", endDate, { endDate = it }, null, m, required = false, placeholder = "YYYY-MM-DD", hint = "For events lasting several days") },
        )
        FieldPair(
            ctx.compact,
            { m -> FormField("Time", time, { time = it }, null, m, required = false, placeholder = "e.g. 9:00 am") },
            { m -> FormField("Venue", venue, { venue = it }, null, m, required = false, placeholder = "e.g. School main hall") },
        )
        FormField("Details", description, { description = it }, null, required = false, singleLine = false)
        ErrorNotice(runner.error)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Save event", busy = runner.busy) {
                runner.run {
                    ctx.api.website.saveEvent(
                        SchoolEvent(
                            id = existing?.id.orEmpty(), title = title, date = date.trim(), endDate = endDate.trim().ifBlank { null },
                            time = time.trim(), venue = venue.trim(), description = description.trim(), category = category, createdAt = existing?.createdAt.orEmpty(),
                        ),
                    )
                    onDone()
                }
            }
            SecondaryButton("Cancel", onClick = onCancel)
        }
    }
}

// =====================================================================================
// Gallery
// =====================================================================================

@Composable
private fun GallerySection(ctx: StaffCtx, o: WebsiteOverview) {
    var album by remember { mutableStateOf(WebsiteRules.albums.first()) }
    var caption by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<PickedFile?>(null) }
    var added by remember { mutableStateOf(0) }
    val runner = rememberRunner(ctx)
    Card {
        SectionTitle("Add a photo")
        FieldPair(
            ctx.compact,
            { m -> SelectField("Album", WebsiteRules.albums.map { it to it }, album, { album = it }, m) },
            { m -> FormField("Caption", caption, { caption = it }, null, m, required = false) },
        )
        FilePickRow(ctx.platform, file, WebsiteRules.PHOTO_TYPES, "Choose photo") { file = it }
        MetaLine("JPG or PNG, up to ${WebsiteRules.MAX_PHOTO_MB} MB. Only use photos the school has permission to publish.")
        ErrorNotice(runner.error)
        if (added > 0) SuccessNotice("$added photo(s) added to the gallery.")
        PrimaryButton("Upload", busy = runner.busy, enabled = file != null) {
            val f = file ?: return@PrimaryButton
            runner.run {
                ctx.api.website.addPhoto(GalleryPhoto(album = album, caption = caption.trim()), f)
                file = null
                caption = ""
                added++
                ctx.bump()
            }
        }
    }
    Card {
        SectionTitle("Uploaded photos (${o.gallery.size})")
        MetaLine("The photos from the old website are always shown in the gallery as well.")
        if (o.gallery.isEmpty()) EmptyNote("No uploaded photos yet.")
        o.gallery.forEach { p ->
            key(p.id) {
                HorizontalDivider(color = Brand.Navy100)
                val r = rememberRunner(ctx)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(p.album, Brand.Navy50, Brand.Navy900)
                    Text(p.caption.ifBlank { "(no caption)" }, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    LinkText("View", Brand.Navy900) { preview(ctx, r, p.image, p.image.substringAfterLast('/'), p.caption.ifBlank { p.album }, "Photo") }
                    LinkText("Delete") { r.run { ctx.api.website.delete(p.id); ctx.bump() } }
                }
                ErrorNotice(r.error)
            }
        }
    }
}

// =====================================================================================
// Downloads
// =====================================================================================

@Composable
private fun DownloadsSection(ctx: StaffCtx, o: WebsiteOverview) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(WebsiteRules.downloadCategories.first()) }
    var description by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<PickedFile?>(null) }
    val runner = rememberRunner(ctx)
    Card {
        SectionTitle("Publish a document")
        FieldPair(
            ctx.compact,
            { m -> FormField("Title", title, { title = it }, null, m, placeholder = "e.g. S.1 requirements list 2027") },
            { m -> SelectField("Category", WebsiteRules.downloadCategories.map { it to it }, category, { category = it }, m) },
        )
        FormField("Description", description, { description = it }, null, required = false)
        FilePickRow(ctx.platform, file, WebsiteRules.DOCUMENT_TYPES, "Choose file") { file = it }
        MetaLine("PDF is best. Up to ${WebsiteRules.MAX_DOWNLOAD_MB} MB.")
        ErrorNotice(runner.error)
        PrimaryButton("Publish", busy = runner.busy, enabled = file != null) {
            val f = file ?: return@PrimaryButton
            runner.run {
                ctx.api.website.addDownload(DownloadDoc(title = title, category = category, description = description.trim()), f)
                title = ""; description = ""; file = null
                ctx.bump()
            }
        }
    }
    Card {
        SectionTitle("Published documents (${o.downloads.size})")
        if (o.downloads.isEmpty()) EmptyNote("Nothing published yet.")
        o.downloads.forEach { d ->
            key(d.id) {
                HorizontalDivider(color = Brand.Navy100)
                val r = rememberRunner(ctx)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(d.category, Brand.Navy50, Brand.Navy900)
                    Text(d.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    LinkText("Open", Brand.Navy900) { preview(ctx, r, d.url, d.url.substringAfterLast('/').substringBefore('?'), d.title, d.category) }
                    LinkText("Delete") { r.run { ctx.api.website.delete(d.id); ctx.bump() } }
                }
                ErrorNotice(r.error)
            }
        }
    }
}

// =====================================================================================
// Messages from the contact form
// =====================================================================================

@Composable
private fun MessagesSection(ctx: StaffCtx, o: WebsiteOverview) {
    var showHandled by remember { mutableStateOf(false) }
    val list = o.messages.filter { showHandled || !it.handled }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Messages from the website")
            Row(Modifier.weight(1f)) {}
            Checkbox(showHandled, { showHandled = it }, colors = CheckboxDefaults.colors(checkedColor = Brand.Navy900))
            Text("Show answered", fontSize = 14.sp)
        }
        if (list.isEmpty()) EmptyNote(if (showHandled) "No messages yet." else "No new messages.")
        list.forEach { m -> key(m.id) { HorizontalDivider(color = Brand.Navy100); MessageRow(ctx, m) } }
    }
}

@Composable
private fun MessageRow(ctx: StaffCtx, m: ContactMessage) {
    val r = rememberRunner(ctx)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Navy900)
            if (m.handled) Pill("Answered", Brand.OkBg, Brand.Ok) else Pill("New", Brand.Crimson50, Brand.Crimson)
            MetaLine(prettyDate(m.createdAt))
        }
        MetaLine(listOf(m.phone, m.email).filter { it.isNotBlank() }.joinToString(", "))
        if (m.subject.isNotBlank()) Text(m.subject, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(m.message, fontSize = 14.sp, lineHeight = 21.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (m.phone.isNotBlank()) LinkText("Call", Brand.Navy900) { ctx.platform.openUrl("tel:${m.phone}") }
            if (m.email.isNotBlank()) LinkText("Reply by email", Brand.Navy900) { ctx.platform.openUrl("mailto:${m.email}?subject=Re: ${m.subject.ifBlank { "Your message to Bweranyangi Girls' S.S" }}") }
            LinkText(if (m.handled) "Mark as new" else "Mark as answered", Brand.Ok) { r.run { ctx.api.website.markHandled(m.id, !m.handled); ctx.bump() } }
            LinkText("Delete") { r.run { ctx.api.website.delete(m.id); ctx.bump() } }
        }
        ErrorNotice(r.error)
    }
}

// =====================================================================================
// Settings: announcement bar, welcome message, social links
// =====================================================================================

@Composable
private fun SettingsSection(ctx: StaffCtx, current: SiteSettings) {
    var s by remember(current) { mutableStateOf(current) }
    var saved by remember { mutableStateOf(false) }
    val runner = rememberRunner(ctx)
    Card {
        SectionTitle("Announcement bar")
        MetaLine("A short notice shown at the top of every page, e.g. \"S.1 2027 applications are now open\". Leave empty to hide it.")
        FormField("Announcement", s.announcement, { s = s.copy(announcement = it); saved = false }, null, required = false)
        FormField("Link (optional)", s.announcementLink, { s = s.copy(announcementLink = it); saved = false }, null, required = false, placeholder = "/admissions or https://…")
    }
    Card {
        SectionTitle("Welcome message on the home page")
        FormField("Heading", s.welcomeTitle, { s = s.copy(welcomeTitle = it); saved = false }, null, required = false)
        FormField("Message", s.welcomeMessage, { s = s.copy(welcomeMessage = it); saved = false }, null, required = false, singleLine = false, hint = "Leave empty to show the school's history instead.")
        FormField("Signed by", s.welcomeBy, { s = s.copy(welcomeBy = it); saved = false }, null, required = false, placeholder = "e.g. Ms. Molly Buhwairoha, Headteacher")
    }
    Card {
        SectionTitle("Social media")
        MetaLine("Paste the full page addresses. Empty links are not shown.")
        FieldPair(
            ctx.compact,
            { m -> FormField("Facebook", s.facebook, { s = s.copy(facebook = it); saved = false }, null, m, required = false, placeholder = "https://facebook.com/…") },
            { m -> FormField("YouTube", s.youtube, { s = s.copy(youtube = it); saved = false }, null, m, required = false, placeholder = "https://youtube.com/…") },
        )
        FieldPair(
            ctx.compact,
            { m -> FormField("X (Twitter)", s.xTwitter, { s = s.copy(xTwitter = it); saved = false }, null, m, required = false, placeholder = "https://x.com/…") },
            { m -> FormField("Instagram", s.instagram, { s = s.copy(instagram = it); saved = false }, null, m, required = false, placeholder = "https://instagram.com/…") },
        )
    }
    HeadteacherCard(ctx, s) { s = it; saved = false }
    Card {
        SectionTitle("WhatsApp")
        MetaLine(
            "Leave the number empty until the school has confirmed its WhatsApp number. " +
                "Once a number is entered, a green \"Chat with us\" button appears on every page and WhatsApp is added to the social links.",
        )
        FieldPair(
            ctx.compact,
            { m -> FormField("WhatsApp number", s.whatsapp, { s = s.copy(whatsapp = it); saved = false }, null, m, required = false, placeholder = "e.g. 256772000000", hint = "With the country code, no + or spaces") },
            { m -> FormField("First message", s.whatsappGreeting, { s = s.copy(whatsappGreeting = it); saved = false }, null, m, required = false, hint = "Filled in for the parent when they tap the button") },
        )
    }
    HomeSlidesCard(ctx, s.homeSlides, s.slideSeconds) { slides, seconds -> s = s.copy(homeSlides = slides, slideSeconds = seconds); saved = false }
    Card {
        ErrorNotice(runner.error)
        if (saved) SuccessNotice("Saved - the website is updated.")
        PrimaryButton("Save all changes", busy = runner.busy) {
            runner.run {
                s = ctx.api.website.saveSettings(s)
                saved = true
            }
        }
    }
}

/** Home page: the Headteacher's message (placeholder until she provides her own), name, title and photo */
@Composable
private fun HeadteacherCard(ctx: StaffCtx, s: SiteSettings, onChange: (SiteSettings) -> Unit) {
    var choosingPhoto by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf<List<PhotoChoice>>(emptyList()) }
    val runner = rememberRunner(ctx)
    LaunchedEffect(choosingPhoto) { if (choosingPhoto && choices.isEmpty()) runner.run { choices = ctx.api.website.photoChoices() } }
    val usingDraft = s.headteacherMessage.isBlank()
    Card {
        SectionTitle("Headteacher's message on the home page")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = s.showHeadteacherMessage, onCheckedChange = { onChange(s.copy(showHeadteacherMessage = it)) })
            Text("Show the Headteacher's message on the home page", fontSize = 14.sp, color = Brand.Navy900)
        }
        if (usingDraft) {
            ErrorNotice(
                "A PLACEHOLDER message is showing, written for the Headteacher until she provides her own. " +
                    "Please have her read it and replace it (or approve it) before the website goes live.",
            )
        }
        FieldPair(
            ctx.compact,
            { m -> FormField("Name", s.headteacherName, { onChange(s.copy(headteacherName = it)) }, null, m, required = false, placeholder = School.HEADTEACHER, hint = "Blank = ${School.HEADTEACHER}") },
            { m -> FormField("Title", s.headteacherTitle, { onChange(s.copy(headteacherTitle = it)) }, null, m, required = false, placeholder = "Headteacher") },
        )
        FormField(
            "Message",
            s.headteacherMessage.ifBlank { "" },
            { onChange(s.copy(headteacherMessage = it)) },
            null,
            required = false,
            singleLine = false,
            hint = "Leave a blank line between paragraphs. The first paragraph is shown larger.",
            placeholder = "Paste the Headteacher's message here",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (usingDraft) SecondaryButton("Start from the placeholder text") { onChange(s.copy(headteacherMessage = WebsiteRules.draftHeadteacherMessage)) }
            else LinkText("Clear (show the placeholder again)", Brand.Navy900) { onChange(s.copy(headteacherMessage = "")) }
        }
        Text("PHOTO", color = Brand.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s.headteacherPhoto.isNotBlank()) Thumb(ctx, s.headteacherPhoto, 96, 96) else MetaLine("No photo - her initials are shown in the school colours.")
            SecondaryButton(if (choosingPhoto) "Close" else "Choose from the gallery") { choosingPhoto = !choosingPhoto }
            if (s.headteacherPhoto.isNotBlank()) LinkText("Remove photo") { onChange(s.copy(headteacherPhoto = "")) }
        }
        if (choosingPhoto) {
            MetaLine("Upload her portrait in the Gallery tab first (album \"School life\" is fine), then pick it here. A square, head-and-shoulders photo looks best.")
            ErrorNotice(runner.error)
            val perRow = if (ctx.compact) 3 else 6
            choices.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        Box(Modifier.weight(1f).clickable { onChange(s.copy(headteacherPhoto = c.image)); choosingPhoto = false }) {
                            Thumb(ctx, c.thumb, null, 84, number = if (s.headteacherPhoto == c.image) 1 else null)
                        }
                    }
                    repeat(perRow - row.size) { Box(Modifier.weight(1f)) {} }
                }
            }
        }
    }
}

/**
 * Home page slideshow: the office picks photos from the gallery (old website photos and uploaded ones);
 * they fade into each other behind the welcome text. No photos chosen = the usual campus photo.
 */
@Composable
private fun HomeSlidesCard(ctx: StaffCtx, slides: List<String>, seconds: Int, onChange: (List<String>, Int) -> Unit) {
    var choices by remember { mutableStateOf<List<PhotoChoice>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var album by remember { mutableStateOf<String?>(null) }
    val runner = rememberRunner(ctx)
    LaunchedEffect(Unit) { runner.run { choices = ctx.api.website.photoChoices() } }
    val byImage = choices.associateBy { it.image }

    Card {
        SectionTitle("Home page slideshow")
        MetaLine(
            "Photos play as a slow, fading slideshow behind the welcome text on the home page. " +
                "A default set of six photos plays until you choose your own (4 to 8 bright, wide photos work best).",
        )
        val usingDefault = slides.isEmpty()
        if (usingDefault) {
            SuccessNotice("The default slideshow is playing. Choose photos below to replace it with your own.")
        } else {
            LinkText("Go back to the default slideshow", Brand.Navy900) { onChange(emptyList(), seconds) }
        }
        val shownSlides = if (usingDefault) WebsiteRules.defaultHomeSlides else slides
        // Photos in the slideshow, in order (the default set can be copied and then changed)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            shownSlides.forEachIndexed { i, src ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Thumb(ctx, byImage[src]?.thumb ?: src, 132, 88, number = i + 1)
                    if (!usingDefault) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (i > 0) LinkText("«", Brand.Navy900) { onChange(slides.toMutableList().apply { add(i - 1, removeAt(i)) }, seconds) }
                        LinkText("Remove") { onChange(slides - src, seconds) }
                        if (i < slides.size - 1) LinkText("»", Brand.Navy900) { onChange(slides.toMutableList().apply { add(i + 1, removeAt(i)) }, seconds) }
                    }
                }
            }
        }
        FieldPair(
            ctx.compact,
            { m -> FormField("Seconds per photo", seconds.toString(), { v -> onChange(slides, v.filter(Char::isDigit).take(2).toIntOrNull() ?: 6) }, null, m, required = false, hint = "3 to 20") },
            { m -> Box(m) {} },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(if (picking) "Done choosing" else "Choose photos from the gallery") { picking = !picking }
            if (usingDefault) SecondaryButton("Edit the default set") { onChange(WebsiteRules.defaultHomeSlides, seconds); picking = true }
        }
        ErrorNotice(runner.error)
        if (picking) {
            val albums = choices.map { it.album }.distinct()
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("All", album == null) { album = null }
                albums.forEach { a -> Chip(a, album == a) { album = a } }
            }
            MetaLine("Tap a photo to add it to the slideshow (tap again to take it out). ${slides.size} of 12 chosen.")
            val shown = choices.filter { album == null || it.album == album }
            val perRow = if (ctx.compact) 3 else 6
            shown.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        val pos = slides.indexOf(c.image)
                        Box(
                            Modifier.weight(1f).clickable {
                                if (pos >= 0) onChange(slides - c.image, seconds) else if (slides.size < 12) onChange(slides + c.image, seconds)
                            },
                        ) {
                            Thumb(ctx, c.thumb, null, 84, number = if (pos >= 0) pos + 1 else null)
                        }
                    }
                    repeat(perRow - row.size) { Box(Modifier.weight(1f)) {} }
                }
            }
        }
    }
}

/** A picture from the website, loaded for the admin panel; [number] shows its place in the slideshow */
@Composable
private fun Thumb(ctx: StaffCtx, path: String, width: Int?, height: Int, number: Int? = null) {
    var img by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) { img = runCatching { ctx.platform.decodeImage(ctx.api.website.imageBytes(path)) }.getOrNull() }
    Box(
        (if (width != null) Modifier.width(width.dp) else Modifier.fillMaxWidth()).height(height.dp)
            .clip(RoundedCornerShape(8.dp)).background(Brand.Navy50)
            .border(if (number != null) 3.dp else 0.dp, if (number != null) Brand.Gold else Brand.Navy50, RoundedCornerShape(8.dp)),
    ) {
        img?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (number != null) {
            Box(Modifier.padding(4.dp).size(22.dp).clip(RoundedCornerShape(11.dp)).background(Brand.Gold), contentAlignment = Alignment.Center) {
                Text(number.toString(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Brand.Navy900)
            }
        }
    }
}

/** Office app: the photo or document inside the app's own preview; the website opens it in a new tab */
private fun preview(ctx: StaffCtx, r: Runner, url: String, fileName: String, title: String, eyebrow: String) {
    if (!ctx.platform.isDesktopApp) {
        ctx.platform.openInNewTab(url)
        return
    }
    r.run { ug.bweranyangi.portal.DocumentViewer.open(ctx.platform, ctx.platform.apiBaseUrl, ctx.api.token, url, fileName, title, eyebrow)?.let { r.error = it } }
}
