package com.agentedu.fullnative.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.agentedu.fullnative.AppContainer
import com.agentedu.fullnative.codex.CodexAuth
import com.agentedu.fullnative.codex.LoopbackServer
import com.agentedu.fullnative.domain.LearningRules
import com.agentedu.fullnative.model.AnswerResult
import com.agentedu.fullnative.model.Dashboard
import com.agentedu.fullnative.model.Question
import com.agentedu.fullnative.model.StudentProfile
import com.agentedu.fullnative.model.TheoryNote
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class UiState(
    val bootstrapping: Boolean = true,
    val profile: StudentProfile? = null,
    val editingProfile: Boolean = false,
    val connected: Boolean = false,
    val busy: Boolean = false,
    val questionLoading: Boolean = false,
    val theoryLoading: Boolean = false,
    val status: String = "",
    val error: String = "",
    val authUrl: String? = null,
    val retryAuthUrl: String = "",
    val subject: String = "경제",
    val mode: String = "literacy",
    val question: Question? = null,
    val selectedIndex: Int? = null,
    val studentReason: String = "",
    val answerResult: AnswerResult? = null,
    val retryHint: String? = null,
    val levelUpMilestone: Int? = null,
    val dashboard: Dashboard = Dashboard(),
    val theory: TheoryNote? = null,
    val theoryAnswered: Int = 0,
)

class EduViewModel(private val container: AppContainer) : ViewModel() {
    private val repository = container.repository
    private val profileStore = container.profileStore
    private val draftStore = container.draftStore
    private val tokenStore = container.tokenStore
    private val _state = MutableStateFlow(
        UiState(
            profile = profileStore.load(),
            connected = tokenStore.isLoggedIn,
            bootstrapping = false,
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var verifier: String? = null
    private var expectedState: String? = null
    private val wrongAttemptsByQuestion = mutableMapOf<Long, Int>()
    private val milestoneShown = mutableSetOf<Int>()

    init {
        refresh()
    }

    fun saveProfile(nickname: String, age: Int, schoolLevel: String, grade: Int) {
        val limit = LearningRules.gradeLimit(schoolLevel)
        val profile = StudentProfile(
            nickname = nickname.trim().take(30),
            age = age.coerceIn(7, 99),
            schoolLevel = schoolLevel,
            grade = grade.coerceIn(1, limit),
        )
        profileStore.save(profile)
        _state.update { it.copy(profile = profile, editingProfile = false, error = "") }
        refresh()
    }

    fun editProfile() = _state.update { it.copy(editingProfile = true) }
    fun cancelProfileEdit() = _state.update { it.copy(editingProfile = false) }
    fun clearError() = _state.update { it.copy(error = "") }
    fun consumeAuthUrl() = _state.update { it.copy(authUrl = null) }
    fun retryLoginPage() = _state.update { it.copy(authUrl = it.retryAuthUrl, error = "") }
    fun reportBrowserError(message: String) = _state.update { it.copy(error = "브라우저를 열 수 없습니다: $message", busy = false) }

    fun beginLogin() {
        _state.update { it.copy(busy = true, error = "", status = "인증 페이지를 여는 중…") }
        viewModelScope.launch {
            try {
                val pkce = CodexAuth.generatePkce()
                val stateToken = UUID.randomUUID().toString()
                verifier = pkce.verifier
                expectedState = stateToken

                val authUrl = CodexAuth.buildAuthorizeUrl(pkce.challenge, stateToken)
                _state.update { it.copy(authUrl = authUrl, busy = false, retryAuthUrl = authUrl, status = "") }

                val redirect = LoopbackServer.awaitRedirect()
                if (redirect.code == null || redirect.state != expectedState) {
                    throw IllegalStateException("로그인이 취소되었거나 인증이 완료되지 않았습니다.")
                }

                val tokens = CodexAuth.exchangeCode(redirect.code, verifier ?: throw IllegalStateException("인증 검증 정보가 없습니다."))
                tokenStore.clear()
                tokenStore.save(tokens)

                _state.update { it.copy(connected = true, busy = false, status = "로그인 완료", error = "", retryAuthUrl = "", authUrl = null) }
            } catch (e: Exception) {
                verifier = null
                expectedState = null
                _state.update { it.copy(busy = false, status = "", error = e.message ?: "인증에 실패했습니다.") }
            }
        }
    }

    fun disconnect() {
        tokenStore.clear()
        _state.update { it.copy(connected = false, status = "", retryAuthUrl = "") }
    }

    fun setSubject(value: String) = _state.update { it.copy(subject = value.take(40)) }

    fun chooseSubject(value: String) {
        draftStore.clear()
        _state.update {
            it.copy(subject = value, question = null, selectedIndex = null, studentReason = "", answerResult = null, theory = null)
        }
        loadPending()
        loadTheory()
    }

    fun chooseMode(value: String) {
        draftStore.clear()
        _state.update { it.copy(mode = value, question = null, selectedIndex = null, studentReason = "", answerResult = null) }
        loadPending()
    }

    fun setSelectedIndex(index: Int) {
        if (_state.value.answerResult != null) return
        _state.update { it.copy(selectedIndex = index) }
        saveDraft()
    }

    fun setStudentReason(value: String) {
        if (_state.value.answerResult != null) return
        _state.update { it.copy(studentReason = value.take(800)) }
        saveDraft()
    }

    fun makeQuestion() {
        val profile = _state.value.profile ?: return
        val subject = _state.value.subject
        val mode = _state.value.mode
        Log.d("QUIZ_DEBUG", "makeQuestion start - subject=$subject mode=$mode profile=${profile.nickname}")
        if (subject.isBlank()) {
            Log.e("QUIZ_DEBUG", "makeQuestion invalid subject - subject=$subject")
            _state.update { it.copy(error = "분야를 입력해 주세요.") }
            return
        }
        _state.update { it.copy(questionLoading = true, busy = true, error = "", answerResult = null, selectedIndex = null, studentReason = "") }
        viewModelScope.launch {
            runCatching { repository.createQuestion(profile, subject, mode) }
                .onSuccess { question ->
                    Log.d("QUIZ_DEBUG", "makeQuestion onSuccess - id=${question.id} subject=${question.subject} mode=${question.mode} title=${question.title}")
                    _state.update { it.copy(question = question, subject = question.subject) }
                }
                .onFailure { error ->
                    Log.e("QUIZ_DEBUG", "makeQuestion onFailure - subject=$subject mode=$mode message=${error.message}", error)
                    showError(error, "문제를 만들지 못했습니다.")
                }
            _state.update { it.copy(questionLoading = false, busy = false) }
            refresh()
        }
    }

    fun makeReviewQuestion() {
        val profile = _state.value.profile ?: return
        _state.update { it.copy(questionLoading = true, busy = true, error = "", answerResult = null, selectedIndex = null, studentReason = "") }
        viewModelScope.launch {
            runCatching { repository.createReviewQuestion(profile) }
                .onSuccess { q -> _state.update { it.copy(question = q, subject = q.subject, mode = q.mode) } }
                .onFailure { showError(it, "종합 테스트를 만들지 못했습니다.") }
            _state.update { it.copy(questionLoading = false, busy = false) }
        }
    }

    fun submitAnswer() {
        val profile = _state.value.profile ?: return
        val question = _state.value.question ?: return
        val selected = _state.value.selectedIndex ?: return
        val reason = _state.value.studentReason

        // 이유가 비어있으면 조기 반환
        if (reason.isBlank()) {
            _state.update { it.copy(error = "선택한 이유를 입력해 주세요.") }
            return
        }

        val previousWrongCount = wrongAttemptsByQuestion.getOrDefault(question.id, 0)
        _state.update { it.copy(busy = true, error = "", status = "답과 근거를 살펴보는 중…", retryHint = null) }
        viewModelScope.launch {
            runCatching { repository.submitAnswer(profile, question.id, selected, reason, previousWrongCount) }
                .onSuccess { result ->
                    val currentCorrect = _state.value.dashboard.daily.correct
                    val nextCorrectCount = currentCorrect + if (result.isCorrect) 1 else 0
                    val triggeredMilestone = if (result.isCorrect) {
                        listOf(5, 10, 15).firstOrNull { milestone ->
                            milestone > currentCorrect && milestone <= nextCorrectCount && milestone !in milestoneShown
                        }
                    } else null

                    if (result.isCorrect) {
                        if (triggeredMilestone != null) milestoneShown.add(triggeredMilestone)
                        wrongAttemptsByQuestion.remove(question.id)
                    } else {
                        val nextWrongCount = previousWrongCount + 1
                        wrongAttemptsByQuestion[question.id] = nextWrongCount
                    }

                    val uiResult = when {
                        result.isCorrect -> result
                        previousWrongCount == 0 -> result.copy(
                            hint = result.socraticQuestion.ifBlank { "지문 속 근거를 찾고 다시 선택해 보세요." },
                            wrongAttempt = 1,
                            showAnswer = false,
                        )
                        else -> result.copy(
                            hint = result.socraticQuestion.ifBlank { "지문의 핵심 근거를 다시 확인해 주세요." },
                            wrongAttempt = 2,
                            showAnswer = true,
                        )
                    }

                    if (!result.isCorrect && previousWrongCount == 0) {
                        _state.update {
                            it.copy(
                                answerResult = null,
                                retryHint = uiResult.hint,
                                levelUpMilestone = null,
                                busy = false,
                                status = "",
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                answerResult = if (result.isCorrect || previousWrongCount > 0) uiResult else null,
                                retryHint = null,
                                levelUpMilestone = triggeredMilestone,
                                busy = false,
                                status = "",
                            )
                        }
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            error = error.message ?: "답을 저장하지 못했습니다.",
                            busy = false,
                            status = ""
                        )
                    }
                }
            if (_state.value.answerResult != null || _state.value.levelUpMilestone != null || _state.value.retryHint != null) draftStore.clear()
            refresh()
        }
    }

    fun continueAfterMilestone() {
        _state.update { it.copy(levelUpMilestone = null, retryHint = null) }
        nextQuestion()
    }

    fun nextQuestion() {
        draftStore.clear()
        wrongAttemptsByQuestion.clear()
        _state.update { it.copy(question = null, selectedIndex = null, studentReason = "", answerResult = null, retryHint = null, levelUpMilestone = null) }
        makeQuestion()
    }

    fun loadTheory() {
        val subject = _state.value.subject
        viewModelScope.launch {
            runCatching { repository.loadTheory(subject) }.onSuccess { (note, count) ->
                if (_state.value.subject == subject) _state.update { it.copy(theory = note, theoryAnswered = count) }
            }
        }
    }

    fun createTheory() {
        val profile = _state.value.profile ?: return
        val subject = _state.value.subject
        _state.update { it.copy(theoryLoading = true, error = "") }
        viewModelScope.launch {
            runCatching { repository.createTheory(profile, subject) }
                .onSuccess { note -> _state.update { it.copy(theory = note) } }
                .onFailure { showError(it, "이론집을 만들지 못했습니다.") }
            _state.update { it.copy(theoryLoading = false) }
        }
    }

    fun clearLearningData() {
        _state.update { it.copy(busy = true, error = "") }
        viewModelScope.launch {
            runCatching { repository.clearLearningData() }
                .onSuccess {
                    _state.update {
                        it.copy(
                            question = null,
                            answerResult = null,
                            theory = null,
                            dashboard = Dashboard(),
                            busy = false,
                        )
                    }
                    draftStore.clear()
                }
                .onFailure { showError(it, "학습 기록을 삭제하지 못했습니다.") }
            _state.update { it.copy(busy = false) }
        }
    }

    private fun loadPending() {
        val subject = _state.value.subject
        val mode = _state.value.mode
        viewModelScope.launch {
            val pending = runCatching { repository.pendingQuestion(subject, mode) }.getOrNull()
            if (_state.value.subject == subject && _state.value.mode == mode && _state.value.question == null) {
                val draft = pending?.let { draftStore.load(it.id) }
                _state.update {
                    it.copy(
                        question = pending,
                        selectedIndex = draft?.selectedIndex,
                        studentReason = draft?.reason.orEmpty(),
                    )
                }
            }
        }
    }

    private fun refresh() {
        val profile = _state.value.profile ?: return
        viewModelScope.launch {
            runCatching { repository.dashboard(profile) }
                .onSuccess { dashboard -> _state.update { it.copy(dashboard = dashboard) } }
            loadTheory()
            loadPending()
        }
    }

    private fun showError(error: Throwable, fallback: String) {
        _state.update { it.copy(error = error.message ?: fallback) }
    }

    private fun saveDraft() {
        val value = _state.value
        value.question?.let { draftStore.save(it.id, value.selectedIndex, value.studentReason) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = EduViewModel(container) as T
        }
    }
}
