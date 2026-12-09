package com.example.engine.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
import com.example.engine.GameEngineBridge
import com.example.engine.RaceSessionConfig
import com.example.engine.RaceStatus
import com.example.engine.RaceTelemetry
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
import kotlin.math.sin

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
    private var skyDomeMesh: Mesh? = null
    private var trackMesh: Mesh? = null
    private var sceneryMesh: Mesh? = null
    private var groundMesh: Mesh? = null
    private var carChassisMesh: Mesh? = null
    private var taillightMesh: Mesh? = null
    private var exhaustFlameMesh: Mesh? = null
    private var crashSparkMesh: Mesh? = null
    private var trafficCarMesh: Mesh? = null
    private var trafficTaillightMesh: Mesh? = null
    private var wheelMesh: Mesh? = null

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    private var aspectRatio: Float = 16f / 9f
    private var lastFrameNs: Long = 0L
    private var physicsAccumulatorSec: Float = 0f

    // Smooth 3-axis chase camera state
    private var camYawRad: Float = 0f
    private var camPosX: Float = 0f
    private var camPosY: Float = 0f
    private var camPosZ: Float = 0f
    private var camFov: Float = 58f
    private var camInitialized: Boolean = false
    private var shakePhase: Float = 0f
    private var animPhase: Float = 0f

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

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        shader = ShaderProgram()
        disposeStaticMeshes()
        trafficCarMesh = MeshBuilder.buildTrafficCarMesh()
        trafficTaillightMesh = MeshBuilder.buildTrafficTaillightMesh()
        taillightMesh = MeshBuilder.buildTaillightMesh()
        exhaustFlameMesh = MeshBuilder.buildExhaustFlameMesh()
        crashSparkMesh = MeshBuilder.buildCrashSparkMesh()
        wheelMesh = MeshBuilder.buildWheelMesh()

        pendingSessionConfig?.let {
            physics.configure(it)
            pendingSessionConfig = null
        }
        rebuildLocationAndCarMeshes()

        glInitialized = true
        lastFrameNs = System.nanoTime()
        physicsAccumulatorSec = 0f
        resetCameraToCar()
    }

    private fun disposeStaticMeshes() {
        trafficCarMesh?.dispose(); trafficCarMesh = null
        trafficTaillightMesh?.dispose(); trafficTaillightMesh = null
        taillightMesh?.dispose(); taillightMesh = null
        exhaustFlameMesh?.dispose(); exhaustFlameMesh = null
        crashSparkMesh?.dispose(); crashSparkMesh = null
        wheelMesh?.dispose(); wheelMesh = null
    }

    private fun disposeLocationAndCarMeshes() {
        skyDomeMesh?.dispose(); skyDomeMesh = null
        trackMesh?.dispose(); trackMesh = null
        sceneryMesh?.dispose(); sceneryMesh = null
        groundMesh?.dispose(); groundMesh = null
        carChassisMesh?.dispose(); carChassisMesh = null
    }

    private fun rebuildLocationAndCarMeshes() {
        disposeLocationAndCarMeshes()
        val theme = physics.track.location.theme3D
        GLES20.glClearColor(theme.skyTopColor[0], theme.skyTopColor[1], theme.skyTopColor[2], 1.0f)
        skyDomeMesh = MeshBuilder.buildSkyDomeMesh(theme)
        trackMesh = MeshBuilder.buildTrackSurfaceMesh(physics.track)
        sceneryMesh = MeshBuilder.buildLocationSceneryMesh(physics.track)
        groundMesh = MeshBuilder.buildGroundGridMesh(theme)
        carChassisMesh = MeshBuilder.buildSupercarChassisMesh(physics.sessionConfig.carPreset)
    }

    private fun resetCameraToCar() {
        camYawRad = physics.yaw
        camPosX = physics.x - sin(camYawRad) * 6.5f
        camPosY = physics.y + 2.58f
        camPosZ = physics.z + cos(camYawRad) * 6.5f
        camFov = 58f
        camInitialized = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspectRatio = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceAtLeast(0.5f)
        Matrix.perspectiveM(projMatrix, 0, camFov, aspectRatio, 0.35f, 650f)
    }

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
            resetCameraToCar()
            finishNotifiedForRun = false
            isNewRecordForRun = false
            lastHudEmitNs = 0L
        }

        processPendingCommand()

        val prevStatus = physics.status
        val inputSnapshot = currentInput

        // Fixed 120Hz physics sub-stepping eliminates frame-time jitter on bumps and turns
        physicsAccumulatorSec = (physicsAccumulatorSec + dt).coerceAtMost(FIXED_STEP_SEC * 5f)
        var subSteps = 0
        while (physicsAccumulatorSec >= FIXED_STEP_SEC && subSteps < 5) {
            physics.step(FIXED_STEP_SEC, inputSnapshot)
            physicsAccumulatorSec -= FIXED_STEP_SEC
            subSteps++
        }
        if (subSteps == 0) {
            // Ultra-high refresh displays (>120Hz) still advance cleanly without aliasing
            physics.step(dt, inputSnapshot)
            physicsAccumulatorSec = 0f
        }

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
            prevTelemetry.isNewRecord != latestTelemetry.isNewRecord
        if (stateChanged || (nowNs - lastHudEmitNs) >= HUD_EMIT_INTERVAL_NS) {
            _telemetry.value = latestTelemetry
            lastHudEmitNs = nowNs
        }

        // Dynamic Fast & Furious FOV surge & smooth chase camera spring
        val speedNorm = (abs(physics.forwardSpeed) / physics.sessionConfig.carPreset.maxSpeedMetersPerSec).coerceIn(0f, 1.18f)
        val nitroFovBoost = if (physics.isNitroActive) 6.5f else 0f
        val targetFov = 58f + speedNorm * 13f + nitroFovBoost
        camFov += (targetFov - camFov) * expSmoothing(10f, dt)
        Matrix.perspectiveM(projMatrix, 0, camFov, aspectRatio, 0.35f, 650f)

        if (!camInitialized) {
            resetCameraToCar()
        } else {
            val yawDiff = normalizeAngle(physics.yaw - camYawRad)
            camYawRad += yawDiff * expSmoothing(8.5f, dt)
        }

        val camFwdX = sin(camYawRad)
        val camFwdZ = -cos(camYawRad)
        val camDist = 6.5f + speedNorm * 1.2f + (if (physics.isNitroActive) 0.55f else 0f)
        val camHeight = 2.58f + speedNorm * 0.20f

        val targetEyeX = physics.x - camFwdX * camDist
        val targetEyeY = physics.y + camHeight
        val targetEyeZ = physics.z - camFwdZ * camDist

        val posAlpha = expSmoothing(22f, dt)
        val heightAlpha = expSmoothing(14f, dt)
        camPosX += (targetEyeX - camPosX) * posAlpha
        camPosY += (targetEyeY - camPosY) * heightAlpha
        camPosZ += (targetEyeZ - camPosZ) * posAlpha

        shakePhase += dt * 45f
        val shakeAmp = physics.wallImpactIntensity * 0.28f + (if (physics.isNitroActive) 0.025f else 0f)
        val shakeX = sin(shakePhase) * shakeAmp
        val shakeY = cos(shakePhase * 1.3f) * shakeAmp

        val eyeX = camPosX + shakeX
        val eyeY = camPosY + shakeY
        val eyeZ = camPosZ

        val carFwdX = sin(physics.yaw)
        val carFwdZ = -cos(physics.yaw)
        val lookX = physics.x + carFwdX * 9.0f
        val lookY = physics.y + 1.05f
        val lookZ = physics.z + carFwdZ * 9.0f

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val theme = physics.track.location.theme3D
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        shader.use()
        GLES20.glUniform3f(shader.uCameraPosLoc, eyeX, eyeY, eyeZ)
        GLES20.glUniform3f(shader.uFogColorLoc, theme.fogColor[0], theme.fogColor[1], theme.fogColor[2])
        GLES20.glUniform2f(shader.uFogNearFarLoc, 145f, 480f)
        GLES20.glUniform3f(shader.uSunColorLoc, theme.sunColor[0], theme.sunColor[1], theme.sunColor[2])
        GLES20.glUniform3f(shader.uSkyColorLoc, theme.skyHorizonColor[0], theme.skyHorizonColor[1], theme.skyHorizonColor[2])

        // Sky dome centered around camera
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, eyeX, -5f, eyeZ)
        skyDomeMesh?.let { drawMesh(it, modelMatrix, emissive = 0.95f, specularStrength = 0f) }
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_CULL_FACE)

        // Sunlit ground, coastal road, and landmarks (drawn straight from static GPU VBOs)
        groundMesh?.let { drawMesh(it, identityMatrix, emissive = 0.06f, specularStrength = 0.12f) }
        trackMesh?.let { drawMesh(it, identityMatrix, emissive = 0.05f, specularStrength = 0.25f) }
        sceneryMesh?.let { drawMesh(it, identityMatrix, emissive = 0.12f, specularStrength = 0.45f) }

        // Visible road traffic & rival cars (culled to visible highway window)
        val roadCars = physics.trafficManager.cars
        val playerDist = physics.currentDistance
        for (i in roadCars.indices) {
            val car = roadCars[i]
            val deltaDist = car.distance - playerDist
            if (deltaDist in -35f..280f) {
                drawTrafficCar(car)
            }
        }

        // Player Fast & Furious Supercar
        val yawDeg = -Math.toDegrees(physics.yaw.toDouble()).toFloat()
        val rollDeg = -Math.toDegrees(physics.bodyRollRad.toDouble()).toFloat()
        val pitchDeg = -Math.toDegrees(physics.bodyPitchRad.toDouble()).toFloat()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, physics.x, physics.y, physics.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, pitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, rollDeg, 0f, 0f, 1f)

        carChassisMesh?.let { drawMesh(it, modelMatrix, emissive = 0.04f, specularStrength = 1.15f) }

        val brakeBoost = if (physics.isBraking) 1.55f else 0.72f
        val brakeEmissive = if (physics.isBraking) 1.0f else 0.45f
        taillightMesh?.let {
            drawMesh(
                it,
                modelMatrix,
                emissive = brakeEmissive,
                specularStrength = 0.5f,
                tintR = brakeBoost,
                tintG = if (physics.isBraking) 0.35f else 0.75f,
                tintB = if (physics.isBraking) 0.35f else 0.75f,
            )
        }

        // Twin NOS Exhaust Flames
        if (physics.isNitroActive) {
            val flicker = 0.85f + 0.25f * sin(animPhase * 42f)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, physics.x, physics.y, physics.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 1f, 1f, flicker)
            exhaustFlameMesh?.let { drawMesh(it, modelMatrix, emissive = 1.0f, specularStrength = 0f) }
        }

        // 3D Crash Sparks
        if (physics.wallImpactIntensity > 0.25f) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, physics.x, physics.y, physics.z)
            Matrix.rotateM(modelMatrix, 0, yawDeg + animPhase * 220f, 0f, 1f, 0f)
            crashSparkMesh?.let { drawMesh(it, modelMatrix, emissive = 1.0f, specularStrength = 0f) }
        }

        val wheelSteerDeg = -Math.toDegrees(physics.steerVisualAngle.toDouble()).toFloat()
        val wheelSpinDeg = -Math.toDegrees(physics.wheelSpinRad.toDouble()).toFloat()

        drawWheel(physics.x, physics.y, physics.z, -1.00f, 0.36f, -1.36f, yawDeg, wheelSteerDeg, wheelSpinDeg)
        drawWheel(physics.x, physics.y, physics.z, 1.00f, 0.36f, -1.36f, yawDeg, wheelSteerDeg, wheelSpinDeg)
        drawWheel(physics.x, physics.y, physics.z, -1.02f, 0.36f, 1.38f, yawDeg, 0f, wheelSpinDeg)
        drawWheel(physics.x, physics.y, physics.z, 1.02f, 0.36f, 1.38f, yawDeg, 0f, wheelSpinDeg)

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun drawTrafficCar(car: TrafficCar) {
        val yawDeg = -Math.toDegrees(car.yawRad.toDouble()).toFloat()
        val spinDeg = -Math.toDegrees(car.wheelSpinRad.toDouble()).toFloat()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, car.x, car.y, car.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        trafficCarMesh?.let {
            drawMesh(
                it,
                modelMatrix,
                emissive = 0.04f,
                specularStrength = 0.85f,
                tintR = car.colorRgb[0],
                tintG = car.colorRgb[1],
                tintB = car.colorRgb[2],
            )
        }

        val hazardBlink = car.crashed && ((animPhase * 6f).toInt() % 2 == 0)
        trafficTaillightMesh?.let {
            drawMesh(
                it,
                modelMatrix,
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
        carX: Float,
        carY: Float,
        carZ: Float,
        localX: Float,
        localY: Float,
        localZ: Float,
        carYawDeg: Float,
        steerDeg: Float,
        spinDeg: Float,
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
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, model, 0)
        GLES20.glUniform4f(shader.uColorTintLoc, tintR, tintG, tintB, tintA)
        GLES20.glUniform1f(shader.uEmissiveLoc, emissive)
        GLES20.glUniform1f(shader.uSpecularStrengthLoc, specularStrength)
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
