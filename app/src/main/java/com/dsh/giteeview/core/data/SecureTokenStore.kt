package com.dsh.giteeview.core.data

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
 * 令牌存储：Android Keystore 中生成不可导出的 AES-256-GCM 密钥，
 * 仅把 IV + 密文（Base64）写入私有 SharedPreferences，不落明文、不参与备份。
 */
class SecureTokenStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("giteeview_secure", Context.MODE_PRIVATE)

    @Volatile
    private var cachedToken: String? = null
    @Volatile
    private var loaded = false

    fun readToken(): String? {
        if (loaded) return cachedToken
        synchronized(this) {
            if (!loaded) {
                cachedToken = decryptStored()
                loaded = true
            }
            return cachedToken
        }
    }

    fun saveToken(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val stored = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
        prefs.edit().putString(KEY_TOKEN, stored).commit()
        cachedToken = token
        loaded = true
    }

    fun clear() {
        prefs.edit().remove(KEY_TOKEN).commit()
        cachedToken = null
        loaded = true
    }

    private fun decryptStored(): String? {
        val stored = prefs.getString(KEY_TOKEN, null) ?: return null
        return try {
            val parts = stored.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            // 密钥失效/数据损坏：按未登录处理并清掉坏数据
            prefs.edit().remove(KEY_TOKEN).apply()
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "giteeview_token_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_TOKEN = "token_enc"
    }
}
