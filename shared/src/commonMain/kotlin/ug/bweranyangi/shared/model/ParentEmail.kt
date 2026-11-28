package ug.bweranyangi.shared.model

import ug.bweranyangi.shared.school.School

/**
 * An email to a parent, described once and shown two ways:
 * [text] - plain text (also what the office copies when sending by hand), one paragraph per line, no hand-made wrapping;
 * the server turns the same parts into a laid-out HTML email (see EmailHtml on the server).
 */
class ParentEmail(
    val subject: String,
    val greeting: String,
    val parts: List<EmailPart>,
) {
    /** Plain text: blank line between parts, "Label: value" rows, headings in capitals */
    val text: String
        get() = buildString {
            append(greeting).append("\n\n")
            parts.forEach { part ->
                when (part) {
                    is EmailPart.Paragraph -> append(part.text)
                    is EmailPart.Heading -> append(part.text.uppercase())
                    is EmailPart.Details -> append(part.rows.joinToString("\n") { (label, value) -> "$label: $value" })
                    is EmailPart.Note -> append(part.text)
                    is EmailPart.Link -> append("${part.label}: ${part.url}")
                }
                append("\n\n")
            }
            append(SIGN_OFF.joinToString("\n"))
        }

    companion object {
        val SIGN_OFF = listOf("Admissions Office", School.NAME, "Tel ${School.PHONE}", School.EMAIL)
    }
}

sealed interface EmailPart {
    /** A paragraph; [strong] = in bold */
    data class Paragraph(val text: String, val strong: Boolean = false) : EmailPart

    /** A section heading, e.g. "1. Pay the commitment fee at the bank" */
    data class Heading(val text: String) : EmailPart

    /** Label and value rows, lined up in two columns (reference, amount, bank details …) */
    data class Details(val rows: List<Pair<String, String>>) : EmailPart

    /** Something the parent must not miss, shown in a highlighted box */
    data class Note(val text: String) : EmailPart

    /** A link shown as a button */
    data class Link(val label: String, val url: String) : EmailPart
}
