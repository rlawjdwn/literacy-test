package com.agentedu.fullnative

import android.content.Context
import com.agentedu.fullnative.codex.CodexClient
import com.agentedu.fullnative.codex.TokenStore
import com.agentedu.fullnative.data.LearningRepository
import com.agentedu.fullnative.data.DraftStore
import com.agentedu.fullnative.data.ProfileStore
import com.agentedu.fullnative.data.local.AppDatabase
import com.agentedu.fullnative.llm.CodexLlmGateway

class AppContainer(context: Context) {
    val profileStore = ProfileStore(context)
    val draftStore = DraftStore(context)
    val tokenStore = TokenStore(context)
    private val database = AppDatabase.create(context)
    val repository = LearningRepository(database, CodexLlmGateway(CodexClient(tokenStore)))
}
