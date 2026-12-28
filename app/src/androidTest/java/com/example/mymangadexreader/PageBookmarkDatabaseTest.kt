package com.example.mymangadexreader

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.PageBookmarkEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageBookmarkDatabaseTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migration1To2KeepsReadingHistory() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                """
                INSERT INTO reading_history
                (mangaId, mangaTitle, coverUrl, chapterId, chapterTitle, currentPage, totalPages, lastReadAt)
                VALUES ('m1', 'Truyện 1', 'https://example.com/c.jpg', 'c1', 'Ch. 1', 3, 20, 123456)
                """.trimIndent()
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(TEST_DB, 2, true)
        migrated.query("SELECT mangaId, mangaTitle, chapterId, currentPage, totalPages, lastReadAt FROM reading_history").use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals("m1", cursor.getString(0))
            assertEquals("Truyện 1", cursor.getString(1))
            assertEquals("c1", cursor.getString(2))
            assertEquals(3, cursor.getInt(3))
            assertEquals(20, cursor.getInt(4))
            assertEquals(123456L, cursor.getLong(5))
        }
        migrated.query("SELECT COUNT(*) FROM page_bookmarks").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
    }

    @Test
    fun upsertReplacesTheNoteOfTheSamePage() = runBlocking {
        val db = inMemoryDb()
        try {
            val dao = db.pageBookmarkDao()
            val first = bookmark(chapterId = "c1", pageIndex = 4, note = "cũ", createdAt = 100L)
            val second = bookmark(chapterId = "c1", pageIndex = 4, note = "mới", createdAt = 200L)

            dao.upsert(first)
            dao.upsert(second)

            val all = dao.getAll()
            assertEquals(1, all.size)
            assertEquals("mới", all.first().note)
            assertEquals(200L, all.first().createdAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun insertMissingKeepsTheExistingNote() = runBlocking {
        val db = inMemoryDb()
        try {
            val dao = db.pageBookmarkDao()
            val existing = bookmark(chapterId = "c1", pageIndex = 2, note = "giữ nguyên", createdAt = 100L)
            val incomingSame = bookmark(chapterId = "c1", pageIndex = 2, note = "ghi chú khác", createdAt = 300L)
            val incomingNew = bookmark(chapterId = "c2", pageIndex = 0, note = "mới", createdAt = 400L)

            dao.upsert(existing)
            dao.insertMissing(listOf(incomingSame, incomingNew))

            val byKey = dao.getAll().associateBy { it.chapterId to it.pageIndex }
            assertEquals(2, byKey.size)
            assertEquals("giữ nguyên", byKey["c1" to 2]?.note)
            assertEquals("mới", byKey["c2" to 0]?.note)
        } finally {
            db.close()
        }
    }

    private fun inMemoryDb(): AppDatabase = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        AppDatabase::class.java
    ).build()

    private fun bookmark(
        chapterId: String,
        pageIndex: Int,
        note: String,
        createdAt: Long
    ) = PageBookmarkEntity(
        chapterId = chapterId,
        pageIndex = pageIndex,
        mangaId = "m1",
        mangaTitle = "Truyện 1",
        chapterTitle = "Ch. 1",
        coverUrl = null,
        note = note,
        createdAt = createdAt
    )

    companion object {
        private const val TEST_DB = "page-bookmark-migration-test.db"
    }
}
