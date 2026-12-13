package ug.bweranyangi.server.preview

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
import com.lowagie.text.pdf.PdfPCell
import com.lowagie.text.pdf.PdfPTable
import com.lowagie.text.pdf.PdfWriter
import org.apache.poi.hslf.usermodel.HSLFSlideShow
import org.apache.poi.hwpf.HWPFDocument
import org.apache.poi.hwpf.extractor.WordExtractor
import org.apache.poi.sl.usermodel.SlideShow
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xslf.usermodel.XMLSlideShow
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import org.apache.poi.xwpf.usermodel.XWPFTable
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * Turns an office document into a PDF so the office app can show it in its own preview (no Word, Excel or
 * PowerPoint needed on the computer). Slides are drawn as they look; Word and Excel keep their text, headings,
 * bold and italic, lists, tables and pictures, but not every detail of the layout. The original file is untouched.
 */
object DocumentPreview {
    const val MAX_BYTES = 25 * 1024 * 1024
    private const val MAX_SHEET_ROWS = 2000
    private const val MAX_SHEET_COLUMNS = 30

    enum class Kind { Word, OldWord, Excel, Slides, OldSlides, Text, Image, Pdf, Other }

    fun kindOf(name: String): Kind = when (name.substringAfterLast('.', "").lowercase()) {
        "docx", "docm", "dotx" -> Kind.Word
        "doc", "dot" -> Kind.OldWord
        "xlsx", "xlsm", "xls" -> Kind.Excel
        "pptx", "ppsx", "pptm" -> Kind.Slides
        "ppt", "pps" -> Kind.OldSlides
        "txt", "csv", "md", "log" -> Kind.Text
        "jpg", "jpeg", "png", "gif", "bmp", "webp" -> Kind.Image
        "pdf" -> Kind.Pdf
        else -> Kind.Other
    }

    /** True for the files [toPdf] can turn into a PDF */
    fun canConvert(name: String): Boolean = kindOf(name) !in setOf(Kind.Pdf, Kind.Other)

    /** The document as a PDF, or an [IllegalArgumentException] with a message for the person */
    fun toPdf(bytes: ByteArray, name: String): ByteArray {
        require(bytes.size <= MAX_BYTES) { "The file is too large to preview (more than 25 MB)." }
        return try {
            when (kindOf(name)) {
                Kind.Word -> word(bytes)
                Kind.OldWord -> oldWord(bytes)
                Kind.Excel -> excel(bytes)
                Kind.Slides -> slides(XMLSlideShow(ByteArrayInputStream(bytes)))
                Kind.OldSlides -> slides(HSLFSlideShow(ByteArrayInputStream(bytes)))
                Kind.Text -> text(String(bytes, Charsets.UTF_8))
                Kind.Image -> image(bytes)
                Kind.Pdf -> bytes
                Kind.Other -> throw IllegalArgumentException("This kind of file cannot be previewed. Save it and open it in its usual program.")
            }
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (e: Exception) {
            throw IllegalArgumentException("This file could not be read for a preview. It may be damaged or protected with a password.")
        }
    }

    // ------------------------------------------------------------------ helpers

    private val navy = Color(0x24, 0x13, 0x2E)
    private fun font(size: Float, bold: Boolean = false, italic: Boolean = false, color: Color = Color.BLACK): Font {
        val family = when {
            bold && italic -> FontFactory.HELVETICA_BOLDOBLIQUE
            bold -> FontFactory.HELVETICA_BOLD
            italic -> FontFactory.HELVETICA_OBLIQUE
            else -> FontFactory.HELVETICA
        }
        return FontFactory.getFont(family, size, color)
    }

    private fun pdf(page: Rectangle, margin: Float = 42f, block: (Document) -> Unit): ByteArray {
        val out = ByteArrayOutputStream()
        val doc = Document(page, margin, margin, margin, margin)
        PdfWriter.getInstance(doc, out)
        doc.open()
        block(doc)
        // An empty document still needs one page
        if (doc.pageNumber == 0) doc.add(Paragraph(" "))
        doc.close()
        return out.toByteArray()
    }

    /** Picture scaled to fit the page width (and height) */
    private fun fitted(doc: Document, data: ByteArray, maxHeight: Float? = null): Image? = runCatching {
        Image.getInstance(data).apply {
            val w = doc.pageSize.width - doc.leftMargin() - doc.rightMargin()
            val h = maxHeight ?: (doc.pageSize.height - doc.topMargin() - doc.bottomMargin())
            if (scaledWidth > w || scaledHeight > h) scaleToFit(w, h)
        }
    }.getOrNull()

    // ------------------------------------------------------------------ Word

    private fun word(bytes: ByteArray): ByteArray {
        val docx = XWPFDocument(ByteArrayInputStream(bytes))
        val size = docx.document.body.sectPr?.pgSz
        val landscape = size != null && (size.w?.toString()?.toDoubleOrNull() ?: 0.0) > (size.h?.toString()?.toDoubleOrNull() ?: 0.0)
        return pdf(if (landscape) PageSize.A4.rotate() else PageSize.A4, 56f) { doc ->
            docx.bodyElements.forEach { el ->
                when (el) {
                    is XWPFParagraph -> paragraph(doc, el)
                    is XWPFTable -> doc.add(table(el.rows.map { r -> r.tableCells.map { c -> c.text.trim() } }, 9.5f))
                }
            }
        }
    }

    private fun paragraph(doc: Document, p: XWPFParagraph) {
        val style = p.style.orEmpty().lowercase()
        val heading = when {
            style.startsWith("title") -> 22f
            style.startsWith("heading1") || style == "1" -> 17f
            style.startsWith("heading2") || style == "2" -> 14.5f
            style.startsWith("heading") -> 12.5f
            else -> null
        }
        val para = Paragraph().apply {
            setSpacingAfter(if (heading != null) 6f else 4f)
            if (heading != null) setSpacingBefore(8f)
            alignment = when (p.alignment) {
                ParagraphAlignment.CENTER -> Element.ALIGN_CENTER
                ParagraphAlignment.RIGHT, ParagraphAlignment.END -> Element.ALIGN_RIGHT
                ParagraphAlignment.BOTH, ParagraphAlignment.DISTRIBUTE -> Element.ALIGN_JUSTIFIED
                else -> Element.ALIGN_LEFT
            }
            if (p.numID != null) {
                indentationLeft = 18f + 18f * (p.numIlvl?.toInt() ?: 0)
                add(Chunk("•  ", font(10.5f)))
            }
        }
        var pageBreak = false
        p.runs.forEach { r ->
            if (r.ctr.brList.any { it.type?.toString() == "page" }) pageBreak = true
            val text = r.text().orEmpty()
            if (text.isNotEmpty()) {
                val pt = heading ?: r.fontSizeAsDouble?.toFloat()?.coerceIn(6f, 40f) ?: 10.5f
                val colour = r.color?.let { hex -> runCatching { Color(hex.toInt(16)) }.getOrNull() } ?: if (heading != null) navy else Color.BLACK
                para.add(Chunk(text, font(pt, bold = heading != null || r.isBold, italic = r.isItalic, color = colour)).apply {
                    if (r.underline != null && r.underline.toString() != "NONE") setUnderline(0.6f, -1.5f)
                })
            }
            r.embeddedPictures.forEach { pic -> fitted(doc, pic.pictureData.data, 420f)?.let { para.add(Chunk(it, 0f, 0f, true)) } }
        }
        if (para.isEmpty()) para.add(Chunk(" ", font(10.5f)))
        doc.add(para)
        if (pageBreak) doc.newPage()
    }

    private fun oldWord(bytes: ByteArray): ByteArray {
        val text = WordExtractor(HWPFDocument(ByteArrayInputStream(bytes))).paragraphText
        return pdf(PageSize.A4, 56f) { doc ->
            text.forEach { t -> doc.add(Paragraph(t.trimEnd().ifEmpty { " " }, font(10.5f)).apply { setSpacingAfter(4f) }) }
        }
    }

    // ------------------------------------------------------------------ tables (Word and Excel)

    private fun table(rows: List<List<String>>, size: Float, title: String? = null): PdfPTable {
        val cols = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        return PdfPTable(cols).apply {
            widthPercentage = 100f
            setSpacingBefore(4f)
            setSpacingAfter(8f)
            headerRows = if (rows.size > 1) 1 else 0
            if (title != null) {
                addCell(PdfPCell(Phrase(title, font(size + 1.5f, bold = true, color = navy))).apply { colspan = cols; border = Rectangle.NO_BORDER; paddingBottom = 6f })
            }
            rows.forEachIndexed { i, row ->
                (0 until cols).forEach { c ->
                    addCell(PdfPCell(Phrase(row.getOrElse(c) { "" }, font(size, bold = i == 0 && rows.size > 1))).apply {
                        setPadding(3f)
                        borderColor = Color(0xC9, 0xBE, 0xCF)
                        if (i == 0 && rows.size > 1) backgroundColor = Color(0xF4, 0xEF, 0xF6)
                    })
                }
            }
        }
    }

    // ------------------------------------------------------------------ Excel

    private fun excel(bytes: ByteArray): ByteArray {
        val book = WorkbookFactory.create(ByteArrayInputStream(bytes))
        val format = DataFormatter()
        val eval = runCatching { book.creationHelper.createFormulaEvaluator() }.getOrNull()
        val sheets = (0 until book.numberOfSheets).map { book.getSheetAt(it) }.filter { !book.isSheetHidden(book.getSheetIndex(it)) }
        val grids = sheets.map { sheet ->
            val rows = (sheet.firstRowNum..minOf(sheet.lastRowNum, sheet.firstRowNum + MAX_SHEET_ROWS)).map { i ->
                val row = sheet.getRow(i)
                if (row == null) emptyList() else (0 until minOf(row.lastCellNum.toInt().coerceAtLeast(0), MAX_SHEET_COLUMNS)).map { c ->
                    row.getCell(c)?.let { cell -> runCatching { format.formatCellValue(cell, eval) }.getOrDefault("") }.orEmpty()
                }
            }
            // Drop empty rows at the end and empty columns on the right
            val trimmed = rows.dropLastWhile { r -> r.all { it.isBlank() } }
            val width = trimmed.maxOfOrNull { r -> r.indexOfLast { it.isNotBlank() } + 1 } ?: 0
            sheet.sheetName to trimmed.map { r -> (0 until width).map { r.getOrElse(it) { "" } } }
        }
        val widest = grids.maxOfOrNull { (_, g) -> g.firstOrNull()?.size ?: 0 } ?: 0
        return pdf(if (widest > 7) PageSize.A4.rotate() else PageSize.A4, 30f) { doc ->
            grids.forEachIndexed { i, (name, grid) ->
                if (i > 0) doc.newPage()
                val cols = grid.firstOrNull()?.size ?: 0
                if (cols == 0) {
                    doc.add(Paragraph(name, font(12f, bold = true, color = navy)))
                    doc.add(Paragraph("This sheet is empty.", font(9f, italic = true)))
                } else {
                    doc.add(table(grid, if (cols > 14) 6.5f else if (cols > 8) 7.5f else 9f, title = name))
                }
            }
        }
    }

    // ------------------------------------------------------------------ slides

    private fun slides(show: SlideShow<*, *>): ByteArray = show.use {
        val size = show.pageSize
        val page = Rectangle(size.width.toFloat(), size.height.toFloat())
        pdf(page, 0f) { doc ->
            show.slides.forEachIndexed { i, slide ->
                if (i > 0) doc.newPage()
                val picture = runCatching {
                    val scale = 2.0
                    val img = BufferedImage((size.width * scale).toInt(), (size.height * scale).toInt(), BufferedImage.TYPE_INT_RGB)
                    val g = img.createGraphics()
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                    g.color = Color.WHITE
                    g.fillRect(0, 0, img.width, img.height)
                    g.transform = AffineTransform.getScaleInstance(scale, scale)
                    slide.draw(g)
                    g.dispose()
                    ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
                }.getOrNull()
                val image = picture?.let { runCatching { Image.getInstance(it) }.getOrNull() }
                if (image != null) {
                    image.scaleToFit(page.width, page.height)
                    image.setAbsolutePosition(0f, 0f)
                    doc.add(image)
                } else {
                    // Could not draw it on this server: the slide's words instead
                    doc.add(Paragraph("Slide ${i + 1}", font(18f, bold = true, color = navy)).apply { indentationLeft = 36f; setSpacingBefore(30f) })
                    slide.shapes.filterIsInstance<org.apache.poi.sl.usermodel.TextShape<*, *>>().forEach { s ->
                        s.text?.takeIf { it.isNotBlank() }?.let { doc.add(Paragraph(it, font(13f)).apply { indentationLeft = 36f; setSpacingAfter(6f) }) }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ text and pictures

    private fun text(s: String): ByteArray = pdf(PageSize.A4) { doc ->
        s.replace("\r\n", "\n").split('\n').forEach { line ->
            doc.add(Paragraph(line.ifEmpty { " " }, FontFactory.getFont(FontFactory.COURIER, 9f)))
        }
    }

    private fun image(bytes: ByteArray): ByteArray {
        // PDF pictures must be JPEG, PNG or GIF: anything else (WebP, BMP) is turned into PNG first
        val data = if (runCatching { Image.getInstance(bytes) }.isSuccess) bytes
        else ImageIO.read(ByteArrayInputStream(bytes))?.let { img -> ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray() }
            ?: throw IllegalArgumentException("This picture could not be read.")
        val probe = Image.getInstance(data)
        return pdf(if (probe.width > probe.height) PageSize.A4.rotate() else PageSize.A4, 24f) { doc -> fitted(doc, data)?.let { doc.add(it) } }
    }
}
