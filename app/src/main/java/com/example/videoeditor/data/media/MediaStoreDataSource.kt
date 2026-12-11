package com.example.videoeditor.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.os.Build
import android.provider.MediaStore.Video.Media
import com.example.videoeditor.domain.model.VideoItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads videos from MediaStore. The query runs on [dispatcher] (IO by default),
 * never on the main thread. With Android 14 partial access, MediaStore returns
 * only the videos the user chose to share, so no special handling is needed here.
 */
class MediaStoreDataSource(
    private val resolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun queryVideos(): List<VideoItem> = withContext(dispatcher) {
        val collection = if (Build.VERSION.SDK_INT >= 29) {
            Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL)
        } else {
            Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            Media._ID, Media.DISPLAY_NAME, Media.DURATION,
            Media.SIZE, Media.WIDTH, Media.HEIGHT,
        )

        resolver.query(
            collection,
            projection,
            "${Media.DURATION} > 0",
            null,
            "${Media.DATE_ADDED} DESC",
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(Media._ID)
            val nameCol = c.getColumnIndexOrThrow(Media.DISPLAY_NAME)
            val durCol = c.getColumnIndexOrThrow(Media.DURATION)
            val sizeCol = c.getColumnIndexOrThrow(Media.SIZE)
            val wCol = c.getColumnIndexOrThrow(Media.WIDTH)
            val hCol = c.getColumnIndexOrThrow(Media.HEIGHT)

            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    add(
                        VideoItem(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id).toString(),
                            name = c.getString(nameCol) ?: "Video $id",
                            durationMs = c.getLong(durCol),
                            sizeBytes = c.getLong(sizeCol),
                            width = c.getInt(wCol),
                            height = c.getInt(hCol),
                        )
                    )
                }
            }
        } ?: emptyList()
    }
}
