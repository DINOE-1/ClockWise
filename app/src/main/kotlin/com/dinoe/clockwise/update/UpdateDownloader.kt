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
 * Trust boundary: this layer assumes the release metadata came from GitHub over HTTPS and fetches
 * the asset URL from that metadata over OkHttp's default HTTPS trust (system CA store). It checks
 * that the request succeeded and that the received byte count matches both the HTTP Content-Length
 * (when known) and the release asset size (when declared), but it does not verify a checksum or a
 * signature: GitHub releases publish no separate hash. The package-name and signer-certificate pin
 * belongs to [ApkVerifier], which [UpdateViewModel] runs before installation.
 *
 * Nothing here touches Android, so the download is testable against MockWebServer on the JVM; the
 * cache directory is supplied by the caller in [UpdateViewModel].
 */
class UpdateDownloader(
    private val client: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * Downloads [asset] into [destDir] and returns the file, or the [IOException] that failed it.
     *
     * The bytes land in a `.part` file that is only renamed once the response is complete and
     * its size verified: a CDN error or truncated transfer whose byte count differs from the HTTP
     * Content-Length (when positive) or from [ReleaseAsset.size] (when positive) throws
     * [IOException], deletes the partial file and returns a failure. A failed or interrupted
     * download therefore never leaves a truncated APK that could be installed. No checksum or
     * signature check happens here; see [ApkVerifier].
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
                val contentLength = response.body.contentLength()
                val expectedBytes = contentLength.takeIf { it > 0 }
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
                if (contentLength > 0 && written != contentLength) {
                    throw IOException(
                        "Downloading ${asset.name} wrote $written bytes, " +
                            "expected Content-Length $contentLength",
                    )
                }
                if (asset.size > 0 && written != asset.size) {
                    throw IOException(
                        "Downloading ${asset.name} wrote $written bytes, " +
                            "asset declares ${asset.size}",
                    )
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
