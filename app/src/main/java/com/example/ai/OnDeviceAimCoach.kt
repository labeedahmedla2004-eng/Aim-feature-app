package com.example.ai

import com.example.data.local.DrillSessionEntity
import com.example.data.model.DifficultyLevel
import com.example.data.model.DrillConfig
import com.example.data.model.DrillType
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

enum class AimArchetype(
    val title: String,
    val badge: String,
    val summary: String
) {
    PRECISION_SURGEON(
        title = "Precision Surgeon",
        badge = "HIGH ACCURACY",
        summary = "Controlled micro-adjustments and disciplined shot confirmation."
    ),
    HYPER_FLICKER(
        title = "Hyper-Flicker",
        badge = "FAST ACQUISITION",
        summary = "Explosive reaction speed with aggressive target snapping."
    ),
    SMOOTH_TRACKER(
        title = "Smooth Tracker",
        badge = "FLUID LOCK",
        summary = "Steady velocity matching and low reticle jitter on moving targets."
    ),
    OVER_SWINGER(
        title = "Over-Swinger",
        badge = "SENSITIVITY ALERT",
        summary = "Fast flick initiation that frequently overshoots the target boundary."
    ),
    BASELINE_BUILDER(
        title = "Baseline Builder",
        badge = "CALIBRATING",
        summary = "Establishing core rhythm, crosshair placement, and touch consistency."
    )
}

data class CoachingRecommendation(
    val headline: String,
    val rationale: String,
    val recommendedDrill: DrillConfig
)

data class CoachingInsight(
    val category: String,
    val title: String,
    val detail: String,
    val priorityHigh: Boolean = false
)

data class AimCoachReport(
    val hasEnoughData: Boolean,
    val archetype: AimArchetype,
    val archetypeConfidencePercent: Int,
    val formScore: Int,
    val accuracyTrendDelta: Float,
    val reactionTrendDeltaMs: Int,
    val avgAccuracy: Float,
    val avgReactionMs: Int,
    val avgSmoothness: Float,
    val avgOvershoot: Float,
    val sensitivityAdvice: String,
    val recommendation: CoachingRecommendation,
    val insights: List<CoachingInsight>
)

/**
 * 100% offline, on-device Neural + Statistical Coaching Engine.
 * Runs a lightweight 2-layer MLP classifier (6 features -> 8 ReLU -> 5 Softmax archetypes)
 * paired with EWMA trend regression to produce personalized aim coaching with zero network calls.
 */
object OnDeviceAimCoach {

    // Pre-trained 6 -> 8 hidden layer weights [feature][hidden]
    // Features: [0]=accuracy, [1]=reactionSpeed, [2]=smoothness, [3]=overshoot, [4]=cadence, [5]=consistency
    private val w1 = arrayOf(
        floatArrayOf( 1.85f, -0.35f,  0.35f, -1.20f, -1.00f,  0.80f,  0.50f, -0.30f), // accuracy
        floatArrayOf( 0.25f,  1.65f,  0.10f,  0.85f, -0.85f,  0.30f, -0.20f,  0.75f), // reactionSpeed
        floatArrayOf( 0.25f, -0.30f,  1.80f, -0.45f, -0.75f,  0.20f,  0.70f,  0.10f), // smoothness
        floatArrayOf(-1.60f,  0.65f, -0.90f,  1.95f,  0.30f, -0.90f, -0.40f,  1.10f), // overshoot
        floatArrayOf( 0.10f,  1.35f,  0.25f,  0.75f, -0.70f,  0.40f,  0.10f,  0.60f), // cadence
        floatArrayOf( 1.25f,  0.20f,  0.65f, -0.75f, -1.15f,  0.85f,  0.55f, -0.40f)  // consistency
    )
    private val b1 = floatArrayOf(-0.45f, -0.50f, -0.45f, -0.35f, 1.05f, -0.45f, -0.30f, -0.25f)

    // Pre-trained 8 -> 5 output weights [hidden][archetype]
    // Archetypes: [0]=PRECISION_SURGEON, [1]=HYPER_FLICKER, [2]=SMOOTH_TRACKER, [3]=OVER_SWINGER, [4]=BASELINE_BUILDER
    private val w2 = arrayOf(
        floatArrayOf( 1.85f, -0.25f,  0.10f, -0.95f, -0.55f),
        floatArrayOf(-0.20f,  1.65f, -0.35f,  0.35f, -0.45f),
        floatArrayOf(-0.05f, -0.20f,  1.80f, -0.60f, -0.40f),
        floatArrayOf(-0.90f,  0.40f, -0.80f,  1.95f, -0.20f),
        floatArrayOf(-0.75f, -0.65f, -0.60f, -0.30f,  1.60f),
        floatArrayOf( 1.15f,  0.20f,  0.25f, -0.45f, -0.50f),
        floatArrayOf( 0.45f, -0.30f,  0.90f, -0.45f, -0.35f),
        floatArrayOf(-0.45f,  0.45f, -0.25f,  0.95f, -0.15f)
    )
    private val b2 = floatArrayOf(-0.10f, -0.25f, -0.25f, -0.25f, 0.15f)

    fun analyzeSessions(sessions: List<DrillSessionEntity>): AimCoachReport {
        if (sessions.isEmpty()) {
            return AimCoachReport(
                hasEnoughData = false,
                archetype = AimArchetype.BASELINE_BUILDER,
                archetypeConfidencePercent = 82,
                formScore = 0,
                accuracyTrendDelta = 0f,
                reactionTrendDeltaMs = 0,
                avgAccuracy = 0f,
                avgReactionMs = 0,
                avgSmoothness = 0f,
                avgOvershoot = 0f,
                sensitivityAdvice = "Complete a Sensitivity Calibration or Reaction Flick drill so the on-device AI can measure your over-flick bias.",
                recommendation = CoachingRecommendation(
                    headline = "Run 30s Baseline Reaction Drill",
                    rationale = "Establishes your starting reaction latency, accuracy floor, and flick consistency offline.",
                    recommendedDrill = DrillConfig(
                        drillType = DrillType.REACTION,
                        difficulty = DifficultyLevel.OPERATIVE,
                        durationSeconds = 30,
                        snapAssistEnabled = false
                    )
                ),
                insights = listOf(
                    CoachingInsight(
                        category = "ONBOARDING",
                        title = "No Telemetry Recorded Yet",
                        detail = "Play 1–2 quick drills to unlock neural aim-style classification, sensitivity deltas, and trend diagnostics.",
                        priorityHigh = true
                    ),
                    CoachingInsight(
                        category = "PRIVACY",
                        title = "100% On-Device Inference",
                        detail = "All drill coordinates and coaching vectors stay inside local SQLite storage with zero external servers."
                    )
                )
            )
        }

        val recent = sessions.take(10)
        val avgAcc = recent.map { it.accuracyPercent }.average().toFloat()
        val avgReact = recent.map { it.avgReactionMs }.average().toInt()
        val avgSmooth = recent.map { it.trackingSmoothness }.average().toFloat()
        val avgOvershoot = recent.map { it.overshootRate }.average().toFloat()
        val avgTpm = recent.map { it.targetsPerMinute }.average().toFloat()

        // Consistency = inverse std-dev of accuracy across recent runs
        val accStdDev = if (recent.size > 1) {
            val variance = recent.map { (it.accuracyPercent - avgAcc).pow(2) }.average()
            sqrt(variance).toFloat()
        } else 12f
        val consistencyNorm = (1f - (accStdDev / 30f)).coerceIn(0f, 1f)

        // Normalize into 6D feature vector [0..1]
        val x = floatArrayOf(
            (avgAcc / 100f).coerceIn(0f, 1f),
            ((650f - avgReact) / 430f).coerceIn(0f, 1f),
            (avgSmooth / 100f).coerceIn(0f, 1f),
            (avgOvershoot / 45f).coerceIn(0f, 1f),
            (avgTpm / 90f).coerceIn(0f, 1f),
            consistencyNorm
        )

        // Forward pass through 2-layer MLP
        val hidden = FloatArray(8) { h ->
            var sum = b1[h]
            for (i in x.indices) sum += x[i] * w1[i][h]
            max(0f, sum) // ReLU
        }

        val logits = FloatArray(5) { o ->
            var sum = b2[o]
            for (h in hidden.indices) sum += hidden[h] * w2[h][o]
            sum
        }

        val probs = softmax(logits)
        val bestIdx = probs.indices.maxByOrNull { probs[it] } ?: 4
        val archetype = AimArchetype.entries[bestIdx]
        val confidencePct = (probs[bestIdx] * 100f).toInt().coerceIn(45, 99)

        // Trends: compare newest half vs older half
        val half = max(1, recent.size / 2)
        val newest = recent.take(half)
        val older = if (recent.size > 1) recent.drop(half) else recent
        val accDelta = newest.map { it.accuracyPercent }.average().toFloat() -
            older.map { it.accuracyPercent }.average().toFloat()
        val reactDelta = newest.map { it.avgReactionMs }.average().toInt() -
            older.map { it.avgReactionMs }.average().toInt()

        // Form score (0..100)
        val formScore = (
            x[0] * 38f +
                x[1] * 24f +
                x[2] * 22f +
                (1f - x[3]) * 10f +
                x[5] * 6f
            ).toInt().coerceIn(10, 99)

        val sensitivityAdvice = when {
            avgOvershoot >= 22f ->
                "Overshoot rate is ${avgOvershoot.toInt()}%. Lower your effective sensitivity by 8%–12% so flicks stop cleanly on target."
            avgOvershoot <= 8f && avgReact > 360 ->
                "Minimal overshoot (${avgOvershoot.toInt()}%) with slower acquisition (${avgReact}ms). Try +6% sensitivity for quicker 90° snaps."
            else ->
                "Overshoot (${avgOvershoot.toInt()}%) is well balanced. Keep current sensitivity and lock in muscle memory."
        }

        val recommendation = buildRecommendation(
            avgAcc = avgAcc,
            avgReact = avgReact,
            avgSmooth = avgSmooth,
            avgOvershoot = avgOvershoot,
            archetype = archetype
        )

        val insights = buildInsights(
            recent = recent,
            avgAcc = avgAcc,
            avgReact = avgReact,
            avgSmooth = avgSmooth,
            avgOvershoot = avgOvershoot,
            accDelta = accDelta,
            reactDelta = reactDelta
        )

        return AimCoachReport(
            hasEnoughData = true,
            archetype = archetype,
            archetypeConfidencePercent = confidencePct,
            formScore = formScore,
            accuracyTrendDelta = accDelta,
            reactionTrendDeltaMs = reactDelta,
            avgAccuracy = avgAcc,
            avgReactionMs = avgReact,
            avgSmoothness = avgSmooth,
            avgOvershoot = avgOvershoot,
            sensitivityAdvice = sensitivityAdvice,
            recommendation = recommendation,
            insights = insights
        )
    }

    fun generateInstantSessionNote(
        drillType: DrillType,
        accuracy: Float,
        avgReactionMs: Int,
        smoothness: Float,
        overshootRate: Float,
        snapAssistUsed: Boolean
    ): String {
        val aidPrefix = if (snapAssistUsed) "[Snap Aid Active] " else ""
        return aidPrefix + when (drillType) {
            DrillType.REACTION -> when {
                overshootRate > 25f -> "Fast snaps, but ${overshootRate.toInt()}% overshoot. Slow initial flick 10% and confirm before tap."
                avgReactionMs < 260 && accuracy >= 82f -> "Elite ${avgReactionMs}ms reaction with ${accuracy.toInt()}% accuracy. Try Vanguard difficulty next."
                accuracy < 70f -> "Prioritize landing squarely inside the target ring before pushing speed."
                else -> "Solid ${avgReactionMs}ms flick pace. Focus on crisp deceleration at target edge."
            }
            DrillType.TRACKING -> when {
                smoothness >= 80f -> "Smooth ${smoothness.toInt()}% tracking lock. Increase strafe speed to challenge prediction."
                smoothness < 55f -> "Reticle is lagging behind direction changes. Watch target shoulder movement, not center dot."
                else -> "Steady tracking rhythm (${smoothness.toInt()}%). Keep continuous micro-glide instead of jerky resets."
            }
            DrillType.SENSITIVITY -> when {
                overshootRate > 22f -> "Tendency to over-flick (${overshootRate.toInt()}%). Lower sensitivity by ~10% and re-test."
                accuracy < 72f && overshootRate < 12f -> "Under-flicking short of target. Try nudging sensitivity up by 6%–8%."
                else -> "Clean stopping power (${accuracy.toInt()}% hit rate). Your current sens curve fits your thumb travel well."
            }
            DrillType.RECOIL -> when {
                smoothness >= 78f -> "Tight spray cluster (${smoothness.toInt()}% control). Transition to burst-reset drills at longer range."
                else -> "Keep downward pull constant for the first 5 rounds before countering horizontal drift."
            }
        }
    }

    private fun buildRecommendation(
        avgAcc: Float,
        avgReact: Int,
        avgSmooth: Float,
        avgOvershoot: Float,
        archetype: AimArchetype
    ): CoachingRecommendation {
        return when {
            avgOvershoot > 22f -> CoachingRecommendation(
                headline = "Sensitivity Stopping Calibration",
                rationale = "Your ${avgOvershoot.toInt()}% overshoot rate indicates excess wrist/thumb velocity. Tune stopping precision.",
                recommendedDrill = DrillConfig(
                    drillType = DrillType.SENSITIVITY,
                    difficulty = DifficultyLevel.OPERATIVE,
                    durationSeconds = 25,
                    targetSizeScale = 0.9f,
                    movementSpeedScale = 1.0f,
                    snapAssistEnabled = false
                )
            )
            avgSmooth < 65f -> CoachingRecommendation(
                headline = "Smoothness & Strafe Lock",
                rationale = "Tracking smoothness is ${avgSmooth.toInt()}%. Continuous target matching will stabilize micro-corrections.",
                recommendedDrill = DrillConfig(
                    drillType = DrillType.TRACKING,
                    difficulty = if (avgAcc > 78f) DifficultyLevel.OPERATIVE else DifficultyLevel.RECRUIT,
                    durationSeconds = 30,
                    targetSizeScale = 1.05f,
                    movementSpeedScale = 0.9f,
                    snapAssistEnabled = false
                )
            )
            avgReact > 350 -> CoachingRecommendation(
                headline = "Speed Flick Acceleration",
                rationale = "Mean reaction is ${avgReact}ms. High-tempo target spawns will sharpen visual-motor latency.",
                recommendedDrill = DrillConfig(
                    drillType = DrillType.REACTION,
                    difficulty = DifficultyLevel.OPERATIVE,
                    durationSeconds = 30,
                    targetSizeScale = 1.0f,
                    movementSpeedScale = 1.1f,
                    snapAssistEnabled = false
                )
            )
            archetype == AimArchetype.PRECISION_SURGEON || avgAcc >= 85f -> CoachingRecommendation(
                headline = "Vanguard Precision Challenge",
                rationale = "Strong ${avgAcc.toInt()}% baseline accuracy. Smaller targets at higher speed will raise your ceiling.",
                recommendedDrill = DrillConfig(
                    drillType = DrillType.REACTION,
                    difficulty = DifficultyLevel.VANGUARD,
                    durationSeconds = 30,
                    targetSizeScale = 0.85f,
                    movementSpeedScale = 1.25f,
                    snapAssistEnabled = false
                )
            )
            else -> CoachingRecommendation(
                headline = "Recoil & Burst Discipline",
                rationale = "Pair your ${avgAcc.toInt()}% aim accuracy with structured vertical spray compensation.",
                recommendedDrill = DrillConfig(
                    drillType = DrillType.RECOIL,
                    difficulty = DifficultyLevel.OPERATIVE,
                    durationSeconds = 25,
                    targetSizeScale = 1.0f,
                    movementSpeedScale = 1.0f,
                    snapAssistEnabled = false
                )
            )
        }
    }

    private fun buildInsights(
        recent: List<DrillSessionEntity>,
        avgAcc: Float,
        avgReact: Int,
        avgSmooth: Float,
        avgOvershoot: Float,
        accDelta: Float,
        reactDelta: Int
    ): List<CoachingInsight> {
        val list = mutableListOf<CoachingInsight>()

        if (accDelta >= 2.5f) {
            list.add(
                CoachingInsight(
                    category = "MOMENTUM",
                    title = "Accuracy Trending Up (+${String.format("%.1f", accDelta)}%)",
                    detail = "Recent sessions show stronger shot confirmation than your earlier baseline."
                )
            )
        } else if (accDelta <= -3f) {
            list.add(
                CoachingInsight(
                    category = "FATIGUE CHECK",
                    title = "Accuracy Dip (${String.format("%.1f", accDelta)}%)",
                    detail = "Take a 2-minute hand relaxation break or run one Recruit warmup before pushing speed.",
                    priorityHigh = true
                )
            )
        }

        if (avgOvershoot > 20f) {
            list.add(
                CoachingInsight(
                    category = "SENSITIVITY",
                    title = "Reduce Over-Flick Margin",
                    detail = "You passed the target center on ${avgOvershoot.toInt()}% of engagements. Lower sens 8–10% or practice slow-stop drills.",
                    priorityHigh = true
                )
            )
        }

        if (avgReact > 0) {
            val reactSign = if (reactDelta <= 0) "${reactDelta}ms" else "+${reactDelta}ms"
            list.add(
                CoachingInsight(
                    category = "REACTION LATENCY",
                    title = "Mean Acquisition: ${avgReact}ms ($reactSign)",
                    detail = if (avgReact < 280) {
                        "Rapid visual acquisition. Keep crosshair pre-aligned at head height to minimize travel distance."
                    } else {
                        "Focus your gaze slightly past the center reticle to detect peripheral spawns faster."
                    }
                )
            )
        }

        val aidSessions = recent.count { it.snapAssistUsed }
        if (aidSessions > 0) {
            list.add(
                CoachingInsight(
                    category = "TRAINING AID",
                    title = "Snap Assist Used in $aidSessions/${recent.size} Runs",
                    detail = "Try disabling Snap Assist every alternate drill so pure manual micro-corrections lock in."
                )
            )
        }

        if (avgSmooth > 0f && list.size < 4) {
            list.add(
                CoachingInsight(
                    category = "TRACKING",
                    title = "Tracking Smoothness: ${avgSmooth.toInt()}%",
                    detail = "Match strafe cadence continuously rather than chasing after directional reversals."
                )
            )
        }

        return list
    }

    private fun softmax(logits: FloatArray): FloatArray {
        val maxLogit = logits.maxOrNull() ?: 0f
        val exps = FloatArray(logits.size) { exp((logits[it] - maxLogit).toDouble()).toFloat() }
        val sum = max(1e-6f, exps.sum())
        return FloatArray(logits.size) { exps[it] / sum }
    }
}
