package com.agentedu.fullnative.data

import android.content.Context
import com.agentedu.fullnative.model.StudentProfile

class ProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("student_profile", Context.MODE_PRIVATE)

    fun load(): StudentProfile? {
        if (!prefs.getBoolean(KEY_COMPLETE, false)) return null
        return StudentProfile(
            nickname = prefs.getString(KEY_NICKNAME, "").orEmpty(),
            age = prefs.getInt(KEY_AGE, 13),
            schoolLevel = prefs.getString(KEY_SCHOOL, "middle") ?: "middle",
            grade = prefs.getInt(KEY_GRADE, 1),
        )
    }

    fun save(profile: StudentProfile) {
        prefs.edit()
            .putBoolean(KEY_COMPLETE, true)
            .putString(KEY_NICKNAME, profile.nickname.trim().take(30))
            .putInt(KEY_AGE, profile.age)
            .putString(KEY_SCHOOL, profile.schoolLevel)
            .putInt(KEY_GRADE, profile.grade)
            .apply()
    }

    private companion object {
        const val KEY_COMPLETE = "complete"
        const val KEY_NICKNAME = "nickname"
        const val KEY_AGE = "age"
        const val KEY_SCHOOL = "school_level"
        const val KEY_GRADE = "grade"
    }
}
