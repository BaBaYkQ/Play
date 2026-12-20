package ua.play.tv.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "uaplay_settings")

data class AppSettings(
    val autoNext: Boolean = true,
    val rememberTracks: Boolean = true,
    val skipIntroButton: Boolean = true,
    val seekStepSec: Int = 10,
    val resume: Boolean = true,
    val showEndTime: Boolean = false,
    val preferUkrainian: Boolean = true,
    /** "auto" | "1080" | "720" */
    val quality: String = "auto",
    val lastAudioLang: String = "",
    /** "off" або код мови, наприклад "uk" */
    val lastSubLang: String = "off",
    val tmdbKey: String = "",
)

class SettingsStore(private val context: Context) {

    object Keys {
        val ADDONS = stringPreferencesKey("addons_json")
        val TMDB_KEY = stringPreferencesKey("tmdb_key")
        val AUTO_NEXT = booleanPreferencesKey("auto_next")
        val REMEMBER_TRACKS = booleanPreferencesKey("remember_tracks")
        val SKIP_INTRO = booleanPreferencesKey("skip_intro_button")
        val SEEK_STEP = intPreferencesKey("seek_step_sec")
        val RESUME = booleanPreferencesKey("resume")
        val SHOW_END_TIME = booleanPreferencesKey("show_end_time")
        val PREFER_UA = booleanPreferencesKey("prefer_ukrainian")
        val QUALITY = stringPreferencesKey("quality")
        val LAST_AUDIO = stringPreferencesKey("last_audio_lang")
        val LAST_SUB = stringPreferencesKey("last_sub_lang")
    }

    val flow: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            autoNext = p[Keys.AUTO_NEXT] ?: true,
            rememberTracks = p[Keys.REMEMBER_TRACKS] ?: true,
            skipIntroButton = p[Keys.SKIP_INTRO] ?: true,
            seekStepSec = p[Keys.SEEK_STEP] ?: 10,
            resume = p[Keys.RESUME] ?: true,
            showEndTime = p[Keys.SHOW_END_TIME] ?: false,
            preferUkrainian = p[Keys.PREFER_UA] ?: true,
            quality = p[Keys.QUALITY] ?: "auto",
            lastAudioLang = p[Keys.LAST_AUDIO] ?: "",
            lastSubLang = p[Keys.LAST_SUB] ?: "off",
            tmdbKey = p[Keys.TMDB_KEY] ?: "",
        )
    }

    /** Ключ TMDB, який користувач ввів у налаштуваннях. */
    val addonsJson: Flow<String> = context.dataStore.data.map { it[Keys.ADDONS] ?: "[]" }

    val tmdbKey: Flow<String> = context.dataStore.data.map { it[Keys.TMDB_KEY] ?: "" }

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }
}

/** Поточний ключ TMDB: введений у застосунку має пріоритет над вбудованим у збірку. */
object TmdbKey {
    @Volatile
    var value: String = ua.play.tv.BuildConfig.TMDB_API_KEY

    fun apply(userKey: String) {
        value = userKey.trim().ifBlank { ua.play.tv.BuildConfig.TMDB_API_KEY }
    }

    val isSet: Boolean get() = value.isNotBlank()
}
