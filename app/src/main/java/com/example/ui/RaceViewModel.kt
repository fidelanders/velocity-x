package com.example.ui

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.RaceAudioEngine
import com.example.data.RacePreferencesRepository
import com.example.engine.CameraMode
import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
import com.example.engine.ExhaustStyle
import com.example.engine.GameMode
import com.example.engine.GarageCatalog
import com.example.engine.RaceSessionConfig
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
import com.example.engine.TrackDefinition
import com.example.engine.UpgradeStat
import com.example.engine.gl.GarageTurntableRenderer
import com.example.engine.gl.GlbModelLoader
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
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

enum class GameScreenRoute {
    SPLASH,
    HOME,
    CAR_SELECTION,
    CIRCUIT_SELECTION,
    LOADING,
    RACING,
}

data class GameSelectionUiState(
    val selectedLocation: CircuitLocation = CircuitLocation.POLY_CIRCUIT,
    val selectedMode: GameMode = GameMode.CIRCUIT_SPRINT,
    val selectedCar: CarPreset = CarPreset.PHANTOM_GT,
    val bestTimesByLocation: Map<CircuitLocation, Long> = emptyMap(),
    val customizationsByCar: Map<CarPreset, CarCustomization> = emptyMap(),
    val coinsBalance: Int = GarageCatalog.STARTER_COINS,
    val highScore: Int = 0,
    val tiltSteerEnabled: Boolean = true,
    val autoGasEnabled: Boolean = true,
    val tiltSensitivity: Float = 1.0f,
    val soundMuted: Boolean = false,
) {
    val selectedCustomization: CarCustomization
        get() = customizationsByCar[selectedCar] ?: CarCustomization(favorite = selectedCar == CarPreset.WILDKING_V8)
}

class RaceViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val appContext = application.applicationContext
    private val preferencesRepository = RacePreferencesRepository(appContext)
    private val sensorManager =
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationVectorSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gravitySensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelerometerSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val rotMatrix = FloatArray(9)
    private var activeSensorType: Int = Sensor.TYPE_ACCELEROMETER
    private var bankedCoinsForRun = 0
    private var lastRawSteerAngleRad: Float = 0f
    private var tiltZeroOffsetRad: Float = 0f

    private val audioEngine = RaceAudioEngine()
    private var lifecycleResumed: Boolean = true
    private var splashJob: Job? = null
    private var loadingJob: Job? = null
    private var filteredTiltSteer: Float = 0f

    val garageRenderer: GarageTurntableRenderer = GarageTurntableRenderer(appContext.assets)

    val renderer: ShadowCircuitRenderer = ShadowCircuitRenderer(
        onRaceFinished = { location, elapsedMs, coinsEarned, score ->
            viewModelScope.launch {
                val isBest = preferencesRepository.recordTimeIfBest(location, elapsedMs)
                if (isBest) {
                    renderer.markNewRecord()
                }
                val unbanked = (coinsEarned - bankedCoinsForRun).coerceAtLeast(0)
                bankedCoinsForRun = coinsEarned
                preferencesRepository.addCoins(unbanked + 150) // +150 finish bonus
                preferencesRepository.recordHighScoreIfBest(score)
            }
        },
        onAudioTick = { tel, steerMagnitude ->
            audioEngine.updateFromTelemetry(tel, steerMagnitude)
        },
        assetManager = appContext.assets,
    )

    private val _currentRoute = MutableStateFlow(GameScreenRoute.SPLASH)
    val currentRoute: StateFlow<GameScreenRoute> = _currentRoute.asStateFlow()

    private val _splashProgress = MutableStateFlow(0.08f)
    val splashProgress: StateFlow<Float> = _splashProgress.asStateFlow()

    private val _loadingProgress = MutableStateFlow(0f)
    val loadingProgress: StateFlow<Float> = _loadingProgress.asStateFlow()

    private val _activeTrackSeed = MutableStateFlow(0L)
    val activeTrackSeed: StateFlow<Long> = _activeTrackSeed.asStateFlow()

    private val _rawInputState = MutableStateFlow(ControlInput())
    val inputState: StateFlow<ControlInput> = _rawInputState.asStateFlow()

    val selectionUiState: StateFlow<GameSelectionUiState> = combine(
        combine(
            preferencesRepository.selectedLocationFlow,
            preferencesRepository.selectedModeFlow,
            preferencesRepository.selectedCarFlow,
            preferencesRepository.bestTimesByLocationFlow,
            preferencesRepository.customizationsByCarFlow,
        ) { loc, mode, car, bests, customs ->
            Quint(loc, mode, car, bests, customs)
        },
        combine(
            combine(
                preferencesRepository.coinsBalanceFlow,
                preferencesRepository.highScoreFlow,
                preferencesRepository.tiltSteerEnabledFlow,
            ) { coins, highScore, tilt -> Triple(coins, highScore, tilt) },
            combine(
                preferencesRepository.autoGasEnabledFlow,
                preferencesRepository.tiltSensitivityFlow,
                preferencesRepository.soundMutedFlow,
            ) { autoGas, sens, muted -> Triple(autoGas, sens, muted) },
        ) { a, b ->
            Sext(
                coins = a.first,
                highScore = a.second,
                tilt = a.third,
                autoGas = b.first,
                sens = b.second,
                muted = b.third,
            )
        },
    ) { left, right ->
        GameSelectionUiState(
            selectedLocation = left.loc,
            selectedMode = left.mode,
            selectedCar = left.car,
            bestTimesByLocation = left.bests,
            customizationsByCar = left.customs,
            coinsBalance = right.coins,
            highScore = right.highScore,
            tiltSteerEnabled = right.tilt,
            autoGasEnabled = right.autoGas,
            tiltSensitivity = right.sens,
            soundMuted = right.muted,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GameSelectionUiState())

    val telemetry: StateFlow<RaceTelemetry> = renderer.telemetry

    val tiltSteerEnabled: StateFlow<Boolean> = preferencesRepository.tiltSteerEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val autoGasEnabled: StateFlow<Boolean> = preferencesRepository.autoGasEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val tiltSensitivity: StateFlow<Float> = preferencesRepository.tiltSensitivityFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 1.0f)

    val soundMuted: StateFlow<Boolean> = preferencesRepository.soundMutedFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val hasAccelerometer: Boolean
        get() = rotationVectorSensor != null || gravitySensor != null || accelerometerSensor != null

    init {
        if (TrackDefinition.customPolyCenterline == null) {
            TrackDefinition.customPolyCenterline = GlbModelLoader.loadTrackCenterline(appContext.assets)
        }
        audioEngine.start()
        startSplashSequence()

        viewModelScope.launch {
            selectionUiState.collect { state ->
                garageRenderer.updateVehicle(state.selectedCar, state.selectedCustomization)
            }
        }
        viewModelScope.launch {
            soundMuted.collect { muted ->
                audioEngine.setMuted(muted)
            }
        }
        viewModelScope.launch {
            _currentRoute.collect { route ->
                audioEngine.setActive(route == GameScreenRoute.RACING && lifecycleResumed)
                if (route == GameScreenRoute.RACING && tiltSteerEnabled.value && lifecycleResumed) {
                    registerTiltSensor()
                } else if (route != GameScreenRoute.RACING) {
                    unregisterTiltSensor()
                }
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
                if (enabled && _currentRoute.value == GameScreenRoute.RACING && lifecycleResumed) {
                    registerTiltSensor()
                } else if (!enabled) {
                    unregisterTiltSensor()
                    filteredTiltSteer = 0f
                    updateAnalogSteer(0f)
                }
            }
        }
        viewModelScope.launch {
            autoGasEnabled.collect {
                pushEffectiveInput(_rawInputState.value)
            }
        }
        viewModelScope.launch {
            var lastStatus = RaceStatus.READY
            telemetry.collect { tel ->
                if (tel.status != lastStatus) {
                    lastStatus = tel.status
                    if (tel.status == RaceStatus.RACING) {
                        pushEffectiveInput(_rawInputState.value)
                    }
                }
                if (tel.status == RaceStatus.RACING && tel.coinsCollected > bankedCoinsForRun) {
                    val delta = tel.coinsCollected - bankedCoinsForRun
                    bankedCoinsForRun = tel.coinsCollected
                    preferencesRepository.addCoins(delta * 5) // 5 garage coins per pickup
                }
            }
        }
    }

    private fun startSplashSequence() {
        splashJob?.cancel()
        splashJob = viewModelScope.launch {
            val steps = 24
            for (i in 1..steps) {
                delay(50L)
                _splashProgress.value = (i.toFloat() / steps.toFloat()).coerceIn(0f, 1f)
            }
            if (_currentRoute.value == GameScreenRoute.SPLASH) {
                _currentRoute.value = GameScreenRoute.HOME
            }
        }
    }

    fun skipSplashToHome() {
        splashJob?.cancel()
        _splashProgress.value = 1f
        _currentRoute.value = GameScreenRoute.HOME
    }

    fun returnToHome() {
        loadingJob?.cancel()
        unregisterTiltSensor()
        filteredTiltSteer = 0f
        _rawInputState.value = ControlInput()
        renderer.updateInput(ControlInput())
        renderer.pause()
        _currentRoute.value = GameScreenRoute.HOME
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

    fun selectNextCar() {
        val entries = CarPreset.entries
        val currentIdx = entries.indexOf(selectionUiState.value.selectedCar).coerceAtLeast(0)
        selectCar(entries[(currentIdx + 1) % entries.size])
    }

    fun selectPrevCar() {
        val entries = CarPreset.entries
        val currentIdx = entries.indexOf(selectionUiState.value.selectedCar).coerceAtLeast(0)
        selectCar(entries[(currentIdx - 1 + entries.size) % entries.size])
    }

    fun upgradeCarStat(stat: UpgradeStat) {
        val car = selectionUiState.value.selectedCar
        viewModelScope.launch {
            preferencesRepository.purchaseUpgrade(car, stat)
        }
    }

    fun selectCarPaint(paintIndex: Int) {
        val car = selectionUiState.value.selectedCar
        viewModelScope.launch {
            preferencesRepository.setCarPaint(car, paintIndex)
        }
    }

    fun selectCarRim(rimIndex: Int) {
        val car = selectionUiState.value.selectedCar
        viewModelScope.launch {
            preferencesRepository.setCarRim(car, rimIndex)
        }
    }

    fun selectCarExhaust(style: ExhaustStyle) {
        val car = selectionUiState.value.selectedCar
        viewModelScope.launch {
            preferencesRepository.setCarExhaust(car, style)
        }
    }

    fun toggleFavoriteCar() {
        val car = selectionUiState.value.selectedCar
        viewModelScope.launch {
            preferencesRepository.toggleCarFavorite(car)
        }
    }

    fun goToCircuitSelection() {
        _currentRoute.value = GameScreenRoute.CIRCUIT_SELECTION
    }

    fun backToCarSelection() {
        loadingJob?.cancel()
        unregisterTiltSensor()
        filteredTiltSteer = 0f
        _rawInputState.value = ControlInput()
        renderer.updateInput(ControlInput())
        renderer.pause()
        _currentRoute.value = GameScreenRoute.CAR_SELECTION
    }

    fun returnToSelectionMenu() {
        loadingJob?.cancel()
        unregisterTiltSensor()
        filteredTiltSteer = 0f
        _rawInputState.value = ControlInput()
        renderer.updateInput(ControlInput())
        renderer.pause()
        _currentRoute.value = GameScreenRoute.CIRCUIT_SELECTION
    }

    fun startChapterRace(location: CircuitLocation) {
        viewModelScope.launch {
            preferencesRepository.setSelectedLocation(location)
        }
        startSelectedRace(overrideLocation = location)
    }

    fun startSelectedRace(overrideLocation: CircuitLocation? = null) {
        val state = selectionUiState.value
        val targetLocation = overrideLocation ?: state.selectedLocation
        val freshSeed = Random.nextLong()
        _activeTrackSeed.value = freshSeed
        bankedCoinsForRun = 0

        val bestForLoc = state.bestTimesByLocation[targetLocation]
        renderer.setStoredBestTime(bestForLoc)
        renderer.configureSession(
            RaceSessionConfig(
                location = targetLocation,
                gameMode = state.selectedMode,
                carPreset = state.selectedCar,
                trackSeed = freshSeed,
                customization = state.selectedCustomization,
            ),
        )
        filteredTiltSteer = 0f
        _rawInputState.value = ControlInput()
        pushEffectiveInput(ControlInput())

        loadingJob?.cancel()
        _loadingProgress.value = 0.05f
        _currentRoute.value = GameScreenRoute.LOADING

        loadingJob = viewModelScope.launch {
            val steps = 18
            for (i in 1..steps) {
                delay(45L)
                _loadingProgress.value = (i.toFloat() / steps.toFloat()).coerceIn(0f, 1f)
            }
            _currentRoute.value = GameScreenRoute.RACING
            if (selectionUiState.value.tiltSteerEnabled && lifecycleResumed) {
                registerTiltSensor()
            }
        }
    }

    fun setLifecycleResumed(resumed: Boolean) {
        lifecycleResumed = resumed
        audioEngine.setActive(_currentRoute.value == GameScreenRoute.RACING && resumed)
        if (resumed) {
            if (tiltSteerEnabled.value && _currentRoute.value == GameScreenRoute.RACING) {
                registerTiltSensor()
            }
        } else {
            unregisterTiltSensor()
            filteredTiltSteer = 0f
            updateAnalogSteer(0f)
        }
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

    fun toggleAutoGas() {
        viewModelScope.launch {
            preferencesRepository.setAutoGasEnabled(!autoGasEnabled.value)
        }
    }

    fun setTiltSensitivity(sensitivity: Float) {
        viewModelScope.launch {
            preferencesRepository.setTiltSensitivity(sensitivity)
        }
    }

    fun toggleSoundMuted() {
        viewModelScope.launch {
            preferencesRepository.setSoundMuted(!soundMuted.value)
        }
    }

    fun cycleCameraMode(): CameraMode = renderer.cycleCameraMode()

    fun recenterTilt() {
        tiltZeroOffsetRad = lastRawSteerAngleRad
        filteredTiltSteer = 0f
        updateAnalogSteer(0f)
    }

    fun switchCarLive(car: CarPreset) {
        val customization = selectionUiState.value.customizationsByCar[car]
            ?: CarCustomization(favorite = car == CarPreset.WILDKING_V8)
        renderer.setPlayerVehicle(car, customization)
        viewModelScope.launch {
            preferencesRepository.setSelectedCar(car)
        }
    }

    fun pauseRace() {
        _rawInputState.value = ControlInput()
        renderer.updateInput(ControlInput())
        renderer.pause()
    }

    fun resumeRace() {
        pushEffectiveInput(_rawInputState.value)
        renderer.resume()
    }

    fun restartRace() {
        bankedCoinsForRun = 0
        filteredTiltSteer = 0f
        _rawInputState.value = ControlInput()
        pushEffectiveInput(ControlInput())
        renderer.restart()
    }

    private fun updateAnalogSteer(value: Float) {
        updateControl { it.copy(analogSteer = value.coerceIn(-1f, 1f)) }
    }

    private inline fun updateControl(transform: (ControlInput) -> ControlInput) {
        val next = transform(_rawInputState.value)
        _rawInputState.value = next
        pushEffectiveInput(next)
    }

    private fun pushEffectiveInput(raw: ControlInput) {
        val isRacing = _currentRoute.value == GameScreenRoute.RACING &&
            telemetry.value.status == RaceStatus.RACING
        val effective = if (isRacing && autoGasEnabled.value && !raw.brake) {
            raw.copy(throttle = true)
        } else {
            raw
        }
        renderer.updateInput(effective)
    }

    private fun registerTiltSensor() {
        val mgr = sensorManager ?: return
        try {
            mgr.unregisterListener(this)
            val sensor = when {
                rotationVectorSensor != null -> rotationVectorSensor
                gravitySensor != null -> gravitySensor
                else -> accelerometerSensor
            } ?: return
            activeSensorType = sensor.type
            mgr.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        } catch (_: Throwable) {
            // Device refused sensor registration; keep touch steering working.
        }
    }

    private fun unregisterTiltSensor() {
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Throwable) {
            // Ignore sensor teardown failures on OEM builds.
        }
    }

    private fun currentDisplayRotation(): Int {
        return try {
            val dm = appContext.getSystemService(DisplayManager::class.java)
            dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        } catch (_: Throwable) {
            Surface.ROTATION_0
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!tiltSteerEnabled.value || _currentRoute.value != GameScreenRoute.RACING || event == null || event.values.size < 3) return

        // Extract world UP vector in device coordinates without Euler angles (zero gimbal lock at any phone pitch).
        val rawUpX: Float
        val rawUpY: Float
        val rawUpZ: Float
        if (activeSensorType == Sensor.TYPE_ROTATION_VECTOR && event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            try {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
            } catch (_: IllegalArgumentException) {
                return
            }
            rawUpX = rotMatrix[6]
            rawUpY = rotMatrix[7]
            rawUpZ = rotMatrix[8]
        } else {
            // Both TYPE_GRAVITY and TYPE_ACCELEROMETER point along world UP (reaction against gravity).
            rawUpX = event.values[0]
            rawUpY = event.values[1]
            rawUpZ = event.values[2]
        }

        // Remap into the active display orientation so tilting right always steers right.
        val upX: Float
        val upY: Float
        when (currentDisplayRotation()) {
            Surface.ROTATION_90 -> {
                upX = -rawUpY
                upY = rawUpX
            }
            Surface.ROTATION_180 -> {
                upX = -rawUpX
                upY = -rawUpY
            }
            Surface.ROTATION_270 -> {
                upX = rawUpY
                upY = -rawUpX
            }
            else -> {
                upX = rawUpX
                upY = rawUpY
            }
        }

        // When tilting right (clockwise), world UP leans toward -X in screen coordinates -> positive steer angle.
        val rawAngleRad = atan2(-upX, hypot(upY, rawUpZ))
        lastRawSteerAngleRad = rawAngleRad
        val angleRad = rawAngleRad - tiltZeroOffsetRad

        val sens = tiltSensitivity.value.coerceIn(0.6f, 1.5f)
        val deadzone = 0.028f // ~1.6 deg crisp center feel
        val range = 0.36f / sens
        val target = when {
            angleRad > deadzone -> ((angleRad - deadzone) / range).coerceIn(0f, 1f)
            angleRad < -deadzone -> ((angleRad + deadzone) / range).coerceIn(-1f, 0f)
            else -> 0f
        }

        filteredTiltSteer += (target - filteredTiltSteer) * 0.42f
        if (kotlin.math.abs(filteredTiltSteer) < 0.008f && target == 0f) {
            filteredTiltSteer = 0f
        }
        updateAnalogSteer(filteredTiltSteer)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onCleared() {
        super.onCleared()
        splashJob?.cancel()
        loadingJob?.cancel()
        unregisterTiltSensor()
        audioEngine.release()
    }

    private data class Quint<A, B, C, D, E>(val loc: A, val mode: B, val car: C, val bests: D, val customs: E)
    private data class Sext(
        val coins: Int,
        val highScore: Int,
        val tilt: Boolean,
        val autoGas: Boolean,
        val sens: Float,
        val muted: Boolean,
    )
}
