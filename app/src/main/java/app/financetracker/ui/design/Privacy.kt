package app.financetracker.ui.design

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.financetracker.data.prefs.AmountPrivacy
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How private an amount is. */
enum class Sensitivity {
    /** Net worth and the income / spent / net summaries: hidden by "Totals only". */
    TOTAL,

    /** Every other amount: transactions, balances, budgets, report rows. */
    DETAIL,
}

fun AmountPrivacy.hides(level: Sensitivity): Boolean = when (this) {
    AmountPrivacy.OFF -> false
    AmountPrivacy.TOTALS -> level == Sensitivity.TOTAL
    AmountPrivacy.EVERYTHING -> true
}

/** The privacy in force right now: the saved setting, or the eye button's override. */
val LocalAmountPrivacy = compositionLocalOf { AmountPrivacy.OFF }

/**
 * The eye button on Home. It flips between "everything hidden" and "nothing hidden" without
 * touching the saved setting, and a second tap returns to that setting. It lives only as long
 * as the app's process, so reopening the app always starts from the saved choice.
 */
class AmountPrivacyOverride {
    private val _value = MutableStateFlow<AmountPrivacy?>(null)
    val value: StateFlow<AmountPrivacy?> = _value.asStateFlow()

    fun toggle(current: AmountPrivacy) {
        _value.value = when {
            _value.value != null -> null
            current == AmountPrivacy.EVERYTHING -> AmountPrivacy.OFF
            else -> AmountPrivacy.EVERYTHING
        }
    }
}

private val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Blurs an amount while it is hidden, gliding in and out with Motion.smooth. Screen readers
 * hear "Amount hidden" instead of the number. Android 11 and older cannot blur, so there the
 * amount is covered by a solid rounded bar instead.
 */
@Composable
fun Modifier.sensitive(level: Sensitivity = Sensitivity.DETAIL, radius: Dp = 9.dp): Modifier {
    val hidden = LocalAmountPrivacy.current.hides(level)
    val amount by animateFloatAsState(if (hidden) 1f else 0f, Motion.smooth(), label = "privacy")
    val cover = AppTheme.colors.surfaceRaised
    val semantics = if (hidden) Modifier.clearAndSetSemantics { contentDescription = "Amount hidden" } else Modifier
    val effect = when {
        amount <= 0f -> Modifier
        blurSupported -> Modifier.blur(radius * amount, BlurredEdgeTreatment.Unbounded)
        else -> Modifier.drawWithContent {
            drawContent()
            drawRoundRect(cover, alpha = amount, cornerRadius = CornerRadius(size.height / 2))
        }
    }
    return this.then(semantics).then(effect)
}
