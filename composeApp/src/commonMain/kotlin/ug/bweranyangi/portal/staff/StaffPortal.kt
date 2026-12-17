package ug.bweranyangi.portal.staff

import ug.bweranyangi.portal.SerifFont
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Place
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
    Dormitories("Dormitories", AccessArea.Admissions),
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
    // Director of Studies: the second step (authenticator code), then, the first time, the recovery codes
    var challenge by remember { mutableStateOf<ug.bweranyangi.shared.account.TwoStepChallenge?>(null) }
    var finished by remember { mutableStateOf<Pair<StaffApi, LoginResponse>?>(null) }

    fun submit() {
        if (username.isBlank() || password.isBlank()) {
            runner.error = "Enter your username and password"
            return
        }
        runner.run {
            val (api, response) = StaffApi.login(platform.apiBaseUrl, username.trim(), password)
            if (response.twoStep != null) {
                password = ""
                challenge = response.twoStep
                return@run
            }
            if (!response.user.isStaff) {
                runCatching { api.logout() }
                error("This sign-in is for school staff only.")
            }
            onSignedIn(api, response)
        }
    }

    fun submitCode(code: String) {
        val c = challenge ?: return
        runner.run {
            try {
                val (api, response) = StaffApi.loginCode(platform.apiBaseUrl, c.id, code)
                if (response.recoveryCodes.isNotEmpty()) finished = api to response else onSignedIn(api, response)
            } catch (e: Throwable) {
                // Expired or too many tries: back to the password
                if ((e.message ?: "").contains("password again")) challenge = null
                throw e
            }
        }
    }

    val form: @Composable () -> Unit = {
        val done = finished
        val step = challenge
        when {
            done != null -> RecoveryCodes(done.second.recoveryCodes) { onSignedIn(done.first, done.second) }
            step != null -> TwoStepForm(step, runner, onBack = { challenge = null; runner.error = null }) { submitCode(it) }
            else -> LoginForm(username, { username = it }, password, { password = it }, notice, runner) { submit() }
        }
    }
    if (!compact) {
        // Wide screens: the school on the gradient, beside the form
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(28.dp))
                .background(Brand.Surface).border(1.dp, Ws.Line, RoundedCornerShape(28.dp)),
        ) {
            Column(
                Modifier.weight(1f).fillMaxHeight().background(Brand.gradient).padding(40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(92.dp).clip(RoundedCornerShape(50)).border(2.5.dp, Brand.Gold, RoundedCornerShape(50)).padding(5.dp)
                        .clip(RoundedCornerShape(50)).background(Color.White),
                    contentAlignment = Alignment.Center,
                ) { SchoolBadge(LocalAppNav.current?.badge, 62) }
                Spacer(Modifier.height(6.dp))
                Text(School.NAME, color = Color.White, fontFamily = SerifFont, fontSize = 32.sp, lineHeight = 37.sp)
                Text(School.MOTTO, color = Brand.Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
                Text("Online admissions and the school website, in one place.", color = Brand.OnDark.copy(alpha = .85f), fontSize = 15.sp, lineHeight = 22.sp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 40.dp, vertical = 44.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${School.NICKNAME} staff only", color = Brand.Crimson, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Welcome back", color = Ws.Ink, fontFamily = SerifFont, fontSize = 36.sp, lineHeight = 42.sp)
                Spacer(Modifier.height(14.dp))
                form()
            }
        }
        return
    }
    // Phones: one column
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Eyebrow("${School.NICKNAME} staff only")
            Heading("Staff sign in", size = 26)
            Text("Admissions dashboard and website management.", color = Brand.Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Card(Modifier.widthIn(max = 460.dp).fillMaxWidth(), padding = 24) { form() }
    }
}

/** The boxes, the button, and the help under them */
@Composable
private fun LoginForm(
    username: String, onUsername: (String) -> Unit, password: String, onPassword: (String) -> Unit,
    notice: String?, runner: Runner, submit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ErrorNotice(notice)
        OutlinedTextField(
            value = username,
            onValueChange = onUsername,
            label = { Text("Username") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            keyboardActions = KeyboardActions(onDone = { submit() }),
            value = password,
            onValueChange = onPassword,
            label = { Text("Password") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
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
            color = Brand.Muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp),
        )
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
    // "Find a screen" (Ctrl+K, or the search box in the menu)
    var finder by remember { mutableStateOf(false) }
    val finderAsked = remember { AppSignals.openFinder }
    LaunchedEffect(AppSignals.openFinder) { if (AppSignals.openFinder != finderAsked) finder = true }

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
            StaffTab.Dormitories -> ug.bweranyangi.portal.screens.DormitoriesTab(platform, session.api.token, compact, isAdmin = me.role == Role.Admin)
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

    if (finder) {
        val nav = LocalAppNav.current
        FinderDialog(
            buildList {
                tabs.forEach { t -> add(FinderItem(t.label, "Staff portal", tabIcon(t), findWords[t].orEmpty()) { tab = t }) }
                add(FinderItem("Change password", "Your account", Icons.Outlined.Lock, "password") { showPassword = true })
                nav?.let { n -> add(FinderItem(if (ThemeState.dark) "Light look" else "Dark look", "Appearance", Icons.Outlined.Settings, "theme dark light colour") { n.onToggleTheme() }) }
                if (nav != null) {
                    add(FinderItem("Apply for a learner", "For parents", Icons.Outlined.Add, "application form") { nav.onApply() })
                    add(FinderItem("Track an application", "For parents", Icons.Outlined.Search, "status") { nav.onTrack() })
                }
                nav?.onSettings?.let { add(FinderItem("Settings", "Office app", Icons.Outlined.Settings, "server notifications") { it() }) }
                add(FinderItem("Sign out", "Your account", Icons.AutoMirrored.Outlined.ExitToApp, "log out leave") { onSignOut() })
            },
        ) { finder = false }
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
                    SideMenu(me, tabs, tab, onSelect = { tab = it }, onFind = { finder = true })
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        TopStrip(me, tab, onFind = { finder = true }, onPassword = { showPassword = !showPassword }, onSignOut = onSignOut)
                        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(pageScroll), contentAlignment = Alignment.TopCenter) {
                            Column(
                                Modifier.widthIn(max = 1480.dp).fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 40.dp),
                                verticalArrangement = Arrangement.spacedBy(22.dp),
                            ) {
                                if (showPassword) ChangePasswordCard(session.api, forced = false, onExpired = onExpired, onDone = { showPassword = false }, onCancel = { showPassword = false })
                                body()
                            }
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
internal fun tabIcon(t: StaffTab): ImageVector = when (t) {
    StaffTab.Overview -> Icons.Outlined.Home
    StaffTab.Admissions -> Icons.Outlined.Person
    StaffTab.Dormitories -> Icons.Outlined.Place
    StaffTab.Website -> Icons.Outlined.Create
    StaffTab.Accounts -> Icons.Outlined.AccountCircle
    StaffTab.AccessLog -> Icons.Outlined.Lock
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() && it.first().isLetter() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/** Other words people might type in "Find a screen" */
private val findWords = mapOf(
    StaffTab.Overview to "applicants applications numbers summary",
    StaffTab.Admissions to "applicants applications admit walk-in",
    StaffTab.Dormitories to "houses beds rooms dormitory matron boarding",
    StaffTab.Website to "news pages site",
    StaffTab.Accounts to "users passwords staff sign in",
    StaffTab.AccessLog to "security sign-ins log",
)

/** Round icon button for the phone bar (Password, Sign out) */
@Composable
private fun IconChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = .10f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp)) }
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

// =====================================================================================
// Two-step sign-in (Director of Studies)
// =====================================================================================

/** The 6-digit code from the authenticator app; the first time, the QR code to set the app up */
@Composable
private fun TwoStepForm(step: ug.bweranyangi.shared.account.TwoStepChallenge, runner: Runner, onBack: () -> Unit, submit: (String) -> Unit) {
    var code by remember(step.id) { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (step.setup) {
            Text("Set up two-step sign-in", color = Ws.Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                "The Director of Studies account needs a code from your phone as well as the password. This is done once:",
                color = Brand.Navy900, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Text(
                "1. Install Google Authenticator or Microsoft Authenticator on your phone (free).\n" +
                    "2. In the app, tap + and scan this QR code.\n" +
                    "3. Type the 6 digits the app shows.",
                color = Brand.Navy900, fontSize = 14.sp, lineHeight = 21.sp,
            )
            if (step.qr.isNotEmpty()) QrCode(step.qr, 220)
            step.secret?.let {
                Text("Cannot scan? Choose \"Enter a setup key\" in the app and type:", color = Brand.Muted, fontSize = 12.sp)
                Text(it, color = Ws.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        } else {
            Text("Enter the code from your phone", color = Ws.Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                "Open the authenticator app and type the 6 digits shown for Bweranyangi Admissions. Lost your phone? Type one of your recovery codes instead.",
                color = Brand.Navy900, fontSize = 14.sp, lineHeight = 20.sp,
            )
        }
        ErrorNotice(runner.error)
        OutlinedTextField(
            value = code,
            onValueChange = { v -> code = v.filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(12) },
            label = { Text(if (step.setup) "6-digit code" else "Code") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = if (step.setup) KeyboardType.Number else KeyboardType.Text, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (code.isNotBlank()) submit(code) }),
        )
        Button(
            onClick = { submit(code) }, enabled = !runner.busy && code.isNotBlank(), modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = Ws.Btn, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
        ) { Text(if (runner.busy) "Checking…" else if (step.setup) "Finish setting up" else "Sign in") }
        TextButton(onClick = onBack) { Text("Back to the password", color = Brand.Navy900) }
        Text("For your safety this step expires after ${step.minutes} minutes.", color = Brand.Muted, fontSize = 12.sp)
    }
}

/** Shown once after setting up: one-time codes for when the phone is lost */
@Composable
private fun RecoveryCodes(codes: List<String>, onContinue: () -> Unit) {
    var saved by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Two-step sign-in is on", color = Brand.Ok, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(
            "Write these recovery codes down and keep them somewhere safe, away from the phone. If the phone is lost, each code signs you in once instead of the app's code. They are shown only now.",
            color = Brand.Navy900, fontSize = 14.sp, lineHeight = 20.sp,
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.Navy50).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            codes.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth()) {
                    pair.forEach { c -> Text(c, Modifier.weight(1f), color = Ws.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(saved, { saved = it })
            Text("I have written the codes down", color = Brand.Navy900, fontSize = 14.sp)
        }
        Button(
            onClick = onContinue, enabled = saved, modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = Ws.Btn, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
        ) { Text("Continue") }
    }
}

/** Draws a QR code from rows of '1' (dark) and '0' */
@Composable
private fun QrCode(rows: List<String>, sizeDp: Int) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(sizeDp.dp).background(Color.White)) {
            val n = rows.size
            val cell = size.width / n
            rows.forEachIndexed { y, row ->
                row.forEachIndexed { x, c ->
                    if (c == '1') drawRect(Color.Black, topLeft = androidx.compose.ui.geometry.Offset(x * cell, y * cell), size = androidx.compose.ui.geometry.Size(cell + 0.5f, cell + 0.5f))
                }
            }
        }
    }
}
