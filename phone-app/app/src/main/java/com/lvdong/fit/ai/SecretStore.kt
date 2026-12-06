package com.lvdong.fit.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API Key 存储：Android Keystore 里的 AES/GCM 密钥加密后放 SharedPreferences。
 * 只保护本机静态存储；Root/恶意软件仍可能读取，界面需要提示不要用公共 Key。
 */
class SecretStore(context: Context) {

    private val prefs = context.getSharedPreferences("lvdong_secrets", Context.MODE_PRIVATE)

    private val alias = "lvdong_ai_key_v1"

    private fun keyStore(): KeyStore =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun secretKey(): SecretKey {
        val ks = keyStore()
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun save(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clear()
            return
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            val payload = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
                ":" + Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit().putString("ai_key", payload).apply()
        } catch (t: Throwable) {
            // Keystore 不可用时宁可让用户重新输入，也不落明文
            prefs.edit().remove("ai_key").apply()
        }
    }

    fun load(): String? {
        val payload = prefs.getString("ai_key", null) ?: return null
        val parts = payload.split(":")
        if (parts.size != 2) {
            clear()
            return null
        }
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (t: Throwable) {
            // 备份恢复后 Keystore 密钥失效：清掉密文，让用户重新输入
            clear()
            null
        }
    }

    fun has(): Boolean = !prefs.getString("ai_key", null).isNullOrBlank()

    fun clear() {
        prefs.edit().remove("ai_key").apply()
        runCatching {
            val ks = keyStore()
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        }
    }
}
