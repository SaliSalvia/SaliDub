package com.example.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

object ModelPackDownloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun downloadModelPack(
        url: String,
        targetFile: File,
        onProgress: (Float, Long, Long) -> Unit,
    ): Result<Long> = withContext(Dispatchers.IO) {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.part")
        try {
            if (!url.startsWith("https://")) {
                return@withContext Result.failure(IllegalArgumentException("آدرس دانلود باید با https:// شروع شود."))
            }
            targetFile.parentFile?.mkdirs()
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("خطای سرور (${resp.code}) هنگام دریافت بسته."))
                }
                val body = resp.body ?: return@withContext Result.failure(IllegalStateException("پاسخ خالی از سرور"))
                val total = body.contentLength()
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val prog = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
                            onProgress(prog, downloaded, total)
                        }
                    }
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                Result.success(downloaded)
            }
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            Result.failure(t)
        }
    }
}
