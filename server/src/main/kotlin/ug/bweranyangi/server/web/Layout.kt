package ug.bweranyangi.server.web

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.html.respondHtml
import io.ktor.server.request.uri
import kotlinx.html.FlowContent
import kotlinx.html.HTMLTag
import kotlinx.html.a
import kotlinx.html.body
import kotlinx.html.br
import kotlinx.html.details
import kotlinx.html.div
import kotlinx.html.footer
import kotlinx.html.h1
import kotlinx.html.head
import kotlinx.html.header
import kotlinx.html.img
import kotlinx.html.li
import kotlinx.html.link
import kotlinx.html.main
import kotlinx.html.meta
import kotlinx.html.nav
import kotlinx.html.p
import kotlinx.html.script
import kotlinx.html.section
import kotlinx.html.span
import kotlinx.html.summary
import kotlinx.html.title
import kotlinx.html.ul
import kotlinx.html.unsafe
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.website.SiteSettings

/** Main menu. Items with children open as dropdowns on desktop and as groups on phones. */
private class NavItem(val href: String, val label: String, val children: List<Pair<String, String>> = emptyList())

private val NAV = listOf(
    NavItem(
        "/about", "About",
        listOf(
            "/about" to "Our story",
            "/about#leadership" to "Headteachers",
            "/about#foundation" to "Foundation body",
            "/about#chaplaincy" to "Chaplaincy",
            "/about#staff" to "Our staff",
            "/old-girls" to "Old Girls (Egrets)",
        ),
    ),
    NavItem(
        "/academics", "Academics",
        listOf(
            "/academics#o-level" to "O' Level (S.1-S.4)",
            "/academics#a-level" to "A' Level (S.5-S.6)",
            "/academics#results" to "Results",
            "/academics#library" to "Library & resource centre",
        ),
    ),
    NavItem(
        "/admissions", "Admissions",
        listOf(
            "/admissions" to "Admission guide",
            PORTAL_APPLY to "Apply online",
            PORTAL_TRACK to "Track an application",
            "/downloads" to "Forms & downloads",
            "/faq" to "Questions & answers",
        ),
    ),
    NavItem(
        "/student-life", "Student Life",
        listOf(
            "/student-life#sports" to "Sports",
            "/student-life#clubs" to "Clubs & societies",
            "/student-life#farm" to "School farm",
            "/student-life#boarding" to "Boarding & welfare",
        ),
    ),
    NavItem("/news", "News", listOf("/news" to "Latest news", "/events" to "Events calendar", "/gallery" to "Photo gallery")),
    NavItem("/contact", "Contact"),
)

/** Gives page templates access to the school's editable settings and news */
object SiteContent {
    var settings: () -> SiteSettings = { SiteSettings() }
}

/** Small inline icons (Lucide, ISC licence) so pages need no icon font. */
object Icon {
    private fun svg(path: String, size: Int = 16) =
        """<svg xmlns="http://www.w3.org/2000/svg" width="$size" height="$size" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">$path</svg>"""

    val phone = svg("""<path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.57 2.81.7A2 2 0 0 1 22 16.92z"/>""", 14)
    val mail = svg("""<rect width="20" height="16" x="2" y="4" rx="2"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/>""", 14)
    val pin = svg("""<path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z"/><circle cx="12" cy="10" r="3"/>""", 14)
    val arrow = svg("""<path d="M5 12h14"/><path d="m12 5 7 7-7 7"/>""")
    val check = svg("""<circle cx="12" cy="12" r="10"/><path d="m9 12 2 2 4-4"/>""")
    val menu = svg("""<line x1="4" x2="20" y1="12" y2="12"/><line x1="4" x2="20" y1="6" y2="6"/><line x1="4" x2="20" y1="18" y2="18"/>""")
    val lock = svg("""<rect width="18" height="11" x="3" y="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>""", 12)
    val flask = svg("""<path d="M10 2v7.31"/><path d="M14 9.3V1.99"/><path d="M8.5 2h7"/><path d="M14 9.3a6.5 6.5 0 1 1-4 0"/>""", 20)
    val book = svg("""<path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z"/><path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z"/>""", 20)
    val church = svg("""<path d="m18 7 4 2v11a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9l4-2"/><path d="M14 22v-4a2 2 0 0 0-4 0v4"/><path d="M18 22V5l-6-3-6 3v17"/><path d="M12 7v5"/><path d="M10 9h4"/>""", 20)
    val trophy = svg("""<path d="M6 9H4.5a2.5 2.5 0 0 1 0-5H6"/><path d="M18 9h1.5a2.5 2.5 0 0 0 0-5H18"/><path d="M4 22h16"/><path d="M18 2H6v7a6 6 0 0 0 12 0V2Z"/>""", 20)
    val sprout = svg("""<path d="M7 20h10"/><path d="M10 20c5.5-2.5.8-6.4 3-10"/><path d="M9.5 9.4c1.1.8 1.8 2.2 2.3 3.7-2 .4-3.5.4-4.8-.3-1.2-.6-2.3-1.9-3-4.2 2.8-.5 4.4 0 5.5.8z"/><path d="M14.1 6a7 7 0 0 0-1.1 4c1.9-.1 3.3-.6 4.3-1.4 1-1 1.6-2.3 1.7-4.6-2.7.1-4 1-4.9 2z"/>""", 20)
    val heart = svg("""<path d="M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"/>""", 20)
    val chevron = svg("""<path d="m6 9 6 6 6-6"/>""", 14)
    val calendar = svg("""<rect width="18" height="18" x="3" y="4" rx="2"/><path d="M16 2v4"/><path d="M8 2v4"/><path d="M3 10h18"/>""", 18)
    val download = svg("""<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" x2="12" y1="15" y2="3"/>""", 18)
    val users = svg("""<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>""", 20)
    val megaphone = svg("""<path d="m3 11 18-5v12L3 14v-3z"/><path d="M11.6 16.8a3 3 0 1 1-5.8-1.6"/>""", 16)
    val image = svg("""<rect width="18" height="18" x="3" y="3" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.09-3.09a2 2 0 0 0-2.82 0L6 21"/>""", 20)
    val facebook = svg("""<path d="M18 2h-3a5 5 0 0 0-5 5v3H7v4h3v8h4v-8h3l1-4h-4V7a1 1 0 0 1 1-1h3z"/>""", 16)
    val youtube = svg("""<path d="M2.5 17a24.12 24.12 0 0 1 0-10 2 2 0 0 1 1.4-1.4 49.56 49.56 0 0 1 16.2 0A2 2 0 0 1 21.5 7a24.12 24.12 0 0 1 0 10 2 2 0 0 1-1.4 1.4 49.55 49.55 0 0 1-16.2 0A2 2 0 0 1 2.5 17"/><path d="m10 15 5-3-5-3z"/>""", 16)
    val instagram = svg("""<rect width="20" height="20" x="2" y="2" rx="5" ry="5"/><path d="M16 11.37A4 4 0 1 1 12.63 8 4 4 0 0 1 16 11.37z"/><line x1="17.5" x2="17.51" y1="6.5" y2="6.5"/>""", 16)
    val x = svg("""<path d="M4 4l16 16"/><path d="M20 4 4 20"/>""", 16)
    val whatsapp = svg("""<path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/>""", 16)
    val laptop = svg("""<path d="M20 16V7a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v9m16 0H4m16 0 1.28 2.55a1 1 0 0 1-.9 1.45H3.62a1 1 0 0 1-.9-1.45L4 16"/>""", 22)
}

fun HTMLTag.icon(svg: String) = unsafe { +svg }

/** The Compose Multiplatform web portal (applications, tracking, staff) */
const val PORTAL = "/portal/"
const val PORTAL_APPLY = "/portal/#/apply"
const val PORTAL_TRACK = "/portal/#/track"
/** Staff sign-in for the admissions dashboard (not linked from the public pages) */
const val PORTAL_STAFF = "/portal/#/admissions"
fun portalApply(slug: String) = "/portal/#/apply/$slug"

suspend fun ApplicationCall.respondPage(
    pageTitle: String?,
    status: HttpStatusCode = HttpStatusCode.OK,
    description: String = "${School.NAME}, Bushenyi - a Church of Uganda girls' boarding school founded in ${School.FOUNDED}, offering O' Level and A' Level. News, admissions, academics and student life.",
    image: String = "/static/site/campus/aerial.jpg",
    content: FlowContent.() -> Unit,
) {
    val settings = runCatching { SiteContent.settings() }.getOrDefault(SiteSettings())
    val fullTitle = if (pageTitle == null) "${School.SHORT_NAME} - ${School.MOTTO} | Bushenyi, Uganda" else "$pageTitle | ${School.SHORT_NAME}"
    val path = request.local.uri.substringBefore('?')
    respondHtml(status) {
        attributes["lang"] = "en"
        head {
            meta(charset = "utf-8")
            meta(name = "viewport", content = "width=device-width, initial-scale=1")
            meta(name = "description", content = description)
            meta(name = "theme-color", content = "#282162")
            title(fullTitle)
            // Link previews on WhatsApp, Facebook and X
            meta(content = fullTitle) { attributes["property"] = "og:title" }
            meta(content = description) { attributes["property"] = "og:description" }
            meta(content = "website") { attributes["property"] = "og:type" }
            meta(content = image) { attributes["property"] = "og:image" }
            meta(content = School.NAME) { attributes["property"] = "og:site_name" }
            meta(name = "twitter:card", content = "summary_large_image")
            link(rel = "icon", href = "/static/brand/icon-192.png")
            link(rel = "apple-touch-icon", href = "/static/brand/icon-192.png")
            link(rel = "preconnect", href = "https://fonts.googleapis.com")
            link(rel = "stylesheet", href = "https://fonts.googleapis.com/css2?family=Inter:wght@400..800&family=Playfair+Display:wght@600..800&display=swap")
            link(rel = "stylesheet", href = "/static/site.css")
            script(type = "application/ld+json") {
                unsafe {
                    +"""{"@context":"https://schema.org","@type":"School","name":"${School.NAME}","foundingDate":"${School.FOUNDED}","telephone":"${School.PHONE_E164}","email":"${School.EMAIL}","address":{"@type":"PostalAddress","streetAddress":"${School.CAMPUS}","addressLocality":"${School.TOWN}","addressCountry":"UG"}}"""
                }
            }
        }
        body {
            a("#main", classes = "skip-link") { +"Skip to content" }
            if (settings.announcement.isNotBlank()) {
                div("announce") {
                    div("container announce-inner") {
                        icon(Icon.megaphone)
                        span { +settings.announcement }
                        if (settings.announcementLink.isNotBlank()) a(settings.announcementLink) { +"Read more →" }
                    }
                }
            }
            // Utility bar
            div("utility") {
                div("container utility-inner") {
                    div("utility-left") {
                        a("tel:${School.PHONE_E164}") { icon(Icon.phone); +School.PHONE }
                        a("mailto:${School.EMAIL}", classes = "hide-sm") { icon(Icon.mail); +School.EMAIL }
                        span("hide-md") { icon(Icon.pin); +School.POSTAL }
                    }
                    div("utility-right") {
                        a(PORTAL_APPLY) { +"Apply online" }
                        a(PORTAL_TRACK) { +"Track application" }
                    }
                }
            }

            header("site-header") {
                div("container header-inner") {
                    a("/", classes = "brand") {
                        img(src = "/static/brand/badge.png", alt = "${School.SHORT_NAME} badge", classes = "brand-badge")
                        div {
                            p("brand-name") { +School.SHORT_NAME }
                            p("brand-motto") { +"${School.MOTTO} • Est. ${School.FOUNDED}" }
                        }
                    }
                    nav("main-nav") {
                        attributes["aria-label"] = "Main"
                        NAV.forEach { item ->
                            val active = path.startsWith(item.href) ||
                                (item.href == "/news" && (path.startsWith("/events") || path.startsWith("/gallery"))) ||
                                (item.href == "/about" && path.startsWith("/old-girls")) ||
                                (item.href == "/admissions" && (path.startsWith("/downloads") || path.startsWith("/faq")))
                            if (item.children.isEmpty()) {
                                a(item.href, classes = if (active) "nav-link active" else "nav-link") { +item.label }
                            } else {
                                div("nav-drop") {
                                    a(item.href, classes = if (active) "nav-link active" else "nav-link") { +item.label; icon(Icon.chevron) }
                                    div("nav-menu") { item.children.forEach { (h, l) -> a(h) { +l } } }
                                }
                            }
                        }
                        a(PORTAL_APPLY, classes = "btn btn-crimson") { +"Apply" }
                    }
                    details("mobile-nav") {
                        summary { icon(Icon.menu); +"Menu" }
                        div("mobile-nav-panel") {
                            a("/", classes = "mobile-top") { +"Home" }
                            NAV.forEach { item ->
                                if (item.children.isEmpty()) {
                                    a(item.href, classes = "mobile-top") { +item.label }
                                } else {
                                    details("mobile-group") {
                                        summary("mobile-top") { +item.label; icon(Icon.chevron) }
                                        item.children.forEach { (h, l) -> a(h, classes = "mobile-sub") { +l } }
                                    }
                                }
                            }
                            a(PORTAL_APPLY, classes = "btn btn-crimson") { +"Apply online" }
                        }
                    }
                }
            }

            main {
                attributes["id"] = "main"
                content()
            }

            footer("site-footer") {
                div("footer-stripe") {}
                div("container footer-grid") {
                    div("footer-about") {
                        div("brand") {
                            img(src = "/static/brand/badge.png", alt = "", classes = "brand-badge")
                            div {
                                p("footer-name") { +School.NAME }
                                p("footer-motto") { +School.MOTTO }
                            }
                        }
                        p { +"Educating the girl child since ${School.FOUNDED}. A Church of Uganda founded girls' boarding school on Bweranyangi Hill, Bushenyi." }
                        socialLinks(settings, "footer-social")
                    }
                    div("footer-links") {
                        p("footer-title") { +"The school" }
                        ul {
                            li { a("/about") { +"Our story" } }
                            li { a("/about#leadership") { +"Headteachers" } }
                            li { a("/academics") { +"Academics" } }
                            li { a("/student-life") { +"Student life" } }
                            li { a("/old-girls") { +"Old Girls (Egrets)" } }
                        }
                    }
                    div("footer-links") {
                        p("footer-title") { +"Parents & students" }
                        ul {
                            li { a("/admissions") { +"Admissions ${Admissions.INTAKE_YEAR}" } }
                            li { a(PORTAL_APPLY) { +"Apply online" } }
                            li { a("/downloads") { +"Forms & downloads" } }
                            li { a("/news") { +"News & events" } }
                            li { a(PORTAL_TRACK) { +"Track an application" } }
                            li { a("/faq") { +"Questions & answers" } }
                        }
                    }
                    div("footer-contact") {
                        p("footer-title") { +"Contact us" }
                        ul("footer-contact-list") {
                            li { a("tel:${School.PHONE_E164}") { icon(Icon.phone); span { +School.PHONE } } }
                            li { a("mailto:${School.EMAIL}") { icon(Icon.mail); span { +School.EMAIL } } }
                            li { span("footer-row") { icon(Icon.pin); span { +"${School.POSTAL}" ; br(); +"${School.CAMPUS}, ${School.DISTRICT}" } } }
                        }
                        a("/contact", classes = "btn btn-gold footer-btn") { +"Send us a message" }
                    }
                }
                div("footer-bottom") {
                    div("container footer-bottom-inner") {
                        p { +"© ${java.time.Year.now().value} ${School.NAME}. All rights reserved." }
                        p { +"Foundation body: ${School.FOUNDATION_BODY}" }
                    }
                }
            }
            // WhatsApp chat button - appears only once the school has entered its WhatsApp number
            settings.whatsappLink?.let { link ->
                a(link + "?text=" + java.net.URLEncoder.encode(settings.whatsappGreeting, "UTF-8").replace("+", "%20"), classes = "wa-float") {
                    attributes["target"] = "_blank"
                    attributes["rel"] = "noopener"
                    attributes["aria-label"] = "Chat with the school on WhatsApp"
                    unsafe { +"""<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 2a10 10 0 0 0-8.6 15.1L2 22l5-1.3A10 10 0 1 0 12 2Zm0 18.2a8.2 8.2 0 0 1-4.2-1.2l-.3-.2-3 .8.8-2.9-.2-.3A8.2 8.2 0 1 1 12 20.2Zm4.5-6.1c-.2-.1-1.5-.7-1.7-.8-.2-.1-.4-.1-.6.1l-.8 1c-.1.2-.3.2-.5.1a6.7 6.7 0 0 1-3.3-2.9c-.2-.4.2-.4.7-1.3.1-.2 0-.3 0-.4l-.8-1.8c-.2-.5-.4-.4-.6-.4h-.5a1 1 0 0 0-.7.3 3 3 0 0 0-.9 2.2 5.2 5.2 0 0 0 1.1 2.8 11.9 11.9 0 0 0 4.6 4c1.7.7 2.4.8 3.2.7a2.8 2.8 0 0 0 1.8-1.3 2.3 2.3 0 0 0 .2-1.3c-.1-.1-.3-.2-.5-.3Z"/></svg>""" }
                    span { +"Chat with us" }
                }
            }
            script(src = "/static/site.js") { attributes["defer"] = "" }
        }
    }
}

/** Facebook / YouTube / X / Instagram / WhatsApp buttons - only those the school has filled in */
fun FlowContent.socialLinks(settings: SiteSettings, cls: String) {
    val links = listOf(
        Triple(settings.facebook.ifBlank { School.facebook.orEmpty() }, "Facebook", Icon.facebook),
        Triple(settings.youtube.ifBlank { School.youtube.orEmpty() }, "YouTube", Icon.youtube),
        Triple(settings.xTwitter.ifBlank { School.xTwitter.orEmpty() }, "X (Twitter)", Icon.x),
        Triple(settings.instagram.ifBlank { School.instagram.orEmpty() }, "Instagram", Icon.instagram),
        Triple(settings.whatsapp.filter { it.isDigit() }.takeIf { it.length >= 9 }?.let { "https://wa.me/$it" }.orEmpty(), "WhatsApp", Icon.whatsapp),
    ).filter { it.first.isNotBlank() }
    if (links.isEmpty()) return
    div(cls) {
        links.forEach { (href, label, ic) ->
            a(href) {
                attributes["aria-label"] = label
                attributes["rel"] = "noopener"
                attributes["target"] = "_blank"
                icon(ic)
            }
        }
    }
}

/** Dark hero band used at the top of inner pages */
fun FlowContent.pageHeader(eyebrow: String, title: String, intro: String? = null, image: String = "/static/site/campus/aerial.jpg") {
    section("page-header") {
        attributes["style"] = "background-image: linear-gradient(90deg, rgba(23,18,61,.95), rgba(40,33,98,.88) 55%, rgba(93,21,39,.72)), url('$image')"
        div("container") {
            p("eyebrow eyebrow-gold") { +eyebrow }
            h1 { +title }
            intro?.let { p("lead") { +it } }
        }
    }
}

fun FlowContent.checkList(items: List<String>) {
    ul("check-list") {
        items.forEach { li { icon(Icon.check); span { +it } } }
    }
}
