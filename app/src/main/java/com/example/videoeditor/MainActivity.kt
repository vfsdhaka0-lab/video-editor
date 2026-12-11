package com.example.videoeditor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.videoeditor.ui.editor.EditorScreen
import com.example.videoeditor.ui.gallery.GalleryScreen
import com.example.videoeditor.ui.theme.VideoEditorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as VideoEditorApp).container
        setContent {
            VideoEditorTheme {
                var showEditor by rememberSaveable { mutableStateOf(false) }
                if (showEditor) {
                    BackHandler { showEditor = false }
                    EditorScreen(onBack = { showEditor = false })
                } else {
                    GalleryScreen(
                        onContinue = { videos ->
                            container.selection.set(videos)
                            showEditor = true
                        },
                    )
                }
            }
        }
    }
}
