package com.example.videoeditor.data.repository

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.videoeditor.domain.model.SavedVideo
import com.example.videoeditor.domain.repository.ExportRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ExportRepositoryImpl(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ExportRepository {

    override suspend fun saveToGallery(path: String): SavedVideo = withContext(dispatcher) {
        val src = File(path)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "VideoEditor_$stamp.mp4"
        try {
            if (Build.VERSION.SDK_INT >= 29) saveWithMediaStore(src, name)
            else saveToAppMoviesDir(src, name)
        } finally {
            src.delete()
        }
    }

    /** Android 10+: no storage permission needed to add to Movies/ via MediaStore. */
    private fun saveWithMediaStore(src: File, name: String): SavedVideo {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/VideoEditor")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: error("Could not create gallery entry")
        try {
            val out = resolver.openOutputStream(uri) ?: error("Could not open gallery file")
            out.use { o -> src.inputStream().use { it.copyTo(o) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return SavedVideo(uri.toString(), "Movies/VideoEditor/$name")
    }

    /** Android 8 to 9: avoids needing WRITE_EXTERNAL_STORAGE by using the app's own Movies folder. */
    private fun saveToAppMoviesDir(src: File, name: String): SavedVideo {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val dest = File(dir, name)
        src.copyTo(dest, overwrite = true)
        return SavedVideo(null, dest.absolutePath)
    }
}
