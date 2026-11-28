package ug.bweranyangi.portal.staff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.FieldPair
import ug.bweranyangi.portal.FormField
import ug.bweranyangi.portal.Notice
import ug.bweranyangi.shared.account.AccessArea
import ug.bweranyangi.shared.account.CreateUserRequest
import ug.bweranyangi.shared.account.CreatedUser
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UpdateAccessRequest
import ug.bweranyangi.shared.account.UserProfile

// =====================================================================================
// Staff accounts (Director of Studies only): who may sign in, and which sections each person may open
// =====================================================================================

/** Short names for the columns of the access table */
private fun AccessArea.short(): String = when (this) {
    AccessArea.Admissions -> "Admissions"
    AccessArea.Website -> "Website"
    AccessArea.AccessLog -> "Access log"
    AccessArea.Accounts -> "Staff accounts"
}

/** What each kind of account is for (shown when choosing it) */
private fun Role.purpose(): String = when (this) {
    Role.Admin -> "Everything: admissions and their settings, website, staff accounts and the access log"
    Role.Admissions -> "Admissions work: reviewing, admitting, placement, lists and parent messages"
    Role.WebsiteManager -> "The public website: news, events, gallery, downloads and visitors' messages"
    else -> ""
}

@Composable
fun AccountsTab(ctx: StaffCtx) {
    var roleFilter by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    var created by remember { mutableStateOf<List<CreatedUser>>(emptyList()) }
    var saved by remember { mutableStateOf<String?>(null) }
    val state = load(ctx) { ctx.api.users() }

    if (created.isNotEmpty()) TemporaryPasswords(created, onDismiss = { created = emptyList() })
    saved?.let { Notice(it, Brand.OkBg, Brand.Ok) }

    if (creating) {
        NewUserForm(ctx, onCreated = { created = listOf(it); creating = false; ctx.bump() }, onCancel = { creating = false })
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton("Add a staff account", Icons.Filled.Add, ActionStyle.Primary) { creating = true; saved = null }
        }
    }

    Loading(state) { users ->
        val staff = users.filter { it.isStaff }

        // Who can open what, at a glance
        AccessMatrix(staff, ctx.me.id, ctx.compact) { id -> editing = id; saved = null }

        SectionCard("All staff accounts", "${staff.size} account${if (staff.size == 1) "" else "s"} • ${staff.count { !it.active }} switched off") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Everyone", roleFilter.isEmpty()) { roleFilter = "" }
                Role.available.forEach { r -> Chip("${r.label} (${staff.count { it.role == r }})", roleFilter == r.name) { roleFilter = r.name } }
                Chip("Switched off (${staff.count { !it.active }})", roleFilter == "off") { roleFilter = "off" }
            }
            FormField("Search name or username", search, { search = it }, null, required = false)
            val shown = staff.filter { u ->
                (roleFilter.isEmpty() || u.role.name == roleFilter || (roleFilter == "off" && !u.active)) &&
                    (search.isBlank() || u.fullName.contains(search, true) || u.username.contains(search, true))
            }
            if (shown.isEmpty()) EmptyNote("No matching accounts.")
            shown.take(200).forEach { u ->
                key(u.id) {
                    HorizontalDivider(color = Ws.Line)
                    UserRow(
                        ctx, u,
                        editing = editing == u.id,
                        onEdit = { editing = if (editing == u.id) null else u.id; saved = null },
                        onReset = { created = listOf(it) },
                        onSaved = { p ->
                            editing = null
                            saved = "${p.fullName}: " + if (!p.active) "account switched off - signed out everywhere." else "can now open ${p.areas.sortedBy { it.ordinal }.joinToString(", ") { it.short() }}."
                            ctx.bump()
                        },
                    )
                }
            }
            if (shown.size > 200) MetaLine("Showing the first 200 - use search to narrow down.")
        }
    }
}

/** Table: one row per staff member, a tick for each section they may open */
@Composable
private fun AccessMatrix(staff: List<UserProfile>, myId: String, compact: Boolean, onEdit: (String) -> Unit) {
    val areas = listOf(AccessArea.Admissions, AccessArea.Website, AccessArea.AccessLog, AccessArea.Accounts)
    SectionCard("Who can open what", "Tap a person to change their access. Only the Director of Studies manages staff accounts.") {
        Column(if (compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
            val nameMod = if (compact) Modifier.width(170.dp) else Modifier.weight(2.2f)
            fun cell(m: Modifier) = if (compact) m.width(96.dp) else m
            Row(Modifier.clip(RoundedCornerShape(8.dp)).background(Ws.Page).padding(vertical = 9.dp, horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Staff member", color = Ws.Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = nameMod)
                areas.forEach { a ->
                    Text(a.short(), color = Ws.Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                        modifier = cell(if (compact) Modifier else Modifier.weight(1f)))
                }
            }
            staff.sortedWith(compareBy({ !it.active }, { it.role.ordinal }, { it.fullName })).forEach { u ->
                Row(
                    Modifier.clickable(enabled = u.id != myId) { onEdit(u.id) }.padding(vertical = 9.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(nameMod) {
                        Text(u.fullName + if (u.id == myId) " (you)" else "", color = if (u.active) Ws.Ink else Ws.Soft, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (u.active) u.role.label else "Switched off", color = if (u.active) Ws.Soft else Brand.Err, fontSize = 11.sp, maxLines = 1)
                    }
                    areas.forEach { a ->
                        Box(cell(if (compact) Modifier else Modifier.weight(1f)), contentAlignment = Alignment.Center) {
                            if (u.active && u.can(a)) {
                                Box(Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(Brand.OkBg), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.Check, contentDescription = "Yes", tint = Brand.Ok, modifier = Modifier.size(15.dp))
                                }
                            } else {
                                Text("-", color = Ws.Line, fontSize = 14.sp)
                            }
                        }
                    }
                }
                HorizontalDivider(color = Ws.Line)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserRow(ctx: StaffCtx, u: UserProfile, editing: Boolean, onEdit: () -> Unit, onReset: (CreatedUser) -> Unit, onSaved: (UserProfile) -> Unit) {
    val runner = rememberRunner(ctx)
    val me = u.id == ctx.me.id
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(50)).background(if (u.active) Brand.Navy50 else Brand.ErrBg),
                contentAlignment = Alignment.Center,
            ) { Icon(if (u.active) Icons.Outlined.Person else Icons.Outlined.Lock, contentDescription = null, tint = if (u.active) Ws.Ink else Brand.Err, modifier = Modifier.size(19.dp)) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(u.fullName + if (me) " (you)" else "", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Ws.Ink)
                Text(u.username, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Ws.Soft)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Badge(u.role.label, Brand.Navy50, Brand.Navy900)
                    if (!u.active) Badge("Switched off", Brand.ErrBg, Brand.Err)
                    if (u.mustChangePassword) Badge("New - must choose a password", Brand.Crimson50, Brand.Crimson)
                    if (u.role != Role.Admin && u.access.isNotEmpty() && u.access.toSet() != AccessArea.defaultFor(u.role)) {
                        Badge("Custom access: " + u.areas.sortedBy { it.ordinal }.joinToString(" + ") { it.short() }, Brand.Gold50, Brand.Navy900)
                    }
                }
            }
            if (!me) {
                ActionButton(if (editing) "Close" else "Change access", style = if (editing) ActionStyle.Quiet else ActionStyle.Primary, onClick = onEdit)
                ActionButton("Reset password", enabled = !runner.busy) { runner.run { onReset(ctx.api.resetPassword(u.id)) } }
            }
        }
        ErrorNotice(runner.error)
        if (editing) AccessEditor(ctx, u, onSaved = onSaved, onCancel = onEdit)
    }
}

/** Change one person's account type, sections, or switch the account off */
@Composable
private fun AccessEditor(ctx: StaffCtx, u: UserProfile, onSaved: (UserProfile) -> Unit, onCancel: () -> Unit) {
    var role by remember(u.id) { mutableStateOf(u.role) }
    var access by remember(u.id) { mutableStateOf(u.areas.filter { it in AccessArea.assignable }.toSet()) }
    var active by remember(u.id) { mutableStateOf(u.active) }
    val runner = rememberRunner(ctx)

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Ws.Radius)).background(Ws.Page).border(1.dp, Ws.Line, RoundedCornerShape(Ws.Radius)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Access for ${u.fullName}", color = Ws.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        AccessChooser(role, access, ctx.compact, onRole = { r -> role = r; access = AccessArea.defaultFor(r).filter { it in AccessArea.assignable }.toSet() }, onAccess = { access = it })

        // Account on / off
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (active) Brand.Surface else Brand.ErrBg)
                .border(1.dp, Ws.Line, RoundedCornerShape(10.dp)).clickable { active = !active }.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = !active, onCheckedChange = { active = !it }, colors = CheckboxDefaults.colors(checkedColor = Brand.ErrFill))
            Column(Modifier.weight(1f)) {
                Text("Switch this account off", color = Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("For staff who have left or are away: they are signed out at once and cannot sign in until switched on again. Nothing is deleted.", color = Ws.Soft, fontSize = 12.sp)
            }
        }

        ErrorNotice(runner.error)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton(if (runner.busy) "Saving…" else "Save access", Icons.Outlined.Check, ActionStyle.Primary, enabled = !runner.busy) {
                if (role != Role.Admin && access.isEmpty()) {
                    runner.error = "Tick at least one section, or switch the account off."
                    return@ActionButton
                }
                runner.run { onSaved(ctx.api.updateAccess(u.id, UpdateAccessRequest(role, access.toList(), active))) }
            }
            ActionButton("Cancel", onClick = onCancel)
        }
    }
}

/** Account type cards, then a tick box for each section (all ticked and fixed for the Director of Studies) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccessChooser(role: Role, access: Set<AccessArea>, compact: Boolean, onRole: (Role) -> Unit, onAccess: (Set<AccessArea>) -> Unit) {
    Text("Account type", color = Ws.Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Role.available.forEach { r ->
            val on = r == role
            Column(
                Modifier.then(if (compact) Modifier.fillMaxWidth() else Modifier.widthIn(min = 220.dp, max = 300.dp))
                    .clip(RoundedCornerShape(12.dp)).background(if (on) Brand.Navy50 else Brand.Surface)
                    .border(if (on) 2.dp else 1.dp, if (on) Brand.Fill else Ws.Line, RoundedCornerShape(12.dp))
                    .clickable { onRole(r) }.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(r.label, color = Ws.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(r.purpose(), color = Ws.Soft, fontSize = 12.sp)
            }
        }
    }
    Text("Sections this person may open", color = Ws.Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        (AccessArea.assignable + AccessArea.Accounts).forEach { a ->
            val director = role == Role.Admin
            val fixed = director || a == AccessArea.Accounts
            val checked = director || a in access
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !fixed) { onAccess(if (a in access) access - a else access + a) }.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked, enabled = !fixed,
                    onCheckedChange = { onAccess(if (it) access + a else access - a) },
                    colors = CheckboxDefaults.colors(checkedColor = Brand.Fill),
                )
                Column(Modifier.weight(1f)) {
                    Text(a.label, color = if (fixed && !checked) Ws.Soft else Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        a.explanation + if (a == AccessArea.Accounts && !director) " - Director of Studies only" else "",
                        color = Ws.Soft, fontSize = 12.sp,
                    )
                }
            }
        }
    }
    if (role != Role.Admin) {
        Text(
            "The admission settings (commitment fee, bank details, places, closing a class) stay with the Director of Studies.",
            color = Ws.Soft, fontSize = 12.sp,
        )
    }
}

@Composable
private fun TemporaryPasswords(list: List<CreatedUser>, onDismiss: () -> Unit) {
    Card(background = Brand.OkBg) {
        SectionTitle("Temporary passwords - copy them now")
        Notice(
            "These are shown only once. Give each person their username and temporary password; " +
                "they will be asked to choose their own password the first time they sign in.",
        )
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                list.forEach { c ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.user.fullName, Modifier.weight(1f), fontSize = 14.sp)
                        Text(c.user.username, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                        Text(c.temporaryPassword, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Navy900)
                    }
                }
            }
        }
        SecondaryButton("I have copied them", onClick = onDismiss)
    }
}

@Composable
private fun NewUserForm(ctx: StaffCtx, onCreated: (CreatedUser) -> Unit, onCancel: () -> Unit) {
    var role by remember { mutableStateOf(Role.Admissions) }
    var access by remember { mutableStateOf(setOf(AccessArea.Admissions)) }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val runner = rememberRunner(ctx)

    LaunchedEffect(role) { runner.error = null }

    SectionCard("New staff account", "Choose the account type, then adjust the sections if this person needs a different mix.") {
        FieldPair(
            ctx.compact,
            { m -> FormField("Full name", fullName, { fullName = it }, null, m) },
            { m -> FormField("Username", username, { username = it }, null, m, hint = "e.g. admissions.kato - letters, numbers and dots") },
        )
        FormField("Phone", phone, { phone = it }, null, Modifier.fillMaxWidth(), required = false)
        AccessChooser(role, access, ctx.compact, onRole = { r -> role = r; access = AccessArea.defaultFor(r).filter { it in AccessArea.assignable }.toSet() }, onAccess = { access = it })
        ErrorNotice(runner.error)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton(if (runner.busy) "Creating…" else "Create account", Icons.Filled.Add, ActionStyle.Primary, enabled = !runner.busy) {
                if (role != Role.Admin && access.isEmpty()) {
                    runner.error = "Tick at least one section this person may open."
                    return@ActionButton
                }
                runner.run {
                    val result = ctx.api.createUser(
                        CreateUserRequest(
                            username = username.trim(),
                            fullName = fullName.trim(),
                            role = role,
                            access = if (role == Role.Admin) emptyList() else access.toList(),
                            phone = phone.trim().ifBlank { null },
                        ),
                    )
                    onCreated(result)
                }
            }
            ActionButton("Cancel", onClick = onCancel)
        }
    }
}
