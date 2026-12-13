package ug.bweranyangi.portal

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import ug.bweranyangi.portal.res.Res
import ug.bweranyangi.portal.res.dm_serif_display
import ug.bweranyangi.portal.res.figtree_bold
import ug.bweranyangi.portal.res.figtree_medium
import ug.bweranyangi.portal.res.figtree_regular
import ug.bweranyangi.portal.res.figtree_semibold

/** Light or dark look, chosen by each staff member (remembered on that computer / browser) */
object ThemeState {
    var dark by mutableStateOf(false)
}

/**
 * The school's colours, the same as the phone app: a plum-to-wine gradient with the badge's gold,
 * on a warm cream page. Each colour has a light and a dark version.
 * (The names are older than the colours: "Navy" is now plum. They are kept so every screen keeps working.)
 * "Ink" colours are for text; "Fill" colours are for buttons and chosen chips with white text on them.
 */
object Brand {
    private fun pick(light: Long, dark: Long) = Color(if (ThemeState.dark) dark else light)

    /** Always-dark areas (the side menu's deepest tone) */
    val Navy950 get() = pick(0xFF2A1640, 0xFF1B0F24)
    /** Text and lines (deep plum on light, soft lilac on dark) */
    val Navy900 get() = pick(0xFF24132E, 0xFFF1E7F0)
    val Navy800 get() = pick(0xFF3A2244, 0xFFDCC8E0)
    /** Buttons and chosen chips (always with white text) */
    val Fill get() = pick(0xFF5A2157, 0xFF8A3E8C)
    val Navy100 get() = pick(0xFFEFE4EE, 0xFF3A2645)
    val Navy50 get() = pick(0xFFF7F0F5, 0xFF2D1A37)
    /** Light text on the always-dark side menu and top bar */
    val OnDark = Color(0xFFF1E4EE)
    val Plum = Color(0xFF5E2151)
    /** The wine accent (small labels, the line under a chosen tab) */
    val Crimson get() = pick(0xFF8A1F45, 0xFFF28CB0)
    val CrimsonFill get() = pick(0xFF8A1F45, 0xFFA8325C)
    val Crimson50 get() = pick(0xFFFBEEF2, 0xFF3D1626)
    val Gold = Color(0xFFF9C845)
    val GoldInk get() = pick(0xFF8F6200, 0xFFF9C845)
    val Gold50 get() = pick(0xFFFDF1D2, 0xFF3A2C14)
    val Cream get() = pick(0xFFFBF8F2, 0xFF140B1B)
    val Muted get() = pick(0xFF6B5A70, 0xFFC2B1C5)
    val Ok get() = pick(0xFF17784F, 0xFF6FD3A2)
    val OkFill get() = pick(0xFF17784F, 0xFF16865A)
    val OkBg get() = pick(0xFFE2F3EA, 0xFF14342A)
    val Err get() = pick(0xFFB42318, 0xFFFF8A80)
    val ErrFill get() = pick(0xFFB42318, 0xFFC2372B)
    val ErrBg get() = pick(0xFFFDECEA, 0xFF3E1518)
    /** Cards and panels */
    val Surface get() = pick(0xFFFFFFFF, 0xFF21122A)

    val PlumStart = Color(0xFF3F215B)
    val WineEnd = Color(0xFF8A1F45)

    /** The gradient, top left to bottom right: the same in both looks */
    val gradient = Brush.linearGradient(listOf(PlumStart, Color(0xFF5E2151), WineEnd), start = Offset.Zero, end = Offset.Infinite)

    /** The side menu: plum at the top, deepening to wine at the bottom */
    val sideGradient = Brush.verticalGradient(listOf(Color(0xFF2E1745), Color(0xFF3F1D4F), Color(0xFF5A1C42)))

    /** Left to right, for bars and lines */
    val lineGradient get() = Brush.horizontalGradient(
        if (ThemeState.dark) listOf(Color(0xFFB98AD9), Color(0xFFE8799C)) else listOf(PlumStart, Color(0xFF5E2151), WineEnd),
    )
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF5A2157),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEFE4EE),
    onPrimaryContainer = Color(0xFF2A1640),
    secondary = Color(0xFF8A1F45),
    onSecondary = Color.White,
    tertiary = Brand.Gold,
    onTertiary = Color(0xFF2A1640),
    background = Color(0xFFFBF8F2),
    onBackground = Color(0xFF24132E),
    surface = Color.White,
    onSurface = Color(0xFF24132E),
    surfaceVariant = Color(0xFFF7F0F5),
    onSurfaceVariant = Color(0xFF6B5A70),
    outline = Color(0xFFE2D6DE),
    error = Color(0xFFB42318),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE2B6E6),
    onPrimary = Color(0xFF2A1640),
    primaryContainer = Color(0xFF3A2645),
    onPrimaryContainer = Color(0xFFF5EDF3),
    secondary = Color(0xFFF28CB0),
    onSecondary = Color(0xFF2A0D16),
    tertiary = Brand.Gold,
    onTertiary = Color(0xFF2A1640),
    background = Color(0xFF140B1B),
    onBackground = Color(0xFFF5EDF3),
    surface = Color(0xFF21122A),
    onSurface = Color(0xFFF5EDF3),
    surfaceVariant = Color(0xFF2D1A37),
    onSurfaceVariant = Color(0xFFC2B1C5),
    outline = Color(0xFF4A3456),
    error = Color(0xFFFF8A80),
    surfaceContainer = Color(0xFF21122A),
    surfaceContainerHigh = Color(0xFF2D1A37),
)

class BrandFonts(val serif: FontFamily, val sans: FontFamily)

private val LocalBrandFonts = staticCompositionLocalOf { BrandFonts(FontFamily.Serif, FontFamily.SansSerif) }

/** DM Serif Display: page titles, names and big figures (it has one weight; never set it bold) */
val SerifFont: FontFamily @Composable @ReadOnlyComposable get() = LocalBrandFonts.current.serif

/** Figtree: everything else (it is the default for all text) */
val SansFont: FontFamily @Composable @ReadOnlyComposable get() = LocalBrandFonts.current.sans

@Composable
fun BwerasTheme(content: @Composable () -> Unit) {
    // The same two fonts as the phone app, built in so every computer and browser shows them alike
    val serif = FontFamily(Font(Res.font.dm_serif_display))
    val sans = FontFamily(
        Font(Res.font.figtree_regular, FontWeight.Normal),
        Font(Res.font.figtree_medium, FontWeight.Medium),
        Font(Res.font.figtree_semibold, FontWeight.SemiBold),
        Font(Res.font.figtree_bold, FontWeight.Bold),
    )
    val b = Typography()
    fun TextStyle.s() = copy(fontFamily = sans)
    val type = Typography(
        b.displayLarge.s(), b.displayMedium.s(), b.displaySmall.s(), b.headlineLarge.s(), b.headlineMedium.s(), b.headlineSmall.s(),
        b.titleLarge.s(), b.titleMedium.s(), b.titleSmall.s(), b.bodyLarge.s(), b.bodyMedium.s(), b.bodySmall.s(),
        b.labelLarge.s(), b.labelMedium.s(), b.labelSmall.s(),
    )
    MaterialTheme(colorScheme = if (ThemeState.dark) DarkColors else LightColors, typography = type) {
        CompositionLocalProvider(
            LocalBrandFonts provides BrandFonts(serif, sans),
            LocalTextStyle provides type.bodyLarge,
            LocalContentColor provides Brand.Navy900,
            content = content,
        )
    }
}
