package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceElevated

val CrosshairColorPalette = listOf(
    ElectricCyan,
    EmeraldHit,
    TacticalAmber,
    Color(0xFFF1F5F9),
    Color(0xFFFF3B5C),
    Color(0xFFE040FB)
)

fun crosshairColorForIndex(index: Int): Color =
    CrosshairColorPalette[index.coerceIn(0, CrosshairColorPalette.lastIndex)]

@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    containerColor: Color = TacticalSurface,
    borderColor: Color = TacticalBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun OfflineStatusStrip(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = TacticalSurfaceElevated,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = "Offline privacy verified",
                tint = ElectricCyan,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "100% OFFLINE • ON-DEVICE AI • NO GAME INTERACTION",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )
        }
    }
}

@Composable
fun TrainingAidBadge(
    label: String = "TRAINING AID: SNAP ASSIST ON",
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = AmberContainer,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, TacticalAmber)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.GpsFixed,
                contentDescription = null,
                tint = TacticalAmber,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TacticalAmber,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun TelemetryStatTile(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(TacticalSurfaceElevated, MaterialTheme.shapes.small)
            .border(1.dp, TacticalBorder, MaterialTheme.shapes.small)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun CrosshairPreviewBox(
    config: CrosshairConfig,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color(0xFF070A0E)
) {
    Canvas(
        modifier = modifier
            .background(backgroundColor, RoundedCornerShape(10.dp))
            .border(1.dp, TacticalBorder, RoundedCornerShape(10.dp))
    ) {
        drawTacticalCrosshair(
            center = center,
            config = config
        )
    }
}

fun DrawScope.drawTacticalCrosshair(
    center: Offset,
    config: CrosshairConfig,
    dynamicBloomDp: Float = 0f,
    snapLocked: Boolean = false
) {
    val baseColor = if (snapLocked) TacticalAmber else Color(config.colorArgb)
    val activeColor = baseColor.copy(alpha = config.opacity.coerceIn(0.25f, 1f))
    val outlineColor = Color.Black.copy(alpha = (config.opacity * 0.85f).coerceIn(0.2f, 0.9f))

    val thicknessPx = config.thicknessDp.dp.toPx()
    val outlineStrokePx = thicknessPx + 2.4.dp.toPx()
    val gapPx = (config.gapDp + dynamicBloomDp).dp.toPx()
    val lengthPx = config.lengthDp.dp.toPx()
    val dotRadiusPx = (config.centerDotSizeDp * 0.5f).dp.toPx()

    fun drawArm(start: Offset, end: Offset) {
        if (config.outlineEnabled) {
            drawLine(outlineColor, start, end, outlineStrokePx, StrokeCap.Round)
        }
        drawLine(activeColor, start, end, thicknessPx, StrokeCap.Round)
    }

    when (config.style) {
        CrosshairStyle.DOT_RING -> {
            val ringRadius = (gapPx + lengthPx * 0.65f).coerceAtLeast(6.dp.toPx())
            if (config.outlineEnabled) {
                drawCircle(
                    color = outlineColor,
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = outlineStrokePx)
                )
            }
            drawCircle(
                color = activeColor,
                radius = ringRadius,
                center = center,
                style = Stroke(width = thicknessPx)
            )
        }
        CrosshairStyle.CLASSIC_CROSS -> {
            drawArm(Offset(center.x - gapPx - lengthPx, center.y), Offset(center.x - gapPx, center.y))
            drawArm(Offset(center.x + gapPx, center.y), Offset(center.x + gapPx + lengthPx, center.y))
            drawArm(Offset(center.x, center.y - gapPx - lengthPx), Offset(center.x, center.y - gapPx))
            drawArm(Offset(center.x, center.y + gapPx), Offset(center.x, center.y + gapPx + lengthPx))
        }
        CrosshairStyle.T_BAR -> {
            drawArm(Offset(center.x - gapPx - lengthPx, center.y), Offset(center.x - gapPx, center.y))
            drawArm(Offset(center.x + gapPx, center.y), Offset(center.x + gapPx + lengthPx, center.y))
            drawArm(Offset(center.x, center.y + gapPx), Offset(center.x, center.y + gapPx + lengthPx))
        }
        CrosshairStyle.CHEVRON_TACTICAL -> {
            val spread = gapPx + lengthPx * 0.85f
            val path = Path().apply {
                moveTo(center.x - spread, center.y + spread * 0.72f)
                lineTo(center.x, center.y - spread * 0.45f)
                lineTo(center.x + spread, center.y + spread * 0.72f)
            }
            if (config.outlineEnabled) {
                drawPath(
                    path = path,
                    color = outlineColor,
                    style = Stroke(width = outlineStrokePx, cap = StrokeCap.Round)
                )
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = thicknessPx, cap = StrokeCap.Round)
            )
        }
        CrosshairStyle.PRECISION_DOT -> {
            // Pure center-dot + subtle outer brackets if gap > 4dp
            if (config.gapDp > 4f) {
                val r = gapPx + 2.dp.toPx()
                drawArm(Offset(center.x - r - 3.dp.toPx(), center.y), Offset(center.x - r, center.y))
                drawArm(Offset(center.x + r, center.y), Offset(center.x + r + 3.dp.toPx(), center.y))
            }
        }
    }

    if (config.centerDotEnabled || config.style == CrosshairStyle.PRECISION_DOT) {
        if (config.outlineEnabled) {
            drawCircle(outlineColor, radius = dotRadiusPx + 1.2.dp.toPx(), center = center)
        }
        drawCircle(activeColor, radius = dotRadiusPx, center = center)
    }
}
