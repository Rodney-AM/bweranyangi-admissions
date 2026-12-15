package ug.bweranyangi.server.notify

import ug.bweranyangi.shared.model.EmailPart
import ug.bweranyangi.shared.model.ParentEmail
import ug.bweranyangi.shared.school.School

/**
 * Lays out a parent email as HTML that looks the same in Gmail, Outlook and phone mail apps:
 * a single 600-pixel column built from tables with inline styles (mail apps ignore style sheets),
 * even spacing between parts, and label / value rows in two aligned columns.
 */
object EmailHtml {
    private const val NAVY = "#282162"
    private const val CRIMSON = "#9D203C"
    private const val INK = "#1F1B3A"
    private const val SOFT = "#5F5B78"
    private const val LINE = "#E4E2F0"
    private const val PAGE = "#F4F3F9"
    private const val FONT = "font-family:Arial,Helvetica,sans-serif;"

    /** The school badge travels inside the email (not as a link), so it shows even when a mail app blocks web pictures */
    const val BADGE_ID = "school-badge"

    /** The badge for emails: 160 pixels, shown at 80 (sharp on phones) */
    val badge: ByteArray by lazy {
        EmailHtml::class.java.getResourceAsStream("/static/brand/email-badge.png")?.use { it.readBytes() } ?: ByteArray(0)
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Text with line breaks kept */
    private fun para(s: String) = esc(s).replace("\n", "<br>")

    /** [badgeSrc]: "cid:school-badge" when sent; a web address or data link only for previews */
    fun render(email: ParentEmail, badgeSrc: String? = "cid:$BADGE_ID"): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        append("<title>").append(esc(email.subject)).append("</title></head>")
        append("<body style=\"margin:0;padding:0;background:$PAGE;\">")
        // Preview line shown by mail apps next to the subject
        append("<div style=\"display:none;max-height:0;overflow:hidden;\">").append(esc(email.subject)).append("</div>")
        append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:$PAGE;\"><tr><td align=\"center\" style=\"padding:24px 12px;\">")
        append("<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" style=\"width:100%;max-width:600px;background:#FFFFFF;border-radius:10px;overflow:hidden;\">")

        // Header: the school badge, name and office, centred, on white (the badge's colours show best on white)
        append("<tr><td align=\"center\" style=\"padding:26px 28px 18px 28px;\">")
        if (badgeSrc != null) {
            append("<img src=\"").append(esc(badgeSrc)).append("\" width=\"80\" height=\"80\" alt=\"").append(esc(School.NAME)).append(" badge\" ")
            append("style=\"display:block;width:80px;height:80px;border:0;outline:none;text-decoration:none;margin:0 auto 12px auto;\">")
        }
        append("<div style=\"${FONT}color:$NAVY;font-size:20px;font-weight:bold;line-height:26px;\">").append(esc(School.NAME)).append("</div>")
        append("<div style=\"${FONT}color:$CRIMSON;font-size:12px;font-weight:bold;letter-spacing:2px;line-height:20px;padding-top:4px;\">ADMISSIONS OFFICE</div>")
        append("</td></tr>")
        append("<tr><td style=\"height:5px;background:$NAVY;font-size:0;line-height:0;\">&nbsp;</td></tr>")
        append("<tr><td style=\"height:3px;background:$CRIMSON;font-size:0;line-height:0;\">&nbsp;</td></tr>")

        // Body: the matter in bold, then the letter
        append("<tr><td style=\"padding:28px 28px 8px 28px;\">")
        append("<div style=\"${FONT}color:$NAVY;font-size:17px;font-weight:bold;line-height:24px;margin:0 0 18px 0;\">").append(para(email.title)).append("</div>")
        block(para(email.greeting), bottom = 16)
        email.parts.forEach { part ->
            when (part) {
                is EmailPart.Paragraph -> block(para(part.text), bold = part.strong)
                is EmailPart.Heading -> append(
                    "<div style=\"${FONT}color:$NAVY;font-size:16px;font-weight:bold;line-height:22px;padding:8px 0 10px 0;\">" +
                        para(part.text) + "</div>",
                )
                is EmailPart.Details -> details(part.rows)
                is EmailPart.Bullets -> bullets(part.items)
                is EmailPart.Note -> append(
                    "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 18px 0;\"><tr>" +
                        "<td style=\"background:#FDF2F4;border-left:4px solid $CRIMSON;padding:12px 16px;${FONT}color:$CRIMSON;font-size:15px;line-height:23px;\">" +
                        para(part.text) + "</td></tr></table>",
                )
                is EmailPart.Link -> append(
                    "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:4px 0 22px 0;\"><tr>" +
                        "<td style=\"background:$NAVY;border-radius:8px;\">" +
                        "<a href=\"${esc(part.url)}\" style=\"display:inline-block;padding:12px 22px;${FONT}color:#FFFFFF;font-size:15px;font-weight:bold;text-decoration:none;\">" +
                        esc(part.label) + "</a></td></tr></table>" +
                        "<div style=\"${FONT}color:$SOFT;font-size:12px;line-height:18px;margin:-12px 0 20px 0;word-break:break-all;\">" + esc(part.url) + "</div>",
                )
            }
        }
        append("</td></tr>")

        // Sign-off, as in a school letter
        append("<tr><td style=\"padding:4px 28px 26px 28px;\">")
        append("<div style=\"${FONT}color:$INK;font-size:15px;line-height:23px;margin:0 0 14px 0;\">").append(esc(ParentEmail.CLOSING)).append("</div>")
        append("<div style=\"${FONT}color:$INK;font-size:15px;line-height:23px;\">")
        append("<strong>").append(esc(ParentEmail.SIGN_OFF[0])).append("</strong><br>")
        append(esc(School.NAME)).append("<br>")
        append("<span style=\"color:$SOFT;\">").append(esc(School.POSTAL)).append("<br>")
        append("Tel: ").append(esc(School.PHONE)).append("<br>")
        append("Email: </span><a href=\"mailto:${esc(School.EMAIL)}\" style=\"color:$NAVY;\">").append(esc(School.EMAIL)).append("</a>")
        append("</div></td></tr>")
        // Footer
        append("<tr><td style=\"padding:14px 28px;background:$PAGE;border-top:1px solid $LINE;${FONT}color:$SOFT;font-size:12px;line-height:18px;\" align=\"center\">")
        append("This message was sent by the Admissions Office of ").append(esc(School.NAME)).append(". ")
        append("For any questions, please call ").append(esc(School.PHONE)).append(" or reply to this email.")
        append("</td></tr>")

        append("</table></td></tr></table></body></html>")
    }

    private fun StringBuilder.block(html: String, bold: Boolean = false, bottom: Int = 18) {
        append("<div style=\"${FONT}color:$INK;font-size:15px;line-height:23px;margin:0 0 ${bottom}px 0;${if (bold) "font-weight:bold;" else ""}\">")
        append(html).append("</div>")
    }

    /** A list with bullets that stay lined up when an item runs onto two lines */
    private fun StringBuilder.bullets(items: List<String>) {
        append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 18px 0;\">")
        items.forEach { item ->
            append("<tr>")
            append("<td width=\"22\" style=\"${FONT}color:$CRIMSON;font-size:15px;line-height:23px;vertical-align:top;padding:0 0 6px 4px;\">&#8226;</td>")
            append("<td style=\"${FONT}color:$INK;font-size:15px;line-height:23px;vertical-align:top;padding:0 0 6px 0;\">").append(para(item)).append("</td>")
            append("</tr>")
        }
        append("</table>")
    }

    /** Label / value rows in two columns that line up in every mail app */
    private fun StringBuilder.details(rows: List<Pair<String, String>>) {
        append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 18px 0;border:1px solid $LINE;border-radius:8px;\">")
        rows.forEachIndexed { i, (label, value) ->
            val top = if (i == 0) "" else "border-top:1px solid $LINE;"
            append("<tr>")
            append("<td width=\"38%\" style=\"${top}padding:10px 14px;${FONT}color:$SOFT;font-size:14px;line-height:20px;vertical-align:top;\">").append(para(label)).append("</td>")
            append("<td style=\"${top}padding:10px 14px;${FONT}color:$INK;font-size:15px;line-height:20px;font-weight:bold;vertical-align:top;\">").append(para(value)).append("</td>")
            append("</tr>")
        }
        append("</table>")
    }
}
