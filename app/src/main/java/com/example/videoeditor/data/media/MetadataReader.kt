package com.example.videoeditor.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.videoeditor.domain.model.VideoItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Reads file metadata on a background dispatcher. */
class MetadataReader(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** MediaStore sizes ignore rotation on some devices; this returns display-oriented size. */
    suspend fun resolve(video: VideoItem): VideoItem = withContext(dispatcher) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, Uri.parse(video.uri))
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: video.width
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: video.height
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: video.durationMs
            val swap = rot == 90 || rot == 270
            video.copy(
                width = if (swap) h else w,
                height = if (swap) w else h,
                durationMs = if (dur > 0) dur else video.durationMs,
            )
        } catch (e: Exception) {
            video
        } finally {
            r.release()
        }
    }

    /** Cheap check that the file can still be opened. */
    suspend fun isAvailable(uri: String): Boolean = withContext(dispatcher) {
        try {
            context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
        } catch (e: Exception) {
            false
        }
    }

    suspend fun displayName(uri: String): String = withContext(dispatcher) {
        try {
            context.contentResolver.query(
                Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        } ?: "Audio track"
    }

    suspend fun audioDuration(uri: String): Long = withContext(dispatcher) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, Uri.parse(uri))
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            r.release()
        }
    }

    suspend fun readText(uri: String): String = withContext(dispatcher) {
        context.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
            input.readBytes().take(2_000_000).toByteArray().decodeToString()
        } ?: ""
    }

    suspend fun importSticker(uri: String): String? = withContext(dispatcher) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
            val bitmap = resolver.openInputStream(Uri.parse(uri))?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@withContext null
            val dir = File(context.filesDir, "stickers").apply { mkdirs() }
            val file = File(dir, "${UUID.randomUUID()}.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            Uri.fromFile(file).toString()
        } catch (e: Exception) {
            null
        }
    }
}
