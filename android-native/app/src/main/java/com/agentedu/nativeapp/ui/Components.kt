package com.agentedu.nativeapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agentedu.nativeapp.data.ProgressResponse
import com.agentedu.nativeapp.data.SubjectItem
import com.agentedu.nativeapp.data.SubjectProgress
import kotlin.math.roundToInt

/** 카드 형태의 섹션 컨테이너. 자식은 세로로 12dp 간격으로 쌓입니다. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

/** 2지선다 토글 (로그인/회원가입, 문해력/용어). */
@Composable
fun SegmentedTwo(
    leftLabel: String,
    rightLabel: String,
    leftSelected: Boolean,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PickChip(leftLabel, leftSelected, onLeft, Modifier.weight(1f))
        PickChip(rightLabel, !leftSelected, onRight, Modifier.weight(1f))
    }
}

/** 선택 가능한 알약형 버튼. */
@Composable
fun PickChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp),
        )
    }
}

/** 상단 지표 타일. */
@Composable
fun MetricTile(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 섹션 제목 (아이콘 + 텍스트). */
@Composable
fun PanelTitle(title: String, leading: @Composable (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            leading()
            Text("  ")
        }
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

/** 분야 칩 하나. */
@Composable
fun SubjectChip(label: String, pendingCount: Int, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            if (pendingCount > 0) {
                Text("  이어서 $pendingCount", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** 분야 칩 묶음 (최대 12개). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectChipsRow(items: List<SubjectItem>, selected: String, onSelect: (String) -> Unit) {
    if (items.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.take(12).forEach { item ->
            SubjectChip(
                label = item.subject,
                pendingCount = item.pendingCount,
                selected = item.subject == selected,
                onClick = { onSelect(item.subject) },
            )
        }
    }
}

/** 분야별 현재 난이도 카드. */
@Composable
fun LevelCard(item: SubjectProgress) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.subject, style = MaterialTheme.typography.labelLarge)
                Text("  현재 ${item.currentLabel}", style = MaterialTheme.typography.titleSmall)
            }
            Text(item.comparisonMessage, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (item.totalAnswered > 0) "정답률 ${item.accuracy ?: 0}% · 푼 문제 ${item.totalAnswered}개" else "아직 풀이 기록 없음",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

// ---- 화면용 계산 헬퍼 ----

internal fun overallAccuracy(progress: ProgressResponse?): String {
    val subjects = progress?.subjects ?: return "없음"
    val answered = subjects.sumOf { it.totalAnswered }
    val correct = subjects.sumOf { it.totalCorrect }
    if (answered == 0) return "없음"
    return "${(correct.toDouble() / answered * 100).roundToInt()}%"
}

internal fun selectedProgress(progress: ProgressResponse?, subject: String): SubjectProgress? =
    progress?.subjects?.firstOrNull { it.subject == subject }

internal fun quizButtonText(state: UiState): String {
    if (state.loading) return "불러오는 중"
    val item = state.subjectItems.firstOrNull { it.subject == state.subject }
    val hasPending = item?.pendingModes?.contains(state.mode) == true
    return if (hasPending) "이어서 풀기" else "문제 풀러가기"
}
