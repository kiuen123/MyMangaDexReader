package com.example.mymangadexreader

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.CachedChaptersEntity
import com.example.mymangadexreader.data.local.CachedMangaEntity
import com.example.mymangadexreader.data.local.DownloadedChapterEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineCacheDaoTest {

    @Test
    fun deleteBeforeRemovesOnlyOldEntriesOfUndownloadedManga() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java
        ).build()
        try {
            val cacheDao = db.offlineCacheDao()
            val downloadDao = db.downloadedChapterDao()
            val cutoff = 1_000_000L

            downloadDao.upsert(
                DownloadedChapterEntity(
                    chapterId = "dl-ch-1",
                    mangaId = "m-downloaded",
                    mangaTitle = "Truyện đã tải",
                    chapterTitle = "Ch. 1",
                    pageCount = 10,
                    totalBytes = 1_024L,
                    downloadedAt = cutoff
                )
            )

            cacheDao.upsertManga(CachedMangaEntity("m-old", "{}", cachedAt = cutoff - 1L))
            cacheDao.upsertManga(CachedMangaEntity("m-new", "{}", cachedAt = cutoff))
            cacheDao.upsertManga(CachedMangaEntity("m-downloaded", "{}", cachedAt = cutoff - 1L))

            cacheDao.upsertChapters(
                CachedChaptersEntity("m-old:vi", "m-old", "vi", "[]", cachedAt = cutoff - 1L)
            )
            cacheDao.upsertChapters(
                CachedChaptersEntity("m-new:vi", "m-new", "vi", "[]", cachedAt = cutoff)
            )
            cacheDao.upsertChapters(
                CachedChaptersEntity("m-downloaded:vi", "m-downloaded", "vi", "[]", cachedAt = cutoff - 1L)
            )

            cacheDao.deleteMangaBefore(cutoff)
            cacheDao.deleteChaptersBefore(cutoff)

            assertNull(cacheDao.getManga("m-old"))
            assertNotNull(cacheDao.getManga("m-new"))
            assertNotNull(cacheDao.getManga("m-downloaded"))

            assertNull(cacheDao.getChapters("m-old:vi"))
            assertNotNull(cacheDao.getChapters("m-new:vi"))
            assertNotNull(cacheDao.getChapters("m-downloaded:vi"))
        } finally {
            db.close()
        }
    }
}
