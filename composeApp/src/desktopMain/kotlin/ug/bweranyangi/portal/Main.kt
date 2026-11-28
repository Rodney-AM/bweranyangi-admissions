package ug.bweranyangi.portal

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.TrayState
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import java.awt.Desktop
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.io.File
import java.net.URI
import java.time.LocalDate
import java.util.Properties
import java.awt.print.PrinterJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.printing.PDFPageable
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.skia.Image
import ug.bweranyangi.shared.api.PickedFile
import ug.bweranyangi.shared.validation.SimpleDate

/** The office app's own folder:  %USERPROFILE%\.bweranyangi  (server address, settings, window position) */
private val appFolder = File(System.getProperty("user.home"), ".bweranyangi")

/** A small settings file in [appFolder] */
internal class SettingsFile(name: String) {
    private val file = File(appFolder, name)
    private val props = Properties().apply { runCatching { file.inputStream().use { load(it) } } }

    operator fun get(key: String): String? = props.getProperty(key)

    fun set(values: Map<String, String?>) {
        values.forEach { (k, v) -> if (v == null) props.remove(k) else props.setProperty(k, v) }
        runCatching {
            appFolder.mkdirs()
            file.outputStream().use { props.store(it, "Bweranyangi staff portal (office app)") }
        }
    }
}

/**
 * Desktop app for the school office: the same staff portal as the website (admissions overview and
 * dashboard, website management, staff accounts) in its own window. It talks to the school's server
 * (the live website, or http://localhost:8081 while testing) - see [serverAddress].
 */
internal class DesktopPlatform(
    override val apiBaseUrl: String,
    startRoute: String,
    private val prefs: SettingsFile,
    private val notify: (String, String) -> Unit,
    private val onServerChanged: (String) -> Unit,
) : PortalPlatform {
    private var listener: ((String) -> Unit)? = null
    private var route = startRoute

    override fun today(): SimpleDate = LocalDate.now().let { SimpleDate(it.year, it.monthValue, it.dayOfMonth) }

    override fun openUrl(url: String) {
        val full = if (url.startsWith("http") || url.startsWith("mailto:") || url.startsWith("tel:")) url else apiBaseUrl.trimEnd('/') + url
        runCatching { Desktop.getDesktop().browse(URI(full)) }
    }

    override fun openInNewTab(url: String) = openUrl(url)

    // Settings ("bweras.pref.…") are kept in settings.properties; everything else (sign-ins) only while the app is open
    private val memory = mutableMapOf<String, String>()

    override fun storageGet(key: String): String? = if (key.startsWith(PREF_PREFIX)) prefs[key] else memory[key]

    override fun storageSet(key: String, value: String?) {
        if (key.startsWith(PREF_PREFIX)) {
            prefs.set(mapOf(key to value))
        } else if (value == null) {
            memory.remove(key)
        } else {
            memory[key] = value
        }
    }

    private val session = mutableMapOf<String, String>()

    override fun sessionGet(key: String): String? = session[key]

    override fun sessionSet(key: String, value: String?) {
        if (value == null) session.remove(key) else session[key] = value
    }

    override fun pickDocument(accept: String, onPicked: (PickedFile) -> Unit) {
        val pdfOnly = accept.split(',').map { it.trim() }.all { it == "application/pdf" || it == ".pdf" }
        val dialog = FileDialog(null as Frame?, if (pdfOnly) "Choose the result slip or report card (PDF)" else "Choose a file", FileDialog.LOAD)
        if (pdfOnly) {
            // Show only PDFs (Windows uses the *.pdf pattern; other systems the filter)
            dialog.file = "*.pdf"
            dialog.setFilenameFilter { _, name -> name.lowercase().endsWith(".pdf") }
        }
        dialog.isVisible = true
        val name = dialog.file ?: return
        val file = File(dialog.directory, name)
        val mime = when (file.extension.lowercase()) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            else -> "application/octet-stream"
        }
        onPicked(PickedFile(file.name, mime, file.readBytes()))
    }

    override fun decodeImage(bytes: ByteArray): ImageBitmap? =
        runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

    override fun currentRoute(): String = route

    override fun setRoute(route: String) {
        this.route = route
    }

    override fun onRouteChanged(listener: (String) -> Unit) {
        this.listener = listener
    }

    override val isDesktopApp: Boolean = true

    override val appVersion: String? = System.getProperty("bweras.version")?.takeIf { it.isNotBlank() }

    override fun saveFile(suggestedName: String, bytes: ByteArray): String? {
        val dialog = FileDialog(null as Frame?, "Save the admission list", FileDialog.SAVE)
        val documents = File(System.getProperty("user.home"), "Documents")
        val startIn = prefs[LAST_FOLDER]?.let(::File)?.takeIf { it.isDirectory } ?: documents.takeIf { it.isDirectory }
        startIn?.let { dialog.directory = it.absolutePath }
        dialog.file = suggestedName
        dialog.isVisible = true
        val chosen = dialog.file ?: return null
        val ext = suggestedName.substringAfterLast('.', "")
        var file = File(dialog.directory, chosen)
        if (ext.isNotEmpty() && !file.name.endsWith(".$ext", ignoreCase = true)) file = File(file.parentFile, "${file.name}.$ext")
        file.writeBytes(bytes)
        prefs.set(mapOf(LAST_FOLDER to file.parentFile.absolutePath))
        return file.absolutePath
    }

    override fun openFile(path: String) {
        runCatching { Desktop.getDesktop().open(File(path)) }
    }

    override fun showInFolder(path: String) {
        val file = File(path)
        val windows = System.getProperty("os.name").lowercase().contains("win")
        runCatching {
            if (windows) ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start()
            else Desktop.getDesktop().open(file.parentFile)
        }
    }

    override fun printFile(path: String): Boolean {
        val desktop = runCatching { Desktop.getDesktop() }.getOrNull() ?: return false
        if (!desktop.isSupported(Desktop.Action.PRINT)) return false
        return runCatching { desktop.print(File(path)) }.isSuccess
    }

    override fun showNotification(title: String, message: String) = notify(title, message)

    override suspend fun renderPdfPages(pdf: ByteArray): List<ImageBitmap>? = withContext(Dispatchers.IO) {
        runCatching {
            Loader.loadPDF(pdf).use { doc ->
                val renderer = PDFRenderer(doc)
                (0 until doc.numberOfPages).map { i ->
                    // 110 dpi: sharp on screen, light on memory for long lists
                    renderer.renderImageWithDPI(i, 110f, ImageType.RGB).toComposeImageBitmap()
                }
            }
        }.getOrNull()
    }

    override suspend fun printPdf(pdf: ByteArray, jobName: String): PrintResult {
        val doc = withContext(Dispatchers.IO) { runCatching { Loader.loadPDF(pdf) }.getOrNull() }
            ?: return PrintResult(false, "Could not read the list to print it.")
        try {
            val job = PrinterJob.getPrinterJob()
            job.jobName = jobName
            job.setPageable(PDFPageable(doc))
            if (PrinterJob.lookupPrintServices().isEmpty()) return PrintResult(false, "No printer is set up on this computer.")
            // The normal Windows print box: printer, copies, pages
            if (!job.printDialog()) return PrintResult(null, "")
            withContext(Dispatchers.IO) { job.print() }
            return PrintResult(true, "Sent to the printer: ${job.printService?.name ?: "printer"}.")
        } catch (e: Exception) {
            return PrintResult(false, "Printing failed: ${e.message ?: "please check the printer"}.")
        } finally {
            withContext(Dispatchers.IO) { runCatching { doc.close() } }
        }
    }

    override val canChangeServerAddress: Boolean = true

    override val serverAddressNote: String?
        get() = if (!System.getenv("BWERAS_SERVER_URL").isNullOrBlank()) {
            "Set by run-desktop.bat for this test run. A saved address is used when the app is opened from its own shortcut."
        } else {
            null
        }

    private var shortcuts: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)? = null

    override fun setShortcutHandler(handler: ((androidx.compose.ui.input.key.KeyEvent) -> Boolean)?) {
        shortcuts = handler
    }

    /** Called by the window for every key press */
    fun handleKey(e: androidx.compose.ui.input.key.KeyEvent): Boolean = shortcuts?.invoke(e) ?: false

    override fun changeServerAddress(url: String) {
        runCatching {
            appFolder.mkdirs()
            File(appFolder, "server-url.txt").writeText(url)
        }
        onServerChanged(url)
    }

    companion object {
        const val PREF_PREFIX = "bweras.pref."
        private const val LAST_FOLDER = "bweras.pref.lastSaveFolder"
    }
}

/**
 * Which server the app talks to, first found of:
 * 1. the BWERAS_SERVER_URL environment variable (run-desktop.bat sets http://localhost:8081 for testing);
 * 2. the file  %USERPROFILE%\.bweranyangi\server-url.txt  (Settings > School website address writes it);
 * 3. the address built into the installer (-Pbweras.serverUrl=… when making it);
 * 4. http://localhost:8081.
 */
private fun serverAddress(): String {
    System.getenv("BWERAS_SERVER_URL")?.takeIf { it.isNotBlank() }?.let { return it.trim() }
    val file = File(appFolder, "server-url.txt")
    runCatching { file.readText().trim() }.getOrNull()?.takeIf { it.startsWith("http") }?.let { return it }
    System.getProperty("bweras.serverUrl")?.takeIf { it.startsWith("http") }?.let { return it }
    return "http://localhost:8081"
}

// ---- window size and position, remembered between runs

// Smallest window that still lays out well; never more than the screen allows (see usableArea)
private const val MIN_WIDTH = 900
private const val MIN_HEIGHT = 600

/**
 * The part of the main screen a window can use (without the taskbar), in the same units as window sizes.
 * On a laptop with Windows display scaling at 150 %, a 1920×1080 screen is only about 1280×672 here.
 */
private fun usableArea(): java.awt.Rectangle =
    runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull()
        ?: java.awt.Rectangle(0, 0, 1280, 680)

/** Minimum size, made smaller on small screens so the window (and its title bar buttons) always fits */
private fun minimumWindowSize(): Dimension {
    val area = usableArea()
    return Dimension(minOf(MIN_WIDTH, area.width), minOf(MIN_HEIGHT, area.height))
}

private fun savedWindowState(file: SettingsFile): WindowState {
    // First time on this computer: open full screen (the easiest start for office staff)
    val maximized = file["maximized"]?.let { it == "true" } ?: true
    val area = usableArea()
    val min = minimumWindowSize()
    // Never bigger than the usable screen, so the title bar with minimise / maximise / close stays visible
    val w = (file["width"]?.toIntOrNull() ?: 1280).coerceIn(min.width, area.width)
    val h = (file["height"]?.toIntOrNull() ?: 860).coerceIn(min.height, area.height)
    val x = file["x"]?.toIntOrNull()
    val y = file["y"]?.toIntOrNull()
    // Only reuse a position where the whole title bar is still on a screen (a second monitor may have been unplugged)
    val onScreen = x != null && y != null && runCatching {
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { d ->
            val b = d.defaultConfiguration.bounds
            b.contains(x + 10, y + 10) && b.contains(x + w - 10, y + 10)
        }
    }.getOrDefault(false)
    return WindowState(
        placement = if (maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        position = if (onScreen) WindowPosition(x!!.dp, y!!.dp) else WindowPosition(Alignment.Center),
        size = DpSize(w.dp, h.dp),
    )
}

private fun saveWindowState(file: SettingsFile, state: WindowState) {
    val values = mutableMapOf<String, String?>("maximized" to (state.placement == WindowPlacement.Maximized).toString())
    if (state.placement == WindowPlacement.Floating) {
        values["width"] = state.size.width.value.toInt().toString()
        values["height"] = state.size.height.value.toInt().toString()
        val pos = state.position
        if (pos is WindowPosition.Absolute) {
            values["x"] = pos.x.value.toInt().toString()
            values["y"] = pos.y.value.toInt().toString()
        }
    }
    file.set(values)
}

private fun badgeImage(): ImageBitmap? = runCatching {
    Image.makeFromEncoded(Thread.currentThread().contextClassLoader.getResourceAsStream("badge.png")!!.readBytes()).toComposeImageBitmap()
}.getOrNull()

fun main() = application {
    val prefs = remember { SettingsFile("settings.properties") }
    val windowFile = remember { SettingsFile("window.properties") }
    val windowState = remember { savedWindowState(windowFile) }
    val badge = remember { badgeImage() }
    val icon = remember { badge?.let { BitmapPainter(it) } }
    var server by remember { mutableStateOf(serverAddress()) }
    var startRoute by remember { mutableStateOf(System.getenv("BWERAS_START") ?: "/overview") }
    var awtWindow by remember { mutableStateOf<java.awt.Window?>(null) }
    var platformRef by remember { mutableStateOf<DesktopPlatform?>(null) }
    val trayState: TrayState? = if (isTraySupported) rememberTrayState() else null

    fun bringToFront() {
        val w = awtWindow as? Frame ?: return
        w.isVisible = true
        if (w.extendedState and Frame.ICONIFIED != 0) w.extendedState = w.extendedState and Frame.ICONIFIED.inv()
        w.toFront()
        w.requestFocus()
    }

    if (trayState != null && icon != null) {
        Tray(
            icon = icon,
            state = trayState,
            tooltip = "Bweranyangi staff portal",
            onAction = ::bringToFront,
            menu = {
                Item("Open the staff portal", onClick = ::bringToFront)
                Item("Close", onClick = ::exitApplication)
            },
        )
    }

    Window(
        onCloseRequest = {
            saveWindowState(windowFile, windowState)
            exitApplication()
        },
        state = windowState,
        title = "Bweranyangi Girls' S.S - Staff portal",
        icon = icon,
        onPreviewKeyEvent = { e -> platformRef?.handleKey(e) ?: false },
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = minimumWindowSize()
            awtWindow = window
        }
        // Remember size, position and maximised between runs
        LaunchedEffect(windowState) {
            snapshotFlow { Triple(windowState.placement, windowState.position, windowState.size) }.collectLatest {
                delay(600)
                saveWindowState(windowFile, windowState)
            }
        }
        // A new school website address (Settings) starts the app afresh on that address
        key(server) {
            val platform = remember {
                DesktopPlatform(
                    apiBaseUrl = server,
                    startRoute = startRoute,
                    prefs = prefs,
                    notify = { title, message ->
                        trayState?.sendNotification(Notification(title, message, Notification.Type.Info))
                    },
                    onServerChanged = { url ->
                        AppSignals.online = true
                        startRoute = "/app-settings"
                        server = url
                    },
                )
            }
            LaunchedEffect(platform) { platformRef = platform }
            // The office app opens on the staff sign-in (admissions overview); parents use the website
            PortalApp(platform)
        }
    }
}
