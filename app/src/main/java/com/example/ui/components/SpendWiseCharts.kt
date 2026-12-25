package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.FinancialEngine
import com.example.ui.theme.SpendWiseThemeExtras

data class DonutSlice(
    val id: String,
    val label: String,
    val valueMinor: Long,
    val color: Color,
)

@Composable
fun CategoryDonutChart(
    slices: List<DonutSlice>,
    currency: String,
    onSliceClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = slices.sumOf { it.valueMinor }.coerceAtLeast(1L)
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(slices) { revealed = true }
    val sweepFactor by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "donutSweep",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                modifier = Modifier.size(152.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(144.dp)) {
                    val strokeWidth = 22.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    val arcSize = Size(diameter, diameter)
                    if (slices.isEmpty()) {
                        drawArc(
                            color = Color.Gray.copy(alpha = 0.2f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(strokeWidth, cap = StrokeCap.Round),
                        )
                    } else {
                        var startAngle = -90f
                        slices.forEach { slice ->
                            val rawSweep = (slice.valueMinor.toFloat() / total.toFloat()) * 360f * sweepFactor
                            val gap = if (slices.size > 1) 3f else 0f
                            val sweep = (rawSweep - gap).coerceAtLeast(1f)
                            drawArc(
                                color = slice.color,
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(strokeWidth, cap = StrokeCap.Butt),
                            )
                            startAngle += rawSweep
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Total",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        FinancialEngine.formatCompactMoney(slices.sumOf { it.valueMinor }, currency),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                slices.take(5).forEach { slice ->
                    val pct = (slice.valueMinor.toDouble() / total.toDouble()) * 100.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSliceClick(slice.id) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(slice.color),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = slice.label,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = String.format(java.util.Locale.ENGLISH, "%.0f%%", pct),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
    }
}

data class ComparisonBarPoint(
    val label: String,
    val incomeMinor: Long,
    val expenseMinor: Long,
)

@Composable
fun IncomeExpenseBarChart(
    points: List<ComparisonBarPoint>,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val extras = SpendWiseThemeExtras.colors
    var selectedIdx by remember { mutableStateOf<Int?>(null) }
    val maxVal = points.maxOfOrNull { maxOf(it.incomeMinor, it.expenseMinor) }?.coerceAtLeast(100L) ?: 100L

    Column(modifier = modifier.fillMaxWidth()) {
        val selected = selectedIdx?.let { points.getOrNull(it) }
        if (selected != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(selected.label, style = MaterialTheme.typography.labelLarge)
                Text(
                    "+${FinancialEngine.formatCompactMoney(selected.incomeMinor, currency)} / −${FinancialEngine.formatCompactMoney(selected.expenseMinor, currency)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            points.forEachIndexed { idx, pt ->
                val incRatio = (pt.incomeMinor.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val expRatio = (pt.expenseMinor.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedIdx = if (selectedIdx == idx) null else idx }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                    ) {
                        val barW = (size.width * 0.28f).coerceAtMost(14.dp.toPx())
                        val center = size.width / 2f
                        val gap = 2.dp.toPx()
                        val incH = (size.height * incRatio).coerceAtLeast(if (pt.incomeMinor > 0) 6f else 2f)
                        val expH = (size.height * expRatio).coerceAtLeast(if (pt.expenseMinor > 0) 6f else 2f)
                        drawRoundRect(
                            color = extras.income,
                            topLeft = Offset(center - barW - gap, size.height - incH),
                            size = Size(barW, incH),
                            cornerRadius = CornerRadius(6.dp.toPx()),
                        )
                        drawRoundRect(
                            color = extras.expense,
                            topLeft = Offset(center + gap, size.height - expH),
                            size = Size(barW, expH),
                            cornerRadius = CornerRadius(6.dp.toPx()),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedIdx == idx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun SpendingSparklineChart(
    valuesMinor: List<Long>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    val maxVal = valuesMinor.maxOrNull()?.coerceAtLeast(100L) ?: 100L
    Canvas(modifier = modifier.fillMaxWidth().height(92.dp)) {
        if (valuesMinor.size < 2) {
            drawLine(
                color = lineColor.copy(alpha = 0.25f),
                start = Offset(0f, size.height * 0.7f),
                end = Offset(size.width, size.height * 0.7f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }
        val stepX = size.width / (valuesMinor.size - 1).toFloat()
        val linePath = Path()
        val fillPath = Path()
        valuesMinor.forEachIndexed { idx, value ->
            val x = idx * stepX
            val y = size.height - ((value.toFloat() / maxVal.toFloat()) * size.height * 0.85f) - 6.dp.toPx()
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevY = size.height - ((valuesMinor[idx - 1].toFloat() / maxVal.toFloat()) * size.height * 0.85f) - 6.dp.toPx()
                val cpX = (prevX + x) / 2f
                linePath.cubicTo(cpX, prevY, cpX, y, x, y)
                fillPath.cubicTo(cpX, prevY, cpX, y, x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
