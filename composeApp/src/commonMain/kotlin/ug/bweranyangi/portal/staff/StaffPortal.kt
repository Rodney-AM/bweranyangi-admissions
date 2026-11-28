package ug.bweranyangi.portal.staff

import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.DisposableEffect
import ug.bweranyangi.portal.LocalAppNav
import ug.bweranyangi.portal.SchoolBadge
import ug.bweranyangi.portal.StatusDot
import ug.bweranyangi.portal.ThemeState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import ug.bweranyangi.portal.AppSignals
import ug.bweranyangi.portal.OnAppRefresh
import ug.bweranyangi.portal.Prefs
import ug.bweranyangi.shared.api.ApplicantGroup
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.api.OfflineCache
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ug.bweranyangi.shared.account.STAFF_IDLE_MINUTES
import ug.bweranyangi.shared.account.AccessArea
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.Eyebrow
import ug.bweranyangi.portal.Heading
import ug.bweranyangi.portal.Pill
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.portal.website.WebsiteTab
import ug.bweranyangi.portal.screens.AdmissionsDashboard
import ug.bweranyangi.portal.screens.AdmissionsOverview
import ug.bweranyangi.shared.api.StaffApi
import ug.bweranyangi.shared.account.LoginResponse
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.school.School

private const val TOKEN_KEY = "bweras.staff.token"
private const val LAST_TAB_KEY = "bweras.staff.tab"

/** A staff member is signed in on this device (browser tab or desktop app) */
fun isStaffSignedIn(platform: PortalPlatform): Boolean =
    (platform.sessionGet(TOKEN_KEY) ?: platform.storageGet(TOKEN_KEY)) != null

/** The staff section used last, so "Dashboard" reopens where the person left off */
fun lastStaffTab(platform: PortalPlatform): StaffTab? =
    platform.sessionGet(LAST_TAB_KEY)?.let { name -> StaffTab.entries.firstOrNull { it.name == name } }

private class Session(val api: StaffApi, val me: UserProfile)

/** Sections of the staff portal */
enum class StaffTab(val label: String, val area: AccessArea) {
    Overview("Overview", AccessArea.Admissions),
    Admissions("Admissions", AccessArea.Admissions),
    Website("Website", AccessArea.Website),
    Accounts("Staff accounts", AccessArea.Accounts),
    AccessLog("Access log", AccessArea.AccessLog),
}

/** Which tabs this person sees: the sections the Director of Studies gave them (the server enforces the same rules) */
private fun tabsFor(me: UserProfile): List<StaffTab> = StaffTab.entries.filter { me.can(it.area) }

/**
 * Bweranyangi staff portal: admissions dashboard, website management, staff accounts and the access log.
 * Director of Studies (Admin) sees every section; admissions officers see the admissions dashboard only.
 */
@Composable
fun StaffPortal(platform: PortalPlatform, compact: Boolean, startTab: StaffTab = StaffTab.Admissions) {
    var session by remember { mutableStateOf<Session?>(null) }
    var restoring by remember { mutableStateOf((platform.sessionGet(TOKEN_KEY) ?: platform.storageGet(TOKEN_KEY)) != null) }
    val activity = remember { ActivityClock() }
    var expiredMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun signedIn(api: StaffApi, response: LoginResponse) {
        // Staff sessions are forgotten when the browser closes (shared office computers)
        platform.sessionSet(TOKEN_KEY, api.token)
        platform.storageSet(TOKEN_KEY, null)
        activity.touch()
        session = Session(api, response.user)
        expiredMessage = null
    }

    fun signOut(message: String? = null) {
        val old = session
        session = null
        platform.storageSet(TOKEN_KEY, null)
        platform.sessionSet(TOKEN_KEY, null)
        expiredMessage = message
        // Forget the copy of admissions data kept for reading offline
        OfflineCache.clear()
        AppSignals.newApplications = 0
        if (old != null) scope.launch { old.api.logout() }
    }

    // Stay signed in across visits
    LaunchedEffect(Unit) {
        val token = platform.sessionGet(TOKEN_KEY) ?: platform.storageGet(TOKEN_KEY)
        if (token != null) {
            val api = StaffApi(platform.apiBaseUrl, token)
            val me = runCatching { api.me() }.getOrNull()
            if (me != null && me.user.isStaff) {
                signedIn(api, me)
            } else {
                platform.storageSet(TOKEN_KEY, null)
                platform.sessionSet(TOKEN_KEY, null)
            }
        }
        restoring = false
    }

    val current = session
    when {
        restoring -> Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Brand.Navy900)
        }
        current == null -> StaffPage { LoginScreen(platform, compact, expiredMessage, onSignedIn = ::signedIn) }
        current.me.mustChangePassword -> StaffPage {
            ChangePasswordCard(
                api = current.api,
                forced = true,
                onExpired = { signOut("Your session has ended. Please sign in again.") },
                onDone = {
                    scope.launch {
                        runCatching { current.api.me() }.getOrNull()?.let { session = Session(current.api, it.user) }
                    }
                },
                onCancel = { signOut() },
            )
        }
        else -> {
            // Staff are signed out automatically after a period without activity
            run {
                LaunchedEffect(current.api.token) {
                    activity.touch()
                    var lastPing = TimeSource.Monotonic.markNow()
                    while (true) {
                        delay(20_000)
                        if (activity.idleMinutes() >= STAFF_IDLE_MINUTES) {
                            signOut("You were signed out after $STAFF_IDLE_MINUTES minutes without activity. Please sign in again.")
                            break
                        }
                        // Still working (e.g. reading or typing a long form): keep the server session alive too
                        if (activity.idleMinutes() < 2 && lastPing.elapsedNow().inWholeMinutes >= 5) {
                            lastPing = TimeSource.Monotonic.markNow()
                            runCatching { current.api.me() }
                        }
                    }
                }
            }
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            activity.touch()
                        }
                    }
                },
            ) {
                StaffShell(
                    platform = platform,
                    compact = compact,
                    session = current,
                    startTab = startTab,
                    onSignOut = { signOut() },
                    onExpired = { signOut("Your session has ended. Please sign in again.") },
                )
            }
        }
    }
}

/** Remembers when the user last touched, clicked or moved the mouse (not part of the UI state) */
private class ActivityClock {
    private var last = TimeSource.Monotonic.markNow()
    fun touch() { last = TimeSource.Monotonic.markNow() }
    fun idleMinutes(): Long = last.elapsedNow().inWholeMinutes
}

// =====================================================================================
// Sign in
// =====================================================================================

@Composable
private fun LoginScreen(platform: PortalPlatform, compact: Boolean, notice: String?, onSignedIn: (StaffApi, LoginResponse) -> Unit) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val runner = rememberRunner(null)

    fun submit() {
        if (username.isBlank() || password.isBlank()) {
            runner.error = "Enter your username and password"
            return
        }
        runner.run {
            val (api, response) = StaffApi.login(platform.apiBaseUrl, username.trim(), password)
            if (!response.user.isStaff) {
                runCatching { api.logout() }
                error("This sign-in is for school staff only.")
            }
            onSignedIn(api, response)
        }
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Eyebrow("${School.NICKNAME} staff only")
            Heading("Staff sign in", size = if (compact) 26 else 32)
            Text(
                "Admissions dashboard and website management.",
                color = Brand.Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
        Card(Modifier.widthIn(max = 460.dp).fillMaxWidth(), padding = 24) {
            ErrorNotice(notice)
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                keyboardActions = KeyboardActions(onDone = { submit() }),
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                // Enter signs in (also on the office computer's keyboard)
                modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                        submit(); true
                    } else false
                },
            )
            ErrorNotice(runner.error)
            PrimaryButton("Sign in", busy = runner.busy, modifier = Modifier.fillMaxWidth()) { submit() }
            Text(
                "Forgot your password? Ask the Director of Studies to reset it. " +
                    "You are signed out after $STAFF_IDLE_MINUTES minutes without activity.",
                color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

// =====================================================================================
// Change password
// =====================================================================================

@Composable
fun ChangePasswordCard(api: StaffApi, forced: Boolean, onExpired: () -> Unit, onDone: () -> Unit, onCancel: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val runner = remember { Runner(scope, onExpired) }

    Card(Modifier.widthIn(max = 520.dp).fillMaxWidth(), padding = 24) {
        Heading(if (forced) "Choose your own password" else "Change password", size = 22)
        if (forced) {
            Text(
                "You signed in with a temporary password. Choose a new one that only you know before you continue.",
                color = Brand.Muted, fontSize = 14.sp,
            )
        }
        listOf(
            Triple(if (forced) "Temporary password" else "Current password", current) { v: String -> current = v },
            Triple("New password", new) { v: String -> new = v },
            Triple("Type the new password again", confirm) { v: String -> confirm = v },
        ).forEach { (label, value, set) ->
            OutlinedTextField(
                value = value,
                onValueChange = set,
                label = { Text(label) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text("At least 8 characters, with letters and numbers.", color = Brand.Muted, fontSize = 13.sp)
        ErrorNotice(runner.error)
        if (done) SuccessNotice("Password changed.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Save password", busy = runner.busy) {
                when {
                    new != confirm -> runner.error = "The two new passwords do not match"
                    new.length < 8 -> runner.error = "Use at least 8 characters"
                    else -> runner.run {
                        api.changePassword(current, new)
                        done = true
                        current = ""; new = ""; confirm = ""
                        onDone()
                    }
                }
            }
            SecondaryButton(if (forced) "Sign out" else "Close", onClick = onCancel)
        }
    }
}

// =====================================================================================
// Signed-in shell
// =====================================================================================

@Composable
private fun StaffShell(platform: PortalPlatform, compact: Boolean, session: Session, startTab: StaffTab, onSignOut: () -> Unit, onExpired: () -> Unit) {
    val me = session.me
    val tabs = tabsFor(me)
    var tab by remember { mutableStateOf(startTab.takeIf { it in tabs } ?: tabs.first()) }
    var refresh by remember { mutableIntStateOf(0) }
    var showPassword by remember { mutableStateOf(false) }

    val ctx = StaffCtx(
        api = session.api,
        me = me,
        platform = platform,
        compact = compact,
        refresh = refresh,
        bump = { refresh++ },
        onExpired = onExpired,
    )

    // Access log: tell the server which section was opened. A section reached by link that this
    // account may not use is reported too (the server records it as blocked).
    LaunchedEffect(session.api.token) {
        if (startTab !in tabs && startTab != StaffTab.Overview) session.api.reportAccess(startTab.area)
    }
    LaunchedEffect(tab) {
        platform.sessionSet(LAST_TAB_KEY, tab.name)
        session.api.reportAccess(tab.area)
    }
    // F5 / connection back: reload; Ctrl+F / Ctrl+P: go to the Admissions section
    OnAppRefresh { refresh++ }
    val admissionsRequest = remember { AppSignals.showAdmissions }
    LaunchedEffect(AppSignals.showAdmissions) {
        if (AppSignals.showAdmissions != admissionsRequest && StaffTab.Admissions in tabs) tab = StaffTab.Admissions
    }
    if (me.can(AccessArea.Admissions)) NewApplicationsWatch(platform, session.api.token, onAdmissionsTab = tab == StaffTab.Admissions)

    val body: @Composable () -> Unit = {
        when (tab) {
            StaffTab.Overview -> AdmissionsOverview(platform, session.api.token, compact)
            StaffTab.Admissions -> AdmissionsDashboard(platform, session.api.token, compact, isAdmin = me.role == Role.Admin)
            StaffTab.Website -> WebsiteTab(ctx)
            StaffTab.Accounts -> {
                PageHeader("Administration", "Staff accounts", "Who can sign in, which sections each person may open, password resets and switching accounts off.", compact)
                AccountsTab(ctx)
            }
            StaffTab.AccessLog -> {
                PageHeader("Security", "Access log", "Every sign-in and important action, with the time and the computer it came from.", compact)
                AccessLogTab(ctx)
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ws.Page)) {
        // Fixed side menu on laptops and desktops; a compact bar and tabs on phones and narrow windows
        val wide = maxWidth >= 980.dp
        DisposableEffect(wide) {
            AppSignals.staffShell = wide
            onDispose { AppSignals.staffShell = false }
        }
        val pageScroll = rememberScrollState()
        LaunchedEffect(tab) { pageScroll.scrollTo(0) }
        CompositionLocalProvider(LocalWorkspaceHeight provides maxHeight) {
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    Sidebar(me, tabs, tab, onSelect = { tab = it }, onPassword = { showPassword = !showPassword }, onSignOut = onSignOut)
                    Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(pageScroll), contentAlignment = Alignment.TopCenter) {
                        Column(
                            Modifier.widthIn(max = 1480.dp).fillMaxWidth().padding(horizontal = 32.dp, vertical = 26.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            if (showPassword) ChangePasswordCard(session.api, forced = false, onExpired = onExpired, onDone = { showPassword = false }, onCancel = { showPassword = false })
                            body()
                        }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(pageScroll).padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CompactUserBar(me, onPassword = { showPassword = !showPassword }, onSignOut = onSignOut)
                    if (tabs.size > 1) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tabs.forEach { t -> Chip(tabLabel(t), t == tab) { tab = t } }
                        }
                    }
                    if (showPassword) ChangePasswordCard(session.api, forced = false, onExpired = onExpired, onDone = { showPassword = false }, onCancel = { showPassword = false })
                    body()
                }
            }
        }
    }
}

/** Icon for each part of the staff portal */
private fun tabIcon(t: StaffTab): ImageVector = when (t) {
    StaffTab.Overview -> Icons.Outlined.Home
    StaffTab.Admissions -> Icons.Outlined.Person
    StaffTab.Website -> Icons.Outlined.Create
    StaffTab.Accounts -> Icons.Outlined.AccountCircle
    StaffTab.AccessLog -> Icons.Outlined.Lock
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() && it.first().isLetter() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/** The fixed menu on the left: school, sections, and the signed-in person with Password / Sign out */
@Composable
private fun Sidebar(me: UserProfile, tabs: List<StaffTab>, current: StaffTab, onSelect: (StaffTab) -> Unit, onPassword: () -> Unit, onSignOut: () -> Unit) {
    Column(
        Modifier.width(248.dp).fillMaxHeight().background(Brand.Navy950).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val nav = LocalAppNav.current
        Row(
            Modifier.padding(start = 6.dp, bottom = 20.dp).clickable { onSelect(tabs.first()) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SchoolBadge(nav?.badge, 42)
            Column {
                Text(School.SHORT_NAME, color = Color.White, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 18.sp)
                Text("STAFF PORTAL", color = Brand.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
            }
        }
        Text("MENU", color = Brand.OnDark.copy(alpha = .55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, modifier = Modifier.padding(start = 10.dp, bottom = 4.dp))
        tabs.forEach { t ->
            val selected = t == current
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Color.White.copy(alpha = .10f) else Color.Transparent)
                    .clickable { onSelect(t) }.padding(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.width(3.dp).height(38.dp).background(if (selected) Brand.Gold else Color.Transparent))
                Icon(tabIcon(t), contentDescription = null, tint = if (selected) Brand.Gold else Brand.OnDark.copy(alpha = .8f), modifier = Modifier.size(20.dp))
                Text(
                    t.label,
                    color = if (selected) Color.White else Brand.OnDark,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                val fresh = if (t == StaffTab.Admissions) AppSignals.newApplications else 0
                if (fresh > 0) {
                    Text(
                        "$fresh new",
                        color = Brand.Navy950, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Brand.Gold).padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
        if (nav != null) {
            Text(
                "PARENTS' PAGES", color = Brand.OnDark.copy(alpha = .55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp,
                modifier = Modifier.padding(start = 10.dp, top = 18.dp, bottom = 4.dp),
            )
            SideLink("Apply for a learner", Icons.Outlined.Add, nav.onApply)
            SideLink("Track an application", Icons.Outlined.Search, nav.onTrack)
            SideLink(nav.websiteLabel, Icons.Outlined.Share, nav.onWebsite)
        }
        Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
        // Connection, settings and theme
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusDot(AppSignals.online, 8)
            Text(if (AppSignals.online) "Connected" else "Offline - retrying", color = Brand.OnDark.copy(alpha = .8f), fontSize = 12.sp, modifier = Modifier.weight(1f))
        }
        nav?.let { n -> ThemeLink(n.onToggleTheme) }
        nav?.onSettings?.let { SideLink("Settings", Icons.Outlined.Settings, it) }
        // Signed-in person
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .06f)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(Brand.Gold), contentAlignment = Alignment.Center) {
                    Text(initials(me.fullName), color = Brand.Navy950, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text(me.fullName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(me.role.label, color = Brand.OnDark.copy(alpha = .75f), fontSize = 11.sp, maxLines = 2, lineHeight = 14.sp, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SidebarButton("Password", Icons.Outlined.Lock, Modifier.weight(1f), onPassword)
                SidebarButton("Sign out", Icons.AutoMirrored.Outlined.ExitToApp, Modifier.weight(1f), onSignOut)
            }
        }
    }
}

/** Round icon button for the phone bar (Password, Sign out) */
@Composable
private fun IconChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .10f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp)) }
}

/** "Dark look" / "Light look" switch in the side menu */
@Composable
private fun ThemeLink(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(18.dp), contentAlignment = Alignment.Center) { ThemeGlyph(Brand.OnDark.copy(alpha = .75f), 15) }
        Text("Dark look", color = Brand.OnDark.copy(alpha = .9f), fontSize = 13.sp, modifier = Modifier.weight(1f))
        // Small switch
        Box(
            Modifier.width(32.dp).height(18.dp).clip(RoundedCornerShape(50)).background(if (ThemeState.dark) Brand.Gold else Color.White.copy(alpha = .18f)).padding(2.dp),
            contentAlignment = if (ThemeState.dark) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(14.dp).clip(RoundedCornerShape(50)).background(if (ThemeState.dark) Color(0xFF17123D) else Color.White)) }
    }
}

/** A quieter link in the side menu (parents' pages, settings) */
@Composable
private fun SideLink(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Brand.OnDark.copy(alpha = .65f), modifier = Modifier.size(18.dp))
        Text(text, color = Brand.OnDark.copy(alpha = .9f), fontSize = 13.sp)
    }
}

@Composable
private fun SidebarButton(text: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = .08f)).clickable(onClick = onClick).padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Brand.OnDark, modifier = Modifier.size(15.dp))
        Text(" $text", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Phones and narrow windows: who is signed in, with Password / Sign out */
@Composable
private fun CompactUserBar(me: UserProfile, onPassword: () -> Unit, onSignOut: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Navy950).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(Brand.Gold), contentAlignment = Alignment.Center) {
            Text(initials(me.fullName), color = Brand.Navy950, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(me.fullName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, lineHeight = 16.sp, overflow = TextOverflow.Ellipsis)
            Text(me.role.label, color = Brand.OnDark, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LocalAppNav.current?.let { n ->
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .10f)).clickable(onClick = n.onToggleTheme),
                contentAlignment = Alignment.Center,
            ) { ThemeGlyph(Color.White, 16) }
        }
        IconChip(Icons.Outlined.Lock, "Change password", onPassword)
        IconChip(Icons.AutoMirrored.Outlined.ExitToApp, "Sign out", onSignOut)
    }
}

/** Sign-in and password pages: centred, scrolling on their own inside the workspace */
@Composable
private fun StaffPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 920.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            content = content,
        )
    }
}

/** Menu label, with the number of new applications on "Admissions" */
private fun tabLabel(t: StaffTab): String {
    val fresh = if (t == StaffTab.Admissions) AppSignals.newApplications else 0
    return if (fresh > 0) "${t.label} ($fresh new)" else t.label
}

/**
 * Every minute: counts all applications. When there are more than last time, the office app shows a
 * Windows notification (unless switched off in Settings); the menu shows how many arrived since this
 * person last opened Admissions. Counts are kept on this computer.
 */
@Composable
private fun NewApplicationsWatch(platform: PortalPlatform, token: String, onAdmissionsTab: Boolean) {
    val api = remember(token) { BwerasApi(platform.apiBaseUrl, token) }
    DisposableEffect(api) { onDispose { api.close() } }
    var total by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(api) {
        while (true) {
            val counts = ApplicantGroup.entries.map { g -> runCatching { api.stats(g).total }.getOrNull() }
            if (counts.none { it == null }) {
                val now = counts.sumOf { it ?: 0 }
                val seen = platform.storageGet(Prefs.SEEN_APPLICATIONS)?.toIntOrNull()
                if (seen == null || now < seen) {
                    platform.storageSet(Prefs.SEEN_APPLICATIONS, now.toString())
                } else if (now > seen) {
                    val fresh = now - seen
                    if (platform.storageGet(Prefs.NOTIFY) != "off") {
                        platform.showNotification(
                            if (fresh == 1) "1 new application" else "$fresh new applications",
                            "Open Admissions in the staff portal to review ${if (fresh == 1) "it" else "them"}.",
                        )
                    }
                    platform.storageSet(Prefs.SEEN_APPLICATIONS, now.toString())
                }
                if (platform.storageGet(Prefs.VIEWED_APPLICATIONS) == null) platform.storageSet(Prefs.VIEWED_APPLICATIONS, now.toString())
                total = now
            }
            delay(60_000)
        }
    }

    LaunchedEffect(total, onAdmissionsTab) {
        val now = total ?: return@LaunchedEffect
        if (onAdmissionsTab) platform.storageSet(Prefs.VIEWED_APPLICATIONS, now.toString())
        val viewed = platform.storageGet(Prefs.VIEWED_APPLICATIONS)?.toIntOrNull() ?: now
        AppSignals.newApplications = (now - viewed).coerceAtLeast(0)
    }
}
