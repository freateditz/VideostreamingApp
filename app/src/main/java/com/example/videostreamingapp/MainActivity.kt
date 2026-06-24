package com.example.videostreamingapp

import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.videostreamingapp.app.VideoStreamingApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VideoStreamingApp()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // configChanges keeps the Activity alive across rotation; re-apply
        // edge-to-edge so system-bar insets stay correct after orientation flips.
        enableEdgeToEdge()
        Log.d("MainActivity", "onConfigurationChanged orientation=${newConfig.orientation}")
    }
}