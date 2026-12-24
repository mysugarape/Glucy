@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package tk.glucodata.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import tk.glucodata.R

// Same IBM Plex Sans Variable the phone UI uses (shared res/font).
// Condensed width for data-dense watch layouts, mirroring the phone's
// DisplayLarge configuration in src/mobile Type.kt.
private fun plexFont(weight: Int, width: Float) = Font(
    R.font.ibm_plex_sans_var,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.width(width),
    ),
)

val PlexRegular = FontFamily(plexFont(400, 90f))
val PlexMedium = FontFamily(plexFont(500, 90f))
val PlexDataCondensed = FontFamily(plexFont(500, 85f))

/**
 * Cockpit design tokens (concept A).
 *
 * Near-black blue ground, one light-blue primary, green for in-range values.
 * Glucose state colours are data colours: they come from the phone's palette
 * where available and are never replaced by theme accents. These constants are
 * the local defaults for new Cockpit components and for chrome.
 */
object Cockpit {
    // Surfaces (near-black blue)
    val Background = Color(0xFF0B1017)
    val Surface = Color(0xFF151D28)
    val SurfaceRaised = Color(0xFF1B2533)
    val SurfaceHigh = Color(0xFF243043)
    val Outline = Color(0xFF3A4B60)
    val Scrim = Color(0xCC04070B)

    // Brand / actions
    val Primary = Color(0xFF8FC7FF)
    val OnPrimary = Color(0xFF042033)
    val PrimaryContainer = Color(0xFF1B3A54)
    val OnPrimaryContainer = Color(0xFFCDEBFF)

    // State / data colours
    val InRange = Color(0xFF4FD18B)
    val OnInRange = Color(0xFF042416)
    val High = Color(0xFFFFB020)
    val Low = Color(0xFFFF5560)
    val Alarm = Color(0xFFFF5560)
    val Carbs = Color(0xFF7BE0C3)
    val Insulin = Color(0xFF8FC7FF)

    // Text
    val TextPrimary = Color(0xFFEAF1FB)
    val TextSecondary = Color(0xFFA9B8CB)
    val TextMuted = Color(0xFF74859A)
}

// Cockpit theme mapping. Shape radii and spacing live in the components
// (CockpitComponents.kt); glucose state colours stay data colours.
private val WearColors = ColorScheme().copy(
    primary = Cockpit.Primary,
    onPrimary = Cockpit.OnPrimary,
    primaryContainer = Cockpit.PrimaryContainer,
    onPrimaryContainer = Cockpit.OnPrimaryContainer,
    secondary = Cockpit.Carbs,
    onSecondary = Color(0xFF03251C),
    secondaryContainer = Color(0xFF12403A),
    onSecondaryContainer = Color(0xFFB9F5E6),
    tertiary = Cockpit.High,
    onTertiary = Color(0xFF2A1A00),
    tertiaryContainer = Color(0xFF4A3410),
    onTertiaryContainer = Color(0xFFFFE0B0),
    background = Cockpit.Background,
    onBackground = Cockpit.TextPrimary,
    surface = Cockpit.Background,
    onSurface = Cockpit.TextPrimary,
    surfaceVariant = Cockpit.Surface,
    onSurfaceVariant = Cockpit.TextSecondary,
    surfaceContainer = Cockpit.Surface,
    surfaceContainerLow = Color(0xFF101824),
    surfaceContainerHigh = Cockpit.SurfaceRaised,
    surfaceContainerHighest = Cockpit.SurfaceHigh,
    outline = Cockpit.Outline,
    outlineVariant = Cockpit.SurfaceHigh,
    error = Cockpit.Alarm,
    onError = Color(0xFF2B0007),
    errorContainer = Color(0xFF5C1218),
    onErrorContainer = Color(0xFFFFDADB),
    scrim = Color(0xFF000000),
)

private fun wearTypography(): Typography {
    val base = Typography()
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = PlexDataCondensed),
        displayMedium = base.displayMedium.copy(fontFamily = PlexDataCondensed),
        displaySmall = base.displaySmall.copy(fontFamily = PlexDataCondensed),
        titleLarge = base.titleLarge.copy(fontFamily = PlexDataCondensed),
        titleMedium = base.titleMedium.copy(fontFamily = PlexMedium),
        titleSmall = base.titleSmall.copy(fontFamily = PlexMedium),
        bodyLarge = base.bodyLarge.copy(fontFamily = PlexRegular),
        bodyMedium = base.bodyMedium.copy(fontFamily = PlexRegular),
        bodySmall = base.bodySmall.copy(fontFamily = PlexRegular),
        labelLarge = base.labelLarge.copy(fontFamily = PlexMedium),
        labelMedium = base.labelMedium.copy(fontFamily = PlexMedium),
        labelSmall = base.labelSmall.copy(fontFamily = PlexMedium),
    )
}

@Composable
fun WearJugglucoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WearColors,
        typography = wearTypography(),
        content = content,
    )
}
