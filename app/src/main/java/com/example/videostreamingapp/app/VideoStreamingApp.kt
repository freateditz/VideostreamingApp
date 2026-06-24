package com.example.videostreamingapp.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.videostreamingapp.navigation.AppNavGraph
import com.example.videostreamingapp.ui.theme.VideoStreamingappTheme

@Composable
fun VideoStreamingApp() {
    VideoStreamingappTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            AppNavGraph()
        }
    }
}
