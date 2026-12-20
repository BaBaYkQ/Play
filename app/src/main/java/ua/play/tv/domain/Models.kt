package ua.play.tv.domain

enum class MediaType(val api: String) {
    MOVIE("movie"),
    TV("tv");

    companion object {
        fun from(value: String?): MediaType = if (value == "tv") TV else MOVIE
    }
}

data class MediaItem(
    val id: Int,
    val type: MediaType,
    val title: String,
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val rating: Double = 0.0,
    val year: String = "",
    val date: String = "",
    val popularity: Double = 0.0,
    val genreIds: List<Int> = emptyList(),
) {
    val key: String get() = "${type.api}:$id"

    /** Рядок під постером: «2026 · Драма» */
    val meta: String
        get() {
            val genre = genreIds.firstNotNullOfOrNull { Genres.name(it) }
            return listOfNotNull(year.ifBlank { null }, genre).joinToString(" · ")
        }
}

data class CastMember(val name: String, val role: String, val photoPath: String?)

data class SeasonInfo(val number: Int, val name: String, val episodeCount: Int)

data class Episode(
    val season: Int,
    val number: Int,
    val title: String,
    val overview: String,
    val stillPath: String?,
    val runtimeMin: Int?,
)

data class MediaDetails(
    val item: MediaItem,
    val originalTitle: String?,
    val tagline: String?,
    val runtimeMin: Int?,
    val genres: List<String>,
    val seasons: List<SeasonInfo>,
    val cast: List<CastMember>,
    val director: String?,
    val similar: List<MediaItem>,
    val imdbId: String?,
)

data class WatchProgress(
    val item: MediaItem,
    val season: Int,
    val episode: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

enum class Category(val route: String, val title: String) {
    POPULAR("popular", "Популярне"),
    NEW("new", "Нові надходження"),
    MOVIES("movies", "Фільми"),
    SERIES("series", "Серіали"),
    CARTOONS("cartoons", "Мультфільми"),
    DRAMAS("dramas", "Драми");

    companion object {
        fun fromRoute(route: String?): Category = entries.firstOrNull { it.route == route } ?: POPULAR
    }
}

enum class SortMode(val title: String) {
    POPULARITY("За популярністю"),
    RATING("За рейтингом"),
    NEWEST("Спочатку нові"),
}

object Genres {
    /** Жанри для смуги фільтрів (id жанрів TMDB для фільмів). */
    val filter: List<Pair<Int, String>> = listOf(
        28 to "Бойовик",
        35 to "Комедія",
        18 to "Драма",
        878 to "Фантастика",
        53 to "Трилер",
        27 to "Жахи",
        10751 to "Сімейні",
        36 to "Історичні",
    )

    private val names = mapOf(
        28 to "Бойовик", 12 to "Пригоди", 16 to "Мультфільм", 35 to "Комедія", 80 to "Кримінал",
        99 to "Документальний", 18 to "Драма", 10751 to "Сімейний", 14 to "Фентезі", 36 to "Історичний",
        27 to "Жахи", 10402 to "Музика", 9648 to "Детектив", 10749 to "Мелодрама", 878 to "Фантастика",
        10770 to "ТВ-фільм", 53 to "Трилер", 10752 to "Військовий", 37 to "Вестерн",
        10759 to "Бойовик і пригоди", 10762 to "Дитячий", 10763 to "Новини", 10764 to "Реаліті",
        10765 to "Фантастика", 10766 to "Мильна опера", 10767 to "Ток-шоу", 10768 to "Війна і політика",
    )

    fun name(id: Int): String? = names[id]
}

object Images {
    private const val BASE = "https://image.tmdb.org/t/p/"
    fun poster(path: String?): String? = path?.let { "${BASE}w342$it" }
    fun backdrop(path: String?): String? = path?.let { "${BASE}w780$it" }
    fun still(path: String?): String? = path?.let { "${BASE}w300$it" }
    fun profile(path: String?): String? = path?.let { "${BASE}w185$it" }
}
