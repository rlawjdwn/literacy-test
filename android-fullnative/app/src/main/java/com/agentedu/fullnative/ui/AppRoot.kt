package com.agentedu.fullnative.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AppRoot(vm: EduViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.authUrl) {
        state.authUrl?.let { url ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
            } catch (e: ActivityNotFoundException) {
                vm.reportBrowserError("브라우저 앱이 없습니다.")
            } catch (e: Exception) {
                vm.reportBrowserError(e.message ?: "알 수 없는 오류")
            } finally {
                vm.consumeAuthUrl()
            }
        }
    }
    when {
        state.bootstrapping -> Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        state.profile == null -> ProfileScreen(null, false, vm)
        state.editingProfile -> ProfileScreen(state.profile, true, vm)
        !state.connected -> ConnectionScreen(state, vm)
        else -> MainScaffold(state, vm)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(state: UiState, vm: EduViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.error) {
        if (state.error.isNotBlank()) {
            snackbar.showSnackbar(state.error)
            vm.clearError()
        }
    }
    val title = when (tab) { 0 -> "학습"; 1 -> "이론집"; 2 -> "기록"; else -> "설정" }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title) },
                navigationIcon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
                actions = { IconButton(onClick = { tab = 3 }) { Icon(Icons.Filled.Settings, contentDescription = "설정") } },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.MenuBook, null) }, label = { Text("학습") })
                NavigationBarItem(tab == 1, { tab = 1; vm.loadTheory() }, { Icon(Icons.Filled.Article, null) }, label = { Text("이론집") })
                NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Filled.History, null) }, label = { Text("기록") })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        Crossfade(tab, modifier = Modifier.padding(inner), label = "tab") {
            when (it) {
                0 -> StudyScreen(state, vm)
                1 -> TheoryScreen(state, vm)
                2 -> HistoryScreen(state)
                else -> SettingsScreen(state, vm, onDone = { tab = 0 })
            }
        }
    }
}
