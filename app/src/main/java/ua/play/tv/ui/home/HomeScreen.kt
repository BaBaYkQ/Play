package ua.play.tv.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.play.tv.data.tmdb.TmdbRepository
import ua.play.tv.domain.Category
import ua.play.tv.domain.Genres
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.SortMode
import ua.play.tv.ui.UiState
import ua.play.tv.ui.components.EmptyBox
import ua.play.tv.ui.components.ErrorBox
import ua.play.tv.ui.components.IconTextButton
import ua.play.tv.ui.components.LoadingBox
import ua.play.tv.ui.components.PosterCard
import ua.play.tv.ui.components.SectionHeader
import ua.play.tv.ui.components.UaChip
import ua.play.tv.ui.containerViewModel
import ua.play.tv.ui.errorText
import ua.play.tv.ui.theme.FormFactor
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.isTv

class HomeViewModel(private val repo: TmdbRepository) : ViewModel() {
    val categories = listOf(Category.POPULAR, Category.NEW, Category.SERIES, Category.CARTOONS, Category.DRAMAS)

    private val _genre = MutableStateFlow<Int?>(null)
    val genre = _genre.asStateFlow()

    private val _rows = MutableStateFlow<Map<Category, UiState<List<MediaItem>>>>(
        categories.associateWith { UiState.Loading },
    )
    val rows = _rows.asStateFlow()

    private var job: Job? = null

    init {
        reload()
    }

    fun selectGenre(genreId: Int?) {
        if (genreId == _genre.value) return
        _genre.value = genreId
        reload()
    }

    fun reload() {
        job?.cancel()
        _rows.value = categories.associateWith { UiState.Loading }
        job = viewModelScope.launch {
            categories.forEach { category ->
                launch {
                    val state: UiState<List<MediaItem>> = try {
                        UiState.Success(repo.catalog(category, _genre.value, SortMode.POPULARITY, 1))
                    } catch (e: Exception) {
                        UiState.Error(errorText(e))
                    }
                    _rows.update { it + (category to state) }
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    onOpen: (MediaItem) -> Unit,
    onMore: (Category) -> Unit,
    onSettings: () -> Unit,
) {
    val vm = containerViewModel<HomeViewModel> { HomeViewModel(it.tmdb) }
    val rows by vm.rows.collectAsState()
    val genre by vm.genre.collectAsState()
    val form = LocalFormFactor.current
    val pad = if (form.isTv) 32.dp else 16.dp
    val cardWidth = when (form) {
        FormFactor.TV -> 150.dp
        FormFactor.TABLET -> 140.dp
        FormFactor.PHONE -> 112.dp
    }
    val firstCard = remember { FocusRequester() }
    val popularReady = rows[Category.POPULAR] is UiState.Success

    // На ТВ ставимо фокус на першу картку, щоб пульт працював одразу.
    LaunchedEffect(popularReady) {
        if (form.isTv && popularReady) {
            delay(200)
            runCatching { firstCard.requestFocus() }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "genres") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = pad),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { UaChip("Усі", genre == null) { vm.selectGenre(null) } }
                    items(Genres.filter, key = { it.first }) { (id, name) ->
                        UaChip(name, genre == id) { vm.selectGenre(id) }
                    }
                }
                if (!form.isTv) IconTextButton(Icons.Rounded.Settings, null, onClick = onSettings)
            }
        }
        items(vm.categories, key = { it.route }) { category ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    category.title,
                    onMore = { onMore(category) },
                    modifier = Modifier.padding(horizontal = pad),
                )
                when (val state = rows[category]) {
                    null, UiState.Loading -> LoadingBox(Modifier.padding(vertical = 40.dp))
                    is UiState.Error -> ErrorBox(state.message, onRetry = vm::reload)
                    is UiState.Success -> if (state.data.isEmpty()) {
                        EmptyBox("Нічого не знайдено")
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = pad),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(state.data, key = { _, m -> m.key }) { index, item ->
                                PosterCard(
                                    item = item,
                                    width = cardWidth,
                                    focusRequester = if (category == Category.POPULAR && index == 0) firstCard else null,
                                    onClick = { onOpen(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
