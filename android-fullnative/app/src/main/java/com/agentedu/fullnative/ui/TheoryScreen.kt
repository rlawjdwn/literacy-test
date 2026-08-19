package com.agentedu.fullnative.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TheoryScreen(state: UiState, vm: EduViewModel) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard {
            PanelTitle("${state.subject} 이론집") { Icon(Icons.Filled.Article, null, tint = MaterialTheme.colorScheme.primary) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (state.dashboard.subjects.map { it.subject } + subjectPresets).distinct().take(12).forEach {
                    PickChip(it, it == state.subject, { vm.chooseSubject(it) })
                }
            }
            Text("오늘 이 분야에서 푼 ${state.theoryAnswered}문제를 바탕으로 복습 내용을 정리합니다.")
            Button(
                onClick = vm::createTheory,
                enabled = state.theoryAnswered > 0 && !state.theoryLoading,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (state.theory == null) "이론집 만들기" else "이론집 다시 만들기") }
            OutlinedButton(
                onClick = {
                    val content = state.theory?.content.orEmpty()
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "${state.subject} 이론집")
                        putExtra(Intent.EXTRA_TEXT, content)
                    }, "이론집 공유 / 저장"))
                },
                enabled = !state.theory?.content.isNullOrBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.Filled.Share, null); Text("  공유 / 저장") }
        }
        when {
            state.theoryLoading -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(); Text("이론집을 만드는 중…", modifier = Modifier.padding(12.dp))
            }
            state.theory != null -> SectionCard { SelectionContainer { Text(state.theory.content) } }
            else -> SectionCard {
                Text(
                    if (state.theoryAnswered > 0) "이론집 만들기를 눌러 오늘의 복습 자료를 만드세요."
                    else "먼저 학습 탭에서 이 분야 문제를 풀어주세요.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
