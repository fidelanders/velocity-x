package com.example.engine

import kotlin.math.abs
import kotlin.math.max

data class TrafficCar(
    val id: Int,
    var distance: Float,
    var lateralOffset: Float,
    var targetLateralOffset: Float,
    var speedMetersPerSec: Float,
    val normalSpeedMetersPerSec: Float,
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var yawRad: Float = 0f,
    var wheelSpinRad: Float = 0f,
    val colorRgb: FloatArray,
    val isRival: Boolean,
    var passedByPlayer: Boolean = false,
    var crashed: Boolean = false,
    var crashSpinRad: Float = 0f,
    var crashRecoverySec: Float = 0f,
)

class TrafficManager {
    private val _cars = ArrayList<TrafficCar>(28)
    val cars: List<TrafficCar> get() = _cars

    private val scratchSample = MutableTrackSample()
    private val laneOffsets = FloatArray(4)
    private var laneChangeTimerSec: Float = 0f

    fun reset(track: TrackDefinition, count: Int) {
        _cars.clear()
        laneChangeTimerSec = 0f
        if (count <= 0) return

        val hw = track.location.roadHalfWidth
        laneOffsets[0] = -hw * 0.64f
        laneOffsets[1] = -hw * 0.22f
        laneOffsets[2] = hw * 0.22f
        laneOffsets[3] = hw * 0.64f

        val palette = listOf(
            floatArrayOf(0.92f, 0.94f, 0.96f), // Pearl White
            floatArrayOf(0.92f, 0.16f, 0.22f), // Crimson Coupe
            floatArrayOf(0.98f, 0.72f, 0.10f), // Lagos Gold Taxi/Sport
            floatArrayOf(0.14f, 0.56f, 0.94f), // Azure Sedan
            floatArrayOf(0.06f, 0.72f, 0.44f), // Emerald GT
            floatArrayOf(0.22f, 0.24f, 0.30f), // Gunmetal Coupe
        )

        val usableStart = 68f
        val usableEnd = (track.finishDistance - 55f).coerceAtLeast(usableStart + 100f)
        val spacing = (usableEnd - usableStart) / count.coerceAtLeast(1)

        for (i in 0 until count) {
            val s = usableStart + i * spacing + ((i % 3) * 6.5f)
            val laneIdx = (i * 3 + (i / 4)) % laneOffsets.size
            val lane = laneOffsets[laneIdx]
            val isRival = (i % 4 == 0)
            val baseSpeed = if (isRival) {
                40f + (i % 3) * 4.5f
            } else {
                23f + (i % 5) * 3.0f
            }
            val car = TrafficCar(
                id = i,
                distance = s.coerceAtMost(usableEnd),
                lateralOffset = lane,
                targetLateralOffset = lane,
                speedMetersPerSec = baseSpeed,
                normalSpeedMetersPerSec = baseSpeed,
                colorRgb = palette[i % palette.size],
                isRival = isRival,
            )
            syncWorldPosition(car, track)
            _cars.add(car)
        }
    }

    fun update(dt: Float, track: TrackDefinition, playerDistance: Float, raceActive: Boolean) {
        if (!raceActive || _cars.isEmpty()) return

        val hw = track.location.roadHalfWidth
        laneOffsets[0] = -hw * 0.64f
        laneOffsets[1] = -hw * 0.22f
        laneOffsets[2] = hw * 0.22f
        laneOffsets[3] = hw * 0.64f

        laneChangeTimerSec += dt
        val shouldSwitchLane = laneChangeTimerSec > 2.2f
        if (shouldSwitchLane) {
            laneChangeTimerSec = 0f
        }

        val smoothFactor = (1f - kotlin.math.exp((-2.8f * dt).toDouble()).toFloat()).coerceIn(0f, 1f)

        for (i in _cars.indices) {
            val car = _cars[i]

            if (car.crashed) {
                car.crashRecoverySec -= dt
                car.speedMetersPerSec = max(0f, car.speedMetersPerSec - 28f * dt)
                car.distance += car.speedMetersPerSec * dt
                if (car.crashRecoverySec <= 0f) {
                    car.crashed = false
                    car.crashSpinRad = 0f
                    car.speedMetersPerSec = car.normalSpeedMetersPerSec * 0.7f
                }
                syncWorldPosition(car, track)
                continue
            }

            var effectiveSpeed = car.speedMetersPerSec
            if (car.speedMetersPerSec < car.normalSpeedMetersPerSec) {
                car.speedMetersPerSec = (car.speedMetersPerSec + 10f * dt).coerceAtMost(car.normalSpeedMetersPerSec)
            }
            for (j in _cars.indices) {
                if (i == j) continue
                val other = _cars[j]
                val ds = other.distance - car.distance
                if (ds in 0f..15f && abs(other.lateralOffset - car.lateralOffset) < 2.3f) {
                    effectiveSpeed = minOf(effectiveSpeed, other.speedMetersPerSec * 0.90f)
                }
            }

            car.distance += effectiveSpeed * dt
            car.wheelSpinRad = (car.wheelSpinRad + (effectiveSpeed / 0.34f) * dt) % (2f * Math.PI.toFloat())

            if (shouldSwitchLane && (car.id % 3 == ((playerDistance.toInt() / 20) % 3))) {
                val nextLane = laneOffsets[(car.id + (playerDistance.toInt() / 50)) % laneOffsets.size]
                car.targetLateralOffset = nextLane
            }
            val latDiff = car.targetLateralOffset - car.lateralOffset
            car.lateralOffset += latDiff * smoothFactor

            if (car.distance < playerDistance - 40f) {
                val spawnCandidate = playerDistance + 180f + (car.id % 5) * 24f
                if (spawnCandidate < track.finishDistance - 45f) {
                    car.distance = spawnCandidate
                    car.lateralOffset = laneOffsets[(car.id + 1) % laneOffsets.size]
                    car.targetLateralOffset = car.lateralOffset
                    car.speedMetersPerSec = car.normalSpeedMetersPerSec
                    car.passedByPlayer = false
                    car.crashed = false
                    car.crashSpinRad = 0f
                }
            } else if (car.distance > track.totalBuiltLength - 10f) {
                car.distance = track.totalBuiltLength - 10f
                car.speedMetersPerSec = max(0f, car.speedMetersPerSec - 20f * dt)
            }

            syncWorldPosition(car, track)
        }
    }

    private fun syncWorldPosition(car: TrafficCar, track: TrackDefinition) {
        track.sampleAtDistanceInto(car.distance, scratchSample)
        car.x = scratchSample.x + scratchSample.rightX * car.lateralOffset
        car.y = scratchSample.y
        car.z = scratchSample.z + scratchSample.rightZ * car.lateralOffset
        car.yawRad = scratchSample.headingRad + car.crashSpinRad
    }
}
