package ua.play.tv.data.tmdb

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import ua.play.tv.BuildConfig
import ua.play.tv.domain.CastMember
import ua.play.tv.domain.Category
import ua.play.tv.domain.Episode
import ua.play.tv.domain.MediaDetails
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.MediaType
import ua.play.tv.domain.SeasonInfo
import ua.play.tv.domain.SortMode

class TmdbRepository(private val api: TmdbApi) {

    val isConfigured: Boolean get() = ua.play.tv.data.settings.TmdbKey.isSet

    /**
     * Каталог для головної та сторінок «Більше».
     * Без жанру і з сортуванням за популярністю беремо готові списки TMDB, інакше discover.
     */
    suspend fun catalog(category: Category, genre: Int?, sort: SortMode, page: Int): List<MediaItem> = coroutineScope {
        val base = when (category) {
            Category.CARTOONS -> 16
            Category.DRAMAS -> 18
            else -> null
        }
        val native = when (category) {
            Category.NEW -> genre == null
            else -> genre == null && base == null && sort == SortMode.POPULARITY
        }
        if (native) {
            return@coroutineScope when (category) {
                Category.POPULAR -> api.trending("all", page).toItems(null)
                Category.NEW -> {
                    val movies = async { api.nowPlaying(page).toItems(MediaType.MOVIE) }
                    val shows = async { api.onTheAir(page).toItems(MediaType.TV) }
                    (movies.await() + shows.await()).sortedByDescending { it.popularity }
                }
                Category.MOVIES -> api.popularMovies(page).toItems(MediaType.MOVIE)
                Category.SERIES -> api.popularTv(page).toItems(MediaType.TV)
                else -> emptyList()
            }
        }

        val effectiveSort = if (category == Category.NEW) SortMode.NEWEST else sort
        val types = when (category) {
            Category.MOVIES -> listOf(MediaType.MOVIE)
            Category.SERIES -> listOf(MediaType.TV)
            else -> listOf(MediaType.MOVIE, MediaType.TV)
        }
        val merged = types
            .map { type -> async { discover(type, base, genre, effectiveSort, page) } }
            .awaitAll()
            .flatten()
        when (effectiveSort) {
            SortMode.POPULARITY -> merged.sortedByDescending { it.popularity }
            SortMode.RATING -> merged.sortedByDescending { it.rating }
            SortMode.NEWEST -> merged.sortedByDescending { it.date }
        }
    }

    private suspend fun discover(
        type: MediaType,
        base: Int?,
        genre: Int?,
        sort: SortMode,
        page: Int,
    ): List<MediaItem> {
        val ids = mutableListOf<Int>()
        base?.let { ids += it }
        if (genre != null) {
            val mapped = if (type == MediaType.MOVIE) genre else tvGenre(genre) ?: return emptyList()
            ids += mapped
        }
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val sortKey = when (sort) {
            SortMode.POPULARITY -> "popularity.desc"
            SortMode.RATING -> "vote_average.desc"
            SortMode.NEWEST -> if (type == MediaType.MOVIE) "primary_release_date.desc" else "first_air_date.desc"
        }
        return api.discover(
            type = type.api,
            page = page,
            genres = ids.distinct().joinToString(",").ifEmpty { null },
            sortBy = sortKey,
            minVotes = when (sort) {
                SortMode.RATING -> 300
                SortMode.NEWEST -> 5
                else -> null
            },
            movieDateLte = if (sort == SortMode.NEWEST) today else null,
            tvDateLte = if (sort == SortMode.NEWEST) today else null,
        ).toItems(type)
    }

    /** Жанри серіалів у TMDB відрізняються від жанрів фільмів. null означає «такого жанру для серіалів немає». */
    private fun tvGenre(movieGenre: Int): Int? = when (movieGenre) {
        28, 12 -> 10759
        878, 14 -> 10765
        53, 9648 -> 9648
        35, 18, 10751, 16, 80, 99 -> movieGenre
        else -> null
    }

    /** Шукає за кількома варіантами запиту (укр, рос, латиниця) і впорядковує за схожістю назви. */
    suspend fun search(query: String, page: Int = 1): List<MediaItem> = coroutineScope {
        val q = query.trim()
        val variants = SearchText.variants(q)
        val results = variants.map { v ->
            async { runCatching { api.searchMulti(v, page).results }.getOrDefault(emptyList()) }
        }.awaitAll()
        // Якщо впали всі запити (наприклад, немає інтернету), показуємо помилку, а не порожній список.
        if (results.all { it.isEmpty() }) api.searchMulti(q, page)
        val seen = HashSet<String>()
        val scored = ArrayList<Pair<Int, TmdbItem>>()
        results.flatten()
            .filter { it.mediaType == "movie" || it.mediaType == "tv" }
            .forEach { r ->
                if (!seen.add("${r.mediaType}:${r.id}")) return@forEach
                val sc = SearchText.score(q, r.title, r.name, r.originalTitle, r.originalName)
                if (sc > 0) scored += sc to r
            }
        if (scored.isEmpty()) {
            return@coroutineScope results.flatten()
                .filter { it.mediaType == "movie" || it.mediaType == "tv" }
                .distinctBy { "${it.mediaType}:${it.id}" }
                .sortedByDescending { it.popularity }
                .mapNotNull { it.toItem(null) }
        }
        scored
            .sortedWith(compareByDescending<Pair<Int, TmdbItem>> { it.first }.thenByDescending { it.second.popularity })
            .mapNotNull { it.second.toItem(null) }
    }

    suspend fun details(type: MediaType, id: Int): MediaDetails {
        val d = if (type == MediaType.MOVIE) api.movieDetails(id) else api.tvDetails(id)
        val title = d.title ?: d.name ?: ""
        val date = d.releaseDate ?: d.firstAirDate ?: ""
        val item = MediaItem(
            id = d.id,
            type = type,
            title = title,
            overview = d.overview.orEmpty(),
            posterPath = d.posterPath,
            backdropPath = d.backdropPath,
            rating = d.voteAverage,
            year = date.take(4),
            date = date,
            popularity = d.popularity,
            genreIds = d.genres.map { it.id },
        )
        val director = if (type == MediaType.MOVIE) {
            d.credits?.crew?.firstOrNull { it.job == "Director" }?.name
        } else {
            d.createdBy.firstOrNull()?.name
        }
        return MediaDetails(
            item = item,
            originalTitle = (d.originalTitle ?: d.originalName)?.takeIf { it != title },
            tagline = d.tagline?.takeIf { it.isNotBlank() },
            runtimeMin = d.runtime?.takeIf { it > 0 } ?: d.episodeRunTime.firstOrNull(),
            genres = d.genres.map { it.name },
            seasons = d.seasons.map { SeasonInfo(it.seasonNumber, it.name ?: "Сезон ${it.seasonNumber}", it.episodeCount) },
            cast = d.credits?.cast.orEmpty().take(15).map { CastMember(it.name, it.character.orEmpty(), it.profilePath) },
            director = director,
            similar = d.similar?.toItems(type).orEmpty(),
            imdbId = d.imdbId ?: d.externalIds?.imdbId,
        )
    }

    suspend fun episodes(tvId: Int, season: Int): List<Episode> =
        api.season(tvId, season).episodes.map {
            Episode(
                season = season,
                number = it.episodeNumber,
                title = it.name?.takeIf { n -> n.isNotBlank() } ?: "Серія ${it.episodeNumber}",
                overview = it.overview.orEmpty(),
                stillPath = it.stillPath,
                runtimeMin = it.runtime,
            )
        }

    private fun TmdbPage.toItems(forced: MediaType?): List<MediaItem> = results.mapNotNull { it.toItem(forced) }

    private fun TmdbItem.toItem(forced: MediaType?): MediaItem? {
        if (mediaType == "person") return null
        if (posterPath == null && backdropPath == null) return null
        val type = forced ?: MediaType.from(mediaType)
        val date = releaseDate ?: firstAirDate ?: ""
        return MediaItem(
            id = id,
            type = type,
            title = title ?: name ?: return null,
            overview = overview.orEmpty(),
            posterPath = posterPath,
            backdropPath = backdropPath,
            rating = voteAverage,
            year = date.take(4),
            date = date,
            popularity = popularity,
            genreIds = genreIds,
        )
    }
}
