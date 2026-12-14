package app.draupnir.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import app.draupnir.BuildConfig
import app.draupnir.data.LedgerRepository
import app.draupnir.data.prefs.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.LocalDate

/**
 * Creates and restores encrypted backups. Files are read and written through URIs from the
 * system file picker (Storage Access Framework), so the app needs no storage permission.
 */
class BackupManager(
    private val context: Context,
    private val repo: LedgerRepository,
    private val settings: SettingsRepository,
) {
    /** Refuse to load files far bigger than any real backup could be. */
    private val maxFileBytes = 256L * 1024 * 1024

    fun suggestedFileName(date: LocalDate = LocalDate.now()) = "draupnir-backup-$date${AutoBackupRunner.EXTENSION}"

    /** Encrypts all current data and writes it to [out]. Returns the number of bytes written. */
    suspend fun writeBackup(out: OutputStream, password: String): Int {
        val bytes = createEncryptedBackup(password)
        withContext(Dispatchers.IO) { out.write(bytes) }
        return bytes.size
    }

    suspend fun exportTo(uri: Uri, password: String) {
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file for writing.")
            out.use { writeBackup(it, password) }
        }
    }

    /** Writes every transaction as a readable, unencrypted CSV file. Returns how many. */
    suspend fun exportCsvTo(uri: Uri): Int {
        val snapshot = repo.snapshot()
        val text = CsvExport.transactions(snapshot, settings.settings.first().currencyCode)
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file for writing.")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
        return snapshot.transactions.size
    }

    /** Cheap check of the file header, so a wrong file is reported before asking for a password. */
    suspend fun looksLikeBackup(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val head = ByteArray(64)
                var read = 0
                while (read < head.size) {
                    val n = input.read(head, read, head.size - read)
                    if (n < 0) break
                    read += n
                }
                BackupCrypto.looksLikeBackup(head.copyOf(read))
            } ?: false
        }.getOrDefault(false)
    }

    /** Decrypts and parses a backup without changing anything, so it can be previewed. */
    suspend fun readBackup(uri: Uri, password: String): BackupFile {
        val bytes = withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri) ?: error("Couldn't open the file.")
            input.use {
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = it.read(chunk)
                    if (n < 0) break
                    total += n
                    if (total > maxFileBytes) throw NotABackupException()
                    buffer.write(chunk, 0, n)
                }
                buffer.toByteArray()
            }
        }
        return withContext(Dispatchers.Default) {
            val started = System.nanoTime()
            try {
                val plain = BackupCrypto.decrypt(bytes, password.toCharArray())
                BackupCodec.decode(plain)
            } finally {
                if (BuildConfig.DEBUG) Log.d(TAG, "decrypt took ${(System.nanoTime() - started) / 1_000_000} ms")
            }
        }
    }

    /** Replaces every account, category, transaction, budget and the settings with [file]. */
    suspend fun restore(file: BackupFile) {
        repo.replaceAll(file.toSnapshot())
        settings.applyRestored(file.settings.currencyCode, file.settings.themeMode, file.settings.budgetWarning)
    }

    private suspend fun createEncryptedBackup(password: String): ByteArray {
        require(password.length >= BackupCrypto.MIN_PASSWORD_LENGTH) { "Password too short" }
        val snapshot = repo.snapshot()
        val s = settings.settings.first()
        val file = snapshot.toBackup(
            settings = BackupSettings(currencyCode = s.currencyCode, themeMode = s.themeMode.name, budgetWarning = s.budgetWarning),
            appVersion = BuildConfig.VERSION_NAME,
            now = System.currentTimeMillis(),
        )
        return withContext(Dispatchers.Default) {
            val started = System.nanoTime()
            BackupCrypto.encrypt(BackupCodec.encode(file), password.toCharArray()).also {
                if (BuildConfig.DEBUG) Log.d(TAG, "encrypt took ${(System.nanoTime() - started) / 1_000_000} ms")
            }
        }
    }

    private companion object {
        const val TAG = "Backup"
    }
}
