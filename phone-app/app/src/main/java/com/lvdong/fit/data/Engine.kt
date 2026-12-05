package com.lvdong.fit.data

import android.app.Application
import com.lvdong.fit.ble.BleDevice
import com.lvdong.fit.ble.BleState
import com.lvdong.fit.ble.HeartRateClient
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.HrParser
import com.lvdong.fit.core.HrSample
import com.lvdong.fit.core.Protocol
import com.lvdong.fit.core.Session
import com.lvdong.fit.core.SessionSummary
import com.lvdong.fit.core.SetRecord
import com.lvdong.fit.core.WatchNode
import com.lvdong.fit.core.Zone
import com.lvdong.fit.service.TrainingService
import com.lvdong.fit.wear.WearableBridge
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
import kotlin.math.sin
import kotlin.random.Random

/** 手机端全部可观察状态。 */
data class UiState(
    val serviceConnected: Boolean = false,
    val node: WatchNode? = null,
    val wearAppInstalled: Boolean? = null,
    val bridgeLog: String? = null,
    val bleState: BleState = BleState.Idle,
    val devices: List<BleDevice> = emptyList(),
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
    val demo: Boolean = false,
    val error: String? = null,
    val clock: String = "--:--:--"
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
        val startedAtMs: Long,
        val order: List<Exercise>
    ) {
        var exerciseId: String = order.firstOrNull()?.id ?: "squat"
        var exerciseName: String = order.firstOrNull()?.name ?: "深蹲"
        val samples = mutableListOf<HrSample>()
        val sets = mutableListOf<SetRecord>()
        var paused = false
        var accumulatedMs = 0L
        var runningSince: Long? = System.currentTimeMillis()
        var lastSetEndMs = startedAtMs
        var restEndsAtMs = 0L

        fun elapsed(now: Long): Long =
            accumulatedMs + if (paused) 0L else (runningSince?.let { now - it } ?: 0L)

        fun pause(now: Long) {
            if (paused) return
            accumulatedMs += runningSince?.let { now - it } ?: 0L
            runningSince = null
            paused = true
        }

        fun resume(now: Long) {
            if (!paused) return
            runningSince = now
            paused = false
        }
    }

    private val settings = Settings(app)
    private val store = SessionStore(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()

    private val _state = MutableStateFlow(
        UiState(
            restSeconds = settings.restSeconds,
            maxHr = settings.maxHr,
            exercises = settings.exercises,
            demo = settings.demo
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var bridge: WearableBridge? = null
    private var hrClient: HeartRateClient? = null
    private var live: LiveSession? = null
    private var started = false
    private var demoJob: Job? = null
    private val hrBuffer = ArrayDeque<Int>()
    private var lastSampleAt = 0L
    private var lastHrSentAt = 0L
    private var tickCounter = 0
    private val seenCids = LinkedHashSet<String>()

    private val clockFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Asia/Shanghai"))

    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.IO) {
            val list = store.loadAll()
            _state.update { it.copy(sessions = list) }
        }
        startWearable()
        startBle()
        startTicker()
        if (settings.demo) startDemo()
    }

    private fun startWearable() {
        val b = WearableBridge(app, object : WearableBridge.Listener {
            override fun onServiceChanged(connected: Boolean) {
                _state.update { it.copy(serviceConnected = connected) }
            }

            override fun onNode(node: WatchNode?) {
                _state.update { it.copy(node = node) }
                if (node != null) {
                    bridge?.send(Protocol.exercises(settings.exercises))
                    sendState()
                }
            }

            override fun onWearAppInstalled(installed: Boolean?) {
                _state.update { it.copy(wearAppInstalled = installed) }
            }

            override fun onMessage(text: String) {
                handleWatch(text)
            }

            override fun onError(message: String) {
                _state.update { it.copy(error = message) }
            }
        })
        bridge = b
        b.start()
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
                onHr(bpm, fromDemo = false)
            }
        })
        hrClient = c
    }

    // ---------------- 心率 ----------------

    private fun onHr(bpm: Int, fromDemo: Boolean) {
        val s = _state.value
        if (!fromDemo && s.demo) return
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
                hrSource = if (s.demo) "演示数据" else "手环心率广播"
            )
        }
        val now = System.currentTimeMillis()
        if (now - lastHrSentAt >= 900 && bridge?.currentNodeId() != null) {
            lastHrSentAt = now
            bridge?.send(Protocol.hr(smooth, now))
        }
        synchronized(lock) {
            val l = live ?: return
            if (l.paused) return
            if (now - lastSampleAt < 900) return
            lastSampleAt = now
            l.samples.add(HrSample(now, smooth))
        }
    }

    // ---------------- 训练会话 ----------------

    fun startSession(exId: String? = null) {
        synchronized(lock) {
            if (live != null) return
            val order = settings.exercises
            val l = LiveSession(UUID.randomUUID().toString(), System.currentTimeMillis(), order)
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
                elapsedMs = 0,
                setIndex = 0,
                totalSets = 0,
                restLeftMs = 0,
                hrHistory = emptyList(),
                liveSets = emptyList(),
                exerciseId = live?.exerciseId ?: it.exerciseId,
                exerciseName = live?.exerciseName ?: it.exerciseName,
                lastSummary = null
            )
        }
        bridge?.send(Protocol.exercises(settings.exercises))
        sendState()
    }

    fun recordSet() {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            val start = l.lastSetEndMs.coerceAtMost(now)
            val window = l.samples.filter { it.tMs in start..now }
            val avg = if (window.isEmpty()) 0 else window.sumOf { it.bpm } / window.size
            val max = window.maxOfOrNull { it.bpm } ?: 0
            l.sets.add(
                SetRecord(
                    index = l.sets.size + 1,
                    exerciseId = l.exerciseId,
                    exerciseName = l.exerciseName,
                    startMs = start,
                    endMs = now,
                    avgHr = avg,
                    maxHr = max
                )
            )
            l.lastSetEndMs = now
            l.restEndsAtMs = now + settings.restSeconds * 1000L
        }
        pushLiveState()
        sendState()
    }

    fun undoSet() {
        synchronized(lock) {
            val l = live ?: return
            l.sets.removeLastOrNull() ?: return
            l.lastSetEndMs = l.sets.lastOrNull()?.endMs ?: l.startedAtMs
            l.restEndsAtMs = 0L
        }
        pushLiveState()
        sendState()
    }

    fun pickExercise(id: String) {
        synchronized(lock) {
            val l = live ?: return
            val ex = l.order.firstOrNull { it.id == id } ?: return
            l.exerciseId = ex.id
            l.exerciseName = ex.name
            l.restEndsAtMs = 0L
        }
        pushLiveState()
        sendState()
    }

    fun setPaused(paused: Boolean) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val l = live ?: return
            if (paused) {
                l.pause(now)
                l.restEndsAtMs = 0L
            } else {
                l.resume(now)
            }
        }
        pushLiveState()
        sendState()
    }

    fun endSession() {
        val now = System.currentTimeMillis()
        val l: LiveSession
        synchronized(lock) {
            l = live ?: return
            live = null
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
            hr = l.samples.toList()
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
            exerciseCount = session.exerciseCount
        )
        _state.update {
            it.copy(
                sessionActive = false,
                paused = false,
                elapsedMs = elapsed,
                setIndex = session.sets.size,
                totalSets = session.sets.size,
                restLeftMs = 0,
                liveSets = emptyList(),
                lastSummary = summary
            )
        }
        bridge?.send(Protocol.summary(summary))
        // 注意：不在这里 stop 前台服务。手环通道需要常驻，否则下次手环发起会话时
        // 手机进程可能已被冻结，interconnect 会断。
    }

    private fun pushLiveState() {
        val l = synchronized(lock) { live } ?: return
        _state.update {
            it.copy(
                sessionActive = true,
                paused = l.paused,
                exerciseId = l.exerciseId,
                exerciseName = l.exerciseName,
                setIndex = l.sets.size,
                totalSets = l.sets.size,
                liveSets = l.sets.toList(),
                elapsedMs = l.elapsed(System.currentTimeMillis()),
                restLeftMs = (l.restEndsAtMs - System.currentTimeMillis()).coerceAtLeast(0)
            )
        }
    }

    // ---------------- 手环消息 ----------------

    private fun handleWatch(text: String) {
        val frame = Protocol.parseWatch(text) ?: return
        val cid = frame.cid
        if (cid != null) {
            synchronized(seenCids) {
                if (!seenCids.add(cid)) return
                if (seenCids.size > 300) {
                    val iter = seenCids.iterator()
                    repeat(100) {
                        if (iter.hasNext()) {
                            iter.next()
                            iter.remove()
                        }
                    }
                }
            }
        }
        when (frame.type) {
            "hello" -> {
                bridge?.send(Protocol.exercises(settings.exercises))
                sendState()
            }

            "start" -> startSession(frame.exId)
            "record" -> {
                recordSet()
                ack(cid)
            }

            "undo" -> {
                undoSet()
                ack(cid)
            }

            "pick" -> {
                frame.exId?.let { pickExercise(it) }
                ack(cid)
            }

            "pause" -> {
                setPaused(true)
                ack(cid)
            }

            "resume" -> {
                setPaused(false)
                ack(cid)
            }

            "end" -> endSession()
            else -> _state.update { it.copy(bridgeLog = "未知手环指令：${frame.type}") }
        }
    }

    private fun ack(cid: String?) {
        if (cid == null) return
        bridge?.send(Protocol.ack(cid, true))
    }

    fun sendState() {
        val s = _state.value
        val l = synchronized(lock) { live } ?: return
        val now = System.currentTimeMillis()
        val json = Protocol.state(
            hr = s.hr,
            zone = s.zone,
            exerciseId = l.exerciseId,
            exerciseName = l.exerciseName,
            setIndex = l.sets.size,
            totalSets = l.sets.size,
            paused = l.paused,
            elapsedMs = l.elapsed(now),
            restLeftMs = (l.restEndsAtMs - now).coerceAtLeast(0),
            exercises = l.order,
            now = now,
            connected = true
        )
        bridge?.send(json)
    }

    // ---------------- 连接管理 ----------------

    fun refreshWearable() {
        bridge?.refreshNodes()
    }

    fun launchWearApp() {
        bridge?.launchWearApp()
    }

    fun startScan(broad: Boolean = false) {
        if (settings.demo) {
            _state.update { it.copy(demo = true, error = null) }
            return
        }
        hrClient?.startScan(broad)
    }

    fun connectHr(address: String) {
        settings.lastDeviceAddress = address
        hrClient?.connect(address)
    }

    fun disconnectHr() {
        hrClient?.disconnect()
    }

    fun setDemo(on: Boolean) {
        settings.demo = on
        _state.update { it.copy(demo = on, hrSource = if (on) "演示数据" else "未连接", hr = 0, zone = Zone.REST) }
        if (on) {
            startDemo()
        } else {
            demoJob?.cancel()
            demoJob = null
        }
    }

    private fun startDemo() {
        demoJob?.cancel()
        demoJob = scope.launch {
            var t = 0.0
            while (isActive) {
                t += 1.0
                val active = live != null && !live!!.paused
                val base = if (active) 128.0 else 84.0
                val swing = if (active) 26.0 * sin(t / 12.0) else 6.0 * sin(t / 30.0)
                val bpm = (base + swing + Random.nextInt(-3, 4)).toInt().coerceIn(60, 190)
                onHr(bpm, fromDemo = true)
                delay(1000)
            }
        }
    }

    // ---------------- 定时器 ----------------

    private fun startTicker() {
        scope.launch {
            while (isActive) {
                delay(500)
                tickCounter++
                val now = System.currentTimeMillis()
                val l = synchronized(lock) { live }
                if (l != null) {
                    val elapsed = l.elapsed(now)
                    val rest = (l.restEndsAtMs - now).coerceAtLeast(0)
                    _state.update {
                        it.copy(
                            sessionActive = true,
                            paused = l.paused,
                            elapsedMs = elapsed,
                            restLeftMs = rest,
                            setIndex = l.sets.size,
                            totalSets = l.sets.size,
                            exerciseId = l.exerciseId,
                            exerciseName = l.exerciseName
                        )
                    }
                    if (tickCounter % 2 == 0) sendState()
                }
                _state.update { it.copy(clock = clockFormatter.format(Instant.now())) }
            }
        }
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
        bridge?.send(Protocol.exercises(settings.exercises))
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

    fun clearError() {
        _state.update { it.copy(error = null, bridgeLog = null) }
    }

    fun shutdown() {
        demoJob?.cancel()
        scope.cancel()
    }
}
