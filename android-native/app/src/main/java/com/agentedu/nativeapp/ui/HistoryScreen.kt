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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agentedu.nativeapp.data.RecentAnswer

@Composable
fun HistoryScreen(state: UiState, vm: EduViewModel) {
    val user = state.user ?: return
    val subjectsCount = state.progress?.subjects?.size ?: 0
    val daily = state.progress?.daily

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 지표 2x2
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricTile("기준 난이도", user.expectedLabel, "${user.schoolLabel} ${user.grade}학년", Modifier.weight(1f))
            MetricTile("현재 분야 수", "${subjectsCount}개", "기록된 테스트", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricTile("최근 정답률", overallAccuracy(state.progress), "전체 분야 기준", Modifier.weight(1f))
            MetricTile(
                "오늘 정답",
                "${daily?.correct ?: 0}/${daily?.requiredCorrect ?: 20}",
                if (daily?.reviewUnlocked == true) "종합 테스트 가능" else "남은 정답 ${daily?.remainingForReview ?: 20}개",
                Modifier.weight(1f),
            )
        }

        // 분야별 난이도
        val subjects = state.progress?.subjects ?: emptyList()
        if (subjects.isNotEmpty()) {
            SectionCard {
                PanelTitle("분야별 난이도") {
                    Icon(Icons.Filled.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                subjects.forEach { LevelCard(it) }
            }
        }

        // 최근 풀이 기록
        SectionCard {
            PanelTitle("최근 풀이") {
                Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            val items = state.progress?.recentAnswers ?: emptyList()
            if (items.isEmpty()) {
                Text("아직 저장된 풀이 기록이 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            } else {
                items.forEach { HistoryRow(it) }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HistoryRow(item: RecentAnswer) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.subject, style = MaterialTheme.typography.labelLarge)
                Text("  ${item.difficultyLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(
                    if (item.isCorrect) "정답" else "오답",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
            Text(item.question, style = MaterialTheme.typography.bodyMedium)
            if (!item.reason.isNullOrBlank()) {
                Text("내 이유: ${item.reason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
