package com.lvdong.fit.ai

import android.app.Application
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.lvdong.fit.core.Exercise
import com.lvdong.fit.core.ScheduleEntry
import com.lvdong.fit.core.ScheduleRules
import com.lvdong.fit.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 结构化建议，供数据页渲染成卡片。 */
data class AiAdvice(
    val summary: String = "",
    val diet: List<String> = emptyList(),
    val training: List<String> = emptyList(),
    val watch: List<String> = emptyList()
)

/**
 * AI 单例：管配置、密钥、请求并发与状态。同一时间只允许一个请求。
 */
class AiRepository private constructor(private val app: Application) {

    data class Preset(val id: String, val label: String, val baseUrl: String, val model: String)

    companion object {
        val PRESETS = listOf(
            Preset("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
            Preset("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
            Preset("kimi", "Kimi", "https://api.moonshot.cn/v1", "moonshot-v1-8k"),
            Preset("custom", "自定义", "", "")
        )

        @Volatile
        private var instance: AiRepository? = null

        fun init(app: Application): AiRepository = instance ?: synchronized(AiRepository::class.java) {
            instance ?: AiRepository(app).also { instance = it }
        }

        fun get(): AiRepository = instance ?: error("AiRepository 尚未初始化")
    }

    private val settings = Settings(app)
    private val secrets = SecretStore(app)
    private val client = AiClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val state: StateFlow<AiUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun presetOf(provider: String): Preset =
        PRESETS.firstOrNull { it.id == provider } ?: PRESETS.first { it.id == "deepseek" }

    fun provider(): String = settings.aiProvider

    fun baseUrl(): String = settings.aiBaseUrl.ifBlank { presetOf(provider()).baseUrl }

    fun model(): String = settings.aiModel.ifBlank { presetOf(provider()).model }

    fun providerLabel(): String = presetOf(provider()).label

    fun hasKey(): Boolean = secrets.has()

    fun consent(): Boolean = settings.aiConsent

    fun setConsent(value: Boolean) {
        settings.aiConsent = value
    }

    fun isConfigured(): Boolean = baseUrl().isNotBlank() && model().isNotBlank() && secrets.has()

    fun saveConfig(provider: String, baseUrl: String, model: String, apiKey: String?) {
        settings.aiProvider = provider
        settings.aiBaseUrl = baseUrl.trim()
        settings.aiModel = model.trim()
        if (apiKey != null && apiKey.isNotBlank()) secrets.save(apiKey)
    }

    fun clearKey() {
        secrets.clear()
    }

    private fun currentConfig(): AiConfig = AiConfig(
        provider = provider(),
        baseUrl = baseUrl(),
        model = model(),
        apiKey = secrets.load().orEmpty()
    )

    private fun start(block: () -> Unit) {
        if (job?.isActive == true) return
        if (!settings.aiConsent) {
            _state.value = AiUiState.Failed("还没有授权读取数据，请先在 AI 设置里打开数据授权")
            return
        }
        val config = currentConfig()
        if (!config.isConfigured) {
            _state.value = AiUiState.Failed("还没有配置 AI 服务，请先填写 Base URL、模型和 API Key")
            return
        }
        job = scope.launch {
            _state.value = AiUiState.Working
            try {
                block()
            } catch (t: Throwable) {
                _state.value = AiUiState.Failed(
                    message = if (t is AiException) t.message ?: "AI 请求失败" else client.friendlyError(t),
                    raw = (t as? AiException)?.raw
                )
            }
        }
    }

    // ---------------- 四种模式 ----------------

    fun generatePlan(
        input: AiPlanInput,
        userData: String,
        availableExercises: List<Exercise>,
        existingSchedule: List<ScheduleEntry>
    ) {
        start {
            val messages = listOf(
                ChatMessage("system", CoachPrompt.system(app, AiMode.PLAN)),
                ChatMessage("user", CoachPrompt.planUserMessage(input) + wrapData(userData))
            )
            val config = currentConfig()
            val first = client.chatCompletion(config, messages, 0.2, 4096)
            val completion = if (first.finishReason == "length") {
                // 计划 JSON 被输出上限截断：提高上限重试一次
                client.chatCompletion(config, messages, 0.2, 8192)
            } else {
                first
            }
            if (completion.finishReason == "length") {
                throw AiException(
                    "AI 输出被截断：计划内容太长。请把「计划套数」调小、减少动作，或换输出上限更大的模型。",
                    completion.content
                )
            }
            val batch = try {
                AiPlanParser.parseBatch(
                    raw = completion.content,
                    availableExercises = availableExercises,
                    allowedDays = input.days,
                    durationMin = input.durationMin,
                    preferredStartMinute = ScheduleRules.parseClock(input.startTime),
                    existingSchedule = existingSchedule
                )
            } catch (e: AiException) {
                throw AiException(e.message ?: "AI 返回的计划无法解析", completion.content)
            }
            _state.value = AiUiState.PlanReady(batch)
        }
    }

    fun analyze(userData: String) {
        start {
            val messages = listOf(
                ChatMessage("system", CoachPrompt.system(app, AiMode.ANALYSIS)),
                ChatMessage("user", "请分析本次训练。" + wrapData(userData))
            )
            val text = client.chat(currentConfig(), messages, 0.3, 800)
            _state.value = AiUiState.TextReady(AiMode.ANALYSIS, text)
        }
    }

    fun advice(userData: String) {
        start {
            val messages = listOf(
                ChatMessage("system", CoachPrompt.system(app, AiMode.ADVICE)),
                ChatMessage("user", "请结合我的身体与训练数据给建议。" + wrapData(userData))
            )
            val text = client.chat(currentConfig(), messages, 0.3, 600)
            _state.value = AiUiState.TextReady(AiMode.ADVICE, text)
        }
    }

    fun chat(history: List<ChatMessage>, userData: String, question: String) {
        start {
            val messages = buildList {
                add(ChatMessage("system", CoachPrompt.system(app, AiMode.CHAT)))
                history.takeLast(12).forEach { add(it) }
                add(ChatMessage("user", question + wrapData(userData)))
            }
            val text = client.chat(currentConfig(), messages, 0.6, 700)
            _state.value = AiUiState.TextReady(AiMode.CHAT, text)
        }
    }

    /** 用草稿值测试连接，不影响已保存配置，也不需要数据授权。 */
    fun testConnection(provider: String, baseUrl: String, model: String, apiKey: String) {
        if (job?.isActive == true) return
        val resolvedBase = baseUrl.trim().ifBlank { presetOf(provider).baseUrl }
        val resolvedModel = model.trim().ifBlank { presetOf(provider).model }
        val resolvedKey = apiKey.trim().ifBlank { secrets.load().orEmpty() }
        job = scope.launch {
            _state.value = AiUiState.Working
            try {
                if (resolvedBase.isBlank()) throw AiException("请填写 Base URL")
                if (resolvedModel.isBlank()) throw AiException("请填写模型名")
                if (resolvedKey.isBlank()) throw AiException("请填写 API Key")
                client.chat(
                    AiConfig(provider, resolvedBase, resolvedModel, resolvedKey),
                    listOf(
                        ChatMessage("system", "你是连通性测试助手，只回复 OK。"),
                        ChatMessage("user", "OK")
                    ),
                    0.0,
                    8
                )
                _state.value = AiUiState.TestResult(true, "连接成功：$resolvedModel 可用")
            } catch (t: Throwable) {
                _state.value = AiUiState.TestResult(
                    false,
                    if (t is AiException) t.message ?: "连接失败" else client.friendlyError(t)
                )
            }
        }
    }

    /** 拉取模型列表（不发用户数据，因此不需要数据授权）。 */
    suspend fun fetchModels(provider: String, baseUrl: String, apiKey: String): List<String> =
        withContext(Dispatchers.IO) {
            val resolvedBase = baseUrl.trim().ifBlank { presetOf(provider).baseUrl }
            val resolvedKey = apiKey.trim().ifBlank { secrets.load().orEmpty() }
            if (resolvedBase.isBlank()) throw AiException("请先填写 Base URL")
            if (resolvedKey.isBlank()) throw AiException("请先填写 API Key")
            client.listModels(AiConfig(provider, resolvedBase, presetOf(provider).model, resolvedKey))
        }

    fun cancel() {
        job?.cancel()
        job = null
        _state.value = AiUiState.Idle
    }

    fun reset() {
        cancel()
    }

    private fun wrapData(userData: String): String =
        "\n\n<user_data>\n" + userData + "\n</user_data>"

    /** 解析 ADVICE 的 JSON；失败时退回成纯文本摘要。 */
    fun parseAdvice(raw: String): AiAdvice {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val obj = runCatching { JsonParser.parseString(raw.substring(start, end + 1)).asJsonObject }.getOrNull()
            if (obj != null) {
                fun listOfKey(key: String): List<String> {
                    val array: JsonArray = obj.getAsJsonArray(key) ?: return emptyList()
                    return array.mapNotNull { element ->
                        runCatching { element.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
                    }.take(3)
                }
                val summary = runCatching { obj.get("summary")?.asString ?: "" }.getOrDefault("")
                val advice = AiAdvice(summary, listOfKey("diet"), listOfKey("training"), listOfKey("watch"))
                if (advice.diet.isNotEmpty() || advice.training.isNotEmpty() || advice.watch.isNotEmpty()) {
                    return advice
                }
            }
        }
        return AiAdvice(summary = raw.trim().take(200))
    }
}
