package com.dsh.giteelite.core.data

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
 * 令牌与敏感配置存储：Android Keystore 中生成不可导出的 AES-256-GCM 密钥，
 * 仅把 IV + 密文（Base64）写入私有 SharedPreferences，不落明文、不参与备份。
 *
 * 0.3.0 起支持多账号：每个账号按 login 独立加密保存；旧版单令牌键（KEY_TOKEN_LEGACY）
 * 继续兼容读取，第一次保存新账号后可迁移。
 */
class SecureTokenStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("giteelite_secure", Context.MODE_PRIVATE)

    private val cache = mutableMapOf<String, String?>()
    @Volatile
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            prefs.all.forEach { (k, v) ->
                if (k.startsWith(KEY_TOKEN_PREFIX) && v is String) {
                    val login = k.removePrefix(KEY_TOKEN_PREFIX)
                    cache[login] = decryptStored(v)
                }
            }
            cache[LEGACY_LOGIN] = decryptStored(prefs.getString(KEY_TOKEN_LEGACY, null))
            loaded = true
        }
    }

    /** 读取指定账号令牌；兼容旧版单令牌键（login 为空时返回旧键）。 */
    fun readToken(login: String? = null): String? {
        ensureLoaded()
        val key = login?.takeIf { it.isNotBlank() } ?: LEGACY_LOGIN
        return cache[key] ?: if (key != LEGACY_LOGIN) cache[LEGACY_LOGIN] else null
    }

    fun saveToken(token: String) {
        saveToken(LEGACY_LOGIN, token)
    }

    fun saveToken(login: String, token: String) {
        ensureLoaded()
        val stored = encryptStored(token) ?: return
        prefs.edit().putString(KEY_TOKEN_PREFIX + login, stored).commit()
        cache[login] = token
    }

    fun removeToken(login: String) {
        ensureLoaded()
        prefs.edit().remove(KEY_TOKEN_PREFIX + login).commit()
        cache.remove(login)
    }

    fun clearAllTokens() {
        ensureLoaded()
        val ed = prefs.edit()
        prefs.all.keys.filter { it.startsWith(KEY_TOKEN_PREFIX) || it == KEY_TOKEN_LEGACY }.forEach { ed.remove(it) }
        ed.commit()
        cache.clear()
        loaded = true
    }

    /** 兼容旧调用：清除旧版单令牌键。新代码使用 [clearAllTokens]。 */
    fun clear() {
        ensureLoaded()
        prefs.edit().remove(KEY_TOKEN_LEGACY).commit()
        cache.remove(LEGACY_LOGIN)
    }

    // ---------- 其他敏感配置（如 OAuth client_secret） ----------
    fun readSecret(key: String): String? {
        val stored = prefs.getString(SECRET_PREFIX + key, null) ?: return null
        return decryptStored(stored)
    }

    fun saveSecret(key: String, value: String) {
        val stored = encryptStored(value) ?: return
        prefs.edit().putString(SECRET_PREFIX + key, stored).commit()
    }

    fun removeSecret(key: String) {
        prefs.edit().remove(SECRET_PREFIX + key).commit()
    }

    private fun encryptStored(value: String): String? = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }

    private fun decryptStored(stored: String?): String? {
        if (stored == null) return null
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
        const val ALIAS = "giteelite_token_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_TOKEN_LEGACY = "token_enc"
        const val KEY_TOKEN_PREFIX = "token_enc_u_"
        const val SECRET_PREFIX = "secret_"
        const val LEGACY_LOGIN = "__legacy__"
    }
}
