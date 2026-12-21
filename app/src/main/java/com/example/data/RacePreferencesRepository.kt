package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.GameMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.raceDataStore: DataStore<Preferences> by preferencesDataStore(name = "velocity_x_prefs")

class RacePreferencesRepository(private val context: Context) {

    private val tiltSteerKey = booleanPreferencesKey("tilt_steer_enabled")
    private val soundMutedKey = booleanPreferencesKey("sound_muted")
    private val selectedLocationKey = stringPreferencesKey("selected_location_id")
    private val selectedCarKey = stringPreferencesKey("selected_car_id")
    private val selectedModeKey = stringPreferencesKey("selected_mode_name")

    private fun bestTimeKey(location: CircuitLocation) =
        // v2: tracks are ~3.5x longer, so old short-track records must not carry over
        longPreferencesKey("best_time_v2_${location.id}_ms")

    val bestTimesByLocationFlow: Flow<Map<CircuitLocation, Long>> = context.raceDataStore.data.map { prefs ->
        buildMap {
            for (loc in CircuitLocation.entries) {
                prefs[bestTimeKey(loc)]?.let { put(loc, it) }
            }
        }
    }

    val tiltSteerEnabledFlow: Flow<Boolean> = context.raceDataStore.data.map { prefs ->
        prefs[tiltSteerKey] ?: false
    }

    val soundMutedFlow: Flow<Boolean> = context.raceDataStore.data.map { prefs ->
        prefs[soundMutedKey] ?: false
    }

    val selectedLocationFlow: Flow<CircuitLocation> = context.raceDataStore.data.map { prefs ->
        val id = prefs[selectedLocationKey]
        CircuitLocation.entries.firstOrNull { it.id == id } ?: CircuitLocation.LAGOS_COASTAL
    }

    val selectedCarFlow: Flow<CarPreset> = context.raceDataStore.data.map { prefs ->
        val id = prefs[selectedCarKey]
        CarPreset.entries.firstOrNull { it.id == id } ?: CarPreset.PHANTOM_GT
    }

    val selectedModeFlow: Flow<GameMode> = context.raceDataStore.data.map { prefs ->
        val name = prefs[selectedModeKey]
        GameMode.entries.firstOrNull { it.name == name } ?: GameMode.CIRCUIT_SPRINT
    }

    suspend fun recordTimeIfBest(location: CircuitLocation, elapsedMs: Long): Boolean {
        var isNewBest = false
        context.raceDataStore.edit { prefs ->
            val key = bestTimeKey(location)
            val currentBest = prefs[key]
            if (currentBest == null || elapsedMs < currentBest) {
                prefs[key] = elapsedMs
                isNewBest = true
            }
        }
        return isNewBest
    }

    suspend fun setTiltSteerEnabled(enabled: Boolean) {
        context.raceDataStore.edit { prefs ->
            prefs[tiltSteerKey] = enabled
        }
    }

    suspend fun setSoundMuted(muted: Boolean) {
        context.raceDataStore.edit { prefs ->
            prefs[soundMutedKey] = muted
        }
    }

    suspend fun setSelectedLocation(location: CircuitLocation) {
        context.raceDataStore.edit { prefs ->
            prefs[selectedLocationKey] = location.id
        }
    }

    suspend fun setSelectedCar(car: CarPreset) {
        context.raceDataStore.edit { prefs ->
            prefs[selectedCarKey] = car.id
        }
    }

    suspend fun setSelectedMode(mode: GameMode) {
        context.raceDataStore.edit { prefs ->
            prefs[selectedModeKey] = mode.name
        }
    }
}
