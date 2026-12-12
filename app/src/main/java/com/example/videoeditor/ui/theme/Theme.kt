package com.example.videoeditor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Always dark, like most video editors: the footage stays the brightest thing on screen. */
private val EditorColors = darkColorScheme(
    primary = Color(0xFF25F4EE),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF173B3A),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFFE2C55),
    secondaryContainer = Color(0xFF26262A),
    onSecondaryContainer = Color.White,
    background = Color(0xFF0B0B0D),
    onBackground = Color.White,
    surface = Color(0xFF161618),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF26262A),
    onSurfaceVariant = Color(0xFFB5B5BC),
    outline = Color(0xFF55555A),
)

@Composable
fun VideoEditorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = EditorColors, content = content)
}
