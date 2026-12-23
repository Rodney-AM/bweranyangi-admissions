package ug.bweranyangi.server.admissions

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.lowagie.text.Chunk
import com.lowagie.text.Document
import com.lowagie.text.Element
import com.lowagie.text.FontFactory
import com.lowagie.text.Image
import com.lowagie.text.PageSize
import com.lowagie.text.Paragraph
import com.lowagie.text.Phrase
import com.lowagie.text.Rectangle
import com.lowagie.text.pdf.ColumnText
import com.lowagie.text.pdf.PdfPCell
import com.lowagie.text.pdf.PdfPTable
import com.lowagie.text.pdf.PdfPageEventHelper
import com.lowagie.text.pdf.PdfWriter
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import ug.bweranyangi.shared.model.AdmissionSettings
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.LetterCodes
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.school.School

/**
 * Admission letters. Each admitted learner gets a letter code on admission; the letter (PDF) is made from the record
 * whenever it is opened, so it always shows the current fee and reporting details. The QR code on it opens
 * PUBLIC_URL/verify/CODE, which says whether the letter is genuine and whether the place still stands.
 */
object AdmissionLetters {
    private val random = SecureRandom()
    private val navy = Color(0x0B, 0x25, 0x59)
    private val crimson = Color(0x9D, 0x20, 0x3C)

    /** A new letter code: 10 characters, about 10^15 possibilities, so codes cannot be guessed */
    fun newCode(): String = (1..10).map { LetterCodes.ALPHABET[random.nextInt(LetterCodes.ALPHABET.length)] }.joinToString("")

    fun verifyUrl(publicUrl: String, code: String) = publicUrl.trimEnd('/') + "/verify/" + LetterCodes.normalise(code)

    /** Address of the check page without the code, for typing by hand */
    fun verifyHome(publicUrl: String) = publicUrl.trimEnd('/').removePrefix("https://").removePrefix("http://") + "/verify"

    /** The parent's download address (no sign-in): signed with the server's key, so it cannot be made up */
    fun parentUrl(publicUrl: String, app: Application): String? {
        val code = app.letter?.code ?: return null
        return publicUrl.trimEnd('/') + "/letter/${app.id}.pdf?k=" + PrintTokens.letterKey(app.id, code)
    }

    /** A letter can be given out for an admitted learner whose place has not been released */
    fun canIssue(app: Application) = app.status == ApplicationStatus.Admitted && app.released == null && app.admissionNumber != null

    /** What the check page says about a letter */
    enum class Standing { Confirmed, AwaitingFee, Reported, NotValid }

    fun standing(app: Application): Standing = when {
        app.status != ApplicationStatus.Admitted || app.released != null -> Standing.NotValid
        app.reported -> Standing.Reported
        app.placeConfirmed -> Standing.Confirmed
        else -> Standing.AwaitingFee
    }

    // ---------------------------------------------------------------- PDF

    /** One letter, or a class's letters one per page */
    fun pdf(apps: List<Application>, settings: AdmissionSettings, publicUrl: String, logo: ByteArray?): ByteArray {
        val out = ByteArrayOutputStream()
        val pdf = Document(PageSize.A4, 54f, 54f, 40f, 54f)
        val writer = PdfWriter.getInstance(pdf, out)
        val small = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Color.GRAY)
        writer.pageEvent = object : PdfPageEventHelper() {
            override fun onEndPage(w: PdfWriter, d: Document) {
                ColumnText.showTextAligned(
                    w.directContent, Element.ALIGN_CENTER,
                    Phrase("Made by the ${School.SHORT_NAME} admissions system. Check any letter at ${verifyHome(publicUrl)}", small),
                    (d.left() + d.right()) / 2, d.bottom() - 22f, 0f,
                )
            }
        }
        pdf.addTitle(if (apps.size == 1) "Admission letter - ${apps[0].learner.fullName}" else "Admission letters")
        pdf.addAuthor(School.NAME)
        pdf.open()
        if (apps.isEmpty()) pdf.add(Paragraph("No admission letters: no admitted learners with a place in this class.", FontFactory.getFont(FontFactory.HELVETICA, 11f)))
        apps.forEachIndexed { i, app ->
            if (i > 0) pdf.newPage()
            letter(pdf, app, settings, publicUrl, logo)
        }
        pdf.close()
        return out.toByteArray()
    }

    private fun letter(pdf: Document, app: Application, s: AdmissionSettings, publicUrl: String, logo: ByteArray?) {
        val letterInfo = app.letter ?: error("No letter code")
        val code = letterInfo.code
        val body = FontFactory.getFont(FontFactory.HELVETICA, 10.5f)
        val bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10.5f)
        val name = app.learner.fullName.trim().replace(Regex("\\s+"), " ")
        val cls = app.entryClass.label
        val year = Admissions.INTAKE_YEAR
        val issued = letterInfo.issuedAt.take(10)

        // Letterhead
        val head = PdfPTable(floatArrayOf(1.5f, 8.5f)).apply { widthPercentage = 100f }
        head.addCell((logo?.let { PdfPCell(Image.getInstance(it).apply { scaleToFit(56f, 56f) }, false) } ?: PdfPCell(Phrase(""))).apply {
            border = Rectangle.NO_BORDER; verticalAlignment = Element.ALIGN_MIDDLE; paddingRight = 10f
        })
        head.addCell(
            PdfPCell(
                Paragraph().apply {
                    add(Chunk(School.NAME.uppercase() + "\n", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15f, navy)))
                    add(Chunk("${School.POSTAL} • Tel ${School.PHONE} • ${School.EMAIL}\n", FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.DARK_GRAY)))
                    add(Chunk("“${School.MOTTO}”", FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8.5f, crimson)))
                },
            ).apply { border = Rectangle.NO_BORDER; verticalAlignment = Element.ALIGN_MIDDLE },
        )
        pdf.add(head)
        val rule = PdfPTable(1).apply { widthPercentage = 100f; setSpacingAfter(10f) }
        rule.addCell(PdfPCell(Phrase(" ", FontFactory.getFont(FontFactory.HELVETICA, 1f))).apply { border = Rectangle.BOTTOM; borderWidthBottom = 2.5f; borderColorBottom = navy })
        pdf.add(rule)

        // Reference block
        val refs = PdfPTable(floatArrayOf(6f, 4f)).apply { widthPercentage = 100f; setSpacingAfter(10f) }
        refs.addCell(
            PdfPCell(
                Paragraph().apply {
                    add(Chunk("Admission number: ", body)); add(Chunk((app.admissionNumber ?: "") + "\n", bold))
                    add(Chunk("Reference: ", body)); add(Chunk(app.id, body))
                },
            ).apply { border = Rectangle.NO_BORDER },
        )
        refs.addCell(PdfPCell(Phrase("Date: ${ParentMessages.longDate(issued)}", body)).apply { border = Rectangle.NO_BORDER; horizontalAlignment = Element.ALIGN_RIGHT })
        pdf.add(refs)

        pdf.add(Paragraph("Dear ${app.guardian.fullName.trim()},", body).apply { setSpacingAfter(8f) })
        pdf.add(Paragraph("RE: ADMISSION OF ${name.uppercase()} TO $cls ($year)", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11.5f, navy)).apply { setSpacingAfter(8f) })
        pdf.add(
            Paragraph(
                "We are pleased to inform you that $name has been admitted to $cls at ${School.NAME} for the $year academic year. " +
                    "Bweranyangi is a full boarding school, so she will stay at school during term.",
                body,
            ).apply { setSpacingAfter(8f); alignment = Element.ALIGN_JUSTIFIED },
        )

        // Commitment fee
        pdf.add(Paragraph("1. Commitment fee", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11f, navy)).apply { setSpacingAfter(3f) })
        val fee = app.commitmentFee
        if (fee?.received == true) {
            pdf.add(
                Paragraph(
                    "Received with thanks: " + listOfNotNull(
                        ParentMessages.ugx(fee.amountPaidUgx ?: fee.amountUgx),
                        fee.paidOn?.let { "paid on ${ParentMessages.longDate(it)}" },
                        fee.receiptNumber?.let { "slip number $it" },
                    ).joinToString(", ") + ". Her place is confirmed.",
                    body,
                ).apply { setSpacingAfter(8f) },
            )
        } else {
            val rows = buildList {
                add("Amount" to (fee?.takeIf { it.amountUgx > 0 }?.let { ParentMessages.ugx(it.amountUgx) } ?: "Please ask the school office"))
                add("Pay by" to (fee?.let { ParentMessages.longDate(it.dueDate) } ?: "Please ask the school office"))
                if (s.accountNumber.isNotBlank()) {
                    add("Bank" to s.bankName); add("Account name" to s.accountName); add("Account number" to s.accountNumber)
                    if (s.branch.isNotBlank()) add("Branch" to s.branch)
                }
                add("Payment reference" to listOfNotNull(name, app.admissionNumber).joinToString(", "))
            }
            pdf.add(details(rows, body, bold))
            pdf.add(Paragraph(Admissions.COMMITMENT_FEE_POLICY + " If it is not paid by the deadline, the place may be offered to another applicant.", body).apply { setSpacingAfter(8f); alignment = Element.ALIGN_JUSTIFIED })
        }

        // Reporting
        val r = s.reportingFor(app.entryClass)
        pdf.add(Paragraph("2. Reporting day", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11f, navy)).apply { setSpacingAfter(3f) })
        pdf.add(
            Paragraph(
                if (r.date.isNotBlank()) "Please bring her to school on ${ParentMessages.longDate(r.date)}, ${r.time}." else "The school will tell you the reporting date by SMS and email.",
                body,
            ).apply { setSpacingAfter(4f) },
        )
        val bring = buildList {
            add("This admission letter")
            addAll(r.whatToBring)
            if (app.guardian.idPending) add("The parent's National ID or passport (not yet given to the school)")
        }.distinct()
        pdf.add(Paragraph("Please bring:", body))
        bring.forEach { pdf.add(Paragraph("   •  $it", body)) }

        // Signature and QR code
        val foot = PdfPTable(floatArrayOf(6.2f, 3.8f)).apply { widthPercentage = 100f; setSpacingBefore(14f); keepTogether = true }
        foot.addCell(
            PdfPCell(
                Paragraph().apply {
                    add(Chunk("Yours faithfully,\n\n\n", body))
                    add(Chunk("______________________________\n", body))
                    add(Chunk(School.HEADTEACHER + "\n", bold))
                    add(Chunk("Head Teacher", body))
                },
            ).apply { border = Rectangle.NO_BORDER; verticalAlignment = Element.ALIGN_BOTTOM },
        )
        val qr = Image.getInstance(qrPng(verifyUrl(publicUrl, code))).apply { scaleToFit(96f, 96f); alignment = Element.ALIGN_CENTER }
        foot.addCell(
            PdfPCell().apply {
                border = Rectangle.BOX; borderColor = navy; borderWidth = 1f; setPadding(6f)
                addElement(qr)
                addElement(Paragraph("Is this letter genuine?", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, navy)).apply { alignment = Element.ALIGN_CENTER })
                addElement(Paragraph("Scan the code, or go to ${verifyHome(publicUrl)} and enter", FontFactory.getFont(FontFactory.HELVETICA, 7.5f)).apply { alignment = Element.ALIGN_CENTER })
                addElement(Paragraph(LetterCodes.pretty(code), FontFactory.getFont(FontFactory.COURIER_BOLD, 11f, crimson)).apply { alignment = Element.ALIGN_CENTER })
            },
        )
        pdf.add(foot)
    }

    private fun details(rows: List<Pair<String, String>>, body: com.lowagie.text.Font, bold: com.lowagie.text.Font) =
        PdfPTable(floatArrayOf(3f, 7f)).apply {
            widthPercentage = 92f; horizontalAlignment = Element.ALIGN_LEFT; setSpacingAfter(4f)
            rows.forEach { (k, v) ->
                addCell(PdfPCell(Phrase(k, body)).apply { border = Rectangle.NO_BORDER; setPadding(2f) })
                addCell(PdfPCell(Phrase(v, bold)).apply { border = Rectangle.NO_BORDER; setPadding(2f) })
            }
        }

    /** The QR code as a PNG (black on white, quiet border) */
    fun qrPng(text: String, size: Int = 360): ByteArray {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q, EncodeHintType.MARGIN to 2))
        val img = BufferedImage(m.width, m.height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until m.height) for (x in 0 until m.width) img.setRGB(x, y, if (m[x, y]) 0x000000 else 0xFFFFFF)
        return ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
    }
}
