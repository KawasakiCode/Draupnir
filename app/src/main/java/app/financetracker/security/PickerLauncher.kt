package app.financetracker.security

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.koin.compose.koinInject

/** A launcher for another app's screen, such as the file picker, that hands a result back. */
class PickerLauncher<I>(private val launcher: ActivityResultLauncher<I>, private val appLock: AppLock) {
    fun launch(input: I) {
        // The picker is part of what the user is doing in this app, so coming back from it
        // should not ask them to unlock.
        appLock.expectReturn()
        launcher.launch(input)
    }
}

/** Use instead of rememberLauncherForActivityResult for file and folder pickers. */
@Composable
fun <I, O> rememberPickerLauncher(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): PickerLauncher<I> {
    val appLock = koinInject<AppLock>()
    val launcher = rememberLauncherForActivityResult(contract, onResult)
    return remember(launcher, appLock) { PickerLauncher(launcher, appLock) }
}
