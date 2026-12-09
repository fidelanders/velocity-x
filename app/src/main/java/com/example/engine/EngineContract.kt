package com.example.engine

import kotlinx.coroutines.flow.StateFlow

enum class RaceStatus {
    READY,
    RACING,
    PAUSED,
    FINISHED,
}

enum class CollisionKind {
    NONE,
    BARRIER,
    TRAFFIC,
}

data class ControlInput(
    val throttle: Boolean = false,
    val brake: Boolean = false,
    val steerLeft: Boolean = false,
    val steerRight: Boolean = false,
    val nitro: Boolean = false,
    val analogSteer: Float = 0f,
) {
    val combinedSteer: Float
        get() {
            val digital = (if (steerRight) 1f else 0f) - (if (steerLeft) 1f else 0f)
            return (digital + analogSteer).coerceIn(-1f, 1f)
        }

    val hasActiveDriveInput: Boolean
        get() = throttle || brake || steerLeft || steerRight || nitro || kotlin.math.abs(analogSteer) > 0.12f
}

data class RaceSessionConfig(
    val location: CircuitLocation = CircuitLocation.LAGOS_COASTAL,
    val gameMode: GameMode = GameMode.CIRCUIT_SPRINT,
    val carPreset: CarPreset = CarPreset.PHANTOM_GT,
    val trackSeed: Long = System.nanoTime(),
)

data class RaceTelemetry(
    val status: RaceStatus = RaceStatus.READY,
    val location: CircuitLocation = CircuitLocation.LAGOS_COASTAL,
    val gameMode: GameMode = GameMode.CIRCUIT_SPRINT,
    val carPreset: CarPreset = CarPreset.PHANTOM_GT,
    val trackSeed: Long = 0L,
    val speedKmh: Int = 0,
    val topSpeedKmh: Int = 0,
    val rpmNormalized: Float = 0.12f,
    val gear: Int = 1,
    val nitroNormalized: Float = 1.0f,
    val isNitroActive: Boolean = false,
    val isCrashedStop: Boolean = false,
    val progressNormalized: Float = 0f,
    val distanceMeters: Float = 0f,
    val totalDistanceMeters: Float = 1450f,
    val elapsedMs: Long = 0L,
    val bestTimeMs: Long? = null,
    val isNewRecord: Boolean = false,
    val wallHits: Int = 0,
    val carHits: Int = 0,
    val nearMisses: Int = 0,
    val nearMissFlashIntensity: Float = 0f,
    val isBraking: Boolean = false,
    val wallImpactIntensity: Float = 0f,
    val collisionKind: CollisionKind = CollisionKind.NONE,
    val lateralOffsetNormalized: Float = 0f,
)

interface GameEngineBridge {
    val telemetry: StateFlow<RaceTelemetry>
    fun configureSession(config: RaceSessionConfig)
    fun updateInput(input: ControlInput)
    fun pause()
    fun resume()
    fun restart()
}
