package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.DrillSessionEntity
import com.example.data.model.DrillType
import com.example.ui.VanguardUiState
import com.example.ui.components.TacticalCard
import com.example.ui.components.TelemetryStatTile
import com.example.ui.components.TrainingAidBadge
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurfaceElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class TrendMetric(val label: String) {
    ACCURACY("Accuracy %"),
    REACTION("Reaction ms"),
    SMOOTHNESS("Smoothness %")
}

@Composable
fun AnalyticsScreen(
    uiState: VanguardUiState,
    onDeleteSession: (Long) -> Unit,
    onGoToTrain: () -> Unit
) {
    val sessions = uiState.sessions
    var selectedMetric by remember { mutableStateOf(TrendMetric.ACCURACY) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (sessions.isEmpty()) {
            TacticalCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Analytics,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No Local Telemetry Yet",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Complete your first offline aim drill to populate accuracy, speed, reaction time, and smoothness charts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onGoToTrain,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = Color(0xFF001E24)
                        ),
                        modifier = Modifier.testTag("empty_analytics_train_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start First Drill")
                    }
                }
            }
            return@Column
        }

        val avgAcc = sessions.map { it.accuracyPercent }.average()
        val reactionRuns = sessions.filter { it.avgReactionMs > 0 }
        val meanReact = if (reactionRuns.isNotEmpty()) reactionRuns.map { it.avgReactionMs }.average().toInt() else 0
        val bestReact = reactionRuns.minOfOrNull { it.bestReactionMs }?.takeIf { it > 0 } ?: 0
        val avgSpeed = sessions.map { it.targetsPerMinute }.average()

        Text(
            text = "PERFORMANCE TELEMETRY (${sessions.size} RUNS)",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryStatTile(
                label = "AVG ACCURACY",
                value = "${avgAcc.toInt()}%",
                accent = ElectricCyan,
                modifier = Modifier.weight(1f)
            )
            TelemetryStatTile(
                label = "MEAN REACTION",
                value = if (meanReact > 0) "${meanReact}ms" else "--",
                accent = TacticalAmber,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryStatTile(
                label = "BEST REACTION",
                value = if (bestReact > 0) "${bestReact}ms" else "--",
                accent = EmeraldHit,
                modifier = Modifier.weight(1f)
            )
            TelemetryStatTile(
                label = "PACE (HITS/MIN)",
                value = String.format("%.1f", avgSpeed),
                accent = ElectricCyan,
                modifier = Modifier.weight(1f)
            )
        }

        // Interactive Trend Chart Card
        TacticalCard {
            Text(
                text = "PROGRESSION TREND",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrendMetric.entries.forEach { metric ->
                    FilterChip(
                        selected = selectedMetric == metric,
                        onClick = { selectedMetric = metric },
                        label = { Text(metric.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            val orderedSessions = sessions.take(15).reversed()
            val values = orderedSessions.map { s ->
                when (selectedMetric) {
                    TrendMetric.ACCURACY -> s.accuracyPercent
                    TrendMetric.REACTION -> s.avgReactionMs.toFloat()
                    TrendMetric.SMOOTHNESS -> s.trackingSmoothness
                }
            }
            val lineColor = when (selectedMetric) {
                TrendMetric.ACCURACY -> ElectricCyan
                TrendMetric.REACTION -> TacticalAmber
                TrendMetric.SMOOTHNESS -> EmeraldHit
            }

            TacticalSparkChart(
                values = values,
                lineColor = lineColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(Color(0xFF080B10), RoundedCornerShape(10.dp))
                    .padding(14.dp)
            )
        }

        // Session History
        Text(
            text = "SESSION LOG (LOCAL SQLITE)",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan
        )

        sessions.forEach { session ->
            SessionHistoryCard(
                session = session,
                onDelete = { onDeleteSession(session.id) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun TacticalSparkChart(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.isEmpty()) return@Canvas

        // Horizontal reference grid lines
        for (i in 0..3) {
            val y = size.height * (i / 3f)
            drawLine(
                color = TacticalBorder.copy(alpha = 0.55f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f
            )
        }

        val maxVal = (values.maxOrNull() ?: 100f).coerceAtLeast(1f)
        val minVal = (values.minOrNull() ?: 0f)
        val span = (maxVal - minVal).coerceAtLeast(10f)

        val points = values.mapIndexed { idx, v ->
            val x = if (values.size == 1) size.width / 2f else (idx.toFloat() / (values.size - 1)) * size.width
            val norm = ((v - minVal) / span).coerceIn(0f, 1f)
            val y = size.height - (norm * size.height * 0.85f + size.height * 0.08f)
            Offset(x, y)
        }

        if (points.size > 1) {
            val linePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    lineTo(points[i].x, points[i].y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )
        }

        points.forEach { pt ->
            drawCircle(color = Color(0xFF080B10), radius = 7f, center = pt)
            drawCircle(color = lineColor, radius = 4.5f, center = pt)
        }
    }
}

@Composable
private fun SessionHistoryCard(
    session: DrillSessionEntity,
    onDelete: () -> Unit
) {
    val drillTitle = DrillType.entries.find { it.name == session.drillType }?.title ?: session.drillType
    val formattedDate = remember(session.timestampMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(session.timestampMillis))
    }

    TacticalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$drillTitle • ${session.difficulty}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$formattedDate • ${session.durationSeconds}s • Score ${session.score}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete session",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (session.snapAssistUsed) {
            Spacer(modifier = Modifier.height(6.dp))
            TrainingAidBadge(label = "SNAP ASSIST AID USED")
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Acc: ${session.accuracyPercent.toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan
            )
            if (session.avgReactionMs > 0) {
                Text(
                    text = "React: ${session.avgReactionMs}ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = TacticalAmber
                )
            }
            Text(
                text = "Smooth: ${session.trackingSmoothness.toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = EmeraldHit
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            color = TacticalSurfaceElevated,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, TacticalBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = session.aiCoachingNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp)
            )
        }
    }
}
