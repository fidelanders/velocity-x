package com.example.ui

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.RaceAudioEngine
import com.example.data.RacePreferencesRepository
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
import com.example.engine.GameMode
import com.example.engine.RaceSessionConfig
import com.example.engine.RaceTelemetry
import com.example.engine.gl.ShadowCircuitRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class GameScreenRoute {
    CAR_SELECTION,
    CIRCUIT_SELECTION,
    LOADING,
    RACING,
}

data class GameSelectionUiState(
    val selectedLocation: CircuitLocation = CircuitLocation.LAGOS_COASTAL,
    val selectedMode: GameMode = GameMode.CIRCUIT_SPRINT,
    val selectedCar: CarPreset = CarPreset.PHANTOM_GT,
    val bestTimesByLocation: Map<CircuitLocation, Long> = emptyMap(),
    val tiltSteerEnabled: Boolean = false,
    val soundMuted: Boolean = false,
)

class RaceViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val preferencesRepository = RacePreferencesRepository(application.applicationContext)
    private val sensorManager =
        application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val audioEngine = RaceAudioEngine()
    private var lifecycleResumed: Boolean = true
    private var loadingJob: Job? = null

    val renderer: ShadowCircuitRenderer = ShadowCircuitRenderer(
        onRaceFinished = { location, elapsedMs ->
            viewModelScope.launch {
                val isBest = preferencesRepository.recordTimeIfBest(location, elapsedMs)
                if (isBest) {
                    renderer.markNewRecord()
                }
            }
        },
        onAudioTick = { tel, steerMagnitude ->
            audioEngine.updateFromTelemetry(tel, steerMagnitude)
        },
    )

    private val _currentRoute = MutableStateFlow(GameScreenRoute.CAR_SELECTION)
    val currentRoute: StateFlow<GameScreenRoute> = _currentRoute.asStateFlow()

    private val _loadingProgress = MutableStateFlow(0f)
    val loadingProgress: StateFlow<Float> = _loadingProgress.asStateFlow()

    private val _activeTrackSeed = MutableStateFlow(0L)
    val activeTrackSeed: StateFlow<Long> = _activeTrackSeed.asStateFlow()

    val selectionUiState: StateFlow<GameSelectionUiState> = combine(
        preferencesRepository.selectedLocationFlow,
        preferencesRepository.selectedModeFlow,
        preferencesRepository.selectedCarFlow,
        preferencesRepository.bestTimesByLocationFlow,
        preferencesRepository.tiltSteerEnabledFlow,
        preferencesRepository.soundMutedFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        GameSelectionUiState(
            selectedLocation = values[0] as CircuitLocation,
            selectedMode = values[1] as GameMode,
            selectedCar = values[2] as CarPreset,
            bestTimesByLocation = values[3] as Map<CircuitLocation, Long>,
            tiltSteerEnabled = values[4] as Boolean,
            soundMuted = values[5] as Boolean,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GameSelectionUiState())

    val telemetry: StateFlow<RaceTelemetry> = renderer.telemetry

    val tiltSteerEnabled: StateFlow<Boolean> = preferencesRepository.tiltSteerEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val soundMuted: StateFlow<Boolean> = preferencesRepository.soundMutedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _inputState = MutableStateFlow(ControlInput())
    val inputState: StateFlow<ControlInput> = _inputState.asStateFlow()

    val hasAccelerometer: Boolean
        get() = accelerometer != null

    init {
        audioEngine.start()
        viewModelScope.launch {
            soundMuted.collect { muted ->
                audioEngine.setMuted(muted)
            }
        }
        viewModelScope.launch {
            _currentRoute.collect { route ->
                audioEngine.setActive(route == GameScreenRoute.RACING && lifecycleResumed)
            }
        }
        viewModelScope.launch {
            combine(
                preferencesRepository.selectedLocationFlow,
                preferencesRepository.bestTimesByLocationFlow,
            ) { location, bestMap ->
                bestMap[location]
            }.collect { bestMs ->
                renderer.setStoredBestTime(bestMs)
            }
        }
        viewModelScope.launch {
            tiltSteerEnabled.collect { enabled ->
                if (enabled && _currentRoute.value == GameScreenRoute.RACING) {
                    registerTiltSensor()
                } else if (!enabled) {
                    unregisterTiltSensor()
                    updateAnalogSteer(0f)
                }
            }
        }
    }

    fun selectLocation(location: CircuitLocation) {
        viewModelScope.launch {
            preferencesRepository.setSelectedLocation(location)
        }
    }

    fun selectGameMode(mode: GameMode) {
        viewModelScope.launch {
            preferencesRepository.setSelectedMode(mode)
        }
    }

    fun selectCar(car: CarPreset) {
        viewModelScope.launch {
            preferencesRepository.setSelectedCar(car)
        }
    }

    fun goToCircuitSelection() {
        _currentRoute.value = GameScreenRoute.CIRCUIT_SELECTION
    }

    fun backToCarSelection() {
        loadingJob?.cancel()
        unregisterTiltSensor()
        _inputState.value = ControlInput()
        renderer.updateInput(ControlInput())
        renderer.pause()
        _currentRoute.value = GameScreenRoute.CAR_SELECTION
    }

    fun returnToSelectionMenu() {
        loadingJob?.cancel()
        unregisterTiltSensor()
        _inputState.value = ControlInput()
        renderer.updateInput(ControlInput())
        renderer.pause()
        _currentRoute.value = GameScreenRoute.CIRCUIT_SELECTION
    }

    fun startSelectedRace() {
        val state = selectionUiState.value
        val freshSeed = Random.nextLong()
        _activeTrackSeed.value = freshSeed

        val bestForLoc = state.bestTimesByLocation[state.selectedLocation]
        renderer.setStoredBestTime(bestForLoc)
        renderer.configureSession(
            RaceSessionConfig(
                location = state.selectedLocation,
                gameMode = state.selectedMode,
                carPreset = state.selectedCar,
                trackSeed = freshSeed,
            ),
        )
        _inputState.value = ControlInput()
        renderer.updateInput(ControlInput())

        loadingJob?.cancel()
        _loadingProgress.value = 0.05f
        _currentRoute.value = GameScreenRoute.LOADING

        loadingJob = viewModelScope.launch {
            val steps = 20
            for (i in 1..steps) {
                delay(50L)
                _loadingProgress.value = (i.toFloat() / steps.toFloat()).coerceIn(0f, 1f)
            }
            _currentRoute.value = GameScreenRoute.RACING
            if (selectionUiState.value.tiltSteerEnabled) {
                registerTiltSensor()
            }
        }
    }

    fun setLifecycleResumed(resumed: Boolean) {
        lifecycleResumed = resumed
        audioEngine.setActive(_currentRoute.value == GameScreenRoute.RACING && resumed)
    }

    fun setThrottle(pressed: Boolean) {
        updateControl { it.copy(throttle = pressed) }
    }

    fun setBrake(pressed: Boolean) {
        updateControl { it.copy(brake = pressed) }
    }

    fun setSteerLeft(pressed: Boolean) {
        updateControl { it.copy(steerLeft = pressed) }
    }

    fun setSteerRight(pressed: Boolean) {
        updateControl { it.copy(steerRight = pressed) }
    }

    fun setNitro(pressed: Boolean) {
        updateControl { it.copy(nitro = pressed) }
    }

    fun setHandbrake(pressed: Boolean) {
        updateControl { it.copy(handbrake = pressed) }
    }

    fun toggleTiltSteer() {
        if (!hasAccelerometer) return
        viewModelScope.launch {
            preferencesRepository.setTiltSteerEnabled(!tiltSteerEnabled.value)
        }
    }

    fun toggleSoundMuted() {
        viewModelScope.launch {
            preferencesRepository.setSoundMuted(!soundMuted.value)
        }
    }

    fun pauseRace() {
        renderer.pause()
    }

    fun resumeRace() {
        renderer.resume()
    }

    fun restartRace() {
        _inputState.value = ControlInput()
        renderer.updateInput(ControlInput())
        renderer.restart()
    }

    private fun updateAnalogSteer(value: Float) {
        updateControl { it.copy(analogSteer = value.coerceIn(-1f, 1f)) }
    }

    private inline fun updateControl(transform: (ControlInput) -> ControlInput) {
        val next = transform(_inputState.value)
        _inputState.value = next
        renderer.updateInput(next)
    }

    private fun registerTiltSensor() {
        val accel = accelerometer ?: return
        sensorManager?.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME)
    }

    private fun unregisterTiltSensor() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!tiltSteerEnabled.value || _currentRoute.value != GameScreenRoute.RACING || event == null) return
        val rawTilt = event.values[1]
        val deadzone = 0.65f
        val normalized = when {
            rawTilt > deadzone -> ((rawTilt - deadzone) / 4.2f).coerceIn(0f, 1f)
            rawTilt < -deadzone -> ((rawTilt + deadzone) / 4.2f).coerceIn(-1f, 0f)
            else -> 0f
        }
        updateAnalogSteer(normalized)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onCleared() {
        super.onCleared()
        loadingJob?.cancel()
        unregisterTiltSensor()
        audioEngine.release()
    }
}
