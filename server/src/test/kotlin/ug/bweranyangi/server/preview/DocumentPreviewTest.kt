package ug.bweranyangi.server.preview

import org.apache.poi.xslf.usermodel.XMLSlideShow
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.poi.xwpf.usermodel.XWPFDocument
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DocumentPreviewTest {
    private fun isPdf(b: ByteArray) = String(b, 0, 5) == "%PDF-"
    private fun out(block: (ByteArrayOutputStream) -> Unit) = ByteArrayOutputStream().also(block).toByteArray()

    @Test
    fun `a Word document becomes a PDF`() {
        val docx = out { o ->
            XWPFDocument().use { d ->
                d.createParagraph().apply { style = "Heading1" }.createRun().setText("Term dates")
                d.createParagraph().createRun().apply { setText("Reporting day is on Tuesday."); isBold = true }
                d.createTable(2, 2).apply { getRow(0).getCell(0).text = "Class"; getRow(1).getCell(0).text = "S.1" }
                d.write(o)
            }
        }
        assertTrue(isPdf(DocumentPreview.toPdf(docx, "notes.docx")))
    }

    @Test
    fun `an Excel workbook becomes a PDF, one sheet per page`() {
        val xlsx = out { o ->
            XSSFWorkbook().use { w ->
                w.createSheet("Marks").apply { createRow(0).createCell(0).setCellValue("Name"); createRow(1).createCell(0).setCellValue("ATUHAIRE Joan"); getRow(1).createCell(1).setCellValue(78.0) }
                w.createSheet("Empty")
                w.write(o)
            }
        }
        val pdf = DocumentPreview.toPdf(xlsx, "marks.xlsx")
        assertTrue(isPdf(pdf))
        assertEquals(2, com.lowagie.text.pdf.PdfReader(pdf).numberOfPages)
    }

    @Test
    fun `slides become one page each`() {
        val pptx = out { o -> XMLSlideShow().use { s -> s.createSlide(); s.createSlide(); s.write(o) } }
        val pdf = DocumentPreview.toPdf(pptx, "lesson.pptx")
        assertEquals(2, com.lowagie.text.pdf.PdfReader(pdf).numberOfPages)
    }

    @Test
    fun `text becomes a PDF and other files are refused`() {
        assertTrue(isPdf(DocumentPreview.toPdf("Line one\nLine two".toByteArray(), "readme.txt")))
        assertFailsWith<IllegalArgumentException> { DocumentPreview.toPdf(byteArrayOf(1, 2, 3), "song.mp3") }
        assertFailsWith<IllegalArgumentException> { DocumentPreview.toPdf(byteArrayOf(1, 2, 3), "broken.docx") }
    }
}
