package com.agentedu.fullnative.ui

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agentedu.fullnative.domain.LearningRules

@Composable
fun QuizPanel(state: UiState, vm: EduViewModel) {
    val milestoneVisible = state.levelUpMilestone != null
    Log.d(
        "QUIZ_DEBUG",
        "QuizPanel start - questionNull=${state.question == null} questionId=${state.question?.id} questionLoading=${state.questionLoading} levelUpMilestone=${state.levelUpMilestone} milestoneVisible=$milestoneVisible",
    )
    when {
        state.questionLoading -> {
            Log.d("QUIZ_DEBUG", "QuizPanel branch=questionLoading")
            SectionCard {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text("${state.subject} 문제를 만드는 중…", modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
        milestoneVisible -> {
            Log.d("QUIZ_DEBUG", "QuizPanel branch=levelUpMilestone")
            LevelUpCard(state.levelUpMilestone!!, vm::continueAfterMilestone)
        }
        state.question == null -> {
            Log.d("QUIZ_DEBUG", "QuizPanel branch=emptyQuestion")
            SectionCard { Text("분야와 유형을 고른 뒤 문제를 만들어 주세요.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        else -> {
            Log.d("QUIZ_DEBUG", "QuizPanel branch=questionContent questionId=${state.question?.id} title=${state.question?.title}")
            QuestionContent(state, vm)
        }
    }
}

@Composable
private fun QuestionContent(state: UiState, vm: EduViewModel) {
    val q = state.question ?: return
    val result = state.answerResult
    val solved = result != null
    SectionCard {
        Text("${q.subject} · ${q.difficultyLabel}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (q.source == "fallback") {
            Text("연결이 불안정해 기기에 준비된 대체 문제를 표시합니다.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(q.title, style = MaterialTheme.typography.titleLarge)
        Text(q.passage, style = MaterialTheme.typography.bodyLarge)
        Text(q.question, style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            q.options.forEachIndexed { index, option ->
                val selected = state.selectedIndex == index
                val correct = solved && result?.correctIndex == index
                val wrong = solved && selected && result?.correctIndex != index
                val color = when {
                    correct -> MaterialTheme.colorScheme.primaryContainer
                    wrong -> MaterialTheme.colorScheme.errorContainer
                    selected -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Surface(
                    onClick = { vm.setSelectedIndex(index) },
                    enabled = !solved && !state.busy,
                    color = color,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("${index + 1}. $option", modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        OutlinedTextField(
            value = state.studentReason,
            onValueChange = vm::setStudentReason,
            enabled = !solved && !state.busy,
            label = { Text("내가 이렇게 생각한 이유") },
            placeholder = { Text("지문에서 찾은 근거를 적어보세요.") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!solved) {
            Text(
                if (state.studentReason.trim().length < LearningRules.MIN_REASON_LENGTH) "5자 이상 적어주세요." else "선택과 이유를 함께 제출할 수 있습니다.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.retryHint != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("다시 생각해보세요", style = MaterialTheme.typography.labelLarge)
                        Text(state.retryHint, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Button(
                onClick = vm::submitAnswer,
                enabled = state.selectedIndex != null && state.studentReason.trim().length >= LearningRules.MIN_REASON_LENGTH && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("답과 이유 제출") }
            if (state.busy) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(state.status, modifier = Modifier.padding(start = 12.dp))
            }
        }
        AnimatedVisibility(solved) {
            result?.let { answer ->
                if (!answer.showAnswer) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("다시 생각해보세요", style = MaterialTheme.typography.titleMedium)
                            Text(answer.hint, style = MaterialTheme.typography.bodyMedium)
                            FilledTonalButton(onClick = vm::nextQuestion, modifier = Modifier.fillMaxWidth()) { Text("다시 시도하기") }
                        }
                    }
                    return@let
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (answer.isCorrect) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (answer.isCorrect) "맞았습니다!" else "다시 근거를 살펴볼 차례예요.", style = MaterialTheme.typography.titleMedium)
                        Text("해설", style = MaterialTheme.typography.labelLarge)
                        Text(answer.explanation)
                        Text("AI 피드백", style = MaterialTheme.typography.labelLarge)
                        Text(answer.socraticFeedback)
                        if (answer.socraticQuestion.isNotBlank()) {
                            Text("생각해볼 질문", style = MaterialTheme.typography.labelLarge)
                            Text(answer.socraticQuestion)
                        }
                        if (answer.difficultyBefore != answer.difficultyAfter) {
                            Text(
                                "난이도가 ${answer.difficultyBefore}단계에서 ${answer.difficultyAfter}단계로 조정됐습니다.",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        FilledTonalButton(onClick = vm::nextQuestion, modifier = Modifier.fillMaxWidth()) { Text("다음 문제") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelUpCard(milestone: Int, onContinue: () -> Unit) {
    SectionCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🏆", style = MaterialTheme.typography.displaySmall)
                Text("⭐", style = MaterialTheme.typography.displaySmall)
                Text("🔥", style = MaterialTheme.typography.displaySmall)
                Text("🏅", style = MaterialTheme.typography.displaySmall)
            }
            Text("단계 레벨업!", style = MaterialTheme.typography.titleLarge)
            Text("정답 ${milestone}개 달성", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("축하합니다! 오늘 미션의 다음 단계로 한 걸음 더 올라갔어요.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("계속 학습하기") }
        }
    }
}
