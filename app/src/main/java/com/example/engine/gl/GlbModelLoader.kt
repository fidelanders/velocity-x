package com.example.engine.gl

import android.content.res.AssetManager
import android.opengl.GLES20
import android.opengl.Matrix
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * OpenGL ES 2.0 indexed triangle mesh (GL_UNSIGNED_SHORT indices) matching ShaderProgram's
 * interleaved layout: position(3), normal(3), color(4) = 10 floats per vertex.
 */
class IndexedMesh(
    rawVertices: FloatArray,
    rawIndices: ShortArray,
) {
    private var vboId: Int = 0
    private var iboId: Int = 0
    val indexCount: Int = rawIndices.size

    init {
        if (rawVertices.isNotEmpty() && rawIndices.isNotEmpty()) {
            val vb = ByteBuffer.allocateDirect(rawVertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            vb.put(rawVertices)
            vb.position(0)

            val ib = ByteBuffer.allocateDirect(rawIndices.size * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
            ib.put(rawIndices)
            ib.position(0)

            val ids = IntArray(2)
            GLES20.glGenBuffers(2, ids, 0)
            if (ids[0] != 0 && ids[1] != 0) {
                vboId = ids[0]
                iboId = ids[1]
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
                GLES20.glBufferData(
                    GLES20.GL_ARRAY_BUFFER,
                    rawVertices.size * 4,
                    vb,
                    GLES20.GL_STATIC_DRAW,
                )
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)

                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
                GLES20.glBufferData(
                    GLES20.GL_ELEMENT_ARRAY_BUFFER,
                    rawIndices.size * 2,
                    ib,
                    GLES20.GL_STATIC_DRAW,
                )
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
            }
        }
    }

    fun draw(shader: ShaderProgram) {
        if (vboId == 0 || iboId == 0 || indexCount == 0) return
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glEnableVertexAttribArray(shader.aPositionLoc)
        GLES20.glVertexAttribPointer(shader.aPositionLoc, 3, GLES20.GL_FLOAT, false, Mesh.STRIDE_BYTES, 0)
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, Mesh.STRIDE_BYTES, 12)
        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 4, GLES20.GL_FLOAT, false, Mesh.STRIDE_BYTES, 24)

        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    fun dispose() {
        val ids = intArrayOf(vboId, iboId)
        if (vboId != 0 || iboId != 0) {
            GLES20.glDeleteBuffers(2, ids, 0)
            vboId = 0
            iboId = 0
        }
    }
}

data class ParsedGlbNode(
    val name: String,
    val vertices: FloatArray,
    val indices: ShortArray,
    val translation: FloatArray,
)

class ParsedGlb(
    val nodes: List<ParsedGlbNode>,
)

class GlbWheelPart(
    val name: String,
    val tireMesh: IndexedMesh?,
    val rimMesh: IndexedMesh?,
    val pivotX: Float,
    val pivotY: Float,
    val pivotZ: Float,
    val isFront: Boolean,
)

/**
 * Ready-to-render 3D player car loaded from a binary glTF 2.0 (.glb) asset.
 * Keeps paint, alloy rims, rear taillights, headlights, and all 4 wheels cleanly separable
 * so Garage customization, brake glow, steering angle, and wheel spin work natively.
 */
class GlbCarModel(
    private val body: IndexedMesh?,
    private val chassisTrim: IndexedMesh?,
    private val taillights: IndexedMesh?,
    private val headlights: IndexedMesh?,
    private val wheels: List<GlbWheelPart>,
) {
    private val wheelMatrix = FloatArray(16)
    private val mvpTemp = FloatArray(16)

    fun drawBodyAndLights(
        shader: ShaderProgram,
        vpMatrix: FloatArray,
        carModelMatrix: FloatArray,
        paintRgb: FloatArray,
        brakeActive: Boolean,
        bodySpecular: Float = 1.48f,
    ) {
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        body?.let {
            setUniforms(shader, vpMatrix, carModelMatrix, emissive = 0.05f, specular = bodySpecular,
                paintRgb[0], paintRgb[1], paintRgb[2], 1f)
            it.draw(shader)
        }
        chassisTrim?.let {
            setUniforms(shader, vpMatrix, carModelMatrix, emissive = 0.04f, specular = 0.95f,
                1f, 1f, 1f, 1f)
            it.draw(shader)
        }
        headlights?.let {
            setUniforms(shader, vpMatrix, carModelMatrix, emissive = 1.0f, specular = 0.4f,
                1f, 1f, 1f, 1f)
            it.draw(shader)
        }
        taillights?.let {
            val boost = if (brakeActive) 1.75f else 0.92f
            val emi = if (brakeActive) 1.0f else 0.62f
            val gb = if (brakeActive) 0.28f else 0.65f
            setUniforms(shader, vpMatrix, carModelMatrix, emissive = emi, specular = 0.5f,
                boost, gb, gb, 1f)
            it.draw(shader)
        }

        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    fun drawWheels(
        shader: ShaderProgram,
        vpMatrix: FloatArray,
        carX: Float,
        carY: Float,
        carZ: Float,
        carYawDeg: Float,
        frontSteerDeg: Float,
        wheelSpinDeg: Float,
        rimRgb: FloatArray,
    ) {
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        for (wheel in wheels) {
            Matrix.setIdentityM(wheelMatrix, 0)
            Matrix.translateM(wheelMatrix, 0, carX, carY, carZ)
            Matrix.rotateM(wheelMatrix, 0, carYawDeg, 0f, 1f, 0f)
            Matrix.translateM(wheelMatrix, 0, wheel.pivotX, wheel.pivotY, wheel.pivotZ)
            if (wheel.isFront && frontSteerDeg != 0f) {
                Matrix.rotateM(wheelMatrix, 0, frontSteerDeg, 0f, 1f, 0f)
            }
            if (wheelSpinDeg != 0f) {
                Matrix.rotateM(wheelMatrix, 0, wheelSpinDeg, 1f, 0f, 0f)
            }

            wheel.tireMesh?.let {
                setUniforms(shader, vpMatrix, wheelMatrix, emissive = 0.02f, specular = 0.35f,
                    1f, 1f, 1f, 1f)
                it.draw(shader)
            }
            wheel.rimMesh?.let {
                setUniforms(shader, vpMatrix, wheelMatrix, emissive = 0.05f, specular = 1.25f,
                    rimRgb[0], rimRgb[1], rimRgb[2], 1f)
                it.draw(shader)
            }
        }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    fun dispose() {
        body?.dispose()
        chassisTrim?.dispose()
        taillights?.dispose()
        headlights?.dispose()
        for (w in wheels) {
            w.tireMesh?.dispose()
            w.rimMesh?.dispose()
        }
    }

    private fun setUniforms(
        shader: ShaderProgram,
        vpMatrix: FloatArray,
        model: FloatArray,
        emissive: Float,
        specular: Float,
        tr: Float,
        tg: Float,
        tb: Float,
        ta: Float,
    ) {
        Matrix.multiplyMM(mvpTemp, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpTemp, 0)
        GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, model, 0)
        GLES20.glUniform4f(shader.uColorTintLoc, tr, tg, tb, ta)
        GLES20.glUniform1f(shader.uEmissiveLoc, emissive)
        GLES20.glUniform1f(shader.uSpecularStrengthLoc, specular)
    }
}

/**
 * Ready-to-render 3D race track loaded from poly_race_track.glb (merged static chunks).
 */
class GlbTrackModel(
    private val chunks: List<IndexedMesh>,
) {
    private val mvpTemp = FloatArray(16)

    fun draw(
        shader: ShaderProgram,
        vpMatrix: FloatArray,
        modelMatrix: FloatArray,
    ) {
        if (chunks.isEmpty()) return
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        Matrix.multiplyMM(mvpTemp, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpTemp, 0)
        GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, modelMatrix, 0)
        GLES20.glUniform4f(shader.uColorTintLoc, 1f, 1f, 1f, 1f)
        GLES20.glUniform1f(shader.uEmissiveLoc, 0.06f)
        GLES20.glUniform1f(shader.uSpecularStrengthLoc, 0.22f)
        for (chunk in chunks) {
            chunk.draw(shader)
        }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    fun dispose() {
        for (c in chunks) c.dispose()
    }
}

data class GlbTrafficWheelOffset(
    val x: Float,
    val y: Float,
    val z: Float,
    val flipY: Boolean,
)

data class TrafficCarMeta(
    val name: String,
    val bodyNode: String,
    val lightsNode: String,
    val wheelNode: String,
    val wheelRadius: Float,
    val length: Float,
    val width: Float,
    val height: Float,
    val wheels: List<GlbTrafficWheelOffset>,
)

class GlbTrafficCarVariant(
    val name: String,
    private val body: IndexedMesh?,
    private val taillights: IndexedMesh?,
    private val wheel: IndexedMesh?,
    val wheels: List<GlbTrafficWheelOffset>,
) {
    fun draw(
        shader: ShaderProgram,
        vpMatrix: FloatArray,
        modelMatrix: FloatArray,
        wheelMatrix: FloatArray,
        mvpTemp: FloatArray,
        carX: Float,
        carY: Float,
        carZ: Float,
        yawDeg: Float,
        wheelSpinDeg: Float,
        braking: Boolean,
        hazardBlink: Boolean,
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, carX, carY, carZ)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)

        body?.let {
            Matrix.multiplyMM(mvpTemp, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpTemp, 0)
            GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, modelMatrix, 0)
            GLES20.glUniform4f(shader.uColorTintLoc, 1.12f, 1.12f, 1.12f, 1f)
            GLES20.glUniform1f(shader.uEmissiveLoc, 0.10f)
            GLES20.glUniform1f(shader.uSpecularStrengthLoc, 1.15f)
            it.draw(shader)
        }

        taillights?.let {
            val emi = if (hazardBlink) 1.0f else if (braking) 0.95f else 0.65f
            val tr = if (hazardBlink) 1.35f else if (braking) 1.55f else 1.05f
            val tg = if (hazardBlink) 1.60f else if (braking) 0.45f else 0.70f
            val tb = if (hazardBlink) 0.20f else if (braking) 0.40f else 0.70f
            Matrix.multiplyMM(mvpTemp, 0, vpMatrix, 0, modelMatrix, 0)
            GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpTemp, 0)
            GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, modelMatrix, 0)
            GLES20.glUniform4f(shader.uColorTintLoc, tr, tg, tb, 1f)
            GLES20.glUniform1f(shader.uEmissiveLoc, emi)
            GLES20.glUniform1f(shader.uSpecularStrengthLoc, 0.4f)
            it.draw(shader)
        }

        wheel?.let { wm ->
            GLES20.glUniform4f(shader.uColorTintLoc, 1f, 1f, 1f, 1f)
            GLES20.glUniform1f(shader.uEmissiveLoc, 0.02f)
            GLES20.glUniform1f(shader.uSpecularStrengthLoc, 0.65f)
            for (i in wheels.indices) {
                val wo = wheels[i]
                Matrix.setIdentityM(wheelMatrix, 0)
                Matrix.translateM(wheelMatrix, 0, carX, carY, carZ)
                Matrix.rotateM(wheelMatrix, 0, yawDeg, 0f, 1f, 0f)
                Matrix.translateM(wheelMatrix, 0, wo.x, wo.y, wo.z)
                if (wheelSpinDeg != 0f) {
                    Matrix.rotateM(wheelMatrix, 0, wheelSpinDeg, 1f, 0f, 0f)
                }
                if (wo.flipY) {
                    Matrix.rotateM(wheelMatrix, 0, 180f, 0f, 1f, 0f)
                }
                Matrix.multiplyMM(mvpTemp, 0, vpMatrix, 0, wheelMatrix, 0)
                GLES20.glUniformMatrix4fv(shader.uMvpMatrixLoc, 1, false, mvpTemp, 0)
                GLES20.glUniformMatrix4fv(shader.uModelMatrixLoc, 1, false, wheelMatrix, 0)
                wm.draw(shader)
            }
        }
    }

    fun dispose() {
        body?.dispose()
        taillights?.dispose()
        wheel?.dispose()
    }
}

/**
 * Multi-vehicle traffic pack loaded from generic_passenger_car_pack.glb.
 */
class GlbTrafficPack(
    val cars: List<GlbTrafficCarVariant>,
) {
    private val modelMatrix = FloatArray(16)
    private val wheelMatrix = FloatArray(16)
    private val mvpTemp = FloatArray(16)

    fun drawCar(
        shader: ShaderProgram,
        vpMatrix: FloatArray,
        carId: Int,
        carX: Float,
        carY: Float,
        carZ: Float,
        yawDeg: Float,
        wheelSpinDeg: Float,
        braking: Boolean,
        hazardBlink: Boolean,
    ) {
        if (cars.isEmpty()) return
        val idx = ((carId % cars.size) + cars.size) % cars.size
        drawCarVariant(
            shader = shader,
            vpMatrix = vpMatrix,
            variantIndex = idx,
            carX = carX,
            carY = carY,
            carZ = carZ,
            yawDeg = yawDeg,
            wheelSpinDeg = wheelSpinDeg,
            braking = braking,
            hazardBlink = hazardBlink,
        )
    }

    fun drawCarVariant(
        shader: ShaderProgram,
        vpMatrix: FloatArray,
        variantIndex: Int,
        carX: Float,
        carY: Float,
        carZ: Float,
        yawDeg: Float,
        wheelSpinDeg: Float,
        braking: Boolean,
        hazardBlink: Boolean,
    ) {
        if (cars.isEmpty()) return
        val idx = ((variantIndex % cars.size) + cars.size) % cars.size
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        cars[idx].draw(
            shader = shader,
            vpMatrix = vpMatrix,
            modelMatrix = modelMatrix,
            wheelMatrix = wheelMatrix,
            mvpTemp = mvpTemp,
            carX = carX,
            carY = carY,
            carZ = carZ,
            yawDeg = yawDeg,
            wheelSpinDeg = wheelSpinDeg,
            braking = braking,
            hazardBlink = hazardBlink,
        )
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    fun dispose() {
        for (c in cars) c.dispose()
    }
}

object GlbModelLoader {
    private const val TAG = "GlbModelLoader"
    const val PLAYER_CAR_ASSET = "2021_lamborghini.glb"
    const val TRACK_ASSET = "poly_race_track.glb"
    const val TRAFFIC_PACK_ASSET = "generic_passenger_car_pack.glb"

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942 // "BIN\0"

    fun loadCarModel(assets: AssetManager, assetName: String = PLAYER_CAR_ASSET): GlbCarModel? {
        return try {
            val bytes = assets.open(assetName).use { it.readBytes() }
            val parsed = parseGlb(bytes) ?: return null
            buildCarModel(parsed)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to load GLB asset '$assetName': ${t.message}")
            null
        }
    }

    fun loadTrackModel(assets: AssetManager, assetName: String = TRACK_ASSET): GlbTrackModel? {
        return try {
            val bytes = assets.open(assetName).use { it.readBytes() }
            val parsed = parseGlb(bytes) ?: return null
            val meshes = parsed.nodes.map { IndexedMesh(it.vertices, it.indices) }
            if (meshes.isEmpty()) null else GlbTrackModel(meshes)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to load GLB track '$assetName': ${t.message}")
            null
        }
    }

    fun loadTrafficPack(assets: AssetManager, assetName: String = TRAFFIC_PACK_ASSET): GlbTrafficPack? {
        return try {
            val bytes = assets.open(assetName).use { it.readBytes() }
            val metas = parseTrafficPackMeta(bytes) ?: return null
            val parsed = parseGlb(bytes) ?: return null
            val byName = HashMap<String, ParsedGlbNode>(parsed.nodes.size)
            for (n in parsed.nodes) byName[n.name] = n

            val variants = ArrayList<GlbTrafficCarVariant>(metas.size)
            for (meta in metas) {
                val body = byName[meta.bodyNode]?.let { IndexedMesh(it.vertices, it.indices) }
                val lights = if (meta.lightsNode.isNotEmpty()) {
                    byName[meta.lightsNode]?.let { IndexedMesh(it.vertices, it.indices) }
                } else {
                    null
                }
                val wheel = byName[meta.wheelNode]?.let { IndexedMesh(it.vertices, it.indices) }
                if (body != null) {
                    variants.add(GlbTrafficCarVariant(meta.name, body, lights, wheel, meta.wheels))
                }
            }
            if (variants.isEmpty()) {
                Log.w(TAG, "No vehicle variants loaded from '$assetName'")
                null
            } else {
                Log.i(TAG, "Loaded ${variants.size} passenger car variants from '$assetName'")
                GlbTrafficPack(variants)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to load GLB traffic pack '$assetName'", t)
            null
        }
    }

    fun parseTrafficPackMeta(bytes: ByteArray): List<TrafficCarMeta>? {
        if (bytes.size < 20) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        val version = buf.int
        buf.int
        if (magic != GLB_MAGIC || version != 2) return null
        val chunkLen = buf.int
        val chunkType = buf.int
        if (chunkType != CHUNK_JSON || chunkLen <= 0 || chunkLen > buf.remaining()) return null
        val root = JSONObject(String(bytes, buf.position(), chunkLen, Charsets.UTF_8))
        val extras = root.optJSONObject("extras") ?: return null
        val arr = extras.optJSONArray("cars") ?: return null
        val out = ArrayList<TrafficCarMeta>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val wheelsArr = o.optJSONArray("wheels")
            val wheels = ArrayList<GlbTrafficWheelOffset>(wheelsArr?.length() ?: 0)
            if (wheelsArr != null) {
                for (w in 0 until wheelsArr.length()) {
                    val wa = wheelsArr.optJSONArray(w) ?: continue
                    if (wa.length() >= 4) {
                        wheels.add(
                            GlbTrafficWheelOffset(
                                x = wa.getDouble(0).toFloat(),
                                y = wa.getDouble(1).toFloat(),
                                z = wa.getDouble(2).toFloat(),
                                flipY = wa.getInt(3) != 0,
                            ),
                        )
                    }
                }
            }
            out.add(
                TrafficCarMeta(
                    name = o.optString("name", "car_$i"),
                    bodyNode = o.optString("bodyNode", "car_${i}_body"),
                    lightsNode = o.optString("lightsNode", ""),
                    wheelNode = o.optString("wheelNode", "car_${i}_wheel"),
                    wheelRadius = o.optDouble("wheelRadius", 0.30).toFloat(),
                    length = o.optDouble("length", 4.2).toFloat(),
                    width = o.optDouble("width", 1.85).toFloat(),
                    height = o.optDouble("height", 1.4).toFloat(),
                    wheels = wheels,
                ),
            )
        }
        return if (out.isEmpty()) null else out
    }

    fun loadTrackCenterline(
        assets: AssetManager,
        assetName: String = TRACK_ASSET,
    ): Pair<List<FloatArray>, Float>? {
        return try {
            val bytes = assets.open(assetName).use { it.readBytes() }
            parseTrackCenterline(bytes)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to read track centerline from '$assetName': ${t.message}")
            null
        }
    }

    fun parseTrackCenterline(bytes: ByteArray): Pair<List<FloatArray>, Float>? {
        if (bytes.size < 20) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        val version = buf.int
        buf.int
        if (magic != GLB_MAGIC || version != 2) return null
        val chunkLen = buf.int
        val chunkType = buf.int
        if (chunkType != CHUNK_JSON || chunkLen <= 0 || chunkLen > buf.remaining()) return null
        val root = JSONObject(String(bytes, buf.position(), chunkLen, Charsets.UTF_8))
        val extras = root.optJSONObject("extras") ?: return null
        val cl = extras.optJSONArray("centerline") ?: return null
        val halfWidth = extras.optDouble("roadHalfWidth", 8.4).toFloat()
        val pts = ArrayList<FloatArray>(cl.length() / 3)
        var i = 0
        while (i + 2 < cl.length()) {
            pts.add(
                floatArrayOf(
                    cl.getDouble(i).toFloat(),
                    cl.getDouble(i + 1).toFloat(),
                    cl.getDouble(i + 2).toFloat(),
                ),
            )
            i += 3
        }
        return if (pts.size < 4) null else (pts to halfWidth)
    }

    fun parseGlb(bytes: ByteArray): ParsedGlb? {
        if (bytes.size < 20) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        val version = buf.int
        buf.int // total length
        if (magic != GLB_MAGIC || version != 2) return null

        var jsonText: String? = null
        var binOffset = -1
        var binLength = 0

        while (buf.remaining() >= 8) {
            val chunkLen = buf.int
            val chunkType = buf.int
            if (chunkLen < 0 || chunkLen > buf.remaining()) break
            val start = buf.position()
            when (chunkType) {
                CHUNK_JSON -> jsonText = String(bytes, start, chunkLen, Charsets.UTF_8)
                CHUNK_BIN -> {
                    binOffset = start
                    binLength = chunkLen
                }
            }
            buf.position(start + chunkLen)
        }

        if (jsonText == null || binOffset < 0) return null
        val root = JSONObject(jsonText)
        val nodesArr = root.optJSONArray("nodes") ?: return null
        val meshesArr = root.optJSONArray("meshes") ?: return null
        val accessorsArr = root.optJSONArray("accessors") ?: return null
        val bufferViewsArr = root.optJSONArray("bufferViews") ?: return null
        val materialsArr = root.optJSONArray("materials")

        val binSlice = ByteBuffer.wrap(bytes, binOffset, binLength).slice().order(ByteOrder.LITTLE_ENDIAN)
        val parsedNodes = ArrayList<ParsedGlbNode>(nodesArr.length())

        for (ni in 0 until nodesArr.length()) {
            val node = nodesArr.getJSONObject(ni)
            if (!node.has("mesh")) continue
            val name = node.optString("name", "node_$ni")
            val meshIndex = node.getInt("mesh")
            val meshObj = meshesArr.optJSONObject(meshIndex) ?: continue
            val prims = meshObj.optJSONArray("primitives") ?: continue
            if (prims.length() == 0) continue

            val prim = prims.getJSONObject(0)
            val attrs = prim.optJSONObject("attributes") ?: continue
            if (!attrs.has("POSITION")) continue

            val translation = floatArrayOf(0f, 0f, 0f)
            node.optJSONArray("translation")?.let { t ->
                if (t.length() >= 3) {
                    translation[0] = t.getDouble(0).toFloat()
                    translation[1] = t.getDouble(1).toFloat()
                    translation[2] = t.getDouble(2).toFloat()
                }
            }

            val posAcc = accessorsArr.getJSONObject(attrs.getInt("POSITION"))
            val vertexCount = posAcc.getInt("count")
            if (vertexCount <= 0 || vertexCount > 65535) continue

            val posData = readFloatAccessor(posAcc, bufferViewsArr, binSlice, 3)
            val normData = if (attrs.has("NORMAL")) {
                readFloatAccessor(accessorsArr.getJSONObject(attrs.getInt("NORMAL")), bufferViewsArr, binSlice, 3)
            } else {
                FloatArray(vertexCount * 3) { i -> if (i % 3 == 1) 1f else 0f }
            }

            val fallbackColor = resolveMaterialColor(prim.optInt("material", -1), materialsArr)
            val colData = if (attrs.has("COLOR_0")) {
                val cAcc = accessorsArr.getJSONObject(attrs.getInt("COLOR_0"))
                val comps = if (cAcc.getString("type") == "VEC4") 4 else 3
                val cType = cAcc.optInt("componentType", 5126)
                val bv = bufferViewsArr.getJSONObject(cAcc.getInt("bufferView"))
                val off = bv.optInt("byteOffset", 0) + cAcc.optInt("byteOffset", 0)
                val count = cAcc.getInt("count")
                val stride = bv.optInt("byteStride", 0)
                FloatArray(vertexCount * 4).also { out ->
                    when (cType) {
                        5121 -> { // UNSIGNED_BYTE normalized
                            val step = if (stride > 0) stride else comps
                            for (v in 0 until count) {
                                val base = off + v * step
                                out[v * 4] = (binSlice.get(base).toInt() and 0xFF) / 255f
                                out[v * 4 + 1] = (binSlice.get(base + 1).toInt() and 0xFF) / 255f
                                out[v * 4 + 2] = (binSlice.get(base + 2).toInt() and 0xFF) / 255f
                                out[v * 4 + 3] = if (comps == 4) (binSlice.get(base + 3).toInt() and 0xFF) / 255f else 1f
                            }
                        }
                        5123 -> { // UNSIGNED_SHORT normalized
                            val step = if (stride > 0) stride else comps * 2
                            for (v in 0 until count) {
                                val base = off + v * step
                                out[v * 4] = (binSlice.getShort(base).toInt() and 0xFFFF) / 65535f
                                out[v * 4 + 1] = (binSlice.getShort(base + 2).toInt() and 0xFFFF) / 65535f
                                out[v * 4 + 2] = (binSlice.getShort(base + 4).toInt() and 0xFFFF) / 65535f
                                out[v * 4 + 3] = if (comps == 4) (binSlice.getShort(base + 6).toInt() and 0xFFFF) / 65535f else 1f
                            }
                        }
                        else -> { // FLOAT (5126)
                            val raw = readFloatAccessor(cAcc, bufferViewsArr, binSlice, comps)
                            for (v in 0 until vertexCount) {
                                out[v * 4] = raw[v * comps]
                                out[v * 4 + 1] = raw[v * comps + 1]
                                out[v * 4 + 2] = raw[v * comps + 2]
                                out[v * 4 + 3] = if (comps == 4) raw[v * comps + 3] else 1f
                            }
                        }
                    }
                }
            } else {
                FloatArray(vertexCount * 4).also { out ->
                    for (v in 0 until vertexCount) {
                        out[v * 4] = fallbackColor[0]
                        out[v * 4 + 1] = fallbackColor[1]
                        out[v * 4 + 2] = fallbackColor[2]
                        out[v * 4 + 3] = fallbackColor[3]
                    }
                }
            }

            val interleaved = FloatArray(vertexCount * Mesh.FLOATS_PER_VERTEX)
            for (v in 0 until vertexCount) {
                val o = v * Mesh.FLOATS_PER_VERTEX
                interleaved[o] = posData[v * 3]
                interleaved[o + 1] = posData[v * 3 + 1]
                interleaved[o + 2] = posData[v * 3 + 2]
                interleaved[o + 3] = normData[v * 3]
                interleaved[o + 4] = normData[v * 3 + 1]
                interleaved[o + 5] = normData[v * 3 + 2]
                interleaved[o + 6] = colData[v * 4]
                interleaved[o + 7] = colData[v * 4 + 1]
                interleaved[o + 8] = colData[v * 4 + 2]
                interleaved[o + 9] = colData[v * 4 + 3]
            }

            val indices = if (prim.has("indices")) {
                readIndexAccessor(accessorsArr.getJSONObject(prim.getInt("indices")), bufferViewsArr, binSlice)
            } else {
                ShortArray(vertexCount) { it.toShort() }
            }
            if (indices.isEmpty()) continue

            parsedNodes.add(ParsedGlbNode(name, interleaved, indices, translation))
        }

        return if (parsedNodes.isEmpty()) null else ParsedGlb(parsedNodes)
    }

    private fun buildCarModel(parsed: ParsedGlb): GlbCarModel {
        val byName = HashMap<String, ParsedGlbNode>(parsed.nodes.size)
        for (n in parsed.nodes) byName[n.name] = n

        fun meshFor(name: String): IndexedMesh? =
            byName[name]?.let { IndexedMesh(it.vertices, it.indices) }

        val wheelNames = listOf("wheel_fl", "wheel_fr", "wheel_rl", "wheel_rr")
        val wheels = ArrayList<GlbWheelPart>(4)
        for (wn in wheelNames) {
            val tireNode = byName["${wn}_tire"]
            val rimNode = byName["${wn}_rim"]
            val ref = tireNode ?: rimNode ?: continue
            wheels.add(
                GlbWheelPart(
                    name = wn,
                    tireMesh = tireNode?.let { IndexedMesh(it.vertices, it.indices) },
                    rimMesh = rimNode?.let { IndexedMesh(it.vertices, it.indices) },
                    pivotX = ref.translation[0],
                    pivotY = ref.translation[1],
                    pivotZ = ref.translation[2],
                    isFront = wn.startsWith("wheel_f"),
                ),
            )
        }

        return GlbCarModel(
            body = meshFor("body"),
            chassisTrim = meshFor("chassis_trim"),
            taillights = meshFor("taillights"),
            headlights = meshFor("headlights"),
            wheels = wheels,
        )
    }

    private fun resolveMaterialColor(materialIndex: Int, materials: JSONArray?): FloatArray {
        if (materialIndex < 0 || materials == null || materialIndex >= materials.length()) {
            return floatArrayOf(1f, 1f, 1f, 1f)
        }
        val mat = materials.optJSONObject(materialIndex) ?: return floatArrayOf(1f, 1f, 1f, 1f)
        val pbr = mat.optJSONObject("pbrMetallicRoughness")
        val bc = pbr?.optJSONArray("baseColorFactor")
        if (bc != null && bc.length() >= 4) {
            return floatArrayOf(
                bc.getDouble(0).toFloat(),
                bc.getDouble(1).toFloat(),
                bc.getDouble(2).toFloat(),
                bc.getDouble(3).toFloat(),
            )
        }
        return floatArrayOf(1f, 1f, 1f, 1f)
    }

    private fun readFloatAccessor(
        acc: JSONObject,
        bufferViews: JSONArray,
        bin: ByteBuffer,
        numComponents: Int,
    ): FloatArray {
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val count = acc.getInt("count")
        val stride = bv.optInt("byteStride", 0)
        val elemSize = numComponents * 4
        val step = if (stride > 0) stride else elemSize
        val out = FloatArray(count * numComponents)
        for (i in 0 until count) {
            val base = offset + i * step
            for (c in 0 until numComponents) {
                out[i * numComponents + c] = bin.getFloat(base + c * 4)
            }
        }
        return out
    }

    private fun readIndexAccessor(
        acc: JSONObject,
        bufferViews: JSONArray,
        bin: ByteBuffer,
    ): ShortArray {
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val offset = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
        val count = acc.getInt("count")
        val ctype = acc.getInt("componentType")
        val out = ShortArray(count)
        when (ctype) {
            5123 -> { // UNSIGNED_SHORT
                for (i in 0 until count) {
                    out[i] = bin.getShort(offset + i * 2)
                }
            }
            5121 -> { // UNSIGNED_BYTE
                for (i in 0 until count) {
                    out[i] = (bin.get(offset + i).toInt() and 0xFF).toShort()
                }
            }
            5125 -> { // UNSIGNED_INT
                for (i in 0 until count) {
                    val v = bin.getInt(offset + i * 4)
                    if (v in 0..65535) {
                        out[i] = v.toShort()
                    }
                }
            }
            else -> return ShortArray(0)
        }
        return out
    }
}
