package com.agentedu.fullnative.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agentedu.fullnative.domain.LearningRules
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(state: UiState) {
    val profile = state.profile ?: return
    val dashboard = state.dashboard
    val answered = dashboard.subjects.sumOf { it.totalAnswered }
    val correct = dashboard.subjects.sumOf { it.totalCorrect }
    val accuracy = if (answered == 0) "없음" else "${(correct * 100.0 / answered).roundToInt()}%"
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("기준 난이도", LearningRules.levelLabel(LearningRules.expectedLevel(profile)), "${LearningRules.schoolLabel(profile.schoolLevel)} ${profile.grade}단계", Modifier.weight(1f))
            MetricTile("학습 분야", "${dashboard.subjects.size}개", "기록된 분야", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("전체 정답률", accuracy, "총 ${answered}문제", Modifier.weight(1f))
            MetricTile("오늘 정답", "${dashboard.daily.correct}/${dashboard.daily.requiredCorrect}", "오늘 ${dashboard.daily.answered}문제", Modifier.weight(1f))
        }
        if (dashboard.subjects.isNotEmpty()) SectionCard {
            PanelTitle("분야별 난이도") { Icon(Icons.Filled.Insights, null, tint = MaterialTheme.colorScheme.primary) }
            dashboard.subjects.forEach { LevelCard(it) }
        }
        SectionCard {
            PanelTitle("최근 풀이") { Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.primary) }
            if (dashboard.recentAnswers.isEmpty()) Text("아직 저장된 풀이가 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            dashboard.recentAnswers.forEach { item ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${if (item.isCorrect) "정답" else "오답"} · ${item.subject} · ${item.difficultyLabel}", color = if (item.isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                        Text(item.question, style = MaterialTheme.typography.bodyMedium)
                        Text("내 이유: ${item.reason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatTime(item.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("M월 d일 HH:mm", Locale.KOREAN).format(Date(epochMillis))
