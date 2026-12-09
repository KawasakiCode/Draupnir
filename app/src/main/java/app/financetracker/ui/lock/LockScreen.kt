package app.financetracker.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.financetracker.security.AppLock
import app.financetracker.security.AuthOutcome
import app.financetracker.security.LockAvailability
import app.financetracker.security.lockAvailability
import app.financetracker.security.rememberAuthenticator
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

    val authenticate = rememberAuthenticator { outcome ->
        message = (outcome as? AuthOutcome.Failed)?.message
    }

    fun unlock() {
        message = null
        when (lockAvailability(context)) {
            LockAvailability.READY -> authenticate("Unlock Finance Tracker")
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

    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Outlined.Lock,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        Text("Finance Tracker is locked", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Use your fingerprint, face or screen lock to continue.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = ::unlock) { Text("Unlock") }
    }
}
