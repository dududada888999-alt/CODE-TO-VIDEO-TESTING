package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.engine.OffscreenWebViewHost
import com.example.firebase.configureAppCheck
import com.example.ui.StudioApp
import com.example.ui.theme.Code2VideoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            Code2VideoTheme {
                StudioApp()
            }
        }
        window.decorView.post {
            OffscreenWebViewHost.attachToActivity(this)
        }
    }
}
