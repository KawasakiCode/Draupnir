package app.financetracker.security

import android.content.Context
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric.Fallback
import androidx.biometric.AuthenticationRequest.Biometric.Strength
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import org.koin.compose.koinInject

/*
 * The app never sees a fingerprint, face or PIN. Android's system prompt collects it, the
 * secure hardware compares it with what the user enrolled in the phone's settings, and the
 * app only receives "succeeded" or "failed". Anyone who can unlock the phone can therefore
 * unlock the app, which is the intent: the lock keeps out someone who picks up an unlocked
 * phone, without adding a second password the user could forget.
 *
 * BIOMETRIC_WEAK accepts any fingerprint or face sensor; DEVICE_CREDENTIAL adds the phone's
 * PIN, pattern or password as the fallback. That pair works on every Android version this app
 * supports (BIOMETRIC_STRONG with a PIN fallback does not on Android 9 and 10).
 */
private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

enum class LockAvailability {
    /** The phone has a screen lock, and possibly a fingerprint or face, to check against. */
    READY,

    /** No PIN, pattern or password is set, so there is nothing to check the user against. */
    NO_SCREEN_LOCK,

    /** Anything else Android reports; rare. */
    UNAVAILABLE,
}

fun lockAvailability(context: Context): LockAvailability =
    when (BiometricManager.from(context).canAuthenticate(AUTHENTICATORS)) {
        BiometricManager.BIOMETRIC_SUCCESS -> LockAvailability.READY
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> LockAvailability.NO_SCREEN_LOCK
        else -> LockAvailability.UNAVAILABLE
    }

sealed interface AuthOutcome {
    data object Success : AuthOutcome
    data object Cancelled : AuthOutcome
    data class Failed(val message: String) : AuthOutcome
}

private val cancelCodes = setOf(
    BiometricPrompt.ERROR_USER_CANCELED,
    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
    BiometricPrompt.ERROR_CANCELED,
)

/**
 * Returns a function that shows the system prompt with [title]. Every success also unlocks
 * [AppLock]: passing the check proves the owner is holding the phone, whatever asked for it.
 */
@Composable
fun rememberAuthenticator(onResult: (AuthOutcome) -> Unit): (title: String) -> Unit {
    val appLock = koinInject<AppLock>()
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberAuthenticationLauncher { result ->
        appLock.authenticationEnded()
        val outcome = when (result) {
            is AuthenticationResult.Success -> {
                appLock.unlock()
                AuthOutcome.Success
            }
            is AuthenticationResult.Error ->
                if (result.errorCode in cancelCodes) AuthOutcome.Cancelled
                else AuthOutcome.Failed(result.errString.toString())
            else -> AuthOutcome.Cancelled
        }
        currentOnResult(outcome)
    }
    return remember(launcher, appLock) {
        { title ->
            val request = AuthenticationRequest.biometricRequest(title, Fallback.DeviceCredential) {
                setMinStrength(Strength.Class2)
                // Face unlock should not need an extra "Confirm" tap.
                setIsConfirmationRequired(false)
            }
            appLock.authenticationStarted()
            try {
                launcher.launch(request)
            } catch (e: RuntimeException) {
                appLock.authenticationEnded()
                currentOnResult(AuthOutcome.Failed(e.message ?: "Could not show the unlock prompt"))
            }
        }
    }
}
