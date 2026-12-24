package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ExhaustStyle
import com.example.engine.GameMode
import com.example.engine.GarageCatalog
import com.example.engine.UpgradeStat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.raceDataStore: DataStore<Preferences> by preferencesDataStore(name = "velocity_x_prefs")

class RacePreferencesRepository(private val context: Context) {

    // v2 key resets any legacy persisted false value so tilt-to-steer works out of the box.
    private val tiltSteerKey = booleanPreferencesKey("tilt_steer_v2_enabled")
    private val autoGasKey = booleanPreferencesKey("auto_gas_enabled")
    private val tiltSensitivityKey = floatPreferencesKey("tilt_sensitivity")
    private val soundMutedKey = booleanPreferencesKey("sound_muted")
    private val selectedLocationKey = stringPreferencesKey("selected_location_v2_id")
    private val selectedCarKey = stringPreferencesKey("selected_car_id")
    private val selectedModeKey = stringPreferencesKey("selected_mode_name")
    private val coinsBalanceKey = intPreferencesKey("garage_coins_balance")
    private val highScoreKey = intPreferencesKey("race_high_score")

    private fun bestTimeKey(location: CircuitLocation) =
        // v2: tracks are ~3.5x longer, so old short-track records must not carry over
        longPreferencesKey("best_time_v2_${location.id}_ms")

    private fun carEngineLvKey(car: CarPreset) = intPreferencesKey("car_${car.id}_engine_lv")
    private fun carGripLvKey(car: CarPreset) = intPreferencesKey("car_${car.id}_grip_lv")
    private fun carNitroLvKey(car: CarPreset) = intPreferencesKey("car_${car.id}_nitro_lv")
    private fun carStrengthLvKey(car: CarPreset) = intPreferencesKey("car_${car.id}_strength_lv")
    private fun carPaintIdxKey(car: CarPreset) = intPreferencesKey("car_${car.id}_paint_idx")
    private fun carRimIdxKey(car: CarPreset) = intPreferencesKey("car_${car.id}_rim_idx")
    private fun carExhaustKey(car: CarPreset) = stringPreferencesKey("car_${car.id}_exhaust")
    private fun carFavoriteKey(car: CarPreset) = booleanPreferencesKey("car_${car.id}_favorite")

    val bestTimesByLocationFlow: Flow<Map<CircuitLocation, Long>> = context.raceDataStore.data.map { prefs ->
        buildMap {
            for (loc in CircuitLocation.entries) {
                prefs[bestTimeKey(loc)]?.let { put(loc, it) }
            }
        }
    }

    val customizationsByCarFlow: Flow<Map<CarPreset, CarCustomization>> = context.raceDataStore.data.map { prefs ->
        buildMap {
            for (car in CarPreset.entries) {
                val exhaustName = prefs[carExhaustKey(car)]
                val exhaust = ExhaustStyle.entries.firstOrNull { it.name == exhaustName }
                put(
                    car,
                    CarCustomization(
                        engineLv = (prefs[carEngineLvKey(car)] ?: 1).coerceIn(1, CarCustomization.MAX_LEVEL),
                        gripLv = (prefs[carGripLvKey(car)] ?: 1).coerceIn(1, CarCustomization.MAX_LEVEL),
                        nitroLv = (prefs[carNitroLvKey(car)] ?: 1).coerceIn(1, CarCustomization.MAX_LEVEL),
                        strengthLv = (prefs[carStrengthLvKey(car)] ?: 1).coerceIn(1, CarCustomization.MAX_LEVEL),
                        paintIndex = prefs[carPaintIdxKey(car)] ?: -1,
                        rimIndex = prefs[carRimIdxKey(car)] ?: -1,
                        exhaustStyle = exhaust,
                        favorite = prefs[carFavoriteKey(car)] ?: (car == CarPreset.WILDKING_V8),
                    ),
                )
            }
        }
    }

    val coinsBalanceFlow: Flow<Int> = context.raceDataStore.data.map { prefs ->
        prefs[coinsBalanceKey] ?: GarageCatalog.STARTER_COINS
    }

    val highScoreFlow: Flow<Int> = context.raceDataStore.data.map { prefs ->
        prefs[highScoreKey] ?: 0
    }

    /** Tilt / auto-rotate steering is enabled by default so rotating the phone steers right away. */
    val tiltSteerEnabledFlow: Flow<Boolean> = context.raceDataStore.data.map { prefs ->
        prefs[tiltSteerKey] ?: true
    }

    /** Auto-gas keeps the car rolling smoothly while tilting so rotating the phone alone drives the race. */
    val autoGasEnabledFlow: Flow<Boolean> = context.raceDataStore.data.map { prefs ->
        prefs[autoGasKey] ?: true
    }

    val tiltSensitivityFlow: Flow<Float> = context.raceDataStore.data.map { prefs ->
        (prefs[tiltSensitivityKey] ?: 1.0f).coerceIn(0.6f, 1.5f)
    }

    val soundMutedFlow: Flow<Boolean> = context.raceDataStore.data.map { prefs ->
        prefs[soundMutedKey] ?: false
    }

    val selectedLocationFlow: Flow<CircuitLocation> = context.raceDataStore.data.map { prefs ->
        val id = prefs[selectedLocationKey]
        CircuitLocation.entries.firstOrNull { it.id == id } ?: CircuitLocation.POLY_CIRCUIT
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

    suspend fun addCoins(amount: Int) {
        if (amount <= 0) return
        context.raceDataStore.edit { prefs ->
            val current = prefs[coinsBalanceKey] ?: GarageCatalog.STARTER_COINS
            prefs[coinsBalanceKey] = (current + amount).coerceAtLeast(0)
        }
    }

    suspend fun recordHighScoreIfBest(score: Int) {
        if (score <= 0) return
        context.raceDataStore.edit { prefs ->
            val current = prefs[highScoreKey] ?: 0
            if (score > current) {
                prefs[highScoreKey] = score
            }
        }
    }

    suspend fun purchaseUpgrade(car: CarPreset, stat: UpgradeStat): Boolean {
        var bought = false
        context.raceDataStore.edit { prefs ->
            val key = when (stat) {
                UpgradeStat.ENGINE -> carEngineLvKey(car)
                UpgradeStat.GRIP -> carGripLvKey(car)
                UpgradeStat.NITRO -> carNitroLvKey(car)
                UpgradeStat.STRENGTH -> carStrengthLvKey(car)
            }
            val currentLv = (prefs[key] ?: 1).coerceIn(1, CarCustomization.MAX_LEVEL)
            val cost = GarageCatalog.upgradeCostForNextLevel(currentLv) ?: return@edit
            val coins = prefs[coinsBalanceKey] ?: GarageCatalog.STARTER_COINS
            if (coins >= cost) {
                prefs[coinsBalanceKey] = coins - cost
                prefs[key] = currentLv + 1
                bought = true
            }
        }
        return bought
    }

    suspend fun setCarPaint(car: CarPreset, paintIndex: Int) {
        context.raceDataStore.edit { prefs ->
            prefs[carPaintIdxKey(car)] = paintIndex
        }
    }

    suspend fun setCarRim(car: CarPreset, rimIndex: Int) {
        context.raceDataStore.edit { prefs ->
            prefs[carRimIdxKey(car)] = rimIndex
        }
    }

    suspend fun setCarExhaust(car: CarPreset, style: ExhaustStyle) {
        context.raceDataStore.edit { prefs ->
            prefs[carExhaustKey(car)] = style.name
        }
    }

    suspend fun toggleCarFavorite(car: CarPreset) {
        context.raceDataStore.edit { prefs ->
            val key = carFavoriteKey(car)
            val current = prefs[key] ?: (car == CarPreset.WILDKING_V8)
            prefs[key] = !current
        }
    }

    suspend fun setTiltSteerEnabled(enabled: Boolean) {
        context.raceDataStore.edit { prefs ->
            prefs[tiltSteerKey] = enabled
        }
    }

    suspend fun setAutoGasEnabled(enabled: Boolean) {
        context.raceDataStore.edit { prefs ->
            prefs[autoGasKey] = enabled
        }
    }

    suspend fun setTiltSensitivity(sensitivity: Float) {
        context.raceDataStore.edit { prefs ->
            prefs[tiltSensitivityKey] = sensitivity.coerceIn(0.6f, 1.5f)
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
