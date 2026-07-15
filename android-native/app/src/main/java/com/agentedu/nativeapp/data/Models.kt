package com.agentedu.nativeapp.data

import kotlinx.serialization.Serializable

// 백엔드 JSON 은 snake_case 이고 여기 프로퍼티는 camelCase 입니다.
// 매핑은 EduRepository 의 Json { namingStrategy = SnakeCase } 가 자동 처리합니다.

@Serializable
data class User(
    val id: Int,
    val username: String,
    val name: String,
    val age: Int,
    val schoolLevel: String,
    val schoolLabel: String,
    val grade: Int,
    val status: String,
    val isApproved: Boolean = false,
    val expectedLevel: Int,
    val expectedLabel: String,
)

@Serializable
data class Question(
    val id: Int,
    val subject: String,
    val mode: String,
    val difficulty: Int,
    val difficultyLabel: String,
    val title: String,
    val passage: String,
    val question: String,
    val options: List<String>,
    val source: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class SubjectProgress(
    val subject: String,
    val currentLevel: Int,
    val currentLabel: String,
    val expectedLevel: Int,
    val expectedLabel: String,
    val gap: Int,
    val comparisonMessage: String,
    val totalCorrect: Int,
    val totalAnswered: Int,
    val accuracy: Int? = null,
    val streakCorrect: Int = 0,
    val streakWrong: Int = 0,
    val updatedAt: String? = null,
)

@Serializable
data class Daily(
    val date: String = "",
    val answered: Int = 0,
    val correct: Int = 0,
    val requiredCorrect: Int = 20,
    val remainingForReview: Int = 20,
    val reviewUnlocked: Boolean = false,
)

@Serializable
data class RecentAnswer(
    val id: Int,
    val createdAt: String? = null,
    val subject: String,
    val mode: String,
    val title: String,
    val question: String,
    val options: List<String> = emptyList(),
    val selectedIndex: Int = 0,
    val correctIndex: Int = 0,
    val isCorrect: Boolean = false,
    val reason: String? = null,
    val socraticFeedback: String? = null,
    val socraticQuestion: String? = null,
    val reasoningQuality: String? = null,
    val difficulty: Int = 1,
    val difficultyLabel: String = "",
)

@Serializable
data class SubjectItem(
    val subject: String,
    val isSaved: Boolean = false,
    val isPreset: Boolean = false,
    val pendingCount: Int = 0,
    val pendingModes: List<String> = emptyList(),
)

// ---- 응답 ----

@Serializable
data class AuthResponse(val token: String, val user: User)

@Serializable
data class MeResponse(val user: User)

@Serializable
data class QuestionResponse(
    val question: Question,
    val progress: SubjectProgress? = null,
    val reused: Boolean = false,
)

@Serializable
data class PendingResponse(
    val exists: Boolean = false,
    val question: Question? = null,
    val progress: SubjectProgress? = null,
)

@Serializable
data class ReviewResponse(
    val question: Question,
    val daily: Daily? = null,
    val reused: Boolean = false,
)

@Serializable
data class ProgressResponse(
    val profile: User? = null,
    val daily: Daily? = null,
    val subjects: List<SubjectProgress> = emptyList(),
    val recentAnswers: List<RecentAnswer> = emptyList(),
)

@Serializable
data class SubjectsResponse(
    val subjects: List<String> = emptyList(),
    val presets: List<String> = emptyList(),
    val items: List<SubjectItem> = emptyList(),
)

@Serializable
data class TheoryDaily(
    val date: String = "",
    val subject: String = "",
    val answered: Int = 0,
    val correct: Int = 0,
)

@Serializable
data class TheoryResponse(
    val date: String = "",
    val subject: String = "",
    val exists: Boolean = false,
    val content: String = "",
    val source: String? = null,
    val daily: TheoryDaily = TheoryDaily(),
)

@Serializable
data class AnswerResponse(
    val isCorrect: Boolean = false,
    val correctIndex: Int = 0,
    val explanation: String = "",
    val studentReason: String = "",
    val socraticFeedback: String = "",
    val socraticQuestion: String = "",
    val reasoningQuality: String = "",
    val difficultyBefore: Int = 0,
    val difficultyAfter: Int = 0,
    val difficultyChanged: Boolean = false,
    val progress: SubjectProgress? = null,
)

@Serializable
data class ErrorBody(val detail: String? = null)

// ---- 요청 ----

@Serializable
data class LoginRequest(val username: String, val password: String)

@Serializable
data class RegisterRequest(
    val username: String,
    val password: String,
    val name: String,
    val age: Int,
    val schoolLevel: String,
    val grade: Int,
)

@Serializable
data class QuestionRequest(val subject: String, val mode: String = "literacy")

@Serializable
data class AnswerRequest(
    val questionId: Int,
    val selectedIndex: Int,
    val reason: String,
)
