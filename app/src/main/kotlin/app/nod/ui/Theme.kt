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

// The UI is monochrome; only call verdicts and the logo get colour. Neutral covers unknown and promotion calls.
enum class Tone(internal val light: ToneColors, internal val dark: ToneColors) {
    Scam(ToneColors(Color(0xFFFEE4E2), Color(0xFFD92D20), Color(0xFFB42318)), ToneColors(Color(0xFF3A1A17), Color(0xFFFDA29B))),
    Suspicious(ToneColors(Color(0xFFFEF0C7), Color(0xFFB54708)), ToneColors(Color(0xFF3A2C12), Color(0xFFFEC84B))),
    Verified(ToneColors(Color(0xFFDCFAE6), Color(0xFF067647)), ToneColors(Color(0xFF132E20), Color(0xFF75E0A7))),
    Blocked(ToneColors(Color(0xFFE4E7EC), Color(0xFF344054)), ToneColors(Color(0xFF2E3238), Color(0xFFD0D5DD))),
    Neutral(ToneColors(Color(0xFFF2F4F7), Color(0xFF667085)), ToneColors(Color(0xFF262A30), Color(0xFF98A2B3))),
    Urgent(ToneColors(Color(0xFFE8F1FE), Color(0xFF175CD3)), ToneColors(Color(0xFF102A4C), Color(0xFF84ADFF))),
}

// Raised fills large elements and accent fills small controls. Both are ink in light, but dark mode must avoid big white blocks.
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

private val Ink = Color(0xFF0B0C0E)
private val Orange = Color(0xFFE5532D)
private val OffGrey = Color(0xFF77736E)
private val Light = NodColors(
    dark = false,
    background = Color(0xFFF6F7F9),
    surface = Color.White,
    text = Ink,
    secondary = Color(0xFF60656F),
    fill = Color(0xFFF2F4F7),
    divider = Color(0xFFECEEF2),
    raised = Ink,
    onRaised = Color.White,
    accent = Ink,
    brand = Orange,
    brandOff = OffGrey,
    off = Color(0xFFE4E7EC),
    ring = Color(0xFF98A2B3),
    shadow = Color(0x14101828),
)
private val Dark = NodColors(
    dark = true,
    background = Color(0xFF121417),
    surface = Color(0xFF1C1F24),
    text = Color(0xFFECEEF1),
    secondary = Color(0xFFA3A9B3),
    fill = Color(0xFF262A30),
    divider = Color(0xFF2A2E35),
    raised = Color(0xFF3A3F47),
    onRaised = Color(0xFFECEEF1),
    accent = Color(0xFFE2E5E9),
    brand = Orange,
    brandOff = OffGrey,
    off = Color(0xFF30343B),
    ring = Color(0xFF5B626C),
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
