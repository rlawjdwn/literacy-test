package com.agentedu.nativeapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp

@Composable
fun AuthScreen(state: UiState, vm: EduViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        "  소크라틱 에이전트 : 생각하는 문해력 테스트",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }

                SegmentedTwo(
                    leftLabel = "로그인",
                    rightLabel = "회원가입",
                    leftSelected = state.authMode == "login",
                    onLeft = { vm.setAuthMode("login") },
                    onRight = { vm.setAuthMode("register") },
                )

                if (state.authMode == "register") {
                    OutlinedTextField(
                        value = state.authForm.name,
                        onValueChange = { v -> vm.updateAuthForm { it.copy(name = v) } },
                        label = { Text("이름") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = state.authForm.age,
                        onValueChange = { v -> vm.updateAuthForm { it.copy(age = v.filter(Char::isDigit)) } },
                        label = { Text("나이 (7~19)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text("학교", style = MaterialTheme.typography.labelLarge)
                    SchoolLevelPicker(
                        selected = state.authForm.schoolLevel,
                        onSelect = { level -> vm.updateAuthForm { it.copy(schoolLevel = level, grade = "1") } },
                    )

                    OutlinedTextField(
                        value = state.authForm.grade,
                        onValueChange = { v -> vm.updateAuthForm { it.copy(grade = v.filter(Char::isDigit)) } },
                        label = { Text("학년") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = state.authForm.username,
                    onValueChange = { v -> vm.updateAuthForm { it.copy(username = v) } },
                    label = { Text("아이디") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = state.authForm.password,
                    onValueChange = { v -> vm.updateAuthForm { it.copy(password = v) } },
                    label = { Text("비밀번호") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (state.error.isNotBlank()) {
                    Text(
                        state.error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                Button(
                    onClick = { vm.submitAuth() },
                    enabled = !state.loading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  " + if (state.authMode == "login") "시작하기" else "계정 만들기")
                    }
                }
            }
        }
    }
}

@Composable
private fun SchoolLevelPicker(selected: String, onSelect: (String) -> Unit) {
    val options = listOf("elementary" to "초등학교", "middle" to "중학교", "high" to "고등학교")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (value, label) ->
            PickChip(
                label = label,
                selected = selected == value,
                onClick = { onSelect(value) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
