package com.example.engine.gl

import android.opengl.GLES20
import com.example.engine.CarPreset
import com.example.engine.LocationTheme3D
import com.example.engine.SceneryStyle
import com.example.engine.TrackDefinition
import com.example.engine.TrackSample
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class Mesh(
    rawData: FloatArray,
    val vertexCount: Int,
) {
    private var vboId: Int = 0

    init {
        val fb = ByteBuffer.allocateDirect(rawData.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        fb.put(rawData)
        fb.position(0)

        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        if (ids[0] != 0) {
            vboId = ids[0]
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            GLES20.glBufferData(
                GLES20.GL_ARRAY_BUFFER,
                rawData.size * 4,
                fb,
                GLES20.GL_STATIC_DRAW,
            )
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
    }

    fun draw(shader: ShaderProgram) {
        if (vboId == 0 || vertexCount == 0) return

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)

        GLES20.glEnableVertexAttribArray(shader.aPositionLoc)
        GLES20.glVertexAttribPointer(shader.aPositionLoc, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, 0)

        GLES20.glEnableVertexAttribArray(shader.aNormalLoc)
        GLES20.glVertexAttribPointer(shader.aNormalLoc, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, 12)

        GLES20.glEnableVertexAttribArray(shader.aColorLoc)
        GLES20.glVertexAttribPointer(shader.aColorLoc, 4, GLES20.GL_FLOAT, false, STRIDE_BYTES, 24)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    fun dispose() {
        if (vboId != 0) {
            val ids = intArrayOf(vboId)
            GLES20.glDeleteBuffers(1, ids, 0)
            vboId = 0
        }
    }

    companion object {
        const val FLOATS_PER_VERTEX = 10
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
    }
}

class MeshBuilder(initialFloats: Int = 16384) {
    private var data = FloatArray(initialFloats)
    private var size = 0

    /** Added to vertex alpha; values above 0 mark the geometry as self-illuminated (see shader). */
    var emissive: Float = 0f

    fun build(): Mesh {
        val trimmed = data.copyOf(size)
        return Mesh(trimmed, size / Mesh.FLOATS_PER_VERTEX)
    }

    private fun ensureCapacity(extra: Int) {
        val needed = size + extra
        if (needed > data.size) {
            val nextCap = maxOf(needed, data.size * 2)
            data = data.copyOf(nextCap)
        }
    }

    fun addTriangle(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
    ) {
        pushVertex(x0, y0, z0, nx, ny, nz, r, g, b, a)
        pushVertex(x1, y1, z1, nx, ny, nz, r, g, b, a)
        pushVertex(x2, y2, z2, nx, ny, nz, r, g, b, a)
    }

    fun addQuad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
    ) {
        val ux = x1 - x0
        val uy = y1 - y0
        val uz = z1 - z0
        val vx = x3 - x0
        val vy = y3 - y0
        val vz = z3 - z0
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        nx /= len
        ny /= len
        nz /= len

        ensureCapacity(6 * Mesh.FLOATS_PER_VERTEX)
        pushVertex(x0, y0, z0, nx, ny, nz, r, g, b, a)
        pushVertex(x1, y1, z1, nx, ny, nz, r, g, b, a)
        pushVertex(x2, y2, z2, nx, ny, nz, r, g, b, a)
        pushVertex(x0, y0, z0, nx, ny, nz, r, g, b, a)
        pushVertex(x2, y2, z2, nx, ny, nz, r, g, b, a)
        pushVertex(x3, y3, z3, nx, ny, nz, r, g, b, a)
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        hx: Float, hy: Float, hz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f,
    ) {
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz
        addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a)
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.72f, g * 0.72f, b * 0.72f, a)
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.94f, g * 0.94f, b * 0.94f, a)
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.90f, g * 0.90f, b * 0.90f, a)
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.85f, g * 0.85f, b * 0.85f, a)
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.85f, g * 0.85f, b * 0.85f, a)
    }

    private fun pushVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float, a: Float,
    ) {
        ensureCapacity(Mesh.FLOATS_PER_VERTEX)
        val idx = size
        data[idx] = x
        data[idx + 1] = y
        data[idx + 2] = z
        data[idx + 3] = nx
        data[idx + 4] = ny
        data[idx + 5] = nz
        data[idx + 6] = r
        data[idx + 7] = g
        data[idx + 8] = b
        data[idx + 9] = a + emissive
        size = idx + Mesh.FLOATS_PER_VERTEX
    }

    companion object {
        const val GROUND_HALF_EXTENT = 1100f
        const val GROUND_GRID_SPACING = 55f

        fun buildSkyDomeMesh(atmosphere: Atmosphere): Mesh {
            val mb = MeshBuilder(4096)
            val top = atmosphere.skyTop
            val hor = atmosphere.skyHorizon
            val radius = 520f
            val height = 210f
            val segs = 28
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val x0 = sin(a0) * radius; val z0 = -cos(a0) * radius
                val x1 = sin(a1) * radius; val z1 = -cos(a1) * radius

                mb.addQuad(x1, -10f, z1, x0, -10f, z0, x0 * 0.85f, height * 0.45f, z0 * 0.85f, x1 * 0.85f, height * 0.45f, z1 * 0.85f, hor[0], hor[1], hor[2])
                mb.addQuad(x1 * 0.85f, height * 0.45f, z1 * 0.85f, x0 * 0.85f, height * 0.45f, z0 * 0.85f, 0f, height, 0f, 0f, height, 0f, top[0], top[1], top[2])
            }
            return mb.build()
        }

        fun buildTrackSurfaceMesh(track: TrackDefinition, fromIndex: Int = 0, toIndex: Int = track.samples.lastIndex): Mesh {
            val mb = MeshBuilder(98304)
            val samples = track.samples
            val theme = track.location.theme3D
            val asphalt = theme.asphaltColor
            val leftCurb = theme.leftCurbColor
            val rightCurb = theme.rightCurbColor
            val barrier = theme.barrierColor

            for (i in fromIndex until toIndex.coerceAtMost(samples.lastIndex)) {
                val a = samples[i]
                val b = samples[i + 1]
                val hw = a.roadHalfWidth

                addStripQuad(mb, a, b, -hw, hw, 0f, 0f, asphalt[0], asphalt[1], asphalt[2])
                addStripQuad(mb, a, b, -hw * 0.62f, -hw * 0.42f, 0.01f, 0.01f, asphalt[0] * 0.86f, asphalt[1] * 0.86f, asphalt[2] * 0.86f)
                addStripQuad(mb, a, b, hw * 0.42f, hw * 0.62f, 0.01f, 0.01f, asphalt[0] * 0.86f, asphalt[1] * 0.86f, asphalt[2] * 0.86f)

                val isStripe = ((i / 2) % 2 == 0)
                if (isStripe) {
                    addStripQuad(mb, a, b, -hw, -hw + 0.60f, 0.02f, 0.02f, leftCurb[0], leftCurb[1], leftCurb[2])
                    addStripQuad(mb, a, b, hw - 0.60f, hw, 0.02f, 0.02f, rightCurb[0], rightCurb[1], rightCurb[2])
                } else {
                    addStripQuad(mb, a, b, -hw, -hw + 0.60f, 0.02f, 0.02f, 0.94f, 0.95f, 0.97f)
                    addStripQuad(mb, a, b, hw - 0.60f, hw, 0.02f, 0.02f, 0.94f, 0.95f, 0.97f)
                }

                if ((i / 2) % 4 < 2) {
                    addStripQuad(mb, a, b, -0.15f, 0.15f, 0.025f, 0.025f, 0.98f, 0.84f, 0.18f)
                    addStripQuad(mb, a, b, -hw * 0.45f - 0.09f, -hw * 0.45f + 0.09f, 0.022f, 0.022f, 0.94f, 0.96f, 0.98f)
                    addStripQuad(mb, a, b, hw * 0.45f - 0.09f, hw * 0.45f + 0.09f, 0.022f, 0.022f, 0.94f, 0.96f, 0.98f)
                }

                addBarrierWall(mb, a, b, -hw - 0.38f, -hw, 0f, 0.95f, barrier[0], barrier[1], barrier[2])
                addBarrierWall(mb, a, b, hw, hw + 0.38f, 0f, 0.95f, barrier[0], barrier[1], barrier[2])
                addBarrierWall(mb, a, b, -hw - 0.42f, hw + 0.42f, -0.75f, 0f, barrier[0] * 0.65f, barrier[1] * 0.65f, barrier[2] * 0.65f)

                when (theme.sceneryStyle) {
                    SceneryStyle.LAGOS_COASTAL -> {
                        val shore = theme.shoreColor!!
                        val ocean = theme.waterColor!!
                        addFlatRibbon(mb, a, b, -hw - 24f, -hw - 0.38f, -0.25f, 0.16f, 0.52f, 0.22f)
                        addFlatRibbon(mb, a, b, hw + 0.38f, hw + 14.5f, -1.55f, shore[0], shore[1], shore[2])
                        if ((i / 2) % 3 != 0) {
                            addFlatRibbon(mb, a, b, hw + 14.0f, hw + 17.5f, -1.50f, 0.90f, 0.96f, 0.99f)
                        }
                        addFlatRibbon(mb, a, b, hw + 16.5f, hw + 185f, -1.70f, ocean[0], ocean[1], ocean[2])
                    }
                    SceneryStyle.MONACO_HARBOR -> {
                        val quay = theme.shoreColor!!
                        val med = theme.waterColor!!
                        addFlatRibbon(mb, a, b, hw + 0.38f, hw + 9.0f, -0.2f, quay[0], quay[1], quay[2])
                        addFlatRibbon(mb, a, b, hw + 9.0f, hw + 175f, -1.6f, med[0], med[1], med[2])
                        addFlatRibbon(mb, a, b, -hw - 22f, -hw - 0.38f, 0.35f, 0.38f, 0.46f, 0.32f)
                    }
                    SceneryStyle.TOKYO_BAY -> {
                        val bay = theme.waterColor!!
                        addFlatRibbon(mb, a, b, hw + 10f, hw + 170f, -2.2f, bay[0], bay[1], bay[2])
                        addFlatRibbon(mb, a, b, -hw - 170f, -hw - 10f, -2.2f, bay[0], bay[1], bay[2])
                    }
                    SceneryStyle.DUBAI_BOULEVARD -> {
                        addFlatRibbon(mb, a, b, -hw - 55f, -hw - 0.38f, -0.35f, 0.78f, 0.64f, 0.44f)
                        addFlatRibbon(mb, a, b, hw + 0.38f, hw + 55f, -0.35f, 0.78f, 0.64f, 0.44f)
                    }
                }
            }

            val startIdx = (18f / track.segmentLength).toInt()
            val finishIdx = (track.finishDistance / track.segmentLength).toInt()
            if (startIdx in fromIndex until toIndex) {
                addFinishLineStripes(mb, track.sampleAtDistance(18f), isFinish = false)
            }
            if (finishIdx in fromIndex until toIndex) {
                addFinishLineStripes(mb, track.sampleAtDistance(track.finishDistance), isFinish = true)
            }
            return mb.build()
        }

        fun buildLocationSceneryMesh(track: TrackDefinition, fromIndex: Int = 0, toIndex: Int = track.samples.lastIndex): Mesh {
            val mb = MeshBuilder(65536)
            val samples = track.samples
            val theme = track.location.theme3D
            val leftNeon = theme.leftNeonColor
            val rightNeon = theme.rightNeonColor
            val towerBase = theme.towerBaseColor
            val towerWin = theme.towerWindowColor
            val accentA = theme.towerAccentA
            val accentB = theme.towerAccentB

            for (i in fromIndex until toIndex.coerceAtMost(samples.lastIndex)) {
                val a = samples[i]
                val b = samples[i + 1]
                val hw = a.roadHalfWidth

                mb.emissive = 1.1f
                addStripQuad(mb, a, b, -hw - 0.24f, -hw - 0.05f, 0.97f, 0.97f, leftNeon[0], leftNeon[1], leftNeon[2])
                addStripQuad(mb, a, b, hw + 0.05f, hw + 0.24f, 0.97f, 0.97f, rightNeon[0], rightNeon[1], rightNeon[2])
                mb.emissive = 0f

                if (i > 0 && i % 16 == 0 && a.distance < track.finishDistance - 15f) {
                    val leftX = a.x - a.rightX * (hw + 0.85f)
                    val leftZ = a.z - a.rightZ * (hw + 0.85f)
                    val rightX = a.x + a.rightX * (hw + 0.85f)
                    val rightZ = a.z + a.rightZ * (hw + 0.85f)

                    mb.addBox(leftX, a.y + 3.4f, leftZ, 0.16f, 3.4f, 0.16f, 0.66f, 0.70f, 0.76f)
                    mb.addBox(rightX, a.y + 3.4f, rightZ, 0.16f, 3.4f, 0.16f, 0.66f, 0.70f, 0.76f)
                    mb.emissive = 1.3f
                    mb.addBox(leftX + a.rightX * 0.9f, a.y + 6.7f, leftZ + a.rightZ * 0.9f, 0.95f, 0.12f, 0.22f, 0.95f, 0.95f, 0.85f)
                    mb.addBox(rightX - a.rightX * 0.9f, a.y + 6.7f, rightZ - a.rightZ * 0.9f, 0.95f, 0.12f, 0.22f, 0.95f, 0.95f, 0.85f)
                    mb.emissive = 0f

                    when (theme.sceneryStyle) {
                        SceneryStyle.LAGOS_COASTAL -> {
                            val palmX = a.x - a.rightX * (hw + 4.8f)
                            val palmZ = a.z - a.rightZ * (hw + 4.8f)
                            addPalmTree(mb, palmX, a.y - 0.2f, palmZ)

                            if (i % 32 == 0) {
                                val beachPalmX = a.x + a.rightX * (hw + 7.0f)
                                val beachPalmZ = a.z + a.rightZ * (hw + 7.0f)
                                addPalmTree(mb, beachPalmX, a.y - 1.5f, beachPalmZ)

                                val tx = a.x - a.rightX * (38f + ((i / 2) % 5) * 9f)
                                val tz = a.z - a.rightZ * (38f + ((i / 2) % 5) * 9f)
                                val th = 24f + ((i / 2) % 4) * 12f
                                addSkyscraper(mb, tx, -2f, tz, 5.2f, th, towerBase, towerWin, if (i % 64 == 0) accentA else accentB)
                            }

                            if (i % 256 == 192) {
                                addSuspensionBridgeTower(mb, a, hw, accentB, accentA)
                            }
                        }
                        SceneryStyle.TOKYO_BAY -> {
                            if (i % 32 == 0) {
                                addSkylinePair(mb, a, hw, i / 2, towerBase, towerWin, accentA, accentB)
                            }
                            if (i % 48 == 0) {
                                addHighwaySignGantry(mb, a, hw, accentA)
                            }
                            if (i % 256 == 208) {
                                addSuspensionBridgeTower(mb, a, hw, accentA, accentB)
                            }
                        }
                        SceneryStyle.MONACO_HARBOR -> {
                            if (i % 32 == 0) {
                                val bx = a.x - a.rightX * (26f + ((i / 2) % 3) * 7f)
                                val bz = a.z - a.rightZ * (26f + ((i / 2) % 3) * 7f)
                                val bh = 14f + ((i / 2) % 4) * 5f
                                addSkyscraper(mb, bx, -1f, bz, 6.0f, bh, towerBase, towerWin, accentA)

                                val yx = a.x + a.rightX * (hw + 22f + ((i / 2) % 3) * 9f)
                                val yz = a.z + a.rightZ * (hw + 22f + ((i / 2) % 3) * 9f)
                                addLuxuryYacht(mb, yx, -1.2f, yz)
                            }
                        }
                        SceneryStyle.DUBAI_BOULEVARD -> {
                            if (i % 32 == 0) {
                                addSkylinePair(mb, a, hw, i / 2, towerBase, towerWin, accentA, accentB, tallScale = 1.65f)
                            }
                            if (i % 48 == 0) {
                                addHighwaySignGantry(mb, a, hw, accentA)
                            }
                        }
                    }
                }
            }

            val startIdx = (18f / track.segmentLength).toInt()
            val finishIdx = (track.finishDistance / track.segmentLength).toInt()
            if (startIdx in fromIndex until toIndex) {
                mb.emissive = 0.8f
                addGantryArch(mb, track.sampleAtDistance(18f), 0.12f, 0.78f, 0.96f)
                mb.emissive = 0f
            }
            if (finishIdx in fromIndex until toIndex) {
                mb.emissive = 0.8f
                addGantryArch(mb, track.sampleAtDistance(track.finishDistance), 1.0f, 0.76f, 0.08f)
                mb.emissive = 0f
            }

            return mb.build()
        }

        /** Ground plane + grid centred on the origin; the renderer re-centres it on the camera each frame. */
        fun buildGroundGridMesh(theme: LocationTheme3D): Mesh {
            val mb = MeshBuilder(32768)
            val g = theme.groundColor
            val grid = theme.gridColor
            val half = GROUND_HALF_EXTENT
            mb.addQuad(
                -half, -2.5f, half,
                half, -2.5f, half,
                half, -2.5f, -half,
                -half, -2.5f, -half,
                g[0], g[1], g[2],
            )
            val cells = (half / GROUND_GRID_SPACING).toInt()
            for (k in -cells..cells) {
                val c = k * GROUND_GRID_SPACING
                mb.addQuad(-half, -2.42f, c + 0.18f, half, -2.42f, c + 0.18f, half, -2.42f, c - 0.18f, -half, -2.42f, c - 0.18f, grid[0], grid[1], grid[2])
                mb.addQuad(c - 0.18f, -2.42f, half, c + 0.18f, -2.42f, half, c + 0.18f, -2.42f, -half, c - 0.18f, -2.42f, -half, grid[0], grid[1], grid[2])
            }
            return mb.build()
        }

        fun buildSupercarChassisMesh(carPreset: CarPreset): Mesh {
            val mb = MeshBuilder(16384)
            val body = carPreset.bodyColorRgb
            val trim = carPreset.trimColorRgb

            mb.addBox(0f, 0.48f, 0f, 1.02f, 0.22f, 2.18f, body[0], body[1], body[2])
            mb.addBox(-0.98f, 0.56f, -1.28f, 0.14f, 0.18f, 0.56f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            mb.addBox(0.98f, 0.56f, -1.28f, 0.14f, 0.18f, 0.56f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            mb.addBox(-1.00f, 0.62f, 1.24f, 0.16f, 0.22f, 0.68f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            mb.addBox(1.00f, 0.62f, 1.24f, 0.16f, 0.22f, 0.68f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)

            mb.addBox(0f, 0.42f, -1.78f, 0.92f, 0.14f, 0.56f, body[0] * 0.92f, body[1] * 0.92f, body[2] * 0.92f)
            mb.addBox(0f, 0.23f, -2.08f, 1.06f, 0.05f, 0.36f, 0.08f, 0.09f, 0.12f)

            mb.addBox(0f, 0.64f, -1.15f, 0.46f, 0.03f, 0.68f, 0.10f, 0.11f, 0.14f)
            mb.addBox(-0.18f, 0.71f, -0.40f, 0.09f, 0.02f, 1.65f, trim[0], trim[1], trim[2])
            mb.addBox(0.18f, 0.71f, -0.40f, 0.09f, 0.02f, 1.65f, trim[0], trim[1], trim[2])

            if (carPreset.hasSuperchargerBlower) {
                mb.addBox(0f, 0.80f, -1.10f, 0.24f, 0.15f, 0.38f, 0.82f, 0.86f, 0.92f)
                mb.addBox(0f, 0.88f, -1.38f, 0.20f, 0.08f, 0.12f, 0.92f, 0.18f, 0.22f)
            }

            mb.addBox(-1.04f, 0.27f, 0f, 0.06f, 0.06f, 1.56f, trim[0], trim[1], trim[2])
            mb.addBox(1.04f, 0.27f, 0f, 0.06f, 0.06f, 1.56f, trim[0], trim[1], trim[2])
            mb.addBox(-0.88f, 0.78f, -0.42f, 0.12f, 0.05f, 0.09f, body[0], body[1], body[2])
            mb.addBox(0.88f, 0.78f, -0.42f, 0.12f, 0.05f, 0.09f, body[0], body[1], body[2])

            mb.addBox(0f, 0.86f, 0.08f, 0.68f, 0.22f, 0.96f, 0.08f, 0.12f, 0.18f)
            mb.addBox(0f, 1.09f, 0.22f, 0.44f, 0.04f, 0.50f, body[0], body[1], body[2])

            mb.addBox(-0.58f, 0.94f, 1.88f, 0.05f, 0.26f, 0.14f, 0.09f, 0.10f, 0.13f)
            mb.addBox(0.58f, 0.94f, 1.88f, 0.05f, 0.26f, 0.14f, 0.09f, 0.10f, 0.13f)
            mb.addBox(0f, 1.18f, 1.92f, 1.10f, 0.045f, 0.26f, 0.08f, 0.09f, 0.12f)
            mb.addBox(-1.10f, 1.17f, 1.92f, 0.03f, 0.13f, 0.30f, trim[0], trim[1], trim[2])
            mb.addBox(1.10f, 1.17f, 1.92f, 0.03f, 0.13f, 0.30f, trim[0], trim[1], trim[2])

            mb.emissive = 1.6f
            mb.addBox(-0.68f, 0.46f, -2.30f, 0.18f, 0.06f, 0.04f, 0.96f, 0.98f, 1.0f)
            mb.addBox(0.68f, 0.46f, -2.30f, 0.18f, 0.06f, 0.04f, 0.96f, 0.98f, 1.0f)
            mb.emissive = 0f
            mb.addBox(0f, 0.26f, 2.18f, 0.88f, 0.09f, 0.12f, 0.07f, 0.08f, 0.10f)
            mb.addBox(-0.46f, 0.28f, 2.24f, 0.11f, 0.08f, 0.14f, 0.78f, 0.82f, 0.88f)
            mb.addBox(0.46f, 0.28f, 2.24f, 0.11f, 0.08f, 0.14f, 0.78f, 0.82f, 0.88f)
            return mb.build()
        }

        fun buildExhaustFlameMesh(): Mesh {
            val mb = MeshBuilder(2048)
            mb.addBox(-0.46f, 0.28f, 2.68f, 0.12f, 0.10f, 0.46f, 0.15f, 0.88f, 1.0f)
            mb.addBox(0.46f, 0.28f, 2.68f, 0.12f, 0.10f, 0.46f, 0.15f, 0.88f, 1.0f)
            mb.addBox(-0.46f, 0.28f, 3.06f, 0.06f, 0.06f, 0.28f, 0.85f, 0.96f, 1.0f)
            mb.addBox(0.46f, 0.28f, 3.06f, 0.06f, 0.06f, 0.28f, 0.85f, 0.96f, 1.0f)
            return mb.build()
        }

        fun buildCrashSparkMesh(): Mesh {
            val mb = MeshBuilder(4096)
            val shards = arrayOf(
                floatArrayOf(-1.1f, 0.6f, -1.6f),
                floatArrayOf(1.1f, 0.7f, -1.5f),
                floatArrayOf(-0.8f, 1.1f, -0.4f),
                floatArrayOf(0.9f, 1.0f, -0.5f),
                floatArrayOf(0.0f, 1.2f, -1.9f),
                floatArrayOf(-1.2f, 0.5f, 0.9f),
                floatArrayOf(1.2f, 0.5f, 0.9f),
            )
            for (s in shards) {
                mb.addBox(s[0], s[1], s[2], 0.10f, 0.10f, 0.22f, 1.0f, 0.72f, 0.12f)
            }
            return mb.build()
        }

        fun buildTrafficCarMesh(): Mesh {
            val mb = MeshBuilder(4096)
            mb.addBox(0f, 0.52f, 0f, 0.92f, 0.26f, 2.02f, 0.95f, 0.95f, 0.95f)
            mb.addBox(0f, 0.92f, 0.10f, 0.72f, 0.22f, 1.05f, 0.18f, 0.22f, 0.28f)
            mb.addBox(0f, 1.15f, 0.12f, 0.60f, 0.04f, 0.82f, 0.90f, 0.90f, 0.90f)
            mb.addBox(0f, 0.28f, -1.98f, 0.90f, 0.08f, 0.12f, 0.18f, 0.18f, 0.22f)
            mb.addBox(0f, 0.28f, 1.98f, 0.90f, 0.08f, 0.12f, 0.18f, 0.18f, 0.22f)
            return mb.build()
        }

        fun buildTrafficTaillightMesh(): Mesh {
            val mb = MeshBuilder(1024)
            mb.addBox(-0.62f, 0.56f, 2.04f, 0.22f, 0.07f, 0.04f, 1.0f, 0.16f, 0.22f)
            mb.addBox(0.62f, 0.56f, 2.04f, 0.22f, 0.07f, 0.04f, 1.0f, 0.16f, 0.22f)
            return mb.build()
        }

        fun buildTaillightMesh(): Mesh {
            val mb = MeshBuilder(512)
            mb.addBox(0f, 0.56f, 2.20f, 0.84f, 0.05f, 0.05f, 1.0f, 0.16f, 0.28f)
            return mb.build()
        }

        fun buildWheelMesh(): Mesh {
            val mb = MeshBuilder(4096)
            val radius = 0.36f
            val rimRadius = 0.22f
            val halfWidth = 0.16f
            val segments = 12

            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
                val y0 = sin(a0) * radius
                val z0 = cos(a0) * radius
                val y1 = sin(a1) * radius
                val z1 = cos(a1) * radius

                mb.addQuad(-halfWidth, y0, z0, halfWidth, y0, z0, halfWidth, y1, z1, -halfWidth, y1, z1, 0.10f, 0.11f, 0.14f)
                val ry0 = sin(a0) * rimRadius
                val rz0 = cos(a0) * rimRadius
                val ry1 = sin(a1) * rimRadius
                val rz1 = cos(a1) * rimRadius
                mb.addQuad(halfWidth, y0, z0, halfWidth, ry0, rz0, halfWidth, ry1, rz1, halfWidth, y1, z1, 0.14f, 0.16f, 0.20f)
                mb.addQuad(-halfWidth, ry0, rz0, -halfWidth, y0, z0, -halfWidth, y1, z1, -halfWidth, ry1, rz1, 0.14f, 0.16f, 0.20f)

                val isSpoke = (i % 2 == 0)
                val rr = if (isSpoke) 0.82f else 0.22f
                val rg = if (isSpoke) 0.86f else 0.26f
                val rb = if (isSpoke) 0.92f else 0.32f
                mb.addTriangle(halfWidth + 0.005f, 0f, 0f, halfWidth + 0.005f, ry0, rz0, halfWidth + 0.005f, ry1, rz1, 1f, 0f, 0f, rr, rg, rb)
                mb.addTriangle(-halfWidth - 0.005f, 0f, 0f, -halfWidth - 0.005f, ry1, rz1, -halfWidth - 0.005f, ry0, rz0, -1f, 0f, 0f, rr, rg, rb)
            }
            return mb.build()
        }

        private fun addSkyscraper(
            mb: MeshBuilder,
            x: Float,
            baseY: Float,
            z: Float,
            halfWidth: Float,
            height: Float,
            wallColor: FloatArray,
            windowColor: FloatArray,
            crownColor: FloatArray,
        ) {
            mb.addBox(x, baseY + height * 0.5f, z, halfWidth, height * 0.5f, halfWidth, wallColor[0], wallColor[1], wallColor[2])
            mb.emissive = 0.75f
            mb.addBox(x, baseY + height * 0.55f, z, halfWidth + 0.12f, height * 0.34f, halfWidth * 0.72f, windowColor[0], windowColor[1], windowColor[2])
            mb.addBox(x, baseY + height * 0.55f, z, halfWidth * 0.72f, height * 0.34f, halfWidth + 0.12f, windowColor[0], windowColor[1], windowColor[2])
            mb.emissive = 1.2f
            mb.addBox(x, baseY + height - 0.45f, z, halfWidth + 0.2f, 0.45f, halfWidth + 0.2f, crownColor[0], crownColor[1], crownColor[2])
            mb.emissive = 0f
        }

        private fun addHighwaySignGantry(mb: MeshBuilder, s: TrackSample, hw: Float, accent: FloatArray) {
            val lx = s.x - s.rightX * (hw + 0.8f)
            val lz = s.z - s.rightZ * (hw + 0.8f)
            val rx = s.x + s.rightX * (hw + 0.8f)
            val rz = s.z + s.rightZ * (hw + 0.8f)
            mb.addBox(lx, s.y + 3.6f, lz, 0.24f, 3.6f, 0.24f, 0.62f, 0.66f, 0.72f)
            mb.addBox(rx, s.y + 3.6f, rz, 0.24f, 3.6f, 0.24f, 0.62f, 0.66f, 0.72f)
            mb.addQuad(lx, s.y + 6.3f, lz, rx, s.y + 6.3f, rz, rx, s.y + 7.2f, rz, lx, s.y + 7.2f, lz, 0.10f, 0.38f, 0.24f)
            mb.emissive = 0.9f
            mb.addQuad(rx, s.y + 6.3f, rz, lx, s.y + 6.3f, lz, lx, s.y + 7.2f, lz, rx, s.y + 7.2f, rz, accent[0], accent[1], accent[2])
            mb.emissive = 0f
        }

        private fun addPalmTree(mb: MeshBuilder, x: Float, baseY: Float, z: Float) {
            mb.addBox(x, baseY + 2.9f, z, 0.22f, 2.9f, 0.22f, 0.46f, 0.32f, 0.20f)
            mb.addBox(x, baseY + 5.8f, z, 2.3f, 0.24f, 0.58f, 0.12f, 0.62f, 0.26f)
            mb.addBox(x, baseY + 5.8f, z, 0.58f, 0.24f, 2.3f, 0.14f, 0.68f, 0.28f)
            mb.addBox(x, baseY + 6.2f, z, 1.35f, 0.24f, 1.35f, 0.18f, 0.74f, 0.34f)
        }

        private fun addLuxuryYacht(mb: MeshBuilder, x: Float, y: Float, z: Float) {
            mb.addBox(x, y + 0.55f, z, 1.8f, 0.55f, 6.2f, 0.97f, 0.98f, 1.0f)
            mb.addBox(x, y + 1.45f, z, 1.35f, 0.45f, 3.2f, 0.20f, 0.32f, 0.48f)
            mb.addBox(x, y + 1.12f, z, 1.85f, 0.08f, 6.0f, 0.94f, 0.76f, 0.24f)
        }

        private fun addSuspensionBridgeTower(
            mb: MeshBuilder,
            s: TrackSample,
            hw: Float,
            accentLeft: FloatArray,
            accentRight: FloatArray,
        ) {
            val lx = s.x - s.rightX * (hw + 1.3f)
            val lz = s.z - s.rightZ * (hw + 1.3f)
            val rx = s.x + s.rightX * (hw + 1.3f)
            val rz = s.z + s.rightZ * (hw + 1.3f)

            mb.addBox(lx, s.y + 14f, lz, 0.70f, 14f, 0.70f, 0.84f, 0.86f, 0.90f)
            mb.addBox(rx, s.y + 14f, rz, 0.70f, 14f, 0.70f, 0.84f, 0.86f, 0.90f)
            mb.emissive = 1.4f
            mb.addBox(lx, s.y + 27.5f, lz, 0.78f, 0.95f, 0.78f, accentLeft[0], accentLeft[1], accentLeft[2])
            mb.addBox(rx, s.y + 27.5f, rz, 0.78f, 0.95f, 0.78f, accentRight[0], accentRight[1], accentRight[2])
            mb.emissive = 0f
            mb.addQuad(lx, s.y + 22f, lz, rx, s.y + 22f, rz, rx, s.y + 23.4f, rz, lx, s.y + 23.4f, lz, 0.90f, 0.92f, 0.96f)

            val cableOffsets = floatArrayOf(18f, 34f, -18f, -34f)
            for (dz in cableOffsets) {
                val txL = lx + s.tangentX * dz; val tzL = lz + s.tangentZ * dz
                val txR = rx + s.tangentX * dz; val tzR = rz + s.tangentZ * dz
                mb.addQuad(lx, s.y + 25.5f, lz, lx + 0.14f, s.y + 25.5f, lz, txL + 0.14f, s.y + 0.8f, tzL, txL, s.y + 0.8f, tzL, 0.86f, 0.90f, 0.95f)
                mb.addQuad(rx, s.y + 25.5f, rz, rx + 0.14f, s.y + 25.5f, rz, txR + 0.14f, s.y + 0.8f, tzR, txR, s.y + 0.8f, tzR, 0.86f, 0.90f, 0.95f)
            }
        }

        private fun addSkylinePair(
            mb: MeshBuilder,
            a: TrackSample,
            hw: Float,
            i: Int,
            towerBase: FloatArray,
            towerWin: FloatArray,
            accentA: FloatArray,
            accentB: FloatArray,
            tallScale: Float = 1.0f,
        ) {
            val towerLeftX = a.x - a.rightX * (hw + 32f + (i % 5) * 9f)
            val towerLeftZ = a.z - a.rightZ * (hw + 32f + (i % 5) * 9f)
            val h1 = (22f + (i % 4) * 11f) * tallScale
            addSkyscraper(mb, towerLeftX, -3f, towerLeftZ, 5.0f, h1, towerBase, towerWin, accentA)

            val towerRightX = a.x + a.rightX * (hw + 34f + ((i + 2) % 5) * 8f)
            val towerRightZ = a.z + a.rightZ * (hw + 34f + ((i + 2) % 5) * 8f)
            val h2 = (26f + ((i + 1) % 4) * 10f) * tallScale
            addSkyscraper(mb, towerRightX, -3f, towerRightZ, 5.2f, h2, towerBase, towerWin, accentB)
        }

        private fun addFlatRibbon(
            mb: MeshBuilder,
            a: TrackSample,
            b: TrackSample,
            leftOffset: Float,
            rightOffset: Float,
            yOffset: Float,
            r: Float,
            g: Float,
            bCol: Float,
        ) {
            addStripQuad(mb, a, b, leftOffset, rightOffset, yOffset, yOffset, r, g, bCol)
        }

        private fun addStripQuad(
            mb: MeshBuilder,
            a: TrackSample,
            b: TrackSample,
            leftOffset: Float,
            rightOffset: Float,
            yOffA: Float,
            yOffB: Float,
            r: Float,
            g: Float,
            bCol: Float,
        ) {
            val ax0 = a.x + a.rightX * leftOffset
            val az0 = a.z + a.rightZ * leftOffset
            val ax1 = a.x + a.rightX * rightOffset
            val az1 = a.z + a.rightZ * rightOffset

            val bx0 = b.x + b.rightX * leftOffset
            val bz0 = b.z + b.rightZ * leftOffset
            val bx1 = b.x + b.rightX * rightOffset
            val bz1 = b.z + b.rightZ * rightOffset

            mb.addQuad(
                ax0, a.y + yOffA, az0,
                ax1, a.y + yOffA, az1,
                bx1, b.y + yOffB, bz1,
                bx0, b.y + yOffB, bz0,
                r, g, bCol,
            )
        }

        private fun addBarrierWall(
            mb: MeshBuilder,
            a: TrackSample,
            b: TrackSample,
            innerOffset: Float,
            outerOffset: Float,
            bottomY: Float,
            topY: Float,
            r: Float,
            g: Float,
            bCol: Float,
        ) {
            val axIn = a.x + a.rightX * innerOffset
            val azIn = a.z + a.rightZ * innerOffset
            val axOut = a.x + a.rightX * outerOffset
            val azOut = a.z + a.rightZ * outerOffset

            val bxIn = b.x + b.rightX * innerOffset
            val bzIn = b.z + b.rightZ * innerOffset
            val bxOut = b.x + b.rightX * outerOffset
            val bzOut = b.z + b.rightZ * outerOffset

            mb.addQuad(axIn, a.y + topY, azIn, axOut, a.y + topY, azOut, bxOut, b.y + topY, bzOut, bxIn, b.y + topY, bzIn, r, g, bCol)
            mb.addQuad(axIn, a.y + bottomY, azIn, axIn, a.y + topY, azIn, bxIn, b.y + topY, bzIn, bxIn, b.y + bottomY, bzIn, r * 0.88f, g * 0.88f, bCol * 0.88f)
            mb.addQuad(axOut, a.y + topY, azOut, axOut, a.y + bottomY, azOut, bxOut, b.y + bottomY, bzOut, bxOut, b.y + topY, bzOut, r * 0.78f, g * 0.78f, bCol * 0.78f)
        }

        private fun addFinishLineStripes(mb: MeshBuilder, s: TrackSample, isFinish: Boolean) {
            val cells = 10
            val totalW = (s.roadHalfWidth - 0.6f) * 2f
            val cellW = totalW / cells
            val depth = 1.4f
            for (c in 0 until cells) {
                val off0 = -(s.roadHalfWidth - 0.6f) + c * cellW
                val off1 = off0 + cellW
                val isBright = c % 2 == 0
                val r = if (isBright) (if (isFinish) 1.0f else 0.96f) else 0.12f
                val g = if (isBright) (if (isFinish) 0.78f else 0.96f) else 0.14f
                val b = if (isBright) (if (isFinish) 0.08f else 0.98f) else 0.16f

                val ax0 = s.x + s.rightX * off0
                val az0 = s.z + s.rightZ * off0
                val ax1 = s.x + s.rightX * off1
                val az1 = s.z + s.rightZ * off1

                val bx0 = ax0 + s.tangentX * depth
                val bz0 = az0 + s.tangentZ * depth
                val bx1 = ax1 + s.tangentX * depth
                val bz1 = az1 + s.tangentZ * depth

                mb.addQuad(ax0, s.y + 0.04f, az0, ax1, s.y + 0.04f, az1, bx1, s.y + 0.04f, bz1, bx0, s.y + 0.04f, bz0, r, g, b)
            }
        }

        private fun addGantryArch(mb: MeshBuilder, s: TrackSample, r: Float, g: Float, b: Float) {
            val hw = s.roadHalfWidth + 0.7f
            val lx = s.x - s.rightX * hw
            val lz = s.z - s.rightZ * hw
            val rx = s.x + s.rightX * hw
            val rz = s.z + s.rightZ * hw
            mb.addBox(lx, s.y + 3.4f, lz, 0.35f, 3.4f, 0.35f, 0.78f, 0.80f, 0.84f)
            mb.addBox(rx, s.y + 3.4f, rz, 0.35f, 3.4f, 0.35f, 0.78f, 0.80f, 0.84f)
            mb.addQuad(lx, s.y + 6.1f, lz, rx, s.y + 6.1f, rz, rx, s.y + 7.0f, rz, lx, s.y + 7.0f, lz, r, g, b)
            mb.addQuad(rx, s.y + 6.1f, rz, lx, s.y + 6.1f, lz, lx, s.y + 7.0f, lz, rx, s.y + 7.0f, rz, r, g, b)
        }
    }
}
