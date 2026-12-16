package com.example.data.model

enum class DrillType(
    val title: String,
    val subtitle: String,
    val shortCode: String,
    val defaultDurationSec: Int,
) {
    TRACKING(
        title = "Target Tracking",
        subtitle = "Smooth continuous reticle lock on strafing targets",
        shortCode = "TRK",
        defaultDurationSec = 30
    ),
    REACTION(
        title = "Reaction Flicks",
        subtitle = "Rapid target acquisition and micro-flick speed",
        shortCode = "RCT",
        defaultDurationSec = 30
    ),
    SENSITIVITY(
        title = "Sensitivity Calibration",
        subtitle = "Measure over-flick vs. under-flick bias for optimal sens",
        shortCode = "SEN",
        defaultDurationSec = 25
    ),
    RECOIL(
        title = "Recoil Control Lab",
        subtitle = "Interactive spray compensation cadence & weapon tips",
        shortCode = "RCL",
        defaultDurationSec = 25
    )
}

enum class DifficultyLevel(
    val label: String,
    val targetRadiusMultiplier: Float,
    val speedMultiplier: Float,
    val spawnIntervalMs: Long
) {
    RECRUIT("Recruit", 1.25f, 0.78f, 1350L),
    OPERATIVE("Operative", 1.0f, 1.0f, 1000L),
    VANGUARD("Vanguard", 0.78f, 1.32f, 760L)
}

enum class CrosshairStyle(val label: String) {
    DOT_RING("Ring + Dot"),
    CLASSIC_CROSS("Classic Cross"),
    T_BAR("Tactical T-Bar"),
    CHEVRON_TACTICAL("Chevron"),
    PRECISION_DOT("Precision Dot")
}

data class CrosshairConfig(
    val style: CrosshairStyle = CrosshairStyle.CLASSIC_CROSS,
    val colorArgb: Long = 0xFF00E5FFL,
    val thicknessDp: Float = 2.5f,
    val gapDp: Float = 5.0f,
    val lengthDp: Float = 11.0f,
    val centerDotEnabled: Boolean = true,
    val centerDotSizeDp: Float = 2.5f,
    val outlineEnabled: Boolean = true,
    val opacity: Float = 1.0f
)

enum class SmoothingCurve(
    val label: String,
    val description: String,
    val defaultExponent: Float
) {
    LINEAR("Linear", "Direct 1:1 input response", 1.0f),
    EASE_OUT("Ease-Out", "Quick initial move, soft settle", 0.65f),
    S_CURVE("S-Curve", "Balanced micro-aim and flicks", 1.0f),
    EXPONENTIAL("Exponential", "Slow precision ramp, fast outer", 1.6f),
    CUSTOM("Custom", "Tuned with curve exponent slider", 1.0f)
}

object AimResponseCurve {
    /**
     * Maps normalized input magnitude [0..1] through deadzone and smoothing curve.
     */
    fun evaluate(
        input: Float,
        deadzoneRadius: Float,
        curve: SmoothingCurve,
        customExponent: Float = curve.defaultExponent
    ): Float {
        val x = input.coerceIn(0f, 1f)
        val dz = deadzoneRadius.coerceIn(0f, 0.35f)
        if (x <= dz) return 0f
        val remapped = ((x - dz) / (1f - dz).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        return when (curve) {
            SmoothingCurve.LINEAR -> remapped
            SmoothingCurve.EASE_OUT -> Math.pow(remapped.toDouble(), 0.65).toFloat()
            SmoothingCurve.S_CURVE -> remapped * remapped * (3f - 2f * remapped)
            SmoothingCurve.EXPONENTIAL -> Math.pow(remapped.toDouble(), 1.6).toFloat()
            SmoothingCurve.CUSTOM -> Math.pow(
                remapped.toDouble(),
                customExponent.coerceIn(0.5f, 2.5f).toDouble()
            ).toFloat()
        }.coerceIn(0f, 1f)
    }

    /**
     * Converts normalized smoothing strength [0..0.9] into per-frame interpolation factor.
     */
    fun smoothingLerpAlpha(smoothingStrength: Float): Float {
        val s = smoothingStrength.coerceIn(0f, 0.90f)
        return (1f - s).coerceIn(0.10f, 1.0f)
    }
}

data class DrillConfig(
    val drillType: DrillType = DrillType.REACTION,
    val difficulty: DifficultyLevel = DifficultyLevel.OPERATIVE,
    val durationSeconds: Int = 30,
    val targetSizeScale: Float = 1.0f,
    val movementSpeedScale: Float = 1.0f,
    val snapAssistEnabled: Boolean = false,
    val snapAssistStrength: Float = 0.45f,
    val deadzoneRadius: Float = 0.08f,
    val smoothingCurve: SmoothingCurve = SmoothingCurve.LINEAR,
    val smoothingStrength: Float = 0.35f,
    val smoothingCurveExponent: Float = 1.0f
)

data class RecoilWeaponGuide(
    val id: String,
    val archetype: String,
    val exampleClass: String,
    val verticalPullStrength: Float,
    val horizontalDriftBias: Float,
    val burstWindowShots: Int,
    val compensationCue: String,
    val proTip: String
)

object RecoilGuidesCatalog {
    val guides = listOf(
        RecoilWeaponGuide(
            id = "tac_rifle",
            archetype = "Tactical Assault Rifle",
            exampleClass = "High-damage 5.56 / 7.62 Rifle",
            verticalPullStrength = 0.72f,
            horizontalDriftBias = 0.25f,
            burstWindowShots = 5,
            compensationCue = "Steady downward pull for first 5 rounds, then slight counter-right drift.",
            proTip = "Reset bloom with 120ms micro-pauses between 4–5 shot bursts at mid-to-long range."
        ),
        RecoilWeaponGuide(
            id = "smg_cqc",
            archetype = "High-RPM SMG",
            exampleClass = "Close-Quarters Submachine Gun",
            verticalPullStrength = 0.55f,
            horizontalDriftBias = 0.45f,
            burstWindowShots = 10,
            compensationCue = "Light downward pressure while micro-tracking lateral strafes.",
            proTip = "Prioritize chest-to-neck tracking over head-only taps when targets jiggle-peek."
        ),
        RecoilWeaponGuide(
            id = "lmg_suppress",
            archetype = "LMG / Heavy Carbine",
            exampleClass = "Sustained Fire Platform",
            verticalPullStrength = 0.88f,
            horizontalDriftBias = 0.38f,
            burstWindowShots = 8,
            compensationCue = "Firm continuous downward drag; stabilize horizontal S-curve mid-mag.",
            proTip = "Pre-aim at head height before peeking so recoil pulls only need minor vertical anchoring."
        )
    )
}
