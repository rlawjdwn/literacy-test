package com.agentedu.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.min

@Composable
fun StudyScreen(state: UiState, vm: EduViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DailyMissionCard(state, vm)

        SectionCard {
            PanelTitle("문제 만들기") {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }

            OutlinedTextField(
                value = state.subject,
                onValueChange = { vm.onSubjectInput(it) },
                label = { Text("분야") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SubjectChipsRow(
                items = state.subjectItems,
                selected = state.subject,
                onSelect = { vm.chooseSubject(it) },
            )

            SegmentedTwo(
                leftLabel = "문해력",
                rightLabel = "용어",
                leftSelected = state.mode == "literacy",
                onLeft = { vm.chooseMode("literacy") },
                onRight = { vm.chooseMode("term") },
            )

            Button(
                onClick = { vm.makeQuestion(state.subject) },
                enabled = !state.loading && state.subject.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  " + quizButtonText(state))
            }

            selectedProgress(state.progress, state.subject)?.let { LevelCard(it) }
        }

        QuizPanel(state, vm)

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DailyMissionCard(state: UiState, vm: EduViewModel) {
    val daily = state.progress?.daily
    val correct = daily?.correct ?: 0
    val required = daily?.requiredCorrect ?: 20
    val ratio = if (required > 0) min(1f, correct.toFloat() / required) else 0f
    val unlocked = daily?.reviewUnlocked == true

    SectionCard {
        PanelTitle("오늘 미션") {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${correct}개 정답", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Text("${required}개 달성 시 종합 테스트", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(8.dp),
        )
        FilledTonalButton(
            onClick = { vm.makeReviewQuestion() },
            enabled = !state.loading && unlocked,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  " + if (unlocked) "종합 테스트 시작" else "아직 잠김")
        }
    }
}
