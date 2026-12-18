package com.xmusic

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
import com.xmusic.data.listentogether.JamInviteLink
import com.xmusic.playback.MusicLink
import com.xmusic.playback.PlayerDeepLink
import com.xmusic.playback.rememberMediaController
import com.xmusic.playback.rememberPlayerState
import com.xmusic.ui.MainViewModel
import com.xmusic.ui.theme.XMusicTheme
import com.xmusic.ui.tv.DeviceType
import com.xmusic.ui.tv.TvApp
import com.xmusic.ui.tv.components.LocalTvLite
import com.xmusic.ui.tv.display.TvRefreshRateController
import com.xmusic.ui.tv.theme.XMusicTvTheme

/**
 * Dedicated TV Activity for Android TV, Google TV, and Fire TV devices.
 * Launched via `android.intent.category.LEANBACK_LAUNCHER`.
 */
class TvActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    // XMusic TV runs in Spanish; on the first launch after installing, the app
    // locale is set while the process is starting and the framework does not
    // hand it to the activity yet. Wrap the base context so every resource
    // below is already Spanish on that same launch.
    override fun attachBaseContext(newBase: Context) {
        val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            newBase.getSystemService(android.app.LocaleManager::class.java)
                ?.applicationLocales?.get(0)?.toLanguageTag() ?: "es"
        } else {
            "es"
        }
        val current = newBase.resources.configuration.locales[0]?.toLanguageTag()
        if (current != tag) {
            val configuration = Configuration(newBase.resources.configuration)
            configuration.setLocales(LocaleList.forLanguageTags(tag))
            super.attachBaseContext(newBase.createConfigurationContext(configuration))
        } else {
            super.attachBaseContext(newBase)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Attach TV Refresh Rate and Display Controller
        TvRefreshRateController.attach(this)

        // Make window full edge-to-edge for 1080p/4K television screens
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        setContent {
            // Light optimizations are always on for TV: no shadow blur,
            // no full-screen radial tint, capped artwork decodes, no
            // crossfade. The TV build targets weak boxes (2 GB RAM, cheap
            // GPU), so this does not depend on a device check.
            androidx.compose.runtime.CompositionLocalProvider(LocalTvLite provides true) {
            XMusicTvTheme {
                // The phone's Material theme too, so the components shared with
                // it (lyrics, mood sleeves) are set in SF Pro on its type scale.
                XMusicTheme(darkTheme = true) {
                    val mediaController = rememberMediaController()
                    val playerState = rememberPlayerState(mediaController)

                    TvApp(
                        viewModel = viewModel,
                        mediaController = mediaController,
                        playerState = playerState,
                    )
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLinks(intent)
    }

    private fun consumeLinks(intent: Intent) {
        PlayerDeepLink.consume(intent)
        JamInviteLink.consume(intent)
        MusicLink.consume(intent)
    }

    override fun onDestroy() {
        // Closing the app (back out of Home, or the task being swiped away)
        // pauses the music rather than leaving it playing behind the launcher.
        if (isFinishing) {
            runCatching {
                val future = androidx.media3.session.MediaController.Builder(
                    applicationContext,
                    androidx.media3.session.SessionToken(
                        applicationContext,
                        android.content.ComponentName(
                            applicationContext,
                            com.xmusic.playback.PlaybackService::class.java,
                        ),
                    ),
                ).buildAsync()
                future.addListener({
                    runCatching { future.get().run { pause(); release() } }
                }, androidx.core.content.ContextCompat.getMainExecutor(applicationContext))
            }
        }
        super.onDestroy()
        TvRefreshRateController.detach()
    }
}
