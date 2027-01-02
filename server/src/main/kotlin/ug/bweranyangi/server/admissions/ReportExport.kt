package ug.bweranyangi.server.admissions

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
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.format.DateTimeFormatter
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.util.WorkbookUtil
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import ug.bweranyangi.shared.model.AdmissionsReport
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.school.School

/** The admissions report as tables (title, header, rows), shared by the PDF and the Excel file */
object ReportExport {
    class Table(val title: String, val note: String, val header: List<String>, val rows: List<List<String>>, val numeric: Set<Int>)

    fun tables(r: AdmissionsReport): List<Table> {
        val classHeader = listOf("Class", "Applied", "On time", "Late", "Walk-ins", "Admitted", "Confirmed (paid)", "Reported", "Waiting list", "Not admitted", "Places released", "Fees collected (UGX)")
        val classRows = (r.classes + r.total).map { c ->
            listOf(c.classLabel, c.applied, c.onTime, c.late, c.walkIns, c.admitted, c.confirmed, c.reported, c.waitlisted, c.notAdmitted, c.released)
                .map { it.toString() } + ParentMessages.ugx(c.feeCollectedUgx).removePrefix("UGX ")
        }
        return buildList {
            add(Table("Applications and places by class", "Confirmed = commitment fee received. Places released = admitted, then given up.", classHeader, classRows, (1..11).toSet()))
            r.grades.filter { it.rows.isNotEmpty() }.forEach { g ->
                add(Table("${g.classLabel} applicants by ${g.exam}", "", listOf(g.exam.replaceFirstChar { it.uppercase() }, "Applied", "Admitted"), g.rows.map { listOf(it.label, it.count.toString(), it.admitted.toString()) }, setOf(1, 2)))
            }
            if (r.notTakenUp.isNotEmpty()) add(
                Table(
                    "Places not taken up", "Offered = admitted, including places released later. Did not report = place confirmed, reporting day passed, not ticked in.",
                    listOf("Class", "Offered", "Confirmed (paid)", "Fee not paid", "Parent withdrew", "Other reason", "Still unpaid", "Did not report"),
                    r.notTakenUp.map { n -> listOf(n.classLabel, n.offered, n.confirmed, n.feeNotPaid, n.withdrew, n.otherReason, n.stillUnpaid, n.didNotReport).map { it.toString() } },
                    (1..7).toSet(),
                ),
            )
            val head = listOf("Applied", "Admitted", "Paid", "Reported")
            fun rows(list: List<ug.bweranyangi.shared.model.CountRow>) = list.map { listOf(it.label, it.count.toString(), it.admitted.toString(), it.confirmed.toString(), it.reported.toString()) }
            add(Table("Where applicants come from: districts", "The parent's district, most applications first. Paid = commitment fee received.", listOf("District") + head, rows(r.districts), (1..4).toSet()))
            if (r.primarySchools.isNotEmpty()) add(Table("S.1 applicants by primary school", "The 40 primary schools with the most S.1 applications.", listOf("Primary school") + head, rows(r.primarySchools), (1..4).toSet()))
            if (r.oLevelSchools.isNotEmpty()) add(Table("S.5 applicants by O-level school", "The 40 schools with the most S.5 applications.", listOf("O-level school") + head, rows(r.oLevelSchools), (1..4).toSet()))
            add(Table("All applications by previous school", "The 40 schools with the most applications, every class.", listOf("Previous school") + head, rows(r.schools), (1..4).toSet()))
        }
    }

    private fun printed(r: AdmissionsReport, by: String) =
        "Prepared " + DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(FollowUpService.KAMPALA).format(Instant.parse(r.generatedAt)) + " by $by"

    fun pdf(r: AdmissionsReport, by: String): ByteArray {
        val doc = Document(PageSize.A4.rotate(), 28f, 28f, 30f, 38f)
        val out = ByteArrayOutputStream()
        val writer = PdfWriter.getInstance(doc, out)
        val navy = Color(0x0B, 0x25, 0x59)
        val small = FontFactory.getFont(FontFactory.HELVETICA, 8f, Color.DARK_GRAY)
        writer.pageEvent = object : PdfPageEventHelper() {
            override fun onEndPage(w: PdfWriter, d: Document) {
                ColumnText.showTextAligned(w.directContent, Element.ALIGN_CENTER, Phrase("${School.NAME} • Admissions report ${r.intakeYear} • Page ${w.pageNumber}", small), (d.left() + d.right()) / 2, d.bottom() - 18f, 0f)
            }
        }
        doc.addTitle("Admissions report ${r.intakeYear}")
        doc.addAuthor(School.NAME)
        doc.open()
        val head = PdfPTable(floatArrayOf(1f, 9f)).apply { widthPercentage = 100f }
        val logo = ListBuilder.logo?.let { PdfPCell(Image.getInstance(it).apply { scaleToFit(48f, 48f) }, false) } ?: PdfPCell(Phrase(""))
        head.addCell(logo.apply { border = Rectangle.NO_BORDER; verticalAlignment = Element.ALIGN_MIDDLE })
        head.addCell(
            PdfPCell(
                Paragraph().apply {
                    add(Chunk(School.NAME.uppercase() + "\n", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15f, navy)))
                    add(Chunk("Admissions report, ${r.intakeYear} intake\n", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11f, Color.DARK_GRAY)))
                    add(Chunk(printed(r, by), FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.DARK_GRAY)))
                },
            ).apply { border = Rectangle.NO_BORDER; verticalAlignment = Element.ALIGN_MIDDLE },
        )
        doc.add(head)
        val body = FontFactory.getFont(FontFactory.HELVETICA, 9f)
        val headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9f, navy)
        tables(r).forEach { t ->
            doc.add(Paragraph(t.title, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12f, navy)).apply { setSpacingBefore(12f) })
            if (t.note.isNotEmpty()) doc.add(Paragraph(t.note, FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.DARK_GRAY)).apply { setSpacingAfter(4f) })
            val widths = t.header.mapIndexed { i, _ -> if (i == 0) 3.2f else 1.2f }.toFloatArray()
            val table = PdfPTable(widths).apply { widthPercentage = if (t.header.size <= 3) 60f else 100f; horizontalAlignment = Element.ALIGN_LEFT; headerRows = 1 }
            t.header.forEachIndexed { i, h ->
                table.addCell(PdfPCell(Phrase(h, headFont)).apply {
                    backgroundColor = Color(0xE8, 0xED, 0xF7); borderColor = Color(0x9A, 0xA6, 0xBD); setPadding(4f)
                    horizontalAlignment = if (i in t.numeric) Element.ALIGN_RIGHT else Element.ALIGN_LEFT
                })
            }
            t.rows.forEachIndexed { ri, row ->
                val last = t.title.startsWith("Applications and places") && ri == t.rows.lastIndex
                row.forEachIndexed { i, v ->
                    table.addCell(PdfPCell(Phrase(v, if (last) FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9f) else body)).apply {
                        borderColor = Color(0x9A, 0xA6, 0xBD); setPadding(3.5f)
                        if (ri % 2 == 1) backgroundColor = Color(0xF6, 0xF8, 0xFC)
                        horizontalAlignment = if (i in t.numeric) Element.ALIGN_RIGHT else Element.ALIGN_LEFT
                    })
                }
            }
            if (t.rows.isEmpty()) table.addCell(PdfPCell(Phrase("No applications yet", body)).apply { colspan = t.header.size })
            doc.add(table)
        }
        doc.close()
        return out.toByteArray()
    }

    fun xlsx(r: AdmissionsReport, by: String): ByteArray = XSSFWorkbook().use { wb ->
        val bold = wb.createFont().apply { bold = true }
        val headStyle = wb.createCellStyle().apply {
            setFont(bold); fillForegroundColor = IndexedColors.PALE_BLUE.index; fillPattern = FillPatternType.SOLID_FOREGROUND
        }
        val titleStyle = wb.createCellStyle().apply { setFont(wb.createFont().apply { this.bold = true; fontHeightInPoints = 13 }) }
        tables(r).forEach { t ->
            val sheet = wb.createSheet(WorkbookUtil.createSafeSheetName(t.title.take(31)))
            var n = 0
            sheet.createRow(n++).createCell(0).apply { setCellValue("${School.NAME}: ${t.title}"); cellStyle = titleStyle }
            sheet.createRow(n++).createCell(0).setCellValue(printed(r, by) + if (t.note.isNotEmpty()) ". ${t.note}" else "")
            n++
            sheet.createRow(n++).let { row -> t.header.forEachIndexed { i, h -> row.createCell(i).apply { setCellValue(h); cellStyle = headStyle } } }
            t.rows.forEach { values ->
                val row = sheet.createRow(n++)
                values.forEachIndexed { i, v ->
                    val num = if (i in t.numeric) v.replace(",", "").toDoubleOrNull() else null
                    if (num != null) row.createCell(i).setCellValue(num) else row.createCell(i).setCellValue(v)
                }
            }
            sheet.createFreezePane(1, 4)
            t.header.indices.forEach { sheet.setColumnWidth(it, if (it == 0) 32 * 256 else 14 * 256) }
        }
        ByteArrayOutputStream().also { wb.write(it) }.toByteArray()
    }
}
