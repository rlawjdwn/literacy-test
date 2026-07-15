package com.agentedu.nativeapp.data

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

// Authorization 헤더는 AuthInterceptor 가 자동으로 붙이므로 각 메서드에 토큰을 넘기지 않습니다.
interface EduApi {
    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @GET("api/me")
    suspend fun me(): MeResponse

    @POST("api/questions")
    suspend fun createQuestion(@Body body: QuestionRequest): QuestionResponse

    @GET("api/questions/pending")
    suspend fun pendingQuestion(
        @Query("subject") subject: String?,
        @Query("mode") mode: String?,
    ): PendingResponse

    @POST("api/answers")
    suspend fun submitAnswer(@Body body: AnswerRequest): AnswerResponse

    @POST("api/review-question")
    suspend fun reviewQuestion(): ReviewResponse

    @GET("api/progress")
    suspend fun progress(): ProgressResponse

    @GET("api/subjects")
    suspend fun subjects(): SubjectsResponse

    @GET("api/theory/today")
    suspend fun getTheory(@Query("subject") subject: String): TheoryResponse

    @POST("api/theory/today")
    suspend fun createTheory(@Query("subject") subject: String): TheoryResponse
}
