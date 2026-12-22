package com.example.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Arcade vehicle model tuned for a Need-for-Speed style feel:
 *  - slip-angle based handling with a grip-loss state, so cars understeer slightly, slide when pushed
 *    and can be thrown into controlled drifts (handbrake, brake-in-corner, flick turns)
 *  - 6-speed gearbox with shift cuts and rev limiter feeding the HUD and the audio engine
 *  - drift scoring, drafting and near-miss nitro rewards
 *  - momentum based collisions (scrape the wall, bounce off traffic) instead of dead stops
 *  - grid countdown with a perfect-launch reward
 */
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

    // ---- handling state -------------------------------------------------------------------
    var yawRate: Float = 0f
        private set
    /** Angle between the nose and the direction of travel (rad, + = travelling to the right of the nose). */
    var slipAngle: Float = 0f
        private set
    /** 0 = full grip, 1 = fully sliding. */
    var gripLoss: Float = 0f
        private set
    var tireSlip: Float = 0f
        private set
    var isDrifting: Boolean = false
        private set
    var isDrafting: Boolean = false
        private set
    var throttleAmount: Float = 0f
        private set
    var isScraping: Boolean = false
        private set

    // ---- drift scoring ----------------------------------------------------------------------
    var driftPending: Float = 0f
        private set
    var driftTotalScore: Int = 0
        private set
    var driftMultiplier: Int = 1
        private set

    // ---- gearbox ----------------------------------------------------------------------------
    var gearIndex: Int = 0
        private set
    var rpmDisplay: Float = 0.14f
        private set
    var shiftCounter: Int = 0
        private set
    var isRevLimiter: Boolean = false
        private set

    // ---- start sequence ---------------------------------------------------------------------
    var countdownActive: Boolean = false
        private set
    var countdownRemainingSec: Float = 0f
        private set
    var goFlashSec: Float = 0f
        private set
    var launchQuality: LaunchQuality = LaunchQuality.NONE
        private set

    // ---- event feed for particles / camera ----------------------------------------------------
    var impactCounter: Int = 0
        private set
    var lastImpactX: Float = 0f
        private set
    var lastImpactZ: Float = 0f
        private set
    var lastImpactStrength: Float = 0f
        private set
    var scrapeX: Float = 0f
        private set
    var scrapeZ: Float = 0f
        private set
    var scrapeDirX: Float = 0f
        private set
    var scrapeDirZ: Float = -1f
        private set
    var trackSampleIndex: Int = 0
        private set
    var finishTimeSec: Float = 0f
        private set

    // ---- Template 1 & 2 additions: collectible gold coins, score & lives --------------------
    class CoinPickup(
        var distance: Float = 0f,
        var lateralOffset: Float = 0f,
        var x: Float = 0f,
        var y: Float = 0f,
        var z: Float = 0f,
        var collected: Boolean = false,
    )

    val coins: List<CoinPickup> = List(COIN_POOL_SIZE) { CoinPickup() }
    var coinsCollected: Int = 0
        private set
    var coinFlashIntensity: Float = 0f
        private set
    var livesLeft: Int = 3
        private set
    var score: Int = 0
        private set
    private val radarRoadBuffer = FloatArray(RADAR_ROAD_COUNT * 2)
    private val radarBlipBuffer = FloatArray(RADAR_BLIP_COUNT * 3) // dx, dz, kind (0=traffic, 1=rival, 2=coin)
    private var lastRadarDist: Float = -100f
    private var coinRandomSeed: Long = 1337L

    private var hintSampleIndex: Int = 0
    private var wallHitCooldownSec: Float = 0f
    private var trafficHitCooldownSec: Float = 0f
    private var finishCoastTimerSec: Float = 0f
    private var currentLateralMeters: Float = 0f
    private var smoothedSteer: Float = 0f
    private var elapsedSubMsRemainder: Float = 0f
    private var shiftCutSec: Float = 0f
    private var gearCooldownSec: Float = 0f
    private var nitroKickSec: Float = 0f
    private var launchBoostSec: Float = 0f
    private var wasNitro: Boolean = false
    private var prevThrottleDown: Boolean = false
    private var throttlePressCountdown: Float = -1f
    private var launchRev: Float = 0f
    private var driftIdleSec: Float = 0f
    private var driftTimeSec: Float = 0f
    private var driftHoldSec: Float = 0f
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
        yawRate = 0f
        slipAngle = 0f
        gripLoss = 0f
        tireSlip = 0f
        isDrifting = false
        isDrafting = false
        isScraping = false
        throttleAmount = 0f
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
        trackSampleIndex = startSample.index
        wallHitCooldownSec = 0f
        trafficHitCooldownSec = 0f
        finishCoastTimerSec = 0f
        shiftCutSec = 0f
        gearCooldownSec = 0f
        nitroKickSec = 0f
        launchBoostSec = 0f
        wasNitro = false
        prevThrottleDown = false
        throttlePressCountdown = -1f
        launchRev = 0f
        driftPending = 0f
        driftTotalScore = 0
        driftMultiplier = 1
        driftIdleSec = 0f
        driftTimeSec = 0f
        driftHoldSec = 0f
        gearIndex = 0
        rpmDisplay = 0.14f
        shiftCounter = 0
        isRevLimiter = false
        countdownActive = false
        countdownRemainingSec = 0f
        goFlashSec = 0f
        launchQuality = LaunchQuality.NONE
        impactCounter = 0
        lastImpactStrength = 0f
        finishTimeSec = 0f
        coinsCollected = 0
        coinFlashIntensity = 0f
        livesLeft = 3
        score = 0
        lastRadarDist = -100f
        coinRandomSeed = track.seed xor 0x5A5A5A5AL
        resetCoins()
        trafficManager.reset(
            track = track,
            trafficCount = sessionConfig.gameMode.trafficCount,
            rivalCount = sessionConfig.gameMode.rivalCount,
            playerPreset = sessionConfig.carPreset,
        )
    }

    private fun resetCoins() {
        val hw = (track.location.roadHalfWidth - 2.2f).coerceAtLeast(3f)
        val laneOptions = floatArrayOf(-hw * 0.62f, 0f, hw * 0.62f)
        var d = 52f
        var idx = 0
        while (idx < coins.size) {
            coinRandomSeed = coinRandomSeed * 6364136223846793005L + 1442695040888963407L
            val laneIdx = ((coinRandomSeed ushr 16).toInt() and 0x7FFFFFFF) % laneOptions.size
            val lane = laneOptions[laneIdx]
            // Spawn lines of 4 coins down a lane just like Template 1!
            for (k in 0 until 4) {
                if (idx >= coins.size) break
                placeCoin(coins[idx], d + k * 7.5f, lane)
                idx++
            }
            d += 62f
        }
    }

    private fun placeCoin(coin: CoinPickup, distance: Float, lateral: Float) {
        val clampedDist = distance.coerceIn(20f, track.totalBuiltLength - 10f)
        val s = track.sampleAtDistance(clampedDist)
        coin.distance = clampedDist
        coin.lateralOffset = lateral
        coin.x = s.x + s.rightX * lateral
        coin.y = s.y + 0.95f
        coin.z = s.z + s.rightZ * lateral
        coin.collected = false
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
            if (!stepGrid(dt, input)) return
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
        coinFlashIntensity = max(0f, coinFlashIntensity - dt * 2.6f)
        goFlashSec = max(0f, goFlashSec - dt)
        shiftCutSec = max(0f, shiftCutSec - dt)
        gearCooldownSec = max(0f, gearCooldownSec - dt)
        nitroKickSec = max(0f, nitroKickSec - dt)
        launchBoostSec = max(0f, launchBoostSec - dt)
        if (wallImpactIntensity <= 0.01f && crashRecoveryTimerSec <= 0f) {
            collisionKind = CollisionKind.NONE
        }
        isScraping = false

        val carPreset = sessionConfig.carPreset
        val custom = sessionConfig.customization
        val canMove = crashRecoveryTimerSec <= 0f
        val speedAbs = abs(forwardSpeed)

        // ---- throttle smoothing (drives visuals + audio) -----------------------------------
        val throttleTarget = if (canMove && (activeInput.throttle || activeInput.nitro)) 1f else 0f
        throttleAmount = lerp(throttleAmount, throttleTarget, 1f - expDecay(11f, dt))

        // ---- NOS ---------------------------------------------------------------------------
        val wantsNitro = canMove && activeInput.nitro && nitroNormalized > 0.02f &&
            (activeInput.throttle || forwardSpeed > 6f) && status == RaceStatus.RACING
        if (wantsNitro && !wasNitro) nitroKickSec = 0.40f
        wasNitro = wantsNitro
        isNitroActive = wantsNitro
        if (isNitroActive) {
            nitroNormalized = max(0f, nitroNormalized - 0.34f * custom.nitroDrainMultiplier * dt)
        } else {
            nitroNormalized = min(1f, nitroNormalized + 0.05f * dt)
        }

        // ---- drafting (slipstream behind other cars) ---------------------------------------
        isDrafting = canMove && status == RaceStatus.RACING && detectDraft()
        if (isDrafting) {
            nitroNormalized = min(1f, nitroNormalized + 0.055f * dt)
        }

        val maxForwardSpeed = carPreset.maxSpeedMetersPerSec * custom.speedMultiplier *
            (if (isNitroActive) 1.18f + custom.nitroPowerBonus else 1.0f) *
            (if (isDrafting) 1.03f else 1.0f)
        val maxReverseSpeed = -16.0f
        var engineAccel = carPreset.accelPower * custom.accelMultiplier *
            (if (isNitroActive) 1.38f + custom.nitroPowerBonus else 1.0f) *
            (if (nitroKickSec > 0f) 1.0f + 0.45f * (nitroKickSec / 0.40f) else 1.0f) *
            (if (launchBoostSec > 0f) 1.0f + 0.45f * min(1f, launchBoostSec / 0.6f) else 1.0f) *
            (if (isDrafting) 1.07f else 1.0f)
        if (shiftCutSec > 0f) engineAccel *= 0.18f
        // wheelspin while the tyres are sliding wastes power
        engineAccel *= (1f - 0.22f * gripLoss)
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

        val handbrake = canMove && activeInput.handbrake && speedAbs > 3f
        if (handbrake) {
            // rear wheels locked: bleeds speed and throws the tail out
            forwardSpeed = max(0f, forwardSpeed - 13f * dt)
            targetPitch = max(targetPitch, 0.02f)
        }

        val rollingFriction = if (!activeInput.throttle && !activeInput.brake && !isNitroActive) 5.5f else 1.2f
        val dragFactor = if (isDrafting) 0.62f else 1f
        val aeroDrag = 0.0023f * forwardSpeed * abs(forwardSpeed) * dragFactor
        if (forwardSpeed > 0f) {
            forwardSpeed = max(0f, forwardSpeed - (rollingFriction + aeroDrag) * dt)
        } else if (forwardSpeed < 0f && !activeInput.brake) {
            forwardSpeed = min(0f, forwardSpeed + rollingFriction * dt)
        }
        forwardSpeed = forwardSpeed.coerceIn(maxReverseSpeed, maxForwardSpeed)

        // ---- steering --------------------------------------------------------------------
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

        // Grip scale: weight transfer under braking / lifting while turning loosens the rear
        var gripScale = 1f
        if (canMove && activeInput.brake && absSpeed > 30f && abs(steerCmd) > 0.5f) gripScale *= 0.52f
        if (isNitroActive) gripScale *= 0.92f

        val driftYawBoost = 1f + 0.20f * gripLoss + (if (handbrake) 0.30f else 0f)
        val yawTarget = steerCmd * steerSign * maxYawRate * speedSteerAuthority * driftYawBoost
        val yawResponse = lerp(12f, 7.5f, gripLoss)
        yawRate = lerp(yawRate, yawTarget, 1f - expDecay(yawResponse, dt))

        // Self-aligning torque: the nose is pulled back toward the direction of travel.
        // Gets stronger when the car is sliding too far sideways so it can't spin forever.
        val slip = if (forwardSpeed > 4f) atan2(lateralSpeed, forwardSpeed) else 0f
        val alignBase = 7.5f * (1f - 0.55f * gripLoss)
        val alignOver = 1f + 6f * max(0f, abs(slip) - 0.7f)
        val alignSpeedFactor = (absSpeed / 25f).coerceIn(0f, 1f)
        if (!handbrake) {
            yawRate += alignBase * alignOver * slip * alignSpeedFactor * dt
        }
        val yawDelta = yawRate * dt
        yaw += yawDelta

        // ---- lateral dynamics --------------------------------------------------------------
        // Rotating the car swings the nose away from the velocity vector -> slip
        lateralSpeed -= forwardSpeed * yawDelta
        if (forwardSpeed > 4f) {
            val slideDrag = abs(lateralSpeed) * (0.10f + 0.20f * gripLoss)
            forwardSpeed = max(0f, forwardSpeed - slideDrag * dt)
        }

        val slipNow = if (forwardSpeed > 4f) atan2(lateralSpeed, forwardSpeed) else 0f
        val slipAbs = abs(slipNow)
        val slideOnset = 0.26f
        val slideRelease = 0.11f
        val sliding = gripLoss > 0.5f
        val gripTarget = when {
            handbrake -> 1f
            absSpeed > 20f && slipAbs > slideOnset -> 1f
            sliding && slipAbs > slideRelease && absSpeed > 14f -> 1f
            else -> 0f
        }
        val gripBlend = if (gripTarget > gripLoss) 14f else 3.4f
        gripLoss = lerp(gripLoss, gripTarget, 1f - expDecay(gripBlend, dt))

        val effGrip = carPreset.gripFactor * custom.gripMultiplier * gripScale * lerp(1f, 0.38f, gripLoss)
        lateralSpeed *= expDecay(effGrip, dt)

        // Hard clamp: never let the car travel fully sideways
        if (forwardSpeed > 4f) {
            val maxLat = forwardSpeed * 1.15f
            lateralSpeed = lateralSpeed.coerceIn(-maxLat, maxLat)
        }
        slipAngle = if (forwardSpeed > 4f) atan2(lateralSpeed, forwardSpeed) else 0f

        // ---- visual body motion ------------------------------------------------------------
        val slipVisual = slipAngle.coerceIn(-0.6f, 0.6f)
        // Always turn front wheels immediately with steerCmd so tilting the phone visibly rotates them
        val steerVisualTarget = lerp(steerCmd * 0.56f, slipVisual, gripLoss * 0.85f)
        steerVisualAngle = lerp(steerVisualAngle, steerVisualTarget, 1f - expDecay(18f, dt))
        val lateralG = (forwardSpeed * yawRate / 55f).coerceIn(-1f, 1f)
        val targetRoll = -lateralG * 0.085f - steerCmd * 0.028f
        bodyRollRad = lerp(bodyRollRad, targetRoll, 1f - expDecay(12f, dt))
        bodyPitchRad = lerp(bodyPitchRad, targetPitch, 1f - expDecay(10f, dt))
        wheelSpinRad = (wheelSpinRad + (forwardSpeed / 0.36f) * dt) % (2f * PI.toFloat())

        // ---- tyre slip (skid marks, smoke, squeal) --------------------------------------------
        val slipTerm = ((slipAbs - 0.07f) / 0.30f).coerceIn(0f, 1f) * (absSpeed / 22f).coerceIn(0f, 1f)
        val lockupTerm = if (isBraking && forwardSpeed > 26f) ((forwardSpeed - 26f) / 40f).coerceIn(0f, 1f) * 0.6f else 0f
        val launchTerm = if (activeInput.throttle && absSpeed < 14f && (isNitroActive || launchBoostSec > 0f)) 0.55f else 0f
        val handbrakeTerm = if (handbrake) 0.9f else 0f
        tireSlip = max(max(slipTerm, lockupTerm), max(launchTerm, handbrakeTerm))
        if (!canMove) tireSlip = max(tireSlip, 0.4f)

        updateGearbox(dt, activeInput, maxForwardSpeed)
        updateDrift(dt, canMove)

        // ---- integrate position ------------------------------------------------------------
        val forwardX = sin(yaw)
        val forwardZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = sin(yaw)

        x += (forwardX * forwardSpeed + rightX * lateralSpeed) * dt
        z += (forwardZ * forwardSpeed + rightZ * lateralSpeed) * dt

        // Advance road traffic + rivals
        trafficManager.update(
            dt = dt,
            track = track,
            playerDistance = currentDistance,
            raceActive = status == RaceStatus.RACING || status == RaceStatus.FINISHED,
        )

        track.projectPointInto(x, z, hintSampleIndex, scratchProjection)
        hintSampleIndex = scratchProjection.sampleIndex
        trackSampleIndex = hintSampleIndex
        y = lerp(y, scratchProjection.centerY, 1f - expDecay(24f, dt))
        currentDistance = scratchProjection.distance
        currentLateralMeters = scratchProjection.lateralOffset

        // Vehicle-to-vehicle collisions + highway gold coin pickup
        if (status == RaceStatus.RACING) {
            resolveVehicleInteractions(dt, scratchProjection)
            updateCoins()
            track.projectPointInto(x, z, hintSampleIndex, scratchProjection)
            currentDistance = scratchProjection.distance
            currentLateralMeters = scratchProjection.lateralOffset
        }

        resolveWall(dt)
        score = (currentDistance * 0.25f).toInt() + coinsCollected * 25 + nearMisses * 60 + driftTotalScore

        val kmh = (abs(forwardSpeed) * 3.6f).toInt()
        if (kmh > topSpeedKmh && status == RaceStatus.RACING) {
            topSpeedKmh = kmh
        }

        if (status == RaceStatus.RACING && currentDistance >= track.finishDistance) {
            status = RaceStatus.FINISHED
            finishTimeSec = elapsedMs / 1000f
            bankDrift()
            score = (currentDistance * 0.25f).toInt() + coinsCollected * 25 + nearMisses * 60 + driftTotalScore + 500
        }
    }

    private fun updateCoins() {
        val hw = (track.location.roadHalfWidth - 2.2f).coerceAtLeast(3f)
        val laneOptions = floatArrayOf(-hw * 0.62f, 0f, hw * 0.62f)
        for (i in coins.indices) {
            val c = coins[i]
            val delta = c.distance - currentDistance
            if (!c.collected && abs(delta) < 3.4f && abs(c.lateralOffset - currentLateralMeters) < 2.2f) {
                c.collected = true
                coinsCollected += 1
                coinFlashIntensity = 1.0f
                nitroNormalized = min(1f, nitroNormalized + 0.04f)
            }
            if (delta < -28f && c.distance + 320f < track.finishDistance) {
                coinRandomSeed = coinRandomSeed * 6364136223846793005L + 1442695040888963407L
                val lane = laneOptions[((coinRandomSeed ushr 16).toInt() and 0x7FFFFFFF) % laneOptions.size]
                val nextDist = currentDistance + 240f + (i % 4) * 7.5f
                placeCoin(c, nextDist, lane)
            }
        }
    }

    // =========================================================================================
    // Grid / countdown
    // =========================================================================================

    /** Returns true when the race is (now) running and the normal step should continue. */
    private fun stepGrid(dt: Float, input: ControlInput): Boolean {
        val idleT = 1f - expDecay(14f, dt)
        // Even while sitting on the grid, tilting the phone visibly turns front wheels & banks body!
        val previewSteer = input.combinedSteer
        steerVisualAngle = lerp(steerVisualAngle, previewSteer * 0.52f, idleT)
        bodyRollRad = lerp(bodyRollRad, -previewSteer * 0.032f, idleT)
        bodyPitchRad = lerp(bodyPitchRad, 0f, idleT)

        if (!countdownActive) {
            if (!input.hasActiveDriveInput) return false
            if (sessionConfig.countdownSec <= 0f) {
                beginRace(input)
                return true
            }
            countdownActive = true
            countdownRemainingSec = sessionConfig.countdownSec
            prevThrottleDown = input.throttle
            throttlePressCountdown = -1f
        }

        countdownRemainingSec -= dt
        if (input.throttle && !prevThrottleDown) {
            throttlePressCountdown = max(0f, countdownRemainingSec)
        } else if (!input.throttle) {
            throttlePressCountdown = -1f
        }
        prevThrottleDown = input.throttle
        launchRev = lerp(launchRev, if (input.throttle) 1f else 0f, 1f - expDecay(if (input.throttle) 5f else 8f, dt))

        if (countdownRemainingSec > 0f) return false
        beginRace(input)
        return true
    }

    private fun beginRace(input: ControlInput) {
        status = RaceStatus.RACING
        countdownActive = false
        countdownRemainingSec = 0f
        goFlashSec = 0.9f
        // Perfect launch: throttle was tapped on the final beat and is held at GO
        launchQuality = if (input.throttle && throttlePressCountdown in 0f..0.9f) {
            launchBoostSec = 1.6f
            LaunchQuality.PERFECT
        } else {
            LaunchQuality.NONE
        }
    }

    // =========================================================================================
    // Gearbox
    // =========================================================================================

    private fun rpmForGear(gear: Int, speed: Float, maxSpeed: Float): Float {
        val top = GEAR_TOP_FRACTION[gear] * maxSpeed
        return 0.20f + 0.78f * (speed / max(top, 1f))
    }

    private fun updateGearbox(dt: Float, input: ControlInput, maxForwardSpeed: Float) {
        val speed = abs(forwardSpeed)
        val baseMax = sessionConfig.carPreset.maxSpeedMetersPerSec
        if (forwardSpeed < -0.5f) {
            gearIndex = 0
            rpmDisplay = lerp(rpmDisplay, 0.22f + (speed / 16f) * 0.3f, 1f - expDecay(14f, dt))
            isRevLimiter = false
            return
        }

        if (gearCooldownSec <= 0f) {
            val rpm = rpmForGear(gearIndex, speed, baseMax)
            if (gearIndex < GEAR_TOP_FRACTION.lastIndex && rpm > 0.945f) {
                gearIndex++
                onShift()
            } else if (gearIndex > 0 && rpmForGear(gearIndex, speed, baseMax) < 0.40f) {
                gearIndex--
                onShift()
            }
        }

        var rpmTarget = rpmForGear(gearIndex, speed, baseMax)
        // free-revving when the car is nearly stationary or the tyres are spinning
        if (speed < 6f) {
            rpmTarget = max(rpmTarget, 0.14f + throttleAmount * 0.55f)
        }
        rpmTarget += gripLoss * 0.06f * throttleAmount
        if (shiftCutSec > 0f) rpmTarget -= 0.12f

        isRevLimiter = rpmTarget > 0.985f && throttleAmount > 0.5f
        val limited = if (isRevLimiter) 0.93f + 0.06f * sin(elapsedMs * 0.09f) else rpmTarget
        rpmDisplay = lerp(rpmDisplay, limited.coerceIn(0.12f, 0.99f), 1f - expDecay(20f, dt))
    }

    private fun onShift() {
        shiftCutSec = 0.11f
        gearCooldownSec = 0.30f
        shiftCounter++
    }

    // =========================================================================================
    // Drift scoring
    // =========================================================================================

    private fun updateDrift(dt: Float, canMove: Boolean) {
        val speed = abs(forwardSpeed)
        val driftingNow = canMove && gripLoss > 0.55f && speed > 20f && abs(slipAngle) > 0.16f
        if (driftingNow) {
            driftHoldSec = 0.22f
        } else {
            driftHoldSec = max(0f, driftHoldSec - dt)
        }
        isDrifting = driftingNow || driftHoldSec > 0f

        if (driftingNow && status == RaceStatus.RACING) {
            driftIdleSec = 0f
            driftTimeSec += dt
            driftPending += speed * abs(slipAngle) * dt * 7f * (1f + driftTimeSec * 0.15f)
            driftMultiplier = (1 + (driftTimeSec / 2.2f).toInt()).coerceAtMost(5)
            nitroNormalized = min(1f, nitroNormalized + 0.10f * dt)
        } else if (driftPending > 0f) {
            driftIdleSec += dt
            if (driftIdleSec > 0.7f) bankDrift()
        }
    }

    private fun bankDrift() {
        if (driftPending > 0f) {
            val banked = (driftPending * driftMultiplier).toInt()
            driftTotalScore += banked
            nitroNormalized = min(1f, nitroNormalized + (banked * 0.00012f).coerceAtMost(0.20f))
        }
        driftPending = 0f
        driftMultiplier = 1
        driftTimeSec = 0f
        driftIdleSec = 0f
    }

    private fun loseDrift() {
        driftPending = 0f
        driftMultiplier = 1
        driftTimeSec = 0f
        driftIdleSec = 0f
    }

    // =========================================================================================
    // Drafting
    // =========================================================================================

    private fun detectDraft(): Boolean {
        if (forwardSpeed < 38f) return false
        val cars = trafficManager.cars
        for (i in cars.indices) {
            if (isInSlipstream(cars[i])) return true
        }
        val rivals = trafficManager.rivals
        for (i in rivals.indices) {
            if (isInSlipstream(rivals[i])) return true
        }
        return false
    }

    private fun isInSlipstream(other: TrafficCar): Boolean {
        val ahead = other.distance - currentDistance
        return ahead in 5f..30f && abs(other.lateralOffset - currentLateralMeters) < 2.0f && !other.crashed
    }

    // =========================================================================================
    // Collisions
    // =========================================================================================

    private fun resolveWall(dt: Float) {
        val projection = scratchProjection
        val carHalfWidth = 1.18f
        val maxLateral = projection.roadHalfWidth - carHalfWidth
        if (abs(projection.lateralOffset) <= maxLateral) {
            lateralOffsetNormalized = (projection.lateralOffset / maxLateral).coerceIn(-1f, 1f)
            return
        }

        val side = if (projection.lateralOffset > 0f) 1f else -1f
        x = projection.centerX + projection.rightX * (side * maxLateral)
        z = projection.centerZ + projection.rightZ * (side * maxLateral)

        val fx = sin(yaw)
        val fz = -cos(yaw)
        val rx = cos(yaw)
        val rz = sin(yaw)
        var vwx = fx * forwardSpeed + rx * lateralSpeed
        var vwz = fz * forwardSpeed + rz * lateralSpeed

        val nx = side * projection.rightX
        val nz = side * projection.rightZ
        val approach = vwx * nx + vwz * nz

        isScraping = true
        scrapeX = x + nx * carHalfWidth
        scrapeZ = z + nz * carHalfWidth
        scrapeDirX = projection.tangentX
        scrapeDirZ = projection.tangentZ

        if (approach > 0f) {
            val restitution = if (approach > 14f) 0.12f else 0.28f
            vwx -= (1f + restitution) * approach * nx
            vwz -= (1f + restitution) * approach * nz
            // scrape friction on the along-wall component
            val vn = vwx * nx + vwz * nz
            val tx = vwx - vn * nx
            val tz = vwz - vn * nz
            val loss = (0.03f + approach * 0.0095f).coerceIn(0f, 0.5f)
            vwx = vn * nx + tx * (1f - loss)
            vwz = vn * nz + tz * (1f - loss)
            yawRate += -side * (approach * 0.035f).coerceIn(0f, 0.6f)

            if (approach > 2.2f && wallHitCooldownSec <= 0f) {
                wallHits += 1
                wallHitCooldownSec = 0.45f
                wallImpactIntensity = (approach / 12f).coerceIn(0.45f, 1.0f)
                collisionKind = CollisionKind.BARRIER
                registerImpact(scrapeX, scrapeZ, (approach / 14f).coerceIn(0.3f, 1f))
                loseDrift()
            }
        } else {
            vwx *= expDecay(1.2f, dt)
            vwz *= expDecay(1.2f, dt)
        }

        // a gentle torsional spring brings the nose back parallel to the wall
        val angleDiff = normalizeAngle(projection.headingRad - yaw)
        yawRate += angleDiff * 14f * dt

        forwardSpeed = vwx * fx + vwz * fz
        lateralSpeed = vwx * rx + vwz * rz
        lateralOffsetNormalized = side
    }

    private fun resolveVehicleInteractions(dt: Float, projection: TrackProjection) {
        val cars = trafficManager.cars
        for (i in cars.indices) interactWith(dt, cars[i], projection)
        val rivals = trafficManager.rivals
        for (i in rivals.indices) interactWith(dt, rivals[i], projection)
    }

    private fun interactWith(dt: Float, other: TrafficCar, projection: TrackProjection) {
        val ds = currentDistance - other.distance
        val dLat = currentLateralMeters - other.lateralOffset

        if (abs(ds) < 4.3f && abs(dLat) < 2.15f) {
            val overlapLong = 4.55f - abs(ds)
            val overlapLat = 2.25f - abs(dLat)

            if (trafficHitCooldownSec <= 0f && !other.crashed) {
                val dmgMul = sessionConfig.customization.crashDamageMultiplier
                carHits += 1
                if (livesLeft > 0) livesLeft -= 1
                trafficHitCooldownSec = 0.70f
                crashRecoveryTimerSec = 0.30f * dmgMul
                collisionKind = CollisionKind.TRAFFIC
                loseDrift()

                val fx = sin(yaw)
                val fz = -cos(yaw)
                val rx = cos(yaw)
                val rz = sin(yaw)
                val vwx = fx * forwardSpeed + rx * lateralSpeed
                val vwz = fz * forwardSpeed + rz * lateralSpeed
                var along = vwx * projection.tangentX + vwz * projection.tangentZ
                var lat = vwx * projection.rightX + vwz * projection.rightZ

                val isSideSwipe = overlapLat < overlapLong * 0.75f
                val kickSign = if (dLat >= 0f) 1f else -1f
                var closing: Float

                if (isSideSwipe) {
                    closing = max(0f, -kickSign * lat)
                    lat = kickSign * max(2.2f, closing * 0.35f)
                    along *= (1f - 0.08f * dmgMul)
                    x += projection.rightX * (kickSign * overlapLat)
                    z += projection.rightZ * (kickSign * overlapLat)
                    other.targetLateralOffset = (other.lateralOffset - kickSign * 3.4f)
                        .coerceIn(-(track.location.roadHalfWidth - 1.6f), track.location.roadHalfWidth - 1.6f)
                    other.speedMetersPerSec *= 0.85f
                    other.crashRecoverySec = if (other.isRival) 1.2f else 1.8f
                } else if (ds <= 0f) {
                    // we ran into the back of it: keep a share of the closing speed, shove it forward
                    closing = max(0f, along - other.speedMetersPerSec)
                    val keepShare = lerp(0.58f, 0.30f, dmgMul)
                    along = other.speedMetersPerSec + closing * keepShare
                    other.speedMetersPerSec = min(other.speedMetersPerSec + closing * 0.60f, max(along + 8f, 10f))
                    val playerBack = max(1.6f, overlapLong - 2.4f)
                    x -= projection.tangentX * playerBack
                    z -= projection.tangentZ * playerBack
                    other.crashRecoverySec = if (other.isRival) 2.0f else 3.2f
                } else {
                    // we were hit from behind / pushed past it
                    closing = max(0f, other.speedMetersPerSec - along)
                    along += closing * 0.5f
                    other.speedMetersPerSec *= 0.8f
                    other.crashRecoverySec = if (other.isRival) 1.4f else 2.2f
                }

                other.crashed = true
                other.crashSpinRad = -kickSign * 0.34f
                other.passedByPlayer = true

                val nvx = projection.tangentX * along + projection.rightX * lat
                val nvz = projection.tangentZ * along + projection.rightZ * lat
                forwardSpeed = nvx * fx + nvz * fz
                lateralSpeed = nvx * rx + nvz * rz

                yawRate += kickSign * closing.coerceIn(6f, 40f) * 0.045f
                wallImpactIntensity = (0.55f + closing / 40f).coerceIn(0.6f, 1.0f)
                registerImpact(
                    (x + other.x) * 0.5f,
                    (z + other.z) * 0.5f,
                    (closing / 30f).coerceIn(0.35f, 1f),
                )
            } else {
                // Glancing past a crashed / just-hit car: smoothly push clear without teleporting at 120Hz
                val pushSide = if (dLat >= 0f) 1f else -1f
                val pushStep = min(overlapLat, 10f * dt)
                x += projection.rightX * (pushSide * pushStep)
                z += projection.rightZ * (pushSide * pushStep)
                if (abs(ds) < 3.6f && abs(dLat) < 1.6f) {
                    forwardSpeed = forwardSpeed.coerceAtMost(max(other.speedMetersPerSec + 6f, 12f))
                }
            }
        } else if (!other.isRival && !other.passedByPlayer && !other.crashed &&
            ds in 2.4f..9.0f && abs(dLat) < 3.5f && forwardSpeed > 32f
        ) {
            other.passedByPlayer = true
            nearMisses += 1
            nearMissFlashIntensity = 1.0f
            nitroNormalized = min(1f, nitroNormalized + 0.16f)
        }
    }

    private fun registerImpact(ix: Float, iz: Float, strength: Float) {
        impactCounter++
        lastImpactX = ix
        lastImpactZ = iz
        lastImpactStrength = strength
    }

    // =========================================================================================
    // Telemetry
    // =========================================================================================

    fun toTelemetry(bestTimeMs: Long?, isNewRecord: Boolean): RaceTelemetry {
        val kmh = (abs(forwardSpeed) * 3.6f).toInt()
        val gearDisplay = if (forwardSpeed < -0.5f) 0 else gearIndex + 1
        val rpm = if (status == RaceStatus.READY) {
            if (countdownActive) {
                // revving on the grid with a limiter bounce
                val rev = 0.14f + launchRev * 0.74f
                if (launchRev > 0.9f) 0.86f + 0.05f * sin(countdownRemainingSec * 38f) else rev
            } else {
                0.14f
            }
        } else {
            rpmDisplay
        }
        val progress = ((currentDistance - 12f) / (track.finishDistance - 12f).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val finished = status == RaceStatus.FINISHED
        val racers = 1 + trafficManager.rivals.size
        val position = trafficManager.playerPosition(
            playerDistance = currentDistance,
            playerFinished = finished,
            playerFinishSec = finishTimeSec,
            finishDistance = track.finishDistance,
        )

        if (abs(currentDistance - lastRadarDist) >= 1.5f) {
            lastRadarDist = currentDistance
            updateRadarBuffers()
        }

        return RaceTelemetry(
            status = status,
            location = sessionConfig.location,
            gameMode = sessionConfig.gameMode,
            carPreset = sessionConfig.carPreset,
            trackSeed = track.seed,
            speedKmh = kmh,
            topSpeedKmh = topSpeedKmh.coerceAtLeast(kmh),
            rpmNormalized = rpm,
            gear = gearDisplay,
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
            countdownSec = if (status == RaceStatus.READY && countdownActive) max(0f, countdownRemainingSec) else 0f,
            showGo = goFlashSec > 0f,
            launchQuality = launchQuality,
            isDrifting = isDrifting,
            slipAngleDeg = Math.toDegrees(slipAngle.toDouble()).toFloat(),
            driftPendingScore = (driftPending * driftMultiplier).toInt(),
            driftTotalScore = driftTotalScore,
            driftMultiplier = driftMultiplier,
            isDrafting = isDrafting,
            racePosition = position,
            racerCount = racers,
            throttleNormalized = throttleAmount,
            tireSlip = tireSlip,
            gearShiftCounter = shiftCounter,
            isRevLimiter = isRevLimiter,
            isScraping = isScraping,
            coinsCollected = coinsCollected,
            coinFlashIntensity = coinFlashIntensity,
            livesLeft = livesLeft,
            score = score,
            steerVisualDeg = Math.toDegrees(steerVisualAngle.toDouble()).toFloat(),
            radarRoadPoints = radarRoadBuffer,
            radarBlips = radarBlipBuffer,
        )
    }

    private fun updateRadarBuffers() {
        val fwdX = sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = sin(yaw)
        val range = 95f

        for (i in 0 until RADAR_ROAD_COUNT) {
            val dist = currentDistance - 15f + i * 11f
            val s = track.sampleAtDistance(dist.coerceIn(0f, track.totalBuiltLength))
            val wx = s.x - x
            val wz = s.z - z
            val localX = ((wx * rightX + wz * rightZ) / range).coerceIn(-1.2f, 1.2f)
            val localZ = ((wx * fwdX + wz * fwdZ) / range).coerceIn(-1.2f, 1.2f)
            radarRoadBuffer[i * 2] = localX
            radarRoadBuffer[i * 2 + 1] = localZ
        }

        var bIdx = 0
        fun pushBlip(wx: Float, wz: Float, kind: Float) {
            if (bIdx >= RADAR_BLIP_COUNT) return
            val dx = wx - x
            val dz = wz - z
            val lx = (dx * rightX + dz * rightZ) / range
            val lz = (dx * fwdX + dz * fwdZ) / range
            if (lx * lx + lz * lz <= 1.0f) {
                radarBlipBuffer[bIdx * 3] = lx
                radarBlipBuffer[bIdx * 3 + 1] = lz
                radarBlipBuffer[bIdx * 3 + 2] = kind
                bIdx++
            }
        }
        for (i in trafficManager.rivals.indices) {
            val c = trafficManager.rivals[i]
            if (c.distance - currentDistance in -20f..110f) pushBlip(c.x, c.z, 1f)
        }
        for (i in trafficManager.cars.indices) {
            val c = trafficManager.cars[i]
            if (c.distance - currentDistance in -20f..110f) pushBlip(c.x, c.z, 0f)
        }
        for (i in coins.indices) {
            val c = coins[i]
            if (!c.collected && c.distance - currentDistance in 0f..90f) pushBlip(c.x, c.z, 2f)
        }
        while (bIdx < RADAR_BLIP_COUNT) {
            radarBlipBuffer[bIdx * 3 + 2] = -1f
            bIdx++
        }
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

    companion object {
        /** Top speed of each gear as a fraction of the car's top speed. */
        private val GEAR_TOP_FRACTION = floatArrayOf(0.20f, 0.36f, 0.54f, 0.72f, 0.88f, 1.0f)
        private const val COIN_POOL_SIZE = 48
        private const val RADAR_ROAD_COUNT = 12
        private const val RADAR_BLIP_COUNT = 18
    }
}
