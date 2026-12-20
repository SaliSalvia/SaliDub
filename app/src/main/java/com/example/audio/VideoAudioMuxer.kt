package com.example.audio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Native lossless video-copy + AAC audio muxer (equivalent to ffmpeg `-c:v copy -c:a aac`).
 * Runs with minimal memory overhead on Snapdragon 720G / Redmi Note 9S 4-6GB RAM.
 */
object VideoAudioMuxer {

    suspend fun muxVideoWithMasteredWav(
        sourceVideoPath: String,
        masterWavFile: File,
        outMp4File: File,
        onProgress: (Float, String) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        outMp4File.parentFile?.mkdirs()
        if (outMp4File.exists()) outMp4File.delete()

        val tempAacFile = File(outMp4File.parentFile, "temp_aac_${System.currentTimeMillis()}.m4a")
        try {
            onProgress(0.10f, "فشرده‌سازی صدا با کدک استودیویی AAC…")
            encodeWavToAacMp4(masterWavFile, tempAacFile) { p ->
                onProgress(0.10f + p * 0.45f, "فشرده‌سازی صدا با کدک استودیویی AAC…")
            }

            onProgress(0.58f, "ترکیب تصویر بدون افت کیفیت با صدای نهایی…")
            val videoExtractor = MediaExtractor()
            val audioExtractor = MediaExtractor()
            var muxer: MediaMuxer? = null

            try {
                videoExtractor.setDataSource(sourceVideoPath)
                var videoTrackIdx = -1
                var videoFormat: MediaFormat? = null
                var videoDurationUs = 0L
                for (i in 0 until videoExtractor.trackCount) {
                    val f = videoExtractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("video/")) {
                        videoTrackIdx = i
                        videoFormat = f
                        if (f.containsKey(MediaFormat.KEY_DURATION)) {
                            videoDurationUs = f.getLong(MediaFormat.KEY_DURATION)
                        }
                        break
                    }
                }
                if (videoTrackIdx < 0 || videoFormat == null) {
                    error("جریان تصویری در فایل ویدیوی اصلی پیدا نشد")
                }

                audioExtractor.setDataSource(tempAacFile.absolutePath)
                var audioTrackIdx = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until audioExtractor.trackCount) {
                    val f = audioExtractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        audioFormat = f
                        break
                    }
                }
                if (audioTrackIdx < 0 || audioFormat == null) {
                    error("خطا در آماده‌سازی جریان صوتی نهایی")
                }

                val rotation = readVideoRotation(sourceVideoPath)
                muxer = MediaMuxer(outMp4File.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                if (rotation != 0) muxer.setOrientationHint(rotation)

                val outVideoTrack = muxer.addTrack(videoFormat)
                val outAudioTrack = muxer.addTrack(audioFormat)
                muxer.start()

                val maxVideoInput = if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(1024 * 1024)
                } else {
                    1536 * 1024
                }
                val buffer = ByteBuffer.allocate(maxVideoInput.coerceAtMost(4 * 1024 * 1024))
                val info = MediaCodec.BufferInfo()

                // 1) Copy video stream losslessly (-c:v copy)
                videoExtractor.selectTrack(videoTrackIdx)
                while (true) {
                    buffer.clear()
                    val sampleSize = videoExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = videoExtractor.sampleTime.coerceAtLeast(0L)
                    info.flags = if ((videoExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(outVideoTrack, buffer, info)
                    if (videoDurationUs > 0L) {
                        val frac = (info.presentationTimeUs.toFloat() / videoDurationUs.toFloat()).coerceIn(0f, 1f)
                        onProgress(0.58f + frac * 0.25f, "کپی بی‌افت تصویر…")
                    }
                    videoExtractor.advance()
                }

                // 2) Copy newly encoded AAC dub track (clamped to video duration if available)
                audioExtractor.selectTrack(audioTrackIdx)
                while (true) {
                    buffer.clear()
                    val sampleSize = audioExtractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    val pts = audioExtractor.sampleTime.coerceAtLeast(0L)
                    if (videoDurationUs > 0L && pts > videoDurationUs + 100_000L) break
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = pts
                    info.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(outAudioTrack, buffer, info)
                    if (videoDurationUs > 0L) {
                        val frac = (pts.toFloat() / videoDurationUs.toFloat()).coerceIn(0f, 1f)
                        onProgress(0.83f + frac * 0.15f, "قراردادن صدای نهایی روی ویدیو…")
                    }
                    audioExtractor.advance()
                }

                onProgress(1f, "خروجی ویدیو آماده است")
                outMp4File
            } catch (t: Throwable) {
                // Never keep a half-written MP4 that would look like a valid export.
                runCatching { muxer?.release() }
                muxer = null
                runCatching { outMp4File.delete() }
                throw t
            } finally {
                runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
                runCatching { videoExtractor.release() }
                runCatching { audioExtractor.release() }
            }
        } finally {
            runCatching { tempAacFile.delete() }
        }
    }

    private fun encodeWavToAacMp4(
        wavFile: File,
        outAacMp4: File,
        onProgress: (Float) -> Unit,
    ) {
        val (offset, dataLen) = WavUtils.wavDataOffsetAndLength(wavFile)
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, AudioFormatSpec.SAMPLE_RATE, AudioFormatSpec.CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 160_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }

        val codec = MediaCodec.createEncoderByType(mime)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(outAacMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val readBuf = ByteArray(8192)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalBytesRead = 0L
            var totalSamplesFed = 0L

            FileInputStream(wavFile).use { input ->
                if (offset > 0L) input.skip(offset)
                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                inBuf.clear()
                                val maxRead = minOf(readBuf.size, inBuf.remaining())
                                val read = input.read(readBuf, 0, maxRead)
                                if (read <= 0) {
                                    codec.queueInputBuffer(
                                        inIdx,
                                        0,
                                        0,
                                        (totalSamplesFed * 1_000_000L) / AudioFormatSpec.SAMPLE_RATE,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                    )
                                    inputDone = true
                                } else {
                                    val usable = read - (read % 2)
                                    inBuf.put(readBuf, 0, usable)
                                    val ptsUs = (totalSamplesFed * 1_000_000L) / AudioFormatSpec.SAMPLE_RATE
                                    totalSamplesFed += usable / 2
                                    totalBytesRead += usable
                                    codec.queueInputBuffer(inIdx, 0, usable, ptsUs, 0)
                                    onProgress((totalBytesRead.toFloat() / dataLen.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            }
        }
    }

    private fun readVideoRotation(path: String): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (_: Throwable) {
            0
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun saveVideoToDeviceDocuments(context: Context, mp4File: File, displayName: String): Uri? =
        withContext(Dispatchers.IO) {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9آ-ی _-]"), "_").trim().ifBlank { "SalviaDub" } + ".mp4"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/SalviaDub")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
                try {
                    val stream = resolver.openOutputStream(uri) ?: error("امکان نوشتن در حافظهٔ دستگاه وجود ندارد")
                    stream.use { out ->
                        FileInputStream(mp4File).use { input -> input.copyTo(out, bufferSize = 32 * 1024) }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir, "SalviaDub").apply { mkdirs() }
                val dest = File(dir, safeName)
                mp4File.copyTo(dest, overwrite = true)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
            }
        }

    fun buildShareIntent(context: Context, mp4File: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", mp4File)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
