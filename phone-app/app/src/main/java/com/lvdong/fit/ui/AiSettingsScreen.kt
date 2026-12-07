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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lvdong.fit.ai.AiRepository
import com.lvdong.fit.ai.AiUiState
import com.lvdong.fit.data.Engine
import kotlinx.coroutines.launch

@Composable
internal fun AiSettingsScreen(engine: Engine, onBack: () -> Unit) {
    val repo = remember { AiRepository.get() }
    val aiState by repo.state.collectAsStateWithLifecycle()
    val s by engine.state.collectAsStateWithLifecycle()

    var provider by remember { mutableStateOf(repo.provider()) }
    var baseUrl by remember { mutableStateOf(repo.baseUrl()) }
    var model by remember { mutableStateOf(repo.model()) }
    var key by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(listOf<String>()) }
    var fetching by remember { mutableStateOf(false) }
    var fetchMessage by remember { mutableStateOf<String?>(null) }
    var fetchOk by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val scroll = rememberScrollState()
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
            Text("实验性", color = Blue, fontSize = 9.sp)
        }
        Spacer(Modifier.height(6.dp))
        Kicker("AI COACH · 实验性")
        Text("AI 设置", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp, modifier = Modifier.padding(top = 5.dp))
        Spacer(Modifier.height(12.dp))

        CardBox(padding = 14) {
            Column {
                Kicker("服务商")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiRepository.PRESETS.forEach { preset ->
                        val active = preset.id == provider
                        Box(
                            Modifier
                                .height(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) BluePale else Paper)
                                .border(1.dp, if (active) BlueSoft else Line, RoundedCornerShape(9.dp))
                                .clickable {
                                    provider = preset.id
                                    models = emptyList()
                                    fetchMessage = null
                                    if (preset.baseUrl.isNotBlank()) {
                                        baseUrl = preset.baseUrl
                                        model = preset.model
                                    }
                                }
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                preset.label,
                                color = if (active) Blue else GrayText,
                                fontSize = 9.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Base URL", color = GrayText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it.trim()
                        models = emptyList()
                        fetchMessage = null
                    },
                    singleLine = true,
                    placeholder = { Text("https://api.deepseek.com/v1", fontSize = 10.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )

                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("模型", color = GrayText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (fetching) {
                        Text("正在获取…", color = GrayMuted, fontSize = 8.sp)
                    } else {
                        TextLink("获取模型列表", Blue) {
                            fetchMessage = null
                            if (key.isBlank() && !repo.hasKey()) {
                                fetchOk = false
                                fetchMessage = "请先填写 API Key"
                            } else {
                                fetching = true
                                scope.launch {
                                    runCatching { repo.fetchModels(provider, baseUrl, key) }
                                        .onSuccess { list ->
                                            models = list
                                            fetchOk = true
                                            fetchMessage = "已获取 ${list.size} 个模型"
                                            if (model.isBlank() || model !in list) model = list.first()
                                        }
                                        .onFailure { throwable ->
                                            fetchOk = false
                                            fetchMessage = "获取失败：${throwable.message ?: "网络错误"}"
                                        }
                                    fetching = false
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Box {
                    OutlinedTextField(
                        value = model,
                        onValueChange = { if (provider == "custom") model = it.trim() },
                        singleLine = true,
                        readOnly = provider != "custom",
                        placeholder = {
                            Text(
                                if (provider == "custom") "手动输入模型名" else "点右侧获取或选择",
                                fontSize = 10.sp
                            )
                        },
                        trailingIcon = {
                            Text(
                                "▾",
                                color = Blue,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clickable { modelMenu = true }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp)
                    )
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        if (models.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("先点「获取模型列表」", color = GrayMuted, fontSize = 10.sp) },
                                onClick = { modelMenu = false }
                            )
                        } else {
                            models.forEach { item ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (item == model) "✓  $item" else item,
                                            color = if (item == model) Blue else Ink,
                                            fontSize = 10.sp
                                        )
                                    },
                                    onClick = {
                                        model = item
                                        modelMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                Text(
                    if (provider == "custom") "自定义服务商可手动输入，也可从获取到的列表中选择" else "从获取到的模型列表中选择",
                    color = GrayMuted,
                    fontSize = 8.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                fetchMessage?.let { message ->
                    Text(
                        message,
                        color = if (fetchOk) Green else Color(0xFFDC2626),
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Kicker("API Key")
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (repo.hasKey()) "已保存，重新输入可更换" else "尚未保存",
                        color = GrayMuted,
                        fontSize = 8.sp
                    )
                }
                Spacer(Modifier.height(5.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    singleLine = true,
                    placeholder = { Text(if (repo.hasKey()) "••••••••（已保存）" else "sk-…", fontSize = 10.sp) },
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Text(
                            if (showKey) "隐藏" else "显示",
                            color = Blue,
                            fontSize = 9.sp,
                            modifier = Modifier.clickable { showKey = !showKey }.padding(8.dp)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp)
                )

                Spacer(Modifier.height(12.dp))
                SecondaryButton("测试连接", Modifier.fillMaxWidth()) {
                    repo.testConnection(provider, baseUrl, model, key)
                }
                when (val state = aiState) {
                    is AiUiState.Working -> Text("正在连接…", color = GrayMuted, fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                    is AiUiState.TestResult -> Text(
                        state.message,
                        color = if (state.ok) Green else Color(0xFFDC2626),
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    is AiUiState.Failed -> Text(state.message, color = Color(0xFFDC2626), fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                    else -> Unit
                }

                Spacer(Modifier.height(12.dp))
                PrimaryButton(if (saved) "已保存" else "保存配置", background = Blue) {
                    repo.saveConfig(provider, baseUrl, model, key)
                    if (key.isBlank() && !repo.hasKey()) {
                        // 没有 Key 时也保存地址与模型，用户稍后补 Key
                    }
                    key = ""
                    saved = true
                    engine.refreshAiConfig()
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("清除密钥", color = Color(0xFFDC2626), fontSize = 10.sp, modifier = Modifier.clickable {
                        repo.clearKey()
                        saved = false
                        engine.refreshAiConfig()
                    })
                    Spacer(Modifier.weight(1f))
                    Text("清除后需要重新输入", color = GrayMuted, fontSize = 8.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        CardBox(padding = 14) {
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("数据授权", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    "开启后 AI 才能结合你的训练、身体数据与周计划给出针对性建议；只发送摘要，可随时关闭。",
                    color = GrayMuted,
                    fontSize = 9.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("允许读取并发送我的数据", color = Ink, fontSize = 10.sp, modifier = Modifier.weight(1f))
                    Switch(checked = s.aiConsent, onCheckedChange = { engine.setAiConsent(it) })
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        CardBox(padding = 14) {
            Column {
                Text("隐私说明", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                listOf(
                    "Key 仅保存在本机，使用系统 Keystore 加密。",
                    "训练与身体数据只发送到你填写的接口地址。",
                    "不会发送原始心率采样、设备地址和 Key 本身。",
                    "请勿使用公共或不可信的 API Key。"
                ).forEach { line ->
                    Text("· $line", color = GrayText, fontSize = 9.sp, lineHeight = 15.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
