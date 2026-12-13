package ug.bweranyangi.portal.staff

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ug.bweranyangi.portal.AppSignals
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.LocalAppNav
import ug.bweranyangi.portal.SchoolBadge
import ug.bweranyangi.portal.SerifFont
import ug.bweranyangi.portal.StatusDot
import ug.bweranyangi.portal.ThemeState
import ug.bweranyangi.shared.account.UserProfile
import ug.bweranyangi.shared.school.School

/*
 * The frame around every staff page (office app and web portal alike):
 * a side menu on the plum-to-wine gradient, a slim top bar with where you are,
 * the light/dark switch and the signed-in person, and "Find a screen" (Ctrl+K).
 */

/** Gold initials on the gradient, in a thin gold ring (the same as the phone app) */
@Composable
fun Avatar(name: String, size: Int = 34) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Brand.gradient).border(1.5.dp, Brand.Gold, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(nameInitials(name), color = Brand.Gold, fontFamily = SerifFont, fontSize = (size * 0.4).sp)
    }
}

fun nameInitials(name: String): String =
    name.replace(Regex("""\(.*?\)"""), "").split(' ')
        .filter { it.isNotBlank() && it.first().isLetter() && it.trimEnd('.').lowercase() !in setOf("mr", "mrs", "ms", "miss", "dr", "rev", "sr", "fr") }
        .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/** The side menu */
@Composable
internal fun SideMenu(
    me: UserProfile,
    tabs: List<StaffTab>,
    current: StaffTab,
    onSelect: (StaffTab) -> Unit,
    onFind: () -> Unit,
) {
    val nav = LocalAppNav.current
    var parentsOpen by remember { mutableStateOf(true) }
    Column(Modifier.width(264.dp).fillMaxHeight().background(Brand.sideGradient)) {
        // School and "staff portal"
        Row(
            Modifier.fillMaxWidth().clickable { onSelect(tabs.first()) }.padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SchoolBadge(nav?.badge, 40)
            Column {
                Text("Bweranyangi\nGirls' S.S", color = Color.White, fontFamily = SerifFont, fontSize = 18.sp, lineHeight = 21.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Staff portal", color = Brand.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    StatusDot(AppSignals.online, 7)
                }
            }
        }
        // Find a screen
        Row(
            Modifier.padding(horizontal = 14.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = .08f)).border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(12.dp))
                .clickable(onClick = onFind).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Search, null, tint = Brand.OnDark.copy(alpha = .75f), modifier = Modifier.size(18.dp))
            Text("Find a screen", color = Brand.OnDark.copy(alpha = .8f), fontSize = 13.sp, modifier = Modifier.weight(1f))
            KeyCap("Ctrl K", onDark = true)
        }
        Spacer(Modifier.height(10.dp))
        // Sections
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("Menu", color = Brand.OnDark.copy(alpha = .62f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 6.dp))
            tabs.forEach { t ->
                val fresh = if (t == StaffTab.Admissions) AppSignals.newApplications else 0
                MenuItem(t.label, tabIcon(t), t == current, if (fresh > 0) "$fresh new" else null) { onSelect(t) }
            }
            Spacer(Modifier.height(6.dp))
            if (nav != null && me.isStaff) {
                GroupHeader("For parents", parentsOpen, false) { parentsOpen = !parentsOpen }
                AnimatedVisibility(parentsOpen, enter = expandVertically(), exit = shrinkVertically()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MenuItem("Apply for a learner", Icons.Outlined.Add, false, null, nav.onApply)
                        MenuItem("Track an application", Icons.Outlined.Search, false, null, nav.onTrack)
                        MenuItem(nav.websiteLabel.removeSuffix(" ↗"), Icons.Outlined.Share, false, null, nav.onWebsite)
                    }
                }
            }
        }
        if (!AppSignals.online) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusDot(false, 8)
                Text("Offline, trying again", color = Brand.OnDark.copy(alpha = .85f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun GroupHeader(label: String, open: Boolean, holdsCurrent: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) 0f else -90f, label = "chevron")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = if (holdsCurrent && !open) Brand.Gold else Brand.OnDark.copy(alpha = .62f),
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
        )
        Icon(Icons.Outlined.KeyboardArrowDown, if (open) "Fold away" else "Open", tint = Brand.OnDark.copy(alpha = .5f), modifier = Modifier.size(18.dp).rotate(turn))
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, selected: Boolean, badge: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White.copy(alpha = .13f) else Color.Transparent)
            .clickable(onClick = onClick).padding(start = 0.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(Modifier.width(3.dp).height(34.dp).clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)).background(if (selected) Brand.Gold else Color.Transparent))
        Icon(icon, null, tint = if (selected) Brand.Gold else Brand.OnDark.copy(alpha = .72f), modifier = Modifier.size(18.dp))
        Text(
            label, color = if (selected) Color.White else Brand.OnDark.copy(alpha = .9f),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (badge != null) {
            Text(
                badge, color = Brand.Navy950, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Brand.Gold).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

/** A keyboard key, e.g. "Ctrl K" */
@Composable
fun KeyCap(text: String, onDark: Boolean = false) {
    Text(
        text, color = if (onDark) Brand.OnDark.copy(alpha = .7f) else Ws.Soft, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .background(if (onDark) Color.White.copy(alpha = .10f) else Brand.Navy50)
            .border(1.dp, if (onDark) Color.White.copy(alpha = .12f) else Ws.Line, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** The slim bar above every page: where you are, the light/dark switch, and the signed-in person */
@Composable
internal fun TopStrip(
    me: UserProfile,
    current: StaffTab,
    onFind: () -> Unit,
    onPassword: () -> Unit,
    onSignOut: () -> Unit,
) {
    val nav = LocalAppNav.current
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(Ws.Page)) {
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(start = 32.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Where you are
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Staff portal", color = Ws.Soft, fontSize = 14.sp)
                Text("/", color = Ws.Line, fontSize = 14.sp)
                Text(current.label, color = Ws.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            // Find a screen (for the keyboard-shy)
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Brand.Surface).border(1.dp, Ws.Line, RoundedCornerShape(50))
                    .clickable(onClick = onFind).padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Search, null, tint = Ws.Soft, modifier = Modifier.size(16.dp))
                Text("Find", color = Ws.Soft, fontSize = 13.sp)
                KeyCap("Ctrl K")
            }
            // Light / dark
            nav?.let { n ->
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Brand.Surface).border(1.dp, Ws.Line, CircleShape).clickable(onClick = n.onToggleTheme),
                    contentAlignment = Alignment.Center,
                ) { ThemeGlyph(Ws.Ink, 15) }
            }
            // The signed-in person
            Box {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).clickable { menu = true }.padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Avatar(me.fullName, 34)
                    Column(Modifier.widthIn(max = 200.dp)) {
                        Text(me.fullName, color = Ws.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(me.role.label, color = Ws.Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Outlined.KeyboardArrowDown, "Menu", tint = Ws.Soft, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(14.dp), containerColor = Brand.Surface) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(me.fullName, color = Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(me.username, color = Ws.Soft, fontSize = 12.sp)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Ws.Line))
                    DropdownMenuItem(
                        text = { Text(if (ThemeState.dark) "Light look" else "Dark look", color = Ws.Ink) },
                        leadingIcon = { ThemeGlyph(Ws.Soft, 16) },
                        onClick = { menu = false; nav?.onToggleTheme?.invoke() },
                    )
                    DropdownMenuItem(
                        text = { Text("Change password", color = Ws.Ink) },
                        leadingIcon = { Icon(Icons.Outlined.Lock, null, tint = Ws.Soft, modifier = Modifier.size(18.dp)) },
                        onClick = { menu = false; onPassword() },
                    )
                    nav?.onSettings?.let { open ->
                        DropdownMenuItem(
                            text = { Text("Settings", color = Ws.Ink) },
                            leadingIcon = { Icon(Icons.Outlined.Settings, null, tint = Ws.Soft, modifier = Modifier.size(18.dp)) },
                            onClick = { menu = false; open() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Sign out", color = Brand.Err, fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ExitToApp, null, tint = Brand.Err, modifier = Modifier.size(18.dp)) },
                        onClick = { menu = false; onSignOut() },
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ws.Line))
    }
}

/** One thing "Find a screen" can do */
internal class FinderItem(val label: String, val where: String, val icon: ImageVector, val words: String = "", val run: () -> Unit)

/** "Find a screen": type part of a name, arrows to choose, Enter to open, Esc to close */
@Composable
internal fun FinderDialog(items: List<FinderItem>, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) items else items.filter { i ->
        val hay = "${i.label} ${i.where} ${i.words}".lowercase()
        q.split(' ').filter { it.isNotBlank() }.all { hay.contains(it) }
    }.sortedBy { if (it.label.lowercase().startsWith(q)) 0 else 1 }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(q) { chosen = 0 }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(top = 80.dp).widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(20.dp)).background(Brand.Surface).border(1.dp, Ws.Line, RoundedCornerShape(20.dp)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Search, null, tint = Brand.Crimson, modifier = Modifier.size(22.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Find a screen: admissions, website, accounts...", color = Ws.Soft, fontSize = 17.sp)
                    BasicTextField(
                        query, { query = it }, singleLine = true,
                        textStyle = TextStyle(color = Ws.Ink, fontSize = 17.sp, fontFamily = ug.bweranyangi.portal.SansFont),
                        cursorBrush = SolidColor(Brand.Crimson),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (e.key) {
                                Key.DirectionDown -> { chosen = (chosen + 1).coerceAtMost((shown.size - 1).coerceAtLeast(0)); true }
                                Key.DirectionUp -> { chosen = (chosen - 1).coerceAtLeast(0); true }
                                Key.Enter, Key.NumPadEnter -> { shown.getOrNull(chosen)?.let { onClose(); it.run() }; true }
                                Key.Escape -> { onClose(); true }
                                else -> false
                            }
                        },
                    )
                }
                KeyCap("Esc")
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ws.Line))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(8.dp)) {
                if (shown.isEmpty()) {
                    Text("Nothing called \"$query\". Try another word.", color = Ws.Soft, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                }
                shown.forEachIndexed { i, item ->
                    val on = i == chosen
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Brand.Navy50 else Color.Transparent)
                            .clickable { onClose(); item.run() }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Brand.gradient else SolidColor(Brand.Navy50)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(item.icon, null, tint = if (on) Brand.Gold else Ws.Soft, modifier = Modifier.size(17.dp)) }
                        Text(item.label, color = Ws.Ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        Text(item.where, color = Ws.Soft, fontSize = 12.sp)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().background(Brand.Navy50).padding(horizontal = 18.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KeyCap("↑ ↓"); Text("choose", color = Ws.Soft, fontSize = 12.sp)
                KeyCap("Enter"); Text("open", color = Ws.Soft, fontSize = 12.sp)
            }
        }
    }
}
