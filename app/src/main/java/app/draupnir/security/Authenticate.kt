package app.draupnir.security

import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric.Fallback
import androidx.biometric.AuthenticationRequest.Biometric.Strength
import androidx.biometric.AuthenticationResult
import androidx.biometric.BiometricPrompt
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import org.koin.compose.koinInject
import javax.crypto.Cipher

/*
 * The app never sees a fingerprint. Android's system prompt reads it, the secure hardware
 * compares it with the fingerprints set up in the phone's settings and, if it matches, unlocks
 * the key from [BiometricKey] for one use. The app only learns that the key worked.
 */

sealed interface FingerprintOutcome {
    data object Success : FingerprintOutcome

    /** Closed, or the user chose to type the passcode instead. */
    data object Cancelled : FingerprintOutcome

    data class Failed(val message: String) : FingerprintOutcome
}

private val cancelCodes = setOf(
    BiometricPrompt.ERROR_USER_CANCELED,
    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
    BiometricPrompt.ERROR_CANCELED,
)

/** Returns a function that shows the fingerprint prompt for [cipher]. */
@Composable
fun rememberFingerprintPrompt(onResult: (FingerprintOutcome) -> Unit): (title: String, usePasscode: String, cipher: Cipher) -> Unit {
    val appLock = koinInject<AppLock>()
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberAuthenticationLauncher { result ->
        appLock.authenticationEnded()
        val outcome = when (result) {
            is AuthenticationResult.Success -> {
                // Using the key is the proof: it only works right after a matching fingerprint.
                val used = runCatching { result.crypto?.cipher?.doFinal(byteArrayOf(1)) }.getOrNull()
                if (used != null) FingerprintOutcome.Success else FingerprintOutcome.Failed("The fingerprint could not be confirmed. Try again.")
            }
            is AuthenticationResult.Error ->
                if (result.errorCode in cancelCodes) FingerprintOutcome.Cancelled
                else FingerprintOutcome.Failed(result.errString.toString())
            // Includes the "Use PIN" button: the passcode entry is right behind the prompt.
            else -> FingerprintOutcome.Cancelled
        }
        currentOnResult(outcome)
    }
    return remember(launcher, appLock) {
        { title, usePasscode, cipher ->
            val request = AuthenticationRequest.biometricRequest(title, Fallback.CustomOption(usePasscode)) {
                setMinStrength(Strength.Class3(BiometricPrompt.CryptoObject(cipher)))
                setIsConfirmationRequired(false)
            }
            appLock.authenticationStarted()
            try {
                launcher.launch(request)
            } catch (e: RuntimeException) {
                appLock.authenticationEnded()
                currentOnResult(FingerprintOutcome.Failed(e.message ?: "Could not show the fingerprint prompt"))
            }
        }
    }
}
