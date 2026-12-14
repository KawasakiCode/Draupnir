package app.draupnir.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.draupnir.R
import app.draupnir.data.AppReset
import app.draupnir.data.prefs.AppSettings
import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.security.AppLock
import app.draupnir.security.BiometricKey
import app.draupnir.security.FingerprintOutcome
import app.draupnir.security.PasscodeKind
import app.draupnir.security.PasscodeLock
import app.draupnir.security.rememberFingerprintPrompt
import app.draupnir.ui.design.ActionStyle
import app.draupnir.ui.design.AlertAction
import app.draupnir.ui.design.AppAlert
import app.draupnir.ui.design.AppButton
import app.draupnir.ui.design.ButtonStyle
import app.draupnir.ui.theme.AppShapes
import app.draupnir.ui.theme.AppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Shown instead of the app while it is locked. With fingerprint unlock on, the fingerprint
 * prompt opens by itself each time the app comes to the foreground; after a cancel it waits
 * for the fingerprint key, so pressing Back does not bring it straight back.
 */
@Composable
fun LockScreen(settings: AppSettings) {
    val kind = settings.passcodeKind ?: return
    val appLock = koinInject<AppLock>()
    val passcodeLock = koinInject<PasscodeLock>()
    val biometricKey = koinInject<BiometricKey>()
    val settingsRepository = koinInject<SettingsRepository>()
    val appReset = koinInject<AppReset>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val appName = stringResource(R.string.app_name)
    val noun = if (kind == PasscodeKind.PIN) "PIN" else "password"
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    var forgotStep by rememberSaveable { mutableIntStateOf(0) }

    val prompt = rememberFingerprintPrompt { outcome ->
        when (outcome) {
            FingerprintOutcome.Success -> scope.launch {
                passcodeLock.fingerprintAccepted()
                appLock.unlock()
            }
            is FingerprintOutcome.Failed -> notice = outcome.message
            FingerprintOutcome.Cancelled -> Unit
        }
    }

    fun useFingerprint() {
        val cipher = biometricKey.cipher()
        if (cipher == null) {
            // Android destroyed the key: fingerprints were added or removed on this phone.
            scope.launch { settingsRepository.setFingerprintUnlock(false) }
            notice = "The fingerprints on this phone changed, so fingerprint unlock was turned off. " +
                "Enter your $noun, then turn it on again in Settings."
            return
        }
        notice = null
        prompt("Unlock $appName", "Use $noun", cipher)
    }

    if (settings.fingerprintUnlock) {
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (appLock.isAuthenticating) return@repeatOnLifecycle
                lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                useFingerprint()
            }
        }
    }

    val c = AppTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).safeDrawingPadding().imePadding()) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(64.dp).clip(AppShapes.card).background(Brush.linearGradient(c.hero)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(20.dp))
            PasscodePrompt(
                title = "Enter your $noun",
                kind = kind,
                length = settings.passcodeLength,
                submitLabel = "Unlock",
                onCorrect = appLock::unlock,
                notice = notice,
                onFingerprint = if (settings.fingerprintUnlock) ::useFingerprint else null,
            )
            Spacer(Modifier.height(20.dp))
            AppButton("Forgot ${kind.noun}?", { forgotStep = 1 }, style = ButtonStyle.Plain)
        }
    }

    if (forgotStep == 1) {
        AppAlert(
            title = "Forgot your $noun?",
            message = "Your $noun is kept only on this phone, so it cannot be recovered. " +
                "You can erase everything in $appName and start over, then restore a backup if you have one.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { forgotStep = 0 },
                AlertAction("Erase All Data", ActionStyle.Destructive) { forgotStep = 2 },
            ),
        )
    }
    if (forgotStep == 2) {
        AppAlert(
            title = "Erase all data?",
            message = "Every account, transaction, budget and setting will be deleted from this phone. This cannot be undone.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { forgotStep = 0 },
                AlertAction("Erase", ActionStyle.Destructive) {
                    forgotStep = 0
                    scope.launch {
                        appReset.eraseEverything()
                        appLock.unlock()
                    }
                },
            ),
        )
    }
}
