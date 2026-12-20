package ua.play.tv.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.play.tv.AppContainer
import ua.play.tv.data.settings.AppSettings
import ua.play.tv.data.source.ResolveRequest
import ua.play.tv.data.source.SourceRegistry
import ua.play.tv.data.source.StreamOption
import ua.play.tv.domain.Episode
import ua.play.tv.domain.MediaDetails
import ua.play.tv.domain.MediaType
import ua.play.tv.domain.SeasonInfo
import ua.play.tv.ui.errorText

data class PlayerUiState(
    val loading: Boolean = true,
    val title: String = "",
    val episodeLabel: String = "",
    val options: List<StreamOption> = emptyList(),
    val selected: Int = 0,
    val seasons: List<SeasonInfo> = emptyList(),
    val season: Int = 1,
    val episode: Int = 1,
    val episodes: List<Episode> = emptyList(),
    val hasNext: Boolean = false,
    val resumeMs: Long = 0L,
    /** Збільшується щоразу, коли треба заново завантажити відео в плеєр. */
    val mediaToken: Int = 0,
    val error: String? = null,
    val noSources: Boolean = false,
)

class PlayerViewModel(
    private val c: AppContainer,
    private val type: MediaType,
    private val id: Int,
    private val startSeason: Int?,
    private val startEpisode: Int?,
    private val preferredVoice: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state = _state.asStateFlow()

    private var details: MediaDetails? = null

    init {
        start()
    }

    fun start() {
        viewModelScope.launch {
            _state.value = PlayerUiState()
            try {
                val d = c.tmdb.details(type, id)
                details = d
                val settings = c.settings.flow.first()
                val saved = c.library.progressOnce(d.item.key)

                var season = startSeason ?: saved?.season ?: 1
                var episode = startEpisode ?: saved?.episode ?: 1
                var resume = 0L
                val canResume = settings.resume && saved != null && saved.fraction < 0.95f
                if (canResume && saved != null && saved.season == season && saved.episode == episode) {
                    resume = saved.positionMs
                }

                val seasons = if (type == MediaType.TV) {
                    d.seasons.filter { it.number > 0 }.ifEmpty { listOf(SeasonInfo(1, "Сезон 1", 0)) }
                } else {
                    emptyList()
                }
                if (type == MediaType.TV && seasons.none { it.number == season }) {
                    season = seasons.first().number
                    episode = 1
                    resume = 0L
                }
                val episodes = if (type == MediaType.TV) c.tmdb.episodes(id, season) else emptyList()
                _state.update {
                    it.copy(
                        title = d.item.title,
                        seasons = seasons,
                        season = season,
                        episode = episode,
                        episodes = episodes,
                    )
                }
                resolve(resume)
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = errorText(e)) }
            }
        }
    }

    private suspend fun resolve(resumeMs: Long) {
        val d = details ?: return
        val s = _state.value
        val request = ResolveRequest(
            type = type,
            tmdbId = id,
            title = d.item.title,
            originalTitle = d.originalTitle,
            year = d.item.year,
            imdbId = d.imdbId,
            season = if (type == MediaType.TV) s.season else null,
            episode = if (type == MediaType.TV) s.episode else null,
        )
        val options = SourceRegistry.resolveAll(request)
        val settings = c.settings.flow.first()
        val hasNext = type == MediaType.TV &&
            (s.episodes.any { it.number > s.episode } || s.seasons.any { it.number > s.season })
        val label = if (type == MediaType.TV) {
            val name = s.episodes.firstOrNull { it.number == s.episode }?.title
            "Сезон ${s.season} · Серія ${s.episode}" + (name?.let { " «$it»" } ?: "")
        } else {
            ""
        }
        _state.update {
            it.copy(
                loading = false,
                options = options,
                selected = pickBest(options, settings, preferredVoice),
                noSources = options.isEmpty(),
                episodeLabel = label,
                hasNext = hasNext,
                resumeMs = resumeMs,
                mediaToken = it.mediaToken + 1,
            )
        }
    }

    /** Вибір потоку: озвучення з детального екрана, потім українське, потім якість із налаштувань. */
    private fun pickBest(options: List<StreamOption>, s: AppSettings, voice: String?): Int {
        if (options.isEmpty()) return 0
        val wanted = voice?.takeIf { it.isNotBlank() && it != "-" }
        val byVoice = options.indices.filter { wanted != null && options[it].voice.equals(wanted, ignoreCase = true) }
        val ukrainian = options.indices.filter {
            val v = options[it].voice?.lowercase().orEmpty()
            v.contains("укр") || v.contains("ua")
        }
        val pool = when {
            byVoice.isNotEmpty() -> byVoice
            s.preferUkrainian && ukrainian.isNotEmpty() -> ukrainian
            else -> options.indices.toList()
        }
        val target = s.quality.toIntOrNull()
        return if (target == null) {
            pool.maxByOrNull { options[it].height ?: 0 } ?: pool.first()
        } else {
            pool.minByOrNull { abs((options[it].height ?: target) - target) } ?: pool.first()
        }
    }

    /** Перемикання джерела або якості: продовжуємо з тієї ж позиції. */
    fun selectOption(index: Int, positionMs: Long) {
        _state.update { it.copy(selected = index, resumeMs = positionMs, mediaToken = it.mediaToken + 1) }
    }

    fun selectEpisode(season: Int, episode: Int) {
        viewModelScope.launch {
            try {
                val cur = _state.value
                val episodes = if (season != cur.season) c.tmdb.episodes(id, season) else cur.episodes
                _state.update {
                    it.copy(
                        loading = true,
                        season = season,
                        episode = episode,
                        episodes = episodes,
                        options = emptyList(),
                        noSources = false,
                        error = null,
                    )
                }
                resolve(0L)
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = errorText(e)) }
            }
        }
    }

    fun nextEpisode() {
        val s = _state.value
        val next = s.episodes.firstOrNull { it.number > s.episode }
        if (next != null) {
            selectEpisode(s.season, next.number)
            return
        }
        val nextSeason = s.seasons.firstOrNull { it.number > s.season } ?: return
        viewModelScope.launch {
            val first = try {
                c.tmdb.episodes(id, nextSeason.number).firstOrNull()?.number ?: 1
            } catch (e: Exception) {
                1
            }
            selectEpisode(nextSeason.number, first)
        }
    }

    /** Зберігаємо у appScope, щоб запис пережив закриття екрана. */
    fun saveProgress(positionMs: Long, durationMs: Long) {
        val d = details ?: return
        if (durationMs <= 0L || positionMs < 0L) return
        val s = _state.value
        c.appScope.launch {
            c.library.saveProgress(d.item, s.season, s.episode, positionMs, durationMs)
        }
    }
}
