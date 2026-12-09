package app.financetracker.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How long the app may sit in the background before it asks to be unlocked again. */
enum class LockTimeout(val label: String, val millis: Long) {
    IMMEDIATELY("Immediately", 0),
    SECONDS_30("After 30 seconds", 30_000),
    MINUTE_1("After 1 minute", 60_000),
    MINUTES_5("After 5 minutes", 300_000),
}

/**
 * Decides when the app is locked. It holds no secret and never sees a fingerprint or PIN:
 * Android checks those and only reports whether they matched.
 *
 * Every new process starts locked. Whether the lock screen is actually shown also depends on
 * the user having turned app lock on, which the caller checks.
 *
 * [clock] must be monotonic (elapsedRealtime in the app), so changing the phone's time
 * cannot skip the lock.
 */
class AppLock(private val clock: () -> Long) {
    private val _locked = MutableStateFlow(true)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var leftAt: Long? = null
    private var excusedUntil: Long? = null
    private var authenticating = false
    val isAuthenticating: Boolean get() = authenticating

    /** The app went to the background. */
    fun onLeave() {
        leftAt = clock()
    }

    /** The app came back to the foreground. Locks it if it was away for [timeout] or longer. */
    fun onReturn(timeout: LockTimeout) {
        val left = leftAt ?: return
        leftAt = null
        val now = clock()
        val excused = authenticating || excusedUntil?.let { now <= it } == true
        excusedUntil = null
        if (!excused && now - left >= timeout.millis) _locked.value = true
    }

    /**
     * Call just before opening a screen of another app that will hand back a result, such as
     * the file picker, so that coming back from it does not ask to unlock. The excuse runs out
     * after [EXCUSE_MILLIS] in case the user wanders off instead.
     */
    fun expectReturn() {
        excusedUntil = clock() + EXCUSE_MILLIS
    }

    /**
     * Brackets a fingerprint or PIN prompt. On older Android versions the PIN screen is a
     * separate activity, and leaving for it must not count as leaving the app.
     */
    fun authenticationStarted() {
        authenticating = true
    }

    fun authenticationEnded() {
        authenticating = false
    }

    /** Only call after Android reported a successful fingerprint, face or screen lock check. */
    fun unlock() {
        _locked.value = false
    }

    companion object {
        const val EXCUSE_MILLIS = 5 * 60_000L
    }
}
