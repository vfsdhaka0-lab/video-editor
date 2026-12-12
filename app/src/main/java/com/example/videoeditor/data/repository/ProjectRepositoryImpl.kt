package com.example.videoeditor.data.repository

import android.content.Context
import com.example.videoeditor.data.project.ProjectJson
import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ProjectSummary
import com.example.videoeditor.domain.model.SavedProject
import com.example.videoeditor.domain.repository.ProjectRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Stores each project as one JSON file in the app's private storage. Runs on IO. */
class ProjectRepositoryImpl(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ProjectRepository {

    private fun dir(): File = File(context.filesDir, "projects").apply { mkdirs() }

    override suspend fun save(id: String, name: String, project: EditProject) = withContext(dispatcher) {
        val json = ProjectJson.encode(SavedProject(id, name, System.currentTimeMillis(), project))
        // Write to a temp file first so a crash mid-save never corrupts the project.
        val tmp = File(dir(), "$id.json.tmp")
        tmp.writeText(json)
        tmp.renameTo(File(dir(), "$id.json"))
        Unit
    }

    override suspend fun load(id: String): SavedProject? = withContext(dispatcher) {
        readFile(File(dir(), "$id.json"))
    }

    override suspend fun list(): List<ProjectSummary> = withContext(dispatcher) {
        dir().listFiles { f -> f.extension == "json" }
            ?.mapNotNull { readFile(it) }
            ?.sortedByDescending { it.updatedAt }
            ?.map { s ->
                val first = s.project.clips.firstOrNull()
                ProjectSummary(
                    id = s.id,
                    name = s.name,
                    updatedAt = s.updatedAt,
                    durationMs = s.project.totalDurationMs,
                    clipCount = s.project.clips.size,
                    thumbnailUri = first?.uri,
                    thumbnailMs = first?.trimStartMs ?: 0L,
                )
            }
            ?: emptyList()
    }

    override suspend fun rename(id: String, name: String) {
        val saved = load(id) ?: return
        save(id, name, saved.project)
    }

    override suspend fun delete(id: String): Unit = withContext(dispatcher) {
        File(dir(), "$id.json").delete()
        Unit
    }

    private fun readFile(f: File): SavedProject? =
        try {
            ProjectJson.decode(f.readText())
        } catch (e: Exception) {
            null
        }
}
