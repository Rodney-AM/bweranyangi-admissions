package ug.bweranyangi.shared.website

import kotlinx.serialization.Serializable

/**
 * Content the school updates itself on the public website (from the portal, Admin accounts):
 * news, events, gallery photos, downloads, contact-form messages and a few site settings.
 */

@Serializable
enum class NewsCategory(val label: String) {
    General("School news"),
    Academics("Academics"),
    Chaplaincy("Chaplaincy"),
    Sports("Sports"),
    Clubs("Clubs & societies"),
    Admissions("Admissions"),
    OldGirls("Old Girls"),
    Notices("Notices"),
}

@Serializable
data class NewsPost(
    val id: String = "",
    val slug: String = "",
    val title: String,
    /** YYYY-MM-DD */
    val date: String,
    val category: NewsCategory = NewsCategory.General,
    /** One or two sentences for cards and search results */
    val summary: String = "",
    /** Paragraphs separated by blank lines */
    val body: String,
    /** /static/... path for built-in photos, or set by the server when a photo is uploaded */
    val image: String? = null,
    val imageCaption: String = "",
    val published: Boolean = true,
    val authorName: String = "",
    val createdAt: String = "",
)

/** Kinds of calendar entries (admissions dates are entered here too) */
@Serializable
enum class EventCategory(val label: String) {
    Admissions("Admissions"),
    TermDates("Term dates"),
    Visiting("Visiting day"),
    Exams("Examinations"),
    Meetings("Meetings"),
    Chapel("Chapel"),
    Sports("Sports & clubs"),
    General("School event"),
}

@Serializable
data class SchoolEvent(
    val id: String = "",
    val title: String,
    /** YYYY-MM-DD */
    val date: String,
    val endDate: String? = null,
    /** Free text, e.g. "10:00 am" */
    val time: String = "",
    val venue: String = "",
    val description: String = "",
    val category: EventCategory = EventCategory.General,
    val createdAt: String = "",
)

@Serializable
data class GalleryPhoto(
    val id: String = "",
    val album: String = "School life",
    val caption: String = "",
    /** Full-size image URL */
    val image: String = "",
    /** Small preview URL */
    val thumb: String = "",
    val createdAt: String = "",
)

@Serializable
data class DownloadDoc(
    val id: String = "",
    val title: String,
    /** e.g. Admissions, Fees, Calendar, Forms */
    val category: String = "General",
    val description: String = "",
    val fileName: String = "",
    val url: String = "",
    val sizeBytes: Long = 0,
    val createdAt: String = "",
)

@Serializable
data class ContactMessage(
    val id: String = "",
    val name: String,
    val phone: String = "",
    val email: String = "",
    val subject: String = "",
    val message: String,
    val createdAt: String = "",
    val handled: Boolean = false,
)

@Serializable
data class SiteSettings(
    /** Short notice shown in a bar at the top of every page (empty = hidden) */
    val announcement: String = "",
    val announcementLink: String = "",
    /** Welcome message on the home page */
    val welcomeTitle: String = "Welcome to Bweranyangi",
    val welcomeMessage: String = "",
    val welcomeBy: String = "",
    val facebook: String = "",
    val youtube: String = "",
    val xTwitter: String = "",
    val instagram: String = "",
    /** School WhatsApp number (e.g. 256772000000). Blank = no WhatsApp link or chat button anywhere */
    val whatsapp: String = "",
    /** Text the parent's WhatsApp message starts with */
    val whatsappGreeting: String = "Hello, I would like to ask about admissions at Bweranyangi Girls' S.S.",
    /** Home page slideshow: photo addresses chosen from the gallery, in order (empty = the default slideshow) */
    val homeSlides: List<String> = emptyList(),
    /** Seconds each slideshow photo stays on screen */
    val slideSeconds: Int = 6,
    /** Headteacher's message on the home page */
    val showHeadteacherMessage: Boolean = true,
    /** Her own message; blank = the placeholder [WebsiteRules.draftHeadteacherMessage] until she provides it */
    val headteacherMessage: String = "",
    val headteacherName: String = "",
    val headteacherTitle: String = "Headteacher",
    /** Photo address (from the gallery); blank = her initials on the school colours */
    val headteacherPhoto: String = "",
) {
    /** wa.me link, or null when no number is set */
    val whatsappLink: String? get() = whatsapp.filter { it.isDigit() }.takeIf { it.length >= 9 }?.let { "https://wa.me/$it" }
}

/** A gallery photo that can be put in the home page slideshow */
@Serializable
data class PhotoChoice(val image: String, val thumb: String, val caption: String, val album: String)

@Serializable
data class WebsiteOverview(
    val news: List<NewsPost>,
    val events: List<SchoolEvent>,
    val gallery: List<GalleryPhoto>,
    val downloads: List<DownloadDoc>,
    val messages: List<ContactMessage>,
    val settings: SiteSettings,
)

object WebsiteRules {
    const val MAX_PHOTO_MB = 8

    /**
     * PLACEHOLDER shown until the Headteacher provides her own message (website admin -> Home page & links).
     * Written in general terms only - no figures or claims - so it is safe to show in the meantime.
     */
    val draftHeadteacherMessage = listOf(
        "Welcome to Bweranyangi Girls' Secondary School, and thank you for your interest in our school.",
        "For more than a century, girls have been educated on this hill, guided by our motto, “Sow To Reap”. " +
            "We believe that what a girl sows today in faith, hard work and discipline, she will reap in the years to come - " +
            "in her studies, in her character and in her service to others.",
        "Our students learn in a caring Christian community founded by the Church of Uganda through the Diocese of West Ankole. " +
            "Alongside a strong programme in the sciences and the arts at O' Level and A' Level, we nurture every girl's talents " +
            "through sports, clubs, music and leadership, and we take seriously our duty to care for her well-being as a boarder.",
        "To parents and guardians: thank you for entrusting your daughters to us. We look forward to working with you as partners in their growth.",
        "To every girl thinking of joining us: you are welcome. Come, sow, and reap.",
        "God bless you.",
    ).joinToString("\n\n")

    /** Home page slideshow used until the school chooses its own photos */
    val defaultHomeSlides = listOf(
        "/static/site/campus/aerial.jpg",
        "/static/site/gallery/s-c27-choir.jpg",
        "/static/site/gallery/s-c27-prefects.jpg",
        "/static/site/life/celebration.jpg",
        "/static/site/gallery/s-c27-council.jpg",
        "/static/site/academics/class.jpg",
        "/static/site/gallery/s-c27-kasese-alevel.jpg",
        "/static/site/life/music-dance-drama.jpg",
        "/static/site/gallery/s-c27-kasese-olevel.jpg",
        "/static/site/academics/lab.jpg",
    )
    const val MAX_DOWNLOAD_MB = 20
    val albums = listOf("School life", "Academics", "Sports", "Clubs", "Chaplaincy", "Events", "Campus", "Old Girls")
    val downloadCategories = listOf("Admissions", "Fees", "Calendar", "Forms", "Newsletters", "General")
    const val PHOTO_TYPES = ".jpg,.jpeg,.png"
    const val DOCUMENT_TYPES = ".pdf,.doc,.docx,.xls,.xlsx,.jpg,.jpeg,.png"

    /** URL-friendly id from a title: "Prize Day 2026!" → "prize-day-2026" */
    fun slugify(title: String): String =
        title.lowercase().map { if (it.isLetterOrDigit()) it else '-' }.joinToString("")
            .replace(Regex("-+"), "-").trim('-').take(70).ifBlank { "post" }
}
