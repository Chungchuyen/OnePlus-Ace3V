package net.rainview.colortweaks.download

import android.app.NotificationChannel
import android.content.ClipData
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.app.DownloadManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.quicktoolbox.kt.ActivityLog
import com.quicktoolbox.kt.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.nio.ByteBuffer
import android.system.Os
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

object DownloadHttp {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }
}

private class PauseDownloadException(val reason: String) : Exception(reason)
private class CancelDownloadException : Exception("cancelled")
private class RangeUnsupportedException : Exception("range_unsupported")

object DownloadEngine {
    const val EXTRA_OPEN_DOWNLOADS = "ct_open_downloads"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pauseRequests = ConcurrentHashMap.newKeySet<String>()
    private val cancelRequests = ConcurrentHashMap.newKeySet<String>()
    private val activeCalls = ConcurrentHashMap<String, MutableSet<Call>>()
    private val queueMutex = Mutex()

    @Volatile
    private var activeTaskId: String = ""

    @Volatile
    private var activeJob: Job? = null

    private val _speeds = MutableStateFlow<Map<String, Long>>(emptyMap())
    val speeds: StateFlow<Map<String, Long>> = _speeds.asStateFlow()

    internal fun setExternalSpeed(taskId: String, speedBytesPerSecond: Long) {
        _speeds.value = if (speedBytesPerSecond > 0) {
            _speeds.value + (taskId to speedBytesPerSecond)
        } else {
            _speeds.value - taskId
        }
    }

    fun enqueue(
        context: Context,
        url: String,
        fileName: String = "",
        trackedId: String = "",
        trackedAssetKey: String = "",
        sourceLabel: String = "",
        expectedSha256: String = "",
    ): DownloadTask {
        val appContext = context.applicationContext
        DownloadStore.init(appContext)
        val cleanUrl = extractUrl(url) ?: url.trim()
        DownloadStore.tasks.value.firstOrNull { existing ->
            existing.kind == DownloadKind.DIRECT &&
                existing.status != DownloadStatus.COMPLETED &&
                existing.url == cleanUrl &&
                (trackedId.isBlank() || existing.trackedId == trackedId)
        }?.let { existing ->
            if (existing.status == DownloadStatus.QUEUED && !startService(appContext)) {
                DownloadStore.updateTask(existing.id) {
                    it.status = DownloadStatus.PAUSED
                    it.error = "service_start_failed"
                }
            }
            return DownloadStore.task(existing.id) ?: existing
        }
        if (VideoEngineClient.isUnsupportedVideoPageUrl(cleanUrl)) {
            val failed = DownloadTask(
                url = cleanUrl,
                fileName = sanitizeFileName(fileName),
                status = DownloadStatus.FAILED,
                error = "unsupported_url",
                sourceLabel = sourceLabel,
                trackedId = trackedId,
                trackedAssetKey = trackedAssetKey,
            )
            DownloadStore.addTask(failed)
            return failed
        }
        val task = DownloadTask(
            url = cleanUrl,
            fileName = sanitizeFileName(fileName),
            trackedId = trackedId,
            trackedAssetKey = trackedAssetKey,
            sourceLabel = sourceLabel,
            expectedSha256 = expectedSha256.trim().lowercase(Locale.ROOT),
        )
        DownloadStore.addTask(task)
        if (!startService(appContext)) {
            DownloadStore.updateTask(task.id) {
                it.status = DownloadStatus.PAUSED
                it.error = "service_start_failed"
            }
        }
        return DownloadStore.task(task.id) ?: task
    }

    fun resume(context: Context, taskId: String) {
        val appContext = context.applicationContext
        DownloadStore.init(appContext)
        if (DownloadStore.task(taskId)?.kind == DownloadKind.VIDEO) {
            VideoEngineClient.resume(appContext, taskId)
            return
        }
        pauseRequests.remove(taskId)
        cancelRequests.remove(taskId)
        DownloadStore.updateTask(taskId) {
            it.status = DownloadStatus.QUEUED
            it.error = ""
            it.note = ""
        }
        if (!startService(appContext)) {
            DownloadStore.updateTask(taskId) {
                it.status = DownloadStatus.PAUSED
                it.error = "service_start_failed"
            }
        }
    }

    fun pause(taskId: String) {
        val task = DownloadStore.task(taskId) ?: return
        if (task.kind == DownloadKind.VIDEO) {
            VideoEngineClient.pause(taskId)
            return
        }
        if (task.status == DownloadStatus.QUEUED) {
            DownloadStore.updateTask(taskId) {
                it.status = DownloadStatus.PAUSED
                it.error = "paused"
            }
            return
        }
        if (task.status == DownloadStatus.RUNNING) {
            pauseRequests += taskId
            activeCalls[taskId]?.forEach { it.cancel() }
            if (activeTaskId == taskId) activeJob?.cancel()
        }
    }

    fun cancel(context: Context, taskId: String) {
        val appContext = context.applicationContext
        val task = DownloadStore.task(taskId) ?: return
        if (task.kind == DownloadKind.VIDEO && task.status != DownloadStatus.COMPLETED) {
            VideoEngineClient.cancel(appContext, taskId, removeTask = true)
            return
        }
        if (task.status == DownloadStatus.RUNNING && activeTaskId == taskId) {
            cancelRequests += taskId
            pauseRequests.remove(taskId)
            activeCalls[taskId]?.forEach { it.cancel() }
            activeJob?.cancel()
        } else {
            scope.launch {
                deleteTaskContent(appContext, task)
                DownloadStore.removeTask(taskId)
            }
        }
    }

    fun delete(context: Context, taskId: String) {
        val appContext = context.applicationContext
        val task = DownloadStore.task(taskId) ?: return
        if (task.kind == DownloadKind.VIDEO && task.status != DownloadStatus.COMPLETED) {
            VideoEngineClient.cancel(appContext, taskId, removeTask = true)
            return
        }
        if (task.status == DownloadStatus.RUNNING) {
            cancel(appContext, taskId)
            return
        }
        scope.launch {
            deleteTaskContent(appContext, task)
            DownloadStore.removeTask(taskId)
        }
    }

    /**
     * Xoá file thật của task. File video chưa được app chính nhận quyền sở
     * hữu thì app chính xoá bị từ chối: nhờ companion (chủ file) xoá.
     */
    private fun deleteTaskContent(context: Context, task: DownloadTask) {
        if (deleteContent(context, task)) return
        if (task.kind == DownloadKind.VIDEO &&
            task.contentUri.isNotBlank()
        ) {
            VideoEngineClient.deleteCompanionFile(context, task.id)
        }
    }

    fun startService(context: Context): Boolean {
        val intent = Intent(context, DownloadService::class.java)
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrDefault(false)
    }

    /** Service bị hệ thống dừng: tạm dừng tác vụ đang chạy, không tải ẩn ngoài foreground. */
    fun pauseActiveForServiceDestroy() {
        val taskId = activeTaskId
        if (taskId.isBlank()) return
        pauseRequests += taskId
        activeCalls[taskId]?.forEach { it.cancel() }
        activeJob?.cancel()
    }

    suspend fun runQueue(context: Context) = queueMutex.withLock {
        val appContext = context.applicationContext
        DownloadStore.init(appContext)
        while (true) {
            val next = DownloadStore.tasks.value
                .filter {
                    it.kind == DownloadKind.DIRECT && it.status == DownloadStatus.QUEUED
                }
                .minByOrNull { it.createdAt }
                ?: break
            activeTaskId = next.id
            val job = scope.async { downloadTask(appContext, next.id) }
            activeJob = job
            try {
                job.await()
            } catch (pause: PauseDownloadException) {
                pauseRequests.remove(next.id)
                val reason = pause.reason
                DownloadStore.updateTask(next.id) {
                    if (it.status != DownloadStatus.COMPLETED) {
                        it.status = DownloadStatus.PAUSED
                        it.error = reason
                    }
                }
            } catch (_: CancelDownloadException) {
                cancelRequests.remove(next.id)
                DownloadStore.task(next.id)?.let { deleteContent(appContext, it) }
                DownloadStore.removeTask(next.id)
            } catch (cancelled: CancellationException) {
                when {
                    cancelRequests.remove(next.id) -> {
                        DownloadStore.task(next.id)?.let { deleteContent(appContext, it) }
                        DownloadStore.removeTask(next.id)
                    }
                    pauseRequests.remove(next.id) -> {
                        DownloadStore.updateTask(next.id) {
                            if (it.status != DownloadStatus.COMPLETED) {
                                it.status = DownloadStatus.PAUSED
                                it.error = "paused"
                            }
                        }
                    }
                    else -> {
                        DownloadStore.updateTask(next.id) {
                            if (it.status == DownloadStatus.RUNNING) {
                                it.status = DownloadStatus.PAUSED
                                it.error = "interrupted"
                            }
                        }
                    }
                }
            } catch (error: Throwable) {
                if (cancelRequests.remove(next.id)) {
                    DownloadStore.task(next.id)?.let { deleteContent(appContext, it) }
                    DownloadStore.removeTask(next.id)
                } else if (pauseRequests.remove(next.id)) {
                    DownloadStore.updateTask(next.id) {
                        it.status = DownloadStatus.PAUSED
                        it.error = "paused"
                    }
                } else {
                    DownloadStore.updateTask(next.id) {
                        it.status = DownloadStatus.FAILED
                        it.error = error.message ?: error.javaClass.simpleName
                    }
                    ActivityLog.record(
                        appContext, ActivityLog.SRC_APP,
                        "Tải xuống thất bại: " + next.title.ifBlank { next.fileName },
                        true
                    )
                }
            } finally {
                activeCalls.remove(next.id)
                _speeds.value = _speeds.value - next.id
                if (activeTaskId == next.id) activeTaskId = ""
                if (activeJob == job) activeJob = null
                DownloadStore.persist()
            }
        }
    }

    private suspend fun downloadTask(context: Context, taskId: String) {
        val settings = DownloadSettings.load(context)
        var task = DownloadStore.task(taskId) ?: return
        if (settings.wifiOnly && !isWifiOrEthernet(context)) {
            DownloadStore.updateTask(taskId) {
                it.status = DownloadStatus.PAUSED
                it.error = "wifi_only"
            }
            return
        }

        DownloadStore.updateTask(taskId) {
            it.status = DownloadStatus.RUNNING
            it.error = ""
            it.note = ""
        }
        task = DownloadStore.task(taskId) ?: return

        val probe = probe(task)
        val remoteChanged = hasRemoteChanged(task, probe)
        val existingUri = task.contentUri.takeIf { it.isNotBlank() }?.let(Uri::parse)
        val existingFileUsable = existingUri != null && canOpen(context, existingUri)

        if (task.fileName.isBlank()) task.fileName = probe.fileName
        task.fileName = sanitizeFileName(task.fileName).ifBlank { "download.bin" }
        task.mimeType = probe.mimeType.ifBlank { guessMime(task.fileName) }
        task.totalBytes = probe.totalBytes
        task.rangeSupported = probe.rangeSupported
        task.etag = probe.etag
        task.lastModified = probe.lastModified

        if (!existingFileUsable || remoteChanged) {
            if (existingUri != null) deleteUri(context, existingUri)
            val created = createDownloadFile(context, task.fileName, task.mimeType)
            task.contentUri = created.first.toString()
            task.fileName = created.second
            task.downloadedBytes = 0L
            task.segments = planSegments(probe, settings.segmentCount)
            preallocate(context, created.first, probe.totalBytes)
        } else {
            task.contentUri = existingUri.toString()
            if (task.segments.isEmpty() || !segmentsMatchTotal(task) ||
                probe.totalBytes <= 0 || !probe.rangeSupported
            ) {
                task.segments = planSegments(probe, settings.segmentCount)
                task.downloadedBytes = 0L
                truncate(context, existingUri)
                preallocate(context, existingUri, probe.totalBytes)
            } else {
                task.downloadedBytes = task.segments.sumOf { it.downloaded }
            }
        }
        publish(task, persist = true)

        try {
            downloadSegments(context, task, settings)
        } catch (_: RangeUnsupportedException) {
            // Máy chủ quảng cáo Range nhưng khi tải đoạn lại trả toàn bộ file.
            // Hạ xuống một luồng và tải lại sạch thay vì ghép file hỏng.
            val uri = Uri.parse(task.contentUri)
            truncate(context, uri)
            task.rangeSupported = false
            task.segments = mutableListOf(DownloadSegment(0L, task.totalBytes - 1L, 0L))
            task.downloadedBytes = 0L
            publish(task, persist = true)
            downloadSegments(context, task, settings)
        }

        currentCoroutineContext().ensureActive()
        if (task.totalBytes > 0 && task.downloadedBytes < task.totalBytes) {
            throw IOException("incomplete_download")
        }
        if (task.totalBytes <= 0) {
            task.totalBytes = task.downloadedBytes
        }

        val uri = Uri.parse(task.contentUri)
        task.error = ""
        if (task.expectedSha256.isNotBlank()) {
            val digest = sha256(context, uri)
            task.sha256 = digest
            if (!digest.equals(task.expectedSha256, ignoreCase = true)) {
                task.error = "sha256_mismatch"
                task.signatureMatches = false
            }
        }
        if (task.isApk && task.error.isBlank()) {
            verifyApk(context, task)
        }

        // Chỉ bỏ IS_PENDING và đánh dấu hoàn thành sau khi đã kiểm tra xong.
        // File lỗi kiểm tra vẫn hiện ở tab Đã xong nhưng bị chặn cài đặt.
        finishDownloadFile(context, uri, task)
        task.status = DownloadStatus.COMPLETED
        task.completedAt = System.currentTimeMillis()
        publish(task, persist = true)
        ActivityLog.record(
            context, ActivityLog.SRC_APP,
            "Tải xuống xong: " + task.title.ifBlank { task.fileName }
        )

        if (task.trackedId.isNotBlank()) {
            DownloadStore.updateTracked(task.trackedId) { tracked ->
                // Chỉ cập nhật liên kết của đúng file vừa tải, không đụng
                // các file khác trong cùng repo.
                tracked.markAssetDownloaded(
                    assetKey = task.trackedAssetKey.ifBlank {
                        assetLinkKey(task.fileName)
                    },
                    pkg = task.apkPackage,
                    tag = tracked.latestTag,
                )
                tracked.error = ""
            }
        }

        if (task.isZip && settings.autoUnzip) {
            runCatching { DownloadActions.unzip(context, task) }
                .onSuccess {
                    task.note = "unzipped"
                    publish(task, persist = true)
                }
                .onFailure {
                    task.note = "unzip_failed"
                    publish(task, persist = true)
                }
        }

        DownloadNotifications.showCompleted(context, task)
    }

    private suspend fun downloadSegments(
        context: Context,
        task: DownloadTask,
        settings: DownloadSettingsData,
    ) {
        val uri = Uri.parse(task.contentUri)
        val descriptor = context.contentResolver.openFileDescriptor(uri, "rw")
            ?: throw IOException("cannot_open_download_file")
        descriptor.use { pfd ->
            val speedCounter = AtomicLong(0L)
            val speedStartedAt = AtomicLong(System.currentTimeMillis())
            coroutineScope {
                task.segments
                    .filterNot { it.complete }
                    .map { segment ->
                        async(Dispatchers.IO) {
                            downloadSegment(
                                context = context,
                                task = task,
                                segment = segment,
                                fileDescriptor = pfd.fileDescriptor,
                                settings = settings,
                                speedCounter = speedCounter,
                                speedStartedAt = speedStartedAt,
                            )
                        }
                    }
                    .awaitAll()
            }
            runCatching { Os.fsync(pfd.fileDescriptor) }
        }
        task.downloadedBytes = task.segments.sumOf { it.downloaded }
        publish(task, persist = true)
    }

    private suspend fun downloadSegment(
        context: Context,
        task: DownloadTask,
        segment: DownloadSegment,
        fileDescriptor: java.io.FileDescriptor,
        settings: DownloadSettingsData,
        speedCounter: AtomicLong,
        speedStartedAt: AtomicLong,
    ) {
        var attempt = 0
        var lastPublishAt = 0L
        var lastPersistAt = 0L
        while (!segment.complete) {
            currentCoroutineContext().ensureActive()
            if (task.id in cancelRequests) throw CancelDownloadException()
            if (task.id in pauseRequests) throw PauseDownloadException("paused")
            if (settings.wifiOnly && !isWifiOrEthernet(context)) {
                throw PauseDownloadException("wifi_only")
            }

            val start = segment.start + segment.downloaded
            val requestBuilder = Request.Builder()
                .url(task.url)
                .header("Accept-Encoding", "identity")
                .header("User-Agent", "OnePlusAce3V-Downloads/1.0")
            val ranged = task.rangeSupported && segment.end >= start
            if (ranged) {
                requestBuilder.header("Range", "bytes=$start-${segment.end}")
                val validator = task.etag.ifBlank { task.lastModified }
                if (validator.isNotBlank()) requestBuilder.header("If-Range", validator)
            }

            val call = DownloadHttp.client.newCall(requestBuilder.build())
            activeCalls.getOrPut(task.id) { ConcurrentHashMap.newKeySet() } += call
            try {
                call.execute().use { response ->
                    if (response.code == 429 || response.code >= 500) {
                        throw IOException("http_${response.code}")
                    }
                    if (!response.isSuccessful) throw IOException("http_${response.code}")
                    if (ranged && response.code != 206 && task.segments.size > 1) {
                        throw RangeUnsupportedException()
                    }
                    if (response.code == 200 && segment.downloaded > 0L) {
                        // Máy chủ trả file từ đầu: cắt sạch phần cũ rồi ghi lại,
                        // tuyệt đối không nối đầu file vào sau phần đã tải dở.
                        Os.ftruncate(fileDescriptor, 0L)
                        synchronized(task) {
                            segment.downloaded = 0L
                            task.downloadedBytes = 0L
                        }
                    }
                    if (ranged && response.code == 206) {
                        val range = response.header("Content-Range").orEmpty()
                        val match = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$")
                            .find(range.trim())
                            ?: throw IOException("invalid_content_range")
                        val actualStart = match.groupValues[1].toLongOrNull()
                        val actualEnd = match.groupValues[2].toLongOrNull()
                        val actualTotal = match.groupValues[3].toLongOrNull()
                        if (actualStart != start || actualEnd != segment.end ||
                            (actualTotal != null && task.totalBytes > 0 &&
                                actualTotal != task.totalBytes)
                        ) {
                            throw IOException("invalid_content_range")
                        }
                    }
                    val body = response.body ?: throw IOException("empty_response")
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (!segment.complete) {
                            currentCoroutineContext().ensureActive()
                            if (task.id in cancelRequests) throw CancelDownloadException()
                            if (task.id in pauseRequests) throw PauseDownloadException("paused")
                            if (settings.wifiOnly && !isWifiOrEthernet(context)) {
                                throw PauseDownloadException("wifi_only")
                            }
                            val remaining = if (segment.end >= segment.start) {
                                segment.length - segment.downloaded
                            } else {
                                Long.MAX_VALUE
                            }
                            val read = input.read(
                                buffer,
                                0,
                                min(buffer.size.toLong(), remaining).toInt(),
                            )
                            if (read < 0) break
                            if (read == 0) continue
                            val position = segment.start + segment.downloaded
                            val byteBuffer = ByteBuffer.wrap(buffer, 0, read)
                            var written = 0
                            while (byteBuffer.hasRemaining()) {
                                written += Os.pwrite(fileDescriptor, byteBuffer, position + written)
                            }
                            synchronized(task) {
                                segment.downloaded += read
                                task.downloadedBytes = task.segments.sumOf { it.downloaded }
                            }
                            speedCounter.addAndGet(read.toLong())
                            val now = System.currentTimeMillis()
                            if (now - lastPublishAt >= 350L) {
                                lastPublishAt = now
                                updateSpeed(task.id, speedCounter, speedStartedAt)
                                val shouldPersist = now - lastPersistAt >= 1_000L
                                if (shouldPersist) lastPersistAt = now
                                publish(task, persist = shouldPersist)
                            }
                        }
                    }
                }
                if (!segment.complete && segment.end >= segment.start) {
                    throw IOException("connection_closed_early")
                }
                if (segment.end < segment.start) {
                    segment.downloaded = max(segment.downloaded, task.downloadedBytes)
                    return
                }
            } catch (error: PauseDownloadException) {
                publish(task, persist = true)
                throw error
            } catch (error: CancelDownloadException) {
                publish(task, persist = true)
                throw error
            } catch (error: RangeUnsupportedException) {
                throw error
            } catch (error: CancellationException) {
                publish(task, persist = true)
                throw error
            } catch (error: Throwable) {
                if (task.id in pauseRequests) throw PauseDownloadException("paused")
                if (task.id in cancelRequests) throw CancelDownloadException()
                attempt++
                publish(task, persist = true)
                if (attempt >= 5) throw error
                delay(min(15_000L, 1_000L shl attempt))
            } finally {
                activeCalls[task.id]?.remove(call)
            }
        }
        publish(task, persist = true)
    }

    private data class Probe(
        val totalBytes: Long,
        val rangeSupported: Boolean,
        val fileName: String,
        val mimeType: String,
        val etag: String,
        val lastModified: String,
    )

    private fun probe(task: DownloadTask): Probe {
        val request = Request.Builder()
            .url(task.url)
            .header("Range", "bytes=0-0")
            .header("Accept-Encoding", "identity")
            .header("User-Agent", "OnePlusAce3V-Downloads/1.0")
            .build()
        val call = DownloadHttp.client.newCall(request)
        activeCalls.getOrPut(task.id) { ConcurrentHashMap.newKeySet() } += call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful && response.code != 416) {
                    throw IOException("http_${response.code}")
                }
                val contentRange = response.header("Content-Range").orEmpty().trim()
                val rangeMatch = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$")
                    .find(contentRange)
                val rangeTotal = rangeMatch?.groupValues?.getOrNull(3)
                    ?.toLongOrNull()
                val validProbeRange = response.code == 206 &&
                    rangeMatch != null &&
                    rangeMatch.groupValues[1] == "0" &&
                    rangeMatch.groupValues[2] == "0"
                val total = when {
                    validProbeRange -> rangeTotal ?: -1L
                    response.code == 416 -> Regex("^bytes\\s+\\*/(\\d+)$")
                        .find(contentRange)?.groupValues?.getOrNull(1)?.toLongOrNull()
                        ?: -1L
                    response.code == 206 -> -1L
                    else -> response.body?.contentLength()?.takeIf { it > 0 } ?: -1L
                }
                val dispositionName = parseContentDisposition(
                    response.header("Content-Disposition").orEmpty(),
                )
                val urlName = response.request.url.pathSegments.lastOrNull()
                    ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                    .orEmpty()
                val mime = response.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    .orEmpty()
                return Probe(
                    totalBytes = total,
                    rangeSupported = validProbeRange && total > 0,
                    fileName = sanitizeFileName(dispositionName.ifBlank { urlName }),
                    mimeType = mime,
                    etag = response.header("ETag").orEmpty(),
                    lastModified = response.header("Last-Modified").orEmpty(),
                )
            }
        } finally {
            activeCalls[task.id]?.remove(call)
        }
    }

    private fun hasRemoteChanged(task: DownloadTask, probe: Probe): Boolean {
        if (task.downloadedBytes <= 0 && task.segments.all { it.downloaded == 0L }) return false
        if (task.totalBytes > 0 && probe.totalBytes > 0 && task.totalBytes != probe.totalBytes) {
            return true
        }
        if (task.etag.isNotBlank() && probe.etag.isNotBlank() && task.etag != probe.etag) {
            return true
        }
        if (task.etag.isBlank() && task.lastModified.isNotBlank() &&
            probe.lastModified.isNotBlank() && task.lastModified != probe.lastModified
        ) {
            return true
        }
        return false
    }

    private fun planSegments(probe: Probe, requestedCount: Int): MutableList<DownloadSegment> {
        if (probe.totalBytes <= 0 || !probe.rangeSupported) {
            return mutableListOf(DownloadSegment(0L, probe.totalBytes - 1L, 0L))
        }
        val minSegmentSize = 1024L * 1024L
        val bySize = ceil(probe.totalBytes.toDouble() / minSegmentSize.toDouble()).toInt()
        val count = min(requestedCount.coerceIn(1, 16), max(1, bySize))
        if (count == 1) {
            return mutableListOf(DownloadSegment(0L, probe.totalBytes - 1L, 0L))
        }
        val segmentSize = ceil(probe.totalBytes.toDouble() / count.toDouble()).toLong()
        return buildList {
            var start = 0L
            while (start < probe.totalBytes) {
                val end = min(probe.totalBytes - 1L, start + segmentSize - 1L)
                add(DownloadSegment(start, end, 0L))
                start = end + 1L
            }
        }.toMutableList()
    }

    private fun segmentsMatchTotal(task: DownloadTask): Boolean {
        if (task.totalBytes <= 0) return task.segments.size == 1
        return task.segments.isNotEmpty() &&
            task.segments.first().start == 0L &&
            task.segments.last().end == task.totalBytes - 1L &&
            task.segments.sumOf { it.length } == task.totalBytes
    }

    private fun createDownloadFile(
        context: Context,
        fileName: String,
        mimeType: String,
    ): Pair<Uri, String> {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/OnePlusAce3V",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            values,
        ) ?: throw IOException("cannot_create_download_file")
        val actualName = queryDisplayName(context, uri).ifBlank { fileName }
        return uri to actualName
    }

    private fun finishDownloadFile(context: Context, uri: Uri, task: DownloadTask) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        val updated = context.contentResolver.update(uri, values, null, null)
        if (updated != 1) throw IOException("cannot_finish_download_file")
        queryDisplayName(context, uri).takeIf { it.isNotBlank() }?.let { task.fileName = it }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    private fun canOpen(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)

    private fun truncate(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "wt")?.use { }
        }
    }

    private fun preallocate(context: Context, uri: Uri, totalBytes: Long) {
        if (totalBytes <= 0) return
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                Os.ftruncate(pfd.fileDescriptor, totalBytes)
                Os.fsync(pfd.fileDescriptor)
            }
        }
    }

    private fun deleteContent(context: Context, task: DownloadTask): Boolean {
        val uri = task.contentUri.takeIf { it.isNotBlank() } ?: return true
        return deleteUri(context, Uri.parse(uri))
    }

    private fun deleteUri(context: Context, uri: Uri): Boolean =
        runCatching { context.contentResolver.delete(uri, null, null) > 0 }
            .getOrDefault(false)

    private fun publish(task: DownloadTask, persist: Boolean) {
        DownloadStore.updateTask(task.id, persist = persist) { stored ->
            stored.url = task.url
            stored.fileName = task.fileName
            stored.mimeType = task.mimeType
            stored.totalBytes = task.totalBytes
            stored.downloadedBytes = task.downloadedBytes
            stored.status = task.status
            stored.error = task.error
            stored.note = task.note
            stored.completedAt = task.completedAt
            stored.contentUri = task.contentUri
            stored.etag = task.etag
            stored.lastModified = task.lastModified
            stored.rangeSupported = task.rangeSupported
            stored.segments = task.segments.map { it.copy() }.toMutableList()
            stored.sha256 = task.sha256
            stored.apkPackage = task.apkPackage
            stored.apkVersionName = task.apkVersionName
            stored.apkVersionCode = task.apkVersionCode
            stored.signatureMatches = task.signatureMatches
            stored.kind = task.kind
            stored.quality = task.quality
            stored.progressPercent = task.progressPercent
            stored.etaSeconds = task.etaSeconds
            stored.title = task.title
            stored.phase = task.phase
        }
    }

    private fun updateSpeed(taskId: String, counter: AtomicLong, startedAt: AtomicLong) {
        val now = System.currentTimeMillis()
        val elapsed = now - startedAt.get()
        if (elapsed < 500L) return
        val bytes = counter.getAndSet(0L)
        startedAt.set(now)
        val speed = (bytes * 1000L / elapsed).coerceAtLeast(0L)
        _speeds.value = _speeds.value + (taskId to speed)
    }

    private fun verifyApk(context: Context, task: DownloadTask) {
        val uri = Uri.parse(task.contentUri)
        val archive = ApkTools.readArchive(context, uri)
        if (archive == null) {
            task.signatureMatches = false
            task.error = "apk_invalid"
            return
        }
        task.apkPackage = archive.packageName
        task.apkVersionName = archive.versionName.orEmpty()
        task.apkVersionCode = archive.longVersionCode
        val expectedPackage = task.trackedId.takeIf { it.isNotBlank() }
            ?.let { id ->
                val tracked = DownloadStore.tracked(id)
                val key = task.trackedAssetKey.ifBlank { assetLinkKey(task.fileName) }
                tracked?.assetLinks?.firstOrNull { it.assetKey == key }?.packageName
                    ?: tracked?.assetLinks?.firstOrNull { it.assetKey.isEmpty() }
                        ?.packageName
                    ?: tracked?.packageName
            }
            .orEmpty()
        if (expectedPackage.isNotBlank() && archive.packageName != expectedPackage) {
            task.signatureMatches = false
            task.error = "apk_package_mismatch"
            return
        }
        val installed = ApkTools.installedInfo(context, archive.packageName)
        task.signatureMatches = ApkTools.signatureMatchesInstalled(context, archive)
        if (installed != null && task.signatureMatches != true) {
            task.signatureMatches = false
            task.error = "signature_mismatch"
        }
    }

    private fun sha256(context: Context, uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        } ?: throw IOException("cannot_open_download_file")
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun isWifiOrEthernet(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun extractUrl(text: String): String? {
        val decoded = text
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&#38;", "&")
            .replace("&#x26;", "&", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
        val withScheme = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
            .find(decoded)?.value
        val raw = withScheme ?: Regex(
            """(?:(?:www|m|vm|vt)\.)?(?:youtube\.com|youtu\.be|facebook\.com|fb\.watch|tiktok\.com|github\.com)(?:/[^\s<>"']*)?""",
            RegexOption.IGNORE_CASE,
        ).find(decoded)?.value ?: Regex(
            """(?:[A-Za-z0-9-]+\.)+[A-Za-z]{2,}(?:/[^\s<>"']*?\.(?:apk|zip|rar|7z|tar|gz|xz|mp4|mkv|webm|mov|avi|mp3|m4a|aac|flac|wav|ogg|pdf|epub|iso|bin|exe|msi|dmg)(?:\?[^\s<>"']*)?)""",
            RegexOption.IGNORE_CASE,
        ).find(decoded)?.value ?: return null
        val clean = raw.trimEnd('.', ',', ';', ')', ']', '}', '。', '，')
        return if (clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
        ) {
            clean
        } else {
            "https://$clean"
        }
    }

    fun sanitizeFileName(raw: String): String {
        val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        return decoded
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim()
            .trim('.')
            .take(180)
    }

    private fun parseContentDisposition(value: String): String {
        val utf8 = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
            .find(value)?.groupValues?.getOrNull(1)
        if (!utf8.isNullOrBlank()) {
            return runCatching { URLDecoder.decode(utf8, "UTF-8") }.getOrDefault(utf8)
        }
        return Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
            .find(value)?.groupValues?.getOrNull(1).orEmpty()
    }

    fun guessMime(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: when (extension) {
                "apk" -> "application/vnd.android.package-archive"
                "zip" -> "application/zip"
                else -> "application/octet-stream"
            }
    }
}

object ApkTools {
    fun readArchive(context: Context, uri: Uri): PackageInfo? {
        queryDataPath(context, uri)?.let { path ->
            archiveInfo(context, path)?.let { return it }
        }

        val temp = File(context.cacheDir, "download_verify_${System.nanoTime()}.apk")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output, 128 * 1024) }
            } ?: return null
            archiveInfo(context, temp.absolutePath)
        } finally {
            temp.delete()
        }
    }

    fun readArchiveFile(context: Context, file: File): PackageInfo? =
        archiveInfo(context, file.absolutePath)

    fun installedInfo(context: Context, packageName: String): PackageInfo? {
        if (packageName.isBlank()) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
            }
        }.getOrNull()
    }

    private fun archiveInfo(context: Context, path: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getPackageArchiveInfo(
                    path,
                    PackageManager.PackageInfoFlags.of(
                        PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(
                    path,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
            }
        }.getOrNull()
    }

    fun signatureMatchesInstalled(context: Context, archive: PackageInfo): Boolean? {
        val installed = installedInfo(context, archive.packageName) ?: return null
        val archiveContents = signerDigests(archive, history = false)
        val installedContents = signerDigests(installed, history = false)
        if (archiveContents.isEmpty() || installedContents.isEmpty()) return null
        val multiSigner = archive.signingInfo?.hasMultipleSigners() == true ||
            installed.signingInfo?.hasMultipleSigners() == true
        if (multiSigner) return archiveContents == installedContents
        val installedHistory = signerDigests(installed, history = true)
        return archiveContents.intersect(installedHistory).isNotEmpty()
    }

    fun sameSigner(first: PackageInfo?, second: PackageInfo?): Boolean {
        if (first == null || second == null) return false
        val firstContents = signerDigests(first, history = false)
        val secondContents = signerDigests(second, history = false)
        if (firstContents.isEmpty() || secondContents.isEmpty()) return false
        val multiSigner = first.signingInfo?.hasMultipleSigners() == true ||
            second.signingInfo?.hasMultipleSigners() == true
        if (multiSigner) return firstContents == secondContents
        return firstContents.intersect(signerDigests(second, history = true)).isNotEmpty() ||
            secondContents.intersect(signerDigests(first, history = true)).isNotEmpty()
    }

    /** So khớp đúng tập chứng chỉ hiện tại, không chấp nhận lịch sử xoay khoá. */
    fun exactSameSigner(first: PackageInfo?, second: PackageInfo?): Boolean {
        if (first == null || second == null) return false
        val firstContents = signerDigests(first, history = false)
        val secondContents = signerDigests(second, history = false)
        return firstContents.isNotEmpty() && firstContents == secondContents
    }

    private fun signerDigests(info: PackageInfo, history: Boolean): Set<String> {
        val signingInfo = info.signingInfo ?: return emptySet()
        val signatures = if (history && !signingInfo.hasMultipleSigners()) {
            signingInfo.signingCertificateHistory
        } else {
            signingInfo.apkContentsSigners
        } ?: return emptySet()
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun queryDataPath(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val path = cursor.getString(0).orEmpty()
                path.takeIf { it.isNotBlank() && File(it).isFile }
            }
        }.getOrNull()
    }
}

object DownloadActions {
    fun installApk(context: Context, task: DownloadTask): Result<Unit> = runCatching {
        check(task.signatureMatches != false) { "signature_mismatch" }
        val uri = Uri.parse(task.contentUri)
        val settings = DownloadSettings.load(context)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (settings.installerEnabled && settings.installerPackage.isNotBlank()) {
                if (settings.installerForceComponent &&
                    settings.installerActivity.isNotBlank()
                ) {
                    component = ComponentName(
                        settings.installerPackage,
                        settings.installerActivity,
                    )
                } else {
                    setPackage(settings.installerPackage)
                }
            }
        }
        context.startActivity(intent)
    }

    fun installApkFile(context: Context, file: File): Result<Unit> = runCatching {
        // FileProvider hiện có chỉ cấp quyền cho cache/reports; companion APK
        // được VideoEngineClient tải đúng vào thư mục đó.
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.reports",
            file,
        )
        val settings = DownloadSettings.load(context)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            if (settings.installerEnabled && settings.installerPackage.isNotBlank()) {
                if (settings.installerForceComponent &&
                    settings.installerActivity.isNotBlank()
                ) {
                    component = ComponentName(
                        settings.installerPackage,
                        settings.installerActivity,
                    )
                } else {
                    setPackage(settings.installerPackage)
                }
            }
        }
        context.startActivity(intent)
    }

    fun openFile(context: Context, task: DownloadTask): Result<Unit> = runCatching {
        val uri = Uri.parse(task.contentUri)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, task.mimeType)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, task.fileName, uri)
        }
        context.startActivity(intent)
    }

    fun shareFile(context: Context, task: DownloadTask): Result<Unit> = runCatching {
        val uri = Uri.parse(task.contentUri)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = task.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, task.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, task.fileName).apply {
            clipData = send.clipData
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    /**
     * Chia sẻ nhiều file một lần (v1.7.5, chọn nhiều file tab Đã xong):
     * ACTION_SEND_MULTIPLE + EXTRA_STREAM là danh sách URI, ClipData
     * chứa đủ các URI để app nhận được quyền đọc từng file. Mime type
     * chung vì các file chọn có thể khác loại nhau.
     */
    fun shareFiles(context: Context, tasks: List<DownloadTask>): Result<Unit> =
        runCatching {
            require(tasks.isNotEmpty())
            val uris = ArrayList(tasks.map { Uri.parse(it.contentUri) })
            val clip = ClipData.newUri(
                context.contentResolver,
                tasks.first().fileName,
                uris.first()
            )
            for (i in 1 until uris.size) clip.addItem(ClipData.Item(uris[i]))
            val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, tasks.first().fileName).apply {
                clipData = send.clipData
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }

    /** Mở đúng thư mục đích của file đã tải (Nguyễn báo 2026-12-20: bản cũ
     *  chỉ vào tới Download). Đường dẫn thật lấy từ MediaStore của chính
     *  file đó; ZIP đã giải nén thì vào thư mục con đã giải nén. Thử lần
     *  lượt tree URI (DocumentsUI/Files ColorOS nhận dạng này), document
     *  URI, rồi mới lùi về Download chung. */
    fun openDownloadsFolder(context: Context, task: DownloadTask? = null): Result<Unit> {
        var relative = "Download/OnePlusAce3V"
        if (task != null && task.contentUri.isNotBlank()) {
            runCatching {
                context.contentResolver.query(
                    Uri.parse(task.contentUri),
                    arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),
                    null, null, null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.trim('/')?.takeIf { it.isNotBlank() }
                            ?.let { relative = it }
                    }
                }
            }
            if (task.note == "unzipped") {
                val base = DownloadEngine.sanitizeFileName(
                    task.fileName.substringBeforeLast('.', task.fileName),
                ).ifBlank { "extracted" }
                relative = "$relative/$base"
            }
        }
        val authority = "com.android.externalstorage.documents"
        fun viewIntent(uri: Uri) = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "vnd.android.document/directory")
            addCategory(Intent.CATEGORY_DEFAULT)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        }
        // My Files ColorOS chặn ACTION_VIEW thư mục trước DocumentsUI rồi
        // rút về mục Download, bỏ qua thư mục con trong URI (Nguyễn báo
        // 2026-12-20 vẫn chỉ vào Download). Vì vậy mở thẳng DocumentsUI
        // hệ thống bằng document URI (dạng /document/primary%3A... mà
        // FilesActivity nhận) trước; các đường generic để dự phòng sau.
        val documentUri =
            DocumentsContract.buildDocumentUri(authority, "primary:$relative")
        val attempts = listOf(
            viewIntent(documentUri).apply {
                component = ComponentName(
                    "com.android.documentsui",
                    "com.android.documentsui.files.FilesActivity",
                )
            },
            viewIntent(documentUri).apply {
                component = ComponentName(
                    "com.google.android.documentsui",
                    "com.google.android.documentsui.files.FilesActivity",
                )
            },
            viewIntent(documentUri).apply {
                setPackage("com.coloros.filemanager")
                putExtra("path", "/storage/emulated/0/$relative")
                putExtra("file_path", "/storage/emulated/0/$relative")
                putExtra(
                    "org.openintents.extra.ABSOLUTE_PATH",
                    "/storage/emulated/0/$relative",
                )
            },
            viewIntent(documentUri),
            viewIntent(
                DocumentsContract.buildTreeDocumentUri(authority, "primary:$relative"),
            ),
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(
                    DocumentsContract.buildRootUri(authority, "primary"),
                    "vnd.android.document/root",
                )
                putExtra(
                    DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildTreeDocumentUri(
                        authority, "primary:$relative",
                    ),
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            viewIntent(
                DocumentsContract.buildTreeDocumentUri(authority, "primary:Download"),
            ),
            Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        var lastError: Throwable? = null
        for (intent in attempts) {
            val result = runCatching { context.startActivity(intent) }
            if (result.isSuccess) return Result.success(Unit)
            lastError = result.exceptionOrNull()
        }
        return Result.failure(
            lastError ?: IOException("cannot_open_downloads_folder"),
        )
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    suspend fun unzip(context: Context, task: DownloadTask): Int = withContext(Dispatchers.IO) {
        val uri = Uri.parse(task.contentUri)
        val baseName = DownloadEngine.sanitizeFileName(
            task.fileName.substringBeforeLast('.', task.fileName),
        ).ifBlank { "extracted" }
        var count = 0
        var totalWritten = 0L
        val maxTotal = max(2L * 1024L * 1024L * 1024L, task.totalBytes * 8L)
        context.contentResolver.openInputStream(uri)?.use { rawInput ->
            ZipInputStream(rawInput.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val safePath = safeZipPath(entry.name)
                    if (safePath.isBlank() || entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    count++
                    if (count > 10_000) throw IOException("zip_too_many_files")
                    val fileName = safePath.substringAfterLast('/')
                    val parent = safePath.substringBeforeLast('/', "")
                    val relativePath = buildString {
                        append(Environment.DIRECTORY_DOWNLOADS)
                        append("/OnePlusAce3V/")
                        append(baseName)
                        if (parent.isNotBlank()) {
                            append('/')
                            append(parent)
                        }
                    }
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(
                            MediaStore.MediaColumns.MIME_TYPE,
                            DownloadEngine.guessMime(fileName),
                        )
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val outputUri = context.contentResolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        values,
                    ) ?: throw IOException("cannot_create_extracted_file")
                    try {
                        context.contentResolver.openOutputStream(outputUri, "w")?.use { output ->
                            val buffer = ByteArray(128 * 1024)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                totalWritten += read
                                if (totalWritten > maxTotal) {
                                    throw IOException("zip_too_large")
                                }
                                output.write(buffer, 0, read)
                            }
                        } ?: throw IOException("cannot_open_extracted_file")
                        val done = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        context.contentResolver.update(outputUri, done, null, null)
                    } catch (error: Throwable) {
                        runCatching { context.contentResolver.delete(outputUri, null, null) }
                        throw error
                    }
                    zip.closeEntry()
                }
            }
        } ?: throw IOException("cannot_open_download_file")
        count
    }

    private fun safeZipPath(raw: String): String {
        val parts = raw.replace('\\', '/').split('/')
            .map { it.trim() }
            .filter { it.isNotBlank() && it != "." }
        if (parts.any { it == ".." }) throw IOException("unsafe_zip_path")
        return parts.joinToString("/") { DownloadEngine.sanitizeFileName(it) }
            .trim('/')
    }
}

object DownloadNotifications {
    const val CHANNEL_ID = "colortweaks_downloads"
    const val FOREGROUND_ID = 4711

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.ct_dl_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.ct_dl_notification_channel_desc)
                setShowBadge(false)
            },
        )
    }

    fun foregroundNotification(
        context: Context,
        task: DownloadTask?,
        speedBytesPerSecond: Long,
    ): android.app.Notification {
        ensureChannel(context)
        val openIntent = PendingIntent.getActivity(
            context,
            100,
            // Ấn thông báo vào thẳng tab Tải xuống chính -> Đang tải.
            Intent().setClassName(
                context.packageName, "com.quicktoolbox.kt.ComposeMainActivity"
            ).apply {
                putExtra("qt_tab", "dl")
                putExtra("qt_downloads_tab", "downloads")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (task == null) {
            builder
                .setContentTitle(context.getString(R.string.ct_dl_name))
                .setContentText(context.getString(R.string.ct_dl_notification_preparing))
                .setProgress(0, 0, true)
            return builder.build()
        }

        val percent = (task.progress * 100).toInt()
        val detail = buildString {
            append(formatBytes(task.downloadedBytes))
            if (task.totalBytes > 0) append(" / ").append(formatBytes(task.totalBytes))
            if (speedBytesPerSecond > 0) {
                append(" · ").append(formatBytes(speedBytesPerSecond)).append("/s")
            }
        }
        builder
            .setContentTitle(task.fileName.ifBlank { context.getString(R.string.ct_dl_name) })
            .setContentText(detail)
            .setProgress(100, percent, task.totalBytes <= 0)

        val pauseIntent = PendingIntent.getService(
            context,
            task.id.hashCode(),
            Intent(context, DownloadService::class.java).apply {
                action = DownloadService.ACTION_PAUSE
                putExtra(DownloadService.EXTRA_TASK_ID, task.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            context,
            task.id.hashCode() + 1,
            Intent(context, DownloadService::class.java).apply {
                action = DownloadService.ACTION_CANCEL
                putExtra(DownloadService.EXTRA_TASK_ID, task.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder.addAction(
            android.R.drawable.ic_media_pause,
            context.getString(R.string.ct_dl_pause),
            pauseIntent,
        )
        builder.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            context.getString(R.string.ct_dl_cancel),
            cancelIntent,
        )
        return builder.build()
    }

    fun showCompleted(context: Context, task: DownloadTask) {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = PendingIntent.getActivity(
            context,
            200 + task.id.hashCode(),
            // Ấn thông báo vào thẳng tab Tải xuống chính -> Đang tải.
            Intent().setClassName(
                context.packageName, "com.quicktoolbox.kt.ComposeMainActivity"
            ).apply {
                putExtra("qt_tab", "dl")
                putExtra("qt_downloads_tab", "downloads")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val failed = task.error == "signature_mismatch" || task.error == "sha256_mismatch"
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(
                context.getString(
                    if (failed) R.string.ct_dl_notification_blocked
                    else R.string.ct_dl_notification_done,
                ),
            )
            .setContentText(task.fileName)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        if (task.isApk && task.signatureMatches != false && task.error.isBlank()) {
            val settings = DownloadSettings.load(context)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(
                    Uri.parse(task.contentUri),
                    "application/vnd.android.package-archive",
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (settings.installerEnabled && settings.installerPackage.isNotBlank()) {
                    if (settings.installerForceComponent &&
                        settings.installerActivity.isNotBlank()
                    ) {
                        component = ComponentName(
                            settings.installerPackage,
                            settings.installerActivity,
                        )
                    } else {
                        setPackage(settings.installerPackage)
                    }
                }
            }
            val pending = PendingIntent.getActivity(
                context,
                300 + task.id.hashCode(),
                installIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                android.R.drawable.sym_def_app_icon,
                context.getString(R.string.ct_dl_install),
                pending,
            )
        }
        runCatching {
            manager.notify(10_000 + (task.id.hashCode() and 0x3fff), builder.build())
        }
    }

    fun showFailed(context: Context, task: DownloadTask) {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = PendingIntent.getActivity(
            context,
            400 + task.id.hashCode(),
            // Ấn thông báo vào thẳng tab Tải xuống chính -> Đang tải.
            Intent().setClassName(
                context.packageName, "com.quicktoolbox.kt.ComposeMainActivity"
            ).apply {
                putExtra("qt_tab", "dl")
                putExtra("qt_downloads_tab", "downloads")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.ct_dl_notification_failed))
            .setContentText(task.fileName.ifBlank { task.title })
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        runCatching {
            manager.notify(20_000 + (task.id.hashCode() and 0x3fff), builder.build())
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = -1
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        return if (value >= 100) {
            String.format(Locale.US, "%.0f %s", value, units[unit])
        } else {
            String.format(Locale.US, "%.1f %s", value, units[unit])
        }
    }
}

fun formatDownloadBytes(bytes: Long): String = DownloadNotifications.formatBytes(bytes)

fun formatEta(totalBytes: Long, downloadedBytes: Long, speedBytesPerSecond: Long): String {
    if (totalBytes <= 0 || speedBytesPerSecond <= 0 || downloadedBytes >= totalBytes) return ""
    val seconds = (totalBytes - downloadedBytes) / speedBytesPerSecond
    return when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
    }
}



fun formatEtaSeconds(seconds: Long): String {
    if (seconds < 0) return ""
    return when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
    }
}
