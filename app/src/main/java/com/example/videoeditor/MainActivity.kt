package com.example.videoeditor

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.videoeditor.ui.CrashReportScreen
import com.example.videoeditor.ui.editor.EditorWorkspaceScreen
import com.example.videoeditor.ui.gallery.GalleryScreen
import com.example.videoeditor.ui.home.HomeScreen
import com.example.videoeditor.ui.theme.VideoEditorTheme
import com.example.videoeditor.util.CrashLogger

private enum class Screen { Home, Pick, Editor, AddMore }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val container = (application as VideoEditorApp).container
        setContent {
            VideoEditorTheme {
                var crash by remember { mutableStateOf(CrashLogger.read(this@MainActivity)) }
                var screen by rememberSaveable { mutableStateOf(Screen.Home) }
                var editorHasContent by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(screen, container.selection.version) {
                    if (screen == Screen.Editor) {
                        val projectId = container.selection.openProjectId
                        editorHasContent = if (projectId != null) {
                            val project = container.projectRepository.load(projectId)?.project
                            project != null && (
                                project.clips.isNotEmpty() ||
                                    project.texts.isNotEmpty() ||
                                    project.stickers.isNotEmpty() ||
                                    project.music != null ||
                                    project.timelineTracks.any { it.clips.isNotEmpty() }
                                )
                        } else {
                            container.selection.videos.isNotEmpty()
                        }
                    }
                }
                val report = crash
                if (report != null) {
                    CrashReportScreen(report, onClose = {
                        CrashLogger.clear(this@MainActivity)
                        crash = null
                    })
                    return@VideoEditorTheme
                }
                when (screen) {
                    Screen.Home -> HomeScreen(
                        onNewProject = { screen = Screen.Pick },
                        onOpenProject = { id ->
                            container.selection.openProject(id)
                            screen = Screen.Editor
                        },
                    )
                    Screen.Pick -> {
                        BackHandler { screen = Screen.Home }
                        GalleryScreen(
                            title = "New project",
                            onContinue = { videos ->
                                container.selection.set(videos)
                                screen = Screen.Editor
                            },
                        )
                    }
                    Screen.Editor -> EditorWorkspaceScreen(
                        onBack = { screen = Screen.Home },
                        onAddClips = { screen = Screen.AddMore },
                        hasVideoClips = editorHasContent,
                    )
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
