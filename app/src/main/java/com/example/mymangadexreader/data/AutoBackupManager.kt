package com.example.mymangadexreader.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BackupFile(val id: String, val name: String)

interface BackupFolder {
    fun list(): List<BackupFile>
    /** Ném ngoại lệ khi thất bại và không để lại file dở. */
    fun write(name: String, content: String)
    fun delete(file: BackupFile)
}

sealed interface AutoBackupResult {
    data class Success(val at: Long) : AutoBackupResult
    data object FolderUnavailable : AutoBackupResult
    data class Failed(val message: String) : AutoBackupResult
}

private val AUTO_BACKUP_NAME_REGEX = Regex("""^mangadex_auto_\d{8}_\d{6}\.json$""")
private val AUTO_BACKUP_FILE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("'mangadex_auto_'yyyyMMdd_HHmmss'.json'")

internal fun autoBackupFileName(now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    AUTO_BACKUP_FILE_FORMATTER.format(Instant.ofEpochMilli(now).atZone(zone))

internal fun backupsToDelete(files: List<BackupFile>, keep: Int = 5): List<BackupFile> {
    val autoFiles = files
        .filter { AUTO_BACKUP_NAME_REGEX.matches(it.name) }
        .sortedBy { it.name }
    val excess = autoFiles.size - keep.coerceAtLeast(0)
    return if (excess > 0) autoFiles.take(excess) else emptyList()
}

object AutoBackupManager {
    private val backupMutex = Mutex()

    internal suspend fun runBackup(
        folder: BackupFolder,
        content: () -> String,
        now: Long
    ): AutoBackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val json = content()
                folder.write(autoBackupFileName(now), json)
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                return@withContext AutoBackupResult.FolderUnavailable
            } catch (_: FileNotFoundException) {
                return@withContext AutoBackupResult.FolderUnavailable
            } catch (e: Exception) {
                return@withContext AutoBackupResult.Failed(
                    e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
                )
            }

            try {
                backupsToDelete(folder.list()).forEach { oldFile ->
                    try {
                        folder.delete(oldFile)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Lỗi xóa bản cũ không làm sao lưu thất bại.
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Lỗi liệt kê khi dọn dẹp không làm sao lưu thất bại.
            }

            AutoBackupResult.Success(now)
        }
    }
}
