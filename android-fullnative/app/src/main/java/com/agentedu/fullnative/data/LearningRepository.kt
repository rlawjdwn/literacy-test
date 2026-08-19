package com.agentedu.fullnative.data

import android.util.Log
import androidx.room.withTransaction
import com.agentedu.fullnative.data.local.AnswerEntity
import com.agentedu.fullnative.data.local.AnswerWithQuestion
import com.agentedu.fullnative.data.local.AppDatabase
import com.agentedu.fullnative.data.local.QuestionEntity
import com.agentedu.fullnative.data.local.SubjectProgressEntity
import com.agentedu.fullnative.data.local.TheoryNoteEntity
import com.agentedu.fullnative.domain.LearningRules
import com.agentedu.fullnative.llm.LlmGateway
import com.agentedu.fullnative.model.AnswerResult
import com.agentedu.fullnative.model.DailyProgress
import com.agentedu.fullnative.model.Dashboard
import com.agentedu.fullnative.model.Question
import com.agentedu.fullnative.model.RecentAnswer
import com.agentedu.fullnative.model.StudentProfile
import com.agentedu.fullnative.model.SubjectProgress
import com.agentedu.fullnative.model.TheoryNote
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class LearningRepository(
    private val db: AppDatabase,
    private val llm: LlmGateway,
) {
    private val dao = db.learningDao()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun pendingQuestion(subject: String, mode: String): Question? =
        dao.pendingQuestion(normalizeSubject(subject), mode)?.toModel()

    suspend fun createQuestion(profile: StudentProfile, subjectInput: String, mode: String): Question {
        val subject = normalizeSubject(subjectInput)
        Log.d("QUIZ_DEBUG", "LearningRepository.createQuestion start - subject=$subject mode=$mode")
        require(subject.isNotBlank()) { "분야를 입력해 주세요." }
        dao.pendingQuestion(subject, mode)?.let {
            Log.d("QUIZ_DEBUG", "LearningRepository.createQuestion reuse pending - id=${it.id} subject=${it.subject} mode=${it.mode}")
            return it.toModel()
        }

        val progress = getOrCreateProgress(profile, subject)
        val recent = dao.recentQuestions(subject, mode, 8)
        Log.d("QUIZ_DEBUG", "LearningRepository.createQuestion progress/recent - subject=$subject mode=$mode level=${progress.currentLevel} recentCount=${recent.size}")

        val generated = try {
            Log.d("QUIZ_DEBUG", "generateValidatedQuestion before - subject=$subject mode=$mode")
            val question = generateValidatedQuestion(
                questionSystemPrompt,
                questionUserPrompt(profile, subject, mode, progress.currentLevel, recent),
            )
            Log.d("QUIZ_DEBUG", "generateValidatedQuestion after - subject=$subject mode=$mode source=${question.source} title=${question.title}")
            question
        } catch (e: Exception) {
            Log.e("QUIZ_DEBUG", "generateValidatedQuestion exception - subject=$subject mode=$mode message=${e.message}", e)
            fallbackQuestion(subject, mode)
        }

        Log.d("QUIZ_DEBUG", "created question payload - subject=$subject mode=$mode title=${generated.title} question=${generated.question.take(120)} source=${generated.source}")

        val id = try {
            Log.d("QUIZ_DEBUG", "dao.insertQuestion before - subject=$subject mode=$mode")
            val insertedId = dao.insertQuestion(
                QuestionEntity(
                    subject = subject,
                    mode = mode,
                    difficulty = progress.currentLevel,
                    title = generated.title,
                    passage = generated.passage,
                    questionText = generated.question,
                    optionsJson = json.encodeToString(generated.options),
                    correctIndex = generated.correctIndex,
                    explanation = generated.explanation,
                    source = generated.source,
                    createdAt = System.currentTimeMillis(),
                )
            )
            Log.d("QUIZ_DEBUG", "dao.insertQuestion after - id=$insertedId subject=$subject mode=$mode")
            insertedId
        } catch (e: Exception) {
            Log.e("QUIZ_DEBUG", "dao.insertQuestion failed - subject=$subject mode=$mode message=${e.message}", e)
            throw e
        }

        val stored = try {
            val questionEntity = dao.question(id)
            Log.d("QUIZ_DEBUG", "dao.question(id) result - id=$id found=${questionEntity != null} subject=${questionEntity?.subject} mode=${questionEntity?.mode} title=${questionEntity?.title}")
            questionEntity
        } catch (e: Exception) {
            Log.e("QUIZ_DEBUG", "dao.question(id) failed - id=$id message=${e.message}", e)
            throw e
        }

        return requireNotNull(stored).toModel().also {
            Log.d("QUIZ_DEBUG", "createQuestion returning - id=${it.id} subject=${it.subject} mode=${it.mode}")
        }
    }

    suspend fun createReviewQuestion(profile: StudentProfile): Question {
        val daily = dailyProgress()
        require(daily.reviewUnlocked) { "오늘 정답 ${daily.remainingForReview}개를 더 맞히면 종합 테스트가 열립니다." }
        dao.pendingQuestion(REVIEW_SUBJECT, "review")?.let { return it.toModel() }
        val correct = dao.correctAnswers(40)
        val difficulty = if (correct.isEmpty()) LearningRules.expectedLevel(profile)
        else correct.map { it.difficulty }.average().toInt().coerceIn(1, 18)
        val generated = runCatching {
            generateValidatedQuestion(reviewSystemPrompt, reviewUserPrompt(profile, difficulty, correct))
        }.getOrElse { fallbackQuestion(REVIEW_SUBJECT, "review") }
        val id = dao.insertQuestion(
            QuestionEntity(
                subject = REVIEW_SUBJECT,
                mode = "review",
                difficulty = difficulty,
                title = generated.title,
                passage = generated.passage,
                questionText = generated.question,
                optionsJson = json.encodeToString(generated.options),
                correctIndex = generated.correctIndex,
                explanation = generated.explanation,
                source = generated.source,
                createdAt = System.currentTimeMillis(),
            )
        )
        return requireNotNull(dao.question(id)).toModel()
    }

    suspend fun submitAnswer(
        profile: StudentProfile,
        questionId: Long,
        selectedIndex: Int,
        reasonInput: String,
        wrongAttemptsBefore: Int = 0,
    ): AnswerResult {
        val reason = reasonInput.trim()
        require(selectedIndex in 0..3) { "선택지를 골라주세요." }
        val question = requireNotNull(dao.question(questionId)) { "문제를 찾을 수 없습니다." }
        val progress = getOrCreateProgress(profile, question.subject)
        val isCorrect = selectedIndex == question.correctIndex
        val moved = LearningRules.moveLevel(
            progress.currentLevel,
            progress.streakCorrect,
            progress.streakWrong,
            isCorrect,
        )
        val localFeedback = fallbackFeedback(question, selectedIndex, reason, isCorrect)
        val now = System.currentTimeMillis()
        val answer = AnswerEntity(
            questionId = questionId,
            selectedIndex = selectedIndex,
            isCorrect = isCorrect,
            difficultyBefore = progress.currentLevel,
            difficultyAfter = moved.level,
            reason = reason.take(800),
            socraticFeedback = localFeedback.feedback,
            socraticQuestion = localFeedback.followUp,
            reasoningQuality = localFeedback.quality,
            createdAt = now,
        )
        var answerId = 0L
        db.withTransaction {
            dao.saveProgress(
                progress.copy(
                    currentLevel = moved.level,
                    streakCorrect = moved.streakCorrect,
                    streakWrong = moved.streakWrong,
                    totalCorrect = progress.totalCorrect + if (isCorrect) 1 else 0,
                    totalAnswered = progress.totalAnswered + 1,
                    updatedAt = now,
                )
            )
            answerId = dao.insertAnswer(answer)
            if (isCorrect || wrongAttemptsBefore >= 1) {
                dao.markAnswered(questionId)
            }
        }
        val feedback = runCatching {
            val raw = llm.complete(
                feedbackSystemPrompt,
                feedbackUserPrompt(profile, question, selectedIndex, reason, isCorrect),
            )
            parseFeedback(raw, isCorrect)
        }.getOrDefault(localFeedback)
        if (feedback != localFeedback) {
            dao.updateAnswerFeedback(answerId, feedback.feedback, feedback.followUp, feedback.quality)
        }
        return AnswerResult(
            isCorrect = isCorrect,
            correctIndex = question.correctIndex,
            explanation = question.explanation,
            studentReason = reason,
            socraticFeedback = feedback.feedback,
            socraticQuestion = feedback.followUp,
            reasoningQuality = feedback.quality,
            difficultyBefore = progress.currentLevel,
            difficultyAfter = moved.level,
        )
    }

    suspend fun dashboard(profile: StudentProfile): Dashboard {
        val expected = LearningRules.expectedLevel(profile)
        val progress = dao.allProgress().map { row ->
            SubjectProgress(
                subject = row.subject,
                currentLevel = row.currentLevel,
                currentLabel = LearningRules.levelLabel(row.currentLevel),
                expectedLevel = expected,
                expectedLabel = LearningRules.levelLabel(expected),
                comparisonMessage = LearningRules.comparisonMessage(row.currentLevel, expected),
                totalCorrect = row.totalCorrect,
                totalAnswered = row.totalAnswered,
                accuracy = if (row.totalAnswered == 0) null else (row.totalCorrect * 100.0 / row.totalAnswered).toInt(),
                streakCorrect = row.streakCorrect,
                streakWrong = row.streakWrong,
            )
        }
        val recent = dao.recentAnswers(20).map {
            RecentAnswer(
                id = it.answerId,
                createdAt = it.createdAt,
                subject = it.subject,
                title = it.title,
                question = it.questionText,
                isCorrect = it.isCorrect,
                reason = it.reason,
                difficultyLabel = LearningRules.levelLabel(it.difficulty),
            )
        }
        return Dashboard(progress, recent, dailyProgress())
    }

    suspend fun loadTheory(subjectInput: String): Pair<TheoryNote?, Int> {
        val subject = normalizeSubject(subjectInput)
        val date = todayText()
        val answered = todayAnswers().count { it.subject == subject }
        val note = dao.theory(date, subject)?.let { TheoryNote(it.date, it.subject, it.content, it.source) }
        return note to answered
    }

    suspend fun createTheory(profile: StudentProfile, subjectInput: String): TheoryNote {
        val subject = normalizeSubject(subjectInput)
        val rows = todayAnswers().filter { it.subject == subject }
        require(rows.isNotEmpty()) { "오늘 $subject 분야에서 푼 문제가 아직 없습니다." }
        val generated = runCatching {
            llm.complete(theorySystemPrompt, theoryUserPrompt(profile, subject, rows))
                .trim().takeIf { it.isNotBlank() } ?: error("빈 응답")
        }
        val content = generated.getOrElse { fallbackTheory(subject, rows) }
        val source = if (generated.isSuccess) "llm" else "fallback"
        val date = todayText()
        dao.saveTheory(
            TheoryNoteEntity(
                key = "$date|$subject",
                date = date,
                subject = subject,
                content = content,
                source = source,
                updatedAt = System.currentTimeMillis(),
            )
        )
        return TheoryNote(date, subject, content, source)
    }

    suspend fun clearLearningData() = db.clearAllTables()

    private suspend fun getOrCreateProgress(profile: StudentProfile, subject: String): SubjectProgressEntity {
        dao.progress(subject)?.let { return it }
        val fresh = SubjectProgressEntity(
            subject = subject,
            currentLevel = LearningRules.expectedLevel(profile),
            updatedAt = System.currentTimeMillis(),
        )
        dao.saveProgress(fresh)
        return fresh
    }

    private suspend fun dailyProgress(): DailyProgress {
        val rows = todayAnswers()
        return DailyProgress(rows.size, rows.count { it.isCorrect })
    }

    private suspend fun todayAnswers(): List<AnswerWithQuestion> {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = calendar.timeInMillis
        calendar.add(Calendar.DAY_OF_MONTH, 1)
        val end = calendar.timeInMillis
        return dao.answersBetween(start, end)
    }

    private fun todayText(): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())

    private fun QuestionEntity.toModel(): Question = Question(
        id = id,
        subject = subject,
        mode = mode,
        difficulty = difficulty,
        difficultyLabel = LearningRules.levelLabel(difficulty),
        title = title,
        passage = passage,
        question = questionText,
        options = runCatching { json.decodeFromString<List<String>>(optionsJson) }.getOrDefault(emptyList()),
        source = source,
        createdAt = createdAt,
    )

    private suspend fun generateValidatedQuestion(systemPrompt: String, userPrompt: String): GeneratedQuestion {
        val first = llm.complete(systemPrompt, userPrompt)
        return runCatching { parseQuestion(first) }.getOrElse {
            val retry = llm.complete(
                systemPrompt,
                "$userPrompt\n이전 응답의 JSON 형식이 잘못되었습니다. 지정한 필드와 정확히 4개의 선택지를 갖춘 JSON 하나만 다시 반환하세요.",
            )
            parseQuestion(retry)
        }
    }

    private fun normalizeSubject(value: String): String = value.trim().replace(Regex("\\s+"), " ").take(40)

    private data class GeneratedQuestion(
        val title: String,
        val passage: String,
        val question: String,
        val options: List<String>,
        val correctIndex: Int,
        val explanation: String,
        val source: String = "llm",
    )

    private data class Feedback(val feedback: String, val followUp: String, val quality: String)

    private fun parseQuestion(raw: String): GeneratedQuestion {
        val obj = parseObject(raw)
        val options = obj["options"]?.jsonArray?.map { it.jsonPrimitive.content } ?: error("선택지 없음")
        val correct = obj["correct_index"]?.jsonPrimitive?.intOrNull ?: error("정답 없음")
        require(options.size == 4 && correct in 0..3)
        val passage = obj.text("passage")
        val question = obj.text("question")
        require(passage.isNotBlank() && question.isNotBlank())
        return GeneratedQuestion(
            title = obj.text("title").ifBlank { "맞춤 문제" },
            passage = passage,
            question = question,
            options = options.map { it.trim() },
            correctIndex = correct,
            explanation = obj.text("explanation"),
        )
    }

    private fun parseFeedback(raw: String, isCorrect: Boolean): Feedback {
        val obj = parseObject(raw)
        val quality = obj.text("reasoning_quality").takeIf { it in setOf("strong", "partial", "weak") } ?: "partial"
        return Feedback(
            feedback = obj.text("feedback").ifBlank { defaultFeedback(isCorrect) },
            followUp = obj.text("follow_up_question").ifBlank { defaultFollowUp(isCorrect) },
            quality = quality,
        )
    }

    private fun parseObject(raw: String): JsonObject {
        var cleaned = raw.trim()
        if (cleaned.startsWith("```")) cleaned = cleaned.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return runCatching { json.parseToJsonElement(cleaned).jsonObject }.getOrElse {
            val match = Regex("\\{.*}", RegexOption.DOT_MATCHES_ALL).find(cleaned) ?: throw it
            json.parseToJsonElement(match.value).jsonObject
        }
    }

    private fun JsonObject.text(key: String): String = this[key]?.jsonPrimitive?.contentOrNull.orEmpty().trim()

    private fun fallbackQuestion(subject: String, mode: String): GeneratedQuestion {
        val isTerm = mode == "term"
        return GeneratedQuestion(
            title = "$subject 기본 점검",
            passage = "$subject 분야의 글은 용어, 사례, 근거가 함께 나오는 경우가 많습니다.",
            question = if (isTerm) "이 분야의 용어를 공부하는 방법으로 가장 알맞은 것은?" else "글을 정확히 이해하는 태도로 가장 알맞은 것은?",
            options = listOf(
                if (isTerm) "용어의 뜻과 실제 사용 예를 함께 확인한다." else "핵심 주장과 근거를 나누어 확인한다.",
                "모르는 내용은 모두 건너뛴다.",
                "첫 문장만 보고 전체 뜻을 확정한다.",
                "설명 없이 정답만 반복해서 외운다.",
            ),
            correctIndex = 0,
            explanation = "뜻과 예시, 주장과 근거를 함께 확인해야 새로운 글에도 배운 기준을 적용할 수 있습니다.",
            source = "fallback",
        )
    }

    private fun fallbackFeedback(q: QuestionEntity, selected: Int, reason: String, correct: Boolean): Feedback {
        val options = json.decodeFromString<List<String>>(q.optionsJson)
        val chosen = options.getOrElse(selected) { "선택지" }
        return Feedback(
            feedback = if (correct) "'$chosen'을 고른 이유를 직접 적은 점이 좋습니다. 그 이유를 지문의 표현과 한 문장으로 연결해 보세요."
            else "'$chosen'을 고른 이유와 지문의 핵심 단서가 맞물리는지 다시 비교해 보세요.",
            followUp = defaultFollowUp(correct),
            quality = if (correct && reason.length >= 30) "strong" else if (!correct && reason.length < 20) "weak" else "partial",
        )
    }

    private fun defaultFeedback(correct: Boolean) = if (correct) "답과 이유가 지문의 핵심 근거와 이어지는지 정리해 보세요."
    else "선택과 이유가 지문의 근거와 연결되는지 다시 확인해 보세요."

    private fun defaultFollowUp(correct: Boolean) = if (correct) "같은 기준을 다른 글에 적용한다면 어떤 단서를 먼저 찾겠나요?"
    else "내 이유를 뒷받침하는 문장과 충돌하는 문장을 각각 찾을 수 있나요?"

    private fun fallbackTheory(subject: String, rows: List<AnswerWithQuestion>): String = buildString {
        appendLine("# $subject 오늘 이론집 - ${todayText()}")
        appendLine()
        appendLine("## 오늘 복습할 내용")
        rows.forEachIndexed { index, row ->
            appendLine("${index + 1}. ${row.questionText}")
            appendLine("   - 결과: ${if (row.isCorrect) "정답" else "오답"}")
            appendLine("   - 내 이유: ${row.reason}")
            appendLine("   - 핵심: ${row.explanation}")
            appendLine("   - 생각할 질문: ${row.socraticQuestion}")
        }
    }

    // 이름·나이·학교 정보는 보내지 않고 기기에서 계산한 학습 난이도만 전달합니다.
    private fun profileLine(profile: StudentProfile): String =
        "학습 기준 난이도 ${LearningRules.levelLabel(LearningRules.expectedLevel(profile))}"

    private fun questionUserPrompt(profile: StudentProfile, subject: String, mode: String, level: Int, recent: List<QuestionEntity>) = """
        학습자 정보(이름 등 식별 정보 없음): ${profileLine(profile)}
        분야: $subject
        유형: ${if (mode == "term") "용어 이해" else "문해력"}
        난이도: ${LearningRules.levelLabel(level)}
        가이드: ${LearningRules.difficultyGuidance(level)}
        다양성 코드: ${UUID.randomUUID()}
        최근 문제 제목과 질문: ${recent.joinToString(" / ") { "${it.title}: ${it.questionText}" }.take(1500)}
        최근 문제와 겹치지 않는 한국어 객관식 문제 하나를 만들어 주세요.
    """.trimIndent()

    private fun feedbackUserPrompt(profile: StudentProfile, q: QuestionEntity, selected: Int, reason: String, correct: Boolean): String {
        val options = json.decodeFromString<List<String>>(q.optionsJson)
        return """
            학습자 단계: ${profileLine(profile)}
            분야/유형: ${q.subject}/${q.mode}
            지문: ${q.passage}
            질문: ${q.questionText}
            선택지: ${q.optionsJson}
            학생 선택: ${options.getOrElse(selected) { "" }}
            학생 이유: $reason
            정답 여부: $correct
            ${if (correct) "교사용 해설: ${q.explanation}" else "틀렸지만 정답 선택지를 직접 공개하지 마세요."}
        """.trimIndent()
    }

    private fun reviewUserPrompt(profile: StudentProfile, level: Int, rows: List<AnswerWithQuestion>) = """
        학습자 단계: ${profileLine(profile)}
        난이도: ${LearningRules.levelLabel(level)}
        맞힌 문제 기록: ${rows.joinToString(" / ") { "[${it.subject}] ${it.questionText} - ${it.explanation}" }.take(4500)}
        서로 다른 분야의 개념을 연결한 종합 객관식 문제 하나를 만들어 주세요.
    """.trimIndent()

    private fun theoryUserPrompt(profile: StudentProfile, subject: String, rows: List<AnswerWithQuestion>) = """
        학습자 단계: ${profileLine(profile)}
        날짜: ${todayText()}
        분야: $subject
        오늘 풀이: ${rows.joinToString(" / ") { "질문=${it.questionText}, 결과=${it.isCorrect}, 이유=${it.reason}, 해설=${it.explanation}" }.take(6000)}
        이 내용만 바탕으로 오늘의 복습 이론집을 작성하세요.
    """.trimIndent()

    private companion object {
        const val REVIEW_SUBJECT = "종합 복습"
        val questionSystemPrompt = """
            너는 학습자 수준에 맞춘 한국어 문해력 튜터입니다. 반드시 JSON 하나만 반환하세요.
            형식: {"title":"짧은 제목","passage":"지문","question":"객관식 질문","options":["1","2","3","4"],"correct_index":0,"explanation":"정답과 오답 이유"}
            선택지는 정확히 4개, correct_index는 0~3입니다. 문제는 하나만 만들고 최근 문제를 반복하지 마세요.
        """.trimIndent()
        val reviewSystemPrompt = questionSystemPrompt + "\n학생이 맞힌 개념을 그대로 반복하지 말고 서로 연결하세요."
        val feedbackSystemPrompt = """
            너는 소크라틱 튜터입니다. 반드시 JSON 하나만 반환하세요.
            형식: {"feedback":"짧은 피드백","follow_up_question":"근거를 찾게 하는 질문","reasoning_quality":"strong|partial|weak"}
            틀린 경우 정답을 직접 말하지 말고 지문과 선택지를 비교하게 하세요.
        """.trimIndent()
        val theorySystemPrompt = """
            너는 학습자의 오늘 풀이를 복습 이론집으로 정리하는 선생님입니다.
            한국어로 제목, 소제목, 번호 목록을 사용하고 표는 쓰지 마세요. 핵심 개념, 헷갈린 점, 다음 복습 질문을 간결히 정리하세요.
        """.trimIndent()
    }
}
