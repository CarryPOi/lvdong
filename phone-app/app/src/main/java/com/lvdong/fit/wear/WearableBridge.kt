package com.lvdong.fit.wear

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.lvdong.fit.core.WatchNode
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.AuthApi
import com.xiaomi.xms.wearable.auth.Permission
import com.xiaomi.xms.wearable.message.MessageApi
import com.xiaomi.xms.wearable.message.OnMessageReceivedListener
import com.xiaomi.xms.wearable.node.NodeApi
import com.xiaomi.xms.wearable.service.OnServiceConnectionListener
import com.xiaomi.xms.wearable.service.ServiceApi

/**
 * 小米穿戴第三方 APP 能力开放 SDK 的封装。
 *
 * 通信链路：手环快应用 --interconnect--> 小米运动健康 --SDK--> 本 App。
 * 硬性要求：本 APK 的 applicationId 与 rpk 的 package 一致（com.lvdong.fit），
 * 且两者使用同一份签名证书。
 */
class WearableBridge(
    context: Context,
    private val listener: Listener
) {

    interface Listener {
        fun onServiceChanged(connected: Boolean)
        fun onNode(node: WatchNode?)
        fun onWearAppInstalled(installed: Boolean?)
        fun onMessage(text: String)
        fun onError(message: String)
    }

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private var serviceApi: ServiceApi? = null
    private var nodeApi: NodeApi? = null
    private var messageApi: MessageApi? = null
    private var authApi: AuthApi? = null

    private var nodeId: String? = null
    private var listenerAttached = false
    private val pending = ArrayDeque<String>()

    private val serviceListener = object : OnServiceConnectionListener {
        override fun onServiceConnected() {
            post { listener.onServiceChanged(true) }
            refreshNodes()
        }

        override fun onServiceDisconnected() {
            nodeId = null
            post { listener.onServiceChanged(false) }
        }
    }

    private val messageListener = OnMessageReceivedListener { _, bytes ->
        val text = try {
            String(bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            return@OnMessageReceivedListener
        }
        post { listener.onMessage(text) }
    }

    private fun post(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    fun start() {
        try {
            serviceApi = Wearable.getServiceApi(appContext)
            nodeApi = Wearable.getNodeApi(appContext)
            messageApi = Wearable.getMessageApi(appContext)
            authApi = Wearable.getAuthApi(appContext)
            serviceApi?.registerServiceConnectionListener(serviceListener)
            // 真正的连接状态以 onServiceConnected 回调为准，不能乐观置为已连接
            refreshNodes()
        } catch (t: Throwable) {
            post { listener.onError("穿戴服务初始化失败：${t.message}（请确认已安装并登录小米运动健康）") }
        }
    }

    fun stop() {
        try {
            if (listenerAttached) {
                nodeId?.let { messageApi?.removeListener(it) }
            }
            serviceApi?.unregisterServiceConnectionListener(serviceListener)
        } catch (e: Exception) {
            // ignore
        }
        listenerAttached = false
        pending.clear()
    }

    fun currentNodeId(): String? = nodeId

    fun refreshNodes() {
        val api = nodeApi ?: return
        try {
            api.connectedNodes
                .addOnSuccessListener { nodes ->
                    val node = nodes?.firstOrNull()
                    if (node == null) {
                        nodeId = null
                        post {
                            listener.onNode(null)
                            listener.onError("没有已连接的手环：请打开小米运动健康并确认手环已连接")
                        }
                    } else {
                        val id = node.id
                        val info = WatchNode(id, node.name ?: "")
                        post { listener.onNode(info) }
                        attach(id)
                    }
                }
                .addOnFailureListener { e ->
                    post { listener.onError("读取已连接设备失败：${e.message}") }
                }
        } catch (t: Throwable) {
            post { listener.onError("读取设备失败：${t.message}") }
        }
    }

    private fun attach(id: String) {
        nodeId = id
        if (!listenerAttached) {
            try {
                messageApi?.addListener(id, messageListener)
                    ?.addOnFailureListener { e -> post { listener.onError("监听手环消息失败：${e.message}") } }
                listenerAttached = true
            } catch (t: Throwable) {
                post { listener.onError("监听手环消息失败：${t.message}") }
            }
        }
        try {
            authApi?.requestPermission(id, Permission.DEVICE_MANAGER, Permission.NOTIFY)
                ?.addOnFailureListener { e -> post { listener.onError("申请穿戴权限失败：${e.message}") } }
        } catch (e: Exception) {
            // ignore
        }
        try {
            nodeApi?.isWearAppInstalled(id)
                ?.addOnSuccessListener { installed -> post { listener.onWearAppInstalled(installed) } }
        } catch (e: Exception) {
            // ignore
        }
        flushPending()
    }

    /** 发送 JSON 文本；若当前没有 node，则先入队并尝试刷新设备。 */
    fun send(text: String): Boolean {
        val id = nodeId
        if (id == null) {
            if (pending.size >= 30) pending.removeFirst()
            pending.addLast(text)
            refreshNodes()
            return false
        }
        return sendNow(id, text)
    }

    private fun sendNow(id: String, text: String): Boolean {
        return try {
            messageApi?.sendMessage(id, text.toByteArray(Charsets.UTF_8))
                ?.addOnFailureListener { e ->
                    post { listener.onError("下发手环失败：${e.message}") }
                    if (pending.size >= 30) pending.removeFirst()
                    pending.addLast(text)
                }
            true
        } catch (t: Throwable) {
            post { listener.onError("下发手环失败：${t.message}") }
            false
        }
    }

    private fun flushPending() {
        val id = nodeId ?: return
        while (pending.isNotEmpty()) {
            sendNow(id, pending.removeFirst())
        }
    }

    /** 手机端点按「打开手环界面」：用 HAP 链接拉起 rpk（未注册也能打开首页）。 */
    fun launchWearApp() {
        val id = nodeId ?: return
        try {
            nodeApi?.launchWearApp(id, "hap://app/com.lvdong.fit")
                ?.addOnFailureListener { e -> post { listener.onError("打开手环应用失败：${e.message}") } }
        } catch (t: Throwable) {
            post { listener.onError("打开手环应用失败：${t.message}") }
        }
    }
}
