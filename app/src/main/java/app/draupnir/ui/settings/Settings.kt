package app.draupnir.ui.settings

import app.draupnir.data.prefs.AmountPrivacy
import androidx.compose.material.icons.rounded.VisibilityOff
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.draupnir.BuildConfig
import app.draupnir.data.LedgerRepository
import app.draupnir.data.prefs.AppSettings
import app.draupnir.data.prefs.SettingsRepository
import app.draupnir.data.prefs.ThemeMode
import app.draupnir.domain.BudgetLevel
import app.draupnir.domain.Money
import app.draupnir.security.AppLock
import app.draupnir.security.FingerprintOutcome
import app.draupnir.security.FingerprintStatus
import app.draupnir.security.LockTimeout
import app.draupnir.security.PasscodeKind
import app.draupnir.security.PasscodeLock
import app.draupnir.security.fingerprintStatus
import app.draupnir.security.rememberFingerprintPrompt
import app.draupnir.data.AppReset
import app.draupnir.ui.lock.CheckPasscodeSheet
import app.draupnir.ui.lock.NewPasscodeSheet
import javax.crypto.Cipher
import app.draupnir.ui.design.ActionStyle
import app.draupnir.ui.design.AlertAction
import app.draupnir.ui.design.AppAlert
import app.draupnir.ui.design.AppScreen
import app.draupnir.ui.design.AppSwitch
import app.draupnir.ui.design.AppTextField
import app.draupnir.ui.design.CurrencyPickerSheet
import app.draupnir.ui.design.FieldRow
import app.draupnir.ui.design.FormSheet
import app.draupnir.ui.design.IconRowInset
import app.draupnir.ui.design.IconTile
import app.draupnir.ui.design.ListRow
import app.draupnir.ui.design.OptionSheet
import app.draupnir.ui.design.Section
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.tabular
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

class SettingsViewModel(
    private val repo: LedgerRepository,
    private val settings: SettingsRepository,
    private val passcodeLock: PasscodeLock,
    private val appLock: AppLock,
    private val appReset: AppReset,
) : ViewModel() {
    val state: StateFlow<AppSettings?> = settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun relabelCurrency(newCode: String) = viewModelScope.launch {
        val old = state.value?.currencyCode ?: return@launch
        if (old == newCode) return@launch
        repo.relabelCurrency(old, newCode)
        settings.setCurrency(newCode)
    }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settings.setTheme(mode) }

    fun setBudgetWarning(percent: Int) = viewModelScope.launch { settings.setBudgetWarning(percent) }

    /** Turns app lock on, or changes the passcode. */
    fun setPasscode(kind: PasscodeKind, secret: String, onDone: () -> Unit) = viewModelScope.launch {
        passcodeLock.set(kind, secret)
        // Whoever just chose the passcode is the owner: the app stays open.
        appLock.unlock()
        onDone()
    }

    /** Only call after the current passcode was entered. */
    fun turnOffAppLock() = viewModelScope.launch { passcodeLock.remove() }

    fun prepareFingerprint(onReady: (Cipher?) -> Unit) = viewModelScope.launch { onReady(passcodeLock.prepareFingerprint()) }

    fun turnOnFingerprint() = viewModelScope.launch { passcodeLock.turnOnFingerprint() }

    fun turnOffFingerprint() = viewModelScope.launch { passcodeLock.turnOffFingerprint() }

    fun setLockTimeout(timeout: LockTimeout) = viewModelScope.launch { settings.setLockTimeout(timeout) }

    fun setAmountPrivacy(privacy: AmountPrivacy) = viewModelScope.launch { settings.setAmountPrivacy(privacy) }

    fun wipeAll(onDone: () -> Unit) = viewModelScope.launch {
        appReset.eraseEverything()
        onDone()
    }
}

// Tile colours follow iOS Settings, where colour tells sections apart at a glance.
private val TileBlue = Color(0xFF007AFF)
private val TileGreen = Color(0xFF34C759)
private val TileIndigo = Color(0xFF5856D6)
private val TileOrange = Color(0xFFFF9500)
private val TilePink = Color(0xFFFF2D55)
private val TileTeal = Color(0xFF30B0C7)
private val TileRed = Color(0xFFFF3B30)
private val TileGrey = Color(0xFF8E8E93)

@Composable
fun SettingsScreen(
    onOpenAccounts: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenRepeating: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onDataWiped: () -> Unit,
    vm: SettingsViewModel = koinViewModel(),
) {
    val settings by vm.state.collectAsStateWithLifecycle()
    val s = settings ?: return
    var pickCurrency by remember { mutableStateOf(false) }
    var pendingCurrency by remember { mutableStateOf<String?>(null) }
    var pickTheme by remember { mutableStateOf(false) }
    var editBudgetWarning by remember { mutableStateOf(false) }
    var wipeStep by remember { mutableStateOf(0) }
    var pickLockTimeout by remember { mutableStateOf(false) }
    var pickPrivacy by remember { mutableStateOf(false) }
    var lockSheet by remember { mutableStateOf<LockSheet?>(null) }
    var offerFingerprint by remember { mutableStateOf(false) }
    var needFingerprint by remember { mutableStateOf(false) }
    var lockError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val c = AppTheme.colors

    val fingerprintPrompt = rememberFingerprintPrompt { outcome ->
        when (outcome) {
            FingerprintOutcome.Success -> vm.turnOnFingerprint()
            FingerprintOutcome.Cancelled -> vm.turnOffFingerprint()
            is FingerprintOutcome.Failed -> {
                vm.turnOffFingerprint()
                lockError = outcome.message
            }
        }
    }
    // Asks for a fingerprint once before turning it on, so it is known to work.
    val toggleFingerprint = {
        when {
            s.fingerprintUnlock -> vm.turnOffFingerprint()
            fingerprintStatus(context) == FingerprintStatus.NOT_SET_UP -> needFingerprint = true
            else -> vm.prepareFingerprint { cipher ->
                if (cipher == null) lockError = "Android could not set up fingerprint unlock on this phone."
                else fingerprintPrompt("Turn on fingerprint unlock", "Cancel", cipher)
            }
        }
    }
    val passcodeNoun = if (s.passcodeKind == PasscodeKind.PASSWORD) "Password" else "PIN"

    AppScreen(title = "Settings", largeTitle = true) {
        item {
            Section(separatorInset = IconRowInset) {
                ListRow("Accounts", leading = { IconTile(Icons.Rounded.AccountBalanceWallet, TileBlue) }, chevron = true, onClick = onOpenAccounts)
                ListRow(
                    "Currency",
                    value = s.currencyCode,
                    leading = { IconTile(Icons.Rounded.CurrencyExchange, TileGreen) },
                    chevron = true,
                    onClick = { pickCurrency = true },
                )
                ListRow(
                    "Appearance",
                    value = s.themeMode.label,
                    leading = { IconTile(Icons.Rounded.Palette, TileIndigo) },
                    chevron = true,
                    onClick = { pickTheme = true },
                )
                ListRow("Categories", leading = { IconTile(Icons.Rounded.Category, TileOrange) }, chevron = true, onClick = onOpenCategories)
                ListRow("Repeating", leading = { IconTile(Icons.Rounded.Autorenew, TilePink) }, chevron = true, onClick = onOpenRepeating)
                ListRow(
                    "Budget Warning",
                    value = "${s.budgetWarning}%",
                    leading = { IconTile(Icons.Rounded.Savings, TileTeal) },
                    chevron = true,
                    onClick = { editBudgetWarning = true },
                )
            }
        }

        item {
            Section(
                header = "Data & security",
                separatorInset = IconRowInset,
            ) {
                ListRow("Backup & Restore", leading = { IconTile(Icons.Rounded.CloudUpload, TileTeal) }, chevron = true, onClick = onOpenBackup)
                ListRow(
                    "Hide Amounts",
                    value = s.amountPrivacy.label,
                    leading = { IconTile(Icons.Rounded.VisibilityOff, TileIndigo) },
                    chevron = true,
                    onClick = { pickPrivacy = true },
                )
                ListRow(
                    "App Lock",
                    leading = { IconTile(Icons.Rounded.Lock, TileRed) },
                    // The switch only shows the state: turning it on sets a passcode, turning it off asks for it.
                    trailing = {
                        AppSwitch(s.appLockEnabled, { lockSheet = if (s.appLockEnabled) LockSheet.CHECK_TO_TURN_OFF else LockSheet.CREATE })
                    },
                )
                if (s.appLockEnabled) {
                    ListRow(
                        "Change $passcodeNoun",
                        leading = { IconTile(Icons.Rounded.Password, TileGrey) },
                        chevron = true,
                        onClick = { lockSheet = LockSheet.CHECK_TO_CHANGE },
                    )
                    if (fingerprintStatus(context) != FingerprintStatus.UNAVAILABLE) {
                        ListRow(
                            "Unlock with Fingerprint",
                            leading = { IconTile(Icons.Rounded.Fingerprint, TilePink) },
                            trailing = { AppSwitch(s.fingerprintUnlock, { toggleFingerprint() }) },
                        )
                    }
                    ListRow(
                        "Lock After Leaving",
                        value = s.lockTimeout.label,
                        leading = { IconTile(Icons.Rounded.Timer, TileGrey) },
                        chevron = true,
                        onClick = { pickLockTimeout = true },
                    )
                }
            }
        }

        item {
            Section(separatorInset = IconRowInset) {
                ListRow(
                    "Erase All Data",
                    titleColor = c.expense,
                    leading = { IconTile(Icons.Rounded.DeleteForever, TileRed) },
                    onClick = { wipeStep = 1 },
                )
            }
        }

        item {
            Section(
                header = "About",
                separatorInset = IconRowInset,
            ) {
                ListRow(
                    "Offline by design",
                    subtitle = "No internet permission. Your data never leaves this device.",
                    leading = { IconTile(Icons.Rounded.WifiOff, TileGrey) },
                )
                ListRow("Privacy Policy", leading = { IconTile(Icons.Rounded.PrivacyTip, TileBlue) }, chevron = true, onClick = onOpenPrivacy)
                ListRow("Version", value = BuildConfig.VERSION_NAME, leading = { IconTile(Icons.Rounded.Info, TileGrey) })
            }
        }
    }

    if (pickCurrency) {
        CurrencyPickerSheet(
            selected = s.currencyCode,
            title = "Change Currency",
            onPick = {
                pickCurrency = false
                if (it != s.currencyCode) pendingCurrency = it
            },
            onDismissRequest = { pickCurrency = false },
        )
    }

    pendingCurrency?.let { newCode ->
        val digitsChange = Money.digits(newCode) != Money.digits(s.currencyCode)
        AppAlert(
            title = "Change the label only?",
            message = "This changes the currency symbol from ${s.currencyCode} to $newCode. Amounts are not converted: " +
                "${Money.format(100 * pow10(Money.digits(s.currencyCode)), s.currencyCode)} will show as " +
                "${Money.format(100 * pow10(Money.digits(newCode)), newCode)}." +
                if (digitsChange) "\n\nThe two currencies use a different number of decimal places, so amounts may be rounded." else "",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { pendingCurrency = null },
                AlertAction("Change Label", ActionStyle.Primary) {
                    vm.relabelCurrency(newCode)
                    pendingCurrency = null
                },
            ),
        )
    }

    if (pickTheme) {
        OptionSheet(
            title = "Appearance",
            options = ThemeMode.entries,
            selected = s.themeMode,
            label = { it.label },
            onSelect = {
                vm.setTheme(it)
                pickTheme = false
            },
            onDismissRequest = { pickTheme = false },
        )
    }

    if (editBudgetWarning) {
        BudgetWarningSheet(
            initial = s.budgetWarning,
            onDismiss = { editBudgetWarning = false },
            onSave = {
                vm.setBudgetWarning(it)
                editBudgetWarning = false
            },
        )
    }

    if (pickPrivacy) {
        OptionSheet(
            title = "Hide Amounts",
            options = AmountPrivacy.entries,
            selected = s.amountPrivacy,
            label = { it.label },
            footer = "Totals only blurs net worth and the income, spent and net summaries on every screen. " +
                "All amounts blurs every number. The eye on Home hides or shows everything for a moment, " +
                "until you tap it again or close the app.",
            onSelect = {
                vm.setAmountPrivacy(it)
                pickPrivacy = false
            },
            onDismissRequest = { pickPrivacy = false },
        )
    }

    if (pickLockTimeout) {
        OptionSheet(
            title = "Lock After Leaving",
            options = LockTimeout.entries,
            selected = s.lockTimeout,
            label = { it.label },
            footer = "The app always locks when it is closed or the phone restarts.",
            onSelect = {
                vm.setLockTimeout(it)
                pickLockTimeout = false
            },
            onDismissRequest = { pickLockTimeout = false },
        )
    }

    when (lockSheet) {
        LockSheet.CREATE, LockSheet.CHANGE -> NewPasscodeSheet(
            title = if (lockSheet == LockSheet.CREATE) "Turn On App Lock" else "Change $passcodeNoun",
            onDismiss = { lockSheet = null },
            onDone = { kind, secret ->
                val creating = lockSheet == LockSheet.CREATE
                vm.setPasscode(kind, secret) {
                    lockSheet = null
                    if (creating && fingerprintStatus(context) == FingerprintStatus.READY) offerFingerprint = true
                }
            },
        )
        LockSheet.CHECK_TO_TURN_OFF, LockSheet.CHECK_TO_CHANGE -> CheckPasscodeSheet(
            title = if (lockSheet == LockSheet.CHECK_TO_TURN_OFF) "Turn Off App Lock" else "Change $passcodeNoun",
            kind = s.passcodeKind ?: PasscodeKind.PIN,
            length = s.passcodeLength,
            onDismiss = { lockSheet = null },
            onCorrect = {
                if (lockSheet == LockSheet.CHECK_TO_TURN_OFF) {
                    vm.turnOffAppLock()
                    lockSheet = null
                } else {
                    lockSheet = LockSheet.CHANGE
                }
            },
        )
        null -> Unit
    }

    if (offerFingerprint) {
        AppAlert(
            title = "Unlock with fingerprint?",
            message = "Use a fingerprint set up on this phone instead of typing your ${passcodeNoun.lowercase().replace("pin", "PIN")} each time.",
            actions = listOf(
                AlertAction("Not Now", ActionStyle.Cancel) { offerFingerprint = false },
                AlertAction("Use Fingerprint", ActionStyle.Primary) {
                    offerFingerprint = false
                    toggleFingerprint()
                },
            ),
        )
    }

    if (needFingerprint) {
        AppAlert(
            title = "Set up a fingerprint first",
            message = "This phone has no fingerprint set up. Add one in the phone's settings, then turn this on again.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { needFingerprint = false },
                AlertAction("Open Settings", ActionStyle.Primary) {
                    needFingerprint = false
                    try {
                        context.startActivity(Intent(AndroidSettings.ACTION_SECURITY_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        context.startActivity(Intent(AndroidSettings.ACTION_SETTINGS))
                    }
                },
            ),
        )
    }

    lockError?.let {
        AppAlert(title = "App lock", message = it, actions = listOf(AlertAction("OK", ActionStyle.Cancel) { lockError = null }))
    }

    if (wipeStep > 0) {
        AppAlert(
            title = if (wipeStep == 1) "Erase all data?" else "Are you absolutely sure?",
            message = if (wipeStep == 1) "Every account, transaction, budget and setting will be deleted from this phone."
            else "There is no cloud copy. This cannot be undone.",
            actions = listOf(
                AlertAction("Cancel", ActionStyle.Cancel) { wipeStep = 0 },
                AlertAction(if (wipeStep == 1) "Continue" else "Erase Everything", ActionStyle.Destructive) {
                    if (wipeStep == 1) wipeStep = 2 else {
                        wipeStep = 0
                        vm.wipeAll(onDataWiped)
                    }
                },
            ),
        )
    }
}

private fun pow10(n: Int): Long {
    var r = 1L
    repeat(n) { r *= 10 }
    return r
}

/** The percentage is typed, not picked, so any whole number works. */
@Composable
private fun BudgetWarningSheet(initial: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    val percent = BudgetLevel.parseWarning(text)

    FormSheet(
        title = "Budget Warning",
        onCancel = onDismiss,
        confirmLabel = "Save",
        confirmEnabled = percent != null,
        onConfirm = { percent?.let(onSave) },
    ) {
        Section(
            footer = "Budget bars turn amber when you have spent this much of the limit, and red at 100%. " +
                "Enter a number from 1 to 100. With 100 there is no amber, only red.",
        ) {
            FieldRow(label = "Warn at") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppTextField(
                        text,
                        { new -> text = new.filter { it in '0'..'9' }.take(3) },
                        "${BudgetLevel.DEFAULT_WARNING}",
                        textAlign = TextAlign.End,
                        textStyle = AppTheme.type.body.tabular(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = text.isNotEmpty() && percent == null,
                        modifier = Modifier.weight(1f),
                    )
                    Text("%", style = AppTheme.type.body, color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

private enum class LockSheet { CREATE, CHECK_TO_TURN_OFF, CHECK_TO_CHANGE, CHANGE }
