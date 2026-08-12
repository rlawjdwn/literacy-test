package com.agentedu.fullnative.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun LoginTestScreen(vm: LoginTestViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // ViewModel 이 로그인 URL 을 내면 기본 브라우저로 엽니다.
    androidx.compose.runtime.LaunchedEffect(state.authUrl) {
        val url = state.authUrl
        if (!url.isNullOrBlank()) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                vm.reportBrowserOpenError(e.message ?: "브라우저 앱 없음")
            } catch (e: Exception) {
                vm.reportBrowserOpenError(e.message ?: "알 수 없는 오류")
            } finally {
                vm.consumeAuthUrl()
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("풀 네이티브 · 1단계 검증", style = MaterialTheme.typography.titleLarge)
            Text(
                "백엔드 없이 앱이 직접 ChatGPT(Codex) 로그인 → LLM 호출이 되는지 확인하는 화면입니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // 로그인 카드
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (state.loggedIn) Icons.Filled.CheckCircle else Icons.Filled.Login,
                        contentDescription = null,
                        tint = if (state.loggedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        if (state.loggedIn) "로그인됨" else "로그인 필요",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (state.accountId != null) {
                    Text("account_id: ${state.accountId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!state.loggedIn) {
                    Button(onClick = { vm.beginLogin() }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  ChatGPT 로 로그인")
                    }
                    if (state.debugAuthUrl.isNotBlank() && state.busy) {
                        OutlinedButton(onClick = { vm.retryOpenLogin() }, modifier = Modifier.fillMaxWidth()) {
                            Text("로그인 창 다시 열기")
                        }
                        SelectionContainer {
                            Text(
                                "브라우저가 null 페이지로 이동하면 위 버튼으로 다시 열거나, 이 URL을 다른 브라우저에 붙여넣어 보세요.\n${state.debugAuthUrl}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    OutlinedButton(onClick = { vm.logout() }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                        Text("로그아웃")
                    }
                }
            }

            // 테스트 요청 카드
            Card {
                Text("테스트 요청", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = state.prompt,
                    onValueChange = { vm.setPrompt(it) },
                    label = { Text("프롬프트") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { vm.runTest() },
                    enabled = state.loggedIn && !state.busy && state.prompt.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  요청 보내기")
                }
            }

            if (state.busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(state.status.ifBlank { "처리 중…" }, style = MaterialTheme.typography.bodyMedium)
                }
            } else if (state.status.isNotBlank()) {
                Text(state.status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }

            if (state.error.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        state.error,
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (state.result.isNotBlank()) {
                Text("응답", style = MaterialTheme.typography.titleMedium)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(state.result, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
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
