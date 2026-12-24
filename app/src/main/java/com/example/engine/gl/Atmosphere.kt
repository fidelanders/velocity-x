package com.example.engine.gl

import com.example.engine.CircuitLocation
import kotlin.math.sqrt

/**
 * Time-of-day / mood for a circuit. Drives sky, fog, sun, ambient light and how strongly
 * emissive geometry (neon, windows, lamps) and the car headlights read.
 */
class Atmosphere(
    val skyTop: FloatArray,
    val skyHorizon: FloatArray,
    val fog: FloatArray,
    val fogNear: Float,
    val fogFar: Float,
    sunDirection: FloatArray,
    val sunColor: FloatArray,
    val ambientSky: FloatArray,
    val ambientGround: FloatArray,
    /** Scales the effect of vertex-emissive surfaces (neon strips, windows, lamp heads). */
    val glowStrength: Float,
    /** Strength of the player's headlight cone on the road. 0 disables it. */
    val headlightStrength: Float,
    /** Overall brightness applied to the fog-blended result. */
    val exposure: Float,
) {
    val sunDir: FloatArray = normalize(sunDirection)

    companion object {
        private fun normalize(v: FloatArray): FloatArray {
            val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(0.0001f)
            return floatArrayOf(v[0] / l, v[1] / l, v[2] / l)
        }

        fun forLocation(location: CircuitLocation): Atmosphere = when (location) {
            // Crisp daylight Grand Prix circuit lighting for poly_race_track.glb
            CircuitLocation.POLY_CIRCUIT -> Atmosphere(
                skyTop = floatArrayOf(0.20f, 0.54f, 0.92f),
                skyHorizon = floatArrayOf(0.84f, 0.91f, 0.98f),
                fog = floatArrayOf(0.78f, 0.87f, 0.96f),
                fogNear = 190f,
                fogFar = 640f,
                sunDirection = floatArrayOf(0.55f, 0.72f, -0.42f),
                sunColor = floatArrayOf(1.00f, 0.97f, 0.88f),
                ambientSky = floatArrayOf(0.62f, 0.68f, 0.78f),
                ambientGround = floatArrayOf(0.32f, 0.34f, 0.30f),
                glowStrength = 0.65f,
                headlightStrength = 0.0f,
                exposure = 1.08f,
            )
            // Bright sunlit tropical coastal highway (Template B)
            CircuitLocation.LAGOS_COASTAL -> Atmosphere(
                skyTop = floatArrayOf(0.24f, 0.56f, 0.88f),
                skyHorizon = floatArrayOf(0.96f, 0.90f, 0.78f),
                fog = floatArrayOf(0.86f, 0.88f, 0.86f),
                fogNear = 135f,
                fogFar = 520f,
                sunDirection = floatArrayOf(0.68f, 0.50f, -0.54f),
                sunColor = floatArrayOf(1.00f, 0.92f, 0.74f),
                ambientSky = floatArrayOf(0.58f, 0.66f, 0.76f),
                ambientGround = floatArrayOf(0.32f, 0.30f, 0.24f),
                glowStrength = 0.55f,
                headlightStrength = 0.0f,
                exposure = 1.06f,
            )
            // Bright sunny urban boulevard (Template A)
            CircuitLocation.TOKYO_WANGAN -> Atmosphere(
                skyTop = floatArrayOf(0.30f, 0.60f, 0.92f),
                skyHorizon = floatArrayOf(0.86f, 0.90f, 0.94f),
                fog = floatArrayOf(0.80f, 0.85f, 0.90f),
                fogNear = 120f,
                fogFar = 490f,
                sunDirection = floatArrayOf(-0.42f, 0.72f, -0.55f),
                sunColor = floatArrayOf(1.00f, 0.96f, 0.86f),
                ambientSky = floatArrayOf(0.56f, 0.62f, 0.72f),
                ambientGround = floatArrayOf(0.30f, 0.30f, 0.32f),
                glowStrength = 0.75f,
                headlightStrength = 0.0f,
                exposure = 1.05f,
            )
            // Crisp Mediterranean sunny harbor
            CircuitLocation.MONACO_RIVIERA -> Atmosphere(
                skyTop = floatArrayOf(0.18f, 0.54f, 0.92f),
                skyHorizon = floatArrayOf(0.84f, 0.91f, 0.98f),
                fog = floatArrayOf(0.78f, 0.86f, 0.94f),
                fogNear = 125f,
                fogFar = 500f,
                sunDirection = floatArrayOf(0.52f, 0.64f, -0.56f),
                sunColor = floatArrayOf(1.00f, 0.95f, 0.84f),
                ambientSky = floatArrayOf(0.56f, 0.64f, 0.78f),
                ambientGround = floatArrayOf(0.30f, 0.28f, 0.26f),
                glowStrength = 0.60f,
                headlightStrength = 0.0f,
                exposure = 1.06f,
            )
            // Sunlit golden desert boulevard
            CircuitLocation.DUBAI_STRIP -> Atmosphere(
                skyTop = floatArrayOf(0.28f, 0.58f, 0.90f),
                skyHorizon = floatArrayOf(0.98f, 0.90f, 0.74f),
                fog = floatArrayOf(0.90f, 0.84f, 0.74f),
                fogNear = 130f,
                fogFar = 510f,
                sunDirection = floatArrayOf(0.40f, 0.58f, -0.71f),
                sunColor = floatArrayOf(1.00f, 0.92f, 0.76f),
                ambientSky = floatArrayOf(0.60f, 0.64f, 0.74f),
                ambientGround = floatArrayOf(0.38f, 0.32f, 0.24f),
                glowStrength = 0.65f,
                headlightStrength = 0.0f,
                exposure = 1.04f,
            )
        }
    }
}
