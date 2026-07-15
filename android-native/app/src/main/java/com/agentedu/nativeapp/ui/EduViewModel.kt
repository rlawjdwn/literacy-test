package com.agentedu.nativeapp.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.agentedu.nativeapp.data.AnswerRequest
import com.agentedu.nativeapp.data.AnswerResponse
import com.agentedu.nativeapp.data.EduRepository
import com.agentedu.nativeapp.data.LoginRequest
import com.agentedu.nativeapp.data.ProgressResponse
import com.agentedu.nativeapp.data.Question
import com.agentedu.nativeapp.data.QuestionRequest
import com.agentedu.nativeapp.data.RegisterRequest
import com.agentedu.nativeapp.data.SubjectItem
import com.agentedu.nativeapp.data.TokenStore
import com.agentedu.nativeapp.data.User
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val MIN_REASON_LENGTH = 5

data class AuthForm(
    val username: String = "",
    val password: String = "",
    val name: String = "",
    val age: String = "13",
    val schoolLevel: String = "middle",
    val grade: String = "1",
)

data class UiState(
    val bootstrapping: Boolean = true,
    val token: String? = null,
    val user: User? = null,
    val authMode: String = "login", // "login" | "register"
    val authForm: AuthForm = AuthForm(),
    val subject: String = "경제",
    val mode: String = "literacy", // "literacy" | "term"
    val question: Question? = null,
    val selectedIndex: Int? = null,
    val studentReason: String = "",
    val answerResult: AnswerResponse? = null,
    val progress: ProgressResponse? = null,
    val subjectItems: List<SubjectItem> = emptyList(),
    val loading: Boolean = false,
    val questionLoading: Boolean = false,
    val error: String = "",
    // 이론집
    val theoryLoading: Boolean = false,
    val theoryExists: Boolean = false,
    val theoryContent: String = "",
    val theoryAnswered: Int = 0,
)

fun isApproved(user: User?): Boolean =
    user != null && (user.isApproved || user.status == "active")

class EduViewModel(app: Application) : AndroidViewModel(app) {

    private val tokenStore = TokenStore(app)
    private val repo = EduRepository(tokenStore)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        bootstrap()
    }

    // 앱을 다시 열었을 때 저장된 토큰으로 세션을 복구합니다.
    private fun bootstrap() {
        val token = tokenStore.token
        if (token.isNullOrBlank()) {
            _state.update { it.copy(bootstrapping = false) }
            return
        }
        viewModelScope.launch {
            try {
                val me = repo.me()
                _state.update { it.copy(token = token, user = me.user, bootstrapping = false) }
                if (isApproved(me.user)) {
                    refreshProgressAndSubjects()
                    loadPendingQuestion(null, null)
                }
            } catch (e: Exception) {
                tokenStore.clear()
                _state.update { UiState(bootstrapping = false) }
            }
        }
    }

    // ---- 폼/화면 상태 변경 ----

    fun setAuthMode(mode: String) = _state.update { it.copy(authMode = mode, error = "") }

    fun updateAuthForm(transform: (AuthForm) -> AuthForm) =
        _state.update { it.copy(authForm = transform(it.authForm)) }

    fun onSubjectInput(value: String) = _state.update { it.copy(subject = value) }

    fun setSelectedIndex(index: Int) {
        if (_state.value.answerResult != null) return
        _state.update { it.copy(selectedIndex = index) }
    }

    fun setStudentReason(value: String) =
        _state.update { it.copy(studentReason = value.take(800)) }

    fun clearError() = _state.update { it.copy(error = "") }

    // ---- 인증 ----

    fun submitAuth() {
        val s = _state.value
        val form = s.authForm
        _state.update { it.copy(loading = true, error = "") }
        viewModelScope.launch {
            try {
                val auth = if (s.authMode == "login") {
                    repo.login(LoginRequest(form.username.trim(), form.password))
                } else {
                    repo.register(
                        RegisterRequest(
                            username = form.username.trim(),
                            password = form.password,
                            name = form.name.trim(),
                            age = form.age.toIntOrNull() ?: 13,
                            schoolLevel = form.schoolLevel,
                            grade = form.grade.toIntOrNull() ?: 1,
                        )
                    )
                }
                tokenStore.token = auth.token
                _state.update { it.copy(token = auth.token, user = auth.user, loading = false) }
                if (isApproved(auth.user)) {
                    refreshProgressAndSubjects()
                    loadPendingQuestion(null, null)
                }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "오류가 발생했습니다.", loading = false) }
            }
        }
    }

    fun logout() {
        tokenStore.clear()
        _state.update { UiState(bootstrapping = false) }
    }

    // ---- 분야/모드 ----

    fun chooseSubject(next: String) {
        _state.update { it.copy(subject = next, error = "") }
        viewModelScope.launch {
            try {
                val pending = loadPendingQuestion(next, _state.value.mode)
                if (pending == null) clearQuestion()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "오류가 발생했습니다.") }
            }
        }
    }

    fun chooseMode(next: String) {
        _state.update { it.copy(mode = next, error = "") }
        viewModelScope.launch {
            try {
                val pending = loadPendingQuestion(_state.value.subject, next)
                if (pending == null) clearQuestion()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "오류가 발생했습니다.") }
            }
        }
    }

    // ---- 문제 ----

    fun makeQuestion(nextSubject: String) {
        _state.update {
            it.copy(
                error = "",
                loading = true,
                questionLoading = true,
                selectedIndex = null,
                studentReason = "",
                answerResult = null,
            )
        }
        viewModelScope.launch {
            try {
                val data = repo.createQuestion(QuestionRequest(nextSubject, _state.value.mode))
                _state.update { it.copy(question = data.question, subject = data.question.subject) }
                refreshProgressAndSubjects()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "문제를 만들지 못했습니다.", question = null) }
            } finally {
                _state.update { it.copy(loading = false, questionLoading = false) }
            }
        }
    }

    fun makeReviewQuestion() {
        _state.update {
            it.copy(
                error = "",
                loading = true,
                questionLoading = true,
                selectedIndex = null,
                studentReason = "",
                answerResult = null,
            )
        }
        viewModelScope.launch {
            try {
                val data = repo.reviewQuestion()
                _state.update { it.copy(subject = "종합 복습", question = data.question) }
                refreshProgressAndSubjects()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "종합 테스트를 시작하지 못했습니다.", question = null) }
            } finally {
                _state.update { it.copy(loading = false, questionLoading = false) }
            }
        }
    }

    fun onNextQuestion() {
        val q = _state.value.question
        if (q?.mode == "review") makeReviewQuestion() else makeQuestion(q?.subject ?: _state.value.subject)
    }

    fun submitAnswer() {
        val s = _state.value
        val q = s.question ?: return
        val index = s.selectedIndex ?: return
        val reason = s.studentReason.trim()
        if (reason.length < MIN_REASON_LENGTH) {
            _state.update { it.copy(error = "선택한 이유를 ${MIN_REASON_LENGTH}자 이상 적어주세요.") }
            return
        }
        _state.update { it.copy(error = "", loading = true) }
        viewModelScope.launch {
            try {
                val data = repo.submitAnswer(AnswerRequest(q.id, index, reason))
                _state.update { it.copy(answerResult = data) }
                refreshProgressAndSubjects()
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "제출하지 못했습니다.") }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    // ---- 이론집 ----

    // 이론집 탭 진입/분야 변경 시 오늘 이론집 상태를 불러옵니다.
    fun loadTheory(subject: String) {
        val clean = subject.trim()
        if (clean.isEmpty()) return
        _state.update { it.copy(theoryLoading = true, error = "") }
        viewModelScope.launch {
            try {
                val data = repo.getTheory(clean)
                _state.update {
                    it.copy(
                        theoryLoading = false,
                        theoryExists = data.exists,
                        theoryContent = data.content,
                        theoryAnswered = data.daily.answered,
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(theoryLoading = false, error = e.message ?: "이론집을 불러오지 못했습니다.") }
            }
        }
    }

    fun createTheory() {
        val clean = _state.value.subject.trim()
        if (clean.isEmpty()) return
        _state.update { it.copy(theoryLoading = true, error = "") }
        viewModelScope.launch {
            try {
                val data = repo.createTheory(clean)
                _state.update {
                    it.copy(
                        theoryLoading = false,
                        theoryExists = data.exists,
                        theoryContent = data.content,
                        theoryAnswered = data.daily.answered,
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(theoryLoading = false, error = e.message ?: "이론집을 만들지 못했습니다.") }
            }
        }
    }

    // ---- 내부 헬퍼 ----

    private suspend fun refreshProgressAndSubjects() {
        coroutineScope {
            val progressJob = async { repo.progress() }
            val subjectsJob = async { repo.subjects() }
            val progress = progressJob.await()
            val subjects = subjectsJob.await()
            _state.update { it.copy(progress = progress, subjectItems = subjects.items) }
        }
    }

    // 아직 풀지 않은 문제가 있으면 이어서 보여줍니다. 없으면 null.
    private suspend fun loadPendingQuestion(subject: String?, mode: String?): Question? {
        val data = repo.pendingQuestion(subject, mode)
        val q = data.question
        if (!data.exists || q == null) return null
        _state.update {
            it.copy(
                question = q,
                subject = q.subject,
                mode = if (q.mode != "review") q.mode else it.mode,
                selectedIndex = null,
                studentReason = "",
                answerResult = null,
            )
        }
        return q
    }

    private fun clearQuestion() {
        _state.update {
            it.copy(question = null, selectedIndex = null, studentReason = "", answerResult = null)
        }
    }
}
