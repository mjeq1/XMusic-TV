package com.xmusic.ui.tv.player

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.xmusic.data.LikeState
import com.xmusic.data.model.LikeStatus
import com.xmusic.data.settings.AppSettings
import com.xmusic.data.settings.TvSettings
import com.xmusic.playback.PlayerState
import com.xmusic.playback.toggleAutoplay
import com.xmusic.playback.toggleShuffle
import com.xmusic.ui.MainViewModel
import com.xmusic.ui.tv.dialogs.TvSongActionMenuDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the transport stays up after the last key press. */
private const val ControlsTimeoutMs = 8_000L

/** One D-pad press on the scrubber. */
private const val ScrubStepMs = 10_000L

/** How long the scrubber waits for more presses before it actually seeks. */
private const val ScrubCommitDelayMs = 650L

private enum class PlayerSheet { Menu }

/**
 * Now Playing, as Apple Music has it on Apple TV.
 *
 * The screen is the song: the artwork-coloured backdrop, the cover and — when
 * there are lyrics — the lyrics beside it. The transport (title, buttons and
 * scrubber) rises on any press and steps away after a few idle seconds. Down
 * from the scrubber opens Up Next. Back closes Up Next, then the transport,
 * then the player.
 *
 * The playhead is read only inside [TvScrubber]'s draw pass and its once-a-second
 * time labels, so playback ticks recompose nothing else on this screen.
 */
@Composable
fun TvNowPlayingScreen(
    viewModel: MainViewModel,
    mediaController: MediaController?,
    playerState: PlayerState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val song = playerState.song
    if (song == null) {
        BackHandler(onBack = onBack)
        TvNothingPlaying(onBrowse = onBack, modifier = modifier)
        return
    }

    val scope = rememberCoroutineScope()
    val isPlaying = playerState.isPlaying

    // Keep the TV awake (no screensaver) while a song plays on this screen.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(isPlaying) {
        view.keepScreenOn = isPlaying
        onDispose { view.keepScreenOn = false }
    }
    val position = playerState.position
    val durationMs = playerState.durationMs

    val rawLyrics by viewModel.lyrics.collectAsState()
    val lyricsChecked by viewModel.lyricsChecked.collectAsState()
    // Spanish under each original line: the English stays the main line and
    // drives the sweep, and the cleaned-down Spanish rides underneath it.
    // Falls back to the raw lyrics when translation is unavailable or the
    // song is already in Spanish.
    var lyrics by remember(song.videoId) { mutableStateOf<List<com.xmusic.data.lyrics.LyricLine>?>(null) }
    var subLyrics by remember(song.videoId) { mutableStateOf<List<com.xmusic.data.lyrics.LyricLine>?>(null) }
    LaunchedEffect(rawLyrics, song.videoId) {
        val source = rawLyrics
        if (source.isNullOrEmpty()) { lyrics = source; subLyrics = null; return@LaunchedEffect }
        lyrics = source
        subLyrics = null
        val result = com.xmusic.data.lyrics.LyricsTranslation.translate(
            trackId = song.videoId,
            lines = source,
            targetLanguageTag = "es",
        )
        subLyrics = when (result) {
            is com.xmusic.data.lyrics.LyricsTranslation.Result.Translated ->
                result.lines.mapIndexed { index, translated ->
                    val original = source.getOrElse(index) { translated }
                    translated.cleanSpanishLine().copy(
                        background = original.background?.let { backing ->
                            translated.background?.cleanSpanishLine()?.copy(background = null)
                                ?: backing.copy(text = backing.text.cleanSpanishLineText(), words = emptyList(), background = null)
                        },
                    )
                }.takeIf { lines -> lines.any { it.text.isNotBlank() && it.text != source.getOrNull(lines.indexOf(it))?.text } }
            else -> null
        }
    }
    val likeOverrides by LikeState.overrides.collectAsState()
    val isLiked = likeOverrides[song.videoId] == LikeStatus.LIKE
    val shuffle by com.xmusic.playback.QueueShuffle.enabled.collectAsState()
    val autoplay by AppSettings.autoplay.collectAsState()
    val playerStyle by TvSettings.tvPlayerStyle.collectAsState()

    LaunchedEffect(song.videoId, durationMs) {
        viewModel.loadLyrics(
            videoId = song.videoId,
            title = song.title,
            artist = song.artist,
            durationMs = durationMs.coerceAtLeast(0L),
            album = song.albumName,
        )
    }

    var lyricsHidden by rememberSaveable { mutableStateOf(false) }
    val hasLyrics = !lyrics.isNullOrEmpty()
    val showLyrics = hasLyrics && !lyricsHidden

    var controlsVisible by remember { mutableStateOf(true) }
    var upNextOpen by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var lastInput by remember { mutableLongStateOf(0L) }
    var flash by remember { mutableStateOf<TvFlash?>(null) }
    var flashTick by remember { mutableIntStateOf(0) }
    // A scrub in progress: where the playhead will go once the presses stop.
    var scrubTarget by remember { mutableStateOf<Long?>(null) }
    var scrubJob by remember { mutableStateOf<Job?>(null) }

    val stageFocus = remember { FocusRequester() }
    val scrubberFocus = remember { FocusRequester() }
    // The transport's own walk: the action buttons, then the scrubber, then the
    // queue's shuffle row, then its songs — and back up the same way.
    val actionsFocus = remember { FocusRequester() }
    val shuffleFocus = remember { FocusRequester() }
    var pendingQueueFocus by remember { mutableStateOf(false) }

    val togglePlay: () -> Unit = {
        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
    }
    val showFlash: (TvFlash) -> Unit = {
        flash = it
        flashTick++
    }
    val skipNext: () -> Unit = {
        mediaController?.seekToNextMediaItem()
        if (!controlsVisible) showFlash(TvFlash.Next)
    }
    val skipPrevious: () -> Unit = {
        mediaController?.seekToPrevious()
        if (!controlsVisible) showFlash(TvFlash.Previous)
    }
    val commitScrub: () -> Unit = {
        scrubJob?.cancel()
        scrubTarget?.let { mediaController?.seekTo(it) }
        scrubTarget = null
    }
    val scrubBy: (Long) -> Unit = { delta ->
        val from = scrubTarget ?: position.positionMs
        scrubTarget = (from + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
        scrubJob?.cancel()
        scrubJob = scope.launch {
            delay(ScrubCommitDelayMs)
            commitScrub()
        }
    }
    val revealControls: () -> Unit = { controlsVisible = true }
    val hideControls: () -> Unit = {
        upNextOpen = false
        controlsVisible = false
    }

    // The transport steps away after a few idle seconds. Up Next steps away
    // too: with it open, an idle timeout hides everything and the stage
    // takes the remote for full-screen playback. The timer restarts on every
    // key press ([lastInput] is bumped by the preview key handler), so any
    // D-pad use keeps the queue on screen.
    // Controls stay visible until the user hides them; auto-hiding on idle
    // was closing the transport right after a song or album was opened.
    LaunchedEffect(controlsVisible, lastInput, sheet, isPlaying, scrubTarget) {
        // no auto-hide
    }
    // Focus follows what's on screen: the scrubber when the transport rises,
    // the stage (which takes the remote's presses) when it goes.
    LaunchedEffect(controlsVisible) {
        delay(60)
        runCatching { if (controlsVisible) scrubberFocus.requestFocus() else stageFocus.requestFocus() }
    }
    // Down on the scrubber opens Up Next and lands on its Shuffle, so the queue
    // reads in one order: scrubber, shuffle row, songs. Closing the queue puts
    // focus back on the scrubber instead of on a card that has just gone away.
    LaunchedEffect(upNextOpen, pendingQueueFocus) {
        if (upNextOpen && pendingQueueFocus) {
            delay(64)
            runCatching { shuffleFocus.requestFocus() }
            pendingQueueFocus = false
        } else if (!upNextOpen && controlsVisible) {
            delay(48)
            runCatching { scrubberFocus.requestFocus() }
        }
    }

    BackHandler(enabled = sheet == null) {
        when {
            upNextOpen -> upNextOpen = false
            controlsVisible -> hideControls()
            else -> onBack()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastInput = System.nanoTime()
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                        togglePlay()
                        if (!controlsVisible) showFlash(if (isPlaying) TvFlash.Pause else TvFlash.Play)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> { mediaController?.play(); true }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> { mediaController?.pause(); true }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> { skipNext(); true }
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { skipPrevious(); true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { revealControls(); scrubBy(ScrubStepMs); true }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { revealControls(); scrubBy(-ScrubStepMs); true }
                    else -> false
                }
            },
    ) {
        TvPlayerBackground(artworkUrl = song.thumbnailUrl, style = playerStyle)

        // The stage: takes the remote while the transport is down. Select or a
        // vertical press brings the transport up; left and right change track.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(stageFocus)
                // With the transport up, the stage must not take focus: Up from
                // the transport would otherwise land on an invisible box.
                .focusProperties { canFocus = !controlsVisible }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || controlsVisible) return@onKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        // OK pauses and resumes without bringing the transport
                        // up; a vertical press still does that.
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            togglePlay()
                            showFlash(if (isPlaying) TvFlash.Pause else TvFlash.Play)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> { revealControls(); true }
                        KeyEvent.KEYCODE_DPAD_LEFT -> { skipPrevious(); true }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> { skipNext(); true }
                        else -> false
                    }
                }
                .focusable(),
        )

        val dim by animateFloatAsState(if (upNextOpen) 0.12f else 1f, tween(280), label = "stageDim")
        TvNowPlayingStage(
            song = song,
            isPlaying = isPlaying,
            position = position,
            lyrics = lyrics.orEmpty(),
            subLines = subLyrics,
            showLyrics = showLyrics,
            lyricsLoading = !lyricsChecked && lyrics == null && !lyricsHidden,
            controlsVisible = controlsVisible,
            onSeek = { mediaController?.seekTo(it) },
            modifier = Modifier.graphicsLayer { alpha = dim },
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(240)) + slideInVertically(tween(320)) { it / 6 },
            exit = fadeOut(tween(320)) + slideOutVertically(tween(320)) { it / 6 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            TvTransport(
                song = song,
                isPlaying = isPlaying,
                isLoading = playerState.isLoading,
                position = position,
                durationMs = durationMs,
                scrubTarget = scrubTarget,
                isLiked = isLiked,
                lyricsAvailable = hasLyrics,
                lyricsOn = showLyrics,
                upNextOpen = upNextOpen,
                scrubberFocus = scrubberFocus,
                actionsFocus = actionsFocus,
                onScrub = scrubBy,
                onSelectOnScrubber = {
                    if (scrubTarget != null) commitScrub() else togglePlay()
                },
                onScrubberUp = { runCatching { actionsFocus.requestFocus() } },
                onTogglePlay = togglePlay,
                onHideControls = hideControls,
                onActionsUp = hideControls,
                onScrubberDown = {
                    if (upNextOpen) {
                        runCatching { shuffleFocus.requestFocus() }
                    } else {
                        upNextOpen = true
                        pendingQueueFocus = true
                    }
                },
                onToggleLike = { viewModel.toggleLike(song) },
                onToggleLyrics = { lyricsHidden = !lyricsHidden },
                onToggleUpNext = {
                    val open = !upNextOpen
                    upNextOpen = open
                    if (open) pendingQueueFocus = true
                },
                onMore = { sheet = PlayerSheet.Menu },
                upNext = {
                    TvUpNext(
                        queue = playerState.queue,
                        currentIndex = playerState.queueIndex,
                        shuffle = shuffle,
                        repeatMode = playerState.repeatMode,
                        autoplay = autoplay,
                        shuffleFocus = shuffleFocus,
                        scrubberFocus = scrubberFocus,
                        onJump = { index ->
                            mediaController?.seekToDefaultPosition(index)
                            mediaController?.play()
                            // The song is chosen: go straight back to the
                            // full-screen player. Up Next and the transport
                            // close, and the stage takes the remote so the
                            // D-pad keeps working.
                            scrubJob?.cancel()
                            scrubTarget = null
                            pendingQueueFocus = false
                            upNextOpen = false
                            controlsVisible = false
                        },
                        onToggleShuffle = { mediaController?.toggleShuffle() },
                        onCycleRepeat = {
                            mediaController?.let {
                                val next = when (it.repeatMode) {
                                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                    else -> Player.REPEAT_MODE_OFF
                                }
                                AppSettings.setRepeatMode(next)
                                it.repeatMode = next
                            }
                        },
                        onToggleAutoplay = { mediaController?.toggleAutoplay() },
                    )
                },
            )
        }

        TvFlashGlyph(
            flash = flash,
            tick = flashTick,
            modifier = Modifier.align(Alignment.Center),
        )
    }

    when (sheet) {
        PlayerSheet.Menu -> TvSongActionMenuDialog(
            song = song,
            isLiked = isLiked,
            viewModel = viewModel,
            mediaController = mediaController,
            onToggleLike = { viewModel.toggleLike(song) },
            onDismiss = { sheet = null },
        )
        null -> Unit
    }
}


/**
 * Spanish captions sit under the original, so their punctuation follows
 * Spanish rules. The translator echoes the English line's ending (a period
 * where nobody asked for one) and leaves the first letter low.
 */
private fun com.xmusic.data.lyrics.LyricLine.cleanSpanishLine(): com.xmusic.data.lyrics.LyricLine =
    copy(text = text.cleanSpanishLineText(), words = emptyList())

private fun String.cleanSpanishLineText(): String {
    val trimmed = trim()
    if (trimmed.isEmpty()) return trimmed
    val header = trimmed.startsWith("[") && trimmed.endsWith("]")
    val inner = if (header) trimmed.substring(1, trimmed.length - 1).trim() else trimmed
    val cleaned = inner
        .replace(LEADING_NOISE, "")
        .replace(WHITESPACE_RUN, " ")
        .trim()
        .replace(TRAILING_NOISE, "")
        .trim()
        .uppercaseFirstLetter()
        .withSpanishOpeningPunctuation()
    return if (header && cleaned.isNotBlank()) "[$cleaned]" else cleaned
}

private val LEADING_NOISE = Regex("""^[\s\-\u2013\u2014\u00B7\u2022:;,\.\u2026]+""")
private val TRAILING_NOISE = Regex("""[\s\-\u2013\u2014\u00B7\u2022:;,\.\u2026]+$""")
private val WHITESPACE_RUN = Regex("""[ \t]+""")

private fun String.uppercaseFirstLetter(): String {
    val first = indexOfFirst { it.isLetter() }
    if (first < 0) return this
    return substring(0, first) + substring(first, first + 1).uppercase(java.util.Locale("es")) + substring(first + 1)
}

private fun String.withSpanishOpeningPunctuation(): String {
    if (isEmpty() || first() == '\u00BF' || first() == '\u00A1') return this
    val opening = when {
        endsWith('?') -> "\u00BF"
        endsWith('!') -> "\u00A1"
        else -> return this
    }
    return opening + this
}
