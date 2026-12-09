package app.financetracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import app.financetracker.R
import kotlin.math.exp

/*
 * Inter (SIL Open Font License, see assets/licenses) stands in for Apple's SF Pro, which may
 * not be shipped in an Android app. Like SF it has an optical size axis: text sizes use the
 * "text" cut with open spacing, titles the tighter "display" cut, mirroring SF Text and
 * SF Display.
 */
private val Weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

private fun interFamily(opticalSize: Float) = FontFamily(
    Weights.map { w ->
        Font(
            R.font.inter,
            weight = w,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(w.weight),
                FontVariation.Setting("opsz", opticalSize),
            ),
        )
    },
)

val InterText = interFamily(16f)
val InterDisplay = interFamily(32f)

/**
 * Inter's published "dynamic metrics": tracking that tightens as text gets larger, which is
 * also how SF Pro is tuned. Returns letter spacing in sp for a font size in sp.
 */
private fun tracking(size: Float): Float = (-0.0223f + 0.185f * exp(-0.1745f * size)) * size

private fun style(size: Float, lineHeight: Float, weight: FontWeight, display: Boolean = size >= 20f) = TextStyle(
    fontFamily = if (display) InterDisplay else InterText,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking(size).sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Apple's text styles at their default (Large) sizes. */
@Immutable
data class AppTypography(
    val largeTitle: TextStyle = style(34f, 41f, FontWeight.Bold),
    val title1: TextStyle = style(28f, 34f, FontWeight.Bold),
    val title2: TextStyle = style(22f, 28f, FontWeight.Bold),
    val title3: TextStyle = style(20f, 25f, FontWeight.SemiBold),
    val headline: TextStyle = style(17f, 22f, FontWeight.SemiBold),
    val body: TextStyle = style(17f, 22f, FontWeight.Normal),
    val callout: TextStyle = style(16f, 21f, FontWeight.Normal),
    val subheadline: TextStyle = style(15f, 20f, FontWeight.Normal),
    val footnote: TextStyle = style(13f, 18f, FontWeight.Normal),
    val caption: TextStyle = style(12f, 16f, FontWeight.Normal),
    val caption2: TextStyle = style(11f, 13f, FontWeight.Medium),
    /** The one big number on a screen, such as net worth. */
    val hero: TextStyle = style(40f, 46f, FontWeight.Bold).tabular(),
) {
    fun toMaterial() = Typography(
        displayLarge = largeTitle, displayMedium = largeTitle, displaySmall = largeTitle,
        headlineLarge = title1, headlineMedium = title1, headlineSmall = title2,
        titleLarge = title3, titleMedium = headline, titleSmall = subheadline.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = body, bodyMedium = subheadline, bodySmall = footnote,
        labelLarge = subheadline.copy(fontWeight = FontWeight.SemiBold), labelMedium = footnote, labelSmall = caption2,
    )
}

/** Same-width digits, so amounts in a column line up and do not jump while animating. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
