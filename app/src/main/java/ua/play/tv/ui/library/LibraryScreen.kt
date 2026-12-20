package ua.play.tv.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.play.tv.data.local.LibraryRepository
import ua.play.tv.domain.Images
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.MediaType
import ua.play.tv.domain.WatchProgress
import ua.play.tv.ui.components.EmptyBox
import ua.play.tv.ui.components.IconTextButton
import ua.play.tv.ui.components.LandscapeCard
import ua.play.tv.ui.components.PosterCard
import ua.play.tv.ui.components.UaChip
import ua.play.tv.ui.containerViewModel
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.isTv

enum class LibraryTab(val route: String, val title: String) {
    BOOKMARKS("bookmarks", "Закладки"),
    CONTINUE("continue", "Продовжити"),
    HISTORY("history", "Історія");

    companion object {
        fun fromRoute(route: String?): LibraryTab = entries.firstOrNull { it.route == route } ?: BOOKMARKS
    }
}

class LibraryViewModel(private val library: LibraryRepository) : ViewModel() {
    val bookmarks: StateFlow<List<MediaItem>> =
        library.bookmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val continueWatching: StateFlow<List<WatchProgress>> =
        library.continueWatching.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history: StateFlow<List<WatchProgress>> =
        library.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun clear(tab: LibraryTab) {
        viewModelScope.launch {
            when (tab) {
                LibraryTab.BOOKMARKS -> library.clearBookmarks()
                else -> library.clearHistory()
            }
        }
    }
}

@Composable
fun LibraryScreen(
    initialTab: LibraryTab,
    onOpen: (MediaItem) -> Unit,
    onResume: (WatchProgress) -> Unit,
) {
    val vm = containerViewModel<LibraryViewModel> { LibraryViewModel(it.library) }
    val bookmarks by vm.bookmarks.collectAsState()
    val continueWatching by vm.continueWatching.collectAsState()
    val history by vm.history.collectAsState()
    val form = LocalFormFactor.current
    val pad = if (form.isTv) 32.dp else 16.dp
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    var confirmClear by remember(tab) { mutableStateOf(false) }

    val progressList = if (tab == LibraryTab.CONTINUE) continueWatching else history
    val isEmpty = if (tab == LibraryTab.BOOKMARKS) bookmarks.isEmpty() else progressList.isEmpty()

    LazyVerticalGrid(
        columns = if (tab == LibraryTab.BOOKMARKS) GridCells.Adaptive(if (form.isTv) 150.dp else 112.dp)
        else GridCells.Adaptive(if (form.isTv) 260.dp else 200.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = pad, end = pad, top = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Бібліотека", color = UaColors.Text, fontSize = fs(26f), fontWeight = FontWeight.ExtraBold)
                Row(Modifier.weight(1f)) {}
                if (!isEmpty) {
                    IconTextButton(
                        Icons.Rounded.DeleteOutline,
                        if (confirmClear) "Точно очистити?" else "Очистити",
                        onClick = {
                            if (confirmClear) {
                                vm.clear(tab)
                                confirmClear = false
                            } else {
                                confirmClear = true
                            }
                        },
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryTab.entries) { t ->
                    val count = when (t) {
                        LibraryTab.BOOKMARKS -> bookmarks.size
                        LibraryTab.CONTINUE -> continueWatching.size
                        LibraryTab.HISTORY -> history.size
                    }
                    UaChip("${t.title} · $count", tab == t) { tab = t }
                }
            }
        }
        if (isEmpty) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyBox(
                    when (tab) {
                        LibraryTab.BOOKMARKS -> "Закладок поки немає. Додайте фільм кнопкою «Моя добірка» на його сторінці."
                        LibraryTab.CONTINUE -> "Тут зʼявиться те, що ви почали дивитися."
                        LibraryTab.HISTORY -> "Історія перегляду порожня."
                    },
                )
            }
        } else if (tab == LibraryTab.BOOKMARKS) {
            items(bookmarks, key = { it.key }) { item -> PosterCard(item = item, onClick = { onOpen(item) }) }
        } else {
            items(progressList, key = { it.item.key }) { p ->
                val sub = buildString {
                    if (p.item.type == MediaType.TV) append("С${p.season} · Е${p.episode} · ")
                    append("${(p.fraction * 100).toInt()}%")
                }
                LandscapeCard(
                    imageUrl = Images.backdrop(p.item.backdropPath ?: p.item.posterPath),
                    seed = p.item.title,
                    title = p.item.title,
                    subtitle = sub,
                    progress = p.fraction,
                    onClick = { onResume(p) },
                )
            }
        }
    }
}
