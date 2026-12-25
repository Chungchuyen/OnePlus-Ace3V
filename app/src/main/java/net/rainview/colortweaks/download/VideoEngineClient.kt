package net.rainview.colortweaks.download

import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Environment
import android.os.Messenger
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.quicktoolbox.kt.ActivityLog
import com.quicktoolbox.kt.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class VideoQuality(val value: String) {
    BEST("best"),
    P1080("1080"),
    P720("720"),
    P480("480"),
    AUDIO("audio"),
}

data class VideoEngineState(
    val installed: Boolean = false,
    val enabled: Boolean = false,
    val compatible: Boolean = false,
    val signatureMatches: Boolean = false,
    val protocol: Int = 0,
    val versionName: String = "",
    val versionCode: Long = 0L,
    val ytDlpVersion: String = "",
    val updating: Boolean = false,
    val lastError: String = "",
    // Chẩn đoán kết nối gần nhất (mã ngắn, xem recordDiagnostic) và thời
    // điểm kiểm tra; engineInitialized/nativeLibsOk/lastEngineError nhận từ
    // extras của STATUS nếu companion gửi, thiếu thì giữ giá trị cũ/null.
    val diagnostic: String = "",
    val lastCheckAt: Long = 0L,
    val checking: Boolean = false,
    val engineInitialized: Boolean? = null,
    val nativeLibsOk: Boolean? = null,
    val lastEngineError: String = "",
)


/**
 * Cầu nối tới companion Video Engine.
 *
 * Không chạy nền thường trực: chỉ bind khi người dùng mở màn hình/thao tác.
 * Với START và UPDATE_YTDLP, app chính gọi startForegroundService trong lúc
 * người dùng đang thao tác rồi mới bind Messenger, để companion không phải tự
 * nâng foreground từ trạng thái bind trên Android 12+/ColorOS. STATUS, PAUSE
 * và CANCEL chỉ bind. Khi không còn task/update, client tự unbind.
 */
object VideoEngineClient {
    const val PACKAGE_NAME = "com.oneplus.ace3v.videoengine"
    const val SERVICE_CLASS = "com.quicktoolbox.kt.videoengine.VideoEngineService"
    const val WAKE_ACTIVITY_CLASS =
        "com.quicktoolbox.kt.videoengine.NotificationPermissionActivity"
    const val PERMISSION = "com.oneplus.ace3v.permission.VIDEO_ENGINE"
    const val PROTOCOL = 1

    private const val MSG_START = 1
    private const val MSG_PAUSE = 2
    private const val MSG_CANCEL = 3
    private const val MSG_UPDATE_YTDLP = 4
    private const val MSG_STATUS = 5
    private const val MSG_QUERY_TASK = 6

    private const val MSG_PROGRESS = 101
    private const val MSG_COMPLETED = 102
    private const val MSG_FAILED = 103
    private const val MSG_PAUSED = 104
    private const val MSG_STATUS_RESULT = 105
    private const val MSG_UPDATE_RESULT = 106
    private const val MSG_TASK_STATE = 107
    private const val BIND_TIMEOUT_MS = 8_000L
    // Companion không có launcher: cài xong chưa từng mở thì ở trạng thái
    // stopped, Android/ColorOS từ chối bindService (trả false). Mở activity
    // trong suốt của companion một lần để đưa nó khỏi stopped, chờ ngắn
    // chừng này rồi bind lại.
    private const val WAKE_RETRY_DELAY_MS = 700L
    private const val MIN_COMPANION_VERSION_CODE = 6L // ban companion dau tien cua OnePlus Ace3V (v1.0.5)

    // Chờ companion phản hồi (STATUS/START/QUERY) tối đa chừng này; quá hạn
    // tự thử lại một lần (nối lại + gửi lại) rồi báo lỗi rõ, không kẹt
    // "Đang chờ Video Engine" vô hạn. Chỉ chạy khi người dùng đang tải,
    // không phải vòng nền thường trực.
    private const val COMPANION_REPLY_TIMEOUT_MS = 15_000L
    // Sau khi đã gửi UPDATE_YTDLP, chờ UPDATE_RESULT tối đa chừng này rồi
    // báo lỗi rõ, không kẹt nút "Đang cập nhật" vô hạn.
    private const val UPDATE_RESULT_TIMEOUT_MS = 5L * 60L * 1000L
    private const val MAX_COMPANION_APK_BYTES = 200L * 1024L * 1024L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val pendingMessages = ArrayDeque<Message>()
    private val activeTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val lastPersistAt = ConcurrentHashMap<String, Long>()
    private val userPausedTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val userCancelledTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingStartTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val queryTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val adoptingTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val awaitingCompanionTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val watchdogAttempts = ConcurrentHashMap<String, Int>()
    private val watchdogGenerations = ConcurrentHashMap<String, Int>()
    private val installMutex = Mutex()

    @Volatile
    private var statusKnown = false

    @Volatile
    private var pendingUpdateChannel: String? = null

    @Volatile
    private var bindGeneration = 0

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var remoteMessenger: Messenger? = null

    @Volatile
    private var binding = false

    @Volatile
    private var bound = false

    @Volatile
    private var statusRequested = false

    // Đã xin STATUS và đang chờ STATUS_RESULT (kể cả khi đã gửi xong):
    // releaseIfIdle không được unbind trong lúc này, unbind có thể giết
    // tiến trình companion bind-only trước khi nó kịp trả STATUS.
    @Volatile
    private var statusAwaitingReply = false

    @Volatile
    private var diagnosticPending = false

    @Volatile
    private var updateAwaitingResult = false

    @Volatile
    private var updateAttempts = 0

    @Volatile
    private var statusWatchdogGeneration = 0

    @Volatile
    private var diagnosticWatchdogGeneration = 0

    @Volatile
    private var updateWatchdogGeneration = 0

    // Đã thử đánh thức companion (mở activity) + bind lại trong lượt nối
    // hiện tại chưa; reset khi nối thành công hoặc resetConnection.
    @Volatile
    private var wakeRetryDone = false

    // Chuỗi bước chẩn đoán gần nhất, hiện nối nhau ở Cài đặt tải xuống.
    private val diagnosticTrail = ArrayDeque<String>()

    private val _state = MutableStateFlow(VideoEngineState())
    val state: StateFlow<VideoEngineState> = _state.asStateFlow()

    private val replyMessenger = Messenger(Handler(Looper.getMainLooper()) { message ->
        handleReply(message)
        true
    })

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            synchronized(lock) { bindGeneration++ }
            val messenger = service?.let(::Messenger)
            val queued: List<Message>
            synchronized(lock) {
                remoteMessenger = messenger
                binding = false
                bound = messenger != null
                queued = pendingMessages.toList()
                pendingMessages.clear()
            }
            if (messenger == null) {
                recordDiagnostic("bind_failed:null_binder")
                failPendingCommands(
                    "video_engine_bind_failed",
                    allowUpdateRetry = true,
                )
                return
            }
            wakeRetryDone = false
            recordDiagnostic("bind_ok")
            queued.forEach { queuedMessage ->
                runCatching { messenger.send(queuedMessage) }
                    .onFailure { handleSendFailure(queuedMessage, it) }
            }
            if (statusRequested || statusAwaitingReply) {
                statusRequested = false
                sendMessage(MSG_STATUS, Bundle(), startForeground = false)
            }
            releaseIfIdleDelayed()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(lock) {
                bindGeneration++
                remoteMessenger = null
                binding = false
                bound = false
                pendingMessages.clear()
            }
            // Không kết luận task đã dừng chỉ vì Messenger đứt: companion có
            // thể vẫn tải xong và lưu terminal result để QUERY_TASK đối soát.
            activeTaskIds.forEach { DownloadEngine.setExternalSpeed(it, 0L) }
            statusKnown = false
            statusRequested = false
            statusAwaitingReply = false
            diagnosticPending = false
            pendingUpdateChannel = null
            updateAwaitingResult = false
            statusWatchdogGeneration++
            diagnosticWatchdogGeneration++
            updateWatchdogGeneration++
            _state.value = _state.value.copy(
                updating = false,
                checking = false,
                lastError = "video_engine_disconnected",
            )
            recordDiagnostic("disconnected")
        }

        override fun onBindingDied(name: ComponentName?) {
            handleBindingDead("binding_died", "video_engine_binding_died")
        }

        override fun onNullBinding(name: ComponentName?) {
            handleBindingDead("null_binding", "video_engine_null_binding")
        }
    }

    /** Binding chết hẳn/null: ghi chẩn đoán, fail mọi lệnh đang chờ rõ ràng. */
    private fun handleBindingDead(diagnostic: String, error: String) {
        synchronized(lock) {
            bindGeneration++
            remoteMessenger = null
            binding = false
            bound = false
        }
        activeTaskIds.forEach { DownloadEngine.setExternalSpeed(it, 0L) }
        statusKnown = false
        failPendingCommands(error)
        recordDiagnostic(diagnostic)
        // Binding đã chết: phải unbind mới bind lại được lần sau.
        appContext?.let { context ->
            runCatching { context.unbindService(connection) }
        }
    }

    /** Link luồng phim HLS (.m3u8) / DASH (.mpd), kể cả có query phía sau. */
    fun isStreamUrl(input: String): Boolean {
        val uri = normalizedUri(input) ?: return false
        val path = uri.path.orEmpty().lowercase(Locale.ROOT)
        return path.endsWith(".m3u8") || path.endsWith(".mpd")
    }

    fun isVideoUrl(input: String): Boolean {
        val uri = normalizedUri(input) ?: return false
        if (isStreamUrl(input)) return true
        if (isDirectFileUri(uri)) return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.path.orEmpty().lowercase(Locale.ROOT)
        val segments = path.split('/').filter { it.isNotBlank() }
        fun hostMatches(domain: String): Boolean =
            host == domain || host.endsWith(".$domain")

        return when {
            hostMatches("youtu.be") -> segments.size == 1 &&
                segments[0] !in setOf("playlist", "channel", "results")
            hostMatches("youtube.com") -> when {
                path == "/watch" -> !uri.getQueryParameter("v").isNullOrBlank()
                segments.size >= 2 && segments[0] in
                    setOf("shorts", "live", "embed", "v", "clip") -> true
                else -> false
            }
            hostMatches("fb.watch") -> segments.isNotEmpty()
            hostMatches("facebook.com") -> when {
                path == "/watch" || path.startsWith("/watch/") ->
                    !uri.getQueryParameter("v").isNullOrBlank() || segments.size >= 2
                segments.size >= 2 && segments[0] in setOf("reel", "reels") -> true
                segments.size >= 3 && segments[0] == "share" &&
                    segments[1] in setOf("v", "r") -> true
                segments.size >= 3 && segments[1] == "videos" -> true
                segments.size >= 3 && segments[1] == "live" -> true
                path == "/story.php" || path == "/permalink.php" ->
                    !uri.getQueryParameter("story_fbid").isNullOrBlank()
                else -> false
            }
            hostMatches("vm.tiktok.com") || hostMatches("vt.tiktok.com") ->
                segments.isNotEmpty()
            hostMatches("tiktok.com") -> when {
                segments.size >= 3 && segments[0].startsWith("@") &&
                    segments[1] == "video" -> true
                segments.size >= 2 && segments[0] == "t" -> true
                segments.size == 2 && segments[0] == "v" -> true
                else -> false
            }
            else -> false
        }
    }

    /** Trang profile/channel/search/playlist của FB/TT/YT: không đưa vào yt-dlp. */
    fun isUnsupportedVideoPageUrl(input: String): Boolean {
        val uri = normalizedUri(input) ?: return false
        if (isDirectFileUri(uri) || isVideoUrl(input)) return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        fun hostMatches(domain: String): Boolean =
            host == domain || host.endsWith(".$domain")
        return hostMatches("youtube.com") || hostMatches("youtu.be") ||
            hostMatches("facebook.com") || hostMatches("fb.watch") ||
            hostMatches("tiktok.com")
    }

    fun normalizedVideoUrl(input: String): String =
        DownloadEngine.extractUrl(input) ?: input.trim()

    private fun normalizedUri(input: String): Uri? {
        val url = DownloadEngine.extractUrl(input) ?: return null
        return runCatching { Uri.parse(url) }.getOrNull()
            ?.takeIf { !it.host.isNullOrBlank() }
    }

    private fun isDirectFileUri(uri: Uri): Boolean {
        val path = uri.path.orEmpty().lowercase(Locale.ROOT)
        val directExtensions = listOf(
            ".apk", ".zip", ".rar", ".7z", ".tar", ".gz", ".xz",
            ".mp4", ".mkv", ".webm", ".mov", ".avi",
            ".mp3", ".m4a", ".aac", ".flac", ".wav", ".ogg",
            ".pdf", ".epub", ".iso", ".bin", ".exe", ".msi", ".dmg",
        )
        return directExtensions.any { path.endsWith(it) }
    }

    fun sourceLabel(input: String): String {
        val uri = normalizedUri(input)
        val host = uri?.host.orEmpty().lowercase(Locale.ROOT)
        val path = uri?.path.orEmpty().lowercase(Locale.ROOT)
        return when {
            path.endsWith(".m3u8") -> "HLS"
            path.endsWith(".mpd") -> "DASH"
            host == "youtu.be" || host.endsWith(".youtu.be") ||
                host == "youtube.com" || host.endsWith(".youtube.com") -> "YouTube"
            host == "fb.watch" || host.endsWith(".fb.watch") ||
                host == "facebook.com" || host.endsWith(".facebook.com") -> "Facebook"
            host == "tiktok.com" || host.endsWith(".tiktok.com") -> "TikTok"
            else -> "Video"
        }
    }

    fun normalizeQualityValue(raw: String?): String =
        when (raw?.trim()?.lowercase(Locale.ROOT)?.removeSuffix("p")) {
            "1080", "720", "480", "audio" ->
                raw.trim().lowercase(Locale.ROOT).removeSuffix("p")
            else -> VideoQuality.BEST.value
        }

    fun requestCompanionNotificationPermission(
        context: Context,
        force: Boolean = true,
    ): Boolean {
        val current = refresh(context)
        if (!current.installed || !current.enabled) return false
        if (context.packageManager.checkPermission(
                android.Manifest.permission.POST_NOTIFICATIONS,
                PACKAGE_NAME,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val intent = Intent().apply {
            component = ComponentName(
                PACKAGE_NAME,
                "com.quicktoolbox.kt.videoengine.NotificationPermissionActivity",
            )
            putExtra("force", force)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent); true }
            .getOrDefault(false)
    }

    fun refresh(context: Context, requestStatus: Boolean = false): VideoEngineState {
        val app = context.applicationContext
        appContext = app
        DownloadStore.init(app)
        val companion = ApkTools.installedInfo(app, PACKAGE_NAME)
        val main = ApkTools.installedInfo(app, app.packageName)
        val enabled = companion != null && runCatching {
            app.packageManager.getApplicationInfo(PACKAGE_NAME, 0).enabled
        }.getOrDefault(false)
        val signatureMatches = companion != null &&
            ApkTools.exactSameSigner(companion, main)
        val current = _state.value
        if (companion == null || !enabled || !signatureMatches) {
            statusKnown = false
        }
        val protocolCompatible = statusKnown && current.protocol == PROTOCOL
        val next = current.copy(
            installed = companion != null,
            enabled = enabled,
            signatureMatches = signatureMatches,
            compatible = companion != null && enabled && signatureMatches &&
                protocolCompatible,
            versionName = companion?.versionName.orEmpty(),
            versionCode = companion?.longVersionCode ?: 0L,
            protocol = if (companion == null || !statusKnown) 0 else current.protocol,
            ytDlpVersion = if (companion == null) "" else current.ytDlpVersion,
            engineInitialized = if (companion == null) {
                null
            } else {
                current.engineInitialized
            },
            nativeLibsOk = if (companion == null) null else current.nativeLibsOk,
            lastEngineError = if (companion == null) "" else current.lastEngineError,
            lastError = when {
                companion == null -> ""
                !enabled -> "video_engine_disabled"
                companion.longVersionCode in 1 until MIN_COMPANION_VERSION_CODE ->
                    "video_engine_version_too_old"
                !signatureMatches -> "video_engine_signature_mismatch"
                statusKnown && current.protocol != PROTOCOL ->
                    "video_engine_protocol_mismatch"
                else -> current.lastError
            },
        )
        _state.value = next

        if (requestStatus && next.installed && next.enabled && signatureMatches) {
            requestStatus(app)
        }
        return next
    }

    private fun requestStatus(context: Context) {
        statusRequested = true
        statusAwaitingReply = true
        armStatusWatchdog()
        if (remoteMessenger != null) {
            statusRequested = false
            sendMessage(MSG_STATUS, Bundle(), startForeground = false)
        } else if (!bind(context)) {
            // bind() đã ghi diagnostic bind_failed:<lý do>; không chờ nữa.
            // Task/update đang chờ STATUS vẫn có watchdog riêng để thử lại.
            statusRequested = false
            statusAwaitingReply = false
            statusWatchdogGeneration++
            if (diagnosticPending) {
                diagnosticPending = false
                diagnosticWatchdogGeneration++
                _state.value = _state.value.copy(checking = false)
            }
        }
    }

    /**
     * Ghi mã chẩn đoán ngắn + thời điểm, hiện ở Cài đặt tải xuống. Giữ vài
     * bước gần nhất nối nhau (bind1 → wake → bind2 → status) để nhìn một
     * ảnh là biết kẹt ở bước nào.
     */
    private fun recordDiagnostic(code: String) {
        val trail = synchronized(lock) {
            if (diagnosticTrail.lastOrNull() != code) {
                diagnosticTrail.addLast(code)
                while (diagnosticTrail.size > 6) diagnosticTrail.removeFirst()
            }
            diagnosticTrail.joinToString(" → ")
        }
        _state.value = _state.value.copy(
            diagnostic = trail,
            lastCheckAt = System.currentTimeMillis(),
        )
    }

    private fun clearDiagnosticTrail() {
        synchronized(lock) { diagnosticTrail.clear() }
    }

    /** Quyền signature VIDEO_ENGINE có được cấp cho app chính không. */
    private fun permissionGranted(context: Context): Boolean =
        runCatching {
            context.checkSelfPermission(PERMISSION) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    private fun permissionTag(context: Context): String =
        if (permissionGranted(context)) "perm=granted" else "perm=denied"

    /**
     * Mở activity trong suốt của companion một lần để đưa nó khỏi trạng
     * thái stopped (cài xong chưa từng mở). Activity tự đóng ngay, extra
     * wake=true để không xin quyền thông báo. Trả true nếu mở được.
     */
    private fun wakeCompanion(context: Context): Boolean {
        val intent = Intent().apply {
            component = ComponentName(PACKAGE_NAME, WAKE_ACTIVITY_CLASS)
            putExtra("wake", true)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
        }
        return try {
            context.startActivity(intent)
            recordDiagnostic("wake_ok")
            true
        } catch (error: Throwable) {
            recordDiagnostic(
                "wake_failed:" + exceptionName(error) +
                    ";" + permissionTag(context),
            )
            false
        }
    }

    private fun exceptionName(error: Throwable): String =
        error.javaClass.simpleName.ifBlank { error.javaClass.name }

    /**
     * STATUS không về trong 15 giây: ghi status_timeout và thôi giữ binding.
     * Không tự fail task/update ở đây vì chúng có watchdog riêng (thử lại
     * một lần rồi mới báo lỗi); riêng lượt kiểm tra kết nối cũng vậy.
     */
    private fun armStatusWatchdog() {
        val generation = ++statusWatchdogGeneration
        Handler(Looper.getMainLooper()).postDelayed({
            if (generation != statusWatchdogGeneration || !statusAwaitingReply) {
                return@postDelayed
            }
            statusAwaitingReply = false
            statusRequested = false
            recordDiagnostic("status_timeout")
            releaseIfIdleDelayed()
        }, COMPANION_REPLY_TIMEOUT_MS)
    }

    private fun armDiagnosticWatchdog() {
        val generation = ++diagnosticWatchdogGeneration
        Handler(Looper.getMainLooper()).postDelayed({
            if (generation != diagnosticWatchdogGeneration || !diagnosticPending) {
                return@postDelayed
            }
            diagnosticPending = false
            statusAwaitingReply = false
            statusRequested = false
            _state.value = _state.value.copy(checking = false)
            recordDiagnostic("status_timeout")
            releaseIfIdleDelayed()
        }, COMPANION_REPLY_TIMEOUT_MS)
    }

    /**
     * Kiểm tra kết nối thủ công: reset nối (khi không bận tải/cập nhật),
     * bind + xin STATUS ngay, watchdog 15 giây ghi kết quả vào diagnostic.
     * Bấm được bất cứ lúc nào companion đã cài, kể cả khi chưa tương thích.
     */
    fun testConnection(context: Context) {
        val app = context.applicationContext
        appContext = app
        val current = refresh(app)
        if (!current.installed) {
            diagnosticPending = false
            _state.value = _state.value.copy(checking = false)
            recordDiagnostic("not_installed")
            return
        }
        diagnosticPending = true
        _state.value = _state.value.copy(checking = true)
        clearDiagnosticTrail()
        recordDiagnostic("checking;" + permissionTag(app))
        val busy = activeTaskIds.isNotEmpty() ||
            pendingStartTaskIds.isNotEmpty() || queryTaskIds.isNotEmpty() ||
            _state.value.updating || pendingUpdateChannel != null ||
            updateAwaitingResult
        if (!busy) {
            // Nối cũ có thể đã chết im lặng: bỏ hẳn rồi bind lại từ đầu.
            // Đang tải/cập nhật thì giữ nguyên nối, chỉ xin STATUS thêm.
            resetConnection(app)
        }
        requestStatus(app)
        if (diagnosticPending) {
            armDiagnosticWatchdog()
        }
    }

    /** Đối soát task video khi mở lại màn hình bằng QUERY_TASK của companion. */
    fun reattachRunningTasks(context: Context) {
        val app = context.applicationContext
        DownloadStore.init(app)
        val candidates = DownloadStore.tasks.value.filter { task ->
            task.kind == DownloadKind.VIDEO && (
                task.status == DownloadStatus.RUNNING ||
                    task.status == DownloadStatus.QUEUED ||
                    (task.status == DownloadStatus.PAUSED &&
                        (task.error.isBlank() || task.error == "interrupted" ||
                            task.error == "video_engine_disconnected" ||
                            task.error == "video_engine_unavailable"))
                )
        }
        val current = refresh(app)
        if (!current.installed || !current.enabled || !current.signatureMatches) {
            candidates.forEach { task ->
                if (task.status == DownloadStatus.RUNNING ||
                    task.status == DownloadStatus.QUEUED
                ) {
                    markTaskPaused(
                        task.id,
                        if (!current.installed) {
                            "video_engine_not_installed"
                        } else if (!current.enabled) {
                            "video_engine_disabled"
                        } else {
                            "video_engine_signature_mismatch"
                        },
                    )
                }
            }
            return
        }
        // File video đã tải xong từ trước có thể vẫn do companion sở hữu
        // (app chính Mở/Chia sẻ/Xoá bị từ chối quyền): hỏi lại companion
        // để được cấp quyền rồi nhận quyền sở hữu file.
        scope.launch {
            DownloadStore.tasks.value
                .filter { task ->
                    task.kind == DownloadKind.VIDEO &&
                        task.status == DownloadStatus.COMPLETED &&
                        task.contentUri.isNotBlank() &&
                        !isOwnedByMainApp(app, Uri.parse(task.contentUri))
                }
                .forEach { task -> queryTask(app, task.id) }
        }
        candidates.forEach { task ->
            if (task.status == DownloadStatus.QUEUED) {
                // Task còn chờ mà companion chưa nhận (hoặc app vừa mở lại):
                // gửi lại START thay vì chỉ hỏi trạng thái. Companion đã có
                // task này thì tự trả tiến trình, không tải trùng.
                startTask(app, task)
            } else {
                queryTask(app, task.id)
            }
        }
    }

    fun enqueue(
        context: Context,
        url: String,
        quality: VideoQuality,
        sourceLabel: String = sourceLabel(url),
    ): DownloadTask {
        val app = context.applicationContext
        DownloadStore.init(app)
        val cleanUrl = DownloadEngine.extractUrl(url) ?: url.trim()
        DownloadStore.tasks.value.firstOrNull { existing ->
            existing.kind == DownloadKind.VIDEO &&
                existing.status != DownloadStatus.COMPLETED &&
                existing.url == cleanUrl &&
                normalizeQualityValue(existing.quality) == quality.value
        }?.let { existing ->
            if (existing.status == DownloadStatus.QUEUED ||
                existing.status == DownloadStatus.PAUSED ||
                existing.status == DownloadStatus.FAILED
            ) {
                resume(app, existing.id)
            }
            return DownloadStore.task(existing.id) ?: existing
        }

        if (isUnsupportedVideoPageUrl(cleanUrl)) {
            val failed = DownloadTask(
                url = cleanUrl,
                fileName = "Video $sourceLabel.mp4",
                mimeType = "video/mp4",
                status = DownloadStatus.FAILED,
                error = "unsupported_url",
                sourceLabel = sourceLabel,
                kind = DownloadKind.VIDEO,
                quality = quality.value,
                etaSeconds = -1L,
            )
            DownloadStore.addTask(failed)
            return failed
        }
        val audio = quality == VideoQuality.AUDIO
        val task = DownloadTask(
            url = cleanUrl,
            fileName = if (audio) "Video $sourceLabel.m4a" else "Video $sourceLabel.mp4",
            mimeType = if (audio) "audio/mp4" else "video/mp4",
            status = DownloadStatus.QUEUED,
            sourceLabel = sourceLabel,
            kind = DownloadKind.VIDEO,
            quality = quality.value,
            progressPercent = 0f,
            etaSeconds = -1L,
            phase = "queued",
        )
        DownloadStore.addTask(task)
        startTask(app, task)
        return DownloadStore.task(task.id) ?: task
    }

    fun resume(context: Context, taskId: String) {
        val app = context.applicationContext
        DownloadStore.init(app)
        val task = DownloadStore.task(taskId) ?: return
        if (task.kind != DownloadKind.VIDEO) return
        userPausedTaskIds.remove(taskId)
        userCancelledTaskIds.remove(taskId)
        DownloadStore.updateTask(taskId) {
            it.quality = normalizeQualityValue(it.quality)
            it.status = DownloadStatus.QUEUED
            it.error = ""
            it.phase = "queued"
        }
        startTask(app, DownloadStore.task(taskId) ?: task)
    }

    fun pause(taskId: String) {
        val task = DownloadStore.task(taskId) ?: return
        if (task.kind != DownloadKind.VIDEO) return
        userPausedTaskIds += taskId
        userCancelledTaskIds.remove(taskId)
        pendingStartTaskIds.remove(taskId)
        companionReplied(taskId)
        DownloadStore.updateTask(taskId) {
            if (it.status == DownloadStatus.RUNNING ||
                it.status == DownloadStatus.QUEUED
            ) {
                it.status = DownloadStatus.PAUSED
                it.error = "paused"
                it.phase = ""
            }
        }
        DownloadEngine.setExternalSpeed(taskId, 0L)
        activeTaskIds.remove(taskId)
        val context = appContext
        if (context != null && refresh(context).installed) {
            sendMessage(
                MSG_PAUSE,
                Bundle().apply { putString("taskId", taskId) },
                startForeground = false,
            )
        }
        releaseIfIdleDelayed()
    }

    fun cancel(context: Context, taskId: String, removeTask: Boolean = true) {
        val app = context.applicationContext
        DownloadStore.init(app)
        val task = DownloadStore.task(taskId)
        userCancelledTaskIds += taskId
        userPausedTaskIds.remove(taskId)
        pendingStartTaskIds.remove(taskId)
        companionReplied(taskId)
        queryTaskIds.remove(taskId)
        activeTaskIds.remove(taskId)
        DownloadEngine.setExternalSpeed(taskId, 0L)
        if (refresh(app).installed) {
            sendMessage(
                MSG_CANCEL,
                Bundle().apply { putString("taskId", taskId) },
                startForeground = false,
            )
        }
        task?.contentUri?.takeIf { it.isNotBlank() }?.let { uri ->
            runCatching { app.contentResolver.delete(Uri.parse(uri), null, null) }
        }
        if (removeTask) {
            DownloadStore.removeTask(taskId)
        } else {
            DownloadStore.updateTask(taskId) {
                it.status = DownloadStatus.PAUSED
                it.error = "paused"
                it.phase = ""
            }
        }
        releaseIfIdleDelayed()
    }

    /** Nhờ companion xoá file đã tải xong mà app chính chưa sở hữu. */
    fun deleteCompanionFile(context: Context, taskId: String) {
        val app = context.applicationContext
        appContext = app
        if (!refresh(app).installed) return
        sendMessage(
            MSG_CANCEL,
            Bundle().apply { putString("taskId", taskId) },
            startForeground = false,
        )
        releaseIfIdleDelayed()
    }

    fun updateYtDlp(context: Context, channel: String) {
        val app = context.applicationContext
        if (_state.value.updating) return
        val current = refresh(app)
        if (!current.installed) {
            _state.value = current.copy(lastError = "video_engine_not_installed")
            return
        }
        if (!current.enabled) {
            _state.value = current.copy(lastError = "video_engine_disabled")
            return
        }
        if (!current.signatureMatches) {
            _state.value = current.copy(lastError = "video_engine_signature_mismatch")
            return
        }
        _state.value = current.copy(updating = true, lastError = "")
        pendingUpdateChannel = if (channel == "nightly") "nightly" else "stable"
        updateAttempts = 0
        updateAwaitingResult = false
        // Watchdog giai đoạn chờ STATUS/dispatch: 15 giây không dispatch
        // được thì nối lại gửi lại một lần, vẫn không được thì báo lỗi rõ.
        armUpdateWatchdog(COMPANION_REPLY_TIMEOUT_MS, awaitingResult = false)
        if (!statusKnown || current.protocol != PROTOCOL) {
            requestStatus(app)
            return
        }
        dispatchPendingUpdate(app)
    }

    private fun dispatchPendingUpdate(context: Context) {
        val channel = pendingUpdateChannel ?: return
        pendingUpdateChannel = null
        requestCompanionNotificationPermission(context, force = false)
        val sent = sendMessage(
            MSG_UPDATE_YTDLP,
            Bundle().apply { putString("channel", channel) },
            startForeground = true,
        )
        if (sent) {
            updateAwaitingResult = true
            // Đã dispatch: chờ UPDATE_RESULT tối đa 5 phút. Companion trả
            // lời (UPDATE_RESULT) là tắt watchdog này.
            armUpdateWatchdog(UPDATE_RESULT_TIMEOUT_MS, awaitingResult = true)
            return
        }
        // sendMessage/bind/startForegroundService đã ghi diagnostic kèm tên
        // exception; thử nối lại một lần qua STATUS rồi mới fail hẳn.
        if (updateAttempts < 1) {
            updateAttempts++
            pendingUpdateChannel = channel
            statusKnown = false
            resetConnection(context)
            armUpdateWatchdog(COMPANION_REPLY_TIMEOUT_MS, awaitingResult = false)
            requestStatus(context)
        } else {
            updateWatchdogGeneration++
            updateAwaitingResult = false
            _state.value = _state.value.copy(
                updating = false,
                lastError = "video_engine_unavailable",
            )
            releaseIfIdleDelayed()
        }
    }

    private fun armUpdateWatchdog(timeoutMs: Long, awaitingResult: Boolean) {
        val generation = ++updateWatchdogGeneration
        Handler(Looper.getMainLooper()).postDelayed({
            if (generation != updateWatchdogGeneration ||
                !_state.value.updating ||
                updateAwaitingResult != awaitingResult
            ) {
                return@postDelayed
            }
            if (awaitingResult) {
                failUpdateTimeout("update_timeout")
                return@postDelayed
            }
            val context = appContext
            if (updateAttempts >= 1 || context == null ||
                pendingUpdateChannel == null
            ) {
                failUpdateTimeout("status_timeout")
                return@postDelayed
            }
            // Nối lại từ đầu rồi xin STATUS để dispatch lại một lần.
            updateAttempts++
            recordDiagnostic("status_timeout")
            statusKnown = false
            resetConnection(context)
            armUpdateWatchdog(COMPANION_REPLY_TIMEOUT_MS, awaitingResult = false)
            requestStatus(context)
        }, timeoutMs)
    }

    private fun failUpdateTimeout(diagnostic: String) {
        updateWatchdogGeneration++
        pendingUpdateChannel = null
        updateAwaitingResult = false
        _state.value = _state.value.copy(
            updating = false,
            lastError = "video_engine_update_timeout",
        )
        recordDiagnostic(diagnostic)
        releaseIfIdleDelayed()
    }

    /**
     * Cài/cập nhật companion từ file APK người dùng chọn (repo GitHub private,
     * không tự tải từ Release). Copy vào cache/reports/videoengine (FileProvider
     * hiện có), kiểm tra đúng package, versionCode không cũ hơn app chính và
     * chữ ký khớp chính xác app chính rồi mới mở trình cài đặt.
     */
    suspend fun installFromUri(context: Context, uri: Uri): Result<Unit> {
        if (!installMutex.tryLock()) {
            return Result.failure(IOException("video_engine_install_in_progress"))
        }
        return try {
            installFromUriLocked(context, uri)
        } finally {
            installMutex.unlock()
        }
    }

    private suspend fun installFromUriLocked(
        context: Context,
        uri: Uri,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        refresh(app)
        _state.value = _state.value.copy(lastError = "")
        val result = runCatching {
            ensureInstallPermission(app)
            val directory = File(app.cacheDir, "reports/videoengine").apply { mkdirs() }
            directory.listFiles()?.forEach { it.delete() }
            val partFile = File(directory, "videoengine.apk.part")
            val apkFile = File(directory, "OnePlusAce3V-VideoEngine.apk")
            val input = app.contentResolver.openInputStream(uri)
                ?: throw IOException("video_engine_file_unreadable")
            input.use { stream ->
                partFile.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        copied += read
                        if (copied > MAX_COMPANION_APK_BYTES) {
                            throw IOException("video_engine_file_too_large")
                        }
                        output.write(buffer, 0, read)
                    }
                    if (copied <= 0L) throw IOException("video_engine_file_unreadable")
                }
            }
            if (apkFile.exists()) apkFile.delete()
            if (!partFile.renameTo(apkFile)) {
                partFile.copyTo(apkFile, overwrite = true)
                partFile.delete()
            }
            val archive = ApkTools.readArchiveFile(app, apkFile)
                ?: throw IOException("video_engine_apk_invalid")
            if (archive.packageName != PACKAGE_NAME) {
                throw IOException("video_engine_package_mismatch")
            }
            if (archive.longVersionCode < BuildConfig.VERSION_CODE.toLong()) {
                throw IOException("video_engine_version_too_old")
            }
            val main = ApkTools.installedInfo(app, app.packageName)
            if (!ApkTools.exactSameSigner(archive, main)) {
                throw IOException("video_engine_signature_mismatch")
            }
            ensureInstallPermission(app)
            withContext(Dispatchers.Main) {
                DownloadActions.installApkFile(app, apkFile).getOrThrow()
            }
            Unit
        }
        if (result.isFailure) {
            File(app.cacheDir, "reports/videoengine/videoengine.apk.part").delete()
        }
        _state.value = _state.value.copy(
            lastError = result.exceptionOrNull()?.message.orEmpty(),
        )
        result
    }

    private fun ensureInstallPermission(context: Context) {
        val settings = DownloadSettings.load(context)
        val usesChosenInstaller = settings.installerEnabled &&
            settings.installerPackage.isNotBlank()
        if (!usesChosenInstaller &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            DownloadActions.openInstallPermissionSettings(context)
            throw IOException("install_permission_needed")
        }
    }

    fun uninstallCompanion(context: Context): Result<Unit> = runCatching {
        releaseIfIdle(force = true)
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$PACKAGE_NAME")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun releaseIfIdle(force: Boolean = false) {
        if (!force) {
            // Không unbind khi còn việc đang chờ companion trả lời: STATUS/
            // chẩn đoán đang chờ, update chưa dispatch/đang chờ kết quả,
            // task đang tải/chờ, hoặc còn message xếp hàng chưa gửi.
            val hasQueuedMessages = synchronized(lock) {
                pendingMessages.isNotEmpty()
            }
            if (activeTaskIds.isNotEmpty() || pendingStartTaskIds.isNotEmpty() ||
                queryTaskIds.isNotEmpty() || _state.value.updating ||
                statusRequested || statusAwaitingReply || diagnosticPending ||
                pendingUpdateChannel != null || updateAwaitingResult ||
                hasQueuedMessages
            ) {
                return
            }
        }
        val context = appContext ?: return
        val shouldUnbind: Boolean
        synchronized(lock) {
            shouldUnbind = bound || binding
            bindGeneration++
            bound = false
            binding = false
            remoteMessenger = null
            pendingMessages.clear()
            statusRequested = false
            statusKnown = false
        }
        statusAwaitingReply = false
        if (force) {
            diagnosticPending = false
            pendingUpdateChannel = null
            updateAwaitingResult = false
            statusWatchdogGeneration++
            diagnosticWatchdogGeneration++
            updateWatchdogGeneration++
            _state.value = _state.value.copy(updating = false, checking = false)
        }
        if (shouldUnbind) {
            runCatching { context.unbindService(connection) }
        }
    }

    private fun startTask(context: Context, task: DownloadTask) {
        userPausedTaskIds.remove(task.id)
        userCancelledTaskIds.remove(task.id)
        if (isUnsupportedVideoPageUrl(task.url)) {
            DownloadStore.updateTask(task.id) {
                it.status = DownloadStatus.FAILED
                it.error = "unsupported_url"
                it.phase = ""
                it.etaSeconds = -1L
            }
            return
        }
        val settings = DownloadSettings.load(context)
        if (settings.wifiOnly && !DownloadEngine.isWifiOrEthernet(context)) {
            pendingStartTaskIds.remove(task.id)
            markTaskPaused(task.id, "wifi_only")
            return
        }
        val current = refresh(context)
        if (!current.installed) {
            markTaskPaused(task.id, "video_engine_not_installed")
            return
        }
        if (!current.enabled) {
            markTaskPaused(task.id, "video_engine_disabled")
            return
        }
        if (!current.signatureMatches) {
            markTaskPaused(task.id, "video_engine_signature_mismatch")
            return
        }
        if (current.versionCode in 1 until MIN_COMPANION_VERSION_CODE) {
            markTaskPaused(task.id, "video_engine_version_too_old")
            return
        }
        if (!statusKnown || current.protocol != PROTOCOL) {
            pendingStartTaskIds += task.id
            activeTaskIds += task.id
            requestStatus(context)
            armCompanionWatchdog(task.id)
            return
        }
        dispatchStart(context, task)
    }

    private fun dispatchStart(context: Context, task: DownloadTask) {
        pendingStartTaskIds.remove(task.id)
        activeTaskIds += task.id
        requestCompanionNotificationPermission(context, force = false)
        val sent = sendMessage(
            MSG_START,
            Bundle().apply {
                putString("taskId", task.id)
                putString("url", normalizedVideoUrl(task.url))
                putString("quality", normalizeQualityValue(task.quality))
                putString("sourceLabel", task.sourceLabel)
                // Kèm cookie phiên của đúng nền tảng (Facebook/YouTube/
                // TikTok, nếu đã đăng nhập) để companion ghi cookies.txt
                // tạm cho yt-dlp. Cookie chỉ đi qua IPC signature, không
                // ghi vào log/chẩn đoán.
                SocialPlatform.fromLabel(sourceLabel(task.url))?.let { platform ->
                    val cookie = SocialSession.cookieEntries(context, platform)
                    if (cookie.isNotBlank()) putString("socialCookie", cookie)
                }
            },
            startForeground = true,
        )
        if (!sent) {
            activeTaskIds.remove(task.id)
            markTaskPaused(task.id, "video_engine_unavailable")
        } else {
            armCompanionWatchdog(task.id)
        }
    }

    private fun queryTask(context: Context, taskId: String) {
        queryTaskIds += taskId
        val sent = sendMessage(
            MSG_QUERY_TASK,
            Bundle().apply { putString("taskId", taskId) },
            startForeground = false,
        )
        if (!sent) {
            queryTaskIds.remove(taskId)
            val task = DownloadStore.task(taskId)
            if (task != null && (task.status == DownloadStatus.RUNNING ||
                    task.status == DownloadStatus.QUEUED)
            ) {
                markTaskPaused(taskId, "video_engine_unavailable")
            }
        } else {
            armCompanionWatchdog(taskId)
        }
    }

    /** Companion đã phản hồi cho task này: tắt đồng hồ chờ. */
    private fun companionReplied(taskId: String) {
        awaitingCompanionTaskIds.remove(taskId)
        watchdogAttempts.remove(taskId)
    }

    private fun armCompanionWatchdog(taskId: String) {
        awaitingCompanionTaskIds += taskId
        val generation = (watchdogGenerations[taskId] ?: 0) + 1
        watchdogGenerations[taskId] = generation
        Handler(Looper.getMainLooper()).postDelayed({
            if (watchdogGenerations[taskId] != generation ||
                taskId !in awaitingCompanionTaskIds
            ) {
                return@postDelayed
            }
            val task = DownloadStore.task(taskId) ?: run {
                companionReplied(taskId)
                return@postDelayed
            }
            if (task.kind != DownloadKind.VIDEO ||
                (task.status != DownloadStatus.QUEUED &&
                    task.status != DownloadStatus.RUNNING) ||
                taskId in userPausedTaskIds || taskId in userCancelledTaskIds
            ) {
                companionReplied(taskId)
                queryTaskIds.remove(taskId)
                releaseIfIdleDelayed()
                return@postDelayed
            }
            val attempt = watchdogAttempts[taskId] ?: 0
            val context = appContext
            if (attempt >= 1 || context == null) {
                // Đã thử lại một lần mà companion vẫn im lặng: dừng chờ,
                // báo lỗi rõ để người dùng bấm Thử lại.
                companionReplied(taskId)
                pendingStartTaskIds.remove(taskId)
                queryTaskIds.remove(taskId)
                activeTaskIds.remove(taskId)
                markTaskPaused(taskId, "video_engine_timeout")
                return@postDelayed
            }
            watchdogAttempts[taskId] = attempt + 1
            // Nối lại từ đầu: bind/STATUS cũ có thể đã chết im lặng
            // (ColorOS giết tiến trình companion) mà client không biết.
            resetConnection(context)
            pendingStartTaskIds.remove(taskId)
            queryTaskIds.remove(taskId)
            if (task.status == DownloadStatus.QUEUED) {
                startTask(context, task)
            } else {
                queryTask(context, taskId)
            }
        }, COMPANION_REPLY_TIMEOUT_MS)
    }

    private fun resetConnection(context: Context) {
        wakeRetryDone = false
        val shouldUnbind: Boolean
        synchronized(lock) {
            shouldUnbind = bound || binding
            bindGeneration++
            bound = false
            binding = false
            remoteMessenger = null
            pendingMessages.clear()
            statusRequested = false
            statusKnown = false
        }
        statusAwaitingReply = false
        statusWatchdogGeneration++
        if (shouldUnbind) {
            runCatching { context.unbindService(connection) }
        }
    }

    private fun markTaskPaused(taskId: String, error: String) {
        companionReplied(taskId)
        DownloadEngine.setExternalSpeed(taskId, 0L)
        DownloadStore.updateTask(taskId) {
            if (it.status != DownloadStatus.COMPLETED) {
                it.status = DownloadStatus.PAUSED
                it.error = error
                it.phase = ""
            }
        }
        _state.value = _state.value.copy(lastError = error)
    }

    private fun serviceIntent(): Intent = Intent().apply {
        component = ComponentName(PACKAGE_NAME, SERVICE_CLASS)
    }

    private fun bind(context: Context): Boolean {
        val current = refresh(context)
        if (!current.installed || !current.enabled || !current.signatureMatches) {
            recordDiagnostic(
                "bind_failed:" + when {
                    !current.installed -> "not_installed"
                    !current.enabled -> "disabled"
                    else -> "signature_mismatch"
                },
            )
            return false
        }
        val generation: Int
        synchronized(lock) {
            if (remoteMessenger != null || binding) return true
            binding = true
            generation = ++bindGeneration
        }
        var bindError: Throwable? = null
        val started = try {
            context.bindService(
                serviceIntent(),
                connection,
                Context.BIND_AUTO_CREATE,
            )
        } catch (error: Throwable) {
            bindError = error
            false
        }
        if (!started) {
            val reason = bindError?.let { exceptionName(it) }
                ?: "bindService_false"
            if (!wakeRetryDone) {
                // Khả nghi nhất: companion ở trạng thái stopped (không có
                // launcher, cài xong chưa từng mở) nên bindService trả
                // false. Đánh thức bằng activity trong suốt rồi bind lại;
                // trong lúc chờ coi như đang bind để lệnh xếp hàng giữ
                // nguyên, watchdog của task/update vẫn chốt hạn.
                wakeRetryDone = true
                recordDiagnostic(
                    "bind1_failed:$reason;" + permissionTag(context),
                )
                if (wakeCompanion(context)) {
                    Handler(Looper.getMainLooper()).postDelayed({
                        val retry = synchronized(lock) {
                            generation == bindGeneration &&
                                remoteMessenger == null
                        }
                        if (!retry) return@postDelayed
                        synchronized(lock) { binding = false }
                        recordDiagnostic("bind2_retry")
                        if (!bind(context)) {
                            failPendingCommands(
                                "video_engine_unavailable",
                                allowUpdateRetry = true,
                            )
                        }
                    }, WAKE_RETRY_DELAY_MS)
                    return true
                }
            }
            synchronized(lock) {
                if (generation == bindGeneration) binding = false
            }
            recordDiagnostic(
                "bind_failed:$reason;" + permissionTag(context),
            )
            return false
        }
        Handler(Looper.getMainLooper()).postDelayed({
            val timedOut = synchronized(lock) {
                generation == bindGeneration && binding && remoteMessenger == null
            }
            if (timedOut) {
                synchronized(lock) {
                    bindGeneration++
                    binding = false
                    bound = false
                    remoteMessenger = null
                    statusKnown = false
                }
                runCatching { context.unbindService(connection) }
                recordDiagnostic("bind_failed:timeout")
                failPendingCommands(
                    "video_engine_unavailable",
                    allowUpdateRetry = true,
                )
            }
        }, BIND_TIMEOUT_MS)
        return true
    }

    private fun sendMessage(what: Int, data: Bundle, startForeground: Boolean): Boolean {
        val context = appContext
        if (context == null) {
            recordDiagnostic("send_failed:no_context")
            return false
        }
        if (startForeground) {
            try {
                ContextCompat.startForegroundService(context, serviceIntent())
            } catch (error: Throwable) {
                recordDiagnostic("start_service_failed:" + exceptionName(error))
                _state.value = _state.value.copy(
                    lastError = "video_engine_start_failed",
                )
                return false
            }
        }
        val message = Message.obtain(null, what).apply {
            this.data = data
            replyTo = replyMessenger
        }
        val messenger = synchronized(lock) { remoteMessenger }
        if (messenger != null) {
            return runCatching {
                messenger.send(message)
                true
            }.getOrElse {
                handleSendFailure(message, it)
                false
            }
        }
        synchronized(lock) { pendingMessages.addLast(message) }
        if (!bind(context)) {
            synchronized(lock) { pendingMessages.remove(message) }
            return false
        }
        return true
    }

    private fun handleSendFailure(message: Message, error: Throwable) {
        val taskId = message.data?.getString("taskId").orEmpty()
        when (message.what) {
            MSG_START, MSG_QUERY_TASK -> if (taskId.isNotBlank()) {
                activeTaskIds.remove(taskId)
                pendingStartTaskIds.remove(taskId)
                queryTaskIds.remove(taskId)
                markTaskPaused(taskId, "video_engine_unavailable")
            }
            MSG_UPDATE_YTDLP -> if (updateAwaitingResult) {
                // Message xếp hàng lúc bind mà gửi hỏng sau khi đã dispatch:
                // fail rõ và tắt watchdog chờ kết quả. Gửi hỏng ngay lúc
                // dispatch thì dispatchPendingUpdate tự nối lại thử lại.
                updateWatchdogGeneration++
                updateAwaitingResult = false
                _state.value = _state.value.copy(updating = false)
            }
            MSG_STATUS -> {
                statusRequested = false
                statusAwaitingReply = false
                statusWatchdogGeneration++
                if (diagnosticPending) {
                    diagnosticPending = false
                    diagnosticWatchdogGeneration++
                    _state.value = _state.value.copy(checking = false)
                }
            }
        }
        _state.value = _state.value.copy(lastError = "video_engine_send_failed")
        recordDiagnostic("send_failed:" + exceptionName(error))
    }

    private fun failPendingCommands(
        error: String,
        allowUpdateRetry: Boolean = false,
    ) {
        val queued: List<Message>
        synchronized(lock) {
            queued = pendingMessages.toList()
            pendingMessages.clear()
            statusRequested = false
        }
        statusAwaitingReply = false
        statusWatchdogGeneration++
        if (diagnosticPending) {
            diagnosticPending = false
            diagnosticWatchdogGeneration++
            _state.value = _state.value.copy(checking = false)
        }
        val pendingStarts = pendingStartTaskIds.toList()
        pendingStartTaskIds.clear()
        val queries = queryTaskIds.toList()
        queryTaskIds.clear()
        val taskIds = buildSet {
            queued.forEach { message ->
                if (message.what == MSG_START || message.what == MSG_QUERY_TASK) {
                    message.data?.getString("taskId")
                        ?.takeIf { it.isNotBlank() }
                        ?.let(::add)
                }
            }
            addAll(pendingStarts)
            addAll(queries)
        }
        taskIds.forEach { taskId ->
            activeTaskIds.remove(taskId)
            val task = DownloadStore.task(taskId)
            if (task != null && (task.status == DownloadStatus.RUNNING ||
                    task.status == DownloadStatus.QUEUED)
            ) {
                markTaskPaused(taskId, error)
            }
        }
        val queuedUpdateChannel = queued
            .firstOrNull { it.what == MSG_UPDATE_YTDLP }
            ?.data?.getString("channel")
        val retryUpdate = allowUpdateRetry && _state.value.updating &&
            updateAttempts < 1 &&
            (pendingUpdateChannel != null || queuedUpdateChannel != null)
        if (retryUpdate) {
            // Bind hỏng/timeout trước khi UPDATE tới companion: nối lại và
            // gửi lại một lần qua STATUS, watchdog 15 giây vẫn chốt hạn.
            updateAttempts++
            if (pendingUpdateChannel == null) {
                pendingUpdateChannel = queuedUpdateChannel ?: "stable"
            }
            updateAwaitingResult = false
            _state.value = _state.value.copy(lastError = error)
            val context = appContext
            if (context != null) {
                statusKnown = false
                resetConnection(context)
                armUpdateWatchdog(
                    COMPANION_REPLY_TIMEOUT_MS,
                    awaitingResult = false,
                )
                requestStatus(context)
            } else {
                failUpdateTimeout("status_timeout")
            }
            return
        }
        if (_state.value.updating || pendingUpdateChannel != null ||
            queuedUpdateChannel != null
        ) {
            pendingUpdateChannel = null
            updateAwaitingResult = false
            updateWatchdogGeneration++
            _state.value = _state.value.copy(updating = false)
        }
        _state.value = _state.value.copy(lastError = error)
    }

    private fun handleReply(message: Message) {
        val data = message.data ?: Bundle.EMPTY
        when (message.what) {
            MSG_PROGRESS -> {
                val taskId = data.getString("taskId").orEmpty()
                if (taskId.isBlank() || taskId in userPausedTaskIds ||
                    taskId in userCancelledTaskIds
                ) {
                    return
                }
                companionReplied(taskId)
                activeTaskIds += taskId
                val speed = data.getLong("speedBytes", 0L)
                DownloadEngine.setExternalSpeed(taskId, speed)
                val now = System.currentTimeMillis()
                val persist = now - (lastPersistAt[taskId] ?: 0L) >= 2_000L
                if (persist) lastPersistAt[taskId] = now
                DownloadStore.updateTask(taskId, persist = persist) { task ->
                    if (task.kind != DownloadKind.VIDEO ||
                        task.status == DownloadStatus.COMPLETED
                    ) {
                        return@updateTask
                    }
                    task.status = DownloadStatus.RUNNING
                    task.error = ""
                    task.progressPercent = data.getFloat("progress", task.progressPercent)
                        .coerceIn(0f, 100f)
                    task.etaSeconds = data.getLong("etaSeconds", -1L)
                    task.phase = data.getString("phase").orEmpty()
                    data.getString("title")?.takeIf { it.isNotBlank() }?.let {
                        task.title = it
                    }
                    data.getString("fileName")?.takeIf { it.isNotBlank() }?.let {
                        task.fileName = DownloadEngine.sanitizeFileName(it)
                    }
                    val total = data.getLong("totalBytes", -1L)
                    if (total > 0) task.totalBytes = total
                    val downloaded = data.getLong("downloadedBytes", -1L)
                    if (downloaded >= 0) task.downloadedBytes = downloaded
                }
            }

            MSG_COMPLETED -> {
                val taskId = data.getString("taskId").orEmpty()
                if (taskId.isBlank()) return
                companionReplied(taskId)
                if (taskId in userCancelledTaskIds) {
                    data.getString("contentUri")?.takeIf { it.isNotBlank() }?.let { uri ->
                        appContext?.let { context ->
                            runCatching {
                                context.contentResolver.delete(Uri.parse(uri), null, null)
                            }
                        }
                    }
                    return
                }
                userPausedTaskIds.remove(taskId)
                activeTaskIds.remove(taskId)
                lastPersistAt.remove(taskId)
                DownloadEngine.setExternalSpeed(taskId, 0L)
                DownloadStore.updateTask(taskId) { task ->
                    task.status = DownloadStatus.COMPLETED
                    task.error = ""
                    task.phase = ""
                    task.progressPercent = 100f
                    task.etaSeconds = 0L
                    task.completedAt = System.currentTimeMillis()
                    data.getString("fileName")?.takeIf { it.isNotBlank() }?.let {
                        task.fileName = DownloadEngine.sanitizeFileName(it)
                    }
                    data.getString("contentUri")?.takeIf { it.isNotBlank() }?.let {
                        task.contentUri = it
                    }
                    data.getString("mimeType")?.takeIf { it.isNotBlank() }?.let {
                        task.mimeType = it
                    }
                    val total = data.getLong("totalBytes", -1L)
                    if (total > 0) {
                        task.totalBytes = total
                        task.downloadedBytes = total
                    }
                    data.getString("title")?.takeIf { it.isNotBlank() }?.let {
                        task.title = it
                    }
                }
                val context = appContext
                val task = DownloadStore.task(taskId)
                if (context != null && task != null) {
                    ActivityLog.record(
                        context, ActivityLog.SRC_APP,
                        "Tải video xong: " + task.title.ifBlank { task.fileName }
                    )
                    DownloadNotifications.showCompleted(context, task)
                    adoptCompletedFile(context, taskId)
                }
                releaseIfIdleDelayed()
            }

            MSG_FAILED -> {
                val taskId = data.getString("taskId").orEmpty()
                if (taskId.isBlank() || taskId in userPausedTaskIds ||
                    taskId in userCancelledTaskIds
                ) {
                    return
                }
                companionReplied(taskId)
                activeTaskIds.remove(taskId)
                lastPersistAt.remove(taskId)
                DownloadEngine.setExternalSpeed(taskId, 0L)
                val error = data.getString("error").orEmpty()
                    .ifBlank { "video_download_failed" }
                DownloadStore.updateTask(taskId) { task ->
                    if (task.status != DownloadStatus.COMPLETED) {
                        task.status = DownloadStatus.FAILED
                        task.error = error
                        task.phase = ""
                        task.etaSeconds = -1L
                    }
                }
                val context = appContext
                val task = DownloadStore.task(taskId)
                if (context != null && task != null) {
                    ActivityLog.record(
                        context, ActivityLog.SRC_APP,
                        "Tải video thất bại: " + task.title.ifBlank { task.fileName },
                        true
                    )
                    DownloadNotifications.showFailed(context, task)
                }
                _state.value = _state.value.copy(lastError = error)
                releaseIfIdleDelayed()
            }

            MSG_PAUSED -> {
                val taskId = data.getString("taskId").orEmpty()
                if (taskId.isBlank()) return
                companionReplied(taskId)
                activeTaskIds.remove(taskId)
                DownloadEngine.setExternalSpeed(taskId, 0L)
                DownloadStore.updateTask(taskId) { task ->
                    if (task.status != DownloadStatus.COMPLETED) {
                        task.status = DownloadStatus.PAUSED
                        task.error = "paused"
                        task.phase = ""
                    }
                }
                releaseIfIdleDelayed()
            }

            MSG_TASK_STATE -> handleTaskState(data)

            MSG_STATUS_RESULT -> {
                val protocol = data.getInt("protocol", 0)
                val signatureMatches = _state.value.signatureMatches
                val enabled = _state.value.enabled
                statusKnown = true
                statusRequested = false
                statusAwaitingReply = false
                diagnosticPending = false
                statusWatchdogGeneration++
                diagnosticWatchdogGeneration++
                _state.value = _state.value.copy(
                    installed = true,
                    checking = false,
                    protocol = protocol,
                    compatible = enabled && signatureMatches && protocol == PROTOCOL,
                    versionName = data.getString("versionName")
                        ?: _state.value.versionName,
                    versionCode = data.getLong("versionCode", _state.value.versionCode),
                    ytDlpVersion = data.getString("ytDlpVersion").orEmpty(),
                    // Extras chẩn đoán mới của companion: đọc phòng thủ,
                    // thiếu/sai kiểu thì giữ giá trị cũ.
                    engineInitialized = runCatching {
                        if (data.containsKey("engineInitialized")) {
                            data.getBoolean("engineInitialized", false)
                        } else {
                            _state.value.engineInitialized
                        }
                    }.getOrDefault(_state.value.engineInitialized),
                    nativeLibsOk = runCatching {
                        if (data.containsKey("nativeLibDirExists")) {
                            data.getBoolean("nativeLibDirExists", false)
                        } else if (data.containsKey("nativeLibsOk")) {
                            data.getBoolean("nativeLibsOk", false)
                        } else {
                            _state.value.nativeLibsOk
                        }
                    }.getOrDefault(_state.value.nativeLibsOk),
                    lastEngineError = runCatching {
                        data.getString("lastEngineError")
                            ?: _state.value.lastEngineError
                    }.getOrDefault(_state.value.lastEngineError),
                    lastError = when {
                        !enabled -> "video_engine_disabled"
                        !signatureMatches -> "video_engine_signature_mismatch"
                        protocol != PROTOCOL -> "video_engine_protocol_mismatch"
                        else -> ""
                    },
                )
                recordDiagnostic("status_ok")
                val context = appContext
                if (context != null && enabled && signatureMatches &&
                    protocol == PROTOCOL
                ) {
                    val starts = pendingStartTaskIds.toList()
                    starts.forEach { taskId ->
                        val task = DownloadStore.task(taskId)
                        if (task != null && taskId !in userPausedTaskIds &&
                            taskId !in userCancelledTaskIds
                        ) {
                            // Kiểm tra lại Wi-Fi tại thời điểm thật sự START.
                            val settings = DownloadSettings.load(context)
                            if (settings.wifiOnly &&
                                !DownloadEngine.isWifiOrEthernet(context)
                            ) {
                                pendingStartTaskIds.remove(taskId)
                                activeTaskIds.remove(taskId)
                                markTaskPaused(taskId, "wifi_only")
                            } else {
                                dispatchStart(context, task)
                            }
                        } else {
                            pendingStartTaskIds.remove(taskId)
                            activeTaskIds.remove(taskId)
                        }
                    }
                    if (pendingUpdateChannel != null) {
                        dispatchPendingUpdate(context)
                    }
                } else {
                    val starts = pendingStartTaskIds.toList()
                    pendingStartTaskIds.clear()
                    starts.forEach { taskId ->
                        activeTaskIds.remove(taskId)
                        markTaskPaused(taskId, "video_engine_protocol_mismatch")
                    }
                    if (pendingUpdateChannel != null) {
                        pendingUpdateChannel = null
                        updateAwaitingResult = false
                        updateWatchdogGeneration++
                        _state.value = _state.value.copy(
                            updating = false,
                            lastError = "video_engine_protocol_mismatch",
                        )
                    }
                }
                releaseIfIdleDelayed()
            }

            MSG_UPDATE_RESULT -> {
                val success = data.getBoolean("success", false)
                val error = data.getString("error").orEmpty()
                updateWatchdogGeneration++
                updateAwaitingResult = false
                pendingUpdateChannel = null
                _state.value = _state.value.copy(
                    updating = false,
                    ytDlpVersion = data.getString("ytDlpVersion")
                        ?: _state.value.ytDlpVersion,
                    lastError = if (success) "" else {
                        error.ifBlank { "video_engine_update_failed" }
                    },
                )
                releaseIfIdleDelayed()
            }
        }
    }

    private fun handleTaskState(data: Bundle) {
        val taskId = data.getString("taskId").orEmpty()
        if (taskId.isBlank()) return
        companionReplied(taskId)
        queryTaskIds.remove(taskId)
        val state = data.getString("state").orEmpty()
        val task = DownloadStore.task(taskId) ?: return
        if (task.kind != DownloadKind.VIDEO) return
        when (state) {
            "running", "queued" -> {
                if (taskId in userPausedTaskIds || taskId in userCancelledTaskIds) return
                activeTaskIds += taskId
                DownloadEngine.setExternalSpeed(
                    taskId,
                    data.getLong("speedBytes", 0L),
                )
                DownloadStore.updateTask(taskId) {
                    it.status = if (state == "running") {
                        DownloadStatus.RUNNING
                    } else {
                        DownloadStatus.QUEUED
                    }
                    it.error = ""
                    it.progressPercent = data.getFloat("progress", it.progressPercent)
                        .coerceIn(0f, 100f)
                    it.etaSeconds = data.getLong("etaSeconds", -1L)
                    it.phase = data.getString("phase").orEmpty()
                    data.getString("title")?.takeIf { value -> value.isNotBlank() }
                        ?.let { value -> it.title = value }
                    data.getString("fileName")?.takeIf { value -> value.isNotBlank() }
                        ?.let { value ->
                            it.fileName = DownloadEngine.sanitizeFileName(value)
                        }
                    val total = data.getLong("totalBytes", -1L)
                    if (total > 0) it.totalBytes = total
                    val downloaded = data.getLong("downloadedBytes", -1L)
                    if (downloaded >= 0) it.downloadedBytes = downloaded
                }
            }
            "completed" -> {
                if (taskId in userCancelledTaskIds) {
                    data.getString("contentUri")?.takeIf { it.isNotBlank() }?.let { uri ->
                        appContext?.let { context ->
                            runCatching {
                                context.contentResolver.delete(Uri.parse(uri), null, null)
                            }
                        }
                    }
                    return
                }
                userPausedTaskIds.remove(taskId)
                activeTaskIds.remove(taskId)
                DownloadEngine.setExternalSpeed(taskId, 0L)
                val wasCompleted = task.status == DownloadStatus.COMPLETED
                DownloadStore.updateTask(taskId) {
                    it.status = DownloadStatus.COMPLETED
                    it.error = ""
                    it.phase = ""
                    it.progressPercent = 100f
                    it.etaSeconds = 0L
                    if (it.completedAt <= 0L) {
                        it.completedAt = data.getLong("updatedAt", 0L)
                            .takeIf { value -> value > 0L }
                            ?: System.currentTimeMillis()
                    }
                    data.getString("fileName")?.takeIf { value -> value.isNotBlank() }
                        ?.let { value ->
                            it.fileName = DownloadEngine.sanitizeFileName(value)
                        }
                    data.getString("contentUri")?.takeIf { value -> value.isNotBlank() }
                        ?.let { value -> it.contentUri = value }
                    data.getString("mimeType")?.takeIf { value -> value.isNotBlank() }
                        ?.let { value -> it.mimeType = value }
                    val total = data.getLong("totalBytes", -1L)
                    if (total > 0) {
                        it.totalBytes = total
                        it.downloadedBytes = total
                    }
                    data.getString("title")?.takeIf { value -> value.isNotBlank() }
                        ?.let { value -> it.title = value }
                }
                val context = appContext
                val updated = DownloadStore.task(taskId)
                if (!wasCompleted && context != null && updated != null) {
                    DownloadNotifications.showCompleted(context, updated)
                }
                if (context != null) adoptCompletedFile(context, taskId)
                releaseIfIdleDelayed()
            }
            "paused" -> {
                activeTaskIds.remove(taskId)
                DownloadEngine.setExternalSpeed(taskId, 0L)
                if (task.status != DownloadStatus.COMPLETED) {
                    DownloadStore.updateTask(taskId) {
                        it.status = DownloadStatus.PAUSED
                        it.error = data.getString("error").orEmpty()
                            .ifBlank { "paused" }
                        it.phase = ""
                        it.progressPercent =
                            data.getFloat("progress", it.progressPercent)
                                .coerceIn(0f, 100f)
                    }
                }
                releaseIfIdleDelayed()
            }
            "failed" -> {
                if (taskId in userPausedTaskIds || taskId in userCancelledTaskIds) return
                activeTaskIds.remove(taskId)
                DownloadEngine.setExternalSpeed(taskId, 0L)
                val error = data.getString("error").orEmpty()
                    .ifBlank { "video_download_failed" }
                if (task.status != DownloadStatus.COMPLETED) {
                    DownloadStore.updateTask(taskId) {
                        it.status = DownloadStatus.FAILED
                        it.error = error
                        it.phase = ""
                        it.etaSeconds = -1L
                        it.progressPercent =
                            data.getFloat("progress", it.progressPercent)
                                .coerceIn(0f, 100f)
                    }
                    val context = appContext
                    val updated = DownloadStore.task(taskId)
                    if (context != null && updated != null) {
                        DownloadNotifications.showFailed(context, updated)
                    }
                }
                releaseIfIdleDelayed()
            }
            else -> {
                // Companion không biết task này (chưa từng nhận START hoặc
                // đã bị hệ thống giết): task còn chờ thì gửi lại START luôn,
                // task đang chạy dở mới báo gián đoạn để người dùng thử lại.
                val context = appContext
                if (task.status == DownloadStatus.QUEUED && context != null &&
                    taskId !in userPausedTaskIds &&
                    taskId !in userCancelledTaskIds
                ) {
                    startTask(context, task)
                } else {
                    activeTaskIds.remove(taskId)
                    DownloadEngine.setExternalSpeed(taskId, 0L)
                    if (task.status == DownloadStatus.RUNNING ||
                        task.status == DownloadStatus.QUEUED
                    ) {
                        markTaskPaused(taskId, "interrupted")
                    }
                    releaseIfIdleDelayed()
                }
            }
        }
    }

    private fun isOwnedByMainApp(context: Context, uri: Uri): Boolean =
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.OWNER_PACKAGE_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                cursor.moveToFirst() &&
                    cursor.getString(0) == context.packageName
            } ?: false
        }.getOrDefault(false)

    /**
     * Nhận quyền sở hữu file video đã tải xong.
     *
     * File do companion tạo trong MediaStore nên app chính không có quyền
     * Mở/Chia sẻ/Xoá (grantUriPermission chỉ là quyền tạm, không bền qua
     * khởi động lại và không cấp tiếp được cho app khác). Companion cấp
     * quyền đọc/ghi tạm, app chính copy sang bản ghi MediaStore của chính
     * mình trong Download/OnePlusAce3V, đổi URI của task rồi xoá bản gốc
     * của companion. Từ đó file thuộc hẳn app chính.
     */
    private fun adoptCompletedFile(context: Context, taskId: String) {
        if (!adoptingTaskIds.add(taskId)) return
        scope.launch {
            try {
                adoptCompletedFileBlocking(context, taskId)
            } finally {
                adoptingTaskIds.remove(taskId)
            }
        }
    }

    private fun adoptCompletedFileBlocking(context: Context, taskId: String) {
        val task = DownloadStore.task(taskId) ?: return
        if (task.kind != DownloadKind.VIDEO ||
            task.status != DownloadStatus.COMPLETED ||
            task.contentUri.isBlank()
        ) {
            return
        }
        val sourceUri = Uri.parse(task.contentUri)
        if (isOwnedByMainApp(context, sourceUri)) return
        val resolver = context.contentResolver
        val input = runCatching { resolver.openInputStream(sourceUri) }
            .getOrNull() ?: return
        val desiredName = DownloadEngine.sanitizeFileName(task.fileName)
            .ifBlank { "video.mp4" }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, desiredName)
            put(
                MediaStore.MediaColumns.MIME_TYPE,
                task.mimeType.ifBlank { "video/mp4" },
            )
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/OnePlusAce3V",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val newUri = resolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            values,
        )
        if (newUri == null) {
            runCatching { input.close() }
            return
        }
        try {
            var copied = 0L
            input.use { stream ->
                resolver.openOutputStream(newUri, "w")?.use { output ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                    }
                } ?: throw IOException("cannot_open_adopted_file")
            }
            if (task.totalBytes > 0 && copied != task.totalBytes) {
                throw IOException("adopted_file_size_mismatch")
            }
            val published = resolver.update(
                newUri,
                ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                },
                null,
                null,
            )
            if (published != 1) throw IOException("cannot_publish_adopted_file")
        } catch (error: Throwable) {
            runCatching { resolver.delete(newUri, null, null) }
            return
        }
        // Người dùng đã xoá task trong lúc copy: xoá cả hai bản, không để
        // lại file mồ côi trong Download/OnePlusAce3V.
        if (DownloadStore.task(taskId) == null) {
            runCatching { resolver.delete(newUri, null, null) }
            runCatching { resolver.delete(sourceUri, null, null) }
            return
        }
        DownloadStore.updateTask(taskId) { stored ->
            if (stored.contentUri == task.contentUri) {
                stored.contentUri = newUri.toString()
            }
        }
        val deletedOriginal = runCatching {
            resolver.delete(sourceUri, null, null)
        }.getOrDefault(0) > 0
        if (deletedOriginal) {
            // Bản copy có thể bị MediaStore đổi tên "name (1).ext" vì trùng
            // bản gốc: bản gốc đã xoá thì đổi lại đúng tên.
            runCatching {
                resolver.update(
                    newUri,
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, desiredName)
                    },
                    null,
                    null,
                )
            }
        }
        val actualName = runCatching {
            resolver.query(
                newUri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        if (!actualName.isNullOrBlank()) {
            DownloadStore.updateTask(taskId) { stored ->
                if (stored.contentUri == newUri.toString()) {
                    stored.fileName = actualName
                }
            }
        }
    }

    private fun releaseIfIdleDelayed() {
        scope.launch {
            delay(750L)
            releaseIfIdle()
        }
    }
}
