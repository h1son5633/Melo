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

@Entity(tableName = "saved_playlists")
data class SavedPlaylistEntity(
    @PrimaryKey val key: String,
    val sourceId: String,
    val remoteId: String,
    val name: String,
    val coverUrl: String?,
    val trackCount: Int,
    val creator: String,
    val description: String,
    val savedAtEpochMs: Long,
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

    @Query("SELECT * FROM saved_playlists ORDER BY savedAtEpochMs DESC")
    fun observeSavedPlaylists(): Flow<List<SavedPlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedPlaylist(entity: SavedPlaylistEntity)

    @Query("DELETE FROM saved_playlists WHERE key = :key")
    suspend fun removeSavedPlaylist(key: String)
}

@Database(entities = [HistoryEntity::class, FavoriteEntity::class, SavedPlaylistEntity::class], version = 3, exportSchema = false)
abstract class MeloDatabase : RoomDatabase() {
    abstract fun dao(): MeloDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS saved_playlists (" +
                        "key TEXT NOT NULL PRIMARY KEY, sourceId TEXT NOT NULL, " +
                        "remoteId TEXT NOT NULL, name TEXT NOT NULL, coverUrl TEXT, " +
                        "trackCount INTEGER NOT NULL, creator TEXT NOT NULL, " +
                        "description TEXT NOT NULL, savedAtEpochMs INTEGER NOT NULL)",
                )
            }
        }
    }
}
