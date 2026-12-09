package app.financetracker

import app.financetracker.backup.BackupAccount
import app.financetracker.backup.BackupBudget
import app.financetracker.backup.BackupCategory
import app.financetracker.backup.BackupCodec
import app.financetracker.backup.BackupCrypto
import app.financetracker.backup.BackupFile
import app.financetracker.backup.BackupSettings
import app.financetracker.backup.BackupTransaction
import app.financetracker.backup.NotABackupException
import app.financetracker.backup.UnsupportedBackupException
import app.financetracker.backup.WrongPasswordException
import app.financetracker.backup.toBackup
import app.financetracker.backup.toSnapshot
import app.financetracker.domain.AccountType
import app.financetracker.domain.CategoryKind
import app.financetracker.domain.TransactionType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {

    // Few iterations keep the tests fast; real backups use DEFAULT_ITERATIONS.
    private val fast = 1_000
    private val password = "correct horse".toCharArray()

    private val sample = BackupFile(
        createdAt = 1_765_000_000_000,
        appVersion = "0.1.0",
        settings = BackupSettings("EUR", "DARK"),
        accounts = listOf(BackupAccount(1, "Main", AccountType.CHECKING, "EUR", 125_050)),
        categories = listOf(BackupCategory(7, null, "Beverages", CategoryKind.EXPENSE, "🥤", 0xFF42A5F5)),
        transactions = listOf(
            BackupTransaction(3, TransactionType.EXPENSE, 249, 20_000, 1, null, 7, "Monster"),
        ),
        budgets = listOf(BackupBudget(2, 7, 3_000)),
    )

    @Test fun `encrypt then decrypt returns the original bytes`() {
        val plain = "hello backup".toByteArray()
        val file = BackupCrypto.encrypt(plain, password, fast)
        assertArrayEquals(plain, BackupCrypto.decrypt(file, password))
    }

    @Test fun `wrong password is rejected, not turned into garbage`() {
        val file = BackupCrypto.encrypt("secret".toByteArray(), password, fast)
        assertThrows(WrongPasswordException::class.java) {
            BackupCrypto.decrypt(file, "wrong password".toCharArray())
        }
    }

    @Test fun `changing any byte is detected`() {
        val file = BackupCrypto.encrypt("secret".toByteArray(), password, fast)
        // A byte in the salt (header) and a byte in the ciphertext.
        for (i in listOf(12, file.size - 5)) {
            val tampered = file.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertThrows(WrongPasswordException::class.java) { BackupCrypto.decrypt(tampered, password) }
        }
    }

    @Test fun `same data and password still give different files`() {
        val a = BackupCrypto.encrypt("same".toByteArray(), password, fast)
        val b = BackupCrypto.encrypt("same".toByteArray(), password, fast)
        assertFalse(a.contentEquals(b)) // fresh salt and nonce every time
    }

    @Test fun `plaintext is not visible in the file`() {
        val file = BackupCrypto.encrypt(BackupCodec.encode(sample), password, fast)
        assertFalse(String(file, Charsets.ISO_8859_1).contains("Monster"))
    }

    @Test fun `files that are not backups are recognised`() {
        assertThrows(NotABackupException::class.java) {
            BackupCrypto.decrypt("just some text file, nothing to see here".toByteArray(), password)
        }
    }

    @Test fun `backup content survives a full round trip`() {
        val file = BackupCrypto.encrypt(BackupCodec.encode(sample), password, fast)
        val restored = BackupCodec.decode(BackupCrypto.decrypt(file, password))
        assertEquals(sample, restored)
    }

    @Test fun `entity mapping round trips`() {
        val snapshot = sample.toSnapshot()
        assertEquals("Monster", snapshot.transactions.single().payee)
        assertEquals(sample, snapshot.toBackup(sample.settings, sample.appVersion, sample.createdAt))
    }

    @Test fun `backups from a newer app version are refused clearly`() {
        val newer = sample.copy(contentVersion = BackupFile.CONTENT_VERSION + 1)
        assertThrows(UnsupportedBackupException::class.java) { BackupCodec.decode(BackupCodec.encode(newer)) }
    }
}
