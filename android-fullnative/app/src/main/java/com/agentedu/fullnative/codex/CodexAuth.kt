package com.agentedu.fullnative.codex

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.security.SecureRandom

/** 화면에 그대로 보여줄 메시지를 담는 예외. */
class CodexException(message: String) : Exception(message)

/**
 * openai_codex_auth.py 의 OAuth(PKCE) 로그인 + 토큰 교환/리프레시를 Kotlin 으로 옮긴 것.
 * ChatGPT 구독 계정으로 로그인해서 얻은 토큰을 codex 백엔드 호출에 사용합니다.
 */
object CodexAuth {
    const val CLIENT_ID = "app_EMoamEEZ73f0CkXaXp7hrann"
    const val AUTHORIZE_URL = "https://auth.openai.com/oauth/authorize"
    const val TOKEN_URL = "https://auth.openai.com/oauth/token"
    const val REDIRECT_URI = "http://localhost:1455/auth/callback"
    const val SCOPE = "openid profile email offline_access"
    const val CALLBACK_PORT = 1455

    private val http = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    data class Pkce(val verifier: String, val challenge: String)
    data class Tokens(
        val accessToken: String,
        val refreshToken: String?,
        val expiresAt: Long, // epoch seconds
        val accountId: String?,
    )

    fun generatePkce(): Pkce {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val verifier = b64url(bytes)
        val challenge = b64url(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        )
        return Pkce(verifier, challenge)
    }

    fun buildAuthorizeUrl(challenge: String, state: String): String =
        Uri.parse(AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", SCOPE)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .appendQueryParameter("id_token_add_organizations", "true")
            .appendQueryParameter("codex_cli_simplified_flow", "true")
            .appendQueryParameter("originator", "python-cli")
            .build()
            .toString()

    suspend fun exchangeCode(code: String, verifier: String): Tokens = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", CLIENT_ID)
            .add("code", code)
            .add("code_verifier", verifier)
            .add("redirect_uri", REDIRECT_URI)
            .build()
        postToken(form, null)
    }

    suspend fun refresh(refreshToken: String): Tokens = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", CLIENT_ID)
            .add("refresh_token", refreshToken)
            .build()
        postToken(form, refreshToken)
    }

    private fun postToken(form: FormBody, fallbackRefresh: String?): Tokens {
        val req = Request.Builder().url(TOKEN_URL).post(form).build()
        http.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw CodexException("토큰 요청 실패 (${resp.code}): ${bodyStr.take(300)}")
            }
            val obj = json.parseToJsonElement(bodyStr).jsonObject
            val access = obj["access_token"]?.jsonPrimitive?.contentOrNull
                ?: throw CodexException("응답에 access_token 이 없습니다: ${bodyStr.take(300)}")
            val refresh = obj["refresh_token"]?.jsonPrimitive?.contentOrNull ?: fallbackRefresh
            val expiresIn = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 0L
            val expiresAt = System.currentTimeMillis() / 1000 + expiresIn
            return Tokens(access, refresh, expiresAt, decodeAccountId(access))
        }
    }

    /** access_token(JWT) 페이로드에서 chatgpt_account_id 추출. */
    fun decodeAccountId(accessToken: String): String? = try {
        val parts = accessToken.split(".")
        if (parts.size != 3) {
            null
        } else {
            val payload = String(
                Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP),
                Charsets.UTF_8,
            )
            json.parseToJsonElement(payload).jsonObject["https://api.openai.com/auth"]
                ?.jsonObject?.get("chatgpt_account_id")?.jsonPrimitive?.contentOrNull
        }
    } catch (e: Exception) {
        null
    }

    private fun b64url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
