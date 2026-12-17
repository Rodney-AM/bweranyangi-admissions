package ug.bweranyangi.server.web

import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.a
import kotlinx.html.button
import kotlinx.html.div
import kotlinx.html.figcaption
import kotlinx.html.figure
import kotlinx.html.form
import kotlinx.html.h2
import kotlinx.html.h3
import kotlinx.html.iframe
import kotlinx.html.img
import kotlinx.html.input
import kotlinx.html.label
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.span
import kotlinx.html.textArea
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.website.DownloadDoc
import ug.bweranyangi.shared.website.GalleryPhoto
import ug.bweranyangi.shared.website.NewsCategory
import ug.bweranyangi.shared.website.NewsPost
import ug.bweranyangi.shared.website.SchoolEvent
import ug.bweranyangi.shared.website.PhotoChoice
import ug.bweranyangi.shared.website.EventCategory

// ============================================================================
// NEWS
// ============================================================================
fun FlowContent.newsListPage(all: List<NewsPost>, category: NewsCategory?) {
    pageHeader("News & events", "News from the Hill", "Stories, achievements and notices from ${School.SHORT_NAME}.", "/static/site/life/prize-day.jpg")
    section("section container") {
        div("filter-row") {
            a("/news", classes = if (category == null) "chip-link active" else "chip-link") { +"All" }
            NewsCategory.entries.filter { c -> all.any { it.category == c } }.forEach { c ->
                a("/news?category=${c.name}", classes = if (category == c) "chip-link active" else "chip-link") { +c.label }
            }
            a("/events", classes = "chip-link") { +"Calendar →" }
        }
        val shown = all.filter { category == null || it.category == category }
        if (shown.isEmpty()) p("muted mt") { +"No news in this category yet." }
        div("grid-3 mt") { shown.forEach { newsCard(it) } }
    }
}

fun FlowContent.newsArticlePage(post: NewsPost, more: List<NewsPost>) {
    section("article-head") {
        div("container narrow-page") {
            a("/news", classes = "link") { +"← All news" }
            div("news-meta mt-sm") { span("tag") { +post.category.label }; span { +longDate(post.date) } }
            h2("article-title") { +post.title }
            if (post.summary.isNotBlank()) p("lead-dark") { +post.summary }
        }
    }
    section("container narrow-page") {
        post.image?.let { img ->
            figure("article-figure") {
                img(src = img, alt = post.imageCaption.ifBlank { post.title }, classes = "photo")
                if (post.imageCaption.isNotBlank()) figcaption { +post.imageCaption }
            }
        }
        div("prose article-body") {
            post.body.split(Regex("\\n\\s*\\n")).forEach { para -> p { +para.trim() } }
        }
        div("share-row") {
            span("muted small") { +"Share:" }
            val url = "${School.WEBSITE}/news/${post.slug}"
            a("https://wa.me/?text=" + java.net.URLEncoder.encode("${post.title} $url", "UTF-8"), classes = "chip-link") { attributes["target"] = "_blank"; attributes["rel"] = "noopener"; +"WhatsApp" }
            a("https://www.facebook.com/sharer/sharer.php?u=" + java.net.URLEncoder.encode(url, "UTF-8"), classes = "chip-link") { attributes["target"] = "_blank"; attributes["rel"] = "noopener"; +"Facebook" }
        }
    }
    if (more.isNotEmpty()) {
        section("band-white mt") {
            div("section container") {
                h2("h2") { +"More news" }
                div("grid-3 mt") { more.take(3).forEach { newsCard(it) } }
            }
        }
    }
}

// ============================================================================
// EVENTS
// ============================================================================
fun FlowContent.eventsPage(allUpcoming: List<SchoolEvent>, allPast: List<SchoolEvent>, category: EventCategory? = null) {
    pageHeader("Calendar", "School calendar", "Admission dates, term dates, visiting days, examinations, sports and chapel events.", "/static/site/life/patriotism.jpg")
    val upcoming = allUpcoming.filter { category == null || it.category == category }
    val past = allPast.filter { category == null || it.category == category }
    val used = (allUpcoming + allPast).map { it.category }.distinct().sortedBy { it.ordinal }
    if (used.size > 1) {
        section("container") {
            div("filter-row mt") {
                a("/events", classes = if (category == null) "chip-link active" else "chip-link") { +"Everything" }
                used.forEach { c -> a("/events?category=${c.name}", classes = if (category == c) "chip-link active" else "chip-link") { +c.label } }
            }
        }
    }
    section("section container grid-events") {
        div("card") {
            h2("h3") { +(if (category == null) "Coming up" else "Coming up • ${category.label}") }
            if (upcoming.isEmpty()) p("muted mt-sm") { +"Nothing has been published here yet. Please check again soon, or call the school on ${School.PHONE}." }
            upcoming.forEach { eventRow(it) }
        }
        div {
            div("card") {
                h3("h3") { +"Past events" }
                if (past.isEmpty()) p("muted small mt-sm") { +"Nothing yet." }
                past.forEach { eventRow(it) }
            }
            div("notice mt-sm") { +"Visiting days are announced each term. Parents are asked to call before visiting." }
        }
    }
}

// ============================================================================
// GALLERY
// ============================================================================
private data class BuiltInPhoto(val file: String, val caption: String, val album: String)

/** Every gallery photo (uploaded first, then the old website's) - what the home page slideshow can use */
fun allPhotoChoices(uploaded: List<GalleryPhoto>): List<PhotoChoice> =
    uploaded.map { PhotoChoice(it.image, it.thumb.ifBlank { it.image }, it.caption, it.album) } +
        BUILT_IN_GALLERY.map { PhotoChoice("/static/site/gallery/s-${it.file}.jpg", "/static/site/gallery/s-${it.file}-thumb.jpg", it.caption, it.album) }

/** Photos from the school's old website gallery (s-*.jpg), grouped into albums */
/** Photos from the school's 2027 calendar, newest first in the gallery */
private val CALENDAR_2027: List<BuiltInPhoto> = listOf(
    BuiltInPhoto("c27-prefects", "Students' Prefectorial Body 2026-2027", "School life"),
    BuiltInPhoto("c27-council", "Students' School Council 2026-2027", "School life"),
    BuiltInPhoto("c27-choir", "The school choir that represented the school at national level", "Clubs"),
    BuiltInPhoto("c27-pta", "The Headmistress and members of the PTA Executive Committee", "Events"),
    BuiltInPhoto("c27-kasese-alevel", "A' Level Geography study trip to Kasese", "Academics"),
    BuiltInPhoto("c27-kasese-olevel", "O' Level Geography study trip to Kasese", "Academics"),
    BuiltInPhoto("c27-physics-project", "S.5 Physics students during Innovation Science Day", "Academics"),
    BuiltInPhoto("c27-innovation", "S.3 students during Innovation Science Day", "Academics"),
    BuiltInPhoto("c27-computer-alevel", "A' Level students in the computer lab", "Academics"),
    BuiltInPhoto("c27-computer-olevel", "O' Level students in the computer lab", "Academics"),
    BuiltInPhoto("c27-library-alevel", "A' Level students in the library", "Academics"),
    BuiltInPhoto("c27-library-olevel", "O' Level students in the library", "Academics"),
    BuiltInPhoto("c27-nutrition", "Nutrition and Food Technology students in their laboratory", "Academics"),
    BuiltInPhoto("c27-s6-dedication", "S.6 candidates 2026 at their dedication service", "Chaplaincy"),
    BuiltInPhoto("c27-s4-dedication", "S.4 candidates 2026 at their dedication service", "Chaplaincy"),
    BuiltInPhoto("c27-dormitory", "The West Ankole Bishop visits the four-storey dormitory under construction", "Campus"),
    BuiltInPhoto("c27-farm", "The school farm", "Campus"),
)

private val BUILT_IN_GALLERY: List<BuiltInPhoto> = CALENDAR_2027 + listOf(
    "55" to "Student in the library", "2" to "Class time", "3" to "Food & Nutrition", "4" to "Football team", "5" to "Dining hall",
    "6" to "Let's go play", "7" to "Lunch time", "8-1" to "Concentrating on books", "9" to "Hello to you", "10" to "ICT world",
    "11" to "Library time", "12" to "Teachers' chat", "13" to "Game time", "14" to "Laboratory", "15" to "The globe",
    "16" to "We know the answer", "17" to "The Egret", "18" to "Support staff", "19" to "Sitting together", "20" to "Books first",
    "21" to "Feed to grow", "22" to "We love football", "23" to "The computer room", "24" to "Computers for everyone",
    "25" to "ICT - the new order", "26" to "Food & Nutrition", "27" to "Photo with the headmistress", "28" to "Physics practicals",
    "29" to "Timer", "30" to "Teachers' time", "31" to "We love ICT", "32" to "We live as one", "33-1" to "I'm at Bweranyangi too",
    "34" to "We sow to reap", "35" to "School life", "36" to "Microsoft Word lesson", "37" to "Support staff", "38" to "Drone moment",
    "39-1" to "Bweranyangi from above", "40" to "The dining hall from the air", "41" to "Teachers' group photo", "42" to "We gather",
    "43" to "Maroon skirts", "44" to "Active in sports", "45" to "Volleyball all the way", "46" to "Hockey leads",
    "47-1" to "Football in our DNA", "48" to "Before the match", "49" to "The compound", "50" to "Netball girls",
    "51" to "Sports nature", "52" to "It's about sports", "53" to "The flag posts", "54" to "Sharing is caring",
).map { (n, caption) ->
    val c = caption.lowercase()
    val album = when {
        listOf("football", "game", "sport", "volleyball", "hockey", "netball", "match", "play").any { it in c } -> "Sports"
        listOf("ict", "computer", "laboratory", "physics", "class", "library", "book", "answer", "globe", "word", "timer", "food").any { it in c } -> "Academics"
        listOf("above", "air", "drone", "compound", "flag", "dining hall").any { it in c } -> "Campus"
        else -> "School life"
    }
    BuiltInPhoto(n, caption, album)
}

fun FlowContent.galleryPage(uploaded: List<GalleryPhoto>, album: String?) {
    pageHeader("Gallery", "Life on the Hill in pictures", "Classes, sports, clubs, chapel and campus.", "/static/site/campus/aerial.jpg")
    val all = uploaded.map { Triple(it.thumb, it.image, it.caption) to it.album } +
        BUILT_IN_GALLERY.map { Triple("/static/site/gallery/s-${it.file}-thumb.jpg", "/static/site/gallery/s-${it.file}.jpg", it.caption) to it.album }
    val albums = all.map { it.second }.distinct()
    section("section container") {
        div("filter-row") {
            a("/gallery", classes = if (album == null) "chip-link active" else "chip-link") { +"All photos" }
            albums.forEach { al -> a("/gallery?album=" + java.net.URLEncoder.encode(al, "UTF-8"), classes = if (album == al) "chip-link active" else "chip-link") { +al } }
        }
        div("gallery-grid mt") {
            all.filter { album == null || it.second == album }.forEach { (photo, _) ->
                val (thumb, full, caption) = photo
                a(full, classes = "gallery-item") {
                    attributes["data-lightbox"] = "gallery"
                    attributes["data-caption"] = caption
                    img(src = thumb, alt = caption) { attributes["loading"] = "lazy" }
                    span("gallery-cap") { +caption }
                }
            }
        }
    }
}

// ============================================================================
// DOWNLOADS
// ============================================================================
fun FlowContent.downloadsPage(docs: List<DownloadDoc>) {
    pageHeader("Downloads", "Forms & documents", "Admission requirements, fees structures, the school calendar and other forms.", "/static/site/academics/library-wide.jpg")
    section("section container narrow-page") {
        if (docs.isEmpty()) {
            div("card center") {
                p("strong-text") { +"Documents will be published here." }
                p("muted small mt-xs") { +"For admission requirements and fees, please call the school on ${School.PHONE} or see the Admissions page." }
                a("/admissions", classes = "btn btn-navy mt-sm") { +"Admissions guide" }
            }
        }
        docs.groupBy { it.category }.forEach { (cat, list) ->
            h2("h3 mt") { +cat }
            div("doc-list") {
                list.forEach { d ->
                    a(d.url, classes = "doc") {
                        span("doc-icon") { icon(Icon.download) }
                        div {
                            p("strong-text") { +d.title }
                            p("muted small") {
                                +listOfNotNull(
                                    d.description.takeIf { it.isNotBlank() },
                                    d.fileName.substringAfterLast('.', "").uppercase().takeIf { it.isNotBlank() },
                                    if (d.sizeBytes > 0) (if (d.sizeBytes > 1024 * 1024) "${d.sizeBytes / (1024 * 1024)} MB" else "${(d.sizeBytes / 1024).coerceAtLeast(1)} KB") else null,
                                    longDate(d.createdAt.take(10)),
                                ).joinToString(" • ")
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// CONTACT (with message form)
// ============================================================================
data class ContactFormState(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val subject: String = "",
    val message: String = "",
    val error: String? = null,
    val sent: Boolean = false,
)

fun FlowContent.contactPage(state: ContactFormState) {
    pageHeader("Contact", "Visit or write to us", School.DIRECTIONS)
    section("section container grid-2") {
        div {
            div("grid-2") {
                listOf(
                    Triple("Telephone", School.PHONE, "tel:${School.PHONE_E164}"),
                    Triple("Email", School.EMAIL, "mailto:${School.EMAIL}"),
                    Triple("Postal address", School.POSTAL, null),
                    Triple("Location", "${School.CAMPUS}, ${School.TOWN}", "https://www.google.com/maps?q=Bweranyangi+Girls+Secondary+School,+Bushenyi"),
                ).forEach { (t, d, href) ->
                    if (href != null) a(href, classes = "contact-card") { p("label") { +t }; p("strong-text") { +d } }
                    else div("contact-card") { p("label") { +t }; p("strong-text") { +d } }
                }
            }
            div("map mt-sm") {
                iframe {
                    attributes["title"] = "Map of ${School.SHORT_NAME}, Bushenyi"
                    attributes["loading"] = "lazy"
                    src = "https://www.google.com/maps?q=Bweranyangi+Girls+Secondary+School,+Bushenyi&output=embed"
                }
            }
        }
        div("card") {
            h2("h3") { +"Send us a message" }
            p("muted small") { +"The school office will reply by phone or email. For admissions, please include the learner's name and class." }
            if (state.sent) {
                div("alert alert-success mt-sm") { +"Thank you - your message has been sent. The school office will get back to you." }
            } else {
                state.error?.let { div("alert alert-error mt-sm") { +it } }
                form(action = "/contact", method = FormMethod.post, classes = "contact-form") {
                    contactField("Your name", "name", state.name, required = true)
                    div("fields") {
                        contactField("Phone", "phone", state.phone, type = InputType.tel, placeholder = "07…")
                        contactField("Email", "email", state.email, type = InputType.email)
                    }
                    contactField("Subject", "subject", state.subject)
                    label("field") {
                        span("field-label") { +"Message"; span("req") { +" *" } }
                        textArea(classes = "input") {
                            name = "message"
                            rows = "6"
                            attributes["required"] = ""
                            attributes["maxlength"] = "4000"
                            +state.message
                        }
                    }
                    // Spam trap: real visitors never see or fill this
                    input(type = InputType.text, name = "website", classes = "hp") { attributes["tabindex"] = "-1"; attributes["autocomplete"] = "off" }
                    button(type = ButtonType.submit, classes = "btn btn-navy") { +"Send message" }
                }
            }
        }
    }
}

private fun FlowContent.contactField(labelText: String, field: String, value: String, required: Boolean = false, type: InputType = InputType.text, placeholder: String = "") {
    label("field") {
        span("field-label") { +labelText; if (required) span("req") { +" *" } }
        input(type = type, name = field, classes = "input") {
            this.value = value
            if (placeholder.isNotBlank()) this.placeholder = placeholder
            if (required) attributes["required"] = ""
        }
    }
}
