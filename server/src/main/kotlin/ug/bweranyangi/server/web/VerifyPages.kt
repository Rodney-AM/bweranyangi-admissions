package ug.bweranyangi.server.web

import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.a
import kotlinx.html.button
import kotlinx.html.div
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.input
import kotlinx.html.id
import kotlinx.html.label
import kotlinx.html.p
import kotlinx.html.section
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.table
import kotlinx.html.tbody
import kotlinx.html.td
import kotlinx.html.th
import kotlinx.html.tr
import ug.bweranyangi.server.admissions.AdmissionLetters
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.LetterCodes
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.school.School

/**
 * /verify: anyone (the gate, a bank, a parent) checks an admission letter by its code or QR code. It shows only what
 * is printed on the letter itself (name, class, admission number) and whether the place stands - no parent details.
 */
fun FlowContent.verifyPage(typed: String?, app: Application?) {
    section("section container narrow-page") {
        div("form-shell") {
            div("form-head") {
                div {
                    span("pill") { +"Admission letters" }
                    h1 { +"Check an admission letter" }
                    p { +"Scan the QR code on the letter, or type the code printed under it." }
                }
            }
            div("form-body") {
                if (typed != null) result(typed, app)
                form(action = "/verify", method = FormMethod.get, classes = "mt") {
                    div("field") {
                        label("field-label") { htmlFor = "letter-code"; +"Letter code" }
                        input(type = InputType.text, name = "code", classes = "input mono") {
                            id = "letter-code"
                            placeholder = "e.g. K7Q4-9MXT-2P"
                            value = typed?.let { LetterCodes.pretty(it) }.orEmpty()
                            attributes["autocapitalize"] = "characters"
                            attributes["autocomplete"] = "off"
                        }
                        p("hint") { +"10 letters and numbers, printed under the QR code" }
                    }
                    div("btn-row") { button(type = ButtonType.submit, classes = "btn btn-navy") { +"Check the letter" } }
                }
                p("muted small mt") {
                    +"Questions about a letter? Call the school on ${School.PHONE} or email ${School.EMAIL}."
                }
            }
        }
    }
}

private fun FlowContent.result(typed: String, app: Application?) {
    if (app == null) {
        div("alert alert-error") {
            strong { +"No admission letter has this code. " }
            +"Check that it was typed correctly. If it was, the letter was not issued by ${School.NAME}: please call the school on ${School.PHONE}."
        }
        return
    }
    val standing = AdmissionLetters.standing(app)
    val (css, headline, line) = when (standing) {
        AdmissionLetters.Standing.Confirmed -> Triple("alert-success", "Genuine letter. The place is confirmed.", "The commitment fee has been received.")
        AdmissionLetters.Standing.Reported -> Triple("alert-success", "Genuine letter. She has reported to school.", "Reported on ${app.reportedAt?.take(10)?.let(ParentMessages::longDate) ?: ""}.")
        AdmissionLetters.Standing.AwaitingFee -> Triple(
            "alert-warn", "Genuine letter. The place is not yet confirmed.",
            "The commitment fee has not been recorded yet" + (app.commitmentFee?.dueDate?.let { " (due by ${ParentMessages.longDate(it)})" } ?: "") +
                ". If it has been paid, bring the bank slip to the Admissions Office.",
        )
        AdmissionLetters.Standing.NotValid -> Triple("alert-error", "This letter is no longer valid.", "The place has been released or withdrawn. Please contact the school.")
    }
    div("alert $css") {
        strong { +headline }
        +" $line"
    }
    if (standing != AdmissionLetters.Standing.NotValid) {
        h2("h3 mt") { +"Details on the letter" }
        table("details") {
            tbody {
                tr { th { +"Learner" }; td { +app.learner.fullName } }
                tr { th { +"Class" }; td { +"${app.entryClass.label}, ${Admissions.INTAKE_YEAR}" } }
                tr { th { +"Admission number" }; td("mono") { +(app.admissionNumber ?: "") } }
                tr { th { +"Letter code" }; td("mono") { +LetterCodes.pretty(app.letter?.code ?: typed) } }
            }
        }
        p("muted small") { +"Compare these with the printed letter. If anything differs, the letter has been changed." }
    }
}
