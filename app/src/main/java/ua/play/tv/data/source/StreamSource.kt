package ua.play.tv.data.source

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import ua.play.tv.domain.MediaType

/**
 * ТОЧКА РОЗШИРЕННЯ: сюди підключаються джерела відео.
 *
 * Каталог (постери, описи, рейтинги, актори, серії) повністю з TMDB, а відео береться з джерел.
 * Щоб додати своє джерело:
 *   1. Створіть клас, що реалізує [StreamSource].
 *   2. Зареєструйте його у [registerSources] (файл Sources.kt).
 * Все решту (екран фільму, вибір озвучення, плеєр, меню джерел) уже працює з [StreamOption].
 */
interface StreamSource {
    /** Назва, яку бачить користувач у меню «Джерела». */
    val name: String

    /** Повертає всі знайдені потоки для тайтлу. Порожній список означає «нічого не знайдено». */
    suspend fun resolve(request: ResolveRequest): List<StreamOption>
}

data class ResolveRequest(
    val type: MediaType,
    val tmdbId: Int,
    val title: String,
    val originalTitle: String?,
    val year: String,
    val imdbId: String?,
    /** Лише для серіалів. */
    val season: Int?,
    val episode: Int?,
)

data class SubtitleTrack(
    val url: String,
    /** Код мови, наприклад "uk" або "en". */
    val language: String,
    val label: String,
    /** MIME-тип: "application/x-subrip" (srt), "text/vtt" тощо. */
    val mimeType: String = "application/x-subrip",
)

data class StreamOption(
    val sourceName: String,
    /** Підпис для меню, наприклад «1080p». */
    val label: String,
    /** Озвучення, наприклад «Дубльований», «Багатоголосий». null, якщо озвучення вшите або невідоме. */
    val voice: String? = null,
    /** Висота кадру в пікселях (для автовибору якості). */
    val height: Int? = null,
    /** Пряме посилання на відео: mp4, m3u8 (HLS) або mpd (DASH). */
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    /** Межі заставки в мілісекундах. Якщо задані, у плеєрі з'являється кнопка «Пропустити заставку». */
    val introStartMs: Long? = null,
    val introEndMs: Long? = null,
)

object SourceRegistry {
    private val sources = CopyOnWriteArrayList<StreamSource>()

    fun register(source: StreamSource) {
        sources.add(source)
    }

    /** Аддони за URL: список повністю замінюється при будь-якій зміні в налаштуваннях. */
    @Volatile
    private var addonSources: List<StreamSource> = emptyList()

    fun setAddons(list: List<StreamSource>) {
        addonSources = list
    }

    fun all(): List<StreamSource> = sources.toList() + addonSources

    val count: Int get() = all().size

    /** Опитує всі джерела паралельно, кожне має 15 секунд. Збій одного джерела не ламає решту. */
    suspend fun resolveAll(request: ResolveRequest): List<StreamOption> = coroutineScope {
        all().map { source ->
            async {
                runCatching { withTimeoutOrNull(15_000) { source.resolve(request) } }
                    .getOrNull()
                    .orEmpty()
            }
        }.awaitAll().flatten()
    }
}
