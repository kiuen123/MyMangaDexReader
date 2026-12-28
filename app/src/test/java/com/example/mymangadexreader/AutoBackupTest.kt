package com.example.mymangadexreader

import com.example.mymangadexreader.data.AutoBackupManager
import com.example.mymangadexreader.data.AutoBackupResult
import com.example.mymangadexreader.data.BackupFile
import com.example.mymangadexreader.data.BackupFolder
import com.example.mymangadexreader.data.BackupKind
import com.example.mymangadexreader.data.BackupManager
import com.example.mymangadexreader.data.autoBackupFileName
import com.example.mymangadexreader.data.backupsToDelete
import com.example.mymangadexreader.data.worker.shouldRetryBackup
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

class AutoBackupTest {

    private class FakeFolder(
        initial: List<BackupFile> = emptyList(),
        private val onWrite: ((String, String) -> Unit)? = null,
        private val onDelete: ((BackupFile) -> Unit)? = null
    ) : BackupFolder {
        val files = initial.toMutableList()
        val contents = mutableMapOf<String, String>()
        private var nextId = 1

        override fun list(): List<BackupFile> = files.toList()

        override fun write(name: String, content: String) {
            onWrite?.invoke(name, content)
            val file = BackupFile(id = "fake-${nextId++}", name = name)
            files.add(file)
            contents[name] = content
        }

        override fun delete(file: BackupFile) {
            onDelete?.invoke(file)
            files.removeAll { it.id == file.id }
            contents.remove(file.name)
        }
    }

    @Test
    fun `file name uses local time`() {
        assertEquals(
            "mangadex_auto_20261228_070000.json",
            autoBackupFileName(
                Instant.parse("2026-12-28T00:00:00Z").toEpochMilli(),
                ZoneId.of("Asia/Ho_Chi_Minh")
            )
        )
    }

    @Test
    fun `only the oldest automatic backups are deleted`() {
        val auto1 = BackupFile("1", "mangadex_auto_20261220_080000.json")
        val auto2 = BackupFile("2", "mangadex_auto_20261221_080000.json")
        val auto3 = BackupFile("3", "mangadex_auto_20261222_080000.json")
        val auto4 = BackupFile("4", "mangadex_auto_20261223_080000.json")
        val auto5 = BackupFile("5", "mangadex_auto_20261224_080000.json")
        val auto6 = BackupFile("6", "mangadex_auto_20261225_080000.json")
        val auto7 = BackupFile("7", "mangadex_auto_20261226_080000.json")
        val manual = BackupFile("m", "mangadex_backup.json")
        val note = BackupFile("n", "mangadex_auto_note.txt")
        val dup = BackupFile("d", "mangadex_auto_20261228_070000 (1).json")

        val mixed = listOf(auto5, manual, auto2, note, auto7, auto1, dup, auto4, auto6, auto3)
        assertEquals(listOf(auto1, auto2), backupsToDelete(mixed))
    }

    @Test
    fun `a successful backup keeps five`() = runTest {
        val existing = (1..5).map { day ->
            BackupFile("id-$day", "mangadex_auto_2026120${day}_080000.json")
        }
        val folder = FakeFolder(existing)
        val now = Instant.parse("2026-12-10T01:00:00Z").toEpochMilli()
        val expectedName = autoBackupFileName(now)

        val result = AutoBackupManager.runBackup(folder, { """{"version":2}""" }, now)

        assertEquals(AutoBackupResult.Success(now), result)
        assertEquals(5, folder.files.size)
        assertTrue(folder.files.any { it.name == expectedName })
        assertTrue(folder.files.none { it.name == existing.first().name })
    }

    @Test
    fun `just written backup is kept even when existing backups have future dates`() = runTest {
        val futureExisting = (1..5).map { day ->
            BackupFile("future-$day", "mangadex_auto_2099010${day}_080000.json")
        }
        val folder = FakeFolder(futureExisting)
        val now = Instant.parse("2026-12-28T00:00:00Z").toEpochMilli()
        val expectedName = autoBackupFileName(now)

        val result = AutoBackupManager.runBackup(folder, { """{"version":2}""" }, now)

        assertEquals(AutoBackupResult.Success(now), result)
        assertEquals(5, folder.files.size)
        assertTrue(folder.files.any { it.name == expectedName })
        assertTrue(folder.files.none { it.name == futureExisting.first().name })
    }

    @Test
    fun `a failed write deletes nothing`() = runTest {
        val existing = (1..6).map { day ->
            BackupFile("id-$day", "mangadex_auto_2026120${day}_080000.json")
        }
        val folder = FakeFolder(
            initial = existing,
            onWrite = { _, _ -> throw IOException("hết chỗ") }
        )

        val result = AutoBackupManager.runBackup(folder, { "{}" }, 1_000L)

        assertEquals(AutoBackupResult.Failed("hết chỗ"), result)
        assertEquals(existing, folder.files)
    }

    @Test
    fun `a lost folder is reported`() = runTest {
        val folder = FakeFolder(
            onWrite = { _, _ -> throw SecurityException("permission lost") }
        )

        val result = AutoBackupManager.runBackup(folder, { "{}" }, 1_000L)

        assertEquals(AutoBackupResult.FolderUnavailable, result)
    }

    @Test
    fun `a failed cleanup still counts as success`() = runTest {
        val existing = (1..5).map { day ->
            BackupFile("id-$day", "mangadex_auto_2026120${day}_080000.json")
        }
        val folder = FakeFolder(
            initial = existing,
            onDelete = { throw IOException("cannot delete") }
        )
        val now = Instant.parse("2026-12-10T01:00:00Z").toEpochMilli()

        val result = AutoBackupManager.runBackup(folder, { "{}" }, now)

        assertEquals(AutoBackupResult.Success(now), result)
    }

    @Test
    fun `two runs do not overlap`() = runTest {
        val activeWrites = AtomicInteger(0)
        val maxConcurrentWrites = AtomicInteger(0)
        val folder = FakeFolder(
            onWrite = { _, _ ->
                val active = activeWrites.incrementAndGet()
                maxConcurrentWrites.accumulateAndGet(active, ::maxOf)
                Thread.sleep(100)
                activeWrites.decrementAndGet()
            }
        )
        val t1 = Instant.parse("2026-12-10T01:00:00Z").toEpochMilli()
        val t2 = Instant.parse("2026-12-10T01:00:05Z").toEpochMilli()

        val results = listOf(
            async { AutoBackupManager.runBackup(folder, { "{}" }, t1) },
            async {
                delay(10)
                AutoBackupManager.runBackup(folder, { "{}" }, t2)
            }
        ).awaitAll()

        assertEquals(listOf(AutoBackupResult.Success(t1), AutoBackupResult.Success(t2)), results)
        assertEquals(1, maxConcurrentWrites.get())
    }

    @Test
    fun `export json excludes autoBackup settings`() {
        val json = BackupManager.exportToJson()
        assertFalse(json.contains("autoBackup"))
    }

    @Test
    fun `only temporary failures retry up to twice`() {
        val failed = AutoBackupResult.Failed("lỗi tạm thời")
        assertTrue(shouldRetryBackup(failed, attempt = 0))
        assertTrue(shouldRetryBackup(failed, attempt = 1))
        assertFalse(shouldRetryBackup(failed, attempt = 2))
        assertFalse(shouldRetryBackup(failed, attempt = 3))

        listOf(0, 1, 2, 5).forEach { attempt ->
            assertFalse(shouldRetryBackup(AutoBackupResult.FolderUnavailable, attempt))
            assertFalse(shouldRetryBackup(AutoBackupResult.Success(1_000L), attempt))
        }
    }

    @Test
    fun `backupsToDelete isolates MAIN and VAULT files`() {
        val mainFiles = (1..6).map { day ->
            BackupFile("m-$day", "mangadex_auto_2026120${day}_080000.json")
        }
        val vaultFiles = (1..6).map { day ->
            BackupFile("v-$day", "mangadex_vault_2026120${day}_080000.bin")
        }
        val mixed = mainFiles + vaultFiles + BackupFile("other", "mangadex_backup.json")

        assertEquals(listOf(mainFiles.first()), backupsToDelete(mixed, kind = BackupKind.MAIN))
        assertEquals(listOf(vaultFiles.first()), backupsToDelete(mixed, kind = BackupKind.VAULT))
        assertEquals(
            "mangadex_vault_20261228_070000.bin",
            autoBackupFileName(
                Instant.parse("2026-12-28T00:00:00Z").toEpochMilli(),
                ZoneId.of("Asia/Ho_Chi_Minh"),
                kind = BackupKind.VAULT
            )
        )
    }
}
