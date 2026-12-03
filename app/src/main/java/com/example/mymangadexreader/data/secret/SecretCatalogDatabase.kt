package com.example.mymangadexreader.data.secret

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "secret_tags")
data class SecretTagEntity(
    @PrimaryKey val id: Long,
    val type: String, // "tag" or "artist"
    val name: String,
    val slug: String,
    val count: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface SecretTagDao {
    @Query("SELECT * FROM secret_tags WHERE type = :type ORDER BY count DESC, name ASC")
    fun observeByType(type: String): Flow<List<SecretTagEntity>>

    @Query("SELECT COUNT(*) FROM secret_tags WHERE type = :type")
    fun observeCountByType(type: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM secret_tags WHERE type = :type")
    suspend fun countByType(type: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<SecretTagEntity>)

    @Query("DELETE FROM secret_tags")
    suspend fun clearAll()
}

/**
 * Isolated Room database for Secret Mode tag & artist catalog.
 * Completely separate from MangaDex's AppDatabase and BackupManager.
 */
@Database(entities = [SecretTagEntity::class], version = 1, exportSchema = false)
abstract class SecretCatalogDatabase : RoomDatabase() {
    abstract fun secretTagDao(): SecretTagDao

    companion object {
        @Volatile
        private var INSTANCE: SecretCatalogDatabase? = null

        fun getInstance(context: Context): SecretCatalogDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SecretCatalogDatabase::class.java,
                    "secret_catalog.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
