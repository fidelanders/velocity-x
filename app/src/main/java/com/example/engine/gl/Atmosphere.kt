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
            // Golden hour on the Atlantic seawall
            CircuitLocation.LAGOS_COASTAL -> Atmosphere(
                skyTop = floatArrayOf(0.10f, 0.22f, 0.52f),
                skyHorizon = floatArrayOf(1.00f, 0.60f, 0.32f),
                fog = floatArrayOf(0.95f, 0.58f, 0.40f),
                fogNear = 120f,
                fogFar = 470f,
                sunDirection = floatArrayOf(-0.62f, 0.34f, -0.70f),
                sunColor = floatArrayOf(1.00f, 0.62f, 0.34f),
                ambientSky = floatArrayOf(0.46f, 0.40f, 0.52f),
                ambientGround = floatArrayOf(0.24f, 0.18f, 0.16f),
                glowStrength = 0.9f,
                headlightStrength = 0.35f,
                exposure = 1.05f,
            )
            // Night run over the bay, neon everywhere
            CircuitLocation.TOKYO_WANGAN -> Atmosphere(
                skyTop = floatArrayOf(0.005f, 0.010f, 0.045f),
                skyHorizon = floatArrayOf(0.13f, 0.07f, 0.26f),
                fog = floatArrayOf(0.05f, 0.04f, 0.13f),
                fogNear = 70f,
                fogFar = 430f,
                sunDirection = floatArrayOf(-0.35f, 0.80f, 0.30f),
                sunColor = floatArrayOf(0.30f, 0.38f, 0.70f),
                ambientSky = floatArrayOf(0.12f, 0.14f, 0.30f),
                ambientGround = floatArrayOf(0.05f, 0.05f, 0.10f),
                glowStrength = 1.55f,
                headlightStrength = 1.0f,
                exposure = 1.15f,
            )
            // Blue hour above the harbour
            CircuitLocation.MONACO_RIVIERA -> Atmosphere(
                skyTop = floatArrayOf(0.07f, 0.13f, 0.38f),
                skyHorizon = floatArrayOf(0.96f, 0.66f, 0.54f),
                fog = floatArrayOf(0.66f, 0.52f, 0.58f),
                fogNear = 100f,
                fogFar = 440f,
                sunDirection = floatArrayOf(0.55f, 0.30f, -0.65f),
                sunColor = floatArrayOf(1.00f, 0.74f, 0.52f),
                ambientSky = floatArrayOf(0.34f, 0.34f, 0.52f),
                ambientGround = floatArrayOf(0.16f, 0.14f, 0.20f),
                glowStrength = 1.2f,
                headlightStrength = 0.6f,
                exposure = 1.05f,
            )
            // Desert dusk, glowing skyline
            CircuitLocation.DUBAI_STRIP -> Atmosphere(
                skyTop = floatArrayOf(0.03f, 0.04f, 0.17f),
                skyHorizon = floatArrayOf(0.98f, 0.40f, 0.22f),
                fog = floatArrayOf(0.52f, 0.24f, 0.26f),
                fogNear = 90f,
                fogFar = 450f,
                sunDirection = floatArrayOf(0.30f, 0.16f, -0.94f),
                sunColor = floatArrayOf(1.00f, 0.50f, 0.26f),
                ambientSky = floatArrayOf(0.30f, 0.22f, 0.38f),
                ambientGround = floatArrayOf(0.14f, 0.10f, 0.12f),
                glowStrength = 1.35f,
                headlightStrength = 0.8f,
                exposure = 1.08f,
            )
        }
    }
}
