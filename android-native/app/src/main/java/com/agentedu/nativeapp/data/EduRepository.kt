package com.agentedu.nativeapp.data

import com.agentedu.nativeapp.BuildConfig
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 요청/응답을 도메인 예외로 감싸서 화면에 그대로 보여줄 메시지를 담습니다. */
class ApiException(message: String) : Exception(message)

/**
 * FastAPI 백엔드와 통신하는 단일 진입점.
 * 저장된 토큰을 자동으로 Authorization 헤더에 실어 보냅니다.
 */
class EduRepository(private val tokenStore: TokenStore) {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        namingStrategy = JsonNamingStrategy.SnakeCase
    }

    private val authInterceptor = Interceptor { chain ->
        val token = tokenStore.token
        val request = chain.request()
        val newRequest = if (token.isNullOrBlank()) {
            request
        } else {
            request.newBuilder().header("Authorization", "Bearer $token").build()
        }
        chain.proceed(newRequest)
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                })
            }
        }
        .connectTimeout(30, TimeUnit.SECONDS)
        // LLM 문제 생성이 오래 걸릴 수 있어 읽기 타임아웃을 넉넉히 둡니다.
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val api: EduApi = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL.trimEnd('/') + "/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(EduApi::class.java)

    suspend fun login(body: LoginRequest): AuthResponse = safe { api.login(body) }
    suspend fun register(body: RegisterRequest): AuthResponse = safe { api.register(body) }
    suspend fun me(): MeResponse = safe { api.me() }
    suspend fun progress(): ProgressResponse = safe { api.progress() }
    suspend fun subjects(): SubjectsResponse = safe { api.subjects() }
    suspend fun createQuestion(body: QuestionRequest): QuestionResponse = safe { api.createQuestion(body) }
    suspend fun pendingQuestion(subject: String?, mode: String?): PendingResponse =
        safe { api.pendingQuestion(subject, mode) }
    suspend fun submitAnswer(body: AnswerRequest): AnswerResponse = safe { api.submitAnswer(body) }
    suspend fun reviewQuestion(): ReviewResponse = safe { api.reviewQuestion() }
    suspend fun getTheory(subject: String): TheoryResponse = safe { api.getTheory(subject) }
    suspend fun createTheory(subject: String): TheoryResponse = safe { api.createTheory(subject) }

    private suspend fun <T> safe(block: suspend () -> T): T {
        try {
            return block()
        } catch (e: HttpException) {
            throw ApiException(parseError(e))
        } catch (e: IOException) {
            throw ApiException("서버에 연결하지 못했습니다. 백엔드가 실행 중인지 확인해주세요.")
        }
    }

    private fun parseError(e: HttpException): String {
        val body = e.response()?.errorBody()?.string()
        if (!body.isNullOrBlank()) {
            runCatching { json.decodeFromString<ErrorBody>(body).detail }
                .getOrNull()
                ?.let { return it }
        }
        return "요청을 처리하지 못했습니다."
    }
}
