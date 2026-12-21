package com.example.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class TrackSample(
    val index: Int,
    val distance: Float,
    val x: Float,
    val y: Float,
    val z: Float,
    val tangentX: Float,
    val tangentY: Float,
    val tangentZ: Float,
    val rightX: Float,
    val rightZ: Float,
    val headingRad: Float,
    val roadHalfWidth: Float,
)

data class MutableTrackSample(
    var index: Int = 0,
    var distance: Float = 0f,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var tangentX: Float = 0f,
    var tangentY: Float = 0f,
    var tangentZ: Float = -1f,
    var rightX: Float = 1f,
    var rightZ: Float = 0f,
    var headingRad: Float = 0f,
    var roadHalfWidth: Float = 9f,
)

data class TrackProjection(
    var sampleIndex: Int = 0,
    var distance: Float = 0f,
    var centerX: Float = 0f,
    var centerY: Float = 0f,
    var centerZ: Float = 0f,
    var tangentX: Float = 0f,
    var tangentZ: Float = -1f,
    var rightX: Float = 1f,
    var rightZ: Float = 0f,
    var headingRad: Float = 0f,
    var lateralOffset: Float = 0f,
    var roadHalfWidth: Float = 9f,
)

private data class CurvePulse(
    val start: Float,
    val end: Float,
    val amplitude: Float,
)

private data class ElevationHill(
    val start: Float,
    val end: Float,
    val height: Float,
)

class TrackDefinition(
    val location: CircuitLocation,
    val seed: Long,
    val samples: List<TrackSample>,
    val segmentLength: Float,
    val finishDistance: Float,
) {
    val totalBuiltLength: Float = (samples.size - 1) * segmentLength

    fun sampleAtDistanceInto(s: Float, out: MutableTrackSample) {
        val clamped = s.coerceIn(0f, totalBuiltLength)
        val exactIndex = clamped / segmentLength
        val i0 = exactIndex.toInt().coerceIn(0, samples.lastIndex - 1)
        val i1 = i0 + 1
        val t = (exactIndex - i0).coerceIn(0f, 1f)
        val a = samples[i0]
        val b = samples[i1]
        val tx = a.tangentX + (b.tangentX - a.tangentX) * t
        val ty = a.tangentY + (b.tangentY - a.tangentY) * t
        val tz = a.tangentZ + (b.tangentZ - a.tangentZ) * t
        val len = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(0.0001f)
        val rx = a.rightX + (b.rightX - a.rightX) * t
        val rz = a.rightZ + (b.rightZ - a.rightZ) * t
        val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(0.0001f)

        out.index = i0
        out.distance = clamped
        out.x = a.x + (b.x - a.x) * t
        out.y = a.y + (b.y - a.y) * t
        out.z = a.z + (b.z - a.z) * t
        out.tangentX = tx / len
        out.tangentY = ty / len
        out.tangentZ = tz / len
        out.rightX = rx / rLen
        out.rightZ = rz / rLen
        out.headingRad = a.headingRad + (b.headingRad - a.headingRad) * t
        out.roadHalfWidth = a.roadHalfWidth + (b.roadHalfWidth - a.roadHalfWidth) * t
    }

    /** Signed heading change per meter (positive = turning right) averaged over [window] meters ahead. */
    fun curvatureAt(s: Float, window: Float = 10f): Float {
        val i0 = (s / segmentLength).toInt().coerceIn(0, samples.lastIndex - 1)
        val i1 = ((s + window) / segmentLength).toInt().coerceIn(i0 + 1, samples.lastIndex)
        val dh = samples[i1].headingRad - samples[i0].headingRad
        return dh / ((i1 - i0) * segmentLength)
    }

    /** Largest absolute curvature in [from, from + lookAhead]; the AI uses it to pick corner speeds. */
    fun maxCurvatureAhead(from: Float, lookAhead: Float): Float {
        var best = 0f
        var d = from
        val end = from + lookAhead
        while (d <= end) {
            val c = kotlin.math.abs(curvatureAt(d, 12f))
            if (c > best) best = c
            d += 10f
        }
        return best
    }

    val chunkCount: Int
        get() = (samples.lastIndex + CHUNK_SAMPLES - 1) / CHUNK_SAMPLES

    fun sampleAtDistance(s: Float): TrackSample {
        val tmp = MutableTrackSample()
        sampleAtDistanceInto(s, tmp)
        return TrackSample(
            index = tmp.index,
            distance = tmp.distance,
            x = tmp.x,
            y = tmp.y,
            z = tmp.z,
            tangentX = tmp.tangentX,
            tangentY = tmp.tangentY,
            tangentZ = tmp.tangentZ,
            rightX = tmp.rightX,
            rightZ = tmp.rightZ,
            headingRad = tmp.headingRad,
            roadHalfWidth = tmp.roadHalfWidth,
        )
    }

    fun projectPointInto(x: Float, z: Float, hintIndex: Int, out: TrackProjection) {
        val windowBack = (35f / segmentLength).toInt().coerceAtLeast(12)
        val windowFwd = (60f / segmentLength).toInt().coerceAtLeast(18)
        val startSearch = (hintIndex - windowBack).coerceAtLeast(0)
        val endSearch = (hintIndex + windowFwd).coerceAtMost(samples.lastIndex)

        var bestIdx = startSearch
        var bestDistSq = Float.MAX_VALUE
        for (i in startSearch..endSearch) {
            val s = samples[i]
            val dx = x - s.x
            val dz = z - s.z
            val dSq = dx * dx + dz * dz
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                bestIdx = i
            }
        }

        if (bestDistSq > 900f) {
            for (i in samples.indices) {
                val s = samples[i]
                val dx = x - s.x
                val dz = z - s.z
                val dSq = dx * dx + dz * dz
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestIdx = i
                }
            }
        }

        val segStartIdx = when {
            bestIdx == 0 -> 0
            bestIdx >= samples.lastIndex -> samples.lastIndex - 1
            else -> {
                val cur = samples[bestIdx]
                val dx = x - cur.x
                val dz = z - cur.z
                val along = dx * cur.tangentX + dz * cur.tangentZ
                if (along < 0f) bestIdx - 1 else bestIdx
            }
        }

        val a = samples[segStartIdx]
        val b = samples[segStartIdx + 1]
        val segDx = b.x - a.x
        val segDz = b.z - a.z
        val segLenSq = (segDx * segDx + segDz * segDz).coerceAtLeast(0.0001f)
        val frac = (((x - a.x) * segDx + (z - a.z) * segDz) / segLenSq).coerceIn(0f, 1f)

        val cx = a.x + segDx * frac
        val cy = a.y + (b.y - a.y) * frac
        val cz = a.z + segDz * frac
        val tx = a.tangentX + (b.tangentX - a.tangentX) * frac
        val tz = a.tangentZ + (b.tangentZ - a.tangentZ) * frac
        val tLen = sqrt(tx * tx + tz * tz).coerceAtLeast(0.0001f)
        val ntx = tx / tLen
        val ntz = tz / tLen
        val nrx = -ntz
        val nrz = ntx

        out.sampleIndex = segStartIdx
        out.distance = a.distance + segmentLength * frac
        out.centerX = cx
        out.centerY = cy
        out.centerZ = cz
        out.tangentX = ntx
        out.tangentZ = ntz
        out.rightX = nrx
        out.rightZ = nrz
        out.headingRad = a.headingRad + (b.headingRad - a.headingRad) * frac
        out.lateralOffset = (x - cx) * nrx + (z - cz) * nrz
        out.roadHalfWidth = a.roadHalfWidth + (b.roadHalfWidth - a.roadHalfWidth) * frac
    }

    fun projectPoint(x: Float, z: Float, hintIndex: Int): TrackProjection {
        val proj = TrackProjection()
        projectPointInto(x, z, hintIndex, proj)
        return proj
    }

    companion object {
        /** Number of 2.5m samples per streamed mesh chunk (160m of road). */
        const val CHUNK_SAMPLES = 64

        fun forLocation(
            location: CircuitLocation,
            seed: Long = System.nanoTime(),
        ): TrackDefinition {
            val segmentLength = 2.5f
            val finishDistance = location.finishDistanceMeters
            val totalBuilt = finishDistance + 95f
            val count = (totalBuilt / segmentLength).toInt() + 1
            val halfWidth = location.roadHalfWidth

            val rng = Random(seed xor location.ordinal.toLong().shl(20))
            val curves = generateRandomCurvePulses(location, finishDistance, rng)
            val hills = generateRandomElevationHills(location, finishDistance, rng)

            val samples = ArrayList<TrackSample>(count)
            var x = 0f
            var y = 0f
            var z = 0f
            var heading = 0f

            for (i in 0 until count) {
                val s = i * segmentLength
                val curvature = evaluateCurves(curves, s)
                val nextS = (s + segmentLength).coerceAtMost(totalBuilt)
                val elev = evaluateHills(hills, s, location)
                val nextElev = evaluateHills(hills, nextS, location)

                val tx = sin(heading)
                val tz = -cos(heading)
                val dy = nextElev - elev
                val tLen = sqrt(tx * tx + dy * dy / (segmentLength * segmentLength) + tz * tz)
                    .coerceAtLeast(0.0001f)
                val ty = (dy / segmentLength) / tLen
                val ntx = tx / tLen
                val ntz = tz / tLen
                val rx = cos(heading)
                val rz = sin(heading)

                samples.add(
                    TrackSample(
                        index = i,
                        distance = s,
                        x = x,
                        y = elev,
                        z = z,
                        tangentX = ntx,
                        tangentY = ty,
                        tangentZ = ntz,
                        rightX = rx,
                        rightZ = rz,
                        headingRad = heading,
                        roadHalfWidth = halfWidth,
                    ),
                )

                heading = (heading + curvature * segmentLength).coerceIn(-1.25f, 1.25f)
                x += sin(heading) * segmentLength
                z -= cos(heading) * segmentLength
                y = elev
            }

            return TrackDefinition(
                location = location,
                seed = seed,
                samples = samples,
                segmentLength = segmentLength,
                finishDistance = finishDistance,
            )
        }

        private fun generateRandomCurvePulses(
            location: CircuitLocation,
            finishDistance: Float,
            rng: Random,
        ): List<CurvePulse> {
            val pulses = ArrayList<CurvePulse>(6)
            var cursor = 95f + rng.nextFloat() * 45f
            var sign = if (rng.nextBoolean()) 1f else -1f
            val baseSharpness = when (location) {
                CircuitLocation.MONACO_RIVIERA -> 0.0145f
                CircuitLocation.TOKYO_WANGAN -> 0.0125f
                CircuitLocation.LAGOS_COASTAL -> 0.0105f
                CircuitLocation.DUBAI_STRIP -> 0.0085f
            }

            // Keep net heading bounded so track always flows forward without self-crossing
            var cumulativeAngle = 0f
            while (cursor < finishDistance - 240f) {
                val length = 155f + rng.nextFloat() * 115f
                val end = (cursor + length).coerceAtMost(finishDistance - 110f)
                if (end - cursor < 100f) break

                // Bias turn direction back toward center if cumulative heading gets wide
                if (cumulativeAngle > 0.55f) sign = -1f
                if (cumulativeAngle < -0.55f) sign = 1f

                val amp = sign * baseSharpness * (0.72f + rng.nextFloat() * 0.52f)
                pulses.add(CurvePulse(cursor, end, amp))
                cumulativeAngle += amp * (end - cursor) * 0.5f

                sign = if (rng.nextFloat() < 0.78f) -sign else sign
                cursor = end + 28f + rng.nextFloat() * 55f
            }
            return pulses
        }

        private fun generateRandomElevationHills(
            location: CircuitLocation,
            finishDistance: Float,
            rng: Random,
        ): List<ElevationHill> {
            val hills = ArrayList<ElevationHill>(10)
            val maxRise = when (location) {
                CircuitLocation.LAGOS_COASTAL -> 5.8f
                CircuitLocation.TOKYO_WANGAN -> 5.0f
                CircuitLocation.MONACO_RIVIERA -> 6.5f
                CircuitLocation.DUBAI_STRIP -> 3.4f
            }
            // A rolling series of crests and dips (bridges, flyovers, hill climbs) instead of a single bump.
            var cursor = 260f + rng.nextFloat() * 160f
            while (cursor < finishDistance - 420f) {
                val len = 320f + rng.nextFloat() * 260f
                val end = (cursor + len).coerceAtMost(finishDistance - 160f)
                if (end - cursor < 200f) break
                val rise = maxRise * (0.45f + rng.nextFloat() * 0.65f)
                hills.add(ElevationHill(cursor, end, rise))
                cursor = end + 90f + rng.nextFloat() * 260f
            }
            return hills
        }

        private fun smoothPulse(s: Float, start: Float, end: Float): Float {
            if (s <= start || s >= end) return 0f
            val t = (s - start) / (end - start)
            return 0.5f * (1f - cos(2f * PI.toFloat() * t))
        }

        private fun evaluateCurves(pulses: List<CurvePulse>, s: Float): Float {
            var sum = 0f
            for (i in pulses.indices) {
                val p = pulses[i]
                sum += p.amplitude * smoothPulse(s, p.start, p.end)
            }
            return sum
        }

        private fun evaluateHills(hills: List<ElevationHill>, s: Float, location: CircuitLocation): Float {
            var h = if (location == CircuitLocation.TOKYO_WANGAN) 3.6f else 0f
            for (i in hills.indices) {
                val hill = hills[i]
                h += hill.height * smoothPulse(s, hill.start, hill.end)
            }
            return h
        }
    }
}
