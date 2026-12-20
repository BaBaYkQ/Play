package ua.play.tv.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val itemKey: String,
    val type: String,
    val tmdbId: Int,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val rating: Double,
    val year: String,
    val addedAt: Long,
)

/** Один рядок на тайтл: остання серія і позиція. */
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val itemKey: String,
    val type: String,
    val tmdbId: Int,
    val title: String,
    val posterPath: String?,
    val backdropPath: String?,
    val rating: Double,
    val year: String,
    val season: Int,
    val episode: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Entity(tableName = "search_history")
data class SearchEntity(
    @PrimaryKey val text: String,
    val ts: Long,
)
