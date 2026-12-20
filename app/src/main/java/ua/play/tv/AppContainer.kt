package ua.play.tv

import android.content.Context
import androidx.room.Room
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import ua.play.tv.data.local.AppDatabase
import ua.play.tv.data.local.LibraryRepository
import ua.play.tv.data.settings.SettingsStore
import ua.play.tv.data.source.AddonRepository
import ua.play.tv.data.settings.TmdbKey
import ua.play.tv.data.tmdb.TmdbApi
import ua.play.tv.data.tmdb.TmdbRepository

/** Ручний DI: усе, що потрібно ViewModel-ям, живе тут. */
class AppContainer(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** Спільний HTTP-клієнт: TMDB і завантаження відео в плеєрі. */
    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            }
        }
        .build()

    private val tmdbClient: OkHttpClient = okHttp.newBuilder()
        .addInterceptor { chain ->
            val original = chain.request()
            val url = original.url.newBuilder()
                .addQueryParameter("api_key", TmdbKey.value)
                .addQueryParameter("language", "uk-UA")
                .build()
            chain.proceed(original.newBuilder().url(url).build())
        }
        .build()

    private val tmdbApi: TmdbApi = Retrofit.Builder()
        .baseUrl("https://api.themoviedb.org/3/")
        .client(tmdbClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TmdbApi::class.java)

    val tmdb = TmdbRepository(tmdbApi)

    private val database: AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "uaplay.db").build()

    /** Для задач, що мають пережити закриття екрана (наприклад, збереження прогресу перегляду). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val library = LibraryRepository(database)
    val addons: AddonRepository by lazy { AddonRepository(settings, okHttp, appScope) }
    val settings = SettingsStore(context).also { store ->
        // Підхоплюємо збережений ключ ще до першого запиту, далі стежимо за змінами.
        TmdbKey.apply(kotlinx.coroutines.runBlocking { store.tmdbKey.first() })
        appScope.launch { store.tmdbKey.collect { TmdbKey.apply(it) } }
    }
}
