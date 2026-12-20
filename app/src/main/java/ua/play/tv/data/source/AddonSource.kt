package ua.play.tv.data.source

import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import ua.play.tv.domain.MediaType

/**
 * Джерело за протоколом Stremio-аддонів: GET {base}/stream/{movie|series}/{imdb[:сезон:серія]}.json.
 * Аддон повертає список потоків; ми беремо лише ті, що мають пряме http(s)-посилання на відео.
 */
class AddonSource(
    val baseUrl: String,
    override val name: String,
    private val http: OkHttpClient,
) : StreamSource {

    override suspend fun resolve(request: ResolveRequest): List<StreamOption> {
        val imdb = request.imdbId?.takeIf { it.isNotBlank() } ?: return emptyList()
        val (kind, id) = when (request.type) {
            MediaType.MOVIE -> "movie" to imdb
            MediaType.TV -> "series" to "$imdb:${request.season ?: 1}:${request.episode ?: 1}"
        }
        val root = AddonApi.getJson(http, "$baseUrl/stream/$kind/$id.json").jsonObject
        val streams = (root["streams"] as? JsonArray) ?: return emptyList()
        return streams.mapNotNull { parseStream(it) }
    }

    private fun parseStream(el: JsonElement): StreamOption? {
        val o = el as? JsonObject ?: return null
        val url = o["url"]?.jsonPrimitive?.contentOrNull ?: return null
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null

        val rawName = o["name"].str()
        val rawTitle = o["title"].str()
        val desc = o["description"].str()
        val text = listOf(rawName, rawTitle, desc).joinToString(" ")

        val height = StreamText.height(text)
        val voice = StreamText.voice(text)
        val firstLine = (rawName.ifBlank { rawTitle.ifBlank { desc } }).lines().firstOrNull().orEmpty().trim()
        val label = listOfNotNull(height?.let { "${it}p" }, firstLine.takeIf { it.isNotBlank() && !it.contains("${height}p") })
            .joinToString(" · ")
            .ifBlank { "Потік" }
            .take(48)

        val headers = (o["behaviorHints"] as? JsonObject)
            ?.get("proxyHeaders")?.let { it as? JsonObject }
            ?.get("request")?.let { it as? JsonObject }
            ?.mapNotNull { (k, v) -> v.jsonPrimitive.contentOrNull?.let { k to it } }
            ?.toMap()
            .orEmpty()

        val subs = (o["subtitles"] as? JsonArray).orEmpty().mapNotNull { s ->
            val so = s as? JsonObject ?: return@mapNotNull null
            val su = so["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val lang = so["lang"].str().ifBlank { "und" }
            SubtitleTrack(
                url = su,
                language = StreamText.lang2(lang),
                label = lang.uppercase(),
                mimeType = if (su.substringBefore('?').endsWith(".vtt")) "text/vtt" else "application/x-subrip",
            )
        }

        return StreamOption(
            sourceName = name,
            label = label,
            voice = voice,
            height = height,
            url = url,
            headers = headers,
            subtitles = subs,
        )
    }

    private fun JsonElement?.str(): String = (this as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull.orEmpty()
}

/** Визначення якості та озвучення з тексту назви потоку. */
object StreamText {
    fun height(text: String): Int? {
        val t = text.lowercase()
        return when {
            Regex("2160p?|\\b4k\\b|uhd").containsMatchIn(t) -> 2160
            Regex("1080p?|fhd|full ?hd").containsMatchIn(t) -> 1080
            Regex("\\b720p?\\b|\\bhd\\b").containsMatchIn(t) -> 720
            Regex("\\b480p?\\b|\\bsd\\b").containsMatchIn(t) -> 480
            Regex("\\b360p?\\b").containsMatchIn(t) -> 360
            else -> null
        }
    }

    fun voice(text: String): String? {
        val t = text.lowercase()
        val ua = Regex("укр|\\bukr|\\bua\\b|🇺🇦|ukrain").containsMatchIn(t)
        return when {
            Regex("дубл|\\bdub").containsMatchIn(t) -> if (ua) "Дубльований (UA)" else "Дубльований"
            Regex("багатоголос|multi ?voice|\\bmvo\\b").containsMatchIn(t) -> if (ua) "Багатоголосий (UA)" else "Багатоголосий"
            Regex("двоголос|\\bdvo\\b").containsMatchIn(t) -> "Двоголосий"
            Regex("одноголос|\\bvo\\b").containsMatchIn(t) -> "Одноголосий"
            Regex("original|оригінал|\\borig\\b").containsMatchIn(t) -> "Оригінал"
            ua -> "Українська"
            Regex("рос|\\brus\\b|🇷🇺").containsMatchIn(t) -> "Російська"
            else -> null
        }
    }

    fun lang2(code: String): String = when (code.lowercase()) {
        "ukr", "uk", "ukrainian" -> "uk"
        "eng", "en", "english" -> "en"
        "rus", "ru", "russian" -> "ru"
        "pol", "pl" -> "pl"
        else -> code.lowercase().take(3)
    }
}

object AddonApi {
    /** Приводить введене посилання до бази аддона: без manifest.json і кінцевого слеша, stremio:// → https://. */
    fun normalize(input: String): String {
        var u = input.trim()
        if (u.startsWith("stremio://")) u = "https://" + u.removePrefix("stremio://")
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        u = u.substringBefore('?').removeSuffix("/manifest.json").trimEnd('/')
        require(runCatching { URI(u).host }.getOrNull() != null) { "Некоректне посилання" }
        return u
    }

    suspend fun getJson(http: OkHttpClient, url: String): JsonElement = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "Сервер відповів ${resp.code}" }
            Json.parseToJsonElement(resp.body?.string().orEmpty())
        }
    }

    suspend fun getText(http: OkHttpClient, url: String): String = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            check(resp.isSuccessful) { "Сервер відповів ${resp.code}" }
            resp.body?.string().orEmpty()
        }
    }

    data class Manifest(val name: String, val hasStreams: Boolean)

    suspend fun manifest(http: OkHttpClient, base: String): Manifest {
        val o = getJson(http, "$base/manifest.json").jsonObject
        val name = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: URI(base).host
        val res = o["resources"] as? JsonArray
        val hasStreams = res == null || res.any {
            (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull == "stream" ||
                (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull == "stream"
        }
        return Manifest(name, hasStreams)
    }
}
