package ug.bweranyangi.server.admissions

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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.util.Base64
import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.ClientAnchor
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.PrintSetup
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.ss.util.WorkbookUtil
import org.apache.poi.util.Units
import org.apache.poi.xssf.usermodel.XSSFCellStyle
import org.apache.poi.xssf.usermodel.XSSFColor
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.poi.wp.usermodel.HeaderFooterType
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.TableWidthType
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import org.apache.poi.xwpf.usermodel.XWPFTableCell
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation
import ug.bweranyangi.shared.model.ListColumn
import ug.bweranyangi.shared.school.School

/**
 * Renders an admission list (see [ListBuilder]) as a print page, PDF, Word or Excel file.
 * Every format has the school badge and name at the top, one group (stream / house) per page,
 * a repeated header row, and the page orientation and text size from [ug.bweranyangi.shared.model.ListLayout].
 */
object ListExport {
    private const val NAVY = "0B2559"
    private const val HEAD_BG = "E8EDF7"
    private const val ZEBRA = "F6F8FC"

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun alignRight(c: ListColumn) = c == ListColumn.Number

    // =========================================================================== print page (HTML)

    fun html(doc: ListDoc, base: String): String {
        val l = doc.layout
        val logo = doc.logo?.let { "data:image/png;base64," + Base64.getEncoder().encodeToString(it) }
        val colgroup = doc.layout.widths.joinToString("") { "<col style=\"width:${String.format(java.util.Locale.US, "%.2f", it * 100)}%\">" }
        val signCol = doc.columns.any { it == ListColumn.Signature || it == ListColumn.Remarks }
        return buildString {
            append(
                """
                <!doctype html><html lang="en"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>${esc(doc.heading)} - ${esc(doc.scope)}</title>
                <style>
                  @page { size: A4 ${l.orientationLabel}; margin: 12mm 10mm 14mm; }
                  * { box-sizing: border-box; }
                  body { font-family: Arial, Helvetica, sans-serif; color: #111; margin: 0; background: #eef1f6; }
                  .sheet { background: #fff; max-width: ${if (l.landscape) "297mm" else "210mm"}; margin: 16px auto; padding: 12mm 10mm; box-shadow: 0 1px 6px rgba(0,0,0,.15); }
                  .tools { position: sticky; top: 0; z-index: 2; background: #0b2559; color: #fff; padding: 10px 16px; display: flex; gap: 10px; align-items: center; flex-wrap: wrap; font-size: 14px; }
                  .tools a, .tools button { background: #fff; color: #0b2559; border: 0; border-radius: 6px; padding: 7px 14px; font-size: 14px; font-weight: bold; text-decoration: none; cursor: pointer; }
                  .tools .info { margin-left: auto; opacity: .85; font-size: 13px; }
                  .tools .back { background: transparent; color: #fff; border: 1px solid rgba(255,255,255,.6); }
                  .tools .back:hover { background: rgba(255,255,255,.12); }
                  .tools .sep { width: 1px; align-self: stretch; background: rgba(255,255,255,.3); margin: 0 4px; }
                  .letterhead { display: flex; align-items: center; gap: 14px; border-bottom: 3px solid #0b2559; padding-bottom: 8px; margin-bottom: 10px; }
                  .letterhead img { width: 64px; height: 64px; object-fit: contain; }
                  .school { font-size: 18pt; font-weight: bold; color: #0b2559; margin: 0; letter-spacing: .3px; }
                  .addr { font-size: 9.5pt; color: #444; margin: 2px 0 0; }
                  .title { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; margin: 4px 0 8px; }
                  .title h1 { font-size: 14pt; margin: 0; color: #0b2559; }
                  .title .scope { font-size: 10pt; color: #333; }
                  .printed { font-size: 9pt; color: #555; white-space: nowrap; }
                  h2 { font-size: 12.5pt; margin: 6px 0 2px; color: #0b2559; }
                  .sub { font-size: 9.5pt; color: #444; margin: 0 0 6px; }
                  table { width: 100%; border-collapse: collapse; table-layout: fixed; font-size: ${l.fontPt}pt; }
                  thead { display: table-header-group; }
                  th { background: #$HEAD_BG; color: #0b2559; text-align: left; font-weight: bold; }
                  th, td { border: 1px solid #9aa6bd; padding: ${if (l.fontPt < 9) 3 else 4}px 5px; vertical-align: top; overflow-wrap: anywhere; }
                  td.num, th.num { text-align: right; }
                  tbody tr:nth-child(even) td { background: #$ZEBRA; }
                  tr { page-break-inside: avoid; }
                  ${if (signCol) "td { height: ${l.fontPt * 2.4}pt; }" else ""}
                  .group + .group { page-break-before: always; break-before: page; margin-top: 18px; }
                  .sign { display: flex; gap: 48px; margin-top: 22px; font-size: 10pt; }
                  .empty { color: #666; font-style: italic; }
                  @media print {
                    body { background: #fff; }
                    .tools { display: none; }
                    .sheet { box-shadow: none; margin: 0; padding: 0; max-width: none; }
                    .group + .group .letterhead { display: flex; }
                  }
                </style></head><body>
                <div class="tools">
                  <button class="back" onclick="goBack()" title="Close this list and return to the admissions dashboard">« Back to dashboard</button>
                  <span class="sep"></span>
                  <button onclick="window.print()">Print</button>
                  <a href="${esc(base)}&format=pdf">PDF</a>
                  <a href="${esc(base)}&format=docx">Word</a>
                  <a href="${esc(base)}&format=xlsx">Excel</a>
                  <span class="info">${doc.total} learner${if (doc.total == 1) "" else "s"} • A4 ${l.orientationLabel} • ${String.format(java.util.Locale.US, "%.1f", l.fontPt)} pt</span>
                </div>
                <div class="sheet">
                """.trimIndent(),
            )
            if (doc.groups.all { it.rows.isEmpty() }) {
                append(letterhead(doc, logo))
                append("<p class=\"empty\">No admitted learners match these choices.</p>")
            }
            doc.groups.filter { it.rows.isNotEmpty() }.forEach { g ->
                append("<section class=\"group\">")
                append(letterhead(doc, logo))
                if (g.title.isNotEmpty()) append("<h2>${esc(g.title)}</h2>")
                append("<p class=\"sub\">${esc(g.subtitle)}</p>")
                append("<table><colgroup>$colgroup</colgroup><thead><tr>")
                append(doc.columns.joinToString("") { "<th${if (alignRight(it)) " class=\"num\"" else ""}>${esc(it.label)}</th>" })
                append("</tr></thead><tbody>")
                g.rows.forEach { row ->
                    append("<tr>")
                    row.forEachIndexed { i, v -> append("<td${if (alignRight(doc.columns[i])) " class=\"num\"" else ""}>${esc(v)}</td>") }
                    append("</tr>")
                }
                append("</tbody></table>")
                if (doc.signOff) append("<div class=\"sign\"><span>Director of Studies: ______________________</span><span>Signature: ______________</span><span>Date: ____________</span></div>")
                append("</section>")
            }
            append(
                "</div><script>" +
                    // Opened from the dashboard in a new tab: close it (the dashboard tab is still there).
                    // Otherwise go back, or straight to the dashboard if there is nothing to go back to.
                    "function goBack(){ if (window.opener && !window.opener.closed) { window.close(); return; }" +
                    " if (history.length > 1) { history.back(); setTimeout(function(){ location.href='/portal/#/admissions'; }, 400); }" +
                    " else { location.href='/portal/#/admissions'; } }" +
                    "document.addEventListener('keydown', function(e){ if (e.key === 'Escape') goBack(); });" +
                    "</script></body></html>",
            )
        }
    }

    private fun letterhead(doc: ListDoc, logo: String?) = buildString {
        append("<div class=\"letterhead\">")
        logo?.let { append("<img src=\"$it\" alt=\"School badge\">") }
        append("<div><p class=\"school\">${esc(School.NAME.uppercase())}</p>")
        append("<p class=\"addr\">${esc(School.POSTAL)} • Tel ${esc(School.PHONE)} • ${esc(School.EMAIL)}</p></div></div>")
        append("<div class=\"title\"><div><h1>${esc(doc.heading)}</h1><div class=\"scope\">${esc(doc.scope)}</div></div>")
        append("<div class=\"printed\">${esc(doc.printedLine)}</div></div>")
    }

    // =========================================================================== PDF (OpenPDF)

    fun pdf(doc: ListDoc): ByteArray {
        val l = doc.layout
        val page = if (l.landscape) PageSize.A4.rotate() else PageSize.A4
        val pdf = Document(page, 28f, 28f, 30f, 38f)
        val out = ByteArrayOutputStream()
        val writer = PdfWriter.getInstance(pdf, out)
        val navy = Color(0x0B, 0x25, 0x59)
        val small = FontFactory.getFont(FontFactory.HELVETICA, 8f, Color.DARK_GRAY)
        writer.pageEvent = object : PdfPageEventHelper() {
            override fun onEndPage(w: PdfWriter, d: Document) {
                ColumnText.showTextAligned(
                    w.directContent, Element.ALIGN_CENTER,
                    Phrase("${School.NAME} • ${doc.heading} • Page ${w.pageNumber}", small),
                    (d.left() + d.right()) / 2, d.bottom() - 18f, 0f,
                )
            }
        }
        pdf.addTitle("${doc.heading} - ${doc.scope}")
        pdf.addAuthor(School.NAME)
        pdf.open()

        val cellFont = FontFactory.getFont(FontFactory.HELVETICA, l.fontPt)
        val headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, l.fontPt, navy)
        val groups = doc.groups.filter { it.rows.isNotEmpty() }.ifEmpty { listOf(ListGroup("", "No admitted learners match these choices.", emptyList())) }
        groups.forEachIndexed { gi, g ->
            if (gi > 0) pdf.newPage()
            pdfLetterhead(pdf, doc, navy)
            if (g.title.isNotEmpty()) pdf.add(Paragraph(g.title, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12.5f, navy)))
            pdf.add(Paragraph(g.subtitle, FontFactory.getFont(FontFactory.HELVETICA, 9f, Color.DARK_GRAY)).apply { setSpacingAfter(5f) })
            if (g.rows.isEmpty()) return@forEachIndexed
            val table = PdfPTable(l.widths.toFloatArray()).apply {
                widthPercentage = 100f
                headerRows = 1
                isSplitLate = false
            }
            doc.columns.forEach { c ->
                table.addCell(
                    PdfPCell(Phrase(c.label, headFont)).apply {
                        backgroundColor = Color(0xE8, 0xED, 0xF7)
                        borderColor = Color(0x9A, 0xA6, 0xBD)
                        setPadding(4f)
                        horizontalAlignment = if (alignRight(c)) Element.ALIGN_RIGHT else Element.ALIGN_LEFT
                    },
                )
            }
            g.rows.forEachIndexed { ri, row ->
                row.forEachIndexed { i, v ->
                    table.addCell(
                        PdfPCell(Phrase(v, cellFont)).apply {
                            borderColor = Color(0x9A, 0xA6, 0xBD)
                            setPadding(3.5f)
                            if (ri % 2 == 1) backgroundColor = Color(0xF6, 0xF8, 0xFC)
                            horizontalAlignment = if (alignRight(doc.columns[i])) Element.ALIGN_RIGHT else Element.ALIGN_LEFT
                            if (doc.columns.any { it == ListColumn.Signature || it == ListColumn.Remarks }) minimumHeight = l.fontPt * 2.4f
                        },
                    )
                }
            }
            pdf.add(table)
            if (doc.signOff) {
                pdf.add(
                    Paragraph(
                        "\nDirector of Studies: ______________________      Signature: ______________      Date: ____________",
                        FontFactory.getFont(FontFactory.HELVETICA, 10f),
                    ),
                )
            }
        }
        pdf.close()
        return out.toByteArray()
    }

    private fun pdfLetterhead(pdf: Document, doc: ListDoc, navy: Color) {
        val head = PdfPTable(floatArrayOf(1f, 9f)).apply { widthPercentage = 100f }
        val logoCell = doc.logo?.let { bytes ->
            PdfPCell(Image.getInstance(bytes).apply { scaleToFit(52f, 52f) }, false)
        } ?: PdfPCell(Phrase(""))
        logoCell.border = Rectangle.NO_BORDER
        logoCell.verticalAlignment = Element.ALIGN_MIDDLE
        head.addCell(logoCell)
        val text = Paragraph().apply {
            add(Chunk(School.NAME.uppercase() + "\n", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15f, navy)))
            add(Chunk("${School.POSTAL} • Tel ${School.PHONE} • ${School.EMAIL}", FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.DARK_GRAY)))
        }
        head.addCell(PdfPCell(text).apply { border = Rectangle.NO_BORDER; verticalAlignment = Element.ALIGN_MIDDLE })
        pdf.add(head)
        val rule = PdfPTable(1).apply { widthPercentage = 100f }
        rule.addCell(PdfPCell(Phrase(" ", FontFactory.getFont(FontFactory.HELVETICA, 1f))).apply { border = Rectangle.BOTTOM; borderWidthBottom = 2.5f; borderColorBottom = navy })
        pdf.add(rule)
        val title = PdfPTable(floatArrayOf(7f, 3f)).apply { widthPercentage = 100f; setSpacingBefore(4f); setSpacingAfter(4f) }
        title.addCell(
            PdfPCell(
                Paragraph().apply {
                    add(Chunk(doc.heading + "\n", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13f, navy)))
                    add(Chunk(doc.scope, FontFactory.getFont(FontFactory.HELVETICA, 9.5f)))
                },
            ).apply { border = Rectangle.NO_BORDER },
        )
        title.addCell(
            PdfPCell(Phrase(doc.printedLine, FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.DARK_GRAY))).apply {
                border = Rectangle.NO_BORDER
                horizontalAlignment = Element.ALIGN_RIGHT
            },
        )
        pdf.add(title)
    }

    // =========================================================================== Word (.docx)

    fun docx(doc: ListDoc): ByteArray {
        val l = doc.layout
        val word = XWPFDocument()
        // Page size, orientation and margins (twips: 1 mm = 56.7)
        val sect = word.document.body.addNewSectPr()
        sect.addNewPgSz().apply {
            if (l.landscape) {
                w = BigInteger.valueOf(16838); h = BigInteger.valueOf(11906); orient = STPageOrientation.LANDSCAPE
            } else {
                w = BigInteger.valueOf(11906); h = BigInteger.valueOf(16838); orient = STPageOrientation.PORTRAIT
            }
        }
        sect.addNewPgMar().apply {
            left = BigInteger.valueOf(620); right = BigInteger.valueOf(620); top = BigInteger.valueOf(620); bottom = BigInteger.valueOf(720)
            header = BigInteger.valueOf(360); footer = BigInteger.valueOf(360)
        }
        word.createFooter(HeaderFooterType.DEFAULT).createParagraph().apply {
            alignment = ParagraphAlignment.CENTER
            createRun().apply { setText("${School.NAME} • ${doc.heading} • Page "); fontSize = 8; color = "555555" }
            ctp.addNewFldSimple().instr = "PAGE"
        }

        val groups = doc.groups.filter { it.rows.isNotEmpty() }.ifEmpty { listOf(ListGroup("", "No admitted learners match these choices.", emptyList())) }
        groups.forEachIndexed { gi, g ->
            wordLetterhead(word, doc, pageBreakBefore = gi > 0)
            if (g.title.isNotEmpty()) word.createParagraph().apply { spacingAfter = 0; createRun().apply { setText(g.title); isBold = true; fontSize = 13; color = NAVY; fontFamily = "Arial" } }
            word.createParagraph().apply { spacingAfter = 80; createRun().apply { setText(g.subtitle); fontSize = 9; color = "444444"; fontFamily = "Arial" } }
            if (g.rows.isEmpty()) return@forEachIndexed

            val table = word.createTable(g.rows.size + 1, doc.columns.size)
            table.setWidthType(TableWidthType.PCT)
            table.setWidth("100%")
            fun fill(cell: XWPFTableCell, text: String, header: Boolean, right: Boolean, shade: String?, widthPct: Float) {
                cell.setWidth(String.format(java.util.Locale.US, "%.1f%%", widthPct * 100))
                shade?.let { cell.color = it }
                cell.verticalAlignment = XWPFTableCell.XWPFVertAlign.TOP
                val p = cell.paragraphs.first()
                p.spacingAfter = 0
                p.alignment = if (right) ParagraphAlignment.RIGHT else ParagraphAlignment.LEFT
                p.createRun().apply {
                    setText(text)
                    fontFamily = "Arial"
                    setFontSize(l.fontPt.toDouble())
                    if (header) { isBold = true; color = NAVY }
                }
            }
            val headerRow = table.getRow(0)
            headerRow.isRepeatHeader = true
            doc.columns.forEachIndexed { i, c -> fill(headerRow.getCell(i), c.label, true, alignRight(c), HEAD_BG, l.widths[i]) }
            g.rows.forEachIndexed { ri, row ->
                val r = table.getRow(ri + 1)
                r.isCantSplitRow = true
                if (doc.columns.any { it == ListColumn.Signature || it == ListColumn.Remarks }) r.height = (l.fontPt * 2.4 * 20).toInt()
                row.forEachIndexed { i, v -> fill(r.getCell(i), v, false, alignRight(doc.columns[i]), if (ri % 2 == 1) ZEBRA else null, l.widths[i]) }
            }
            if (doc.signOff) {
                word.createParagraph().apply {
                    spacingBefore = 360
                    createRun().apply {
                        setText("Director of Studies: ______________________      Signature: ______________      Date: ____________")
                        fontSize = 10; fontFamily = "Arial"
                    }
                }
            }
        }
        return ByteArrayOutputStream().also { word.write(it); word.close() }.toByteArray()
    }

    private fun wordLetterhead(word: XWPFDocument, doc: ListDoc, pageBreakBefore: Boolean) {
        val p: XWPFParagraph = word.createParagraph()
        p.isPageBreak = pageBreakBefore
        p.spacingAfter = 0
        doc.logo?.let { bytes ->
            p.createRun().addPicture(ByteArrayInputStream(bytes), XWPFDocument.PICTURE_TYPE_PNG, "badge.png", Units.toEMU(46.0), Units.toEMU(46.0))
            p.createRun().addTab()
        }
        p.createRun().apply { setText(School.NAME.uppercase()); isBold = true; fontSize = 16; color = NAVY; fontFamily = "Arial" }
        word.createParagraph().apply {
            spacingAfter = 60
            borderBottom = org.apache.poi.xwpf.usermodel.Borders.THICK
            createRun().apply { setText("${School.POSTAL} • Tel ${School.PHONE} • ${School.EMAIL}"); fontSize = 9; color = "444444"; fontFamily = "Arial" }
        }
        word.createParagraph().apply {
            spacingAfter = 0
            createRun().apply { setText(doc.heading); isBold = true; fontSize = 14; color = NAVY; fontFamily = "Arial" }
        }
        word.createParagraph().apply {
            spacingAfter = 120
            createRun().apply { setText(doc.scope + "   •   " + doc.printedLine); fontSize = 9; color = "444444"; fontFamily = "Arial" }
        }
    }

    // =========================================================================== Excel (.xlsx)

    fun xlsx(doc: ListDoc): ByteArray {
        val l = doc.layout
        val wb = XSSFWorkbook()
        val navy = XSSFColor(byteArrayOf(0x0B, 0x25, 0x59), null)

        fun style(bold: Boolean = false, size: Short = 11, color: XSSFColor? = null, fill: String? = null, border: Boolean = false, right: Boolean = false): XSSFCellStyle =
            wb.createCellStyle().apply {
                setFont(wb.createFont().apply { this.bold = bold; fontHeightInPoints = size; fontName = "Arial"; color?.let { setColor(it) } })
                fill?.let {
                    setFillForegroundColor(XSSFColor(java.awt.Color.decode("#$it"), null))
                    fillPattern = FillPatternType.SOLID_FOREGROUND
                }
                if (border) {
                    borderTop = BorderStyle.THIN; borderBottom = BorderStyle.THIN; borderLeft = BorderStyle.THIN; borderRight = BorderStyle.THIN
                }
                verticalAlignment = VerticalAlignment.TOP
                wrapText = border
                if (right) alignment = HorizontalAlignment.RIGHT
            }

        val schoolStyle = style(bold = true, size = 16, color = navy)
        val smallStyle = style(size = 9)
        val titleStyle = style(bold = true, size = 13, color = navy)
        val headStyle = style(bold = true, color = navy, fill = HEAD_BG, border = true)
        val bodyStyle = style(border = true)
        val zebraStyle = style(border = true, fill = ZEBRA)
        val numStyle = style(border = true, right = true)
        val numZebra = style(border = true, fill = ZEBRA, right = true)
        val logoIndex = doc.logo?.let { wb.addPicture(it, Workbook.PICTURE_TYPE_PNG) }

        val used = mutableSetOf<String>()
        val groups = doc.groups.filter { it.rows.isNotEmpty() }.ifEmpty { listOf(ListGroup("", "No admitted learners match these choices.", emptyList())) }
        groups.forEach { g ->
            var name = WorkbookUtil.createSafeSheetName(g.title.ifEmpty { doc.heading }).take(28)
            var n = 2
            while (!used.add(name.lowercase())) name = name.take(25) + " ${n++}"
            val sheet = wb.createSheet(name)
            val last = (doc.columns.size - 1).coerceAtLeast(1)

            // Letterhead: badge in the top-left, text indented beside it
            logoIndex?.let { idx ->
                val anchor = wb.creationHelper.createClientAnchor().apply {
                    setCol1(0); setRow1(0); anchorType = ClientAnchor.AnchorType.MOVE_DONT_RESIZE
                }
                sheet.createDrawingPatriarch().createPicture(anchor, idx).resize(0.19)
            }
            fun line(r: Int, text: String, st: XSSFCellStyle, height: Float) {
                val row = sheet.createRow(r)
                row.heightInPoints = height
                row.createCell(0).apply { setCellValue("              $text"); cellStyle = st }
            }
            line(0, School.NAME.uppercase(), schoolStyle, 22f)
            line(1, "${School.POSTAL} • Tel ${School.PHONE} • ${School.EMAIL}", smallStyle, 14f)
            line(2, doc.heading + if (g.title.isNotEmpty()) " - ${g.title}" else "", titleStyle, 20f)
            line(3, "${doc.scope} • ${g.subtitle} • ${doc.printedLine}", smallStyle, 14f)

            val headerRow = 5
            sheet.createRow(headerRow).apply {
                heightInPoints = 18f
                doc.columns.forEachIndexed { i, c -> createCell(i).apply { setCellValue(c.label); cellStyle = headStyle } }
            }
            g.rows.forEachIndexed { ri, row ->
                val r = sheet.createRow(headerRow + 1 + ri)
                row.forEachIndexed { i, v ->
                    val zebra = ri % 2 == 1
                    r.createCell(i).apply {
                        if (doc.columns[i] == ListColumn.Number) {
                            setCellValue(v.toDouble()); cellStyle = if (zebra) numZebra else numStyle
                        } else {
                            setCellValue(v); cellStyle = if (zebra) zebraStyle else bodyStyle
                        }
                    }
                }
                if (doc.columns.any { it == ListColumn.Signature || it == ListColumn.Remarks }) r.heightInPoints = 24f
            }
            doc.columns.forEachIndexed { i, c -> sheet.setColumnWidth(i, ((c.width * 1.15 + 2) * 256).toInt().coerceAtMost(255 * 256)) }
            if (doc.signOff && g.rows.isNotEmpty()) {
                sheet.createRow(headerRow + g.rows.size + 3).createCell(0).apply {
                    setCellValue("Director of Studies: ______________________      Signature: ______________      Date: ____________")
                }
            }
            if (g.rows.isNotEmpty()) {
                sheet.createFreezePane(0, headerRow + 1)
                sheet.setAutoFilter(CellRangeAddress(headerRow, headerRow + g.rows.size, 0, last))
                sheet.repeatingRows = CellRangeAddress(headerRow, headerRow, -1, -1)
            }
            sheet.printSetup.apply {
                landscape = l.landscape
                paperSize = PrintSetup.A4_PAPERSIZE
                fitWidth = 1
                fitHeight = 0
            }
            sheet.fitToPage = true
            sheet.horizontallyCenter = true
            sheet.footer.center = "${School.NAME} • Page &P of &N"
        }
        return ByteArrayOutputStream().also { wb.write(it); wb.close() }.toByteArray()
    }
}
