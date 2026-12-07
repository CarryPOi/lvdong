package com.lvdong.fit

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.lvdong.fit.data.Engine
import com.lvdong.fit.service.TrainingService
import com.lvdong.fit.ui.IntroOverlay
import com.lvdong.fit.ui.LvdongRoot
import com.lvdong.fit.ui.LvdongTheme
import com.lvdong.fit.update.UpdateManager

class MainActivity : ComponentActivity() {

    private data class PendingExport(val name: String, val content: String)

    private var pending by mutableStateOf<PendingExport?>(null)

    private val createCsv = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        val data = pending
        pending = null
        if (uri == null || data == null) return@registerForActivityResult
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                // BOM：让 Excel 正确识别 UTF-8 中文
                out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                out.write(data.content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            LvdongTheme {
                var showIntro by rememberSaveable {
                    mutableStateOf(!Engine.get().state.value.sessionActive)
                }
                Box(Modifier.fillMaxSize()) {
                    LvdongRoot(Engine.get()) { name, content ->
                        pending = PendingExport(name, content)
                        createCsv.launch(name)
                    }
                    if (showIntro) {
                        IntroOverlay(onDone = { showIntro = false })
                    }
                }
                if (!showIntro) RequestPermissions()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        startKeepAliveService()
        if (hasBlePermissions()) Engine.get().connectLastHr()
        UpdateManager.get().checkIfDue(Engine.get().state.value.sessionActive)
    }

    private fun hasBlePermissions(): Boolean {
        val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        return needed.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * 心率靠 BLE 广播回调，应用退到后台被冻结会断连；
     * 因此只要蓝牙权限齐了就常驻前台服务，保证训练中心率不断。
     */
    private fun startKeepAliveService() {
        val granted = hasBlePermissions()
        if (!granted) return
        runCatching { TrainingService.start(this) }
    }

    @Composable
    private fun RequestPermissions() {
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            startKeepAliveService()
            if (hasBlePermissions()) Engine.get().connectLastHr()
        }

        LaunchedEffect(Unit) {
            val wanted = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(Manifest.permission.BLUETOOTH_SCAN)
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            if (wanted.isNotEmpty()) launcher.launch(wanted.toTypedArray()) else startKeepAliveService()
        }
    }
}

