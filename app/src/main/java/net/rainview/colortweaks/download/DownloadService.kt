package net.rainview.colortweaks.download

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Dịch vụ tiền cảnh chỉ tồn tại trong lúc thật sự có file đang tải.
 * Không hẹn giờ, không kiểm tra cập nhật nền và tự dừng ngay khi hàng đợi rỗng.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var queueJob: Job? = null
    private var notificationJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStartId: Int = 0
    private var lastNotificationAt: Long = 0L
    private var lastNotificationKey: String = ""

    override fun onCreate() {
        super.onCreate()
        DownloadStore.init(applicationContext)
        DownloadNotifications.ensureChannel(this)
        startAsForeground(null, 0L)
        observeNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_PAUSE -> intent.getStringExtra(EXTRA_TASK_ID)?.let(DownloadEngine::pause)
            ACTION_CANCEL -> intent.getStringExtra(EXTRA_TASK_ID)?.let {
                DownloadEngine.cancel(applicationContext, it)
            }
            ACTION_RESUME -> intent.getStringExtra(EXTRA_TASK_ID)?.let {
                DownloadEngine.resume(applicationContext, it)
            }
        }
        ensureQueue()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        DownloadEngine.pauseActiveForServiceDestroy()
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureQueue() {
        if (queueJob?.isActive == true) return
        acquireWakeLock()
        queueJob = scope.launch(Dispatchers.IO) {
            try {
                while (true) {
                    val seenStartId = lastStartId
                    DownloadEngine.runQueue(applicationContext)
                    // Chỉ dừng theo startId đã thấy trước khi chạy hàng đợi.
                    // Yêu cầu mới đến trong lúc tải làm stopSelfResult trả false,
                    // vòng lặp chạy tiếp thay vì để task mới kẹt QUEUED.
                    if (stopSelfResult(seenStartId)) {
                        releaseWakeLock()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        break
                    }
                    acquireWakeLock()
                }
            } catch (error: Throwable) {
                // Hàng đợi lỗi/huỷ: không giữ WakeLock + foreground vô hạn.
                releaseWakeLock()
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                runCatching { stopSelf() }
                if (error is kotlinx.coroutines.CancellationException) throw error
            }
        }
    }

    private fun observeNotification() {
        if (notificationJob?.isActive == true) return
        notificationJob = scope.launch {
            combine(DownloadStore.tasks, DownloadEngine.speeds) { tasks, speeds ->
                val active = tasks.firstOrNull { it.status == DownloadStatus.RUNNING }
                    ?: tasks.firstOrNull { it.status == DownloadStatus.QUEUED }
                active to (active?.let { speeds[it.id] } ?: 0L)
            }.collect { (task, speed) ->
                if (queueJob?.isActive == true || task != null) {
                    val now = System.currentTimeMillis()
                    val key = "${task?.id}:${task?.status}"
                    if (key != lastNotificationKey || now - lastNotificationAt >= 1_000L) {
                        lastNotificationKey = key
                        lastNotificationAt = now
                        startAsForeground(task, speed)
                    }
                }
            }
        }
    }

    private fun startAsForeground(task: DownloadTask?, speed: Long) {
        val notification = DownloadNotifications.foregroundNotification(this, task, speed)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                DownloadNotifications.FOREGROUND_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(DownloadNotifications.FOREGROUND_ID, notification)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wakeLock = power.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "$packageName:ColorTweaksDownloads",
        ).apply {
            setReferenceCounted(false)
            // Hàng đợi tự dừng khi xong/lỗi và nhả ngay; trần 4 giờ chỉ là
            // chốt an toàn khi hàng đợi treo (trước đây 12 giờ).
            acquire(4L * 60L * 60L * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    companion object {
        const val ACTION_PAUSE = "net.rainview.colortweaks.download.PAUSE"
        const val ACTION_CANCEL = "net.rainview.colortweaks.download.CANCEL"
        const val ACTION_RESUME = "net.rainview.colortweaks.download.RESUME"
        const val EXTRA_TASK_ID = "task_id"
    }
}
