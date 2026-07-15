package com.agentedu.nativeapp.ui

import android.content.Intent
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun TheoryScreen(state: UiState, vm: EduViewModel) {
    val context = LocalContext.current

    // 이론집 탭 진입 또는 분야 변경 시 오늘 이론집 상태를 불러옵니다.
    LaunchedEffect(state.subject) {
        vm.loadTheory(state.subject)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard {
            PanelTitle("${state.subject} 이론집") {
                Icon(Icons.Filled.Article, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }

            SubjectChipsRow(
                items = state.subjectItems,
                selected = state.subject,
                onSelect = { vm.onSubjectInput(it) },
            )

            Text(
                "오늘 ${state.subject} 분야에서 푼 ${state.theoryAnswered}문제를 바탕으로 필요한 개념을 정리합니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = { vm.createTheory() },
                    enabled = !state.theoryLoading && state.theoryAnswered > 0,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  " + if (state.theoryExists) "다시 만들기" else "이론집 만들기")
                }
                OutlinedButton(
                    onClick = { shareTheory(context, state.subject, state.theoryContent) },
                    enabled = state.theoryExists && state.theoryContent.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  공유 / 저장")
                }
            }
        }

        when {
            state.theoryLoading -> {
                SectionCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator()
                        Text("이론집을 준비하는 중", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            state.theoryContent.isNotBlank() -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            text = state.theoryContent,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            else -> {
                SectionCard {
                    Text(
                        if (state.theoryAnswered > 0)
                            "‘이론집 만들기’를 누르면 오늘 푼 문제를 정리해 드려요."
                        else
                            "먼저 학습 탭에서 이 분야 문제를 풀면 이론집을 만들 수 있습니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

private fun shareTheory(context: android.content.Context, subject: String, content: String) {
    if (content.isBlank()) return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "$subject 이론집")
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(intent, "이론집 공유 / 저장"))
}
