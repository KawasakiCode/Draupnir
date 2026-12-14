package app.draupnir.ui.lock

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.draupnir.security.PasscodeCheck
import app.draupnir.security.PasscodeKind
import app.draupnir.security.PasscodeLock
import app.draupnir.ui.theme.AppTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * A title, a line for messages and a [PasscodeEntry] whose input is checked against the saved
 * passcode. Shows the countdown after too many wrong guesses and blocks input until it ends.
 */
@Composable
fun PasscodePrompt(
    title: String,
    kind: PasscodeKind,
    length: Int,
    submitLabel: String,
    onCorrect: () -> Unit,
    modifier: Modifier = Modifier,
    notice: String? = null,
    onFingerprint: (() -> Unit)? = null,
) {
    val lock = koinInject<PasscodeLock>()
    val scope = rememberCoroutineScope()
    var rejections by rememberSaveable { mutableIntStateOf(0) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // On the monotonic clock: only for the countdown on screen. PasscodeLock enforces the wait.
    var waitUntil by rememberSaveable { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var checking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val wait = lock.waitMillis()
        if (wait > 0) waitUntil = SystemClock.elapsedRealtime() + wait
    }
    LaunchedEffect(waitUntil) {
        while (SystemClock.elapsedRealtime() < waitUntil) {
            now = SystemClock.elapsedRealtime()
            delay(250)
        }
        now = SystemClock.elapsedRealtime()
    }
    val waitLeft = waitUntil - now
    val waiting = waitLeft > 0

    val c = AppTheme.colors
    val (message, isError) = when {
        waiting -> "Too many tries. Try again in ${countdown(waitLeft)}." to true
        error != null -> error to true
        else -> notice to false
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Top) {
        Text(title, style = AppTheme.type.title3, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        // Always the same height, so the PIN pad does not jump when a message appears.
        Text(
            message ?: "",
            style = AppTheme.type.subheadline,
            color = if (isError) c.expense else c.secondaryLabel,
            textAlign = TextAlign.Center,
            minLines = 2,
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp),
        )
        Spacer(Modifier.height(18.dp))
        PasscodeEntry(
            kind = kind,
            length = if (kind == PasscodeKind.PIN) length else null,
            submitLabel = submitLabel,
            enabled = !waiting && !checking,
            rejections = rejections,
            onFingerprint = onFingerprint,
            onSubmit = { secret ->
                scope.launch {
                    checking = true
                    when (val result = lock.check(secret)) {
                        PasscodeCheck.Correct -> {
                            error = null
                            onCorrect()
                        }
                        is PasscodeCheck.Wrong -> {
                            error = if (kind == PasscodeKind.PIN) "Wrong PIN" else "Wrong password"
                            rejections++
                            if (result.waitMillis > 0) waitUntil = SystemClock.elapsedRealtime() + result.waitMillis
                        }
                        is PasscodeCheck.Wait -> {
                            rejections++
                            waitUntil = SystemClock.elapsedRealtime() + result.waitMillis
                        }
                    }
                    checking = false
                }
            },
        )
    }
}

private fun countdown(millis: Long): String {
    val seconds = (millis + 999) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
