package app.financetracker.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.financetracker.data.prefs.SettingsRepository
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/** Writes an automatic backup into the chosen folder when one is due, and prunes old ones. */
class AutoBackupRunner(
    private val context: Context,
    private val manager: BackupManager,
    private val settings: SettingsRepository,
    private val vault: PasswordVault,
) {
    sealed interface Outcome {
        data object NotDue : Outcome
        data class Saved(val fileName: String) : Outcome
        data class Failed(val reason: String) : Outcome
    }

    /** Runs a backup if one is due, or always when [force] is true ("Back up now"). */
    suspend fun run(force: Boolean = false): Outcome {
        val config = settings.autoBackup.first()
        if (!force) {
            // Half-finished setup isn't a failure: wait quietly until folder and password exist.
            if (!config.isReady) return Outcome.NotDue
            val last = config.lastSuccessAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
            if (!config.frequency.isDue(last, LocalDate.now())) return Outcome.NotDue
        }
        val outcome = backUp(config.folderUri, config.encryptedPassword)
        when (outcome) {
            is Outcome.Saved -> settings.recordAutoBackupSuccess(System.currentTimeMillis())
            is Outcome.Failed -> settings.recordAutoBackupError(outcome.reason)
            Outcome.NotDue -> Unit
        }
        return outcome
    }

    private suspend fun backUp(folderUri: String?, encryptedPassword: String?): Outcome {
        if (folderUri == null) return Outcome.Failed("No folder chosen.")
        if (encryptedPassword == null) return Outcome.Failed("No password set.")
        val password = vault.decrypt(encryptedPassword)
            ?: return Outcome.Failed("The saved password can't be read any more. Set it again.")
        val folder = DocumentFile.fromTreeUri(context, Uri.parse(folderUri))
        if (folder == null || !folder.exists() || !folder.canWrite()) {
            return Outcome.Failed("The backup folder is missing or no longer accessible. Choose it again.")
        }
        val name = PREFIX + LocalDateTime.now().format(STAMP) + ".ftbackup"
        val file = folder.createFile("application/octet-stream", name)
            ?: return Outcome.Failed("Couldn't create a file in the backup folder.")
        return try {
            val out = context.contentResolver.openOutputStream(file.uri, "wt")
                ?: return Outcome.Failed("Couldn't write to the backup folder.")
            out.use { manager.writeBackup(it, password) }
            prune(folder)
            Outcome.Saved(file.name ?: name)
        } catch (e: Exception) {
            file.delete() // don't leave a half-written file that looks like a backup
            Outcome.Failed("Backup failed: ${e.message ?: "unknown error"}")
        }
    }

    /** Keeps the newest [KEEP] automatic backups; manual backups are never touched. */
    private fun prune(folder: DocumentFile) {
        folder.listFiles()
            .filter { it.isFile && it.name?.startsWith(PREFIX) == true && it.name?.endsWith(".ftbackup") == true }
            .sortedByDescending { it.name } // the timestamp in the name sorts chronologically
            .drop(KEEP)
            .forEach { it.delete() }
    }

    companion object {
        const val KEEP = 5
        const val PREFIX = "finance-autobackup-"
        private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
    }
}

/** Daily check run by WorkManager; the runner decides whether a backup is actually due. */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val runner: AutoBackupRunner by inject()

    override suspend fun doWork(): Result {
        // Failures are recorded and shown in the app; tomorrow's check simply tries again.
        runner.run(force = inputData.getBoolean(KEY_FORCE, false))
        return Result.success()
    }

    companion object {
        const val KEY_FORCE = "force"
    }
}

class AutoBackupScheduler(private val context: Context) {
    /**
     * Checks once a day while automatic backups are on. A daily check (rather than a weekly or
     * monthly timer) keeps "monthly" on calendar months and catches up after the phone was off.
     */
    fun apply(frequency: AutoBackupFrequency) {
        val work = WorkManager.getInstance(context)
        if (frequency == AutoBackupFrequency.OFF) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .setInputData(Data.Builder().putBoolean(AutoBackupWorker.KEY_FORCE, false).build())
            .build()
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private companion object {
        const val WORK_NAME = "auto-backup"
    }
}
