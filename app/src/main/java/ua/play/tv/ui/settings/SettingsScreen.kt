package ua.play.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.launch
import ua.play.tv.BuildConfig
import ua.play.tv.data.settings.AppSettings
import ua.play.tv.data.settings.SettingsStore
import ua.play.tv.data.source.SourceRegistry
import ua.play.tv.ui.components.uaClickable
import ua.play.tv.ui.containerViewModel
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.isTv
import ua.play.tv.ui.theme.sz
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import ua.play.tv.data.settings.SettingsStore.Keys

class SettingsViewModel(
    private val store: SettingsStore,
    private val addonRepo: ua.play.tv.data.source.AddonRepository,
) : ViewModel() {
    val addons: StateFlow<List<ua.play.tv.data.source.AddonEntry>> = addonRepo.addons

    /** Результат останньої спроби додати аддон: null — ще не додавали, "" — успіх, інакше текст помилки. */
    val addResult = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val adding = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun addAddon(url: String) {
        if (url.isBlank() || adding.value) return
        viewModelScope.launch {
            adding.value = true
            addResult.value = addonRepo.add(url) ?: ""
            adding.value = false
        }
    }

    fun removeAddon(url: String) { viewModelScope.launch { addonRepo.remove(url) } }
    fun toggleAddon(url: String) { viewModelScope.launch { addonRepo.toggle(url) } }

    val settings: StateFlow<AppSettings> =
        store.flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun <T> set(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch { store.set(key, value) }
    }
}

private enum class SettingsSection(val title: String) {
    PLAYBACK("Відтворення"),
    VOICE("Озвучення і субтитри"),
    SOURCES("Джерела"),
    ABOUT("Про застосунок"),
}

@Composable
fun SettingsScreen() {
    val vm = containerViewModel<SettingsViewModel> { SettingsViewModel(it.settings, it.addons) }
    val s by vm.settings.collectAsState()
    val form = LocalFormFactor.current
    var section by remember { mutableStateOf(SettingsSection.PLAYBACK) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= 840.dp
        val pad = if (form.isTv) 32.dp else 16.dp
        if (twoPane) {
            Row(Modifier.fillMaxSize().padding(horizontal = pad, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Налаштування", color = UaColors.Text, fontSize = fs(26f), fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 12.dp))
                    SettingsSection.entries.forEach { sec ->
                        val selected = sec == section
                        Text(
                            sec.title,
                            color = if (selected) UaColors.Text else UaColors.TextDim,
                            fontSize = fs(16f),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .uaClickable(RoundedCornerShape(14.dp), focusScale = 1.02f) { section = sec }
                                .background(if (selected) UaColors.SurfaceHi else androidx.compose.ui.graphics.Color.Transparent)
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionContent(section, s, vm)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pad, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Налаштування", color = UaColors.Text, fontSize = fs(26f), fontWeight = FontWeight.ExtraBold)
                SettingsSection.entries.forEach { sec ->
                    Text(sec.title, color = UaColors.Accent, fontSize = fs(14f), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                    SectionContent(sec, s, vm)
                }
            }
        }
    }
}

@Composable
private fun SectionContent(section: SettingsSection, s: AppSettings, vm: SettingsViewModel) {
    when (section) {
        SettingsSection.PLAYBACK -> {
            ChoiceRow("Якість за замовчуванням", "Якщо джерело пропонує кілька варіантів", listOf("auto" to "Авто", "1080" to "1080p", "720" to "720p"), s.quality) { vm.set(Keys.QUALITY, it) }
            ToggleRow("Автоматично наступна серія", "Запускати наступну серію після титрів", s.autoNext) { vm.set(Keys.AUTO_NEXT, it) }
            ToggleRow("Кнопка «Пропустити заставку»", "Якщо джерело повідомляє межі заставки", s.skipIntroButton) { vm.set(Keys.SKIP_INTRO, it) }
            ChoiceRow("Крок перемотки", "Кнопки вліво і вправо на пульті, подвійний дотик на екрані", listOf("10" to "10 с", "15" to "15 с", "30" to "30 с"), s.seekStepSec.toString()) { vm.set(Keys.SEEK_STEP, it.toInt()) }
            ToggleRow("Відновлювати перегляд", "Продовжувати з місця зупинки", s.resume) { vm.set(Keys.RESUME, it) }
            ToggleRow("Показувати час закінчення", "У рядку прогресу плеєра", s.showEndTime) { vm.set(Keys.SHOW_END_TIME, it) }
        }
        SettingsSection.VOICE -> {
            ToggleRow("Пріоритет українського озвучення", "Обирати українську доріжку та джерело, якщо вони є", s.preferUkrainian) { vm.set(Keys.PREFER_UA, it) }
            ToggleRow("Памʼятати вибір доріжок", "Озвучення і субтитри, які ви обрали востаннє", s.rememberTracks) { vm.set(Keys.REMEMBER_TRACKS, it) }
        }
        SettingsSection.SOURCES -> {
            val addons by vm.addons.collectAsState()
            val adding by vm.adding.collectAsState()
            val result by vm.addResult.collectAsState()
            AddAddonRow(adding = adding, result = result, onAdd = vm::addAddon)
            addons.forEach { a ->
                RowShell(
                    a.name,
                    a.url,
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SmallButton(if (a.enabled) "Вимкнути" else "Увімкнути") { vm.toggleAddon(a.url) }
                            SmallButton("Видалити") { vm.removeAddon(a.url) }
                        }
                    },
                    onClick = null,
                )
            }
            if (addons.isEmpty() && SourceRegistry.all().isEmpty()) {
                InfoRow("Джерела відео не підключені", "Додайте посилання на аддон у форматі Stremio вище, і потоки зʼявляться на сторінці фільму")
            }
        }
        SettingsSection.ABOUT -> {
            InfoRow("UA Play", "Версія ${BuildConfig.VERSION_NAME}")
            InfoRow("Дані каталогу", "This product uses the TMDB API but is not endorsed or certified by TMDB.")
        }
    }
}

@Composable
private fun RowShell(title: String, hint: String, trailing: @Composable () -> Unit, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.uaClickable(RoundedCornerShape(16.dp), focusScale = 1.02f, onClick = onClick) else Modifier)
            .background(UaColors.Surface)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = UaColors.Text, fontSize = fs(16f), fontWeight = FontWeight.SemiBold)
            Text(hint, color = UaColors.TextDim, fontSize = fs(13f))
        }
        trailing()
    }
}

@Composable
private fun ToggleRow(title: String, hint: String, value: Boolean, onChange: (Boolean) -> Unit) {
    RowShell(title, hint, trailing = {
        Box(
            Modifier
                .width(sz(48f))
                .size(width = sz(48f), height = sz(28f))
                .clip(CircleShape)
                .background(if (value) UaColors.Accent else UaColors.SurfaceHi),
        ) {
            Box(
                Modifier
                    .padding(3.dp)
                    .size(sz(22f))
                    .align(if (value) Alignment.CenterEnd else Alignment.CenterStart)
                    .clip(CircleShape)
                    .background(if (value) UaColors.OnAccent else UaColors.TextDim),
            )
        }
    }, onClick = { onChange(!value) })
}

/** Вибір з кількох значень: кожне натискання перемикає на наступне. */
@Composable
private fun ChoiceRow(title: String, hint: String, options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    val label = options.firstOrNull { it.first == value }?.second ?: options.first().second
    RowShell(title, hint, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = UaColors.Accent, fontSize = fs(16f), fontWeight = FontWeight.SemiBold)
            Icon(Icons.Rounded.ChevronRight, null, tint = UaColors.Accent, modifier = Modifier.size(sz(20f)))
        }
    }, onClick = {
        val idx = options.indexOfFirst { it.first == value }
        onChange(options[(idx + 1).mod(options.size)].first)
    })
}

/** Поле для ключа TMDB (v3). Вводиться системною клавіатурою, зберігається на пристрої. */
@Composable
private fun KeyRow(saved: String, onSave: (String) -> Unit) {
    var text by remember(saved) { mutableStateOf(saved) }
    RowShell(
        "Каталог: TMDB",
        if (saved.isBlank()) "Вставте свій безкоштовний ключ API v3 з themoviedb.org/settings/api" else "Ключ збережено",
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = UaColors.Text, fontSize = fs(14f)),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(UaColors.Accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ),
                    modifier = Modifier
                        .width(sz(260f))
                        .clip(RoundedCornerShape(10.dp))
                        .background(UaColors.SurfaceHi)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
                Text(
                    "Зберегти",
                    color = UaColors.OnAccent,
                    fontSize = fs(14f),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .uaClickable(RoundedCornerShape(10.dp), focusScale = 1.05f) { onSave(text) }
                        .background(UaColors.Accent)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        },
        onClick = null,
    )
}

@Composable
private fun SmallButton(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = UaColors.Accent,
        fontSize = fs(13f),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .uaClickable(RoundedCornerShape(10.dp), focusScale = 1.05f, onClick = onClick)
            .background(UaColors.SurfaceHi)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** Додавання аддона за посиланням на manifest.json (або базовою адресою). */
@Composable
private fun AddAddonRow(adding: Boolean, result: String?, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(result) { if (result == "") text = "" }
    RowShell(
        "Додати джерело",
        when {
            adding -> "Перевіряємо аддон…"
            result == "" -> "Додано"
            result != null -> result
            else -> "Посилання на аддон Stremio (manifest.json), посилання на файл правила або сам JSON парсера"
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = UaColors.Text, fontSize = fs(14f)),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(UaColors.Accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onAdd(text) }),
                    modifier = Modifier
                        .width(sz(260f))
                        .clip(RoundedCornerShape(10.dp))
                        .background(UaColors.SurfaceHi)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
                SmallButton("Додати") { onAdd(text) }
            }
        },
        onClick = null,
    )
}

@Composable
private fun InfoRow(title: String, hint: String) {
    RowShell(title, hint, trailing = {}, onClick = null)
}
