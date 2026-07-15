package com.agentedu.nativeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.agentedu.nativeapp.ui.AppRoot
import com.agentedu.nativeapp.ui.EduViewModel
import com.agentedu.nativeapp.ui.theme.EduTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EduTheme {
                val vm: EduViewModel = viewModel()
                AppRoot(vm)
            }
        }
    }
}
