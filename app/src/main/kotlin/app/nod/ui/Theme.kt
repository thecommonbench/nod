package app.nod.ui

import androidx.activity.compose.LocalActivity
import androidx.annotation.FontRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.nod.Language
import app.nod.R
import app.nod.ThemeMode
import app.nod.language

@Immutable
class ToneColors(val tint: Color, val icon: Color, val text: Color = icon)

// The UI is cream and brown. Only call verdicts, people and the logo get colour. Neutral covers unknown and promotion calls.
enum class Tone(internal val light: ToneColors, internal val dark: ToneColors) {
    Scam(ToneColors(Color(0xFFFEE4E2), Color(0xFFD92D20), Color(0xFFB42318)), ToneColors(Color(0xFF3A1A17), Color(0xFFFDA29B))),
    Suspicious(ToneColors(Color(0xFFFEF0C7), Color(0xFFB54708)), ToneColors(Color(0xFF3A2C12), Color(0xFFFEC84B))),
    Verified(ToneColors(Color(0xFFDCFAE6), Color(0xFF067647)), ToneColors(Color(0xFF132E20), Color(0xFF75E0A7))),
    Blocked(ToneColors(Color(0xFFEBE3D9), Color(0xFF4A3F37)), ToneColors(Color(0xFF3A312A), Color(0xFFDDD3C8))),
    Neutral(ToneColors(Color(0xFFF5EEE5), Color(0xFF75695F)), ToneColors(Color(0xFF2D2621), Color(0xFFB3A89E))),
    Urgent(ToneColors(Color(0xFFE8F1FE), Color(0xFF175CD3)), ToneColors(Color(0xFF102A4C), Color(0xFF84ADFF))),
}

// Raised fills large elements and accent fills small controls. Both are deep brown in light, but dark mode must avoid big white blocks.
@Immutable
class NodColors(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val text: Color,
    val secondary: Color,
    val fill: Color,
    val divider: Color,
    val raised: Color,
    val onRaised: Color,
    val accent: Color,
    val brand: Color,
    val brandOff: Color,
    val off: Color,
    val ring: Color,
    val shadow: Color,
) {
    fun tone(tone: Tone) = if (dark) tone.dark else tone.light
}

private val Brown = Color(0xFF2B211B)
private val Orange = Color(0xFFE5532D)
private val OffGrey = Color(0xFF77736E)
private val Light = NodColors(
    dark = false,
    background = Color(0xFFFAF5EE),
    surface = Color.White,
    text = Color(0xFF211A15),
    secondary = Color(0xFF6B6058),
    fill = Color(0xFFF5EEE5),
    divider = Color(0xFFEFE7DC),
    raised = Brown,
    onRaised = Color.White,
    accent = Brown,
    brand = Orange,
    brandOff = OffGrey,
    off = Color(0xFFE6DCCF),
    ring = Color(0xFFA69A8D),
    shadow = Color(0x142B211B),
)
private val Dark = NodColors(
    dark = true,
    background = Color(0xFF16120F),
    surface = Color(0xFF211C18),
    text = Color(0xFFF3ECE5),
    secondary = Color(0xFFB3A89E),
    fill = Color(0xFF2D2621),
    divider = Color(0xFF342C26),
    raised = Color(0xFF463B33),
    onRaised = Color(0xFFF3ECE5),
    accent = Color(0xFFE9E0D6),
    brand = Orange,
    brandOff = OffGrey,
    off = Color(0xFF3A312A),
    ring = Color(0xFF6E6258),
    shadow = Color(0x33000000),
)

@Immutable
class NodType(font: FontFamily) {
    // Android trims the space above and below a text block; keeping it matches the spacing in the mockups.
    private val base = TextStyle(fontFamily = font, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    val caption = base.copy(fontSize = 13.sp, lineHeight = 1.35.em)
    val small = base.copy(fontSize = 14.sp, lineHeight = 1.4.em)
    val body = base.copy(fontSize = 16.sp, lineHeight = 1.35.em)
    val title = base.copy(fontSize = 22.sp, lineHeight = 1.35.em, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em)
    val display = base.copy(fontSize = 28.sp, lineHeight = 1.15.em, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em)
}

private fun anek(@FontRes file: Int) = NodType(FontFamily(listOf(400, 600, 700).map {
    Font(file, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
}))
private val Latin = anek(R.font.anek_latin)
private val Tamil = anek(R.font.anek_tamil)

private val LocalColors = staticCompositionLocalOf { Light }
private val LocalType = staticCompositionLocalOf { Latin }

object Nod {
    val colors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type @Composable @ReadOnlyComposable get() = LocalType.current
}

@Composable
fun NodTheme(mode: ThemeMode = ThemeMode.Auto, content: @Composable () -> Unit) {
    val dark = if (mode == ThemeMode.Auto) isSystemInDarkTheme() else mode == ThemeMode.Dark
    val colors = if (dark) Dark else Light
    // The Tamil file includes Latin letters, so one file per language covers mixed text.
    val type = if (LocalContext.current.language == Language.Tamil) Tamil else Latin
    // System bar icons follow Nod's theme, which can differ from the phone's. The call overlay has no activity.
    val window = LocalActivity.current?.window
    SideEffect {
        if (window != null) WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalColors provides colors, LocalType provides type, LocalContentColor provides colors.text) {
        MaterialTheme(remember(colors) { colors.toMaterial() }, typography = remember(type) { type.toMaterial() }, content = content)
    }
}

// Every role a Material component may fall back to is mapped, so its default purple never shows.
private fun NodColors.toMaterial() = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = raised, onPrimary = onRaised, primaryContainer = fill, onPrimaryContainer = text, inversePrimary = onRaised,
    secondary = secondary, onSecondary = surface, secondaryContainer = fill, onSecondaryContainer = text,
    tertiary = secondary, onTertiary = surface, tertiaryContainer = fill, onTertiaryContainer = text,
    background = background, onBackground = text, surface = surface, onSurface = text, surfaceTint = surface,
    surfaceVariant = fill, onSurfaceVariant = secondary, inverseSurface = raised, inverseOnSurface = onRaised,
    surfaceBright = surface, surfaceDim = background, surfaceContainerLowest = surface, surfaceContainerLow = surface,
    surfaceContainer = surface, surfaceContainerHigh = surface, surfaceContainerHighest = fill,
    outline = secondary, outlineVariant = divider,
    error = tone(Tone.Scam).icon, onError = surface, errorContainer = tone(Tone.Scam).tint, onErrorContainer = tone(Tone.Scam).text,
)

private fun NodType.toMaterial() = Typography(
    displayLarge = display, displayMedium = display, displaySmall = display,
    headlineLarge = display, headlineMedium = display, headlineSmall = title,
    titleLarge = title, titleMedium = body, titleSmall = small,
    bodyLarge = body, bodyMedium = small, bodySmall = caption,
    labelLarge = body, labelMedium = small, labelSmall = caption,
)

@Immutable
internal class RingColors(val top: Color, val bottom: Color, val light: Color, val ink: Color, val contact: Boolean = false) {
    companion object {
        val Scam = RingColors(Color(0xFF3D0E16), Color(0xFF14060A), Color(0xFFE5432F), Color(0xFFFF7A6B))
        val Suspicious = RingColors(Color(0xFF3A1E08), Color(0xFF150B04), Color(0xFFF2A31B), Color(0xFFFDB022))
        val Unknown = RingColors(Color(0xFF1B1D4A), Color(0xFF0A0B1C), Color(0xFF5B67E0), Color(0xFFA4ABE0))
        val Verified = RingColors(Color(0xFF06352A), Color(0xFF03130E), Color(0xFF22B37A), Color(0xFF47CD89))
    }
}

internal val RingAnswer = Color(0xFF12A150)
internal val RingDecline = Color(0xFFE5372A)
internal val RingDeclineWarning = Color(0xFF4A4F57)
internal val RingAnswerText = Color(0xFF6CE9A6)
