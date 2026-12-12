package com.example.videoeditor.domain.repository

import com.example.videoeditor.domain.model.EditProject
import com.example.videoeditor.domain.model.ProjectSummary
import com.example.videoeditor.domain.model.SavedProject

interface ProjectRepository {
    suspend fun save(id: String, name: String, project: EditProject)
    suspend fun load(id: String): SavedProject?
    suspend fun list(): List<ProjectSummary>
    suspend fun rename(id: String, name: String)
    suspend fun delete(id: String)
}
