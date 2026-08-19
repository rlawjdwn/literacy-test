package com.agentedu.fullnative.codex

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * chatgpt.com/backend-api/codex 의 Responses API 를 스트리밍 호출합니다.
 * (openai_codex_auth.py 의 chat() 대응) 만료 임박 시 토큰을 자동 리프레시합니다.
 *
 * 주의: 이 엔드포인트는 비공식이라 필요한 헤더가 달라질 수 있습니다.
 * 호출이 4xx 로 실패하면 아래 header(...) 부분을 조정해야 할 수 있습니다.
 */
class CodexClient(private val store: TokenStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = HttpClients.default
    private val refreshMutex = Mutex()

    suspend fun chat(systemPrompt: String, message: String): String = withContext(Dispatchers.IO) {
        val token = ensureToken()

        val body = buildJsonObject {
            put("model", MODEL)
            put("instructions", systemPrompt)
            putJsonArray("input") {
                addJsonObject {
                    put("role", "user")
                    put("content", message)
                }
            }
            put("stream", true)
            put("store", false)
        }.toString()

        val builder = Request.Builder()
            .url(RESPONSES_URL)
            .post(body.toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer $token")
            .header("Accept", "text/event-stream")
            .header("originator", "codex_cli_rs")
            .header("User-Agent", "edu-fullnative/0.1")
        store.accountId?.let { builder.header("chatgpt-account-id", it) }

        http.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = resp.body?.string().orEmpty()
                val message = when (resp.code) {
                    401 -> "로그인이 만료되었습니다. ChatGPT에 다시 연결해 주세요."
                    429 -> "요청이 많습니다. 잠시 후 다시 시도해 주세요."
                    in 500..599 -> "AI 서비스가 잠시 불안정합니다. 잠시 후 다시 시도해 주세요."
                    else -> "요청 실패 (${resp.code}): ${err.take(300)}"
                }
                throw CodexException(message)
            }
            val source = resp.body?.source() ?: throw CodexException("빈 응답입니다.")
            val sb = StringBuilder()
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.substring(5).trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val event = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: continue
                val type = event["type"]?.jsonPrimitive?.contentOrNull
                if (type == "response.output_text.delta") {
                    sb.append(event["delta"]?.jsonPrimitive?.contentOrNull ?: "")
                }
            }
            sb.toString().ifBlank { throw CodexException("AI 응답이 비어 있습니다. 다시 시도해 주세요.") }
        }
    }

    private suspend fun ensureToken(): String = refreshMutex.withLock {
        val access = store.accessToken ?: throw CodexException("로그인이 필요합니다.")
        val now = System.currentTimeMillis() / 1000
        if (now < store.expiresAt - 300) return@withLock access
        val refresh = store.refreshToken ?: throw CodexException("로그인이 만료되었습니다. 다시 연결해 주세요.")
        val tokens = CodexAuth.refresh(refresh)
        store.save(tokens)
        tokens.accessToken
    }

    companion object {
        const val RESPONSES_URL = "https://chatgpt.com/backend-api/codex/responses"
        const val MODEL = "gpt-5.5"
    }
}
