package app.draupnir

import app.draupnir.backup.BackupAccount
import app.draupnir.backup.BackupBudget
import app.draupnir.backup.BackupCategory
import app.draupnir.backup.BackupCodec
import app.draupnir.backup.BackupCrypto
import app.draupnir.backup.BackupFile
import app.draupnir.backup.BackupSettings
import app.draupnir.backup.BackupSubscription
import app.draupnir.backup.BackupTransaction
import app.draupnir.backup.NotABackupException
import app.draupnir.backup.UnsupportedBackupException
import app.draupnir.backup.WrongPasswordException
import app.draupnir.backup.toBackup
import app.draupnir.backup.toSnapshot
import app.draupnir.domain.AccountType
import app.draupnir.domain.CategoryKind
import app.draupnir.domain.SubscriptionInterval
import app.draupnir.domain.TransactionType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class BackupTest {

    // Few iterations keep the tests fast; real backups use DEFAULT_ITERATIONS.
    private val fast = 1_000
    private val password = "correct horse".toCharArray()

    private val sample = BackupFile(
        createdAt = 1_765_000_000_000,
        appVersion = "0.1.0",
        settings = BackupSettings("EUR", "DARK", budgetWarning = 70),
        accounts = listOf(
            BackupAccount(1, "Main", AccountType.CHECKING, "EUR", 125_050),
            BackupAccount(2, "Savings", AccountType.SAVINGS, "EUR", 0),
        ),
        categories = listOf(
            BackupCategory(7, null, "Beverages", CategoryKind.EXPENSE, "🥤", 0xFF42A5F5, subscription = false),
            BackupCategory(8, null, "Streaming", CategoryKind.EXPENSE, "🎬", 0xFF5C6BC0, subscription = true),
        ),
        transactions = listOf(
            BackupTransaction(3, TransactionType.EXPENSE, 249, 20_000, 1, null, 7, "Monster"),
            BackupTransaction(4, TransactionType.EXPENSE, 1_299, 20_010, 1, null, 8, "StreamFlix", subscriptionId = 5),
        ),
        budgets = listOf(BackupBudget(2, 7, 3_000)),
        subscriptions = listOf(
            BackupSubscription(5, "StreamFlix", 1_299, SubscriptionInterval.QUARTERLY, 1, 8, "family plan", 20_010, 20_102),
            BackupSubscription(
                6, "Savings plan", 30_000, SubscriptionInterval.MONTHLY, 1, null, "", 20_000, 20_030,
                type = TransactionType.TRANSFER, toAccountId = 2,
            ),
        ),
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
        assertEquals("Monster", snapshot.transactions.first().payee)
        assertEquals(sample, snapshot.toBackup(sample.settings, sample.appVersion, sample.createdAt))
    }

    @Test fun `backups from older versions still load`() {
        // Exactly what an older version wrote: no subscription or budget warning fields anywhere.
        val json = """{"contentVersion":1,"createdAt":1,"appVersion":"1.0.0","settings":{"currencyCode":"EUR"},
            "accounts":[{"id":1,"name":"Main","type":"CHECKING","currencyCode":"EUR","openingBalance":0}],
            "categories":[{"id":7,"name":"Beverages","kind":"EXPENSE","emoji":"🥤","color":1},
                          {"id":9,"name":"Subscriptions","kind":"EXPENSE","emoji":"🔁","color":2},
                          {"id":10,"name":"Salary","kind":"INCOME","emoji":"💼","color":3}],
            "transactions":[{"id":3,"type":"EXPENSE","amount":999,"epochDay":20000,"accountId":1,"categoryId":9,"name":"Music+"}],
            "budgets":[]}"""
        val gzipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(json.toByteArray()) } }.toByteArray()
        val file = BackupCodec.decode(gzipped)
        assertEquals(85, file.settings.budgetWarning)
        val snapshot = file.toSnapshot()
        assertEquals(listOf(false, true, true), snapshot.categories.map { it.subscription })
        assertEquals(null, snapshot.transactions.single().subscriptionId)
        assertEquals(0, snapshot.subscriptions.size)
    }

    @Test fun `backups from a newer app version are refused clearly`() {
        val newer = sample.copy(contentVersion = BackupFile.CONTENT_VERSION + 1)
        assertThrows(UnsupportedBackupException::class.java) { BackupCodec.decode(BackupCodec.encode(newer)) }
    }
}
