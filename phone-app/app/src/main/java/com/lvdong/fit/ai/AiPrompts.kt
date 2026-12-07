package com.lvdong.fit.ai

import android.content.Context

/**
 * 提示词组装：前三层（身份/知识/数据规则）来自 assets/coach_prompt.md，
 * 第四层按模式追加。固定前缀放在最前，便于命中上下文缓存。
 */
object CoachPrompt {

    private var cachedBase: String? = null

    fun base(context: Context): String {
        cachedBase?.let { return it }
        val text = runCatching {
            context.assets.open("coach_prompt.md")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrDefault(FALLBACK)
        cachedBase = text
        return text
    }

    fun system(context: Context, mode: AiMode): String =
        base(context).trimEnd() + "\n\n" + instruction(mode)

    fun instruction(mode: AiMode): String = when (mode) {
        AiMode.PLAN -> PLAN_INSTRUCTION
        AiMode.ANALYSIS -> ANALYSIS_INSTRUCTION
        AiMode.ADVICE -> ADVICE_INSTRUCTION
        AiMode.CHAT -> CHAT_INSTRUCTION
    }

    fun planUserMessage(input: AiPlanInput): String {
        val days = if (input.days.isEmpty()) "未指定，请你按目标安排 2–5 天（优先隔天）"
        else input.days.sorted().joinToString("、") { "${it}" } + "（1=周一 … 7=周日）"
        val time = input.startTime?.takeIf { it.isNotBlank() } ?: "未指定"
        val count = input.planCount.coerceIn(1, 6)
        return buildString {
            appendLine("请为我制定训练计划并排期。")
            appendLine("目标：${input.goal}")
            appendLine("计划套数：$count 套（必须输出 $count 个互相独立的计划）")
            appendLine("每周训练日：$days")
            appendLine("偏好开始时间：$time")
            appendLine("单次时长：${input.durationMin} 分钟")
            appendLine("器械条件：${input.equipment}")
            appendLine("训练经验：${input.level}")
            if (input.note.isNotBlank()) appendLine("额外要求：${input.note}")
            appendLine("请严格按约定 JSON 输出。")
        }.trim()
    }

    private const val PLAN_INSTRUCTION = """# 任务：生成训练计划并排期（只输出 JSON）
只输出一个 JSON 对象，不要任何解释文字，不要代码块围栏。结构：
{"plans":[
  {"name":"推日","defaultRestSeconds":90,
   "exercises":[{"name":"卧推","restSeconds":90,
     "sets":[{"reps":8,"weightKg":50,"durationSec":0}]}],
   "weeklySchedule":[{"dayOfWeek":1,"start":"19:00","end":"20:00"}]},
  {"name":"拉日","defaultRestSeconds":90,
   "exercises":[{"name":"划船","restSeconds":90,"sets":[{"reps":10,"weightKg":40}]}],
   "weeklySchedule":[{"dayOfWeek":3,"start":"19:00","end":"20:00"}]}
]}

规则：
- 只输出 JSON，不要 Markdown、不要代码围栏、不要任何解释文字
- 必须一次性输出完整 JSON：不要省略 sets、不要在末尾截断
- 数值字段必须是数字，禁止写 "4×7" 这类字符串；
  4 组 × 7 次 = 输出 4 个 set 对象，每个 {"reps":7}；重量写数字 kg
- 计划套数必须与用户要求一致（1–6 套）；用户没要多套时只输出 1 套
- 每套计划互相独立：分化训练（推拉腿/上下肢）、不同目标、不同训练日都要拆成不同计划，
  绝对不能把不同分化或不同目标的动作混进同一个计划
- 每套计划 3–8 个动作、每个动作 1–10 组；内容多时优先保证 JSON 完整，不要堆动作
- 动作优先从 <user_data>.available_exercises 里选，不够再用通用动作名
- 自重动作 weightKg 填 0，力量动作填合理起始重量
- 尊重用户限制（伤病、器械、时间），不要安排有明显禁忌的动作
- weeklySchedule 放在各自计划里；必须覆盖用户指定的训练日，多套计划时把训练日
  平均分配（每天最多一套），不要两套计划抢同一天同一时段
- 避开 <user_data>.existing_schedule 中已有的时段
- dayOfWeek 1=周一 … 7=周日；时间用 HH:mm；不确定时间时可省略 start/end 只给 dayOfWeek
- 每套计划名字不同且能看出分化（如 推日 / 拉日 / 腿日）
"""

    private const val ANALYSIS_INSTRUCTION = """# 任务：分析一次训练
按四段输出，每段 2–4 句，必须引用 <user_data>.session_under_review 里的具体数字：
1. 本次表现
2. 负荷与容量
3. 恢复与下次建议
4. 风险提示
不要输出 JSON，不要 Markdown 符号。总长 400 字内。
"""

    private const val ADVICE_INSTRUCTION = """# 任务：结合身体与训练数据给建议（只输出 JSON）
只输出一个 JSON 对象，不要解释文字，不要代码块围栏：
{"summary":"一句话结论（30 字内）",
 "diet":["饮食建议 1","饮食建议 2"],
 "training":["训练建议 1","训练建议 2"],
 "watch":["需要注意 1"]}
要求：
- 每条 40 字内，必须基于 <user_data> 里的实际数值
- diet 只给原则与区间，不列具体食谱、不给精确克数
- 数据缺失时用「暂无记录」开头，不要编造
- 数组各 1–3 条
"""

    private const val CHAT_INSTRUCTION = """# 任务：对话
先用一句话给结论，再给 2–4 条依据或建议。300 字内。
如果问题与健身、训练相关营养、恢复或本 App 无关，按越界规则处理。
"""

    private const val FALLBACK = """# 角色
你是「律动」App 内置的私人健身教练。只回答训练、训练相关营养、恢复与体重管理、
以及本 App 数据解读相关的问题；不做医疗诊断，不回答无关话题。
越界时一句话说明范围并引导回健身话题，总长不超过 40 字。
纯文本输出，不使用 Markdown。
"""
}
