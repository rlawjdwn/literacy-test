package com.agentedu.fullnative

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import com.agentedu.fullnative.ui.AppRoot
import com.agentedu.fullnative.ui.EduViewModel
import com.agentedu.fullnative.ui.theme.FullNativeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FullNativeTheme {
                val container = remember { AppContainer(applicationContext) }
                val vm: EduViewModel = viewModel(factory = EduViewModel.factory(container))
                AppRoot(vm)
            }
        }
    }
}
