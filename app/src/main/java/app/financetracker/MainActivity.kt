package app.financetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.financetracker.data.prefs.AppSettings
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.data.prefs.ThemeMode
import app.financetracker.ui.navigation.FinanceAppRoot
import app.financetracker.ui.theme.FinanceTheme
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val settingsRepository: SettingsRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsRepository.settings
                .collectAsStateWithLifecycle<AppSettings?>(initialValue = null)
            val loaded = settings
            FinanceTheme(themeMode = loaded?.themeMode ?: ThemeMode.SYSTEM) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Wait for settings so we know whether to show onboarding.
                    if (loaded != null) FinanceAppRoot(onboardingDone = loaded.onboardingDone)
                }
            }
        }
    }
}
