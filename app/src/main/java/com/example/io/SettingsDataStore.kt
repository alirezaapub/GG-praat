package com.example.io

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.praatDataStore: DataStore<Preferences> by preferencesDataStore(name = "praat_settings")

enum class SpectrogramColormap(val label: String) {
    GRAYSCALE("Grayscale (Praat)"),
    VIRIDIS("Viridis"),
    MAGMA("Magma")
}

data class PraatPreferences(
    val darkTheme: Boolean = false,
    val pitchFloorHz: Double = 75.0,
    val pitchCeilingHz: Double = 600.0,
    val maxFormants: Int = 5,
    val maxFormantHz: Double = 5500.0,
    val spectrogramMaxFreqHz: Double = 5000.0,
    val spectrogramWindowLengthSec: Double = 0.005,
    val spectrogramDynamicRangeDb: Double = 70.0,
    val colormap: SpectrogramColormap = SpectrogramColormap.GRAYSCALE
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val PITCH_FLOOR = doublePreferencesKey("pitch_floor")
        val PITCH_CEILING = doublePreferencesKey("pitch_ceiling")
        val MAX_FORMANTS = intPreferencesKey("max_formants")
        val MAX_FORMANT_HZ = doublePreferencesKey("max_formant_hz")
        val SPEC_MAX_FREQ = doublePreferencesKey("spec_max_freq")
        val SPEC_WIN_LEN = doublePreferencesKey("spec_win_len")
        val SPEC_DYN_RANGE = doublePreferencesKey("spec_dyn_range")
        val COLORMAP = stringPreferencesKey("colormap")
    }

    val preferences: Flow<PraatPreferences> = context.praatDataStore.data.map { prefs ->
        val cmapName = prefs[Keys.COLORMAP] ?: SpectrogramColormap.GRAYSCALE.name
        val cmap = runCatching { SpectrogramColormap.valueOf(cmapName) }.getOrDefault(SpectrogramColormap.GRAYSCALE)
        PraatPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            pitchFloorHz = prefs[Keys.PITCH_FLOOR] ?: 75.0,
            pitchCeilingHz = prefs[Keys.PITCH_CEILING] ?: 600.0,
            maxFormants = prefs[Keys.MAX_FORMANTS] ?: 5,
            maxFormantHz = prefs[Keys.MAX_FORMANT_HZ] ?: 5500.0,
            spectrogramMaxFreqHz = prefs[Keys.SPEC_MAX_FREQ] ?: 5000.0,
            spectrogramWindowLengthSec = prefs[Keys.SPEC_WIN_LEN] ?: 0.005,
            spectrogramDynamicRangeDb = prefs[Keys.SPEC_DYN_RANGE] ?: 70.0,
            colormap = cmap
        )
    }

    suspend fun update(transform: (PraatPreferences) -> PraatPreferences) {
        context.praatDataStore.edit { prefs ->
            val current = PraatPreferences(
                darkTheme = prefs[Keys.DARK_THEME] ?: false,
                pitchFloorHz = prefs[Keys.PITCH_FLOOR] ?: 75.0,
                pitchCeilingHz = prefs[Keys.PITCH_CEILING] ?: 600.0,
                maxFormants = prefs[Keys.MAX_FORMANTS] ?: 5,
                maxFormantHz = prefs[Keys.MAX_FORMANT_HZ] ?: 5500.0,
                spectrogramMaxFreqHz = prefs[Keys.SPEC_MAX_FREQ] ?: 5000.0,
                spectrogramWindowLengthSec = prefs[Keys.SPEC_WIN_LEN] ?: 0.005,
                spectrogramDynamicRangeDb = prefs[Keys.SPEC_DYN_RANGE] ?: 70.0,
                colormap = runCatching {
                    SpectrogramColormap.valueOf(prefs[Keys.COLORMAP] ?: SpectrogramColormap.GRAYSCALE.name)
                }.getOrDefault(SpectrogramColormap.GRAYSCALE)
            )
            val next = transform(current)
            prefs[Keys.DARK_THEME] = next.darkTheme
            prefs[Keys.PITCH_FLOOR] = next.pitchFloorHz
            prefs[Keys.PITCH_CEILING] = next.pitchCeilingHz
            prefs[Keys.MAX_FORMANTS] = next.maxFormants
            prefs[Keys.MAX_FORMANT_HZ] = next.maxFormantHz
            prefs[Keys.SPEC_MAX_FREQ] = next.spectrogramMaxFreqHz
            prefs[Keys.SPEC_WIN_LEN] = next.spectrogramWindowLengthSec
            prefs[Keys.SPEC_DYN_RANGE] = next.spectrogramDynamicRangeDb
            prefs[Keys.COLORMAP] = next.colormap.name
        }
    }
}
