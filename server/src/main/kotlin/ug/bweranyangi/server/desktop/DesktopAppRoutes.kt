package ug.bweranyangi.server.desktop

import io.ktor.http.ContentDisposition
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import java.io.File
import ug.bweranyangi.server.AppConfig
import ug.bweranyangi.shared.model.DesktopAppRelease

/** Installer file name in the downloads folder, and the address it is served from */
const val DESKTOP_INSTALLER = "Bweranyangi-Staff-Portal.msi"

/**
 * The office (desktop) app checks here for a newer version.
 *
 * To publish a new version, put two files in `<BWERAS_DATA_DIR>/downloads/` (on the live site: the storage
 * bucket's `files/downloads/` folder - deploy\publish-desktop-app.bat does this):
 *  - `Bweranyangi-Staff-Portal.msi`  - the installer
 *  - `staff-app-version.txt`         - first line the version (e.g. 1.2.0), further lines a short note
 * BWERAS_DESKTOP_VERSION / BWERAS_DESKTOP_DOWNLOAD_URL override these (e.g. an installer hosted elsewhere).
 */
fun Route.desktopApp(config: AppConfig) {
    val folder = File(config.dataDir, "downloads")

    fun release(): DesktopAppRelease {
        val envVersion = System.getenv("BWERAS_DESKTOP_VERSION")?.takeIf { it.isNotBlank() }
        val envUrl = System.getenv("BWERAS_DESKTOP_DOWNLOAD_URL")?.takeIf { it.isNotBlank() }
        val lines = runCatching { File(folder, "staff-app-version.txt").readLines() }.getOrDefault(emptyList())
            .map { it.trim() }.filter { it.isNotEmpty() }
        val installer = File(folder, DESKTOP_INSTALLER)
        return DesktopAppRelease(
            version = envVersion ?: lines.firstOrNull(),
            downloadUrl = envUrl ?: if (installer.isFile) "/downloads/$DESKTOP_INSTALLER" else null,
            notes = lines.drop(1).joinToString(" ").takeIf { it.isNotBlank() },
        )
    }

    get("/api/v1/desktop-app") { call.respond(release()) }

    get("/downloads/$DESKTOP_INSTALLER") {
        val file = File(folder, DESKTOP_INSTALLER)
        if (!file.isFile) {
            call.respond(HttpStatusCode.NotFound, "The office app has not been published yet.")
            return@get
        }
        call.response.header(
            HttpHeaders.ContentDisposition,
            ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, DESKTOP_INSTALLER).toString(),
        )
        call.respondFile(file)
    }
}
