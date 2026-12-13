package ug.bweranyangi.portal.staff

import ug.bweranyangi.portal.SerifFont
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.ThemeState

/*
 * Building blocks of the staff workspace (office app and web portal alike):
 * one page header, white section cards, a figures strip, underlined tabs and small badges.
 * Every staff page uses these, so the whole portal keeps one calm, consistent look.
 */

/** Height of the visible work area (for panes that scroll on their own, e.g. the applicant list) */
val LocalWorkspaceHeight = compositionLocalOf { 800.dp }

/** Soft border and page tones used across the workspace */
object Ws {
    val Line get() = Color(if (ThemeState.dark) 0xFF392545 else 0xFFEDE4D9)
    val Page get() = Color(if (ThemeState.dark) 0xFF140B1B else 0xFFFBF8F2)
    val Ink get() = Brand.Navy900
    val Soft get() = Color(if (ThemeState.dark) 0xFFC2B1C5 else 0xFF6B5A70)
    val Radius = 18.dp
    /** Every button in the staff workspace has these rounded corners */
    val Btn = RoundedCornerShape(12.dp)
    val BtnBorder get() = androidx.compose.foundation.BorderStroke(1.dp, Line)
}

/** Top of every staff page: small label, title, one-line explanation, and the page's main buttons on the right */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageHeader(
    eyebrow: String,
    title: String,
    subtitle: String? = null,
    compact: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (compact) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HeaderText(eyebrow, title, subtitle, 24)
            // Phones: the buttons wrap onto a second line instead of running off the screen
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { HeaderText(eyebrow, title, subtitle, 28) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
private fun HeaderText(eyebrow: String, title: String, subtitle: String?, size: Int) {
    Text(eyebrow, color = Brand.Crimson, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Text(title, color = Ws.Ink, fontFamily = SerifFont, fontSize = size.sp, lineHeight = (size * 1.2).sp)
    subtitle?.let { Text(it, color = Ws.Soft, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp)) }
}

/** White card with an optional title row (and a button on the right of it) */
@Composable
fun SectionCard(
    title: String? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    action: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Ws.Radius)).background(Brand.Surface)
            .border(1.dp, Ws.Line, RoundedCornerShape(Ws.Radius)).padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title != null || action != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    title?.let { Text(it, color = Ws.Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
                    subtitle?.let { Text(it, color = Ws.Soft, fontSize = 13.sp) }
                }
                action?.let { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = it) }
            }
        }
        content()
    }
}

/** One figure in a [StatStrip]; tap it to filter */
data class Stat(val value: String, val label: String, val alert: Boolean = false, val selected: Boolean = false, val onClick: (() -> Unit)? = null)

/** The key figures in one tidy band (one row on wide screens, a 2-column grid on phones) */
@Composable
fun StatStrip(stats: List<Stat>, compact: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    // One row when there is room; two rows of four on laptops; two columns on phones
    val perRow = when {
        compact || maxWidth < 560.dp -> if (stats.size > 4) 4 else 2
        stats.size > 4 && maxWidth < 1150.dp -> (stats.size + 1) / 2
        else -> stats.size.coerceAtLeast(1)
    }
    val small = maxWidth < 560.dp
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Ws.Radius)).background(Brand.Surface).border(1.dp, Ws.Line, RoundedCornerShape(Ws.Radius)),
    ) {
        stats.chunked(perRow).forEachIndexed { r, row ->
            if (r > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Ws.Line))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEachIndexed { i, s ->
                    if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Ws.Line))
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .then(if (s.onClick != null) Modifier.clickable { s.onClick.invoke() } else Modifier)
                            .background(if (s.selected) Brand.Navy50 else Color.Transparent)
                            .padding(horizontal = if (small) 8.dp else 16.dp, vertical = if (small) 9.dp else 11.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            s.value,
                            color = if (s.alert) Brand.Crimson else Ws.Ink,
                            fontFamily = SerifFont, fontSize = if (small) 18.sp else 22.sp,
                        )
                        Text(s.label, color = Ws.Soft, fontSize = if (small) 11.sp else 12.sp, lineHeight = if (small) 13.sp else 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Underlined tabs for the parts of a page */
@Composable
fun SubTabs(tabs: List<Pair<String, Int?>>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEachIndexed { i, (label, count) ->
                val on = i == selected
                Column(
                    Modifier.width(IntrinsicSize.Max).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).clickable { onSelect(i) }.padding(horizontal = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(label, color = if (on) Ws.Ink else Ws.Soft, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
                        count?.let { CountBadge(it, on) }
                    }
                    // Crimson line under the chosen tab
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (on) Brand.Crimson else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ws.Line))
    }
}

@Composable
fun CountBadge(n: Int, strong: Boolean = false) {
    Text(
        n.toString(),
        color = if (strong) Color.White else Ws.Ink,
        fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (strong) Brand.Fill else Brand.Navy50).padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

/** Small rounded label: status, aggregate, fee… */
@Composable
fun Badge(text: String, background: Color, foreground: Color, mono: Boolean = false) {
    Text(
        text,
        color = foreground,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = if (mono) FontFamily.Monospace else null,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(background).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Button made of an icon and a word, in three weights */
enum class ActionStyle { Primary, Accent, Quiet }

@Composable
fun ActionButton(text: String, icon: ImageVector? = null, style: ActionStyle = ActionStyle.Quiet, enabled: Boolean = true, onClick: () -> Unit) {
    val (bg, fg, line) = when (style) {
        ActionStyle.Primary -> Triple(Brand.Fill, Color.White, Brand.Fill)
        ActionStyle.Accent -> Triple(Brand.CrimsonFill, Color.White, Brand.CrimsonFill)
        ActionStyle.Quiet -> Triple(Brand.Surface, Ws.Ink, Ws.Line)
    }
    Row(
        Modifier.clip(Ws.Btn)
            .then(if (style == ActionStyle.Primary && enabled) Modifier.background(Brand.gradient) else Modifier.background(if (enabled) bg else bg.copy(alpha = .45f)))
            .border(1.dp, if (style == ActionStyle.Primary) Color.Transparent else line, Ws.Btn)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp)) }
        Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}

/** Slim coloured strip for page-wide information (demo mode, missing settings…) */
@Composable
fun InfoStrip(text: String, background: Color, foreground: Color, action: (@Composable RowScope.() -> Unit)? = null) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val box = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(background).padding(horizontal = 14.dp, vertical = 9.dp)
    if (maxWidth < 560.dp) {
        // Phones: the text, then its button underneath
        Column(box, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, color = foreground, fontSize = 13.sp)
            action?.let { Row(verticalAlignment = Alignment.CenterVertically, content = it) }
        }
    } else {
        Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, color = foreground, fontSize = 13.sp, modifier = Modifier.weight(1f))
            action?.let { Row(verticalAlignment = Alignment.CenterVertically, content = it) }
        }
    }
}

/** Half-filled circle: the light / dark look symbol (drawn, so it shows the same in every font) */
@Composable
fun ThemeGlyph(color: Color, size: Int = 16) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(50)).border(1.5.dp, color, RoundedCornerShape(50))) {
        Box(Modifier.width((size / 2).dp).fillMaxHeight().background(color))
    }
}
