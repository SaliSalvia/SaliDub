package com.example.audio

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ImportedVideoInfo(
    val title: String,
    val localVideoPath: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val hasOriginalAudio: Boolean,
    val thumbnailPath: String?,
)

object VideoInspector {
    suspend fun importAndInspectVideo(context: Context, uri: Uri): ImportedVideoInfo =
        withContext(Dispatchers.IO) {
            val projectsDir = File(context.filesDir, "videos").apply { mkdirs() }
            val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
            val ts = System.currentTimeMillis()
            val displayName = resolveDisplayName(context, uri)
                ?.substringBeforeLast('.')
                ?.take(42)
                ?.ifBlank { null }
                ?: "ویدیو $ts"

            val videoFile = File(projectsDir, "video_$ts.mp4")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(videoFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: error("خطا در خواندن فایل ویدیو")

                if (!detectVideoTrack(videoFile.absolutePath)) {
                    error("این فایل جریان تصویری قابل پشتیبانی ندارد")
                }

                var durationMs = 0L
                var width = 0
                var height = 0
                var rotation = 0
                var thumbPath: String? = null

                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(videoFile.absolutePath)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    // Portrait phone recordings report unrotated dimensions; swap them so the
                    // preview aspect ratio matches what the player shows.
                    if (rotation == 90 || rotation == 270) {
                        val tmp = width
                        width = height
                        height = tmp
                    }
                    val frameTimeUs = (durationMs.coerceAtLeast(1000L) / 4L) * 1000L
                    val frame = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L)
                    if (frame != null) {
                        val scaledW = 480
                        val ratio = frame.height.toFloat() / frame.width.coerceAtLeast(1).toFloat()
                        val scaledH = (scaledW * ratio).toInt().coerceAtLeast(180)
                        val scaled = Bitmap.createScaledBitmap(frame, scaledW, scaledH, true)
                        val thumbFile = File(thumbsDir, "thumb_$ts.jpg")
                        FileOutputStream(thumbFile).use { out ->
                            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                        }
                        thumbPath = thumbFile.absolutePath
                        if (scaled !== frame) scaled.recycle()
                        frame.recycle()
                    }
                } catch (_: Throwable) {
                    // Keep defaults if metadata retrieval fails on rare containers
                } finally {
                    runCatching { retriever.release() }
                }

                val hasAudio = detectAudioTrack(videoFile.absolutePath)

                ImportedVideoInfo(
                    title = displayName,
                    localVideoPath = videoFile.absolutePath,
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    hasOriginalAudio = hasAudio,
                    thumbnailPath = thumbPath,
                )
            } catch (t: Throwable) {
                // Do not leave orphaned copies behind when an import is rejected.
                runCatching { videoFile.delete() }
                throw t
            }
        }

    fun detectAudioTrack(path: String): Boolean = hasTrack(path) { it.startsWith("audio/") }

    fun detectVideoTrack(path: String): Boolean = hasTrack(path) { it.startsWith("video/") }

    private fun hasTrack(path: String, predicate: (String) -> Boolean): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (predicate(mime)) return true
            }
            false
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
