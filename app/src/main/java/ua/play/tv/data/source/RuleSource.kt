package ua.play.tv.data.source

import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import ua.play.tv.domain.MediaType

/**
 * Джерело-парсер: правило у JSON описує кроки «відкрити сторінку → витягнути регуляркою посилання»,
 * а в кінці — сторінку, де лежить пряме посилання на відео (mp4/m3u8).
 *
 * Приклад:
 * {
 *   "name": "Моє джерело",
 *   "steps": [
 *     {"url": "https://site.example/search?q={title}", "regex": "href=\"(/film/[0-9]+)\"", "save": "page"}
 *   ],
 *   "stream": {"url": "{page}", "regex": "(https?:[^\"']+\\.m3u8[^\"']*)", "voice": "Дубльований"}
 * }
 * У url можна використовувати: {title} {original_title} {year} {imdb} {tmdb} {season} {episode},
 * а також змінні, збережені попередніми кроками ({page} тощо).
 */
@Serializable
data class RuleStep(val url: String, val regex: String, val save: String = "link")

@Serializable
data class RuleStream(
    val url: String,
    val regex: String,
    val voice: String? = null,
    val label: String? = null,
)

@Serializable
data class RuleDef(
    val name: String,
    val steps: List<RuleStep> = emptyList(),
    val stream: RuleStream,
    val headers: Map<String, String> = emptyMap(),
)

class RuleSource(private val rule: RuleDef, private val http: OkHttpClient) : StreamSource {
    override val name: String = rule.name

    override suspend fun resolve(request: ResolveRequest): List<StreamOption> = withContext(Dispatchers.IO) {
        fun enc(s: String?) = URLEncoder.encode(s.orEmpty(), "UTF-8")
        // Вбудовані змінні підставляються закодованими, збережені кроками — як є.
        val builtin = mapOf(
            "title" to enc(request.title),
            "original_title" to enc(request.originalTitle ?: request.title),
            "year" to request.year.take(4),
            "imdb" to request.imdbId.orEmpty(),
            "tmdb" to request.tmdbId.toString(),
            "season" to (request.season ?: 1).toString(),
            "episode" to (request.episode ?: 1).toString(),
        )
        val saved = HashMap<String, String>()
        fun subst(t: String): String {
            var out = t
            builtin.forEach { (k, v) -> out = out.replace("{$k}", v) }
            saved.forEach { (k, v) -> out = out.replace("{$k}", v) }
            return out
        }

        var base: String? = null
        for (step in rule.steps) {
            val url = absolute(base, subst(step.url))
            val body = fetch(url, base)
            val m = Regex(step.regex, setOf(RegexOption.IGNORE_CASE)).find(body) ?: return@withContext emptyList()
            saved[step.save] = (m.groupValues.getOrNull(1) ?: m.value).replace("\\/", "/")
            base = url
        }

        val pageUrl = absolute(base, subst(rule.stream.url))
        val body = fetch(pageUrl, base)
        val urls = Regex(rule.stream.regex, setOf(RegexOption.IGNORE_CASE)).findAll(body)
            .map { (it.groupValues.getOrNull(1) ?: it.value).replace("\\/", "/").replace("&amp;", "&") }
            .map { absolute(pageUrl, it) }
            .filter { it.startsWith("http") }
            .distinct()
            .take(20)
            .toList()

        val headers = buildMap {
            put("Referer", pageUrl)
            putAll(rule.headers)
        }
        urls.map { u ->
            val h = StreamText.height(u)
            StreamOption(
                sourceName = name,
                label = rule.stream.label ?: (h?.let { "${it}p" } ?: "Потік"),
                voice = rule.stream.voice ?: StreamText.voice(u),
                height = h,
                url = u,
                headers = headers,
            )
        }
    }

    private fun fetch(url: String, referer: String?): String {
        val b = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
        if (referer != null) b.header("Referer", referer)
        rule.headers.forEach { (k, v) -> b.header(k, v) }
        http.newCall(b.build()).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            return resp.body?.string().orEmpty()
        }
    }

    private fun absolute(base: String?, link: String): String = when {
        link.startsWith("http://") || link.startsWith("https://") -> link
        link.startsWith("//") -> "https:$link"
        base != null -> runCatching { URI(base).resolve(link).toString() }.getOrDefault(link)
        else -> link
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): RuleDef {
            val r = json.decodeFromString<RuleDef>(text)
            require(r.name.isNotBlank()) { "У правилі немає name" }
            // Перевіряємо регулярні вирази одразу, щоб помилка була при додаванні, а не при перегляді.
            (r.steps.map { it.regex } + r.stream.regex).forEach { Regex(it) }
            return r
        }
    }
}
