package com.example.ui.drills

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.OnDeviceAimCoach
import com.example.data.local.CalibrationProfileEntity
import com.example.data.local.DrillSessionEntity
import com.example.data.model.AimResponseCurve
import com.example.data.model.CrosshairConfig
import com.example.data.model.DrillConfig
import com.example.data.model.DrillType
import com.example.data.model.RecoilGuidesCatalog
import com.example.telemetry.FpsMeter
import com.example.telemetry.LiveFrameTelemetry
import com.example.telemetry.WindowFrameMetricsMeter
import com.example.ui.components.TacticalCard
import com.example.ui.components.TelemetryStatTile
import com.example.ui.components.TrainingAidBadge
import com.example.ui.components.drawTacticalCrosshair
import com.example.ui.theme.CrimsonMiss
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceElevated
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private data class HitFeedbackPulse(
    val position: Offset,
    val isHit: Boolean,
    val createdAtMs: Long,
    val label: String = ""
)

@Composable
fun DrillArenaScreen(
    config: DrillConfig,
    crosshairConfig: CrosshairConfig,
    hapticsEnabled: Boolean,
    selectedWeaponIndex: Int,
    onSessionCompleted: (DrillSessionEntity) -> Unit,
    onSaveCalibrationDelta: (CalibrationProfileEntity) -> Unit,
    onExit: () -> Unit
) {
    BackHandler { onExit() }

    val view = LocalView.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val activeWeapon = RecoilGuidesCatalog.guides[selectedWeaponIndex.coerceIn(0, RecoilGuidesCatalog.guides.lastIndex)]

    var isRunning by remember { mutableStateOf(true) }
    var isFinished by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val totalDurationMs = config.durationSeconds * 1000L
    var frameTelemetry by remember { mutableStateOf(LiveFrameTelemetry()) }

    DisposableEffect(isRunning, context) {
        if (!isRunning) {
            onDispose { }
        } else {
            val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>()
                .firstOrNull()
            val window = activity?.window
            if (window != null) {
                val metricsMeter = WindowFrameMetricsMeter(window) { sample ->
                    frameTelemetry = sample
                }
                metricsMeter.start()
                onDispose { metricsMeter.stop() }
            } else {
                val fallbackMeter = FpsMeter(context = context, windowMillis = 500L) { sample ->
                    frameTelemetry = sample
                }
                fallbackMeter.start()
                onDispose { fallbackMeter.stop() }
            }
        }
    }

    // Core telemetry counters
    var hits by remember { mutableIntStateOf(0) }
    var misses by remember { mutableIntStateOf(0) }
    var overshootCount by remember { mutableIntStateOf(0) }
    var underflickCount by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var bestReactionMs by remember { mutableIntStateOf(Int.MAX_VALUE) }
    val reactionSamples = remember { mutableStateListOf<Int>() }
    val trackingLockSamples = remember { mutableStateListOf<Float>() }
    val feedbackPulses = remember { mutableStateListOf<HitFeedbackPulse>() }

    // Arena coordinates (updated on BoxWithConstraints)
    var arenaWidthPx by remember { mutableFloatStateOf(0f) }
    var arenaHeightPx by remember { mutableFloatStateOf(0f) }

    // Dynamic target & reticle state
    val baseRadiusPx = with(density) { (30.dp * config.difficulty.targetRadiusMultiplier * config.targetSizeScale).toPx() }
    var targetPos by remember { mutableStateOf(Offset.Zero) }
    var targetVel by remember { mutableStateOf(Offset(260f, 180f)) }
    var targetSpawnMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var reticlePos by remember { mutableStateOf(Offset.Zero) }
    var isTouching by remember { mutableStateOf(false) }
    var snapLockedNow by remember { mutableStateOf(false) }

    // Recoil simulation state
    var recoilOffset by remember { mutableStateOf(Offset.Zero) }
    var sprayShotCount by remember { mutableIntStateOf(0) }

    // Resulting entity after completion
    var completedSession by remember { mutableStateOf<DrillSessionEntity?>(null) }
    var calibrationSaved by remember { mutableStateOf(false) }

    fun spawnNewTarget(width: Float, height: Float, centerBias: Boolean = false) {
        if (width <= baseRadiusPx * 3f || height <= baseRadiusPx * 3f) return
        val pad = baseRadiusPx + 36f
        val newX = if (centerBias && Random.nextBoolean()) {
            // Alternating lateral flicks for sensitivity calibration
            if (hits % 2 == 0) width * 0.22f else width * 0.78f
        } else {
            Random.nextFloat() * (width - 2f * pad) + pad
        }
        val newY = if (centerBias) {
            height * (0.35f + Random.nextFloat() * 0.30f)
        } else {
            Random.nextFloat() * (height - 2f * pad) + pad
        }
        targetPos = Offset(newX, newY)
        targetSpawnMs = System.currentTimeMillis()
    }

    fun finalizeSession() {
        isRunning = false
        isFinished = true
        val totalAttempts = max(1, hits + misses)
        val accuracy = when (config.drillType) {
            DrillType.TRACKING, DrillType.RECOIL -> {
                if (trackingLockSamples.isEmpty()) 0f
                else (trackingLockSamples.average().toFloat() * 100f).coerceIn(0f, 100f)
            }
            else -> ((hits.toFloat() / totalAttempts.toFloat()) * 100f).coerceIn(0f, 100f)
        }
        val avgReaction = if (reactionSamples.isNotEmpty()) {
            reactionSamples.average().toInt()
        } else 0
        val bestReaction = if (bestReactionMs == Int.MAX_VALUE) 0 else bestReactionMs
        val smoothness = if (trackingLockSamples.isNotEmpty()) {
            (trackingLockSamples.average().toFloat() * 100f).coerceIn(0f, 100f)
        } else {
            (accuracy * 0.85f).coerceIn(0f, 100f)
        }
        val overshootRate = if (hits + misses > 0) {
            ((overshootCount.toFloat() / max(1, hits + misses).toFloat()) * 100f).coerceIn(0f, 100f)
        } else 0f
        val tpm = (hits.toFloat() / max(1f, config.durationSeconds / 60f))
        val note = OnDeviceAimCoach.generateInstantSessionNote(
            drillType = config.drillType,
            accuracy = accuracy,
            avgReactionMs = avgReaction,
            smoothness = smoothness,
            overshootRate = overshootRate,
            snapAssistUsed = config.snapAssistEnabled
        )
        val entity = DrillSessionEntity(
            drillType = config.drillType.name,
            difficulty = config.difficulty.name,
            durationSeconds = config.durationSeconds,
            hits = hits,
            misses = misses,
            accuracyPercent = accuracy,
            avgReactionMs = avgReaction,
            bestReactionMs = bestReaction,
            targetsPerMinute = tpm,
            trackingSmoothness = smoothness,
            overshootRate = overshootRate,
            snapAssistUsed = config.snapAssistEnabled,
            score = score,
            aiCoachingNote = note
        )
        completedSession = entity
        onSessionCompleted(entity)
    }

    // Main 60Hz simulation loop
    LaunchedEffect(isRunning, arenaWidthPx, arenaHeightPx) {
        if (!isRunning || arenaWidthPx <= 0f || arenaHeightPx <= 0f) return@LaunchedEffect

        if (targetPos == Offset.Zero) {
            reticlePos = Offset(arenaWidthPx / 2f, arenaHeightPx / 2f)
            if (config.drillType == DrillType.RECOIL) {
                targetPos = Offset(arenaWidthPx / 2f, arenaHeightPx * 0.44f)
            } else {
                spawnNewTarget(arenaWidthPx, arenaHeightPx, config.drillType == DrillType.SENSITIVITY)
            }
            val speed = 280f * config.difficulty.speedMultiplier * config.movementSpeedScale
            targetVel = Offset(speed, speed * 0.72f)
        }

        var lastFrameMs = System.currentTimeMillis()
        while (isRunning) {
            delay(16L)
            val now = System.currentTimeMillis()
            val dt = ((now - lastFrameMs).coerceIn(1L, 50L)) / 1000f
            lastFrameMs = now
            elapsedMs += (dt * 1000f).toLong()

            // Prune expired visual pulses
            feedbackPulses.removeAll { now - it.createdAtMs > 420L }

            when (config.drillType) {
                DrillType.TRACKING -> {
                    val pad = baseRadiusPx + 28f
                    var nx = targetPos.x + targetVel.x * dt
                    var ny = targetPos.y + targetVel.y * dt
                    var vx = targetVel.x
                    var vy = targetVel.y

                    if (nx < pad) {
                        nx = pad; vx = kotlin.math.abs(vx)
                    } else if (nx > arenaWidthPx - pad) {
                        nx = arenaWidthPx - pad; vx = -kotlin.math.abs(vx)
                    }
                    if (ny < pad) {
                        ny = pad; vy = kotlin.math.abs(vy)
                    } else if (ny > arenaHeightPx - pad) {
                        ny = arenaHeightPx - pad; vy = -kotlin.math.abs(vy)
                    }
                    // Occasional micro-strafe reversal
                    if (Random.nextFloat() < 0.014f * config.difficulty.speedMultiplier) {
                        vx = -vx
                    }
                    targetPos = Offset(nx, ny)
                    targetVel = Offset(vx, vy)

                    if (isTouching) {
                        val dist = hypot(reticlePos.x - targetPos.x, reticlePos.y - targetPos.y)
                        val magneticRadius = baseRadiusPx * (1f + config.snapAssistStrength * 1.45f)
                        if (config.snapAssistEnabled && dist <= magneticRadius && dist > 1f) {
                            snapLockedNow = true
                            val pull = (0.14f + config.snapAssistStrength * 0.35f).coerceIn(0.1f, 0.55f)
                            reticlePos = Offset(
                                reticlePos.x + (targetPos.x - reticlePos.x) * pull,
                                reticlePos.y + (targetPos.y - reticlePos.y) * pull
                            )
                        } else {
                            snapLockedNow = false
                        }

                        val effectiveDist = hypot(reticlePos.x - targetPos.x, reticlePos.y - targetPos.y)
                        val lockQuality = (1f - (effectiveDist / (baseRadiusPx * 2.2f))).coerceIn(0f, 1f)
                        trackingLockSamples.add(lockQuality)
                        if (effectiveDist <= baseRadiusPx * 1.05f) {
                            hits++
                            score += 12
                        } else {
                            misses++
                            if (effectiveDist > baseRadiusPx * 1.7f) overshootCount++
                        }
                    } else {
                        snapLockedNow = false
                    }
                }

                DrillType.RECOIL -> {
                    val bullseye = Offset(arenaWidthPx / 2f, arenaHeightPx * 0.44f)
                    targetPos = bullseye
                    if (isTouching) {
                        sprayShotCount++
                        // Simulated upward + horizontal weapon recoil kick
                        val vKick = activeWeapon.verticalPullStrength * 190f * config.movementSpeedScale * dt
                        val hWave = sin(sprayShotCount * 0.25) * activeWeapon.horizontalDriftBias * 125f * dt
                        recoilOffset = Offset(
                            (recoilOffset.x + hWave.toFloat()).coerceIn(-160f, 160f),
                            (recoilOffset.y - vKick).coerceIn(-260f, 180f)
                        )
                        val effectiveAim = reticlePos + recoilOffset
                        val dist = hypot(effectiveAim.x - bullseye.x, effectiveAim.y - bullseye.y)
                        val lockQuality = (1f - (dist / (baseRadiusPx * 2.5f))).coerceIn(0f, 1f)
                        trackingLockSamples.add(lockQuality)
                        if (dist <= baseRadiusPx * 1.25f) {
                            hits++
                            score += 15
                        } else {
                            misses++
                        }
                    } else {
                        // Recoil slowly resets when burst stops
                        recoilOffset = Offset(recoilOffset.x * 0.88f, recoilOffset.y * 0.88f)
                        sprayShotCount = 0
                    }
                }

                DrillType.REACTION, DrillType.SENSITIVITY -> {
                    // Timeout stale targets on Vanguard/Operative reaction drills
                    if (config.drillType == DrillType.REACTION &&
                        now - targetSpawnMs > config.difficulty.spawnIntervalMs * 2L
                    ) {
                        misses++
                        feedbackPulses.add(HitFeedbackPulse(targetPos, isHit = false, createdAtMs = now, label = "MISS"))
                        spawnNewTarget(arenaWidthPx, arenaHeightPx, false)
                    }
                }
            }

            if (elapsedMs >= totalDurationMs) {
                finalizeSession()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        if (!isFinished) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Live Telemetry Bar
                Surface(
                    color = TacticalSurface,
                    border = BorderStroke(1.dp, TacticalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onExit,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("drill_exit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Exit drill",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column {
                                    Text(
                                        text = config.drillType.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${config.difficulty.label} • ${max(0, ((totalDurationMs - elapsedMs) / 1000L).toInt())}s left",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ElectricCyan
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(horizontalAlignment = Alignment.End) {
                                    val subText = if (frameTelemetry.measuredFps > 0) {
                                        String.format("%.1fms", frameTelemetry.avgFrameTimeMs)
                                    } else {
                                        "FPS"
                                    }
                                    Text(
                                        text = if (frameTelemetry.droppedFrames > 0) "$subText • ${frameTelemetry.droppedFrames}d" else subText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val fpsColor = when {
                                        frameTelemetry.measuredFps == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                                        frameTelemetry.droppedFrames >= 3 || frameTelemetry.measuredFps < 38 -> CrimsonMiss
                                        frameTelemetry.droppedFrames > 0 || frameTelemetry.measuredFps < (frameTelemetry.displayRefreshHz * 0.85f) -> TacticalAmber
                                        else -> EmeraldHit
                                    }
                                    Text(
                                        text = if (frameTelemetry.measuredFps > 0) "${frameTelemetry.measuredFps} FPS" else "-- FPS",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = fpsColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("SCORE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("$score", style = MaterialTheme.typography.titleMedium, color = EmeraldHit, fontWeight = FontWeight.Bold)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val liveAcc = if (config.drillType == DrillType.TRACKING || config.drillType == DrillType.RECOIL) {
                                        if (trackingLockSamples.isEmpty()) 100 else (trackingLockSamples.average() * 100).toInt()
                                    } else {
                                        val tot = hits + misses
                                        if (tot == 0) 100 else (hits * 100 / tot)
                                    }
                                    Text("ACC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("$liveAcc%", style = MaterialTheme.typography.titleMedium, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (config.snapAssistEnabled) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TrainingAidBadge(label = "TRAINING AID: IN-APP SNAP ASSIST (${(config.snapAssistStrength * 100).toInt()}%)")
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        val drillHint = when (config.drillType) {
                            DrillType.RECOIL -> "${activeWeapon.archetype}: Hold & drag down against upward recoil kick."
                            DrillType.SENSITIVITY -> "Flick from the center ring onto each target to measure over-flick bias."
                            DrillType.TRACKING -> "Touch and drag to keep your crosshair locked on the moving target."
                            DrillType.REACTION -> "Tap each target as quickly as possible when it appears."
                        }
                        Text(
                            text = drillHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (config.drillType == DrillType.RECOIL) TacticalAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (elapsedMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = ElectricCyan,
                            trackColor = TacticalSurfaceElevated
                        )
                    }
                }

                // Interactive 60fps Practice Canvas
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(10.dp)
                        .border(1.dp, TacticalBorder, RoundedCornerShape(16.dp))
                        .background(Color(0xFF070A0F), RoundedCornerShape(16.dp))
                ) {
                    arenaWidthPx = with(density) { maxWidth.toPx() }
                    arenaHeightPx = with(density) { maxHeight.toPx() }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("drill_arena_canvas")
                            .pointerInput(
                                config.drillType,
                                config.snapAssistEnabled,
                                config.snapAssistStrength,
                                config.deadzoneRadius,
                                config.smoothingCurve,
                                config.smoothingStrength,
                                config.smoothingCurveExponent,
                                baseRadiusPx
                            ) {
                                if (config.drillType == DrillType.REACTION || config.drillType == DrillType.SENSITIVITY) {
                                    detectTapGestures(
                                        onTap = { tapOffset ->
                                            val now = System.currentTimeMillis()
                                            val dist = hypot(tapOffset.x - targetPos.x, tapOffset.y - targetPos.y)
                                            val snapRadius = if (config.snapAssistEnabled) {
                                                baseRadiusPx * (1f + config.snapAssistStrength * 1.4f)
                                            } else {
                                                baseRadiusPx * 1.05f
                                            }
                                            val didSnap = config.snapAssistEnabled && dist > baseRadiusPx && dist <= snapRadius
                                            reticlePos = if (didSnap) targetPos else tapOffset
                                            snapLockedNow = didSnap

                                            if (dist <= snapRadius) {
                                                val reaction = (now - targetSpawnMs).toInt().coerceIn(80, 3000)
                                                reactionSamples.add(reaction)
                                                bestReactionMs = min(bestReactionMs, reaction)
                                                hits++
                                                score += max(50, 220 - reaction / 4)
                                                if (hapticsEnabled) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                }
                                                feedbackPulses.add(
                                                    HitFeedbackPulse(
                                                        position = targetPos,
                                                        isHit = true,
                                                        createdAtMs = now,
                                                        label = if (didSnap) "${reaction}ms (AID)" else "${reaction}ms"
                                                    )
                                                )
                                                spawnNewTarget(
                                                    arenaWidthPx,
                                                    arenaHeightPx,
                                                    config.drillType == DrillType.SENSITIVITY
                                                )
                                            } else {
                                                misses++
                                                // Measure radial overshoot vs under-flick relative to arena center
                                                val centerRef = Offset(arenaWidthPx / 2f, arenaHeightPx / 2f)
                                                val targetDistFromCenter = hypot(targetPos.x - centerRef.x, targetPos.y - centerRef.y)
                                                val tapDistFromCenter = hypot(tapOffset.x - centerRef.x, tapOffset.y - centerRef.y)
                                                if (tapDistFromCenter > targetDistFromCenter) {
                                                    overshootCount++
                                                } else {
                                                    underflickCount++
                                                }
                                                feedbackPulses.add(
                                                    HitFeedbackPulse(
                                                        position = tapOffset,
                                                        isHit = false,
                                                        createdAtMs = now,
                                                        label = if (tapDistFromCenter > targetDistFromCenter) "OVER" else "SHORT"
                                                    )
                                                )
                                            }
                                        }
                                    )
                                } else {
                                    detectDragGestures(
                                        onDragStart = { startOffset ->
                                            isTouching = true
                                            reticlePos = startOffset
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val rawMag = hypot(dragAmount.x, dragAmount.y)
                                            val normMag = (rawMag / 48f).coerceIn(0f, 1f)
                                            val curvedNorm = AimResponseCurve.evaluate(
                                                input = normMag,
                                                deadzoneRadius = config.deadzoneRadius,
                                                curve = config.smoothingCurve,
                                                customExponent = config.smoothingCurveExponent
                                            )
                                            if (curvedNorm <= 0f) {
                                                // Inside deadzone threshold; ignore micro-drift
                                                return@detectDragGestures
                                            }
                                            val scale = if (normMag > 0f) (curvedNorm / normMag) else 1f
                                            val alpha = AimResponseCurve.smoothingLerpAlpha(config.smoothingStrength)
                                            val targetX = (reticlePos.x + dragAmount.x * scale).coerceIn(0f, arenaWidthPx)
                                            val targetY = (reticlePos.y + dragAmount.y * scale).coerceIn(0f, arenaHeightPx)
                                            reticlePos = Offset(
                                                reticlePos.x + (targetX - reticlePos.x) * alpha,
                                                reticlePos.y + (targetY - reticlePos.y) * alpha
                                            )
                                        },
                                        onDragEnd = {
                                            isTouching = false
                                            snapLockedNow = false
                                        },
                                        onDragCancel = {
                                            isTouching = false
                                            snapLockedNow = false
                                        }
                                    )
                                }
                            }
                    ) {
                        // Subtle tactical grid lines
                        val gridStep = 72f
                        var gx = gridStep
                        while (gx < size.width) {
                            drawLine(Color(0xFF131B27), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                            gx += gridStep
                        }
                        var gy = gridStep
                        while (gy < size.height) {
                            drawLine(Color(0xFF131B27), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                            gy += gridStep
                        }

                        // Center anchor crosshair guide for sensitivity calibration
                        if (config.drillType == DrillType.SENSITIVITY) {
                            drawCircle(
                                color = ElectricCyan.copy(alpha = 0.25f),
                                radius = 16f,
                                center = center,
                                style = Stroke(width = 2f)
                            )
                        }

                        // Snap assist magnetic ring visualization when enabled
                        if (config.snapAssistEnabled && config.drillType != DrillType.RECOIL) {
                            val magneticRadius = baseRadiusPx * (1f + config.snapAssistStrength * 1.4f)
                            drawCircle(
                                color = TacticalAmber.copy(alpha = 0.22f),
                                radius = magneticRadius,
                                center = targetPos,
                                style = Stroke(
                                    width = 2f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                )
                            )
                        }

                        // Target drawing
                        val targetFill = when (config.drillType) {
                            DrillType.TRACKING -> if (snapLockedNow) TacticalAmber else ElectricCyan
                            DrillType.RECOIL -> EmeraldHit
                            else -> CrimsonMiss
                        }
                        drawCircle(
                            color = targetFill.copy(alpha = 0.20f),
                            radius = baseRadiusPx * 1.25f,
                            center = targetPos
                        )
                        drawCircle(
                            color = targetFill,
                            radius = baseRadiusPx,
                            center = targetPos,
                            style = Stroke(width = 3.5f)
                        )
                        drawCircle(
                            color = targetFill,
                            radius = baseRadiusPx * 0.34f,
                            center = targetPos
                        )

                        // Active recoil drift aim indicator
                        val displayReticle = if (config.drillType == DrillType.RECOIL) {
                            reticlePos + recoilOffset
                        } else reticlePos

                        if (config.drillType == DrillType.RECOIL && isTouching) {
                            drawLine(
                                color = TacticalAmber.copy(alpha = 0.6f),
                                start = reticlePos,
                                end = displayReticle,
                                strokeWidth = 2.5f
                            )
                        }

                        val recoilBloomDp = if (config.drillType == DrillType.RECOIL && isTouching) {
                            (sprayShotCount * 0.45f).coerceAtMost(8f)
                        } else 0f

                        drawTacticalCrosshair(
                            center = displayReticle,
                            config = crosshairConfig,
                            dynamicBloomDp = recoilBloomDp,
                            snapLocked = snapLockedNow
                        )

                        // Hit/Miss ripple pulses
                        feedbackPulses.forEach { pulse ->
                            val pulseColor = if (pulse.isHit) EmeraldHit else CrimsonMiss
                            drawCircle(
                                color = pulseColor.copy(alpha = 0.6f),
                                radius = baseRadiusPx * 0.9f,
                                center = pulse.position,
                                style = Stroke(width = 3f)
                            )
                        }
                    }
                }
            }
        } else {
            // Post-Session AI Debrief Screen
            val session = completedSession
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SESSION COMPLETE",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldHit
                        )
                        Text(
                            text = config.drillType.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldHit,
                        modifier = Modifier.size(36.dp)
                    )
                }

                if (session != null) {
                    if (session.snapAssistUsed) {
                        TrainingAidBadge(label = "COMPLETED WITH SNAP ASSIST TRAINING AID")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryStatTile(
                            label = "ACCURACY",
                            value = "${session.accuracyPercent.toInt()}%",
                            accent = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatTile(
                            label = "SCORE",
                            value = "${session.score}",
                            accent = EmeraldHit,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryStatTile(
                            label = if (session.avgReactionMs > 0) "AVG REACTION" else "SMOOTHNESS",
                            value = if (session.avgReactionMs > 0) "${session.avgReactionMs}ms" else "${session.trackingSmoothness.toInt()}%",
                            accent = TacticalAmber,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatTile(
                            label = "OVERSHOOT",
                            value = "${session.overshootRate.toInt()}%",
                            accent = if (session.overshootRate > 20f) CrimsonMiss else EmeraldHit,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    TacticalCard(borderColor = ElectricCyan.copy(alpha = 0.5f)) {
                        Text(
                            text = "ON-DEVICE AI DEBRIEF",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = session.aiCoachingNote,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    if (config.drillType == DrillType.SENSITIVITY) {
                        val bias = overshootCount - underflickCount
                        val recommendedDelta = when {
                            bias >= 2 -> -8f
                            bias <= -2 -> 7f
                            else -> 0f
                        }
                        TacticalCard(borderColor = TacticalAmber.copy(alpha = 0.5f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Tune, contentDescription = null, tint = TacticalAmber)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Sensitivity Calibration Verdict",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = when {
                                    recommendedDelta < 0f -> "Over-flick bias detected ($overshootCount overshoots vs $underflickCount short). Recommended adjustment: ${recommendedDelta.toInt()}% sensitivity."
                                    recommendedDelta > 0f -> "Under-flick bias detected ($underflickCount short vs $overshootCount overshoots). Recommended adjustment: +${recommendedDelta.toInt()}% sensitivity."
                                    else -> "Balanced flick stopping power! Your sensitivity is locked in."
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    onSaveCalibrationDelta(
                                        CalibrationProfileEntity(
                                            profileName = "FPS Calibrated Preset",
                                            dpi = 800,
                                            inGameSensitivity = 1.0f + (recommendedDelta / 100f),
                                            fovDegrees = 103,
                                            edpi = 800f * (1.0f + (recommendedDelta / 100f)),
                                            overshootBias = session.overshootRate,
                                            recommendedSensDeltaPercent = recommendedDelta,
                                            notes = session.aiCoachingNote
                                        )
                                    )
                                    calibrationSaved = true
                                },
                                enabled = !calibrationSaved,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_calibration_button")
                            ) {
                                Text(if (calibrationSaved) "Saved to Local Calibration Profiles" else "Save Calibration Profile Locally")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            hits = 0
                            misses = 0
                            overshootCount = 0
                            underflickCount = 0
                            score = 0
                            bestReactionMs = Int.MAX_VALUE
                            reactionSamples.clear()
                            trackingLockSamples.clear()
                            feedbackPulses.clear()
                            elapsedMs = 0L
                            calibrationSaved = false
                            completedSession = null
                            isFinished = false
                            isRunning = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("retry_drill_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }

                    Button(
                        onClick = onExit,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001E24)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("finish_drill_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Done")
                    }
                }
            }
        }
    }
}
