package ug.bweranyangi.shared.model

import ug.bweranyangi.shared.school.School

/**
 * An email to a parent, described once and shown two ways:
 * [text] - plain text (also what the office copies when sending by hand), one paragraph per line, no hand-made wrapping;
 * the server turns the same parts into a laid-out HTML email (see EmailHtml on the server).
 *
 * Every email has the same shape, like a school letter: a title line naming the matter, "Dear <parent>,", the
 * paragraphs, then "Yours faithfully," and the Admissions Office signature.
 */
class ParentEmail(
    val subject: String,
    val greeting: String,
    val parts: List<EmailPart>,
    /** The bold line under the letterhead naming the matter; the subject when not given */
    val title: String = subject,
) {
    /** Plain text: blank line between parts, "Label: value" rows, headings in capitals */
    val text: String
        get() = buildString {
            append(title.uppercase()).append("\n\n")
            append(greeting).append("\n\n")
            parts.forEach { part ->
                when (part) {
                    is EmailPart.Paragraph -> append(part.text)
                    is EmailPart.Heading -> append(part.text.uppercase())
                    is EmailPart.Details -> {
                        val width = part.rows.maxOfOrNull { it.first.length } ?: 0
                        append(part.rows.joinToString("\n") { (label, value) -> "${"$label:".padEnd(width + 2)}$value" })
                    }
                    is EmailPart.Bullets -> append(part.items.joinToString("\n") { "  - $it" })
                    is EmailPart.Note -> append("Note: ").append(part.text)
                    is EmailPart.Link -> append("${part.label}: ${part.url}")
                }
                append("\n\n")
            }
            append(CLOSING).append("\n\n")
            append(SIGN_OFF.joinToString("\n"))
        }

    companion object {
        const val CLOSING = "Yours faithfully,"
        val SIGN_OFF = listOf("Admissions Office", School.NAME, School.POSTAL, "Tel: ${School.PHONE}", "Email: ${School.EMAIL}")

        private val CAPITALS = Regex(
            "\\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday|january|february|march|april|june|july|august|september|october|november|december|i)\\b",
        )

        /** "Dear Mr. Okello," from the name the parent gave */
        fun greeting(name: String): String = "Dear ${name.trim().replace(Regex("\\s+"), " ").ifEmpty { "Parent" }},"

        /**
         * Tidies text typed by the office for an email: one space between words, a capital at the start and a full
         * stop at the end. The SMS heading ("Bweranyangi Girls' S.S:") and an opening "Dear …," are taken off, as
         * the email has its own letterhead and greeting.
         */
        fun tidy(text: String): String {
            var t = text.trim().replace(Regex("[ \\t]+"), " ").replace(Regex(" *\\n *"), "\n")
            t = t.removePrefix(Sms.SIGN).trim()
            t = t.replace(Regex("^Dear [^,\\n]{1,60},\\s*", RegexOption.IGNORE_CASE), "")
            t = t.replace(Regex("\\s+([,.;:!?])"), "$1")
            // Days, months and "I" with capitals
            t = t.replace(CAPITALS) { m -> m.value.replaceFirstChar { it.uppercase() } }
            if (t.isEmpty()) return t
            t = t.replaceFirstChar { it.uppercase() }
            if (t.last() !in ".!?") t += "."
            return t
        }
    }
}

sealed interface EmailPart {
    /** A paragraph; [strong] = in bold */
    data class Paragraph(val text: String, val strong: Boolean = false) : EmailPart

    /** A section heading, e.g. "1. Pay the commitment fee" */
    data class Heading(val text: String) : EmailPart

    /** Label and value rows, lined up in two columns (reference, amount, bank details …) */
    data class Details(val rows: List<Pair<String, String>>) : EmailPart

    /** A list, one item per line, each with a bullet (what to bring …) */
    data class Bullets(val items: List<String>) : EmailPart

    /** Something the parent must not miss, shown in a highlighted box */
    data class Note(val text: String) : EmailPart

    /** A link shown as a button */
    data class Link(val label: String, val url: String) : EmailPart
}
