package com.xmusic.ui.tv.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import androidx.core.content.ContextCompat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.media3.session.MediaController
import com.xmusic.data.model.BrowseItem
import com.xmusic.data.model.BrowseType
import com.xmusic.data.model.EntityType
import com.xmusic.data.model.SearchFilter
import com.xmusic.data.model.SearchHistoryEntity
import com.xmusic.data.model.SearchResult
import com.xmusic.data.model.Song
import com.xmusic.data.model.UiState
import com.xmusic.playback.playSongs
import com.xmusic.ui.MainViewModel
import com.xmusic.ui.tv.components.TvActivityIndicator
import com.xmusic.ui.tv.components.TvDialog
import com.xmusic.ui.tv.components.tvClick
import com.xmusic.ui.tv.components.tvLift
import com.xmusic.ui.tv.components.tvPlatter
import com.xmusic.ui.tv.components.TvButton
import com.xmusic.ui.tv.components.TvChromeScrollEffect
import com.xmusic.ui.tv.components.TvEmptyState
import com.xmusic.ui.tv.components.TvErrorState
import com.xmusic.ui.tv.components.TvListRow
import com.xmusic.ui.tv.components.TvLockup
import com.xmusic.ui.tv.components.TvSegmented
import com.xmusic.ui.tv.components.TvShelf
import com.xmusic.ui.tv.components.TvShelfTitle
import com.xmusic.ui.tv.components.TvSongRow
import com.xmusic.ui.tv.components.TvTextField
import com.xmusic.ui.tv.dialogs.TvSongMenu
import com.xmusic.ui.tv.theme.TvDimensions
import com.xmusic.ui.tv.theme.TvGlass
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

private val SearchFilters = listOf(
    SearchFilter.ALL,
    SearchFilter.SONGS,
    SearchFilter.ALBUMS,
    SearchFilter.ARTISTS,
    SearchFilter.PLAYLISTS,
)

private fun SearchFilter.tvLabel(): String = when (this) {
    SearchFilter.ALL -> "Todo"
    SearchFilter.SONGS -> "Canciones"
    SearchFilter.ALBUMS -> "Álbumes"
    SearchFilter.ARTISTS -> "Artistas"
    SearchFilter.PLAYLISTS -> "Listas"
    else -> label
}

@Composable
fun TvSearchScreen(
    viewModel: MainViewModel,
    mediaController: MediaController?,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by viewModel.query.collectAsState()
    val resultsState by viewModel.results.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val history by viewModel.searchHistory.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val loadingMore by viewModel.searchLoadingMore.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menuSong by remember { mutableStateOf<Song?>(null) }

    val modelFile = remember(context) { java.io.File(context.filesDir, "models/ggml-base.bin") }

    fun writeWavHeader(out: java.io.OutputStream, sampleRate: Int, channels: Int, bitsPerSample: Int, pcmSize: Int) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalSize = pcmSize + 36
        out.write("RIFF".toByteArray())
        out.write(intToBytes(totalSize))
        out.write("WAVE".toByteArray())
        out.write("fmt ".toByteArray())
        out.write(intToBytes(16))
        out.write(shortToBytes(1))
        out.write(shortToBytes(channels.toShort()))
        out.write(intToBytes(sampleRate))
        out.write(intToBytes(byteRate))
        out.write(shortToBytes(blockAlign.toShort()))
        out.write(shortToBytes(bitsPerSample.toShort()))
        out.write("data".toByteArray())
        out.write(intToBytes(pcmSize))
    }

    suspend fun ensureModel(): java.io.File? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (modelFile.exists()) return@withContext modelFile
        modelFile.parentFile?.mkdirs()
        val tmp = java.io.File(modelFile.parentFile, modelFile.name + ".tmp")
        try {
            val url = java.net.URL("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin")
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.connect()
            conn.inputStream.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            tmp.renameTo(modelFile)
            modelFile
        } catch (e: Exception) {
            tmp.delete()
            null
        }
    }

    suspend fun recordWav(file: java.io.File, durationMs: Long): Boolean =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val sampleRate = 16000
            val channelConfig = android.media.AudioFormat.CHANNEL_IN_MONO
            val audioFormat = android.media.AudioFormat.ENCODING_PCM_16BIT
            val bufferSize = android.media.AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            val recorder = android.media.AudioRecord(
                android.media.MediaRecorder.AudioSource.MIC, sampleRate, channelConfig, audioFormat, bufferSize,
            )
            if (recorder.state != android.media.AudioRecord.STATE_INITIALIZED) return@withContext false
            recorder.startRecording()
            val pcm = java.io.ByteArrayOutputStream()
            val buffer = ShortArray(bufferSize / 2)
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < durationMs) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    for (i in 0 until read) {
                        val s = buffer[i]
                        pcm.write(s.toInt() and 0xFF)
                        pcm.write((s.toInt() shr 8) and 0xFF)
                    }
                }
            }
            recorder.stop()
            recorder.release()
            val pcmBytes = pcm.toByteArray()
            java.io.FileOutputStream(file).use { out ->
                writeWavHeader(out, sampleRate, 1, 16, pcmBytes.size)
                out.write(pcmBytes)
            }
            true
        }

    fun runVoiceAndroid(language: String = "es-ES", onFallback: (() -> Unit)? = null) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, "Búsqueda por voz no disponible", Toast.LENGTH_SHORT).show()
            return
        }
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: android.os.Bundle?) {}
            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
            override fun onError(error: Int) {
                recognizer.destroy()
                onFallback?.invoke() ?: Toast.makeText(context, "Búsqueda por voz no disponible", Toast.LENGTH_SHORT).show()
            }
            override fun onResults(results: android.os.Bundle?) {
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    viewModel.onQueryChange(spoken)
                    keyboard?.hide()
                    viewModel.submitSearch()
                } else {
                    onFallback?.invoke()
                }
                recognizer.destroy()
            }
        })
        recognizer.startListening(intent)
    }

    val runVoice = {
        scope.launch {
            Toast.makeText(context, "Escuchando...", Toast.LENGTH_SHORT).show()
            val model = ensureModel()
            if (model == null) {
                Toast.makeText(context, "No se pudo descargar el modelo", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val wav = java.io.File(context.cacheDir, "voice.wav")
            val ok = recordWav(wav, 5000)
            if (!ok) {
                Toast.makeText(context, "No se pudo grabar audio", Toast.LENGTH_SHORT).show()
                return@launch
            }
            Toast.makeText(context, "Transcribiendo...", Toast.LENGTH_SHORT).show()
            val text = try {
                val m = Whisper.loadModel(context, model.absolutePath)
                val r = Whisper.transcribe(m, wav.absolutePath, WhisperConfig(language = "auto"))
                Whisper.releaseModel(m)
                r.text
            } catch (e: Throwable) {
                runVoiceAndroid("es-ES") { runVoiceAndroid("en-US") }
                return@launch
            }
            if (!text.isNullOrBlank()) {
                viewModel.onQueryChange(text.trim())
                keyboard?.hide()
                viewModel.submitSearch()
            } else {
                Toast.makeText(context, "No se entendió", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) runVoice() else Toast.makeText(context, "Se necesita permiso de micrófono", Toast.LENGTH_SHORT).show()
    }

    val launchVoice = {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            runVoice()
        } else {
            permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    val listState = rememberLazyListState()
    TvChromeScrollEffect(listState)

    val playSong: (Song) -> Unit = { song ->
        scope.launch { mediaController?.playSongs(listOf(song), 0) }
        onNavigateToNowPlaying()
    }
    // Whatever is played or opened from here is remembered, as the phone does,
    // so it shows under Recent Searches next time.
    val playResult: (Song) -> Unit = { song ->
        viewModel.recordEntity(
            SearchHistoryEntity(
                id = song.videoId,
                title = song.title,
                subtitle = song.artist,
                artworkUrl = song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ),
        )
        playSong(song)
    }
    val openBrowse: (BrowseItem) -> Unit = { item ->
        viewModel.recordEntity(
            SearchHistoryEntity(
                id = item.browseId,
                title = item.title,
                subtitle = item.subtitle,
                artworkUrl = item.thumbnailUrl,
                entityType = when (item.type) {
                    BrowseType.ALBUM -> EntityType.ALBUM
                    BrowseType.ARTIST -> EntityType.ARTIST
                    BrowseType.PLAYLIST -> EntityType.PLAYLIST
                    BrowseType.OTHER -> EntityType.OTHER
                },
            ),
        )
        onNavigateToDetail(item.browseId, item.title, item.subtitle, item.thumbnailUrl, item.type)
    }

    val results = (resultsState as? UiState.Success)?.data
    val deduped = remember(results) { results?.deduplicated().orEmpty() }
    if (results != null) {
        val nearEnd by remember(listState) {
            derivedStateOf {
                val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                last >= listState.layoutInfo.totalItemsCount - 3
            }
        }
        LaunchedEffect(nearEnd, results.size) { if (nearEnd) viewModel.loadMoreSearchResults() }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = TvDimensions.ContentTop, bottom = 45.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "field", contentType = "field") {
            Column(
                modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvTextField(
                        value = query,
                        onValueChange = viewModel::onQueryChange,
                        placeholder = "Artistas, canciones, álbumes y más",
                        leadingIcon = Icons.Rounded.Search,
                        imeAction = ImeAction.Search,
                        onImeAction = {
                            keyboard?.hide()
                            viewModel.submitSearch()
                        },
                        modifier = Modifier.weight(1f).widthIn(max = 576.dp),
                    )
                    TvMicButton(onClick = { launchVoice() })
                }
                if (resultsState != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    TvSegmented(
                        options = SearchFilters.map { it.tvLabel() },
                        selectedIndex = SearchFilters.indexOf(filter).coerceAtLeast(0),
                        onSelect = { viewModel.onFilterChange(SearchFilters[it]) },
                    )
                }
                Spacer(modifier = Modifier.height(11.dp))
            }
        }

        when (val state = resultsState) {
            null -> if (query.isNotBlank() && suggestions.isNotEmpty()) {
                items(suggestions, key = { "suggest:$it" }, contentType = { "suggestion" }) { suggestion ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TvDimensions.SafeMarginHorizontal),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        TvListRow(
                            title = suggestion,
                            leadingIcon = Icons.Rounded.Search,
                            resting = androidx.compose.ui.graphics.Color.Transparent,
                            modifier = Modifier.widthIn(max = 576.dp),
                            onClick = {
                                keyboard?.hide()
                                viewModel.searchFor(suggestion)
                            },
                        )
                    }
                }
            } else {
                idleContent(
                    history = history,
                    onHistory = { entity ->
                        val type = when (entity.entityType) {
                            EntityType.ALBUM -> BrowseType.ALBUM
                            EntityType.ARTIST -> BrowseType.ARTIST
                            EntityType.PLAYLIST -> BrowseType.PLAYLIST
                            EntityType.TRACK -> null
                            else -> BrowseType.OTHER
                        }
                        when {
                            type != null -> onNavigateToDetail(entity.id, entity.title, entity.subtitle, entity.artworkUrl, type)
                            // A typed query with nothing behind it: run it again.
                            entity.id.startsWith("q:") || entity.id.isBlank() -> viewModel.searchFor(entity.title)
                            else -> playSong(
                                Song(
                                    videoId = entity.id,
                                    title = entity.title,
                                    artist = entity.subtitle,
                                    thumbnailUrl = entity.artworkUrl,
                                ),
                            )
                        }
                    },
                    onClearHistory = viewModel::clearSearchHistory,
                )
            }
            UiState.Loading -> item(key = "loading", contentType = "state") {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    TvActivityIndicator()
                }
            }
            is UiState.Error -> item(key = "error", contentType = "state") {
                TvErrorState(message = state.message, onRetry = viewModel::submitSearch, modifier = Modifier.height(256.dp))
            }
            is UiState.Success -> if (deduped.isEmpty()) {
                item(key = "empty", contentType = "state") {
                    TvEmptyState(
                        title = "Sin resultados",
                        message = "Nada coincide con “$query”. Revisa la ortografía o prueba otras palabras.",
                        modifier = Modifier.height(256.dp),
                    )
                }
            } else if (filter == SearchFilter.ALL) {
                groupedResults(deduped, playResult, openBrowse, onSongMenu = { menuSong = it })
                if (loadingMore) {
                    item(key = "more", contentType = "state") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TvActivityIndicator()
                        }
                    }
                }
            } else {
                filteredResults(deduped, playResult, openBrowse, onSongMenu = { menuSong = it })
                if (loadingMore) {
                    item(key = "more", contentType = "state") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TvActivityIndicator()
                        }
                    }
                }
            }
        }
    }

    menuSong?.let { song ->
        TvSongMenu(
            song = song,
            viewModel = viewModel,
            mediaController = mediaController,
            onNavigateToDetail = onNavigateToDetail,
            onDismiss = { menuSong = null },
        )
    }

}

@Composable
private fun TvMicButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = Modifier
            .size(43.dp)
            .tvLift(interaction, CircleShape, focusedScale = 1.05f, elevation = 8.dp)
            .tvPlatter(interaction, resting = TvGlass.Fill, shape = CircleShape)
            .tvClick(interaction, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "Buscar con la voz",
            tint = if (focused) TvGlass.OnPlatter else TvGlass.TextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Before a search: what was searched for lately, laid out as the results are —
 * a grid of lockups — with a Clear on its heading.
 */
private fun LazyListScope.idleContent(
    history: List<com.xmusic.data.model.SearchHistoryEntity>,
    onHistory: (com.xmusic.data.model.SearchHistoryEntity) -> Unit,
    onClearHistory: () -> Unit,
) {
    if (history.isEmpty()) {
        item(key = "idleEmpty", contentType = "state") {
            TvEmptyState(
                title = "Buscar en XMusic",
                message = "Encuentra canciones, álbumes, artistas y listas de reproducción.",
                modifier = Modifier.height(240.dp),
            )
        }
        return
    }
    item(key = "recentTitle", contentType = "shelfTitle") {
        TvShelfTitle(
            title = "Búsquedas recientes",
            trailing = { TvButton(text = "Borrar", onClick = onClearHistory) },
            modifier = Modifier.padding(top = 6.dp, bottom = 5.dp),
        )
    }
    items(history.chunked(GridColumns), key = { row -> "recent:" + row.first().let { "${it.entityType}:${it.id}:${it.title}" } }, contentType = { "recentRow" }) { row ->
        TvGridRow(count = row.size) { index, cell ->
            val entity = row[index]
            TvLockup(
                title = entity.title,
                subtitle = entity.subtitle.takeIf { it.isNotBlank() },
                artworkUrl = entity.artworkUrl,
                circle = entity.entityType == EntityType.ARTIST,
                width = Dp.Unspecified,
                onClick = { onHistory(entity) },
                modifier = cell,
            )
        }
    }
}

/** Columns in Search's grids: the recent searches and a single-kind result list. */
private const val GridColumns = 5

/**
 * One row of a five-column grid, aligned to the safe margins. Short rows keep
 * their cells the width of a full row's.
 */
@Composable
private fun TvGridRow(count: Int, cell: @Composable RowScope.(index: Int, cell: Modifier) -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(TvDimensions.CardSpacing),
    ) {
        repeat(count) { index -> cell(index, Modifier.weight(1f)) }
        repeat(GridColumns - count) { Spacer(Modifier.weight(1f)) }
    }
}

/** "All": the best matches first, then a shelf per kind. */
private fun LazyListScope.groupedResults(
    results: List<SearchResult>,
    onPlaySong: (Song) -> Unit,
    onOpen: (BrowseItem) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val songs = results.mapNotNull { it.song() }
    val browse = results.filterIsInstance<SearchResult.Browse>().map { it.item }

    item(key = "top", contentType = "shelf") {
        TvShelf(title = "Resultados principales", items = results.take(5), key = { it.resultKey() }) { result ->
            ResultLockup(result, onPlaySong, onOpen, onSongMenu)
        }
    }
    if (songs.isNotEmpty()) {
        item(key = "songsSpacer", contentType = "spacer") { Spacer(Modifier.height(8.dp)) }
        item(key = "songsTitle", contentType = "shelfTitle") { TvShelfTitle(title = "Canciones") }
        songGrid(songs, onPlaySong, onSongMenu, keyPrefix = "song")
    }
    if (browse.isNotEmpty()) {
        item(key = "browseSpacer", contentType = "spacer") { Spacer(Modifier.height(8.dp)) }
    }
    listOf(
        BrowseType.ARTIST to "Artistas",
        BrowseType.ALBUM to "Álbumes",
        BrowseType.PLAYLIST to "Listas",
        BrowseType.OTHER to "Más",
    ).forEach { (type, title) ->
        val group = browse.filter { it.type == type }
        if (group.isNotEmpty()) {
            item(key = "group:$type", contentType = "shelf") {
                TvShelf(title = title, items = group, key = { it.browseId }) { item ->
                    TvLockup(
                        title = item.title,
                        subtitle = if (type == BrowseType.ARTIST) null else item.subtitle,
                        artworkUrl = item.thumbnailUrl,
                        circle = type == BrowseType.ARTIST,
                        width = if (type == BrowseType.ARTIST) 120.dp else 131.dp,
                        onClick = { onOpen(item) },
                    )
                }
            }
        }
    }
}

/** One kind only: songs as a three-column list, everything else as a grid of lockups. */
private fun LazyListScope.filteredResults(
    results: List<SearchResult>,
    onPlaySong: (Song) -> Unit,
    onOpen: (BrowseItem) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val songs = results.mapNotNull { it.song() }
    if (songs.size >= results.size / 2) {
        songGrid(songs, onPlaySong, onSongMenu, keyPrefix = "fsong")
        return
    }
    val browse = results.filterIsInstance<SearchResult.Browse>().map { it.item }
    items(browse.chunked(GridColumns), key = { row -> "frow:${row.first().browseId}" }, contentType = { "browseRow" }) { row ->
        TvGridRow(count = row.size) { index, cell ->
            val item = row[index]
            TvLockup(
                title = item.title,
                subtitle = if (item.type == BrowseType.ARTIST) null else item.subtitle,
                artworkUrl = item.thumbnailUrl,
                circle = item.type == BrowseType.ARTIST,
                width = Dp.Unspecified,
                onClick = { onOpen(item) },
                modifier = cell,
            )
        }
    }
}

private fun LazyListScope.songGrid(
    songs: List<Song>,
    onPlaySong: (Song) -> Unit,
    onSongMenu: (Song) -> Unit,
    keyPrefix: String,
) {
    items(songs.chunked(3), key = { row -> "$keyPrefix:${row.first().videoId}" }, contentType = { "songRow" }) { row ->
        Row(
            modifier = Modifier.padding(horizontal = TvDimensions.SafeMarginHorizontal - 13.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            row.forEach { song ->
                TvSongRow(
                    song = song,
                    showArtwork = true,
                    onClick = { onPlaySong(song) },
                    onLongClick = { onSongMenu(song) },
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ResultLockup(
    result: SearchResult,
    onPlaySong: (Song) -> Unit,
    onOpen: (BrowseItem) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    val song = result.song()
    if (song != null) {
        TvLockup(
            title = song.title,
            subtitle = song.artist,
            artworkUrl = song.thumbnailUrl,
            width = 131.dp,
            onClick = { onPlaySong(song) },
            onLongClick = { onSongMenu(song) },
        )
    } else if (result is SearchResult.Browse) {
        val item = result.item
        TvLockup(
            title = item.title,
            subtitle = if (item.type == BrowseType.ARTIST) null else item.subtitle,
            artworkUrl = item.thumbnailUrl,
            circle = item.type == BrowseType.ARTIST,
            width = if (item.type == BrowseType.ARTIST) 120.dp else 131.dp,
            onClick = { onOpen(item) },
        )
    }
}

private fun SearchResult.song(): Song? = when (this) {
    is SearchResult.TopTrack -> song
    is SearchResult.Track -> song
    is SearchResult.Browse -> null
}

private fun SearchResult.resultKey(): String = when (this) {
    is SearchResult.TopTrack -> "t:${song.videoId}"
    is SearchResult.Track -> "t:${song.videoId}"
    is SearchResult.Browse -> "b:${item.browseId}"
}

/** Drops repeats: the same video id, the same title-and-artist, or the same browse id. */
private fun List<SearchResult>.deduplicated(): List<SearchResult> {
    val ids = HashSet<String>()
    val names = HashSet<String>()
    return filter { result ->
        when (result) {
            is SearchResult.Browse -> result.item.browseId.isBlank() || ids.add("b:" + result.item.browseId)
            else -> {
                val song = result.song() ?: return@filter true
                val name = song.title.trim().lowercase() + "|" + song.artist.trim().lowercase()
                (song.videoId.isBlank() || ids.add("t:" + song.videoId)) && names.add(name)
            }
        }
    }
}

private fun intToBytes(v: Int): ByteArray = byteArrayOf(
    (v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(),
    ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte(),
)

private fun shortToBytes(v: Short): ByteArray = byteArrayOf(
    (v.toInt() and 0xFF).toByte(), ((v.toInt() shr 8) and 0xFF).toByte(),
)
