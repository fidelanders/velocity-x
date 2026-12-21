package com.example.engine.gl

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Allocation-free vertex writer for per-frame geometry (particles, flares, skid marks).
 * Uses the same 10-float vertex layout as [Mesh]: position, normal, rgba.
 */
class VertexBatch(maxVertices: Int) {
    val data = FloatArray(maxVertices * Mesh.FLOATS_PER_VERTEX)
    private val capacity = data.size
    var floatCount: Int = 0
        private set

    val vertexCount: Int get() = floatCount / Mesh.FLOATS_PER_VERTEX
    val isFull: Boolean get() = floatCount + 3 * Mesh.FLOATS_PER_VERTEX > capacity

    fun clear() {
        floatCount = 0
    }

    fun vertex(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float) {
        if (floatCount + Mesh.FLOATS_PER_VERTEX > capacity) return
        val i = floatCount
        data[i] = x
        data[i + 1] = y
        data[i + 2] = z
        data[i + 3] = 0f
        data[i + 4] = 1f
        data[i + 5] = 0f
        data[i + 6] = r
        data[i + 7] = g
        data[i + 8] = b
        data[i + 9] = a
        floatCount = i + Mesh.FLOATS_PER_VERTEX
    }

    /**
     * Soft round glow: a hexagon fan whose centre has alpha [a] and whose rim fades to 0,
     * facing the camera described by [rightX..upZ].
     */
    fun blob(
        cx: Float, cy: Float, cz: Float,
        size: Float,
        r: Float, g: Float, b: Float, a: Float,
        rightX: Float, rightY: Float, rightZ: Float,
        upX: Float, upY: Float, upZ: Float,
    ) {
        if (floatCount + HEX_VERTS * Mesh.FLOATS_PER_VERTEX > capacity) return
        for (k in 0 until 6) {
            val c0 = HEX_COS[k]
            val s0 = HEX_SIN[k]
            val c1 = HEX_COS[k + 1]
            val s1 = HEX_SIN[k + 1]
            vertex(cx, cy, cz, r, g, b, a)
            vertex(
                cx + (rightX * c0 + upX * s0) * size,
                cy + (rightY * c0 + upY * s0) * size,
                cz + (rightZ * c0 + upZ * s0) * size,
                r, g, b, 0f,
            )
            vertex(
                cx + (rightX * c1 + upX * s1) * size,
                cy + (rightY * c1 + upY * s1) * size,
                cz + (rightZ * c1 + upZ * s1) * size,
                r, g, b, 0f,
            )
        }
    }

    /** Camera-facing streak from tail (alpha 0) to head (alpha [a]). */
    fun streak(
        tailX: Float, tailY: Float, tailZ: Float,
        headX: Float, headY: Float, headZ: Float,
        width: Float,
        r: Float, g: Float, b: Float, a: Float,
        camX: Float, camY: Float, camZ: Float,
    ) {
        if (floatCount + 6 * Mesh.FLOATS_PER_VERTEX > capacity) return
        val dx = headX - tailX
        val dy = headY - tailY
        val dz = headZ - tailZ
        val tx = camX - (tailX + headX) * 0.5f
        val ty = camY - (tailY + headY) * 0.5f
        val tz = camZ - (tailZ + headZ) * 0.5f
        // side = dir x toCamera
        var sx = dy * tz - dz * ty
        var sy = dz * tx - dx * tz
        var sz = dx * ty - dy * tx
        val len = sqrt(sx * sx + sy * sy + sz * sz)
        if (len < 0.0001f) return
        val k = width * 0.5f / len
        sx *= k
        sy *= k
        sz *= k
        vertex(tailX - sx, tailY - sy, tailZ - sz, r, g, b, 0f)
        vertex(tailX + sx, tailY + sy, tailZ + sz, r, g, b, 0f)
        vertex(headX + sx, headY + sy, headZ + sz, r, g, b, a)
        vertex(tailX - sx, tailY - sy, tailZ - sz, r, g, b, 0f)
        vertex(headX + sx, headY + sy, headZ + sz, r, g, b, a)
        vertex(headX - sx, headY - sy, headZ - sz, r, g, b, a)
    }

    /** Flat quad lying on the ground between two points (skid mark segment). */
    fun groundSegment(
        x0: Float, z0: Float, x1: Float, z1: Float, y0: Float, y1: Float,
        width: Float, r: Float, g: Float, b: Float, a0: Float, a1: Float,
    ) {
        if (floatCount + 6 * Mesh.FLOATS_PER_VERTEX > capacity) return
        val dx = x1 - x0
        val dz = z1 - z0
        val len = sqrt(dx * dx + dz * dz)
        if (len < 0.001f) return
        val px = -dz / len * width * 0.5f
        val pz = dx / len * width * 0.5f
        vertex(x0 - px, y0, z0 - pz, r, g, b, a0)
        vertex(x0 + px, y0, z0 + pz, r, g, b, a0)
        vertex(x1 + px, y1, z1 + pz, r, g, b, a1)
        vertex(x0 - px, y0, z0 - pz, r, g, b, a0)
        vertex(x1 + px, y1, z1 + pz, r, g, b, a1)
        vertex(x1 - px, y1, z1 - pz, r, g, b, a1)
    }

    companion object {
        private const val HEX_VERTS = 18
        private val HEX_COS = FloatArray(7) { cos(it * PI.toFloat() / 3f) }
        private val HEX_SIN = FloatArray(7) { sin(it * PI.toFloat() / 3f) }
    }
}

/** A GL vertex buffer that is re-filled every frame from a [VertexBatch]. */
class DynamicMesh(maxVertices: Int) {
    private var vboId: Int = 0
    private val maxFloats = maxVertices * Mesh.FLOATS_PER_VERTEX
    private val staging: FloatBuffer = ByteBuffer.allocateDirect(maxFloats * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private var vertexCount: Int = 0

    init {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        vboId = ids[0]
        if (vboId != 0) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, maxFloats * 4, null, GLES20.GL_DYNAMIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
    }

    fun upload(batch: VertexBatch) {
        if (vboId == 0) return
        val count = batch.floatCount.coerceAtMost(maxFloats)
        vertexCount = count / Mesh.FLOATS_PER_VERTEX
        if (vertexCount == 0) return
        staging.clear()
        staging.put(batch.data, 0, count)
        staging.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, count * 4, staging)
    }

    fun draw(shader: ShaderProgram) {
        if (vboId == 0 || vertexCount == 0) return
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glEnableVertexAttribArray(shader.aPositionLoc)
        GLES20.glVertexAttribPointer(shader.aPositionLoc, 3, GLES20.GL_FLOAT, false, Mesh.STRIDE_BYTES, 0)
        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, Mesh.STRIDE_BYTES, 12)
        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 4, GLES20.GL_FLOAT, false, Mesh.STRIDE_BYTES, 24)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    fun dispose() {
        if (vboId != 0) {
            GLES20.glDeleteBuffers(1, intArrayOf(vboId), 0)
            vboId = 0
        }
    }
}
