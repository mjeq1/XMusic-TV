package com.xmusic

import android.app.Application
import android.content.ComponentCallbacks2
import android.app.LocaleManager
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.OptIn
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Size
import coil3.svg.SvgDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import com.xmusic.auth.AuthStore
import com.xmusic.data.DebugLog
import com.xmusic.data.Http
import com.xmusic.data.YouTubeThumbnailFallback
import com.xmusic.data.lyrics.LyricsTranslation
import androidx.appcompat.app.AppCompatDelegate
import com.xmusic.ui.player.AndroidPlayerHost
import com.xmusic.ui.player.PlayerPlatform
import com.xmusic.data.canvas.CanvasCache
import com.xmusic.data.smb.SmbCoverFetcher
import com.xmusic.data.webdav.WebDavCoilAuth
import com.xmusic.data.canvas.SpotifyToken
import com.xmusic.data.spotify.SpotifyLibrary
import com.xmusic.playback.AudioCache
import com.xmusic.playback.LastPlayed
import com.xmusic.playback.BoundedContextPersistence
import com.xmusic.playback.OriginalVersion
import com.xmusic.data.innertube.Innertube
import com.xmusic.data.innertube.AndroidStreamHooks
import com.xmusic.data.listentogether.ListenTogether
import com.xmusic.data.scrobbling.LastFM
import com.xmusic.data.scrobbling.ScrobbleRetry
import com.xmusic.data.settings.AppSettings
import com.xmusic.data.settings.SearchHistory
import com.xmusic.data.sources.SourceRegistry
import com.xmusic.data.stats.ArtistFacts
import com.xmusic.data.stats.ListeningStats
import com.xmusic.download.Downloads
import com.xmusic.download.PlaylistSync
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class XMusicApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider, ComponentCallbacks2 {

    init {
        // SLF4J (through Ktor) has no provider here and says so on System.err, which
        // R8's Log stripping cannot reach. Only errors from its own setup in a release
        // build. In the constructor, ahead of the content providers that can reach it first.
        if (!BuildConfig.DEBUG) System.setProperty("slf4j.internal.verbosity", "ERROR")
    }

    /** Asked for on first use rather than at launch; see [PlaylistSync.init]. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    // The first launch after installing sets the app locale while this process is
    // already starting, so its resources stay in the device language until the
    // next launch. Read them in the app's own language instead; once the system
    // has caught up, the base resources are returned unchanged.
    private var localizedResources: Resources? = null
    private var localizedResourcesTag: String? = null

    override fun getResources(): Resources {
        val base = super.getResources()
        val tag = readAppLocaleTag(this) ?: return base
        val language = tag.substringBefore('-').lowercase(java.util.Locale.ROOT)
        if (base.configuration.locales[0]?.language == language) return base
        if (localizedResources == null || localizedResourcesTag != tag) {
            val configuration = android.content.res.Configuration(base.configuration)
            configuration.setLocales(LocaleList.forLanguageTags(tag))
            localizedResources = createConfigurationContext(configuration).resources
            localizedResourcesTag = tag
        }
        return localizedResources ?: base
    }

    @OptIn(UnstableApi::class)
    @kotlin.OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate() {
        super.onCreate()
        // The player is drawn by the shared UI module; this is what it reads
        // underneath — settings, the Canvas decoder, outputs, the party.
        AndroidStreamHooks.installEarly()
        PlayerPlatform.install(AndroidPlayerHost(this))
        com.xmusic.ui.screens.SpeedDialSetting.enabled = AppSettings.homeSpeedDial
        com.xmusic.ui.AppUi.install(com.xmusic.ui.AndroidAppUiHost)
        // The shared data layer (lyrics, the YouTube Music client) logs to
        // logcat on debug builds only, as the app's own DebugLog always has.
        if (BuildConfig.DEBUG) {
            DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
                when (level) {
                    'D' -> android.util.Log.d(tag, message, error)
                    'I' -> android.util.Log.i(tag, message, error)
                    'W' -> android.util.Log.w(tag, message, error)
                    else -> android.util.Log.e(tag, message, error)
                }
            }
        } else {
            // R8 strips android.util.Log from a release build (proguard-rules.pro);
            // this stops Media3 composing the lines it would have handed it.
            androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
            // java.util.logging reaches logcat without android.util.Log, through
            // the handler Android installs on its root logger — the Discord
            // gateway's connection chatter went out that way.
            java.util.logging.LogManager.getLogManager().reset()
            java.util.logging.Logger.getLogger("").level = java.util.logging.Level.OFF
        }
        // Compose re-votes the window's frame rate from dispatchDraw on every
        // frame (API 35+), and Samsung's View logs each vote together with a
        // stack walk of its caller: measured on an S22, 8,000 lines in two
        // minutes, two stack traces built on the main thread per frame. The app
        // asks for its refresh rate itself (MainActivity.applyPerformanceMode),
        // so those votes buy nothing — and they kept resetting that request.
        ComposeUiFlags.isAdaptiveRefreshRateEnabled = false
        // The Spotify library and import live in the shared module; the tokens are the WebView's.
        SpotifyLibrary.auth = SpotifyLibrary.Auth {
            SpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, SpotifyToken.clientToken()) }
        }
        // XMusic opens in Spanish. Nothing has been picked on a first launch, so
        // an empty locale list takes Spanish; a listener who picks another
        // language in Settings keeps it. On API 33+ the framework's LocaleManager
        // is used directly: AppCompatDelegate's static path is a no-op until an
        // AppCompat activity attaches, and the TV activity is a plain
        // ComponentActivity — so the TV app started in the device's language.
        if (readAppLocaleTag(this) == null) {
            writeAppLocale(this, "es")
        }
        // The per-app language picker, which YouTube Music's `hl` follows.
        // Full tag (zh-Hant / zh-Hans preserved); Innertube maps to hl/gl.
        Innertube.appLanguage = { readAppLocaleTag(this) }
        migrateScriptOnlyAppLocale(this)
        // Favourites kept on the device, so the heart works with no account.
        com.xmusic.data.LocalLikes.init(this)
        LyricsTranslation.cacheDir = cacheDir
        // PlaybackService shares this process, so seeding the cookie here means
        // stream resolution is authenticated from the first play onwards.
        authStore = AuthStore(this)
        // Opened off the main thread, alongside everything below: none of these
        // reads a setting or the session, and between them they are the slowest
        // opens at startup — SourceRegistry's encrypted store most of all.
        // Started only once [AuthStore] exists, because both encrypted stores
        // share one keystore master key and a first launch must not have two
        // threads racing to create it. Joined before onCreate returns, so
        // nothing that runs after startup can see any of them half open.
        val backgroundInit = thread(name = "startup-init") {
            SourceRegistry.init(this)
            AndroidStreamHooks.initInnerTubeX(this)
            // Its own directory: canvas clips are looping video, not audio, and
            // belong in a cache AudioCache's own limit and eviction policy were
            // never sized for. See CanvasCache's doc for why this one exists at
            // all — it is the fix for canvas clips re-fetching the same few
            // seconds of video from the network on every loop.
            CanvasCache.init(this)
        }
        // Migration-safe: an old single cookie becomes the first encrypted
        // session, while newer installs restore the profile the listener chose.
        val restoredSession = authStore.activeSession
        if (restoredSession != null && authStore.activeAccountId == null) {
            authStore.select(restoredSession.accountId, restoredSession.activeProfileId)
        }
        authStore.cookie = restoredSession?.cookie
        Innertube.cookie = restoredSession?.cookie
        // Which account that cookie actually acts as. Read here rather than on
        // demand so the answer is usually in hand before the first request needs
        // it: a play registered under the wrong account is indistinguishable, to
        // the listener, from one that was never registered at all. Fire and
        // forget — every caller works without it, just less precisely.
        if (restoredSession != null) {
            // After the cookie, never before: setting the cookie clears any
            // channel the last session was acting as, so restoring the choice
            // first would restore it into the value about to be wiped.
            restoredSession.profiles.firstOrNull { it.profileId == restoredSession.activeProfileId }
                ?.let { Innertube.selectChannel(it.pageId, it.dataSyncId, it.authUser) }
            CoroutineScope(Dispatchers.IO).launch { Innertube.ensureSessionScope() }
        }
        AppSettings.init(this, authStore)
        // The durable scrobble queue: it has to be open before the first listen
        // can be accepted, and delivery starts from the flush below.
        ScrobbleRetry.install(this)
        // After AppSettings: fetches Automix's models as soon as Automix is on,
        // rather than waiting for the first song it would mix.
        com.xmusic.playback.karaoke.KaraokeDevice.install(this)
        com.xmusic.playback.smart.AutomixModels.install(this)
        // Restores the addon token, so the first search after a process restart
        // doesn't have to attest the device again.
        com.xmusic.data.sources.addon.AddonAuth.init(this)
        // Before anything resolves a track: an addon with `checkValidLossless`
        // is gated on this, and the gate reads "no" until it has looked.
        com.xmusic.playback.audio.LosslessOutput.init(this)
        // Restores a party this device is still a member of, so a process death
        // mid-session is something the rest of the party never sees. The socket
        // and the clock offset are not restored — both are re-established on
        // the next connect, which is the only way to be sure they are current.
        ListenTogether.init(this)
        SearchHistory.init(this)
        LastPlayed.init(this)
        BoundedContextPersistence.init(this)
        com.xmusic.playback.PartyPersonalQueueStash.init(this)
        // Which tracks the listener has reverted to YouTube's own upload. Read
        // by [Song.toMediaItem], so it has to be open before the restart
        // snapshot below is turned back into queue items.
        OriginalVersion.init(this)
        // What's already saved to Downloads, and the playlist sync that reads
        // it. Both parsed on their own thread: [Downloads.init] decodes three
        // JSON blobs whose size follows the size of someone's download library,
        // and doing that between process start and the first frame is a cost
        // that only grows with use.
        //
        // Started here rather than in [backgroundInit] because PlaylistSync
        // reads a setting as well as the record, so it has to follow
        // [AppSettings.init] above; joined below, so everything after startup —
        // including the orphan reclamation, which treats the record as its list
        // of live files — still sees a fully loaded one.
        val recordInit = thread(name = "startup-records") {
            Downloads.init(this)
        }
        // The device's own listening record. Opened here rather than in
        // PlaybackService because the Replay page reads it from the UI side and
        // both live in this process — one owner, one directory.
        ListeningStats.init(this)
        // After AppSettings, whose switch decides whether half of it runs.
        ArtistFacts.init(this)
        // One cache directory can only be opened once per process, and
        // PlaybackService shares this one — so it's opened here, not there.
        AudioCache.init(this)
        // The offscreen WebView that mints a Spotify access token from the
        // listener's own session cookie needs a Context, and nothing in the
        // suspend call chain that reaches it (a track's canvas lookup) has
        // one to hand — see SpotifyToken's doc for why.
        SpotifyToken.init(this)
        // A sideloaded update is just a new APK over the old one, so app data —
        // including whatever the old build left in the image cache — survives
        // it untouched. Wipe that on the first launch of a higher versionCode so
        // a format change between builds can't serve stale bytes.
        //
        // The song cache is deliberately *not* wiped here any more. It is the
        // Cached songs folder and what plays offline, and clearing it on every
        // update is what made the whole folder disappear overnight whenever a
        // new build was installed. A build that really does change its keys or
        // its bytes says so through AudioCache's own cache format instead.
        if (AppSettings.consumeVersionUpdate(BuildConfig.VERSION_CODE)) {
            SingletonImageLoader.get(this).let { loader ->
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
        }
        recordInit.join()
        // Deliberately still on the main thread: init registers a lifecycle
        // observer, and Android refuses addObserver off it. The join above is
        // what lets it read a record that is already loaded rather than racing
        // the decode.
        PlaylistSync.init(this)
        // Before anything could run a scheduled backup: its worker reads the
        // account and the schedule this loads.
        com.xmusic.data.backup.DriveBackup.init(this)
        // Initialize LastFM with saved settings if available
        initLastfm()
        // The public "apps open right now" count; see Presence.
        com.xmusic.data.presence.AndroidPresence.install(this)
        backgroundInit.join()
        // Offline packages no record points at are reclaimed away from the
        // startup path: a save interrupted by process death, or a re-download
        // whose directory moved, leaves the whole package — segments, lyrics
        // and cover — with nothing that will ever read it. Deliberately after
        // [Downloads.init] (the record is the reference) and off the joined
        // thread, because deleting files is not something the first frame should
        // wait for, and the age guard means nothing in flight can match.
        CoroutineScope(Dispatchers.IO).launch {
            Downloads.reclaimOrphanedPackages(this@XMusicApplication)
            Downloads.reclaimOrphanedArtwork(this@XMusicApplication)
        }
        // Listens queued before the app was killed go out now rather than
        // waiting for the next play to trigger a flush. Off the joined thread:
        // a service that is slow to answer must not delay the first frame.
        ScrobbleRetry.flushAsync()
    }

    /**
     * Coil's own transport, separate from [Http][com.xmusic.data.Http]'s
     * playback-tuned client.
     *
     * Wikimedia (which serves signature art) answers generic clients with
     * HTTP 403 under its User-Agent policy, so every image request carries an
     * identifying agent. Anything else falls through to Coil's own fetchers.
     */
    private val coilHttpClient: OkHttpClient by lazy {
        // Artwork follows the same proxy route as the music it illustrates.
        // The transport client, since WebDAV covers carry their credential
        // per request (WebDavCoilAuth); and a dispatcher of its own, as
        // before, so a screen of artwork never queues audio requests.
        Http.transportClient.newBuilder()
            .dispatcher(okhttp3.Dispatcher())
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "XMusic/${BuildConfig.VERSION_NAME} (Android; +https://github.com/mjeq1/XMusic-TV)",
                        )
                        .build(),
                )
            }
            .build()
    }

    /**
     * Artwork loading, which was previously left entirely on Coil's defaults.
     *
     * The defaults aren't unreasonable, but the disk cache is sized at 2% of
     * free space — which on a full phone is the 10MB floor, a few screens of
     * covers, and covers are exactly the thing worth still having tomorrow.
     * Naming a directory alongside it keeps that cache somewhere identifiable
     * rather than in the process's temp dir.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            runCatching { cacheDir.resolve("image_cache").listFiles()?.forEach { it.deleteRecursively() } }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            // Covers on the WebDAV server need the credential or every one
            // of them 401s — which reads as "this track has no artwork".
            // Coil's own transport never sees Http.client's interceptor, so
            // the header is attached per request instead. See WebDavCoilAuth.
            .components {
                add(WebDavCoilAuth())
                // A larger YouTube cover than the video has 404s; this
                // falls back to the size every video has. See the class.
                add(YouTubeThumbnailFallback())
                // Covers filed on the SMB share; anything else falls
                // through to Coil's own fetchers. See SmbCoverFetcher.
                add(SmbCoverFetcher.Factory())
                // Artist signatures are usually SVG, which Coil can't
                // decode without this. See ArtistSignatureRepository.
                add(SvgDecoder.Factory())
                // Wikimedia 403s Coil's default client; see [coilHttpClient].
                add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
            }
            .memoryCache {
                // Sized in bytes, not percent: a weak TV with a big ROM can
                // still have a 128 MB heap class, and 20% of the wrong thing
                // either starves the cards it must hold (re-decode every
                // scroll) or, on a 512 MB heap, trusts a number the old TV
                // APIs lie about. 32 MiB lite / 40 MiB normal, capped at 48.
                val bytes = if (isLiteImageLoader(context)) 16L * 1024 * 1024 else 24L * 1024 * 1024
                MemoryCache.Builder()
                    .maxSizeBytes(minOf(bytes, 32L * 1024 * 1024))
                    .build()
            }
            // Free the in-memory artwork cache as soon as the UI is hidden,
            // instead of keeping it pinned while the process stays cached.

            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(24L * 1024 * 1024)
                    .build()
            }
            // The biggest cover anything draws is the player at ~1200px and
            // the artist hero capped at 1920x1080; decoding more is pure waste
            // on a 1080p TV with 2 GB of RAM. (Coil 3.0.4 has no builder-wide
            // maxBitmapSize; TvArtwork asks for its box size explicitly.)
            // Covers arriving with a hard cut read as the list flickering as
            // it scrolls; a short fade reads as them developing.
            // Lite TVs (low RAM / small heap) skip crossfade: it holds two
            // bitmaps per card while scrolling.
            .crossfade(if (isLiteImageLoader(context)) 0 else 200)
            .allowHardware(!emulatedGpu)
            .build()

    private fun isLiteImageLoader(context: PlatformContext): Boolean {
        val ctx = context as? android.content.Context ?: return false
        // The TV build always runs light (see TvActivity). The phone build
        // keeps the device check so a strong phone keeps full quality.
        if (ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)) return true
        val activityManager = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE)
            as? android.app.ActivityManager ?: return false
        return activityManager.isLowRamDevice || activityManager.memoryClass <= 128
    }

    /**
     * Whether graphics here go through an emulator's GL translator rather than
     * a real GPU driver — see [newImageLoader].
     *
     * On BlueStacks (Android 9) uploading a hardware bitmap aborts the whole
     * process: the renderer turns a cover into a texture, the translator
     * answers GL_INVALID_ENUM, and hwui's own error check kills the app —
     * `glGenTextures error! GL_INVALID_ENUM`, from RenderThread, each time the
     * app came back to the foreground with a 640px cover to decode. Covers in
     * ordinary bitmaps never take that path.
     *
     * Asked of the driver on disk rather than of build properties, because
     * emulators spoof those — BlueStacks reports itself as a Qualcomm Galaxy
     * S22. `libEGL_emulation` is the AOSP emulator's translator, which no
     * phone ships.
     */
    private val emulatedGpu: Boolean by lazy {
        listOf("/vendor/lib64", "/vendor/lib", "/system/lib64", "/system/lib")
            .any { java.io.File("$it/egl/libEGL_emulation.so").exists() }
    }

    private fun initLastfm() {
        val sessionKey = AppSettings.lastfmSessionKey.value
        if (sessionKey.isBlank()) return
        val endpoint = AppSettings.lastfmEndpoint.value.ifBlank { LastFM.DEFAULT_API_ENDPOINT }
        val apiKey = AppSettings.lastfmApiKey.value.trim()
        val secret = AppSettings.lastfmSecret.value.trim()
        if (apiKey.isBlank() || secret.isBlank()) return
        LastFM.configure(
            endpoint = endpoint,
            apiKey = apiKey,
            secret = secret,
            sessionKey = sessionKey,
        )
    }

    companion object {
        lateinit var authStore: AuthStore
            private set

        /**
         * One-time move from region-less script tags to regional ones.
         *
         * Early builds of the Simplified/Traditional picker stored `zh-Hant` /
         * `zh-Hans`. Android Views resolve those (script qualifiers), but the
         * shared Compose resources only match language + region — so Settings
         * read Traditional while the player read Simplified. Regional tags
         * match on both systems. Bare `zh` is left alone: it historically
         * meant Simplified.
         */
        private fun readAppLocaleTag(context: Application): String? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AppLocale33.read(context)
            } else {
                AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
            }

        private fun writeAppLocale(context: Application, languageTag: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AppLocale33.write(context, languageTag)
            } else {
                AppCompatDelegate.setApplicationLocales(
                    androidx.core.os.LocaleListCompat.forLanguageTags(languageTag),
                )
            }
        }

        /** API 33+ per-app locales; AppCompat's static path needs an AppCompat activity. */
        @androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private object AppLocale33 {
            fun read(context: Application): String? =
                context.getSystemService(LocaleManager::class.java)
                    ?.applicationLocales?.get(0)?.toLanguageTag()

            fun write(context: Application, languageTag: String) {
                context.getSystemService(LocaleManager::class.java)?.applicationLocales =
                    LocaleList.forLanguageTags(languageTag)
            }
        }

        private fun migrateScriptOnlyAppLocale(context: Application) {
            val replacement = when (readAppLocaleTag(context)) {
                "zh-Hant" -> "zh-TW"
                "zh-Hans" -> "zh-CN"
                else -> return
            }
            writeAppLocale(context, replacement)
        }
    }
}
