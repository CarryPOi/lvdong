package com.lvdong.fit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.core.Zone
import com.lvdong.fit.data.Engine
import com.lvdong.fit.data.UiState
import com.lvdong.fit.ble.BleState

enum class MainTab(val label: String) {
    TRAIN("训练"),
    HISTORY("历史"),
    SETTINGS("设置")
}

@Composable
fun LvdongRoot(engine: Engine, onExportCsv: (String, String) -> Unit) {
    val s by engine.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(MainTab.TRAIN) }
    var detail by remember { mutableStateOf<Session?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(BgColor)
            .statusBarsPadding()
    ) {
        TopHeader(s)
        Box(Modifier.weight(1f)) {
            when {
                detail != null -> DetailScreen(
                    session = detail!!,
                    onBack = { detail = null },
                    onExport = {
                        onExportCsv("律动-${formatTime(it.startedAtMs)}.csv", engine.sessionCsv(it))
                    },
                    onDelete = {
                        engine.deleteSession(it.id)
                        detail = null
                    }
                )

                tab == MainTab.TRAIN -> TrainScreen(s, engine) { showPicker = true }
                tab == MainTab.HISTORY -> HistoryScreen(
                    sessions = s.sessions,
                    onOpen = { detail = it },
                    onExportAll = {
                        onExportCsv("律动-全部训练.csv", engine.allSessionsCsv())
                    }
                )

                else -> SettingsScreen(s, engine) {
                    onExportCsv("律动-全部训练.csv", engine.allSessionsCsv())
                }
            }
        }
        BottomBar(tab) {
            tab = it
            detail = null
        }
    }

    if (showPicker) {
        ExercisePickerDialog(
            exercises = s.exercises,
            currentId = s.exerciseId,
            onDismiss = { showPicker = false },
            onPick = {
                engine.pickExercise(it.id)
                showPicker = false
            }
        )
    }
}

@Composable
private fun TopHeader(s: UiState) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("律动", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("LVDONG · 小米手环9 训练监测", color = TextMuted, fontSize = 10.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(s.clock, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (s.serviceConnected) AccentColor else DangerColor)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (s.serviceConnected) "手环通道正常" else "手环通道未连接",
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun BottomBar(current: MainTab, onSelect: (MainTab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(CardColor2)
            .navigationBarsPadding()
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MainTab.entries.forEach { t ->
            val selected = t == current
            Box(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) AccentColor.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(t) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    t.label,
                    color = if (selected) AccentColor else TextMuted,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 训练页

@Composable
private fun TrainScreen(s: UiState, engine: Engine, onPickExercise: () -> Unit) {
    val scroll = rememberScrollState()
    // 开始/结束训练时卡片顺序会切换，滚回顶部避免内容被裁切
    LaunchedEffect(s.sessionActive) { scroll.scrollTo(0) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 14.dp)
    ) {
        if (s.error != null) {
            ErrorCard(s.error) { engine.clearError() }
        }

        // 训练中把训练台放最上面，保证「记录/暂停/结束」首屏可见；空闲时先看连接状态
        if (s.sessionActive) {
            TrainingCard(s, engine, onPickExercise)
            Spacer(Modifier.height(12.dp))
            ConnectionCard(s, engine)
        } else {
            ConnectionCard(s, engine)
            Spacer(Modifier.height(12.dp))
            TrainingCard(s, engine, onPickExercise)
        }
        if (s.lastSummary != null && !s.sessionActive) {
            Spacer(Modifier.height(12.dp))
            SectionCard {
                Text("上次训练", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatCell("时长", formatDuration(s.lastSummary!!.durationMs))
                    StatCell("平均", "${s.lastSummary!!.avgHr}", "BPM")
                    StatCell("最高", "${s.lastSummary!!.maxHr}", "BPM")
                    StatCell("组数", "${s.lastSummary!!.sets}")
                }
                Spacer(Modifier.height(8.dp))
                Text("明细已保存到「历史」，可查看曲线与导出 CSV", color = TextMuted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ErrorCard(message: String, onDismiss: () -> Unit) {
    SectionCard(Modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("!", color = DangerColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(message, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onDismiss) { Text("知道了", color = InfoColor, fontSize = 12.sp) }
    }
}

@Composable
private fun ConnectionCard(s: UiState, engine: Engine) {
    SectionCard {
        Text("设备与心率", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(s.serviceConnected)
            Spacer(Modifier.width(6.dp))
            val node = s.node
            Text(
                if (node != null) "手环：${node.name.ifBlank { node.id }}" else "手环：未发现已连接设备",
                color = TextPrimary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            when (s.wearAppInstalled) {
                true -> "手环快应用「律动」已安装"
                false -> "手环快应用未安装（请按安装说明侧载 rpk）"
                null -> "手环快应用状态未知"
            },
            color = TextMuted,
            fontSize = 10.sp
        )

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(s.hr > 0)
            Spacer(Modifier.width(6.dp))
            Text("心率来源：${s.hrSource}", color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(bleStateText(s.bleState), color = TextMuted, fontSize = 10.sp)
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { engine.refreshWearable() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("刷新手环", fontSize = 12.sp) }
            OutlinedButton(
                onClick = { engine.launchWearApp() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("打开手环界面", fontSize = 12.sp) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { engine.startScan(false) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("扫描心率广播", fontSize = 12.sp) }
            OutlinedButton(
                onClick = { engine.startScan(true) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("全量扫描", fontSize = 12.sp) }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("演示模式（无手环也能看图表）", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = s.demo, onCheckedChange = { engine.setDemo(it) })
        }

        if (s.devices.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("发现的心率设备（点按连接）", color = TextMuted, fontSize = 10.sp)
            s.devices.forEach { d ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { engine.connectHr(d.address) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(d.name.ifBlank { "未命名设备" }, color = TextPrimary, fontSize = 12.sp)
                        Text(d.address, color = TextMuted, fontSize = 9.sp)
                    }
                    Text(
                        if (d.hasHeartRateService) "心率服务 ✓" else "RSSI ${d.rssi}",
                        color = if (d.hasHeartRateService) AccentColor else TextMuted,
                        fontSize = 9.sp
                    )
                }
            }
        }
        Text(
            "提示：手环需在「设置」里开启心率广播；连接由小米运动健康负责，本 App 不抢占配对。",
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun TrainingCard(s: UiState, engine: Engine, onPickExercise: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (s.hr > 0) "${s.hr}" else "--",
                color = if (s.hr > 0) zoneColor(s.zone) else TextMuted,
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold
            )
            Text(" BPM", color = TextMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(s.zone.label, color = zoneColor(s.zone), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        !s.sessionActive -> "未开始"
                        s.paused -> "已暂停"
                        else -> "训练中"
                    },
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }
        if (s.hrHistory.size >= 2) {
            HrSparkline(s.hrHistory, zoneColor(s.zone))
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatCell("动作", s.exerciseName)
            StatCell("已完成", "${s.setIndex}", "组")
            StatCell("时长", formatDuration(s.elapsedMs))
        }
        if (s.restLeftMs > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "组间休息 ${formatShortDuration(s.restLeftMs)}",
                color = InfoColor,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(14.dp))
        if (!s.sessionActive) {
            Button(
                onClick = { engine.startSession(s.exerciseId) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentColor, contentColor = Color(0xFF06121F))
            ) { Text("开始训练", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        } else {
            Button(
                onClick = { engine.recordSet() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentColor, contentColor = Color(0xFF06121F))
            ) { Text("记录一组", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { engine.undoSet() }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("撤销", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onPickExercise, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("换动作", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { engine.setPaused(!s.paused) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(if (s.paused) "继续" else "暂停", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { engine.endSession() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerColor)
            ) { Text("结束训练", fontSize = 13.sp) }
        }

        if (s.liveSets.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("本次记录", color = TextMuted, fontSize = 10.sp)
            s.liveSets.reversed().take(6).forEach { set ->
                SetRow(set)
            }
        }
    }
}

@Composable
private fun SetRow(set: SetRecord) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("第 ${set.index} 组", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(56.dp))
        Text(set.exerciseName, color = TextPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text(
            if (set.avgHr > 0) "均 ${set.avgHr} / 峰 ${set.maxHr}" else "无心率",
            color = if (set.avgHr > 0) TextSecondary else TextMuted,
            fontSize = 10.sp
        )
        Spacer(Modifier.width(8.dp))
        Text(formatShortDuration(set.durationMs), color = TextMuted, fontSize = 10.sp)
    }
}

private fun bleStateText(state: BleState): String = when (state) {
    BleState.Idle -> "未连接"
    BleState.Scanning -> "扫描中…"
    is BleState.Connecting -> "连接中…"
    BleState.Connected -> "已连接"
    is BleState.Failed -> "异常"
}

@Composable
private fun StatusDot(ok: Boolean) {
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (ok) AccentColor else DangerColor)
    )
}

// ---------------------------------------------------------------- 历史

@Composable
private fun HistoryScreen(
    sessions: List<Session>,
    onOpen: (Session) -> Unit,
    onExportAll: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("训练历史", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onExportAll) { Text("导出全部 CSV", color = InfoColor, fontSize = 11.sp) }
        }
        if (sessions.isEmpty()) {
            SectionCard {
                Text("还没有训练记录", color = TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Text("在「训练」页点开始训练，或打开演示模式体验。", color = TextMuted, fontSize = 11.sp)
            }
        } else {
            sessions.forEach { session ->
                SectionCard(Modifier.padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(formatTime(session.startedAtMs), color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${session.sets.size} 组 · ${session.exerciseCount} 个动作",
                                color = TextMuted,
                                fontSize = 10.sp
                            )
                        }
                        Text(formatDuration(session.elapsedMs), color = AccentColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        StatCell("平均", "${session.avgHr}", "BPM")
                        StatCell("最高", "${session.peakHr}", "BPM")
                        StatCell("采样", "${session.hr.size}", "点")
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "查看曲线与明细 →",
                        color = InfoColor,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(session) }
                            .padding(vertical = 6.dp),
                        textAlign = TextAlign.End
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

// ---------------------------------------------------------------- 详情

@Composable
private fun DetailScreen(
    session: Session,
    onBack: () -> Unit,
    onExport: (Session) -> Unit,
    onDelete: (Session) -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 返回", color = InfoColor, fontSize = 12.sp) }
            Text(
                formatTime(session.startedAtMs),
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            TextButton(onClick = { onExport(session) }) { Text("导出", color = InfoColor, fontSize = 12.sp) }
        }

        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatCell("时长", formatDuration(session.elapsedMs))
                StatCell("平均", "${session.avgHr}", "BPM")
                StatCell("最高", "${session.peakHr}", "BPM")
                StatCell("组数", "${session.sets.size}")
            }
            Spacer(Modifier.height(12.dp))
            HrSessionChart(session)
            Spacer(Modifier.height(12.dp))
            Text("心率区间分布", color = TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            ZoneDistributionBar(Zone.distribution(session.hr, session.maxHr))
        }

        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("动作汇总", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            session.byExercise().forEach { agg ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(agg.exerciseName, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("${agg.sets} 组", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.width(56.dp))
                    Text("均 ${agg.avgHr} / 峰 ${agg.maxHr}", color = TextMuted, fontSize = 10.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("每组明细", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            if (session.sets.isEmpty()) {
                Text("本次没有记录组数", color = TextMuted, fontSize = 11.sp)
            } else {
                session.sets.forEach { SetRow(it) }
            }
        }

        Spacer(Modifier.height(16.dp))
        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Text("删除这条记录", color = DangerColor, fontSize = 12.sp)
        }
        Spacer(Modifier.height(20.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除训练记录") },
            text = { Text("删除后不可恢复，确定吗？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(session)
                }) { Text("删除", color = DangerColor) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            }
        )
    }
}

// ---------------------------------------------------------------- 设置

@Composable
private fun SettingsScreen(s: UiState, engine: Engine, onExportAll: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
    ) {
        SectionCard(Modifier.padding(vertical = 4.dp)) {
            Text("心率区间", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("最大心率 ${s.maxHr} BPM", color = TextPrimary, fontSize = 13.sp)
            Slider(
                value = s.maxHr.toFloat(),
                onValueChange = { engine.setMaxHr(it.toInt()) },
                valueRange = 120f..220f
            )
            Text(
                "参考：Tanaka 公式 208 - 0.7 × 年龄。区间按最大心率的 60/70/80/90% 划分。",
                color = TextMuted,
                fontSize = 9.sp
            )
        }

        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("组间休息", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(60, 90, 120, 180).forEach { sec ->
                    OutlinedButton(
                        onClick = { engine.setRestSeconds(sec) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (s.restSeconds == sec) AccentColor else TextSecondary
                        )
                    ) { Text("${sec}s", fontSize = 11.sp) }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("动作库", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { showAdd = true }) { Text("+ 添加", color = InfoColor, fontSize = 11.sp) }
            }
            s.exercises.forEach { ex ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ex.name, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        engine.setExercises(s.exercises.filterNot { it.id == ex.id })
                    }) { Text("删除", color = TextMuted, fontSize = 10.sp) }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("数据", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onExportAll) { Text("导出全部训练 CSV", color = InfoColor, fontSize = 12.sp) }
            TextButton(onClick = { confirmClear = true }) { Text("清空所有训练记录", color = DangerColor, fontSize = 12.sp) }
        }

        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("安装与使用", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "1. 手机安装本 APK，安装并登录「小米运动健康」，与手环配对。\n" +
                    "2. 手环「设置 → 心率广播」打开。\n" +
                    "3. 手环安装 com.lvdong.fit.rpk（小米运动健康 → 我的 → 关于 → Debug → 第三方应用 → Install third app）。\n" +
                    "4. 本 App 连接心率广播后，打开手环「律动」即可开始。\n" +
                    "注意：APK 与 rpk 必须同包名、同签名，否则手环与手机无法通信。",
                color = TextMuted,
                fontSize = 10.sp
            )
            Spacer(Modifier.height(8.dp))
            Text("版本 1.0.0 · 协议 v1 · 时间固定北京时间", color = TextMuted, fontSize = 9.sp)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空训练记录") },
            text = { Text("将删除全部训练历史，不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    engine.clearSessions()
                }) { Text("清空", color = DangerColor) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            }
        )
    }

    if (showAdd) {
        AddExerciseDialog(
            onDismiss = { showAdd = false },
            onAdd = { name ->
                engine.setExercises(s.exercises + Exercise("custom_${System.currentTimeMillis()}", name))
                showAdd = false
            }
        )
    }
}

@Composable
private fun AddExerciseDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加动作") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("动作名称") }
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onAdd(text.trim()) }) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun ExercisePickerDialog(
    exercises: List<Exercise>,
    currentId: String,
    onDismiss: () -> Unit,
    onPick: (Exercise) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择训练动作") },
        text = {
            Column {
                exercises.forEach { ex ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(ex) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            ex.name,
                            color = if (ex.id == currentId) AccentColor else TextPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (ex.id == currentId) Text("当前", color = AccentColor, fontSize = 10.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
