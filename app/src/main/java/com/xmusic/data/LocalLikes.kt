package com.xmusic.data

import android.content.Context
import android.content.SharedPreferences
import com.xmusic.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * The songs marked as favourites on this device.
 *
 * The heart used to be a YouTube rating and needed an account. XMusic keeps its
 * own list as well, so the heart fills with no sign-in, survives a restart, and
 * has somewhere to point when the TV is offline. Liked songs are shown in
 * Library, ahead of whatever the account's own Liked Music holds.
 */
object LocalLikes {
    private const val PREFS = "xmusic_local_likes"
    private const val KEY = "songs"

    private var prefs: SharedPreferences? = null

    private val _songs = MutableStateFlow<List<Song>>(emptyList())

    /** Liked songs, newest first. */
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _songs.value = read()
        // Fills the hearts on the player and on every row before anything plays.
        LikeState.seedLiked(_songs.value.map { it.videoId }.toSet())
    }

    fun isLiked(videoId: String): Boolean = _songs.value.any { it.videoId == videoId }

    /** Adds or removes [song]; a song already liked keeps its place. */
    fun set(song: Song, liked: Boolean) {
        val current = _songs.value
        val next = if (liked) {
            if (current.any { it.videoId == song.videoId }) current else listOf(song) + current
        } else {
            current.filterNot { it.videoId == song.videoId }
        }
        if (next != current) {
            _songs.value = next
            write(next)
        }
    }

    private fun read(): List<Song> {
        val raw = prefs?.getString(KEY, null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val videoId = row.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Song(
                    videoId = videoId,
                    title = row.optString("title"),
                    artist = row.optString("artist"),
                    thumbnailUrl = row.optString("thumb").takeIf { it.isNotBlank() },
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write(songs: List<Song>) {
        val array = JSONArray()
        songs.forEach { song ->
            array.put(
                JSONObject().apply {
                    put("id", song.videoId)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("thumb", song.thumbnailUrl.orEmpty())
                },
            )
        }
        prefs?.edit()?.putString(KEY, array.toString())?.apply()
    }
}
