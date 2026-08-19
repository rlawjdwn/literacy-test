package com.agentedu.fullnative.domain

import com.agentedu.fullnative.model.StudentProfile

object LearningRules {
    const val MIN_LEVEL = 1
    const val MAX_LEVEL = 18
    const val MIN_REASON_LENGTH = 5

    data class MovedLevel(
        val level: Int,
        val streakCorrect: Int,
        val streakWrong: Int,
    )

    fun expectedLevel(profile: StudentProfile): Int = when (profile.schoolLevel) {
        "elementary" -> profile.grade
        "middle" -> 6 + profile.grade
        "high" -> 9 + profile.grade
        "university" -> 12 + profile.grade.coerceIn(1, 4)
        "professional" -> 15 + profile.grade.coerceIn(1, 3)
        else -> profile.age - 6
    }.coerceIn(MIN_LEVEL, MAX_LEVEL)

    fun gradeLimit(schoolLevel: String): Int = when (schoolLevel) {
        "elementary" -> 6
        "university" -> 4
        else -> 3
    }

    fun schoolLabel(schoolLevel: String): String = when (schoolLevel) {
        "elementary" -> "초등학교"
        "middle" -> "중학교"
        "high" -> "고등학교"
        "university" -> "대학교"
        "professional" -> "현업"
        else -> "학습"
    }

    fun levelLabel(level: Int): String = when (val safe = level.coerceIn(MIN_LEVEL, MAX_LEVEL)) {
        in 1..6 -> "초등 ${safe}학년"
        in 7..9 -> "중등 ${safe - 6}학년"
        in 10..12 -> "고등 ${safe - 9}학년"
        13 -> "학부 기초"
        14 -> "학부 중급"
        15 -> "학부 심화"
        16 -> "현업 입문"
        17 -> "현업 실무"
        else -> "현업 심화"
    }

    fun difficultyGuidance(level: Int): String = when (level.coerceIn(MIN_LEVEL, MAX_LEVEL)) {
        in 1..6 -> "짧은 지문, 생활 속 예시, 분명한 단서 중심"
        in 7..9 -> "개념 비교, 원인과 결과, 간단한 자료 해석"
        in 10..12 -> "추론, 주장과 근거 평가, 낯선 개념의 맥락 이해"
        13 -> "기본 이론 적용, 전공 입문 용어, 짧은 사례 분석"
        14 -> "개념 관계 비교, 간단한 연구나 보고서 문장 해석"
        15 -> "논증 구조 평가, 데이터나 정책 결과의 한계 해석"
        16 -> "실무 상황 판단, 요구사항과 제약 조건 읽기"
        17 -> "트레이드오프, 지표, 리스크와 이해관계자 관점 비교"
        else -> "복합 문제 진단, 전략적 의사결정, 근거 신뢰도 평가"
    }

    fun comparisonMessage(current: Int, expected: Int): String {
        val gap = current - expected
        return when {
            gap == 0 -> "현재 학습 단계와 비슷한 난이도입니다."
            gap > 0 -> "기준보다 ${gap}단계 높은 난이도입니다."
            else -> "기준보다 ${-gap}단계 쉬운 난이도입니다."
        }
    }

    fun moveLevel(current: Int, correctStreak: Int, wrongStreak: Int, isCorrect: Boolean): MovedLevel {
        var level = current
        var correct = correctStreak
        var wrong = wrongStreak
        if (isCorrect) {
            correct += 1
            wrong = 0
            if (correct >= 2) {
                level = (level + 1).coerceAtMost(MAX_LEVEL)
                correct = 0
            }
        } else {
            wrong += 1
            correct = 0
            if (wrong >= 2) {
                level = (level - 1).coerceAtLeast(MIN_LEVEL)
                wrong = 0
            }
        }
        return MovedLevel(level, correct, wrong)
    }
}
