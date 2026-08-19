package com.agentedu.fullnative.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun ConnectionScreen(state: UiState, vm: EduViewModel) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text("AI 학습 기능 연결", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
        Text(
            "문제와 피드백을 만들기 위해 ChatGPT 계정을 연결합니다. 학습 프로필과 기록은 이 기기에 저장됩니다.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        if (state.busy) {
            CircularProgressIndicator()
            Text(state.status, modifier = Modifier.padding(12.dp), textAlign = TextAlign.Center)
        } else {
            Button(onClick = vm::beginLogin, modifier = Modifier.fillMaxWidth()) { Text("ChatGPT에 연결") }
        }
        if (state.retryAuthUrl.isNotBlank()) {
            OutlinedButton(onClick = vm::retryLoginPage, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("로그인 창 다시 열기") }
        }
        if (state.error.isNotBlank()) {
            Text(state.error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
        }
    }
}
