package app.financetracker.ui.theme

import android.app.Activity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.financetracker.data.prefs.ThemeMode
import app.financetracker.ui.design.HighlightIndication

/**
 * Every colour the app uses. Modelled on Apple's semantic system colours, so the same name
 * means the same job everywhere: [label] for primary text, [surface] for grouped cells,
 * [fill] for control tracks and so on. Screens never use raw colour values.
 */
@Immutable
data class AppColors(
    val isDark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val income: Color,
    val expense: Color,
    val warning: Color,
    /** Switches that are on. */
    val toggle: Color,
    /** Behind grouped content: the page itself. */
    val background: Color,
    /** Cards and grouped list cells on [background]. */
    val surface: Color,
    /** Fields and nested blocks inside a [surface]. */
    val surfaceRaised: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    /** Control tracks: switch off state, progress track. */
    val fill: Color,
    /** Segmented control track, chips. */
    val secondaryFill: Color,
    /** Search and text field backgrounds. */
    val tertiaryFill: Color,
    /** Laid over a row while a finger is on it. */
    val pressOverlay: Color,
    /** Tint over the blurred backdrop of bars and buttons. */
    val glassTint: Color,
    /** Tint for large glass areas that hold text, such as sheets and alerts. */
    val glassTintThick: Color,
    /** Dims the app behind alerts and sheets. */
    val scrim: Color,
    /** The coloured hero card behind the most important number on a screen. */
    val hero: List<Color>,
)

private val Light = AppColors(
    isDark = false,
    accent = Color(0xFF007AFF),
    onAccent = Color.White,
    income = Color(0xFF248A3D),
    expense = Color(0xFFFF3B30),
    warning = Color(0xFFFF9500),
    toggle = Color(0xFF34C759),
    background = Color(0xFFF2F2F7),
    surface = Color.White,
    surfaceRaised = Color(0xFFF2F2F7),
    label = Color.Black,
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    separator = Color(0x4A3C3C43),
    fill = Color(0x33787880),
    secondaryFill = Color(0x29787880),
    tertiaryFill = Color(0x1F767680),
    pressOverlay = Color(0x14000000),
    glassTint = Color(0xADFFFFFF),
    glassTintThick = Color(0xD9F7F7FA),
    scrim = Color(0x33000000),
    hero = listOf(Color(0xFF0A7CFF), Color(0xFF5E5CE6)),
)

private val Dark = AppColors(
    isDark = true,
    accent = Color(0xFF0A84FF),
    onAccent = Color.White,
    income = Color(0xFF30D158),
    expense = Color(0xFFFF453A),
    warning = Color(0xFFFF9F0A),
    toggle = Color(0xFF30D158),
    background = Color.Black,
    surface = Color(0xFF1C1C1E),
    surfaceRaised = Color(0xFF2C2C2E),
    label = Color.White,
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    separator = Color(0x99545458),
    fill = Color(0x5C787880),
    secondaryFill = Color(0x52787880),
    tertiaryFill = Color(0x3D767680),
    pressOverlay = Color(0x1FFFFFFF),
    glassTint = Color(0x9E2C2C2E),
    glassTintThick = Color(0xD91C1C1E),
    scrim = Color(0x66000000),
    hero = listOf(Color(0xFF0060DF), Color(0xFF4B3FC7)),
)

private val LocalAppColors = staticCompositionLocalOf { Light }
private val LocalAppTypography = staticCompositionLocalOf { AppTypography() }

/** Entry point for the design system: `AppTheme.colors.label`, `AppTheme.type.headline`. */
object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable
        get() = LocalAppColors.current

    val type: AppTypography
        @Composable @ReadOnlyComposable
        get() = LocalAppTypography.current
}

@Composable
fun FinanceTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) Dark else Light
    val type = remember { AppTypography() }

    // Status and navigation bar icons follow the app's theme, not only the system's.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    // Material is kept only as plumbing (Text, Icon, text fields read from it), mapped onto
    // the same colours and type so nothing Material-looking can leak through.
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        background = colors.background,
        onBackground = colors.label,
        surface = colors.surface,
        onSurface = colors.label,
        surfaceVariant = colors.surfaceRaised,
        onSurfaceVariant = colors.secondaryLabel,
        outline = colors.separator,
        outlineVariant = colors.separator,
        error = colors.expense,
        surfaceContainerHigh = colors.surface,
    )
    MaterialTheme(colorScheme = scheme, typography = type.toMaterial()) {
        CompositionLocalProvider(
            LocalAppColors provides colors,
            LocalAppTypography provides type,
            LocalIndication provides HighlightIndication(colors.pressOverlay),
            LocalContentColor provides colors.label,
            LocalTextStyle provides type.body,
            LocalTextSelectionColors provides TextSelectionColors(colors.accent, colors.accent.copy(alpha = 0.3f)),
            content = content,
        )
    }
}

/** Green for money in. */
val incomeColor: Color
    @Composable @ReadOnlyComposable
    get() = AppTheme.colors.income

/** Red for money out. */
val expenseColor: Color
    @Composable @ReadOnlyComposable
    get() = AppTheme.colors.expense

/** Orange for "close to the limit". */
val warningColor: Color
    @Composable @ReadOnlyComposable
    get() = AppTheme.colors.warning
