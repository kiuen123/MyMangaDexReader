package com.example.mymangadexreader.ui.reader

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object PageImageActionsHelper {

    private suspend fun loadBitmap(
        context: Context,
        imageUrl: String,
        imageLoader: ImageLoader = context.imageLoader
    ): Bitmap? = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context)
            .data(imageUrl)
            .allowHardware(false)
            .build()
        val result = imageLoader.execute(request)
        if (result is SuccessResult) {
            (result.drawable as? BitmapDrawable)?.bitmap
        } else {
            null
        }
    }

    suspend fun savePageToGallery(
        context: Context,
        imageUrl: String,
        chapterTitle: String,
        pageNumber: Int,
        imageLoader: ImageLoader = context.imageLoader,
        filePrefix: String = "mangadex",
        picturesSubdir: String = "MyMangaDexReader"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bitmap = loadBitmap(context, imageUrl, imageLoader)
                ?: return@withContext Result.failure(IllegalStateException("Không thể tải ảnh trang"))

            val safeTitle = chapterTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(32)
            val fileName = "${filePrefix}_${safeTitle}_p${pageNumber}_${System.currentTimeMillis()}.png"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$picturesSubdir")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Không thể tạo tệp ảnh"))

            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return@withContext Result.failure(IllegalStateException("Không thể ghi ảnh"))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sharePageImage(
        context: Context,
        imageUrl: String,
        pageNumber: Int,
        imageLoader: ImageLoader = context.imageLoader
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val bitmap = loadBitmap(context, imageUrl, imageLoader)
                ?: return@withContext Result.failure(IllegalStateException("Không thể tải ảnh trang"))

            val shareDir = File(context.cacheDir, "shared_pages").apply {
                if (!exists()) mkdirs()
            }
            val outFile = File(shareDir, "page_${pageNumber}_${System.currentTimeMillis()}.png")
            outFile.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Chia sẻ trang $pageNumber").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
