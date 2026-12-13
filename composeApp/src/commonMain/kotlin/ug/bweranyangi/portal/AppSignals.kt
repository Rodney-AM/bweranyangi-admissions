package ug.bweranyangi.portal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * App-wide signals shared by every screen: keyboard shortcuts (F5, Ctrl+F, Ctrl+P), the connection to the
 * school website, and new-application counts. Screens react to them; nothing here talks to the server.
 */
object AppSignals {
    /** Goes up on F5 and when the connection comes back: screens reload their data */
    var refresh by mutableIntStateOf(0)

    /** Ctrl+F: the admissions dashboard puts the cursor in its search box */
    var focusSearch by mutableStateOf(false)

    /** Ctrl+P: the admissions dashboard opens the print preview of the list chosen in "Admission lists" */
    var printList by mutableStateOf(false)

    /** Staff portal: show the Admissions section (used by Ctrl+F / Ctrl+P from other sections) */
    var showAdmissions by mutableIntStateOf(0)

    /** False while the school website cannot be reached */
    var online by mutableStateOf(true)

    /** Applications received since this person last opened the Admissions section (shown on the menu) */
    var newApplications by mutableIntStateOf(0)

    /** Ctrl+P inside the print preview: print */
    var printNow by mutableIntStateOf(0)

    /** Office app: the print preview shown over the app (null = closed) */
    var printPreview by mutableStateOf<PrintPreview?>(null)

    /** Ctrl+K: open "Find a screen" in the staff portal */
    var openFinder by mutableIntStateOf(0)

    /** True while the wide staff workspace (with its own side menu) is on screen: the website top bar is hidden */
    var staffShell by mutableStateOf(false)

    fun reloadAll() {
        refresh++
    }
}

/** An admission list ready to print inside the office app */
class PrintPreview(
    val title: String,
    val fileName: String,
    /** The file itself (a PDF, or a photo when [printable] is false) */
    val pdf: ByteArray,
    val pages: List<androidx.compose.ui.graphics.ImageBitmap>,
    /** Small heading above the title */
    val eyebrow: String = "Print preview",
    /** False for photos: no Print button */
    val printable: Boolean = true,
    /** A Word, Excel or PowerPoint file shown through a PDF made from it: the file itself, to save or open */
    val original: ByteArray? = null,
    val originalName: String? = null,
    /** e.g. "Word file" */
    val originalLabel: String? = null,
    /** One line under the title, e.g. that the layout may differ slightly */
    val note: String? = null,
)

/** Runs [action] each time [AppSignals.refresh] goes up after this screen appeared (F5, reconnect) */
@Composable
fun OnAppRefresh(action: () -> Unit) {
    val start = remember { AppSignals.refresh }
    LaunchedEffect(AppSignals.refresh) {
        if (AppSignals.refresh != start) action()
    }
}

/** What the staff side menu needs from the app around it: the badge and the parents' pages */
class AppNav(
    val badge: androidx.compose.ui.graphics.ImageBitmap?,
    val onApply: () -> Unit,
    val onTrack: () -> Unit,
    val onWebsite: () -> Unit,
    val websiteLabel: String,
    /** Office app only */
    val onSettings: (() -> Unit)?,
    val onToggleTheme: () -> Unit,
)

val LocalAppNav = androidx.compose.runtime.staticCompositionLocalOf<AppNav?> { null }
