package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.BatteryHealthLog
import com.example.data.ChargeSession
import com.example.data.ChargerType
import com.example.data.DriveSession
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldCharge
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SteelMuted
import com.example.ui.theme.SuperchargerAmber
import com.example.ui.theme.TelemetryMetricLarge
import com.example.ui.theme.TelemetryMetricSmall
import com.example.ui.theme.VampireCrimson
import java.util.Locale

@Composable
fun BatterySocCockpitBar(
    batteryLevel: Int,
    chargeLimitSoc: Int,
    isCharging: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedSoc by animateFloatAsState(
        targetValue = (batteryLevel.coerceIn(0, 100) / 100f),
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
        label = "soc_progress"
    )
    val limitFraction = (chargeLimitSoc.coerceIn(50, 100) / 100f)

    val fillColors = when {
        isCharging -> listOf(EmeraldCharge.copy(alpha = 0.7f), EmeraldCharge)
        batteryLevel <= 20 -> listOf(VampireCrimson.copy(alpha = 0.75f), VampireCrimson)
        batteryLevel <= 40 -> listOf(SuperchargerAmber.copy(alpha = 0.75f), SuperchargerAmber)
        else -> listOf(ElectricCyan.copy(alpha = 0.75f), EmeraldCharge)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val barHeight = 14.dp.toPx()
        val topOffset = (size.height - barHeight) / 2f
        val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

        // Track background
        drawRoundRect(
            color = ObsidianVoid,
            topLeft = Offset(0f, topOffset),
            size = Size(size.width, barHeight),
            cornerRadius = corner
        )

        // Active fill
        val fillWidth = (size.width * animatedSoc).coerceAtLeast(barHeight)
        if (animatedSoc > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(fillColors),
                topLeft = Offset(0f, topOffset),
                size = Size(fillWidth.coerceAtMost(size.width), barHeight),
                cornerRadius = corner
            )
        }

        // Charge limit vertical tick marker
        val limitX = (size.width * limitFraction).coerceIn(4f, size.width - 4f)
        drawLine(
            color = Color.White.copy(alpha = 0.9f),
            start = Offset(limitX, 1.dp.toPx()),
            end = Offset(limitX, size.height - 1.dp.toPx()),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun EfficiencyTrendChart(
    drives: List<DriveSession>,
    ratedEfficiencyWhKm: Double,
    modifier: Modifier = Modifier
) {
    val points = drives.take(12).reversed()
    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Regista pelo menos 2 viagens para ver a curva de consumo (Wh/km).",
                style = MaterialTheme.typography.bodySmall,
                color = SteelMuted
            )
        }
        return
    }

    val maxVal = maxOf(points.maxOf { it.efficiencyWhKm }, ratedEfficiencyWhKm * 1.2, 180.0)
    val minVal = minOf(points.minOf { it.efficiencyWhKm }, ratedEfficiencyWhKm * 0.7, 100.0)
    val span = (maxVal - minVal).coerceAtLeast(20.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val padTop = 12.dp.toPx()
            val padBottom = 16.dp.toPx()
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val stepX = size.width / (points.size - 1).coerceAtLeast(1)

            // Horizontal subtle grid lines
            for (i in 0..2) {
                val y = padTop + usableH * (i / 2f)
                drawLine(
                    color = CarbonBorder.copy(alpha = 0.6f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Rated reference dashed line
            val ratedRatio = ((ratedEfficiencyWhKm - minVal) / span).toFloat().coerceIn(0f, 1f)
            val ratedY = padTop + usableH * (1f - ratedRatio)
            drawLine(
                color = EmeraldCharge.copy(alpha = 0.7f),
                start = Offset(0f, ratedY),
                end = Offset(size.width, ratedY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )

            val coords = points.mapIndexed { idx, drive ->
                val ratio = ((drive.efficiencyWhKm - minVal) / span).toFloat().coerceIn(0f, 1f)
                Offset(
                    x = idx * stepX,
                    y = padTop + usableH * (1f - ratio)
                )
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, padTop + usableH)
                lineTo(coords.first().x, padTop + usableH)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ElectricCyan.copy(alpha = 0.30f),
                        ElectricCyan.copy(alpha = 0.0f)
                    ),
                    startY = padTop,
                    endY = padTop + usableH
                )
            )

            drawPath(
                path = linePath,
                color = ElectricCyan,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            coords.forEachIndexed { idx, pt ->
                val eff = points[idx].efficiencyWhKm
                val dotColor = if (eff <= ratedEfficiencyWhKm) EmeraldCharge else SuperchargerAmber
                drawCircle(color = ObsidianVoid, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = dotColor, radius = 3.dp.toPx(), center = pt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = String.format(Locale.getDefault(), "Ref. EPA/WLTP: %.0f Wh/km", ratedEfficiencyWhKm),
                style = TelemetryMetricSmall,
                color = EmeraldCharge
            )
            Text(
                text = String.format(
                    Locale.getDefault(),
                    "Min %.0f · Máx %.0f Wh/km",
                    points.minOf { it.efficiencyWhKm },
                    points.maxOf { it.efficiencyWhKm }
                ),
                style = TelemetryMetricSmall,
                color = SteelMuted
            )
        }
    }
}

@Composable
fun AcDcDistributionBar(
    acKwh: Double,
    dcKwh: Double,
    superchargerKwh: Double,
    modifier: Modifier = Modifier
) {
    val total = (acKwh + dcKwh + superchargerKwh).coerceAtLeast(0.01)
    val acFrac = (acKwh / total).toFloat().coerceIn(0f, 1f)
    val dcFrac = (dcKwh / total).toFloat().coerceIn(0f, 1f)
    val sucFrac = (superchargerKwh / total).toFloat().coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ObsidianVoid)
        ) {
            if (acFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(acFrac)
                        .height(10.dp)
                        .background(EmeraldCharge)
                )
            }
            if (dcFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(dcFrac)
                        .height(10.dp)
                        .background(ElectricCyan)
                )
            }
            if (sucFrac > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(sucFrac)
                        .height(10.dp)
                        .background(SuperchargerAmber)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LegendDot(EmeraldCharge, String.format(Locale.getDefault(), "AC %.0f%%", acFrac * 100f))
            LegendDot(ElectricCyan, String.format(Locale.getDefault(), "DC %.0f%%", dcFrac * 100f))
            LegendDot(SuperchargerAmber, String.format(Locale.getDefault(), "SuC %.0f%%", sucFrac * 100f))
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = TelemetryMetricSmall,
            color = SteelMuted
        )
    }
}

@Composable
fun ChargeEnergyBarChart(
    charges: List<ChargeSession>,
    modifier: Modifier = Modifier
) {
    val recent = charges.take(10).reversed()
    if (recent.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Sem sessões de carregamento para mostrar no gráfico.",
                style = MaterialTheme.typography.bodySmall,
                color = SteelMuted
            )
        }
        return
    }

    val maxKwh = recent.maxOf { it.energyUsedKwh }.coerceAtLeast(10.0)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp)
    ) {
        val gap = 8.dp.toPx()
        val barWidth = ((size.width - gap * (recent.size - 1)) / recent.size).coerceIn(10f, 36.dp.toPx())
        val totalBarsWidth = barWidth * recent.size + gap * (recent.size - 1)
        val startX = (size.width - totalBarsWidth) / 2f
        val maxHeight = size.height - 12.dp.toPx()

        recent.forEachIndexed { index, session ->
            val x = startX + index * (barWidth + gap)
            val usedH = ((session.energyUsedKwh / maxKwh) * maxHeight).toFloat().coerceAtLeast(6f)
            val addedH = ((session.energyAddedKwh / maxKwh) * maxHeight).toFloat().coerceAtLeast(4f)
            val barColor = when (session.parsedChargerType) {
                ChargerType.AC -> EmeraldCharge
                ChargerType.DC -> ElectricCyan
                ChargerType.SUPERCHARGER -> SuperchargerAmber
            }
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            // Total energy drawn from grid (translucent backdrop)
            drawRoundRect(
                color = barColor.copy(alpha = 0.25f),
                topLeft = Offset(x, size.height - usedH),
                size = Size(barWidth, usedH),
                cornerRadius = radius
            )
            // Energy actually added to battery
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, size.height - addedH),
                size = Size(barWidth, addedH),
                cornerRadius = radius
            )
        }
    }
}

@Composable
fun BatteryHealthArcGauge(
    sohPercent: Double,
    degradationPercent: Double,
    modifier: Modifier = Modifier
) {
    val clamped = (sohPercent / 100.0).toFloat().coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = 240f * clamped,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "soh_sweep"
    )
    val gaugeColor = when {
        sohPercent >= 92.0 -> EmeraldCharge
        sohPercent >= 85.0 -> ElectricCyan
        sohPercent >= 78.0 -> SuperchargerAmber
        else -> VampireCrimson
    }

    Box(
        modifier = modifier.size(176.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 14.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Track
            drawArc(
                color = ObsidianVoid,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            // Value arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(ElectricCyan, gaugeColor, gaugeColor)
                ),
                startAngle = 150f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "SoH",
                style = MaterialTheme.typography.labelMedium,
                color = SteelMuted
            )
            Text(
                text = String.format(Locale.getDefault(), "%.1f%%", sohPercent),
                style = TelemetryMetricLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = String.format(Locale.getDefault(), "-%.1f%% degr.", degradationPercent),
                style = TelemetryMetricSmall,
                color = if (degradationPercent > 10.0) SuperchargerAmber else EmeraldCharge
            )
        }
    }
}

@Composable
fun DegradationCurveChart(
    logs: List<BatteryHealthLog>,
    originalCapacityKwh: Double,
    modifier: Modifier = Modifier
) {
    val ordered = logs.sortedBy { it.odometerKm }
    if (ordered.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Adiciona pelo menos 2 leituras de bateria para traçar a curva de degradação.",
                style = MaterialTheme.typography.bodySmall,
                color = SteelMuted
            )
        }
        return
    }

    val maxKwh = maxOf(originalCapacityKwh, ordered.maxOf { it.usableCapacityKwh }) * 1.03
    val minKwh = (ordered.minOf { it.usableCapacityKwh } * 0.92).coerceAtLeast(0.0)
    val span = (maxKwh - minKwh).coerceAtLeast(5.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
        ) {
            val padTop = 12.dp.toPx()
            val padBottom = 14.dp.toPx()
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val stepX = size.width / (ordered.size - 1).coerceAtLeast(1)

            // Reference original capacity line
            val origRatio = ((originalCapacityKwh - minKwh) / span).toFloat().coerceIn(0f, 1f)
            val origY = padTop + usableH * (1f - origRatio)
            drawLine(
                color = SteelMuted.copy(alpha = 0.6f),
                start = Offset(0f, origY),
                end = Offset(size.width, origY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )

            val coords = ordered.mapIndexed { idx, log ->
                val ratio = ((log.usableCapacityKwh - minKwh) / span).toFloat().coerceIn(0f, 1f)
                Offset(idx * stepX, padTop + usableH * (1f - ratio))
            }

            val path = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }
            val fill = Path().apply {
                addPath(path)
                lineTo(coords.last().x, padTop + usableH)
                lineTo(coords.first().x, padTop + usableH)
                close()
            }

            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    colors = listOf(EmeraldCharge.copy(alpha = 0.28f), Color.Transparent),
                    startY = padTop,
                    endY = padTop + usableH
                )
            )
            drawPath(
                path = path,
                color = EmeraldCharge,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            coords.forEach { pt ->
                drawCircle(color = ObsidianVoid, radius = 5.dp.toPx(), center = pt)
                drawCircle(color = EmeraldCharge, radius = 3.2.dp.toPx(), center = pt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = String.format(Locale.getDefault(), "%.0f km", ordered.first().odometerKm),
                style = TelemetryMetricSmall,
                color = SteelMuted
            )
            Text(
                text = String.format(Locale.getDefault(), "Original: %.1f kWh", originalCapacityKwh),
                style = TelemetryMetricSmall,
                color = ElectricCyan
            )
            Text(
                text = String.format(Locale.getDefault(), "%.0f km", ordered.last().odometerKm),
                style = TelemetryMetricSmall,
                color = SteelMuted
            )
        }
    }
}
