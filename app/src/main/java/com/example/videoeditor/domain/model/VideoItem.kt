package com.example.videoeditor.domain.model

/**
 * A video found on the device. Pure Kotlin: no Android types, so the domain
 * layer stays easy to unit test. [uri] is a content:// URI stored as a String.
 */
data class VideoItem(
    val id: Long,
    val uri: String,
    val name: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
)
