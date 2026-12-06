package com.lvdong.fit.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.coroutines.delay

// ------------------------------------------------------------------ palette

internal val Ink = Color(0xFF0A0A0A)
internal val Paper = Color(0xFFFFFFFF)
internal val Soft = Color(0xFFF3F4F6)
internal val Line = Color(0xFFE5E7EB)
internal val Blue = Color(0xFF2563EB)
internal val BlueSoft = Color(0xFF93C5FD)
internal val BluePale = Color(0xFFDBEAFE)
internal val GrayText = Color(0xFF6B7280)
internal val GrayMuted = Color(0xFF9CA3AF)
internal val Red = Color(0xFFE11D48)
internal val RedSoft = Color(0xFFFECDD3)
internal val Green = Color(0xFF15803D)
internal val GreenPale = Color(0xFFF0FDF4)
internal val GreenLine = Color(0xFFDCFCE7)
internal val Amber = Color(0xFFB45309)
internal val AmberPale = Color(0xFFFFFBEB)
internal val AmberLine = Color(0xFFFDE68A)

// ------------------------------------------------------------------ basics

@Composable
internal fun Kicker(text: String, blue: Boolean = false) {
    Text(
        text.uppercase(),
        color = if (blue) Blue else GrayText,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
}

@Composable
internal fun CardBox(
    modifier: Modifier = Modifier,
    padding: Int = 16,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Paper)
            .border(1.dp, Line, shape)
            .padding(padding.dp)
    ) {
        content()
    }
}

@Composable
internal fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Ink,
    height: Dp = 52.dp,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = androidx.compose.animation.core.tween(100),
        label = "primaryPress"
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(height / 2))
            .background(background)
            .clickable(interactionSource = interaction, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
    }
}

@Composable
internal fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(Paper)
            .border(1.dp, Line, shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun SmallButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .height(36.dp)
            .clip(shape)
            .background(Paper)
            .border(1.dp, Line, shape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = GrayText, fontSize = 11.sp)
    }
}

@Composable
internal fun TextLink(text: String, color: Color = Blue, onClick: () -> Unit) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clickable { onClick() }
    )
}

@Composable
internal fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
}

@Composable
internal fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF1F2F4))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (active) Paper else Color.Transparent)
                    .border(1.dp, if (active) Color(0xFFE1E4E8) else Color.Transparent, RoundedCornerShape(11.dp))
                    .clickable { onSelect(option) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label(option),
                    color = if (active) Ink else GrayText,
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

// ------------------------------------------------------------------ inputs

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberFieldBringIntoView(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (focused) {
            delay(180)
            requester.bringIntoView()
        }
    }
    return Modifier
        .onFocusChanged { focused = it.isFocused }
        .bringIntoViewRequester(requester)
}

@Composable
internal fun NumberField(value: Int, onValue: (Int) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = if (value == 0) "" else value.toString(),
        onValueChange = { text -> onValue(text.filter { it.isDigit() }.toIntOrNull() ?: 0) },
        modifier = modifier.height(52.dp).then(rememberFieldBringIntoView()),
        singleLine = true,
        shape = RoundedCornerShape(9.dp),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

internal fun decimalText(value: Double): String = when {
    value <= 0.0 -> ""
    value % 1.0 == 0.0 -> value.toInt().toString()
    else -> String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

internal fun sanitizeDecimal(raw: String): String {
    val normalized = raw.replace(',', '.')
    val sb = StringBuilder()
    var dot = false
    var decimals = 0
    normalized.forEach { c ->
        when {
            c.isDigit() && !dot -> sb.append(c)
            c.isDigit() && decimals < 2 -> {
                sb.append(c)
                decimals++
            }
            c == '.' && !dot -> {
                sb.append('.')
                dot = true
            }
        }
    }
    return sb.toString()
}

@Composable
internal fun DecimalField(value: Double, onValue: (Double) -> Unit, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(decimalText(value)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value, focused) {
        if (!focused) {
            val formatted = decimalText(value)
            if (text != formatted) text = formatted
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val clean = sanitizeDecimal(raw)
            text = clean
            onValue(clean.toDoubleOrNull() ?: 0.0)
        },
        modifier = modifier
            .height(52.dp)
            .then(rememberFieldBringIntoView())
            .onFocusChanged { focused = it.isFocused },
        singleLine = true,
        shape = RoundedCornerShape(9.dp),
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    )
}

// ------------------------------------------------------------------ rest picker

@Composable
private fun RestChip(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) BluePale else Paper)
            .border(1.dp, if (active) BlueSoft else Line, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (active) Blue else GrayText,
            fontSize = 9.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/**
 * 组间休息选择：快捷值 + 自定义（10–600 秒）。
 * value = 0 且 allowInherit 为真时表示"继承默认"。
 */
@Composable
internal fun RestPicker(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    allowInherit: Boolean = false,
    onChange: (Int) -> Unit
) {
    var showCustom by remember { mutableStateOf(false) }
    val presets = listOf(30, 60, 90, 120, 180)
    val display = when {
        allowInherit && value <= 0 -> "继承默认"
        value > 0 -> "${value}s"
        else -> "未设置"
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = GrayMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(display, color = Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (allowInherit) {
                RestChip("继承默认", value <= 0) { onChange(0) }
            }
            presets.take(3).forEach { seconds ->
                RestChip("${seconds}s", value == seconds) { onChange(seconds) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            presets.drop(3).forEach { seconds ->
                RestChip("${seconds}s", value == seconds) { onChange(seconds) }
            }
            RestChip("自定义…", value > 0 && value !in presets) { showCustom = true }
        }
    }

    if (showCustom) {
        RestDialog(
            initial = if (value in 10..600) value else 90,
            onDismiss = { showCustom = false },
            onConfirm = {
                onChange(it)
                showCustom = false
            }
        )
    }
}

@Composable
private fun RestDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义休息时间", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                Text("范围 10–600 秒", color = GrayMuted, fontSize = 9.sp)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("−5") {
                        val v = (text.toIntOrNull() ?: 90) - 5
                        text = v.coerceAtLeast(10).toString()
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.filter { c -> c.isDigit() }.take(3) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, textAlign = TextAlign.Center),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        suffix = { Text("秒", fontSize = 10.sp, color = GrayMuted) }
                    )
                    SmallButton("+5") {
                        val v = (text.toIntOrNull() ?: 90) + 5
                        text = v.coerceAtMost(600).toString()
                    }
                }
                if (error.isNotEmpty()) {
                    Text(error, color = Color(0xFFDC2626), fontSize = 9.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = text.toIntOrNull()
                when {
                    v == null -> error = "请输入数字"
                    v !in 10..600 -> error = "请输入 10–600 之间的秒数"
                    else -> onConfirm(v)
                }
            }) { Text("保存", color = Blue) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = GrayText) }
        },
        containerColor = Paper
    )
}
