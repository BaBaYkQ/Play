package ua.play.tv.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.play.tv.data.local.LibraryRepository
import ua.play.tv.data.source.ResolveRequest
import ua.play.tv.data.source.SourceRegistry
import ua.play.tv.data.source.StreamOption
import ua.play.tv.data.tmdb.TmdbRepository
import ua.play.tv.domain.CastMember
import ua.play.tv.domain.Episode
import ua.play.tv.domain.Images
import ua.play.tv.domain.MediaDetails
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.MediaType
import ua.play.tv.domain.WatchProgress
import ua.play.tv.ui.UiState
import ua.play.tv.ui.components.ErrorBox
import ua.play.tv.ui.components.IconTextButton
import ua.play.tv.ui.components.LandscapeCard
import ua.play.tv.ui.components.LoadingBox
import ua.play.tv.ui.components.PosterCard
import ua.play.tv.ui.components.UaChip
import ua.play.tv.ui.components.placeholderBrush
import ua.play.tv.ui.containerViewModel
import ua.play.tv.ui.errorText
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.isTv
import ua.play.tv.ui.theme.sz

class DetailViewModel(
    private val repo: TmdbRepository,
    private val library: LibraryRepository,
    val type: MediaType,
    val id: Int,
) : ViewModel() {

    private val key = "${type.api}:$id"

    private val _details = MutableStateFlow<UiState<MediaDetails>>(UiState.Loading)
    val details = _details.asStateFlow()

    val bookmarked: StateFlow<Boolean> =
        library.isBookmarked(key).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val progress: StateFlow<WatchProgress?> =
        library.progressFor(key).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _season = MutableStateFlow<Int?>(null)
    val season = _season.asStateFlow()

    private val _episodes = MutableStateFlow<UiState<List<Episode>>>(UiState.Loading)
    val episodes = _episodes.asStateFlow()

    private val _streams = MutableStateFlow<UiState<List<StreamOption>>>(UiState.Loading)
    val streams = _streams.asStateFlow()

    private val _voice = MutableStateFlow<String?>(null)
    val voice = _voice.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _details.value = UiState.Loading
            try {
                val d = repo.details(type, id)
                _details.value = UiState.Success(d)
                var startSeason: Int? = null
                var startEpisode: Int? = null
                if (type == MediaType.TV) {
                    val saved = library.progressOnce(key)
                    startSeason = saved?.season ?: d.seasons.firstOrNull { it.number > 0 }?.number ?: 1
                    startEpisode = saved?.episode
                    selectSeason(startSeason)
                }
                resolveStreams(d, startSeason, startEpisode)
            } catch (e: Exception) {
                _details.value = UiState.Error(errorText(e))
            }
        }
    }

    fun selectSeason(number: Int) {
        _season.value = number
        viewModelScope.launch {
            _episodes.value = UiState.Loading
            _episodes.value = try {
                UiState.Success(repo.episodes(id, number))
            } catch (e: Exception) {
                UiState.Error(errorText(e))
            }
        }
    }

    fun selectVoice(voice: String?) {
        _voice.value = if (_voice.value == voice) null else voice
    }

    private suspend fun resolveStreams(d: MediaDetails, season: Int?, episode: Int?) {
        _streams.value = UiState.Loading
        val request = ResolveRequest(
            type = type,
            tmdbId = id,
            title = d.item.title,
            originalTitle = d.originalTitle,
            year = d.item.year,
            imdbId = d.imdbId,
            season = season,
            episode = if (type == MediaType.TV) episode ?: 1 else null,
        )
        _streams.value = UiState.Success(SourceRegistry.resolveAll(request))
    }

    fun toggleBookmark() {
        val d = (_details.value as? UiState.Success)?.data ?: return
        viewModelScope.launch { library.toggleBookmark(d.item, bookmarked.value) }
    }
}

private enum class DetailTab(val title: String) { EPISODES("Серії"), CAST("У ролях"), SIMILAR("Схожі") }

@Composable
fun DetailScreen(
    type: MediaType,
    id: Int,
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    onPlay: (season: Int?, episode: Int?, voice: String?) -> Unit,
) {
    val vm = containerViewModel<DetailViewModel>(key = "detail:${type.api}:$id") {
        DetailViewModel(it.tmdb, it.library, type, id)
    }
    val details by vm.details.collectAsState()
    val form = LocalFormFactor.current
    val playFocus = remember { FocusRequester() }

    LaunchedEffect(details is UiState.Success) {
        if (form.isTv && details is UiState.Success) {
            delay(250)
            runCatching { playFocus.requestFocus() }
        }
    }

    when (val state = details) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingBox() }
        is UiState.Error -> Column(Modifier.fillMaxSize().padding(16.dp)) {
            IconTextButton(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", onClick = onBack)
            ErrorBox(state.message, onRetry = vm::load)
        }
        is UiState.Success -> DetailContent(vm, state.data, playFocus, onBack, onOpen, onPlay)
    }
}

@Composable
private fun DetailContent(
    vm: DetailViewModel,
    d: MediaDetails,
    playFocus: FocusRequester,
    onBack: () -> Unit,
    onOpen: (MediaItem) -> Unit,
    onPlay: (Int?, Int?, String?) -> Unit,
) {
    val form = LocalFormFactor.current
    val pad = if (form.isTv) 40.dp else 16.dp
    val bookmarked by vm.bookmarked.collectAsState()
    val progress by vm.progress.collectAsState()
    val streams by vm.streams.collectAsState()
    val voice by vm.voice.collectAsState()
    val season by vm.season.collectAsState()
    val episodes by vm.episodes.collectAsState()
    val item = d.item
    val tabs = remember(d) {
        buildList {
            if (item.type == MediaType.TV) add(DetailTab.EPISODES)
            if (d.cast.isNotEmpty()) add(DetailTab.CAST)
            if (d.similar.isNotEmpty()) add(DetailTab.SIMILAR)
        }
    }
    var tab by remember(d) { mutableStateOf(tabs.firstOrNull()) }

    val resumable = progress?.let { it.fraction in 0.02f..0.92f } == true
    val playLabel = when {
        resumable && item.type == MediaType.TV -> "Продовжити · С${progress?.season} Е${progress?.episode}"
        resumable -> "Продовжити"
        else -> "Дивитися"
    }
    val posterWidth = when {
        form.isTv -> 220.dp
        form == ua.play.tv.ui.theme.FormFactor.TABLET -> 180.dp
        else -> 110.dp
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        // Верхня частина: задник, постер, назва і метадані
        item {
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.matchParentSize().background(placeholderBrush(item.title)))
                AsyncImage(
                    model = Images.backdrop(item.backdropPath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(0f to UaColors.Bg.copy(alpha = 0.55f), 0.7f to UaColors.Bg.copy(alpha = 0.92f), 1f to UaColors.Bg),
                    ),
                )
                Column(Modifier.padding(horizontal = pad, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconTextButton(Icons.AutoMirrored.Rounded.ArrowBack, null, onClick = onBack)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(
                            Modifier
                                .width(posterWidth)
                                .height(posterWidth * 1.5f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(placeholderBrush(item.title)),
                        ) {
                            AsyncImage(
                                Images.poster(item.posterPath),
                                item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (item.type == MediaType.TV) "СЕРІАЛ" else "ФІЛЬМ",
                                color = UaColors.OnAccent,
                                fontSize = fs(11f),
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(UaColors.Accent).padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                            Text(item.title, color = UaColors.Text, fontSize = fs(if (form.isTv) 30f else 24f), fontWeight = FontWeight.ExtraBold, lineHeight = fs(if (form.isTv) 34f else 28f))
                            d.originalTitle?.let { Text(it, color = UaColors.TextDim, fontSize = fs(14f)) }
                            MetaLine(d)
                            if (d.genres.isNotEmpty()) {
                                Text(d.genres.joinToString(" · "), color = UaColors.TextDim, fontSize = fs(13f))
                            }
                            d.director?.let {
                                Text(
                                    (if (item.type == MediaType.TV) "Автор: " else "Режисер: ") + it,
                                    color = UaColors.TextDim,
                                    fontSize = fs(13f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Опис, озвучення, кнопки
        item {
            Column(Modifier.padding(horizontal = pad), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                d.tagline?.let { Text("«$it»", color = UaColors.TextDim, fontSize = fs(14f), fontStyle = androidx.compose.ui.text.font.FontStyle.Italic) }
                if (item.overview.isNotBlank()) {
                    Text(item.overview, color = Color(0xFFE1E5EF), fontSize = fs(15f), lineHeight = fs(22f))
                }
                StreamsInfo(streams, voice, vm::selectVoice)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTextButton(
                        Icons.Rounded.PlayArrow,
                        playLabel,
                        primary = true,
                        focusRequester = playFocus,
                        onClick = {
                            if (resumable) onPlay(null, null, voice)
                            else onPlay(if (item.type == MediaType.TV) season else null, if (item.type == MediaType.TV) 1 else null, voice)
                        },
                    )
                    IconTextButton(
                        if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        if (bookmarked) "У добірці" else "Моя добірка",
                        onClick = vm::toggleBookmark,
                    )
                }
            }
        }

        // Вкладки
        if (tabs.isNotEmpty()) {
            item {
                LazyRow(
                    Modifier.padding(top = 20.dp),
                    contentPadding = PaddingValues(horizontal = pad),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tabs) { t -> UaChip(t.title, tab == t) { tab = t } }
                }
            }
            item {
                when (tab) {
                    DetailTab.EPISODES -> EpisodesTab(d, season, episodes, progress, vm, pad) { s, e -> onPlay(s, e, voice) }
                    DetailTab.CAST -> LazyRow(
                        Modifier.padding(top = 14.dp),
                        contentPadding = PaddingValues(horizontal = pad),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) { items(d.cast) { CastCard(it) } }
                    DetailTab.SIMILAR -> LazyRow(
                        Modifier.padding(top = 14.dp),
                        contentPadding = PaddingValues(horizontal = pad),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(d.similar, key = { it.key }) { m ->
                            PosterCard(m, width = if (form.isTv) 150.dp else 112.dp, onClick = { onOpen(m) })
                        }
                    }
                    null -> {}
                }
            }
        }
    }
}

@Composable
private fun MetaLine(d: MediaDetails) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (d.item.rating > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Star, null, tint = UaColors.Star, modifier = Modifier.size(sz(16f)))
                Text(String.format("%.1f", d.item.rating), color = UaColors.Star, fontSize = fs(15f), fontWeight = FontWeight.Bold)
            }
        }
        val parts = buildList {
            if (d.item.year.isNotBlank()) add(d.item.year)
            d.runtimeMin?.let { add("$it хв") }
            if (d.item.type == MediaType.TV && d.seasons.any { it.number > 0 }) {
                val n = d.seasons.count { it.number > 0 }
                add("$n ${if (n == 1) "сезон" else "сез."}")
            }
        }
        Text(parts.joinToString(" · "), color = UaColors.TextDim, fontSize = fs(14f))
    }
}

/** Стан джерел: скільки потоків знайдено і які є озвучення. Озвучення можна обрати до запуску. */
@Composable
private fun StreamsInfo(streams: UiState<List<StreamOption>>, voice: String?, onVoice: (String?) -> Unit) {
    when (streams) {
        UiState.Loading -> Text("Шукаємо джерела…", color = UaColors.TextDim, fontSize = fs(14f))
        is UiState.Error -> Text(streams.message, color = UaColors.TextDim, fontSize = fs(14f))
        is UiState.Success -> {
            val list = streams.data
            if (list.isEmpty()) {
                Text(
                    "Джерела не знайдено або не підключені",
                    color = UaColors.TextDim,
                    fontSize = fs(14f),
                )
            } else {
                val voices = list.mapNotNull { it.voice }.distinct()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "● Знайдено потоків: ${list.size}" + if (voices.isNotEmpty()) " · озвучень: ${voices.size}" else "",
                        color = UaColors.Good,
                        fontSize = fs(14f),
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (voices.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(voices) { v -> UaChip(v, voice == v) { onVoice(v) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodesTab(
    d: MediaDetails,
    season: Int?,
    episodes: UiState<List<Episode>>,
    progress: WatchProgress?,
    vm: DetailViewModel,
    pad: Dp,
    onPlayEpisode: (Int, Int) -> Unit,
) {
    val form = LocalFormFactor.current
    val seasons = d.seasons.filter { it.number > 0 }
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (seasons.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(seasons) { s -> UaChip("Сезон ${s.number}", season == s.number) { vm.selectSeason(s.number) } }
            }
        }
        when (episodes) {
            UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(episodes.message, onRetry = { season?.let(vm::selectSeason) })
            is UiState.Success -> LazyRow(
                contentPadding = PaddingValues(horizontal = pad),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(episodes.data, key = { "${it.season}:${it.number}" }) { e ->
                    val current = progress?.season == e.season && progress.episode == e.number
                    LandscapeCard(
                        imageUrl = Images.still(e.stillPath ?: d.item.backdropPath),
                        seed = e.title,
                        title = "${e.number}. ${e.title}",
                        subtitle = e.runtimeMin?.let { "$it хв" } ?: "",
                        width = if (form.isTv) 260.dp else 200.dp,
                        progress = if (current) progress?.fraction else null,
                        highlight = current,
                        onClick = { onPlayEpisode(e.season, e.number) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CastCard(m: CastMember) {
    val form = LocalFormFactor.current
    val size = if (form.isTv) 96.dp else 72.dp
    Column(Modifier.width(size + 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(size).clip(CircleShape).background(placeholderBrush(m.name))) {
            AsyncImage(Images.profile(m.photoPath), m.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Text(m.name, color = UaColors.Text, fontSize = fs(12f), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (m.role.isNotBlank()) Text(m.role, color = UaColors.TextDim, fontSize = fs(11f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
