package ua.play.tv.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ua.play.tv.UaPlayApp
import ua.play.tv.data.settings.AppSettings
import ua.play.tv.data.settings.SettingsStore
import ua.play.tv.domain.MediaType
import ua.play.tv.ui.components.uaClickable
import ua.play.tv.ui.containerViewModel
import ua.play.tv.ui.theme.FormFactor
import ua.play.tv.ui.theme.LocalFormFactor
import ua.play.tv.ui.theme.UaColors
import ua.play.tv.ui.theme.fs
import ua.play.tv.ui.theme.isTv
import ua.play.tv.ui.theme.sz

private enum class PlayerMenu(val title: String) {
    AUDIO("Озвучення"),
    SUBTITLES("Субтитри"),
    SOURCES("Джерела"),
    EPISODES("Серії"),
}

private data class TrackOption(val group: Tracks.Group, val index: Int, val label: String, val selected: Boolean, val language: String?)

/**
 * Плеєр. Керування:
 *  • ТВ (пульт): OK показує/ховає панель і ставить паузу, ←/→ перемотка, ↑/↓ навігація по кнопках,
 *    кнопки Play/Pause, FF/REW на пульті, Назад закриває меню або виходить.
 *  • Телефон/планшет (дотик): тап показує/ховає панель, подвійний тап по краях перемотує,
 *    повзунок можна тягнути, кнопки великі. Екран переходить у ландшафт і на весь екран.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    type: MediaType,
    id: Int,
    season: Int?,
    episode: Int?,
    voice: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as UaPlayApp).container
    val form = LocalFormFactor.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val vm = containerViewModel<PlayerViewModel>(key = "player:${type.api}:$id:$season:$episode") {
        PlayerViewModel(it, type, id, season, episode, voice)
    }
    val ui by vm.state.collectAsState()
    val settings by container.settings.flow.collectAsState(initial = AppSettings())
    val settingsNow by rememberUpdatedState(settings)
    val uiNow by rememberUpdatedState(ui)

    val player = remember { ExoPlayer.Builder(context).build() }

    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<PlayerMenu?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }

    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }

    fun poke() {
        controlsVisible = true
        interaction++
    }

    fun seekBy(deltaMs: Long) {
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, dur))
        hint = (if (deltaMs > 0) "+" else "−") + abs(deltaMs / 1000) + " с"
        poke()
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
        poke()
    }

    // Повний екран, ландшафт на телефоні/планшеті, екран не гасне.
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        if (!form.isTv) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (!form.isTv) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            view.keepScreenOn = false
        }
    }

    // Слухач плеєра
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) {
                    val u = uiNow
                    if (settingsNow.autoNext && u.hasNext) {
                        vm.saveProgress(player.duration, player.duration)
                        vm.nextEpisode()
                    } else {
                        controlsVisible = true
                    }
                }
            }

            override fun onTracksChanged(t: Tracks) {
                tracks = t
            }

            override fun onPlayerError(error: PlaybackException) {
                val u = uiNow
                if (u.selected + 1 < u.options.size) {
                    hint = "Джерело не відповіло, пробуємо наступне"
                    vm.selectOption(u.selected + 1, player.currentPosition)
                } else {
                    playerError = error.message ?: "Помилка відтворення"
                    controlsVisible = true
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            vm.saveProgress(player.currentPosition, player.duration)
            player.release()
        }
    }

    // Бажана мова доріжок із налаштувань
    LaunchedEffect(settings.rememberTracks, settings.preferUkrainian, settings.lastAudioLang) {
        val params = player.trackSelectionParameters.buildUpon()
        val audio = when {
            settings.rememberTracks && settings.lastAudioLang.isNotEmpty() -> settings.lastAudioLang
            settings.preferUkrainian -> "uk"
            else -> null
        }
        if (audio != null) params.setPreferredAudioLanguage(audio)
        val sub = settings.lastSubLang
        if (settings.rememberTracks && sub != "off") {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(sub)
        } else {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        }
        player.trackSelectionParameters = params.build()
    }

    // Завантаження відео при зміні потоку/серії
    LaunchedEffect(ui.mediaToken) {
        val option = ui.options.getOrNull(ui.selected)
        if (option == null) {
            player.stop()
            return@LaunchedEffect
        }
        playerError = null
        val dataSource = OkHttpDataSource.Factory(container.okHttp).setDefaultRequestProperties(option.headers)
        val subtitles = option.subtitles.map {
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url))
                .setMimeType(it.mimeType)
                .setLanguage(it.language)
                .setLabel(it.label)
                .build()
        }
        val item = MediaItem.Builder().setUri(option.url).setSubtitleConfigurations(subtitles).build()
        player.setMediaSource(DefaultMediaSourceFactory(dataSource).createMediaSource(item))
        player.prepare()
        if (ui.resumeMs > 0) player.seekTo(ui.resumeMs)
        player.playWhenReady = true
    }

    // Позиція, тривалість, періодичне збереження прогресу (кожні ~10 с)
    LaunchedEffect(player) {
        var tick = 0
        while (true) {
            position = player.currentPosition
            duration = player.duration.takeIf { it > 0 } ?: 0L
            if (player.isPlaying && ++tick % 20 == 0) vm.saveProgress(position, duration)
            delay(500)
        }
    }

    // Автоприховування панелі
    LaunchedEffect(controlsVisible, isPlaying, menu, interaction) {
        if (controlsVisible && isPlaying && menu == null) {
            delay(4000)
            controlsVisible = false
        }
    }
    LaunchedEffect(hint) {
        if (hint != null) {
            delay(1200)
            hint = null
        }
    }

    // Фокус пульта: на кнопці Play, коли панель видно, і на корені, коли сховано.
    LaunchedEffect(controlsVisible, menu) {
        if (!form.isTv || menu != null) return@LaunchedEffect
        delay(60)
        runCatching { if (controlsVisible) playFocus.requestFocus() else rootFocus.requestFocus() }
    }

    BackHandler(enabled = menu != null) { menu = null }

    val seekStep = settings.seekStepSec * 1000L
    val option = ui.options.getOrNull(ui.selected)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Медіаклавіші працюють завжди
                when (ev.key) {
                    Key.Back -> return@onPreviewKeyEvent false
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { togglePlay(); return@onPreviewKeyEvent true }
                    Key.MediaFastForward -> { seekBy(seekStep); return@onPreviewKeyEvent true }
                    Key.MediaRewind -> { seekBy(-seekStep); return@onPreviewKeyEvent true }
                    Key.MediaNext -> { if (ui.hasNext) vm.nextEpisode(); return@onPreviewKeyEvent true }
                    else -> {}
                }
                if (menu != null) return@onPreviewKeyEvent false
                if (!controlsVisible) {
                    // Панель сховано: стрілки перемотують, OK ставить паузу
                    when (ev.key) {
                        Key.DirectionLeft -> seekBy(-seekStep)
                        Key.DirectionRight -> seekBy(seekStep)
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> togglePlay()
                        else -> poke()
                    }
                    true
                } else {
                    poke()
                    false
                }
            }
            .pointerInput(seekStep) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        interaction++
                    },
                    onDoubleTap = { offset ->
                        if (offset.x < size.width / 2f) seekBy(-seekStep) else seekBy(seekStep)
                    },
                )
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).also { pv ->
                    pv.useController = false
                    pv.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    pv.setBackgroundColor(AndroidColor.BLACK)
                    pv.isFocusable = false
                    pv.isFocusableInTouchMode = false
                    pv.player = player
                }
            },
        )

        if (buffering || ui.loading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(sz(44f)), color = UaColors.Accent)
        }

        hint?.let {
            Text(
                it,
                color = UaColors.Text,
                fontSize = fs(18f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(UaColors.Scrim)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        // Кнопка «Пропустити заставку» (лише якщо джерело дало межі заставки)
        val intro: Long? = option?.let { o ->
            val from = o.introStartMs
            val to = o.introEndMs
            if (settings.skipIntroButton && from != null && to != null && position in from..to) to else null
        }
        if (intro != null) {
            Text(
                "Пропустити заставку",
                color = UaColors.OnAccent,
                fontSize = fs(16f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 32.dp, bottom = sz(150f))
                    .uaClickable(RoundedCornerShape(12.dp)) { player.seekTo(intro) }
                    .background(Color.White)
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            )
        }

        // Немає джерел або помилка
        val message = ui.error ?: playerError ?: if (ui.noSources) {
            "Джерела не підключені або нічого не знайдено для цього тайтлу.\nДодайте StreamSource у файлі Sources.kt."
        } else {
            null
        }
        if (message != null) {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(message, color = UaColors.Text, fontSize = fs(16f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (ui.error != null) {
                    PlayerButton(Icons.Rounded.PlayArrow, "Ще раз", showLabel = true) { vm.start() }
                }
            }
        }

        AnimatedVisibility(visible = controlsVisible || message != null, enter = fadeIn(), exit = fadeOut()) {
            Controls(
                ui = ui,
                settings = settings,
                isPlaying = isPlaying,
                position = position,
                duration = duration,
                playFocus = playFocus,
                form = form,
                hasAudio = audioOptions(tracks).isNotEmpty(),
                hasSubs = true,
                onBack = onBack,
                onTogglePlay = ::togglePlay,
                onSeekBy = ::seekBy,
                onSeekTo = { player.seekTo(it); poke() },
                onNext = { vm.nextEpisode() },
                onMenu = { menu = it; poke() },
            )
        }

        menu?.let { kind ->
            MenuPanel(
                kind = kind,
                ui = ui,
                tracks = tracks,
                onClose = { menu = null },
                onAudio = { o ->
                    selectTrack(player, o)
                    if (settings.rememberTracks) {
                        scope.launch { container.settings.set(SettingsStore.Keys.LAST_AUDIO, o.language.orEmpty()) }
                    }
                },
                onSubtitle = { o ->
                    if (o == null) disableText(player) else selectTrack(player, o)
                    if (settings.rememberTracks) {
                        scope.launch { container.settings.set(SettingsStore.Keys.LAST_SUB, o?.language ?: if (o == null) "off" else "") }
                    }
                },
                onSource = { i ->
                    vm.selectOption(i, player.currentPosition)
                    menu = null
                },
                onEpisode = { s, e ->
                    vm.saveProgress(player.currentPosition, player.duration)
                    vm.selectEpisode(s, e)
                    menu = null
                },
            )
        }
    }
}

// ─────────────────────────── Панель керування ───────────────────────────

@Composable
private fun Controls(
    ui: PlayerUiState,
    settings: AppSettings,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    playFocus: FocusRequester,
    form: FormFactor,
    hasAudio: Boolean,
    hasSubs: Boolean,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onMenu: (PlayerMenu) -> Unit,
) {
    val showLabels = form != FormFactor.PHONE
    val step = settings.seekStepSec * 1000L
    val clock by produceState("", settings.showEndTime, position / 60_000) {
        value = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }
    val endClock = if (settings.showEndTime && duration > 0) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(System.currentTimeMillis() + (duration - position)))
    } else {
        null
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(0.8f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.9f)))))

        // Верх: назад, назва, годинник
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PlayerButton(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", showLabel = false, onClick = onBack)
            Column(Modifier.weight(1f)) {
                Text(ui.title, color = UaColors.Text, fontSize = fs(20f), fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ui.episodeLabel.isNotEmpty()) {
                    Text(ui.episodeLabel, color = Color(0xFFD5DAE6), fontSize = fs(14f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            ui.options.getOrNull(ui.selected)?.let {
                Text(
                    it.label,
                    color = UaColors.Text,
                    fontSize = fs(12f),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            if (form != FormFactor.PHONE) Text(clock, color = Color(0xFFD5DAE6), fontSize = fs(16f), fontWeight = FontWeight.SemiBold)
        }

        // Низ: таймлайн і кнопки
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SeekBar(position, duration, step, onSeekTo = onSeekTo, onSeekBy = onSeekBy)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(position), color = UaColors.Text, fontSize = fs(13f), fontWeight = FontWeight.SemiBold)
                Text(
                    if (duration > 0) "-" + formatTime(duration - position) + (endClock?.let { " · закінчиться о $it" } ?: "") else "",
                    color = Color(0xFFC9CFDD),
                    fontSize = fs(13f),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlayerButton(Icons.Rounded.Replay10, "Назад на ${settings.seekStepSec} с", showLabel = false) { onSeekBy(-step) }
                PlayerButton(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (isPlaying) "Пауза" else "Грати",
                    showLabel = false,
                    primary = true,
                    focusRequester = playFocus,
                    onClick = onTogglePlay,
                )
                PlayerButton(Icons.Rounded.Forward10, "Вперед на ${settings.seekStepSec} с", showLabel = false) { onSeekBy(step) }
                Box(Modifier.weight(1f))
                if (hasAudio) PlayerButton(Icons.Rounded.RecordVoiceOver, PlayerMenu.AUDIO.title, showLabel = showLabels) { onMenu(PlayerMenu.AUDIO) }
                if (hasSubs) PlayerButton(Icons.Rounded.Subtitles, PlayerMenu.SUBTITLES.title, showLabel = showLabels) { onMenu(PlayerMenu.SUBTITLES) }
                if (ui.options.size > 1) PlayerButton(Icons.Rounded.VideoLibrary, PlayerMenu.SOURCES.title, showLabel = showLabels) { onMenu(PlayerMenu.SOURCES) }
                if (ui.seasons.isNotEmpty()) PlayerButton(Icons.Rounded.Menu, PlayerMenu.EPISODES.title, showLabel = showLabels) { onMenu(PlayerMenu.EPISODES) }
                if (ui.hasNext) PlayerButton(Icons.Rounded.SkipNext, "Наступна серія", showLabel = showLabels, onClick = onNext)
            }
        }
    }
}

@Composable
private fun PlayerButton(
    icon: ImageVector,
    label: String,
    showLabel: Boolean,
    primary: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
) {
    val bg = if (primary) UaColors.Accent else Color.White.copy(alpha = 0.14f)
    val fg = if (primary) UaColors.OnAccent else UaColors.Text
    val size = if (primary) sz(52f) else sz(44f)
    Row(
        Modifier
            .uaClickable(if (showLabel) RoundedCornerShape(16.dp) else CircleShape, focusRequester = focusRequester, onClick = onClick)
            .background(bg)
            .then(if (showLabel) Modifier.height(size).padding(horizontal = 16.dp) else Modifier.size(size)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(sz(if (primary) 30f else 24f)))
        if (showLabel) Text(label, color = fg, fontSize = fs(14f), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Таймлайн: фокусується пультом (←/→ перемотка), тягнеться пальцем, тап перескакує до місця. */
@Composable
private fun SeekBar(
    position: Long,
    duration: Long,
    stepMs: Long,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var drag by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableIntStateOf(1) }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val trackHeight = if (focused) 10.dp else 6.dp
    val thumb = if (focused) 24.dp else 16.dp

    Box(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionLeft -> { onSeekBy(-stepMs); true }
                    Key.DirectionRight -> { onSeekBy(stepMs); true }
                    else -> false
                }
            }
            .focusable(interactionSource = source)
            .pointerInput(duration) {
                detectTapGestures { off -> if (duration > 0) onSeekTo((off.x / widthPx * duration).toLong().coerceIn(0L, duration)) }
            }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = (it.x / widthPx).coerceIn(0f, 1f) },
                    onDragEnd = {
                        drag?.let { f -> if (duration > 0) onSeekTo((f * duration).toLong()) }
                        drag = null
                    },
                    onDragCancel = { drag = null },
                ) { change, _ -> drag = (change.position.x / widthPx).coerceIn(0f, 1f) }
            },
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.25f)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(UaColors.Accent))
        }
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset((fraction * widthPx).roundToInt() - thumb.roundToPx() / 2, 0) }
                .size(thumb)
                .clip(CircleShape)
                .background(UaColors.Accent),
        )
    }
}

// ─────────────────────────── Бічна панель меню ───────────────────────────

@Composable
private fun MenuPanel(
    kind: PlayerMenu,
    ui: PlayerUiState,
    tracks: Tracks,
    onClose: () -> Unit,
    onAudio: (TrackOption) -> Unit,
    onSubtitle: (TrackOption?) -> Unit,
    onSource: (Int) -> Unit,
    onEpisode: (Int, Int) -> Unit,
) {
    val form = LocalFormFactor.current
    val first = remember { FocusRequester() }
    LaunchedEffect(kind) {
        delay(80)
        runCatching { first.requestFocus() }
    }
    var season by remember { mutableIntStateOf(ui.season) }

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) }) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(if (form == FormFactor.PHONE) 300.dp else 380.dp)
                .background(UaColors.Surface.copy(alpha = 0.97f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(kind.title, color = UaColors.Text, fontSize = fs(22f), fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 6.dp))
            when (kind) {
                PlayerMenu.AUDIO -> {
                    val list = audioOptions(tracks)
                    if (list.isEmpty()) MenuEmpty("Доріжок озвучення немає")
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(list.size) { i -> MenuRow(list[i].label, list[i].selected, if (i == 0) first else null) { onAudio(list[i]) } }
                    }
                }
                PlayerMenu.SUBTITLES -> {
                    val list = subtitleOptions(tracks)
                    val anySelected = list.any { it.selected }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { MenuRow("Вимкнено", !anySelected, first) { onSubtitle(null) } }
                        items(list.size) { i -> MenuRow(list[i].label, list[i].selected, null) { onSubtitle(list[i]) } }
                    }
                    if (list.isEmpty()) MenuEmpty("Джерело не надало субтитрів")
                }
                PlayerMenu.SOURCES -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ui.options.size) { i ->
                        val o = ui.options[i]
                        val text = listOfNotNull(o.sourceName, o.voice, o.label).joinToString(" · ")
                        MenuRow(text, i == ui.selected, if (i == 0) first else null) { onSource(i) }
                    }
                }
                PlayerMenu.EPISODES -> {
                    if (ui.seasons.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ui.seasons) { s ->
                                Text(
                                    "Сезон ${s.number}",
                                    color = if (s.number == season) UaColors.OnAccent else UaColors.Text,
                                    fontSize = fs(13f),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .uaClickable(CircleShape) { season = s.number; onEpisode(s.number, 1) }
                                        .background(if (s.number == season) UaColors.Accent else UaColors.SurfaceHi)
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ui.episodes.size) { i ->
                            val e = ui.episodes[i]
                            val current = e.season == ui.season && e.number == ui.episode
                            MenuRow("${e.number}. ${e.title}", current, if (i == 0) first else null) { onEpisode(e.season, e.number) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(text: String, selected: Boolean, focusRequester: FocusRequester?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .uaClickable(RoundedCornerShape(14.dp), focusScale = 1.02f, focusRequester = focusRequester, onClick = onClick)
            .background(if (selected) UaColors.Accent else UaColors.SurfaceHi)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = UaColors.OnAccent, modifier = Modifier.size(sz(20f)))
        Text(
            text,
            color = if (selected) UaColors.OnAccent else UaColors.Text,
            fontSize = fs(15f),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuEmpty(text: String) {
    Text(text, color = UaColors.TextDim, fontSize = fs(14f))
}

// ─────────────────────────── Доріжки й допоміжні функції ───────────────────────────

private fun audioOptions(tracks: Tracks): List<TrackOption> = optionsOf(tracks, C.TRACK_TYPE_AUDIO)

private fun subtitleOptions(tracks: Tracks): List<TrackOption> = optionsOf(tracks, C.TRACK_TYPE_TEXT)

private fun optionsOf(tracks: Tracks, type: Int): List<TrackOption> =
    tracks.groups.filter { it.type == type }.flatMap { g ->
        (0 until g.length).filter { g.isTrackSupported(it) }.map { i ->
            val f = g.getTrackFormat(i)
            TrackOption(g, i, trackLabel(f, i, type), g.isTrackSelected(i), f.language?.takeIf { it != "und" })
        }
    }

private fun trackLabel(f: Format, index: Int, type: Int): String {
    val lang = f.language?.takeIf { it != "und" }?.let { code ->
        Locale(code).getDisplayLanguage(Locale("uk")).replaceFirstChar { c -> c.uppercase() }
    }
    val base = f.label ?: lang ?: "Доріжка ${index + 1}"
    val channels = if (type == C.TRACK_TYPE_AUDIO) {
        when (f.channelCount) {
            6 -> "5.1"
            8 -> "7.1"
            2 -> "Стерео"
            1 -> "Моно"
            else -> null
        }
    } else {
        null
    }
    return if (channels != null) "$base · $channels" else base
}

private fun selectTrack(player: ExoPlayer, option: TrackOption) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(option.group.type, false)
        .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.index))
        .build()
}

private fun disableText(player: ExoPlayer) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        .build()
}

private fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
