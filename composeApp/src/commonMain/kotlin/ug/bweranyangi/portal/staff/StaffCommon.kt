package ug.bweranyangi.portal.staff

import ug.bweranyangi.portal.friendlyError
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Notice
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.shared.api.AuthException
import ug.bweranyangi.shared.api.StaffApi
import ug.bweranyangi.shared.api.PickedFile
import ug.bweranyangi.shared.account.Role
import ug.bweranyangi.shared.account.UserProfile

/** Everything a staff tab needs: who is signed in and how to refresh */
class StaffCtx(
    val api: StaffApi,
    val me: UserProfile,
    val platform: PortalPlatform,
    val compact: Boolean,
    /** Changes whenever data should be reloaded */
    val refresh: Int,
    val bump: () -> Unit,
    val onExpired: () -> Unit,
) {
    val isAdmin get() = me.role == Role.Admin
}

/** Runs a server call with a busy flag and a friendly error; an expired session signs the user out */
class Runner(private val scope: CoroutineScope, private val onExpired: (() -> Unit)?) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthException) {
                val expired = onExpired
                if (expired != null) expired() else error = e.message
            } catch (e: Exception) {
                error = friendlyError(e)
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberRunner(ctx: StaffCtx?): Runner {
    val scope = rememberCoroutineScope()
    return remember { Runner(scope, ctx?.onExpired) }
}

class Loaded<T>(val value: T?, val error: String?, val loading: Boolean)

/** Loads data whenever any of [keys] changes */
@Composable
fun <T> load(ctx: StaffCtx, vararg keys: Any?, block: suspend () -> T): Loaded<T> {
    var state by remember { mutableStateOf(Loaded<T>(null, null, true)) }
    LaunchedEffect(ctx.refresh, *keys) {
        state = Loaded(state.value, null, true)
        state = try {
            Loaded(block(), null, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AuthException) {
            ctx.onExpired()
            Loaded(null, e.message, false)
        } catch (e: Exception) {
            Loaded(null, friendlyError(e, "Could not load. Check your connection."), false)
        }
    }
    return state
}

/** Shows a spinner, an error or the content */
@Composable
fun <T> Loading(state: Loaded<T>, content: @Composable (T) -> Unit) {
    val value = state.value
    when {
        state.error != null -> ErrorNotice(state.error)
        value != null -> content(value)
        else -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Brand.Navy900)
        }
    }
}

@Composable
fun ErrorNotice(text: String?) {
    if (text != null) Notice(text, background = Brand.ErrBg, foreground = Brand.Err)
}

@Composable
fun SuccessNotice(text: String?) {
    if (text != null) Notice(text, background = Brand.OkBg, foreground = Brand.Ok)
}

@Composable
fun EmptyNote(text: String) {
    Text(text, color = Brand.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
fun PrimaryButton(text: String, busy: Boolean = false, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // The gradient behind the main button of every form (plain while it cannot be pressed)
    val on = enabled || busy
    Button(shape = Ws.Btn,
        onClick = onClick,
        enabled = enabled && !busy,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent, contentColor = Color.White,
            disabledContainerColor = if (busy) Color.Transparent else Brand.Navy100, disabledContentColor = if (busy) Color.White else Ws.Soft,
        ),
        modifier = modifier.heightIn(min = 44.dp).clip(Ws.Btn).then(if (on) Modifier.background(Brand.gradient) else Modifier),
    ) {
        if (busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).size(16.dp), color = Color.White, strokeWidth = 2.dp)
        Text(text)
    }
}

@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(shape = Ws.Btn, border = Ws.BtnBorder, onClick = onClick, enabled = enabled, modifier = modifier) { Text(text, color = Brand.Navy900) }
}

/** Selectable chip used for tabs and filters */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Color.White else Brand.Navy900,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) Brand.Fill else Brand.Navy50)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** "Attach file" button showing the chosen file's name */
@Composable
fun FilePickRow(platform: PortalPlatform, file: PickedFile?, accept: String, label: String = "Attach file", onPicked: (PickedFile?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton(if (file == null) label else "Change file") { platform.pickDocument(accept) { onPicked(it) } }
        if (file != null) {
            Text("${file.name} (${sizeLabel(file.bytes.size)})", fontSize = 13.sp, color = Brand.Muted, modifier = Modifier.weight(1f, fill = false))
            Text("Remove", color = Brand.Crimson, fontSize = 13.sp, modifier = Modifier.clickable { onPicked(null) })
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = Brand.Navy900, fontWeight = FontWeight.Bold, fontSize = 17.sp)
}

@Composable
fun MetaLine(text: String) {
    Text(text, color = Brand.Muted, fontSize = 13.sp)
}

@Composable
fun LinkText(text: String, color: Color = Brand.Crimson, onClick: () -> Unit) {
    Text(text, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp))
}

/** Stacks vertically on phones, side by side on wide screens */
@Composable
fun Split(compact: Boolean, left: @Composable () -> Unit, right: @Composable () -> Unit) {
    if (compact) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) { left(); right() }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(16.dp)) { left() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) { right() }
        }
    }
}

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "2026-11-15" or an ISO timestamp → "15 Nov 2026" */
fun prettyDate(iso: String?): String {
    if (iso.isNullOrBlank() || iso.length < 10) return iso.orEmpty()
    val y = iso.substring(0, 4)
    val m = iso.substring(5, 7).toIntOrNull() ?: return iso
    val d = iso.substring(8, 10).toIntOrNull() ?: return iso
    return "$d ${MONTHS.getOrElse(m - 1) { "" }} $y"
}

/** Today as "2026-11-15" */
fun todayIso(ctx: StaffCtx): String = ctx.platform.today().let { isoDate(it.year, it.month, it.day) }

/** Today plus [days] (may be negative), as "2026-11-15" */
fun datePlusDays(ctx: StaffCtx, days: Int): String {
    val t = ctx.platform.today()
    var y = t.year
    var m = t.month
    var d = t.day + days
    fun inMonth(year: Int, month: Int) = when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }
    while (d > inMonth(y, m)) {
        d -= inMonth(y, m)
        m++
        if (m > 12) { m = 1; y++ }
    }
    while (d < 1) {
        m--
        if (m < 1) { m = 12; y-- }
        d += inMonth(y, m)
    }
    return isoDate(y, m, d)
}

fun isoDate(year: Int, month: Int, day: Int): String =
    "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

fun sizeLabel(bytes: Int): String = when {
    bytes >= 1024 * 1024 -> "${(bytes / (1024 * 1024.0) * 10).toInt() / 10.0} MB"
    else -> "${(bytes / 1024).coerceAtLeast(1)} KB"
}

/** Options list for SelectField with a leading "All" entry */
fun withAll(values: List<String>, allLabel: String): List<Pair<String, String>> =
    listOf("" to allLabel) + values.map { it to it }

/** A summary number with a label */
data class Tile(val value: String, val label: String, val alert: Boolean = false, val onClick: (() -> Unit)? = null)

/** Evenly sized tiles: [columns] per row on wide screens, 2 per row on phones */
@Composable
fun TileGrid(tiles: List<Tile>, compact: Boolean, columns: Int = tiles.size) {
    val perRow = if (compact) 2 else columns.coerceAtLeast(1)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { t ->
                    val base = Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (t.alert) Brand.ErrBg else Brand.Surface)
                        .border(1.dp, if (t.alert) Brand.Err.copy(alpha = .25f) else Ws.Line, RoundedCornerShape(16.dp))
                    Column(
                        (if (t.onClick != null) base.clickable(onClick = t.onClick) else base).padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(t.value, fontSize = 30.sp, lineHeight = 34.sp, fontFamily = ug.bweranyangi.portal.SerifFont, color = if (t.alert) Brand.Err else Brand.Navy900)
                        Text(t.label, fontSize = 13.sp, color = Brand.Muted)
                    }
                }
                // keep the last row aligned with the others
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
