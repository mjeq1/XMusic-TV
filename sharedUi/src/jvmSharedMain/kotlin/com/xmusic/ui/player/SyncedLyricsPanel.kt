package com.xmusic.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.xmusic.data.lyrics.LyricLine
import com.xmusic.playback.PlaybackPosition

/**
 * [LyricsPanel] for a screen in another module — the Android TV app's — that
 * only holds a [PlaybackPosition]: builds the lyric playhead from it, so the
 * internal playhead type never has to leave this module.
 */
@Composable
fun SyncedLyricsPanel(
    lines: List<LyricLine>,
    trackKey: String,
    position: PlaybackPosition,
    looking: Boolean,
    isPlaying: Boolean,
    onSeekToLine: (Long) -> Unit,
    /** See [LyricsPanel]'s own: the sung line held mid-panel, not at its top. */
    centerFocus: Boolean = false,
    /** Lines drawn small under each of [lines]. */
    subLines: List<LyricLine>? = null,
    modifier: Modifier = Modifier,
) {
    LyricsPanel(
        lines = lines,
        subLines = subLines,
        trackKey = trackKey,
        playhead = rememberLyricPlayhead(position),
        looking = looking,
        isPlaying = isPlaying,
        onSeekToLine = onSeekToLine,
        controlsOpen = true,
        onRevealControls = {},
        onHideControls = {},
        centerFocus = centerFocus,
        modifier = modifier,
    )
}
