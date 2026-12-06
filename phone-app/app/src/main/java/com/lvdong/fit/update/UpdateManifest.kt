package com.lvdong.fit.update

import java.net.URI

/**
 * 在线更新清单。由 Release 资产 update.json 提供，不依赖服务器。
 * 字段保持向后兼容：缺失字段用默认值，未知字段忽略。
 */
data class UpdateManifest(
    val schema: Int = 0,
    val packageName: String = "",
    val versionCode: Int = 0,
    val versionName: String = "",
    val minSupportedVersionCode: Int = 0,
    val apkUrl: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val publishedAt: String = "",
    val changelog: List<String>? = null,
    val mandatory: Boolean = false
) {
    fun isNewerThan(currentVersionCode: Int): Boolean = versionCode > currentVersionCode

    fun isImportantFor(currentVersionCode: Int): Boolean =
        mandatory || (minSupportedVersionCode > 0 && minSupportedVersionCode > currentVersionCode)

    fun changelogLines(): List<String> =
        changelog?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    /**
     * 安装前的清单校验；返回 null 表示通过。
     * allowHttp 只应在 debug 本地测试时为 true。
     */
    fun validationError(
        currentPackageName: String,
        currentVersionCode: Int,
        allowHttp: Boolean
    ): String? {
        if (schema != 1) return "更新清单版本不支持：$schema"
        if (packageName != currentPackageName) return "更新包名不匹配：$packageName"
        if (versionCode <= 0) return "更新清单 versionCode 无效"
        if (versionName.isBlank()) return "更新清单 versionName 为空"
        if (versionCode <= currentVersionCode) return "更新清单不是更高版本"
        if (sha256.length != 64 || sha256.any { it !in "0123456789abcdefABCDEF" }) {
            return "更新清单 sha256 无效"
        }
        if (sizeBytes <= 0L || sizeBytes > 100L * 1024 * 1024) return "更新包大小异常"
        if (minSupportedVersionCode < 0) return "minSupportedVersionCode 无效"
        val uri = runCatching { URI(apkUrl) }.getOrNull() ?: return "更新包地址无效"
        if (uri.scheme != "https" && !(allowHttp && uri.scheme == "http")) {
            return "更新包地址必须使用 HTTPS"
        }
        if (uri.host.isNullOrBlank()) return "更新包地址缺少主机名"
        if (!apkUrl.endsWith(".apk", ignoreCase = true)) return "更新包地址不是 APK"
        return null
    }

    companion object {
        fun formatSize(bytes: Long): String {
            if (bytes <= 0) return "未知大小"
            val mb = bytes / 1024.0 / 1024.0
            return if (mb >= 1) String.format("%.1f MB", mb) else "${bytes / 1024} KB"
        }
    }
}
