package com.example.engine.gl

import android.content.Context
import android.content.res.AssetManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.ExhaustStyle
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Live 3D rotating showroom turntable rendered inside the Garage screen.
 * Mirrors every paint, rim, and exhaust/stack upgrade in real time, and emits flickering orange
 * flames above the dual vertical hood stacks on Wildking / Stacks builds (Template 3).
 */
class GarageTurntableRenderer(
    private val assetManager: AssetManager? = null,
) : GLSurfaceView.Renderer {

    @Volatile private var targetPreset: CarPreset = CarPreset.PHANTOM_GT
    @Volatile private var targetCustom: CarCustomization = CarCustomization()
    @Volatile private var dirtyMesh: Boolean = true
    @Volatile private var dragYawOffsetDeg: Float = 0f

    private var activePreset: CarPreset = CarPreset.PHANTOM_GT
    private var activeCustom: CarCustomization = CarCustomization()

    private lateinit var shader: ShaderProgram
    private var floorMesh: Mesh? = null
    private var chassisMesh: Mesh? = null
    private var wheelMesh: Mesh? = null
    private var glbCar: GlbCarModel? = null
    private var taillightMesh: Mesh? = null
    private val flameBatch = VertexBatch(600)
    private var flameMesh: DynamicMesh? = null

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    private var spinDeg: Float = -35f
    private var lastFrameNs: Long = 0L
    private var animSec: Float = 0f
    private var aspect: Float = 1.2f

    fun updateVehicle(preset: CarPreset, customization: CarCustomization) {
        if (targetPreset != preset || targetCustom != customization) {
            targetPreset = preset
            targetCustom = customization
            dirtyMesh = true
        }
    }

    fun addDragRotation(deltaDeg: Float) {
        dragYawOffsetDeg = (dragYawOffsetDeg + deltaDeg) % 360f
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glClearColor(0.08f, 0.10f, 0.14f, 1.0f)

        shader = ShaderProgram()
        // Previous EGL context may already be destroyed when returning to the garage.
        floorMesh = null
        taillightMesh = null
        flameMesh = null
        chassisMesh = null
        wheelMesh = null
        glbCar = null
        glbCar = assetManager?.let { GlbModelLoader.loadCarModel(it) }
        floorMesh = MeshBuilder.buildGarageFloorMesh()
        taillightMesh = MeshBuilder.buildTaillightMesh()
        flameMesh = DynamicMesh(600)
        dirtyMesh = true
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        aspect = (width.toFloat() / height.coerceAtLeast(1).toFloat()).coerceAtLeast(0.6f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastFrameNs == 0L) 0.016f else ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now
        animSec += dt
        spinDeg = (spinDeg + dt * 22f) % 360f

        if (dirtyMesh) {
            dirtyMesh = false
            activePreset = targetPreset
            activeCustom = targetCustom
            chassisMesh?.dispose()
            wheelMesh?.dispose()
            chassisMesh = MeshBuilder.buildSupercarChassisMesh(activePreset, activeCustom)
            wheelMesh = MeshBuilder.buildWheelMesh(activeCustom.resolvedRimRgb(activePreset))
        }

        val totalYawDeg = spinDeg + dragYawOffsetDeg
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        shader.use()

        val fov = if (aspect < 1.1f) 48f else 40f
        Matrix.perspectiveM(projMatrix, 0, fov, aspect, 0.5f, 80f)
        val eyeX = 0f
        val eyeY = 2.15f
        val eyeZ = if (aspect < 1.1f) 6.8f else 5.8f
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, 0f, 0.72f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUniform3f(shader.uCameraPosLoc, eyeX, eyeY, eyeZ)
        GLES20.glUniform3f(shader.uFogColorLoc, 0.08f, 0.10f, 0.14f)
        GLES20.glUniform2f(shader.uFogNearFarLoc, 14f, 44f)
        GLES20.glUniform3f(shader.uSunColorLoc, 1.0f, 0.96f, 0.90f)
        GLES20.glUniform3f(shader.uSkyColorLoc, 0.45f, 0.52f, 0.72f)
        GLES20.glUniform3f(shader.uSunDirLoc, 0.42f, 0.85f, 0.52f)
        GLES20.glUniform3f(shader.uAmbientSkyLoc, 0.52f, 0.56f, 0.68f)
        GLES20.glUniform3f(shader.uAmbientGroundLoc, 0.22f, 0.22f, 0.28f)
        GLES20.glUniform1f(shader.uGlowLoc, 1.0f)
        GLES20.glUniform1f(shader.uExposureLoc, 1.12f)
        GLES20.glUniform1f(shader.uHeadStrengthLoc, 0f)

        // Floor & showroom backdrop
        floorMesh?.let { drawMesh(it, identityMatrix, emissive = 0.06f, specular = 0.35f) }

        // Rotating vehicle chassis
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, totalYawDeg, 0f, 1f, 0f)
        val loadedCar = glbCar
        if (loadedCar != null) {
            val paintRgb = activeCustom.resolvedPaintRgb(activePreset)
            val rimRgb = activeCustom.resolvedRimRgb(activePreset)
            loadedCar.drawBodyAndLights(
                shader = shader,
                vpMatrix = vpMatrix,
                carModelMatrix = modelMatrix,
                paintRgb = paintRgb,
                brakeActive = false,
                bodySpecular = 1.45f,
            )
            loadedCar.drawWheels(
                shader = shader,
                vpMatrix = vpMatrix,
                carX = 0f,
                carY = 0f,
                carZ = 0f,
                carYawDeg = totalYawDeg,
                frontSteerDeg = 0f,
                wheelSpinDeg = 0f,
                rimRgb = rimRgb,
            )
        } else {
            chassisMesh?.let { drawMesh(it, modelMatrix, emissive = 0.06f, specular = 1.25f) }
            taillightMesh?.let {
                drawMesh(it, modelMatrix, emissive = 0.85f, specular = 0.5f, tintR = 1.25f, tintG = 0.6f, tintB = 0.6f)
            }

            // Wheels positioned to match each chassis silhouette
            drawWheel(-1.02f, 0.36f, -1.32f, totalYawDeg)
            drawWheel(1.02f, 0.36f, -1.32f, totalYawDeg)
            drawWheel(-1.04f, 0.36f, 1.32f, totalYawDeg)
            drawWheel(1.04f, 0.36f, 1.32f, totalYawDeg)
        }

        // Live animated flames rising from dual vertical hood stacks (procedural Wildking chassis only)
        if (loadedCar == null && activeCustom.resolvedExhaust(activePreset) == ExhaustStyle.DUAL_STACKS) {
            drawStackFlames(totalYawDeg)
        }
    }

    private fun drawWheel(lx: Float, ly: Float, lz: Float, carYawDeg: Float) {
        val mesh = wheelMesh ?: return
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, carYawDeg, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, lx, ly, lz)
        drawMesh(mesh, modelMatrix, emissive = 0.06f, specular = 0.9f)
    }

    private fun drawStackFlames(carYawDeg: Float) {
        val yawRad = Math.toRadians(carYawDeg.toDouble()).toFloat()
        val sy = sin(yawRad)
        val cy = cos(yawRad)
        val camRx = viewMatrix[0]; val camRy = viewMatrix[4]; val camRz = viewMatrix[8]
        val camUx = viewMatrix[1]; val camUy = viewMatrix[5]; val camUz = viewMatrix[9]

        flameBatch.clear()
        val banks = floatArrayOf(-0.48f, 0.48f)
        val lz = -1.04f
        for (i in banks.indices) {
            val lx = banks[i]
            val wx = cy * lx + sy * lz
            val wz = -sy * lx + cy * lz
            for (k in 0..4) {
                val pulse = 0.5f + 0.5f * sin(animSec * (13f + k * 2.1f) + i * 2.4f + k)
                val py = 1.72f + k * 0.24f + pulse * 0.08f
                val sz = 0.34f - k * 0.045f + pulse * 0.09f
                val g = (0.92f - k * 0.16f).coerceIn(0.22f, 1f)
                val b = (0.45f - k * 0.10f).coerceIn(0.05f, 0.5f)
                val a = (0.85f - k * 0.14f).coerceIn(0.18f, 0.9f)
                flameBatch.blob(wx, py, wz, sz, 1.0f, g, b, a, camRx, camRy, camRz, camUx, camUy, camUz)
            }
        }
        flameMesh?.upload(flameBatch)

        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glDepthMask(false)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        GLES20.glUniform3f(shader.uFogColorLoc, 0f, 0f, 0f)
        flameMesh?.let {
            setUniforms(identityMatrix, 1.0f, 0f, 1f, 1f, 1f, 1f)
            it.draw(shader)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private fun setUniforms(
        model: FloatArray,
        emissive: Float,
        specular: Float,
        tr: Float, tg: Float, tb: Float, ta: Float,
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, model, 0)
        GLES20.glUniform4f(shader.uColorTintLoc, tr, tg, tb, ta)
        GLES20.glUniform1f(shader.uEmissiveLoc, emissive)
        GLES20.glUniform1f(shader.uSpecularStrengthLoc, specular)
    }

    private fun drawMesh(
        mesh: Mesh,
        model: FloatArray,
        emissive: Float,
        specular: Float,
        tintR: Float = 1f,
        tintG: Float = 1f,
        tintB: Float = 1f,
        tintA: Float = 1f,
    ) {
        setUniforms(model, emissive, specular, tintR, tintG, tintB, tintA)
        mesh.draw(shader)
    }
}

class GarageTurntableSurfaceView(
    context: Context,
    private val turntableRenderer: GarageTurntableRenderer,
) : GLSurfaceView(context) {

    private var lastTouchX = 0f

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(ShadowCircuitSurfaceView.SafeDepthConfigChooser())
        setRenderer(turntableRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        preserveEGLContextOnPause = true
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastTouchX
                lastTouchX = event.x
                turntableRenderer.addDragRotation(dx * 0.45f)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
