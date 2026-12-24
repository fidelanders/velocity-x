package com.example.engine.gl

import android.content.res.AssetManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.engine.CameraMode
import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
import com.example.engine.ExhaustStyle
import com.example.engine.GameEngineBridge
import com.example.engine.RaceSessionConfig
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
import com.example.engine.TrackDefinition
import com.example.engine.TrafficCar
import com.example.engine.VehiclePhysics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class ShadowCircuitRenderer(
    private val onRaceFinished: (location: CircuitLocation, elapsedMs: Long, coinsEarned: Int, score: Int) -> Unit,
    private val onAudioTick: (telemetry: RaceTelemetry, steerMagnitude: Float) -> Unit = { _, _ -> },
    private val assetManager: AssetManager? = null,
) : GLSurfaceView.Renderer, GameEngineBridge {

    private val physics = VehiclePhysics()

    private val _telemetry = MutableStateFlow(physics.toTelemetry(bestTimeMs = null, isNewRecord = false))
    override val telemetry: StateFlow<RaceTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var currentInput = ControlInput()

    @Volatile
    private var pendingCommand: EngineCommand? = null

    @Volatile
    private var pendingSessionConfig: RaceSessionConfig? = null

    @Volatile
    private var pendingCarSwap: Pair<CarPreset, CarCustomization>? = null

    @Volatile
    private var activeCameraMode: CameraMode = CameraMode.CHASE

    @Volatile
    private var bestTimeMs: Long? = null

    @Volatile
    private var isNewRecordForRun: Boolean = false

    private var finishNotifiedForRun: Boolean = false
    private var glInitialized: Boolean = false

    private lateinit var shader: ShaderProgram
    private var atmosphere: Atmosphere = Atmosphere.forLocation(CircuitLocation.POLY_CIRCUIT)

    // Static scene
    private var skyDomeMesh: Mesh? = null
    private var groundMesh: Mesh? = null
    private var trackChunks: Array<Mesh?> = arrayOfNulls(0)
    private var sceneryChunks: Array<Mesh?> = arrayOfNulls(0)
    private var rivalMeshes: Array<Mesh?> = arrayOfNulls(0)
    private var playerChassisMesh: Mesh? = null
    private var playerWheelMesh: Mesh? = null
    private var playerGlbCar: GlbCarModel? = null
    private var polyTrackModel: GlbTrackModel? = null
    private var trafficPack: GlbTrafficPack? = null
    private var taillightMesh: Mesh? = null
    private var trafficCarMesh: Mesh? = null
    private var trafficTaillightMesh: Mesh? = null
    private var wheelMesh: Mesh? = null
    private var coinMesh: Mesh? = null

    // Dynamic effects
    private val particles = ParticleSystem()
    private val skidMarks = SkidMarks()
    private val softBatch = VertexBatch(5200)
    private val hotBatch = VertexBatch(12000)
    private val groundBatch = VertexBatch(6200)
    private var softMesh: DynamicMesh? = null
    private var hotMesh: DynamicMesh? = null
    private var groundFxMesh: DynamicMesh? = null
    private val fxRandom = Random(11)

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    private var aspectRatio: Float = 16f / 9f
    private var lastFrameNs: Long = 0L
    private var physicsAccumulatorSec: Float = 0f

    // Interpolated render state (physics runs at fixed 120Hz, rendering at display refresh rate)
    private var prevX = 0f
    private var prevY = 0f
    private var prevZ = 0f
    private var prevYaw = 0f
    private var prevRoll = 0f
    private var prevPitch = 0f
    private var prevSteerVis = 0f
    private var renderX = 0f
    private var renderY = 0f
    private var renderZ = 0f
    private var renderYaw = 0f
    private var renderRoll = 0f
    private var renderPitch = 0f
    private var renderSteerVis = 0f

    // Camera
    private var camYawRad: Float = 0f
    private var camPosX: Float = 0f
    private var camPosY: Float = 0f
    private var camPosZ: Float = 0f
    private var lookSmoothX: Float = 0f
    private var lookSmoothY: Float = 1f
    private var lookSmoothZ: Float = 0f
    private var camFov: Float = 60f
    private var fovKick: Float = 0f
    private var camInitialized: Boolean = false
    private var shakePhase: Float = 0f
    private var impactShake: Float = 0f
    private var animPhase: Float = 0f
    private var orbitPhase: Float = 0f
    private var camRightX = 1f
    private var camRightY = 0f
    private var camRightZ = 0f
    private var camUpX = 0f
    private var camUpY = 1f
    private var camUpZ = 0f

    // Effect emitters
    private var lastImpactCounter = 0
    private var wasNitroActive = false
    private var smokeAccumL = 0f
    private var smokeAccumR = 0f
    private var sparkAccum = 0f
    private var flameAccum = 0f
    private var windAccum = 0f
    private var lastShiftCounter = 0

    private var lastHudEmitNs: Long = 0L

    enum class EngineCommand {
        PAUSE,
        RESUME,
        RESTART,
    }

    fun setStoredBestTime(bestMs: Long?) {
        bestTimeMs = bestMs
        _telemetry.value = _telemetry.value.copy(bestTimeMs = bestMs)
    }

    fun markNewRecord() {
        isNewRecordForRun = true
    }

    init {
        if (assetManager != null && TrackDefinition.customPolyCenterline == null) {
            TrackDefinition.customPolyCenterline = GlbModelLoader.loadTrackCenterline(assetManager)
            if (physics.sessionConfig.location == CircuitLocation.POLY_CIRCUIT) {
                physics.configure(physics.sessionConfig)
                _telemetry.value = physics.toTelemetry(bestTimeMs = bestTimeMs, isNewRecord = false)
            }
        }
    }

    override fun configureSession(config: RaceSessionConfig) {
        pendingSessionConfig = config
        isNewRecordForRun = false
        finishNotifiedForRun = false
        if (!glInitialized) {
            physics.configure(config)
            _telemetry.value = physics.toTelemetry(bestTimeMs = bestTimeMs, isNewRecord = false)
                .copy(cameraMode = activeCameraMode)
        } else {
            // Immediately reflect the new target location on HUD/loading state without mutating GL-thread physics
            _telemetry.value = _telemetry.value.copy(
                status = RaceStatus.READY,
                location = config.location,
                gameMode = config.gameMode,
                carPreset = config.carPreset,
                totalDistanceMeters = config.location.finishDistanceMeters,
                distanceMeters = 0f,
                progressNormalized = 0f,
                speedKmh = 0,
                elapsedMs = 0L,
                isNewRecord = false,
                cameraMode = activeCameraMode,
            )
        }
    }

    override fun updateInput(input: ControlInput) {
        currentInput = input
    }

    override fun pause() {
        pendingCommand = EngineCommand.PAUSE
    }

    override fun resume() {
        pendingCommand = EngineCommand.RESUME
    }

    override fun restart() {
        pendingCommand = EngineCommand.RESTART
    }

    fun cycleCameraMode(): CameraMode {
        val values = CameraMode.entries
        val next = values[(activeCameraMode.ordinal + 1) % values.size]
        activeCameraMode = next
        _telemetry.value = _telemetry.value.copy(cameraMode = next)
        return next
    }

    fun setPlayerVehicle(preset: CarPreset, customization: CarCustomization) {
        pendingCarSwap = preset to customization
        if (!glInitialized) {
            physics.configure(
                physics.sessionConfig.copy(
                    carPreset = preset,
                    customization = customization,
                ),
            )
        }
    }

    // =========================================================================================
    // GL lifecycle
    // =========================================================================================

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = ShaderProgram()
        // A newly created EGL context must not delete buffer IDs created in a previous context.
        clearStaticMeshRefs()
        if (assetManager != null) {
            if (TrackDefinition.customPolyCenterline == null) {
                TrackDefinition.customPolyCenterline = GlbModelLoader.loadTrackCenterline(assetManager)
            }
            playerGlbCar = GlbModelLoader.loadCarModel(assetManager)
            polyTrackModel = GlbModelLoader.loadTrackModel(assetManager)
            trafficPack = GlbModelLoader.loadTrafficPack(assetManager)
        }
        trafficCarMesh = MeshBuilder.buildTrafficCarMesh()
        trafficTaillightMesh = MeshBuilder.buildTrafficTaillightMesh()
        taillightMesh = MeshBuilder.buildTaillightMesh()
        wheelMesh = MeshBuilder.buildWheelMesh()
        coinMesh = MeshBuilder.buildCoinMesh()
        softMesh = null
        hotMesh = null
        groundFxMesh = null
        softMesh = DynamicMesh(5200)
        hotMesh = DynamicMesh(12000)
        groundFxMesh = DynamicMesh(6200)

        pendingSessionConfig?.let {
            physics.configure(it)
            pendingSessionConfig = null
        }
        rebuildLocationAndCarMeshes(disposeExisting = false)
        resetEffects()

        glInitialized = true
        lastFrameNs = System.nanoTime()
        physicsAccumulatorSec = 0f
        resetCameraToCar()
    }

    private fun clearStaticMeshRefs() {
        playerGlbCar = null
        polyTrackModel = null
        trafficPack = null
        trafficCarMesh = null
        trafficTaillightMesh = null
        taillightMesh = null
        wheelMesh = null
        coinMesh = null
    }

    private fun clearLocationAndCarMeshRefs() {
        skyDomeMesh = null
        groundMesh = null
        trackChunks = arrayOfNulls(0)
        sceneryChunks = arrayOfNulls(0)
        rivalMeshes = arrayOfNulls(0)
        playerChassisMesh = null
        playerWheelMesh = null
    }

    private fun disposeLocationAndCarMeshes() {
        skyDomeMesh?.dispose(); skyDomeMesh = null
        groundMesh?.dispose(); groundMesh = null
        for (m in trackChunks) m?.dispose()
        for (m in sceneryChunks) m?.dispose()
        trackChunks = arrayOfNulls(0)
        sceneryChunks = arrayOfNulls(0)
        for (m in rivalMeshes) m?.dispose()
        rivalMeshes = arrayOfNulls(0)
        playerChassisMesh?.dispose(); playerChassisMesh = null
        playerWheelMesh?.dispose(); playerWheelMesh = null
    }

    private fun rebuildLocationAndCarMeshes(disposeExisting: Boolean = true) {
        if (disposeExisting) {
            disposeLocationAndCarMeshes()
        } else {
            clearLocationAndCarMeshRefs()
        }
        val track = physics.track
        val theme = track.location.theme3D
        atmosphere = Atmosphere.forLocation(track.location)
        GLES20.glClearColor(atmosphere.fog[0], atmosphere.fog[1], atmosphere.fog[2], 1.0f)
        skyDomeMesh = MeshBuilder.buildSkyDomeMesh(atmosphere)
        val useGlbTrack = track.location == CircuitLocation.POLY_CIRCUIT && polyTrackModel != null
        if (!useGlbTrack) {
            groundMesh = MeshBuilder.buildGroundGridMesh(theme)
            // The road is streamed in 160m chunks so only what is near the camera is drawn.
            val chunks = track.chunkCount
            trackChunks = arrayOfNulls(chunks)
            sceneryChunks = arrayOfNulls(chunks)
            for (c in 0 until chunks) {
                val from = c * TrackDefinition.CHUNK_SAMPLES
                val to = min(from + TrackDefinition.CHUNK_SAMPLES, track.samples.lastIndex)
                trackChunks[c] = MeshBuilder.buildTrackSurfaceMesh(track, from, to)
                sceneryChunks[c] = MeshBuilder.buildLocationSceneryMesh(track, from, to)
            }
        }

        val presets = CarPreset.entries
        rivalMeshes = Array(presets.size) { MeshBuilder.buildSupercarChassisMesh(presets[it]) }
        val playerPreset = physics.sessionConfig.carPreset
        val playerCustom = physics.sessionConfig.customization
        playerChassisMesh = MeshBuilder.buildSupercarChassisMesh(playerPreset, playerCustom)
        playerWheelMesh = MeshBuilder.buildWheelMesh(playerCustom.resolvedRimRgb(playerPreset))
    }

    private fun resetEffects() {
        particles.clear()
        skidMarks.clear()
        lastImpactCounter = physics.impactCounter
        lastShiftCounter = physics.shiftCounter
        wasNitroActive = false
        smokeAccumL = 0f; smokeAccumR = 0f; sparkAccum = 0f; flameAccum = 0f; windAccum = 0f
        impactShake = 0f
        fovKick = 0f
        snapRenderState()
    }

    private fun snapRenderState() {
        prevX = physics.x; prevY = physics.y; prevZ = physics.z; prevYaw = physics.yaw
        prevRoll = physics.bodyRollRad; prevPitch = physics.bodyPitchRad; prevSteerVis = physics.steerVisualAngle
        renderX = prevX; renderY = prevY; renderZ = prevZ; renderYaw = prevYaw
        renderRoll = prevRoll; renderPitch = prevPitch; renderSteerVis = prevSteerVis
    }

    private fun resetCameraToCar() {
        camYawRad = physics.yaw
        camPosX = physics.x - sin(camYawRad) * 6.5f
        camPosY = physics.y + 2.58f
        camPosZ = physics.z + cos(camYawRad) * 6.5f
        lookSmoothX = physics.x + sin(camYawRad) * 8f
        lookSmoothY = physics.y + 1.0f
        lookSmoothZ = physics.z - cos(camYawRad) * 8f
        camFov = 60f
        camInitialized = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspectRatio = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceAtLeast(0.5f)
    }

    // =========================================================================================
    // Frame
    // =========================================================================================

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val rawDt = if (lastFrameNs == 0L) 0.016f else (nowNs - lastFrameNs) / 1_000_000_000f
        lastFrameNs = nowNs
        val dt = rawDt.coerceIn(0.001f, 0.033f)
        animPhase += dt
        orbitPhase += dt * 0.65f

        pendingSessionConfig?.let { newConfig ->
            pendingSessionConfig = null
            pendingCarSwap = null
            if (newConfig.location == CircuitLocation.POLY_CIRCUIT &&
                TrackDefinition.customPolyCenterline == null &&
                assetManager != null
            ) {
                TrackDefinition.customPolyCenterline = GlbModelLoader.loadTrackCenterline(assetManager)
            }
            physics.configure(newConfig)
            rebuildLocationAndCarMeshes()
            physicsAccumulatorSec = 0f
            lastFrameNs = nowNs
            resetEffects()
            resetCameraToCar()
            finishNotifiedForRun = false
            isNewRecordForRun = false
            lastHudEmitNs = 0L
        }

        // Live Garage car swap without restarting the race!
        pendingCarSwap?.let { (newPreset, newCustom) ->
            pendingCarSwap = null
            physics.sessionConfig = physics.sessionConfig.copy(
                carPreset = newPreset,
                customization = newCustom,
            )
            playerChassisMesh?.dispose()
            playerWheelMesh?.dispose()
            playerChassisMesh = MeshBuilder.buildSupercarChassisMesh(newPreset, newCustom)
            playerWheelMesh = MeshBuilder.buildWheelMesh(newCustom.resolvedRimRgb(newPreset))
        }

        processPendingCommand()

        val prevStatus = physics.status
        val inputSnapshot = currentInput

        // Fixed 120Hz physics; rendering interpolates smoothly across 60/90/120/144Hz displays
        physicsAccumulatorSec = (physicsAccumulatorSec + dt).coerceAtMost(FIXED_STEP_SEC * 6f)
        var subSteps = 0
        while (physicsAccumulatorSec >= FIXED_STEP_SEC && subSteps < 6) {
            prevX = physics.x; prevY = physics.y; prevZ = physics.z; prevYaw = physics.yaw
            prevRoll = physics.bodyRollRad; prevPitch = physics.bodyPitchRad; prevSteerVis = physics.steerVisualAngle
            physics.step(FIXED_STEP_SEC, inputSnapshot)
            physicsAccumulatorSec -= FIXED_STEP_SEC
            subSteps++
        }
        val alpha = (physicsAccumulatorSec / FIXED_STEP_SEC).coerceIn(0f, 1f)
        renderX = prevX + (physics.x - prevX) * alpha
        renderY = prevY + (physics.y - prevY) * alpha
        renderZ = prevZ + (physics.z - prevZ) * alpha
        renderYaw = prevYaw + normalizeAngle(physics.yaw - prevYaw) * alpha
        renderRoll = prevRoll + (physics.bodyRollRad - prevRoll) * alpha
        renderPitch = prevPitch + (physics.bodyPitchRad - prevPitch) * alpha
        renderSteerVis = prevSteerVis + (physics.steerVisualAngle - prevSteerVis) * alpha

        if (prevStatus != RaceStatus.FINISHED && physics.status == RaceStatus.FINISHED && !finishNotifiedForRun) {
            finishNotifiedForRun = true
            onRaceFinished(
                physics.sessionConfig.location,
                physics.elapsedMs,
                physics.coinsCollected,
                physics.score,
            )
        }

        val latestTelemetry = physics.toTelemetry(bestTimeMs = bestTimeMs, isNewRecord = isNewRecordForRun)
            .copy(cameraMode = activeCameraMode)
        onAudioTick(latestTelemetry, abs(inputSnapshot.combinedSteer))

        // Emit HUD telemetry on meaningful events or at ~30Hz to keep Compose off every GL frame
        val prevTelemetry = _telemetry.value
        val stateChanged = prevTelemetry.status != latestTelemetry.status ||
            prevTelemetry.location != latestTelemetry.location ||
            prevTelemetry.gameMode != latestTelemetry.gameMode ||
            prevTelemetry.wallHits != latestTelemetry.wallHits ||
            prevTelemetry.carHits != latestTelemetry.carHits ||
            prevTelemetry.nearMisses != latestTelemetry.nearMisses ||
            prevTelemetry.isCrashedStop != latestTelemetry.isCrashedStop ||
            prevTelemetry.isNitroActive != latestTelemetry.isNitroActive ||
            prevTelemetry.isBraking != latestTelemetry.isBraking ||
            prevTelemetry.isNewRecord != latestTelemetry.isNewRecord ||
            prevTelemetry.isDrifting != latestTelemetry.isDrifting ||
            prevTelemetry.racePosition != latestTelemetry.racePosition ||
            prevTelemetry.coinsCollected != latestTelemetry.coinsCollected ||
            prevTelemetry.livesLeft != latestTelemetry.livesLeft ||
            prevTelemetry.cameraMode != latestTelemetry.cameraMode ||
            prevTelemetry.carPreset != latestTelemetry.carPreset ||
            prevTelemetry.showGo != latestTelemetry.showGo ||
            ceil(prevTelemetry.countdownSec).toInt() != ceil(latestTelemetry.countdownSec).toInt()
        if (stateChanged || (nowNs - lastHudEmitNs) >= HUD_EMIT_INTERVAL_NS) {
            _telemetry.value = latestTelemetry
            lastHudEmitNs = nowNs
        }

        val speed = abs(physics.forwardSpeed)
        val maxSpeed = physics.sessionConfig.carPreset.maxSpeedMetersPerSec
        val speedNorm = (speed / maxSpeed).coerceIn(0f, 1.18f)

        // ---- 3D multi-angle camera -----------------------------------------------------------
        if (physics.isNitroActive && !wasNitroActive) fovKick = 8f
        fovKick *= exp(-3.5f * dt)
        val portraitBoost = if (aspectRatio < 1f) (1f - aspectRatio) * 36f else 0f
        val modeFovOffset = when (activeCameraMode) {
            CameraMode.CHASE -> 0f
            CameraMode.CLOSE -> -4f
            CameraMode.HOOD -> 10f
            CameraMode.SHOW -> -2f
        }
        val targetFov = (58f + portraitBoost + modeFovOffset + speedNorm * 13f + (if (physics.isNitroActive) 6f else 0f) + fovKick)
            .coerceIn(52f, 100f)
        camFov += (targetFov - camFov) * expSmoothing(10f, dt)
        Matrix.perspectiveM(projMatrix, 0, camFov, aspectRatio, 0.5f, 680f)

        val carFwdX = sin(renderYaw)
        val carFwdZ = -cos(renderYaw)

        if (!camInitialized) {
            resetCameraToCar()
        } else {
            // Camera leans softly with slip angle so drifts showcase the angled 3D car body (Template B!)
            val slipLead = physics.slipAngle.coerceIn(-0.65f, 0.65f) * 0.52f
            val yawDiff = normalizeAngle(renderYaw + slipLead - camYawRad)
            camYawRad += yawDiff * expSmoothing(if (activeCameraMode == CameraMode.HOOD) 18f else 9.0f, dt)
        }

        val camFwdX = sin(camYawRad)
        val camFwdZ = -cos(camYawRad)
        val isPortrait = aspectRatio < 1f

        val targetEyeX: Float
        val targetEyeY: Float
        val targetEyeZ: Float
        val rawLookX: Float
        val rawLookY: Float
        val rawLookZ: Float

        when (activeCameraMode) {
            CameraMode.CLOSE -> {
                // Template A low, dramatic rear-3/4 supercar camera showing taillights, diffuser & wing
                val d = (if (isPortrait) 6.3f else 5.2f) + speedNorm * 0.8f
                targetEyeX = renderX - camFwdX * d
                targetEyeY = renderY + (if (isPortrait) 2.25f else 1.85f)
                targetEyeZ = renderZ - camFwdZ * d
                rawLookX = renderX + carFwdX * 8f
                rawLookY = renderY + 0.92f
                rawLookZ = renderZ + carFwdZ * 8f
            }
            CameraMode.HOOD -> {
                // Low cockpit/hood speed view above the asphalt
                targetEyeX = renderX + carFwdX * 0.55f
                targetEyeY = renderY + 1.38f
                targetEyeZ = renderZ + carFwdZ * 0.55f
                rawLookX = renderX + carFwdX * 26f
                rawLookY = renderY + 1.05f
                rawLookZ = renderZ + carFwdZ * 26f
            }
            CameraMode.SHOW -> {
                // Smooth 3D cinematic sweeping orbit showcasing the car from elevated 3/4 angles
                val sweepYaw = renderYaw + sin(orbitPhase) * 0.82f
                val sFwdX = sin(sweepYaw)
                val sFwdZ = -cos(sweepYaw)
                val d = if (isPortrait) 8.2f else 6.8f
                targetEyeX = renderX - sFwdX * d
                targetEyeY = renderY + 2.95f + cos(orbitPhase * 0.7f) * 0.35f
                targetEyeZ = renderZ - sFwdZ * d
                rawLookX = renderX + carFwdX * 1.4f
                rawLookY = renderY + 0.78f
                rawLookZ = renderZ + carFwdZ * 1.4f
            }
            CameraMode.CHASE -> {
                // Template B balanced sweeping chase view showing winding coastal highway ahead
                val camDist = (if (isPortrait) 8.0f else 6.4f) + speedNorm * 1.15f + (if (physics.isNitroActive) 0.65f else 0f)
                val camHeight = (if (isPortrait) 3.25f else 2.52f) + speedNorm * 0.18f
                targetEyeX = renderX - camFwdX * camDist
                targetEyeY = renderY + camHeight
                targetEyeZ = renderZ - camFwdZ * camDist
                rawLookX = renderX + (carFwdX + camFwdX) * 5.2f
                rawLookY = renderY + 1.02f
                rawLookZ = renderZ + (carFwdZ + camFwdZ) * 5.2f
            }
        }

        val posAlpha = if (activeCameraMode == CameraMode.HOOD) expSmoothing(36f, dt) else expSmoothing(18f, dt)
        val heightAlpha = expSmoothing(14f, dt)
        camPosX += (targetEyeX - camPosX) * posAlpha
        camPosY += (targetEyeY - camPosY) * heightAlpha
        camPosZ += (targetEyeZ - camPosZ) * posAlpha
        lookSmoothX += (rawLookX - lookSmoothX) * expSmoothing(22f, dt)
        lookSmoothY += (rawLookY - lookSmoothY) * expSmoothing(16f, dt)
        lookSmoothZ += (rawLookZ - lookSmoothZ) * expSmoothing(22f, dt)

        if (physics.impactCounter != lastImpactCounter) {
            impactShake = max(impactShake, 0.35f + physics.lastImpactStrength * 0.55f)
        }
        impactShake *= exp(-5.5f * dt)
        shakePhase += dt * 47f
        val speedShake = speedNorm * speedNorm * 0.011f
        val shakeAmp = physics.wallImpactIntensity * 0.20f + impactShake * 0.22f + speedShake +
            (if (physics.isNitroActive) 0.025f else 0f)
        val shakeX = sin(shakePhase) * shakeAmp
        val shakeY = cos(shakePhase * 1.3f) * shakeAmp

        val eyeX = camPosX + shakeX
        val eyeY = camPosY + shakeY
        val eyeZ = camPosZ

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookSmoothX, lookSmoothY, lookSmoothZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        camRightX = viewMatrix[0]; camRightY = viewMatrix[4]; camRightZ = viewMatrix[8]
        camUpX = viewMatrix[1]; camUpY = viewMatrix[5]; camUpZ = viewMatrix[9]

        // ---- effects --------------------------------------------------------------------------
        updateEffects(dt, speed, eyeX, eyeY, eyeZ)

        // ---- draw -----------------------------------------------------------------------------
        drawScene(eyeX, eyeY, eyeZ)
        drawEffects(eyeX, eyeY, eyeZ)

        wasNitroActive = physics.isNitroActive
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    // =========================================================================================
    // Effects
    // =========================================================================================

    private fun updateEffects(dt: Float, speed: Float, eyeX: Float, eyeY: Float, eyeZ: Float) {
        val sinY = sin(renderYaw)
        val cosY = cos(renderYaw)
        val fwdX = sinY
        val fwdZ = -cosY
        val carVx = fwdX * physics.forwardSpeed + cosY * physics.lateralSpeed
        val carVz = fwdZ * physics.forwardSpeed + sinY * physics.lateralSpeed
        val racing = physics.status == RaceStatus.RACING || physics.status == RaceStatus.FINISHED

        // Tyre smoke + skid marks from the rear wheels
        val slip = physics.tireSlip
        val rlx = -1.02f
        val rrx = 1.02f
        val rz = 1.38f
        val wlX = renderX + cosY * rlx - sinY * rz
        val wlZ = renderZ + sinY * rlx + cosY * rz
        val wrX = renderX + cosY * rrx - sinY * rz
        val wrZ = renderZ + sinY * rrx + cosY * rz
        if (racing && speed > 4f) {
            skidMarks.wheel(0, wlX, renderY, wlZ, slip)
            skidMarks.wheel(1, wrX, renderY, wrZ, slip)
            if (slip > 0.28f) {
                val rate = 55f * slip
                smokeAccumL += rate * dt
                smokeAccumR += rate * dt
                while (smokeAccumL >= 1f) { smokeAccumL -= 1f; particles.emitSmoke(wlX, renderY, wlZ, carVx, carVz, slip) }
                while (smokeAccumR >= 1f) { smokeAccumR -= 1f; particles.emitSmoke(wrX, renderY, wrZ, carVx, carVz, slip) }
            }
        } else {
            skidMarks.wheel(0, wlX, renderY, wlZ, 0f)
            skidMarks.wheel(1, wrX, renderY, wrZ, 0f)
        }

        // Barrier scrape sparks
        if (physics.isScraping && speed > 8f) {
            sparkAccum += 130f * dt
            while (sparkAccum >= 1f) {
                sparkAccum -= 1f
                particles.emitSpark(physics.scrapeX, renderY + 0.2f, physics.scrapeZ, -fwdX, -fwdZ, speed * 0.6f)
            }
        }
        // Collision burst
        if (physics.impactCounter != lastImpactCounter) {
            lastImpactCounter = physics.impactCounter
            val n = 16 + (physics.lastImpactStrength * 30f).toInt()
            for (k in 0 until n) {
                val ang = fxRandom.nextFloat() * 6.2831855f
                particles.emitSpark(
                    physics.lastImpactX, renderY + 0.4f, physics.lastImpactZ,
                    cos(ang), sin(ang), 6f + physics.lastImpactStrength * 16f,
                )
            }
        }

        // NOS flames
        if (physics.isNitroActive) {
            flameAccum += 160f * dt
            while (flameAccum >= 1f) {
                flameAccum -= 1f
                val ez = 2.35f
                for (sideX in EXHAUST_OFFSETS) {
                    val ex = renderX + cosY * sideX - sinY * ez
                    val ez2 = renderZ + sinY * sideX + cosY * ez
                    particles.emitFlame(ex, renderY + 0.30f, ez2, -fwdX, -fwdZ, carVx, carVz)
                }
            }
        }

        // Speed streaks rushing past the camera
        val windThreshold = 40f
        if (racing && speed > windThreshold) {
            val nitro = physics.isNitroActive
            windAccum += ((speed - windThreshold) * 1.7f * (if (nitro || physics.isDrafting) 2f else 1f)) * dt
            while (windAccum >= 1f) {
                windAccum -= 1f
                val ahead = 6f + fxRandom.nextFloat() * 38f
                val side = (2.6f + fxRandom.nextFloat() * 9f) * (if (fxRandom.nextBoolean()) 1f else -1f)
                val height = 0.25f + fxRandom.nextFloat() * 5.5f
                val px = renderX + fwdX * ahead + cosY * side
                val pz = renderZ + fwdZ * ahead + sinY * side
                particles.emitWindStreak(px, renderY + height, pz, fwdX, fwdZ, 3f + speed * 0.10f, nitro)
            }
        }

        particles.update(dt)
        windStreakDirX = if (speed > 1f) carVx / speed else fwdX
        windStreakDirZ = if (speed > 1f) carVz / speed else fwdZ
        lastShiftCounter = physics.shiftCounter
    }

    private var windStreakDirX = 0f
    private var windStreakDirZ = -1f

    private fun addFlare(
        x: Float, y: Float, z: Float, size: Float,
        r: Float, g: Float, b: Float, a: Float, eyeX: Float, eyeY: Float, eyeZ: Float,
    ) {
        val dx = x - eyeX
        val dy = y - eyeY
        val dz = z - eyeZ
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        val scaled = size * (1f + dist * 0.012f)
        hotBatch.blob(x, y, z, scaled, r, g, b, a, camRightX, camRightY, camRightZ, camUpX, camUpY, camUpZ)
    }

    private fun drawEffects(eyeX: Float, eyeY: Float, eyeZ: Float) {
        val sinY = sin(renderYaw)
        val cosY = cos(renderYaw)

        // -- build ground-hugging layer: skid marks + soft contact shadows
        groundBatch.clear()
        skidMarks.write(groundBatch)
        groundBatch.blob(
            renderX, renderY + 0.03f, renderZ, 2.6f, 0f, 0f, 0f, 0.42f,
            cosY, 0f, sinY, -sinY, 0f, cosY,
        )
        val rivals = physics.trafficManager.rivals
        for (i in rivals.indices) {
            val c = rivals[i]
            if (abs(c.distance - physics.currentDistance) < 90f) {
                val cy = sin(c.yawRad)
                val cc = cos(c.yawRad)
                groundBatch.blob(c.x, c.y + 0.03f, c.z, 2.4f, 0f, 0f, 0f, 0.38f, cc, 0f, cy, -cy, 0f, cc)
            }
        }
        groundFxMesh?.upload(groundBatch)

        // -- hot (additive) layer: sparks, flames, streaks, light flares
        hotBatch.clear()
        particles.writeHot(
            hotBatch,
            camRightX, camRightY, camRightZ, camUpX, camUpY, camUpZ,
            eyeX, eyeY, eyeZ, windStreakDirX, windStreakDirZ,
        )
        val glow = atmosphere.glowStrength
        // Player tail lights
        val brake = if (physics.isBraking) 1f else 0f
        val tailSize = 0.42f + brake * 0.35f
        val tailA = 0.45f + brake * 0.4f
        for (sx in PLAYER_TAIL_OFFSETS) {
            val tx = renderX + cosY * sx - sinY * 2.28f
            val tz = renderZ + sinY * sx + cosY * 2.28f
            addFlare(tx, renderY + 0.58f, tz, tailSize, 1f, 0.12f, 0.16f, tailA, eyeX, eyeY, eyeZ)
        }
        if (physics.isNitroActive) {
            val gx = renderX - sinY * 2.6f
            val gz = renderZ + cosY * 2.6f
            addFlare(gx, renderY + 0.3f, gz, 1.5f, 0.3f, 0.6f, 1f, 0.55f, eyeX, eyeY, eyeZ)
        }
        // Dual tall vertical hood exhaust flames on Wildking / DUAL_STACKS builds (Template 3!)
        if (physics.sessionConfig.customization.resolvedExhaust(physics.sessionConfig.carPreset) == ExhaustStyle.DUAL_STACKS) {
            val sz = -1.04f
            val pulse = 0.5f + 0.5f * sin(animPhase * 15f)
            val throttleGlow = 0.55f + physics.throttleAmount * 0.45f
            for (sideX in STACK_OFFSETS) {
                val sx = renderX + cosY * sideX - sinY * sz
                val sza = renderZ + sinY * sideX + cosY * sz
                addFlare(sx, renderY + 1.85f + pulse * 0.14f, sza, 0.42f * throttleGlow, 1.0f, 0.68f, 0.16f, 0.85f, eyeX, eyeY, eyeZ)
                addFlare(sx, renderY + 2.25f + pulse * 0.22f, sza, 0.30f * throttleGlow, 1.0f, 0.38f, 0.08f, 0.62f, eyeX, eyeY, eyeZ)
            }
        }
        // Highway coin subtle golden halo flares
        val coins = physics.coins
        for (i in coins.indices) {
            val c = coins[i]
            if (!c.collected && c.distance - physics.currentDistance in -4f..145f) {
                val bob = sin(animPhase * 4f + i * 0.7f) * 0.14f
                addFlare(c.x, c.y + bob, c.z, 0.92f, 1.0f, 0.82f, 0.20f, 0.34f, eyeX, eyeY, eyeZ)
            }
        }
        // Rival + traffic tail lights
        val playerDist = physics.currentDistance
        val traffic = physics.trafficManager.cars
        for (i in traffic.indices) flareForCar(traffic[i], playerDist, eyeX, eyeY, eyeZ)
        for (i in rivals.indices) flareForCar(rivals[i], playerDist, eyeX, eyeY, eyeZ)
        // Street lamps / neon posts along the road ahead
        addLampFlares(glow, eyeX, eyeY, eyeZ)
        hotMesh?.upload(hotBatch)

        // -- soft (alpha) layer: smoke
        softBatch.clear()
        particles.writeSoft(softBatch, camRightX, camRightY, camRightZ, camUpX, camUpY, camUpZ)
        softMesh?.upload(softBatch)

        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glUniform1f(shader.uHeadStrengthLoc, 0f)

        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        groundFxMesh?.let { drawDynamic(it) }
        softMesh?.let { drawDynamic(it) }

        // Zero fog color during additive blending so distant flares fade to 0 instead of adding fog haze
        GLES20.glUniform3f(shader.uFogColorLoc, 0f, 0f, 0f)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        hotMesh?.let { drawDynamic(it) }

        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private fun flareForCar(car: TrafficCar, playerDist: Float, eyeX: Float, eyeY: Float, eyeZ: Float) {
        val delta = car.distance - playerDist
        if (delta < -20f || delta > 260f) return
        val sy = sin(car.yawRad)
        val cy = cos(car.yawRad)
        val hazard = car.crashed && ((animPhase * 6f).toInt() % 2 == 0)
        val braking = car.brakeLightOn || car.crashed
        val a = if (braking) 0.75f else 0.4f
        val r = if (hazard) 1f else 1f
        val g = if (hazard) 0.7f else 0.12f
        val b = if (hazard) 0.1f else 0.16f
        val size = if (braking) 0.55f else 0.38f
        for (sx in TRAFFIC_TAIL_OFFSETS) {
            val tx = car.x + cy * sx - sy * 2.05f
            val tz = car.z + sy * sx + cy * 2.05f
            addFlare(tx, car.y + 0.58f, tz, size, r, g, b, a, eyeX, eyeY, eyeZ)
        }
    }

    private fun addLampFlares(glow: Float, eyeX: Float, eyeY: Float, eyeZ: Float) {
        val track = physics.track
        val samples = track.samples
        val pIdx = physics.trackSampleIndex
        val first = ((pIdx - 10) / 16) * 16
        val last = (pIdx + 190).coerceAtMost(samples.lastIndex)
        val theme = track.location.theme3D
        var i = first.coerceAtLeast(16)
        while (i <= last) {
            val s = samples[i]
            val hw = s.roadHalfWidth
            val lx = s.x - s.rightX * (hw + 0.85f) + s.rightX * 0.9f
            val lz = s.z - s.rightZ * (hw + 0.85f) + s.rightZ * 0.9f
            val rx = s.x + s.rightX * (hw + 0.85f) - s.rightX * 0.9f
            val rz = s.z + s.rightZ * (hw + 0.85f) - s.rightZ * 0.9f
            val a = (0.34f * glow).coerceAtMost(0.75f)
            addFlare(lx, s.y + 6.6f, lz, 0.9f, 1f, 0.92f, 0.7f, a, eyeX, eyeY, eyeZ)
            addFlare(rx, s.y + 6.6f, rz, 0.9f, 1f, 0.92f, 0.7f, a, eyeX, eyeY, eyeZ)
            // neon accent at ground level every other lamp
            if ((i / 16) % 2 == 0) {
                val nl = theme.leftNeonColor
                val nr = theme.rightNeonColor
                addFlare(s.x - s.rightX * (hw + 0.15f), s.y + 1.0f, s.z - s.rightZ * (hw + 0.15f), 0.8f, nl[0], nl[1], nl[2], 0.38f * glow.coerceAtMost(1.5f), eyeX, eyeY, eyeZ)
                addFlare(s.x + s.rightX * (hw + 0.15f), s.y + 1.0f, s.z + s.rightZ * (hw + 0.15f), 0.8f, nr[0], nr[1], nr[2], 0.38f * glow.coerceAtMost(1.5f), eyeX, eyeY, eyeZ)
            }
            i += 16
        }
    }

    private fun drawDynamic(mesh: DynamicMesh) {
        setObjectUniforms(identityMatrix, emissive = 1.0f, specularStrength = 0f, 1f, 1f, 1f, 1f)
        mesh.draw(shader)
    }

    // =========================================================================================
    // Scene
    // =========================================================================================

    private fun drawScene(eyeX: Float, eyeY: Float, eyeZ: Float) {
        val atm = atmosphere
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        shader.use()
        GLES20.glUniform3f(shader.uCameraPosLoc, eyeX, eyeY, eyeZ)
        GLES20.glUniform3f(shader.uFogColorLoc, atm.fog[0], atm.fog[1], atm.fog[2])
        GLES20.glUniform2f(shader.uFogNearFarLoc, atm.fogNear, atm.fogFar)
        GLES20.glUniform3f(shader.uSunColorLoc, atm.sunColor[0], atm.sunColor[1], atm.sunColor[2])
        GLES20.glUniform3f(shader.uSkyColorLoc, atm.skyHorizon[0], atm.skyHorizon[1], atm.skyHorizon[2])
        GLES20.glUniform3f(shader.uSunDirLoc, atm.sunDir[0], atm.sunDir[1], atm.sunDir[2])
        GLES20.glUniform3f(shader.uAmbientSkyLoc, atm.ambientSky[0], atm.ambientSky[1], atm.ambientSky[2])
        GLES20.glUniform3f(shader.uAmbientGroundLoc, atm.ambientGround[0], atm.ambientGround[1], atm.ambientGround[2])
        GLES20.glUniform1f(shader.uGlowLoc, atm.glowStrength)
        GLES20.glUniform1f(shader.uExposureLoc, atm.exposure)

        val sinY = sin(renderYaw)
        val cosY = cos(renderYaw)
        GLES20.glUniform3f(shader.uHeadPosLoc, renderX - sinY * 1.5f, renderY + 0.75f, renderZ + cosY * 1.5f)
        val hdx = sinY
        val hdz = -cosY
        val hl = sqrt(hdx * hdx + 0.0049f + hdz * hdz)
        GLES20.glUniform3f(shader.uHeadDirLoc, hdx / hl, -0.07f / hl, hdz / hl)
        GLES20.glUniform1f(shader.uHeadStrengthLoc, atm.headlightStrength)

        // Sky dome centred around the camera
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, eyeX, -5f, eyeZ)
        skyDomeMesh?.let { drawMesh(it, modelMatrix, emissive = 0.95f, specularStrength = 0f) }
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_CULL_FACE)

        val glbTrack = if (physics.track.location == CircuitLocation.POLY_CIRCUIT) polyTrackModel else null
        if (glbTrack != null) {
            // Render the uploaded poly_race_track.glb circuit & full island environment
            glbTrack.draw(shader, vpMatrix, identityMatrix)
        } else {
            // Ground follows the camera, snapped to the grid spacing so the lines never swim
            val gs = MeshBuilder.GROUND_GRID_SPACING
            val gx = Math.floor((eyeX / gs).toDouble()).toFloat() * gs
            val gz = Math.floor((eyeZ / gs).toDouble()).toFloat() * gs
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, gx, 0f, gz)
            groundMesh?.let { drawMesh(it, modelMatrix, emissive = 0.04f, specularStrength = 0.10f) }

            // Road + scenery chunks near the player
            val pIdx = physics.trackSampleIndex
            val chunkSize = TrackDefinition.CHUNK_SAMPLES
            for (c in trackChunks.indices) {
                val start = c * chunkSize
                val end = start + chunkSize
                if (end < pIdx - 40 || start > pIdx + 270) continue
                trackChunks[c]?.let { drawMesh(it, identityMatrix, emissive = 0.03f, specularStrength = 0.25f) }
                sceneryChunks[c]?.let { drawMesh(it, identityMatrix, emissive = 0.06f, specularStrength = 0.40f) }
            }
        }

        // Ambient traffic (culled to the visible highway window)
        val playerDist = physics.currentDistance
        val roadCars = physics.trafficManager.cars
        for (i in roadCars.indices) {
            val car = roadCars[i]
            val deltaDist = car.distance - playerDist
            if (deltaDist in -35f..280f) drawTrafficCar(car)
        }
        // Rival racers
        val rivals = physics.trafficManager.rivals
        for (i in rivals.indices) {
            val car = rivals[i]
            val deltaDist = car.distance - playerDist
            if (deltaDist in -45f..300f) drawRivalCar(car)
        }

        // Collectible spinning gold coins on the highway (Template 1)
        val cMesh = coinMesh
        if (cMesh != null) {
            val spinDeg = (animPhase * 135f) % 360f
            val coins = physics.coins
            for (i in coins.indices) {
                val c = coins[i]
                val delta = c.distance - playerDist
                if (!c.collected && delta in -12f..185f) {
                    val bob = sin(animPhase * 4f + i * 0.7f) * 0.14f
                    Matrix.setIdentityM(modelMatrix, 0)
                    Matrix.translateM(modelMatrix, 0, c.x, c.y + bob, c.z)
                    Matrix.rotateM(modelMatrix, 0, spinDeg + i * 25f, 0f, 1f, 0f)
                    drawMesh(cMesh, modelMatrix, emissive = 0.85f, specularStrength = 1.3f)
                }
            }
        }

        drawPlayerCar()
    }

    private fun drawPlayerCar() {
        // Hide player body only in HOOD camera mode so the view stays clean above the road
        if (activeCameraMode == CameraMode.HOOD) return
        val yawDeg = -Math.toDegrees(renderYaw.toDouble()).toFloat()
        val rollDeg = -Math.toDegrees(renderRoll.toDouble()).toFloat()
        val pitchDeg = -Math.toDegrees(renderPitch.toDouble()).toFloat()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, renderX, renderY, renderZ)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)

        val wheelSteerDeg = -Math.toDegrees(renderSteerVis.toDouble()).toFloat()
        val wheelSpinDeg = -Math.toDegrees(physics.wheelSpinRad.toDouble()).toFloat()

        val glbCar = playerGlbCar
        if (glbCar != null) {
            val preset = physics.sessionConfig.carPreset
            val custom = physics.sessionConfig.customization
            val paintRgb = custom.resolvedPaintRgb(preset)
            val rimRgb = custom.resolvedRimRgb(preset)
            glbCar.drawBodyAndLights(
                shader = shader,
                vpMatrix = vpMatrix,
                carModelMatrix = modelMatrix,
                paintRgb = paintRgb,
                brakeActive = physics.isBraking,
            )
            glbCar.drawWheels(
                shader = shader,
                vpMatrix = vpMatrix,
                carX = renderX,
                carY = renderY,
                carZ = renderZ,
                carYawDeg = yawDeg,
                frontSteerDeg = wheelSteerDeg,
                wheelSpinDeg = wheelSpinDeg,
                rimRgb = rimRgb,
            )
            return
        }

        val bodyMesh = playerChassisMesh ?: rivalMeshes.getOrNull(physics.sessionConfig.carPreset.ordinal)
        bodyMesh?.let { drawMesh(it, modelMatrix, emissive = 0.05f, specularStrength = 1.35f) }

        val brakeBoost = if (physics.isBraking) 1.65f else 0.78f
        val brakeEmissive = if (physics.isBraking) 1.0f else 0.55f
        taillightMesh?.let {
            drawMesh(
                it, modelMatrix,
                emissive = brakeEmissive,
                specularStrength = 0.6f,
                tintR = brakeBoost,
                tintG = if (physics.isBraking) 0.30f else 0.72f,
                tintB = if (physics.isBraking) 0.30f else 0.72f,
            )
        }

        val pWheel = playerWheelMesh ?: wheelMesh
        drawWheel(renderX, renderY, renderZ, -1.04f, 0.36f, -1.32f, yawDeg, wheelSteerDeg, wheelSpinDeg, pWheel)
        drawWheel(renderX, renderY, renderZ, 1.04f, 0.36f, -1.32f, yawDeg, wheelSteerDeg, wheelSpinDeg, pWheel)
        drawWheel(renderX, renderY, renderZ, -1.06f, 0.36f, 1.32f, yawDeg, 0f, wheelSpinDeg, pWheel)
        drawWheel(renderX, renderY, renderZ, 1.06f, 0.36f, 1.32f, yawDeg, 0f, wheelSpinDeg, pWheel)
    }

    private fun drawRivalCar(car: TrafficCar) {
        val yawDeg = -Math.toDegrees(car.yawRad.toDouble()).toFloat()
        val spinDeg = -Math.toDegrees(car.wheelSpinRad.toDouble()).toFloat()
        val braking = car.brakeLightOn || car.crashed
        val hazardBlink = car.crashed && ((animPhase * 6f).toInt() % 2 == 0)

        val pack = trafficPack
        if (pack != null) {
            // Sporty distinct lineup from the 10-car pack:
            // sport(7), coupe(1), hatchback(2), sedan(6), wagon(9), suv(8), compact(0), offroad(4), minivan(3), pickup(5)
            val slot = ((car.presetIndex % 10) + 10) % 10
            val variantIdx = when (slot) {
                0 -> 7
                1 -> 1
                2 -> 2
                3 -> 6
                4 -> 9
                5 -> 8
                6 -> 0
                7 -> 4
                8 -> 3
                else -> 5
            }
            pack.drawCarVariant(
                shader = shader,
                vpMatrix = vpMatrix,
                variantIndex = variantIdx,
                carX = car.x,
                carY = car.y,
                carZ = car.z,
                yawDeg = yawDeg,
                wheelSpinDeg = spinDeg,
                braking = braking,
                hazardBlink = hazardBlink,
            )
            return
        }

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, car.x, car.y, car.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        val body = rivalMeshes.getOrNull(car.presetIndex)
        body?.let { drawMesh(it, modelMatrix, emissive = 0.04f, specularStrength = 1.1f) }
        taillightMesh?.let {
            drawMesh(
                it, modelMatrix,
                emissive = if (braking) 1.0f else 0.45f,
                specularStrength = 0.5f,
                tintR = if (braking) 1.55f else 0.72f,
                tintG = if (braking) 0.35f else 0.75f,
                tintB = if (braking) 0.35f else 0.75f,
            )
        }
        drawWheel(car.x, car.y, car.z, -1.00f, 0.36f, -1.36f, yawDeg, 0f, spinDeg)
        drawWheel(car.x, car.y, car.z, 1.00f, 0.36f, -1.36f, yawDeg, 0f, spinDeg)
        drawWheel(car.x, car.y, car.z, -1.02f, 0.36f, 1.38f, yawDeg, 0f, spinDeg)
        drawWheel(car.x, car.y, car.z, 1.02f, 0.36f, 1.38f, yawDeg, 0f, spinDeg)
    }

    private fun drawTrafficCar(car: TrafficCar) {
        val yawDeg = -Math.toDegrees(car.yawRad.toDouble()).toFloat()
        val spinDeg = -Math.toDegrees(car.wheelSpinRad.toDouble()).toFloat()
        val hazardBlink = car.crashed && ((animPhase * 6f).toInt() % 2 == 0)

        val pack = trafficPack
        if (pack != null) {
            pack.drawCar(
                shader = shader,
                vpMatrix = vpMatrix,
                carId = car.id,
                carX = car.x,
                carY = car.y,
                carZ = car.z,
                yawDeg = yawDeg,
                wheelSpinDeg = spinDeg,
                braking = car.brakeLightOn || car.crashed,
                hazardBlink = hazardBlink,
            )
            return
        }

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, car.x, car.y, car.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        trafficCarMesh?.let {
            drawMesh(
                it, modelMatrix,
                emissive = 0.04f,
                specularStrength = 0.85f,
                tintR = car.colorRgb[0], tintG = car.colorRgb[1], tintB = car.colorRgb[2],
            )
        }

        trafficTaillightMesh?.let {
            drawMesh(
                it, modelMatrix,
                emissive = if (hazardBlink) 1.0f else 0.72f,
                specularStrength = 0.3f,
                tintR = 1.2f,
                tintG = if (hazardBlink) 1.6f else 0.8f,
                tintB = if (hazardBlink) 0.2f else 0.8f,
            )
        }

        drawWheel(car.x, car.y, car.z, -0.88f, 0.34f, -1.26f, yawDeg, 0f, spinDeg)
        drawWheel(car.x, car.y, car.z, 0.88f, 0.34f, -1.26f, yawDeg, 0f, spinDeg)
        drawWheel(car.x, car.y, car.z, -0.88f, 0.34f, 1.26f, yawDeg, 0f, spinDeg)
        drawWheel(car.x, car.y, car.z, 0.88f, 0.34f, 1.26f, yawDeg, 0f, spinDeg)
    }

    private fun drawWheel(
        carX: Float, carY: Float, carZ: Float,
        localX: Float, localY: Float, localZ: Float,
        carYawDeg: Float, steerDeg: Float, spinDeg: Float,
        overrideMesh: Mesh? = null,
    ) {
        val wheel = overrideMesh ?: wheelMesh ?: return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, carX, carY, carZ)
        Matrix.rotateM(modelMatrix, 0, carYawDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, localX, localY, localZ)
        if (steerDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, steerDeg, 0f, 1f, 0f)
        }
        Matrix.rotateM(modelMatrix, 0, spinDeg, 1f, 0f, 0f)
        drawMesh(wheel, modelMatrix, emissive = 0.05f, specularStrength = 0.72f)
    }

    private fun setObjectUniforms(
        model: FloatArray,
        emissive: Float,
        specularStrength: Float,
        tintR: Float, tintG: Float, tintB: Float, tintA: Float,
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, model, 0)
        GLES20.glUniform4f(shader.uColorTintLoc, tintR, tintG, tintB, tintA)
        GLES20.glUniform1f(shader.uEmissiveLoc, emissive)
        GLES20.glUniform1f(shader.uSpecularStrengthLoc, specularStrength)
    }

    private fun drawMesh(
        mesh: Mesh,
        model: FloatArray,
        emissive: Float,
        specularStrength: Float,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f,
        tintA: Float = 1f,
    ) {
        setObjectUniforms(model, emissive, specularStrength, tintR, tintG, tintB, tintA)
        mesh.draw(shader)
    }

    private fun processPendingCommand() {
        val cmd = pendingCommand ?: return
        pendingCommand = null
        when (cmd) {
            EngineCommand.PAUSE -> physics.pause()
            EngineCommand.RESUME -> physics.resume()
            EngineCommand.RESTART -> {
                physics.reset(newSeed = System.nanoTime())
                rebuildLocationAndCarMeshes()
                physicsAccumulatorSec = 0f
                resetEffects()
                resetCameraToCar()
                finishNotifiedForRun = false
                isNewRecordForRun = false
                lastHudEmitNs = 0L
            }
        }
    }

    private fun expSmoothing(rate: Float, dt: Float): Float {
        return (1f - exp((-rate * dt).toDouble()).toFloat()).coerceIn(0f, 1f)
    }

    private fun normalizeAngle(rad: Float): Float {
        var a = rad
        while (a > Math.PI) a -= (2.0 * Math.PI).toFloat()
        while (a < -Math.PI) a += (2.0 * Math.PI).toFloat()
        return a
    }

    companion object {
        private const val FIXED_STEP_SEC = 1f / 120f
        private const val HUD_EMIT_INTERVAL_NS = 33_333_333L
        private val EXHAUST_OFFSETS = floatArrayOf(-0.46f, 0.46f)
        private val STACK_OFFSETS = floatArrayOf(-0.48f, 0.48f)
        private val PLAYER_TAIL_OFFSETS = floatArrayOf(-0.55f, 0.55f)
        private val TRAFFIC_TAIL_OFFSETS = floatArrayOf(-0.62f, 0.62f)
    }
}
