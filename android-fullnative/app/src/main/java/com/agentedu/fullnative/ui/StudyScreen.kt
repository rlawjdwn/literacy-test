package com.agentedu.fullnative.ui

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyScreen(state: UiState, vm: EduViewModel) {
    Log.d("QUIZ_DEBUG", "StudyScreen recomposed - questionNull=${state.question == null} questionId=${state.question?.id} questionLoading=${state.questionLoading} levelUpMilestone=${state.levelUpMilestone}")
    val scrollState = rememberScrollState()
    LaunchedEffect(state.question?.id) {
        if (state.question?.id != null) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(scrollState).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DailyMissionCard(state, vm)
        SectionCard {
            PanelTitle("문제 만들기") { Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary) }
            OutlinedTextField(
                value = state.subject,
                onValueChange = vm::setSubject,
                label = { Text("분야") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val saved = state.dashboard.subjects.map { it.subject }
                (saved + subjectPresets).distinct().take(12).forEach { subject ->
                    PickChip(subject, state.subject == subject, { vm.chooseSubject(subject) })
                }
            }
            SegmentedTwo("문해력", "용어", state.mode == "literacy", { vm.chooseMode("literacy") }, { vm.chooseMode("term") })
            Button(
                onClick = vm::makeQuestion,
                enabled = !state.busy && state.subject.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.question != null && state.answerResult == null) "이어서 풀기" else "새 문제 만들기") }
            state.dashboard.subjects.firstOrNull { it.subject == state.subject }?.let { LevelCard(it) }
        }
        QuizPanel(state, vm)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DailyMissionCard(state: UiState, vm: EduViewModel) {
    val daily = state.dashboard.daily
    val progress = (daily.correct.toFloat() / daily.requiredCorrect).coerceIn(0f, 1f)
    SectionCard {
        PanelTitle("오늘 미션") { Icon(Icons.Filled.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${daily.correct}개 정답", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Text("목표 ${daily.requiredCorrect}개", style = MaterialTheme.typography.labelMedium)
        }
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(8.dp))
        FilledTonalButton(
            onClick = vm::makeReviewQuestion,
            enabled = daily.reviewUnlocked && !state.busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (daily.reviewUnlocked) "종합 테스트 시작" else "정답 ${daily.remainingForReview}개를 더 맞히면 열려요") }
    }
}
