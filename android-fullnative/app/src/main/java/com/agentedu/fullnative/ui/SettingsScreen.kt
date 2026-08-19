package com.agentedu.fullnative.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.agentedu.fullnative.domain.LearningRules

@Composable
fun SettingsScreen(state: UiState, vm: EduViewModel, onDone: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    val profile = state.profile ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard {
            Text("학습자 정보", style = MaterialTheme.typography.titleMedium)
            Text("${profile.displayName} · ${profile.age}세")
            Text("${LearningRules.schoolLabel(profile.schoolLevel)} ${profile.grade}단계 · 시작 기준 ${LearningRules.levelLabel(LearningRules.expectedLevel(profile))}")
            OutlinedButton(onClick = vm::editProfile, modifier = Modifier.fillMaxWidth()) { Text("정보 수정") }
        }
        SectionCard {
            Text("ChatGPT 연결", style = MaterialTheme.typography.titleMedium)
            Text("연결됨", color = MaterialTheme.colorScheme.primary)
            OutlinedButton(onClick = vm::disconnect, modifier = Modifier.fillMaxWidth()) { Text("연결 해제") }
        }
        SectionCard {
            Text("개인정보와 저장", style = MaterialTheme.typography.titleMedium)
            Text("프로필과 학습 기록은 이 기기에만 저장되고 백업에서 제외됩니다. AI에는 계산된 난이도만 보내며 이름·나이·학교 정보는 보내지 않습니다.")
            Button(onClick = { confirmClear = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text("학습 기록 전체 삭제") }
        }
        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("학습으로 돌아가기") }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("학습 기록을 삭제할까요?") },
        text = { Text("문제, 답안, 난이도와 이론집이 모두 삭제됩니다. 프로필과 ChatGPT 연결은 유지됩니다.") },
        confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearLearningData() }) { Text("삭제") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("취소") } },
    )
}
