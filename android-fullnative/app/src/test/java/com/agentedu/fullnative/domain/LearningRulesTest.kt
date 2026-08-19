package com.agentedu.fullnative.domain

import com.agentedu.fullnative.model.StudentProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class LearningRulesTest {
    @Test
    fun expectedLevel_matchesLearningStage() {
        assertEquals(5, LearningRules.expectedLevel(StudentProfile("", 11, "elementary", 5)))
        assertEquals(8, LearningRules.expectedLevel(StudentProfile("", 14, "middle", 2)))
        assertEquals(12, LearningRules.expectedLevel(StudentProfile("", 18, "high", 3)))
        assertEquals(16, LearningRules.expectedLevel(StudentProfile("", 23, "university", 4)))
        assertEquals(18, LearningRules.expectedLevel(StudentProfile("", 35, "professional", 3)))
    }

    @Test
    fun twoCorrectAnswers_raiseLevelAndResetStreak() {
        val first = LearningRules.moveLevel(8, 0, 0, true)
        val second = LearningRules.moveLevel(first.level, first.streakCorrect, first.streakWrong, true)
        assertEquals(9, second.level)
        assertEquals(0, second.streakCorrect)
        assertEquals(0, second.streakWrong)
    }

    @Test
    fun twoWrongAnswers_lowerLevelAndNeverGoBelowMinimum() {
        val first = LearningRules.moveLevel(1, 0, 0, false)
        val second = LearningRules.moveLevel(first.level, first.streakCorrect, first.streakWrong, false)
        assertEquals(1, second.level)
        assertEquals(0, second.streakWrong)
    }
}
