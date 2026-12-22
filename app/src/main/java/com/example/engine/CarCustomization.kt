package com.example.engine

/** Distinct 3D chassis silhouettes matching the garage & highway racing templates. */
enum class CarBodyStyle {
    SUPERCAR,        // Low-slung twin-turbo coupe (Template 1 red hero)
    WIDEBODY_MUSCLE, // Aggressive widebody muscle sedan (Template 2 black/purple hero)
    WILDKING_STACKS, // Custom fastback muscle with dual tall hood exhaust stacks (Template 3 hero)
    HYPERCAR,        // Aero V12 wedge hypercar
    TUNER_DRIFT,     // Flared AWD street tuner
    HEAVY_RIG,       // Armored street cruiser rig
}

/** Custom exhaust / aero add-ons selectable in the Garage and rendered live in 3D. */
enum class ExhaustStyle(val label: String, val cost: Int) {
    STOCK("STOCK", 0),
    DUAL_STACKS("STACKS", 350),
    GT_WING("GT WING", 300),
}

enum class UpgradeStat(val label: String) {
    ENGINE("ENGINE"),
    GRIP("GRIP"),
    NITRO("NOS"),
    STRENGTH("ARMOR"),
}

data class SwatchColor(
    val id: String,
    val label: String,
    val rgb: FloatArray,
    val cost: Int = 0,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SwatchColor) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

/**
 * Per-car visual customization and upgrade levels (1..5), persisted in DataStore and applied
 * to both the 3D garage turntable, the in-race 3D chassis/rims, and VehiclePhysics.
 */
data class CarCustomization(
    val engineLv: Int = 1,
    val gripLv: Int = 1,
    val nitroLv: Int = 1,
    val strengthLv: Int = 1,
    /** -1 uses the car's signature paint livery. */
    val paintIndex: Int = -1,
    /** -1 uses the car's signature rim color. */
    val rimIndex: Int = -1,
    val exhaustStyle: ExhaustStyle? = null,
    val favorite: Boolean = false,
) {
    fun levelFor(stat: UpgradeStat): Int = when (stat) {
        UpgradeStat.ENGINE -> engineLv
        UpgradeStat.GRIP -> gripLv
        UpgradeStat.NITRO -> nitroLv
        UpgradeStat.STRENGTH -> strengthLv
    }.coerceIn(1, MAX_LEVEL)

    fun withLevel(stat: UpgradeStat, level: Int): CarCustomization {
        val clamped = level.coerceIn(1, MAX_LEVEL)
        return when (stat) {
            UpgradeStat.ENGINE -> copy(engineLv = clamped)
            UpgradeStat.GRIP -> copy(gripLv = clamped)
            UpgradeStat.NITRO -> copy(nitroLv = clamped)
            UpgradeStat.STRENGTH -> copy(strengthLv = clamped)
        }
    }

    fun resolvedPaintRgb(preset: CarPreset): FloatArray =
        GarageCatalog.PAINT_SWATCHES.getOrNull(paintIndex)?.rgb ?: preset.bodyColorRgb

    fun resolvedRimRgb(preset: CarPreset): FloatArray =
        GarageCatalog.RIM_SWATCHES.getOrNull(rimIndex)?.rgb ?: preset.defaultRimRgb

    fun resolvedExhaust(preset: CarPreset): ExhaustStyle =
        exhaustStyle ?: preset.defaultExhaustStyle

    /** Speed multiplier: +4% per level above 1 (up to +16%). */
    val speedMultiplier: Float
        get() = 1f + (engineLv - 1).coerceIn(0, 4) * 0.04f

    /** Acceleration multiplier: +6% per level above 1 (up to +24%). */
    val accelMultiplier: Float
        get() = 1f + (engineLv - 1).coerceIn(0, 4) * 0.06f

    /** Lateral grip multiplier: +8% per level above 1 (up to +32%). */
    val gripMultiplier: Float
        get() = 1f + (gripLv - 1).coerceIn(0, 4) * 0.08f

    /** NOS efficiency multiplier: drains slower & boosts harder at higher levels. */
    val nitroDrainMultiplier: Float
        get() = 1f - (nitroLv - 1).coerceIn(0, 4) * 0.10f

    val nitroPowerBonus: Float
        get() = (nitroLv - 1).coerceIn(0, 4) * 0.04f

    /** Strength reduces crash speed loss & recovery time (1.0 -> 0.56). */
    val crashDamageMultiplier: Float
        get() = (1f - (strengthLv - 1).coerceIn(0, 4) * 0.11f).coerceIn(0.5f, 1f)

    fun effectiveHorsepower(preset: CarPreset): Int =
        (preset.horsepower * (1f + (engineLv - 1) * 0.09f)).toInt()

    fun effectiveTopSpeedKmh(preset: CarPreset): Int =
        (preset.maxSpeedMetersPerSec * speedMultiplier * 3.6f).toInt()

    fun effectiveAccelStat(preset: CarPreset): Float =
        (preset.accelStat + (engineLv - 1) * 0.045f).coerceIn(0.1f, 1f)

    fun effectiveSpeedStat(preset: CarPreset): Float =
        (preset.speedStat + (engineLv - 1) * 0.04f).coerceIn(0.1f, 1f)

    fun effectiveHandlingStat(preset: CarPreset): Float =
        (preset.handlingStat + (gripLv - 1) * 0.045f).coerceIn(0.1f, 1f)

    fun effectiveStrengthStat(preset: CarPreset): Float =
        (preset.strengthStat + (strengthLv - 1) * 0.06f).coerceIn(0.1f, 1f)

    fun classRatingBonus(): Int =
        (engineLv + gripLv + nitroLv + strengthLv - 4) * 14

    companion object {
        const val MAX_LEVEL = 5
    }
}

object GarageCatalog {
    const val STARTER_COINS = 2500

    val PAINT_SWATCHES: List<SwatchColor> = listOf(
        SwatchColor("corsa_red", "CORSA RED", floatArrayOf(0.90f, 0.10f, 0.12f), 0),
        SwatchColor("obsidian", "OBSIDIAN", floatArrayOf(0.09f, 0.10f, 0.13f), 0),
        SwatchColor("cobalt", "WILD BLUE", floatArrayOf(0.08f, 0.28f, 0.72f), 200),
        SwatchColor("emerald", "LAGOS GREEN", floatArrayOf(0.04f, 0.56f, 0.34f), 200),
        SwatchColor("cyan", "NEON CYAN", floatArrayOf(0.04f, 0.68f, 0.90f), 300),
        SwatchColor("gold", "SOLAR GOLD", floatArrayOf(0.96f, 0.72f, 0.08f), 350),
        SwatchColor("pearl", "PEARL WHITE", floatArrayOf(0.92f, 0.94f, 0.97f), 250),
        SwatchColor("violet", "MIDNIGHT", floatArrayOf(0.46f, 0.16f, 0.88f), 400),
    )

    val RIM_SWATCHES: List<SwatchColor> = listOf(
        SwatchColor("purple", "PURPLE", floatArrayOf(0.56f, 0.16f, 1.00f), 0),
        SwatchColor("chrome", "CHROME", floatArrayOf(0.86f, 0.90f, 0.95f), 0),
        SwatchColor("gold", "GOLD", floatArrayOf(1.00f, 0.78f, 0.12f), 150),
        SwatchColor("crimson", "CRIMSON", floatArrayOf(0.96f, 0.14f, 0.20f), 150),
        SwatchColor("cyan", "CYAN", floatArrayOf(0.08f, 0.88f, 1.00f), 200),
        SwatchColor("matte", "STEALTH", floatArrayOf(0.18f, 0.20f, 0.24f), 100),
    )

    fun upgradeCostForNextLevel(currentLevel: Int): Int? = when (currentLevel) {
        1 -> 250
        2 -> 450
        3 -> 750
        4 -> 1200
        else -> null
    }
}
