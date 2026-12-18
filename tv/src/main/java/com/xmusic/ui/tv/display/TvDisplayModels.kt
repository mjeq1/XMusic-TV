package com.xmusic.ui.tv.display

import androidx.compose.runtime.Immutable

enum class TvRefreshRatePreference(val label: String, val description: String) {
    SYSTEM_AUTO("Automático (recomendado)", "La TV y Android gestionan la frecuencia de actualización."),
    SMOOTH_60("Suave 60 Hz", "Movimiento de la interfaz a 60 Hz en resolución nativa."),
    ULTRA_120("Ultra 120 Hz", "Hasta 120 fps para la interfaz en pantallas compatibles. El video mantiene su frecuencia original.");

    companion object {
        fun fromString(value: String): TvRefreshRatePreference = when (value.uppercase()) {
            "SMOOTH_60", "60" -> SMOOTH_60
            "ULTRA_120", "120" -> ULTRA_120
            else -> SYSTEM_AUTO
        }
    }
}

@Immutable
data class TvDisplayMode(
    val id: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float,
    val alternativeRefreshRates: FloatArray = floatArrayOf(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as TvDisplayMode
        return id == other.id &&
                physicalWidth == other.physicalWidth &&
                physicalHeight == other.physicalHeight &&
                refreshRate == other.refreshRate
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + physicalWidth
        result = 31 * result + physicalHeight
        result = 31 * result + refreshRate.hashCode()
        return result
    }
}

@Immutable
data class TvDisplayCapabilities(
    val displayId: Int = 0,
    val currentModeId: Int = 0,
    val currentPhysicalWidth: Int = 1920,
    val currentPhysicalHeight: Int = 1080,
    val actualRefreshRateHz: Float = 60.0f,
    val supportedModes: List<TvDisplayMode> = emptyList(),
    val compatible60ModeId: Int? = null,
    val compatible120ModeId: Int? = null,
    val canSwitchTo120Seamlessly: Boolean = false,
    val hasAdaptiveRefreshRateSupport: Boolean? = null,
) {
    val is120HzSupported: Boolean
        get() = compatible120ModeId != null ||
                actualRefreshRateHz >= 119.0f ||
                supportedModes.any { it.refreshRate >= 119.0f || it.alternativeRefreshRates.any { rate -> rate >= 119.0f } }

    val is60HzSupported: Boolean
        get() = compatible60ModeId != null || supportedModes.any { it.refreshRate in 58.0f..62.0f }
}
