package ug.bweranyangi.portal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ug.bweranyangi.portal.staff.ErrorNotice
import ug.bweranyangi.portal.staff.PrimaryButton
import ug.bweranyangi.portal.staff.SecondaryButton
import ug.bweranyangi.portal.staff.SuccessNotice
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.DesktopAppRelease
import ug.bweranyangi.shared.school.School

/** Who to call about the office app (shown under About). Fill in before handing over. */
const val DEVELOPER_CONTACT = ""

/** Text size steps for Ctrl + / Ctrl − and the Settings buttons */
const val ZOOM_MIN = 0.8f
const val ZOOM_MAX = 1.6f
const val ZOOM_STEP = 0.1f

fun zoomClamp(z: Float): Float = ((z.coerceIn(ZOOM_MIN, ZOOM_MAX) * 10).let { kotlin.math.round(it) }) / 10f

/**
 * Settings for the office app: the school website address (with a connection test), text size,
 * new-application notifications, updates, keyboard shortcuts and About.
 */
@Composable
fun AppSettingsScreen(
    platform: PortalPlatform,
    compact: Boolean,
    zoom: Float,
    onZoom: (Float) -> Unit,
    release: DesktopAppRelease?,
    onCheckUpdates: suspend () -> DesktopAppRelease?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Eyebrow("Office app")
            Heading("Settings", if (compact) 24 else 30)
        }
        TextButton(onClick = onBack) { Text("‹ Back", color = Brand.Navy900, fontWeight = FontWeight.SemiBold) }
    }

    // ---------------------------------------------------------------- connection
    Card {
        SettingTitle("School website address", "The app shows and changes data on this website.")
        var address by remember { mutableStateOf(platform.apiBaseUrl) }
        var testing by remember { mutableStateOf(false) }
        var ok by remember { mutableStateOf<String?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusDot(AppSignals.online)
            Text(
                if (AppSignals.online) "Connected to ${platform.apiBaseUrl}" else "Cannot reach ${platform.apiBaseUrl} - retrying every few seconds",
                color = if (AppSignals.online) Brand.Ok else Brand.Err, fontSize = 14.sp,
            )
        }
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.trim(); ok = null; error = null },
            label = { Text("Address") },
            singleLine = true,
            enabled = platform.canChangeServerAddress,
            modifier = Modifier.fillMaxWidth(),
        )
        platform.serverAddressNote?.let { Text(it, color = Brand.Muted, fontSize = 13.sp) }
        ok?.let { SuccessNotice(it) }
        ErrorNotice(error)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Test connection", busy = testing) {
                val url = address.trimEnd('/')
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    error = "The address starts with https:// (or http:// on a test computer)."
                    return@PrimaryButton
                }
                testing = true
                ok = null
                error = null
                scope.launch {
                    val api = BwerasApi(url)
                    try {
                        api.ping()
                        ok = "The school website answered. " + if (url != platform.apiBaseUrl.trimEnd('/')) "Press \"Save and reconnect\" to use it." else ""
                    } catch (e: Throwable) {
                        error = friendlyError(e, "No answer from this address.")
                    } finally {
                        api.close()
                        testing = false
                    }
                }
            }
            if (platform.canChangeServerAddress) {
                SecondaryButton("Save and reconnect", enabled = address.trimEnd('/') != platform.apiBaseUrl.trimEnd('/') && address.startsWith("http")) {
                    platform.changeServerAddress(address.trimEnd('/'))
                }
            }
        }
    }

    // ---------------------------------------------------------------- text size
    Card {
        SettingTitle("Text size", "Makes everything in the app bigger or smaller. Shortcut: Ctrl + plus / Ctrl + minus, Ctrl + 0 for normal.")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("A −", enabled = zoom > ZOOM_MIN) { onZoom(zoomClamp(zoom - ZOOM_STEP)) }
            Text("${(zoom * 100).toInt()} %", color = Brand.Navy900, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.width(70.dp))
            SecondaryButton("A +", enabled = zoom < ZOOM_MAX) { onZoom(zoomClamp(zoom + ZOOM_STEP)) }
            TextButton(onClick = { onZoom(1f) }, enabled = zoom != 1f) { Text("Normal size", color = Brand.Navy900) }
        }
    }

    // ---------------------------------------------------------------- look
    Card {
        SettingTitle("Look", "Dark is easier on the eyes in the evening. Also in the side menu: \"Dark look\".")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(false to "Light", true to "Dark").forEach { (dark, label) ->
                if (ThemeState.dark == dark) PrimaryButton(label) {} else SecondaryButton(label) { platform.setDarkLook(dark) }
            }
        }
    }

    // ---------------------------------------------------------------- notifications
    Card {
        SettingTitle("New applications", "While the app is open and you are signed in, it checks every minute.")
        var notify by remember { mutableStateOf(platform.storageGet(Prefs.NOTIFY) != "off") }
        Row(
            Modifier.clickable {
                notify = !notify
                platform.storageSet(Prefs.NOTIFY, if (notify) "on" else "off")
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = notify, onCheckedChange = {
                notify = it
                platform.storageSet(Prefs.NOTIFY, if (it) "on" else "off")
            })
            Text("Show a Windows notification when new applications arrive", color = Brand.Navy900, fontSize = 14.sp)
        }
        Text("The number of new applications also appears next to \"Admissions\" in the menu.", color = Brand.Muted, fontSize = 13.sp)
    }

    // ---------------------------------------------------------------- updates
    Card {
        SettingTitle("Updates", null)
        var latest by remember { mutableStateOf(release) }
        var checking by remember { mutableStateOf(false) }
        var checked by remember { mutableStateOf(false) }
        Text("Installed version: ${platform.appVersion ?: "development copy"}", color = Brand.Navy900, fontSize = 14.sp)
        val l = latest
        when {
            l != null && l.isNewerThan(platform.appVersion) -> UpdateNotice(platform, l)
            checked && l?.version == null -> Text("No newer version has been published.", color = Brand.Muted, fontSize = 13.sp)
            checked -> SuccessNotice("You have the newest version (${l?.version}).")
        }
        PrimaryButton("Check for updates", busy = checking) {
            checking = true
            scope.launch {
                latest = runCatching { onCheckUpdates() }.getOrNull() ?: latest
                checked = true
                checking = false
            }
        }
    }

    // ---------------------------------------------------------------- shortcuts
    Card {
        SettingTitle("Keyboard shortcuts", null)
        listOf(
            "F5" to "Reload the figures and lists",
            "Ctrl + F" to "Search applications",
            "Ctrl + P" to "Print preview of the admission list",
            "Ctrl + plus / minus / 0" to "Bigger, smaller, normal text",
            "Alt + ←" to "Back to the previous screen",
            "Enter (walk-in form)" to "Save and start the next learner",
        ).forEach { (keys, what) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(220.dp)) {
                    Text(
                        keys,
                        color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Brand.Navy100.copy(alpha = .45f)).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(what, color = Brand.Navy900, fontSize = 14.sp)
            }
        }
    }

    // ---------------------------------------------------------------- about
    Card {
        SettingTitle("About", null)
        Text("${School.NAME} - staff portal (office app)", color = Brand.Navy900, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        AboutLine("Version", platform.appVersion ?: "development copy")
        AboutLine("School website", platform.apiBaseUrl)
        AboutLine("School office", "${School.PHONE} • ${School.EMAIL}")
        AboutLine("Help with the app", DEVELOPER_CONTACT.ifBlank { "Ask the Director of Studies" })
        Text("When you call for help, please give the version number above.", color = Brand.Muted, fontSize = 13.sp)
    }
}

/** "A new version is available" with its download button */
@Composable
fun UpdateNotice(platform: PortalPlatform, release: DesktopAppRelease, onLater: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Gold50).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("A new version of the office app is available: ${release.version}", color = Brand.Navy900, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                release.notes ?: "Download it, close this app, then open the downloaded file to install it.",
                color = Brand.Navy900, fontSize = 13.sp,
            )
        }
        val url = release.downloadUrl
        if (url != null) PrimaryButton("Download") { platform.openUrl(url) }
        else Text("Ask the Director of Studies for the new installer.", color = Brand.Muted, fontSize = 13.sp)
        onLater?.let { TextButton(onClick = it) { Text("Later", color = Brand.Navy900) } }
    }
}

/** Small green / red dot for the connection */
@Composable
fun StatusDot(online: Boolean, size: Int = 10) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(50)).background(if (online) Color(0xFF3FB950) else Color(0xFFE5534B)))
}

@Composable
private fun SettingTitle(title: String, note: String?) {
    Text(title, color = Brand.Navy900, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    note?.let { Text(it, color = Brand.Muted, fontSize = 13.sp) }
}

@Composable
private fun AboutLine(label: String, value: String) {
    Row {
        Text(label, color = Brand.Muted, fontSize = 14.sp, modifier = Modifier.width(160.dp))
        Text(value, color = Brand.Navy900, fontSize = 14.sp)
    }
}
