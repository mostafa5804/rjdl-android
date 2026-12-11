package com.example.service

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.LibraryRepository
import com.example.data.MusicRepository
import com.example.data.model.AudioQuality
import com.example.data.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ActiveDownloadState(
    val isRunning: Boolean = false,
    val isZip: Boolean = false,
    val title: String = "",
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val progressFraction: Float = 0f
)

class DownloadEngine(
    context: Context,
    private val libraryRepository: LibraryRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(ActiveDownloadState())
    val state: StateFlow<ActiveDownloadState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var currentJob: Job? = null

    fun downloadSingleTrack(track: Track, quality: AudioQuality) {
        if (_state.value.isRunning) {
            _messages.tryEmit("یک دانلود دیگر در حال انجام است")
            return
        }
        currentJob = scope.launch {
            _state.value = ActiveDownloadState(
                isRunning = true,
                isZip = false,
                title = track.title,
                completedCount = 0,
                totalCount = 1,
                progressFraction = 0f
            )
            try {
                val resolvedTrack = ensureStreamUrls(track)
                val rawUrl = resolvedTrack.preferredRawStreamUrl(quality)
                val downloadUrl = MusicRepository.proxyUrl(rawUrl)
                val safeFileName = sanitizeFileName("${resolvedTrack.artist} - ${resolvedTrack.title} (${quality.kbps}kbps).mp3")

                val savedUri = streamUrlToStorage(
                    url = downloadUrl,
                    fileName = safeFileName,
                    mimeType = "audio/mpeg",
                    onProgress = { fraction ->
                        _state.value = _state.value.copy(progressFraction = fraction)
                    }
                )

                if (savedUri != null) {
                    libraryRepository.saveDownloadRecord(resolvedTrack, savedUri.toString(), quality.kbps)
                    _messages.tryEmit("دانلود «${resolvedTrack.title}» تکمیل شد و آماده پخش آفلاین است")
                } else {
                    _messages.tryEmit("خطا در ذخیره فایل روی دستگاه")
                }
            } catch (_: CancellationException) {
                _messages.tryEmit("دانلود لغو شد")
            } catch (_: Exception) {
                _messages.tryEmit("خطا در دریافت فایل صوتی")
            } finally {
                _state.value = ActiveDownloadState()
            }
        }
    }

    fun downloadBatchZip(tracks: List<Track>, quality: AudioQuality) {
        if (tracks.isEmpty()) {
            _messages.tryEmit("هیچ قطعه‌ای انتخاب نشده است")
            return
        }
        if (_state.value.isRunning) {
            _messages.tryEmit("یک دانلود دیگر در حال انجام است")
            return
        }
        currentJob = scope.launch {
            _state.value = ActiveDownloadState(
                isRunning = true,
                isZip = true,
                title = "بسته فشرده ZIP (${tracks.size} قطعه)",
                completedCount = 0,
                totalCount = tracks.size,
                progressFraction = 0f
            )

            val zipName = sanitizeFileName("RJ_DL_Collection_${System.currentTimeMillis()}.zip")
            var createdUri: Uri? = null
            var tempFallbackFile: File? = null
            var addedCount = 0

            try {
                val outputStream: OutputStream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, zipName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/RJ_DL")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = appContext.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Cannot create ZIP file in MediaStore")
                    createdUri = uri
                    appContext.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Cannot open OutputStream")
                } else {
                    val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "RJ_DL")
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, zipName)
                    tempFallbackFile = file
                    FileOutputStream(file)
                }

                ZipOutputStream(outputStream.buffered()).use { zos ->
                    val usedNames = HashSet<String>()
                    tracks.forEachIndexed { index, track ->
                        if (!isActive) throw CancellationException()
                        _state.value = _state.value.copy(
                            title = track.title,
                            completedCount = index,
                            progressFraction = index.toFloat() / tracks.size.coerceAtLeast(1)
                        )
                        try {
                            val resolved = ensureStreamUrls(track)
                            val url = MusicRepository.proxyUrl(resolved.preferredRawStreamUrl(quality))
                            val req = Request.Builder().url(url).header("User-Agent", "RJDL-Android/1.4").build()
                            MusicRepository.httpClient.newCall(req).execute().use { res ->
                                if (res.isSuccessful) {
                                    val body = res.body ?: return@use
                                    var entryName = sanitizeFileName("${resolved.artist} - ${resolved.title}.mp3")
                                    if (!usedNames.add(entryName)) {
                                        entryName = sanitizeFileName("${index + 1}_$entryName")
                                    }
                                    zos.putNextEntry(ZipEntry(entryName))
                                    body.byteStream().use { input ->
                                        val buffer = ByteArray(16 * 1024)
                                        var read = input.read(buffer)
                                        while (read != -1 && isActive) {
                                            zos.write(buffer, 0, read)
                                            read = input.read(buffer)
                                        }
                                    }
                                    zos.closeEntry()
                                    addedCount++
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Continue packaging remaining items
                        }
                        _state.value = _state.value.copy(
                            completedCount = index + 1,
                            progressFraction = (index + 1).toFloat() / tracks.size.coerceAtLeast(1)
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && createdUri != null) {
                    val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    appContext.contentResolver.update(createdUri, doneValues, null, null)
                }

                if (addedCount > 0) {
                    _messages.tryEmit("فایل ZIP با $addedCount قطعه در پوشه Downloads/RJ_DL ذخیره شد")
                } else {
                    cleanupPartial(createdUri, tempFallbackFile)
                    _messages.tryEmit("هیچ قطعه‌ای برای فشرده‌سازی دریافت نشد")
                }
            } catch (_: CancellationException) {
                cleanupPartial(createdUri, tempFallbackFile)
                _messages.tryEmit("دانلود گروهی ZIP لغو شد")
            } catch (_: Exception) {
                cleanupPartial(createdUri, tempFallbackFile)
                _messages.tryEmit("خطا در ساخت فایل فشرده ZIP")
            } finally {
                _state.value = ActiveDownloadState()
            }
        }
    }

    fun cancelActiveDownload() {
        currentJob?.cancel()
        currentJob = null
    }

    private suspend fun ensureStreamUrls(track: Track): Track {
        if (track.hqUrl.isNotBlank() || track.lqUrl.isNotBlank()) return track
        val detailed = MusicRepository.fetchTrackDetails(track.id, track.isPodcast)
        return if (detailed != null) {
            track.copy(
                hqUrl = detailed.hqUrl.ifBlank { track.hqUrl },
                lqUrl = detailed.lqUrl.ifBlank { track.lqUrl },
                coverUrl = track.coverUrl.ifBlank { detailed.coverUrl },
                lyric = track.lyric.ifBlank { detailed.lyric }
            )
        } else {
            track
        }
    }

    private suspend fun streamUrlToStorage(
        url: String,
        fileName: String,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Uri? {
        val req = Request.Builder().url(url).header("User-Agent", "RJDL-Android/1.4").build()
        MusicRepository.httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body ?: return null
            val totalBytes = body.contentLength()

            var createdUri: Uri? = null
            var targetFile: File? = null

            try {
                val outStream: OutputStream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/RJ_DL")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = appContext.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return null
                    createdUri = uri
                    appContext.contentResolver.openOutputStream(uri) ?: return null
                } else {
                    val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "RJ_DL")
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, fileName)
                    targetFile = file
                    FileOutputStream(file)
                }

                outStream.buffered().use { output ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var read = input.read(buffer)
                        while (read != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, 1f))
                            }
                            read = input.read(buffer)
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && createdUri != null) {
                    val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    appContext.contentResolver.update(createdUri, doneValues, null, null)
                    return createdUri
                }
                return targetFile?.let { Uri.fromFile(it) }
            } catch (e: Exception) {
                cleanupPartial(createdUri, targetFile)
                throw e
            }
        }
    }

    private fun cleanupPartial(uri: Uri?, file: File?) {
        try {
            if (uri != null) appContext.contentResolver.delete(uri, null, null)
        } catch (_: Exception) {
        }
        try {
            if (file != null && file.exists()) file.delete()
        } catch (_: Exception) {
        }
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120)
    }
}
