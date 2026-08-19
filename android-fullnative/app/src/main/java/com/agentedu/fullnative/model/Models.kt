package com.agentedu.fullnative.model

data class StudentProfile(
    val nickname: String,
    val age: Int,
    val schoolLevel: String,
    val grade: Int,
) {
    val displayName: String get() = nickname.ifBlank { "학습자" }
}

data class Question(
    val id: Long,
    val subject: String,
    val mode: String,
    val difficulty: Int,
    val difficultyLabel: String,
    val title: String,
    val passage: String,
    val question: String,
    val options: List<String>,
    val source: String,
    val createdAt: Long,
)

data class AnswerResult(
    val isCorrect: Boolean,
    val correctIndex: Int,
    val explanation: String,
    val studentReason: String,
    val socraticFeedback: String,
    val socraticQuestion: String,
    val reasoningQuality: String,
    val difficultyBefore: Int,
    val difficultyAfter: Int,
    val hint: String = "",
    val wrongAttempt: Int = 0,
    val showAnswer: Boolean = true,
)

data class SubjectProgress(
    val subject: String,
    val currentLevel: Int,
    val currentLabel: String,
    val expectedLevel: Int,
    val expectedLabel: String,
    val comparisonMessage: String,
    val totalCorrect: Int,
    val totalAnswered: Int,
    val accuracy: Int?,
    val streakCorrect: Int,
    val streakWrong: Int,
)

data class RecentAnswer(
    val id: Long,
    val createdAt: Long,
    val subject: String,
    val title: String,
    val question: String,
    val isCorrect: Boolean,
    val reason: String,
    val difficultyLabel: String,
)

data class DailyProgress(
    val answered: Int,
    val correct: Int,
    val requiredCorrect: Int = 20,
) {
    val remainingForReview: Int get() = (requiredCorrect - correct).coerceAtLeast(0)
    val reviewUnlocked: Boolean get() = correct >= requiredCorrect
}

data class Dashboard(
    val subjects: List<SubjectProgress> = emptyList(),
    val recentAnswers: List<RecentAnswer> = emptyList(),
    val daily: DailyProgress = DailyProgress(0, 0),
)

data class TheoryNote(
    val date: String,
    val subject: String,
    val content: String,
    val source: String,
)
