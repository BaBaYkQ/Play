package ua.play.tv.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.MediaType
import ua.play.tv.domain.WatchProgress

class LibraryRepository(db: AppDatabase) {
    private val dao = db.libraryDao()

    val bookmarks: Flow<List<MediaItem>> = dao.bookmarks().map { list -> list.map { it.toItem() } }

    val history: Flow<List<WatchProgress>> = dao.history().map { list -> list.map { it.toProgress() } }

    /** Те, що почато, але не додивлено (від 2% до 92%). */
    val continueWatching: Flow<List<WatchProgress>> =
        history.map { list -> list.filter { it.fraction in 0.02f..0.92f } }

    val searches: Flow<List<String>> = dao.searches()

    fun isBookmarked(key: String): Flow<Boolean> = dao.isBookmarked(key)

    fun progressFor(key: String): Flow<WatchProgress?> = dao.historyFor(key).map { it?.toProgress() }

    suspend fun progressOnce(key: String): WatchProgress? = dao.historyOnce(key)?.toProgress()

    suspend fun toggleBookmark(item: MediaItem, currentlyBookmarked: Boolean) {
        if (currentlyBookmarked) {
            dao.removeBookmark(item.key)
        } else {
            dao.putBookmark(
                BookmarkEntity(
                    itemKey = item.key,
                    type = item.type.api,
                    tmdbId = item.id,
                    title = item.title,
                    posterPath = item.posterPath,
                    backdropPath = item.backdropPath,
                    rating = item.rating,
                    year = item.year,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun saveProgress(item: MediaItem, season: Int, episode: Int, positionMs: Long, durationMs: Long) {
        dao.putHistory(
            HistoryEntity(
                itemKey = item.key,
                type = item.type.api,
                tmdbId = item.id,
                title = item.title,
                posterPath = item.posterPath,
                backdropPath = item.backdropPath,
                rating = item.rating,
                year = item.year,
                season = season,
                episode = episode,
                positionMs = positionMs,
                durationMs = durationMs,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clearHistory() = dao.clearHistory()
    suspend fun clearBookmarks() = dao.clearBookmarks()
    suspend fun addSearch(text: String) = dao.putSearch(SearchEntity(text.trim(), System.currentTimeMillis()))
    suspend fun clearSearches() = dao.clearSearches()

    private fun BookmarkEntity.toItem() = MediaItem(
        id = tmdbId,
        type = MediaType.from(type),
        title = title,
        posterPath = posterPath,
        backdropPath = backdropPath,
        rating = rating,
        year = year,
    )

    private fun HistoryEntity.toProgress() = WatchProgress(
        item = MediaItem(
            id = tmdbId,
            type = MediaType.from(type),
            title = title,
            posterPath = posterPath,
            backdropPath = backdropPath,
            rating = rating,
            year = year,
        ),
        season = season,
        episode = episode,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = updatedAt,
    )
}
