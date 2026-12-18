package com.xmusic.ui.tv.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import com.xmusic.data.model.BrowseType
import com.xmusic.data.model.HomeShelf
import com.xmusic.data.model.Song
import com.xmusic.data.model.UiState
import com.xmusic.playback.PlayerState
import com.xmusic.playback.playSongs
import com.xmusic.ui.MainViewModel
import com.xmusic.ui.tv.components.TvActivityIndicator
import com.xmusic.ui.tv.components.TvButton
import com.xmusic.ui.tv.components.TvChromePinned
import com.xmusic.ui.tv.components.TvEmptyState
import com.xmusic.ui.tv.components.TvErrorState
import com.xmusic.ui.tv.components.TvListRow
import com.xmusic.ui.tv.components.TvLockup
import com.xmusic.ui.tv.components.TvSongRow
import com.xmusic.ui.tv.dialogs.TvSongMenu
import com.xmusic.ui.tv.theme.TvDimensions
import com.xmusic.ui.tv.theme.TvGlass
import kotlinx.coroutines.launch

/** One entry in Library's sidebar. [key] survives the library reloading under it. */
private sealed class LibraryCategory(val key: String, val title: String) {
    data object RecentlyPlayed : LibraryCategory("recent", "Reproducido recientemente")
    data object Liked : LibraryCategory("liked", "Canciones que te gustan")
    data object Songs : LibraryCategory("songs", "Canciones")
    class Collection(val shelf: HomeShelf) : LibraryCategory("shelf:${shelf.title}", shelf.title)
}

/**
 * Library, as Apple Music lays it out on tvOS: categories down the left, the
 * focused one's contents on the right. The sidebar follows focus, so moving
 * down it previews each category; Downloaded and On This Device open pages.
 */
@Composable
fun TvLibraryScreen(
    viewModel: MainViewModel,
    mediaController: MediaController?,
    playerState: PlayerState,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
    onNavigateToNowPlaying: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvChromePinned()
    val signedIn by viewModel.signedIn.collectAsState()
    val libraryState by viewModel.library.collectAsState()
    val library = (libraryState as? UiState.Success)?.data
    val scope = rememberCoroutineScope()
    var menuSong by remember { mutableStateOf<Song?>(null) }
    // Songs favourited on this TV come first: they are the ones that exist with
    // no account, and the ones the heart in the player has just added.
    val localLikes by viewModel.localLikedSongs.collectAsState()
    val likedSongs = remember(localLikes, library, signedIn) {
        (localLikes + library?.likedSongs.orEmpty()).distinctBy { it.videoId }
    }

    val categories = remember(library, signedIn, likedSongs) {
        buildList {
            add(LibraryCategory.RecentlyPlayed)
            if (likedSongs.isNotEmpty()) add(LibraryCategory.Liked)
            if (signedIn && library != null) {
                if (library.librarySongs.isNotEmpty()) add(LibraryCategory.Songs)
                library.shelves.filter { it.items.isNotEmpty() }.forEach { add(LibraryCategory.Collection(it)) }
            }
        }
    }
    var selectedKey by rememberSaveable { mutableStateOf(LibraryCategory.RecentlyPlayed.key) }
    val selected = categories.firstOrNull { it.key == selectedKey } ?: categories.first()

    val play: (List<Song>, Int) -> Unit = { songs, index ->
        scope.launch { mediaController?.playSongs(songs, index) }
        onNavigateToNowPlaying()
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(top = TvDimensions.ContentTop),
    ) {
        LazyColumn(
            modifier = Modifier
                .width(240.dp)
                .fillMaxHeight(),
            // 26 + the row's own 18 dp padding puts the text on the 44 dp margin.
            contentPadding = PaddingValues(start = TvDimensions.SafeMarginHorizontal - 18.dp, end = 6.dp, bottom = 32.dp, top = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            items(categories, key = { it.key }, contentType = { "category" }) { category ->
                TvListRow(
                    title = category.title,
                    resting = if (category.key == selected.key) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                    onFocused = { selectedKey = category.key },
                    onClick = { selectedKey = category.key },
                )
            }
            item(key = "downloads", contentType = "category") {
                TvListRow(
                    title = "Descargado",
                    resting = Color.Transparent,
                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    onClick = { onNavigateToDetail("local:downloads", "Descargado", "", null, BrowseType.PLAYLIST) },
                )
            }
            item(key = "device", contentType = "category") {
                TvListRow(
                    title = "En este dispositivo",
                    resting = Color.Transparent,
                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    onClick = { onNavigateToDetail("local:all", "En este dispositivo", "", null, BrowseType.PLAYLIST) },
                )
            }
            if (!signedIn) {
                item(key = "signin", contentType = "category") {
                    TvListRow(
                        title = "Iniciar sesión…",
                        resting = Color.Transparent,
                        onClick = onOpenAccount,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            when (selected) {
                LibraryCategory.RecentlyPlayed -> TvRecentlyPlayed(
                    viewModel = viewModel,
                    playingId = playerState.song?.videoId,
                    isPlaying = playerState.isPlaying,
                    onPlay = play,
                    onSongMenu = { menuSong = it },
                )
                LibraryCategory.Liked -> TvLibrarySongs(
                    songs = likedSongs,
                    playingId = playerState.song?.videoId,
                    isPlaying = playerState.isPlaying,
                    onPlay = play,
                    onSongMenu = { menuSong = it },
                )
                LibraryCategory.Songs -> TvLibrarySongs(
                    songs = library?.librarySongs.orEmpty(),
                    playingId = playerState.song?.videoId,
                    isPlaying = playerState.isPlaying,
                    onPlay = play,
                    onSongMenu = { menuSong = it },
                )
                is LibraryCategory.Collection -> TvLibraryGrid(
                    shelf = selected.shelf,
                    onPlaySong = { play(listOf(it), 0) },
                    onNavigateToDetail = onNavigateToDetail,
                )
            }

            if (signedIn && selected == LibraryCategory.RecentlyPlayed) {
                when (val state = libraryState) {
                    is UiState.Error -> TvLibraryBanner(message = state.message, onRetry = { viewModel.loadLibrary() })
                    else -> Unit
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
private fun TvRecentlyPlayed(
    viewModel: MainViewModel,
    playingId: String?,
    isPlaying: Boolean,
    onPlay: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    LaunchedEffect(Unit) { viewModel.loadHistory() }
    val history by viewModel.history.collectAsState()
    when (val state = history) {
        UiState.Loading -> TvPaneLoading()
        is UiState.Error -> TvErrorState(message = state.message, onRetry = { viewModel.loadHistory() })
        is UiState.Success -> if (state.data.isEmpty()) {
            TvEmptyState(title = "Nada reproducido aún", message = "Las canciones que reproduces aparecen aquí.")
        } else {
            TvLibrarySongs(state.data, playingId, isPlaying, onPlay, onSongMenu)
        }
    }
}

@Composable
private fun TvLibrarySongs(
    songs: List<Song>,
    playingId: String?,
    isPlaying: Boolean,
    onPlay: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
) {
    if (songs.isEmpty()) {
        TvEmptyState(title = "Sin canciones", message = "Aún no hay nada aquí.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        // 31 + the row's own 13 dp padding lands the artwork on the 44 dp margin.
        contentPadding = PaddingValues(start = TvDimensions.SafeMarginHorizontal - 13.dp, end = TvDimensions.SafeMarginHorizontal, top = 5.dp, bottom = 38.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(items = songs, key = { index, song -> "${song.videoId}#$index" }, contentType = { _, _ -> "song" }) { index, song ->
            TvSongRow(
                song = song,
                isCurrent = song.videoId == playingId,
                isPlaying = isPlaying,
                showArtwork = true,
                onClick = { onPlay(songs, index) },
                onLongClick = { onSongMenu(song) },
            )
        }
    }
}

@Composable
private fun TvLibraryGrid(
    shelf: HomeShelf,
    onPlaySong: (Song) -> Unit,
    onNavigateToDetail: (browseId: String, title: String, subtitle: String, thumbnailUrl: String?, type: BrowseType) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(120.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = TvDimensions.SafeMarginHorizontal, end = TvDimensions.SafeMarginHorizontal, top = 11.dp, bottom = 38.dp),
        horizontalArrangement = Arrangement.spacedBy(TvDimensions.CardSpacing),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(shelf.items, key = { it.browseId ?: it.videoId ?: it.title }, contentType = { it.browseId?.startsWith("UC") == true }) { item ->
            val artist = item.browseId?.startsWith("UC") == true
            TvLockup(
                title = item.title,
                subtitle = if (artist) null else item.subtitle,
                artworkUrl = item.thumbnailUrl,
                circle = artist,
                width = 120.dp,
                onClick = { openShelfItem(item, onPlaySong, onNavigateToDetail) },
            )
        }
    }
}

@Composable
private fun TvPaneLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TvActivityIndicator()
    }
}

/** The library failed to load; Recently Played still works, so this sits at the bottom instead of replacing it. */
@Composable
private fun TvLibraryBanner(message: String, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(bottom = 22.dp), contentAlignment = Alignment.BottomCenter) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            androidx.compose.material3.Text(
                text = message,
                style = com.xmusic.ui.tv.theme.TvType.Caption,
                color = TvGlass.TextSecondary,
                maxLines = 1,
            )
            TvButton(text = "Recargar biblioteca", onClick = onRetry)
        }
    }
}
