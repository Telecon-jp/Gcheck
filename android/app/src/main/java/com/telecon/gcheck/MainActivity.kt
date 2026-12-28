package com.telecon.gcheck

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.telecon.gcheck.ui.GcheckApp
import com.telecon.gcheck.ui.theme.GcheckTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF0F172A.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF0F172A.toInt())
        )
        setContent {
            GcheckTheme {
                GcheckApp()
            }
        }
    }
}
