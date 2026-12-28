package com.example.mymangadexreader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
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

internal fun backupsToDelete(
    files: List<BackupFile>,
    keep: Int = 5,
    protectedName: String? = null
): List<BackupFile> {
    val autoFiles = files
        .filter { AUTO_BACKUP_NAME_REGEX.matches(it.name) }
        .sortedBy { it.name }
    val excess = autoFiles.size - keep.coerceAtLeast(0)
    if (excess <= 0) return emptyList()
    val candidates = if (protectedName != null) {
        autoFiles.filterNot { it.name == protectedName }
    } else {
        autoFiles
    }
    return candidates.take(excess)
}

object AutoBackupManager {
    internal const val FOLDER_UNAVAILABLE_MESSAGE = "Không truy cập được thư mục, hãy chọn lại"
    private const val RW_URI_FLAGS =
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    private val backupMutex = Mutex()

    fun hasFolderAccess(context: Context): Boolean {
        val savedUri = AppPreferences.autoBackupFolderUri ?: return false
        val targetUri = Uri.parse(savedUri)
        return context.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == targetUri && permission.isReadPermission && permission.isWritePermission
        }
    }

    fun selectFolder(context: Context, treeUri: Uri) {
        val resolver = context.contentResolver
        val oldUri = AppPreferences.autoBackupFolderUri
        resolver.takePersistableUriPermission(treeUri, RW_URI_FLAGS)
        AppPreferences.autoBackupFolderUri = treeUri.toString()
        AppPreferences.lastAutoBackupError = null
        if (!oldUri.isNullOrBlank() && oldUri != treeUri.toString()) {
            runCatching {
                resolver.releasePersistableUriPermission(Uri.parse(oldUri), RW_URI_FLAGS)
            }
        }
    }

    suspend fun backUpNow(context: Context): AutoBackupResult {
        val appContext = context.applicationContext
        AppPreferences.init(appContext)
        ReadingHistoryManager.init(appContext)
        SearchFilterManager.init(appContext)

        if (!hasFolderAccess(appContext)) {
            AppPreferences.lastAutoBackupError = FOLDER_UNAVAILABLE_MESSAGE
            return AutoBackupResult.FolderUnavailable
        }

        val savedUri = AppPreferences.autoBackupFolderUri ?: run {
            AppPreferences.lastAutoBackupError = FOLDER_UNAVAILABLE_MESSAGE
            return AutoBackupResult.FolderUnavailable
        }
        val folder = SafBackupFolder(appContext.contentResolver, Uri.parse(savedUri))
        val result = runBackup(
            folder = folder,
            content = { BackupManager.exportToJson(appContext) },
            now = System.currentTimeMillis()
        )
        when (result) {
            is AutoBackupResult.Success -> {
                AppPreferences.lastAutoBackupAt = result.at
                AppPreferences.lastAutoBackupError = null
            }
            AutoBackupResult.FolderUnavailable -> {
                AppPreferences.lastAutoBackupError = FOLDER_UNAVAILABLE_MESSAGE
            }
            is AutoBackupResult.Failed -> {
                AppPreferences.lastAutoBackupError = result.message
            }
        }
        return result
    }

    internal suspend fun runBackup(
        folder: BackupFolder,
        content: () -> String,
        now: Long
    ): AutoBackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            val writtenName = autoBackupFileName(now)
            try {
                val json = content()
                folder.write(writtenName, json)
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
                backupsToDelete(folder.list(), protectedName = writtenName).forEach { oldFile ->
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
