package ua.play.tv.data.source

import ua.play.tv.BuildConfig

/**
 * Реєстрація джерел. Викликається один раз при старті застосунку (UaPlayApp.onCreate).
 *
 * Приклад свого джерела:
 *
 *   class MySource : StreamSource {
 *       override val name = "Моє джерело"
 *       override suspend fun resolve(request: ResolveRequest): List<StreamOption> {
 *           // знайдіть відео за request.title / request.tmdbId / request.imdbId
 *           return listOf(
 *               StreamOption(
 *                   sourceName = name, label = "1080p", voice = "Дубльований",
 *                   height = 1080, url = "https://.../master.m3u8",
 *               )
 *           )
 *       }
 *   }
 *
 * і тут:  SourceRegistry.register(MySource())
 */
fun registerSources() {
    // SourceRegistry.register(MySource())

    // Тестове джерело лише для debug-збірки, щоб перевірити плеєр до підключення справжніх джерел.
    if (BuildConfig.DEBUG) {
        SourceRegistry.register(DemoSource())
    }
}

/** Публічні тестові відео з тестового набору ExoPlayer. Видаліть, коли підключите свої джерела. */
class DemoSource : StreamSource {
    override val name = "Демо (тільки debug)"

    override suspend fun resolve(request: ResolveRequest): List<StreamOption> = listOf(
        StreamOption(
            sourceName = name,
            label = "Тест 720p",
            voice = "Оригінал",
            height = 720,
            url = "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4",
        ),
        StreamOption(
            sourceName = name,
            label = "Тест 1080p",
            voice = "Оригінал",
            height = 1080,
            url = "https://storage.googleapis.com/exoplayer-test-media-1/mp4/android-screens-10s.mp4",
        ),
    )
}
