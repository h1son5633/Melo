package io.github.h1son5633.melo.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first

val Context.meloDataStore by preferencesDataStore(name = "melo_store")

/**
 * 会话与设置存储。敏感值（cookie 等）用 Android Keystore 的 AES-GCM 密钥加密后再落盘；
 * 任何 toString / 日志都不输出明文（对齐 MusicOne SourceSessionSnapshot 的隐藏写法）。
 */
class SessionStore(private val context: Context) {

    private fun key(name: String) = stringPreferencesKey(name)

    suspend fun putPlain(name: String, value: String): Boolean {
        // 存储失败不能杀进程（v0.2.1 裸线程落盘异常即崩的教训），但要回报成败给登录链路
        return runCatching { context.meloDataStore.edit { it[key(name)] = value } }.isSuccess
    }

    suspend fun getPlain(name: String): String? =
        runCatching { context.meloDataStore.data.first()[key(name)] }.getOrNull()

    suspend fun remove(name: String) {
        context.meloDataStore.edit { it.remove(key(name)) }
    }

    suspend fun putSecret(name: String, value: String): Boolean =
        runCatching { putSecretInternal(name, value) }.isSuccess

    private suspend fun putSecretInternal(name: String, value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        putPlain("secret.$name", packed)
    }

    suspend fun getSecret(name: String): String? {
        val packed = getPlain("secret.$name") ?: return null
        return runCatching {
            val (ivB64, dataB64) = packed.split(":", limit = 2)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE, secretKey(),
                GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(dataB64, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrNull()
    }

    suspend fun removeSecret(name: String) = remove("secret.$name")

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEY_ALIAS = "melo_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
