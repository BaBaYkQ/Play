package ua.play.tv.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM bookmarks ORDER BY addedAt DESC")
    fun bookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE itemKey = :key)")
    fun isBookmarked(key: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putBookmark(entity: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE itemKey = :key")
    suspend fun removeBookmark(key: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clearBookmarks()

    @Query("SELECT * FROM history ORDER BY updatedAt DESC")
    fun history(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE itemKey = :key")
    fun historyFor(key: String): Flow<HistoryEntity?>

    @Query("SELECT * FROM history WHERE itemKey = :key")
    suspend fun historyOnce(key: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putHistory(entity: HistoryEntity)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query("SELECT text FROM search_history ORDER BY ts DESC LIMIT 12")
    fun searches(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSearch(entity: SearchEntity)

    @Query("DELETE FROM search_history")
    suspend fun clearSearches()
}

@Database(
    entities = [BookmarkEntity::class, HistoryEntity::class, SearchEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
}
