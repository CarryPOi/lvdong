package com.lvdong.fit.ui

import android.app.Activity
import android.graphics.Paint
import android.graphics.Typeface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import com.lvdong.fit.BuildConfig
import com.lvdong.fit.ai.AiMode
import com.lvdong.fit.ble.BleState
import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.core.Energy
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.PlanExercise
import com.lvdong.fit.core.PlanSet
import com.lvdong.fit.core.ScheduleEntry
import com.lvdong.fit.core.ScheduleRules
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SessionSummary
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.core.Zone
import com.lvdong.fit.data.Engine
import com.lvdong.fit.data.LivePhase
import com.lvdong.fit.data.LiveUi
import com.lvdong.fit.data.RestAlerts
import com.lvdong.fit.data.Stats
import com.lvdong.fit.data.UiState
import com.lvdong.fit.update.UpdateManager
import com.lvdong.fit.update.UpdateManifest
import com.lvdong.fit.update.UpdateState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

enum class MainTab(val num: String, val label: String) {
    TRAIN("00", "训练"),
    PLANS("01", "计划"),
    BODY("02", "数据"),
    HISTORY("03", "历史"),
    SETTINGS("04", "设置")
}

@Composable
fun LvdongRoot(engine: Engine, onExportCsv: (String, String) -> Unit) {
    val s by engine.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(MainTab.TRAIN) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var editor by remember { mutableStateOf<Plan?>(null) }
    var scheduleEditor by remember { mutableStateOf(false) }
    var summaryOpen by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var aiRequest by remember { mutableStateOf<AiRequest?>(null) }
    var aiSettingsOpen by remember { mutableStateOf(false) }
    val updateManager = remember { UpdateManager.get() }
    val updateState by updateManager.state.collectAsStateWithLifecycle()
    var dismissedAvailable by remember { mutableStateOf(0) }
    var dismissedReady by remember { mutableStateOf(false) }
    LaunchedEffect(updateState) {
        if (updateState is UpdateState.Available) dismissedReady = false
    }

    val detailSession = detailId?.let { id -> s.sessions.firstOrNull { it.id == id } }
    val trainingFocus = s.sessionActive && s.liveInfo != null
    val showBottom = detailId == null && editor == null && !trainingFocus && !scheduleEditor &&
        aiRequest == null && !aiSettingsOpen && !(summaryOpen && s.lastSummary != null)
    var confirmExit by remember { mutableStateOf(false) }
    var confirmEndTraining by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // 训练/休息期间保持屏幕常亮，结束后恢复系统熄屏
    val activity = context as? Activity
    DisposableEffect(s.sessionActive) {
        if (s.sessionActive) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    LaunchedEffect(s.lastSummary?.sessionId) {
        if (s.lastSummary != null && !s.sessionActive) summaryOpen = true
    }

    LaunchedEffect(trainingFocus) {
        if (trainingFocus) tab = MainTab.TRAIN
    }

    BackHandler(enabled = true) {
        when {
            aiSettingsOpen -> aiSettingsOpen = false
            aiRequest != null -> aiRequest = null
            picker -> picker = false
            scheduleEditor -> scheduleEditor = false
            editor != null -> editor = null
            detailId != null -> detailId = null
            summaryOpen -> {
                summaryOpen = false
                engine.clearLastSummary()
            }
            trainingFocus -> confirmEndTraining = true
            tab != MainTab.TRAIN -> tab = MainTab.TRAIN
            else -> confirmExit = true
        }
    }

    val route = when {
        aiSettingsOpen -> "aiSettings"
        aiRequest != null -> "ai"
        scheduleEditor -> "schedule"
        editor != null -> "editor"
        detailSession != null -> "detail"
        summaryOpen && s.lastSummary != null -> "summary"
        trainingFocus -> "training"
        tab == MainTab.TRAIN -> "home"
        tab == MainTab.PLANS -> "plans"
        tab == MainTab.BODY -> "body"
        tab == MainTab.HISTORY -> "history"
        else -> "settings"
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Soft)
            .statusBarsPadding()
            .imePadding()
    ) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = route,
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically(
                        initialOffsetY = { it / 14 },
                        animationSpec = tween(240)
                    )).togetherWith(
                        fadeOut(tween(150)) + slideOutVertically(
                            targetOffsetY = { -it / 20 },
                            animationSpec = tween(150)
                        )
                    )
                },
                label = "screen"
            ) { current ->
                when (current) {
                    "aiSettings" -> AiSettingsScreen(
                        engine = engine,
                        onBack = {
                            aiSettingsOpen = false
                            engine.refreshAiConfig()
                        }
                    )

                    "ai" -> {
                        val request = aiRequest
                        if (request != null) {
                            AiScreen(
                                engine = engine,
                                request = request,
                                onBack = { aiRequest = null },
                                onOpenSettings = { aiSettingsOpen = true },
                                onSaved = { _, scheduleCount ->
                                    aiRequest = null
                                    if (scheduleCount > 0) scheduleEditor = true else tab = MainTab.PLANS
                                }
                            )
                        } else {
                            Spacer(Modifier.fillMaxSize())
                        }
                    }

                    "schedule" -> ScheduleScreen(
                        s = s,
                        engine = engine,
                        onBack = { scheduleEditor = false }
                    )

                    "editor" -> {
                        val editing = editor
                        if (editing != null) {
                            PlanEditorScreen(
                                plan = editing,
                                onBack = { editor = null },
                                onSave = {
                                    engine.savePlan(it)
                                    engine.setActivePlan(it.id)
                                    editor = null
                                }
                            )
                        } else {
                            Spacer(Modifier.fillMaxSize())
                        }
                    }

                    "detail" -> {
                        val viewing = detailSession
                        if (viewing != null) {
                            DetailScreen(
                                session = viewing,
                                profile = s.bodyProfile,
                                bodyRecords = s.bodyRecords,
                                onBack = { detailId = null },
                                onExport = { onExportCsv("律动-${formatTime(it.startedAtMs)}.csv", engine.sessionCsv(it)) },
                                onDelete = {
                                    engine.deleteSession(it.id)
                                    detailId = null
                                },
                                onAnalyze = { aiRequest = AiRequest(AiMode.ANALYSIS, viewing.id) }
                            )
                        } else {
                            Spacer(Modifier.fillMaxSize())
                        }
                    }

                    "summary" -> {
                        val summary = s.lastSummary
                        if (summary != null) {
                            SummaryScreen(
                                summary = summary,
                                session = s.sessions.firstOrNull { it.id == summary.sessionId },
                                profile = s.bodyProfile,
                                bodyRecords = s.bodyRecords,
                                onDetail = {
                                    val target = s.sessions.firstOrNull { it.id == summary.sessionId }
                                    summaryOpen = false
                                    engine.clearLastSummary()
                                    if (target != null) detailId = target.id else tab = MainTab.HISTORY
                                },
                                onAnalyze = {
                                    aiRequest = AiRequest(AiMode.ANALYSIS, summary.sessionId)
                                },
                                onDone = {
                                    summaryOpen = false
                                    engine.clearLastSummary()
                                }
                            )
                        } else {
                            Spacer(Modifier.fillMaxSize())
                        }
                    }

                    "training" -> TrainingScreen(
                        s = s,
                        engine = engine,
                        onPickExercise = { picker = true },
                        onEndTraining = { confirmEndTraining = true }
                    )

                    "home" -> HomeScreen(
                        s = s,
                        engine = engine,
                        onStartFree = { engine.startFree() },
                        onOpenPlans = { tab = MainTab.PLANS },
                        onOpenSchedule = { scheduleEditor = true },
                        onEditPlan = { editor = it },
                        onOpenAi = { aiRequest = AiRequest(AiMode.CHAT) }
                    )

                    "plans" -> PlansScreen(
                        s = s,
                        engine = engine,
                        onEdit = { editor = it },
                        onNew = { editor = newPlan() },
                        onAiPlan = { aiRequest = AiRequest(AiMode.PLAN) }
                    )

                    "body" -> BodyScreen(
                        s = s,
                        engine = engine,
                        onOpenAi = { aiRequest = AiRequest(AiMode.ADVICE) },
                        onOpenAiSettings = { aiSettingsOpen = true },
                        onExport = { onExportCsv("律动-身体数据.csv", engine.bodyCsv()) }
                    )

                    "history" -> HistoryScreen(
                        sessions = s.sessions,
                        weeklyTarget = s.bodyProfile.weeklyGoal,
                        onOpen = { detailId = it.id },
                        onExportAll = { onExportCsv("律动-全部训练.csv", engine.allSessionsCsv()) },
                        onStartFree = { engine.startFree() },
                        onOpenBody = { tab = MainTab.BODY }
                    )

                    else -> SettingsScreen(
                        s = s,
                        engine = engine,
                        updateState = updateState,
                        onExportAll = { onExportCsv("律动-全部训练.csv", engine.allSessionsCsv()) },
                        onOpenAiSettings = { aiSettingsOpen = true }
                    )
                }
            }
        }
        if (showBottom) {
            BottomBar(tab) {
                detailId = null
                editor = null
                tab = it
            }
        }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("退出律动？", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("侧滑返回不会直接退出。确定要关闭律动吗？", color = GrayText, fontSize = 11.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    (context as? Activity)?.finish()
                }) { Text("退出", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) { Text("留下", color = GrayText) }
            },
            containerColor = Paper
        )
    }

    if (confirmEndTraining) {
        AlertDialog(
            onDismissRequest = { confirmEndTraining = false },
            title = { Text("结束训练？", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "将结束当前训练并保存已完成的 ${s.liveInfo?.setsDone ?: 0} 组。",
                    color = GrayText,
                    fontSize = 11.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmEndTraining = false
                    engine.endSession()
                }) { Text("结束并保存", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEndTraining = false }) { Text("继续训练", color = Blue) }
            },
            containerColor = Paper
        )
    }

    if (picker) {
        ExercisePickerDialog(
            exercises = s.exercises,
            currentId = s.liveInfo?.exerciseName ?: null,
            onDismiss = { picker = false },
            onPick = {
                engine.switchExercise(it.id)
                picker = false
            }
        )
    }

    val updateContext = LocalContext.current
    if (!s.sessionActive) {
        when (val u = updateState) {
            is UpdateState.Available -> {
                if (u.manifest.versionCode != dismissedAvailable) {
                    UpdateAvailableDialog(
                        manifest = u.manifest,
                        currentVersion = BuildConfig.VERSION_NAME,
                        onDismiss = { dismissedAvailable = u.manifest.versionCode },
                        onDownload = {
                            dismissedAvailable = u.manifest.versionCode
                            updateManager.download()
                        }
                    )
                }
            }

            is UpdateState.Ready -> {
                if (!dismissedReady) {
                    UpdateInstallDialog(
                        manifest = u.manifest,
                        needPermission = false,
                        onInstall = { updateManager.install(updateContext) },
                        onOpenSettings = {},
                        onDismiss = { dismissedReady = true }
                    )
                }
            }

            is UpdateState.NeedInstallPermission -> {
                if (!dismissedReady) {
                    UpdateInstallDialog(
                        manifest = u.manifest,
                        needPermission = true,
                        onInstall = { updateManager.install(updateContext) },
                        onOpenSettings = {
                            runCatching {
                                updateContext.startActivity(
                                    Intent(
                                        AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:${updateContext.packageName}")
                                    )
                                )
                            }
                        },
                        onDismiss = { dismissedReady = true }
                    )
                }
            }

            else -> Unit
        }
    }
}

private fun newPlan(): Plan = Plan(
    id = UUID.randomUUID().toString(),
    name = "新计划",
    defaultRestSeconds = 90,
    exercises = emptyList()
)

/** 保存前净化休息时间：默认 10–600，动作 0 表示继承。 */
private fun sanitizePlan(plan: Plan): Plan = plan.copy(
    defaultRestSeconds = plan.defaultRestSeconds.coerceIn(10, 600),
    exercises = plan.exercises.map { exercise ->
        exercise.copy(
            restSeconds = if (exercise.restSeconds <= 0) 0 else exercise.restSeconds.coerceIn(10, 600)
        )
    }
)

// ------------------------------------------------------------------ common


@Composable
private fun BottomBar(current: MainTab, onSelect: (MainTab) -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(
            Modifier
                .fillMaxWidth()
                .background(Paper)
                .navigationBarsPadding()
                .padding(start = 6.dp, end = 6.dp, top = 7.dp, bottom = 8.dp)
        ) {
            MainTab.entries.forEach { t ->
                val active = t == current
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(t) }
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .width(13.dp)
                            .height(2.dp)
                            .background(if (active) Blue else Color.Transparent)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(t.num, color = if (active) Blue else GrayMuted, fontSize = 8.sp, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(1.dp))
                    Text(t.label, color = if (active) Blue else GrayMuted, fontSize = 10.sp)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ home

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val y = h * 0.55f
        val path = Path()
        path.moveTo(w * 0.02f, y)
        path.lineTo(w * 0.22f, y)
        path.lineTo(w * 0.30f, h * 0.16f)
        path.lineTo(w * 0.40f, h * 0.90f)
        path.lineTo(w * 0.50f, h * 0.38f)
        path.lineTo(w * 0.58f, y)
        path.lineTo(w * 0.82f, y)
        drawPath(
            path,
            Ink,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(Blue, 2.dp.toPx(), Offset(w * 0.90f, y))
    }
}

@Composable
private fun BandLinkIndicator(s: UiState, compact: Boolean = false, onClick: () -> Unit) {
    val connected = s.bleState is BleState.Connected
    val busy = s.bleState is BleState.Scanning || s.bleState is BleState.Connecting
    val failed = s.bleState is BleState.Failed
    val color = when {
        connected || busy -> Blue
        failed -> Color(0xFFDC2626)
        else -> GrayMuted
    }
    val transition = rememberInfiniteTransition(label = "band")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "bandPulse"
    )
    val title = when {
        connected && s.hr > 0 -> "手环已连接"
        connected -> "已连接 · 等待心率"
        busy -> "连接手环中…"
        failed -> "连接失败"
        else -> "连接手环"
    }
    val subtitle = when {
        connected && s.hr > 0 -> "${s.hr} BPM"
        connected -> s.hrDeviceName.ifBlank { "心率广播" }
        busy -> "请保持设备靠近手机"
        failed -> "点击重试"
        else -> "心率设备"
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(24.dp)) {
            val radius = size.minDimension / 2f
            if (connected || busy) {
                drawCircle(
                    color.copy(alpha = (1f - pulse) * 0.22f),
                    radius = radius * (0.55f + 0.55f * pulse),
                    style = Stroke(1.2.dp.toPx())
                )
                drawCircle(
                    color.copy(alpha = (1f - pulse) * 0.12f),
                    radius = radius * (0.85f + 0.55f * pulse),
                    style = Stroke(1.dp.toPx())
                )
            }
            drawCircle(color.copy(alpha = 0.16f), radius = 7.dp.toPx())
            drawCircle(color, radius = 3.dp.toPx())
        }
        Spacer(Modifier.width(5.dp))
        Column {
            Text(title, color = if (failed) Color(0xFFDC2626) else Ink, fontSize = if (compact) 9.sp else 10.sp, fontWeight = FontWeight.Medium)
            if (!compact) {
                Text(subtitle, color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 1.dp))
            }
        }
    }
}

@Composable
private fun HomeScreen(
    s: UiState,
    engine: Engine,
    onStartFree: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenSchedule: () -> Unit,
    onEditPlan: (Plan) -> Unit,
    onOpenAi: () -> Unit
) {
    val scroll = rememberScrollState()
    val week = remember(s.sessions, s.bodyProfile.weeklyGoal) {
        Stats.weekStats(s.sessions, target = s.bodyProfile.weeklyGoal)
    }
    val today = LocalDate.now()
    val todayDow = today.dayOfWeek.value
    val minuteOfDay = LocalTime.now().let { it.hour * 60 + it.minute }
    val todaySlots = s.schedules.filter { it.dayOfWeek == todayDow }.sortedBy { it.sortKey }
    val activeSlot = todaySlots.firstOrNull { it.isActiveAt(minuteOfDay) }
    val nextSlot = todaySlots.firstOrNull { it.startMinute != null && it.startMinute >= minuteOfDay }
    val anyTimeSlot = todaySlots.firstOrNull { it.startMinute == null && it.endMinute == null }
    val chosenSlot = activeSlot ?: nextSlot ?: anyTimeSlot ?: todaySlots.firstOrNull()
    val scheduledPlan = chosenSlot?.let { slot -> s.plans.firstOrNull { it.id == slot.planId } }
    val plan = scheduledPlan ?: s.plans.firstOrNull { it.id == s.activePlanId } ?: s.plans.firstOrNull()
    val planSets = plan?.totalSets ?: 0
    val weekStart = today.minusDays((todayDow - 1).toLong())
    val connected = s.bleState is BleState.Connected
    val dateText = "${today.monthValue}月${today.dayOfMonth}日 · " + when (todayDow) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Text("律动", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("LVDONG // TRAINING", color = GrayMuted, fontSize = 8.sp, letterSpacing = 1.4.sp)
            Spacer(Modifier.weight(1f))
            TextLink("AI 教练", Blue) { onOpenAi() }
            Spacer(Modifier.width(12.dp))
            Text(s.clock, color = GrayMuted, fontSize = 10.sp, letterSpacing = 0.6.sp)
        }

        Spacer(Modifier.height(12.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BandLinkIndicator(s) { if (!connected) engine.startScan(false) }
                    Spacer(Modifier.weight(1f))
                    TextLink(if (connected) "已连接" else "扫描", if (connected) GrayMuted else Blue) {
                        if (!connected) engine.startScan(false)
                    }
                }
                if (!connected) {
                    Text(
                        "请在设备设置中开启心率广播（支持标准 BLE 心率服务的设备）",
                        color = GrayMuted,
                        fontSize = 8.sp,
                        modifier = Modifier.padding(start = 33.dp, top = 4.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Kicker("00 / TODAY · 今日", blue = true)
            Spacer(Modifier.weight(1f))
            Text(dateText, color = GrayMuted, fontSize = 9.sp)
        }
        Spacer(Modifier.height(8.dp))

        CardBox(padding = 16) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (chosenSlot != null) {
                        Text(
                            chosenSlot.timeText(),
                            color = Blue,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(BluePale)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        when {
                            activeSlot != null -> "进行中"
                            nextSlot != null -> "下一个时段"
                            chosenSlot != null && chosenSlot.startMinute == null && chosenSlot.endMinute == null -> "不限时间"
                            chosenSlot != null -> "今日安排"
                            else -> "今日未安排"
                        },
                        color = GrayText,
                        fontSize = 9.sp
                    )
                    Spacer(Modifier.weight(1f))
                    TextLink("周计划", Blue) { onOpenSchedule() }
                }
                Spacer(Modifier.height(7.dp))
                Text(plan?.name ?: "还没有训练计划", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
                Text(
                    if (plan != null) "${plan.exercises.size} 个动作 · $planSets 组 · 休息 ${plan.defaultRestSeconds}s"
                    else "去「计划」新建一套，然后安排到本周",
                    color = GrayText,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (plan != null) {
                    Spacer(Modifier.height(10.dp))
                    plan.exercises.take(3).forEach { ex ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "%02d".format(plan.exercises.indexOf(ex) + 1),
                                color = GrayMuted,
                                fontSize = 8.sp,
                                modifier = Modifier.width(22.dp)
                            )
                            Text(ex.name, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${ex.sets.size} 组" + (ex.sets.firstOrNull()?.targetText()?.let { " · $it" } ?: ""),
                                color = GrayText,
                                fontSize = 9.sp
                            )
                        }
                    }
                    if (plan.exercises.size > 3) {
                        Text("+${plan.exercises.size - 3} 个动作", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(start = 22.dp, top = 2.dp))
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        PlanMiniStat("动作", "${plan.exercises.size}", Modifier.weight(1f))
                        PlanMiniStat("组数", "$planSets", Modifier.weight(1f))
                        PlanMiniStat("预计", if (planSets > 0) "${planSets * 3} 分" else "0", Modifier.weight(1f))
                        PlanMiniStat("休息", "${plan.defaultRestSeconds}s", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(if (chosenSlot != null) "开始今日训练 →" else "开始计划训练 →") {
                        engine.startPlan(plan.id)
                    }
                } else {
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("新建计划 →") { onEditPlan(newPlan()) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("自由训练", Modifier.weight(1f)) { onStartFree() }
                    if (plan != null) {
                        SecondaryButton("编辑计划", Modifier.weight(1f)) { onEditPlan(plan) }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Kicker("WEEK · 本周安排")
            Spacer(Modifier.weight(1f))
            TextLink("编辑", Blue) { onOpenSchedule() }
        }
        Spacer(Modifier.height(8.dp))
        CardBox(padding = 10) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (day in 1..7) {
                    val slotCount = s.schedules.count { it.dayOfWeek == day }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            listOf("一", "二", "三", "四", "五", "六", "日")[day - 1],
                            color = GrayMuted,
                            fontSize = 8.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (day == todayDow) Blue else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${weekStart.plusDays((day - 1).toLong()).dayOfMonth}",
                                color = if (day == todayDow) Color.White else GrayText,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (slotCount > 0) Blue else Color(0xFFE5E7EB))
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        CardBox(padding = 12) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${week.count}", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                Spacer(Modifier.width(3.dp))
                Text("次", color = GrayMuted, fontSize = 9.sp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "本周已完成 · ${week.totalText} · 平均 ${week.avgHr}",
                    color = GrayText,
                    fontSize = 9.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (s.error != null) {
            Spacer(Modifier.height(12.dp))
            CardBox(padding = 12) {
                Column {
                    Text(s.error!!, color = Color(0xFFDC2626), fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    TextLink("知道了", GrayText) { engine.clearError() }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PlanMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
        Text(label, color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 1.dp))
    }
}

@Composable
private fun HomeStat(label: String, value: String, unit: String = "") {
    Column {
        Text(label, color = GrayMuted, fontSize = 9.sp)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
            if (unit.isNotEmpty()) {
                Text(unit, color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(bottom = 3.dp, start = 2.dp))
            }
        }
    }
}

@Composable
private fun WeekSparkline(values: List<Long>, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val baseline = h - 2.dp.toPx()
        val max = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        if (values.isEmpty()) {
            drawLine(Color(0xFFE5E7EB), Offset(0f, baseline), Offset(w, baseline), 1.5.dp.toPx())
            return@Canvas
        }
        if (values.size == 1) {
            val ratio = (values[0].toFloat() / max).coerceIn(0.15f, 1f)
            val top = baseline - ratio * (h - 10.dp.toPx())
            drawLine(Blue, Offset(w / 2, baseline), Offset(w / 2, top), 7.dp.toPx(), StrokeCap.Round)
            drawCircle(Blue, 3.5.dp.toPx(), Offset(w / 2, top))
            return@Canvas
        }
        val stepX = w / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = baseline - (v.toFloat() / max) * (h - 8.dp.toPx())
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Blue, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val lastX = (values.size - 1) * stepX
        val lastY = baseline - (values.last().toFloat() / max) * (h - 8.dp.toPx())
        drawCircle(Blue, 3.dp.toPx(), Offset(lastX, lastY))
    }
}

// ------------------------------------------------------------------ training

@Composable
private fun SummaryScreen(
    summary: SessionSummary,
    session: Session?,
    profile: BodyProfile,
    bodyRecords: List<BodyRecord>,
    onDetail: () -> Unit,
    onAnalyze: () -> Unit,
    onDone: () -> Unit
) {
    val energy = session?.let {
        Energy.estimate(it, profile, Energy.weightFor(it.startedAtMs, bodyRecords))
    }
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "✓  COMPLETE · 训练完成",
                color = Color(0xFF15803D),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFF0FDF4))
                    .border(1.dp, Color(0xFFDCFCE7), RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
            Spacer(Modifier.weight(1f))
            Text(formatTime(session?.startedAtMs ?: System.currentTimeMillis()), color = GrayMuted, fontSize = 9.sp)
        }
        Spacer(Modifier.height(16.dp))
        Text(summary.planName.ifBlank { "自由训练" }, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
        Text("本次训练成果", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 3.dp))
        Spacer(Modifier.height(12.dp))
        Text(formatDuration(summary.durationMs), color = Ink, fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2.4).sp)
        Spacer(Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStat("训练时长", formatDuration(summary.activeMs), Modifier.weight(1f))
            SummaryStat("休息总时长", formatDuration(summary.restMs), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStat("平均心率", if (summary.avgHr > 0) "${summary.avgHr} BPM" else "--", Modifier.weight(1f))
            SummaryStat("最高心率", if (summary.maxHr > 0) "${summary.maxHr} BPM" else "--", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStat("完成组数", "${summary.sets} / ${summary.planSets.coerceAtLeast(summary.sets)} 组", Modifier.weight(1f))
            SummaryStat("动作", "${summary.exerciseCount} 个", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStat(
                "总容量",
                session?.takeIf { it.hasWeightData }?.let { "${it.totalVolumeKg.toInt()} kg" } ?: "—",
                Modifier.weight(1f)
            )
            SummaryStat(
                "最高 1RM 估算",
                session?.let { s ->
                    val best = s.sets.maxOfOrNull { Session.estimate1Rm(s.effectiveWeightKg(it), it.reps) } ?: 0.0
                    if (best > 0) "${best.toInt()} kg" else "—"
                } ?: "—",
                Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryStat(
                "卡路里估算",
                energy?.let { "${it.kcal} kcal" } ?: "—",
                Modifier.weight(1f)
            )
            SummaryStat(
                "有效训练（Z2+）",
                energy?.let { formatShortDuration(it.effectiveMs) } ?: "—",
                Modifier.weight(1f)
            )
        }
        if (energy == null) {
            Text(
                "完善身体档案并连接手环后可估算卡路里",
                color = GrayMuted,
                fontSize = 8.sp,
                modifier = Modifier.padding(top = 5.dp)
            )
        }

        if (session != null && session.hr.size >= 2) {
            Spacer(Modifier.height(12.dp))
            CardBox(padding = 12) {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Kicker("HEART RATE · 全程心率")
                        Text("平均 ${summary.avgHr} · 最高 ${summary.maxHr}", color = GrayMuted, fontSize = 8.sp)
                    }
                    HrChart(session, Modifier.fillMaxWidth().height(78.dp).padding(top = 4.dp))
                }
            }
        }

        val exercises = session?.byExercise() ?: emptyList()
        if (exercises.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            CardBox(padding = 12) {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Kicker("EXERCISES · 动作")
                        Text("训练时长 ${formatDuration(summary.activeMs)}", color = GrayMuted, fontSize = 8.sp)
                    }
                    exercises.forEach { agg ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(agg.exerciseName, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text("${agg.sets} 组 · ${formatDuration(agg.activeMs)}", color = GrayText, fontSize = 9.sp)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        SecondaryButton("让 AI 分析这次训练 →", Modifier.fillMaxWidth(), onAnalyze)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("查看详情", Modifier.weight(1f), onDetail)
            PrimaryButton("完成", Modifier.weight(1f)) { onDone() }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    CardBox(modifier = modifier, padding = 10) {
        Column {
            Text(label, color = GrayMuted, fontSize = 8.sp)
            Text(value, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun TrainingScreen(
    s: UiState,
    engine: Engine,
    onPickExercise: () -> Unit,
    onEndTraining: () -> Unit
) {
    val info = s.liveInfo ?: return
    var previousPhase by remember { mutableStateOf<LivePhase?>(null) }
    var restDoneBanner by remember { mutableStateOf(false) }
    LaunchedEffect(info.phase) {
        if (previousPhase == LivePhase.REST && info.phase == LivePhase.READY) {
            restDoneBanner = true
            delay(2600)
            restDoneBanner = false
        }
        previousPhase = info.phase
        if (info.phase == LivePhase.SUMMARY) engine.endSession()
    }
    val scroll = rememberScrollState()
    val avg = if (s.hrHistory.isEmpty()) 0 else s.hrHistory.sum() / s.hrHistory.size
    val peak = s.hrHistory.maxOrNull() ?: 0

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = 22.dp)
        ) {
        Spacer(Modifier.height(8.dp))
        if (restDoneBanner) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Ink)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("≈", color = Color.White, fontSize = 14.sp)
                Spacer(Modifier.width(7.dp))
                Text("休息结束 · 开始下一组", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        s.restVibrate && s.restSound -> "已震动并提示"
                        s.restSound -> "已提示"
                        s.restVibrate -> "手机已震动"
                        else -> "休息结束"
                    },
                    color = Color(0xFFD1D5DB),
                    fontSize = 8.sp
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Kicker("SESSION · 训练中", blue = true)
            BandLinkIndicator(s, compact = true) {
                if (s.bleState !is BleState.Connected) engine.startScan(false)
            }
        }
        if (s.bleState !is BleState.Connected) {
            Text(
                "心率未连接 · 请在设备设置中开启「心率广播」；小米手环需保持小米运动健康连接",
                color = GrayMuted,
                fontSize = 8.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(Modifier.height(12.dp))
        Kicker("TOTAL · 总时长")
        Text(
            formatDuration(info.totalElapsedMs),
            color = Ink,
            fontSize = 38.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-1.8).sp,
            modifier = Modifier.padding(top = 5.dp)
        )
        Text(
            "${info.planName} · ${if (info.planId.isEmpty()) "自由训练" else "计划"}",
            color = GrayMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 3.dp)
        )
        if (info.totalElapsedMs == 0L) {
            Text(
                "从第一次点击「开始本组」计时",
                color = GrayMuted,
                fontSize = 8.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        Spacer(Modifier.height(14.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("ECG · 实时心率")
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (s.hr > 0) "${s.hr}" else "--",
                        color = if (s.hr > 0) Ink else GrayMuted,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.2).sp
                    )
                    Spacer(Modifier.width(3.dp))
                    Text("BPM", color = GrayMuted, fontSize = 9.sp)
                    Spacer(Modifier.width(7.dp))
                    ZonePill(s.zone, s.maxHr)
                }
                EcgTrace(
                    bpm = s.hr,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(top = 8.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("25 mm/s · 10 mm/mV", color = GrayMuted, fontSize = 9.sp)
                    Text("平均 $avg · 最高 $peak", color = GrayMuted, fontSize = 9.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Kicker("SET ${"%02d".format(info.setIndex)} / ${"%02d".format(info.planSets.coerceAtLeast(info.setsDone))}")
                    Kicker("动作 ${info.exerciseIndex} / ${info.exerciseCount}")
                }
                Spacer(Modifier.height(4.dp))
                Text(info.exerciseName, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp)
                Text(
                    if (info.setCount > 0) "第 ${info.setIndex} / ${info.setCount} 组 · 目标 ${info.targetText}"
                    else "第 ${info.setsDone + 1} 组 · 自由组",
                    color = GrayText,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )

                if (info.phase != LivePhase.SUMMARY) {
                    Spacer(Modifier.height(10.dp))
                    if (info.phase == LivePhase.REST) {
                        val reps = info.actualReps
                        val weight = info.actualWeightKg
                        Text(
                            "上一组记录 " + if (reps > 0 || weight > 0.0) {
                                "${reps} 次" + if (weight > 0.0) " × ${decimalText(weight)}kg" else ""
                            } else "未填写",
                            color = GrayMuted,
                            fontSize = 9.sp
                        )
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("本组记录", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.width(46.dp))
                            NumberField(
                                value = info.actualReps,
                                onValue = { engine.setActualReps(it) },
                                modifier = Modifier.weight(1f)
                            )
                            Text("次", color = GrayMuted, fontSize = 8.sp)
                            DecimalField(
                                value = info.actualWeightKg,
                                onValue = { engine.setActualWeight(it) },
                                modifier = Modifier.weight(1f)
                            )
                            Text("kg", color = GrayMuted, fontSize = 8.sp)
                        }
                    }
                }

                val total = info.planSets.coerceAtLeast(0)
                if (total > 0) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(total.coerceAtMost(12)) { i ->
                            val done = i < info.setsDone
                            val current = i == info.setsDone && info.phase != LivePhase.SUMMARY
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (done) Blue else if (current) BlueSoft else Color(0xFFE5E7EB))
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Kicker(if (info.phase == LivePhase.REST) "休息剩余" else "本组计时")
                        Text(
                            if (info.phase == LivePhase.REST) formatDuration(info.restLeftMs) else formatDuration(info.setElapsedMs),
                            color = Ink,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1).sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Kicker("组后休息")
                        Text(
                            "${info.restSeconds}s",
                            color = Blue,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 7.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (info.planExercises.isNotEmpty()) {
            val doneSets = info.planExercises.sumOf { it.doneSets }
            val totalSets = info.planExercises.sumOf { it.setCount }
            CardBox(padding = 12) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Kicker("PLAN · 本次动作")
                        Spacer(Modifier.weight(1f))
                        Text("$doneSets / $totalSets 组", color = GrayMuted, fontSize = 8.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    info.planExercises.forEachIndexed { index, exercise ->
                        val finished = exercise.doneSets >= exercise.setCount
                        Row(
                            Modifier.fillMaxWidth().padding(top = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            exercise.current -> Blue
                                            finished -> Green
                                            else -> Color(0xFFD1D5DB)
                                        }
                                    )
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${index + 1}. ${exercise.name}",
                                color = if (exercise.current) Ink else GrayText,
                                fontSize = 11.sp,
                                fontWeight = if (exercise.current) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                when {
                                    finished -> "已完成"
                                    exercise.current -> "进行中 · ${exercise.doneSets}/${exercise.setCount} 组"
                                    else -> "${exercise.doneSets}/${exercise.setCount} 组"
                                },
                                color = when {
                                    exercise.current -> Blue
                                    finished -> Green
                                    else -> GrayMuted
                                },
                                fontSize = 9.sp,
                                fontWeight = if (exercise.current) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        TimelineCard(info)
        Spacer(Modifier.height(12.dp))
        }

        Column(
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 8.dp)
        ) {
        Text(
            "下一步 · " + when (info.phase) {
                LivePhase.READY -> "开始本组"
                LivePhase.SET -> "结束本组"
                LivePhase.REST -> "跳过休息"
                LivePhase.PAUSED -> "继续"
                LivePhase.SUMMARY -> "完成"
            },
            color = GrayMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 5.dp)
        )
        AnimatedContent(
            targetState = info.phase,
            transitionSpec = {
                fadeIn(tween(180)).togetherWith(fadeOut(tween(120)))
            },
            label = "cta"
        ) { phase ->
            val label = when (phase) {
                LivePhase.READY -> "▶  开始本组"
                LivePhase.SET -> "■  结束本组"
                LivePhase.REST -> "跳过休息"
                LivePhase.PAUSED -> "继续"
                LivePhase.SUMMARY -> "完成"
            }
            val color = when (phase) {
                LivePhase.READY -> Blue
                LivePhase.SET -> Ink
                LivePhase.REST -> Blue
                LivePhase.PAUSED -> Color(0xFFD97706)
                LivePhase.SUMMARY -> GrayMuted
            }
            if (phase == LivePhase.READY) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .border(2.dp, Blue.copy(alpha = 0.18f), RoundedCornerShape(30.dp))
                        .padding(3.dp)
                ) {
                    PrimaryButton(label, background = color, height = 56.dp) { engine.beginSet() }
                }
            } else {
                PrimaryButton(label, background = color, height = 52.dp) {
                    when (phase) {
                        LivePhase.SET -> engine.endSet()
                        LivePhase.REST -> engine.endRest(true)
                        LivePhase.PAUSED -> engine.setPaused(false)
                        LivePhase.SUMMARY -> engine.endSession()
                        else -> Unit
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (info.phase == LivePhase.READY || info.phase == LivePhase.SET) {
                SecondaryButton("跳过本组", Modifier.weight(1f)) { engine.skipSet() }
                SecondaryButton("换动作", Modifier.weight(1f), onPickExercise)
            }
            if (info.phase != LivePhase.PAUSED) {
                SecondaryButton("暂停", Modifier.weight(1f)) { engine.setPaused(true) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "结束训练",
            color = GrayMuted,
            fontSize = 10.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onEndTraining() }
                .padding(vertical = 6.dp),
            textAlign = TextAlign.Center
        )
        }
    }
}

@Composable
private fun ZonePill(zone: Zone, maxHr: Int) {
    val color = zoneTextColor(zone)
    val range = zone.bpmRange(maxHr)
    val text = if (range.isEmpty()) zone.label else "${zone.label} ${range.first}–${range.last}"
    Text(
        text,
        color = color,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.09f))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

private fun zonePurpose(zone: Zone): String = when (zone) {
    Zone.Z1 -> "恢复/热身"
    Zone.Z2 -> "耐力基础，能说话"
    Zone.Z3 -> "提升心肺，呼吸变深"
    Zone.Z4 -> "乳酸阈值，只能说短句"
    Zone.Z5 -> "短间歇/冲刺，慎用"
    Zone.REST -> ""
}

private fun zoneTextColor(zone: Zone): Color = when (zone) {
    Zone.Z1 -> Color(0xFF0284C7)
    Zone.Z2 -> Color(0xFF16A34A)
    Zone.Z3 -> Color(0xFFCA8A04)
    Zone.Z4 -> Color(0xFFEA580C)
    Zone.Z5 -> Color(0xFFDC2626)
    Zone.REST -> GrayMuted
}

@Composable
private fun EcgTrace(bpm: Int, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val minor = 8.dp.toPx()
        val major = 40.dp.toPx()
        var x = 0f
        var i = 0
        while (x <= w) {
            drawLine(
                if (i % 5 == 0) Color(0xFFFBCFE8) else Color(0xFFF8FAFC),
                Offset(x, 0f), Offset(x, h), 1f
            )
            x += minor
            i++
        }
        x = 0f
        i = 0
        while (x <= h) {
            drawLine(
                if (i % 5 == 0) Color(0xFFFBCFE8) else Color(0xFFF8FAFC),
                Offset(0f, x), Offset(w, x), 1f
            )
            x += minor
            i++
        }
        val baseline = h * 0.62f
        if (bpm <= 0) {
            drawLine(GrayMuted, Offset(0f, baseline), Offset(w, baseline), 1.5.dp.toPx())
            return@Canvas
        }
        val beats = 4
        val bw = w / beats
        val path = Path()
        path.moveTo(0f, baseline)
        for (b in 0 until beats) {
            val x0 = b * bw
            path.lineTo(x0 + bw * 0.10f, baseline)
            path.cubicTo(
                x0 + bw * 0.14f, baseline - h * 0.10f,
                x0 + bw * 0.20f, baseline - h * 0.10f,
                x0 + bw * 0.24f, baseline
            )
            path.lineTo(x0 + bw * 0.34f, baseline)
            path.lineTo(x0 + bw * 0.37f, baseline + h * 0.04f)
            path.lineTo(x0 + bw * 0.40f, baseline - h * 0.44f)
            path.lineTo(x0 + bw * 0.43f, baseline + h * 0.12f)
            path.lineTo(x0 + bw * 0.46f, baseline)
            path.lineTo(x0 + bw * 0.56f, baseline)
            path.cubicTo(
                x0 + bw * 0.60f, baseline - h * 0.16f,
                x0 + bw * 0.66f, baseline - h * 0.16f,
                x0 + bw * 0.71f, baseline
            )
            path.lineTo(x0 + bw, baseline)
        }
        drawPath(
            path,
            Red,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(RedSoft, 6.dp.toPx(), Offset(w * 0.92f, baseline - h * 0.12f), style = Stroke(2.dp.toPx()))
        drawCircle(Red, 2.6.dp.toPx(), Offset(w * 0.92f, baseline - h * 0.12f))
    }
}

private data class TimelineSeg(val weight: Float, val color: Color)

private fun buildTimeline(info: LiveUi): Pair<List<TimelineSeg>, Float> {
    val segs = mutableListOf<TimelineSeg>()
    var doneWeight = 0f
    info.sets.forEach { set ->
        val w = set.durationMs.coerceAtLeast(3000L).toFloat()
        segs.add(TimelineSeg(w, Blue))
        doneWeight += w
    }
    info.rests.forEach { rest ->
        val w = rest.durationMs.coerceAtLeast(2000L).toFloat()
        segs.add(TimelineSeg(w, BluePale))
        doneWeight += w
    }
    if (info.phase == LivePhase.SET || info.phase == LivePhase.PAUSED) {
        val w = info.setElapsedMs.coerceAtLeast(1L).toFloat()
        if (info.phase == LivePhase.SET) {
            segs.add(TimelineSeg(w, BlueSoft))
            doneWeight += w
        }
    }
    if (info.phase == LivePhase.REST) {
        val restElapsed = (info.restPlannedMs - info.restLeftMs).coerceAtLeast(0L).toFloat()
        if (restElapsed > 0f) {
            segs.add(TimelineSeg(restElapsed, BluePale))
            doneWeight += restElapsed
        }
    }
    val remaining = (info.planSets - info.setsDone - if (info.phase == LivePhase.SET) 1 else 0).coerceAtLeast(0)
    repeat(remaining) {
        segs.add(TimelineSeg(60_000f, Color(0xFFE5E7EB)))
    }
    if (info.planSets == 0) {
        segs.add(TimelineSeg(60_000f, Color(0xFFE5E7EB)))
    }
    val total = segs.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
    return segs to (doneWeight / total).coerceIn(0f, 1f)
}

@Composable
private fun TimelineCard(info: LiveUi) {
    val (segs, nowFraction) = remember(info) { buildTimeline(info) }
    CardBox(padding = 12) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Kicker("TIMELINE · 时间轴")
                Text("已训练 ${formatDuration(info.totalElapsedMs)}", color = GrayMuted, fontSize = 9.sp)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFF3F4F6))
            ) {
                Row(Modifier.fillMaxSize()) {
                    segs.forEach { seg ->
                        Box(
                            Modifier
                                .weight(seg.weight.coerceAtLeast(1f))
                                .fillMaxHeight()
                                .background(seg.color)
                        )
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val x = size.width * nowFraction
                    drawLine(Ink, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    drawCircle(Ink, 2.5.dp.toPx(), Offset(x, 0f))
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("00:00", color = GrayMuted, fontSize = 8.sp)
                Text("NOW ${formatDuration(info.totalElapsedMs)}", color = Ink, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text(if (info.planSets > 0) "计划 ${info.planSets} 组" else "自由训练", color = GrayMuted, fontSize = 8.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val activeNow = info.activeMs + if (info.phase == LivePhase.SET) info.setElapsedMs else 0L
                val restNow = info.restMs + if (info.phase == LivePhase.REST) (info.restPlannedMs - info.restLeftMs).coerceAtLeast(0L) else 0L
                TimelineLegend(Blue, "做组 ${formatDuration(activeNow)}")
                TimelineLegend(BluePale, "休息 ${formatDuration(restNow)}")
                TimelineLegend(Color(0xFFE5E7EB), "未进行")
            }
        }
    }
}

@Composable
private fun TimelineLegend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(5.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(3.dp))
        Text(text, color = GrayText, fontSize = 8.sp)
    }
}

// ------------------------------------------------------------------ plans

@Composable
private fun ScheduleScreen(s: UiState, engine: Engine, onBack: () -> Unit) {
    val scroll = rememberScrollState()
    var editing by remember { mutableStateOf<ScheduleEntry?>(null) }
    var addingDay by remember { mutableStateOf<Int?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", color = GrayText, fontSize = 11.sp, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.weight(1f))
            Kicker("WEEK · 周计划")
        }
        Spacer(Modifier.height(8.dp))
        Text("周计划", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp)
        Text("每周重复 · 同一天可安排多个时段 · 时间可留空", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 3.dp))
        Spacer(Modifier.height(12.dp))

        for (day in 1..7) {
            val entries = s.schedules.filter { it.dayOfWeek == day }.sortedBy { it.sortKey }
            if (day > 1) Spacer(Modifier.height(8.dp))
            CardBox(padding = 12) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[day - 1],
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (entries.isEmpty()) "休息" else "${entries.size} 个时段", color = GrayMuted, fontSize = 8.sp)
                        Spacer(Modifier.weight(1f))
                        TextLink("＋ 添加", Blue) { addingDay = day }
                    }
                    if (entries.isEmpty()) {
                        Text("今天不安排训练，恢复一下", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 7.dp))
                    } else {
                        entries.forEach { entry ->
                            val planName = s.plans.firstOrNull { it.id == entry.planId }?.name ?: "计划已删除"
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 7.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Soft)
                                    .padding(horizontal = 9.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(entry.timeText(), color = Blue, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(78.dp))
                                Text(planName, color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(
                                    "编辑",
                                    color = GrayText,
                                    fontSize = 8.sp,
                                    modifier = Modifier
                                        .clickable { editing = entry }
                                        .padding(horizontal = 5.dp, vertical = 3.dp)
                                )
                                Text(
                                    "删除",
                                    color = Color(0xFFDC2626),
                                    fontSize = 8.sp,
                                    modifier = Modifier
                                        .clickable { engine.deleteSchedule(entry.id) }
                                        .padding(horizontal = 5.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, BlueSoft, RoundedCornerShape(14.dp))
                .clickable { addingDay = LocalDate.now().dayOfWeek.value },
            contentAlignment = Alignment.Center
        ) {
            Text("＋ 添加时段", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }

    val editEntry = editing
    if (addingDay != null || editEntry != null) {
        ScheduleEditDialog(
            initial = editEntry,
            initialDay = addingDay ?: editEntry?.dayOfWeek ?: 1,
            plans = s.plans,
            onDismiss = { addingDay = null; editing = null },
            onDelete = {
                if (editEntry != null) engine.deleteSchedule(editEntry.id)
                addingDay = null
                editing = null
            },
            onSave = { entry ->
                val without = s.schedules.filterNot { it.id == entry.id }
                engine.saveSchedules(without + entry)
                addingDay = null
                editing = null
            }
        )
    }
}

@Composable
private fun ScheduleEditDialog(
    initial: ScheduleEntry?,
    initialDay: Int,
    plans: List<Plan>,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (ScheduleEntry) -> Unit
) {
    var day by remember(initial?.id, initialDay) { mutableStateOf(initial?.dayOfWeek ?: initialDay) }
    var startText by remember(initial?.id) {
        mutableStateOf(initial?.startMinute?.let { ScheduleRules.clock(it) } ?: "")
    }
    var endText by remember(initial?.id) {
        mutableStateOf(initial?.endMinute?.let { ScheduleRules.clock(it) } ?: "")
    }
    var planId by remember(initial?.id) { mutableStateOf(initial?.planId ?: plans.firstOrNull()?.id ?: "") }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加训练时段" else "编辑训练时段", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Kicker("星期")
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..7).forEach { d ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (day == d) BluePale else Soft)
                                .border(1.dp, if (day == d) BlueSoft else Line, RoundedCornerShape(8.dp))
                                .clickable { day = d },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                listOf("一", "二", "三", "四", "五", "六", "日")[d - 1],
                                color = if (day == d) Blue else GrayText,
                                fontSize = 9.sp,
                                fontWeight = if (day == d) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = { startText = it.take(5) },
                            label = { Text("开始（可选）", fontSize = 9.sp) },
                            placeholder = { Text("--:--", fontSize = 11.sp, color = GrayMuted) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        if (startText.isNotEmpty()) {
                            Text(
                                "清空",
                                color = Blue,
                                fontSize = 8.sp,
                                modifier = Modifier
                                    .clickable { startText = "" }
                                    .padding(top = 3.dp, start = 2.dp)
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = endText,
                            onValueChange = { endText = it.take(5) },
                            label = { Text("结束（可选）", fontSize = 9.sp) },
                            placeholder = { Text("--:--", fontSize = 11.sp, color = GrayMuted) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        if (endText.isNotEmpty()) {
                            Text(
                                "清空",
                                color = Blue,
                                fontSize = 8.sp,
                                modifier = Modifier
                                    .clickable { endText = "" }
                                    .padding(top = 3.dp, start = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "留空表示当天不限时间；只填开始 = 从该时间起，只填结束 = 到该时间止。",
                    color = GrayMuted,
                    fontSize = 8.sp
                )

                Spacer(Modifier.height(8.dp))
                Kicker("常用时间")
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("07:00", "08:30", "12:00", "18:00").forEach { time ->
                        Box(
                            Modifier
                                .height(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Soft)
                                .border(1.dp, Line, RoundedCornerShape(8.dp))
                                .clickable {
                                    when {
                                        startText.isBlank() -> startText = time
                                        endText.isBlank() -> endText = time
                                        else -> endText = time
                                    }
                                }
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(time, color = GrayText, fontSize = 9.sp)
                        }
                    }
                }

                Spacer(Modifier.height(9.dp))
                Kicker("训练计划")
                Spacer(Modifier.height(5.dp))
                Column {
                    plans.take(6).forEach { p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (planId == p.id) BluePale else Color.Transparent)
                                .clickable { planId = p.id }
                                .padding(vertical = 8.dp, horizontal = 8.dp)
                        ) {
                            Text(p.name, color = Ink, fontSize = 11.sp, fontWeight = if (planId == p.id) FontWeight.Bold else FontWeight.Normal)
                            if (planId == p.id) {
                                Spacer(Modifier.weight(1f))
                                Text("✓", color = Blue, fontSize = 11.sp)
                            }
                        }
                    }
                }
                if (error.isNotEmpty()) {
                    Text(error, color = Color(0xFFDC2626), fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val start = if (startText.isBlank()) null else ScheduleRules.parseClock(startText)
                val end = if (endText.isBlank()) null else ScheduleRules.parseClock(endText)
                when {
                    startText.isNotBlank() && start == null -> error = "开始时间格式应为 HH:mm"
                    endText.isNotBlank() && end == null -> error = "结束时间格式应为 HH:mm"
                    start != null && end != null && end <= start -> error = "结束时间必须晚于开始时间"
                    planId.isBlank() -> error = "请选择训练计划"
                    else -> onSave(
                        ScheduleEntry(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            dayOfWeek = day,
                            startMinute = start,
                            endMinute = end,
                            planId = planId
                        )
                    )
                }
            }) { Text("保存", color = Blue) }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = onDelete) { Text("删除", color = Color(0xFFDC2626)) }
                }
                TextButton(onClick = onDismiss) { Text("取消", color = GrayText) }
            }
        },
        containerColor = Paper
    )
}

@Composable
private fun PlansScreen(
    s: UiState,
    engine: Engine,
    onEdit: (Plan) -> Unit,
    onNew: () -> Unit,
    onAiPlan: () -> Unit
) {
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
                Kicker("01 / PLANS · 计划")
                Text("训练计划", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, modifier = Modifier.padding(top = 5.dp))
            }
            Spacer(Modifier.weight(1f))
            TextLink("AI 制定", Blue) { onAiPlan() }
            Spacer(Modifier.width(12.dp))
            TextLink("＋ 新建", Blue) { onNew() }
        }

        Spacer(Modifier.height(16.dp))
        s.plans.forEach { plan ->
            CardBox(modifier = Modifier.padding(bottom = 9.dp), padding = 15) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(plan.name, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                        if (plan.id == s.activePlanId) {
                            Spacer(Modifier.width(7.dp))
                            Text(
                                "当前",
                                color = Blue,
                                fontSize = 8.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xFFF5F8FF))
                                    .border(1.dp, Color(0xFFC9D9F8), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        plan.exercises.joinToString(" · ") { it.name }.ifBlank { "还没有动作" },
                        color = GrayText,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        "${plan.exercises.size} 个动作 · ${plan.totalSets} 组 · 休息 ${plan.defaultRestSeconds}s",
                        color = GrayMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                    Spacer(Modifier.height(11.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(
                            Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Ink)
                                .clickable {
                                    engine.setActivePlan(plan.id)
                                    engine.startPlan(plan.id)
                                }
                                .padding(horizontal = 15.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("开始", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        TextLink("编辑", GrayText) { onEdit(plan) }
                        if (s.plans.size > 1) {
                            TextLink("删除", Color(0xFFDC2626)) { engine.deletePlan(plan.id) }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF7F8FA))
                .border(1.dp, Color(0xFFC9D6F2), RoundedCornerShape(14.dp))
                .clickable { onNew() },
            contentAlignment = Alignment.Center
        ) {
            Text("＋ 新建计划", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(24.dp))
    }
}

// ------------------------------------------------------------------ plan editor

@Composable
private fun PlanEditorScreen(plan: Plan, onBack: () -> Unit, onSave: (Plan) -> Unit) {
    var draft by remember(plan.id) { mutableStateOf(plan) }
    var showAdd by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val scroll = rememberScrollState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", color = GrayText, fontSize = 11.sp, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.weight(1f))
            Text(
                "保存",
                color = Blue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    error = when {
                        draft.name.isBlank() -> "计划名称不能为空"
                        draft.exercises.isEmpty() -> "至少添加 1 个动作"
                        draft.exercises.any { it.sets.isEmpty() } -> "每个动作至少 1 组"
                        else -> ""
                    }
                    if (error.isEmpty()) onSave(sanitizePlan(draft))
                }
            )
        }
        Spacer(Modifier.height(6.dp))
        Kicker("02 / EDIT · 编辑计划")

        Spacer(Modifier.height(14.dp))
        Kicker("计划名称")
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = draft.name,
            onValueChange = { draft = draft.copy(name = it) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp)
        )

        Spacer(Modifier.height(14.dp))
        RestPicker(
            label = "默认组间休息",
            value = draft.defaultRestSeconds,
            onChange = { draft = draft.copy(defaultRestSeconds = it.coerceIn(10, 600)) }
        )

        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Kicker("动作 · ${draft.exercises.size} 个 / ${draft.totalSets} 组")
            Text("每组目标至少填一项", color = GrayMuted, fontSize = 8.sp)
        }
        Spacer(Modifier.height(8.dp))

        draft.exercises.forEachIndexed { index, exercise ->
            ExerciseEditorCard(
                exercise = exercise,
                onChange = { updated ->
                    draft = draft.copy(
                        exercises = draft.exercises.mapIndexed { i, ex -> if (i == index) updated else ex }
                    )
                },
                onRemove = {
                    draft = draft.copy(exercises = draft.exercises.filterIndexed { i, _ -> i != index })
                }
            )
            Spacer(Modifier.height(8.dp))
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF7F8FA))
                .border(1.dp, Color(0xFFC9D6F2), RoundedCornerShape(14.dp))
                .clickable {
                    customName = ""
                    showAdd = true
                },
            contentAlignment = Alignment.Center
        ) {
            Text("＋ 添加动作", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        if (error.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(error, color = Color(0xFFDC2626), fontSize = 10.sp)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showAdd) {
        val used = draft.exercises.map { it.exerciseId }.toSet()
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("添加动作", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it.take(20) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                        placeholder = { Text("自定义动作名称，如：农夫行走", fontSize = 11.sp) }
                    )
                    TextButton(
                        enabled = customName.isNotBlank(),
                        onClick = {
                            val name = customName.trim()
                            if (name.isNotEmpty()) {
                                draft = draft.copy(
                                    exercises = draft.exercises + PlanExercise(
                                        exerciseId = "custom-${UUID.randomUUID()}",
                                        name = name,
                                        sets = listOf(PlanSet(reps = 8))
                                    )
                                )
                                customName = ""
                                showAdd = false
                            }
                        }
                    ) { Text("添加自定义动作", color = if (customName.isNotBlank()) Blue else GrayMuted) }
                    Text("或选择内置动作", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))
                    Exercise.DEFAULT.filter { it.id !in used }.forEach { ex ->
                        Text(
                            ex.name,
                            color = Ink,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    draft = draft.copy(
                                        exercises = draft.exercises + PlanExercise(
                                            exerciseId = ex.id,
                                            name = ex.name,
                                            sets = listOf(PlanSet(reps = 8))
                                        )
                                    )
                                    showAdd = false
                                }
                                .padding(vertical = 11.dp)
                        )
                    }
                    if (Exercise.DEFAULT.all { it.id in used }) {
                        Text("内置动作都加过了，可在计划里改动作名", color = GrayMuted, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdd = false }) { Text("取消", color = GrayText) }
            },
            containerColor = Paper
        )
    }
}

@Composable
private fun ExerciseEditorCard(exercise: PlanExercise, onChange: (PlanExercise) -> Unit, onRemove: () -> Unit) {
    CardBox(padding = 13) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(exercise.name, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("删除", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.clickable { onRemove() })
            }
            exercise.sets.forEachIndexed { setIndex, set ->
                // 只按"动作 + 组序号"做 key：不能用 set 本身，否则每次输入都会重建这一行、导致输入法收起
                key(exercise.exerciseId, setIndex) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("第 ${setIndex + 1} 组", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.width(40.dp))
                    NumberField(
                        value = set.reps,
                        onValue = { reps ->
                            onChange(exercise.copy(sets = exercise.sets.mapIndexed { i, st -> if (i == setIndex) st.copy(reps = reps) else st }))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Text("次", color = GrayMuted, fontSize = 8.sp)
                    DecimalField(
                        value = set.weightKg,
                        onValue = { kg ->
                            onChange(exercise.copy(sets = exercise.sets.mapIndexed { i, st -> if (i == setIndex) st.copy(weightKg = kg) else st }))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Text("kg", color = GrayMuted, fontSize = 8.sp)
                    Text(
                        "×",
                        color = GrayMuted,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable {
                                if (exercise.sets.size > 1) {
                                    onChange(exercise.copy(sets = exercise.sets.filterIndexed { i, _ -> i != setIndex }))
                                }
                            }
                            .padding(horizontal = 2.dp)
                    )
                }
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                "＋ 添加一组",
                color = Blue,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    val last = exercise.sets.lastOrNull()
                    onChange(exercise.copy(sets = exercise.sets + PlanSet(reps = last?.reps ?: 8, weightKg = last?.weightKg ?: 0.0)))
                }
            )
            Spacer(Modifier.height(7.dp))
            RestPicker(
                label = "动作休息",
                value = exercise.restSeconds,
                allowInherit = true,
                onChange = { seconds ->
                    onChange(exercise.copy(restSeconds = if (seconds <= 0) 0 else seconds.coerceIn(10, 600)))
                }
            )
        }
    }
}

// ------------------------------------------------------------------ history

// ------------------------------------------------------------------ detail

@Composable
private fun DetailScreen(
    session: Session,
    profile: BodyProfile,
    bodyRecords: List<BodyRecord>,
    onBack: () -> Unit,
    onExport: (Session) -> Unit,
    onDelete: (Session) -> Unit,
    onAnalyze: () -> Unit
) {
    val energy = remember(session, profile, bodyRecords) {
        Energy.estimate(session, profile, Energy.weightFor(session.startedAtMs, bodyRecords))
    }
    val scroll = rememberScrollState()
    val avg = session.avgHr
    val peak = session.peakHr
    val active = if (session.activeMs > 0) session.activeMs else session.sets.sumOf { it.durationMs }
    val rest = if (session.restMs > 0) session.restMs else session.rests.sumOf { it.durationMs }
    val planSets = if (session.planSets > 0) session.planSets else session.sets.size

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", color = GrayText, fontSize = 11.sp, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.weight(1f))
            Text(formatTime(session.startedAtMs), color = GrayMuted, fontSize = 9.sp)
            Spacer(Modifier.weight(1f))
            TextLink("导出", Blue) { onExport(session) }
        }
        Spacer(Modifier.height(6.dp))
        Kicker("DETAIL · 训练详情")
        Text(
            session.planName.ifBlank { "自由训练" },
            color = Ink,
            fontSize = 27.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.7).sp,
            modifier = Modifier.padding(top = 5.dp)
        )
        Text(
            "${session.sets.size} 组 · ${formatShortDuration(session.elapsedMs)} · 平均 $avg BPM",
            color = GrayMuted,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Paper)
                .border(1.dp, Line, RoundedCornerShape(18.dp))
        ) {
            DetailStat("总时长", formatDuration(session.elapsedMs), Modifier.weight(1f))
            DetailStat("训练时长", formatDuration(active), Modifier.weight(1f))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Paper)
                .border(1.dp, Line, RoundedCornerShape(18.dp))
                .padding(top = 0.dp)
        ) {
            DetailStat("休息总时长", formatDuration(rest), Modifier.weight(1f))
            DetailStat("组数", "${session.sets.size} / $planSets 组", Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Kicker("FULL SESSION · 全程心率")
                    Text("均 $avg · 峰 $peak", color = GrayMuted, fontSize = 9.sp)
                }
                SessionTimelineChart(session, Modifier.fillMaxWidth().height(246.dp).padding(top = 4.dp))
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Kicker("ZONES · 区间分布")
                    Text("组 / 休息已标注", color = GrayMuted, fontSize = 8.sp)
                }
                ZoneDistribution(session)
            }
        }

        Spacer(Modifier.height(10.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("ENERGY · 能量与强度")
                    Spacer(Modifier.weight(1f))
                    Text("按心率估算", color = GrayMuted, fontSize = 8.sp)
                }
                if (energy == null) {
                    Text(
                        if (session.hr.size < 2) "这次训练没有心率数据，无法估算卡路里"
                        else "完善身体档案（身高/年龄/性别）并记录体重后可估算卡路里",
                        color = GrayMuted,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                } else {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${energy.kcal}", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                        Text("kcal", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
                        Spacer(Modifier.weight(1f))
                        Text(
                            "有效训练 ${formatShortDuration(energy.effectiveMs)}",
                            color = TextSecondary,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    listOf(Zone.Z1, Zone.Z2, Zone.Z3, Zone.Z4, Zone.Z5).forEach { zone ->
                        val ms = energy.zoneMs[zone] ?: 0L
                        val minutes = (ms / 60_000L)
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(zoneTextColor(zone)))
                            Spacer(Modifier.width(6.dp))
                            Text(zone.label, color = Ink, fontSize = 9.sp, modifier = Modifier.width(34.dp))
                            Text(zone.rangeText(session.maxHr), color = GrayMuted, fontSize = 8.sp, modifier = Modifier.weight(1f))
                            Text("$minutes 分", color = GrayText, fontSize = 9.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("心率公式为估算值，力量训练含休息时可能有偏差，仅供参考", color = GrayMuted, fontSize = 8.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        CardBox(padding = 12) {
            Column {
                Kicker("EXERCISES · 动作汇总")
                session.byExercise().forEach { agg ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(agg.exerciseName, color = Ink, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        Text(
                            "总 ${formatShortDuration(agg.wallMs)} · 做组 ${formatShortDuration(agg.activeMs)}\n${agg.sets} 组 · 均 ${agg.avgHr} / 峰 ${agg.maxHr}",
                            color = GrayMuted,
                            fontSize = 9.sp,
                            textAlign = TextAlign.End,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        CardBox(padding = 12) {
            Column {
                Kicker("SETS · 每组明细")
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("组", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.weight(1f))
                    Text("组时长", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
                    Text("组后休息", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                    Text("心率", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.width(54.dp), textAlign = TextAlign.End)
                }
                session.sets.forEach { set ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF0F1F3)))
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        val weight = session.effectiveWeightKg(set)
                        val load = if (weight > 0 && set.reps > 0) {
                            " · " + (if (weight % 1.0 == 0.0) weight.toInt().toString() else String.format(Locale.US, "%.1f", weight)) +
                                "kg×${set.reps}"
                        } else ""
                        Text("${set.exerciseName} ${set.index}$load", color = Ink, fontSize = 9.sp, modifier = Modifier.weight(1f))
                        Text(formatDuration(set.durationMs), color = GrayText, fontSize = 9.sp, modifier = Modifier.width(58.dp), textAlign = TextAlign.End)
                        val rest = session.restAfter(set.index)
                        Text(
                            when {
                                rest == null -> "—"
                                rest.skipped -> "跳过"
                                else -> formatShortDuration(rest.durationMs)
                            },
                            color = GrayText,
                            fontSize = 9.sp,
                            modifier = Modifier.width(52.dp),
                            textAlign = TextAlign.End
                        )
                        Text("${set.avgHr}/${set.maxHr}", color = GrayText, fontSize = 9.sp, modifier = Modifier.width(54.dp), textAlign = TextAlign.End)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("AI · 训练分析")
                    Spacer(Modifier.weight(1f))
                    TextLink(if (session.aiAnalysis.isBlank()) "开始分析" else "重新分析", Blue) { onAnalyze() }
                }
                if (session.aiAnalysis.isBlank()) {
                    Text(
                        "让 AI 结合这次训练和最近趋势，给出负荷、恢复与下次建议。",
                        color = GrayMuted,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    Text(
                        "生成于 ${formatTime(session.aiAnalysisAtMs)}",
                        color = GrayMuted,
                        fontSize = 8.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        session.aiAnalysis,
                        color = Ink,
                        fontSize = 11.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("AI 建议仅供参考，不能替代专业教练或医生", color = GrayMuted, fontSize = 8.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "删除这条记录",
            color = Color(0xFFDC2626),
            fontSize = 10.sp,
            modifier = Modifier
                .clickable { onDelete(session) }
                .padding(vertical = 8.dp)
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DetailStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(12.dp)) {
        Text(label, color = GrayMuted, fontSize = 9.sp)
        Text(value, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun SessionTimelineChart(session: Session, modifier: Modifier = Modifier) {
    val palette = listOf(Blue, Color(0xFF0F766E), Color(0xFFB45309), Color(0xFF7C3AED))
    val groups = remember(session) {
        session.sets.groupBy { it.exerciseId }.values
            .map { it.sortedBy { s -> s.startMs } }
            .sortedBy { group -> group.first().startMs }
    }
    val hm = remember { java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Asia/Shanghai")) }
    // 心率采样可能早于 startedAtMs（开始计划后、开始本组前已在采样），时间轴要覆盖采样范围
    val range = remember(session) {
        ChartMath.chartRange(session.startedAtMs, session.endedAtMs, session.hr)
    }
    val chartStart = range.first
    val chartEnd = range.second

    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val left = 34.dp.toPx()
            val right = size.width - 4.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 38.dp.toPx()
            val minBpm = 60f
            val maxBpm = maxOf(180, session.peakHr + 10).toFloat()
            fun xAt(t: Long): Float = left + ChartMath.xFraction(t, chartStart, chartEnd) * (right - left)
            fun yAt(bpm: Number): Float = bottom - ChartMath.yFraction(bpm.toFloat(), minBpm, maxBpm) * (bottom - top)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.DEFAULT
                color = GrayMuted.toArgb()
                textSize = 7.dp.toPx()
            }
            fun text(value: String, x: Float, y: Float, color: Color = GrayMuted, size: Float = 7f, align: Paint.Align = Paint.Align.CENTER) {
                paint.color = color.toArgb()
                paint.textSize = size * density
                paint.textAlign = align
                drawContext.canvas.nativeCanvas.drawText(value, x, y, paint)
            }

            // y-grid
            listOf(60, 90, 120, 150, 180).forEach { bpm ->
                val y = yAt(bpm)
                drawLine(Color(0xFFE5E7EB), Offset(left, y), Offset(right, y), 1f)
                text("$bpm", left - 4.dp.toPx(), y + 2.5.dp.toPx(), GrayMuted, 7f, Paint.Align.RIGHT)
            }

            // action bands + set/rest structure
            groups.forEachIndexed { index, group ->
                val color = palette[index % palette.size]
                val gStart = group.first().startMs
                val gEnd = group.last().endMs
                val x1 = xAt(gStart)
                val x2 = xAt(gEnd)
                drawRect(color.copy(alpha = 0.09f), Offset(x1, top), androidx.compose.ui.geometry.Size((x2 - x1).coerceAtLeast(1f), bottom - top))
                var prevEnd = gStart
                group.forEach { set ->
                    if (set.startMs > prevEnd) {
                        drawRect(Color.White.copy(alpha = 0.62f), Offset(xAt(prevEnd), top), androidx.compose.ui.geometry.Size((xAt(set.startMs) - xAt(prevEnd)).coerceAtLeast(1f), bottom - top))
                    }
                    drawLine(color.copy(alpha = 0.65f), Offset(xAt(set.startMs), top), Offset(xAt(set.startMs), bottom), 1.dp.toPx())
                    drawLine(color, Offset(xAt(set.startMs), bottom - 6.dp.toPx()), Offset(xAt(set.startMs), bottom), 2.dp.toPx())
                    prevEnd = set.endMs
                }
                drawLine(color.copy(alpha = 0.65f), Offset(x2, top), Offset(x2, bottom), 1.dp.toPx())
            }

            // x-axis time labels
            drawLine(Color(0xFFCBD5E1), Offset(left, bottom), Offset(right, bottom), 1.dp.toPx())
            text(hm.format(java.time.Instant.ofEpochMilli(chartStart)), left, bottom + 12.dp.toPx(), GrayMuted, 7f, Paint.Align.LEFT)
            text(hm.format(java.time.Instant.ofEpochMilli(chartEnd)), right, bottom + 12.dp.toPx(), GrayMuted, 7f, Paint.Align.RIGHT)

            // HR curve
            if (session.hr.size >= 2) {
                val path = Path()
                val raw = session.hr
                val step = (raw.size / 500).coerceAtLeast(1)
                val samples = if (step == 1) raw else raw.filterIndexed { i, _ -> i % step == 0 || i == raw.lastIndex }
                samples.forEachIndexed { i, sample ->
                    val x = xAt(sample.tMs)
                    val y = yAt(sample.bpm)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Ink, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            // action labels under the axis
            groups.forEachIndexed { index, group ->
                val color = palette[index % palette.size]
                val center = xAt((group.first().startMs + group.last().endMs) / 2)
                val name = group.first().exerciseName
                text(name, center, bottom + 24.dp.toPx(), color, 8f, Paint.Align.CENTER)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            groups.forEachIndexed { index, group ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(palette[index % palette.size]))
                    Spacer(Modifier.width(3.dp))
                    Text(group.first().exerciseName, color = GrayText, fontSize = 7.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(BluePale))
                Spacer(Modifier.width(3.dp))
                Text("组间休息", color = GrayText, fontSize = 7.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(Ink))
                Spacer(Modifier.width(3.dp))
                Text("心率", color = GrayText, fontSize = 7.sp)
            }
        }
    }
}

@Composable
private fun HrChart(session: Session, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val plotLeft = 30.dp.toPx()
        val plotRight = w
        val plotTop = 0f
        val plotBottom = h
        val minBpm = 60f
        val maxBpm = 190f

        // 区间底色
        val bands = listOf(
            0.90f to Color(0xFFFEF2F2),
            0.80f to Color(0xFFFFF7ED),
            0.70f to Color(0xFFFEFCE8),
            0.60f to Color(0xFFF0FDF4),
            0.00f to Color(0xFFEFF6FF)
        )
        var lastY = plotTop
        bands.forEach { (pct, color) ->
            val y = plotTop + (1f - pct) * (plotBottom - plotTop)
            drawRect(color, Offset(plotLeft, y), androidx.compose.ui.geometry.Size(plotRight - plotLeft, lastY - y))
            lastY = y
        }

        // 横向网格
        listOf(0.25f, 0.5f, 0.75f).forEach { f ->
            drawLine(Color(0xFFE5E7EB), Offset(plotLeft, plotTop + f * (plotBottom - plotTop)), Offset(plotRight, plotTop + f * (plotBottom - plotTop)), 1f)
        }

        if (session.hr.size >= 2) {
            val raw = session.hr
            val step = (raw.size / 600).coerceAtLeast(1)
            val samples = if (step == 1) raw else raw.filterIndexed { index, _ ->
                index % step == 0 || index == raw.lastIndex
            }
            val t0 = session.startedAtMs.toFloat()
            val t1 = (session.endedAtMs ?: raw.last().tMs).toFloat().coerceAtLeast(t0 + 1f)
            val path = Path()
            samples.forEachIndexed { i, sample ->
                val x = plotLeft + ((sample.tMs - t0) / (t1 - t0)).coerceIn(0f, 1f) * (plotRight - plotLeft)
                val y = plotTop + (1f - ((sample.bpm - minBpm) / (maxBpm - minBpm)).coerceIn(0f, 1f)) * (plotBottom - plotTop)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Blue, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        } else if (session.hr.size == 1) {
            val sample = session.hr.first()
            val x = plotLeft + (plotRight - plotLeft) / 2f
            val y = plotTop + (1f - ((sample.bpm - minBpm) / (maxBpm - minBpm)).coerceIn(0f, 1f)) * (plotBottom - plotTop)
            drawCircle(Blue, 3.dp.toPx(), Offset(x, y))
        }

        // 组标记
        session.sets.forEach { set ->
            val t0 = session.startedAtMs.toFloat()
            val t1 = (session.endedAtMs ?: session.hr.lastOrNull()?.tMs ?: (session.startedAtMs + 1)).toFloat().coerceAtLeast(t0 + 1f)
            val x = plotLeft + ((set.startMs - t0) / (t1 - t0)).coerceIn(0f, 1f) * (plotRight - plotLeft)
            drawLine(Color(0xFFD1D5DB), Offset(x, plotTop), Offset(x, plotBottom), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3f, 4f)))
        }
    }
}

@Composable
private fun ZoneDistribution(session: Session) {
    val dist = remember(session) { Zone.distribution(session.hr, session.maxHr) }
    val total = dist.values.sum().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).padding(top = 2.dp)) {
        Zone.entries.filter { it != Zone.REST }.forEach { zone ->
            val n = dist[zone] ?: 0
            if (n > 0) {
                Box(
                    Modifier
                        .weight(n.toFloat())
                        .fillMaxHeight()
                        .background(zoneTextColor(zone).copy(alpha = 0.55f))
                )
            }
        }
    }
    Spacer(Modifier.height(7.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Zone.entries.filter { it != Zone.REST }.forEach { zone ->
            val pct = ((dist[zone] ?: 0) * 100 / total)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(5.dp).clip(RoundedCornerShape(2.dp)).background(zoneTextColor(zone).copy(alpha = 0.6f)))
                Spacer(Modifier.width(3.dp))
                Text("${zone.label} $pct%", color = GrayText, fontSize = 8.sp)
            }
        }
    }
}

// ------------------------------------------------------------------ settings

@Composable
private fun SettingsScreen(
    s: UiState,
    engine: Engine,
    updateState: UpdateState,
    onExportAll: () -> Unit,
    onOpenAiSettings: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    var showFeedbackFallback by remember { mutableStateOf(false) }
    var showHrDialog by remember { mutableStateOf(false) }
    var showHrHelp by remember { mutableStateOf(false) }
    var showUpdateSource by remember { mutableStateOf(false) }
    var sourceDraft by remember { mutableStateOf("") }
    val updateManager = remember { UpdateManager.get() }
    val context = LocalContext.current
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Kicker("03 / SETTINGS · 设置")
        Text("设置", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, modifier = Modifier.padding(top = 5.dp))

        Spacer(Modifier.height(14.dp))
        CardBox(padding = 12) {
            Column {
                Text("心率区间", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "用最大心率把心率分成 5 档，训练时按档位判断强度。数值只是参考，不是医疗指标。",
                    color = GrayMuted,
                    fontSize = 9.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("最大心率", color = Ink, fontSize = 11.sp)
                    TextLink("按年龄估算", Blue) { showHrDialog = true }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SmallButton("−") { engine.setMaxHr((s.maxHr - 5).coerceAtLeast(120)) }
                    Text(
                        "${s.maxHr} BPM",
                        color = Ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showHrDialog = true }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                    SmallButton("＋") { engine.setMaxHr((s.maxHr + 5).coerceAtMost(210)) }
                }
                Spacer(Modifier.height(10.dp))
                listOf(Zone.Z1, Zone.Z2, Zone.Z3, Zone.Z4, Zone.Z5).forEach { zone ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(zoneTextColor(zone)))
                        Spacer(Modifier.width(7.dp))
                        Text(zone.label, color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                        Text(zone.rangeText(s.maxHr), color = GrayText, fontSize = 9.sp, modifier = Modifier.weight(1f))
                        Text(zonePurpose(zone), color = GrayMuted, fontSize = 8.sp)
                    }
                }
                Text(
                    "按最大心率 ${s.maxHr} 计算；低于 50% 也归入热身。",
                    color = GrayMuted,
                    fontSize = 8.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(9.dp))
        CardBox(padding = 12) {
            Column {
                Text("休息提醒", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("震动", color = Ink, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Switch(checked = s.restVibrate, onCheckedChange = {
                        engine.setRestAlert(it, s.restSound, s.restTone)
                    })
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("提示音", color = Ink, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Switch(checked = s.restSound, onCheckedChange = {
                        engine.setRestAlert(s.restVibrate, it, s.restTone)
                    })
                }
                Spacer(Modifier.height(7.dp))
                Segmented(
                    options = listOf("beep", "chime", "double"),
                    selected = s.restTone,
                    label = {
                        when (it) {
                            "chime" -> "清脆"
                            "double" -> "双音"
                            else -> "短音"
                        }
                    }
                ) { tone ->
                    engine.setRestAlert(s.restVibrate, s.restSound, tone)
                    if (s.restSound) engine.previewRestTone(tone)
                }
                Spacer(Modifier.height(10.dp))
                Kicker("强度")
                Spacer(Modifier.height(5.dp))
                Segmented(
                    options = listOf(RestAlerts.STRENGTH_STANDARD, RestAlerts.STRENGTH_STRONG),
                    selected = s.restAlertStrength,
                    label = { if (it == RestAlerts.STRENGTH_STRONG) "强（更长更明显）" else "标准" }
                ) { engine.setRestAlertStrength(it) }
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("结束前 3 秒提醒", color = Ink, fontSize = 11.sp)
                        Text("休息结束前先短促提示一次", color = GrayMuted, fontSize = 8.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    Switch(checked = s.restCountdown, onCheckedChange = { engine.setRestCountdown(it) })
                }
                Spacer(Modifier.height(10.dp))
                SecondaryButton("测试提醒", Modifier.fillMaxWidth()) { engine.previewRestAlert() }
                Spacer(Modifier.height(8.dp))
                Text(
                    "提示音走「闹钟」通道，免打扰开启时请在系统里允许闹钟声音；完全静音模式下只能靠震动。",
                    color = GrayMuted,
                    fontSize = 8.sp,
                    lineHeight = 13.sp
                )
            }
        }

        Spacer(Modifier.height(9.dp))
        CardBox(padding = 12) {
            Column {
                Text("心率设备", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BandLinkIndicator(s) {
                        if (s.bleState !is BleState.Connected) engine.startScan(false)
                    }
                    Spacer(Modifier.weight(1f))
                    TextLink("扫描", Blue) { engine.startScan(false) }
                }
                if (s.devices.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    s.devices.take(4).forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().clickable { engine.connectHr(d.address) }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(d.name.ifBlank { "未命名设备" }, color = Ink, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            Text(d.address, color = GrayMuted, fontSize = 8.sp)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "支持标准 BLE 心率广播（0x180D）的设备；小米手环需在小米运动健康中开启「心率广播」",
                    color = GrayMuted,
                    fontSize = 8.sp,
                    lineHeight = 12.sp
                )
                Spacer(Modifier.height(5.dp))
                TextLink("支持哪些设备？", Blue) { showHrHelp = true }
            }
        }

        Spacer(Modifier.height(9.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("AI 教练", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "实验性",
                        color = Blue,
                        fontSize = 8.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFFF5F8FF))
                            .border(1.dp, Color(0xFFC9D9F8), RoundedCornerShape(999.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        !s.aiConfigured -> "未配置：填写 Base URL、模型和 API Key 后可用"
                        !s.aiConsent -> "已配置 · 尚未授权（推荐开启数据授权）"
                        else -> "已配置 · 已授权"
                    },
                    color = GrayMuted,
                    fontSize = 9.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextLink("打开设置", Blue) { onOpenAiSettings() }
                    Text("在首页、计划页和数据页也能进入 AI", color = GrayMuted, fontSize = 8.sp)
                }
            }
        }

        Spacer(Modifier.height(9.dp))
        CardBox(padding = 12) {
            Column {
                Text("数据", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("导出全部训练 CSV", color = Ink, fontSize = 11.sp)
                    TextLink("导出", Blue) { onExportAll() }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("清空所有训练记录", color = Color(0xFFDC2626), fontSize = 11.sp, modifier = Modifier.clickable { confirmClear = true })
                    Text("›", color = GrayMuted, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(9.dp))
        CardBox(padding = 12) {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("软件更新", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("v${BuildConfig.VERSION_NAME}", color = GrayMuted, fontSize = 9.sp)
                }
                Spacer(Modifier.height(6.dp))
                when (updateState) {
                    is UpdateState.Idle -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("检查是否有新版本", color = GrayText, fontSize = 10.sp)
                            TextLink("检查更新", Blue) { updateManager.check(force = true) }
                        }
                    }

                    is UpdateState.Checking -> Text("正在检查更新…", color = GrayText, fontSize = 10.sp)

                    is UpdateState.UpToDate -> Text("已是最新版本", color = GrayText, fontSize = 10.sp)

                    is UpdateState.Available -> {
                        val m = updateState.manifest
                        Text(
                            if (m.isImportantFor(BuildConfig.VERSION_CODE)) "重要更新 v${m.versionName}" else "发现新版本 v${m.versionName}",
                            color = Ink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${UpdateManifest.formatSize(m.sizeBytes)} · ${m.changelogLines().firstOrNull() ?: "稳定性改进"}",
                            color = GrayMuted,
                            fontSize = 9.sp,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextLink("稍后", GrayText) { updateManager.reset() }
                            TextLink("下载并安装", Blue) { updateManager.download() }
                        }
                    }

                    is UpdateState.Downloading -> {
                        val total = updateState.totalBytes.coerceAtLeast(1L)
                        val fraction = (updateState.downloadedBytes.toFloat() / total).coerceIn(0f, 1f)
                        Text(
                            "下载中 ${(fraction * 100).toInt()}% · ${UpdateManifest.formatSize(updateState.downloadedBytes)} / ${UpdateManifest.formatSize(updateState.totalBytes)}",
                            color = GrayText,
                            fontSize = 9.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = Blue,
                            trackColor = Line
                        )
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                            TextLink("取消", GrayText) { updateManager.cancel() }
                        }
                    }

                    is UpdateState.Verifying -> Text("下载完成，正在校验…", color = GrayText, fontSize = 10.sp)

                    is UpdateState.Ready -> {
                        Text("已下载 v${updateState.manifest.versionName}，可以安装", color = Ink, fontSize = 10.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextLink("取消", GrayText) { updateManager.reset() }
                            if (s.sessionActive) {
                                Text("训练中暂不安装", color = GrayMuted, fontSize = 9.sp)
                            } else {
                                TextLink("安装", Blue) { updateManager.install(context) }
                            }
                        }
                    }

                    is UpdateState.NeedInstallPermission -> {
                        Text("需要允许「安装未知应用」才能升级", color = Ink, fontSize = 10.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextLink("去授权", Blue) {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }
                            }
                            if (!s.sessionActive) {
                                TextLink("安装", Blue) { updateManager.install(context) }
                            }
                        }
                    }

                    is UpdateState.Installing -> Text("正在调起系统安装器…", color = GrayText, fontSize = 10.sp)

                    is UpdateState.Success -> Text("安装完成；如未自动重启，请重新打开律动。", color = GrayText, fontSize = 10.sp)

                    is UpdateState.Failed -> {
                        Text(updateState.message, color = Color(0xFFDC2626), fontSize = 9.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                            TextLink("重试", Blue) { updateManager.check(force = true) }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Divider()
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("自动检查更新", color = Ink, fontSize = 10.sp)
                        Text("每天最多一次，训练中不检查", color = GrayMuted, fontSize = 8.sp)
                    }
                    Switch(checked = updateManager.autoCheckEnabled(), onCheckedChange = { updateManager.setAutoCheckEnabled(it) })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("仅 Wi-Fi 下载", color = Ink, fontSize = 10.sp)
                        Text("避免消耗移动流量", color = GrayMuted, fontSize = 8.sp)
                    }
                    Switch(checked = updateManager.wifiOnly(), onCheckedChange = { updateManager.setWifiOnly(it) })
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp).clickable {
                        sourceDraft = if (updateManager.isUsingDefaultSource()) "" else updateManager.manifestUrl()
                        showUpdateSource = true
                    },
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("更新源", color = Ink, fontSize = 10.sp)
                    Text(
                        if (updateManager.isUsingDefaultSource()) "默认源" else "自定义",
                        color = GrayMuted,
                        fontSize = 9.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(9.dp))
        CardBox(padding = 12) {
            Column {
                Text("关于", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("版本", color = Ink, fontSize = 11.sp)
                    Text(BuildConfig.VERSION_NAME, color = GrayMuted, fontSize = 10.sp)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clickable {
                            val sent = runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:2261265323@qq.com")).apply {
                                        putExtra(Intent.EXTRA_SUBJECT, "律动 v${BuildConfig.VERSION_NAME} 反馈")
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "版本：${BuildConfig.VERSION_NAME}\n" +
                                                "机型：${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                                                "Android：${android.os.Build.VERSION.RELEASE}\n\n" +
                                                "问题/建议：\n"
                                        )
                                    }
                                )
                            }.isSuccess
                            if (!sent) showFeedbackFallback = true
                        },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("反馈与建议", color = Ink, fontSize = 11.sp)
                        Text("2261265323@qq.com", color = Blue, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    Text("›", color = GrayMuted, fontSize = 14.sp)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    if (showFeedbackFallback) {
        AlertDialog(
            onDismissRequest = { showFeedbackFallback = false },
            title = { Text("反馈邮箱", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("没有找到可用的邮件应用，可以复制邮箱后手动发送。", color = GrayText, fontSize = 10.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("2261265323@qq.com", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("反馈邮箱", "2261265323@qq.com"))
                    showFeedbackFallback = false
                }) { Text("复制邮箱", color = Blue) }
            },
            dismissButton = {
                TextButton(onClick = { showFeedbackFallback = false }) { Text("关闭", color = GrayText) }
            },
            containerColor = Paper
        )
    }

    if (showUpdateSource) {
        AlertDialog(
            onDismissRequest = { showUpdateSource = false },
            title = { Text("更新源", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "留空使用内置默认源（正式包为 GitHub Releases）；国内可填 OSS/Gitee 等 HTTPS 清单地址。",
                        color = GrayText,
                        fontSize = 10.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = sourceDraft,
                        onValueChange = { sourceDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                        placeholder = { Text("https://…/update.json", fontSize = 11.sp) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    updateManager.setManifestUrl(sourceDraft)
                    showUpdateSource = false
                    updateManager.check(force = true)
                }) { Text("保存", color = Blue) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        updateManager.resetManifestUrl()
                        sourceDraft = ""
                        showUpdateSource = false
                        updateManager.check(force = true)
                    }) { Text("恢复默认", color = GrayText) }
                    TextButton(onClick = { showUpdateSource = false }) { Text("取消", color = GrayText) }
                }
            },
            containerColor = Paper
        )
    }

    if (showHrDialog) {
        HeartRateDialog(
            current = s.maxHr,
            birthYear = s.bodyProfile.birthYear,
            onDismiss = { showHrDialog = false },
            onApply = {
                engine.setMaxHr(it)
                showHrDialog = false
            }
        )
    }

    if (showHrHelp) {
        AlertDialog(
            onDismissRequest = { showHrHelp = false },
            title = { Text("支持哪些设备？", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("可以连接", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    listOf(
                        "任何广播标准 BLE 心率服务（0x180D）的设备",
                        "小米手环（在小米运动健康里开启「心率广播」）",
                        "部分手表、心率胸带（如 Polar 等）"
                    ).forEach { line ->
                        Text("· $line", color = GrayText, fontSize = 9.sp, lineHeight = 15.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("不能连接", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    listOf(
                        "使用厂商私有协议、不广播标准心率服务的设备",
                        "Apple Watch（不向第三方 App 广播标准 BLE 心率）",
                        "没有开启「心率广播 / 广播心率」的设备"
                    ).forEach { line ->
                        Text("· $line", color = GrayText, fontSize = 9.sp, lineHeight = 15.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "不同品牌开启方式不同，通常在设备的「设置 → 心率广播 / 广播心率」。本 App 目前仅支持 Android。",
                        color = GrayMuted,
                        fontSize = 8.sp,
                        lineHeight = 13.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showHrHelp = false }) { Text("知道了", color = Blue) }
            },
            containerColor = Paper
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空训练记录？") },
            text = { Text("会删除本机所有训练历史，不可恢复。", color = GrayText, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    engine.clearSessions()
                    confirmClear = false
                }) { Text("清空", color = Color(0xFFDC2626)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消", color = GrayText) }
            },
            containerColor = Paper
        )
    }
}

@Composable
private fun HeartRateDialog(
    current: Int,
    birthYear: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    var maxText by remember { mutableStateOf(current.toString()) }
    var ageText by remember {
        mutableStateOf(if (birthYear > 0) (LocalDate.now().year - birthYear).toString() else "")
    }
    var error by remember { mutableStateOf("") }
    val age = ageText.toIntOrNull()
    val estimated = age?.takeIf { it in 10..90 }?.let { (208 - 0.7 * it).toInt().coerceIn(120, 210) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("最大心率", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("手动输入 120–210，或按年龄用 Tanaka 公式估算：208 − 0.7 × 年龄。", color = GrayMuted, fontSize = 9.sp, lineHeight = 14.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = maxText,
                    onValueChange = { maxText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("最大心率 BPM", fontSize = 9.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ageText,
                        onValueChange = { ageText = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("年龄", fontSize = 9.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp)
                    )
                    TextLink("按年龄估算", Blue) {
                        if (estimated != null) {
                            maxText = estimated.toString()
                            error = ""
                        } else {
                            error = "年龄应在 10–90 之间"
                        }
                    }
                }
                if (birthYear > 0) {
                    val profileAge = LocalDate.now().year - birthYear
                    val profileHr = (208 - 0.7 * profileAge).toInt().coerceIn(120, 210)
                    TextLink("用档案年龄（$profileAge 岁 → $profileHr BPM）", GrayText) {
                        ageText = profileAge.toString()
                        maxText = profileHr.toString()
                        error = ""
                    }
                }
                if (estimated != null) {
                    Text("估算结果：$estimated BPM", color = GrayText, fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                }
                if (error.isNotEmpty()) {
                    Text(error, color = Color(0xFFDC2626), fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val value = maxText.toIntOrNull()
                if (value == null || value !in 120..210) {
                    error = "请输入 120–210 之间的数值"
                } else {
                    onApply(value)
                }
            }) { Text("保存", color = Blue) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = GrayText) }
        },
        containerColor = Paper
    )
}

@Composable
private fun UpdateAvailableDialog(
    manifest: UpdateManifest,
    currentVersion: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit
) {
    val important = manifest.isImportantFor(BuildConfig.VERSION_CODE)
    AlertDialog(
        onDismissRequest = { if (!important) onDismiss() },
        title = {
            Text(
                if (important) "重要更新 v${manifest.versionName}" else "发现新版本 v${manifest.versionName}",
                color = Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text("$currentVersion → ${manifest.versionName}", color = GrayText, fontSize = 10.sp)
                Text(UpdateManifest.formatSize(manifest.sizeBytes), color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 3.dp))
                Spacer(Modifier.height(8.dp))
                manifest.changelogLines().take(6).forEach { line ->
                    Text("· $line", color = Ink, fontSize = 11.sp, lineHeight = 16.sp)
                }
                if (manifest.changelogLines().isEmpty()) {
                    Text("· 稳定性改进与细节优化", color = Ink, fontSize = 11.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text("升级会保留训练计划与历史记录。", color = GrayMuted, fontSize = 9.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) { Text("下载并安装", color = Blue) }
        },
        dismissButton = if (important) {
            null
        } else {
            { TextButton(onClick = onDismiss) { Text("稍后", color = GrayText) } }
        },
        containerColor = Paper
    )
}

@Composable
private fun UpdateInstallDialog(
    manifest: UpdateManifest,
    needPermission: Boolean,
    onInstall: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (needPermission) "需要安装权限" else "安装 v${manifest.versionName}",
                color = Ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                if (needPermission) {
                    "Android 需要你允许「律动」安装未知应用，授权后返回即可继续升级。"
                } else {
                    "已下载并通过签名校验，是否立即安装？升级会保留训练数据。"
                },
                color = GrayText,
                fontSize = 11.sp,
                lineHeight = 17.sp
            )
        },
        confirmButton = {
            TextButton(onClick = if (needPermission) onOpenSettings else onInstall) {
                Text(if (needPermission) "去授权" else "安装", color = Blue)
            }
        },
        dismissButton = {
            Row {
                if (needPermission) {
                    TextButton(onClick = onInstall) { Text("已授权，继续", color = Blue) }
                }
                TextButton(onClick = onDismiss) { Text("稍后", color = GrayText) }
            }
        },
        containerColor = Paper
    )
}

@Composable
private fun ExercisePickerDialog(
    exercises: List<Exercise>,
    currentId: String?,
    onDismiss: () -> Unit,
    onPick: (Exercise) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("切换动作", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                exercises.forEach { ex ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(ex) }
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ex.name, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        if (ex.name == currentId) Text("当前", color = Blue, fontSize = 9.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = GrayText) }
        },
        containerColor = Paper
    )
}
