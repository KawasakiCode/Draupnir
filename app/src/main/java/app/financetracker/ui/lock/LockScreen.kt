package app.financetracker.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.financetracker.R
import app.financetracker.security.AppLock
import app.financetracker.security.AuthOutcome
import app.financetracker.security.LockAvailability
import app.financetracker.security.lockAvailability
import app.financetracker.security.rememberAuthenticator
import app.financetracker.ui.design.AppButton
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

/**
 * Shown instead of the app while it is locked. Opens the system prompt on its own each time
 * the app comes to the foreground; after a cancel it waits for the button, so pressing Back
 * on the prompt does not bring it straight back.
 *
 * [onNoScreenLock] runs when the phone's screen lock has been removed since app lock was
 * turned on. Removing it requires the current PIN, so whoever did it could unlock the app
 * anyway, and refusing would shut the owner out of their own data.
 */
@Composable
fun LockScreen(onNoScreenLock: () -> Unit) {
    val context = LocalContext.current
    val appLock = koinInject<AppLock>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var message by remember { mutableStateOf<String?>(null) }
    val appName = stringResource(R.string.app_name)

    val authenticate = rememberAuthenticator { outcome ->
        message = (outcome as? AuthOutcome.Failed)?.message
    }

    fun unlock() {
        message = null
        when (lockAvailability(context)) {
            LockAvailability.READY -> authenticate("Unlock $appName")
            LockAvailability.NO_SCREEN_LOCK -> onNoScreenLock()
            LockAvailability.UNAVAILABLE -> message = "Android could not check your fingerprint or screen lock. Try again."
        }
    }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Returning from the PIN screen on older Android versions: its result is on the way.
            if (appLock.isAuthenticating) return@repeatOnLifecycle
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            unlock()
        }
    }

    val c = AppTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().background(c.background).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(88.dp).clip(AppShapes.card).background(Brush.linearGradient(c.hero)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("$appName is locked", style = AppTheme.type.title2, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Use your fingerprint, face or screen lock to continue.",
            style = AppTheme.type.body,
            color = c.secondaryLabel,
            textAlign = TextAlign.Center,
        )
        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, style = AppTheme.type.subheadline, color = c.expense, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(32.dp))
        AppButton("Unlock", ::unlock, Modifier.width(200.dp))
    }
}
