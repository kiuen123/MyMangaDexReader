package com.example.mymangadexreader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretBackupManager
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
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

internal enum class BackupKind(val prefix: String, val extension: String) {
    MAIN("mangadex_auto", "json"),
    VAULT("mangadex_vault", "bin")
}

private val AUTO_BACKUP_TIMESTAMP_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

private fun backupNameRegex(kind: BackupKind): Regex =
    Regex("""^${Regex.escape(kind.prefix)}_\d{8}_\d{6}\.${Regex.escape(kind.extension)}$""")

internal fun autoBackupFileName(
    now: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    kind: BackupKind = BackupKind.MAIN
): String = "${kind.prefix}_${AUTO_BACKUP_TIMESTAMP_FORMATTER.format(Instant.ofEpochMilli(now).atZone(zone))}.${kind.extension}"

internal fun backupsToDelete(
    files: List<BackupFile>,
    keep: Int = 5,
    protectedName: String? = null,
    kind: BackupKind = BackupKind.MAIN
): List<BackupFile> {
    val regex = backupNameRegex(kind)
    val autoFiles = files
        .filter { regex.matches(it.name) }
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
                if (SecretAuthManager.getSharedPrefs() == null) {
                    SecretAuthManager.init(appContext)
                    SecretReadingHistoryManager.init()
                    SecretBookmarkManager.init()
                    SecretFavoritesManager.init()
                }
                if (SecretBackupManager.isEnabled) {
                    val vaultResult = runBackup(
                        folder = folder,
                        content = {
                            SecretBackupManager.encryptedExport()
                                ?: throw IllegalStateException("Chưa bật sao lưu mã hóa")
                        },
                        now = result.at,
                        kind = BackupKind.VAULT
                    )
                    if (vaultResult !is AutoBackupResult.Success) {
                        val vaultError = "Không ghi được bản sao lưu mã hóa"
                        AppPreferences.lastAutoBackupError = vaultError
                        return AutoBackupResult.Failed(vaultError)
                    }
                }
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
        now: Long,
        kind: BackupKind = BackupKind.MAIN
    ): AutoBackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            val writtenName = autoBackupFileName(now, kind = kind)
            try {
                val data = content()
                folder.write(writtenName, data)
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
                backupsToDelete(folder.list(), protectedName = writtenName, kind = kind).forEach { oldFile ->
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
