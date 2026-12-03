package com.example.mymangadexreader.data

import android.content.Context
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.MangaReaderSettingsEntity

object MangaReaderSettingsManager {
    private var db: AppDatabase? = null

    fun init(context: Context) {
        if (db == null) {
            db = AppDatabase.getInstance(context)
        }
    }

    suspend fun getForManga(mangaId: String): MangaReaderSettingsEntity? =
        db?.mangaReaderSettingsDao()?.getForManga(mangaId)

    suspend fun saveForManga(entity: MangaReaderSettingsEntity) {
        db?.mangaReaderSettingsDao()?.upsert(entity)
    }

    suspend fun clearForManga(mangaId: String) {
        db?.mangaReaderSettingsDao()?.deleteForManga(mangaId)
    }
}
