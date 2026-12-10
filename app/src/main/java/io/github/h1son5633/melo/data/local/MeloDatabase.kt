package io.github.h1son5633.melo.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val stableId: String,
    val sourceId: String,
    val remoteId: String,
    val title: String,
    val artists: String,
    val album: String,
    val artworkUrl: String?,
    val durationMs: Long,
    val opaqueJson: String,
    val playedAtEpochMs: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val stableId: String,
    val sourceId: String,
    val remoteId: String,
    val title: String,
    val artists: String,
    val album: String,
    val artworkUrl: String?,
    val durationMs: Long,
    val opaqueJson: String,
    val addedAtEpochMs: Long,
)

@Dao
interface MeloDao {
    @Query("SELECT * FROM history ORDER BY playedAtEpochMs DESC LIMIT 100")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM favorites ORDER BY addedAtEpochMs DESC")
    fun observeFavorites(): Flow<List<FavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entity: HistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE stableId = :stableId")
    suspend fun removeFavorite(stableId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE stableId = :stableId)")
    suspend fun isFavorite(stableId: String): Boolean

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query("DELETE FROM favorites")
    suspend fun clearFavorites()
}

@Database(entities = [HistoryEntity::class, FavoriteEntity::class], version = 2, exportSchema = false)
abstract class MeloDatabase : RoomDatabase() {
    abstract fun dao(): MeloDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }
    }
}
