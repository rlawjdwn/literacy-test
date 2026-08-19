package com.agentedu.fullnative.data

import android.content.Context

data class LearningDraft(val questionId: Long, val selectedIndex: Int?, val reason: String)

class DraftStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("learning_draft", Context.MODE_PRIVATE)

    fun load(questionId: Long): LearningDraft? {
        if (prefs.getLong(KEY_QUESTION, -1L) != questionId) return null
        val selected = prefs.getInt(KEY_SELECTED, -1).takeIf { it >= 0 }
        return LearningDraft(questionId, selected, prefs.getString(KEY_REASON, "").orEmpty())
    }

    fun save(questionId: Long, selectedIndex: Int?, reason: String) {
        prefs.edit()
            .putLong(KEY_QUESTION, questionId)
            .putInt(KEY_SELECTED, selectedIndex ?: -1)
            .putString(KEY_REASON, reason.take(800))
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val KEY_QUESTION = "question_id"
        const val KEY_SELECTED = "selected_index"
        const val KEY_REASON = "reason"
    }
}
