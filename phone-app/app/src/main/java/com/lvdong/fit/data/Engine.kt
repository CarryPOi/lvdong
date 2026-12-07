package com.lvdong.fit.data

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import com.lvdong.fit.ble.BleDevice
import com.lvdong.fit.ble.BleState
import com.lvdong.fit.ble.HeartRateClient
import com.lvdong.fit.ai.CoachContext
import com.lvdong.fit.core.BodyData
import com.lvdong.fit.core.BodyProfile
import com.lvdong.fit.core.BodyRecord
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.HrParser
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.PlanSet
import com.lvdong.fit.core.RestRecord
import com.lvdong.fit.core.ScheduleDraft
import com.lvdong.fit.core.ScheduleEntry
import com.lvdong.fit.core.ScheduleRules
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SessionSummary
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.core.Zone
import com.lvdong.fit.service.TrainingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class LivePhase { READY, SET, REST, PAUSED, SUMMARY }

/** 训练页需要的实时状态快照。 */
data class LivePlanExercise(
    val name: String,
    val setCount: Int,
    val doneSets: Int,
    val current: Boolean
)

data class LiveUi(
    val phase: LivePhase,
    val planId: String,
    val planName: String,
    val exerciseName: String,
    val exerciseIndex: Int,
    val exerciseCount: Int,
    val setIndex: Int,
    val setCount: Int,
    val setsDone: Int,
    val planSets: Int,
    val targetText: String,
    val targetReps: Int,
    val targetWeightKg: Double,
    val targetDurationSec: Int,
    val actualReps: Int,
    val actualWeightKg: Double,
    val totalElapsedMs: Long,
    val setElapsedMs: Long,
    val restLeftMs: Long,
    val restPlannedMs: Long,
    val paused: Boolean,
    val sets: List<SetRecord>,
    val rests: List<RestRecord>,
    val activeMs: Long,
    val restMs: Long,
    val restSeconds: Int,
    val planExercises: List<LivePlanExercise> = emptyList()
)

/** 手机端全部可观察状态。 */
data class UiState(
    val bleState: BleState = BleState.Idle,
    val devices: List<BleDevice> = emptyList(),
    val hrDeviceName: String = "",
    val hr: Int = 0,
    val zone: Zone = Zone.REST,
    val hrHistory: List<Int> = emptyList(),
    val liveSets: List<SetRecord> = emptyList(),
    val hrSource: String = "未连接",
    val sessionActive: Boolean = false,
    val paused: Boolean = false,
    val elapsedMs: Long = 0,
    val exerciseId: String = "squat",
    val exerciseName: String = "深蹲",
    val setIndex: Int = 0,
    val totalSets: Int = 0,
    val restLeftMs: Long = 0,
    val restSeconds: Int = 90,
    val maxHr: Int = 190,
    val sessions: List<Session> = emptyList(),
    val lastSummary: SessionSummary? = null,
    val exercises: List<Exercise> = Exercise.DEFAULT,
    val error: String? = null,
    val clock: String = "--:--:--",
    val plans: List<Plan> = emptyList(),
    val activePlanId: String = "",
    val schedules: List<ScheduleEntry> = emptyList(),
    val restVibrate: Boolean = true,
    val restSound: Boolean = true,
    val restTone: String = "beep",
    val restAlertStrength: String = RestAlerts.STRENGTH_STANDARD,
    val restCountdown: Boolean = false,
    val bodyProfile: BodyProfile = BodyProfile(),
    val bodyRecords: List<BodyRecord> = emptyList(),
    val aiConsent: Boolean = false,
    val aiConfigured: Boolean = false,
    val liveInfo: LiveUi? = null
)

/**
 * 单例引擎：串起 手环通道 / BLE 心率 / 训练状态机 / 存储。
 * 由 Application 初始化；前台服务只负责让进程常驻并显示通知。
 */
class Engine private constructor(private val app: Application) {

    companion object {
        @Volatile
        private var instance: Engine? = null

        fun init(app: Application): Engine = instance ?: synchronized(Engine::class.java) {
            instance ?: Engine(app).also { instance = it }
        }

        fun get(): Engine = instance ?: error("Engine 尚未初始化")
    }

    private class LiveSession(
        val id: String,
        var startedAtMs: Long,
        var plan: Plan?,
        val order: List<Exercise>
    ) {
        var clockStarted = false
        var phase: LivePhase = LivePhase.READY
        var beforePause: LivePhase = LivePhase.READY
        var pauseStartedAt = 0L
        var pausedTotal = 0L
        var setPausedTotal = 0L
        var restPausedTotal = 0L

        var exIndex = 0
        var setIndex = 0
        var freeIndex = 0
        var exerciseId: String = plan?.exercises?.firstOrNull()?.exerciseId
            ?: order.firstOrNull()?.id ?: "squat"
        var exerciseName: String = plan?.exercises?.firstOrNull()?.name
            ?: order.firstOrNull()?.name ?: "深蹲"

        var setStartedAt = 0L
        var target: PlanSet? = null
        var actualReps = 0
        var actualWeightKg = 0.0
        var restStartedAt = 0L
        var restPlannedMs = 0L
        var restAfterSetId = ""
        var countdownAlertSent = false

        val samples = mutableListOf<HrSample>()
        val sets = mutableListOf<SetRecord>()
        val rests = mutableListOf<RestRecord>()
        val segments = mutableListOf<Segment>()

        class Segment(
            val id: String,
            val name: String,
            var firstStart: Long,
            var lastEnd: Long
        )

        fun pausedNow(now: Long): Long =
            if (phase == LivePhase.PAUSED) (now - pauseStartedAt).coerceAtLeast(0L) else 0L

        fun elapsed(now: Long): Long =
            if (!clockStarted) 0L
            else (now - startedAtMs - pausedTotal - pausedNow(now)).coerceAtLeast(0L)

        fun setElapsed(now: Long): Long {
            if (setStartedAt <= 0L) return 0L
            val p = if (phase == LivePhase.PAUSED && beforePause == LivePhase.SET) {
                (now - pauseStartedAt).coerceAtLeast(0L)
            } else 0L
            return (now - setStartedAt - setPausedTotal - p).coerceAtLeast(0L)
        }

        fun restElapsed(now: Long): Long {
            if (restStartedAt <= 0L) return 0L
            val p = if (phase == LivePhase.PAUSED && beforePause == LivePhase.REST) {
                (now - pauseStartedAt).coerceAtLeast(0L)
            } else 0L
            return (now - restStartedAt - restPausedTotal - p).coerceAtLeast(0L)
        }

        fun restLeft(now: Long): Long = (restPlannedMs - restElapsed(now)).coerceAtLeast(0L)

        fun pause(now: Long) {
            if (phase == LivePhase.PAUSED || phase == LivePhase.SUMMARY) return
            beforePause = phase
            phase = LivePhase.PAUSED
            pauseStartedAt = now
        }

        fun resume(now: Long) {
            if (phase != LivePhase.PAUSED) return
            val d = (now - pauseStartedAt).coerceAtLeast(0L)
            pausedTotal += d
            if (beforePause == LivePhase.SET) setPausedTotal += d
            if (beforePause == LivePhase.REST) restPausedTotal += d
            phase = beforePause
            pauseStartedAt = 0L
        }

        fun currentPlanExercise() = plan?.exercises?.getOrNull(exIndex)

        fun currentPlanSet(): PlanSet? = currentPlanExercise()?.sets?.getOrNull(setIndex)

        fun ensureSegment(now: Long) {
            val seg = segments.firstOrNull { it.id == exerciseId }
            if (seg == null) {
                segments.add(Segment(exerciseId, exerciseName, now, now))
            } else {
                seg.lastEnd = now
            }
        }

        fun advancePlan() {
            val p = plan ?: return
            val ex = p.exercises.getOrNull(exIndex) ?: run {
                phase = LivePhase.SUMMARY
                return
            }
            if (setIndex + 1 < ex.sets.size) {
                setIndex++
            } else if (exIndex + 1 < p.exercises.size) {
                exIndex++
                setIndex = 0
            } else {
                phase = LivePhase.SUMMARY
                return
            }
            val next = p.exercises[exIndex]
            exerciseId = next.exerciseId
            exerciseName = next.name
        }

        fun advanceFree() {
            freeIndex++
        }
    }

    private val settings = Settings(app)
    private val store = SessionStore(app)
    private val planStore = PlanStore(app)
    private val scheduleStore = ScheduleStore(app)
    private val bodyStore = BodyStore(app)
    private var planList: List<Plan> = planStore.load()
    private var scheduleList: List<ScheduleEntry> = scheduleStore.load()
    private var bodyData: BodyData = bodyStore.load()
    private var activePlanId: String = ensureActivePlan(settings.activePlanId)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private fun ensureActivePlan(id: String): String {
        if (planList.any { it.id == id }) return id
        return planList.firstOrNull()?.id ?: "default"
    }

    private val _state = MutableStateFlow(
        UiState(
            restSeconds = settings.restSeconds,
            maxHr = settings.maxHr,
            exercises = settings.exercises,
            plans = planList,
            activePlanId = activePlanId,
            schedules = scheduleList,
            restVibrate = settings.restVibrate,
            restSound = settings.restSound,
            restTone = settings.restTone,
            restAlertStrength = settings.restAlertStrength,
            restCountdown = settings.restCountdown,
            hrDeviceName = settings.lastDeviceName,
            bodyProfile = bodyData.profile,
            bodyRecords = bodyData.records,
            aiConsent = settings.aiConsent
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var hrClient: HeartRateClient? = null
    private var live: LiveSession? = null
    private var started = false
    private val hrBuffer = ArrayDeque<Int>()
    private var lastSampleAt = 0L
    private var tickCounter = 0
    private var toneGenerator: ToneGenerator? = null

    private val clockFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Asia/Shanghai"))

    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.IO) {
            val list = store.loadAll()
            _state.update { it.copy(sessions = list) }
        }
        startBle()
        startTicker()
        refreshAiConfig()
    }

    private fun startBle() {
        val c = HeartRateClient(app, object : HeartRateClient.Listener {
            override fun onDevices(devices: List<BleDevice>) {
                _state.update { it.copy(devices = devices) }
            }

            override fun onState(state: BleState) {
                _state.update {
                    if (state is BleState.Failed) {
                        it.copy(bleState = state, error = state.message)
                    } else {
                        it.copy(bleState = state)
                    }
                }
            }

            override fun onHeartRate(bpm: Int, rrMs: Int?, contact: Boolean?) {
                onHr(bpm)
            }
        })
        hrClient = c
    }

    // ---------------- 心率 ----------------

    private fun onHr(bpm: Int) {
        val s = _state.value
        if (bpm <= 0) return
        hrBuffer.addLast(bpm)
        while (hrBuffer.size > 5) hrBuffer.removeFirst()
        val smooth = HrParser.smooth(hrBuffer.toList())
        val zone = Zone.of(smooth, s.maxHr)
        _state.update {
            it.copy(
                hr = smooth,
                zone = zone,
                hrHistory = (it.hrHistory + smooth).takeLast(180),
                hrSource = "手环心率广播"
            )
        }
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            if (l.phase == LivePhase.PAUSED || l.phase == LivePhase.SUMMARY) return
            if (now - lastSampleAt < 900) return
            lastSampleAt = now
            l.samples.add(HrSample(now, smooth))
        }
    }

    // ---------------- 计划 ----------------

    fun plans(): List<Plan> = planList

    fun activePlan(): Plan? = planList.firstOrNull { it.id == activePlanId }

    fun setActivePlan(id: String) {
        if (planList.none { it.id == id }) return
        activePlanId = id
        settings.activePlanId = id
        _state.update { it.copy(activePlanId = id) }
    }

    fun savePlan(plan: Plan) {
        val safe = if (plan.name.isBlank()) plan.copy(name = "未命名计划") else plan
        val idx = planList.indexOfFirst { it.id == safe.id }
        planList = if (idx >= 0) planList.toMutableList().also { it[idx] = safe } else planList + safe
        planStore.save(planList)
        if (planList.size == 1) activePlanId = safe.id
        _state.update { it.copy(plans = planList, activePlanId = activePlanId) }
    }

    fun deletePlan(id: String) {
        if (planList.size <= 1) return
        planList = planList.filterNot { it.id == id }
        planStore.save(planList)
        if (activePlanId == id) {
            activePlanId = planList.first().id
            settings.activePlanId = activePlanId
        }
        _state.update { it.copy(plans = planList, activePlanId = activePlanId) }
    }

    fun saveSchedules(entries: List<ScheduleEntry>) {
        scheduleList = ScheduleRules.normalize(entries)
        scheduleStore.save(scheduleList)
        _state.update { it.copy(schedules = scheduleList) }
    }

    fun deleteSchedule(id: String) {
        saveSchedules(scheduleList.filterNot { it.id == id })
    }

    fun startPlan(planId: String? = null) {
        val id = planId ?: activePlanId
        val plan = planList.firstOrNull { it.id == id } ?: return
        if (plan.exercises.isEmpty() || plan.exercises.all { it.sets.isEmpty() }) return
        synchronized(lock) {
            if (live != null) return
            live = LiveSession(
                UUID.randomUUID().toString(),
                0L,
                plan,
                settings.exercises
            ).apply {
                exIndex = 0
                setIndex = 0
                exerciseId = plan.exercises.first().exerciseId
                exerciseName = plan.exercises.first().name
            }
            lastSampleAt = 0L
        }
        activePlanId = plan.id
        settings.activePlanId = plan.id
        try {
            TrainingService.start(app)
        } catch (t: Throwable) {
            _state.update { it.copy(error = "前台服务启动失败：${t.message}") }
        }
        _state.update {
            it.copy(
                activePlanId = plan.id,
                sessionActive = true,
                paused = false,
                hrHistory = emptyList(),
                lastSummary = null
            )
        }
        publishLive()
    }

    fun startFree(exId: String? = null) {
        synchronized(lock) {
            if (live != null) return
            val order = settings.exercises
            val l = LiveSession(UUID.randomUUID().toString(), 0L, null, order)
            if (exId != null) {
                order.firstOrNull { it.id == exId }?.let {
                    l.exerciseId = it.id
                    l.exerciseName = it.name
                }
            }
            live = l
            lastSampleAt = 0L
        }
        try {
            TrainingService.start(app)
        } catch (t: Throwable) {
            _state.update { it.copy(error = "前台服务启动失败：${t.message}") }
        }
        _state.update {
            it.copy(
                sessionActive = true,
                paused = false,
                hrHistory = emptyList(),
                lastSummary = null
            )
        }
        publishLive()
    }

    /** 兼容旧入口：开始自由训练。 */
    fun startSession(exId: String? = null) = startFree(exId)

    fun beginSet() {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            if (l.phase != LivePhase.READY) return
            val target = l.currentPlanSet()
            if (l.plan != null && target == null) return
            if (!l.clockStarted) {
                l.clockStarted = true
                l.startedAtMs = now
                l.pausedTotal = 0L
                l.setPausedTotal = 0L
                l.restPausedTotal = 0L
                l.segments.clear()
            }
            l.target = target
            l.actualReps = target?.reps ?: 0
            l.actualWeightKg = target?.weightKg ?: 0.0
            l.setStartedAt = now
            l.phase = LivePhase.SET
            l.ensureSegment(now)
        }
        publishLive()
    }

    fun endSet() {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            if (l.phase != LivePhase.SET) return
            val duration = l.setElapsed(now)
            val lastEnd = l.sets.lastOrNull()?.endMs ?: l.startedAtMs
            val restBefore = (l.setStartedAt - lastEnd).coerceAtLeast(0L)
            val window = l.samples.filter { it.tMs in l.setStartedAt..now }
            val avg = if (window.isEmpty()) 0 else window.sumOf { it.bpm } / window.size
            val max = window.maxOfOrNull { it.bpm } ?: 0
            val t = l.target
            val set = SetRecord(
                index = l.sets.size + 1,
                exerciseId = l.exerciseId,
                exerciseName = l.exerciseName,
                startMs = l.setStartedAt,
                endMs = now,
                avgHr = avg,
                maxHr = max,
                reps = if (l.actualReps > 0) l.actualReps else (t?.reps ?: 0),
                weightKg = l.actualWeightKg,
                restBeforeMs = restBefore,
                planned = l.plan != null && t != null,
                planSetIndex = if (l.plan != null) l.setIndex else -1,
                targetReps = t?.reps ?: 0,
                targetWeightKg = t?.weightKg ?: 0.0,
                targetDurationSec = t?.durationSec ?: 0
            )
            l.sets.add(set)
            val seg = l.segments.firstOrNull { it.id == l.exerciseId }
            if (seg != null) seg.lastEnd = now
            l.target = null
            l.restStartedAt = now
            l.restPlannedMs = restFor(l) * 1000L
            l.restAfterSetId = "set-${set.index}"
            l.countdownAlertSent = false
            l.phase = LivePhase.REST
            l.setStartedAt = 0L
            l.setPausedTotal = 0L
        }
        publishLive()
    }

    private fun restFor(l: LiveSession): Int {
        val plan = l.plan
        if (plan != null) {
            val ex = plan.exercises.getOrNull(l.exIndex)
            val sec = ex?.restSeconds?.takeIf { it > 0 } ?: plan.defaultRestSeconds
            return if (sec in 10..600) sec else 90
        }
        // 设置页不再提供全局休息；自由训练固定 90 秒。
        return 90
    }

    fun endRest(skipped: Boolean = false) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            if (l.phase != LivePhase.REST) return
            val duration = l.restElapsed(now)
            l.rests.add(
                RestRecord(
                    afterSetId = l.restAfterSetId,
                    startMs = l.restStartedAt,
                    endMs = now,
                    plannedMs = l.restPlannedMs,
                    skipped = skipped
                )
            )
            l.restStartedAt = 0L
            l.restPlannedMs = 0L
            l.setStartedAt = 0L
            l.setPausedTotal = 0L
            if (l.plan != null) {
                l.advancePlan()
                if (l.phase == LivePhase.SUMMARY) {
                    // 计划完成，交给 publish/UI 结束
                } else {
                    l.phase = LivePhase.READY
                    l.setIndex = l.setIndex
                }
            } else {
                l.advanceFree()
                l.phase = LivePhase.READY
            }
        }
        publishLive()
    }

    fun skipSet() {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            when (l.phase) {
                LivePhase.REST -> {
                    // 由 endRest 处理
                }
                LivePhase.SET -> {
                    // 先记录当前组，再跳过休息
                }
                else -> {
                    if (l.plan != null) {
                        l.advancePlan()
                        if (l.phase != LivePhase.SUMMARY) l.phase = LivePhase.READY
                    } else {
                        l.advanceFree()
                        l.phase = LivePhase.READY
                    }
                }
            }
        }
        when {
            live?.phase == LivePhase.REST -> endRest(true)
            live?.phase == LivePhase.SET -> {
                endSet()
                endRest(true)
            }
            else -> {
                publishLive()
            }
        }
    }

    fun pickExercise(id: String) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            if (l.phase == LivePhase.SET) return
            val ex = l.order.firstOrNull { it.id == id } ?: return
            l.plan = null
            l.exerciseId = ex.id
            l.exerciseName = ex.name
            l.freeIndex = 0
            l.phase = if (l.phase == LivePhase.PAUSED) LivePhase.PAUSED else LivePhase.READY
            l.ensureSegment(now)
        }
        publishLive()
    }

    fun switchExercise(id: String) = pickExercise(id)

    /**
     * 手环旧指令「记录一组」：没有显式开始时间时，从上一组结束算起，直接补一组。
     */
    fun recordSet() {
        synchronized(lock) {
            val l = live ?: return
            if (l.phase == LivePhase.READY) {
                val now = System.currentTimeMillis()
                if (!l.clockStarted) {
                    l.clockStarted = true
                    l.startedAtMs = now
                    l.pausedTotal = 0L
                }
                l.setStartedAt = l.sets.lastOrNull()?.endMs ?: l.startedAtMs
                l.phase = LivePhase.SET
            }
        }
        endSet()
    }

    fun undoSet() {
        synchronized(lock) {
            val l = live ?: return
            if (l.phase == LivePhase.SET) return
            l.sets.removeLastOrNull() ?: return
            l.phase = LivePhase.READY
            l.restStartedAt = 0L
            l.restPlannedMs = 0L
            l.setStartedAt = 0L
        }
        publishLive()
    }

    fun setPaused(paused: Boolean) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            if (paused) l.pause(now) else l.resume(now)
        }
        publishLive()
    }

    /** 本组实际次数（训练中手动修正）。 */
    fun setActualReps(value: Int) {
        synchronized(lock) {
            val l = live ?: return
            l.actualReps = value.coerceIn(0, 999)
        }
        publishLive()
    }

    /** 本组实际重量（训练中手动修正）。 */
    fun setActualWeight(value: Double) {
        synchronized(lock) {
            val l = live ?: return
            l.actualWeightKg = if (value < 0.0) 0.0 else value.coerceAtMost(1000.0)
        }
        publishLive()
    }

    fun endSession() {
        val now = System.currentTimeMillis()
        var captured: LiveSession? = null
        synchronized(lock) {
            val l = live ?: return
            if (l.clockStarted) {
                if (l.phase == LivePhase.SET) {
                    // 自动结束当前组
                    val lastEnd = l.sets.lastOrNull()?.endMs ?: l.startedAtMs
                    val window = l.samples.filter { it.tMs in l.setStartedAt..now }
                    val t = l.target
                    l.sets.add(
                        SetRecord(
                            index = l.sets.size + 1,
                            exerciseId = l.exerciseId,
                            exerciseName = l.exerciseName,
                            startMs = l.setStartedAt,
                            endMs = now,
                            avgHr = if (window.isEmpty()) 0 else window.sumOf { it.bpm } / window.size,
                            maxHr = window.maxOfOrNull { it.bpm } ?: 0,
                            reps = if (l.actualReps > 0) l.actualReps else (t?.reps ?: 0),
                            weightKg = l.actualWeightKg,
                            restBeforeMs = (l.setStartedAt - lastEnd).coerceAtLeast(0L),
                            planned = l.plan != null && t != null,
                            planSetIndex = if (l.plan != null) l.setIndex else -1,
                            targetReps = t?.reps ?: 0,
                            targetWeightKg = t?.weightKg ?: 0.0,
                            targetDurationSec = t?.durationSec ?: 0
                        )
                    )
                    l.segments.firstOrNull { it.id == l.exerciseId }?.lastEnd = now
                }
                if ((l.phase == LivePhase.REST || (l.phase == LivePhase.PAUSED && l.beforePause == LivePhase.REST)) && l.restStartedAt > 0L) {
                    l.rests.add(
                        RestRecord(
                            afterSetId = l.restAfterSetId,
                            startMs = l.restStartedAt,
                            endMs = now,
                            plannedMs = l.restPlannedMs,
                            skipped = false
                        )
                    )
                    l.restStartedAt = 0L
                    l.restPlannedMs = 0L
                }
                captured = l
            }
            live = null
        }
        val l = captured ?: run {
            TrainingService.stop(app)
            _state.update {
                it.copy(
                    sessionActive = false,
                    paused = false,
                    liveInfo = null,
                    liveSets = emptyList(),
                    restLeftMs = 0,
                    error = "还没有开始第一组，本次训练没有保存"
                )
            }
            return
        }
        val elapsed = l.elapsed(now)
        val session = Session(
            id = l.id,
            startedAtMs = l.startedAtMs,
            endedAtMs = now,
            elapsedMs = elapsed,
            maxHr = settings.maxHr,
            exerciseOrder = l.order,
            sets = l.sets.toList(),
            hr = l.samples.toList(),
            planId = l.plan?.id ?: "",
            planName = l.plan?.name ?: "",
            planSets = l.plan?.totalSets ?: l.sets.size,
            activeMs = l.sets.sumOf { it.durationMs },
            restMs = l.rests.sumOf { it.durationMs },
            rests = l.rests.toList()
        )
        scope.launch(Dispatchers.IO) {
            store.save(session)
            val list = store.loadAll()
            _state.update { it.copy(sessions = list) }
        }
        val summary = SessionSummary(
            sessionId = session.id,
            durationMs = elapsed,
            avgHr = session.avgHr,
            maxHr = session.peakHr,
            sets = session.sets.size,
            exerciseCount = session.exerciseCount,
            planName = session.planName,
            activeMs = session.activeMs,
            restMs = session.restMs,
            planSets = session.planSets
        )
        _state.update {
            it.copy(
                sessionActive = false,
                paused = false,
                elapsedMs = elapsed,
                setIndex = session.sets.size,
                totalSets = session.planSets,
                restLeftMs = 0,
                liveSets = emptyList(),
                liveInfo = null,
                lastSummary = summary
            )
        }
    }

    fun publishLive() {
        val l = synchronized(lock) { live }
        if (l == null) {
            _state.update { it.copy(liveInfo = null, sessionActive = false) }
            return
        }
        val now = System.currentTimeMillis()
        val plan = l.plan
        val ex = l.currentPlanExercise()
        val set = l.currentPlanSet()
        val target = l.target ?: set
        val planSets = plan?.totalSets ?: 0
        val setCount = ex?.sets?.size ?: 0
        val info = LiveUi(
            phase = l.phase,
            planId = plan?.id ?: "",
            planName = plan?.name ?: "自由训练",
            exerciseName = if (l.phase == LivePhase.SUMMARY) "计划完成" else l.exerciseName,
            exerciseIndex = if (plan != null) l.exIndex + 1 else 1,
            exerciseCount = if (plan != null) plan.exercises.size else l.order.size,
            setIndex = if (plan != null) l.setIndex + 1 else l.freeIndex + 1,
            setCount = setCount,
            setsDone = l.sets.size,
            planSets = if (plan != null) planSets else l.sets.size,
            targetText = target?.targetText() ?: "自由组",
            targetReps = target?.reps ?: 0,
            targetWeightKg = target?.weightKg ?: 0.0,
            targetDurationSec = target?.durationSec ?: 0,
            actualReps = l.actualReps,
            actualWeightKg = l.actualWeightKg,
            totalElapsedMs = l.elapsed(now),
            setElapsedMs = l.setElapsed(now),
            restLeftMs = l.restLeft(now),
            restPlannedMs = l.restPlannedMs,
            paused = l.phase == LivePhase.PAUSED,
            sets = l.sets.toList(),
            rests = l.rests.toList(),
            activeMs = l.sets.sumOf { it.durationMs },
            restMs = l.rests.sumOf { it.durationMs },
            restSeconds = restFor(l),
            planExercises = Stats.planExerciseProgress(
                plan = plan,
                sets = l.sets,
                currentIndex = l.exIndex,
                summary = l.phase == LivePhase.SUMMARY
            )
        )
        _state.update {
            it.copy(
                sessionActive = true,
                paused = info.paused,
                elapsedMs = info.totalElapsedMs,
                exerciseId = l.exerciseId,
                exerciseName = l.exerciseName,
                setIndex = info.setsDone,
                totalSets = info.planSets,
                restLeftMs = info.restLeftMs,
                restSeconds = info.restSeconds,
                liveSets = info.sets,
                liveInfo = info
            )
        }
    }

    // ---------------- 连接管理 ----------------

    fun startScan(broad: Boolean = false) {
        hrClient?.startScan(broad)
    }

    fun connectHr(address: String) {
        settings.lastDeviceAddress = address
        val name = _state.value.devices.firstOrNull { it.address == address }?.name.orEmpty()
        if (name.isNotBlank()) {
            settings.lastDeviceName = name
            _state.update { it.copy(hrDeviceName = name) }
        }
        hrClient?.connect(address)
    }

    /** 启动/回前台时尝试恢复上次心率设备；失败只更新状态，不弹大错误。 */
    fun connectLastHr() {
        val address = settings.lastDeviceAddress ?: return
        val state = _state.value.bleState
        if (state is BleState.Connected || state is BleState.Connecting || state is BleState.Scanning) return
        hrClient?.connect(address)
    }

    fun disconnectHr() {
        hrClient?.disconnect()
    }

    // ---------------- 定时器 ----------------

    private fun startTicker() {
        scope.launch {
            while (isActive) {
                delay(1000)
                tickCounter++
                val now = System.currentTimeMillis()
                val restExpired = synchronized(lock) {
                    live?.let { it.phase == LivePhase.REST && it.restLeft(now) <= 0L } == true
                }
                val countdownDue = if (!restExpired) synchronized(lock) {
                    val l = live ?: return@synchronized false
                    if (settings.restCountdown &&
                        l.phase == LivePhase.REST &&
                        !l.countdownAlertSent &&
                        l.restLeft(now) in 1..3_000L
                    ) {
                        l.countdownAlertSent = true
                        true
                    } else {
                        false
                    }
                } else false
                if (countdownDue) notifyRestCountdown()
                if (restExpired) {
                    endRest(false)
                    notifyRestDone()
                } else if (live != null) {
                    publishLive()
                }
                _state.update { it.copy(clock = clockFormatter.format(Instant.now())) }
            }
        }
    }

    private fun notifyRestDone() {
        val pattern = RestAlerts.pattern(settings.restAlertStrength)
        if (settings.restVibrate) vibrate(pattern.vibration)
        if (settings.restSound) {
            playTonePattern(
                tone = settings.restTone,
                beeps = pattern.beeps,
                beepMs = pattern.beepMs,
                gapMs = pattern.gapMs,
                secondBurst = pattern.secondBurst,
                pauseBeforeSecondMs = pattern.pauseBeforeSecondMs
            )
        }
    }

    /** 休息结束前 3 秒的短预告。 */
    private fun notifyRestCountdown() {
        if (settings.restVibrate) vibrate(longArrayOf(0L, 120L))
        if (settings.restSound) playTonePattern(settings.restTone, 1, 120, 0, 0, 0L)
    }

    /**
     * 震动统一走 USAGE_ALARM（Android 13+），降低免打扰压制的概率；
     * 波形按设置里的强度选择。
     */
    private fun vibrate(waveform: LongArray) {
        try {
            val vibrator = app.getSystemService(Vibrator::class.java) ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(waveform, -1)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    vibrator.vibrate(
                        effect,
                        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
                    )
                } else {
                    vibrator.vibrate(effect)
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(waveform, -1)
            }
        } catch (_: Throwable) {
            // 没有震动权限/硬件时不影响训练
        }
    }

    private fun toneId(tone: String): Int = when (tone) {
        "chime" -> ToneGenerator.TONE_PROP_ACK
        "double" -> ToneGenerator.TONE_PROP_BEEP2
        else -> ToneGenerator.TONE_PROP_BEEP
    }

    private fun toneGenerator(): ToneGenerator =
        toneGenerator ?: ToneGenerator(AudioManager.STREAM_ALARM, 100).also { toneGenerator = it }

    /** 用闹钟通道按节奏播放多声提示；ToneGenerator 本身是异步的，用协程串起来。 */
    private fun playTonePattern(
        tone: String,
        beeps: Int,
        beepMs: Int,
        gapMs: Int,
        secondBurst: Int,
        pauseBeforeSecondMs: Long
    ) {
        scope.launch {
            try {
                val generator = toneGenerator()
                val id = toneId(tone)
                repeat(beeps.coerceAtLeast(1)) {
                    generator.startTone(id, beepMs)
                    delay((beepMs + gapMs).toLong())
                }
                if (secondBurst > 0) {
                    delay(pauseBeforeSecondMs)
                    repeat(secondBurst) {
                        generator.startTone(id, beepMs)
                        delay((beepMs + gapMs).toLong())
                    }
                }
            } catch (_: Throwable) {
                // 无音频设备/音量为 0 时静默忽略
            }
        }
    }

    private fun playRestTone(tone: String) {
        playTonePattern(tone, beeps = 2, beepMs = 220, gapMs = 140, secondBurst = 0, pauseBeforeSecondMs = 0L)
    }

    fun setRestAlert(vibrate: Boolean, sound: Boolean, tone: String) {
        settings.restVibrate = vibrate
        settings.restSound = sound
        settings.restTone = tone
        _state.update { it.copy(restVibrate = vibrate, restSound = sound, restTone = tone) }
    }

    fun setRestAlertStrength(strength: String) {
        settings.restAlertStrength = strength
        _state.update { it.copy(restAlertStrength = strength) }
    }

    fun setRestCountdown(enabled: Boolean) {
        settings.restCountdown = enabled
        _state.update { it.copy(restCountdown = enabled) }
    }

    /** 设置页「测试提醒」：按当前开关与强度完整播放一遍。 */
    fun previewRestAlert() {
        val pattern = RestAlerts.pattern(settings.restAlertStrength)
        if (settings.restVibrate) vibrate(pattern.vibration)
        if (settings.restSound) {
            playTonePattern(
                tone = settings.restTone,
                beeps = pattern.beeps,
                beepMs = pattern.beepMs,
                gapMs = pattern.gapMs,
                secondBurst = pattern.secondBurst,
                pauseBeforeSecondMs = pattern.pauseBeforeSecondMs
            )
        }
    }

    fun previewRestTone(tone: String) {
        playRestTone(tone)
    }

    fun clearLastSummary() {
        _state.update { it.copy(lastSummary = null) }
    }

    // ---------------- 设置与导出 ----------------

    fun setMaxHr(value: Int) {
        settings.maxHr = value
        _state.update { it.copy(maxHr = settings.maxHr) }
    }

    fun setRestSeconds(value: Int) {
        settings.restSeconds = value
        _state.update { it.copy(restSeconds = settings.restSeconds) }
    }

    fun setExercises(list: List<Exercise>) {
        settings.exercises = list
        _state.update { it.copy(exercises = settings.exercises) }
    }

    fun deleteSession(id: String) {
        scope.launch(Dispatchers.IO) {
            store.delete(id)
            val list = store.loadAll()
            _state.update { it.copy(sessions = list) }
        }
    }

    fun clearSessions() {
        scope.launch(Dispatchers.IO) {
            store.clear()
            _state.update { it.copy(sessions = emptyList()) }
        }
    }

    fun sessionCsv(session: Session): String = CsvExporter.sessionCsv(session)

    fun allSessionsCsv(): String = CsvExporter.summaryCsv(_state.value.sessions)

    // ---------------- 身体数据 ----------------

    fun saveBodyProfile(profile: BodyProfile) {
        bodyData = bodyData.copy(profile = profile.copy(updatedAtMs = System.currentTimeMillis()))
        bodyStore.save(bodyData)
        _state.update { it.copy(bodyProfile = bodyData.profile, bodyRecords = bodyData.records) }
    }

    fun saveBodyRecord(record: BodyRecord) {
        val list = bodyData.records.filterNot { it.id == record.id } + record
        bodyData = bodyData.copy(records = list.sortedByDescending { it.dateMs })
        bodyStore.save(bodyData)
        _state.update { it.copy(bodyRecords = bodyData.records, bodyProfile = bodyData.profile) }
    }

    fun deleteBodyRecord(id: String) {
        bodyData = bodyData.copy(records = bodyData.records.filterNot { it.id == id })
        bodyStore.save(bodyData)
        _state.update { it.copy(bodyRecords = bodyData.records) }
    }

    fun bodyCsv(): String = CsvExporter.bodyCsv(bodyData.profile, bodyData.records)

    // ---------------- AI ----------------

    /** 组装发给模型的 <user_data> 快照；focusSessionId 为正在分析的训练。 */
    fun coachSnapshot(focusSessionId: String? = null): String {
        val s = _state.value
        return CoachContext.snapshot(
            sessions = s.sessions,
            profile = bodyData.profile,
            records = bodyData.records,
            exercises = s.exercises,
            schedules = s.schedules,
            focusSessionId = focusSessionId
        )
    }

    fun setAiConsent(value: Boolean) {
        settings.aiConsent = value
        _state.update { it.copy(aiConsent = value) }
    }

    /** 保存配置/密钥后刷新状态（用于设置页展示）。 */
    fun refreshAiConfig() {
        runCatching {
            val repo = com.lvdong.fit.ai.AiRepository.get()
            _state.update { it.copy(aiConsent = repo.consent(), aiConfigured = repo.isConfigured()) }
        }
    }

    /** 一次保存：多套计划 + 各自的周安排 + 设为当前计划。 */
    fun savePlansAndSchedules(plans: List<Plan>, draftsPerPlan: List<List<ScheduleDraft>>) {
        if (plans.isEmpty()) return
        plans.forEach { savePlan(it) }

        val entries = mutableListOf<ScheduleEntry>()
        plans.forEachIndexed { index, plan ->
            draftsPerPlan.getOrNull(index).orEmpty()
                .filter { it.dayOfWeek in 1..7 }
                .forEach { draft ->
                    entries.add(
                        ScheduleEntry(
                            id = UUID.randomUUID().toString(),
                            dayOfWeek = draft.dayOfWeek,
                            startMinute = draft.startMinute,
                            endMinute = draft.endMinute,
                            planId = plan.id
                        )
                    )
                }
        }
        if (entries.isNotEmpty()) saveSchedules(scheduleList + entries)

        // 当前计划优先选"今天有排期"的那套，否则第一套
        val todayDow = java.time.LocalDate.now().dayOfWeek.value
        val active = plans.firstOrNull { plan ->
            val index = plans.indexOf(plan)
            draftsPerPlan.getOrNull(index).orEmpty().any { it.dayOfWeek == todayDow }
        } ?: plans.first()
        setActivePlan(active.id)
    }

    /** 兼容单计划入口。 */
    fun savePlanAndSchedule(plan: Plan, drafts: List<ScheduleDraft>) {
        savePlansAndSchedules(listOf(plan), listOf(drafts))
    }

    /** 把 AI 分析结果写回训练记录。 */
    fun saveSessionAnalysis(sessionId: String, text: String) {
        scope.launch(Dispatchers.IO) {
            val current = _state.value.sessions.firstOrNull { it.id == sessionId } ?: return@launch
            val updated = current.copy(
                aiAnalysis = text,
                aiAnalysisAtMs = System.currentTimeMillis()
            )
            store.save(updated)
            val list = store.loadAll()
            _state.update { it.copy(sessions = list) }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun shutdown() {
        scope.cancel()
        toneGenerator?.release()
        toneGenerator = null
    }
}
