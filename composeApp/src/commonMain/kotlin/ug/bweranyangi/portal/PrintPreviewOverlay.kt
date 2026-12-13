package ug.bweranyangi.portal

import ug.bweranyangi.portal.staff.Ws
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Office app print preview: the admission list's real PDF pages, inside the app (no browser).
 * Print opens the Windows print box (printer, copies, pages); Save PDF keeps a copy; Close or Esc returns.
 */
@Composable
fun PrintPreviewOverlay(platform: PortalPlatform, preview: PrintPreview, compact: Boolean) {
    val scope = rememberCoroutineScope()
    var busy by remember(preview) { mutableStateOf(false) }
    var note by remember(preview) { mutableStateOf<Pair<String, Boolean>?>(null) }
    val first = preview.pages.firstOrNull()
    val landscape = first != null && first.width > first.height

    fun print() {
        if (busy || !preview.printable) return
        busy = true
        note = null
        scope.launch {
            val result = platform.printPdf(preview.pdf, preview.fileName.substringBeforeLast('.'))
            note = when (result.printed) {
                null -> null // cancelled in the print box
                else -> result.message to result.printed
            }
            busy = false
        }
    }

    fun save() {
        note = platform.saveFile(preview.fileName, preview.pdf)?.let { "Saved: $it" to true }
    }

    // Word, Excel or PowerPoint shown through a PDF: keep or open the file itself
    fun saveOriginal() {
        val bytes = preview.original ?: return
        note = platform.saveFile(preview.originalName ?: preview.fileName, bytes)?.let { "Saved: $it" to true }
    }

    fun openOriginal() {
        val bytes = preview.original ?: return
        note = platform.saveFile(preview.originalName ?: preview.fileName, bytes)?.let { platform.openFile(it); "Saved and opened: $it" to true }
    }

    // Ctrl+P while the preview is open
    val printRequest = remember(preview) { AppSignals.printNow }
    LaunchedEffect(AppSignals.printNow) {
        if (AppSignals.printNow != printRequest) print()
    }

    // Dark backdrop that swallows clicks, so nothing behind the preview can be pressed by mistake
    Box(
        Modifier.fillMaxSize().background(Color(0xEE17123D))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(Brand.Surface).padding(horizontal = if (compact) 12.dp else 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(preview.eyebrow, color = Brand.Crimson, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(preview.title, color = Brand.Navy900, fontFamily = SerifFont, fontSize = 20.sp)
                    Text(
                        if (preview.printable) "${preview.pages.size} ${if (preview.pages.size == 1) "page" else "pages"}" + (if (preview.original == null) ", A4 ${if (landscape) "landscape" else "portrait"}" else "")
                        else "Photo",
                        color = Brand.Muted, fontSize = 13.sp,
                    )
                    preview.note?.let { Text(it, color = Brand.Muted, fontSize = 12.sp) }
                }
                if (preview.printable) {
                    Button(
                        shape = Ws.Btn,
                        onClick = ::print,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
                    ) { Text(if (busy) "Printing…" else "Print… (Ctrl+P)") }
                }
                if (preview.original != null) {
                    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = ::saveOriginal, enabled = !busy) {
                        Text("Save the ${preview.originalLabel ?: "file"}", color = Brand.Navy900)
                    }
                    if (!compact) OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = ::openOriginal, enabled = !busy) {
                        Text("Open in its program", color = Brand.Navy900)
                    }
                } else {
                    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = ::save, enabled = !busy) {
                        Text(if (preview.fileName.endsWith(".pdf", ignoreCase = true)) "Save PDF" else "Save a copy", color = Brand.Navy900)
                    }
                }
                OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = { AppSignals.printPreview = null }) { Text("Close (Esc)", color = Brand.Navy900) }
            }
            note?.let { (text, ok) ->
                Text(
                    text,
                    color = if (ok) Brand.Ok else Brand.Err,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().background(if (ok) Brand.OkBg else Brand.ErrBg).padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(vertical = 24.dp, horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(preview.pages) { i, page ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            bitmap = page,
                            contentDescription = "Page ${i + 1}",
                            modifier = Modifier
                                .widthIn(max = if (landscape) 1100.dp else 800.dp)
                                .fillMaxWidth()
                                .aspectRatio(page.width.toFloat() / page.height)
                                .shadow(12.dp, RoundedCornerShape(2.dp))
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White),
                        )
                        Text("Page ${i + 1} of ${preview.pages.size}", color = Color(0xFFD9D5EA), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}
