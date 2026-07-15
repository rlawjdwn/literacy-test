package com.agentedu.nativeapp.data

import android.content.Context

/**
 * 로그인 토큰을 기기에 저장합니다. (React 앱의 localStorage("edu_token") 대응)
 */
class TokenStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("edu_native_prefs", Context.MODE_PRIVATE)

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_TOKEN) else putString(KEY_TOKEN, value)
            }.apply()
        }

    fun clear() {
        token = null
    }

    private companion object {
        const val KEY_TOKEN = "edu_token"
    }
}
