package com.example

import com.example.engine.CarPreset
import com.example.engine.CircuitLocation
import com.example.engine.ControlInput
import com.example.engine.GameMode
import com.example.engine.RaceSessionConfig
import com.example.engine.RaceStatus
import com.example.engine.TrackDefinition
import com.example.engine.VehiclePhysics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class VehiclePhysicsTest {

    @Test
    fun throttleAcceleratesAndTransitionsToRacing() {
        val physics = VehiclePhysics(
            RaceSessionConfig(
                location = CircuitLocation.LAGOS_COASTAL,
                gameMode = GameMode.TIME_ATTACK,
                carPreset = CarPreset.PHANTOM_GT,
                trackSeed = 42L,
            ),
        )
        assertEquals(RaceStatus.READY, physics.status)

        repeat(90) {
            physics.step(1f / 60f, ControlInput(throttle = true))
        }

        assertEquals(RaceStatus.RACING, physics.status)
        assertTrue("Expected car to accelerate", physics.forwardSpeed > 25f)
        assertTrue("Expected distance to advance", physics.currentDistance > 25f)
    }

    @Test
    fun brakingSlowsVehicleDown() {
        val physics = VehiclePhysics(RaceSessionConfig(trackSeed = 42L))
        repeat(120) {
            physics.step(1f / 60f, ControlInput(throttle = true))
        }
        val peakSpeed = physics.forwardSpeed

        repeat(45) {
            physics.step(1f / 60f, ControlInput(brake = true))
        }

        assertTrue("Expected braking to reduce speed", physics.forwardSpeed < peakSpeed * 0.6f)
    }

    @Test
    fun steeringChangesHeadingAndTriggersBarrierCollisionAtEdge() {
        val physics = VehiclePhysics(RaceSessionConfig(trackSeed = 42L))
        var maxYaw = 0f
        repeat(180) {
            physics.step(1f / 60f, ControlInput(throttle = true, steerRight = true))
            if (physics.yaw > maxYaw) maxYaw = physics.yaw
        }

        assertTrue("Expected car yaw to turn right significantly, peak=$maxYaw", maxYaw > 0.25f)
        assertTrue(
            "Expected barrier impact (hits=${physics.wallHits}, lat=${physics.lateralOffsetNormalized})",
            physics.wallHits >= 1,
        )
        assertTrue(
            "Expected car to remain clamped inside track bounds",
            abs(physics.lateralOffsetNormalized) <= 1.001f,
        )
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
    fun allLocationsSpawnTrafficAndCompleteFinishLine() {
        for (location in CircuitLocation.entries) {
            val physics = VehiclePhysics(
                RaceSessionConfig(
                    location = location,
                    gameMode = GameMode.CIRCUIT_SPRINT,
                    carPreset = CarPreset.LAGOS_APEX,
                    trackSeed = 1234L,
                ),
            )
            assertEquals(GameMode.CIRCUIT_SPRINT.trafficCount, physics.trafficManager.cars.size)
            assertTrue(
                "Traffic cars should start visibly ahead on road",
                physics.trafficManager.cars.all { it.distance >= 60f },
            )
        }

        val track = TrackDefinition.forLocation(CircuitLocation.LAGOS_COASTAL, seed = 77L)
        val physics = VehiclePhysics(
            RaceSessionConfig(
                location = CircuitLocation.LAGOS_COASTAL,
                gameMode = GameMode.TIME_ATTACK,
                carPreset = CarPreset.FURY_CHARGER,
                trackSeed = 77L,
            ),
        )

        var steps = 0
        while (physics.status != RaceStatus.FINISHED && steps < 4500) {
            val proj = physics.track.projectPoint(physics.x, physics.z, 0)
            var headingErr = proj.headingRad - physics.yaw
            while (headingErr > Math.PI) headingErr -= (2.0 * Math.PI).toFloat()
            while (headingErr < -Math.PI) headingErr += (2.0 * Math.PI).toFloat()

            val steer = ((headingErr * 1.8f) - proj.lateralOffset * 0.12f).coerceIn(-1f, 1f)
            physics.step(1f / 60f, ControlInput(throttle = true, analogSteer = steer))
            steps++
        }

        assertEquals(RaceStatus.FINISHED, physics.status)
        assertTrue(physics.currentDistance >= track.finishDistance)
        assertTrue(physics.elapsedMs > 0L)

        physics.reset(newSeed = 88L)
        assertEquals(RaceStatus.READY, physics.status)
        assertEquals(0f, physics.forwardSpeed, 0.001f)
        assertEquals(0, physics.wallHits)
        assertEquals(0, physics.carHits)
        assertEquals(0L, physics.elapsedMs)
        assertEquals(88L, physics.track.seed)
    }

    @Test
    fun trafficCollisionStopsBothCarsAndContinuesFromCrashSpot() {
        val physics = VehiclePhysics(
            RaceSessionConfig(
                location = CircuitLocation.LAGOS_COASTAL,
                gameMode = GameMode.TRAFFIC_DODGE,
                carPreset = CarPreset.SKYLINE_TURBO,
                trackSeed = 55L,
            ),
        )
        assertEquals(GameMode.TRAFFIC_DODGE.trafficCount, physics.trafficManager.cars.size)

        // Place first traffic car ahead in center lane and drive into it
        val leadCar = physics.trafficManager.cars.first()
        leadCar.distance = 36f
        leadCar.lateralOffset = 0f
        leadCar.targetLateralOffset = 0f
        leadCar.speedMetersPerSec = 5f

        var crashedStep = -1
        for (step in 0 until 180) {
            val proj = physics.track.projectPoint(physics.x, physics.z, 0)
            var headingErr = proj.headingRad - physics.yaw
            while (headingErr > Math.PI) headingErr -= (2.0 * Math.PI).toFloat()
            while (headingErr < -Math.PI) headingErr += (2.0 * Math.PI).toFloat()
            val steer = ((headingErr * 1.6f) - proj.lateralOffset * 0.12f).coerceIn(-1f, 1f)
            physics.step(1f / 60f, ControlInput(throttle = true, analogSteer = steer))
            if (physics.carHits >= 1) {
                crashedStep = step
                break
            }
        }

        assertTrue("Expected collision with traffic car", crashedStep >= 0 && physics.carHits >= 1)
        assertEquals("Player car must stop at crash point", 0f, physics.forwardSpeed, 0.01f)
        assertTrue("Hit traffic car should be marked crashed", leadCar.crashed)
        assertEquals("Hit traffic car must stop at crash point", 0f, leadCar.speedMetersPerSec, 0.01f)

        val crashDistance = physics.currentDistance
        assertTrue("Crash happened down the road from start line", crashDistance > 25f)

        // Recover after crash pause and steer around stopped car — player continues from crashDistance!
        repeat(90) {
            physics.step(1f / 60f, ControlInput(throttle = true, analogSteer = -0.35f))
        }

        assertTrue("Player should continue accelerating after crash recovery", physics.forwardSpeed > 15f)
        assertTrue(
            "Player should continue forward from crash spot ($crashDistance), now=${physics.currentDistance}",
            physics.currentDistance >= crashDistance,
        )
    }

    @Test
    fun nitroBoostIncreasesSpeedAndDrainsTank() {
        val normalPhysics = VehiclePhysics(RaceSessionConfig(carPreset = CarPreset.PHANTOM_GT, trackSeed = 10L))
        val nitroPhysics = VehiclePhysics(RaceSessionConfig(carPreset = CarPreset.PHANTOM_GT, trackSeed = 10L))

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
}
