package ug.bweranyangi.server.web

import kotlinx.html.FlowContent
import kotlinx.html.a
import kotlinx.html.article
import kotlinx.html.blockQuote
import kotlinx.html.details
import kotlinx.html.div
import kotlinx.html.figcaption
import kotlinx.html.figure
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.h3
import kotlinx.html.img
import kotlinx.html.li
import kotlinx.html.ol
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.summary
import kotlinx.html.ul
import ug.bweranyangi.shared.model.UaceSection
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.website.NewsPost
import ug.bweranyangi.shared.website.SchoolEvent
import ug.bweranyangi.shared.website.SiteSettings

private data class ClassCard(val code: String, val level: String, val note: String, val main: Boolean = false)

private val CLASSES = listOf(
    ClassCard("S.1", "O' Level", "Main intake after PLE", true),
    ClassCard("S.2", "O' Level", "Transfers when vacancies arise"),
    ClassCard("S.3", "O' Level", "Transfers when vacancies arise"),
    ClassCard("S.4", "O' Level", "UCE candidate class - limited"),
    ClassCard("S.5", "A' Level", "Main intake after UCE", true),
    ClassCard("S.6", "A' Level", "UACE candidate class - limited"),
)

/** The parents' two-page guide to applying online (made from the form's own screens) */
const val HOW_TO_APPLY_GUIDE = "/static/site/guides/how-to-apply.pdf"

internal fun slug(code: String) = code.replace(".", "").lowercase()

internal fun cutOffLabel(value: Int?, exam: String) =
    if (value == null) "Cut-off announced after $exam results" else "$exam aggregate $value and better"

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/** "2026-11-15" → "15 November 2026" */
fun longDate(iso: String?): String {
    if (iso == null || iso.length < 10) return iso.orEmpty()
    val m = iso.substring(5, 7).toIntOrNull() ?: return iso
    val d = iso.substring(8, 10).toIntOrNull() ?: return iso
    return "$d ${MONTHS.getOrElse(m - 1) { "" }} ${iso.substring(0, 4)}"
}

fun shortMonth(iso: String) = MONTHS.getOrElse((iso.substring(5, 7).toIntOrNull() ?: 1) - 1) { "" }.take(3).uppercase()
fun dayOf(iso: String) = iso.substring(8, 10).trimStart('0')

/** UACE 2023 high achievers (published on the old school website) */
private data class Achiever(val name: String, val points: Int, val combination: String, val photo: String)

private val UACE_2023 = listOf(
    Achiever("Nahurira Ruth", 20, "PCM/ICT", "nahurira-ruth"),
    Achiever("Atukunda Shibah", 20, "HLD/ICT", "atukunda-shibah"),
    Achiever("Atwijukire Desire", 20, "HLD", "atwijukire-desire"),
    Achiever("Arinanye Patricia", 19, "BCM", "arinanye-patricia"),
    Achiever("Tumwebaze Vialence", 19, "HEntK", "tumwebaze-vialence"),
    Achiever("Akampurira Patience", 19, "HEntD", "akampurira-patience"),
    Achiever("Kushaba Adrona", 19, "HEntD", "kushaba-adrona"),
    Achiever("Tumweheire Desire", 19, "PEM/ICT", "tumweheire-desire"),
    Achiever("Abaine Shivan", 19, "MEE", "abaine-shivan"),
)

// ============================================================================
// Shared bits
// ============================================================================

fun FlowContent.newsCard(n: NewsPost) {
    a("/news/${n.slug}", classes = "news-card") {
        if (n.image != null) img(src = n.image!!, alt = n.imageCaption.ifBlank { n.title }, classes = "news-img") { attributes["loading"] = "lazy" }
        else div("news-img news-img-blank") { img(src = "/static/brand/badge.png", alt = "") }
        div("news-body") {
            div("news-meta") { span("tag") { +n.category.label }; span { +longDate(n.date) } }
            h3 { +n.title }
            p("muted small") { +n.summary }
        }
    }
}

fun FlowContent.eventRow(e: SchoolEvent) {
    div("event-row") {
        div("event-date") {
            span("event-month") { +shortMonth(e.date) }
            span("event-day") { +dayOf(e.date) }
        }
        div {
            if (e.category != ug.bweranyangi.shared.website.EventCategory.General) {
                span("event-tag event-tag-${e.category.name.lowercase()}") { +e.category.label }
            }
            p("event-title") { +e.title }
            p("muted small") {
                +listOfNotNull(
                    e.endDate?.takeIf { it != e.date }?.let { "${longDate(e.date)} - ${longDate(it)}" } ?: longDate(e.date),
                    e.time.takeIf { it.isNotBlank() },
                    e.venue.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
            }
            if (e.description.isNotBlank()) p("small mt-xs") { +e.description }
        }
    }
}

private fun FlowContent.photoCard(src: String, alt: String, caption: String? = null, cls: String = "photo") {
    figure("photo-figure") {
        img(src = src, alt = alt, classes = cls) { attributes["loading"] = "lazy" }
        caption?.let { figcaption { +it } }
    }
}

// ============================================================================
// HOME
// ============================================================================
fun FlowContent.homePage(news: List<NewsPost>, events: List<SchoolEvent>, settings: SiteSettings) {
    val years = java.time.Year.now().value - School.FOUNDED

    // The school's own choice, or the default slideshow until it chooses
    val slides = settings.homeSlides.ifEmpty { ug.bweranyangi.shared.website.WebsiteRules.defaultHomeSlides }
    section(if (slides.isEmpty()) "hero" else "hero hero-slideshow") {
        if (slides.isEmpty()) {
            attributes["style"] = "background-image: linear-gradient(90deg, rgba(23,18,61,.95), rgba(40,33,98,.82) 55%, rgba(93,21,39,.55)), url('/static/site/campus/aerial.jpg')"
        } else {
            // Photo slideshow chosen in the website admin: photos fade into each other with a slow zoom
            attributes["data-seconds"] = settings.slideSeconds.toString()
            div("hero-slides") {
                attributes["aria-hidden"] = "true"
                slides.forEachIndexed { i, src ->
                    div(if (i == 0) "hero-slide active" else "hero-slide") {
                        attributes["style"] = "background-image:url('${src.replace("'", "%27")}')"
                    }
                }
            }
            div("hero-shade") {}
        }
        div("container hero-grid") {
            div {
                p("pill") { span("dot") {}; +"${Admissions.INTAKE_YEAR} admissions • S.1 & S.5 now open" }
                h1("hero-title") { +"Educating the girl child "; span("gold") { +"since ${School.FOUNDED}." } }
                p("lead") {
                    +"Welcome to ${School.NAME} - $years years of faith, discipline and academic excellence on Bweranyangi Hill, Bushenyi."
                }
                div("btn-row") {
                    a(PORTAL_APPLY, classes = "btn btn-gold btn-lg") { +"Apply online"; icon(Icon.arrow) }
                    a("/about", classes = "btn btn-ghost btn-lg") { +"Discover Bweras" }
                }
            }
            div("hero-badge") { img(src = "/static/brand/badge.png", alt = "") }
        }
        div("stats") {
            div("container stats-grid") {
                listOf("1912" to "Founded by CMS", "$years+ yrs" to "Of girl-child education", "S.1 - S.6" to "O' & A' Level", "UNEB" to "UCE & UACE centre")
                    .forEach { (v, l) -> div { p("stat-value") { +v }; p("stat-label") { +l } } }
            }
        }
    }

    // Quick links
    section("quick-strip") {
      div("container quick-links") {
        listOf(
            Triple(Icon.book, "Admissions", "/admissions"),
            Triple(Icon.check, "Track application", PORTAL_TRACK),
            Triple(Icon.calendar, "Events", "/events"),
            Triple(Icon.download, "Downloads", "/downloads"),
            Triple(Icon.image, "Gallery", "/gallery"),
            Triple(Icon.users, "Old Girls", "/old-girls"),
        ).forEach { (ic, label, href) -> a(href, classes = "quick-link") { span("quick-icon") { icon(ic) }; span { +label } } }
      }
    }

    // Welcome
    section("section container grid-2 align-center") {
        div("photo-wrap") {
            img(src = "/static/site/gallery/s-c27-prefects.jpg", alt = "The Students' Prefectorial Body 2026-2027, seated in front of the school hall", classes = "photo") { attributes["loading"] = "lazy" }
            div("photo-tag") { p("photo-tag-year") { +"1912" }; p { +"Mbarara → Bweranyangi Hill" } }
        }
        div {
            p("eyebrow") { +"Welcome" }
            h2("h2") { +settings.welcomeTitle.ifBlank { "Welcome to Bweranyangi" } }
            if (settings.welcomeMessage.isNotBlank()) {
                settings.welcomeMessage.split(Regex("\\n\\s*\\n")).forEach { p("muted mt-sm") { +it.trim() } }
                if (settings.welcomeBy.isNotBlank()) p("signature") { +"- ${settings.welcomeBy}" }
            } else {
                p("muted mt-sm") { +"Bweranyangi began in 1912 when CMS missionary Miss Mabel Baker started teaching a handful of girls in Mbarara. The school moved to Bweranyangi Hill, became a secondary school in 1964 and celebrated its centenary in 2012." }
                p("muted mt-sm") { +"Today it is a modern girls' boarding school founded by the Church of Uganda (Diocese of West Ankole), teaching both science and arts subjects at O' Level and A' Level to girls from every part of the country." }
            }
            div("grid-2 mt-sm") {
                div("mini-card") { p("mini-title") { +"Headteacher" }; p { +School.HEADTEACHER } }
                div("mini-card") { p("mini-title") { +"Motto" }; p { +"“${School.MOTTO}”" } }
            }
            a("/about", classes = "link mt-sm") { +"Read our story →" }
        }
    }

    // Headteacher's message (her own text, or the placeholder until she provides it)
    if (settings.showHeadteacherMessage) headteacherMessage(settings)

    // News + events
    section("band-white") {
        div("section container") {
            div("split-head") {
                div { p("eyebrow") { +"News & events" }; h2("h2") { +"From the Hill" } }
                a("/news", classes = "link") { +"All news →" }
            }
            div("news-events mt") {
                div("grid-2") {
                    news.take(4).forEach { newsCard(it) }
                    if (news.isEmpty()) p("muted") { +"News will appear here soon." }
                }
                div("card events-card") {
                    h3("h3") { icon(Icon.calendar); +" Coming up" }
                    if (events.isEmpty()) p("muted small mt-sm") { +"The calendar for the coming weeks will be published here." }
                    events.take(5).forEach { eventRow(it) }
                    a("/events", classes = "link mt-sm") { +"Full calendar →" }
                }
            }
        }
    }

    // Two main entry points
    section("section container") {
        p("eyebrow") { +"Admissions ${Admissions.INTAKE_YEAR}" }
        h2("h2") { +"Two main entry points" }
        p("muted narrow") { +"Most girls join Bweranyangi in Senior One after PLE or in Senior Five after UCE. Both applications are completed online in a few minutes." }
        div("grid-2 mt") {
            entryCard("S.1", "Senior One", "O' Level • New Lower Secondary Curriculum", "chip-gold", cutOffLabel(Admissions.s1PleCutOff, "PLE"), Admissions.s1Requirements)
            entryCard("S.5", "Senior Five", "A' Level • Sciences & Humanities combinations", "chip-crimson", cutOffLabel(Admissions.s5UceCutOff, "UCE"), Admissions.s5Requirements)
        }
        div("class-grid mt") {
            CLASSES.forEach { c ->
                a(portalApply(slug(c.code)), classes = if (c.main) "class-card class-card-main" else "class-card") {
                    p("class-level") { +c.level }
                    p("class-code") { +c.code }
                    p("class-note") { +c.note }
                }
            }
        }
    }

    // Results
    section("band-gradient") {
        div("section container") {
            div("split-head") {
                div {
                    p("eyebrow eyebrow-gold") { +"Academic excellence" }
                    h2("h2 light") { +"UACE 2023 academic giants" }
                    p("light-muted narrow") { +"Three candidates scored the maximum 20 points and six more scored 19 - in both science and arts combinations." }
                }
                a("/academics#results", classes = "btn btn-gold") { +"See results" }
            }
            div("achievers mt") {
                UACE_2023.take(6).forEach { s ->
                    div("achiever") {
                        img(src = "/static/site/results/${s.photo}.jpg", alt = s.name) { attributes["loading"] = "lazy" }
                        p("achiever-points") { +"${s.points}" ; span { +" pts" } }
                        p("achiever-name") { +s.name }
                        p("achiever-combo") { +s.combination }
                    }
                }
            }
        }
    }

    // Life at Bweras
    section("section container") {
        p("eyebrow") { +"Life at Bweras" }
        h2("h2") { +"Growing the whole girl - mind, faith and character" }
        div("life-tiles mt") {
            listOf(
                Triple("/static/site/academics/lab.jpg", "Science & ICT", "/academics"),
                Triple("/static/site/academics/library-reader.jpg", "Library & resource centre", "/academics#library"),
                Triple("/static/site/life/hockey.jpg", "Sports", "/student-life#sports"),
                Triple("/static/site/life/music-dance-drama.jpg", "Music, dance & drama", "/student-life#clubs"),
                Triple("/static/site/life/farm-cows.jpg", "School farm", "/student-life#farm"),
                Triple("/static/site/campus/hillside.jpg", "Chaplaincy & faith", "/about#chaplaincy"),
            ).forEach { (img, t, href) ->
                a(href, classes = "life-tile") {
                    img(src = img, alt = t) { attributes["loading"] = "lazy" }
                    span { +t }
                }
            }
        }
    }

    // CTA
    section("container cta-wrap") {
        div("cta") {
            div {
                h2 { +"Ready to join the Bweras family?" }
                p { +"Applications for the ${Admissions.INTAKE_YEAR} intake are open for S.1, S.5 and available transfer places." }
            }
            div("btn-row no-mt") {
                a(PORTAL_APPLY, classes = "btn btn-gold btn-lg") { +"Apply online now" }
                a("/contact", classes = "btn btn-ghost btn-lg") { +"Talk to us" }
            }
        }
    }
}

private fun FlowContent.entryCard(code: String, title: String, level: String, chip: String, cut: String, reqs: List<String>) {
    article("entry-card") {
        div("entry-head") {
            div {
                span("class-chip $chip") { +code }
                h3 { +title }
                p("muted small") { +level }
            }
            span("badge-soft") { +cut }
        }
        p("label mt") { +"You will need" }
        checkList(reqs.take(4))
        div("entry-foot") {
            a(portalApply(slug(code)), classes = "btn btn-navy") { +"Start $code application"; icon(Icon.arrow) }
            span("muted small") { +"No application fee" }
        }
    }
}

// ============================================================================
// ABOUT
// ============================================================================
fun FlowContent.aboutPage() {
    pageHeader(
        "About Bweranyangi",
        "More than a century of “${School.MOTTO}”",
        "From a grass-thatched classroom in Mbarara in 1912 to a modern girls' boarding school on Bweranyangi Hill - this is our journey.",
    )
    subNav(listOf("#story" to "Our story", "#leadership" to "Headteachers", "#foundation" to "Foundation body", "#badge" to "Our badge", "#chaplaincy" to "Chaplaincy", "#staff" to "Our staff"))

    section("section container grid-about anchor") {
        attributes["id"] = "story"
        div("prose") {
            h2("h2") { +"Our story" }
            p { +"In 1912 Miss Mabel Baker, a Church Missionary Society missionary, came to Mbarara from Toro to do Mothers' Union work and started teaching a small group of girls. In 1914 the school moved from Kamukuzi to Ruharo, where numbers grew from about eight to thirty. Miss Baker built a grass-roofed building with two rooms and a store, where the girls both studied and slept." }
            p { +"In 1927 Miss Hogbin came to teach and Miss Brewer to train midwives. A Girl Guide company started in 1928, a chapel and a dormitory for 36 girls followed in 1934, and in 1940 the school became the demonstration school of Mbarara Teacher Training College." }
            p { +"In 1952 the boarding school moved to Bweranyangi, where Junior Secondary classes began. The Golden Jubilee was celebrated on 26 May 1962 with some 400 guests, and in 1964 the school was chosen to become a senior secondary school - the 1965-1969 \"pioneers\" included Janet Kataha (now Mrs. Museveni). New buildings funded by IDA grants were opened in 1971." }
            p { +"The school celebrated its centenary in 2012. Today ${School.SHORT_NAME} teaches both science and arts subjects at O' Level (S.1-S.4) and A' Level (S.5-S.6) to girls from all parts of Uganda, and is a UNEB examination centre for UCE and UACE." }
            div("history-photos mt") {
                listOf("origin-1", "origin-2", "origin-3").forEach {
                    img(src = "/static/site/history/$it.jpg", alt = "Historical photograph of the school", classes = "photo") { attributes["loading"] = "lazy" }
                }
            }
            p("muted small mt-xs") { +"Photographs from the school's early years." }
        }
        div("card") {
            h3("h3") { +"Milestones" }
            ol("timeline") {
                School.history.forEach { m -> li { span("timeline-year") { +m.year.toString() }; p { +m.event } } }
            }
        }
    }

    // Headteachers
    section("band-white anchor") {
        attributes["id"] = "leadership"
        div("section container") {
            p("eyebrow") { +"Leadership" }
            h2("h2") { +"Our headteachers" }
            p("muted narrow") { +"Since the school became a secondary school in 1964, these women and men have led Bweranyangi. We honour their service." }
            div("ht-grid mt") {
                School.headteachers.forEach { h ->
                    article(if (h.to == null) "ht-card current" else "ht-card") {
                        val photo = h.photo
                        when {
                            photo != null && h.groupPhoto -> div("ht-photo ht-photo-group") { img(src = photo, alt = "Group photograph labelled ${h.name}") { attributes["loading"] = "lazy" } }
                            photo != null -> div("ht-photo") { img(src = photo, alt = "Portrait of ${h.name}") { attributes["loading"] = "lazy" } }
                            else -> div("ht-photo ht-photo-empty") { span { +h.initials } }
                        }
                        div("ht-body") {
                            if (h.to == null) span("tag") { +"Current headteacher" }
                            p("ht-name") { +h.name }
                            p("ht-years") { +h.years }
                            if (h.groupPhoto) p("muted xsmall") { +"Group photograph" }
                        }
                    }
                }
            }
            div("card mt") {
                h3("h3") { +"Before the secondary era" }
                p("muted small") { +"Leaders named in the school's own history, from its founding in Mbarara." }
                ul("early-list mt-sm") {
                    School.earlyLeaders.forEach { e ->
                        li { span("early-period") { +e.period }; div { p("strong-text") { +e.name }; p("muted small") { +e.note } } }
                    }
                }
            }
            p("muted xsmall mt-sm") { +"Have a photograph of a former headteacher? Please share it with the school office so that every portrait can be shown here." }
        }
    }

    // Foundation body: who founded the school
    section("section container grid-2 align-center anchor") {
        attributes["id"] = "foundation"
        div {
            p("eyebrow") { +"Foundation body" }
            h2("h2") { +"Church of Uganda - Diocese of West Ankole" }
            p("muted mt-sm") { +"The school is founded by the Church of Uganda through the Diocese of West Ankole, whose headquarters and St. Peter's Cathedral stand on Bweranyangi Hill, right beside the school." }
            p("muted mt-sm") { +"The diocese was formed in 1976 when Ankole Diocese was divided, and was inaugurated on 30 January 1977." }
            p("small strong-text mt") { +"Districts the diocese serves" }
            div("district-chips") {
                listOf("Bushenyi", "Buhweju", "Sheema", "Rubirizi", "Mitooma").forEach { span("district-chip") { +it } }
            }
        }
        div("foundation-panel") {
            div("vision-card") {
                p("mini-title") { +"Diocese vision" }
                p("vision-text") { +"“A united, Christ-centred and economically empowered Church.”" }
            }
            div("values-card") {
                p("mini-title") { +"Diocese core values" }
                div("value-tiles") {
                    listOf("Faith", "Love", "Integrity", "Teamwork", "Unity").forEach { span("value-tile") { +it } }
                }
            }
            div("fact-row") {
                div("fact") { p("fact-value") { +"1976" }; p("fact-label") { +"Diocese formed" } }
                div("fact") { p("fact-value") { +"1977" }; p("fact-label") { +"Inaugurated, 30 January" } }
                div("fact") { p("fact-value") { +"5" }; p("fact-label") { +"Districts served" } }
            }
        }
    }

    // Our badge: its own band, the badge in the middle with its symbols around it
    section("band-gradient anchor") {
        attributes["id"] = "badge"
        div("section container") {
            div("center badge-head") {
                p("eyebrow eyebrow-gold") { +"Our badge" }
                h2("h2 light") { +"“${School.MOTTO}”" }
                p("light-muted mt-sm") { +"Every part of the badge tells part of our story. Old girls of Bweranyangi are proudly known as the Egrets." }
            }
            // TODO: add the official meaning of each symbol from the school
            div("badge-layout") {
                div("badge-side") {
                    symbolCard("Cross and egret", "A cross with an egret in flight - the school's Christian foundation, and the Egret that gives old girls their name.")
                    symbolCard("Open book and quills", "An open book with two crossed quills - learning and scholarship.")
                }
                div("badge-centre") {
                    img(src = "/static/brand/badge.png", alt = "${School.SHORT_NAME} badge", classes = "badge-hero")
                }
                div("badge-side") {
                    symbolCard("Maize plants", "Maize plants on either side - growth and harvest, in the spirit of the motto.")
                    symbolCard("Motto scroll", "“${School.MOTTO}” - what we sow in faith and hard work, we reap.")
                }
            }
            div("swatches") {
                listOf("Navy" to "#282162", "Crimson" to "#9d203c", "Gold" to "#fbc63c").forEach { (name, hex) ->
                    div("swatch") {
                        span("swatch-dot") { attributes["style"] = "background:$hex" }
                        span { +name }
                    }
                }
            }
        }
    }

    // Chaplaincy
    section("band-white anchor") {
        attributes["id"] = "chaplaincy"
        div("section container grid-2 align-center") {
            div {
                p("eyebrow") { +"Chaplaincy" }
                h2("h2") { +"Faith at the heart of school life" }
                blockQuote("verse") { +School.THEME_VERSE }
                p("muted mt-sm") { +"The core value the school emphasises above all is the fear of God, “the beginning of all wisdom” (Proverbs 1:7). Every school day begins with prayer:" }
                ul("plain-list mt-sm") {
                    li { +"General assembly on Monday, Thursday and Friday" }
                    li { +"Dormitory (house) assembly on Tuesday and class assembly on Wednesday" }
                    li { +"A 30-minute evening fellowship before preps, Monday to Friday and on Sunday" }
                    li { +"Saturday evening fellowship and Sunday church service in St. Paul Chapel" }
                    li { +"A Scripture Union conference every second term, with invited preachers" }
                }
            }
            photoCard("/static/site/campus/aerial.jpg", "Bweranyangi Hill from the air", "Bweranyangi Hill - home of the school and St. Peter's Cathedral")
        }
    }

    // Staff
    section("section container grid-2 align-center anchor") {
        attributes["id"] = "staff"
        photoCard("/static/site/about/staff.jpg", "Teaching staff of Bweranyangi Girls' S.S", "Our teaching staff")
        div {
            p("eyebrow") { +"Our staff" }
            h2("h2") { +"Committed, collaborative teachers" }
            p("muted mt-sm") { +"Our staff work together as a team, and this has driven steady progress in academics, discipline and the well-being of everyone at Bweranyangi." }
            div("feature-list mt-sm") {
                listOf(
                    "Professional teaching" to "Teachers share best practice and build a rich, collaborative learning environment.",
                    "Science and ICT" to "Effective teaching strategies in science, mathematics and technology.",
                    "Guidance & counselling" to "A dedicated department that guides and follows up girls facing academic, social or spiritual challenges.",
                ).forEach { (t, d) -> div("feature-line") { icon(Icon.check); div { p("strong-text") { +t }; p("muted small") { +d } } } }
            }
        }
    }
}

/** Horizontal in-page menu under a page header */
fun FlowContent.subNav(items: List<Pair<String, String>>) {
    div("subnav") {
        div("container subnav-inner") { items.forEach { (href, label) -> a(href) { +label } } }
    }
}

// ============================================================================
// ACADEMICS
// ============================================================================
fun FlowContent.academicsPage() {
    pageHeader(
        "Academics",
        "Science and arts, O' Level to A' Level",
        "Bweranyangi is a UNEB examination centre for both UCE and UACE. Girls study a full range of science and arts subjects, supported by laboratories, a library and a resource centre.",
        "/static/site/academics/class.jpg",
    )
    subNav(listOf("#o-level" to "O' Level", "#a-level" to "A' Level", "#results" to "Results", "#library" to "Library & resource centre"))

    section("section container grid-2 anchor") {
        attributes["id"] = "o-level"
        div {
            p("eyebrow") { +"S.1 - S.4" }
            h2("h2") { +"Ordinary Level" }
            p("muted mt-sm") { +"Girls are taught both arts and science subjects under the New Lower Secondary Curriculum, alongside co-curricular activities. Student leaders - class monitors, dormitory leaders and club leaders - serve at every level." }
            ol("steps-v mt-sm") {
                listOf(
                    "Senior One" to "Girls join from primary schools across the country and study all the subjects the school offers at O' Level.",
                    "Senior Two" to "All subjects continue, with guidance on choosing optional subjects and the advantages of each.",
                    "Senior Three" to "Girls continue with their chosen subjects and begin UNEB-standard assessments.",
                    "Senior Four" to "UCE candidate year - revision, mock examinations, practice and discussion groups.",
                ).forEach { (t, d) -> li { p("strong-text") { +t }; p("muted small") { +d } } }
            }
        }
        div {
            photoCard("/static/site/academics/practical.jpg", "Students in a science practical", "Science practicals from Senior One")
            photoCard("/static/site/academics/o-level.jpg", "O' Level students in a laboratory")
        }
    }

    section("band-gradient anchor") {
        attributes["id"] = "a-level"
        div("section container") {
            div("split-head") {
                div {
                    p("eyebrow eyebrow-gold") { +"S.5 - S.6" }
                    h2("h2 light") { +"Advanced Level combinations" }
                    p("light-muted narrow") { +"Each student takes three principal subjects, General Paper and one subsidiary - Sub-ICT or Sub-Maths. Career guidance and seminars in S.6 prepare girls for university and the PUJAB application." }
                }
                a(portalApply("s5"), classes = "btn btn-gold") { +"Apply for Senior Five" }
            }
            div("grid-2 mt") {
                UaceSection.entries.forEach { section ->
                    div("glass-card") {
                        p("glass-title") { icon(if (section == UaceSection.Sciences) Icon.flask else Icon.book); +section.label }
                        ul("combo-list") {
                            School.combinations.filter { it.section == section }.forEach { c ->
                                li { span("mono") { +c.code }; span { +"${c.principals.joinToString(", ")} + ${c.subsidiary.label}" } }
                            }
                        }
                    }
                }
            }
        }
    }

    section("section container anchor") {
        attributes["id"] = "results"
        p("eyebrow") { +"Results" }
        h2("h2") { +"UACE 2023 academic giants" }
        p("muted narrow") { +"Congratulations to the class of 2023 - three candidates scored the maximum 20 points." }
        div("achievers achievers-light mt") {
            UACE_2023.forEach { s ->
                div("achiever") {
                    img(src = "/static/site/results/${s.photo}.jpg", alt = s.name) { attributes["loading"] = "lazy" }
                    p("achiever-points") { +"${s.points}"; span { +" pts" } }
                    p("achiever-name") { +s.name }
                    p("achiever-combo") { +s.combination }
                }
            }
        }
        div("notice mt") { +"Earlier highlights: in UACE 2018 Ms. Natwijuka Emily scored 20 points in PEM/ICT." }
    }

    section("band-white anchor") {
        attributes["id"] = "library"
        div("section container grid-2 align-center") {
            div {
                p("eyebrow") { +"Library & resource centre" }
                h2("h2") { +"A knowledge bank for every girl" }
                p("muted mt-sm") { +"The school library is well stocked with textbooks, literature and reference books that help girls both achieve excellent grades and read widely. The resource centre adds computers with internet access for research." }
                div("grid-2 mt-sm") {
                    div("mini-card") { p("mini-title") { +"Reading for all" }; p { +"Textbooks, literature and reference books for every class." } }
                    div("mini-card") { p("mini-title") { +"Resource centre" }; p { +"Computers with internet access for research." } }
                }
            }
            div("photo-grid") {
                img(src = "/static/site/academics/library-reader.jpg", alt = "A student reading in the library", classes = "photo") { attributes["loading"] = "lazy" }
                img(src = "/static/site/academics/library-newspapers.jpg", alt = "Students reading newspapers in the library", classes = "photo") { attributes["loading"] = "lazy" }
                img(src = "/static/site/academics/resource-computers.jpg", alt = "Students using computers in the resource centre", classes = "photo") { attributes["loading"] = "lazy" }
                img(src = "/static/site/academics/library-hall.jpg", alt = "The library reading hall", classes = "photo") { attributes["loading"] = "lazy" }
            }
        }
    }
}

// ============================================================================
// STUDENT LIFE
// ============================================================================
fun FlowContent.studentLifePage() {
    pageHeader(
        "Student life",
        "Beyond the classroom",
        "Sports, clubs, music, faith and farm work help every girl discover her talents, build discipline and grow in confidence.",
        "/static/site/life/celebration.jpg",
    )
    subNav(listOf("#sports" to "Sports", "#clubs" to "Clubs & societies", "#farm" to "School farm", "#boarding" to "Boarding & welfare"))

    section("section container anchor") {
        attributes["id"] = "sports"
        p("eyebrow") { +"Sports" }
        h2("h2") { +"“Miss training only if you want to miss flying”" }
        p("muted narrow") { +"Teams train twice a week. Games build fitness, teamwork and the discipline to take instructions - and inspire girls to see that a girl child can achieve anything." }
        div("sport-grid mt") {
            listOf(
                Triple("/static/site/life/hockey.jpg", "Hockey", "Zonal, district and regional champions in 2017, third nationally, and 4th - the best Ugandan team - at the East African championship. Qualified again for East Africa in 2018."),
                Triple("/static/site/life/football.jpg", "Football", "Consistently among the best teams at zonal, regional and national level."),
                Triple("/static/site/life/netball.jpg", "Netball", "Regional champions several times, with full support for players who may take the sport further."),
                Triple("/static/site/life/volleyball.jpg", "Volleyball", "A game of teamwork that helps girls balance academics and sport."),
            ).forEach { (img, t, d) ->
                article("sport-card") {
                    img(src = img, alt = "$t team", classes = "sport-img") { attributes["loading"] = "lazy" }
                    div("sport-body") { h3 { +t }; p("muted small") { +d } }
                }
            }
        }
    }

    section("band-white anchor") {
        attributes["id"] = "clubs"
        div("section container") {
            p("eyebrow") { +"Clubs & societies" }
            h2("h2") { +"Find your passion" }
            div("grid-2 mt align-center") {
                photoCard("/static/site/life/music-dance-drama.jpg", "Students performing a traditional dance", "Music, Dance & Drama keeps African culture alive")
                div("club-list") {
                    listOf(
                        "Music, Dance & Drama" to "Preserves African cultural traditions across generations of Bweras girls.",
                        "Science Club (STEM)" to "Supported by FAWEU; girls build projects such as a charcoal cooler, traffic lights and a lawn mower, and compete at science fairs.",
                        "Maths Club" to "Quizzes and seminars that build fast, logical thinking - open to every girl with the zeal.",
                        "Debate Club" to "Speech galas, inter-class debates and spelling competitions; a strong record in national competitions.",
                        "Interact Club" to "Service above self - book drives, compound and sick-bay care, and support for talent shows.",
                        "Tooke Club" to "Founded in 2018 under the Presidential Initiative on Banana Industrial Development, growing and adding value to matooke.",
                        "Youth Alive" to "Talent identification and development through school shows and inter-school events.",
                        "Patriotism Club" to "Drill, self-defence and civic education, with an annual pass-out parade.",
                        "Girl Guides" to "Part of school life since 1928.",
                    ).forEach { (t, d) -> div("club") { p("strong-text") { +t }; p("muted small") { +d } } }
                }
            }
        }
    }

    section("section container grid-2 align-center anchor") {
        attributes["id"] = "farm"
        div {
            p("eyebrow") { +"School farm" }
            h2("h2") { +"Learning by doing" }
            p("muted mt-sm") { +"The school farm supplements the girls' diet and demonstrates modern agricultural practice: poultry, dairy cattle and goats, a piggery, a banana plantation, vegetable gardens and zero grazing." }
            div("photo-grid mt-sm") {
                img(src = "/static/site/life/farm-garden.jpg", alt = "Students working in the vegetable garden", classes = "photo") { attributes["loading"] = "lazy" }
                img(src = "/static/site/life/farm-herd.jpg", alt = "The school's dairy herd", classes = "photo") { attributes["loading"] = "lazy" }
            }
        }
        photoCard("/static/site/campus/farm-aerial.jpg", "The school farm from the air", "The farm from the air")
    }

    section("band-white anchor") {
        attributes["id"] = "boarding"
        div("section container grid-2") {
            div {
                p("eyebrow") { +"Boarding & welfare" }
                h2("h2") { +"A safe home on the Hill" }
                p("muted mt-sm") { +"Bweranyangi is a girls' boarding school. Dormitory leaders, house assemblies, matrons and the guidance and counselling department look after every girl's welfare, while evening preps give structured study time." }
                ul("plain-list mt-sm") {
                    li { +"Dormitory and house system with student leaders" }
                    li { +"Guidance & counselling for academic, social and spiritual needs" }
                    li { +"School sick bay" }
                    li { +"Meals in the dining hall, supplemented from the school farm" }
                    li { +"Visiting days announced each term" }
                }
            }
            photoCard("/static/site/life/celebration.jpg", "Students celebrating together", "Celebrating together")
        }
    }
}

// ============================================================================
// ADMISSIONS
// ============================================================================
fun FlowContent.admissionsPage(admissionDates: List<SchoolEvent> = emptyList()) {
    pageHeader(
        "Admissions ${Admissions.INTAKE_YEAR}",
        "Join ${School.SHORT_NAME}",
        "We admit girls into Senior One after PLE and into Senior Five after UCE. Places in other classes are offered when vacancies arise.",
        "/static/site/academics/library-study.jpg",
    )
    // Admission dates - shown only once the school adds them to the calendar (category "Admissions")
    if (admissionDates.isNotEmpty()) {
        section("section container") {
            div("dates-card") {
                p("eyebrow") { +"Key dates" }
                h2("h2") { +"Admissions ${Admissions.INTAKE_YEAR} calendar" }
                div("dates-grid mt") {
                    admissionDates.forEach { e ->
                        div("date-tile") {
                            p("date-when") {
                                +(e.endDate?.takeIf { it != e.date }?.let { "${longDate(e.date)} - ${longDate(it)}" } ?: longDate(e.date))
                            }
                            p("date-what") { +e.title }
                            if (e.description.isNotBlank()) p("muted small") { +e.description }
                        }
                    }
                }
                a("/events?category=Admissions", classes = "link mt-sm") { +"See the school calendar »" }
            }
        }
    }
    section("section container") {
        h2("h2") { +"How to apply" }
        ol("steps mt") {
            listOf(
                "Fill in the form" to "Learner and parent details, results and choices.",
                "Upload documents" to "Result slip or report card as a PDF (max 5 MB). Use your phone's scanner to save a photo as a PDF.",
                "Receive a decision" to "There is no application fee. You get an SMS (and email) confirming receipt, and another when a decision is made.",
                "Confirm the place" to "If admitted, pay the commitment fee at the bank by the date given, then bring the bank receipt to school to collect the admission letter. The fee becomes part of the school fees and is not refundable.",
            ).forEachIndexed { i, (t, d) ->
                li("step") { span("step-num") { +"${i + 1}" }; p("feature-title") { +t }; p("muted small") { +d } }
            }
        }
        a(HOW_TO_APPLY_GUIDE, classes = "link mt-sm") { attributes["download"] = "Bweranyangi-how-to-apply.pdf"; +"Download the step-by-step guide with pictures (PDF, 2 pages) »" }
    }
    section("band-white") {
        div("section container grid-2") {
            admissionBlock("S.1", "Senior One (S.1)", "chip-gold", "After release of PLE results", cutOffLabel(Admissions.s1PleCutOff, "PLE"),
                "Girls are taught all O' Level subjects under the New Lower Secondary Curriculum, with guidance on subject choices in S.2.", Admissions.s1Requirements, false)
            admissionBlock("S.5", "Senior Five (S.5)", "chip-crimson", "After release of UCE results", cutOffLabel(Admissions.s5UceCutOff, "UCE"),
                "Students take three principal subjects, General Paper and one subsidiary subject (Sub-ICT or Sub-Maths).", Admissions.s5Requirements, true)
        }
    }
    section("section container grid-transfers") {
        attributes["id"] = "classes"
        div {
            p("eyebrow") { +"S.2 • S.3 • S.4 • S.6" }
            h2("h2") { +"Transfers & vacancies" }
            p("muted") { +Admissions.TRANSFER_NOTE }
            p("label mt") { +"You will need" }
            checkList(Admissions.transferRequirements)
        }
        div("grid-2") {
            listOf(
                "S.2" to "For girls currently in S.1 at another school.",
                "S.3" to "For girls currently in S.2 at another school.",
                "S.4" to "Very limited - UCE candidate class; UNEB registration rules apply.",
                "S.6" to "Very limited - must match one of our A' Level combinations.",
            ).forEach { (c, d) ->
                a(portalApply(slug(c)), classes = "transfer-card") {
                    p("class-code") { +c }
                    p("muted small") { +d }
                    p("link") { +"Request a place →" }
                }
            }
        }
    }
    section("container") {
        div("notice") {
            strong { +"Questions? " }
            +"Read the "
            a("/faq", classes = "link") { +"questions & answers" }
            +", call the school on ${School.PHONE} or email ${School.EMAIL}."
        }
    }
}

private fun FlowContent.admissionBlock(code: String, title: String, chip: String, opens: String, cut: String, extra: String, reqs: List<String>, showCombos: Boolean) {
    div("card-cream") {
        div("entry-head") {
            div("row") {
                span("class-chip $chip") { +code }
                div { h3("h3") { +title }; p("muted small") { +"Opens: $opens" } }
            }
        }
        div("grid-2 mt-sm") {
            div("mini-card") { p("label") { +"Cut-off" }; p { strong { +cut } } }
            div("mini-card") { p("label") { +"Application fee" }; p { strong { +"None" } } }
        }
        p("muted small mt-sm") { +extra }
        p("label mt-sm") { +"Requirements" }
        checkList(reqs)
        if (showCombos) {
            div("combo-chips") { School.combinations.forEach { span("combo-chip") { +it.code } } }
        }
        a(portalApply(slug(code)), classes = "btn btn-navy mt-sm") { +"Apply for $code"; icon(Icon.arrow) }
    }
}

// ============================================================================
// OLD GIRLS
// ============================================================================
fun FlowContent.oldGirlsPage() {
    pageHeader(
        "Old Girls",
        "The Egrets",
        "The Bweranyangi Old Girls' Association brings together generations of women who were formed on the Hill - and who continue to give back.",
        "/static/site/campus/hillside.jpg",
    )
    section("section container grid-2") {
        div {
            h2("h2") { +"Who are the Egrets?" }
            p("muted mt-sm") { +"The Egrets are the old students of Bweranyangi Girls' S.S. Over the years the association has been active in many areas of school life to help the school keep providing high-quality education." }
            div("feature-list mt-sm") {
                listOf(
                    "Career guidance" to "Old girls return to share their journeys and guide current students.",
                    "School development" to "Support for school projects, such as restocking the library.",
                    "Mentorship" to "A network of women of substance, character and faith across Uganda and beyond.",
                ).forEach { (t, d) -> div("feature-line") { icon(Icon.check); div { p("strong-text") { +t }; p("muted small") { +d } } } }
            }
        }
        div("card") {
            h3("h3") { +"Library restocking appeal" }
            p("muted small mt-sm") { +"The school thanks the many old girls and friends who contributed books, funds and time towards restocking the library - through donations, a books auction, souvenirs and a tea party." }
            p("muted small mt-sm") { +"Would you like to support the library or another project? Contact the school office." }
            a("/contact", classes = "btn btn-navy mt-sm") { +"Get in touch" }
        }
    }
    section("container") {
        div("cta") {
            div {
                h2 { +"Are you an old girl?" }
                p { +"Reconnect with the school: share your story, update your details, or come back to speak to the girls." }
            }
            a("/contact?subject=Old%20Girls", classes = "btn btn-gold btn-lg") { +"Register your interest" }
        }
    }
}

// ============================================================================
// FAQ
// ============================================================================
fun FlowContent.faqPage() {
    pageHeader("Questions & answers", "Frequently asked questions", "Quick answers for parents and applicants. Can't find what you need? Call ${School.PHONE}.")
    section("section container narrow-page") {
        listOf(
            "When do admissions open?" to "Senior One applications open after PLE results are released and Senior Five applications after UCE results. Transfer places (S.2, S.3, S.4 and S.6) are offered only when vacancies arise.",
            "How do I apply?" to "Apply online at ${School.WEBSITE.removePrefix("https://")}/apply. You will fill in the learner's and parent's details, and upload the result slip or report card. There is no application fee.",
            "Is there an application fee?" to "No. Applying is free. Only after your daughter is admitted are you asked to pay a commitment fee of ${ParentMessages.ugx(Admissions.COMMITMENT_FEE_UGX)} at the bank by a set date. ${Admissions.COMMITMENT_FEE_POLICY} You then bring the bank receipt to school to collect the admission letter.",
            "What are the cut-off points?" to "Cut-off points are announced after the national results are released. They will be shown on the Admissions page.",
            "How will I know whether my daughter has been admitted?" to "You receive an SMS and email (if you gave one) from the Admissions Office. You can also use 'Track application' with your reference number and phone number, which shows the commitment fee and bank details once she is admitted.",
            "What does she need to join S.5?" to "New UCE results (${Uce.FIRST_NEW_YEAR} or later). For a science combination she needs B or better in each of its subjects; for a humanities combination, C or better. She can only take subjects she took at O' Level, except Economics, which needs C or better in Mathematics.",
            "Is there a guide to filling in the form?" to "Yes: a two-page guide with pictures of each step, for S.1 and S.5, is on the Admissions page (Download the step-by-step guide). It can also be printed.",
            "Which A' Level combinations are offered?" to School.combinations.joinToString(", ") { it.code } + ". Every student also takes General Paper and Sub-ICT or Sub-Maths.",
            "Is Bweranyangi a boarding school?" to "Yes. Bweranyangi is a full boarding school for girls, founded by the Church of Uganda (Diocese of West Ankole). All learners are boarders.",
            "When can parents visit?" to "Visiting days are announced by the school each term. Please call ahead before visiting.",
        ).forEach { (q, ans) ->
            details(classes = "faq") {
                summary { +q }
                p("muted") { +ans }
            }
        }
    }
}

fun FlowContent.notFoundPage() {
    section("section container center") {
        h1("h2") { +"Page not found" }
        p("muted") { +"The page you are looking for does not exist or has moved." }
        div("btn-row center-row") {
            a("/", classes = "btn btn-navy") { +"Home page" }
            a("/news", classes = "btn btn-crimson") { +"Latest news" }
        }
    }
}

private fun FlowContent.symbolCard(title: String, text: String) {
    div("symbol-card") {
        p("symbol-title") { +title }
        p("symbol-text") { +text }
    }
}

/** Home page: message from the Headteacher, with her photo (or initials) and signature */
private fun FlowContent.headteacherMessage(settings: SiteSettings) {
    val name = settings.headteacherName.ifBlank { School.HEADTEACHER }
    val title = settings.headteacherTitle.ifBlank { "Headteacher" }
    val text = settings.headteacherMessage.ifBlank { ug.bweranyangi.shared.website.WebsiteRules.draftHeadteacherMessage }
    val paragraphs = text.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
    section("htm-band anchor") {
        attributes["id"] = "headteacher"
        div("section container htm-grid") {
            div("htm-portrait") {
                // The photo chosen in the website admin, else the portrait from the 2027 calendar (only while she is the head)
                val photo = settings.headteacherPhoto.ifBlank { if (name == School.HEADTEACHER) School.HEADTEACHER_PHOTO else "" }
                if (photo.isNotBlank()) {
                    img(src = photo, alt = "$name, $title", classes = "htm-photo") { attributes["loading"] = "lazy" }
                } else {
                    val initials = name.split(" ").filter { it.firstOrNull()?.isUpperCase() == true && !it.endsWith(".") }
                        .take(2).joinToString("") { it.take(1) }
                    div("htm-initials") { +initials }
                }
                p("htm-name") { +name }
                p("htm-role") { +title }
            }
            div("htm-text") {
                p("eyebrow") { +"From the Headteacher" }
                h2("h2") { +"A word of welcome" }
                div("htm-quote") {
                    paragraphs.forEachIndexed { i, para ->
                        p(if (i == 0) "htm-lead" else "htm-para") { +para }
                    }
                }
                p("signature") { +"- $name, $title" }
            }
        }
    }
}
