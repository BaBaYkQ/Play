package ua.play.tv.ui.search

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.play.tv.data.local.LibraryRepository
import ua.play.tv.data.tmdb.TmdbRepository
import ua.play.tv.domain.MediaItem
import ua.play.tv.domain.MediaType
import ua.play.tv.ui.UiState
import ua.play.tv.ui.components.EmptyBox
import ua.play.tv.ui.components.ErrorBox
import ua.play.tv.ui.components.IconTextButton
import ua.play.tv.ui.components.LoadingBox
import ua.play.tv.ui.components.PosterCard
import ua.play.tv.ui.components.UaChip
import ua.play.tv.ui.containerViewModel
import ua.play.tv.ui.errorText
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.isTv

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val repo: TmdbRepository,
    private val library: LibraryRepository,
) : ViewModel() {

    val query = MutableStateFlow("")

    private val retryTick = MutableStateFlow(0)

    val results: StateFlow<UiState<List<MediaItem>>?> = combine(
        query.debounce(400).map { it.trim() }.distinctUntilChanged(),
        retryTick,
    ) { q, _ -> q }
        .flatMapLatest<String, UiState<List<MediaItem>>?> { q ->
            if (q.length < 2) {
                flowOf(null)
            } else {
                flow {
                    emit(UiState.Loading)
                    emit(
                        try {
                            UiState.Success(repo.search(q))
                        } catch (e: Exception) {
                            UiState.Error(errorText(e))
                        },
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val history: StateFlow<List<String>> = library.searches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setQuery(text: String) {
        query.value = text
    }

    fun retry() {
        retryTick.value += 1
    }

    /** Зберігає запит в історію (натиснули «Знайти» або відкрили результат). */
    fun remember() {
        val q = query.value.trim()
        if (q.length >= 2) viewModelScope.launch { library.addSearch(q) }
    }

    fun clearHistory() {
        viewModelScope.launch { library.clearSearches() }
    }
}

private enum class SearchFilter(val title: String) {
    ALL("Усі"), MOVIES("Фільми"), SERIES("Серіали"), CARTOONS("Мультфільми");

    fun matches(m: MediaItem): Boolean {
        val cartoon = 16 in m.genreIds
        return when (this) {
            ALL -> true
            CARTOONS -> cartoon
            MOVIES -> m.type == MediaType.MOVIE && !cartoon
            SERIES -> m.type == MediaType.TV && !cartoon
        }
    }
}

/**
 * Пошук. Клавіатура системна: на телефоні й планшеті вона відкривається сама,
 * на ТВ відкривається по натисканню OK на полі введення.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(onOpen: (MediaItem) -> Unit) {
    val vm = containerViewModel<SearchViewModel> { SearchViewModel(it.tmdb, it.library) }
    val query by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    val history by vm.history.collectAsState()
    val form = LocalFormFactor.current
    val pad = if (form.isTv) 32.dp else 16.dp
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val fieldFocus = remember { FocusRequester() }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }

    LaunchedEffect(Unit) {
        if (!form.isTv) runCatching { fieldFocus.requestFocus() }
    }

    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uk-UA")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Що шукаємо?")
        }
    }
    val speechAvailable = remember { context.packageManager.queryIntentActivities(speechIntent, 0).isNotEmpty() }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                ?.let { vm.setQuery(it.replaceFirstChar { c -> c.titlecase(Locale("uk")) }) }
        }
    }

    Column(Modifier.fillMaxSize().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = pad),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            TextField(
                value = query,
                onValueChange = vm::setQuery,
                modifier = Modifier.weight(1f).focusRequester(fieldFocus),
                singleLine = true,
                placeholder = { Text("Назва, актор або жанр", fontSize = fs(15f)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = UaColors.Accent) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconTextButton(Icons.Rounded.Close, null, onClick = { vm.setQuery("") })
                    }
                },
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    vm.remember()
                    keyboard?.hide()
                }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = UaColors.Surface,
                    unfocusedContainerColor = UaColors.Surface,
                    focusedTextColor = UaColors.Text,
                    unfocusedTextColor = UaColors.Text,
                    focusedIndicatorColor = UaColors.Accent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    cursorColor = UaColors.Accent,
                    focusedPlaceholderColor = UaColors.TextDim,
                    unfocusedPlaceholderColor = UaColors.TextDim,
                ),
            )
            if (speechAvailable) {
                IconTextButton(Icons.Rounded.Mic, null, onClick = { speechLauncher.launch(speechIntent) })
            }
        }

        when (val state = results) {
            null -> {
                // Порожній запит: історія пошуку
                Column(Modifier.padding(horizontal = pad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (history.isEmpty()) {
                        EmptyBox("Введіть назву фільму, серіалу або імʼя актора")
                    } else {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Історія пошуку", color = UaColors.Text, fontSize = fs(18f), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            UaChip("Очистити", false) { vm.clearHistory() }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(history) { h -> UaChip(h, false) { vm.setQuery(h) } }
                        }
                    }
                }
            }
            UiState.Loading -> LoadingBox()
            is UiState.Error -> ErrorBox(state.message, onRetry = vm::retry)
            is UiState.Success -> {
                val all = state.data
                val shown = all.filter { filter.matches(it) }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = pad),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SearchFilter.entries) { f ->
                        val count = all.count { f.matches(it) }
                        UaChip("${f.title} · $count", filter == f) { filter = f }
                    }
                }
                if (shown.isEmpty()) {
                    EmptyBox("Нічого не знайдено за запитом «${query.trim()}»")
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(if (form.isTv) 150.dp else 112.dp),
                        contentPadding = PaddingValues(start = pad, end = pad, top = 4.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(shown, key = { it.key }) { item ->
                            PosterCard(item = item, onClick = {
                                vm.remember()
                                onOpen(item)
                            })
                        }
                    }
                }
            }
        }
    }
}
