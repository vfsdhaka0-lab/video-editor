package com.example.videoeditor

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.videoeditor.ui.gallery.GalleryScreen
import com.example.videoeditor.ui.theme.VideoEditorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VideoEditorTheme {
                GalleryScreen(
                    // Feature 2 will navigate to the timeline editor here.
                    onContinue = { videos -> Log.d("Gallery", "Selected ${videos.size} videos") },
                )
            }
        }
    }
}
