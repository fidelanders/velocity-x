package com.example.engine

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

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
    // --- rival racer state (unused by ambient traffic) ---
    /** Index into CarPreset.entries used to pick the rival's body style. */
    var presetIndex: Int = 0,
    val topSpeedMetersPerSec: Float = 0f,
    val accelMetersPerSec2: Float = 0f,
    val skill: Float = 1f,
    var finished: Boolean = false,
    var finishTimeSec: Float = 0f,
    var laneThinkTimerSec: Float = 0f,
    var brakeLightOn: Boolean = false,
)

class TrafficManager {
    private val _cars = ArrayList<TrafficCar>(32)
    private val _rivals = ArrayList<TrafficCar>(8)
    private val all = ArrayList<TrafficCar>(40)

    /** Ambient road traffic. */
    val cars: List<TrafficCar> get() = _cars

    /** AI racers competing for position. */
    val rivals: List<TrafficCar> get() = _rivals

    /** Seconds of live race time; used to order finishers. */
    var raceClockSec: Float = 0f
        private set

    private val scratchSample = MutableTrackSample()
    private val laneOffsets = FloatArray(4)
    private var laneChangeTimerSec: Float = 0f

    private fun refreshLanes(track: TrackDefinition) {
        val hw = track.location.roadHalfWidth
        laneOffsets[0] = -hw * 0.64f
        laneOffsets[1] = -hw * 0.22f
        laneOffsets[2] = hw * 0.22f
        laneOffsets[3] = hw * 0.64f
    }

    fun reset(
        track: TrackDefinition,
        trafficCount: Int,
        rivalCount: Int = 0,
        playerPreset: CarPreset = CarPreset.PHANTOM_GT,
    ) {
        _cars.clear()
        _rivals.clear()
        all.clear()
        laneChangeTimerSec = 0f
        raceClockSec = 0f
        refreshLanes(track)

        if (trafficCount > 0) {
            val palette = listOf(
                floatArrayOf(0.92f, 0.94f, 0.96f), // Pearl White
                floatArrayOf(0.92f, 0.16f, 0.22f), // Crimson Coupe
                floatArrayOf(0.98f, 0.72f, 0.10f), // Lagos Gold Taxi/Sport
                floatArrayOf(0.14f, 0.56f, 0.94f), // Azure Sedan
                floatArrayOf(0.06f, 0.72f, 0.44f), // Emerald GT
                floatArrayOf(0.22f, 0.24f, 0.30f), // Gunmetal Coupe
            )

            // Traffic starts beyond the rival grid so the opening straight is clean.
            val usableStart = if (rivalCount > 0) 120f else 68f
            val usableEnd = (track.finishDistance - 55f).coerceAtLeast(usableStart + 100f)
            val spacing = (usableEnd - usableStart) / trafficCount.coerceAtLeast(1)

            for (i in 0 until trafficCount) {
                val s = usableStart + i * spacing + ((i % 3) * 6.5f)
                val laneIdx = (i * 3 + (i / 4)) % laneOffsets.size
                val lane = laneOffsets[laneIdx]
                val baseSpeed = 23f + (i % 5) * 3.0f
                val car = TrafficCar(
                    id = i,
                    distance = s.coerceAtMost(usableEnd),
                    lateralOffset = lane,
                    targetLateralOffset = lane,
                    speedMetersPerSec = baseSpeed,
                    normalSpeedMetersPerSec = baseSpeed,
                    colorRgb = palette[i % palette.size],
                    isRival = false,
                )
                syncWorldPosition(car, track, 0f, 1f)
                _cars.add(car)
                all.add(car)
            }
        }

        // Rivals line up on the grid in front of the player's start slot (player starts at 12m, centre).
        val presets = CarPreset.entries
        for (k in 0 until rivalCount) {
            val row = k / 2
            val side = if (k % 2 == 0) -1f else 1f
            val skill = 0.90f + ((k * 37) % 11) / 100f // 0.90 .. 1.00, deterministic per slot
            val presetIdx = (playerPreset.ordinal + 1 + k) % presets.size
            val rp = presets[presetIdx]
            val top = rp.maxSpeedMetersPerSec * (0.86f + 0.11f * skill)
            val lateral = side * (3.1f + (row % 2) * 0.9f)
            val car = TrafficCar(
                id = 1000 + k,
                distance = 12f + 9f + row * 9.5f,
                lateralOffset = lateral,
                targetLateralOffset = lateral,
                speedMetersPerSec = 0f,
                normalSpeedMetersPerSec = top,
                colorRgb = floatArrayOf(1f, 1f, 1f),
                isRival = true,
                presetIndex = presetIdx,
                topSpeedMetersPerSec = top,
                accelMetersPerSec2 = rp.accelPower * (0.80f + 0.16f * skill),
                skill = skill,
            )
            syncWorldPosition(car, track, 0f, 1f)
            _rivals.add(car)
            all.add(car)
        }
    }

    fun update(dt: Float, track: TrackDefinition, playerDistance: Float, raceActive: Boolean) {
        if (!raceActive || all.isEmpty()) return
        refreshLanes(track)
        raceClockSec += dt

        laneChangeTimerSec += dt
        val shouldSwitchLane = laneChangeTimerSec > 2.2f
        if (shouldSwitchLane) {
            laneChangeTimerSec = 0f
        }
        val smoothFactor = (1f - exp((-2.8f * dt).toDouble()).toFloat()).coerceIn(0f, 1f)

        for (i in _cars.indices) {
            updateTraffic(_cars[i], dt, track, playerDistance, shouldSwitchLane, smoothFactor)
        }
        for (i in _rivals.indices) {
            updateRival(_rivals[i], dt, track, playerDistance)
        }
    }

    private fun updateTraffic(
        car: TrafficCar,
        dt: Float,
        track: TrackDefinition,
        playerDistance: Float,
        shouldSwitchLane: Boolean,
        smoothFactor: Float,
    ) {
        if (car.crashed) {
            tickCrashed(car, dt, track, recoveredSpeedFactor = 0.7f)
            return
        }

        var effectiveSpeed = car.speedMetersPerSec
        if (car.speedMetersPerSec < car.normalSpeedMetersPerSec) {
            car.speedMetersPerSec = (car.speedMetersPerSec + 10f * dt).coerceAtMost(car.normalSpeedMetersPerSec)
        }
        for (j in all.indices) {
            val other = all[j]
            if (other === car) continue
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
        val before = car.lateralOffset
        val latDiff = car.targetLateralOffset - car.lateralOffset
        car.lateralOffset += latDiff * smoothFactor
        val latVel = (car.lateralOffset - before) / max(dt, 0.0001f)

        if (car.distance < playerDistance - 40f) {
            val spawnCandidate = playerDistance + 180f + (car.id % 5) * 24f
            val lane = laneOffsets[(car.id + 1) % laneOffsets.size]
            if (spawnCandidate < track.finishDistance - 45f && laneIsClear(car, spawnCandidate, lane)) {
                car.distance = spawnCandidate
                car.lateralOffset = lane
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

        syncWorldPosition(car, track, latVel, max(effectiveSpeed, 4f))
    }

    private fun laneIsClear(self: TrafficCar, distance: Float, lane: Float): Boolean {
        for (j in all.indices) {
            val o = all[j]
            if (o === self) continue
            if (abs(o.distance - distance) < 14f && abs(o.lateralOffset - lane) < 2.6f) return false
        }
        return true
    }

    private fun tickCrashed(car: TrafficCar, dt: Float, track: TrackDefinition, recoveredSpeedFactor: Float) {
        car.crashRecoverySec -= dt
        car.speedMetersPerSec = max(0f, car.speedMetersPerSec - 28f * dt)
        car.distance += car.speedMetersPerSec * dt
        car.wheelSpinRad = (car.wheelSpinRad + (car.speedMetersPerSec / 0.34f) * dt) % (2f * Math.PI.toFloat())
        car.brakeLightOn = true
        if (car.crashRecoverySec <= 0f) {
            car.crashed = false
            car.crashSpinRad = 0f
            car.speedMetersPerSec = car.normalSpeedMetersPerSec * recoveredSpeedFactor
        }
        syncWorldPosition(car, track, 0f, 1f)
    }

    // ---------------------------------------------------------------------------------------
    // Rival AI
    // ---------------------------------------------------------------------------------------
    private fun updateRival(car: TrafficCar, dt: Float, track: TrackDefinition, playerDistance: Float) {
        if (car.crashed) {
            tickCrashed(car, dt, track, recoveredSpeedFactor = 0.5f)
            return
        }

        if (!car.finished && car.distance >= track.finishDistance) {
            car.finished = true
            car.finishTimeSec = raceClockSec
        }

        var target = car.topSpeedMetersPerSec
        if (car.finished) {
            target = 0f
        } else {
            // Corner speed from upcoming curvature
            val curv = track.maxCurvatureAhead(car.distance, 55f)
            if (curv > 0.0008f) {
                val cornerLimit = sqrt(RIVAL_LATERAL_ACCEL * car.skill / curv)
                target = min(target, cornerLimit)
            }
            // Rubber banding keeps the pack close enough to be exciting without cheating wildly.
            val gap = car.distance - playerDistance // + : rival ahead of player
            val slowFactor = ((gap - 30f) / 220f).coerceIn(0f, 1f) * 0.14f
            val catchUpFactor = ((-gap - 25f) / 160f).coerceIn(0f, 1f) * 0.09f
            target *= (1f - slowFactor + catchUpFactor)

            // Lane management: find a free lane when something slower sits ahead
            car.laneThinkTimerSec -= dt
            if (car.laneThinkTimerSec <= 0f) {
                car.laneThinkTimerSec = 0.55f + (car.id % 3) * 0.15f
                car.targetLateralOffset = chooseLane(car)
            }
            // Don't ram the back of slower cars in our lane
            for (j in all.indices) {
                val o = all[j]
                if (o === car) continue
                val ds = o.distance - car.distance
                if (ds in 0f..32f && abs(o.lateralOffset - car.lateralOffset) < 2.4f) {
                    target = min(target, max(o.speedMetersPerSec * 0.96f, 8f))
                }
            }
        }

        val speed = car.speedMetersPerSec
        car.brakeLightOn = speed > target + 1.5f
        car.speedMetersPerSec = if (speed < target) {
            val headroom = (1f - speed / max(car.topSpeedMetersPerSec, 1f)).coerceIn(0.12f, 1f)
            min(target, speed + car.accelMetersPerSec2 * headroom * dt)
        } else {
            max(target, speed - (if (car.finished) 14f else 34f) * dt)
        }

        car.distance += car.speedMetersPerSec * dt
        car.wheelSpinRad = (car.wheelSpinRad + (car.speedMetersPerSec / 0.34f) * dt) % (2f * Math.PI.toFloat())

        val before = car.lateralOffset
        val smooth = (1f - exp((-3.4f * dt).toDouble()).toFloat()).coerceIn(0f, 1f)
        car.lateralOffset += (car.targetLateralOffset - car.lateralOffset) * smooth
        val latVel = (car.lateralOffset - before) / max(dt, 0.0001f)

        if (car.distance > track.totalBuiltLength - 10f) {
            car.distance = track.totalBuiltLength - 10f
            car.speedMetersPerSec = 0f
        }
        syncWorldPosition(car, track, latVel, max(car.speedMetersPerSec, 5f))
    }

    private fun chooseLane(car: TrafficCar): Float {
        val current = car.targetLateralOffset
        if (!laneBlocked(car, current)) return current
        var best = current
        var bestDelta = Float.MAX_VALUE
        for (k in laneOffsets.indices) {
            val lane = laneOffsets[k]
            if (laneBlocked(car, lane)) continue
            val delta = abs(lane - car.lateralOffset)
            if (delta < bestDelta) {
                bestDelta = delta
                best = lane
            }
        }
        return best
    }

    private fun laneBlocked(car: TrafficCar, lane: Float): Boolean {
        for (j in all.indices) {
            val o = all[j]
            if (o === car) continue
            val ds = o.distance - car.distance
            if (ds in -9f..48f && abs(o.lateralOffset - lane) < 2.7f) {
                // Only slower (or stopped) cars block us
                if (o.speedMetersPerSec < car.speedMetersPerSec + 6f) return true
            }
        }
        return false
    }

    /** 1-based race position of the player relative to the rivals. */
    fun playerPosition(playerDistance: Float, playerFinished: Boolean, playerFinishSec: Float, finishDistance: Float): Int {
        if (_rivals.isEmpty()) return 1
        val playerScore = if (playerFinished) finishDistance + 1000f - playerFinishSec else playerDistance
        var ahead = 0
        for (i in _rivals.indices) {
            val r = _rivals[i]
            val score = if (r.finished) finishDistance + 1000f - r.finishTimeSec else r.distance
            if (score > playerScore) ahead++
        }
        return 1 + ahead
    }

    private fun syncWorldPosition(car: TrafficCar, track: TrackDefinition, lateralVelocity: Float, forwardSpeed: Float) {
        track.sampleAtDistanceInto(car.distance, scratchSample)
        car.x = scratchSample.x + scratchSample.rightX * car.lateralOffset
        car.y = scratchSample.y
        car.z = scratchSample.z + scratchSample.rightZ * car.lateralOffset
        val laneChangeYaw = atan2(lateralVelocity, forwardSpeed).coerceIn(-0.35f, 0.35f)
        car.yawRad = scratchSample.headingRad + laneChangeYaw + car.crashSpinRad
    }

    companion object {
        /** Lateral acceleration budget (m/s^2) the AI is willing to corner at. */
        private const val RIVAL_LATERAL_ACCEL = 54f
    }
}
