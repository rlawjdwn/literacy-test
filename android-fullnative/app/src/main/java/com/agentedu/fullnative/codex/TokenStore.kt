package com.agentedu.fullnative.codex

import android.content.Context

/** Codex OAuth 토큰을 기기에 저장합니다. (openai_codex_auth.py 의 codex_auth.json 대응) */
class TokenStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("codex_auth", Context.MODE_PRIVATE)

    val accessToken: String? get() = prefs.getString(KEY_ACCESS, null)
    val refreshToken: String? get() = prefs.getString(KEY_REFRESH, null)
    val expiresAt: Long get() = prefs.getLong(KEY_EXPIRES, 0L)
    val accountId: String? get() = prefs.getString(KEY_ACCOUNT, null)

    val isLoggedIn: Boolean get() = !accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank()

    fun save(tokens: CodexAuth.Tokens) {
        prefs.edit()
            .putString(KEY_ACCESS, tokens.accessToken)
            .putString(KEY_REFRESH, tokens.refreshToken)
            .putLong(KEY_EXPIRES, tokens.expiresAt)
            .putString(KEY_ACCOUNT, tokens.accountId)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_EXPIRES = "expires_at"
        const val KEY_ACCOUNT = "account_id"
    }
}
