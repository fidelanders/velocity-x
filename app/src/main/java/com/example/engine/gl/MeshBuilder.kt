package com.example.engine.gl

import android.opengl.GLES20
import com.example.engine.CarBodyStyle
import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.ExhaustStyle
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

                // Rich sunlit asphalt with subtle worn tire-track streaks (Templates A & B)
                addStripQuad(mb, a, b, -hw, hw, 0f, 0f, asphalt[0], asphalt[1], asphalt[2])
                addStripQuad(mb, a, b, -hw * 0.68f, -hw * 0.34f, 0.008f, 0.008f, asphalt[0] * 0.80f, asphalt[1] * 0.80f, asphalt[2] * 0.80f)
                addStripQuad(mb, a, b, hw * 0.34f, hw * 0.68f, 0.008f, 0.008f, asphalt[0] * 0.80f, asphalt[1] * 0.80f, asphalt[2] * 0.80f)

                // Crisp continuous white outer shoulder edge lines
                addStripQuad(mb, a, b, -hw + 0.32f, -hw + 0.56f, 0.022f, 0.022f, 0.94f, 0.95f, 0.96f)
                addStripQuad(mb, a, b, hw - 0.56f, hw - 0.32f, 0.022f, 0.022f, 0.94f, 0.95f, 0.96f)

                // Signature solid double-yellow center divider (Templates A & B!)
                addStripQuad(mb, a, b, -0.26f, -0.07f, 0.026f, 0.026f, 0.96f, 0.78f, 0.14f)
                addStripQuad(mb, a, b, 0.07f, 0.26f, 0.026f, 0.026f, 0.96f, 0.78f, 0.14f)

                // White dashed lane dividers
                if ((i / 2) % 4 < 2) {
                    addStripQuad(mb, a, b, -hw * 0.50f - 0.08f, -hw * 0.50f + 0.08f, 0.022f, 0.022f, 0.93f, 0.95f, 0.96f)
                    addStripQuad(mb, a, b, hw * 0.50f - 0.08f, hw * 0.50f + 0.08f, 0.022f, 0.022f, 0.93f, 0.95f, 0.96f)
                }

                // Subtle striped racing curbs only on tighter turns (cleaner look on straights)
                val isStripe = ((i / 2) % 2 == 0)
                if (isStripe) {
                    addStripQuad(mb, a, b, -hw, -hw + 0.30f, 0.02f, 0.02f, leftCurb[0], leftCurb[1], leftCurb[2])
                    addStripQuad(mb, a, b, hw - 0.30f, hw, 0.02f, 0.02f, rightCurb[0], rightCurb[1], rightCurb[2])
                }

                // Low steel W-beam highway guardrail with supporting roadbed skirt (lets ocean & palms shine through!)
                addBarrierWall(mb, a, b, -hw - 0.30f, -hw, 0.40f, 0.88f, barrier[0], barrier[1], barrier[2])
                addBarrierWall(mb, a, b, hw, hw + 0.30f, 0.40f, 0.88f, barrier[0], barrier[1], barrier[2])
                if (i % 3 == 0) {
                    val plx = a.x - a.rightX * (hw + 0.18f); val plz = a.z - a.rightZ * (hw + 0.18f)
                    val prx = a.x + a.rightX * (hw + 0.18f); val prz = a.z + a.rightZ * (hw + 0.18f)
                    mb.addBox(plx, a.y + 0.42f, plz, 0.08f, 0.45f, 0.08f, 0.44f, 0.46f, 0.50f)
                    mb.addBox(prx, a.y + 0.42f, prz, 0.08f, 0.45f, 0.08f, 0.44f, 0.46f, 0.50f)
                }
                addBarrierWall(mb, a, b, -hw - 0.42f, hw + 0.42f, -0.95f, 0f, barrier[0] * 0.62f, barrier[1] * 0.62f, barrier[2] * 0.62f)

                when (theme.sceneryStyle) {
                    SceneryStyle.LAGOS_COASTAL -> {
                        val shore = theme.shoreColor!!
                        val ocean = theme.waterColor!!
                        // Keep ribbons safely inside the tightest curve radius so they never fold across the asphalt
                        addFlatRibbon(mb, a, b, -hw - 22f, -hw - 0.30f, -0.08f, 0.19f, 0.46f, 0.18f)
                        addStripQuad(mb, a, b, -hw - 36f, -hw - 16f, 4.8f, 0.05f, 0.24f, 0.42f, 0.16f)
                        // Rocky coastal shoulder & bright sandy beach strip
                        addFlatRibbon(mb, a, b, hw + 0.30f, hw + 5.5f, -0.65f, 0.44f, 0.39f, 0.31f)
                        addFlatRibbon(mb, a, b, hw + 5.5f, hw + 14.5f, -1.60f, shore[0], shore[1], shore[2])
                        if ((i / 2) % 3 != 0) {
                            addFlatRibbon(mb, a, b, hw + 14.0f, hw + 18.2f, -1.50f, 0.94f, 0.98f, 1.0f)
                        }
                        // Turquoise sparkling ocean band (stays clear of road on every turn)
                        addFlatRibbon(mb, a, b, hw + 17.5f, hw + 52f, -1.78f, ocean[0], ocean[1], ocean[2])
                        if ((i / 3) % 5 == 0) {
                            addFlatRibbon(mb, a, b, hw + 28f, hw + 40f, -1.66f, 0.20f, 0.68f, 0.86f)
                        }
                    }
                    SceneryStyle.MONACO_HARBOR -> {
                        val quay = theme.shoreColor!!
                        val med = theme.waterColor!!
                        addFlatRibbon(mb, a, b, hw + 0.30f, hw + 9.0f, -0.18f, quay[0], quay[1], quay[2])
                        addFlatRibbon(mb, a, b, hw + 9.0f, hw + 44.0f, -1.65f, med[0], med[1], med[2])
                        addFlatRibbon(mb, a, b, -hw - 26f, -hw - 0.30f, 0.18f, 0.36f, 0.44f, 0.30f)
                    }
                    SceneryStyle.TOKYO_BAY -> {
                        // Urban paved boulevard sidewalks on both sides (clamped inside curve radius)
                        addFlatRibbon(mb, a, b, -hw - 9.0f, -hw - 0.30f, 0.12f, 0.64f, 0.62f, 0.58f)
                        addFlatRibbon(mb, a, b, hw + 0.30f, hw + 9.0f, 0.12f, 0.64f, 0.62f, 0.58f)
                        addFlatRibbon(mb, a, b, hw + 9.0f, hw + 42.0f, -0.22f, 0.52f, 0.54f, 0.56f)
                        addFlatRibbon(mb, a, b, -hw - 42.0f, -hw - 9.0f, -0.22f, 0.52f, 0.54f, 0.56f)
                        // Concrete bridge piers supporting the elevated Wangan skyway
                        if (i > 0 && i % 16 == 0) {
                            val pxL = a.x - a.rightX * (hw * 0.62f)
                            val pzL = a.z - a.rightZ * (hw * 0.62f)
                            val pxR = a.x + a.rightX * (hw * 0.62f)
                            val pzR = a.z + a.rightZ * (hw * 0.62f)
                            val pierTop = a.y - 0.90f
                            val pierBottom = -2.6f
                            val pierHalfH = ((pierTop - pierBottom) * 0.5f).coerceAtLeast(0.5f)
                            val pierMidY = pierBottom + pierHalfH
                            mb.addBox(pxL, pierMidY, pzL, 0.85f, pierHalfH, 0.85f, 0.62f, 0.65f, 0.70f)
                            mb.addBox(pxR, pierMidY, pzR, 0.85f, pierHalfH, 0.85f, 0.62f, 0.65f, 0.70f)
                        }
                    }
                    SceneryStyle.DUBAI_BOULEVARD -> {
                        // Urban sunlit sidewalk curbs + golden desert sand beyond (clamped inside curve radius)
                        addFlatRibbon(mb, a, b, -hw - 7.5f, -hw - 0.30f, 0.12f, 0.72f, 0.68f, 0.60f)
                        addFlatRibbon(mb, a, b, hw + 0.30f, hw + 7.5f, 0.12f, 0.72f, 0.68f, 0.60f)
                        addFlatRibbon(mb, a, b, -hw - 48f, -hw - 7.5f, -0.22f, 0.80f, 0.68f, 0.48f)
                        addFlatRibbon(mb, a, b, hw + 7.5f, hw + 48f, -0.22f, 0.80f, 0.68f, 0.48f)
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

                // Subtle reflective guardrail cap strip instead of heavy glowing neon bars in daylight
                mb.emissive = 0.25f
                addStripQuad(mb, a, b, -hw - 0.22f, -hw - 0.06f, 0.90f, 0.90f, leftNeon[0] * 0.8f, leftNeon[1] * 0.8f, leftNeon[2] * 0.8f)
                addStripQuad(mb, a, b, hw + 0.06f, hw + 0.22f, 0.90f, 0.90f, rightNeon[0] * 0.8f, rightNeon[1] * 0.8f, rightNeon[2] * 0.8f)
                mb.emissive = 0f

                if (i > 0 && i % 10 == 0 && a.distance < track.finishDistance - 15f) {
                    val leftX = a.x - a.rightX * (hw + 1.0f)
                    val leftZ = a.z - a.rightZ * (hw + 1.0f)
                    val rightX = a.x + a.rightX * (hw + 1.0f)
                    val rightZ = a.z + a.rightZ * (hw + 1.0f)

                    if (i % 20 == 0) {
                        mb.addBox(leftX, a.y + 3.4f, leftZ, 0.14f, 3.4f, 0.14f, 0.56f, 0.60f, 0.64f)
                        mb.addBox(rightX, a.y + 3.4f, rightZ, 0.14f, 3.4f, 0.14f, 0.56f, 0.60f, 0.64f)
                        mb.emissive = 0.9f
                        mb.addBox(leftX + a.rightX * 0.9f, a.y + 6.7f, leftZ + a.rightZ * 0.9f, 0.82f, 0.11f, 0.20f, 0.98f, 0.96f, 0.88f)
                        mb.addBox(rightX - a.rightX * 0.9f, a.y + 6.7f, rightZ - a.rightZ * 0.9f, 0.82f, 0.11f, 0.20f, 0.98f, 0.96f, 0.88f)
                        mb.emissive = 0f
                    }

                    when (theme.sceneryStyle) {
                        SceneryStyle.LAGOS_COASTAL -> {
                            // Dense lush palm tree corridor lining the left cliffside (Template B!)
                            val palmX = a.x - a.rightX * (hw + 3.8f + (i % 3) * 1.4f)
                            val palmZ = a.z - a.rightZ * (hw + 3.8f + (i % 3) * 1.4f)
                            addPalmTree(mb, palmX, a.y - 0.1f, palmZ, leanX = a.rightX * 1.2f, leanZ = a.rightZ * 1.2f)

                            if (i % 20 == 0) {
                                // Coastal rocky headland boulders on right cliff edge
                                val rx = a.x + a.rightX * (hw + 4.8f)
                                val rz = a.z + a.rightZ * (hw + 4.8f)
                                mb.addBox(rx, a.y - 0.5f, rz, 2.2f, 1.1f, 2.8f, 0.42f, 0.36f, 0.28f)
                                mb.addBox(rx - a.rightX * 0.8f, a.y + 0.3f, rz - a.rightZ * 0.8f, 1.1f, 0.6f, 1.4f, 0.24f, 0.50f, 0.20f)
                            }
                            if (i % 40 == 0) {
                                val beachPalmX = a.x + a.rightX * (hw + 7.5f)
                                val beachPalmZ = a.z + a.rightZ * (hw + 7.5f)
                                addPalmTree(mb, beachPalmX, a.y - 1.5f, beachPalmZ, leanX = -a.rightX * 0.8f, leanZ = -a.rightZ * 0.8f)
                            }
                            if (i % 80 == 0) {
                                val tx = a.x - a.rightX * (44f + ((i / 2) % 4) * 7f)
                                val tz = a.z - a.rightZ * (44f + ((i / 2) % 4) * 7f)
                                val th = 26f + ((i / 2) % 4) * 12f
                                if (isClearOfRoad(samples, i, tx, tz, hw + 10f)) {
                                    addSkyscraper(mb, tx, -2f, tz, 5.2f, th, towerBase, towerWin, accentA)
                                }
                            }
                            if (i % 260 == 190) {
                                addSuspensionBridgeTower(mb, a, hw, accentB, accentA)
                            }
                        }
                        SceneryStyle.TOKYO_BAY -> {
                            // Urban palm trees & sidewalks + overhead traffic signal gantries
                            if (i % 20 == 0) {
                                addPalmTree(mb, a.x - a.rightX * (hw + 5.2f), a.y + 0.1f, a.z - a.rightZ * (hw + 5.2f), leanX = 0f, leanZ = 0f)
                                addPalmTree(mb, a.x + a.rightX * (hw + 5.2f), a.y + 0.1f, a.z + a.rightZ * (hw + 5.2f), leanX = 0f, leanZ = 0f)
                            }
                            if (i % 30 == 0) {
                                addSkylinePair(mb, samples, i, a, hw, i / 2, towerBase, towerWin, accentA, accentB)
                            }
                            if (i % 50 == 0) {
                                addTrafficSignalGantry(mb, a, hw)
                            }
                            if (i % 240 == 160) {
                                addHighwaySignGantry(mb, a, hw, accentA)
                            }
                        }
                        SceneryStyle.MONACO_HARBOR -> {
                            if (i % 20 == 0) {
                                addPalmTree(mb, a.x - a.rightX * (hw + 4.4f), a.y + 0.1f, a.z - a.rightZ * (hw + 4.4f), leanX = 0.5f, leanZ = 0f)
                            }
                            if (i % 30 == 0) {
                                val bx = a.x - a.rightX * (26f + ((i / 2) % 3) * 7f)
                                val bz = a.z - a.rightZ * (26f + ((i / 2) % 3) * 7f)
                                val bh = 14f + ((i / 2) % 4) * 5f
                                if (isClearOfRoad(samples, i, bx, bz, hw + 9f)) {
                                    addSkyscraper(mb, bx, -1f, bz, 6.0f, bh, towerBase, towerWin, accentA)
                                }

                                val yx = a.x + a.rightX * (hw + 22f + ((i / 2) % 3) * 7f)
                                val yz = a.z + a.rightZ * (hw + 22f + ((i / 2) % 3) * 7f)
                                if (isClearOfRoad(samples, i, yx, yz, hw + 10f)) {
                                    addLuxuryYacht(mb, yx, -1.2f, yz)
                                }
                            }
                        }
                        SceneryStyle.DUBAI_BOULEVARD -> {
                            if (i % 20 == 0) {
                                addPalmTree(mb, a.x - a.rightX * (hw + 4.8f), a.y + 0.1f, a.z - a.rightZ * (hw + 4.8f), leanX = 0f, leanZ = 0f)
                                addPalmTree(mb, a.x + a.rightX * (hw + 4.8f), a.y + 0.1f, a.z + a.rightZ * (hw + 4.8f), leanX = 0f, leanZ = 0f)
                            }
                            if (i % 30 == 0) {
                                addSkylinePair(mb, samples, i, a, hw, i / 2, towerBase, towerWin, accentA, accentB, tallScale = 1.65f)
                            }
                            if (i % 60 == 0) {
                                addTrafficSignalGantry(mb, a, hw)
                            }
                            if (i % 120 == 0) {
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

        fun buildSupercarChassisMesh(
            carPreset: CarPreset,
            customization: CarCustomization = CarCustomization(),
        ): Mesh {
            val mb = MeshBuilder(24576)
            val body = customization.resolvedPaintRgb(carPreset)
            val trim = carPreset.trimColorRgb
            val cabinTint = carPreset.defaultCabinTintRgb
            val exhaustStyle = customization.resolvedExhaust(carPreset)

            when (carPreset.bodyStyle) {
                CarBodyStyle.WIDEBODY_MUSCLE -> buildWidebodyMuscleSedan(mb, body, trim, cabinTint)
                CarBodyStyle.WILDKING_STACKS -> buildWildkingMuscle(mb, body, trim, cabinTint)
                CarBodyStyle.HEAVY_RIG -> buildHeavyRig(mb, body, trim, cabinTint)
                CarBodyStyle.TUNER_DRIFT -> buildTunerCoupe(mb, body, trim, cabinTint)
                CarBodyStyle.HYPERCAR -> buildHypercarWedge(mb, body, trim, cabinTint)
                CarBodyStyle.SUPERCAR -> buildLowSupercar(mb, body, trim, cabinTint)
            }

            // Custom Garage add-ons (rendered identically in Garage Turntable and on the road)
            if (exhaustStyle == ExhaustStyle.DUAL_STACKS) {
                addTallDualHoodStacks(mb)
            }
            if (exhaustStyle == ExhaustStyle.GT_WING) {
                addGtRearWing(mb, trim)
            }

            // Headlights + rear diffuser + dual exhaust tips
            mb.emissive = 1.6f
            mb.addBox(-0.68f, 0.48f, -2.32f, 0.19f, 0.06f, 0.04f, 0.96f, 0.98f, 1.0f)
            mb.addBox(0.68f, 0.48f, -2.32f, 0.19f, 0.06f, 0.04f, 0.96f, 0.98f, 1.0f)
            mb.emissive = 0f
            mb.addBox(0f, 0.25f, 2.20f, 0.90f, 0.09f, 0.12f, 0.07f, 0.08f, 0.10f)
            mb.addBox(-0.46f, 0.28f, 2.28f, 0.12f, 0.09f, 0.16f, 0.78f, 0.82f, 0.88f)
            mb.addBox(0.46f, 0.28f, 2.28f, 0.12f, 0.09f, 0.16f, 0.78f, 0.82f, 0.88f)
            return mb.build()
        }

        private fun buildLowSupercar(
            mb: MeshBuilder,
            body: FloatArray,
            trim: FloatArray,
            cabin: FloatArray,
        ) {
            // Sleek sculpted exotic supercar body (Template A red / rear view showcase!)
            mb.addBox(0f, 0.44f, 0f, 1.06f, 0.20f, 2.20f, body[0], body[1], body[2])
            // Wide sculpted front & rear fender haunches
            mb.addBox(-1.02f, 0.56f, -1.25f, 0.17f, 0.18f, 0.60f, body[0] * 1.06f, body[1] * 1.06f, body[2] * 1.06f)
            mb.addBox(1.02f, 0.56f, -1.25f, 0.17f, 0.18f, 0.60f, body[0] * 1.06f, body[1] * 1.06f, body[2] * 1.06f)
            mb.addBox(-1.08f, 0.64f, 1.24f, 0.21f, 0.24f, 0.76f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            mb.addBox(1.08f, 0.64f, 1.24f, 0.21f, 0.24f, 0.76f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            // Low sloped front nose & splitter
            mb.addBox(0f, 0.35f, -1.86f, 0.96f, 0.12f, 0.54f, body[0] * 0.92f, body[1] * 0.92f, body[2] * 0.92f)
            mb.addBox(0f, 0.21f, -2.14f, 1.12f, 0.045f, 0.34f, 0.08f, 0.09f, 0.12f)
            // Deep side aero vents & rear engine intakes
            mb.addBox(-1.10f, 0.48f, 0.32f, 0.06f, 0.14f, 0.48f, 0.07f, 0.08f, 0.11f)
            mb.addBox(1.10f, 0.48f, 0.32f, 0.06f, 0.14f, 0.48f, 0.07f, 0.08f, 0.11f)
            // Hood accent intake
            mb.addBox(0f, 0.62f, -1.16f, 0.44f, 0.03f, 0.62f, 0.10f, 0.11f, 0.14f)
            // Teardrop glass canopy + dark louvered mid-engine deck (Template A & B!)
            mb.addBox(0f, 0.84f, 0.02f, 0.70f, 0.22f, 0.96f, cabin[0], cabin[1], cabin[2])
            mb.addBox(0f, 1.06f, 0.14f, 0.48f, 0.04f, 0.56f, 0.09f, 0.10f, 0.13f)
            mb.addBox(0f, 0.72f, 1.26f, 0.52f, 0.10f, 0.64f, 0.14f, 0.16f, 0.20f)
            mb.addBox(-0.62f, 0.74f, 1.24f, 0.16f, 0.09f, 0.66f, body[0] * 1.05f, body[1] * 1.05f, body[2] * 1.05f)
            mb.addBox(0.62f, 0.74f, 1.24f, 0.16f, 0.09f, 0.66f, body[0] * 1.05f, body[1] * 1.05f, body[2] * 1.05f)
            // Aggressive rear fascia, carbon diffuser fins & license plate recess (Template A!)
            mb.addBox(0f, 0.34f, 2.18f, 1.04f, 0.18f, 0.12f, 0.06f, 0.07f, 0.09f)
            mb.addBox(-0.62f, 0.26f, 2.26f, 0.04f, 0.12f, 0.14f, 0.14f, 0.15f, 0.18f)
            mb.addBox(-0.22f, 0.26f, 2.26f, 0.04f, 0.12f, 0.14f, 0.14f, 0.15f, 0.18f)
            mb.addBox(0.22f, 0.26f, 2.26f, 0.04f, 0.12f, 0.14f, 0.14f, 0.15f, 0.18f)
            mb.addBox(0.62f, 0.26f, 2.26f, 0.04f, 0.12f, 0.14f, 0.14f, 0.15f, 0.18f)
            mb.addBox(0f, 0.44f, 2.24f, 0.26f, 0.10f, 0.03f, 0.88f, 0.90f, 0.92f)
            // Side skirts & aero mirrors
            mb.addBox(-1.08f, 0.25f, 0f, 0.08f, 0.06f, 1.60f, 0.08f, 0.09f, 0.12f)
            mb.addBox(1.08f, 0.25f, 0f, 0.08f, 0.06f, 1.60f, 0.08f, 0.09f, 0.12f)
            mb.addBox(-0.90f, 0.78f, -0.44f, 0.13f, 0.05f, 0.09f, body[0], body[1], body[2])
            mb.addBox(0.90f, 0.78f, -0.44f, 0.13f, 0.05f, 0.09f, body[0], body[1], body[2])
            // Subtle racing accent along rear lip
            mb.addBox(0f, 0.67f, 2.08f, 0.98f, 0.035f, 0.16f, body[0] * 1.05f, body[1] * 1.05f, body[2] * 1.05f)
        }

        private fun buildWidebodyMuscleSedan(
            mb: MeshBuilder,
            body: FloatArray,
            trim: FloatArray,
            cabin: FloatArray,
        ) {
            // Gloss obsidian widebody muscle sedan with electric purple tinted cabin (Template 2 hero)
            mb.addBox(0f, 0.52f, 0f, 1.08f, 0.26f, 2.28f, body[0], body[1], body[2])
            // Flared widebody fender arches
            mb.addBox(-1.12f, 0.58f, -1.32f, 0.16f, 0.22f, 0.62f, body[0] * 1.12f, body[1] * 1.12f, body[2] * 1.12f)
            mb.addBox(1.12f, 0.58f, -1.32f, 0.16f, 0.22f, 0.62f, body[0] * 1.12f, body[1] * 1.12f, body[2] * 1.12f)
            mb.addBox(-1.14f, 0.62f, 1.28f, 0.18f, 0.24f, 0.72f, body[0] * 1.12f, body[1] * 1.12f, body[2] * 1.12f)
            mb.addBox(1.14f, 0.62f, 1.28f, 0.18f, 0.24f, 0.72f, body[0] * 1.12f, body[1] * 1.12f, body[2] * 1.12f)
            // Aggressive front splitter & wide square grille
            mb.addBox(0f, 0.23f, -2.26f, 1.14f, 0.05f, 0.36f, 0.06f, 0.07f, 0.09f)
            mb.addBox(0f, 0.44f, -2.24f, 0.90f, 0.16f, 0.10f, 0.04f, 0.05f, 0.07f)
            // Sculpted muscular hood scoop
            mb.addBox(0f, 0.79f, -1.16f, 0.44f, 0.06f, 0.68f, body[0] * 1.18f, body[1] * 1.18f, body[2] * 1.18f)
            // Long 4-door sedan greenhouse with vibrant purple interior glow (Template 2 signature!)
            mb.emissive = 0.65f
            mb.addBox(0f, 0.92f, 0.14f, 0.80f, 0.24f, 1.14f, cabin[0], cabin[1], cabin[2])
            mb.emissive = 0f
            // Body-colored roof & thin window pillars
            mb.addBox(0f, 1.17f, 0.16f, 0.74f, 0.045f, 0.92f, body[0], body[1], body[2])
            mb.addBox(-0.79f, 0.92f, 0.16f, 0.03f, 0.24f, 0.08f, body[0], body[1], body[2])
            mb.addBox(0.79f, 0.92f, 0.16f, 0.03f, 0.24f, 0.08f, body[0], body[1], body[2])
            // Subtle purple underglow trim along widebody skirts
            mb.emissive = 0.75f
            mb.addBox(-1.12f, 0.24f, 0f, 0.06f, 0.045f, 1.66f, trim[0], trim[1], trim[2])
            mb.addBox(1.12f, 0.24f, 0f, 0.06f, 0.045f, 1.66f, trim[0], trim[1], trim[2])
            mb.emissive = 0f
            // Low rear ducktail lip spoiler
            mb.addBox(0f, 0.80f, 2.12f, 1.00f, 0.09f, 0.16f, body[0] * 1.12f, body[1] * 1.12f, body[2] * 1.12f)
        }

        private fun buildWildkingMuscle(
            mb: MeshBuilder,
            body: FloatArray,
            trim: FloatArray,
            cabin: FloatArray,
        ) {
            // Two-tone red/blue/white custom fastback muscle car (Template 3 "WILDKING" hero!)
            // Blue lower flank + rear quarter
            mb.addBox(0f, 0.50f, 0.18f, 1.06f, 0.24f, 1.92f, trim[0], trim[1], trim[2])
            // Bold red front hood/fender clip
            mb.addBox(0f, 0.54f, -1.24f, 1.06f, 0.25f, 1.04f, body[0], body[1], body[2])
            // Wide vintage muscle haunches
            mb.addBox(-1.08f, 0.60f, -1.22f, 0.16f, 0.22f, 0.58f, body[0] * 1.06f, body[1] * 1.06f, body[2] * 1.06f)
            mb.addBox(1.08f, 0.60f, -1.22f, 0.16f, 0.22f, 0.58f, body[0] * 1.06f, body[1] * 1.06f, body[2] * 1.06f)
            mb.addBox(-1.10f, 0.64f, 1.24f, 0.18f, 0.24f, 0.66f, trim[0] * 1.08f, trim[1] * 1.08f, trim[2] * 1.08f)
            mb.addBox(1.10f, 0.64f, 1.24f, 0.18f, 0.24f, 0.66f, trim[0] * 1.08f, trim[1] * 1.08f, trim[2] * 1.08f)
            // White racing side decals / star stripes
            mb.addBox(-1.08f, 0.52f, 0.28f, 0.03f, 0.14f, 0.96f, 0.94f, 0.95f, 0.98f)
            mb.addBox(1.08f, 0.52f, 0.28f, 0.03f, 0.14f, 0.96f, 0.94f, 0.95f, 0.98f)
            mb.addBox(-1.08f, 0.54f, -0.58f, 0.035f, 0.20f, 0.24f, body[0], body[1], body[2])
            mb.addBox(1.08f, 0.54f, -0.58f, 0.035f, 0.20f, 0.24f, body[0], body[1], body[2])
            // Heavy steel mesh front radiator grille
            mb.addBox(0f, 0.48f, -2.26f, 1.00f, 0.20f, 0.08f, 0.58f, 0.62f, 0.66f)
            mb.addBox(0f, 0.48f, -2.31f, 0.92f, 0.15f, 0.03f, 0.20f, 0.22f, 0.25f)
            // Fastback armored cabin with mesh windshield
            mb.addBox(0f, 0.92f, 0.18f, 0.78f, 0.24f, 0.98f, cabin[0], cabin[1], cabin[2])
            mb.addBox(0f, 1.16f, 0.24f, 0.68f, 0.05f, 0.72f, trim[0], trim[1], trim[2])
            // Rear fastback deck slope & lip
            mb.addBox(0f, 0.88f, 1.48f, 0.88f, 0.14f, 0.62f, trim[0], trim[1], trim[2])
            mb.addBox(0f, 0.94f, 2.08f, 1.02f, 0.08f, 0.14f, 0.10f, 0.11f, 0.13f)
        }

        private fun buildHypercarWedge(
            mb: MeshBuilder,
            body: FloatArray,
            trim: FloatArray,
            cabin: FloatArray,
        ) {
            mb.addBox(0f, 0.43f, 0f, 1.06f, 0.18f, 2.24f, body[0], body[1], body[2])
            mb.addBox(0f, 0.34f, -1.92f, 0.94f, 0.11f, 0.56f, body[0] * 0.92f, body[1] * 0.92f, body[2] * 0.92f)
            mb.addBox(0f, 0.21f, -2.18f, 1.12f, 0.045f, 0.34f, trim[0], trim[1], trim[2])
            mb.addBox(-1.08f, 0.52f, -1.26f, 0.15f, 0.17f, 0.60f, body[0] * 1.1f, body[1] * 1.1f, body[2] * 1.1f)
            mb.addBox(1.08f, 0.52f, -1.26f, 0.15f, 0.17f, 0.60f, body[0] * 1.1f, body[1] * 1.1f, body[2] * 1.1f)
            mb.addBox(-1.10f, 0.58f, 1.24f, 0.18f, 0.21f, 0.72f, body[0] * 1.1f, body[1] * 1.1f, body[2] * 1.1f)
            mb.addBox(1.10f, 0.58f, 1.24f, 0.18f, 0.21f, 0.72f, body[0] * 1.1f, body[1] * 1.1f, body[2] * 1.1f)
            mb.addBox(0f, 0.62f, -0.45f, 0.14f, 0.03f, 1.65f, trim[0], trim[1], trim[2])
            mb.addBox(0f, 0.80f, 0.04f, 0.64f, 0.21f, 1.00f, cabin[0], cabin[1], cabin[2])
            mb.addBox(0f, 1.02f, 0.16f, 0.38f, 0.04f, 0.52f, body[0], body[1], body[2])
            // Central aero shark fin
            mb.addBox(0f, 1.06f, 1.10f, 0.04f, 0.18f, 0.64f, trim[0], trim[1], trim[2])
        }

        private fun buildTunerCoupe(
            mb: MeshBuilder,
            body: FloatArray,
            trim: FloatArray,
            cabin: FloatArray,
        ) {
            mb.addBox(0f, 0.50f, 0f, 0.98f, 0.24f, 2.16f, body[0], body[1], body[2])
            mb.addBox(-1.02f, 0.56f, -1.26f, 0.14f, 0.20f, 0.56f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            mb.addBox(1.02f, 0.56f, -1.26f, 0.14f, 0.20f, 0.56f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            mb.addBox(-1.04f, 0.60f, 1.26f, 0.16f, 0.22f, 0.64f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            mb.addBox(1.04f, 0.60f, 1.26f, 0.16f, 0.22f, 0.64f, body[0] * 1.08f, body[1] * 1.08f, body[2] * 1.08f)
            // Front chrome intercooler core
            mb.addBox(0f, 0.34f, -2.18f, 0.62f, 0.12f, 0.08f, 0.80f, 0.84f, 0.90f)
            mb.addBox(0f, 0.22f, -2.14f, 1.04f, 0.045f, 0.30f, 0.08f, 0.09f, 0.12f)
            // Dual center stripes
            mb.addBox(-0.20f, 0.75f, -0.45f, 0.09f, 0.02f, 1.65f, trim[0], trim[1], trim[2])
            mb.addBox(0.20f, 0.75f, -0.45f, 0.09f, 0.02f, 1.65f, trim[0], trim[1], trim[2])
            // Boxier JDM coupe greenhouse
            mb.addBox(0f, 0.94f, 0.14f, 0.74f, 0.24f, 0.98f, cabin[0], cabin[1], cabin[2])
            mb.addBox(0f, 1.18f, 0.18f, 0.66f, 0.045f, 0.78f, body[0], body[1], body[2])
        }

        private fun buildHeavyRig(
            mb: MeshBuilder,
            body: FloatArray,
            trim: FloatArray,
            cabin: FloatArray,
        ) {
            // Tall armored street cruiser rig
            mb.addBox(0f, 0.62f, 0f, 1.12f, 0.32f, 2.32f, body[0], body[1], body[2])
            // Heavy steel front bull-bar
            mb.addBox(0f, 0.56f, -2.40f, 1.18f, 0.24f, 0.12f, 0.16f, 0.17f, 0.20f)
            mb.addBox(-0.92f, 0.66f, -2.44f, 0.09f, 0.34f, 0.09f, trim[0], trim[1], trim[2])
            mb.addBox(0.92f, 0.66f, -2.44f, 0.09f, 0.34f, 0.09f, trim[0], trim[1], trim[2])
            // Tall cab + roll cage bars
            mb.addBox(0f, 1.18f, -0.18f, 0.92f, 0.32f, 0.92f, cabin[0], cabin[1], cabin[2])
            mb.addBox(0f, 1.50f, -0.16f, 0.88f, 0.06f, 0.88f, body[0] * 1.1f, body[1] * 1.1f, body[2] * 1.1f)
            // Amber roof beacons
            mb.emissive = 1.4f
            mb.addBox(-0.56f, 1.59f, -0.68f, 0.12f, 0.06f, 0.08f, trim[0], trim[1], trim[2])
            mb.addBox(0f, 1.59f, -0.68f, 0.12f, 0.06f, 0.08f, trim[0], trim[1], trim[2])
            mb.addBox(0.56f, 1.59f, -0.68f, 0.12f, 0.06f, 0.08f, trim[0], trim[1], trim[2])
            mb.emissive = 0f
            // Rear armored cargo rails
            mb.addBox(-0.94f, 1.06f, 1.48f, 0.08f, 0.18f, 0.72f, trim[0], trim[1], trim[2])
            mb.addBox(0.94f, 1.06f, 1.48f, 0.08f, 0.18f, 0.72f, trim[0], trim[1], trim[2])
        }

        /** Dual tall vertical hood exhaust stacks inspired by the WILDKING template! */
        private fun addTallDualHoodStacks(mb: MeshBuilder) {
            val banks = floatArrayOf(-0.48f, 0.48f)
            val pipes = floatArrayOf(-1.26f, -1.04f, -0.82f)
            for (bx in banks) {
                // Steel manifold collar on the hood
                mb.addBox(bx, 0.79f, -1.04f, 0.13f, 0.07f, 0.30f, 0.22f, 0.24f, 0.28f)
                for (pz in pipes) {
                    mb.addBox(bx, 1.18f, pz, 0.055f, 0.42f, 0.055f, 0.12f, 0.13f, 0.16f)
                    mb.addBox(bx, 1.60f, pz, 0.062f, 0.03f, 0.062f, 0.62f, 0.66f, 0.70f)
                }
            }
        }

        private fun addGtRearWing(mb: MeshBuilder, trim: FloatArray) {
            mb.addBox(-0.58f, 0.94f, 1.90f, 0.05f, 0.26f, 0.14f, 0.09f, 0.10f, 0.13f)
            mb.addBox(0.58f, 0.94f, 1.90f, 0.05f, 0.26f, 0.14f, 0.09f, 0.10f, 0.13f)
            mb.addBox(0f, 1.19f, 1.94f, 1.14f, 0.045f, 0.27f, 0.08f, 0.09f, 0.12f)
            mb.addBox(-1.14f, 1.18f, 1.94f, 0.03f, 0.13f, 0.31f, trim[0], trim[1], trim[2])
            mb.addBox(1.14f, 1.18f, 1.94f, 0.03f, 0.13f, 0.31f, trim[0], trim[1], trim[2])
        }

        /** Spinning gold coin disc collectible placed along highway lanes (Template 1). */
        fun buildCoinMesh(): Mesh {
            val mb = MeshBuilder(4096)
            val radius = 0.62f
            val halfThick = 0.11f
            val segs = 14
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val x0 = cos(a0) * radius
                val y0 = sin(a0) * radius
                val x1 = cos(a1) * radius
                val y1 = sin(a1) * radius
                // Gold rim band
                mb.emissive = 0.9f
                mb.addQuad(x0, y0, -halfThick, x1, y1, -halfThick, x1, y1, halfThick, x0, y0, halfThick, 1.0f, 0.72f, 0.08f)
                // Bright yellow front/back faces
                mb.emissive = 1.2f
                mb.addTriangle(0f, 0f, halfThick, x0, y0, halfThick, x1, y1, halfThick, 0f, 0f, 1f, 1.0f, 0.88f, 0.22f)
                mb.addTriangle(0f, 0f, -halfThick, x1, y1, -halfThick, x0, y0, -halfThick, 0f, 0f, -1f, 1.0f, 0.88f, 0.22f)
            }
            mb.emissive = 0f
            return mb.build()
        }

        /** Dark concrete garage showroom floor with glowing turntable ring. */
        fun buildGarageFloorMesh(): Mesh {
            val mb = MeshBuilder(8192)
            // Wide showroom floor
            mb.addQuad(-24f, -0.04f, 24f, 24f, -0.04f, 24f, 24f, -0.04f, -24f, -24f, -0.04f, -24f, 0.16f, 0.18f, 0.22f)
            // Subtle back wall panels
            mb.addQuad(-20f, -0.04f, -10f, 20f, -0.04f, -10f, 20f, 10f, -10f, -20f, 10f, -10f, 0.12f, 0.14f, 0.19f)
            mb.emissive = 1.2f
            mb.addBox(-8f, 4.4f, -9.85f, 3.2f, 0.18f, 0.06f, 0.98f, 0.80f, 0.16f)
            mb.addBox(8f, 4.4f, -9.85f, 3.2f, 0.18f, 0.06f, 0.0f, 0.88f, 1.0f)
            mb.emissive = 0f
            // Rotating raised podium disc
            val radius = 3.25f
            val innerRing = 2.98f
            val segs = 28
            for (i in 0 until segs) {
                val a0 = (i.toFloat() / segs) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segs) * 2f * PI.toFloat()
                val x0 = cos(a0) * radius; val z0 = sin(a0) * radius
                val x1 = cos(a1) * radius; val z1 = sin(a1) * radius
                val ix0 = cos(a0) * innerRing; val iz0 = sin(a0) * innerRing
                val ix1 = cos(a1) * innerRing; val iz1 = sin(a1) * innerRing
                mb.addTriangle(0f, 0.01f, 0f, ix1, 0.01f, iz1, ix0, 0.01f, iz0, 0f, 1f, 0f, 0.22f, 0.24f, 0.29f)
                mb.emissive = 1.1f
                mb.addQuad(ix0, 0.02f, iz0, ix1, 0.02f, iz1, x1, 0.02f, z1, x0, 0.02f, z0, 0.98f, 0.82f, 0.18f)
                mb.emissive = 0f
            }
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
            val mb = MeshBuilder(1024)
            // Quad sculpted circular/blade rear taillights (Template A & B exotic look!)
            mb.addBox(-0.82f, 0.56f, 2.21f, 0.12f, 0.085f, 0.05f, 1.0f, 0.12f, 0.16f)
            mb.addBox(-0.54f, 0.56f, 2.21f, 0.12f, 0.085f, 0.05f, 1.0f, 0.14f, 0.18f)
            mb.addBox(0.54f, 0.56f, 2.21f, 0.12f, 0.085f, 0.05f, 1.0f, 0.14f, 0.18f)
            mb.addBox(0.82f, 0.56f, 2.21f, 0.12f, 0.085f, 0.05f, 1.0f, 0.12f, 0.16f)
            // Slim glowing rear lightbar bridge
            mb.addBox(0f, 0.59f, 2.20f, 0.34f, 0.025f, 0.04f, 1.0f, 0.16f, 0.22f)
            return mb.build()
        }

        fun buildWheelMesh(rimRgb: FloatArray = floatArrayOf(0.82f, 0.86f, 0.92f)): Mesh {
            val mb = MeshBuilder(4096)
            val radius = 0.36f
            val rimRadius = 0.23f
            val halfWidth = 0.17f
            val segments = 12

            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
                val y0 = sin(a0) * radius
                val z0 = cos(a0) * radius
                val y1 = sin(a1) * radius
                val z1 = cos(a1) * radius

                mb.addQuad(-halfWidth, y0, z0, halfWidth, y0, z0, halfWidth, y1, z1, -halfWidth, y1, z1, 0.09f, 0.10f, 0.13f)
                val ry0 = sin(a0) * rimRadius
                val rz0 = cos(a0) * rimRadius
                val ry1 = sin(a1) * rimRadius
                val rz1 = cos(a1) * rimRadius
                mb.addQuad(halfWidth, y0, z0, halfWidth, ry0, rz0, halfWidth, ry1, rz1, halfWidth, y1, z1, 0.14f, 0.15f, 0.18f)
                mb.addQuad(-halfWidth, ry0, rz0, -halfWidth, y0, z0, -halfWidth, y1, z1, -halfWidth, ry1, rz1, 0.14f, 0.15f, 0.18f)

                val isSpoke = (i % 2 == 0)
                val rr = if (isSpoke) rimRgb[0] else rimRgb[0] * 0.25f
                val rg = if (isSpoke) rimRgb[1] else rimRgb[1] * 0.25f
                val rb = if (isSpoke) rimRgb[2] else rimRgb[2] * 0.25f
                mb.emissive = if (isSpoke) 0.22f else 0f
                mb.addTriangle(halfWidth + 0.005f, 0f, 0f, halfWidth + 0.005f, ry0, rz0, halfWidth + 0.005f, ry1, rz1, 1f, 0f, 0f, rr, rg, rb)
                mb.addTriangle(-halfWidth - 0.005f, 0f, 0f, -halfWidth - 0.005f, ry1, rz1, -halfWidth - 0.005f, ry0, rz0, -1f, 0f, 0f, rr, rg, rb)
                mb.emissive = 0f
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
            val ox = s.tangentX * 0.08f
            val oz = s.tangentZ * 0.08f
            mb.addBox(lx, s.y + 3.6f, lz, 0.24f, 3.6f, 0.24f, 0.62f, 0.66f, 0.72f)
            mb.addBox(rx, s.y + 3.6f, rz, 0.24f, 3.6f, 0.24f, 0.62f, 0.66f, 0.72f)
            mb.addQuad(lx - ox, s.y + 6.3f, lz - oz, rx - ox, s.y + 6.3f, rz - oz, rx - ox, s.y + 7.2f, rz - oz, lx - ox, s.y + 7.2f, lz - oz, 0.10f, 0.38f, 0.24f)
            mb.emissive = 0.9f
            mb.addQuad(rx + ox, s.y + 6.3f, rz + oz, lx + ox, s.y + 6.3f, lz + oz, lx + ox, s.y + 7.2f, lz + oz, rx + ox, s.y + 7.2f, rz + oz, accent[0], accent[1], accent[2])
            mb.emissive = 0f
        }

        private fun addTrafficSignalGantry(mb: MeshBuilder, s: TrackSample, hw: Float) {
            val lx = s.x - s.rightX * (hw + 1.0f)
            val lz = s.z - s.rightZ * (hw + 1.0f)
            val rx = s.x + s.rightX * (hw + 1.0f)
            val rz = s.z + s.rightZ * (hw + 1.0f)
            val ox = s.tangentX * 0.08f
            val oz = s.tangentZ * 0.08f
            val barY = s.y + 6.9f
            mb.addBox(lx, s.y + 3.5f, lz, 0.20f, 3.5f, 0.20f, 0.32f, 0.35f, 0.38f)
            mb.addBox(rx, s.y + 3.5f, rz, 0.20f, 3.5f, 0.20f, 0.32f, 0.35f, 0.38f)
            // Overhead steel signal boom (front & back offset to avoid Z-fighting)
            mb.addQuad(lx - ox, barY - 0.16f, lz - oz, rx - ox, barY - 0.16f, rz - oz, rx - ox, barY + 0.16f, rz - oz, lx - ox, barY + 0.16f, lz - oz, 0.34f, 0.38f, 0.42f)
            mb.addQuad(rx + ox, barY - 0.16f, rz + oz, lx + ox, barY - 0.16f, lz + oz, lx + ox, barY + 0.16f, lz + oz, rx + ox, barY + 0.16f, rz + oz, 0.34f, 0.38f, 0.42f)
            // Three hanging urban traffic light housings with glowing lenses
            val offsets = floatArrayOf(-hw * 0.48f, 0f, hw * 0.48f)
            for (k in offsets.indices) {
                val tx = s.x + s.rightX * offsets[k]
                val tz = s.z + s.rightZ * offsets[k]
                mb.addBox(tx, barY - 0.65f, tz, 0.24f, 0.56f, 0.20f, 0.12f, 0.13f, 0.15f)
                mb.emissive = 1.6f
                mb.addBox(tx - s.tangentX * 0.21f, barY - 0.36f, tz - s.tangentZ * 0.21f, 0.12f, 0.12f, 0.04f, 1.0f, 0.16f, 0.14f)
                mb.addBox(tx + s.tangentX * 0.21f, barY - 0.94f, tz + s.tangentZ * 0.21f, 0.12f, 0.12f, 0.04f, 0.14f, 0.96f, 0.34f)
                mb.emissive = 0f
            }
        }

        private fun addPalmTree(
            mb: MeshBuilder,
            x: Float,
            baseY: Float,
            z: Float,
            leanX: Float = 0.6f,
            leanZ: Float = 0f,
        ) {
            // Curved segmented trunk leaning gently over the road (Template B!)
            val segs = 4
            for (k in 0 until segs) {
                val t = (k + 0.5f) / segs
                val bend = t * t
                val sx = x + leanX * bend
                val sz = z + leanZ * bend
                val sy = baseY + t * 7.6f
                val r = 0.26f - t * 0.08f
                mb.addBox(sx, sy, sz, r, 1.05f, r, 0.46f - k * 0.02f, 0.32f - k * 0.01f, 0.19f)
            }
            val cx = x + leanX
            val cy = baseY + 7.7f
            val cz = z + leanZ
            // Lush 8-frond drooping palm canopy
            for (f in 0 until 6) {
                val ang = f * (PI.toFloat() / 3f)
                val dx = cos(ang)
                val dz = sin(ang)
                mb.addBox(cx + dx * 1.45f, cy + 0.15f, cz + dz * 1.45f, 1.35f, 0.16f, 0.55f, 0.14f + (f % 2) * 0.06f, 0.58f + (f % 2) * 0.08f, 0.20f)
                mb.addBox(cx + dx * 2.75f, cy - 0.38f, cz + dz * 2.75f, 0.95f, 0.12f, 0.38f, 0.10f, 0.46f, 0.16f)
            }
            mb.addBox(cx, cy + 0.52f, cz, 0.95f, 0.26f, 0.95f, 0.22f, 0.68f, 0.24f)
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

        private fun isClearOfRoad(
            samples: List<TrackSample>,
            centerIndex: Int,
            x: Float,
            z: Float,
            minClearance: Float,
        ): Boolean {
            val minSq = minClearance * minClearance
            val from = (centerIndex - 70).coerceAtLeast(0)
            val to = (centerIndex + 70).coerceAtMost(samples.lastIndex)
            var idx = from
            while (idx <= to) {
                val s = samples[idx]
                val dx = x - s.x
                val dz = z - s.z
                if (dx * dx + dz * dz < minSq) return false
                idx += 2
            }
            return true
        }

        private fun addSkylinePair(
            mb: MeshBuilder,
            samples: List<TrackSample>,
            sampleIndex: Int,
            a: TrackSample,
            hw: Float,
            i: Int,
            towerBase: FloatArray,
            towerWin: FloatArray,
            accentA: FloatArray,
            accentB: FloatArray,
            tallScale: Float = 1.0f,
        ) {
            val towerLeftX = a.x - a.rightX * (hw + 28f + (i % 4) * 7f)
            val towerLeftZ = a.z - a.rightZ * (hw + 28f + (i % 4) * 7f)
            val h1 = (22f + (i % 4) * 11f) * tallScale
            if (isClearOfRoad(samples, sampleIndex, towerLeftX, towerLeftZ, hw + 10f)) {
                addSkyscraper(mb, towerLeftX, -3f, towerLeftZ, 5.0f, h1, towerBase, towerWin, accentA)
            }

            val towerRightX = a.x + a.rightX * (hw + 30f + ((i + 2) % 4) * 7f)
            val towerRightZ = a.z + a.rightZ * (hw + 30f + ((i + 2) % 4) * 7f)
            val h2 = (26f + ((i + 1) % 4) * 10f) * tallScale
            if (isClearOfRoad(samples, sampleIndex, towerRightX, towerRightZ, hw + 10f)) {
                addSkyscraper(mb, towerRightX, -3f, towerRightZ, 5.2f, h2, towerBase, towerWin, accentB)
            }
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
            val ox = s.tangentX * 0.12f
            val oz = s.tangentZ * 0.12f
            mb.addBox(lx, s.y + 3.4f, lz, 0.35f, 3.4f, 0.35f, 0.78f, 0.80f, 0.84f)
            mb.addBox(rx, s.y + 3.4f, rz, 0.35f, 3.4f, 0.35f, 0.78f, 0.80f, 0.84f)
            mb.addQuad(lx - ox, s.y + 6.1f, lz - oz, rx - ox, s.y + 6.1f, rz - oz, rx - ox, s.y + 7.0f, rz - oz, lx - ox, s.y + 7.0f, lz - oz, r, g, b)
            mb.addQuad(rx + ox, s.y + 6.1f, rz + oz, lx + ox, s.y + 6.1f, lz + oz, lx + ox, s.y + 7.0f, lz + oz, rx + ox, s.y + 7.0f, rz + oz, r, g, b)
        }
    }
}
