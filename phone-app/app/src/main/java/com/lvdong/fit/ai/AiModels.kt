package com.lvdong.fit.ai

import com.lvdong.fit.core.Plan
import com.lvdong.fit.core.ScheduleDraft

/** AI 的四个工作模式。 */
enum class AiMode { PLAN, ANALYSIS, ADVICE, CHAT }

/** 一次请求用的完整配置（密钥单独存 Keystore）。 */
data class AiConfig(
    val provider: String = "deepseek",
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = ""
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}

data class ChatMessage(val role: String, val content: String)

/** 建计划表单。 */
data class AiPlanInput(
    val goal: String = "增肌",
    val days: List<Int> = emptyList(),
    val startTime: String? = null,
    val durationMin: Int = 60,
    val equipment: String = "健身房",
    val level: String = "中级",
    val note: String = "",
    val addToSchedule: Boolean = true
)

/** 解析后的计划 + 排期草稿。 */
data class AiPlanResult(
    val plan: Plan,
    val drafts: List<ScheduleDraft> = emptyList(),
    val warnings: List<String> = emptyList()
)

/** AI 页可观察状态。 */
sealed interface AiUiState {
    data object Idle : AiUiState
    data object Working : AiUiState
    data class Failed(val message: String) : AiUiState
    data class PlanReady(val result: AiPlanResult) : AiUiState
    data class TextReady(val mode: AiMode, val text: String) : AiUiState
    data class TestResult(val ok: Boolean, val message: String) : AiUiState
}

/** 网络/配置类错误，message 已经是可直接展示的中文。 */
class AiException(message: String) : Exception(message)
