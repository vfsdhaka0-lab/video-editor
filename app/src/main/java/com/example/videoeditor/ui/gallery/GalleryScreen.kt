package com.example.videoeditor.ui.gallery

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.videoeditor.domain.model.VideoItem
import com.example.videoeditor.ui.common.formatDuration
import com.example.videoeditor.ui.permissions.MediaAccess
import com.example.videoeditor.ui.permissions.MediaPermissions

/** Stateful entry point: owns permission state and talks to the ViewModel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    onContinue: (List<VideoItem>) -> Unit,
    title: String = "Add videos",
    viewModel: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(MediaPermissions.currentAccess(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        access = MediaPermissions.currentAccess(context)
        if (access != MediaAccess.None) viewModel.load()
    }

    // Re-check on every resume: the user may have changed access in system settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        access = MediaPermissions.currentAccess(context)
        if (access != MediaAccess.None) viewModel.load()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(title) }) },
        bottomBar = {
            if (state.selectedIds.isNotEmpty()) {
                SelectionBar(
                    count = state.selectedIds.size,
                    onClear = viewModel::clearSelection,
                    onContinue = {
                        onContinue(viewModel.selectedVideos())
                        viewModel.clearSelection()
                    },
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                access == MediaAccess.None -> PermissionPrompt(
                    onGrant = { permissionLauncher.launch(MediaPermissions.required()) },
                    onOpenSettings = { openAppSettings(context) },
                )
                state.isLoading && state.videos.isEmpty() ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null -> CenteredMessage(state.error!!)
                state.videos.isEmpty() -> CenteredMessage("No videos found on this device.")
                else -> Column {
                    if (access == MediaAccess.Partial) {
                        PartialAccessBanner(
                            onManage = { permissionLauncher.launch(MediaPermissions.required()) },
                        )
                    }
                    VideoGrid(
                        videos = state.videos,
                        selectedIds = state.selectedIds,
                        onToggle = viewModel::toggleSelection,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoGrid(
    videos: List<VideoItem>,
    selectedIds: List<Long>,
    onToggle: (Long) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(videos, key = { it.id }) { video ->
            VideoCell(
                video = video,
                selectionIndex = selectedIds.indexOf(video.id),
                onClick = { onToggle(video.id) },
            )
        }
    }
}

@Composable
private fun VideoCell(video: VideoItem, selectionIndex: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    val selected = selectionIndex >= 0
    Box(
        Modifier
            .aspectRatio(1f)
            .clickable(onClick = onClick)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary) else Modifier)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(video.uri)
                .videoFrameMillis(1000)
                .build(),
            contentDescription = video.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Text(
            text = formatDuration(video.durationMs),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f), CircleShape)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.4f)
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Text(
                    "${selectionIndex + 1}",
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun SelectionBar(count: Int, onClear: () -> Unit, onContinue: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("$count selected", Modifier.weight(1f))
            OutlinedButton(onClick = onClear) { Text("Clear") }
            Button(onClick = onContinue) { Text("Add ($count)") }
        }
    }
}

@Composable
private fun PermissionPrompt(onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Allow access to your videos so you can pick clips to edit.",
            textAlign = TextAlign.Center,
        )
        Button(onClick = onGrant, modifier = Modifier.padding(top = 16.dp)) { Text("Allow access") }
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 8.dp)) {
            Text("Open app settings")
        }
    }
}

@Composable
private fun PartialAccessBanner(onManage: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Showing only the videos you shared.", Modifier.weight(1f), fontSize = 13.sp)
            OutlinedButton(onClick = onManage) { Text("Manage") }
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center)
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}
