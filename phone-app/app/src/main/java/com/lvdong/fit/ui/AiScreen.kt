package com.lvdong.fit.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lvdong.fit.ai.AiAdvice
import com.lvdong.fit.ai.AiMode
import com.lvdong.fit.ai.AiPlanBatch
import com.lvdong.fit.ai.AiPlanInput
import com.lvdong.fit.ai.AiRepository
import com.lvdong.fit.ai.AiUiState
import com.lvdong.fit.ai.ChatMessage
import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.ScheduleDraft
import com.lvdong.fit.core.ScheduleRules
import com.lvdong.fit.data.Engine
import com.lvdong.fit.data.Stats

/** AI 页面请求：模式 + 可选训练 id。 */
data class AiRequest(val mode: AiMode, val sessionId: String? = null)

@Composable
internal fun AiScreen(
    engine: Engine,
    request: AiRequest,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaved: (Plan, Int) -> Unit
) {
    val s by engine.state.collectAsStateWithLifecycle()
    val repo = remember { AiRepository.get() }
    val aiState by repo.state.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()

    val configured = remember(aiState) { repo.isConfigured() }
    val consent = s.aiConsent

    // 离开 AI 页时清掉上一次的请求状态，避免把上一次的分析结果写进另一次训练
    DisposableEffect(request) {
        onDispose { repo.reset() }
    }

    val title = when (request.mode) {
        AiMode.PLAN -> "AI 制定计划"
        AiMode.ANALYSIS -> "AI 训练分析"
        AiMode.ADVICE -> "AI 建议"
        AiMode.CHAT -> "AI 教练"
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", color = GrayText, fontSize = 11.sp, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.weight(1f))
            TextLink("AI 设置", Blue) { onOpenSettings() }
        }
        Spacer(Modifier.height(6.dp))
        Kicker("AI COACH · 实验性")
        Text(title, color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, modifier = Modifier.padding(top = 5.dp))

        Spacer(Modifier.height(12.dp))

        if (!configured) {
            CardBox(padding = 14) {
                Column {
                    Text("还没有配置 AI 服务", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "支持 OpenAI、DeepSeek、Kimi 和任意 OpenAI 兼容接口，Key 只存在本机。",
                        color = GrayMuted,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("去配置", background = Blue) { onOpenSettings() }
                }
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        if (!consent) {
            CardBox(padding = 14) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("需要授权读取数据", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "推荐开启",
                            color = Green,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(GreenPale)
                                .border(1.dp, GreenLine, RoundedCornerShape(999.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        "开启后 AI 才能结合你的训练记录、身体数据和周计划给出针对性建议。只发送摘要，不发送原始心率采样和设备信息，可随时在设置里关闭。",
                        color = GrayMuted,
                        fontSize = 9.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("允许读取并发送", color = Ink, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        Switch(checked = consent, onCheckedChange = { engine.setAiConsent(it) })
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            return@Column
        }

        when (request.mode) {
            AiMode.PLAN -> PlanSection(engine, aiState, onSaved = onSaved)
            AiMode.ANALYSIS -> AnalysisSection(engine, request.sessionId, aiState, onOpenSettings)
            AiMode.ADVICE -> AdviceSection(engine, aiState)
            AiMode.CHAT -> ChatSection(engine, aiState)
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ------------------------------------------------------------------ 建计划

@Composable
private fun PlanSection(engine: Engine, aiState: AiUiState, onSaved: (Plan, Int) -> Unit) {
    val s by engine.state.collectAsStateWithLifecycle()
    val repo = remember { AiRepository.get() }
    var goal by remember { mutableStateOf("增肌") }
    var days by remember { mutableStateOf(setOf(1, 3, 5)) }
    var startTime by remember { mutableStateOf("19:00") }
    var duration by remember { mutableStateOf("60") }
    var equipment by remember { mutableStateOf("健身房") }
    var level by remember { mutableStateOf("中级") }
    var note by remember { mutableStateOf("") }
    var planCount by remember { mutableStateOf(1) }

    val batch = (aiState as? AiUiState.PlanReady)?.batch

    if (batch == null) {
        CardBox(padding = 14) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("目标")
                    Spacer(Modifier.weight(1f))
                    Text("计划套数", color = GrayMuted, fontSize = 8.sp)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OptionChips(listOf("增肌", "减脂", "力量", "耐力", "保持"), goal) { goal = it }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..6).forEach { count ->
                        val active = count == planCount
                        Box(
                            Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) BluePale else Paper)
                                .border(1.dp, if (active) BlueSoft else Line, RoundedCornerShape(9.dp))
                                .clickable { planCount = count }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${count} 套",
                                color = if (active) Blue else GrayText,
                                fontSize = 9.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                Text(
                    when (planCount) {
                        1 -> "生成 1 个计划"
                        2 -> "生成 2 个独立计划（例如 上肢 / 下肢）"
                        3 -> "生成 3 个独立计划（例如 推 / 拉 / 腿）"
                        else -> "生成 $planCount 个独立计划"
                    },
                    color = GrayMuted,
                    fontSize = 8.sp,
                    modifier = Modifier.padding(top = 5.dp)
                )
                Spacer(Modifier.height(12.dp))
                Kicker("每周训练日")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { day ->
                        val active = day in days
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) BluePale else Paper)
                                .border(1.dp, if (active) BlueSoft else Line, RoundedCornerShape(9.dp))
                                .clickable { days = if (active) days - day else days + day },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(ScheduleRules.DAY_LABELS[day - 1].takeLast(1), color = if (active) Blue else GrayText, fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                if (planCount > 1 && days.isNotEmpty()) {
                    Text("多个计划会把这些训练日平均分配，每天只排一套", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Kicker("开始时间")
                        Spacer(Modifier.height(5.dp))
                        OutlinedTextField(
                            value = startTime,
                            onValueChange = { startTime = it.take(5) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Kicker("单次时长")
                        Spacer(Modifier.height(5.dp))
                        OutlinedTextField(
                            value = duration,
                            onValueChange = { duration = it.filter { c -> c.isDigit() }.take(3) },
                            singleLine = true,
                            suffix = { Text("分钟", fontSize = 9.sp, color = GrayMuted) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Kicker("器械")
                Spacer(Modifier.height(6.dp))
                OptionChips(listOf("健身房", "哑铃", "自重", "其他"), equipment) { equipment = it }
                Spacer(Modifier.height(12.dp))
                Kicker("经验")
                Spacer(Modifier.height(6.dp))
                OptionChips(listOf("新手", "中级", "进阶"), level) { level = it }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("具体需求")
                    Spacer(Modifier.weight(1f))
                    Text("${note.length}/600", color = GrayMuted, fontSize = 8.sp)
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(600) },
                    minLines = 3,
                    maxLines = 8,
                    placeholder = { Text("例如：推拉腿三分化，每周一三五晚上 7 点，每次 1 小时，膝盖不适不要跳跃。", fontSize = 10.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                )
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    if (aiState is AiUiState.Working) "生成中…" else "生成计划并排期 →",
                    background = Blue
                ) {
                    if (aiState !is AiUiState.Working) {
                        repo.generatePlan(
                            input = AiPlanInput(
                                goal = goal,
                                days = days.sorted(),
                                startTime = startTime.takeIf { it.isNotBlank() },
                                durationMin = duration.toIntOrNull()?.coerceIn(10, 180) ?: 60,
                                equipment = equipment,
                                level = level,
                                note = note,
                                planCount = planCount
                            ),
                            userData = engine.coachSnapshot(),
                            availableExercises = s.exercises,
                            existingSchedule = s.schedules
                        )
                    }
                }
                AiStateHint(aiState)
            }
        }
        return
    }

    PlanBatchPreview(
        engine = engine,
        batch = batch,
        working = aiState is AiUiState.Working,
        onRegenerate = { repo.reset() },
        onSaved = onSaved
    )
}

@Composable
private fun PlanBatchPreview(
    engine: Engine,
    batch: AiPlanBatch,
    working: Boolean,
    onRegenerate: () -> Unit,
    onSaved: (Plan, Int) -> Unit
) {
    var planSelected by remember(batch) { mutableStateOf(batch.plans.indices.toSet()) }
    var draftSelected by remember(batch) {
        mutableStateOf(
            batch.plans.flatMapIndexed { planIndex, result ->
                result.drafts.indices.map { setIndex -> planIndex to setIndex }
            }.toSet()
        )
    }

    val totalDrafts = batch.plans.sumOf { it.drafts.size }
    val chosenPlans = batch.plans.filterIndexed { index, _ -> index in planSelected }
    val chosenDrafts = batch.plans.flatMapIndexed { planIndex, result ->
        if (planIndex !in planSelected) emptyList()
        else result.drafts.filterIndexed { setIndex, _ -> (planIndex to setIndex) in draftSelected }
    }

    CardBox(padding = 14) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Kicker("AI 生成结果")
                Spacer(Modifier.weight(1f))
                Text(
                    "共 ${batch.plans.size} 套 · ${totalDrafts} 个时段",
                    color = GrayMuted,
                    fontSize = 8.sp
                )
            }
            if (batch.plans.size > 1) {
                Text(
                    "每套是独立计划，可单独取消；取消后不会保存该套。",
                    color = GrayMuted,
                    fontSize = 8.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }

    if (batch.warnings.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        WarningList(batch.warnings)
    }

    batch.plans.forEachIndexed { planIndex, result ->
        val included = planIndex in planSelected
        Spacer(Modifier.height(10.dp))
        CardBox(padding = 14) {
            Column {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        planSelected = if (included) planSelected - planIndex else planSelected + planIndex
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CheckBox(checked = included)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${planIndex + 1}. ${result.plan.name}",
                            color = if (included) Ink else GrayMuted,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${result.plan.exercises.size} 个动作 · ${result.plan.totalSets} 组 · 默认休息 ${result.plan.defaultRestSeconds}s",
                            color = GrayMuted,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Text(
                        if (included) "保存" else "已取消",
                        color = if (included) Blue else GrayMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(8.dp))
                result.plan.exercises.forEach { exercise ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            exercise.name,
                            color = if (included) Ink else GrayMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${exercise.sets.size} 组 · " + (exercise.sets.firstOrNull()?.targetText() ?: ""),
                            color = GrayText,
                            fontSize = 9.sp
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("周安排", color = GrayMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                if (result.drafts.isEmpty()) {
                    Text("未安排，可保存后手动加时段", color = GrayMuted, fontSize = 9.sp)
                }
                result.drafts.forEachIndexed { setIndex, draft ->
                    val checked = included && (planIndex to setIndex) in draftSelected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clickable(enabled = included) {
                                draftSelected = if ((planIndex to setIndex) in draftSelected) {
                                    draftSelected - (planIndex to setIndex)
                                } else {
                                    draftSelected + (planIndex to setIndex)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CheckBox(checked = checked)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            ScheduleRules.dayLabel(draft.dayOfWeek) + "  " + draftText(draft),
                            color = if (included) Ink else GrayMuted,
                            fontSize = 10.sp
                        )
                    }
                }

                if (result.warnings.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    result.warnings.forEach { warning ->
                        Text(
                            warning,
                            color = Amber,
                            fontSize = 8.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(AmberPale)
                                .border(1.dp, AmberLine, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    val planCount = chosenPlans.size
    val draftCount = chosenDrafts.size
    PrimaryButton(
        when {
            planCount == 0 -> "请至少选择一套计划"
            draftCount == 0 -> "仅保存 $planCount 个计划"
            else -> "保存 $planCount 个计划并安排 $draftCount 个时段"
        },
        background = if (planCount == 0) GrayMuted else Blue
    ) {
        if (planCount > 0) {
            engine.savePlansAndSchedules(
                plans = chosenPlans.map { it.plan },
                draftsPerPlan = batch.plans.mapIndexedNotNull { index, result ->
                    if (index in planSelected) {
                        result.drafts.filterIndexed { setIndex, _ -> (index to setIndex) in draftSelected }
                    } else {
                        null
                    }
                }
            )
            onSaved(chosenPlans.first().plan, draftCount)
        }
    }
    Spacer(Modifier.height(8.dp))
    SecondaryButton(if (working) "生成中…" else "重新生成", Modifier.fillMaxWidth(), onRegenerate)
}

@Composable
private fun CheckBox(checked: Boolean) {
    Box(
        Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (checked) Blue else Paper)
            .border(1.dp, if (checked) Blue else Color(0xFFCBD5E1), RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Text("✓", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WarningList(warnings: List<String>) {
    CardBox(padding = 10) {
        Column {
            warnings.forEach { warning ->
                Text(
                    warning,
                    color = Amber,
                    fontSize = 8.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

private fun draftText(draft: ScheduleDraft): String = when {
    draft.startMinute != null && draft.endMinute != null ->
        "${ScheduleRules.clock(draft.startMinute)}–${ScheduleRules.clock(draft.endMinute)}"
    draft.startMinute != null -> "${ScheduleRules.clock(draft.startMinute)} 起"
    draft.endMinute != null -> "至 ${ScheduleRules.clock(draft.endMinute)}"
    else -> "不限时间"
}

// ------------------------------------------------------------------ 分析

@Composable
private fun AnalysisSection(engine: Engine, sessionId: String?, aiState: AiUiState, onOpenSettings: () -> Unit) {
    val repo = remember { AiRepository.get() }
    val session by remember(sessionId) {
        androidx.compose.runtime.derivedStateOf { engine.state.value.sessions.firstOrNull { it.id == sessionId } }
    }

    LaunchedEffect(sessionId) {
        if (sessionId != null && session != null && aiState is AiUiState.Idle) {
            repo.analyze(engine.coachSnapshot(sessionId))
        }
    }

    if (session == null) {
        Text("找不到这次训练记录", color = GrayMuted, fontSize = 10.sp)
        return
    }

    CardBox(padding = 14) {
        Column {
            Text(session!!.planName.ifBlank { "自由训练" }, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                "${formatTime(session!!.startedAtMs)} · ${session!!.sets.size} 组 · " +
                    (if (session!!.hasWeightData) "${session!!.totalVolumeKg.toInt()}kg · " else "") +
                    "均 ${session!!.avgHr}",
                color = GrayMuted,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    when (aiState) {
        is AiUiState.Working -> WorkingCard("正在分析这次训练…")
        is AiUiState.Failed -> ErrorCard(aiState.message, onRetry = {
            repo.analyze(engine.coachSnapshot(sessionId))
        })
        is AiUiState.TextReady -> {
            LaunchedEffect(aiState.text, sessionId) {
                if (sessionId != null) engine.saveSessionAnalysis(sessionId, aiState.text)
            }
            CardBox(padding = 14) {
                Column {
                    Kicker("分析结果")
                    Spacer(Modifier.height(8.dp))
                    Text(aiState.text, color = Ink, fontSize = 11.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("AI 建议仅供参考，不能替代专业教练或医生", color = GrayMuted, fontSize = 8.sp)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("重新分析", Modifier.fillMaxWidth()) {
                        repo.analyze(engine.coachSnapshot(sessionId))
                    }
                }
            }
        }
        else -> {
            PrimaryButton("开始分析", background = Blue) {
                repo.analyze(engine.coachSnapshot(sessionId))
            }
        }
    }
}

// ------------------------------------------------------------------ 建议

@Composable
private fun AdviceSection(engine: Engine, aiState: AiUiState) {
    val repo = remember { AiRepository.get() }
    LaunchedEffect(Unit) {
        if (aiState is AiUiState.Idle) repo.advice(engine.coachSnapshot())
    }
    Text("基于身体数据与近期训练给出的方向性建议。", color = GrayMuted, fontSize = 9.sp)
    Spacer(Modifier.height(10.dp))

    when (aiState) {
        is AiUiState.Working -> WorkingCard("正在结合数据生成建议…")
        is AiUiState.Failed -> ErrorCard(aiState.message, onRetry = { repo.advice(engine.coachSnapshot()) })
        is AiUiState.TextReady -> {
            val advice: AiAdvice = remember(aiState.text) { repo.parseAdvice(aiState.text) }
            AdviceCards(advice)
            Spacer(Modifier.height(12.dp))
            SecondaryButton("重新生成", Modifier.fillMaxWidth()) { repo.advice(engine.coachSnapshot()) }
        }
        else -> PrimaryButton("生成建议", background = Blue) { repo.advice(engine.coachSnapshot()) }
    }
}

@Composable
private fun AdviceCards(advice: AiAdvice) {
    if (advice.summary.isNotBlank()) {
        CardBox(padding = 14) {
            Text(advice.summary, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp)
        }
        Spacer(Modifier.height(10.dp))
    }
    AdviceBlock("饮食", advice.diet, Green)
    Spacer(Modifier.height(10.dp))
    AdviceBlock("训练", advice.training, Blue)
    Spacer(Modifier.height(10.dp))
    AdviceBlock("注意", advice.watch, Amber)
    Spacer(Modifier.height(10.dp))
    Text("AI 建议仅供参考，不能替代专业教练或医生", color = GrayMuted, fontSize = 8.sp)
}

@Composable
private fun AdviceBlock(title: String, items: List<String>, accent: Color) {
    if (items.isEmpty()) return
    CardBox(padding = 14) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(accent))
                Spacer(Modifier.width(6.dp))
                Text(title, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            items.forEachIndexed { index, item ->
                Text(
                    "${index + 1}. $item",
                    color = GrayText,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}

// ------------------------------------------------------------------ 问答

@Composable
private fun ChatSection(engine: Engine, aiState: AiUiState) {
    val repo = remember { AiRepository.get() }
    var messages by remember { mutableStateOf(listOf<ChatMessage>()) }
    var input by remember { mutableStateOf("") }

    LaunchedEffect(aiState) {
        val ready = aiState as? AiUiState.TextReady ?: return@LaunchedEffect
        if (ready.mode == AiMode.CHAT) {
            messages = messages + ChatMessage("assistant", ready.text)
            repo.reset()
        }
    }

    CardBox(padding = 14) {
        Column {
            if (messages.isEmpty()) {
                Text("可以问我这周练得怎么样、下次该加多少重量、饮食怎么安排。", color = GrayMuted, fontSize = 10.sp, lineHeight = 16.sp)
            }
            messages.forEach { message ->
                val mine = message.role == "user"
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.86f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (mine) BluePale else Soft)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(message.content, color = Ink, fontSize = 10.sp, lineHeight = 17.sp)
                    }
                }
            }
            if (aiState is AiUiState.Working) {
                Text("正在思考…", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 8.dp))
            }
            if (aiState is AiUiState.Failed) {
                Text(aiState.message, color = Color(0xFFDC2626), fontSize = 9.sp, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(2000) },
                minLines = 3,
                maxLines = 8,
                placeholder = { Text("说说你的问题…（最多 2000 字）", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("${input.length}/2000", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 3.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (aiState is AiUiState.Working) {
                    SecondaryButton("停止", Modifier.weight(1f)) { repo.cancel() }
                } else {
                    PrimaryButton("发送", Modifier.weight(1f), background = Blue) {
                        val question = input.trim()
                        if (question.isNotEmpty()) {
                            messages = messages + ChatMessage("user", question)
                            input = ""
                            repo.chat(messages.dropLast(1), engine.coachSnapshot(), question)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("AI 建议仅供参考，不能替代专业教练或医生", color = GrayMuted, fontSize = 8.sp)
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("AI 是实验性功能：训练计划、数据解读或饮食建议请自行判断。", color = GrayMuted, fontSize = 8.sp)
}

// ------------------------------------------------------------------ 通用

@Composable
private fun OptionChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val active = option == selected
            Box(
                Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) BluePale else Paper)
                    .border(1.dp, if (active) BlueSoft else Line, RoundedCornerShape(9.dp))
                    .clickable { onSelect(option) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    option,
                    color = if (active) Blue else GrayText,
                    fontSize = 9.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun WorkingCard(text: String) {
    CardBox(padding = 16) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("✦", color = Blue, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text(text, color = GrayText, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    CardBox(padding = 14) {
        Column {
            Text(message, color = Color(0xFFDC2626), fontSize = 10.sp)
            Spacer(Modifier.height(10.dp))
            SecondaryButton("重试", Modifier.fillMaxWidth(), onRetry)
        }
    }
}

@Composable
private fun AiStateHint(aiState: AiUiState) {
    when (aiState) {
        is AiUiState.Working -> Text("生成中，请稍等…", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 8.dp))
        is AiUiState.Failed -> Column(Modifier.padding(top = 8.dp)) {
            Text(aiState.message, color = Color(0xFFDC2626), fontSize = 9.sp, lineHeight = 14.sp)
            val raw = aiState.raw
            if (!raw.isNullOrBlank()) {
                var expanded by remember(aiState) { mutableStateOf(false) }
                Spacer(Modifier.height(4.dp))
                TextLink(if (expanded) "收起 AI 原始返回" else "查看 AI 原始返回", GrayText) { expanded = !expanded }
                if (expanded) {
                    Text(
                        raw.take(2000),
                        color = GrayMuted,
                        fontSize = 8.sp,
                        lineHeight = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .background(Soft)
                            .padding(8.dp)
                    )
                }
            }
        }
        else -> Unit
    }
}
