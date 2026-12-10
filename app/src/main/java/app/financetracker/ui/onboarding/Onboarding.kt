package app.financetracker.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.financetracker.R
import app.financetracker.data.LedgerRepository
import app.financetracker.data.prefs.SettingsRepository
import app.financetracker.domain.AccountType
import app.financetracker.domain.Money
import app.financetracker.ui.backup.BackupDialogs
import app.financetracker.ui.backup.BackupViewModel
import app.financetracker.ui.backup.rememberImportPicker
import app.financetracker.ui.design.AppButton
import app.financetracker.ui.design.AppTextField
import app.financetracker.ui.design.ButtonStyle
import app.financetracker.ui.design.CurrencyPickerSheet
import app.financetracker.ui.design.FieldRow
import app.financetracker.ui.design.LocalOverlays
import app.financetracker.ui.design.OptionSheet
import app.financetracker.ui.design.PickerRow
import app.financetracker.ui.design.Section
import app.financetracker.ui.design.ToggleRow
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion
import app.financetracker.ui.theme.tabular
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import java.util.Currency
import java.util.Locale

class OnboardingViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    var step by mutableIntStateOf(0)
    var currency by mutableStateOf(
        runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("EUR"),
    )
    var accountName by mutableStateOf("Main account")
    var accountType by mutableStateOf(AccountType.CHECKING)
    var openingText by mutableStateOf("")
    var sampleData by mutableStateOf(true)
    var busy by mutableStateOf(false)
        private set

    val openingValid: Boolean get() = openingText.isBlank() || Money.parse(openingText, currency) != null

    fun finish(onDone: () -> Unit) {
        if (busy || accountName.isBlank() || !openingValid) return
        busy = true
        viewModelScope.launch {
            repo.setupInitialData(
                currencyCode = currency,
                accountName = accountName.trim(),
                accountType = accountType,
                openingBalance = Money.parse(openingText, currency) ?: 0,
                withSampleData = sampleData,
            )
            settings.completeOnboarding(currency)
            onDone()
        }
    }
}

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    vm: OnboardingViewModel = koinViewModel(),
    backupVm: BackupViewModel = koinViewModel(),
) {
    var showPicker by remember { mutableStateOf(false) }
    var pickType by remember { mutableStateOf(false) }
    val pickBackup = rememberImportPicker(backupVm)
    val overlays = LocalOverlays.current
    val c = AppTheme.colors
    BackupDialogs(backupVm, onRestored = onFinished)
    LaunchedEffect(backupVm.message) {
        backupVm.message?.let {
            overlays.toast(it)
            backupVm.message = null
        }
    }

    AnimatedContent(
        targetState = vm.step,
        transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (slideInHorizontally(Motion.smooth()) { it * dir } + fadeIn(Motion.fade()))
                .togetherWith(slideOutHorizontally(Motion.smooth()) { -it / 3 * dir } + fadeOut(Motion.fade()))
        },
        modifier = Modifier.fillMaxSize().background(c.background),
        label = "onboarding",
    ) { step ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (step == 0) {
                Spacer(Modifier.height(24.dp))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AppIcon(Modifier.size(96.dp))
                    Text("Welcome to\n${stringResource(R.string.app_name)}", style = AppTheme.type.largeTitle, color = c.label, textAlign = TextAlign.Center)
                }
                Column(verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(horizontal = 8.dp)) {
                    Feature(Icons.Rounded.WifiOff, Color(0xFF34C759), "Private by design", "No account, no cloud and no internet permission. Everything stays on this phone.")
                    Feature(Icons.Rounded.Insights, Color(0xFF007AFF), "See where it goes", "Your own categories and names, added up by month, year or all time.")
                    Feature(Icons.Rounded.Lock, Color(0xFFFF9500), "Locked and backed up", "Fingerprint lock and encrypted backup files that only you can open.")
                }
                Section(footer = "All amounts use one currency. You can change the symbol later, but amounts are not converted.") {
                    PickerRow(
                        "Currency",
                        "${Currency.getInstance(vm.currency).getDisplayName(Locale.getDefault())} (${vm.currency})",
                        onClick = { showPicker = true },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppButton("Continue", { vm.step = 1 }, Modifier.fillMaxWidth())
                    // New phone: bring everything back from a backup file instead of starting over.
                    AppButton("Restore from a Backup", pickBackup, Modifier.fillMaxWidth(), style = ButtonStyle.Plain)
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your first account", style = AppTheme.type.largeTitle, color = c.label)
                    Text("Where is your money? You can add more accounts later.", style = AppTheme.type.body, color = c.secondaryLabel)
                }
                Section {
                    FieldRow {
                        AppTextField(
                            vm.accountName,
                            { vm.accountName = it },
                            "Account name",
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    PickerRow("Type", "${vm.accountType.emoji}  ${vm.accountType.label}", onClick = { pickType = true })
                    FieldRow(label = "Balance") {
                        AppTextField(
                            vm.openingText,
                            { vm.openingText = it },
                            "${Money.symbol(vm.currency)} 0",
                            textAlign = TextAlign.End,
                            textStyle = AppTheme.type.body.tabular(),
                            isError = !vm.openingValid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Section(footer = "Fills the app with three months of example transactions so you can explore it.") {
                    ToggleRow("Add sample data", vm.sampleData, { vm.sampleData = it })
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppButton(
                        "Start Tracking",
                        { vm.finish(onFinished) },
                        Modifier.fillMaxWidth(),
                        enabled = !vm.busy && vm.accountName.isNotBlank() && vm.openingValid,
                    )
                    AppButton("Back", { vm.step = 0 }, Modifier.fillMaxWidth(), style = ButtonStyle.Plain)
                }
            }
        }
    }

    if (showPicker) {
        CurrencyPickerSheet(
            selected = vm.currency,
            onPick = {
                vm.currency = it
                showPicker = false
            },
            onDismissRequest = { showPicker = false },
        )
    }

    if (pickType) {
        OptionSheet(
            title = "Account Type",
            options = AccountType.entries,
            selected = vm.accountType,
            label = { "${it.emoji}  ${it.label}" },
            onSelect = { vm.accountType = it; pickType = false },
            onDismissRequest = { pickType = false },
        )
    }
}

/** One line of the welcome list: coloured symbol, bold title, explanation. */
@Composable
private fun Feature(icon: ImageVector, color: Color, title: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(34.dp))
        Spacer(Modifier.width(18.dp))
        Column {
            Text(title, style = AppTheme.type.headline, color = AppTheme.colors.label)
            Text(text, style = AppTheme.type.subheadline, color = AppTheme.colors.secondaryLabel)
        }
    }
}

/** The launcher icon itself, so the welcome screen shows exactly what is on the home screen. */
@Composable
private fun AppIcon(modifier: Modifier) {
    Box(modifier.clip(AppShapes.card)) {
        // Adaptive icon layers are 108 units with the middle 72 visible: scale them up to match.
        val zoom = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
        Image(painterResource(R.drawable.ic_launcher_background), contentDescription = null, modifier = zoom)
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = stringResource(R.string.app_name), modifier = zoom)
    }
}
