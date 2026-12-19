package com.example.gymlog

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.gymlog.ui.GymLogApp
import com.example.gymlog.ui.theme.GymLogTheme
import com.example.gymlog.ui.viewmodel.DiaryViewModel

class MainActivity : ComponentActivity() {
    private val diaryVm: DiaryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            GymLogTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    GymLogApp()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        diaryVm.startStepTracking()
    }

    override fun onStop() {
        super.onStop()
        diaryVm.stopStepTracking()
    }
}
