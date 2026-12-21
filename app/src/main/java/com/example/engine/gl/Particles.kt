package com.example.engine.gl

import kotlin.math.max
import kotlin.random.Random

/**
 * Pooled CPU particle system. Two pools are kept because they blend differently:
 *  - soft particles (tyre smoke, dust) use normal alpha blending
 *  - hot particles (sparks, nitro flame, speed streaks) are additive
 * Nothing allocates after construction.
 */
class ParticleSystem(
    private val softCapacity: Int = 220,
    private val hotCapacity: Int = 360,
    private val rng: Random = Random(7),
) {
    private class Pool(val cap: Int) {
        val px = FloatArray(cap); val py = FloatArray(cap); val pz = FloatArray(cap)
        val vx = FloatArray(cap); val vy = FloatArray(cap); val vz = FloatArray(cap)
        val life = FloatArray(cap); val maxLife = FloatArray(cap)
        val size0 = FloatArray(cap); val size1 = FloatArray(cap)
        val r = FloatArray(cap); val g = FloatArray(cap); val b = FloatArray(cap); val a = FloatArray(cap)
        val gravity = FloatArray(cap); val drag = FloatArray(cap)
        /** >0 means draw as a velocity-aligned streak of this width instead of a blob. */
        val streakWidth = FloatArray(cap)
        var next = 0
    }

    private val soft = Pool(softCapacity)
    private val hot = Pool(hotCapacity)

    private fun spawn(
        pool: Pool,
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        life: Float, size0: Float, size1: Float,
        r: Float, g: Float, b: Float, a: Float,
        gravity: Float, drag: Float, streakWidth: Float = 0f,
    ) {
        val i = pool.next
        pool.next = (pool.next + 1) % pool.cap
        pool.px[i] = x; pool.py[i] = y; pool.pz[i] = z
        pool.vx[i] = vx; pool.vy[i] = vy; pool.vz[i] = vz
        pool.life[i] = life; pool.maxLife[i] = life
        pool.size0[i] = size0; pool.size1[i] = size1
        pool.r[i] = r; pool.g[i] = g; pool.b[i] = b; pool.a[i] = a
        pool.gravity[i] = gravity; pool.drag[i] = drag
        pool.streakWidth[i] = streakWidth
    }

    private fun jitter(amount: Float): Float = (rng.nextFloat() - 0.5f) * 2f * amount

    fun emitSmoke(x: Float, y: Float, z: Float, carVx: Float, carVz: Float, intensity: Float) {
        val shade = 0.62f + rng.nextFloat() * 0.25f
        spawn(
            soft, x + jitter(0.2f), y + 0.15f, z + jitter(0.2f),
            carVx * 0.18f + jitter(1.2f), 0.9f + rng.nextFloat() * 1.2f, carVz * 0.18f + jitter(1.2f),
            life = 0.8f + rng.nextFloat() * 0.6f, size0 = 0.45f, size1 = 2.1f + intensity * 1.2f,
            r = shade, g = shade, b = shade, a = 0.20f + 0.22f * intensity,
            gravity = 0f, drag = 1.6f,
        )
    }

    fun emitSpark(x: Float, y: Float, z: Float, dirX: Float, dirZ: Float, speed: Float) {
        val s = speed * (0.25f + rng.nextFloat() * 0.5f)
        spawn(
            hot, x, y + 0.25f, z,
            dirX * s + jitter(4f), 2.5f + rng.nextFloat() * 5f, dirZ * s + jitter(4f),
            life = 0.30f + rng.nextFloat() * 0.35f, size0 = 0.09f, size1 = 0.02f,
            r = 1f, g = 0.62f + rng.nextFloat() * 0.3f, b = 0.18f, a = 0.95f,
            gravity = 14f, drag = 0.4f, streakWidth = 0.07f,
        )
    }

    fun emitFlame(x: Float, y: Float, z: Float, backX: Float, backZ: Float, carVx: Float, carVz: Float) {
        spawn(
            hot, x + jitter(0.05f), y + jitter(0.05f), z + jitter(0.05f),
            carVx * 0.7f + backX * (6f + rng.nextFloat() * 8f) + jitter(0.6f), jitter(0.4f),
            carVz * 0.7f + backZ * (6f + rng.nextFloat() * 8f) + jitter(0.6f),
            life = 0.16f + rng.nextFloat() * 0.12f, size0 = 0.30f, size1 = 0.06f,
            r = 0.35f, g = 0.62f, b = 1f, a = 0.85f,
            gravity = 0f, drag = 1.2f,
        )
    }

    /** Wind streak fixed in the world; it appears to rush past because the car moves through it. */
    fun emitWindStreak(x: Float, y: Float, z: Float, dirX: Float, dirZ: Float, length: Float, nitro: Boolean) {
        spawn(
            hot, x, y, z,
            dirX * 0.01f, 0f, dirZ * 0.01f,
            life = 0.22f + rng.nextFloat() * 0.15f, size0 = length, size1 = length,
            r = if (nitro) 0.55f else 0.85f, g = if (nitro) 0.78f else 0.9f, b = 1f, a = if (nitro) 0.55f else 0.32f,
            gravity = 0f, drag = 0f, streakWidth = 0.05f,
        )
        // store direction in velocity direction (tiny) so draw can orient the streak
    }

    fun update(dt: Float) {
        updatePool(soft, dt)
        updatePool(hot, dt)
    }

    private fun updatePool(p: Pool, dt: Float) {
        for (i in 0 until p.cap) {
            if (p.life[i] <= 0f) continue
            p.life[i] -= dt
            if (p.life[i] <= 0f) continue
            val damp = max(0f, 1f - p.drag[i] * dt)
            p.vx[i] *= damp
            p.vz[i] *= damp
            p.vy[i] = p.vy[i] * damp - p.gravity[i] * dt
            p.px[i] += p.vx[i] * dt
            p.py[i] += p.vy[i] * dt
            p.pz[i] += p.vz[i] * dt
        }
    }

    fun clear() {
        for (i in 0 until soft.cap) soft.life[i] = 0f
        for (i in 0 until hot.cap) hot.life[i] = 0f
    }

    fun writeSoft(
        batch: VertexBatch,
        rightX: Float, rightY: Float, rightZ: Float,
        upX: Float, upY: Float, upZ: Float,
    ) {
        val p = soft
        for (i in 0 until p.cap) {
            val l = p.life[i]
            if (l <= 0f) continue
            val t = 1f - l / p.maxLife[i]
            val size = p.size0[i] + (p.size1[i] - p.size0[i]) * t
            val alpha = p.a[i] * (1f - t) * (if (t < 0.1f) t * 10f else 1f)
            batch.blob(p.px[i], p.py[i], p.pz[i], size, p.r[i], p.g[i], p.b[i], alpha, rightX, rightY, rightZ, upX, upY, upZ)
        }
    }

    fun writeHot(
        batch: VertexBatch,
        rightX: Float, rightY: Float, rightZ: Float,
        upX: Float, upY: Float, upZ: Float,
        camX: Float, camY: Float, camZ: Float,
        streakDirX: Float, streakDirZ: Float,
    ) {
        val p = hot
        for (i in 0 until p.cap) {
            val l = p.life[i]
            if (l <= 0f) continue
            val t = 1f - l / p.maxLife[i]
            val alpha = p.a[i] * (1f - t)
            if (p.streakWidth[i] > 0f) {
                val speedSq = p.vx[i] * p.vx[i] + p.vz[i] * p.vz[i] + p.vy[i] * p.vy[i]
                val dx: Float; val dy: Float; val dz: Float
                val len: Float
                if (speedSq < 1f) {
                    // wind streak: oriented along the supplied direction, length stored in size0
                    dx = streakDirX; dy = 0f; dz = streakDirZ
                    len = p.size0[i]
                } else {
                    val inv = 1f / kotlin.math.sqrt(speedSq)
                    dx = p.vx[i] * inv; dy = p.vy[i] * inv; dz = p.vz[i] * inv
                    len = 0.05f + kotlin.math.sqrt(speedSq) * 0.04f
                }
                batch.streak(
                    p.px[i] - dx * len, p.py[i] - dy * len, p.pz[i] - dz * len,
                    p.px[i], p.py[i], p.pz[i],
                    p.streakWidth[i], p.r[i], p.g[i], p.b[i], alpha, camX, camY, camZ,
                )
            } else {
                val size = p.size0[i] + (p.size1[i] - p.size0[i]) * t
                batch.blob(p.px[i], p.py[i], p.pz[i], size, p.r[i], p.g[i], p.b[i], alpha, rightX, rightY, rightZ, upX, upY, upZ)
            }
        }
    }
}

/**
 * Ring buffer of tyre marks. Each wheel keeps its last point; segments are appended while the tyre
 * is sliding and the ring overwrites the oldest marks first.
 */
class SkidMarks(private val capacitySegments: Int = 700) {
    private val x0 = FloatArray(capacitySegments)
    private val z0 = FloatArray(capacitySegments)
    private val x1 = FloatArray(capacitySegments)
    private val z1 = FloatArray(capacitySegments)
    private val y = FloatArray(capacitySegments)
    private val alpha = FloatArray(capacitySegments)
    private var head = 0
    var count = 0
        private set
    var version = 0
        private set

    private val lastX = FloatArray(MAX_WHEELS)
    private val lastZ = FloatArray(MAX_WHEELS)
    private val active = BooleanArray(MAX_WHEELS)

    fun clear() {
        head = 0
        count = 0
        version++
        for (i in 0 until MAX_WHEELS) active[i] = false
    }

    fun wheel(index: Int, wx: Float, wy: Float, wz: Float, slip: Float) {
        if (slip < 0.22f) {
            active[index] = false
            return
        }
        if (!active[index]) {
            active[index] = true
            lastX[index] = wx
            lastZ[index] = wz
            return
        }
        val dx = wx - lastX[index]
        val dz = wz - lastZ[index]
        val d2 = dx * dx + dz * dz
        if (d2 < 0.55f * 0.55f) return
        if (d2 > 9f * 9f) {
            // teleport (restart) - don't draw a streak across the map
            lastX[index] = wx
            lastZ[index] = wz
            return
        }
        val i = head
        x0[i] = lastX[index]; z0[i] = lastZ[index]; x1[i] = wx; z1[i] = wz
        y[i] = wy + 0.045f
        alpha[i] = (0.28f + slip * 0.5f).coerceAtMost(0.78f)
        head = (head + 1) % capacitySegments
        if (count < capacitySegments) count++
        lastX[index] = wx
        lastZ[index] = wz
        version++
    }

    fun write(batch: VertexBatch) {
        for (k in 0 until count) {
            batch.groundSegment(x0[k], z0[k], x1[k], z1[k], y[k], y[k], 0.30f, 0.02f, 0.02f, 0.025f, alpha[k], alpha[k])
        }
    }

    companion object {
        const val MAX_WHEELS = 2
    }
}
