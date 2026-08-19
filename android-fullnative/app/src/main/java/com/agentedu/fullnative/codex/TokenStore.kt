package com.agentedu.fullnative.codex

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** OAuth 토큰을 Android Keystore 키로 암호화해 저장합니다. */
class TokenStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    init {
        migratePlainTextIfNeeded()
    }

    val accessToken: String? get() = readSecret(KEY_ACCESS)
    val refreshToken: String? get() = readSecret(KEY_REFRESH)
    val expiresAt: Long get() = prefs.getLong(KEY_EXPIRES, 0L)
    val accountId: String? get() = readSecret(KEY_ACCOUNT)
    val isLoggedIn: Boolean get() = !accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank()

    fun save(tokens: CodexAuth.Tokens) {
        val editor = prefs.edit()
            .putString(KEY_ACCESS, encrypt(tokens.accessToken))
            .putLong(KEY_EXPIRES, tokens.expiresAt)
            .putBoolean(KEY_ENCRYPTED, true)
        tokens.refreshToken?.let { editor.putString(KEY_REFRESH, encrypt(it)) }
        tokens.accountId?.let { editor.putString(KEY_ACCOUNT, encrypt(it)) }
        editor.apply()
    }

    fun clear() = prefs.edit().clear().apply()

    private fun readSecret(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return if (prefs.getBoolean(KEY_ENCRYPTED, false)) {
            runCatching { decrypt(stored) }.getOrNull()
        } else stored
    }

    private fun migratePlainTextIfNeeded() {
        if (prefs.getBoolean(KEY_ENCRYPTED, false)) return
        val access = prefs.getString(KEY_ACCESS, null) ?: return
        val refresh = prefs.getString(KEY_REFRESH, null)
        val account = prefs.getString(KEY_ACCOUNT, null)
        runCatching {
            prefs.edit()
                .putString(KEY_ACCESS, encrypt(access))
                .apply {
                    refresh?.let { putString(KEY_REFRESH, encrypt(it)) }
                    account?.let { putString(KEY_ACCOUNT, encrypt(it)) }
                }
                .putBoolean(KEY_ENCRYPTED, true)
                .apply()
        }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val payload = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, payload.copyOfRange(0, IV_BYTES)))
        return String(cipher.doFinal(payload.copyOfRange(IV_BYTES, payload.size)), Charsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val PREFS = "codex_auth"
        const val KEY_ALIAS = "agent_edu_oauth_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_EXPIRES = "expires_at"
        const val KEY_ACCOUNT = "account_id"
        const val KEY_ENCRYPTED = "encrypted_v1"
    }
}
