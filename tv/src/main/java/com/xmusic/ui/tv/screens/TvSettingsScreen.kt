package com.xmusic.ui.tv.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xmusic.BuildConfig
import com.xmusic.data.settings.AppSettings
import com.xmusic.data.settings.TvSettings
import com.xmusic.ui.MainViewModel
import com.xmusic.ui.tv.TvAppMark
import com.xmusic.ui.tv.audio.TvSpatialAudioEngine
import com.xmusic.ui.tv.components.TvChromePinned
import com.xmusic.ui.tv.components.TvListHeader
import com.xmusic.ui.tv.components.TvListRow
import com.xmusic.ui.tv.dialogs.TvAboutDialog
import com.xmusic.ui.tv.dialogs.TvEqualizerDialog
import com.xmusic.ui.tv.dialogs.TvLyricsSourcesDialog
import com.xmusic.ui.tv.dialogs.TvRefreshRateDialog
import com.xmusic.ui.tv.dialogs.TvScrobbleDialog
import com.xmusic.data.settings.TvPlayerStyle
import com.xmusic.ui.tv.dialogs.TvThemeDialog
import com.xmusic.ui.tv.display.TvRefreshRateController
import com.xmusic.ui.tv.personalization.AppThemeOption
import com.xmusic.ui.tv.theme.TvDimensions
import com.xmusic.ui.tv.theme.TvGlass
import com.xmusic.ui.tv.theme.TvType

// Discord Rich Presence is hidden on TV for now; TvDiscordDialog is kept for when it returns.
private enum class SettingsSheet { Theme, RefreshRate, Equalizer, Scrobbling, LyricsSources, About }

private const val DefaultBlurb = "Preferencias de reproducción, sonido y pantalla de XMusic en esta TV."

/**
 * Settings, as tvOS lays it out: the app on the left with a plain description of
 * whatever row has focus, the grouped rows on the right. Values are written out
 * ("On", "6 s") and change in place on select; rows that need a choice open one.
 */
@Composable
fun TvSettingsScreen(
    viewModel: MainViewModel,
    onOpenAccount: () -> Unit,
    onRunSetupAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvChromePinned()
    val signedIn by viewModel.signedIn.collectAsState()
    val account by viewModel.account.collectAsState()

    val automix by AppSettings.smartFadeEnabled.collectAsState()
    val automixModels by com.xmusic.playback.smart.AutomixModels.state.collectAsState()
    val crossfade by AppSettings.crossfadeSeconds.collectAsState()
    val autoplay by AppSettings.autoplay.collectAsState()
    val skipSilence by AppSettings.skipSilence.collectAsState()
    val eqEnabled by AppSettings.equalizerEnabled.collectAsState()
    val spatial by TvSettings.spatialAudioEnabled.collectAsState()
    val loudness by AppSettings.loudnessNormalization.collectAsState()
    val usbDac by AppSettings.preferUsbDac.collectAsState()
    val syncedLyrics by AppSettings.syncedLyrics.collectAsState()
    val lyricsSources by AppSettings.lyricsSources.collectAsState()
    val nerdStats by AppSettings.showNerdStats.collectAsState()
    val themeId by TvSettings.tvTheme.collectAsState()
    val playerStyle by TvSettings.tvPlayerStyle.collectAsState()
    val uiScale by TvSettings.tvUiScale.collectAsState()
    val refreshRate by TvRefreshRateController.preference.collectAsState()
    val reduceMotion by AppSettings.reduceAnimation.collectAsState()
    val reduceTransparency by AppSettings.reduceDynamicBlur.collectAsState()

    var blurb by remember { mutableStateOf(DefaultBlurb) }
    var sheet by remember { mutableStateOf<SettingsSheet?>(null) }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(top = TvDimensions.ContentTop),
    ) {
        Column(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            TvAppMark(size = 120.dp)
            Spacer(modifier = Modifier.height(22.dp))
            AnimatedContent(
                targetState = blurb,
                transitionSpec = { fadeIn().togetherWith(fadeOut()) },
                label = "settingsBlurb",
            ) { text ->
                Text(
                    text = text,
                    style = TvType.Callout,
                    color = TvGlass.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 272.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(end = TvDimensions.SafeMarginHorizontal, bottom = 38.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            item { TvListHeader("Cuenta") }
            item {
                TvListRow(
                    title = "YouTube Music",
                    value = if (signedIn) account?.name ?: "Sesión iniciada" else "Iniciar sesión",
                    onFocused = { blurb = "Tu biblioteca, listas de reproducción y recomendaciones vienen de esta cuenta." },
                    onClick = onOpenAccount,
                )
            }

            item { TvListHeader("Reproducción") }
            item {
                TvListRow(
                    title = "Automix",
                    // Its models are fetched on first use; until then songs crossfade normally.
                    value = when (val models = automixModels) {
                        is com.xmusic.playback.smart.AutomixModels.State.Downloading ->
                            if (automix) "Descargando ${(models.fraction * 100).toInt()}%" else onOff(false)
                        com.xmusic.playback.smart.AutomixModels.State.Failed ->
                            if (automix) "Error al descargar" else onOff(false)
                        else -> onOff(automix)
                    },
                    onFocused = { blurb = "Mezcla una canción en la siguiente, ajustando al tempo." },
                    onClick = { AppSettings.setSmartFadeEnabled(!automix) },
                )
            }
            item {
                TvListRow(
                    title = "Fundido cruzado",
                    value = if (crossfade > 0) "$crossfade s" else "Apagado",
                    onFocused = { blurb = "Atenúa cada canción al entrar la siguiente. Selecciona para cambiar la duración." },
                    onClick = {
                        AppSettings.setCrossfadeSeconds(
                            when (crossfade) {
                                0 -> 3
                                3 -> 6
                                6 -> 10
                                else -> 0
                            },
                        )
                    },
                )
            }
            item {
                TvListRow(
                    title = "Reproducción automática",
                    value = onOff(autoplay),
                    onFocused = { blurb = "Cuando la cola termina, sigue reproduciendo música similar a la que escuchabas." },
                    onClick = { AppSettings.setAutoplay(!autoplay) },
                )
            }
            item {
                TvListRow(
                    title = "Saltar silencios",
                    value = onOff(skipSilence),
                    onFocused = { blurb = "Salta los tramos silenciosos al inicio y al final de las canciones." },
                    onClick = { AppSettings.setSkipSilence(!skipSilence) },
                )
            }

            item { TvListHeader("Sonido") }
            item {
                TvListRow(
                    title = "Ecualizador",
                    value = onOff(eqEnabled),
                    onFocused = { blurb = "Ajusta el sonido con presets o siete bandas propias." },
                    onClick = { sheet = SettingsSheet.Equalizer },
                )
            }
            item {
                TvListRow(
                    title = "Audio espacial",
                    value = onOff(spatial),
                    onFocused = { blurb = "Amplía la estéreo usando el virtualizador de audio de la TV, si lo tiene." },
                    onClick = {
                        TvSettings.setSpatialAudioEnabled(!spatial)
                        TvSpatialAudioEngine.setEnabled(!spatial)
                    },
                )
            }
            item {
                TvListRow(
                    title = "Igualar volumen",
                    value = onOff(loudness),
                    onFocused = { blurb = "Reproduce cada canción al mismo volumen percibido." },
                    onClick = { AppSettings.setLoudnessNormalization(!loudness) },
                )
            }
            item {
                TvListRow(
                    title = "DAC USB",
                    value = onOff(usbDac),
                    onFocused = { blurb = "Envía el audio directo a un DAC USB conectado, sin cambios, si hay uno." },
                    onClick = { AppSettings.setPreferUsbDac(!usbDac) },
                )
            }

            item { TvListHeader("Reproduciendo") }
            item {
                TvListRow(
                    title = "Letras sincronizadas",
                    value = onOff(syncedLyrics),
                    onFocused = { blurb = "Letras que acompañan la canción, línea por línea." },
                    onClick = { AppSettings.setSyncedLyrics(!syncedLyrics) },
                )
            }
            item {
                TvListRow(
                    title = "Fuentes de letras",
                    value = "${lyricsSources.size} activadas",
                    onFocused = { blurb = "Elige qué bases de datos de letras consultar, y en qué orden." },
                    onClick = { sheet = SettingsSheet.LyricsSources },
                )
            }
            item {
                TvListRow(
                    title = "Estadísticas",
                    value = onOff(nerdStats),
                    onFocused = { blurb = "Muestra el códec, bitrate y frecuencia de muestreo de lo que suena." },
                    onClick = { AppSettings.setShowNerdStats(!nerdStats) },
                )
            }

            item { TvListHeader("Pantalla") }
            item {
                TvListRow(
                    title = "Apariencia",
                    value = AppThemeOption.fromId(themeId).title,
                    onFocused = { blurb = "El fondo detrás de las páginas de XMusic." },
                    onClick = { sheet = SettingsSheet.Theme },
                )
            }
            item {
                TvListRow(
                    title = "Fondo del reproductor",
                    value = playerStyle.label,
                    onFocused = { blurb = "Lo que Reproduciendo muestra detrás de la canción: los colores de la portada, o el negro puro AMOLED." },
                    onClick = {
                        val styles = TvPlayerStyle.entries
                        TvSettings.setTvPlayerStyle(styles[(playerStyle.ordinal + 1) % styles.size])
                    },
                )
            }
            item {
                TvListRow(
                    title = "Tamaño de la interfaz",
                    value = "${(uiScale * 100).toInt()}%",
                    onFocused = { blurb = "Hace todo más grande o más pequeño. Selecciona para cambiar de tamaño." },
                    onClick = {
                        val steps = listOf(0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.3f)
                        val next = steps.firstOrNull { it > uiScale + 0.01f } ?: steps.first()
                        TvSettings.setTvUiScale(next)
                    },
                )
            }
            item {
                TvListRow(
                    title = "Frecuencia de actualización",
                    value = refreshRate.label.substringBefore(" ("),
                    onFocused = { blurb = "Con qué frecuencia se redibuja la pantalla al navegar." },
                    onClick = { sheet = SettingsSheet.RefreshRate },
                )
            }
            item {
                TvListRow(
                    title = "Reducir movimiento",
                    value = onOff(reduceMotion),
                    onFocused = { blurb = "Calma el fondo en movimiento y otras animaciones decorativas." },
                    onClick = { AppSettings.setReduceAnimation(!reduceMotion) },
                )
            }
            item {
                TvListRow(
                    title = "Reducir transparencia",
                    value = onOff(reduceTransparency),
                    onFocused = { blurb = "Reemplaza los fondos difuminados por sólidos. Ayuda en TVs más lentas." },
                    onClick = { AppSettings.setReduceDynamicBlur(!reduceTransparency) },
                )
            }

            item { TvListHeader("Conexiones") }
            item {
                TvListRow(
                    title = "Scrobbling",
                    onFocused = { blurb = "Last.fm y ListenBrainz." },
                    onClick = { sheet = SettingsSheet.Scrobbling },
                )
            }

            item { TvListHeader("General") }
            item {
                TvListRow(
                    title = "Configurar de nuevo",
                    onFocused = { blurb = "Vuelve a hacer la configuración inicial." },
                    onClick = onRunSetupAgain,
                )
            }
            item {
                TvListRow(
                    title = "Acerca de",
                    value = BuildConfig.VERSION_NAME,
                    onFocused = { blurb = DefaultBlurb },
                    onClick = { sheet = SettingsSheet.About },
                )
            }
        }
    }

    when (sheet) {
        SettingsSheet.Theme -> TvThemeDialog(onDismiss = { sheet = null })
        SettingsSheet.RefreshRate -> TvRefreshRateDialog(onDismiss = { sheet = null })
        SettingsSheet.Equalizer -> TvEqualizerDialog(onDismiss = { sheet = null })
        SettingsSheet.Scrobbling -> TvScrobbleDialog(onDismiss = { sheet = null })
        SettingsSheet.LyricsSources -> TvLyricsSourcesDialog(onDismiss = { sheet = null })
        SettingsSheet.About -> TvAboutDialog(onDismiss = { sheet = null })
        null -> Unit
    }
}

private fun onOff(value: Boolean) = if (value) "Activado" else "Desactivado"
