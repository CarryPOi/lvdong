package com.lvdong.fit.update

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.google.gson.Gson
import com.lvdong.fit.BuildConfig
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
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.security.MessageDigest

/**
 * 应用内更新：检查清单 → 下载 → 校验 → 调起系统安装器。
 * 不静默安装；所有权与校验都在本机完成。
 */
class UpdateManager private constructor(private val app: Application) {

    companion object {
        @Volatile
        private var instance: UpdateManager? = null

        fun init(app: Application): UpdateManager = instance ?: synchronized(UpdateManager::class.java) {
            instance ?: UpdateManager(app).also {
                instance = it
                it.cleanupOldFiles()
            }
        }

        fun get(): UpdateManager = instance ?: error("UpdateManager 尚未初始化")
    }

    private val settings = Settings(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gson = Gson()
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var currentManifest: UpdateManifest? = null
    private var currentFile: File? = null

    fun manifestUrl(): String =
        settings.updateManifestUrl.ifBlank { BuildConfig.UPDATE_MANIFEST_URL }

    fun isUsingDefaultSource(): Boolean = settings.updateManifestUrl.isBlank()

    fun setManifestUrl(url: String) {
        settings.updateManifestUrl = url
    }

    fun resetManifestUrl() {
        settings.updateManifestUrl = ""
    }

    fun autoCheckEnabled(): Boolean = settings.autoCheckUpdate

    fun setAutoCheckEnabled(enabled: Boolean) {
        settings.autoCheckUpdate = enabled
    }

    fun wifiOnly(): Boolean = settings.wifiOnlyUpdate

    fun setWifiOnly(enabled: Boolean) {
        settings.wifiOnlyUpdate = enabled
    }

    /** 启动时调用：训练中不检查，24 小时内不重复检查。 */
    fun checkIfDue(sessionActive: Boolean) {
        if (sessionActive) return
        if (!settings.autoCheckUpdate) return
        val now = System.currentTimeMillis()
        if (now - settings.lastUpdateCheckMs in 0L until 24L * 3600 * 1000) return
        check(force = false)
    }

    fun check(force: Boolean = false) {
        if (checkJob?.isActive == true) return
        if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Installing) return
        checkJob = scope.launch {
            _state.value = UpdateState.Checking
            try {
                val url = manifestUrl()
                if (!isAllowedUrl(url)) throw IOException("更新源必须是 HTTPS（debug 本地测试除外）")
                val manifest = fetchManifest(url)
                val structural = manifest.validationError(app.packageName, 0, BuildConfig.DEBUG)
                if (structural != null) throw IOException(structural)
                settings.lastUpdateCheckMs = System.currentTimeMillis()
                currentManifest = manifest
                if (manifest.isNewerThan(BuildConfig.VERSION_CODE)) {
                    settings.pendingUpdateVersionCode = manifest.versionCode
                    _state.value = UpdateState.Available(manifest)
                } else {
                    _state.value = UpdateState.UpToDate(settings.lastUpdateCheckMs)
                }
            } catch (e: Exception) {
                _state.value = UpdateState.Failed(friendly(e))
            }
        }
    }

    fun download() {
        val available = _state.value as? UpdateState.Available ?: return
        if (downloadJob?.isActive == true) return
        val manifest = available.manifest
        downloadJob = scope.launch {
            val dir = File(app.cacheDir, "updates").apply { mkdirs() }
            val finalFile = File(dir, "lvdong-${manifest.versionName}-${manifest.versionCode}.apk")
            val part = File(dir, "${finalFile.name}.part")
            try {
                val check = manifest.validationError(app.packageName, BuildConfig.VERSION_CODE, BuildConfig.DEBUG)
                if (check != null) throw IOException(check)
                if (settings.wifiOnlyUpdate && !isWifi()) {
                    throw IOException("已开启仅 Wi-Fi 下载，请连接 Wi-Fi 后重试")
                }
                if (dir.usableSpace in 0L until manifest.sizeBytes * 2) {
                    throw IOException("存储空间不足")
                }
                part.delete()
                finalFile.delete()

                val conn = openConnection(manifest.apkUrl)
                val total = if (manifest.sizeBytes > 0) manifest.sizeBytes else conn.contentLengthLong
                _state.value = UpdateState.Downloading(manifest, 0L, total)
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastEmit = 0L
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (isActive) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 120) {
                                lastEmit = now
                                _state.value = UpdateState.Downloading(manifest, downloaded, total)
                            }
                        }
                        out.flush()
                    }
                }
                conn.disconnect()
                if (downloaded != manifest.sizeBytes) {
                    throw IOException("下载不完整（$downloaded / ${manifest.sizeBytes} 字节）")
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!hash.equals(manifest.sha256, ignoreCase = true)) {
                    throw IOException("APK 校验失败，文件可能损坏")
                }
                if (!part.renameTo(finalFile)) {
                    part.copyTo(finalFile, overwrite = true)
                    part.delete()
                }
                _state.value = UpdateState.Verifying(manifest)
                verifyPackage(finalFile, manifest)
                currentFile = finalFile
                _state.value = UpdateState.Ready(manifest, finalFile)
            } catch (e: Exception) {
                part.delete()
                _state.value = UpdateState.Failed(friendly(e))
            }
        }
    }

    fun cancel() {
        downloadJob?.cancel()
        downloadJob = null
        val manifest = currentManifest
        _state.value = if (manifest != null && manifest.isNewerThan(BuildConfig.VERSION_CODE)) {
            UpdateState.Available(manifest)
        } else {
            UpdateState.Idle
        }
    }

    fun reset() {
        checkJob?.cancel()
        downloadJob?.cancel()
        checkJob = null
        downloadJob = null
        currentManifest = null
        currentFile = null
        _state.value = UpdateState.Idle
    }

    /** 由设置页调用；未授权时返回 NeedInstallPermission，UI 引导去系统设置。 */
    fun install(context: Context) {
        val state = _state.value
        val manifest: UpdateManifest
        val file: File
        when (state) {
            is UpdateState.Ready -> {
                manifest = state.manifest
                file = state.file
            }
            is UpdateState.NeedInstallPermission -> {
                manifest = state.manifest
                file = state.file
            }
            else -> return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _state.value = UpdateState.NeedInstallPermission(manifest, file)
            return
        }
        try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL
            ).apply {
                setAppPackageName(app.packageName)
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, -1).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val intent = Intent(context, InstallResultReceiver::class.java)
                    .setAction(InstallResultReceiver.ACTION)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                session.commit(pending.intentSender)
            }
            _state.value = UpdateState.Installing
        } catch (e: Exception) {
            _state.value = UpdateState.Failed(friendly(e))
        }
    }

    fun onInstallPendingUserAction() {
        _state.value = UpdateState.Installing
    }

    fun onInstallSuccess() {
        settings.pendingUpdateVersionCode = 0
        _state.value = UpdateState.Success
    }

    fun onInstallFailure(message: String) {
        _state.value = UpdateState.Failed(message.ifBlank { "安装失败" })
    }

    // ---------------------------------------------------------------- 内部

    private fun fetchManifest(url: String): UpdateManifest {
        val conn = openConnection(url)
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        if (text.length > 256 * 1024) throw IOException("更新清单过大")
        return gson.fromJson(text, UpdateManifest::class.java)
            ?: throw IOException("更新清单为空")
    }

    private fun openConnection(rawUrl: String): HttpURLConnection {
        var current = URI(rawUrl).toURL()
        for (i in 0 until 5) {
            val conn = current.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.useCaches = false
            conn.setRequestProperty("Connection", "close")
            conn.setRequestProperty("User-Agent", "Lvdong/${BuildConfig.VERSION_NAME} (Android)")
            conn.setRequestProperty("Accept", "application/json, application/vnd.android.package-archive, */*")
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IOException("更新源重定向缺少地址")
                current = current.toURI().resolve(location).toURL()
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IOException("更新源返回 HTTP $code")
            }
            return conn
        }
        throw IOException("更新源重定向次数过多")
    }

    private fun isAllowedUrl(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        if (uri.scheme == "https") return !uri.host.isNullOrBlank()
        if (BuildConfig.DEBUG && uri.scheme == "http") {
            return uri.host in setOf("10.0.2.2", "localhost", "127.0.0.1")
        }
        return false
    }

    private fun isWifi(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun verifyPackage(file: File, manifest: UpdateManifest) {
        val pm = app.packageManager
        val flags = signingFlags()
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IOException("无法读取下载的 APK")
        if (archive.packageName != app.packageName) {
            throw IOException("APK 包名不匹配：${archive.packageName}")
        }
        val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        if (archiveCode != manifest.versionCode.toLong()) {
            throw IOException("APK 版本号与清单不一致")
        }
        if (archiveCode <= BuildConfig.VERSION_CODE.toLong()) {
            throw IOException("APK 版本不高于当前版本")
        }
        val archiveCerts = certHashes(archive)
        @Suppress("DEPRECATION")
        val installed = pm.getPackageInfo(app.packageName, flags)
        val installedCerts = certHashes(installed)
        if (archiveCerts.isEmpty() || installedCerts.isEmpty()) {
            throw IOException("无法读取 APK 签名")
        }
        if (archiveCerts != installedCerts) {
            throw IOException("APK 签名与已安装版本不一致，已拒绝安装")
        }
    }

    @Suppress("DEPRECATION")
    private fun certHashes(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()
        return signatures.map { sha256(it.toByteArray()) }.toSet()
    }

    private fun sha256(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }

    private fun friendly(e: Throwable): String {
        val raw = e.message ?: ""
        if (e is java.io.EOFException || raw.contains("unexpected end of stream", ignoreCase = true)) {
            return "下载连接中断，请重试"
        }
        return when (e) {
            is UnknownHostException -> "无法连接更新源（网络或 DNS）"
            is SocketTimeoutException -> "连接更新源超时"
            is IOException -> raw.ifBlank { "网络错误" }
            else -> raw.ifBlank { "更新失败" }
        }
    }

    private fun cleanupOldFiles() {
        val dir = File(app.cacheDir, "updates")
        val cutoff = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        dir.listFiles()?.forEach {
            if (it.name.endsWith(".part") || it.lastModified() < cutoff) it.delete()
        }
    }
}
