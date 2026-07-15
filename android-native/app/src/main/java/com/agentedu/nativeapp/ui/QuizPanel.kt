package com.agentedu.nativeapp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agentedu.nativeapp.data.AnswerResponse
import com.agentedu.nativeapp.data.Question

@Composable
fun QuizPanel(state: UiState, vm: EduViewModel) {
    when {
        state.questionLoading -> QuestionLoadingPanel(state)
        state.question == null -> EmptyQuizPanel()
        else -> QuestionPanel(state, vm)
    }
}

@Composable
private fun EmptyQuizPanel() {
    SectionCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
            Text("분야를 고르고 새 문제를 눌러주세요.", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun QuestionLoadingPanel(state: UiState) {
    val modeLabel = if (state.mode == "term") "용어" else "문해력"
    SectionCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator()
            Text("${state.subject} · $modeLabel", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("다음 문제 만드는 중", style = MaterialTheme.typography.titleMedium)
            Text(
                "방금 푼 기록과 난이도를 반영해서 겹치지 않는 문제를 준비하고 있습니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun QuestionPanel(state: UiState, vm: EduViewModel) {
    val question = state.question ?: return
    val result = state.answerResult
    val solved = result != null

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question.subject, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text("  ${question.difficultyLabel}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(question.title, style = MaterialTheme.typography.titleLarge)
        Text(question.passage, style = MaterialTheme.typography.bodyMedium)
        Text(question.question, style = MaterialTheme.typography.titleMedium)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            question.options.forEachIndexed { index, option ->
                val checked = state.selectedIndex == index
                val isCorrectChoice = solved && result!!.correctIndex == index
                val isWrongChoice = solved && checked && result!!.correctIndex != index
                OptionRow(
                    number = index + 1,
                    text = option,
                    checked = checked,
                    correct = isCorrectChoice,
                    wrong = isWrongChoice,
                    enabled = !solved,
                    onClick = { vm.setSelectedIndex(index) },
                )
            }
        }

        OutlinedTextField(
            value = state.studentReason,
            onValueChange = { vm.setStudentReason(it) },
            enabled = !solved,
            label = { Text("내가 이렇게 생각한 이유") },
            placeholder = { Text("지문에서 어떤 근거를 보고 이 선택지를 골랐는지 적어보세요.") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!solved) {
            Text(
                if (state.studentReason.trim().length < MIN_REASON_LENGTH)
                    "제출하려면 ${MIN_REASON_LENGTH}자 이상 적어주세요."
                else
                    "좋아요. 이제 선택과 이유를 함께 제출할 수 있습니다.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!solved) {
            Button(
                onClick = { vm.submitAnswer() },
                enabled = state.selectedIndex != null &&
                    state.studentReason.trim().length >= MIN_REASON_LENGTH &&
                    !state.loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  제출")
            }
        } else {
            // 피드백이 부드럽게 펼쳐지도록 등장 애니메이션을 줍니다.
            val visibleState = remember { MutableTransitionState(false) }
            visibleState.targetState = true
            AnimatedVisibility(visibleState = visibleState) {
                FeedbackCard(result!!, loading = state.loading, onNext = { vm.onNextQuestion() })
            }
        }
    }
}

@Composable
private fun OptionRow(
    number: Int,
    text: String,
    checked: Boolean,
    correct: Boolean,
    wrong: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val container = when {
        correct -> MaterialTheme.colorScheme.primaryContainer
        wrong -> MaterialTheme.colorScheme.errorContainer
        checked -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = container,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                    Text(
                        "$number",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.size(26.dp).padding(top = 3.dp),
                    )
                }
            }
            Text("  $text", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun FeedbackCard(result: AnswerResponse, loading: Boolean, onNext: () -> Unit) {
    val correct = result.isCorrect
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (correct) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (correct) Icons.Filled.Check else Icons.Filled.Close,
                    contentDescription = null,
                    tint = if (correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    "  " + if (correct) "맞췄습니다! 해설을 읽고 다음 문제로 넘어가세요." else "정답을 바로 외우기보다 한 번 더 생각해봅니다",
                    style = MaterialTheme.typography.titleSmall,
                )
            }

            if (correct && result.explanation.isNotBlank()) {
                Text(result.explanation, style = MaterialTheme.typography.bodyMedium)
            }

            LabeledBlock("내 이유", result.studentReason)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("AI 피드백", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(result.socraticFeedback, style = MaterialTheme.typography.bodyMedium)
                    if (result.socraticQuestion.isNotBlank()) {
                        Text("생각해볼 질문", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(result.socraticQuestion, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            result.progress?.let {
                Text(it.comparisonMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            FilledTonalButton(
                onClick = onNext,
                enabled = !loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  다음 문제 풀기")
            }
        }
    }
}

@Composable
private fun LabeledBlock(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
