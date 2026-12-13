package ug.bweranyangi.portal

import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import ug.bweranyangi.shared.model.DesktopAppRelease
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import ug.bweranyangi.portal.staff.isStaffSignedIn
import ug.bweranyangi.portal.staff.lastStaffTab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ug.bweranyangi.portal.staff.StaffPortal
import ug.bweranyangi.portal.staff.StaffTab
import ug.bweranyangi.portal.screens.ApplicationWizard
import ug.bweranyangi.portal.screens.ApplyPicker
import ug.bweranyangi.portal.screens.SubmittedScreen
import ug.bweranyangi.portal.screens.TrackScreen
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.SubmitResponse
import ug.bweranyangi.shared.school.School

/** In-app pages. On the web they map to URL hashes like #/apply/s1 */
sealed class Route(val path: String) {
    data object Picker : Route("/apply")
    data class Apply(val cls: EntryClass) : Route("/apply/${cls.slug}")
    data class Done(val id: String) : Route("/done/$id")
    data class Track(val reference: String = "") : Route("/track")
    /** Staff sign-in → admissions dashboard, website management, accounts (internal, not in the public menu) */
    data object Staff : Route("/admissions")
    /** Staff sign-in opening on website management */
    data object StaffWebsite : Route("/staff/website")
    /** Staff sign-in opening on the admissions overview (figures) */
    data object StaffOverview : Route("/overview")
    /** Back to the staff portal, on the section used last ("Dashboard" button) */
    data object Dashboard : Route("/dashboard")
    /** Office app settings: website address, text size, notifications, updates, About */
    data object AppSettings : Route("/app-settings")

    val isStaff: Boolean get() = this is Staff || this is StaffWebsite || this is StaffOverview || this is Dashboard

    companion object {
        fun parse(raw: String): Route {
            val parts = raw.removePrefix("#").trim('/').split('/').filter { it.isNotEmpty() }
            return when (parts.firstOrNull()) {
                "apply" -> EntryClass.fromSlug(parts.getOrNull(1))?.let { Apply(it) } ?: Picker
                "done" -> parts.getOrNull(1)?.let { Done(it) } ?: Picker
                "track" -> Track(parts.getOrNull(1).orEmpty())
                "staff" -> if (parts.getOrNull(1) == "website") StaffWebsite else Staff
                "admissions" -> Staff
                "overview" -> StaffOverview
                "dashboard" -> Dashboard
                "app-settings" -> AppSettings
                else -> Picker
            }
        }
    }
}

/** Phone-sized layouts below this width */
val COMPACT_WIDTH = 720.dp

@Composable
fun PortalApp(platform: PortalPlatform) {
    val api = remember { BwerasApi(platform.apiBaseUrl) }
    // Light or dark look, as last chosen on this computer / browser
    remember { ThemeState.dark = platform.storageGet(Prefs.THEME) == "dark"; true }
    var route by remember { mutableStateOf(Route.parse(platform.currentRoute())) }
    var lastSubmit by remember { mutableStateOf<SubmitResponse?>(null) }
    var badge by remember { mutableStateOf<ImageBitmap?>(null) }
    // Pages visited before this one, for the in-app Back button (the desktop app has no browser back button)
    val history = remember { mutableStateListOf<Route>() }

    fun go(to: Route) {
        if (to == route) return
        history.add(route)
        if (history.size > 30) history.removeAt(0)
        route = to
        platform.setRoute(to.path)
    }

    fun back() {
        val previous = history.removeLastOrNull() ?: return
        route = previous
        platform.setRoute(previous.path)
    }

    // Staff navigation (Dashboard / Back) in the desktop app, and on the web once a staff member has signed in
    val staffNav = platform.isDesktopApp || route.isStaff || isStaffSignedIn(platform)
    fun toDashboard() = go(Route.Dashboard)

    // Text size (office app): Ctrl + / Ctrl − / Ctrl 0 and Settings; remembered on this computer
    var zoom by remember {
        mutableFloatStateOf(if (platform.isDesktopApp) platform.storageGet(Prefs.ZOOM)?.toFloatOrNull()?.let(::zoomClamp) ?: 1f else 1f)
    }
    fun setZoom(z: Float) {
        zoom = zoomClamp(z)
        platform.storageSet(Prefs.ZOOM, zoom.toString())
    }

    // Connection to the school website: checked every 15 s (every 5 s while it is down); data reloads when it returns
    LaunchedEffect(staffNav) {
        if (!staffNav) return@LaunchedEffect
        while (true) {
            val reachable = try {
                api.ping(); true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            if (reachable && !AppSignals.online) AppSignals.reloadAll()
            AppSignals.online = reachable
            delay(if (reachable) 15_000 else 5_000)
        }
    }

    // Office app updates: checked at start and every 6 hours
    var release by remember { mutableStateOf<DesktopAppRelease?>(null) }
    var updateDismissed by remember { mutableStateOf(false) }
    suspend fun checkRelease(): DesktopAppRelease? =
        runCatching { api.desktopRelease() }.getOrNull()?.also { release = it }
    LaunchedEffect(Unit) {
        if (!platform.isDesktopApp) return@LaunchedEffect
        delay(3_000)
        while (true) {
            checkRelease()
            delay(6 * 60 * 60 * 1000L)
        }
    }

    /** Office app keyboard shortcuts; true when the key was used */
    fun shortcut(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        if (e.isAltPressed && e.key == Key.DirectionLeft) {
            if (history.isEmpty()) return false
            back(); return true
        }
        // Ctrl+K (Cmd+K on a Mac): "Find a screen" in the staff portal, in the office app and the browser alike
        if ((e.isCtrlPressed || e.isMetaPressed) && e.key == Key.K && route.isStaff) {
            AppSignals.openFinder++
            return true
        }
        if (!platform.isDesktopApp) return false
        // While the print preview is open: Esc closes it, Ctrl+P prints; other shortcuts wait
        AppSignals.printPreview?.let {
            when {
                e.key == Key.Escape -> AppSignals.printPreview = null
                e.isCtrlPressed && e.key == Key.P -> AppSignals.printNow++
                else -> return false
            }
            return true
        }
        when {
            e.key == Key.F5 -> AppSignals.reloadAll()
            e.isCtrlPressed && (e.key == Key.Equals || e.key == Key.Plus || e.key == Key.NumPadAdd) -> setZoom(zoom + ZOOM_STEP)
            e.isCtrlPressed && (e.key == Key.Minus || e.key == Key.NumPadSubtract) -> setZoom(zoom - ZOOM_STEP)
            e.isCtrlPressed && (e.key == Key.Zero || e.key == Key.NumPad0) -> setZoom(1f)
            e.isCtrlPressed && (e.key == Key.F || e.key == Key.P) -> {
                if (e.key == Key.F) AppSignals.focusSearch = true else AppSignals.printList = true
                AppSignals.showAdmissions++
                if (!route.isStaff) go(Route.Staff)
            }
            else -> return false
        }
        return true
    }

    DisposableEffect(Unit) {
        platform.onRouteChanged { route = Route.parse(it) }
        onDispose { }
    }
    LaunchedEffect(Unit) {
        badge = runCatching { platform.decodeImage(api.bytes("/static/brand/badge.png")) }.getOrNull()
    }

    val currentShortcut by rememberUpdatedState(::shortcut)
    DisposableEffect(platform) {
        platform.setShortcutHandler { e -> currentShortcut(e) }
        onDispose { platform.setShortcutHandler(null) }
    }

    val baseDensity = LocalDensity.current
    BwerasTheme {
      CompositionLocalProvider(LocalDensity provides Density(baseDensity.density * zoom, baseDensity.fontScale)) {
        Surface(
            // Website: keys reach the app here. Office app: the window sends them (setShortcutHandler) so they work even with nothing selected
            Modifier.fillMaxSize().onPreviewKeyEvent { e -> !platform.isDesktopApp && shortcut(e) },
            color = MaterialTheme.colorScheme.background,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val compact = maxWidth < COMPACT_WIDTH
                Column(Modifier.fillMaxSize()) {
                    // The wide staff workspace has its own side menu (school, sections, parents' pages, settings)
                    if (!(route.isStaff && AppSignals.staffShell)) {
                        TopBar(
                            badge, compact, current = route, onNavigate = ::go, onWebsite = { platform.openUrl("/") },
                            staffNav = staffNav, desktop = platform.isDesktopApp,
                        )
                    }
                    if (staffNav && !AppSignals.online) OfflineBar(platform.apiBaseUrl, compact)
                    val newerRelease = release?.takeIf { it.isNewerThan(platform.appVersion) }
                    if (route.isStaff) {
                        // Staff workspace: full window, fixed menu; the staff pages scroll inside it
                        if (newerRelease != null && !updateDismissed) {
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { UpdateNotice(platform, newerRelease, onLater = { updateDismissed = true }) }
                        }
                        val nav = AppNav(
                            badge = badge,
                            onApply = { go(Route.Picker) },
                            onTrack = { go(Route.Track()) },
                            onWebsite = { platform.openUrl("/") },
                            websiteLabel = if (platform.isDesktopApp) "Open the website" else "Public website",
                            onSettings = if (platform.isDesktopApp) ({ go(Route.AppSettings) }) else null,
                            onToggleTheme = { platform.setDarkLook(!ThemeState.dark) },
                        )
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                          CompositionLocalProvider(LocalAppNav provides nav) {
                            when (route) {
                                Route.Staff -> StaffPortal(platform, compact, startTab = StaffTab.Admissions)
                                Route.StaffWebsite -> StaffPortal(platform, compact, startTab = StaffTab.Website)
                                Route.StaffOverview -> StaffPortal(platform, compact, startTab = StaffTab.Overview)
                                else -> StaffPortal(platform, compact, startTab = lastStaffTab(platform) ?: StaffTab.Overview)
                            }
                          }
                        }
                    } else {
                    // Each page opens at its top
                    val pageScroll = rememberScrollState()
                    LaunchedEffect(route) { pageScroll.scrollTo(0) }
                    Box(Modifier.fillMaxSize().verticalScroll(pageScroll), contentAlignment = Alignment.TopCenter) {
                        Column(
                            Modifier.widthIn(max = if (route.isStaff) 1240.dp else 920.dp).fillMaxWidth()
                                .padding(horizontal = if (compact) 14.dp else 28.dp, vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            if (newerRelease != null && !updateDismissed && route != Route.AppSettings) {
                                UpdateNotice(platform, newerRelease, onLater = { updateDismissed = true })
                            }
                            if (staffNav && !route.isStaff && route != Route.AppSettings) {
                                BackBar(canGoBack = history.isNotEmpty(), onBack = ::back, onDashboard = ::toDashboard)
                            }
                            when (val r = route) {
                                Route.Picker -> ApplyPicker(compact, onPick = { go(Route.Apply(it)) }, onTrack = { go(Route.Track()) })
                                is Route.Apply -> ApplicationWizard(
                                    cls = r.cls,
                                    api = api,
                                    platform = platform,
                                    compact = compact,
                                    onBack = { go(Route.Picker) },
                                    onSubmitted = { lastSubmit = it; go(Route.Done(it.id)) },
                                )
                                is Route.Done -> SubmittedScreen(
                                    reference = r.id,
                                    response = lastSubmit?.takeIf { it.id == r.id },
                                    api = api,
                                    platform = platform,
                                    onTrack = { go(Route.Track(r.id)) },
                                    onHome = { if (staffNav) toDashboard() else platform.openUrl("/") },
                                    homeLabel = if (staffNav) "Back to the dashboard" else "Back to the website",
                                )
                                is Route.Track -> TrackScreen(r.reference, api, compact)
                                // Staff pages are shown in the workspace above
                                Route.Staff, Route.StaffWebsite, Route.StaffOverview, Route.Dashboard -> Unit
                                Route.AppSettings -> AppSettingsScreen(
                                    platform = platform,
                                    compact = compact,
                                    zoom = zoom,
                                    onZoom = ::setZoom,
                                    release = release,
                                    onCheckUpdates = { checkRelease() },
                                    onBack = { if (history.isNotEmpty()) back() else toDashboard() },
                                )
                            }
                            Footer(platform, compact)
                        }
                    }
                    }
                }
                // Office app: print preview of an admission list, over everything else
                AppSignals.printPreview?.let { PrintPreviewOverlay(platform, it, compact) }
            }
        }
      }
    }
}

/** Under the top bar while the school website cannot be reached */
@Composable
private fun OfflineBar(address: String, compact: Boolean) {
    Row(
        Modifier.fillMaxWidth().background(Brand.ErrFill).padding(horizontal = if (compact) 14.dp else 28.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "No connection to the school website ($address). You can keep reading what was last loaded; " +
                "saving and changes will work again when the connection returns.",
            color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { AppSignals.reloadAll() }) { Text("Try now", color = Brand.Gold, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun TopBar(
    badge: ImageBitmap?,
    compact: Boolean,
    current: Route,
    onNavigate: (Route) -> Unit,
    onWebsite: () -> Unit,
    staffNav: Boolean,
    desktop: Boolean,
) {
    val websiteLabel = if (desktop) "Open website" else "Website"
    Column(Modifier.fillMaxWidth().background(Brand.gradient)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (compact) 14.dp else 28.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f).clickable { if (staffNav) onNavigate(Route.Dashboard) else onWebsite() }, verticalAlignment = Alignment.CenterVertically) {
                SchoolBadge(badge, if (compact) 42 else 52)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(School.SHORT_NAME, color = Color.White, fontFamily = SerifFont, fontSize = if (compact) 17.sp else 21.sp)
                    Text("${School.MOTTO}, founded ${School.FOUNDED}", color = Brand.Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (!compact) {
                if (staffNav) NavItem("Dashboard", current.isStaff) { onNavigate(Route.Dashboard) }
                NavItem("Apply", current is Route.Picker || current is Route.Apply) { onNavigate(Route.Picker) }
                NavItem("Track application", current is Route.Track) { onNavigate(Route.Track()) }
                TextButton(onClick = onWebsite) { Text(websiteLabel, color = Brand.OnDark) }
                if (desktop) NavItem("Settings", current == Route.AppSettings) { onNavigate(Route.AppSettings) }
            }
            if (staffNav) {
                Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusDot(AppSignals.online)
                    if (!compact) Text(if (AppSignals.online) "Online" else "Offline", color = Brand.OnDark, fontSize = 12.sp)
                }
            }
        }
        if (compact) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                if (staffNav) NavItem("Dashboard", current.isStaff) { onNavigate(Route.Dashboard) }
                NavItem("Apply", current is Route.Picker || current is Route.Apply) { onNavigate(Route.Picker) }
                NavItem("Track", current is Route.Track) { onNavigate(Route.Track()) }
                NavItem("Website", false, onWebsite)
                if (desktop) NavItem("⚙", current == Route.AppSettings) { onNavigate(Route.AppSettings) }
            }
        }
    }
}

/** Shown above Apply / Track pages for staff: a way back without a browser */
@Composable
private fun BackBar(canGoBack: Boolean, onBack: () -> Unit, onDashboard: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Gold50)
            .border(1.dp, Brand.Gold, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (canGoBack) TextButton(onClick = onBack) { Text("‹ Back", color = Brand.Navy900, fontWeight = FontWeight.SemiBold) }
        Text("You are viewing the parents' pages", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Button(onClick = onDashboard, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White)) {
            Text("« Back to the dashboard")
        }
    }
}

@Composable
private fun NavItem(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = if (selected) Brand.Gold else Color.White, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun Footer(platform: PortalPlatform, compact: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.width(48.dp).height(3.dp).background(Brand.Gold))
        Text(School.NAME, color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        Text(School.POSTAL, color = Brand.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        val call: @Composable (Modifier) -> Unit = { m -> FooterAction("Call ${School.PHONE}", m) { platform.openUrl("tel:${School.PHONE_E164}") } }
        val mail: @Composable (Modifier) -> Unit = { m -> FooterAction("Email the school", m) { platform.openUrl("mailto:${School.EMAIL}") } }
        if (compact) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                call(Modifier.fillMaxWidth())
                mail(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                call(Modifier)
                mail(Modifier)
            }
        }
    }
}

@Composable
private fun FooterAction(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).border(1.dp, Brand.Navy100, RoundedCornerShape(50))
            .background(Brand.Surface).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Brand.Navy900, fontWeight = FontWeight.Medium, fontSize = 14.sp) }
}
