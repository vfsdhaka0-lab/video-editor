package com.example.videoeditor

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import com.example.videoeditor.ui.CrashReportScreen
import com.example.videoeditor.ui.editor.EditorScreen
import com.example.videoeditor.ui.gallery.GalleryScreen
import com.example.videoeditor.ui.theme.VideoEditorTheme
import com.example.videoeditor.util.CrashLogger

private enum class Screen { Gallery, Editor, AddMore }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The theme is always dark, so always use light system-bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val container = (application as VideoEditorApp).container
        setContent {
            VideoEditorTheme {
                var crash by remember { mutableStateOf(CrashLogger.read(this@MainActivity)) }
                var screen by rememberSaveable { mutableStateOf(Screen.Gallery) }
                val report = crash
                if (report != null) {
                    CrashReportScreen(report, onClose = {
                        CrashLogger.clear(this@MainActivity)
                        crash = null
                    })
                    return@VideoEditorTheme
                }
                when (screen) {
                    Screen.Gallery -> GalleryScreen(
                        title = "Add videos",
                        onContinue = { videos ->
                            container.selection.set(videos)
                            screen = Screen.Editor
                        },
                    )
                    Screen.Editor -> {
                        BackHandler { screen = Screen.Gallery }
                        EditorScreen(
                            onBack = { screen = Screen.Gallery },
                            onAddClips = { screen = Screen.AddMore },
                        )
                    }
                    Screen.AddMore -> {
                        BackHandler { screen = Screen.Editor }
                        GalleryScreen(
                            title = "Add clips",
                            onContinue = { videos ->
                                container.selection.queueAppend(videos)
                                screen = Screen.Editor
                            },
                        )
                    }
                }
            }
        }
    }
}
