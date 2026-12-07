package com.dinoe.clockwise.update

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Downloads the APK of a release into a directory the caller owns, usually the app cache.
 *
 * Nothing here touches Android, so the download is testable against MockWebServer on the JVM; the
 * cache directory is supplied by [UpdateInstaller]'s caller.
 */
class UpdateDownloader(
    private val client: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * Downloads [asset] into [destDir] and returns the file, or the [IOException] that failed it.
     *
     * The bytes land in a `.part` file that is only renamed once the response is complete, so a
     * failed or interrupted download never leaves a truncated APK that could be installed.
     *
     * @param onProgress receives the completion percentage, from 0 to 100, in non-decreasing order.
     */
    suspend fun download(
        asset: ReleaseAsset,
        destDir: File,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = withContext(ioDispatcher) {
        destDir.mkdirs()
        removeStaleDownloads(destDir)
        val destination = File(destDir, asset.name)
        val partial = File(destDir, asset.name + PARTIAL_SUFFIX)
        try {
            val request = Request.Builder()
                .url(asset.downloadUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            var reported = 0
            onProgress(reported)
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Downloading ${asset.name} failed with HTTP ${response.code}")
                }
                val expectedBytes = response.body.contentLength().takeIf { it > 0 }
                    ?: asset.size.takeIf { it > 0 }
                var written = 0L
                response.body.byteStream().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            written += read
                            val percent = if (expectedBytes != null) {
                                (written * 100 / expectedBytes).toInt()
                            } else {
                                reported
                            }
                            if (percent > reported) {
                                reported = percent.coerceAtMost(PROGRESS_COMPLETE)
                                onProgress(reported)
                            }
                        }
                    }
                }
            }
            if (!partial.renameTo(destination)) {
                throw IOException("Could not move ${asset.name} into place")
            }
            if (reported < PROGRESS_COMPLETE) {
                onProgress(PROGRESS_COMPLETE)
            }
            Result.success(destination)
        } catch (e: IOException) {
            partial.delete()
            Result.failure(e)
        }
    }

    /**
     * Clears APKs left by earlier downloads, so an outdated file can never be picked up instead of
     * the one this download produces. A `.part` file only survives when the process died mid-download.
     */
    private fun removeStaleDownloads(destDir: File) {
        destDir.listFiles().orEmpty().forEach { file ->
            if (file.name.endsWith(APK_EXTENSION) || file.name.endsWith(PARTIAL_SUFFIX)) {
                file.delete()
            }
        }
    }

    private companion object {
        const val USER_AGENT = "ClockWise-Android"
        const val BUFFER_SIZE = 8 * 1024
        const val PROGRESS_COMPLETE = 100
        const val APK_EXTENSION = ".apk"
        const val PARTIAL_SUFFIX = ".part"
    }
}
