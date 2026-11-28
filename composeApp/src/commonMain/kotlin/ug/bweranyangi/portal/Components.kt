package ug.bweranyangi.portal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SchoolBadge(badge: ImageBitmap?, size: Int = 52) {
    if (badge != null) {
        Image(badge, contentDescription = "Bweranyangi Girls' S.S badge", modifier = Modifier.size(size.dp))
    } else {
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(Brand.gradient).border(3.dp, Brand.Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("BGS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 3.6).sp) }
    }
}

@Composable
fun Eyebrow(text: String, color: Color = Brand.Crimson) {
    Text(text.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
}

@Composable
fun Heading(text: String, size: Int = 28, color: Color = Brand.Navy900) {
    Text(text, color = color, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.2).sp)
}

@Composable
fun Card(modifier: Modifier = Modifier, background: Color = Brand.Surface, padding: Int = 20, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(background).border(1.dp, ug.bweranyangi.portal.staff.Ws.Line, RoundedCornerShape(14.dp)).padding(padding.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun Pill(text: String, background: Color, foreground: Color, mono: Boolean = false) {
    Text(
        text,
        color = foreground,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(background).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun Notice(text: String, background: Color = Brand.Gold50, foreground: Color = Brand.Navy900) {
    Text(
        text,
        color = foreground,
        fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(background).padding(14.dp),
    )
}

@Composable
fun FormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    required: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    hint: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(if (required) "$label *" else label) },
        placeholder = { Text(placeholder) },
        isError = error != null,
        supportingText = {
            val msg = error ?: hint
            if (msg != null) Text(msg)
        },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun SelectField(
    label: String,
    options: List<Pair<String, String>>,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == value }?.second ?: value,
            onValueChange = {},
            readOnly = true,
            label = { Text("$label *") },
            trailingIcon = { Text("▾", color = Brand.Navy900) },
            isError = error != null,
            supportingText = { if (error != null) Text(error) },
            modifier = Modifier.fillMaxWidth(),
        )
        // Transparent overlay so a tap anywhere on the field opens the menu
        Box(Modifier.matchParentSize().clickable { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (v, l) ->
                DropdownMenuItem(text = { Text(l) }, onClick = { onChange(v); open = false })
            }
        }
    }
}

/** Two fields side by side on wide screens, stacked on phones */
@Composable
fun FieldPair(compact: Boolean, first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

fun formatUgx(amount: Long): String {
    val digits = amount.toString()
    val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
    return "UGX $grouped"
}

/**
 * Turns a technical error into a sentence staff and parents understand.
 * "Connection refused", "getsockopt", timeouts and unknown hosts all mean the school website could not be reached.
 */
fun friendlyError(e: Throwable, fallback: String = "Something went wrong. Please try again."): String {
    val text = listOfNotNull(e::class.simpleName, e.message, e.cause?.message, e.cause?.let { it::class.simpleName })
        .joinToString(" ").lowercase()
    val offline = listOf(
        "connection refused", "getsockopt", "connectexception", "unresolvedaddress", "unknownhost",
        "timeout", "timed out", "failed to fetch", "network", "no route to host", "connection reset",
    ).any { it in text }
    return when {
        offline -> "Cannot reach the school website. Check the internet connection " +
            "(on a test computer: make sure start-website.bat is running), then try again."
        else -> e.message?.takeIf { it.isNotBlank() } ?: fallback
    }
}
