package com.agentedu.fullnative.ui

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.agentedu.fullnative.domain.LearningRules
import com.agentedu.fullnative.model.StudentProfile

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(current: StudentProfile?, canCancel: Boolean, vm: EduViewModel) {
    var nickname by remember(current) { mutableStateOf(current?.nickname.orEmpty()) }
    var ageText by remember(current) { mutableStateOf((current?.age ?: 13).toString()) }
    var school by remember(current) { mutableStateOf(current?.schoolLevel ?: "middle") }
    var grade by remember(current) { mutableIntStateOf(current?.grade ?: 1) }
    val levelOptions = listOf(
        "elementary" to "초등",
        "middle" to "중등",
        "high" to "고등",
        "university" to "대학",
        "professional" to "현업",
    )
    val limit = LearningRules.gradeLimit(school)
    if (grade > limit) grade = limit

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(if (current == null) "나에게 맞는 학습 시작하기" else "학습자 정보 수정", style = MaterialTheme.typography.headlineSmall)
        Text(
            "이 정보는 기기에서 시작 난이도를 계산하는 데만 사용합니다. AI에는 이름·나이·학교 정보가 아닌 계산된 난이도만 보냅니다.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SectionCard {
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it.take(30) },
                label = { Text("이름 또는 별명 (선택)") },
                supportingText = { Text("화면 인사말에만 사용합니다.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it.filter(Char::isDigit).take(2) },
                label = { Text("나이") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("현재 학습 단계", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                levelOptions.forEach { (key, label) ->
                    PickChip(label, school == key, onClick = { school = key; grade = 1 })
                }
            }
            Text(if (school == "professional") "현업 단계" else "학년", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..limit).forEach { value ->
                    PickChip(if (school == "professional") "${value}단계" else "${value}학년", grade == value, { grade = value })
                }
            }
            val preview = StudentProfile(nickname, ageText.toIntOrNull() ?: 13, school, grade)
            Text(
                "시작 난이도: ${LearningRules.levelLabel(LearningRules.expectedLevel(preview))}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (canCancel) OutlinedButton(onClick = vm::cancelProfileEdit, modifier = Modifier.weight(1f)) { Text("취소") }
            Button(
                onClick = { vm.saveProfile(nickname, ageText.toIntOrNull() ?: 13, school, grade) },
                enabled = (ageText.toIntOrNull() ?: 0) in 7..99,
                modifier = Modifier.weight(1f),
            ) { Text("저장하고 계속") }
        }
        Spacer(Modifier.height(12.dp))
    }
}
