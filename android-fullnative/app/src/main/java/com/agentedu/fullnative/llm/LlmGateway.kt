package com.agentedu.fullnative.llm

import com.agentedu.fullnative.codex.CodexClient

interface LlmGateway {
    suspend fun complete(systemPrompt: String, userPrompt: String): String
}

class CodexLlmGateway(private val client: CodexClient) : LlmGateway {
    override suspend fun complete(systemPrompt: String, userPrompt: String): String =
        client.chat(systemPrompt, userPrompt)
}
