package com.example.videoeditor.domain.model

/** A project as stored on disk. */
data class SavedProject(
    val id: String,
    val name: String,
    val updatedAt: Long,
    val project: EditProject,
)

/** What the home screen shows for each saved project. */
data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAt: Long,
    val durationMs: Long,
    val clipCount: Int,
    val thumbnailUri: String?,
    val thumbnailMs: Long,
)
