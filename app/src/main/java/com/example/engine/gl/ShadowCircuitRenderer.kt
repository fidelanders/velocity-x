package com.example.engine.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class ShadowCircuitRenderer(
    private val onRaceFinished: (location: CircuitLocation, elapsedMs: Long) -> Unit,
    private val onAudioTick: (telemetry: RaceTelemetry, steerMagnitude: Float) -> Unit = { _, _ -> },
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
    private var bestTimeMs: Long? = null

    @Volatile
    private var isNewRecordForRun: Boolean = false

    private var finishNotifiedForRun: Boolean = false
    private var glInitialized: Boolean = false

    private lateinit var shader: ShaderProgram
    private var atmosphere: Atmosphere = Atmosphere.forLocation(CircuitLocation.LAGOS_COASTAL)

    // Static scene
    private var skyDomeMesh: Mesh? = null
    private var groundMesh: Mesh? = null
    private var trackChunks: Array<Mesh?> = arrayOfNulls(0)
    private var sceneryChunks: Array<Mesh?> = arrayOfNulls(0)
    private var carChassisMesh: Mesh? = null
    private var rivalMeshes: Array<Mesh?> = arrayOfNulls(0)
    private var taillightMesh: Mesh? = null
    private var trafficCarMesh: Mesh? = null
    private var trafficTaillightMesh: Mesh? = null
    private var wheelMesh: Mesh? = null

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

    // Interpolated render state (physics runs at a fixed rate, rendering at the display rate)
    private var prevX = 0f
    private var prevY = 0f
    private var prevZ = 0f
    private var prevYaw = 0f
    private var renderX = 0f
    private var renderY = 0f
    private var renderZ = 0f
    private var renderYaw = 0f

    // Camera
    private var camYawRad: Float = 0f
    private var camPosX: Float = 0f
    private var camPosY: Float = 0f
    private var camPosZ: Float = 0f
    private var camFov: Float = 60f
    private var fovKick: Float = 0f
    private var camInitialized: Boolean = false
    private var shakePhase: Float = 0f
    private var impactShake: Float = 0f
    private var animPhase: Float = 0f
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

    override fun configureSession(config: RaceSessionConfig) {
        pendingSessionConfig = config
        isNewRecordForRun = false
        finishNotifiedForRun = false
        if (!glInitialized) {
            physics.configure(config)
            _telemetry.value = physics.toTelemetry(bestTimeMs = bestTimeMs, isNewRecord = false)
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

    // =========================================================================================
    // GL lifecycle
    // =========================================================================================

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = ShaderProgram()
        disposeStaticMeshes()
        trafficCarMesh = MeshBuilder.buildTrafficCarMesh()
        trafficTaillightMesh = MeshBuilder.buildTrafficTaillightMesh()
        taillightMesh = MeshBuilder.buildTaillightMesh()
        wheelMesh = MeshBuilder.buildWheelMesh()
        softMesh?.dispose()
        hotMesh?.dispose()
        groundFxMesh?.dispose()
        softMesh = DynamicMesh(5200)
        hotMesh = DynamicMesh(12000)
        groundFxMesh = DynamicMesh(6200)

        pendingSessionConfig?.let {
            physics.configure(it)
            pendingSessionConfig = null
        }
        rebuildLocationAndCarMeshes()
        resetEffects()

        glInitialized = true
        lastFrameNs = System.nanoTime()
        physicsAccumulatorSec = 0f
        resetCameraToCar()
    }

    private fun disposeStaticMeshes() {
        trafficCarMesh?.dispose(); trafficCarMesh = null
        trafficTaillightMesh?.dispose(); trafficTaillightMesh = null
        taillightMesh?.dispose(); taillightMesh = null
        wheelMesh?.dispose(); wheelMesh = null
    }

    private fun disposeLocationAndCarMeshes() {
        skyDomeMesh?.dispose(); skyDomeMesh = null
        groundMesh?.dispose(); groundMesh = null
        for (m in trackChunks) m?.dispose()
        for (m in sceneryChunks) m?.dispose()
        trackChunks = arrayOfNulls(0)
        sceneryChunks = arrayOfNulls(0)
        carChassisMesh?.dispose(); carChassisMesh = null
        for (m in rivalMeshes) m?.dispose()
        rivalMeshes = arrayOfNulls(0)
    }

    private fun rebuildLocationAndCarMeshes() {
        disposeLocationAndCarMeshes()
        val track = physics.track
        val theme = track.location.theme3D
        atmosphere = Atmosphere.forLocation(track.location)
        GLES20.glClearColor(atmosphere.fog[0], atmosphere.fog[1], atmosphere.fog[2], 1.0f)
        skyDomeMesh = MeshBuilder.buildSkyDomeMesh(atmosphere)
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

        carChassisMesh = MeshBuilder.buildSupercarChassisMesh(physics.sessionConfig.carPreset)
        val presets = CarPreset.entries
        rivalMeshes = Array(presets.size) { MeshBuilder.buildSupercarChassisMesh(presets[it]) }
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
        renderX = prevX; renderY = prevY; renderZ = prevZ; renderYaw = prevYaw
    }

    private fun resetCameraToCar() {
        camYawRad = physics.yaw
        camPosX = physics.x - sin(camYawRad) * 6.5f
        camPosY = physics.y + 2.58f
        camPosZ = physics.z + cos(camYawRad) * 6.5f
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
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        animPhase += dt

        pendingSessionConfig?.let { newConfig ->
            pendingSessionConfig = null
            physics.configure(newConfig)
            rebuildLocationAndCarMeshes()
            physicsAccumulatorSec = 0f
            resetEffects()
            resetCameraToCar()
            finishNotifiedForRun = false
            isNewRecordForRun = false
            lastHudEmitNs = 0L
        }

        processPendingCommand()

        val prevStatus = physics.status
        val inputSnapshot = currentInput

        // Fixed 120Hz physics; rendering interpolates between the last two states so motion stays
        // perfectly smooth on 60/90/120/144Hz displays alike.
        physicsAccumulatorSec = (physicsAccumulatorSec + dt).coerceAtMost(FIXED_STEP_SEC * 6f)
        var subSteps = 0
        while (physicsAccumulatorSec >= FIXED_STEP_SEC && subSteps < 6) {
            prevX = physics.x; prevY = physics.y; prevZ = physics.z; prevYaw = physics.yaw
            physics.step(FIXED_STEP_SEC, inputSnapshot)
            physicsAccumulatorSec -= FIXED_STEP_SEC
            subSteps++
        }
        val alpha = (physicsAccumulatorSec / FIXED_STEP_SEC).coerceIn(0f, 1f)
        renderX = prevX + (physics.x - prevX) * alpha
        renderY = prevY + (physics.y - prevY) * alpha
        renderZ = prevZ + (physics.z - prevZ) * alpha
        renderYaw = prevYaw + normalizeAngle(physics.yaw - prevYaw) * alpha

        if (prevStatus != RaceStatus.FINISHED && physics.status == RaceStatus.FINISHED && !finishNotifiedForRun) {
            finishNotifiedForRun = true
            onRaceFinished(physics.sessionConfig.location, physics.elapsedMs)
        }

        val latestTelemetry = physics.toTelemetry(bestTimeMs = bestTimeMs, isNewRecord = isNewRecordForRun)
        onAudioTick(latestTelemetry, abs(inputSnapshot.combinedSteer))

        // Emit HUD telemetry on meaningful events or at ~30Hz to keep Compose off every GL frame
        val prevTelemetry = _telemetry.value
        val stateChanged = prevTelemetry.status != latestTelemetry.status ||
            prevTelemetry.wallHits != latestTelemetry.wallHits ||
            prevTelemetry.carHits != latestTelemetry.carHits ||
            prevTelemetry.nearMisses != latestTelemetry.nearMisses ||
            prevTelemetry.isCrashedStop != latestTelemetry.isCrashedStop ||
            prevTelemetry.isNitroActive != latestTelemetry.isNitroActive ||
            prevTelemetry.isBraking != latestTelemetry.isBraking ||
            prevTelemetry.isNewRecord != latestTelemetry.isNewRecord ||
            prevTelemetry.isDrifting != latestTelemetry.isDrifting ||
            prevTelemetry.racePosition != latestTelemetry.racePosition ||
            prevTelemetry.showGo != latestTelemetry.showGo ||
            prevTelemetry.countdownSec.toInt() != latestTelemetry.countdownSec.toInt()
        if (stateChanged || (nowNs - lastHudEmitNs) >= HUD_EMIT_INTERVAL_NS) {
            _telemetry.value = latestTelemetry
            lastHudEmitNs = nowNs
        }

        val speed = abs(physics.forwardSpeed)
        val maxSpeed = physics.sessionConfig.carPreset.maxSpeedMetersPerSec
        val speedNorm = (speed / maxSpeed).coerceIn(0f, 1.18f)

        // ---- camera ---------------------------------------------------------------------------
        if (physics.isNitroActive && !wasNitroActive) fovKick = 8f
        fovKick *= exp(-3.5f * dt)
        val targetFov = 60f + speedNorm * 14f + (if (physics.isNitroActive) 7f else 0f) + fovKick
        camFov += (targetFov - camFov) * expSmoothing(10f, dt)
        Matrix.perspectiveM(projMatrix, 0, camFov, aspectRatio, 0.6f, 650f)

        if (!camInitialized) {
            resetCameraToCar()
        } else {
            // The camera leans toward the direction of travel so drifts show the car sliding sideways.
            val slipLead = physics.slipAngle.coerceIn(-0.7f, 0.7f) * 0.55f
            val yawDiff = normalizeAngle(renderYaw + slipLead - camYawRad)
            camYawRad += yawDiff * expSmoothing(8.5f, dt)
        }

        val camFwdX = sin(camYawRad)
        val camFwdZ = -cos(camYawRad)
        val camDist = 6.5f + speedNorm * 1.2f + (if (physics.isNitroActive) 0.7f else 0f)
        val camHeight = 2.58f + speedNorm * 0.20f

        val targetEyeX = renderX - camFwdX * camDist
        val targetEyeY = renderY + camHeight
        val targetEyeZ = renderZ - camFwdZ * camDist

        val posAlpha = expSmoothing(22f, dt)
        val heightAlpha = expSmoothing(14f, dt)
        camPosX += (targetEyeX - camPosX) * posAlpha
        camPosY += (targetEyeY - camPosY) * heightAlpha
        camPosZ += (targetEyeZ - camPosZ) * posAlpha

        if (physics.impactCounter != lastImpactCounter) {
            impactShake = max(impactShake, 0.35f + physics.lastImpactStrength * 0.55f)
        }
        impactShake *= exp(-5.5f * dt)
        shakePhase += dt * 47f
        val speedShake = speedNorm * speedNorm * 0.014f
        val shakeAmp = physics.wallImpactIntensity * 0.22f + impactShake * 0.25f + speedShake +
            (if (physics.isNitroActive) 0.03f else 0f)
        val shakeX = sin(shakePhase) * shakeAmp
        val shakeY = cos(shakePhase * 1.3f) * shakeAmp

        val eyeX = camPosX + shakeX
        val eyeY = camPosY + shakeY
        val eyeZ = camPosZ

        val carFwdX = sin(renderYaw)
        val carFwdZ = -cos(renderYaw)
        val lookX = renderX + (carFwdX + camFwdX) * 4.5f
        val lookY = renderY + 1.05f
        val lookZ = renderZ + (carFwdZ + camFwdZ) * 4.5f

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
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
                for (sideX in floatArrayOf(-0.46f, 0.46f)) {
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
        for (sx in floatArrayOf(-0.55f, 0.55f)) {
            val tx = renderX + cosY * sx - sinY * 2.28f
            val tz = renderZ + sinY * sx + cosY * 2.28f
            addFlare(tx, renderY + 0.58f, tz, tailSize, 1f, 0.12f, 0.16f, tailA, eyeX, eyeY, eyeZ)
        }
        if (physics.isNitroActive) {
            val gx = renderX - sinY * 2.6f
            val gz = renderZ + cosY * 2.6f
            addFlare(gx, renderY + 0.3f, gz, 1.5f, 0.3f, 0.6f, 1f, 0.55f, eyeX, eyeY, eyeZ)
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
        for (sx in floatArrayOf(-0.62f, 0.62f)) {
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

        drawPlayerCar()
    }

    private fun drawPlayerCar() {
        val yawDeg = -Math.toDegrees(renderYaw.toDouble()).toFloat()
        val rollDeg = -Math.toDegrees(physics.bodyRollRad.toDouble()).toFloat()
        val pitchDeg = -Math.toDegrees(physics.bodyPitchRad.toDouble()).toFloat()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, renderX, renderY, renderZ)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)

        carChassisMesh?.let { drawMesh(it, modelMatrix, emissive = 0.04f, specularStrength = 1.15f) }

        val brakeBoost = if (physics.isBraking) 1.55f else 0.72f
        val brakeEmissive = if (physics.isBraking) 1.0f else 0.45f
        taillightMesh?.let {
            drawMesh(
                it, modelMatrix,
                emissive = brakeEmissive,
                specularStrength = 0.5f,
                tintR = brakeBoost,
                tintG = if (physics.isBraking) 0.35f else 0.75f,
                tintB = if (physics.isBraking) 0.35f else 0.75f,
            )
        }

        val wheelSteerDeg = -Math.toDegrees(physics.steerVisualAngle.toDouble()).toFloat()
        val wheelSpinDeg = -Math.toDegrees(physics.wheelSpinRad.toDouble()).toFloat()
        drawWheel(renderX, renderY, renderZ, -1.00f, 0.36f, -1.36f, yawDeg, wheelSteerDeg, wheelSpinDeg)
        drawWheel(renderX, renderY, renderZ, 1.00f, 0.36f, -1.36f, yawDeg, wheelSteerDeg, wheelSpinDeg)
        drawWheel(renderX, renderY, renderZ, -1.02f, 0.36f, 1.38f, yawDeg, 0f, wheelSpinDeg)
        drawWheel(renderX, renderY, renderZ, 1.02f, 0.36f, 1.38f, yawDeg, 0f, wheelSpinDeg)
    }

    private fun drawRivalCar(car: TrafficCar) {
        val yawDeg = -Math.toDegrees(car.yawRad.toDouble()).toFloat()
        val spinDeg = -Math.toDegrees(car.wheelSpinRad.toDouble()).toFloat()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, car.x, car.y, car.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        val body = rivalMeshes.getOrNull(car.presetIndex)
        body?.let { drawMesh(it, modelMatrix, emissive = 0.04f, specularStrength = 1.1f) }
        val braking = car.brakeLightOn || car.crashed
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

        val hazardBlink = car.crashed && ((animPhase * 6f).toInt() % 2 == 0)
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
    ) {
        val wheel = wheelMesh ?: return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, carX, carY, carZ)
        Matrix.rotateM(modelMatrix, 0, carYawDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, localX, localY, localZ)
        if (steerDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, steerDeg, 0f, 1f, 0f)
        }
        Matrix.rotateM(modelMatrix, 0, spinDeg, 1f, 0f, 0f)
        drawMesh(wheel, modelMatrix, emissive = 0.05f, specularStrength = 0.65f)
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
    }
}
