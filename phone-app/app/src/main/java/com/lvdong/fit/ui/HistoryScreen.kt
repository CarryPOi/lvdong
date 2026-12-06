package com.lvdong.fit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lvdong.fit.core.Session
import com.lvdong.fit.data.PrEntry
import com.lvdong.fit.data.Stats
import com.lvdong.fit.data.WeekStat
import java.time.Instant
import java.time.YearMonth

private enum class HistoryFilter(val label: String) {
    ALL("全部"), MONTH("本月"), PLAN("计划训练")
}

@Composable
internal fun HistoryScreen(
    sessions: List<Session>,
    weeklyTarget: Int,
    onOpen: (Session) -> Unit,
    onExportAll: () -> Unit,
    onStartFree: () -> Unit,
    onOpenBody: () -> Unit
) {
    val week = remember(sessions, weeklyTarget) {
        Stats.weekStats(sessions, target = weeklyTarget)
    }
    val month = remember(sessions) { Stats.monthStats(sessions) }
    val heatmap = remember(sessions) { Stats.heatmap(sessions) }
    val prs = remember(sessions) { Stats.prList(sessions) }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }

    val totalMs = remember(sessions) { sessions.sumOf { it.elapsedMs } }
    val today = remember { java.time.LocalDate.now() }

    val filtered = remember(sessions, filter) {
        when (filter) {
            HistoryFilter.ALL -> sessions
            HistoryFilter.MONTH -> {
                val now = YearMonth.now()
                sessions.filter { YearMonth.from(Stats.dateOf(it.startedAtMs)) == now }
            }
            HistoryFilter.PLAN -> sessions.filter { it.planId.isNotBlank() }
        }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { YearMonth.from(Stats.dateOf(it.startedAtMs)) }
            .toSortedMap(compareByDescending { it })
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Kicker("03 / HISTORY · 历史")
                    Text(
                        "训练记录",
                        color = Ink,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.7).sp,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                    Text(
                        "共 ${sessions.size} 次 · ${Stats.formatLong(totalMs)}",
                        color = GrayMuted,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                TextLink("导出", Blue) { onExportAll() }
            }
        }

        item { WeekHeroCard(week, today.dayOfWeek.value, hasSessions = sessions.isNotEmpty(), onOpenBody) }

        item {
            CardBox(padding = 14) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Kicker("THIS MONTH · 本月")
                        Spacer(Modifier.weight(1f))
                        MonthDelta(month.count, month.prevCount)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${month.count} 次 · ${Stats.formatLong(month.totalMs)} · ${month.volumeKg.toInt()} kg",
                        color = Ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            CardBox(padding = 14) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Kicker("HEATMAP · 近 12 周")
                        Spacer(Modifier.weight(1f))
                        Text("每格一天", color = GrayMuted, fontSize = 8.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Heatmap(heatmap)
                    Spacer(Modifier.height(8.dp))
                    HeatLegend()
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HistoryFilter.entries.forEach { option ->
                    val active = option == filter
                    Box(
                        Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) BluePale else Paper)
                            .border(1.dp, if (active) BlueSoft else Line, RoundedCornerShape(9.dp))
                            .clickable { filter = option }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            option.label,
                            color = if (active) Blue else GrayText,
                            fontSize = 9.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        if (sessions.isEmpty()) {
            item {
                CardBox(padding = 20) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("还没有训练记录", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "记录第一次训练后，这里会出现周趋势、热力图和 PR。",
                            color = GrayMuted,
                            fontSize = 9.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        SecondaryButton("开始自由训练", Modifier.fillMaxWidth(), onStartFree)
                    }
                }
            }
        }

        grouped.forEach { (monthKey, monthSessions) ->
            item(key = "head-$monthKey") {
                val monthMs = monthSessions.sumOf { it.elapsedMs }
                Text(
                    "${monthKey.year} 年 ${monthKey.monthValue} 月 · ${monthSessions.size} 次 · ${Stats.formatLong(monthMs)}",
                    color = GrayMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(monthSessions, key = { it.id }) { session ->
                HistoryRow(
                    session = session,
                    prExerciseIds = prs.filter { pr -> pr.dateMs >= session.startedAtMs && pr.dateMs <= (session.endedAtMs ?: Long.MAX_VALUE) }
                        .map { it.exerciseId }
                        .toSet(),
                    onClick = { onOpen(session) }
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun MonthDelta(current: Int, previous: Int) {
    val diff = current - previous
    val text = when {
        previous == 0 && current > 0 -> "首次"
        diff > 0 -> "+$diff vs 上月"
        diff < 0 -> "$diff vs 上月"
        else -> "与上月持平"
    }
    val color = when {
        diff > 0 -> Green
        diff < 0 -> Amber
        else -> GrayMuted
    }
    Text(
        text,
        color = color,
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (diff > 0) GreenPale else if (diff < 0) AmberPale else Soft)
            .border(1.dp, if (diff > 0) GreenLine else if (diff < 0) AmberLine else Line, RoundedCornerShape(999.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun WeekHeroCard(week: WeekStat, todayDow: Int, hasSessions: Boolean, onOpenBody: () -> Unit) {
    CardBox(padding = 16) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("THIS WEEK · 本周")
                Spacer(Modifier.weight(1f))
                if (week.streakWeeks > 0) {
                    Text(
                        "连续 ${week.streakWeeks} 周",
                        color = Blue,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(BluePale)
                            .border(1.dp, BlueSoft, RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${week.count}", color = Ink, fontSize = 42.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp)
                Text("次", color = GrayMuted, fontSize = 10.sp, modifier = Modifier.padding(start = 3.dp, bottom = 9.dp))
                Spacer(Modifier.weight(1f))
                val diff = week.count - week.prevCount
                val chipText = when {
                    week.prevCount == 0 && week.count > 0 -> "首次"
                    diff > 0 -> "+$diff vs 上周"
                    diff < 0 -> "$diff vs 上周"
                    else -> "与上周持平"
                }
                Text(
                    chipText,
                    color = if (diff > 0) Green else if (diff < 0) Amber else GrayMuted,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (diff > 0) GreenPale else if (diff < 0) AmberPale else Soft)
                        .border(1.dp, if (diff > 0) GreenLine else if (diff < 0) AmberLine else Line, RoundedCornerShape(999.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                        .padding(bottom = 4.dp)
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat("总时长", Stats.formatShort(week.totalMs), Modifier.weight(1f))
                HeroStat(
                    "总容量",
                    if (week.volumeKg > 0) "${week.volumeKg.toInt()}" else "—",
                    Modifier.weight(1f)
                )
                HeroStat("平均心率", if (week.avgHr > 0) "${week.avgHr}" else "—", Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))
            WeekBars(week.perDayMinutes, todayDow)

            Spacer(Modifier.height(12.dp))
            if (week.target > 0) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("本周目标", color = GrayMuted, fontSize = 9.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${week.count} / ${week.target} 次", color = Ink, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                val fraction = (week.count.toFloat() / week.target).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFEDEFF2))) {
                    Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Blue))
                }
            } else if (hasSessions) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("还没有设置每周目标", color = GrayMuted, fontSize = 9.sp)
                    Spacer(Modifier.weight(1f))
                    TextLink("去设置", Blue) { onOpenBody() }
                }
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = GrayMuted, fontSize = 8.sp)
        Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun WeekBars(minutes: List<Int>, todayDow: Int) {
    val labels = listOf("一", "二", "三", "四", "五", "六", "日")
    val max = (minutes.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        minutes.forEachIndexed { index, value ->
            val today = index + 1 == todayDow
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .width(18.dp)
                        .height(52.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val fraction = if (value > 0) (value.toFloat() / max).coerceIn(0.12f, 1f) else 0f
                    Box(
                        Modifier
                            .width(18.dp)
                            .height((52 * fraction).dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (today) Blue else BlueSoft)
                    )
                }
                Text(
                    labels[index],
                    color = if (today) Blue else GrayMuted,
                    fontSize = 8.sp,
                    fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun Heatmap(rows: List<List<Long>>) {
    val levels = listOf(
        Color(0xFFEFF1F4),
        Color(0xFFDBEAFE),
        Color(0xFF93C5FD),
        Color(0xFF3B82F6),
        Color(0xFF1D4ED8)
    )
    val max = rows.flatten().maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (row in 0 until 7) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (col in 0 until 12) {
                    val value = rows.getOrNull(row)?.getOrNull(col) ?: 0L
                    val level = when {
                        value <= 0L -> 0
                        value < max * 0.25 -> 1
                        value < max * 0.5 -> 2
                        value < max * 0.8 -> 3
                        else -> 4
                    }
                    Box(
                        Modifier
                            .size(13.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(levels[level])
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatLegend() {
    val levels = listOf(
        Color(0xFFEFF1F4),
        Color(0xFFDBEAFE),
        Color(0xFF93C5FD),
        Color(0xFF3B82F6),
        Color(0xFF1D4ED8)
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Text("少", color = GrayMuted, fontSize = 8.sp)
        Spacer(Modifier.width(5.dp))
        levels.forEach { color ->
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Spacer(Modifier.width(2.dp))
        }
        Spacer(Modifier.width(3.dp))
        Text("多", color = GrayMuted, fontSize = 8.sp)
    }
}

@Composable
private fun HistoryRow(session: Session, prExerciseIds: Set<String>, onClick: () -> Unit) {
    val date = Stats.dateOf(session.startedAtMs)
    val volume = session.totalVolumeKg
    CardBox(
        modifier = Modifier.clickable { onClick() },
        padding = 12
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier
                    .width(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Soft)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("%02d".format(date.dayOfMonth), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[date.dayOfWeek.value - 1],
                    color = GrayMuted,
                    fontSize = 7.sp
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        session.planName.ifBlank { "自由训练" },
                        color = Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (prExerciseIds.isNotEmpty()) {
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "PR",
                            color = Amber,
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(AmberPale)
                                .border(1.dp, AmberLine, RoundedCornerShape(999.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    "${session.sets.size} 组 · " +
                        (if (volume > 0) "${volume.toInt()} kg · " else "") +
                        "均 ${session.avgHr}",
                    color = GrayMuted,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatDuration(session.elapsedMs),
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Text("查看 ›", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
