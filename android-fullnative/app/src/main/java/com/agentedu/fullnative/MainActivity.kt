package com.agentedu.fullnative

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.agentedu.fullnative.ui.LoginTestScreen
import com.agentedu.fullnative.ui.LoginTestViewModel
import com.agentedu.fullnative.ui.theme.FullNativeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FullNativeTheme {
                val vm: LoginTestViewModel = viewModel()
                LoginTestScreen(vm)
            }
        }
    }
}
