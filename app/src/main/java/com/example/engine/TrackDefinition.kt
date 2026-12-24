package com.example.engine

import kotlin.math.PI
import kotlin.math.atan2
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

        /** Loaded from poly_race_track.glb extras so physics tracks the real 3D circuit geometry. */
        @Volatile
        var customPolyCenterline: Pair<List<FloatArray>, Float>? = null

        fun forLocation(
            location: CircuitLocation,
            seed: Long = System.nanoTime(),
        ): TrackDefinition {
            if (location == CircuitLocation.POLY_CIRCUIT) {
                val poly = customPolyCenterline
                if (poly != null && poly.first.size >= 4) {
                    return fromClosedWaypoints(
                        location = location,
                        seed = seed,
                        waypoints = poly.first,
                        roadHalfWidth = poly.second,
                        laps = 2,
                        segmentLength = 4.0f,
                    )
                }
            }
            val segmentLength = 2.5f
            val finishDistance = location.finishDistanceMeters
            val totalBuilt = finishDistance + 95f
            val count = (totalBuilt / segmentLength).toInt() + 1
            val halfWidth = location.roadHalfWidth

            val seedSalt = when (location) {
                CircuitLocation.LAGOS_COASTAL -> 0L
                CircuitLocation.TOKYO_WANGAN -> 1L
                CircuitLocation.MONACO_RIVIERA -> 2L
                CircuitLocation.DUBAI_STRIP -> 3L
                CircuitLocation.POLY_CIRCUIT -> 4L
            }
            val rng = Random(seed xor seedSalt.shl(20))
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
                CircuitLocation.POLY_CIRCUIT -> 0.0110f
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
                CircuitLocation.POLY_CIRCUIT -> 4.5f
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

        fun fromClosedWaypoints(
            location: CircuitLocation,
            seed: Long,
            waypoints: List<FloatArray>,
            roadHalfWidth: Float,
            laps: Int = 2,
            segmentLength: Float = 4.0f,
        ): TrackDefinition {
            val n = waypoints.size
            val cumDist = FloatArray(n + 1)
            for (i in 0 until n) {
                val a = waypoints[i]
                val b = waypoints[(i + 1) % n]
                val dx = b[0] - a[0]
                val dy = b[1] - a[1]
                val dz = b[2] - a[2]
                cumDist[i + 1] = cumDist[i] + sqrt(dx * dx + dy * dy + dz * dz)
            }
            val lapLength = cumDist[n].coerceAtLeast(10f)
            val finishDistance = lapLength * laps
            val totalBuilt = finishDistance + 100f
            val count = (totalBuilt / segmentLength).toInt() + 1

            fun pointAt(dist: Float): FloatArray {
                var d = dist % lapLength
                if (d < 0f) d += lapLength
                var idx = 0
                while (idx < n - 1 && cumDist[idx + 1] < d) idx++
                val segLen = (cumDist[idx + 1] - cumDist[idx]).coerceAtLeast(0.0001f)
                val t = ((d - cumDist[idx]) / segLen).coerceIn(0f, 1f)
                val a = waypoints[idx]
                val b = waypoints[(idx + 1) % n]
                return floatArrayOf(
                    a[0] + (b[0] - a[0]) * t,
                    a[1] + (b[1] - a[1]) * t,
                    a[2] + (b[2] - a[2]) * t,
                )
            }

            val rawPts = Array(count) { i -> pointAt(i * segmentLength) }
            val samples = ArrayList<TrackSample>(count)
            var prevHeading = 0f
            var hasHeading = false

            for (i in 0 until count) {
                val p = rawPts[i]
                val prev = rawPts[(i - 1).coerceAtLeast(0)]
                val next = rawPts[(i + 1).coerceAtMost(count - 1)]
                val dx = next[0] - prev[0]
                val dy = next[1] - prev[1]
                val dz = next[2] - prev[2]
                val len3 = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.0001f)
                val ntx = dx / len3
                val nty = dy / len3
                val ntz = dz / len3

                var heading = atan2(dx, -dz)
                if (hasHeading) {
                    var delta = heading - prevHeading
                    while (delta > PI.toFloat()) delta -= (2f * PI.toFloat())
                    while (delta < -PI.toFloat()) delta += (2f * PI.toFloat())
                    heading = prevHeading + delta
                }
                prevHeading = heading
                hasHeading = true

                val hLen = sqrt(dx * dx + dz * dz).coerceAtLeast(0.0001f)
                val rx = -dz / hLen
                val rz = dx / hLen

                samples.add(
                    TrackSample(
                        index = i,
                        distance = i * segmentLength,
                        x = p[0],
                        y = p[1],
                        z = p[2],
                        tangentX = ntx,
                        tangentY = nty,
                        tangentZ = ntz,
                        rightX = rx,
                        rightZ = rz,
                        headingRad = heading,
                        roadHalfWidth = roadHalfWidth,
                    ),
                )
            }

            return TrackDefinition(
                location = location,
                seed = seed,
                samples = samples,
                segmentLength = segmentLength,
                finishDistance = finishDistance,
            )
        }
    }
}
