package com.lvdong.fit.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import com.lvdong.fit.MainActivity
import com.lvdong.fit.R
import com.lvdong.fit.data.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 训练期间的前台服务：让进程常驻，BLE 心率与手环通道在息屏后不中断。
 * 通知内容跟随 Engine 状态刷新（心率 + 时长）。
 */
class TrainingService : Service() {

    companion object {
        private const val CHANNEL_ID = "lvdong_training_v2"
        private const val OLD_CHANNEL_ID = "lvdong_training"
        private const val NOTIF_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, TrainingService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TrainingService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        try {
            startForeground(NOTIF_ID, buildNotification("等待手环连接", 0, 0, false))
        } catch (t: Throwable) {
            // 后台被系统拉起时可能不允许启动前台服务，避免崩溃循环
            stopSelf()
            return
        }
        collectJob = scope.launch {
            Engine.get().state.collectLatest { s ->
                val manager = getSystemService(NotificationManager::class.java)
                val text = when {
                    s.sessionActive && s.hr > 0 -> "${s.exerciseName} · ${s.hr} BPM"
                    s.sessionActive -> "${s.exerciseName} · 等待心率"
                    s.hr > 0 -> "心率设备已连接 · ${s.hr} BPM"
                    else -> "请在设备设置开启心率广播"
                }
                manager.notify(
                    NOTIF_ID,
                    buildNotification(
                        text = text,
                        hr = s.hr,
                        elapsedMs = s.elapsedMs,
                        sessionActive = s.sessionActive
                    )
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        collectJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(OLD_CHANNEL_ID)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "保持手环通道与训练心率采集"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(
        text: String,
        hr: Int,
        elapsedMs: Long,
        sessionActive: Boolean
    ): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = when {
            sessionActive && hr > 0 -> "$hr BPM · ${format(elapsedMs)}"
            sessionActive -> format(elapsedMs)
            hr > 0 -> "心率 $hr BPM"
            else -> "手环通道守护中"
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("律动 · " + if (sessionActive) "训练中" else "手环守护")
            .setContentText(if (sessionActive) "$text · $title" else text)
            .setSmallIcon(R.drawable.ic_stat_lvdong)
            .setLargeIcon(Icon.createWithResource(this, R.drawable.ic_notif_logo))
            .setColor(0xFF2563EB.toInt())
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(pending)
            .build()
    }

    private fun format(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
    }
}
