package app.financetracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import app.financetracker.data.prefs.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6B54),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA6F2D4),
    onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCEE9DA),
    tertiary = Color(0xFF3E6374),
    tertiaryContainer = Color(0xFFC2E8FC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8BD6B9),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF00513D),
    onPrimaryContainer = Color(0xFFA6F2D4),
    secondary = Color(0xFFB3CCBF),
    secondaryContainer = Color(0xFF354B41),
    tertiary = Color(0xFFA6CCE0),
    tertiaryContainer = Color(0xFF254B5C),
)

@Composable
fun FinanceTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** Green for money in, readable in both light and dark themes. */
val incomeColor: Color
    @Composable @ReadOnlyComposable
    get() = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFF1E8449) else Color(0xFF7FD69B)

/** Red for money out. */
val expenseColor: Color
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.error

/** Amber for "close to the limit". */
val warningColor: Color
    @Composable @ReadOnlyComposable
    get() = if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color(0xFFB26A00) else Color(0xFFFFC266)
