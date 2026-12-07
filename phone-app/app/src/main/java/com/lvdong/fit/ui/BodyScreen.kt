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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lvdong.fit.core.BodyMetrics
import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.data.Stats
import com.lvdong.fit.data.UiState
import com.lvdong.fit.data.Engine
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

@Composable
internal fun BodyScreen(
    s: UiState,
    engine: Engine,
    onOpenAi: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onExport: () -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    var showProfile by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<BodyRecord?>(null) }
    var showRecord by remember { mutableStateOf(false) }

    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Kicker("02 / DATA · 数据")
                Text(
                    "身体与训练",
                    color = Ink,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp,
                    modifier = Modifier.padding(top = 5.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            TextLink("AI 建议", Blue) { onOpenAi() }
        }
        Spacer(Modifier.height(14.dp))

        Segmented(
            options = listOf("身体", "训练"),
            selected = if (tab == 0) "身体" else "训练",
            label = { it }
        ) { tab = if (it == "身体") 0 else 1 }

        Spacer(Modifier.height(12.dp))
        if (tab == 0) {
            BodyTab(
                s = s,
                onEditProfile = { showProfile = true },
                onAddRecord = {
                    editingRecord = null
                    showRecord = true
                },
                onEditRecord = {
                    editingRecord = it
                    showRecord = true
                },
                onDeleteRecord = { engine.deleteBodyRecord(it.id) },
                onExport = onExport,
                onOpenAi = onOpenAi,
                onOpenAiSettings = onOpenAiSettings
            )
        } else {
            TrainingTab(s = s, onOpenProfile = { showProfile = true })
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showProfile) {
        ProfileDialog(
            initial = s.bodyProfile,
            onDismiss = { showProfile = false },
            onSave = {
                engine.saveBodyProfile(it)
                showProfile = false
            }
        )
    }

    if (showRecord) {
        RecordDialog(
            initial = editingRecord,
            onDismiss = { showRecord = false },
            onDelete = editingRecord?.let { record ->
                { engine.deleteBodyRecord(record.id) }
            },
            onSave = {
                engine.saveBodyRecord(it)
                showRecord = false
            }
        )
    }
}

@Composable
private fun BodyTab(
    s: UiState,
    onEditProfile: () -> Unit,
    onAddRecord: () -> Unit,
    onEditRecord: (BodyRecord) -> Unit,
    onDeleteRecord: (BodyRecord) -> Unit,
    onExport: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    val profile = s.bodyProfile
    val records = s.bodyRecords
    val latest = records.filter { it.weightKg > 0 }.maxByOrNull { it.dateMs }
    val previous = records.filter { it.weightKg > 0 }.sortedByDescending { it.dateMs }.getOrNull(1)
    val age = BodyMetrics.ageOf(profile.birthYear, LocalDate.now().year)
    val bmi = if (latest != null) BodyMetrics.bmi(profile.heightCm, latest.weightKg) else 0.0
    val bmr = if (latest != null) BodyMetrics.bmr(profile, latest.weightKg, age) else 0.0
    val tdee = BodyMetrics.tdee(bmr, profile.activityFactor)

    if (!profile.isComplete) {
        CardBox(padding = 14) {
            Column {
                Text("完善身体档案", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "填写身高、出生年份和性别后，才能计算 BMI、基础代谢并让 AI 参考。",
                    color = GrayMuted,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton("填写档案", Modifier.fillMaxWidth(), onEditProfile)
            }
        }
        Spacer(Modifier.height(10.dp))
    } else {
        CardBox(padding = 14) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("PROFILE · 身体档案")
                    Spacer(Modifier.weight(1f))
                    TextLink("编辑", Blue) { onEditProfile() }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "${trim1(profile.heightCm)}cm · $age 岁 · ${if (profile.sex == "female") "女" else "男"}",
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "目标体重 ${if (profile.goalWeightKg > 0) trim1(profile.goalWeightKg) + "kg" else "未设置"} · " +
                        "每周 ${if (profile.weeklyGoal > 0) "${profile.weeklyGoal} 次" else "未设置"} · 活动 ${profile.activityFactor}",
                    color = GrayMuted,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (latest == null) {
        CardBox(padding = 14) {
            Column {
                Text("记录第一次体重", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("有了体重记录后，这里会显示趋势、BMI 和基础代谢。", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                SecondaryButton("＋ 记录体重", Modifier.fillMaxWidth(), onAddRecord)
            }
        }
    } else {
        CardBox(padding = 14) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("LATEST · 最新")
                    Spacer(Modifier.weight(1f))
                    TextLink("记录", Blue) { onAddRecord() }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(trim1(latest.weightKg), color = Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp)
                    Text("kg", color = GrayMuted, fontSize = 10.sp, modifier = Modifier.padding(start = 3.dp, bottom = 6.dp))
                    Spacer(Modifier.width(10.dp))
                    if (previous != null) {
                        val delta = latest.weightKg - previous.weightKg
                        Text(
                            (if (delta > 0) "+" else "") + String.format(Locale.US, "%.1f", delta) + "kg",
                            color = if (delta <= 0) Green else Amber,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (delta <= 0) GreenPale else AmberPale)
                                .border(1.dp, if (delta <= 0) GreenLine else AmberLine, RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .padding(bottom = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    buildString {
                        if (latest.bodyFatPct > 0) append("体脂 ${trim1(latest.bodyFatPct)}%   ")
                        if (bmi > 0) append("BMI ${String.format(Locale.US, "%.1f", bmi)}（${BodyMetrics.bmiLabel(bmi)}）   ")
                        if (bmr > 0) append("BMR ${bmr.toInt()} kcal")
                    }.trim().ifBlank { "只记录了体重" },
                    color = GrayText,
                    fontSize = 9.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        WeightTrendCard(records = records, goalWeight = profile.goalWeightKg)
        Spacer(Modifier.height(10.dp))
        CircumferenceCard(latest = latest, onAdd = onAddRecord)
    }

    Spacer(Modifier.height(10.dp))
    CardBox(padding = 14) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("RECORDS · 记录")
                Spacer(Modifier.weight(1f))
                TextLink("导出 CSV", Blue) { onExport() }
            }
            if (records.isEmpty()) {
                Text("还没有记录", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 8.dp))
            }
            records.take(8).forEach { record ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clickable { onEditRecord(record) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(dayText(record.dateMs), color = Ink, fontSize = 10.sp, modifier = Modifier.width(84.dp))
                    Text(
                        buildString {
                            if (record.weightKg > 0) append("${trim1(record.weightKg)}kg ")
                            if (record.bodyFatPct > 0) append("体脂${trim1(record.bodyFatPct)}% ")
                            if (record.waistCm > 0) append("腰${trim1(record.waistCm)}")
                        }.trim().ifBlank { "—" },
                        color = GrayText,
                        fontSize = 9.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "删除",
                        color = Color(0xFFDC2626),
                        fontSize = 8.sp,
                        modifier = Modifier
                            .clickable { onDeleteRecord(record) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }

    if (tdee > 0) {
        Spacer(Modifier.height(10.dp))
        CardBox(padding = 12) {
            Column {
                Text("每日消耗估算", color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(
                    "BMR ${bmr.toInt()} kcal · TDEE ${tdee.toInt()} kcal",
                    color = GrayText,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text("按 Mifflin-St Jeor 估算，不构成医疗建议", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }

    if (!s.aiConfigured) {
        Spacer(Modifier.height(10.dp))
        CardBox(padding = 12) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("想要饮食与训练建议？先配置 AI", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.weight(1f))
                TextLink("去配置", Blue) { onOpenAiSettings() }
            }
        }
    }
}

@Composable
private fun WeightTrendCard(records: List<BodyRecord>, goalWeight: Double) {
    var range by remember { mutableStateOf(30) }
    val points = remember(records, range) {
        val cutoff = System.currentTimeMillis() - range.toLong() * 24 * 3600 * 1000
        val filtered = records.filter { it.dateMs >= cutoff }
        BodyMetrics.rollingAverage(if (filtered.size >= 2) filtered else records)
    }
    CardBox(padding = 14) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("WEIGHT · 体重趋势")
                Spacer(Modifier.weight(1f))
                TextLink(if (range == 30) "30 天" else "30 天", if (range == 30) Blue else GrayMuted) { range = 30 }
                Spacer(Modifier.width(8.dp))
                TextLink(if (range == 90) "90 天" else "90 天", if (range == 90) Blue else GrayMuted) { range = 90 }
            }
            Spacer(Modifier.height(8.dp))
            if (points.size < 2) {
                Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                    Text("至少记录两次体重才能看趋势", color = GrayMuted, fontSize = 9.sp)
                }
            } else {
                WeightChart(points = points, goalWeight = goalWeight, modifier = Modifier.fillMaxWidth().height(120.dp))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("7 日均线", color = Blue, fontSize = 8.sp)
                    Spacer(Modifier.weight(1f))
                    val delta = BodyMetrics.weightDelta(points)
                    Text(
                        "区间变化 ${if (delta > 0) "+" else ""}${String.format(Locale.US, "%.1f", delta)}kg",
                        color = GrayText,
                        fontSize = 8.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun WeightChart(points: List<Pair<Long, Double>>, goalWeight: Double, modifier: Modifier) {
    Canvas(modifier) {
        val values = points.map { it.second }
        val minValue = (values.minOrNull() ?: 0.0).coerceAtMost(goalWeight.takeIf { it > 0 } ?: Double.MAX_VALUE)
        val maxValue = (values.maxOrNull() ?: 1.0)
        val low = minValue - 0.5
        val high = maxValue + 0.5
        val span = (high - low).coerceAtLeast(0.5)
        val w = size.width
        val h = size.height

        fun yOf(value: Double) = h - ((value - low) / span * h).toFloat()

        // 目标线
        if (goalWeight > 0) {
            var x = 0f
            while (x < w) {
                drawLine(
                    Amber,
                    Offset(x, yOf(goalWeight)),
                    Offset((x + 6f).coerceAtMost(w), yOf(goalWeight)),
                    strokeWidth = 1.2f
                )
                x += 11f
            }
        }

        val path = Path()
        points.forEachIndexed { index, (_, value) ->
            val x = index.toFloat() / (points.size - 1).coerceAtLeast(1) * w
            val y = yOf(value)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Blue, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        val lastX = w
        val lastY = yOf(values.last())
        drawCircle(Blue, 3.5f, Offset(lastX, lastY))
    }
}

@Composable
private fun CircumferenceCard(latest: BodyRecord, onAdd: () -> Unit) {
    CardBox(padding = 14) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("MEASURE · 围度")
                Spacer(Modifier.weight(1f))
                TextLink("记录", Blue) { onAdd() }
            }
            Spacer(Modifier.height(8.dp))
            val items = listOf(
                "腰" to latest.waistCm,
                "胸" to latest.chestCm,
                "臂" to latest.armCm,
                "腿" to latest.thighCm,
                "臀" to latest.hipCm
            )
            Row(Modifier.fillMaxWidth()) {
                items.forEach { (label, value) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (value > 0) trim1(value) else "—", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(label, color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TrainingTab(s: UiState, onOpenProfile: () -> Unit) {
    val week = remember(s.sessions, s.bodyProfile.weeklyGoal) {
        Stats.weekStats(s.sessions, target = s.bodyProfile.weeklyGoal)
    }
    val volumes = remember(s.sessions) { Stats.weeklyVolume(s.sessions, 8) }
    val kcalWeeks = remember(s.sessions, s.bodyProfile, s.bodyRecords) {
        Stats.weeklyKcal(s.sessions, s.bodyProfile, s.bodyRecords, 8)
    }
    val weekKcal = kcalWeeks.lastOrNull()?.second ?: 0
    val prs = remember(s.sessions) { Stats.prList(s.sessions) }

    CardBox(padding = 14) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("THIS WEEK · 本周")
                Spacer(Modifier.weight(1f))
                if (week.streakWeeks > 0) {
                    Text("连续 ${week.streakWeeks} 周", color = Blue, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DataStat("次数", "${week.count}", Modifier.weight(1f))
                DataStat("时长", Stats.formatShort(week.totalMs), Modifier.weight(1f))
                DataStat("容量", if (week.volumeKg > 0) "${week.volumeKg.toInt()}" else "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DataStat("消耗", if (weekKcal > 0) "$weekKcal kcal" else "—", Modifier.weight(1f))
                DataStat("平均心率", if (week.avgHr > 0) "${week.avgHr}" else "—", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            if (week.target > 0) {
                Text("每周目标 ${week.count} / ${week.target} 次", color = GrayMuted, fontSize = 9.sp)
                Spacer(Modifier.height(5.dp))
                val fraction = (week.count.toFloat() / week.target).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFEDEFF2))) {
                    Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Blue))
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("还没有设置每周训练目标", color = GrayMuted, fontSize = 9.sp)
                    Spacer(Modifier.weight(1f))
                    TextLink("设置", Blue) { onOpenProfile() }
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    CardBox(padding = 14) {
        Column {
            Kicker("VOLUME · 近 8 周容量")
            Spacer(Modifier.height(10.dp))
            VolumeBars(volumes)
        }
    }

    Spacer(Modifier.height(10.dp))
    CardBox(padding = 14) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("ENERGY · 近 8 周消耗")
                Spacer(Modifier.weight(1f))
                Text("按心率估算", color = GrayMuted, fontSize = 8.sp)
            }
            Spacer(Modifier.height(10.dp))
            if (kcalWeeks.any { it.second > 0 }) {
                VolumeBars(kcalWeeks.map { it.first to it.second.toDouble() })
                Text("基于心率估算；力量训练含休息时可能有偏差", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 8.dp))
            } else {
                Text("完善身体档案、记录体重并连接手环后，这里会显示每周消耗", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    CardBox(padding = 14) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("PR · 个人最佳")
                Spacer(Modifier.weight(1f))
                Text("估算 1RM", color = GrayMuted, fontSize = 8.sp)
            }
            if (prs.isEmpty()) {
                Text("还没有重量数据", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 8.dp))
            }
            prs.take(5).forEach { pr ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(pr.name, color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${trim1(pr.bestWeightKg)}kg × ${pr.bestReps}", color = GrayText, fontSize = 9.sp)
                    Spacer(Modifier.width(10.dp))
                    Text("${pr.estimated1RmKg.toInt()}kg", color = Blue, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Text(dayText(pr.dateMs).takeLast(5), color = GrayMuted, fontSize = 8.sp)
                }
            }
            if (prs.isNotEmpty()) {
                Text("旧记录没有实际重量时按计划目标估算", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun DataStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(label, color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun VolumeBars(values: List<Pair<String, Double>>) {
    val max = (values.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        values.forEach { (_, volume) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(70.dp).width(16.dp), contentAlignment = Alignment.BottomCenter) {
                    val fraction = (volume / max).toFloat().coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .width(16.dp)
                            .height((70 * fraction).dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(BlueSoft)
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ dialogs

@Composable
private fun ProfileDialog(initial: BodyProfile, onDismiss: () -> Unit, onSave: (BodyProfile) -> Unit) {
    var height by remember { mutableStateOf(if (initial.heightCm > 0) trim1(initial.heightCm) else "") }
    var birthYear by remember { mutableStateOf(if (initial.birthYear > 0) initial.birthYear.toString() else "") }
    var sex by remember { mutableStateOf(if (initial.sex == "female") "女" else "男") }
    var activity by remember { mutableStateOf(initial.activityFactor) }
    var goalWeight by remember { mutableStateOf(if (initial.goalWeightKg > 0) trim1(initial.goalWeightKg) else "") }
    var weeklyGoal by remember { mutableStateOf(initial.weeklyGoal) }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("身体档案", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = height,
                        onValueChange = { height = sanitizeDecimal(it).take(5) },
                        label = { Text("身高 cm", fontSize = 9.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                    OutlinedTextField(
                        value = birthYear,
                        onValueChange = { birthYear = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("出生年份", fontSize = 9.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Kicker("性别")
                Spacer(Modifier.height(5.dp))
                Segmented(options = listOf("男", "女"), selected = sex, label = { it }) { sex = it }
                Spacer(Modifier.height(10.dp))
                Kicker("活动水平")
                Spacer(Modifier.height(5.dp))
                Segmented(
                    options = listOf(1.2, 1.375, 1.55, 1.725),
                    selected = activity,
                    label = {
                        when (it) {
                            1.2 -> "少动"
                            1.375 -> "轻动"
                            1.55 -> "中动"
                            else -> "高动"
                        }
                    }
                ) { activity = it }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = goalWeight,
                        onValueChange = { goalWeight = sanitizeDecimal(it).take(5) },
                        label = { Text("目标体重 kg", fontSize = 9.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                    OutlinedTextField(
                        value = if (weeklyGoal == 0) "" else weeklyGoal.toString(),
                        onValueChange = { weeklyGoal = (it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0).coerceIn(0, 7) },
                        label = { Text("每周目标次数", fontSize = 9.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                }
                if (error.isNotEmpty()) {
                    Text(error, color = Color(0xFFDC2626), fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = height.toDoubleOrNull() ?: 0.0
                val y = birthYear.toIntOrNull() ?: 0
                val g = goalWeight.toDoubleOrNull() ?: 0.0
                when {
                    h !in 100.0..250.0 -> error = "身高应在 100–250cm"
                    y !in 1900..LocalDate.now().year -> error = "出生年份不正确"
                    g > 0 && g !in 30.0..300.0 -> error = "目标体重应在 30–300kg"
                    else -> onSave(
                        initial.copy(
                            heightCm = h,
                            birthYear = y,
                            sex = if (sex == "女") "female" else "male",
                            activityFactor = activity,
                            goalWeightKg = g,
                            weeklyGoal = weeklyGoal
                        )
                    )
                }
            }) { Text("保存", color = Blue) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = GrayText) } },
        containerColor = Paper
    )
}

@Composable
private fun RecordDialog(
    initial: BodyRecord?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (BodyRecord) -> Unit
) {
    var dateText by remember {
        mutableStateOf(initial?.let { dayText(it.dateMs) } ?: LocalDate.now().toString())
    }
    var weight by remember { mutableStateOf(initial?.weightKg?.takeIf { it > 0 }?.let { trim1(it) } ?: "") }
    var fat by remember { mutableStateOf(initial?.bodyFatPct?.takeIf { it > 0 }?.let { trim1(it) } ?: "") }
    var waist by remember { mutableStateOf(initial?.waistCm?.takeIf { it > 0 }?.let { trim1(it) } ?: "") }
    var chest by remember { mutableStateOf(initial?.chestCm?.takeIf { it > 0 }?.let { trim1(it) } ?: "") }
    var arm by remember { mutableStateOf(initial?.armCm?.takeIf { it > 0 }?.let { trim1(it) } ?: "") }
    var thigh by remember { mutableStateOf(initial?.thighCm?.takeIf { it > 0 }?.let { trim1(it) } ?: "") }
    var hip by remember { mutableStateOf(initial?.hipCm?.takeIf { it > 0 }?.let { trim1(it) } ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "记录身体数据" else "编辑记录", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it.take(10) },
                    label = { Text("日期 yyyy-MM-dd", fontSize = 9.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumBox("体重 kg", weight) { weight = it }
                    NumBox("体脂 %", fat) { fat = it }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumBox("腰 cm", waist) { waist = it }
                    NumBox("胸 cm", chest) { chest = it }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumBox("臂 cm", arm) { arm = it }
                    NumBox("腿 cm", thigh) { thigh = it }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumBox("臀 cm", hip) { hip = it }
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(40) },
                    label = { Text("备注（可选）", fontSize = 9.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                )
                if (error.isNotEmpty()) {
                    Text(error, color = Color(0xFFDC2626), fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val date = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                val w = weight.toDoubleOrNull() ?: 0.0
                val f = fat.toDoubleOrNull() ?: 0.0
                when {
                    date == null -> error = "日期格式应为 yyyy-MM-dd"
                    w > 0 && w !in 30.0..300.0 -> error = "体重应在 30–300kg"
                    f > 0 && f !in 1.0..70.0 -> error = "体脂应在 1–70%"
                    w <= 0 && f <= 0 && waist.toDoubleOrNull().let { it == null || it <= 0 } ->
                        error = "至少填写体重、体脂或一个围度"
                    else -> onSave(
                        BodyRecord(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            dateMs = date.atStartOfDay(Stats.zone).toInstant().toEpochMilli(),
                            weightKg = w,
                            bodyFatPct = f,
                            waistCm = waist.toDoubleOrNull() ?: 0.0,
                            chestCm = chest.toDoubleOrNull() ?: 0.0,
                            armCm = arm.toDoubleOrNull() ?: 0.0,
                            thighCm = thigh.toDoubleOrNull() ?: 0.0,
                            hipCm = hip.toDoubleOrNull() ?: 0.0,
                            note = note.trim()
                        )
                    )
                }
            }) { Text("保存", color = Blue) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { onDelete(); onDismiss() }) { Text("删除", color = Color(0xFFDC2626)) }
                }
                TextButton(onClick = onDismiss) { Text("取消", color = GrayText) }
            }
        },
        containerColor = Paper
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NumBox(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValue(sanitizeDecimal(it).take(5)) },
        label = { Text(label, fontSize = 9.sp) },
        singleLine = true,
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(10.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
    )
}

private fun trim1(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)

private fun dayText(ms: Long): String {
    val date = Instant.ofEpochMilli(ms).atZone(Stats.zone).toLocalDate()
    return "%04d-%02d-%02d".format(date.year, date.monthValue, date.dayOfMonth)
}
