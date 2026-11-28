package ug.bweranyangi.portal

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Light or dark look, chosen by each staff member (remembered on that computer / browser) */
object ThemeState {
    var dark by mutableStateOf(false)
}

/**
 * Colours sampled from the Bweranyangi Girls' S.S badge, each with a light and a dark version.
 * "Ink" colours are for text; "Fill" colours are for buttons and chosen chips with white text on them.
 */
object Brand {
    private fun pick(light: Long, dark: Long) = Color(if (ThemeState.dark) dark else light)

    /** Side menu and other always-dark areas */
    val Navy950 get() = pick(0xFF17123D, 0xFF0D0B1A)
    /** Text and lines (navy on light, soft lavender on dark) */
    val Navy900 get() = pick(0xFF282162, 0xFFDCD8FA)
    val Navy800 get() = pick(0xFF2E2668, 0xFFC9C3F4)
    /** Buttons and chosen chips (always with white text) */
    val Fill get() = pick(0xFF282162, 0xFF5A50D6)
    val Navy100 get() = pick(0xFFE3E1F2, 0xFF3A3657)
    val Navy50 get() = pick(0xFFF2F1F9, 0xFF282539)
    /** Light text on the always-dark side menu and top bar */
    val OnDark = Color(0xFFE3E1F2)
    val Plum = Color(0xFF4C2258)
    val Crimson get() = pick(0xFF9D203C, 0xFFF27A95)
    val CrimsonFill get() = pick(0xFF9D203C, 0xFFB52D4E)
    val Crimson50 get() = pick(0xFFFDF2F4, 0xFF3B1A25)
    val Gold = Color(0xFFFBC63C)
    val Gold50 get() = pick(0xFFFFFAEB, 0xFF352D17)
    val Cream get() = pick(0xFFFAF8F5, 0xFF12101D)
    val Muted get() = pick(0xFF5B5872, 0xFFACA8C6)
    val Ok get() = pick(0xFF047857, 0xFF56D9A0)
    val OkFill get() = pick(0xFF047857, 0xFF0E8A5F)
    val OkBg get() = pick(0xFFECFDF5, 0xFF0F2D22)
    val Err get() = pick(0xFFB91C1C, 0xFFF59393)
    val ErrFill get() = pick(0xFFB91C1C, 0xFFC23A3A)
    val ErrBg get() = pick(0xFFFEF2F2, 0xFF3A1818)
    /** Cards and panels */
    val Surface get() = pick(0xFFFFFFFF, 0xFF1C1A2C)

    /** Header gradient: the same in both looks */
    val gradient = Brush.linearGradient(listOf(Color(0xFF282162), Color(0xFF4C2258), Color(0xFF9D203C)))
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF282162),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3E1F2),
    onPrimaryContainer = Color(0xFF17123D),
    secondary = Color(0xFF9D203C),
    onSecondary = Color.White,
    tertiary = Brand.Gold,
    onTertiary = Color(0xFF17123D),
    background = Color(0xFFFAF8F5),
    onBackground = Color(0xFF1E1B2E),
    surface = Color.White,
    onSurface = Color(0xFF1E1B2E),
    surfaceVariant = Color(0xFFF2F1F9),
    onSurfaceVariant = Color(0xFF5B5872),
    outline = Color(0xFFD5D2E6),
    error = Color(0xFFB91C1C),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9D95F7),
    onPrimary = Color(0xFF14112B),
    primaryContainer = Color(0xFF3A3657),
    onPrimaryContainer = Color(0xFFECEAFB),
    secondary = Color(0xFFF27A95),
    onSecondary = Color(0xFF2A0D16),
    tertiary = Brand.Gold,
    onTertiary = Color(0xFF17123D),
    background = Color(0xFF12101D),
    onBackground = Color(0xFFECEAF7),
    surface = Color(0xFF1C1A2C),
    onSurface = Color(0xFFECEAF7),
    surfaceVariant = Color(0xFF282539),
    onSurfaceVariant = Color(0xFFACA8C6),
    outline = Color(0xFF4A4668),
    error = Color(0xFFF59393),
)

@Composable
fun BwerasTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (ThemeState.dark) DarkColors else LightColors, content = content)
}
