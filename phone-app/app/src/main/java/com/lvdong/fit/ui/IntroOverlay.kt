package com.lvdong.fit.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * 冷启动进场动画：品牌折线淡入放大 → 蓝点脉冲 → 文字浮现 → 整层淡出。
 * 点击任意位置可跳过；由 External 层用 rememberSaveable 控制只播一次。
 */
@Composable
fun IntroOverlay(onDone: () -> Unit) {
    var finished by remember { mutableStateOf(false) }
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.82f) }
    val dotAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }

    fun finish() {
        if (!finished) {
            finished = true
            onDone()
        }
    }

    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        logoScale.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        dotAlpha.animateTo(1f, tween(150))
        textAlpha.animateTo(1f, tween(220))
        delay(320)
        overlayAlpha.animateTo(0f, tween(200))
        finish()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(Soft)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!finished) {
                    finished = true
                    onDone()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(
                Modifier
                    .size(74.dp)
                    .graphicsLayer {
                        alpha = logoAlpha.value
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    }
            ) {
                val w = size.width
                val h = size.height
                val y = h * 0.55f
                val path = Path().apply {
                    moveTo(w * 0.02f, y)
                    lineTo(w * 0.22f, y)
                    lineTo(w * 0.30f, h * 0.16f)
                    lineTo(w * 0.40f, h * 0.90f)
                    lineTo(w * 0.50f, h * 0.38f)
                    lineTo(w * 0.58f, y)
                    lineTo(w * 0.82f, y)
                }
                drawPath(
                    path,
                    Ink,
                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(
                    Blue.copy(alpha = dotAlpha.value),
                    radius = 3.2.dp.toPx(),
                    center = Offset(w * 0.90f, y)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "律动",
                color = Ink.copy(alpha = textAlpha.value),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "LVDONG // TRAINING",
                color = GrayMuted.copy(alpha = textAlpha.value),
                fontSize = 9.sp,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(26.dp))
            Text(
                "点击跳过",
                color = GrayMuted.copy(alpha = textAlpha.value * 0.7f),
                fontSize = 8.sp
            )
        }
    }
}
