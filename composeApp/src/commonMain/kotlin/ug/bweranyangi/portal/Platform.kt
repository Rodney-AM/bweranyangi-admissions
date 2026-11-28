package ug.bweranyangi.portal

import androidx.compose.ui.graphics.ImageBitmap
import ug.bweranyangi.shared.api.PickedFile
import ug.bweranyangi.shared.validation.SimpleDate

/**
 * The few things that differ per platform. Web (Wasm) and Desktop implement it today;
 * Android and iOS implement the same interface later and reuse every screen unchanged.
 */
/** Result slips & report cards */
/** Result slips and report cards: PDF only */
const val DOCUMENT_TYPES = "application/pdf,.pdf"

/** Teaching materials: documents, slides, images, audio, video */
const val LEARNING_FILE_TYPES = ".pdf,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.txt,.jpg,.jpeg,.png,.mp3,.mp4"

interface PortalPlatform {
    /** Base URL of the Bweranyangi server, e.g. https://portal.bweranyangigirls.sc.ug */
    val apiBaseUrl: String

    fun today(): SimpleDate

    /** Open a web page (payment checkout, the public website…) */
    fun openUrl(url: String)

    /** Open a file or page in a new browser tab (keeps the portal open) */
    fun openInNewTab(url: String)

    /** Let the user choose a file; calls back only if a file was chosen */
    fun pickDocument(accept: String = DOCUMENT_TYPES, onPicked: (PickedFile) -> Unit)

    /** Small persistent key/value storage (browser localStorage on the web) - used to stay signed in */
    fun storageGet(key: String): String?

    fun storageSet(key: String, value: String?)

    /** Like storage, but forgotten when the browser is closed (used for staff sign-ins) */
    fun sessionGet(key: String): String?

    fun sessionSet(key: String, value: String?)

    /** Decode PNG/JPG bytes (used for the school badge) */
    fun decodeImage(bytes: ByteArray): ImageBitmap?

    /** Current in-app route, e.g. "/apply/s1" (from the URL hash on the web) */
    fun currentRoute(): String

    /** Keep the browser address bar in sync so links and the back button work */
    fun setRoute(route: String)

    fun onRouteChanged(listener: (String) -> Unit)

    /** True in the office desktop app: it has no browser back button, so the app shows its own navigation */
    val isDesktopApp: Boolean get() = false

    // ---- Office (desktop) app only; the website keeps these defaults ----

    /** Version of the installed office app, e.g. "1.1.0" (null on the website) */
    val appVersion: String? get() = null

    /** Asks where to save (a normal "Save as" box) and writes the file; returns where it went, or null if cancelled */
    fun saveFile(suggestedName: String, bytes: ByteArray): String? = null

    /** Opens a saved file in its usual program (PDF reader, Word, Excel) */
    fun openFile(path: String) {}

    /** Shows the folder holding a saved file */
    fun showInFolder(path: String) {}

    /** Sends a file straight to the printer; false if this computer cannot (then open it and print from there) */
    fun printFile(path: String): Boolean = false

    /** Office app: the pages of a PDF as pictures, for the in-app print preview (null = not possible here) */
    suspend fun renderPdfPages(pdf: ByteArray): List<ImageBitmap>? = null

    /** Office app: opens the Windows print box (printer, copies, pages) for a PDF, then prints it */
    suspend fun printPdf(pdf: ByteArray, jobName: String): PrintResult = PrintResult(false, "Printing is not available here.")

    /** A Windows notification in the corner of the screen */
    fun showNotification(title: String, message: String) {}

    /** True when the school website address can be changed from the app's Settings */
    val canChangeServerAddress: Boolean get() = false

    /** Where the address comes from, e.g. "set by run-desktop.bat for testing" (null = the app's own setting) */
    val serverAddressNote: String? get() = null

    /** Saves a new school website address and reconnects the app to it */
    fun changeServerAddress(url: String) {}

    /**
     * Office app: keyboard shortcuts must work wherever the cursor is (even when nothing is selected),
     * so the window passes every key press to [handler] first.
     */
    fun setShortcutHandler(handler: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)?) {}
}

/** Keys kept on this computer between visits (desktop: a settings file; web: the browser's storage) */
object Prefs {
    const val ZOOM = "bweras.pref.zoom"
    const val NOTIFY = "bweras.pref.notifyNewApplications"
    const val SEEN_APPLICATIONS = "bweras.pref.seenApplications"
    const val VIEWED_APPLICATIONS = "bweras.pref.viewedApplications"
    const val SKIPPED_VERSION = "bweras.pref.skippedVersion"
    const val THEME = "bweras.pref.theme"
}

/** Switches between the light and dark look and remembers the choice on this computer / browser */
fun PortalPlatform.setDarkLook(on: Boolean) {
    ThemeState.dark = on
    storageSet(Prefs.THEME, if (on) "dark" else "light")
}

/** What happened when printing: [printed] null = the person cancelled the print box */
data class PrintResult(val printed: Boolean?, val message: String)
