package com.switz.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.switz.admin.ui.AdminApp
import com.switz.admin.ui.theme.AdminTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AdminApplication).container
        setContent {
            AdminTheme {
                AdminApp(container = container, activity = this@MainActivity)
            }
        }
    }
}
