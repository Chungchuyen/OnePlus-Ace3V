package com.quicktoolbox.kt.videoengine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.PowerManager
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import org.json.JSONObject
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Companion tải video của OnePlus Ace3V.
 *
 * Service chỉ chạy foreground khi hàng đợi có việc do người dùng bấm. Không có
 * BootReceiver, lịch nền hay kiểm tra cập nhật tự động.
 */
class VideoEngineService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val queue = ArrayDeque<WorkItem>()
    private var processorJob: Job? = null
    private var processorRunning = false
    private var activeItem: WorkItem? = null
    private var latestStartId = 0
    private var processorGeneration = 0
    private var foregroundActive = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotificationAt = 0L

    @Volatile
    private var engineInitialized = false

    @Volatile
    private var lastEngineError: String = ""

    private val incomingMessenger = Messenger(Handler(Looper.getMainLooper()) { message ->
        handleMessage(message)
        true
    })

    override fun onBind(intent: Intent?): IBinder = incomingMessenger.binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // updateForegroundPreparing()/pause/cancel ném exception không được
        // giết tiến trình im lặng (app chính sẽ chờ STATUS/PROGRESS mãi).
        try {
            return onStartCommandInternal(intent, startId)
        } catch (error: Throwable) {
            recordEngineError(error)
            runCatching { stopSelfResult(startId) }
            return START_NOT_STICKY
        }
    }

    private fun onStartCommandInternal(intent: Intent?, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> intent.getStringExtra(EXTRA_TASK_ID)?.let(::pauseTask)
            ACTION_CANCEL -> intent.getStringExtra(EXTRA_TASK_ID)?.let(::cancelTask)
            else -> {
                // App chính gọi startForegroundService trước khi bind Messenger.
                // Lên foreground ngay bằng thông báo chuẩn bị (không ghi đang cập
                // nhật), và chỉ giữ startId mới nhất để tránh service started mãi.
                synchronized(lock) {
                    if (startId > latestStartId) latestStartId = startId
                }
                if (!updateForegroundPreparing()) {
                    stopSelfResult(startId)
                    return START_NOT_STICKY
                }
                Handler(Looper.getMainLooper()).postDelayed({
                    val shouldStop = synchronized(lock) {
                        startId == latestStartId && !processorRunning &&
                            activeItem == null && queue.isEmpty()
                    }
                    if (shouldStop) {
                        releaseWakeLock()
                        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                        synchronized(lock) { foregroundActive = false }
                        runCatching { stopSelfResult(startId) }
                    }
                }, 30_000L)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        synchronized(lock) {
            (activeItem as? WorkItem.Download)?.task?.let { task ->
                runCatching { YoutubeDL.getInstance().destroyProcessById(task.processId) }
            }
        }
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun handleMessage(message: Message) {
        val replyTo = runCatching { message.replyTo }.getOrNull()
        val taskIdForReply = runCatching {
            message.data?.getString("taskId").orEmpty()
        }.getOrDefault("")
        try {
            handleMessageInternal(message, replyTo)
        } catch (error: Throwable) {
            // Exception/Error ở main thread không được giết tiến trình im
            // lặng: luôn cố reply để app chính thoát trạng thái chờ.
            recordEngineError(error)
            val detail = formatErrorDetail(error)
            when (message.what) {
                MSG_STATUS_REQUEST -> sendStatusMinimal(replyTo, detail)
                MSG_START -> sendFailed(
                    replyTo,
                    taskIdForReply,
                    "engine_error:$detail",
                )
                MSG_UPDATE_YTDLP -> sendMessage(
                    replyTo,
                    MSG_UPDATE_RESULT,
                    Bundle().apply {
                        putBoolean("success", false)
                        putString("error", "engine_error:$detail")
                        putString("ytDlpVersion", readYtDlpVersionFromPrefs())
                    },
                )
                MSG_QUERY_TASK -> sendMessage(
                    replyTo,
                    MSG_TASK_STATE,
                    Bundle().apply {
                        putString("taskId", taskIdForReply)
                        putString("state", "unknown")
                        putString("error", "engine_error:$detail")
                    },
                )
                else -> Unit
            }
        }
    }

    private fun handleMessageInternal(message: Message, replyTo: Messenger?) {
        val data = message.data ?: Bundle.EMPTY
        when (message.what) {
            MSG_START -> {
                val taskId = data.getString("taskId").orEmpty()
                val url = data.getString("url").orEmpty()
                if (taskId.isBlank() || url.isBlank()) {
                    sendFailed(replyTo, taskId, "unsupported_url")
                    return
                }
                enqueueDownload(
                    DownloadTask(
                        taskId = taskId,
                        url = url,
                        quality = normalizeQuality(data.getString("quality")),
                        sourceLabel = data.getString("sourceLabel").orEmpty(),
                        replyTo = replyTo,
                        socialCookie = data.getString("socialCookie").orEmpty(),
                    ),
                )
            }
            MSG_PAUSE -> data.getString("taskId")?.let(::pauseTask)
            MSG_CANCEL -> data.getString("taskId")?.let(::cancelTask)
            MSG_UPDATE_YTDLP -> enqueueUpdate(
                channel = data.getString("channel").orEmpty(),
                replyTo = replyTo,
            )
            MSG_STATUS_REQUEST -> sendStatus(replyTo)
            MSG_QUERY_TASK -> sendTaskState(replyTo, data.getString("taskId").orEmpty())
        }
    }

    private fun enqueueDownload(task: DownloadTask) {
        var existingTask: DownloadTask? = null
        var completedResult: TerminalResult? = null
        synchronized(lock) {
            val existing = findDownloadLocked(task.taskId)
            if (existing != null) {
                existing.replyTo = task.replyTo ?: existing.replyTo
                existingTask = existing
            } else {
                val terminal = readTerminalResult(task.taskId)
                if (terminal?.state == "completed") {
                    completedResult = terminal
                } else {
                    // START sau paused/failed/cancelled là resume/retry thật.
                    if (terminal != null) clearTerminalResult(task.taskId)
                    queue.addLast(WorkItem.Download(task))
                }
            }
        }
        when {
            completedResult != null -> sendTerminalResult(task.replyTo, completedResult!!)
            existingTask != null -> sendProgress(existingTask!!)
            else -> {
                task.phase = "queued"
                sendProgress(task)
            }
        }
        if (completedResult == null) ensureProcessor()
    }

    private fun enqueueUpdate(channel: String, replyTo: Messenger?) {
        synchronized(lock) {
            val existing = queue.filterIsInstance<WorkItem.Update>().firstOrNull()
                ?: (activeItem as? WorkItem.Update)
            if (existing != null) {
                if (replyTo != null) existing.replyTos += replyTo
                return
            }
            queue.addLast(
                WorkItem.Update(
                    channel = channel.lowercase(Locale.ROOT),
                    replyTos = mutableListOf<Messenger>().apply { replyTo?.let { add(it) } },
                ),
            )
        }
        ensureProcessor()
    }

    private fun pauseTask(taskId: String) {
        var queuedTask: DownloadTask? = null
        var activeTask: DownloadTask? = null
        synchronized(lock) {
            val queued = queue.filterIsInstance<WorkItem.Download>()
                .firstOrNull { it.task.taskId == taskId }
            if (queued != null) {
                queue.remove(queued)
                queuedTask = queued.task
            } else {
                activeTask = (activeItem as? WorkItem.Download)?.task
                    ?.takeIf { it.taskId == taskId }
                activeTask?.stopReason = StopReason.PAUSE
            }
        }
        queuedTask?.let {
            it.phase = "paused"
            recordTerminal(it, "paused", error = "paused")
            sendMessage(it.replyTo, MSG_PAUSED, Bundle().apply {
                putString("taskId", it.taskId)
            })
        }
        activeTask?.let {
            runCatching { YoutubeDL.getInstance().destroyProcessById(it.processId) }
        }
    }

    private fun cancelTask(taskId: String) {
        var queuedTask: DownloadTask? = null
        var activeTask: DownloadTask? = null
        synchronized(lock) {
            val queued = queue.filterIsInstance<WorkItem.Download>()
                .firstOrNull { it.task.taskId == taskId }
            if (queued != null) {
                queue.remove(queued)
                queuedTask = queued.task
            } else {
                activeTask = (activeItem as? WorkItem.Download)?.task
                    ?.takeIf { it.taskId == taskId }
                activeTask?.stopReason = StopReason.CANCEL
            }
        }
        queuedTask?.let {
            deleteTaskDir(it.taskId)
            recordTerminal(it, "failed", error = "cancelled")
            sendFailed(it.replyTo, it.taskId, "cancelled")
        }
        activeTask?.let {
            runCatching { YoutubeDL.getInstance().destroyProcessById(it.processId) }
        }
        if (queuedTask == null && activeTask == null) {
            // Task đã tải xong mà app chính chưa nhận quyền sở hữu file:
            // companion là chủ file nên tự xoá file thật khi nhận CANCEL.
            val terminal = synchronized(lock) {
                readTerminalResult(taskId)?.also { clearTerminalResult(taskId) }
            }
            if (terminal?.state == "completed") {
                terminal.contentUri.takeIf { it.isNotBlank() }?.let { uri ->
                    runCatching { contentResolver.delete(Uri.parse(uri), null, null) }
                }
            }
            deleteTaskDir(taskId)
        }
    }

    private fun grantToMainApp(uri: Uri) {
        runCatching {
            grantUriPermission(
                MAIN_PACKAGE,
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    private fun findDownloadLocked(taskId: String): DownloadTask? {
        (activeItem as? WorkItem.Download)?.task
            ?.takeIf { it.taskId == taskId }
            ?.let { return it }
        return queue.filterIsInstance<WorkItem.Download>()
            .firstOrNull { it.task.taskId == taskId }?.task
    }

    private fun ensureProcessor() {
        val generation: Int
        val startIdAtLaunch: Int
        synchronized(lock) {
            if (processorRunning) return
            processorRunning = true
            generation = ++processorGeneration
            startIdAtLaunch = latestStartId
        }
        processorJob = scope.launch {
            acquireWakeLock()
            try {
                while (true) {
                    val item = synchronized(lock) {
                        val next = queue.removeFirstOrNull()
                        if (next == null) {
                            if (generation == processorGeneration) {
                                processorRunning = false
                                activeItem = null
                            }
                        } else {
                            activeItem = next
                        }
                        next
                    } ?: break
                    try {
                        when (item) {
                            is WorkItem.Download -> processDownload(item.task)
                            is WorkItem.Update -> processUpdate(item)
                        }
                    } finally {
                        synchronized(lock) {
                            if (activeItem === item) activeItem = null
                        }
                    }
                }
            } finally {
                val idle = synchronized(lock) {
                    val current = generation == processorGeneration
                    if (current) processorRunning = false
                    current && queue.isEmpty() && activeItem == null
                }
                // Hàng đợi rỗng là nhả WakeLock ngay, kể cả khi có
                // startForegroundService mới hơn trong lúc tải: việc mới
                // đến sau sẽ acquire lại ở ensureProcessor. Trước đây nhánh
                // này chỉ nhả khi startId không mới hơn nên WakeLock có thể
                // bị giữ tới trần timeout dù đã xong việc.
                if (idle) releaseWakeLock()
                // Processor cũ không được stopForeground/stopSelf của
                // processor mới hoặc của startForegroundService mới hơn.
                val shouldStop = idle && latestStartId <= startIdAtLaunch
                if (shouldStop) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    synchronized(lock) { foregroundActive = false }
                    if (latestStartId != 0) stopSelfResult(latestStartId)
                }
            }
        }
    }

    private fun processDownload(task: DownloadTask) {
        try {
            task.phase = "preparing"
            if (!updateForeground(task, force = true)) {
                val error = "foreground_service_failed"
                recordTerminal(task, "failed", error = error)
                sendFailed(task.replyTo, task.taskId, error)
                return
            }
            sendProgress(task)
            ensureEngineReadyForDownload(task)
            val mediaFile = downloadWithRetries(task)

            when (task.stopReason) {
                StopReason.PAUSE -> {
                    task.phase = "paused"
                    recordTerminal(task, "paused", error = "paused")
                    sendMessage(task.replyTo, MSG_PAUSED, Bundle().apply {
                        putString("taskId", task.taskId)
                    })
                    return
                }
                StopReason.CANCEL -> {
                    deleteTaskDir(task.taskId)
                    recordTerminal(task, "failed", error = "cancelled")
                    sendFailed(task.replyTo, task.taskId, "cancelled")
                    return
                }
                StopReason.NONE -> Unit
            }

            task.phase = "saving"
            task.progress = 100f
            if (!updateForeground(task, force = true)) {
                throw IOException("foreground_service_failed")
            }
            sendProgress(task)
            val saved = copyToDownloads(mediaFile, task)
            if (task.stopReason == StopReason.CANCEL) {
                runCatching { contentResolver.delete(saved.contentUri, null, null) }
                deleteTaskDir(task.taskId)
                recordTerminal(task, "failed", error = "cancelled")
                sendFailed(task.replyTo, task.taskId, "cancelled")
                return
            }
            // Pause đến sau khi file đã lưu xong: kết quả đúng là completed.
            deleteTaskDir(task.taskId)
            task.fileName = saved.fileName
            task.totalBytes = saved.totalBytes
            task.downloadedBytes = saved.totalBytes
            recordTerminal(task, "completed", saved = saved)
            sendMessage(task.replyTo, MSG_COMPLETED, Bundle().apply {
                putString("taskId", task.taskId)
                putString("fileName", saved.fileName)
                putString("contentUri", saved.contentUri.toString())
                putString("mimeType", saved.mimeType)
                putLong("totalBytes", saved.totalBytes)
                putString("title", task.title.ifBlank { saved.fileName })
            })
        } catch (error: Throwable) {
            when {
                task.stopReason == StopReason.CANCEL ||
                    error is CancelledCopyException -> {
                    deleteTaskDir(task.taskId)
                    recordTerminal(task, "failed", error = "cancelled")
                    sendFailed(task.replyTo, task.taskId, "cancelled")
                }
                task.stopReason == StopReason.PAUSE -> {
                    task.phase = "paused"
                    recordTerminal(task, "paused", error = "paused")
                    sendMessage(task.replyTo, MSG_PAUSED, Bundle().apply {
                        putString("taskId", task.taskId)
                    })
                }
                else -> {
                    val code = classifyError(error, task)
                    recordEngineError(code)
                    recordTerminal(task, "failed", error = code)
                    sendFailed(task.replyTo, task.taskId, code)
                }
            }
        }
    }

    private fun downloadWithRetries(task: DownloadTask): File {
        if (task.quality == "audio") {
            return try {
                runYtDlp(task, audioFormat = "m4a", mergeFormat = "mp4")
            } catch (error: Throwable) {
                if (task.stopReason == StopReason.NONE &&
                    shouldRetryAudioAsMp3(error, task)
                ) {
                    runYtDlp(task, audioFormat = "mp3", mergeFormat = "mp4")
                } else {
                    throw error
                }
            }
        }
        var mergeFormat = "mp4"
        while (true) {
            try {
                return runYtDlp(task, audioFormat = "m4a", mergeFormat = mergeFormat)
            } catch (error: Throwable) {
                val next = when (mergeFormat) {
                    "mp4" -> "mkv"
                    "mkv" -> "webm"
                    else -> null
                }
                if (next == null || task.stopReason != StopReason.NONE ||
                    !shouldRetryMerge(error, task)
                ) {
                    throw error
                }
                mergeFormat = next
                task.phase = "merging"
                updateForeground(task, force = true)
                sendProgress(task)
            }
        }
    }

    private fun runYtDlp(task: DownloadTask, audioFormat: String, mergeFormat: String): File {
        val taskDir = taskDir(task.taskId).apply { mkdirs() }
        val outputTemplate = File(
            taskDir,
            "%(title).180B [%(id)s].%(ext)s",
        ).absolutePath
        val cookiesFile = writeSocialCookiesFile(task)
        val request = YoutubeDLRequest(task.url).apply {
            if (cookiesFile != null) addOption("--cookies", cookiesFile.absolutePath)
            addOption("--no-playlist")
            addOption("--continue")
            addOption("--newline")
            addOption("--concurrent-fragments", "4")
            addOption("--no-mtime")
            addOption("-o", outputTemplate)
            when (task.quality) {
                "audio" -> {
                    addOption("-f", "ba/bestaudio/b")
                    addOption("-x")
                    addOption("--audio-format", audioFormat)
                    addOption("--audio-quality", "0")
                }
                "1080", "720", "480" -> {
                    // Giới hạn cạnh dài: 1080p dọc 1080x1920 vẫn qua,
                    // không bị hạ oan như lọc height<=1080.
                    val longEdge = when (task.quality) {
                        "1080" -> 1920
                        "720" -> 1280
                        else -> 854
                    }
                    val limit = "[width<=$longEdge][height<=$longEdge]"
                    val mp4Audio = if (mergeFormat == "mp4") "[ext=m4a]" else ""
                    addOption(
                        "-f",
                        "bv*$limit[ext=mp4]+ba$mp4Audio/" +
                            "bv*$limit+ba/" +
                            "b$limit[ext=mp4]/b$limit",
                    )
                    addOption("--merge-output-format", mergeFormat)
                }
                else -> {
                    val mp4Audio = if (mergeFormat == "mp4") "[ext=m4a]" else ""
                    addOption(
                        "-f",
                        "bv*[ext=mp4]+ba$mp4Audio/bv*+ba/b[ext=mp4]/b",
                    )
                    addOption("--merge-output-format", mergeFormat)
                }
            }
        }

        if (task.stopReason != StopReason.NONE) {
            cookiesFile?.let { runCatching { it.delete() } }
            throw IOException(task.stopReason.name.lowercase(Locale.ROOT))
        }
        task.phase = "downloading"
        if (!updateForeground(task, force = true)) {
            cookiesFile?.let { runCatching { it.delete() } }
            throw IOException("foreground_service_failed")
        }
        try {
            YoutubeDL.getInstance().execute(request, task.processId) {
                    progress: Float, etaSeconds: Long, line: String? ->
                if (progress.isFinite()) {
                    task.progress = progress.coerceIn(0f, 100f)
                }
                task.etaSeconds = etaSeconds.coerceAtLeast(0L)
                if (!line.isNullOrBlank()) {
                    task.rememberLine(line)
                    parseProgressLine(task, line)
                }
                updateForeground(task)
                sendProgress(task)
            }
        } finally {
            // Xoá file cookie tạm ngay khi yt-dlp dừng, dù xong, lỗi,
            // tạm dừng hay huỷ. Lần chạy lại sẽ ghi lại từ bộ nhớ.
            cookiesFile?.let { runCatching { it.delete() } }
        }

        if (task.stopReason != StopReason.NONE) {
            throw IOException(task.stopReason.name.lowercase(Locale.ROOT))
        }
        val media = findMediaFile(taskDir)
            ?: throw IOException(
                "no_output " + task.lastLines.takeLast(3).joinToString(" "),
            )
        return renameGenericStreamFile(task, media)
    }

    /**
     * Ghi cookie phiên của nền tảng thành cookies.txt (định dạng
     * Netscape) trong thư mục riêng của companion để yt-dlp dùng
     * --cookies. App chính gửi mỗi dòng "domain\tname\tvalue".
     * File bị xoá ngay sau mỗi lượt chạy yt-dlp; không ghi cookie vào log.
     */
    private fun writeSocialCookiesFile(task: DownloadTask): File? {
        val entries = task.socialCookie.trim()
        if (entries.isBlank()) return null
        return runCatching {
            val dir = File(filesDir, "cookies").apply { mkdirs() }
            val file = File(dir, "${task.processId}.txt")
            val expiry = System.currentTimeMillis() / 1000L + 365L * 24 * 3600
            val builder = StringBuilder("# Netscape HTTP Cookie File\n")
            for (line in entries.lines()) {
                val parts = line.split('\t')
                if (parts.size < 3) continue
                val domain = parts[0].trim()
                val name = parts[1].trim()
                val value = parts[2].trim()
                if (domain.isBlank() || name.isBlank()) continue
                builder.append(domain).append("\tTRUE\t/\tTRUE\t")
                    .append(expiry).append('\t')
                    .append(name).append('\t').append(value).append('\n')
            }
            file.writeText(builder.toString())
            file
        }.getOrNull()
    }

    private fun processUpdate(item: WorkItem.Update) {
        var success = false
        var errorCode = ""
        try {
            if (!updateForegroundForUpdate()) {
                throw IOException("foreground_service_failed")
            }
            ensureEngineInitialized()
            val channel = if (item.channel == "nightly") {
                YoutubeDL.UpdateChannel.NIGHTLY
            } else {
                YoutubeDL.UpdateChannel.STABLE
            }
            YoutubeDL.getInstance().updateYoutubeDL(applicationContext, channel)
            saveYtDlpVersion(readYtDlpVersionFromLibrary())
            success = true
        } catch (error: Throwable) {
            errorCode = if (error is EngineInitException) {
                classifyError(error, null)
            } else {
                "update_failed:" + errorDetail(error, null)
            }
            recordEngineError(errorCode)
        }
        // Init thất bại thì tuyệt đối không chạm lại thư viện yt-dlp.
        val version = if (engineInitialized) {
            readYtDlpVersionFromLibrary()
        } else {
            readYtDlpVersionFromPrefs()
        }
        item.replyTos.forEach { replyTo ->
            sendMessage(replyTo, MSG_UPDATE_RESULT, Bundle().apply {
                putBoolean("success", success)
                putString("error", errorCode)
                putString("ytDlpVersion", version)
            })
        }
    }

    @Synchronized
    private fun ensureEngineInitialized() {
        if (engineInitialized) return
        try {
            YoutubeDL.getInstance().init(applicationContext)
            FFmpeg.getInstance().init(applicationContext)
        } catch (error: Throwable) {
            engineInitialized = false
            val detail = formatErrorDetail(error)
            recordEngineError(detail)
            throw EngineInitException(detail, error)
        }
        engineInitialized = true
        clearEngineError()
        // Chỉ gọi library sau init thành công, trên IO thread của processor.
        saveYtDlpVersion(readYtDlpVersionFromLibrary())
    }

    /**
     * Lần tải đầu tiên (chưa rõ phiên bản yt-dlp): init xong thử cập nhật
     * yt-dlp stable một lần rồi mới tải. Cập nhật lỗi thì ghi chẩn đoán và
     * vẫn tải bằng bản đóng gói sẵn, không chặn người dùng.
     */
    private fun ensureEngineReadyForDownload(task: DownloadTask) {
        ensureEngineInitialized()
        if (readYtDlpVersionFromPrefs().isNotBlank()) return
        task.phase = "preparing"
        updateForeground(task, force = true)
        sendProgress(task)
        runCatching {
            YoutubeDL.getInstance()
                .updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
            saveYtDlpVersion(readYtDlpVersionFromLibrary())
            clearEngineError()
        }.onFailure { error ->
            recordEngineError("update_failed:" + errorDetail(error, null))
            // Vẫn lưu phiên bản đóng gói nếu đọc được để lần sau khỏi thử lại.
            saveYtDlpVersion(readYtDlpVersionFromLibrary())
        }
    }

    /**
     * STATUS phải trả ngay trên main thread: chỉ đọc SharedPreferences và
     * File.exists() nhẹ, tuyệt đối không chạm thư viện yt-dlp/native
     * (YoutubeDL.version() trước init có thể treo/chết im lặng).
     */
    private fun sendStatus(replyTo: Messenger?) {
        val packageInfo = runCatching {
            packageManager.getPackageInfo(packageName, 0)
        }.getOrNull()
        val nativeLibDir = runCatching {
            applicationInfo.nativeLibraryDir
        }.getOrNull()
        val pythonLibExists = nativeLibFileExists(nativeLibDir, "libpython.zip.so")
        val ffmpegLibExists = nativeLibFileExists(nativeLibDir, "libffmpeg.so")
        sendMessage(replyTo, MSG_STATUS_RESULT, Bundle().apply {
            putInt("protocol", PROTOCOL_VERSION)
            putString(
                "versionName",
                packageInfo?.versionName ?: BuildConfig.VERSION_NAME,
            )
            putLong(
                "versionCode",
                packageInfo?.longVersionCode ?: BuildConfig.VERSION_CODE.toLong(),
            )
            putString("ytDlpVersion", readYtDlpVersionFromPrefs())
            putBoolean("engineInitialized", engineInitialized)
            putString("lastEngineError", readLastEngineError())
            putBoolean(
                "nativeLibDirExists",
                pythonLibExists && ffmpegLibExists,
            )
            putBoolean("pythonLibExists", pythonLibExists)
            putBoolean("ffmpegLibExists", ffmpegLibExists)
        })
    }

    /** STATUS tối thiểu khi sendStatus() chính đã ném lỗi. */
    private fun sendStatusMinimal(replyTo: Messenger?, detail: String) {
        val nativeLibDir = runCatching {
            applicationInfo.nativeLibraryDir
        }.getOrNull()
        val pythonLibExists = nativeLibFileExists(nativeLibDir, "libpython.zip.so")
        val ffmpegLibExists = nativeLibFileExists(nativeLibDir, "libffmpeg.so")
        sendMessage(replyTo, MSG_STATUS_RESULT, Bundle().apply {
            putInt("protocol", PROTOCOL_VERSION)
            putString("versionName", BuildConfig.VERSION_NAME)
            putLong("versionCode", BuildConfig.VERSION_CODE.toLong())
            putString(
                "ytDlpVersion",
                runCatching { readYtDlpVersionFromPrefs() }.getOrDefault(""),
            )
            putBoolean("engineInitialized", engineInitialized)
            putString(
                "lastEngineError",
                detail.ifBlank { runCatching { readLastEngineError() }.getOrDefault("") },
            )
            putBoolean(
                "nativeLibDirExists",
                pythonLibExists && ffmpegLibExists,
            )
            putBoolean("pythonLibExists", pythonLibExists)
            putBoolean("ffmpegLibExists", ffmpegLibExists)
        })
    }

    private fun nativeLibFileExists(nativeLibDir: String?, fileName: String): Boolean {
        if (nativeLibDir.isNullOrBlank()) return false
        return runCatching { File(nativeLibDir, fileName).exists() }
            .getOrDefault(false)
    }

    /** Bản prefs-only: dùng cho STATUS và mọi đường main thread. */
    private fun readYtDlpVersionFromPrefs(): String =
        runCatching {
            getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_YTDLP_VERSION, "")
                .orEmpty()
        }.getOrDefault("")

    /**
     * Bản gọi library: CHỈ dùng sau init thành công trên IO thread
     * (processUpdate/processDownload qua ensureEngineInitialized).
     */
    private fun readYtDlpVersionFromLibrary(): String {
        val fromLibrary = runCatching {
            YoutubeDL.getInstance().version(applicationContext)
        }.getOrNull().orEmpty()
        if (fromLibrary.isNotBlank()) return fromLibrary
        return readYtDlpVersionFromPrefs()
    }

    private fun formatErrorDetail(error: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 3) {
            val name = current.javaClass.simpleName
                .ifBlank { current.javaClass.name }
            val message = current.message.orEmpty()
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(120)
            parts += if (message.isBlank()) name else "$name: $message"
            current = current.cause?.takeIf { it !== current }
            depth++
        }
        return parts.joinToString(" <- ").take(240)
            .ifBlank { error.javaClass.simpleName }
    }

    private fun recordEngineError(error: Throwable) {
        recordEngineError(formatErrorDetail(error))
    }

    private fun recordEngineError(detail: String) {
        if (detail.isBlank()) return
        lastEngineError = detail
        // commit: lỗi init phải còn đó để STATUS lần sau chẩn đoán được
        // cả khi tiến trình chết ngay sau đó.
        runCatching {
            getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_ENGINE_ERROR, detail)
                .commit()
        }
    }

    private fun clearEngineError() {
        lastEngineError = ""
        runCatching {
            getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_ENGINE_ERROR)
                .apply()
        }
    }

    private fun readLastEngineError(): String {
        if (lastEngineError.isNotBlank()) return lastEngineError
        return runCatching {
            getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LAST_ENGINE_ERROR, "")
                .orEmpty()
        }.getOrDefault("")
    }

    private fun saveYtDlpVersion(version: String) {
        if (version.isBlank()) return
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_YTDLP_VERSION, version)
            .apply()
    }

    private fun parseProgressLine(task: DownloadTask, line: String) {
        val clean = line.trim()
        when {
            clean.contains("[Merger]", ignoreCase = true) -> {
                task.phase = "merging"
                extractQuotedPath(clean)?.let { updateTaskFile(task, it) }
            }
            clean.contains("[ExtractAudio]", ignoreCase = true) -> {
                task.phase = "extracting_audio"
                extractDestination(clean)?.let { updateTaskFile(task, it) }
            }
            clean.contains("Destination:", ignoreCase = true) -> {
                task.phase = "downloading"
                extractDestination(clean)?.let { updateTaskFile(task, it) }
            }
            clean.contains("has already been downloaded", ignoreCase = true) -> {
                task.phase = "downloaded"
                task.progress = 100f
            }
        }

        val totalMatch = TOTAL_REGEX.find(clean)
        if (totalMatch != null) {
            task.totalBytes = parseSize(
                totalMatch.groupValues[1],
                totalMatch.groupValues[2],
            )
        }
        val speedMatch = SPEED_REGEX.find(clean)
        if (speedMatch != null) {
            task.speedBytes = parseSize(
                speedMatch.groupValues[1],
                speedMatch.groupValues[2],
            )
        }
        if (task.totalBytes > 0 && task.progress > 0f) {
            task.downloadedBytes =
                (task.totalBytes * task.progress / 100f).roundToLong()
        }
    }

    private fun updateTaskFile(task: DownloadTask, path: String) {
        val fileName = File(path).name
        if (fileName.isBlank()) return
        task.fileName = fileName
        val derivedTitle = fileName
            .substringBeforeLast('.', fileName)
            .replace(Regex("""\s*\[[^\]]+\]\s*$"""), "")
            .trim()
        if (derivedTitle.isNotBlank()) task.title = derivedTitle
    }

    private fun extractDestination(line: String): String? =
        line.substringAfter("Destination:", "")
            .trim()
            .trim('"')
            .takeIf { it.isNotBlank() }

    private fun extractQuotedPath(line: String): String? =
        Regex(""""([^"]+)"""").find(line)?.groupValues?.getOrNull(1)

    private fun parseSize(value: String, unit: String): Long {
        val amount = value.toDoubleOrNull() ?: return 0L
        val multiplier = when (unit.lowercase(Locale.ROOT)) {
            "b" -> 1.0
            "kib", "kb" -> 1024.0
            "mib", "mb" -> 1024.0 * 1024.0
            "gib", "gb" -> 1024.0 * 1024.0 * 1024.0
            "tib", "tb" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
            else -> 1.0
        }
        return (amount * multiplier).roundToLong()
    }

    /** Luồng phim không có tiêu đề: đặt tên theo tên miền + thời gian. */
    private fun renameGenericStreamFile(task: DownloadTask, media: File): File {
        val path = task.url.substringBefore('?').lowercase(Locale.ROOT)
        if (!path.endsWith(".m3u8") && !path.endsWith(".mpd")) return media
        val base = media.nameWithoutExtension.lowercase(Locale.ROOT)
        val generic = base.isBlank() || base.startsWith("na") ||
            listOf("manifest", "index", "master", "playlist", "stream")
                .any { base.contains(it) }
        if (!generic) return media
        val host = runCatching { Uri.parse(task.url).host }
            .getOrNull()?.removePrefix("www.").orEmpty()
            .ifBlank { "phim" }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT)
            .format(java.util.Date())
        val target = File(media.parentFile, "$host-$stamp.${media.extension}")
        return if (target.exists() || !media.renameTo(target)) media else target
    }

    private fun findMediaFile(taskDir: File): File? {
        if (!taskDir.exists()) return null
        return taskDir.walkTopDown()
            .filter { it.isFile && it.length() > 0L }
            .filter { file ->
                val name = file.name.lowercase(Locale.ROOT)
                !name.endsWith(".part") &&
                    !name.endsWith(".ytdl") &&
                    !name.endsWith(".temp") &&
                    !name.endsWith(".tmp") &&
                    file.extension.lowercase(Locale.ROOT) in MEDIA_EXTENSIONS
            }
            .maxByOrNull { it.length() }
    }

    private fun copyToDownloads(source: File, task: DownloadTask): SavedFile {
        val mimeType = mimeTypeFor(source)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/OnePlusAce3V",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            values,
        ) ?: throw IOException("cannot_create_media_file")
        try {
            contentResolver.openOutputStream(uri)?.use { output ->
                source.inputStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        if (task.stopReason == StopReason.CANCEL) {
                            throw CancelledCopyException()
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IOException("cannot_open_media_file")
            if (task.stopReason == StopReason.CANCEL) {
                throw CancelledCopyException()
            }
            val updated = contentResolver.update(
                uri,
                ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                },
                null,
                null,
            )
            if (updated != 1) throw IOException("cannot_finish_media_file")
            // File do companion tạo: app chính không có quyền trên URI
            // MediaStore này (Mở/Chia sẻ/Xoá đều bị từ chối). Cấp quyền
            // đọc/ghi để app chính copy sang bản ghi của chính nó rồi xoá
            // bản này — quyền sở hữu lâu dài nằm ở app chính.
            grantToMainApp(uri)
        } catch (error: Throwable) {
            runCatching { contentResolver.delete(uri, null, null) }
            throw error
        }
        return SavedFile(
            fileName = source.name,
            contentUri = uri,
            mimeType = mimeType,
            totalBytes = source.length(),
        )
    }

    private fun mimeTypeFor(file: File): String {
        val extension = file.extension.lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension)
            ?: when (extension) {
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mov" -> "video/quicktime"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "opus" -> "audio/opus"
                "ogg" -> "audio/ogg"
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                "aac" -> "audio/aac"
                else -> "application/octet-stream"
            }
    }

    private fun shouldRetryAudioAsMp3(error: Throwable, task: DownloadTask): Boolean {
        val text = errorText(error, task)
        if (classifyError(error, task).substringBefore(':') in setOf(
                "login_required",
                "private_video",
                "unsupported_url",
                "network_error",
                "drm_protected",
                "stream_expired",
            )
        ) {
            return false
        }
        return listOf("ffmpeg", "audio", "postprocess", "m4a", "no_output")
            .any { text.contains(it) }
    }

    private fun shouldRetryMerge(error: Throwable, task: DownloadTask): Boolean {
        if (classifyError(error, task).substringBefore(':') in setOf(
                "login_required",
                "private_video",
                "unsupported_url",
                "network_error",
                "drm_protected",
                "stream_expired",
            )
        ) {
            return false
        }
        val text = errorText(error, task)
        return listOf(
            "merger", "merge", "ffmpeg", "codec", "mux", "mp4",
            "postprocess", "no_output", "incompatible",
        ).any { text.contains(it) }
    }

    private fun classifyError(error: Throwable, task: DownloadTask?): String {
        if (error is EngineInitException) {
            return "init_failed:" + error.message.orEmpty()
                .ifBlank { formatErrorDetail(error) }
        }
        val text = errorText(error, task)
        val detail = errorDetail(error, task)
        val isStream = task?.url?.substringBefore('?')
            ?.lowercase(Locale.ROOT)
            ?.let { it.endsWith(".m3u8") || it.endsWith(".mpd") } == true
        val code = when {
            listOf(
                "drm",
                "widevine",
                "encrypted",
                "decryption",
                "license server",
            ).any { text.contains(it) } -> "drm_protected"
            isStream && listOf(
                "http error 403",
                "http error 410",
                "forbidden",
                "gone",
                "expired",
                "token",
            ).any { text.contains(it) } -> "stream_expired"
            listOf(
                "private video",
                "this video is private",
                "video is private",
            ).any { text.contains(it) } -> "private_video"
            listOf(
                "sign in",
                "login required",
                "log in",
                "cookies",
                "authentication",
                "confirm your age",
                "age-restricted",
                "age restricted",
                "not a bot",
                "confirm you’re not a bot",
                "confirm you're not a bot",
            ).any { text.contains(it) } -> "login_required"
            listOf(
                "unsupported url",
                "no suitable extractor",
                "is not a valid url",
            ).any { text.contains(it) } -> "unsupported_url"
            // Chỉ lỗi mạng thật: yt-dlp gắn "Unable to download" cho gần như
            // mọi lỗi nên tuyệt đối không dùng cụm đó để phân loại.
            listOf(
                "timed out",
                "timeout",
                "connection reset",
                "connection refused",
                "connection aborted",
                "network is unreachable",
                "temporary failure in name resolution",
                "name resolution",
                "getaddrinfo failed",
                "ssl",
                "certificate verify failed",
                "eof occurred",
                "http error 429",
                "http error 500",
                "http error 502",
                "http error 503",
                "http error 504",
            ).any { text.contains(it) } -> "network_error"
            else -> "engine_error"
        }
        return if (detail.isBlank()) code else "$code:$detail"
    }

    /** Chi tiết lỗi thật: dòng ERROR cuối của yt-dlp, không thì exception. */
    private fun errorDetail(error: Throwable, task: DownloadTask?): String {
        val errorLine = task?.lastLines
            ?.lastOrNull { it.contains("ERROR", ignoreCase = true) }
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(220)
        if (!errorLine.isNullOrBlank()) return errorLine
        val lastLine = task?.lastLines?.lastOrNull()
            ?.replace(Regex("\\s+"), " ")?.trim()?.take(220)
        val exception = formatErrorDetail(error)
        return when {
            !lastLine.isNullOrBlank() && lastLine.length > 12 -> lastLine
            else -> exception
        }
    }

    private fun errorText(error: Throwable, task: DownloadTask?): String =
        buildString {
            append(error.message.orEmpty())
            append(' ')
            append(task?.lastLines?.joinToString(" ").orEmpty())
        }.lowercase(Locale.ROOT)

    private fun taskDir(taskId: String): File {
        val safeId = taskId.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(120)
            .ifBlank { "task" }
        val base = getExternalFilesDir(null) ?: filesDir
        return File(File(base, "video_tasks"), safeId)
    }

    private fun deleteTaskDir(taskId: String) {
        runCatching { taskDir(taskId).deleteRecursively() }
    }

    private fun normalizeQuality(raw: String?): String =
        when (raw?.trim()?.lowercase(Locale.ROOT)?.removeSuffix("p")) {
            "1080", "720", "480", "audio" ->
                raw.trim().lowercase(Locale.ROOT).removeSuffix("p")
            else -> "best"
        }


    private fun recordTerminal(
        task: DownloadTask,
        state: String,
        error: String = "",
        saved: SavedFile? = null,
    ) {
        val result = TerminalResult(
            taskId = task.taskId,
            state = state,
            progress = if (state == "completed") 100f else task.progress,
            etaSeconds = if (state == "completed") 0L else task.etaSeconds,
            phase = if (state == "completed") "" else task.phase,
            title = task.title,
            fileName = saved?.fileName ?: task.fileName,
            contentUri = saved?.contentUri?.toString().orEmpty(),
            mimeType = saved?.mimeType.orEmpty(),
            totalBytes = saved?.totalBytes ?: task.totalBytes,
            downloadedBytes = saved?.totalBytes ?: task.downloadedBytes,
            speedBytes = 0L,
            error = error,
            updatedAt = System.currentTimeMillis(),
        )
        synchronized(lock) {
            val all = readAllTerminalResults().toMutableMap()
            all[task.taskId] = result
            val pruned = all.values
                .sortedByDescending { it.updatedAt }
                .take(MAX_TERMINAL_RESULTS)
                .associateBy { it.taskId }
            writeAllTerminalResults(pruned)
        }
    }

    private fun readTerminalResult(taskId: String): TerminalResult? =
        readAllTerminalResults()[taskId]

    private fun clearTerminalResult(taskId: String) {
        val all = readAllTerminalResults().toMutableMap()
        if (all.remove(taskId) != null) writeAllTerminalResults(all)
    }

    private fun readAllTerminalResults(): Map<String, TerminalResult> {
        val raw = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TERMINAL_RESULTS, "")
            .orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val taskId = keys.next()
                    val obj = root.optJSONObject(taskId) ?: continue
                    put(
                        taskId,
                        TerminalResult(
                            taskId = taskId,
                            state = obj.optString("state"),
                            progress = obj.optDouble("progress").toFloat(),
                            etaSeconds = obj.optLong("etaSeconds"),
                            phase = obj.optString("phase"),
                            title = obj.optString("title"),
                            fileName = obj.optString("fileName"),
                            contentUri = obj.optString("contentUri"),
                            mimeType = obj.optString("mimeType"),
                            totalBytes = obj.optLong("totalBytes"),
                            downloadedBytes = obj.optLong("downloadedBytes"),
                            speedBytes = obj.optLong("speedBytes"),
                            error = obj.optString("error"),
                            updatedAt = obj.optLong("updatedAt"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun writeAllTerminalResults(results: Map<String, TerminalResult>) {
        val root = JSONObject()
        results.values.forEach { result ->
            root.put(
                result.taskId,
                JSONObject()
                    .put("state", result.state)
                    .put("progress", result.progress.toDouble())
                    .put("etaSeconds", result.etaSeconds)
                    .put("phase", result.phase)
                    .put("title", result.title)
                    .put("fileName", result.fileName)
                    .put("contentUri", result.contentUri)
                    .put("mimeType", result.mimeType)
                    .put("totalBytes", result.totalBytes)
                    .put("downloadedBytes", result.downloadedBytes)
                    .put("speedBytes", result.speedBytes)
                    .put("error", result.error)
                    .put("updatedAt", result.updatedAt),
            )
        }
        // commit: kết quả cuối phải bền cả khi tiến trình bị giết ngay sau đó.
        getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TERMINAL_RESULTS, root.toString())
            .commit()
    }

    private fun sendTaskState(replyTo: Messenger?, taskId: String) {
        if (taskId.isBlank()) {
            sendMessage(replyTo, MSG_TASK_STATE, Bundle().apply {
                putString("taskId", taskId)
                putString("state", "unknown")
                putString("error", "unknown_task")
            })
            return
        }
        val activeOrQueued: Pair<DownloadTask, String>? = synchronized(lock) {
            val active = (activeItem as? WorkItem.Download)?.task
                ?.takeIf { it.taskId == taskId }
            if (active != null) {
                active.replyTo = replyTo ?: active.replyTo
                active to "running"
            } else {
                queue.filterIsInstance<WorkItem.Download>()
                    .firstOrNull { it.task.taskId == taskId }
                    ?.task
                    ?.also { it.replyTo = replyTo ?: it.replyTo }
                    ?.let { it to "queued" }
            }
        }
        if (activeOrQueued != null) {
            val (task, state) = activeOrQueued
            sendMessage(replyTo, MSG_TASK_STATE, taskStateBundle(task, state))
            return
        }
        val terminal = synchronized(lock) { readTerminalResult(taskId) }
        if (terminal != null) {
            // Cấp lại quyền cho file đã tải từ trước (bản cũ chưa cấp):
            // app chính nhận TASK_STATE completed rồi tự nhận quyền sở hữu.
            if (terminal.state == "completed") {
                terminal.contentUri.takeIf { it.isNotBlank() }
                    ?.let { grantToMainApp(Uri.parse(it)) }
            }
            sendMessage(replyTo, MSG_TASK_STATE, terminalBundle(terminal))
        } else {
            sendMessage(replyTo, MSG_TASK_STATE, Bundle().apply {
                putString("taskId", taskId)
                putString("state", "unknown")
                putFloat("progress", 0f)
                putLong("etaSeconds", -1L)
                putString("phase", "")
                putString("title", "")
                putString("fileName", "")
                putString("contentUri", "")
                putString("mimeType", "")
                putLong("totalBytes", -1L)
                putLong("downloadedBytes", 0L)
                putLong("speedBytes", 0L)
                putString("error", "unknown_task")
            })
        }
    }

    private fun taskStateBundle(task: DownloadTask, state: String): Bundle =
        Bundle().apply {
            putString("taskId", task.taskId)
            putString("state", state)
            putFloat("progress", task.progress)
            putLong("etaSeconds", task.etaSeconds)
            putString("phase", task.phase)
            putString("title", task.title)
            putString("fileName", task.fileName)
            putString("contentUri", "")
            putString("mimeType", "")
            putLong("totalBytes", task.totalBytes)
            putLong("downloadedBytes", task.downloadedBytes)
            putLong("speedBytes", task.speedBytes)
            putString("error", "")
        }

    private fun terminalBundle(result: TerminalResult): Bundle = Bundle().apply {
        putString("taskId", result.taskId)
        putString("state", result.state)
        putFloat("progress", result.progress)
        putLong("etaSeconds", result.etaSeconds)
        putString("phase", result.phase)
        putString("title", result.title)
        putString("fileName", result.fileName)
        putString("contentUri", result.contentUri)
        putString("mimeType", result.mimeType)
        putLong("totalBytes", result.totalBytes)
        putLong("downloadedBytes", result.downloadedBytes)
        putLong("speedBytes", result.speedBytes)
        putString("error", result.error)
        putLong("updatedAt", result.updatedAt)
    }

    private fun sendTerminalResult(replyTo: Messenger?, result: TerminalResult) {
        when (result.state) {
            "completed" -> {
                result.contentUri.takeIf { it.isNotBlank() }
                    ?.let { grantToMainApp(Uri.parse(it)) }
                sendMessage(replyTo, MSG_COMPLETED, Bundle().apply {
                    putString("taskId", result.taskId)
                    putString("fileName", result.fileName)
                    putString("contentUri", result.contentUri)
                    putString("mimeType", result.mimeType)
                    putLong("totalBytes", result.totalBytes)
                    putString("title", result.title)
                })
            }
            "paused" -> sendMessage(replyTo, MSG_PAUSED, Bundle().apply {
                putString("taskId", result.taskId)
            })
            else -> sendFailed(replyTo, result.taskId, result.error.ifBlank { "video_download_failed" })
        }
    }

    private fun sendProgress(task: DownloadTask) {
        sendMessage(task.replyTo, MSG_PROGRESS, Bundle().apply {
            putString("taskId", task.taskId)
            putFloat("progress", task.progress)
            putLong("etaSeconds", task.etaSeconds)
            putString("phase", task.phase)
            putString("title", task.title)
            putString("fileName", task.fileName)
            putLong("totalBytes", task.totalBytes)
            putLong("downloadedBytes", task.downloadedBytes)
            putLong("speedBytes", task.speedBytes)
        })
    }

    private fun sendFailed(replyTo: Messenger?, taskId: String, error: String) {
        sendMessage(replyTo, MSG_FAILED, Bundle().apply {
            putString("taskId", taskId)
            putString("error", error)
        })
    }

    private fun sendMessage(replyTo: Messenger?, what: Int, data: Bundle) {
        if (replyTo == null) return
        try {
            replyTo.send(Message.obtain(null, what).apply { this.data = data })
        } catch (_: Throwable) {
            // App chính đã đóng (RemoteException) hoặc lỗi gửi khác; hàng
            // đợi vẫn hoàn thành và file vẫn được lưu, không giết thread gọi.
        }
    }

    private fun updateForeground(task: DownloadTask, force: Boolean = false): Boolean =
        runCatching { updateForegroundInternal(task, force) }.getOrDefault(false)

    private fun updateForegroundInternal(task: DownloadTask, force: Boolean): Boolean {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationAt < 500L) return foregroundActive
        lastNotificationAt = now
        ensureNotificationChannel()
        val title = task.title.ifBlank {
            task.sourceLabel.ifBlank { getString(R.string.app_name) }
        }
        val text = when (task.phase) {
            "merging" -> getString(R.string.notification_merging)
            "extracting_audio" -> getString(R.string.notification_extracting_audio)
            "queued" -> getString(R.string.notification_queued)
            else -> getString(R.string.notification_downloading)
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_video)
            .setContentTitle(title)
            .setContentText(
                if (task.progress > 0f) {
                    "$text · ${task.progress.toInt()}%"
                } else {
                    text
                },
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(mainAppPendingIntent())
            .setProgress(100, task.progress.toInt().coerceIn(0, 100), task.progress <= 0f)
            .addAction(
                0,
                getString(R.string.action_pause),
                serviceActionIntent(ACTION_PAUSE, task.taskId),
            )
            .addAction(
                0,
                getString(R.string.action_cancel),
                serviceActionIntent(ACTION_CANCEL, task.taskId),
            )
            .build()
        return startAsForeground(notification)
    }

    private fun updateForegroundPreparing(): Boolean = runCatching {
        ensureNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_video)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_preparing))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(mainAppPendingIntent())
            .setProgress(0, 0, true)
            .build()
        startAsForeground(notification)
    }.getOrDefault(false)

    private fun updateForegroundForUpdate(): Boolean = runCatching {
        ensureNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_video)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_updating))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(mainAppPendingIntent())
            .setProgress(0, 0, true)
            .build()
        startAsForeground(notification)
    }.getOrDefault(false)

    private fun startAsForeground(notification: Notification): Boolean {
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)
        synchronized(lock) { foregroundActive = started }
        return started
    }

    private fun mainAppPendingIntent(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(MAIN_PACKAGE)
            ?.apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
            } ?: return null
        return PendingIntent.getActivity(
            this,
            MAIN_PACKAGE.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun serviceActionIntent(action: String, taskId: String): PendingIntent {
        val intent = Intent(this, VideoEngineService::class.java)
            .setAction(action)
            .putExtra(EXTRA_TASK_ID, taskId)
        return PendingIntent.getService(
            this,
            (action + taskId).hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wakeLock = power.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "$packageName:VideoEngine",
        ).apply {
            setReferenceCounted(false)
            acquire(4L * 60L * 60L * 1000L) // trần an toàn khi processor treo; xong việc là nhả ngay ở trên
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private sealed interface WorkItem {
        data class Download(val task: DownloadTask) : WorkItem
        data class Update(
            val channel: String,
            val replyTos: MutableList<Messenger>,
        ) : WorkItem
    }

    private enum class StopReason { NONE, PAUSE, CANCEL }

    private data class DownloadTask(
        val taskId: String,
        val url: String,
        val quality: String,
        val sourceLabel: String,
        var replyTo: Messenger?,
        // Cookie phiên của nền tảng (nếu app chính đã đăng nhập). Chỉ giữ
        // trong bộ nhớ, ghi file tạm khi chạy yt-dlp rồi xoá ngay.
        val socialCookie: String = "",
    ) {
        val processId: String = "video_" +
            taskId.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100)
        var title: String = sourceLabel
        var fileName: String = ""
        var phase: String = "queued"
        var progress: Float = 0f
        var etaSeconds: Long = 0L
        var totalBytes: Long = 0L
        var downloadedBytes: Long = 0L
        var speedBytes: Long = 0L
        var stopReason: StopReason = StopReason.NONE
        val lastLines = ArrayDeque<String>()

        fun rememberLine(line: String) {
            synchronized(lastLines) {
                lastLines.addLast(line)
                while (lastLines.size > 30) lastLines.removeFirst()
            }
        }
    }

    private class CancelledCopyException : IOException("cancelled")

    private class EngineInitException(detail: String, cause: Throwable) :
        IOException(detail, cause)

    private data class TerminalResult(
        val taskId: String,
        val state: String,
        val progress: Float,
        val etaSeconds: Long,
        val phase: String,
        val title: String,
        val fileName: String,
        val contentUri: String,
        val mimeType: String,
        val totalBytes: Long,
        val downloadedBytes: Long,
        val speedBytes: Long,
        val error: String,
        val updatedAt: Long,
    )

    private data class SavedFile(
        val fileName: String,
        val contentUri: Uri,
        val mimeType: String,
        val totalBytes: Long,
    )

    companion object {
        private const val PROTOCOL_VERSION = 1
        private const val CHANNEL_ID = "video_engine_downloads"
        private const val NOTIFICATION_ID = 2201
        private const val PREFS = "video_engine"
        private const val KEY_YTDLP_VERSION = "yt_dlp_version"
        private const val KEY_LAST_ENGINE_ERROR = "last_engine_error"
        private const val KEY_TERMINAL_RESULTS = "terminal_results"
        private const val MAX_TERMINAL_RESULTS = 100
        private const val MAIN_PACKAGE = "com.oneplus.ace3v"
        private const val EXTRA_TASK_ID = "taskId"
        private const val ACTION_PROCESS =
            "com.quicktoolbox.kt.videoengine.action.PROCESS"
        private const val ACTION_PAUSE =
            "com.quicktoolbox.kt.videoengine.action.PAUSE"
        private const val ACTION_CANCEL =
            "com.quicktoolbox.kt.videoengine.action.CANCEL"

        private const val MSG_START = 1
        private const val MSG_PAUSE = 2
        private const val MSG_CANCEL = 3
        private const val MSG_UPDATE_YTDLP = 4
        private const val MSG_STATUS_REQUEST = 5
        private const val MSG_QUERY_TASK = 6

        private const val MSG_PROGRESS = 101
        private const val MSG_COMPLETED = 102
        private const val MSG_FAILED = 103
        private const val MSG_PAUSED = 104
        private const val MSG_STATUS_RESULT = 105
        private const val MSG_UPDATE_RESULT = 106
        private const val MSG_TASK_STATE = 107

        private val MEDIA_EXTENSIONS = setOf(
            "mp4", "m4v", "mkv", "webm", "mov",
            "m4a", "mp3", "opus", "ogg", "wav", "flac", "aac",
        )
        private val TOTAL_REGEX = Regex(
            """of\s+~?\s*([0-9]+(?:\.[0-9]+)?)\s*(B|KiB|MiB|GiB|TiB|KB|MB|GB|TB)""",
            RegexOption.IGNORE_CASE,
        )
        private val SPEED_REGEX = Regex(
            """at\s+([0-9]+(?:\.[0-9]+)?)\s*(B|KiB|MiB|GiB|TiB|KB|MB|GB|TB)/s""",
            RegexOption.IGNORE_CASE,
        )
    }
}
