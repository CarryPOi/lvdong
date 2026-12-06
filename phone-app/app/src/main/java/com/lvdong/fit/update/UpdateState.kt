package com.lvdong.fit.update

import java.io.File

/** 更新流程状态，UI 只读。 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val checkedAtMs: Long) : UpdateState
    data class Available(val manifest: UpdateManifest) : UpdateState
    data class Downloading(
        val manifest: UpdateManifest,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateState
    data class Verifying(val manifest: UpdateManifest) : UpdateState
    data class Ready(val manifest: UpdateManifest, val file: File) : UpdateState
    data class NeedInstallPermission(val manifest: UpdateManifest, val file: File) : UpdateState
    data object Installing : UpdateState
    data object Success : UpdateState
    data class Failed(val message: String) : UpdateState
}
