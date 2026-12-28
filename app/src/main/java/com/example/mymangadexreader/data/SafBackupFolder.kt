package com.example.mymangadexreader.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileNotFoundException
import java.io.IOException

class SafBackupFolder(
    private val resolver: ContentResolver,
    private val treeUri: Uri
) : BackupFolder {

    override fun list(): List<BackupFile> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        val cursor = resolver.query(childrenUri, projection, null, null, null)
            ?: throw FileNotFoundException("Không đọc được thư mục sao lưu")

        return cursor.use { c ->
            val idIndex = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val files = mutableListOf<BackupFile>()
            while (c.moveToNext()) {
                if (idIndex < 0 || nameIndex < 0) continue
                val id = c.getString(idIndex)
                val name = c.getString(nameIndex)
                if (!id.isNullOrBlank() && !name.isNullOrBlank()) {
                    files.add(BackupFile(id = id, name = name))
                }
            }
            files
        }
    }

    override fun write(name: String, content: String) {
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri)
        )
        val mimeType = if (name.endsWith(".bin")) "application/octet-stream" else "application/json"
        val docUri = DocumentsContract.createDocument(resolver, parentUri, mimeType, name)
            ?: throw FileNotFoundException("Không thể tạo file sao lưu")

        try {
            val stream = resolver.openOutputStream(docUri, "w")
                ?: throw FileNotFoundException("Không thể mở file sao lưu")
            stream.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, docUri) }
            throw e
        }
    }

    override fun delete(file: BackupFile) {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, file.id)
        if (!DocumentsContract.deleteDocument(resolver, docUri)) {
            throw IOException("Không thể xóa bản sao lưu cũ: ${file.name}")
        }
    }
}
