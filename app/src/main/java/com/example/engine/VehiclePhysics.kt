package com.example.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class VehiclePhysics(
    var sessionConfig: RaceSessionConfig = RaceSessionConfig(),
) {
    var track: TrackDefinition = TrackDefinition.forLocation(sessionConfig.location, sessionConfig.trackSeed)
        private set

    val trafficManager: TrafficManager = TrafficManager()

    var x: Float = 0f
        private set
    var y: Float = 0f
        private set
    var z: Float = 0f
        private set
    var yaw: Float = 0f
        private set

    var forwardSpeed: Float = 0f
        private set
    var lateralSpeed: Float = 0f
        private set

    var steerVisualAngle: Float = 0f
        private set
    var bodyRollRad: Float = 0f
        private set
    var bodyPitchRad: Float = 0f
        private set
    var wheelSpinRad: Float = 0f
        private set

    var status: RaceStatus = RaceStatus.READY
        private set
    var elapsedMs: Long = 0L
        private set
    var topSpeedKmh: Int = 0
        private set
    var wallHits: Int = 0
        private set
    var carHits: Int = 0
        private set
    var nearMisses: Int = 0
        private set
    var nearMissFlashIntensity: Float = 0f
        private set
    var wallImpactIntensity: Float = 0f
        private set
    var collisionKind: CollisionKind = CollisionKind.NONE
        private set
    var currentDistance: Float = 0f
        private set
    var lateralOffsetNormalized: Float = 0f
        private set
    var isBraking: Boolean = false
        private set
    var nitroNormalized: Float = 1.0f
        private set
    var isNitroActive: Boolean = false
        private set
    var crashRecoveryTimerSec: Float = 0f
        private set

    private var hintSampleIndex: Int = 0
    private var wallHitCooldownSec: Float = 0f
    private var trafficHitCooldownSec: Float = 0f
    private var finishCoastTimerSec: Float = 0f
    private var currentLateralMeters: Float = 0f
    private var smoothedSteer: Float = 0f
    private var elapsedSubMsRemainder: Float = 0f
    private val scratchProjection = TrackProjection()

    init {
        reset()
    }

    fun configure(config: RaceSessionConfig) {
        sessionConfig = config
        track = TrackDefinition.forLocation(config.location, config.trackSeed)
        reset()
    }

    fun reset(newSeed: Long? = null) {
        if (newSeed != null) {
            sessionConfig = sessionConfig.copy(trackSeed = newSeed)
            track = TrackDefinition.forLocation(sessionConfig.location, newSeed)
        }
        val startSample = track.sampleAtDistance(12f)
        x = startSample.x
        y = startSample.y
        z = startSample.z
        yaw = startSample.headingRad
        forwardSpeed = 0f
        lateralSpeed = 0f
        steerVisualAngle = 0f
        bodyRollRad = 0f
        bodyPitchRad = 0f
        wheelSpinRad = 0f
        status = RaceStatus.READY
        elapsedMs = 0L
        elapsedSubMsRemainder = 0f
        topSpeedKmh = 0
        wallHits = 0
        carHits = 0
        nearMisses = 0
        nearMissFlashIntensity = 0f
        wallImpactIntensity = 0f
        collisionKind = CollisionKind.NONE
        currentDistance = startSample.distance
        currentLateralMeters = 0f
        lateralOffsetNormalized = 0f
        isBraking = false
        nitroNormalized = 1.0f
        isNitroActive = false
        crashRecoveryTimerSec = 0f
        smoothedSteer = 0f
        hintSampleIndex = startSample.index
        wallHitCooldownSec = 0f
        trafficHitCooldownSec = 0f
        finishCoastTimerSec = 0f
        trafficManager.reset(track, sessionConfig.gameMode.trafficCount)
    }

    fun pause() {
        if (status == RaceStatus.RACING) {
            status = RaceStatus.PAUSED
        }
    }

    fun resume() {
        if (status == RaceStatus.PAUSED) {
            status = RaceStatus.RACING
        }
    }

    fun step(dtSeconds: Float, input: ControlInput) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)

        if (status == RaceStatus.PAUSED) {
            return
        }

        if (status == RaceStatus.READY) {
            if (input.hasActiveDriveInput) {
                status = RaceStatus.RACING
            } else {
                val idleT = 1f - expDecay(10f, dt)
                steerVisualAngle = lerp(steerVisualAngle, 0f, idleT)
                bodyRollRad = lerp(bodyRollRad, 0f, idleT)
                bodyPitchRad = lerp(bodyPitchRad, 0f, idleT)
                return
            }
        }

        val activeInput = if (status == RaceStatus.FINISHED) {
            finishCoastTimerSec += dt
            ControlInput(throttle = false, brake = finishCoastTimerSec > 0.6f)
        } else {
            val totalMs = elapsedSubMsRemainder + dt * 1000f
            val wholeMs = totalMs.toLong()
            elapsedMs += wholeMs
            elapsedSubMsRemainder = totalMs - wholeMs.toFloat()
            input
        }

        wallHitCooldownSec = max(0f, wallHitCooldownSec - dt)
        trafficHitCooldownSec = max(0f, trafficHitCooldownSec - dt)
        crashRecoveryTimerSec = max(0f, crashRecoveryTimerSec - dt)
        wallImpactIntensity = max(0f, wallImpactIntensity - dt * 2.4f)
        nearMissFlashIntensity = max(0f, nearMissFlashIntensity - dt * 2.2f)
        if (wallImpactIntensity <= 0.01f && crashRecoveryTimerSec <= 0f) {
            collisionKind = CollisionKind.NONE
        }

        val carPreset = sessionConfig.carPreset
        val canMove = crashRecoveryTimerSec <= 0f

        // NOS boost logic
        val wantsNitro = canMove && activeInput.nitro && nitroNormalized > 0.02f &&
            (activeInput.throttle || forwardSpeed > 6f) && status == RaceStatus.RACING
        isNitroActive = wantsNitro
        if (isNitroActive) {
            nitroNormalized = max(0f, nitroNormalized - 0.34f * dt)
        } else {
            nitroNormalized = min(1f, nitroNormalized + 0.09f * dt)
        }

        val maxForwardSpeed = carPreset.maxSpeedMetersPerSec * (if (isNitroActive) 1.18f else 1.0f)
        val maxReverseSpeed = -16.0f
        val engineAccel = carPreset.accelPower * (if (isNitroActive) 1.38f else 1.0f)
        val brakeDecel = 46.0f
        val reverseAccel = 16.0f

        var targetPitch = 0f
        isBraking = canMove && activeInput.brake && forwardSpeed > 1.0f

        if (canMove && (activeInput.throttle || isNitroActive)) {
            val speedRatio = (forwardSpeed / maxForwardSpeed).coerceIn(0f, 1.2f)
            val torqueCurve = (1.0f - 0.54f * speedRatio * speedRatio).coerceAtLeast(0.22f)
            forwardSpeed += engineAccel * torqueCurve * dt
            targetPitch = if (isNitroActive) -0.045f else -0.028f * torqueCurve
        }

        if (canMove && activeInput.brake) {
            if (forwardSpeed > 0.5f) {
                forwardSpeed = max(0f, forwardSpeed - brakeDecel * dt)
                targetPitch = 0.042f
            } else {
                forwardSpeed = max(maxReverseSpeed, forwardSpeed - reverseAccel * dt)
                targetPitch = 0.018f
            }
        }

        val rollingFriction = if (!activeInput.throttle && !activeInput.brake && !isNitroActive) 5.5f else 1.2f
        val aeroDrag = 0.0023f * forwardSpeed * abs(forwardSpeed)
        if (forwardSpeed > 0f) {
            forwardSpeed = max(0f, forwardSpeed - (rollingFriction + aeroDrag) * dt)
        } else if (forwardSpeed < 0f && !activeInput.brake) {
            forwardSpeed = min(0f, forwardSpeed + rollingFriction * dt)
        }
        forwardSpeed = forwardSpeed.coerceIn(maxReverseSpeed, maxForwardSpeed)

        // Smooth progressive steering curve for fluid cornering & lane weaving
        val rawSteer = if (canMove) activeInput.combinedSteer else 0f
        val steerRate = if (abs(rawSteer) > abs(smoothedSteer)) 10.5f else 14.5f
        smoothedSteer = lerp(smoothedSteer, rawSteer, 1f - expDecay(steerRate, dt))
        val steerCmd = smoothedSteer

        val absSpeed = abs(forwardSpeed)
        val speedSteerAuthority = when {
            absSpeed < 0.4f -> 0f
            absSpeed < 10f -> absSpeed / 10f
            else -> (1.0f - ((absSpeed - 10f) / 95f) * 0.35f).coerceIn(0.62f, 1.0f)
        }
        val steerSign = if (forwardSpeed >= -0.1f) 1f else -1f
        val maxYawRate = 1.68f
        val yawDelta = steerCmd * steerSign * maxYawRate * speedSteerAuthority * dt
        yaw += yawDelta

        val centrifugal = forwardSpeed * (yawDelta / dt) * 0.22f
        lateralSpeed += centrifugal * dt
        lateralSpeed *= expDecay(carPreset.gripFactor, dt)

        steerVisualAngle = lerp(steerVisualAngle, steerCmd * 0.44f, 1f - expDecay(14f, dt))
        val targetRoll = (-steerCmd * (absSpeed / maxForwardSpeed).coerceIn(0f, 1f) * 0.075f)
        bodyRollRad = lerp(bodyRollRad, targetRoll, 1f - expDecay(10f, dt))
        bodyPitchRad = lerp(bodyPitchRad, targetPitch, 1f - expDecay(10f, dt))
        wheelSpinRad = (wheelSpinRad + (forwardSpeed / 0.36f) * dt) % (2f * PI.toFloat())

        val forwardX = sin(yaw)
        val forwardZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = sin(yaw)

        x += (forwardX * forwardSpeed + rightX * lateralSpeed) * dt
        z += (forwardZ * forwardSpeed + rightZ * lateralSpeed) * dt

        // Advance road traffic cars
        trafficManager.update(
            dt = dt,
            track = track,
            playerDistance = currentDistance,
            raceActive = status == RaceStatus.RACING || status == RaceStatus.FINISHED,
        )

        track.projectPointInto(x, z, hintSampleIndex, scratchProjection)
        hintSampleIndex = scratchProjection.sampleIndex
        y = lerp(y, scratchProjection.centerY, 1f - expDecay(24f, dt))
        currentDistance = scratchProjection.distance
        currentLateralMeters = scratchProjection.lateralOffset

        // Vehicle-to-Traffic collisions (Crash & Stop + Continue from where you stopped)
        if (status == RaceStatus.RACING) {
            resolveTrafficInteractions(scratchProjection)
            track.projectPointInto(x, z, hintSampleIndex, scratchProjection)
            currentDistance = scratchProjection.distance
            currentLateralMeters = scratchProjection.lateralOffset
        }

        val carHalfWidth = 1.18f
        val maxLateral = scratchProjection.roadHalfWidth - carHalfWidth
        if (abs(scratchProjection.lateralOffset) > maxLateral) {
            val side = if (scratchProjection.lateralOffset > 0f) 1f else -1f
            x = scratchProjection.centerX + scratchProjection.rightX * (side * maxLateral)
            z = scratchProjection.centerZ + scratchProjection.rightZ * (side * maxLateral)

            val relYaw = normalizeAngle(yaw - scratchProjection.headingRad)
            val approachSpeed = forwardSpeed * sin(relYaw) * side + lateralSpeed * side

            if (approachSpeed > 2.2f && wallHitCooldownSec <= 0f) {
                wallHits += 1
                wallHitCooldownSec = 0.45f
                wallImpactIntensity = (approachSpeed / 12f).coerceIn(0.45f, 1.0f)
                collisionKind = CollisionKind.BARRIER
                forwardSpeed = if (approachSpeed > 15f) forwardSpeed * 0.32f else forwardSpeed * 0.80f
            } else {
                forwardSpeed *= expDecay(1.2f, dt)
            }

            val angleDiff = normalizeAngle(scratchProjection.headingRad - yaw)
            yaw += angleDiff * (1f - expDecay(12f, dt))
            lateralSpeed = -side * 1.4f
            lateralOffsetNormalized = side
        } else {
            lateralOffsetNormalized = (scratchProjection.lateralOffset / maxLateral).coerceIn(-1f, 1f)
        }

        val kmh = (abs(forwardSpeed) * 3.6f).toInt()
        if (kmh > topSpeedKmh && status == RaceStatus.RACING) {
            topSpeedKmh = kmh
        }

        if (status == RaceStatus.RACING && currentDistance >= track.finishDistance) {
            status = RaceStatus.FINISHED
        }
    }

    private fun resolveTrafficInteractions(projection: TrackProjection) {
        val cars = trafficManager.cars
        for (i in cars.indices) {
            val other = cars[i]
            val ds = currentDistance - other.distance
            val dLat = currentLateralMeters - other.lateralOffset

            if (abs(ds) < 4.3f && abs(dLat) < 2.15f) {
                val overlapLong = 4.55f - abs(ds)
                val overlapLat = 2.25f - abs(dLat)

                if (trafficHitCooldownSec <= 0f && !other.crashed) {
                    carHits += 1
                    trafficHitCooldownSec = 0.70f
                    crashRecoveryTimerSec = 0.55f
                    wallImpactIntensity = 1.0f
                    collisionKind = CollisionKind.TRAFFIC

                    // Crash brings player car to a stop at the collision point; continue from there!
                    forwardSpeed = 0f
                    lateralSpeed = 0f

                    // Hit traffic car also crashes to a halt with slight spin & fender separation
                    other.crashed = true
                    other.speedMetersPerSec = 0f
                    other.crashRecoverySec = 4.2f
                    other.crashSpinRad = if (dLat >= 0f) -0.34f else 0.34f
                    other.passedByPlayer = true

                    if (overlapLat < overlapLong * 0.75f) {
                        val pushSide = if (dLat >= 0f) 1f else -1f
                        x += projection.rightX * (pushSide * overlapLat)
                        z += projection.rightZ * (pushSide * overlapLat)
                    } else {
                        val pushDir = if (ds <= 0f) 1f else -1f
                        other.distance = (other.distance + pushDir * 2.6f)
                            .coerceIn(20f, track.finishDistance - 35f)
                        val playerBack = max(1.6f, overlapLong - 2.4f)
                        x -= projection.tangentX * (pushDir * playerBack)
                        z -= projection.tangentZ * (pushDir * playerBack)
                    }
                } else {
                    // Glancing past a crashed stationary car: push clear laterally without trapping speed at 0
                    val pushSide = if (dLat >= 0f) 1f else -1f
                    x += projection.rightX * (pushSide * 0.55f)
                    z += projection.rightZ * (pushSide * 0.55f)
                    if (abs(ds) < 3.6f && abs(dLat) < 1.6f) {
                        forwardSpeed = forwardSpeed.coerceAtMost(14f)
                    }
                }
            } else if (!other.passedByPlayer && !other.crashed && ds in 2.4f..9.0f && abs(dLat) < 3.5f && forwardSpeed > 32f) {
                other.passedByPlayer = true
                nearMisses += 1
                nearMissFlashIntensity = 1.0f
                nitroNormalized = min(1f, nitroNormalized + 0.16f)
            }
        }
    }

    fun toTelemetry(bestTimeMs: Long?, isNewRecord: Boolean): RaceTelemetry {
        val kmh = (abs(forwardSpeed) * 3.6f).toInt()
        val maxKmh = (sessionConfig.carPreset.maxSpeedMetersPerSec * 3.6f).toInt()
        val gear = when {
            forwardSpeed < -0.5f -> 0
            kmh < 42 -> 1
            kmh < 90 -> 2
            kmh < 142 -> 3
            kmh < 194 -> 4
            kmh < 244 -> 5
            else -> 6
        }
        val gearFloor = when (gear) {
            0, 1 -> 0f
            2 -> 42f
            3 -> 90f
            4 -> 142f
            5 -> 194f
            else -> 244f
        }
        val gearCeil = when (gear) {
            0 -> 60f
            1 -> 45f
            2 -> 94f
            3 -> 146f
            4 -> 198f
            5 -> 248f
            else -> maxKmh.toFloat() + 18f
        }
        val rpm = if (status == RaceStatus.READY && kmh == 0) {
            0.14f
        } else {
            (0.22f + ((kmh - gearFloor) / (gearCeil - gearFloor).coerceAtLeast(1f)) * 0.76f)
                .coerceIn(0.15f, 0.99f)
        }
        val progress = ((currentDistance - 12f) / (track.finishDistance - 12f)).coerceIn(0f, 1f)

        return RaceTelemetry(
            status = status,
            location = sessionConfig.location,
            gameMode = sessionConfig.gameMode,
            carPreset = sessionConfig.carPreset,
            trackSeed = track.seed,
            speedKmh = kmh,
            topSpeedKmh = topSpeedKmh.coerceAtLeast(kmh),
            rpmNormalized = rpm,
            gear = gear,
            nitroNormalized = nitroNormalized,
            isNitroActive = isNitroActive,
            isCrashedStop = crashRecoveryTimerSec > 0f,
            progressNormalized = progress,
            distanceMeters = currentDistance,
            totalDistanceMeters = track.finishDistance,
            elapsedMs = elapsedMs,
            bestTimeMs = bestTimeMs,
            isNewRecord = isNewRecord,
            wallHits = wallHits,
            carHits = carHits,
            nearMisses = nearMisses,
            nearMissFlashIntensity = nearMissFlashIntensity,
            isBraking = isBraking,
            wallImpactIntensity = wallImpactIntensity,
            collisionKind = collisionKind,
            lateralOffsetNormalized = lateralOffsetNormalized,
        )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float {
        val f = t.coerceIn(0f, 1f)
        return a + (b - a) * f
    }

    private fun expDecay(rate: Float, dt: Float): Float {
        return kotlin.math.exp((-rate * dt).toDouble()).toFloat()
    }

    private fun normalizeAngle(rad: Float): Float {
        var a = rad
        while (a > PI) a -= (2.0 * PI).toFloat()
        while (a < -PI) a += (2.0 * PI).toFloat()
        return a
    }
}
