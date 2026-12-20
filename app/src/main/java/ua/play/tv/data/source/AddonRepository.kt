package ua.play.tv.data.source

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import ua.play.tv.data.settings.SettingsStore

@Serializable
data class AddonEntry(val url: String, val name: String, val enabled: Boolean = true, val rule: String? = null)

/** Зберігає список аддонів у DataStore і тримає SourceRegistry в актуальному стані. */
class AddonRepository(
    private val store: SettingsStore,
    private val http: OkHttpClient,
    scope: CoroutineScope,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _addons = MutableStateFlow<List<AddonEntry>>(emptyList())
    val addons: StateFlow<List<AddonEntry>> = _addons

    init {
        scope.launch {
            store.addonsJson.collect { raw ->
                val list = runCatching { json.decodeFromString<List<AddonEntry>>(raw) }.getOrDefault(emptyList())
                _addons.value = list
                SourceRegistry.setAddons(
                    list.filter { it.enabled }.mapNotNull { e ->
                        if (e.rule != null) {
                            runCatching { RuleSource(RuleSource.parse(e.rule), http) }.getOrNull()
                        } else {
                            AddonSource(e.url, e.name, http)
                        }
                    },
                )
            }
        }
    }

    private suspend fun save(list: List<AddonEntry>) {
        store.set(SettingsStore.Keys.ADDONS, json.encodeToString(list))
    }

    /** Повертає null при успіху або текст помилки. */
    suspend fun add(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.startsWith("{")) return addRule(trimmed)
        val base = try {
            AddonApi.normalize(input)
        } catch (e: Exception) {
            return e.message ?: "Некоректне посилання"
        }
        if (_addons.value.any { it.url == base }) return "Цей аддон уже додано"
        val m = try {
            AddonApi.manifest(http, base)
        } catch (e: Exception) {
            // Може, це посилання на файл із правилом парсера?
            val asRule = runCatching { AddonApi.getText(http, input.trim()) }.getOrNull()
            if (asRule != null && asRule.trimStart().startsWith("{") && asRule.contains("\"stream\"")) return addRule(asRule)
            return "Не вдалося завантажити manifest.json: ${e.message ?: "помилка мережі"}"
        }
        if (!m.hasStreams) return "Цей аддон не віддає потоки відео"
        save(_addons.value + AddonEntry(base, m.name))
        return null
    }

    private suspend fun addRule(text: String): String? {
        val def = try {
            RuleSource.parse(text)
        } catch (e: Exception) {
            return "Помилка в правилі: ${e.message?.take(120)}"
        }
        val id = "rule:${def.name}"
        if (_addons.value.any { it.url == id }) return "Парсер з такою назвою вже додано"
        save(_addons.value + AddonEntry(id, def.name, rule = text))
        return null
    }

    suspend fun remove(url: String) = save(_addons.value.filterNot { it.url == url })

    suspend fun toggle(url: String) =
        save(_addons.value.map { if (it.url == url) it.copy(enabled = !it.enabled) else it })
}
