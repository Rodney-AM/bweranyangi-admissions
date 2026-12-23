package ug.bweranyangi.server.admissions

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.lowagie.text.Chunk
import com.lowagie.text.Document
import com.lowagie.text.Element
import com.lowagie.text.Font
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
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.FeeWhen
import ug.bweranyangi.shared.model.LetterCodes
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.SchoolDocumentKind
import ug.bweranyangi.shared.model.SchoolLevel
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School

/**
 * The admission pack, printed by the Admissions Office once the commitment fee is recorded and collected by the parent:
 * the admission letter (with its QR code), then the fees structure and the requirements list for her level.
 *
 * The letter code is made the first time the letter is printed and then kept. The QR code opens PUBLIC_URL/verify/CODE,
 * which says whether the letter is genuine and whether the place still stands.
 */
object AdmissionLetters {
    private val random = SecureRandom()
    private val navy = Color(0x0B, 0x25, 0x59)
    private val crimson = Color(0x9D, 0x20, 0x3C)
    private val line = Color(0x9A, 0xA6, 0xBD)
    private val shade = Color(0xE8, 0xED, 0xF7)

    private val body: Font get() = FontFactory.getFont(FontFactory.HELVETICA, 10.5f)
    private val bold: Font get() = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10.5f)
    private val heading: Font get() = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11f, navy)

    /** A new letter code: 10 characters, about 10^15 possibilities, so codes cannot be guessed */
    fun newCode(): String = (1..10).map { LetterCodes.ALPHABET[random.nextInt(LetterCodes.ALPHABET.length)] }.joinToString("")

    fun verifyUrl(publicUrl: String, code: String) = publicUrl.trimEnd('/') + "/verify/" + LetterCodes.normalise(code)

    /** Address of the check page without the code, for typing by hand */
    fun verifyHome(publicUrl: String) = publicUrl.trimEnd('/').removePrefix("https://").removePrefix("http://") + "/verify"

    /** A letter is printed only once the commitment fee is recorded, and not after the place is released */
    fun canIssue(app: Application) =
        app.status == ApplicationStatus.Admitted && app.commitmentFee?.received == true && app.released == null && app.admissionNumber != null

    /** What the check page says about a letter */
    enum class Standing { Confirmed, AwaitingFee, Reported, NotValid }

    fun standing(app: Application): Standing = when {
        app.status != ApplicationStatus.Admitted || app.released != null -> Standing.NotValid
        app.reported -> Standing.Reported
        app.placeConfirmed -> Standing.Confirmed
        else -> Standing.AwaitingFee
    }

    // ---------------------------------------------------------------- documents

    /** Admission packs, one learner after another: letter, fees structure, requirements list */
    fun pdf(apps: List<Application>, settings: AdmissionSettings, publicUrl: String, logo: ByteArray?): ByteArray =
        document(if (apps.size == 1) "Admission letter - ${apps[0].learner.fullName}" else "Admission letters", publicUrl) { pdf ->
            if (apps.isEmpty()) pdf.add(Paragraph("No admission letters to print: no learner in this class has her commitment fee recorded yet.", body))
            apps.forEachIndexed { i, app ->
                if (i > 0) pdf.newPage()
                letter(pdf, app, settings, publicUrl, logo)
                val level = SchoolLevel.of(app.entryClass)
                if (settings.fees.isFilledFor(level)) { pdf.newPage(); fees(pdf, settings, level, logo) }
                if (settings.requirements.isFilledFor(level)) { pdf.newPage(); requirements(pdf, settings, level, logo) }
            }
        }

    /** The fees structure or the requirements list on its own */
    fun documentPdf(kind: SchoolDocumentKind, level: SchoolLevel, settings: AdmissionSettings, logo: ByteArray?): ByteArray =
        document("${kind.title} - ${level.short}", null) { pdf ->
            when (kind) {
                SchoolDocumentKind.Fees -> fees(pdf, settings, level, logo)
                SchoolDocumentKind.Requirements -> requirements(pdf, settings, level, logo)
            }
        }

    private fun document(title: String, publicUrl: String?, content: (Document) -> Unit): ByteArray {
        val out = ByteArrayOutputStream()
        val pdf = Document(PageSize.A4, 54f, 54f, 40f, 54f)
        val writer = PdfWriter.getInstance(pdf, out)
        val small = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Color.GRAY)
        writer.pageEvent = object : PdfPageEventHelper() {
            override fun onEndPage(w: PdfWriter, d: Document) {
                val text = "${School.NAME} • ${School.POSTAL} • Tel ${School.PHONE}" + (publicUrl?.let { " • Check admission letters at ${verifyHome(it)}" } ?: "")
                ColumnText.showTextAligned(w.directContent, Element.ALIGN_CENTER, Phrase(text, small), (d.left() + d.right()) / 2, d.bottom() - 22f, 0f)
            }
        }
        pdf.addTitle(title)
        pdf.addAuthor(School.NAME)
        pdf.open()
        content(pdf)
        pdf.close()
        return out.toByteArray()
    }

    /** The school letterhead with a navy rule under it */
    private fun letterhead(pdf: Document, logo: ByteArray?) {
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
    }

    private fun title(pdf: Document, text: String, sub: String?) {
        pdf.add(Paragraph(text.uppercase(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13f, navy)).apply { alignment = Element.ALIGN_CENTER })
        sub?.let { pdf.add(Paragraph(it, FontFactory.getFont(FontFactory.HELVETICA, 10f, Color.DARK_GRAY)).apply { alignment = Element.ALIGN_CENTER }) }
        pdf.add(Paragraph(" ", FontFactory.getFont(FontFactory.HELVETICA, 6f)))
    }

    // ---------------------------------------------------------------- the letter

    private fun letter(pdf: Document, app: Application, s: AdmissionSettings, publicUrl: String, logo: ByteArray?) {
        val letterInfo = app.letter ?: error("No letter code")
        val code = letterInfo.code
        val name = app.learner.fullName.trim().replace(Regex("\\s+"), " ")
        val cls = app.entryClass.label
        val year = Admissions.INTAKE_YEAR
        val level = SchoolLevel.of(app.entryClass)

        letterhead(pdf, logo)
        val refs = PdfPTable(floatArrayOf(6f, 4f)).apply { widthPercentage = 100f; setSpacingAfter(10f) }
        refs.addCell(
            PdfPCell(
                Paragraph().apply {
                    add(Chunk("Admission number: ", body)); add(Chunk((app.admissionNumber ?: "") + "\n", bold))
                    add(Chunk("Reference: ", body)); add(Chunk(app.id, body))
                },
            ).apply { border = Rectangle.NO_BORDER },
        )
        refs.addCell(PdfPCell(Phrase("Date: ${ParentMessages.longDate(letterInfo.issuedAt.take(10))}", body)).apply { border = Rectangle.NO_BORDER; horizontalAlignment = Element.ALIGN_RIGHT })
        pdf.add(refs)

        pdf.add(Paragraph("Dear ${app.guardian.fullName.trim()},", body).apply { setSpacingAfter(8f) })
        pdf.add(Paragraph("RE: ADMISSION OF ${name.uppercase()} TO $cls ($year)", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11.5f, navy)).apply { setSpacingAfter(8f) })
        pdf.add(
            Paragraph(
                "We are pleased to confirm that $name has been admitted to $cls at ${School.NAME} for the $year academic year, " +
                    "with admission number ${app.admissionNumber}. ${School.SHORT_NAME} is a full boarding school, so she will stay at school during term.",
                body,
            ).apply { setSpacingAfter(8f); alignment = Element.ALIGN_JUSTIFIED },
        )

        val r = s.reportingFor(app.entryClass)
        pdf.add(Paragraph("1. Reporting day", heading).apply { setSpacingAfter(3f) })
        pdf.add(
            Paragraph(
                if (r.date.isNotBlank()) "Please bring her to school on ${ParentMessages.longDate(r.date)}, ${r.time}." else "The school will tell you the reporting date by SMS and email.",
                body,
            ).apply { setSpacingAfter(8f) },
        )

        val fees = s.fees.isFilledFor(level)
        val reqs = s.requirements.isFilledFor(level)
        pdf.add(Paragraph("2. School fees", heading).apply { setSpacingAfter(3f) })
        pdf.add(
            Paragraph(
                (if (fees) "The ${s.fees.year} fees structure for ${level.short} is attached. " else "The school will give you the fees structure. ") +
                    s.fees.paymentNote.trim(),
                body,
            ).apply { setSpacingAfter(8f); alignment = Element.ALIGN_JUSTIFIED },
        )

        pdf.add(Paragraph("3. What to bring on reporting day", heading).apply { setSpacingAfter(3f) })
        val bring = buildList {
            add("This admission letter")
            // The commitment fee is settled before the letter is collected, so the letter does not mention it
            addAll(r.whatToBring.filterNot { it.contains("commitment fee", ignoreCase = true) })
            if (reqs && r.whatToBring.none { it.contains("requirements list", ignoreCase = true) }) add("The items on the attached requirements list")
            if (app.guardian.idPending) add("The parent's National ID or passport (not yet given to the school)")
        }.distinct()
        bring.forEach { pdf.add(Paragraph("   •  $it", body)) }

        // Signature and QR code
        val foot = PdfPTable(floatArrayOf(6.2f, 3.8f)).apply { widthPercentage = 100f; setSpacingBefore(14f); keepTogether = true }
        foot.addCell(
            PdfPCell(
                Paragraph().apply {
                    add(Chunk("Yours faithfully,\n\n\n", body))
                    add(Chunk("______________________________\n", body))
                    add(Chunk(School.HEADTEACHER + "\n", bold))
                    add(Chunk("Head Teacher\n\n", body))
                    val enclosed = listOfNotNull(if (fees) "Fees structure ${s.fees.year} (${level.short})" else null, if (reqs) "Requirements list (${level.short})" else null)
                    if (enclosed.isNotEmpty()) add(Chunk("Enclosed: " + enclosed.joinToString("; "), FontFactory.getFont(FontFactory.HELVETICA, 9f, Color.DARK_GRAY)))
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

    // ---------------------------------------------------------------- fees structure

    private fun fees(pdf: Document, s: AdmissionSettings, level: SchoolLevel, logo: ByteArray?) {
        val f = s.fees
        letterhead(pdf, logo)
        title(pdf, "Fees structure ${f.year}", level.label)
        val items = f.itemsFor(level)
        if (items.isEmpty()) {
            pdf.add(Paragraph("The fees structure for ${level.short} has not been filled in yet. Please ask the school office.", body))
            return
        }
        FeeWhen.entries.forEach { w ->
            val part = items.filter { it.whenPaid == w }
            if (part.isEmpty()) return@forEach
            pdf.add(Paragraph(w.label, heading).apply { setSpacingAfter(3f) })
            val t = PdfPTable(floatArrayOf(7f, 3f)).apply { widthPercentage = 100f; setSpacingAfter(8f) }
            t.addCell(cell("Item", bold, shade)); t.addCell(cell("Amount (UGX)", bold, shade, right = true))
            part.forEach { t.addCell(cell(it.name, body)); t.addCell(cell(money(it.amount(level)), body, right = true)) }
            t.addCell(cell("Total", bold)); t.addCell(cell(money(f.total(level, w)), bold, right = true))
            pdf.add(t)
        }
        val summary = PdfPTable(floatArrayOf(7f, 3f)).apply { widthPercentage = 100f; setSpacingAfter(10f) }
        val big = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11f, navy)
        summary.addCell(cell("A new learner pays in her first term", big, shade))
        summary.addCell(cell("UGX " + money(f.firstTerm(level)), big, shade, right = true))
        if (f.total(level, FeeWhen.EveryTerm) > 0 && f.firstTerm(level) != f.total(level, FeeWhen.EveryTerm)) {
            summary.addCell(cell("Each term after that", bold)); summary.addCell(cell("UGX " + money(f.total(level, FeeWhen.EveryTerm)), bold, right = true))
        }
        pdf.add(summary)

        pdf.add(Paragraph("How to pay", heading).apply { setSpacingAfter(3f) })
        pdf.add(Paragraph(f.paymentNote.trim(), body).apply { setSpacingAfter(4f); alignment = Element.ALIGN_JUSTIFIED })
        f.accounts.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { pdf.add(Paragraph("   •  $it", bold)) }
        pdf.add(Paragraph("Write the learner's name and admission number on every bank slip.", body).apply { setSpacingBefore(4f) })
        f.notes.trim().takeIf { it.isNotEmpty() }?.let { pdf.add(Paragraph(it, body).apply { setSpacingBefore(8f); alignment = Element.ALIGN_JUSTIFIED }) }
        signature(pdf)
    }

    // ---------------------------------------------------------------- requirements list

    private fun requirements(pdf: Document, s: AdmissionSettings, level: SchoolLevel, logo: ByteArray?) {
        val req = s.requirements
        letterhead(pdf, logo)
        title(pdf, "Requirements list", "${level.label}, ${Admissions.INTAKE_YEAR}")
        val groups = req.groupedFor(level)
        if (groups.isEmpty()) {
            pdf.add(Paragraph("The requirements list for ${level.short} has not been filled in yet. Please ask the school office.", body))
            return
        }
        req.notes.trim().takeIf { it.isNotEmpty() }?.let { pdf.add(Paragraph(it, body).apply { setSpacingAfter(8f) }) }
        groups.forEach { (group, items) ->
            pdf.add(Paragraph(group, heading).apply { setSpacingAfter(3f) })
            val t = PdfPTable(floatArrayOf(0.8f, 6.2f, 2f, 1f)).apply { widthPercentage = 100f; setSpacingAfter(8f); headerRows = 1 }
            listOf("No.", "Item", "Quantity", "Tick").forEachIndexed { i, h -> t.addCell(cell(h, bold, shade, right = i == 2)) }
            items.forEachIndexed { i, it ->
                t.addCell(cell("${i + 1}", body)); t.addCell(cell(it.item, body)); t.addCell(cell(it.quantity, body, right = true)); t.addCell(cell("", body))
            }
            pdf.add(t)
        }
        pdf.add(Paragraph("Tick each item as you pack it. The school checks the items on reporting day.", FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 9.5f, Color.DARK_GRAY)))
        signature(pdf)
    }

    private fun signature(pdf: Document) {
        pdf.add(
            Paragraph().apply {
                setSpacingBefore(18f)
                add(Chunk("______________________________\n", body))
                add(Chunk(School.HEADTEACHER + ", Head Teacher", bold))
            },
        )
    }

    private fun cell(text: String, font: Font, bg: Color? = null, right: Boolean = false) = PdfPCell(Phrase(text, font)).apply {
        borderColor = line; setPadding(4f)
        bg?.let { backgroundColor = it }
        if (right) horizontalAlignment = Element.ALIGN_RIGHT
    }

    private fun money(amount: Long) = ParentMessages.ugx(amount).removePrefix("UGX ")

    /** The QR code as a PNG (black on white, quiet border) */
    fun qrPng(text: String, size: Int = 360): ByteArray {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q, EncodeHintType.MARGIN to 2))
        val img = BufferedImage(m.width, m.height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until m.height) for (x in 0 until m.width) img.setRGB(x, y, if (m[x, y]) 0x000000 else 0xFFFFFF)
        return ByteArrayOutputStream().also { javax.imageio.ImageIO.write(img, "png", it) }.toByteArray()
    }
}
