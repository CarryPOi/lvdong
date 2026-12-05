package com.lvdong.fit.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.core.Zone
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val BgColor = Color(0xFFF3F4F6)
val CardColor = Color(0xFFFFFFFF)
val CardColor2 = Color(0xFFF7F8FA)
val StrokeColor = Color(0xFFE5E7EB)
val AccentColor = Color(0xFF2563EB)
val TextPrimary = Color(0xFF0A0A0A)
val TextSecondary = Color(0xFF6B7280)
val TextMuted = Color(0xFF9CA3AF)
val DangerColor = Color(0xFFDC2626)
val WarnColor = Color(0xFFD97706)
val InfoColor = Color(0xFF2563EB)

fun zoneColor(zone: Zone): Color = Color(zone.colorArgb)

private val beijing = ZoneId.of("Asia/Shanghai")
private val timeFmt = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(beijing)
private val clockFmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(beijing)

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
}

fun formatShortDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return if (m > 0) "${m}分${s}秒" else "${s}秒"
}

fun formatTime(epochMs: Long): String = timeFmt.format(Instant.ofEpochMilli(epochMs))

fun formatClock(epochMs: Long): String = clockFmt.format(Instant.ofEpochMilli(epochMs))

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardColor)
            .padding(16.dp)
    ) {
        Column { content() }
    }
}

@Composable
fun StatCell(label: String, value: String, unit: String = "", valueColor: Color = TextPrimary) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextMuted, fontSize = 11.sp)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = valueColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (unit.isNotEmpty()) {
                Text(
                    " $unit",
                    color = TextMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
    }
}

/** 实时心率小折线（最近 N 个采样）。 */
@Composable
fun HrSparkline(values: List<Int>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(52.dp)) {
        if (values.size < 2) return@Canvas
        val min = (values.minOrNull() ?: 60) - 5
        val max = (values.maxOrNull() ?: 120) + 5
        val span = (max - min).coerceAtLeast(1)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = size.height - ((v - min).toFloat() / span) * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
}

/** 完整训练心率曲线：区间底色 + 心率折线 + 每组标记。 */
@Composable
fun HrSessionChart(session: Session, modifier: Modifier = Modifier) {
    val maxHr = session.maxHr.coerceAtLeast(120)
    val start = session.startedAtMs
    val end = session.endedAtMs ?: session.hr.lastOrNull()?.tMs ?: start
    val span = (end - start).coerceAtLeast(1000L)
    val samples = remember(session.id) { session.hr }

    Canvas(modifier.fillMaxWidth().height(210.dp)) {
        val top = 24f
        val bottom = size.height - 26f
        val left = 42f
        val right = size.width - 6f
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        val low = 40f
        val high = (maxHr + 8).toFloat()

        fun yOf(bpm: Float): Float {
            val p = ((bpm - low) / (high - low)).coerceIn(0f, 1f)
            return bottom - p * h
        }

        fun xOf(ms: Long): Float {
            val p = ((ms - start).toFloat() / span).coerceIn(0f, 1f)
            return left + p * w
        }

        // 区间底色（bpm 越高 y 越小，注意上下顺序）
        for (z in listOf(Zone.Z1, Zone.Z2, Zone.Z3, Zone.Z4, Zone.Z5)) {
            val yTop = yOf(z.maxPct * maxHr)
            val yBottom = yOf(z.minPct * maxHr)
            drawRect(
                color = zoneColor(z).copy(alpha = 0.10f),
                topLeft = Offset(left, yTop),
                size = Size(w, (yBottom - yTop).coerceAtLeast(0f))
            )
        }

        // 网格
        val gridColor = StrokeColor
        for (frac in listOf(0.25f, 0.5f, 0.75f)) {
            val y = top + h * frac
            drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1f)
        }
        drawLine(gridColor, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1f)

        // 折线
        if (samples.size >= 2) {
            val path = Path()
            samples.forEachIndexed { i, s ->
                val x = xOf(s.tMs)
                val y = yOf(s.bpm.toFloat())
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, AccentColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
        }

        // 组标记
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        session.sets.forEach { set: SetRecord ->
            val x = xOf(set.startMs)
            drawLine(
                color = Color(0xFFFACC15).copy(alpha = 0.55f),
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = 1.5f,
                pathEffect = dash
            )
        }

        // 轴标签
        val paint = android.graphics.Paint().apply {
            color = 0xFF64748B.toInt()
            textSize = 9.sp.toPx()
            isAntiAlias = true
        }
        val canvas = drawContext.canvas.nativeCanvas
        canvas.drawText("$maxHr", 2f, (yOf(maxHr.toFloat()) + 10f).coerceAtMost(bottom), paint)
        canvas.drawText("${(maxHr * 0.6).toInt()}", 2f, yOf(maxHr * 0.6f) + 4f, paint)
        canvas.drawText("40", 22f, bottom + 4f, paint)
        canvas.drawText(formatClock(start), left, size.height - 4f, paint)
        val endText = formatClock(end)
        canvas.drawText(
            endText,
            right - paint.measureText(endText),
            size.height - 4f,
            paint
        )
    }
}

/** 心率区间分布条。 */
@Composable
fun ZoneDistributionBar(distribution: Map<Zone, Int>, modifier: Modifier = Modifier) {
    val total = distribution.values.sum()
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(CardColor2)
        ) {
            if (total <= 0) {
                Box(Modifier.fillMaxWidth().height(14.dp).background(StrokeColor))
            } else {
                distribution.forEach { (zone, count) ->
                    if (count > 0) {
                        Box(
                            Modifier
                                .weight(count.toFloat())
                                .height(14.dp)
                                .background(zoneColor(zone))
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            distribution.forEach { (zone, count) ->
                val pct = if (total <= 0) 0 else count * 100 / total
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .width(8.dp)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(zoneColor(zone))
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("${zone.label} $pct%", color = TextSecondary, fontSize = 10.sp)
                }
            }
        }
    }
}

/** 简单柱状图（按天汇总训练时长）。 */
@Composable
fun DailyBarChart(values: List<Pair<String, Long>>, modifier: Modifier = Modifier) {
    if (values.isEmpty()) {
        Text("暂无数据", color = TextMuted, fontSize = 12.sp)
        return
    }
    val maxV = (values.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
    Canvas(modifier.fillMaxWidth().height(120.dp)) {
        val barW = size.width / (values.size * 1.6f)
        values.forEachIndexed { i, (label, value) ->
            val x = i * barW * 1.6f + barW * 0.3f
            val h = (value.toFloat() / maxV) * (size.height - 28f)
            drawRoundRect(
                color = AccentColor.copy(alpha = 0.75f),
                topLeft = Offset(x, size.height - 24f - h),
                size = Size(barW, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            )
            val paint = android.graphics.Paint().apply {
                color = 0xFF64748B.toInt()
                textSize = 9.sp.toPx()
                isAntiAlias = true
            }
            drawContext.canvas.nativeCanvas.drawText(
                label,
                x,
                size.height - 4f,
                paint
            )
        }
    }
}
