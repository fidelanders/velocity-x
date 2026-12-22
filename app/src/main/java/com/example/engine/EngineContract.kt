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
    val handbrake: Boolean = false,
) {
    val combinedSteer: Float
        get() {
            val digital = (if (steerRight) 1f else 0f) - (if (steerLeft) 1f else 0f)
            return (digital + analogSteer).coerceIn(-1f, 1f)
        }

    val hasActiveDriveInput: Boolean
        get() = throttle || brake || steerLeft || steerRight || nitro || handbrake ||
            kotlin.math.abs(analogSteer) > 0.12f
}

data class RaceSessionConfig(
    val location: CircuitLocation = CircuitLocation.LAGOS_COASTAL,
    val gameMode: GameMode = GameMode.CIRCUIT_SPRINT,
    val carPreset: CarPreset = CarPreset.PHANTOM_GT,
    val trackSeed: Long = System.nanoTime(),
    /** Grid countdown (3-2-1-GO) before the race starts. 0 starts the race on first input. */
    val countdownSec: Float = 3f,
    val customization: CarCustomization = CarCustomization(),
)

/** Result of the standing start: a well-timed throttle tap on the final countdown beat earns a boost. */
enum class LaunchQuality {
    NONE,
    PERFECT,
}

/** Multi-angle 3D camera views selectable live during racing (Template A camera button). */
enum class CameraMode(val label: String) {
    CHASE("CHASE"),
    CLOSE("CLOSE"),
    HOOD("HOOD"),
    SHOW("3D VIEW"),
}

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
    // --- Need-for-Speed style additions -------------------------------------------------
    /** Seconds left on the grid countdown, 0 when not counting down. */
    val countdownSec: Float = 0f,
    /** True for ~0.9s after GO so the HUD can flash "GO!". */
    val showGo: Boolean = false,
    val launchQuality: LaunchQuality = LaunchQuality.NONE,
    val isDrifting: Boolean = false,
    val slipAngleDeg: Float = 0f,
    /** Drift points currently being built (lost on a crash, banked when the drift ends cleanly). */
    val driftPendingScore: Int = 0,
    val driftTotalScore: Int = 0,
    val driftMultiplier: Int = 1,
    val isDrafting: Boolean = false,
    /** 1-based race position (1 = leading). Always 1 when there are no rivals. */
    val racePosition: Int = 1,
    val racerCount: Int = 1,
    val throttleNormalized: Float = 0f,
    /** 0..1 how hard the tyres are sliding (drives smoke, skid marks and squeal). */
    val tireSlip: Float = 0f,
    /** Increments on every gear change so audio / HUD can react to the shift. */
    val gearShiftCounter: Int = 0,
    val isRevLimiter: Boolean = false,
    val isScraping: Boolean = false,
    // --- Template 1 & 2 additions: coins, score, lives & minimap radar ------------------
    val coinsCollected: Int = 0,
    val coinFlashIntensity: Float = 0f,
    val livesLeft: Int = 3,
    val score: Int = 0,
    val steerVisualDeg: Float = 0f,
    val cameraMode: CameraMode = CameraMode.CHASE,
    /** Compact radar snapshot: pairs of (dx, dz) normalized -1..1 for nearby cars/rivals ahead. */
    val radarRoadPoints: FloatArray = FloatArray(0),
    val radarBlips: FloatArray = FloatArray(0),
)

interface GameEngineBridge {
    val telemetry: StateFlow<RaceTelemetry>
    fun configureSession(config: RaceSessionConfig)
    fun updateInput(input: ControlInput)
    fun pause()
    fun resume()
    fun restart()
}
