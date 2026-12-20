package ua.play.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import ua.play.tv.AppContainer
import ua.play.tv.BuildConfig
import ua.play.tv.UaPlayApp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun errorText(e: Throwable): String {
    if (e is CancellationException) throw e
    if (!ua.play.tv.data.settings.TmdbKey.isSet) {
        return "Потрібен ключ TMDB (безкоштовний). Налаштування → Джерела → вставте ключ, потім «Спробувати ще раз»."
    }
    return when (e) {
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException ->
            "Немає зʼєднання з інтернетом."
        is retrofit2.HttpException -> if (e.code() == 401) "TMDB відхилив ключ (401). Перевірте ключ у Налаштування → Джерела." else "Помилка сервера: ${e.code()}"
        else -> e.message ?: "Щось пішло не так."
    }
}

/** ViewModel з доступом до AppContainer. */
@Composable
inline fun <reified VM : ViewModel> containerViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val app = LocalContext.current.applicationContext as UaPlayApp
    return viewModel(
        key = key,
        factory = viewModelFactory { initializer { create(app.container) } },
    )
}
