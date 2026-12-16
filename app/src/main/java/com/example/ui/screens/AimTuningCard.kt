package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferences
import com.example.data.model.AimResponseCurve
import com.example.data.model.SmoothingCurve
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurfaceElevated
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AimTuningCard(
    prefs: UserPreferences,
    onSetSnapAssistOptIn: (Boolean) -> Unit,
    onSetSnapAssistStrength: (Float) -> Unit,
    onSetDeadzoneRadius: (Float) -> Unit,
    onSetSmoothingCurve: (SmoothingCurve) -> Unit,
    onSetSmoothingStrength: (Float) -> Unit,
    onSetSmoothingCurveExponent: (Float) -> Unit,
    onResetDefaults: () -> Unit
) {
    val activeExponent = if (prefs.smoothingCurve == SmoothingCurve.CUSTOM) {
        prefs.smoothingCurveExponent
    } else {
        prefs.smoothingCurve.defaultExponent
    }

    TacticalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.ShowChart, contentDescription = null, tint = ElectricCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Aim Response & Assist",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Fine-grained controls for in-app practice input.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(
                onClick = onResetDefaults,
                modifier = Modifier.testTag("reset_aim_tuning_button")
            ) {
                Icon(
                    Icons.Filled.RestartAlt,
                    contentDescription = "Reset aim tuning defaults",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Opt-In Snap Assist toggle (disabled by default)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    Icons.Filled.CenterFocusStrong,
                    contentDescription = null,
                    tint = if (prefs.snapAssistOptIn) TacticalAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Snap Assist (Opt-In)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (prefs.snapAssistOptIn) {
                            "Active for in-app drills only"
                        } else {
                            "Off by default — enable to activate"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (prefs.snapAssistOptIn) TacticalAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = prefs.snapAssistOptIn,
                onCheckedChange = onSetSnapAssistOptIn,
                modifier = Modifier.testTag("snap_assist_opt_in_switch")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Snap Assist Strength slider (fine-grained 5% - 100%)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (prefs.snapAssistOptIn) 1f else 0.5f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Snap Assist Strength", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "${(prefs.snapAssistStrength * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = TacticalAmber,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = prefs.snapAssistStrength,
                onValueChange = { onSetSnapAssistStrength(it) },
                valueRange = 0.05f..1.00f,
                enabled = prefs.snapAssistOptIn,
                colors = SliderDefaults.colors(
                    thumbColor = TacticalAmber,
                    activeTrackColor = TacticalAmber
                ),
                modifier = Modifier.testTag("snap_assist_strength_slider")
            )
        }

        HorizontalDivider(
            color = TacticalBorder,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        // Deadzone Radius slider (0% - 35%)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Deadzone Radius", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = "${(prefs.deadzoneRadius * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "Ignores micro-drift inside the inner input threshold.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = prefs.deadzoneRadius,
            onValueChange = { onSetDeadzoneRadius(it) },
            valueRange = 0.0f..0.35f,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan
            ),
            modifier = Modifier.testTag("deadzone_radius_slider")
        )

        HorizontalDivider(
            color = TacticalBorder,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        // Smoothing Curve selector + live preview graph
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.GraphicEq,
                contentDescription = null,
                tint = EmeraldHit,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text("Smoothing Curve", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = prefs.smoothingCurve.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SmoothingCurve.entries.forEach { curve ->
                FilterChip(
                    selected = prefs.smoothingCurve == curve,
                    onClick = { onSetSmoothingCurve(curve) },
                    label = { Text(curve.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyanContainer,
                        selectedLabelColor = ElectricCyan
                    ),
                    modifier = Modifier.testTag("curve_chip_${curve.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        ResponseCurvePreview(
            deadzoneRadius = prefs.deadzoneRadius,
            curve = prefs.smoothingCurve,
            exponent = activeExponent,
            smoothingStrength = prefs.smoothingStrength
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Smoothing Amount slider (0% - 90%)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Smoothing Amount", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${(prefs.smoothingStrength * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = EmeraldHit,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = prefs.smoothingStrength,
            onValueChange = { onSetSmoothingStrength(it) },
            valueRange = 0.0f..0.90f,
            colors = SliderDefaults.colors(
                thumbColor = EmeraldHit,
                activeTrackColor = EmeraldHit
            ),
            modifier = Modifier.testTag("smoothing_strength_slider")
        )

        // Curve Exponent fine slider (0.50x - 2.50x)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Curve Exponent", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = String.format("%.2fx", activeExponent),
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "Adjusting switches curve preset to Custom.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = activeExponent,
            onValueChange = { onSetSmoothingCurveExponent(it) },
            valueRange = 0.50f..2.50f,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan
            ),
            modifier = Modifier.testTag("smoothing_exponent_slider")
        )
    }
}

@Composable
private fun ResponseCurvePreview(
    deadzoneRadius: Float,
    curve: SmoothingCurve,
    exponent: Float,
    smoothingStrength: Float
) {
    Surface(
        color = TacticalSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, TacticalBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Response Curve",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${curve.label} • DZ ${(deadzoneRadius * 100f).roundToInt()}% • Smooth ${(smoothingStrength * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF070A0F))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                ) {
                    val w = size.width
                    val h = size.height

                    // Subtle 4x4 grid
                    val gridSteps = 4
                    for (i in 1 until gridSteps) {
                        val gx = w * (i / gridSteps.toFloat())
                        val gy = h * (i / gridSteps.toFloat())
                        drawLine(Color(0xFF1A2332), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                        drawLine(Color(0xFF1A2332), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                    }

                    // Deadzone shaded band
                    val dzWidth = (deadzoneRadius.coerceIn(0f, 0.35f) * w)
                    if (dzWidth > 1f) {
                        drawRect(
                            color = TacticalAmber.copy(alpha = 0.16f),
                            topLeft = Offset(0f, 0f),
                            size = Size(dzWidth, h)
                        )
                        drawLine(
                            color = TacticalAmber.copy(alpha = 0.7f),
                            start = Offset(dzWidth, 0f),
                            end = Offset(dzWidth, h),
                            strokeWidth = 1.5f
                        )
                    }

                    // 1:1 linear reference dashed line
                    drawLine(
                        color = Color(0xFF475569),
                        start = Offset(0f, h),
                        end = Offset(w, 0f),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )

                    // Active response curve path
                    val path = Path()
                    val samples = 48
                    for (i in 0..samples) {
                        val input = i / samples.toFloat()
                        val output = AimResponseCurve.evaluate(
                            input = input,
                            deadzoneRadius = deadzoneRadius,
                            curve = curve,
                            customExponent = exponent
                        )
                        val px = input * w
                        val py = h - (output * h)
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(
                        path = path,
                        color = ElectricCyan,
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
