// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikTheme

// Nachtblau und Orange aus dem App-Symbol. Nicht die Farben des Hintergrundbilds: Ist das grau, wäre es auch die App.
private val Orange = Color(0xFFFF8A5C)
private val OnOrange = Color(0xFF3A1505)

private val Light = lightColorScheme(
    primary = Color(0xFF2F3E73), onPrimary = Color.White, primaryContainer = Color(0xFFDDE2F6), onPrimaryContainer = Color(0xFF17224A), inversePrimary = Color(0xFFFFB08C),
    secondary = Color(0xFF565F80), onSecondary = Color.White, secondaryContainer = Color(0xFFDDE2F6), onSecondaryContainer = Color(0xFF17224A),
    tertiary = Color(0xFF97431F), onTertiary = Color.White, tertiaryContainer = Orange, onTertiaryContainer = OnOrange,
    background = Color(0xFFF4F4FB), onBackground = Color(0xFF1A1D29), surface = Color(0xFFF4F4FB), onSurface = Color(0xFF1A1D29), surfaceVariant = Color(0xFFE1E4F0), onSurfaceVariant = Color(0xFF565B70),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBFBFE), surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEDEEF7), surfaceContainerHighest = Color(0xFFE5E7F3),
    inverseSurface = Color(0xFF262B3D), inverseOnSurface = Color(0xFFEFF0F8), outline = Color(0xFF747A91), outlineVariant = Color(0xFFC9CCDA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFA27C), onPrimary = Color(0xFF4A1B08), primaryContainer = Color(0xFF6B3219), onPrimaryContainer = Color(0xFFFFDBCB), inversePrimary = Color(0xFF97431F),
    secondary = Color(0xFFBCC4E4), onSecondary = Color(0xFF262F50), secondaryContainer = Color(0xFF3B4570), onSecondaryContainer = Color(0xFFDDE2F6),
    tertiary = Color(0xFFFFB08C), onTertiary = OnOrange, tertiaryContainer = Orange, onTertiaryContainer = OnOrange,
    background = Color(0xFF12151F), onBackground = Color(0xFFECEEF7), surface = Color(0xFF12151F), onSurface = Color(0xFFECEEF7), surfaceVariant = Color(0xFF3A4054), onSurfaceVariant = Color(0xFFB4B9CC),
    surfaceContainerLowest = Color(0xFF0C0E16), surfaceContainerLow = Color(0xFF181B27), surfaceContainer = Color(0xFF1E2230), surfaceContainerHigh = Color(0xFF282D3E), surfaceContainerHighest = Color(0xFF33394D),
    inverseSurface = Color(0xFFE6E8F3), inverseOnSurface = Color(0xFF262B3D), outline = Color(0xFF8B91A8), outlineVariant = Color(0xFF3F455A),
)

/** Schrift und Bewegung aus der Optik, die Farben vom Wecker selbst. */
@Composable
fun WeckerTheme(dark: Boolean, content: @Composable () -> Unit) = OptikTheme(dark, dynamic = false) {
    MaterialTheme(if (dark) Dark else Light, MaterialTheme.motionScheme, MaterialTheme.shapes, MaterialTheme.typography, content)
}

/** Die Farben einer Karte: Fläche, Schrift, kleinere Schrift und was sich antippen lässt. */
class Face(val area: Color, val title: Color, val sub: Color, val action: Color)

/** Was eine Karte bedeutet: als Nächstes dran, eingeschaltet oder aus. */
enum class Rank { NEXT, ON, OFF }

internal val LightFaces = mapOf(
    Rank.NEXT to Face(Color(0xFF22305A), Color.White, Color(0xFFCDD4EE), Color(0xFFFFB594)),
    Rank.ON to Face(Color(0xFFFFDCCD), Color(0xFF431807), Color(0xFF74391F), Color(0xFF8F3812)),
    Rank.OFF to Face(Color(0xFFE6E8F1), Color(0xFF5A5F75), Color(0xFF5F647A), Color(0xFF2F3E73)),
)
internal val DarkFaces = mapOf(
    Rank.NEXT to Face(Color(0xFF34427C), Color.White, Color(0xFFD5DCF6), Color(0xFFFFC0A3)),
    Rank.ON to Face(Color(0xFF572C1A), Color(0xFFFFE3D7), Color(0xFFF2C0AA), Color(0xFFFFB594)),
    Rank.OFF to Face(Color(0xFF1E2230), Color(0xFFA4AABF), Color(0xFFA0A6BB), Color(0xFFFFA27C)),
)

val Rank.face: Face @Composable @ReadOnlyComposable get() = (if (Optik.colors.isDark) DarkFaces else LightFaces).getValue(this)

/** Der Schalter auf einer Karte: eingeschaltet immer deutlich vor der Fläche. */
@Composable
fun switchOn(rank: Rank): SwitchColors = SwitchDefaults.colors(
    checkedTrackColor = if (rank == Rank.NEXT || Optik.colors.isDark) Orange else Color(0xFFB4471D), checkedThumbColor = if (rank == Rank.NEXT || Optik.colors.isDark) OnOrange else Color.White,
)
