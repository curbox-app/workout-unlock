package neth.iecal.curboxworkoutunlock.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import neth.iecal.curboxworkoutunlock.R
import neth.iecal.curboxworkoutunlock.workout.Region

/**
 * Gym-floor palette: concrete and chalk neutrals, rubber-mat graphite, a red LED for the rep
 * clock, and bumper-plate colours that mark each exercise's body region.
 */
object Gym {
    val Concrete = Color(0xFFE7E8E3)
    val Chalk = Color(0xFFF8F8F5)
    val Rubber = Color(0xFF22262B)
    val RubberDeep = Color(0xFF181A1D)
    val Steel = Color(0xFF656B72)
    val Hairline = Color(0xFFCFD1CB)

    val Led = Color(0xFFFF4122)
    val LedOff = Color(0xFF3A2622)

    val PlateBlue = Color(0xFF2F5FD0)
    val PlateRed = Color(0xFFD7372B)
    val PlateYellow = Color(0xFFEDB321)
    val PlateGreen = Color(0xFF2E9958)

    /** Brighter variants that stay readable drawn over live video. */
    val VideoGood = Color(0xFF5BE08A)
    val VideoWarn = Color(0xFFFFC53D)

    fun plate(region: Region) = when (region) {
        Region.LEGS -> PlateBlue
        Region.UPPER -> PlateRed
        Region.CORE -> PlateYellow
        Region.CARDIO -> PlateGreen
    }
}

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)

private val AppType = Typography(
    displayLarge = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 56.sp, letterSpacing = (-0.01).em),
    displayMedium = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 46.sp),
    headlineLarge = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 42.sp),
    headlineMedium = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = BarlowCondensed, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

private val Light = lightColorScheme(
    primary = Gym.Rubber,
    onPrimary = Gym.Chalk,
    primaryContainer = Gym.Concrete,
    onPrimaryContainer = Gym.Rubber,
    secondary = Gym.Rubber,
    onSecondary = Gym.Chalk,
    secondaryContainer = Color(0xFFD9DBD5),
    onSecondaryContainer = Gym.Rubber,
    background = Gym.Concrete,
    onBackground = Gym.Rubber,
    surface = Gym.Chalk,
    onSurface = Gym.Rubber,
    surfaceVariant = Color(0xFFDDDFD9),
    onSurfaceVariant = Gym.Steel,
    surfaceContainerLow = Gym.Chalk,
    surfaceContainer = Gym.Chalk,
    surfaceContainerHigh = Gym.Chalk,
    surfaceContainerHighest = Color(0xFFDDDFD9),
    outline = Gym.Hairline,
    outlineVariant = Gym.Hairline,
    error = Color(0xFFB8321E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFECEDE8),
    onPrimary = Gym.Rubber,
    primaryContainer = Color(0xFF2C3036),
    onPrimaryContainer = Color(0xFFECEDE8),
    secondary = Color(0xFFECEDE8),
    onSecondary = Gym.Rubber,
    secondaryContainer = Color(0xFF2C3036),
    onSecondaryContainer = Color(0xFFECEDE8),
    background = Gym.RubberDeep,
    onBackground = Color(0xFFECEDE8),
    surface = Gym.Rubber,
    onSurface = Color(0xFFECEDE8),
    surfaceVariant = Color(0xFF2C3036),
    onSurfaceVariant = Color(0xFFA3A9B0),
    surfaceContainerLow = Gym.Rubber,
    surfaceContainer = Gym.Rubber,
    surfaceContainerHigh = Color(0xFF2A2E33),
    surfaceContainerHighest = Color(0xFF2C3036),
    outline = Color(0xFF3A3F46),
    outlineVariant = Color(0xFF3A3F46),
    error = Color(0xFFFF7A62),
)

@Composable
fun WorkoutUnlockTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppType, content = content)
}
