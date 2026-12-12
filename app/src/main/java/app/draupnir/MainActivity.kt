package app.draupnir

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.draupnir.data.LedgerRepository
import app.draupnir.data.prefs.AppSettings
import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.data.prefs.ThemeMode
import app.draupnir.security.AppLock
import app.draupnir.security.LockTimeout
import app.draupnir.ui.lock.LockScreen
import app.draupnir.ui.navigation.FinanceAppRoot
import app.draupnir.ui.theme.FinanceTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val settingsRepository: SettingsRepository by inject()
    private val appLock: AppLock by inject()
    private val ledger: LedgerRepository by inject()
    private lateinit var settings: StateFlow<AppSettings?>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settings = settingsRepository.settings.stateIn(lifecycleScope, SharingStarted.Eagerly, null)

        // With the lock on, the recent-apps screen shows a blank card instead of the last
        // screen. Android 13+ only; older versions could only do it by also blocking screenshots.
        if (Build.VERSION.SDK_INT >= 33) {
            lifecycleScope.launch {
                settings.filterNotNull().map { it.appLockEnabled }.distinctUntilChanged()
                    .collect { setRecentsScreenshotEnabled(!it) }
            }
        }

        setContent {
            val loaded by settings.collectAsStateWithLifecycle()
            val locked by appLock.locked.collectAsStateWithLifecycle()
            // Keeps navigation and scroll positions while the app is hidden behind the lock.
            val appState = rememberSaveableStateHolder()
            val s = loaded
            FinanceTheme(themeMode = s?.themeMode ?: ThemeMode.SYSTEM) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Wait for settings so we know whether to show onboarding or the lock.
                    when {
                        s == null -> Unit
                        // The app is left out of composition entirely, open dialogs included,
                        // so nothing of it can be drawn over or read behind the lock screen.
                        s.appLockEnabled && locked -> LockScreen(onNoScreenLock = ::turnOffLockWithoutScreenLock)
                        else -> appState.SaveableStateProvider("app") { FinanceAppRoot(onboardingDone = s.onboardingDone, amountPrivacy = s.amountPrivacy) }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appLock.onReturn(settings.value?.lockTimeout ?: LockTimeout.IMMEDIATELY)
        // Add repeating transactions that came due since the app was last open.
        lifecycleScope.launch { ledger.chargeDueSubscriptions() }
    }

    override fun onStop() {
        super.onStop()
        // Rotation stops and restarts the activity without the user leaving the app.
        if (!isChangingConfigurations) appLock.onLeave()
    }

    private fun turnOffLockWithoutScreenLock() {
        lifecycleScope.launch {
            settingsRepository.setAppLockEnabled(false)
            appLock.unlock()
            Toast.makeText(
                this@MainActivity,
                "App lock was turned off because this phone no longer has a screen lock",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}
