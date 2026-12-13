package ug.bweranyangi.portal

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ug.bweranyangi.shared.api.PreviewApi

/**
 * Office app: shows any document inside the app instead of a browser or another program.
 * - PDF: its pages, with Print and Save.
 * - Photos: the photo, with Save.
 * - Word, Excel, PowerPoint and text files: turned into a PDF by the school's server and shown the same way;
 *   the original file can still be saved or opened in its own program from the preview.
 * - Sound and video (and anything else): saved, then opened in the computer's usual program.
 */
object DocumentViewer {
    private val photos = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp")

    fun ext(name: String) = name.substringAfterLast('.', "").lowercase()

    /** Sound and video play in the computer's own player */
    fun isMedia(name: String) = ext(name) in setOf("mp3", "mp4", "m4a", "wav", "ogg", "webm", "mov", "avi", "mkv")

    private fun isPdf(bytes: ByteArray) = bytes.size > 4 && bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'D'.code.toByte()

    private fun kindLabel(ext: String) = when (ext) {
        "doc", "docx", "docm", "dot", "dotx" -> "Word file"
        "xls", "xlsx", "xlsm" -> "Excel file"
        "ppt", "pptx", "pps", "ppsx", "pptm" -> "slides"
        else -> "$ext file"
    }

    /**
     * Shows [bytes] (named [fileName]) in the app's preview. [baseUrl] and [token] reach the school's server for
     * office files. Returns null when shown, or a message when the file went to another program instead.
     */
    suspend fun show(
        platform: PortalPlatform,
        baseUrl: String,
        token: String,
        bytes: ByteArray,
        fileName: String,
        title: String,
        eyebrow: String = "Preview",
    ): String? {
        val ext = ext(fileName)
        val safeName = fileName.replace(Regex("""[\\/:*?"<>|]"""), "-")
        when {
            isPdf(bytes) -> {
                val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(bytes) }
                if (!pages.isNullOrEmpty()) {
                    AppSignals.printPreview = PrintPreview(title, if (ext == "pdf") safeName else "$safeName.pdf", bytes, pages, eyebrow)
                    return null
                }
            }
            ext in photos || platform.decodeImage(bytes) != null && ext !in PreviewApi.convertible -> {
                platform.decodeImage(bytes)?.let { img ->
                    AppSignals.printPreview = PrintPreview(title, safeName, bytes, listOf(img), eyebrow, printable = false)
                    return null
                }
            }
            ext in PreviewApi.convertible -> {
                val pdf = PreviewApi.toPdf(baseUrl, token, bytes, fileName)
                val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
                if (!pages.isNullOrEmpty()) {
                    val slides = ext.startsWith("pp")
                    AppSignals.printPreview = PrintPreview(
                        title = title,
                        fileName = safeName.substringBeforeLast('.') + ".pdf",
                        pdf = pdf,
                        pages = pages,
                        eyebrow = eyebrow,
                        original = bytes,
                        originalName = safeName,
                        originalLabel = kindLabel(ext),
                        note = if (slides || ext in setOf("txt", "csv", "md", "log")) null
                            else "A preview of the ${kindLabel(ext)}: the words, tables and pictures are all here, but some of the layout may differ from ${if (ext.startsWith("x")) "Excel" else "Word"}.",
                    )
                    return null
                }
            }
        }
        // Sound, video and anything that cannot be drawn here: its usual program
        val path = platform.saveFile(safeName, bytes) ?: return "Not saved."
        platform.openFile(path)
        return "This kind of file opens in its usual program on this computer. Saved: $path"
    }

    /** Fetches the file at [url] and shows it (see [show]) */
    suspend fun open(platform: PortalPlatform, baseUrl: String, token: String, url: String, fileName: String, title: String, eyebrow: String = "Preview"): String? =
        show(platform, baseUrl, token, PreviewApi.download(baseUrl, url, token), fileName, title, eyebrow)
}
