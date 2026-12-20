package ua.play.tv.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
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
import ua.play.tv.ui.components.ErrorBox
import ua.play.tv.ui.components.IconTextButton
import ua.play.tv.ui.components.LoadingBox
import ua.play.tv.ui.components.PosterCard
import ua.play.tv.ui.components.UaChip
import ua.play.tv.ui.containerViewModel
import ua.play.tv.ui.errorText
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.isTv

class CategoryViewModel(
    private val repo: TmdbRepository,
    val category: Category,
) : ViewModel() {

    data class State(
        val items: List<MediaItem> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
        val endReached: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()
    private val _genre = MutableStateFlow<Int?>(null)
    val genre = _genre.asStateFlow()
    private val _sort = MutableStateFlow(SortMode.POPULARITY)
    val sort = _sort.asStateFlow()

    private var page = 0
    private var job: Job? = null

    init {
        loadMore()
    }

    fun setGenre(id: Int?) {
        if (id == _genre.value) return
        _genre.value = id
        reset()
    }

    fun cycleSort() {
        val all = SortMode.entries
        _sort.value = all[(all.indexOf(_sort.value) + 1) % all.size]
        reset()
    }

    private fun reset() {
        job?.cancel()
        page = 0
        _state.value = State()
        loadMore()
    }

    fun loadMore() {
        if (job?.isActive == true || _state.value.endReached) return
        job = viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val next = page + 1
                val result = repo.catalog(category, _genre.value, _sort.value, next)
                page = next
                _state.update { st ->
                    st.copy(
                        items = (st.items + result).distinctBy { it.key },
                        loading = false,
                        endReached = result.isEmpty() || next >= 50,
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = errorText(e)) }
            }
        }
    }
}

/**
 * Сторінка «Більше»: повна сітка постерів з дозавантаженням.
 * Працює для Популярного, Нових надходжень, Фільмів, Серіалів, Мультфільмів і Драм.
 */
@Composable
fun CategoryScreen(
    category: Category,
    onOpen: (MediaItem) -> Unit,
    onBack: () -> Unit,
    onSwitchCategory: (Category) -> Unit,
) {
    val vm = containerViewModel<CategoryViewModel>(key = "category:${category.route}") {
        CategoryViewModel(it.tmdb, category)
    }
    val state by vm.state.collectAsState()
    val genre by vm.genre.collectAsState()
    val sort by vm.sort.collectAsState()
    val form = LocalFormFactor.current
    val pad = if (form.isTv) 32.dp else 16.dp
    val gridState = rememberLazyGridState()
    val firstCard = remember { FocusRequester() }

    // Дозавантаження, коли користувач наближається до кінця сітки.
    val total = gridState.layoutInfo.totalItemsCount
    val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
    LaunchedEffect(lastVisible, total) {
        if (total > 0 && lastVisible >= total - 8) vm.loadMore()
    }
    LaunchedEffect(state.items.isNotEmpty()) {
        if (form.isTv && state.items.isNotEmpty()) {
            delay(200)
            runCatching { firstCard.requestFocus() }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (form.isTv) 150.dp else 112.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = pad, end = pad, top = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconTextButton(Icons.AutoMirrored.Rounded.ArrowBack, null, onClick = onBack)
                Text(category.title, color = UaColors.Text, fontSize = fs(26f), fontWeight = FontWeight.ExtraBold)
                Row(Modifier.weight(1f)) {}
                UaChip("Сортувати: ${sort.title}", selected = false) { vm.cycleSort() }
            }
        }
        // Лише на телефоні: там у нижньому меню п'ять розділів. На планшеті й ТВ розділи є в бічному меню.
        if (form == ua.play.tv.ui.theme.FormFactor.PHONE) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Category.entries) { c -> UaChip(c.title, c == category) { onSwitchCategory(c) } }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { UaChip("Усі", genre == null) { vm.setGenre(null) } }
                items(Genres.filter) { (id, name) -> UaChip(name, genre == id) { vm.setGenre(id) } }
            }
        }
        items(state.items, key = { it.key }) { item ->
            PosterCard(
                item = item,
                focusRequester = if (item == state.items.first()) firstCard else null,
                onClick = { onOpen(item) },
            )
        }
        if (state.error != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { ErrorBox(state.error.orEmpty(), onRetry = vm::loadMore) }
        } else if (state.loading) {
            item(span = { GridItemSpan(maxLineSpan) }) { LoadingBox() }
        }
    }
}
