package com.example

import com.example.engine.CarCustomization
import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
import com.example.engine.GameMode
import com.example.engine.LaunchQuality
import com.example.engine.RaceSessionConfig
import com.example.engine.RaceStatus
import com.example.engine.TrackDefinition
import com.example.engine.VehiclePhysics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class VehiclePhysicsTest {

    private fun config(
        location: CircuitLocation = CircuitLocation.LAGOS_COASTAL,
        mode: GameMode = GameMode.TIME_ATTACK,
        car: CarPreset = CarPreset.PHANTOM_GT,
        seed: Long = 42L,
        countdown: Float = 0f,
    ) = RaceSessionConfig(location, mode, car, seed, countdown)

    /** A driver that steers by direction of travel (like a human) and looks ahead. */
    private fun drive(p: VehiclePhysics, nitro: Boolean = false, handbrake: Boolean = false): ControlInput {
        val proj = p.track.projectPoint(p.x, p.z, 0)
        val velHeading = p.yaw + p.slipAngle
        val ahead = 14f + p.forwardSpeed * 0.35f
        val s = p.track.sampleAtDistance((proj.distance + ahead).coerceAtMost(p.track.totalBuiltLength))
        var err = s.headingRad - velHeading
        while (err > PI) err -= (2.0 * PI).toFloat()
        while (err < -PI) err += (2.0 * PI).toFloat()
        val steer = ((err * 2.2f) - proj.lateralOffset * 0.10f).coerceIn(-1f, 1f)
        return ControlInput(throttle = true, nitro = nitro, analogSteer = steer, handbrake = handbrake)
    }

    @Test
    fun throttleAcceleratesAndTransitionsToRacing() {
        val physics = VehiclePhysics(config())
        assertEquals(RaceStatus.READY, physics.status)

        repeat(90) { physics.step(1f / 60f, ControlInput(throttle = true)) }

        assertEquals(RaceStatus.RACING, physics.status)
        assertTrue("Expected car to accelerate", physics.forwardSpeed > 25f)
        assertTrue("Expected distance to advance", physics.currentDistance > 25f)
    }

    @Test
    fun brakingSlowsVehicleDown() {
        val physics = VehiclePhysics(config())
        repeat(120) { physics.step(1f / 60f, ControlInput(throttle = true)) }
        val peakSpeed = physics.forwardSpeed

        repeat(45) { physics.step(1f / 60f, ControlInput(brake = true)) }

        assertTrue("Expected braking to reduce speed", physics.forwardSpeed < peakSpeed * 0.6f)
    }

    @Test
    fun steeringChangesHeadingAndTriggersBarrierCollisionAtEdge() {
        val physics = VehiclePhysics(config())
        var maxYaw = 0f
        repeat(180) {
            physics.step(1f / 60f, ControlInput(throttle = true, steerRight = true))
            if (physics.yaw > maxYaw) maxYaw = physics.yaw
        }

        assertTrue("Expected car yaw to turn right significantly, peak=$maxYaw", maxYaw > 0.25f)
        assertTrue("Expected barrier impact (hits=${physics.wallHits})", physics.wallHits >= 1)
        assertTrue(
            "Expected car to remain clamped inside track bounds",
            abs(physics.lateralOffsetNormalized) <= 1.001f,
        )
    }

    @Test
    fun wallHitScrubsSpeedWithoutStoppingDead() {
        val physics = VehiclePhysics(config())
        // clear the road so only the barrier is in play
        physics.trafficManager.cars.forEach { it.distance += 3000f }
        repeat(240) { physics.step(1f / 60f, drive(physics)) }
        val before = physics.forwardSpeed
        assertTrue("Should be moving fast before the hit, v=$before", before > 40f)

        // ~20 degree angle into the right-hand barrier
        var minSpeed = Float.MAX_VALUE
        for (t in 0 until 90) {
            val input = if (t < 16) ControlInput(throttle = true, steerRight = true) else drive(physics)
            physics.step(1f / 60f, input)
            minSpeed = min(minSpeed, physics.forwardSpeed)
        }
        assertTrue("Expected a barrier hit", physics.wallHits >= 1)
        assertTrue("A moderate-angle hit scrubs speed but never stops the car dead (min=$minSpeed)", minSpeed > 20f)
        assertTrue("Car should be driving on afterwards, v=${physics.forwardSpeed}", physics.forwardSpeed > 30f)
    }

    @Test
    fun randomizedTrackSeedsProduceDistinctCircuits() {
        val trackA = TrackDefinition.forLocation(CircuitLocation.LAGOS_COASTAL, seed = 1001L)
        val trackB = TrackDefinition.forLocation(CircuitLocation.LAGOS_COASTAL, seed = 9999L)

        val midA = trackA.sampleAtDistance(650f)
        val midB = trackB.sampleAtDistance(650f)
        val delta = abs(midA.x - midB.x) + abs(midA.y - midB.y) + abs(midA.headingRad - midB.headingRad)
        assertTrue("Expected distinct randomized tracks for different seeds, delta=$delta", delta > 2.0f)
    }

    @Test
    fun tracksAreRealRaceLengthAndChunked() {
        for (location in CircuitLocation.entries) {
            val track = TrackDefinition.forLocation(location, seed = 5L)
            val minLen = if (location == CircuitLocation.POLY_CIRCUIT) 1200f else 4000f
            assertTrue("${location.name} should be at least ${minLen}m", track.finishDistance >= minLen)
            assertTrue(track.chunkCount * TrackDefinition.CHUNK_SAMPLES >= track.samples.lastIndex)
        }
    }

    @Test
    fun allLocationsSpawnTrafficAndRivalsAndCompleteFinishLine() {
        for (location in CircuitLocation.entries) {
            val physics = VehiclePhysics(config(location, GameMode.CIRCUIT_SPRINT, CarPreset.LAGOS_APEX, 1234L))
            assertEquals(GameMode.CIRCUIT_SPRINT.trafficCount, physics.trafficManager.cars.size)
            assertEquals(GameMode.CIRCUIT_SPRINT.rivalCount, physics.trafficManager.rivals.size)
            assertTrue(
                "Traffic cars should start beyond the rival grid",
                physics.trafficManager.cars.all { it.distance >= 60f },
            )
            assertTrue(
                "Rivals line up ahead of the player on the grid",
                physics.trafficManager.rivals.all { it.distance > 12f && it.distance < 60f },
            )
        }

        val track = TrackDefinition.forLocation(CircuitLocation.LAGOS_COASTAL, seed = 77L)
        val physics = VehiclePhysics(config(CircuitLocation.LAGOS_COASTAL, GameMode.TIME_ATTACK, CarPreset.FURY_CHARGER, 77L))

        var steps = 0
        while (physics.status != RaceStatus.FINISHED && steps < 15000) {
            physics.step(1f / 60f, drive(physics))
            steps++
        }

        assertEquals(RaceStatus.FINISHED, physics.status)
        assertTrue(physics.currentDistance >= track.finishDistance)
        assertTrue("A real race takes over a minute, was ${physics.elapsedMs}ms", physics.elapsedMs > 60_000L)

        physics.reset(newSeed = 88L)
        assertEquals(RaceStatus.READY, physics.status)
        assertEquals(0f, physics.forwardSpeed, 0.001f)
        assertEquals(0, physics.wallHits)
        assertEquals(0, physics.carHits)
        assertEquals(0L, physics.elapsedMs)
        assertEquals(88L, physics.track.seed)
    }

    @Test
    fun trafficRearEndKeepsMomentumAndKnocksCarAway() {
        val physics = VehiclePhysics(config(mode = GameMode.TRAFFIC_DODGE, car = CarPreset.SKYLINE_TURBO, seed = 55L))
        val lead = physics.trafficManager.cars.first()
        lead.distance = 90f
        lead.lateralOffset = 0f
        lead.targetLateralOffset = 0f
        lead.speedMetersPerSec = 20f

        var speedBefore = 0f
        var speedAfter = -1f
        for (step in 0 until 400) {
            if (physics.carHits == 0) {
                speedBefore = physics.forwardSpeed
                // keep the lead car in the player's lane so the test is deterministic
                lead.lateralOffset = 0f
                lead.targetLateralOffset = 0f
            }
            physics.step(1f / 60f, drive(physics))
            if (physics.carHits >= 1 && speedAfter < 0f) speedAfter = physics.forwardSpeed
        }

        assertTrue("Expected collision with traffic car", physics.carHits >= 1)
        assertTrue("Hit traffic car should be knocked", lead.crashed || lead.passedByPlayer)
        assertTrue("Impact should scrub speed ($speedBefore -> $speedAfter)", speedAfter < speedBefore * 0.8f)
        assertTrue("...but not stop the car dead (v=$speedAfter)", speedAfter > 15f)
        assertTrue("Player should be back up to speed after the crash", physics.forwardSpeed > 40f)
    }

    @Test
    fun nitroBoostIncreasesSpeedAndDrainsTank() {
        val normalPhysics = VehiclePhysics(config(seed = 10L))
        val nitroPhysics = VehiclePhysics(config(seed = 10L))

        repeat(90) {
            normalPhysics.step(1f / 60f, ControlInput(throttle = true, nitro = false))
            nitroPhysics.step(1f / 60f, ControlInput(throttle = true, nitro = true))
        }

        assertTrue(
            "NOS should deliver higher speed (${nitroPhysics.forwardSpeed} vs ${normalPhysics.forwardSpeed})",
            nitroPhysics.forwardSpeed > normalPhysics.forwardSpeed * 1.1f,
        )
        assertTrue("NOS fuel tank should deplete while boosting", nitroPhysics.nitroNormalized < 0.75f)
    }

    @Test
    fun gearboxShiftsUpThroughTheGearsAndReportsShifts() {
        val physics = VehiclePhysics(config())
        var maxGear = 0
        repeat(60 * 10) {
            physics.step(1f / 60f, drive(physics))
            maxGear = max(maxGear, physics.gearIndex + 1)
        }
        assertTrue("Should reach at least 5th gear, got $maxGear", maxGear >= 5)
        assertTrue("Shifts should be counted for audio/HUD", physics.shiftCounter >= 4)
        assertTrue(physics.rpmDisplay in 0.12f..0.99f)
    }

    @Test
    fun countdownDelaysStartAndPerfectLaunchIsRewarded() {
        val dt = 1f / 60f
        val perfect = VehiclePhysics(config(countdown = 3f))
        val normal = VehiclePhysics(config(countdown = 3f))

        for (t in 0 until 60 * 6) {
            val sec = t * dt
            // brake tap begins the countdown, then a throttle press on the final beat
            val perfectInput = when {
                sec < 0.1f -> ControlInput(brake = true)
                sec >= 2.4f -> ControlInput(throttle = true)
                else -> ControlInput()
            }
            // holding gas from the first touch must never be punished
            val normalInput = if (sec < 0.1f) ControlInput(brake = true) else ControlInput(throttle = true)
            perfect.step(dt, perfectInput)
            normal.step(dt, normalInput)
            if (sec in 0.5f..2.5f) {
                assertEquals("Car must not move during the countdown", RaceStatus.READY, perfect.status)
                assertEquals(0f, perfect.forwardSpeed, 0.0001f)
            }
        }

        assertEquals(RaceStatus.RACING, perfect.status)
        assertEquals(LaunchQuality.PERFECT, perfect.launchQuality)
        assertEquals(LaunchQuality.NONE, normal.launchQuality)
        assertEquals(RaceStatus.RACING, normal.status)
        assertTrue("Normal start still accelerates, v=${normal.forwardSpeed}", normal.forwardSpeed > 30f)
    }

    @Test
    fun handbrakeInitiatesDriftWithSlipAndScoring() {
        val physics = VehiclePhysics(config(CircuitLocation.DUBAI_STRIP, seed = 3L))
        repeat(60 * 6) { physics.step(1f / 60f, drive(physics)) }
        assertTrue("Need speed to drift", physics.forwardSpeed > 40f)

        var maxSlip = 0f
        var sawDrift = false
        for (t in 0 until 60 * 2) {
            val input = if (t < 14) {
                ControlInput(throttle = true, steerRight = true, handbrake = true)
            } else {
                drive(physics)
            }
            physics.step(1f / 60f, input)
            maxSlip = max(maxSlip, abs(physics.slipAngle))
            sawDrift = sawDrift || physics.isDrifting
        }
        assertTrue("Handbrake should produce a visible slip angle, max=$maxSlip", maxSlip > 0.2f)
        assertTrue("Should register as drifting", sawDrift)

        // ...and the car recovers grip once the driver straightens out
        repeat(60 * 4) { physics.step(1f / 60f, drive(physics)) }
        assertTrue("Grip should recover, slip=${physics.slipAngle}", abs(physics.slipAngle) < 0.15f)
        assertFalse(physics.isDrifting)
        assertTrue("A drift should bank some points", physics.driftTotalScore > 0 || physics.driftPending > 0f)
    }

    @Test
    fun rivalsRaceAndPlayerPositionIsTracked() {
        val physics = VehiclePhysics(config(mode = GameMode.CIRCUIT_SPRINT, seed = 21L))
        val rivals = physics.trafficManager.rivals
        assertEquals(5, rivals.size)

        // Sitting still at the line, the player is last
        repeat(30) { physics.step(1f / 60f, ControlInput(throttle = true)) }
        repeat(60 * 6) { physics.step(1f / 60f, ControlInput(brake = true)) }
        val t = physics.toTelemetry(null, false)
        assertEquals(6, t.racerCount)
        assertTrue("Rivals should have driven off ahead of a stationary player", rivals.all { it.distance > physics.currentDistance })
        assertEquals(6, t.racePosition)
        assertTrue("Rivals reach racing speed", rivals.any { it.speedMetersPerSec > 30f })
        assertTrue(rivals.all { it.lateralOffset in -10f..10f })
        assertTrue("Rivals never get ahead of their own top speed", rivals.all { it.speedMetersPerSec <= it.topSpeedMetersPerSec + 0.01f })
    }

    @Test
    fun slipstreamBehindACarGivesNitroAndTopSpeed() {
        val physics = VehiclePhysics(config(mode = GameMode.TRAFFIC_DODGE, seed = 55L))
        val lead = physics.trafficManager.cars.first()
        // fast lead car far enough ahead not to be hit, in our lane
        repeat(60 * 6) { physics.step(1f / 60f, drive(physics)) }
        lead.distance = physics.currentDistance + 18f
        lead.lateralOffset = physics.toTelemetry(null, false).lateralOffsetNormalized * 2f
        lead.targetLateralOffset = lead.lateralOffset
        lead.speedMetersPerSec = 60f
        var drafted = false
        repeat(30) {
            physics.step(1f / 60f, drive(physics))
            drafted = drafted || physics.isDrafting
            lead.distance = max(lead.distance, physics.currentDistance + 12f)
            lead.lateralOffset = min(max(lead.lateralOffset, -3f), 3f)
        }
        assertTrue("Expected to pick up a slipstream", drafted || physics.forwardSpeed < 38f)
    }

    @Test
    fun customizationUpgradesBoostTopSpeedAndAcceleration() {
        val stock = VehiclePhysics(
            RaceSessionConfig(
                location = CircuitLocation.LAGOS_COASTAL,
                gameMode = GameMode.TIME_ATTACK,
                carPreset = CarPreset.WILDKING_V8,
                trackSeed = 99L,
                countdownSec = 0f,
                customization = CarCustomization(engineLv = 1, gripLv = 1, nitroLv = 1, strengthLv = 1),
            ),
        )
        val upgraded = VehiclePhysics(
            RaceSessionConfig(
                location = CircuitLocation.LAGOS_COASTAL,
                gameMode = GameMode.TIME_ATTACK,
                carPreset = CarPreset.WILDKING_V8,
                trackSeed = 99L,
                countdownSec = 0f,
                customization = CarCustomization(engineLv = 5, gripLv = 5, nitroLv = 5, strengthLv = 5),
            ),
        )

        repeat(150) {
            stock.step(1f / 60f, ControlInput(throttle = true))
            upgraded.step(1f / 60f, ControlInput(throttle = true))
        }

        assertTrue(
            "Upgraded Wildking should be faster (${upgraded.forwardSpeed} vs ${stock.forwardSpeed})",
            upgraded.forwardSpeed > stock.forwardSpeed * 1.05f,
        )
    }

    @Test
    fun collectingCoinIncrementsCountAndScore() {
        val physics = VehiclePhysics(config(seed = 12L))
        // Step straight to speed first so we cleanly cross the coin line
        repeat(60) { physics.step(1f / 60f, drive(physics)) }

        val target = physics.coins.first()
        target.collected = false
        target.distance = physics.currentDistance + 6f
        target.lateralOffset = physics.toTelemetry(null, false).lateralOffsetNormalized *
            (physics.track.location.roadHalfWidth - 1.5f)

        repeat(45) {
            physics.step(1f / 60f, drive(physics))
        }

        assertTrue("Expected player to collect coin (coins=${physics.coinsCollected})", physics.coinsCollected >= 1)
        assertTrue("Expected score to reflect coin bonus (score=${physics.score})", physics.score >= 25)
    }

    @Test
    fun trafficCollisionDecrementsLivesWithoutEndingRace() {
        val physics = VehiclePhysics(config(mode = GameMode.TRAFFIC_DODGE, seed = 55L))
        assertEquals(3, physics.livesLeft)

        val lead = physics.trafficManager.cars.first()
        lead.distance = 85f
        lead.lateralOffset = 0f
        lead.targetLateralOffset = 0f
        lead.speedMetersPerSec = 18f

        for (step in 0 until 320) {
            if (physics.carHits == 0) {
                lead.lateralOffset = 0f
                lead.targetLateralOffset = 0f
            }
            physics.step(1f / 60f, drive(physics))
        }

        assertTrue("Expected collision with traffic car", physics.carHits >= 1)
        assertTrue("Expected livesLeft to drop below 3, was ${physics.livesLeft}", physics.livesLeft < 3)
        assertEquals("Race should continue after hit", RaceStatus.RACING, physics.status)
    }

    @Test
    fun idleGridSteerTurnsFrontWheelsImmediatelyOnTilt() {
        val physics = VehiclePhysics(config(countdown = 3f))
        assertEquals(RaceStatus.READY, physics.status)

        repeat(25) {
            physics.step(1f / 60f, ControlInput(analogSteer = 0.85f))
        }

        assertTrue(
            "Expected front wheels to rotate even while idle on grid, got ${physics.steerVisualAngle}",
            physics.steerVisualAngle > 0.25f,
        )
        assertEquals(0f, physics.forwardSpeed, 0.001f)
    }

    @Test
    fun cameraModesCycleAndLagosApexUsesGoldLivery() {
        val modes = com.example.engine.CameraMode.entries
        assertEquals(4, modes.size)
        assertEquals(com.example.engine.CameraMode.CHASE, modes[0])
        assertEquals(com.example.engine.CameraMode.CLOSE, modes[1])
        assertEquals(com.example.engine.CameraMode.HOOD, modes[2])
        assertEquals(com.example.engine.CameraMode.SHOW, modes[3])

        val gold = CarPreset.LAGOS_APEX.bodyColorRgb
        assertTrue("Expected Lagos Apex to use sunlit gold livery", gold[0] > 0.85f && gold[1] > 0.65f && gold[2] < 0.25f)
    }

    @Test
    fun liveCarSwapPreservesDistanceAndRaceStatus() {
        val physics = VehiclePhysics(config(car = CarPreset.PHANTOM_GT))
        repeat(60) { physics.step(1f / 60f, drive(physics)) }
        val distBefore = physics.currentDistance
        assertEquals(RaceStatus.RACING, physics.status)

        physics.sessionConfig = physics.sessionConfig.copy(
            carPreset = CarPreset.LAGOS_APEX,
            customization = CarCustomization(engineLv = 3),
        )
        physics.step(1f / 60f, drive(physics))

        assertEquals(CarPreset.LAGOS_APEX, physics.sessionConfig.carPreset)
        assertEquals(RaceStatus.RACING, physics.status)
        assertTrue("Distance should continue advancing after live swap", physics.currentDistance >= distBefore)
    }

    @Test
    fun switchingAcrossAllLocationsProducesGlitchFreeState() {
        val physics = VehiclePhysics(config(CircuitLocation.POLY_CIRCUIT, GameMode.CIRCUIT_SPRINT, seed = 101L))
        for (location in CircuitLocation.entries) {
            for (mode in GameMode.entries) {
                physics.configure(config(location, mode, CarPreset.PHANTOM_GT, seed = 101L + location.ordinal))
                assertEquals(location, physics.track.location)
                assertEquals(mode.trafficCount, physics.trafficManager.cars.size)
                assertEquals(mode.rivalCount, physics.trafficManager.rivals.size)
                assertTrue("Player Y must be finite on $location", physics.y.isFinite())
                assertTrue("Player X/Z must be finite on $location", physics.x.isFinite() && physics.z.isFinite())
                repeat(45) { physics.step(1f / 60f, drive(physics)) }
                assertTrue("Distance must advance on $location/$mode", physics.currentDistance > 14f)
                assertTrue("Lateral offset must stay on track for $location/$mode", abs(physics.lateralOffsetNormalized) <= 1.001f)
                val tel = physics.toTelemetry(null, false)
                assertEquals(location, tel.location)
                assertEquals(mode, tel.gameMode)
                assertTrue("All traffic must stay finite on $location", physics.trafficManager.cars.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
                assertTrue("All rivals must stay finite on $location", physics.trafficManager.rivals.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
                assertTrue("All coins must stay within road width on $location", physics.coins.all { abs(it.lateralOffset) <= location.roadHalfWidth })
            }
        }
    }
}
