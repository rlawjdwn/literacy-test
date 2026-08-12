package com.agentedu.fullnative.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.agentedu.fullnative.codex.CodexAuth
import com.agentedu.fullnative.codex.CodexClient
import com.agentedu.fullnative.codex.LoopbackServer
import com.agentedu.fullnative.codex.TokenStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class TestUiState(
    val loggedIn: Boolean = false,
    val accountId: String? = null,
    val busy: Boolean = false,
    val status: String = "",
    val authUrl: String? = null, // UI 가 이 URL 로 브라우저(커스텀 탭)를 엶
    val debugAuthUrl: String = "",
    val prompt: String = "초등학교 5학년이 이해할 만한 '경제' 주제의 4지선다 문해력 문제 1개를 JSON 으로 만들어줘.",
    val result: String = "",
    val error: String = "",
)

/**
 * 1단계 검증용: ChatGPT(Codex) 로그인 → 테스트 요청 한 번.
 * 이게 기기에서 통과하면 2단계(전체 앱)로 넘어갑니다.
 */
class LoginTestViewModel(app: Application) : AndroidViewModel(app) {
    private val store = TokenStore(app)
    private val client = CodexClient(store)

    private val _state = MutableStateFlow(
        TestUiState(loggedIn = store.isLoggedIn, accountId = store.accountId)
    )
    val state: StateFlow<TestUiState> = _state.asStateFlow()

    private var verifier: String? = null
    private var expectedState: String? = null

    fun beginLogin() {
        val pkce = CodexAuth.generatePkce()
        val st = UUID.randomUUID().toString().replace("-", "")
        val url = CodexAuth.buildAuthorizeUrl(pkce.challenge, st)
        verifier = pkce.verifier
        expectedState = st
        _state.update {
            it.copy(
                busy = true,
                error = "",
                result = "",
                status = "로그인 콜백 서버를 준비하는 중…",
                authUrl = null,
                debugAuthUrl = url,
            )
        }
        viewModelScope.launch {
            try {
                val redirect = LoopbackServer.awaitRedirect {
                    _state.update {
                        it.copy(
                            status = "브라우저에서 ChatGPT 로그인을 완료하세요…",
                            authUrl = url,
                        )
                    }
                }
                val code = redirect.code
                if (code == null) {
                    _state.update { it.copy(busy = false, status = "", error = "로그인 코드를 받지 못했습니다(시간 초과).") }
                    return@launch
                }
                if (expectedState != null && redirect.state != null && redirect.state != expectedState) {
                    _state.update { it.copy(busy = false, status = "", error = "state 불일치 — 보안상 중단했습니다.") }
                    return@launch
                }
                val tokens = CodexAuth.exchangeCode(code, verifier!!)
                store.save(tokens)
                _state.update {
                    it.copy(busy = false, loggedIn = true, accountId = tokens.accountId, status = "로그인 완료", error = "", debugAuthUrl = "")
                }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, status = "", error = e.message ?: "로그인 실패") }
            }
        }
    }

    fun consumeAuthUrl() = _state.update { it.copy(authUrl = null) }

    fun retryOpenLogin() = _state.update {
        if (it.debugAuthUrl.isBlank()) it else it.copy(authUrl = it.debugAuthUrl, error = "")
    }

    fun reportBrowserOpenError(message: String) = _state.update {
        it.copy(error = "브라우저를 열 수 없습니다: $message")
    }

    fun setPrompt(value: String) = _state.update { it.copy(prompt = value) }

    fun runTest() {
        _state.update { it.copy(busy = true, error = "", result = "", status = "요청 보내는 중…") }
        viewModelScope.launch {
            try {
                val text = client.chat(
                    systemPrompt = "너는 친절한 한국어 교육 도우미야. 요청한 형식을 정확히 지켜.",
                    message = _state.value.prompt,
                )
                _state.update { it.copy(busy = false, status = "완료", result = text) }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, status = "", error = e.message ?: "요청 실패") }
            }
        }
    }

    fun logout() {
        store.clear()
        _state.update { TestUiState() }
    }
}
