package app.draupnir.ui.lock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.draupnir.security.PasscodeKind
import app.draupnir.security.Passcodes
import app.draupnir.ui.design.AppSheet
import app.draupnir.ui.design.SegmentedControl
import app.draupnir.ui.design.SheetHeader
import app.draupnir.ui.theme.AppTheme

/** Choose PIN or password, type it, then type it again. [onDone] gets the confirmed one. */
@Composable
fun NewPasscodeSheet(title: String, onDismiss: () -> Unit, onDone: (PasscodeKind, String) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(PasscodeKind.PIN) }
    var first by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var rejections by rememberSaveable { mutableIntStateOf(0) }
    val c = AppTheme.colors
    val noun = kind.noun.let { if (kind == PasscodeKind.PIN) it else it.lowercase() }

    AppSheet(onDismissRequest = onDismiss, header = { SheetHeader(title, onCancel = onDismiss) }) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (first == null) {
                SegmentedControl(
                    PasscodeKind.entries.map { it.noun },
                    kind.ordinal,
                    {
                        kind = PasscodeKind.entries[it]
                        error = null
                    },
                )
                Spacer(Modifier.height(24.dp))
            }
            Text(
                if (first == null) "Enter a new $noun" else "Enter the $noun again",
                style = AppTheme.type.title3,
                color = c.label,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                error ?: when (kind) {
                    PasscodeKind.PIN -> "${Passcodes.PIN_MIN} to ${Passcodes.PIN_MAX} digits"
                    PasscodeKind.PASSWORD -> "At least ${Passcodes.PASSWORD_MIN} characters"
                },
                style = AppTheme.type.subheadline,
                color = if (error != null) c.expense else c.secondaryLabel,
                textAlign = TextAlign.Center,
                minLines = 2,
            )
            Spacer(Modifier.height(18.dp))
            // A fresh, empty entry for each step.
            key(kind, first == null) {
                PasscodeEntry(
                    kind = kind,
                    length = first?.takeIf { kind == PasscodeKind.PIN }?.length,
                    submitLabel = if (first == null) "Continue" else "Done",
                    rejections = rejections,
                    onSubmit = { typed ->
                        val chosen = first
                        when {
                            chosen == null -> {
                                first = typed
                                error = null
                            }
                            typed == chosen -> onDone(kind, typed)
                            else -> {
                                first = null
                                error = "They did not match. Try again."
                                rejections++
                            }
                        }
                    },
                )
            }
        }
    }
}

/** Asks for the current passcode before it is changed or app lock is turned off. */
@Composable
fun CheckPasscodeSheet(title: String, kind: PasscodeKind, length: Int, onDismiss: () -> Unit, onCorrect: () -> Unit) {
    AppSheet(onDismissRequest = onDismiss, header = { SheetHeader(title, onCancel = onDismiss) }) {
        PasscodePrompt(
            title = "Enter your ${if (kind == PasscodeKind.PIN) "PIN" else "password"}",
            kind = kind,
            length = length,
            submitLabel = "Continue",
            onCorrect = onCorrect,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}
