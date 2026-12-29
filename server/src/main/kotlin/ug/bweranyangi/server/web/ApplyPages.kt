package ug.bweranyangi.server.web

import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.SELECT
import kotlinx.html.FormEncType
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.a
import kotlinx.html.button
import kotlinx.html.div
import kotlinx.html.fieldSet
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.id
import kotlinx.html.input
import kotlinx.html.label
import kotlinx.html.legend
import kotlinx.html.option
import kotlinx.html.p
import kotlinx.html.script
import kotlinx.html.section
import kotlinx.html.select
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.textArea
import kotlinx.html.unsafe
import ug.bweranyangi.shared.model.ALevelChoice
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.Ple
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.model.PleResults
import ug.bweranyangi.shared.model.Residence
import ug.bweranyangi.shared.model.TransferDetails
import ug.bweranyangi.shared.model.UaceSection
import ug.bweranyangi.shared.model.UceResults
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.validation.ApplicationValidator

/** Submitted form values and any errors, used to re-display the form */
class FormState(val values: Map<String, String> = emptyMap(), val errors: Map<String, String> = emptyMap()) {
    fun v(key: String, default: String = "") = values[key]?.takeIf { it.isNotEmpty() } ?: default
    fun e(key: String) = errors[key]
}


// ============================================================================
// Class picker
// ============================================================================
fun FlowContent.applyPickerPage() {
    section("section container narrow-page") {
        basicNotice()
        p("eyebrow") { +"Apply online • ${Admissions.INTAKE_YEAR} intake" }
        h1("h2") { +"Which class is your daughter joining?" }
        p("muted") { +"Choose a class to open the right application form." }
        div("grid-2 mt") {
            listOf(EntryClass.S1 to "From Primary Seven, with PLE results", EntryClass.S5 to "From Senior Four, with UCE results").forEach { (c, note) ->
                a("/basic/apply/${c.slug}", classes = "pick-main") {
                    div {
                        p("pick-code") { +c.label }
                        p("pick-title") { +if (c == EntryClass.S1) "Senior One" else "Senior Five" }
                        p("pick-note") { +note }
                    }
                    icon(Icon.arrow)
                }
            }
        }
        p("label mt") { +"Other classes (transfers)" }
        div("grid-4 mt-sm") {
            EntryClass.entries.filter { it.isTransfer }.forEach { c ->
                a("/basic/apply/${c.slug}", classes = "transfer-card") {
                    p("class-code") { +c.label }
                    p("muted small") { +if (c == EntryClass.S4 || c == EntryClass.S6) "Transfer - very limited" else "Transfer - if a vacancy exists" }
                }
            }
        }
    }
}

fun FlowContent.basicNotice() {
    div("notice mb") {
        strong { +"Basic version: " }
        +"this simple form works on every phone. "
        strong { +"There is no application fee." }
        +" "
        a(HOW_TO_APPLY_GUIDE) { attributes["download"] = "Bweranyangi-how-to-apply.pdf"; +"Step-by-step guide (PDF)" }
    }
}

// ============================================================================
// Application form
// ============================================================================
fun FlowContent.applicationFormPage(cls: EntryClass, state: FormState) {
    section("section container narrow-page") {
        basicNotice()
        a("/basic/apply", classes = "link small") { +"← Choose a different class" }

        div("form-shell mt-sm") {
            div("form-head") {
                div {
                    span("pill") { +if (cls.isMainIntake) "${cls.label} intake ${Admissions.INTAKE_YEAR}" else "Transfer / vacancy request • ${Admissions.INTAKE_YEAR}" }
                    h1 {
                        +when (cls) {
                            EntryClass.S1 -> "Senior One (S.1) Application"
                            EntryClass.S5 -> "Senior Five (S.5) Application"
                            else -> "${cls.label} Transfer Application"
                        }
                    }
                    p { +"Fields marked * are required. It takes about 10 minutes." }
                }
                div("fee") {
                    p("fee-label") { +"Application fee" }
                    p("fee-amount") { +"None" }
                    p("fee-label") { +"Commitment fee only after admission" }
                }
            }

            if (state.errors.isNotEmpty()) {
                div("alert alert-error") {
                    strong { +"Please correct ${state.errors.size} highlighted field${if (state.errors.size == 1) "" else "s"}." }
                    if (state.errors.containsKey("document").not() && state.values.isNotEmpty()) {
                        +" For your security, please choose the document file again before submitting."
                    }
                }
            }

            form(action = "/basic/apply/${cls.slug}", method = FormMethod.post, encType = FormEncType.multipartFormData, classes = "form-body") {
                // site.js keeps what the parent types on this device until the application is sent
                attributes["data-draft"] = cls.slug
                attributes["novalidate"] = "novalidate"

                // ---------------- Learner ----------------
                fieldSet {
                    legend { +"About the learner" }
                    div("fields") {
                        textField(state, "learner.fullName", "Full name (as on the result slip)", wide = true, placeholder = "e.g., ATUHAIRE Precious")
                        textField(state, "learner.dateOfBirth", "Date of birth", type = InputType.date)
                        div("field") {
                            span("field-label") { +"Gender" }
                            p("readonly") { +"Female "; span("muted small") { +"(girls' school)" } }
                        }
                        textField(state, "learner.nationality", "Nationality", default = "Ugandan")
                        textField(state, "learner.lin", "Learner Identification Number (LIN)", hint = "14 letters and numbers, e.g. U12FO221A12845 (from the school's EMIS records)", mono = true)
                        selectField(state, "learner.religion", "Religion / denomination", School.religions.map { it to it }, default = School.religions.first())
                    }
                }

                // ---------------- Parent ----------------
                fieldSet {
                    legend { +"Parent / guardian" }
                    div("fields") {
                        textField(state, "guardian.fullName", "Full name")
                        textField(state, "guardian.relationship", "Relationship", placeholder = "Mother, Father, Guardian…")
                        textField(state, "guardian.nin", "Parent's National ID number (NIN)", hint = "14 characters on the national ID, starting CM or CF", placeholder = "CM12345678ABCD", required = false, mono = true)
                        textField(state, "guardian.passport", "Passport number (only if the parent has no Ugandan national ID)", required = false, mono = true)
                        label("check wide") {
                            input(type = InputType.checkBox, name = "guardian.idToFollow") { checked = state.v("guardian.idToFollow") == "on" }
                            span { +"ID to follow: the parent has no NIN or passport yet and will bring an ID to the school by reporting day" }
                        }
                        textField(state, "guardian.phone", "Phone number", type = InputType.tel, placeholder = "0772 123456", mono = true)
                        textField(state, "guardian.altPhone", "Alternative phone", type = InputType.tel, required = false, mono = true)
                        textField(state, "guardian.email", "Email (for the confirmation and admission letter)", type = InputType.email, required = false)
                        textField(state, "guardian.district", "Home district", default = "Bushenyi")
                        textField(state, "guardian.address", "Home address / village", wide = true, placeholder = "e.g., Kizinda Village, Ishaka Division, Bushenyi")
                    }
                }

                // ---------------- Class-specific ----------------
                when (cls) {
                    EntryClass.S1 -> pleSection(state)
                    EntryClass.S5 -> uceSection(state)
                    else -> transferSection(cls, state)
                }

                // ---------------- Document ----------------
                fieldSet {
                    legend { +if (cls.isTransfer) "Latest report card" else "Result slip" }
                    div("upload ${if (state.e("document") != null) "has-error" else ""}") {
                        label {
                            htmlFor = "document"
                            strong { +if (cls.isTransfer) "Upload the latest report card" else "Upload the ${if (cls == EntryClass.S1) "PLE" else "UCE"} result slip" }
                            span("muted small") { +"PDF only - max 5 MB. Photos are not accepted: scan the document, or save it as a PDF (most phone scanner apps can)." }
                        }
                        input(type = InputType.file, name = "document") {
                            id = "document"
                            accept = "application/pdf,.pdf"
                        }
                        state.e("document")?.let { p("error") { +it } }
                    }
                }

                // ---------------- Confirm ----------------
                div("confirm") {
                    label("check") {
                        input(type = InputType.checkBox, name = "consent") { checked = state.v("consent") == "on" }
                        span { +"I confirm that the information given is true." }
                    }
                    state.e("consent")?.let { p("error") { +it } }
                    button(type = ButtonType.submit, classes = "btn btn-crimson btn-lg") {
                        +"Submit application"
                    }
                }
            }
        }
    }
}

private fun FlowContent.pleSection(state: FormState) {
    fieldSet {
        legend { +"Primary Leaving Examination (PLE) results" }
        div("fields") {
            textField(state, "ple.primarySchool", "Primary school", wide = true)
            textField(state, "ple.centreNumber", "PLE centre number", placeholder = "012345", mono = true)
            textField(state, "ple.indexNumber", "PLE index number", placeholder = "012345/001", mono = true)
            textField(state, "ple.examYear", "Year of PLE", type = InputType.number, default = (java.time.Year.now().value - 1).toString())
        }
        div("grades-box ${if (state.e("ple.grades") != null) "has-error" else ""}") {
            p("strong-text") { +"Grades in the four PLE subjects" }
            p("muted small") { +"Every subject must be ${Ple.ONLINE_WEAKEST_GRADE} or better to apply online." }
            div("grades") {
                Ple.subjects.forEachIndexed { i, subject ->
                    div("field") {
                        label("field-label") { htmlFor = "ple-grade-$i"; +subject }
                        select("input mono") {
                            id = "ple-grade-$i"
                            name = "ple.grade.$i"
                            attributes["data-ple"] = "1"
                            Ple.grades.forEach { g -> option { value = g; selected = state.v("ple.grade.$i", "D1") == g; +g } }
                        }
                    }
                }
            }
            p("agg") { span { id = "ple-agg"; +"Aggregate - • Division -" }; span("muted small") { +" calculated automatically" } }
            p("error") { id = "ple-limit"; attributes["role"] = "alert"; if (state.e("ple.grades") == null) attributes["hidden"] = "hidden"; +(state.e("ple.grades") ?: "") }
        }
        // The live aggregate and the C4 check run from /static/site.js (no inline scripts: see securityHeaders)
    }
}

private fun FlowContent.uceSection(state: FormState) {
    fieldSet {
        legend { +"Is she in S.4 at Bweranyangi now?" }
        div("combo-options") {
            listOf("yes" to "Yes, she is in S.4 at Bweranyangi", "" to "No, she is at another school").forEach { (v, text) ->
                label("combo-option") {
                    input(type = InputType.radio, name = "uce.ownStudent") { value = v; checked = state.v("uce.ownStudent") == v }
                    span { +text }
                }
            }
        }
        div("fields") {
            textField(state, "uce.ownAdmission", "Her Bweranyangi admission number (only if yes)", required = false, placeholder = "As on her report card", mono = true)
        }
    }
    fieldSet {
        legend { +"Uganda Certificate of Education (UCE) results" }
        p("muted small") { +"Online applications take the new UCE results (${Uce.FIRST_NEW_YEAR} or later). For older results please contact the Admissions Office." }
        div("fields") {
            textField(state, "uce.previousSchool", "O' Level school", wide = true)
            textField(state, "uce.centreNumber", "UNEB centre number", placeholder = "U0001", mono = true)
            textField(state, "uce.indexNumber", "UCE index number", placeholder = "U0001/001", mono = true)
            textField(state, "uce.examYear", "Year of UCE", type = InputType.number, default = (java.time.Year.now().value - 1).toString())
        }
    }
    fieldSet {
        legend { +"UCE grades" }
        div("grades-box ${if (state.e("uce.grades") != null) "has-error" else ""}") {
            p("strong-text") { +"Her grade in each subject, as on the result slip (A to E)" }
            p("label mt-sm") { +"Compulsory subjects" }
            div("grades") {
                Uce.compulsory.forEachIndexed { i, subject ->
                    div("field") {
                        label("field-label") { htmlFor = "uce-grade-$i"; +subject }
                        gradeSelect(state, "uce-grade-$i", "uce.grade.$i") { attributes["data-uce-grade"] = subject }
                    }
                }
            }
            p("label mt-sm") { +"Optional subjects she took (one to three)" }
            div("grades") {
                repeat(Uce.MAX_ELECTIVES) { j ->
                    div("field") {
                        label("field-label") { htmlFor = "uce-opt-$j"; +"Optional subject ${j + 1}" }
                        select("input") {
                            id = "uce-opt-$j"; name = "uce.opt.$j.subject"
                            attributes["data-uce-opt"] = j.toString()
                            option { value = ""; selected = state.v("uce.opt.$j.subject").isEmpty(); +(if (j == 0) "Choose…" else "None") }
                            Uce.electives.forEach { el -> option { value = el; selected = state.v("uce.opt.$j.subject") == el; +el } }
                        }
                    }
                    div("field") {
                        label("field-label") { htmlFor = "uce-opt-grade-$j"; +"Grade" }
                        gradeSelect(state, "uce-opt-grade-$j", "uce.opt.$j.grade") { attributes["data-uce-opt-grade"] = j.toString() }
                    }
                }
            }
            state.e("uce.grades")?.let { p("error") { +it } }
        }
    }
    fieldSet {
        legend { +"Choose a subject combination" }
        p("muted small") {
            +"Sciences: B or better in each subject of the combination. Humanities: C or better. "
            +"She can only take subjects she took at O' Level, except Economics, which needs C or better in Mathematics. "
            +"Every student also takes General Paper."
        }
        // site.js lists only the combinations her marks qualify her for
        p("notice small") { id = "uce-eligible"; attributes["hidden"] = "hidden" }
        UaceSection.entries.forEach { section ->
            p("label mt-sm") { attributes["data-uce-section"] = section.name; +section.label }
            div("combo-options") {
                attributes["data-uce-section"] = section.name
                School.combinations.filter { it.section == section }.forEach { c ->
                    label("combo-option") {
                        input(type = InputType.radio, name = "aLevel.combinationCode") {
                            value = c.code
                            checked = state.v("aLevel.combinationCode") == c.code
                            attributes["data-req"] = Uce.requirements(c).entries.joinToString("|") { "${it.key}:${it.value}" }
                        }
                        span("mono strong-text") { +c.code }
                        span("muted small") { +c.subjectsText }
                    }
                }
            }
        }
        state.e("aLevel.combinationCode")?.let { p("error") { +it } }
    }
}

/** A grade A-E, blank until chosen */
private fun FlowContent.gradeSelect(state: FormState, fieldId: String, fieldName: String, extra: SELECT.() -> Unit) {
    select("input mono") {
        id = fieldId; name = fieldName
        extra()
        option { value = ""; selected = state.v(fieldName).isEmpty(); +"Choose…" }
        Uce.levels.forEach { g -> option { value = g; selected = state.v(fieldName) == g; +g } }
    }
}

private fun FlowContent.transferSection(cls: EntryClass, state: FormState) {
    fieldSet {
        legend { +"Current school & reason for transfer" }
        div("notice small mb") {
            +"Places in ${cls.label} are offered only when vacancies arise. Submitting this form does not guarantee a place; shortlisted learners may be invited for an interview."
        }
        div("fields") {
            textField(state, "transfer.currentSchool", "Current school", wide = true)
            textField(state, "transfer.currentClass", "Current class", default = cls.previousClass)
            if (cls == EntryClass.S6) {
                selectField(state, "transfer.currentCombination", "Current A' Level combination", listOf("" to "Select…") + School.combinations.map { it.code to it.code })
            } else {
                textField(state, "transfer.lastResults", "Latest results summary", required = false, placeholder = "e.g., Term 2 average 78%")
            }
            div("field wide") {
                label("field-label") { htmlFor = "transfer-reason"; +"Reason for transfer "; span("req") { +"*" } }
                textArea(rows = "3", classes = "input") {
                    id = "transfer-reason"
                    name = "transfer.reason"
                    +state.v("transfer.reason")
                }
                state.e("transfer.reason")?.let { p("error") { +it } }
            }
        }
    }
}

private fun FlowContent.textField(
    state: FormState,
    name: String,
    labelText: String,
    type: InputType = InputType.text,
    required: Boolean = true,
    wide: Boolean = false,
    placeholder: String? = null,
    hint: String? = null,
    default: String = "",
    mono: Boolean = false,
) {
    val fieldId = name.replace('.', '-')
    val error = state.e(name)
    div("field${if (wide) " wide" else ""}${if (error != null) " has-error" else ""}") {
        label("field-label") {
            htmlFor = fieldId
            +labelText
            if (required) span("req") { +" *" }
        }
        input(type = type, name = name, classes = "input${if (mono) " mono" else ""}") {
            id = fieldId
            value = state.v(name, default)
            placeholder?.let { this.placeholder = it }
        }
        when {
            error != null -> p("error") { +error }
            hint != null -> p("hint") { +hint }
        }
    }
}

private fun FlowContent.selectField(state: FormState, name: String, labelText: String, options: List<Pair<String, String>>, default: String = "") {
    val fieldId = name.replace('.', '-')
    val error = state.e(name)
    div("field${if (error != null) " has-error" else ""}") {
        label("field-label") { htmlFor = fieldId; +labelText; span("req") { +" *" } }
        select("input") {
            id = fieldId
            this.name = name
            options.forEach { (v, l) -> option { value = v; selected = state.v(name, default) == v; +l } }
        }
        error?.let { p("error") { +it } }
    }
}

// ============================================================================
// After submission
// ============================================================================
fun FlowContent.applicationDonePage(app: Application) {
    section("section container narrow-page") {
        div("form-shell") {
            div("form-head") {
                div {
                    span("pill") { +"${app.entryClass.label} application" }
                    h1 { +"Thank you - application received" }
                    p { +"Reference: "; strong("mono") { +app.id } }
                }
            }
            div("form-body") {
                div("alert alert-success") {
                    strong { +"Application received. " }
                    +(
                        "There is no application fee. A confirmation SMS is being sent to ${app.guardian.phone}" +
                            (if (app.guardian.email.isNullOrBlank()) "" else " and an email to ${app.guardian.email}") +
                            ". The Admissions Office will review the application and contact you."
                        )
                }
                h2("h3 mt") { +"What happens next" }
                checkList(
                    listOf(
                        "Keep your reference number: ${app.id}",
                        "The Admissions Office reviews applications after the closing date",
                        "If your daughter is admitted, you will receive an SMS and email asking you to pay the commitment fee at the bank by a set date. ${Admissions.COMMITMENT_FEE_POLICY}",
                        "After paying, bring the bank receipt to the school to collect the admission letter",
                        "Track the application at any time on the school website (Track application) with this reference and your phone number",
                        "Questions? Call ${School.PHONE}",
                    ),
                )
                div("btn-row mt") {
                    a("/", classes = "btn btn-navy") { +"Back to the home page" }
                }
            }
        }
    }
}
