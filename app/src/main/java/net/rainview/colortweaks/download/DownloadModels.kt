package net.rainview.colortweaks.download

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

enum class DownloadKind {
    DIRECT,
    VIDEO,
}

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    FAILED,
    COMPLETED,
}

data class DownloadSegment(
    val start: Long,
    val end: Long,
    var downloaded: Long = 0L,
) {
    val length: Long get() = if (end >= start) end - start + 1 else 0L
    val complete: Boolean get() = end >= start && downloaded >= length
}

data class DownloadTask(
    val id: String = UUID.randomUUID().toString(),
    var url: String,
    var fileName: String = "",
    var mimeType: String = "application/octet-stream",
    var totalBytes: Long = -1L,
    var downloadedBytes: Long = 0L,
    var status: DownloadStatus = DownloadStatus.QUEUED,
    var error: String = "",
    var note: String = "",
    var createdAt: Long = System.currentTimeMillis(),
    var completedAt: Long = 0L,
    var contentUri: String = "",
    var etag: String = "",
    var lastModified: String = "",
    var rangeSupported: Boolean = false,
    var segments: MutableList<DownloadSegment> = mutableListOf(),
    var trackedId: String = "",
    var trackedAssetKey: String = "",
    var sourceLabel: String = "",
    var expectedSha256: String = "",
    var sha256: String = "",
    var apkPackage: String = "",
    var apkVersionName: String = "",
    var apkVersionCode: Long = 0L,
    var signatureMatches: Boolean? = null,
    var kind: DownloadKind = DownloadKind.DIRECT,
    var quality: String = "",
    var progressPercent: Float = 0f,
    var etaSeconds: Long = -1L,
    var title: String = "",
    var phase: String = "",
) {
    val progress: Float
        get() = if (kind == DownloadKind.VIDEO) {
            (progressPercent / 100f).coerceIn(0f, 1f)
        } else if (totalBytes > 0) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isApk: Boolean
        get() = fileName.endsWith(".apk", ignoreCase = true) ||
            mimeType == "application/vnd.android.package-archive"

    val isZip: Boolean
        get() = fileName.endsWith(".zip", ignoreCase = true) ||
            mimeType == "application/zip" ||
            mimeType == "application/x-zip-compressed"

    fun copyTask(): DownloadTask = copy(
        segments = segments.map { it.copy() }.toMutableList(),
    )
}

data class ReleaseAsset(
    val name: String,
    val url: String,
    val sizeBytes: Long,
    /** SHA-256 hex from GitHub's asset digest, "" when GitHub did not provide one. */
    val sha256: String = "",
)

/** Liên kết ứng dụng riêng cho từng file trong Release (Nguyễn chốt 2026-12-27).
 *  assetKey chuẩn hoá từ tên file (bỏ token version) để qua Release mới vẫn khớp;
 *  assetKey rỗng là liên kết mặc định migrate từ cấu hình cũ theo repo. */
data class AssetLink(
    var assetKey: String = "",
    var packageName: String = "",
    var lastDownloadedTag: String = "",
)

/** Khoá ổn định của một file Release: thường hoá, bỏ version, giữ token phân biệt
 *  (arm64/universal/videoengine...). Ví dụ OnePlusAce3V-v1.4.6.apk và
 *  OnePlusAce3V-v1.4.7.apk cùng khoá, bản VideoEngine khác khoá. */
fun assetLinkKey(fileName: String): String {
    var key = fileName.trim().lowercase(java.util.Locale.ROOT)
    key = key.replace(Regex("v?\\d+(?:\\.\\d+)+"), "#")
    key = key.replace(Regex("[\\s_-]+"), "-")
    return key.trim('-')
}

/** File trong Release đã bị bỏ theo dõi riêng (v1.7.7): assetKey ổn định
 *  qua Release mới (như AssetLink), displayName là tên file lúc ẩn để
 *  hiện lại cho đẹp. */
data class AssetIgnore(
    var assetKey: String = "",
    var displayName: String = "",
)

data class TrackedApp(
    val id: String = UUID.randomUUID().toString(),
    var owner: String,
    var repo: String,
    var name: String = repo,
    var packageName: String = "",
    var latestTag: String = "",
    var latestName: String = "",
    var assetName: String = "",
    var assetUrl: String = "",
    var assetSizeBytes: Long = 0L,
    var assetSha256: String = "",
    var assets: MutableList<ReleaseAsset> = mutableListOf(),
    var releaseUrl: String = "",
    var publishedAt: String = "",
    var lastCheckedAt: Long = 0L,
    var etag: String = "",
    var error: String = "",
    var includePrerelease: Boolean = false,
    var lastDownloadedTag: String = "",
    var checkEnabled: Boolean = true,
    var builtin: Boolean = false,
    var assetLinks: MutableList<AssetLink> = mutableListOf(),
    var ignoredAssets: MutableList<AssetIgnore> = mutableListOf(),
) {
    val repoPath: String get() = "$owner/$repo"

    /** Migrate liên kết cũ theo repo thành liên kết của file đã chọn trước đây. */
    fun ensureMigratedLinks() {
        if (assetLinks.isEmpty() && packageName.isNotBlank()) {
            assetLinks += AssetLink(
                assetKey = if (assetName.isBlank()) "" else assetLinkKey(assetName),
                packageName = packageName,
                lastDownloadedTag = lastDownloadedTag,
            )
        }
    }

    fun linkFor(asset: ReleaseAsset): AssetLink? {
        ensureMigratedLinks()
        val key = assetLinkKey(asset.name)
        return assetLinks.firstOrNull { it.assetKey == key }
            ?: assetLinks.firstOrNull { it.assetKey.isEmpty() }
    }

    /** Ghi liên kết cho một file; đồng thời ghi gương trường cũ theo repo
     *  khi file đó là file chính đang chọn, để hạ cấp/khôi phục cũ không mất. */
    fun setLinkFor(asset: ReleaseAsset, pkg: String) {
        ensureMigratedLinks()
        val key = assetLinkKey(asset.name)
        val existing = assetLinks.firstOrNull { it.assetKey == key }
        if (existing == null) {
            assetLinks += AssetLink(assetKey = key, packageName = pkg)
        } else {
            existing.packageName = pkg
        }
        // Liên kết mặc định cũ đã được cụ thể hoá cho file này.
        assetLinks.removeAll { it.assetKey.isEmpty() }
        if (asset.name == assetName) packageName = pkg
    }

    fun markAssetDownloaded(assetKey: String, pkg: String, tag: String) {
        ensureMigratedLinks()
        val existing = assetLinks.firstOrNull { it.assetKey == assetKey }
            ?: assetLinks.firstOrNull { it.assetKey.isEmpty() }
        if (existing == null) {
            assetLinks += AssetLink(
                assetKey = assetKey,
                packageName = pkg,
                lastDownloadedTag = tag,
            )
        } else {
            if (existing.assetKey.isEmpty()) existing.assetKey = assetKey
            if (pkg.isNotBlank()) existing.packageName = pkg
            if (tag.isNotBlank()) existing.lastDownloadedTag = tag
        }
        if (assetKey.isBlank() || assetLinkKey(assetName) == assetKey) {
            if (pkg.isNotBlank()) packageName = pkg
            if (tag.isNotBlank()) lastDownloadedTag = tag
        }
    }

    /** File có đang bị bỏ theo dõi riêng không (khớp theo assetKey ổn định). */
    fun isAssetIgnored(asset: ReleaseAsset): Boolean =
        ignoredAssets.any { it.assetKey == assetLinkKey(asset.name) }

    /** Bỏ theo dõi riêng một file: file biến khỏi tab Cập nhật và không tính
     *  vào trạng thái repo nữa; repo vẫn theo dõi bình thường. */
    fun ignoreAsset(asset: ReleaseAsset) {
        val key = assetLinkKey(asset.name)
        if (ignoredAssets.none { it.assetKey == key }) {
            ignoredAssets += AssetIgnore(assetKey = key, displayName = asset.name)
        }
    }

    /** Hiện lại một file đã bỏ theo dõi riêng. */
    fun unignoreAsset(assetKey: String) {
        ignoredAssets.removeAll { it.assetKey == assetKey }
    }

    fun copyTracked(): TrackedApp = copy(
        assets = assets.toMutableList(),
        assetLinks = assetLinks.map { it.copy() }.toMutableList(),
        ignoredAssets = ignoredAssets.map { it.copy() }.toMutableList(),
    )
}

data class DownloadSettingsData(
    val wifiOnly: Boolean = false,
    val segmentCount: Int = 8,
    val autoInstallApk: Boolean = false,
    val autoUnzip: Boolean = false,
    val checkOnOpen: Boolean = true,
    val installerPackage: String = "",
    val installerActivity: String = "",
    val installerEnabled: Boolean = false,
    val installerForceComponent: Boolean = false,
    val videoYtDlpChannel: String = "stable",
)

object DownloadSettings {
    private const val PREFS = "colortweaks_downloads"

    fun load(context: Context): DownloadSettingsData {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return DownloadSettingsData(
            wifiOnly = prefs.getBoolean("wifi_only", false),
            segmentCount = prefs.getInt("segment_count", 8).coerceIn(1, 16),
            autoInstallApk = prefs.getBoolean("auto_install_apk", false),
            autoUnzip = prefs.getBoolean("auto_unzip", false),
            checkOnOpen = prefs.getBoolean("check_on_open", true),
            installerPackage = prefs.getString("installer_package", "") ?: "",
            installerActivity = prefs.getString("installer_activity", "") ?: "",
            installerEnabled = prefs.getBoolean("installer_enabled", false),
            installerForceComponent = prefs.getBoolean("installer_force_component", false),
            videoYtDlpChannel = prefs.getString("video_ytdlp_channel", "stable")
                ?.takeIf { it == "nightly" } ?: "stable",
        )
    }

    fun save(context: Context, settings: DownloadSettingsData) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("wifi_only", settings.wifiOnly)
            .putInt("segment_count", settings.segmentCount.coerceIn(1, 16))
            .putBoolean("auto_install_apk", settings.autoInstallApk)
            .putBoolean("auto_unzip", settings.autoUnzip)
            .putBoolean("check_on_open", settings.checkOnOpen)
            .putString("installer_package", settings.installerPackage)
            .putString("installer_activity", settings.installerActivity)
            .putBoolean("installer_enabled", settings.installerEnabled)
            .putBoolean("installer_force_component", settings.installerForceComponent)
            .putString(
                "video_ytdlp_channel",
                if (settings.videoYtDlpChannel == "nightly") "nightly" else "stable",
            )
            .apply()
    }

    fun saveInstaller(
        context: Context,
        packageName: String,
        activityName: String,
        enabled: Boolean,
        forceComponent: Boolean,
    ) {
        val current = load(context)
        save(
            context,
            current.copy(
                installerPackage = packageName,
                installerActivity = activityName,
                installerEnabled = enabled,
                installerForceComponent = forceComponent,
            ),
        )
    }
}

/**
 * Kho dữ liệu nhỏ của mục Tải xuống & Cập nhật.
 *
 * Chỉ dùng JSON trong filesDir và StateFlow trong tiến trình: không thêm Room,
 * WorkManager hay thư viện mới để tránh làm chậm build. Tiến trình tải đang chạy
 * được lưu theo từng đoạn nên tạm dừng, mất mạng hoặc app bị đóng vẫn tiếp tục được.
 */
/** Repo gốc của các module/tính năng đã lấy vào app (Nguyễn chốt 2026-12-20):
 *  mặc định có sẵn trong Theo dõi cập nhật GitHub, tắt kiểm tra từng repo được. */
val BUILTIN_TRACKED_REPOS: List<Triple<String, String, String>> = listOf(
    Triple("OnePlus Guard", "renosang", "Oneplus-Guard"),
    Triple("Fluid Cloud · Color-lyric", "Luckyumimi", "Color-lyric"),
    Triple("ColorOS Live Lyrics Providers", "Andrea-lyz", "ColorOS-Live-Lyrics-Providers"),
    Triple("HLE Providers", "juren233", "HLE-Providers"),
    Triple("SuperLyric", "HChenX", "SuperLyric"),
    Triple("FCMfix", "kooritea", "fcmfix"),
    Triple("Coogle", "zopulus", "coogle"),
    Triple("InxLocker", "Chimioo", "InxLocker"),
    Triple("LuckyTool-Reborn", "Zechariah0825", "LuckyTool-Reborn"),
    Triple("LuckyTool", "luckyzyx", "LuckyTool"),
    Triple("Video Engine · youtubedl-android", "yausername", "youtubedl-android"),
    Triple("yt-dlp", "yt-dlp", "yt-dlp"),
    Triple("COUI", "suqi8", "coui"),
    Triple("ReMinMinGuard", "Pratyush-M", "ReMinMinGuard"),
)

object DownloadStore {
    private val lock = Any()
    private var appContext: Context? = null
    private var loaded = false

    /** Khoá JSON của danh sách repo người dùng đã bỏ theo dõi (xem dưới). */
    private const val KEY_UNTRACKED = "untrackedRepos"

    /**
     * Repo người dùng đã bỏ theo dõi, dạng "owner/repo" thường hoá
     * (lowercase). Bỏ theo dõi là quyết định dứt khoát: seed mặc định và
     * file sao lưu cũ đều không được hồi sinh các repo này — xem
     * seedBuiltinLocked() và ConfigBackup.filterUntrackedTracked().
     * Thêm lại tường minh qua addTracked() sẽ gỡ dấu này.
     */
    private var untrackedRepos = emptySet<String>()

    private fun repoPath(owner: String, repo: String): String =
        "${owner.trim().lowercase(Locale.ROOT)}/${repo.trim().lowercase(Locale.ROOT)}"

    /** Repo này có đang bị người dùng bỏ theo dõi không. Store chưa init
     *  (vd import chạy trước khi màn Tải xuống mở) thì đọc thẳng file
     *  download_center.json để vẫn lọc đúng. */
    fun isUntracked(owner: String, repo: String): Boolean {
        val path = repoPath(owner, repo)
        synchronized(lock) {
            if (loaded) return path in untrackedRepos
        }
        val context = appContext ?: return false
        return runCatching {
            val file = File(context.filesDir, "download_center.json")
            if (!file.isFile) return@runCatching false
            val arr = JSONObject(file.readText()).optJSONArray(KEY_UNTRACKED)
                ?: return@runCatching false
            (0 until arr.length()).any {
                arr.optString(it).trim().lowercase(Locale.ROOT) == path
            }
        }.getOrDefault(false)
    }

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val _trackedApps = MutableStateFlow<List<TrackedApp>>(emptyList())
    val trackedApps: StateFlow<List<TrackedApp>> = _trackedApps.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
            if (loaded) return
            loaded = true
            val file = storeFile()
            if (!file.isFile) {
                seedBuiltinLocked()
                saveLocked()
                return
            }
            runCatching {
                val root = JSONObject(file.readText())
                loadFromRootLocked(root)
                if (!root.optBoolean("builtin_seeded_v1")) {
                    seedBuiltinLocked()
                    saveLocked()
                }
            }.onFailure {
                _tasks.value = emptyList()
                _trackedApps.value = emptyList()
            }
        }
    }

    /**
     * Đọc tasks/tracked/untracked từ một JSONObject đã parse (dùng chung
     * cho init() và reload()): task đang RUNNING (app từng bị đóng giữa
     * lúc tải) về PAUSED như init() trước đây. Chỉ ghi đè untrackedRepos
     * khi file có khoá — file cũ (trước tính năng bỏ theo dõi) không
     * được xoá quyết định bỏ đang giữ trong bộ nhớ.
     */
    private fun loadFromRootLocked(root: JSONObject) {
        _tasks.value = root.optJSONArray("tasks").toTaskList().map { task ->
            // App/tiến trình từng bị đóng giữa lúc tải: coi như tạm dừng,
            // không tự chạy lại khi chưa có thao tác của người dùng.
            if (task.status == DownloadStatus.RUNNING) {
                task.status = DownloadStatus.PAUSED
                if (task.error.isBlank()) task.error = "interrupted"
            }
            task
        }
        _trackedApps.value = root.optJSONArray("tracked").toTrackedList()
        root.optJSONArray(KEY_UNTRACKED)?.let { arr ->
            untrackedRepos = buildSet {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().lowercase(Locale.ROOT)
                        .takeIf { it.contains("/") }?.let(::add)
                }
            }
        }
    }

    /**
     * Nạp lại danh sách từ download_center.json trên đĩa vào bộ nhớ
     * (StateFlow tasks/trackedApps + untrackedRepos) — dùng sau khi
     * ConfigBackup.import() ghi đè file trực tiếp mà không qua store.
     * Trước đây import chỉ ghi đĩa: tab Cập nhật vẫn hiện danh sách cũ
     * trong bộ nhớ, và lần lưu sau (updateTracked/saveLocked từ
     * GitHubUpdates.checkAll khi mở tab Cập nhật, hoặc ngay sau nhập
     * qua refreshAllPanes() → doRefresh()) ghi đè file vừa nhập bằng
     * danh sách cũ — repo vừa nhập mất luôn cả trên đĩa. reload() chạy
     * đồng bộ trong import(), trước khi afterConfigApplied/
     * onConfigImported kịp gọi bất kỳ lần lưu nào, nên mọi lần lưu sau
     * nhập đều ghi đúng danh sách vừa nhập. Không seed lại repo mặc
     * định (file do import ghi đã có cờ builtin_seeded_v1); đọc file
     * hỏng thì giữ nguyên trạng thái trong bộ nhớ và trả false. Store
     * chưa init thì nạp như init() bình thường.
     */
    fun reload(context: Context): Boolean {
        synchronized(lock) {
            appContext = context.applicationContext
            if (!loaded) {
                // Chưa init: init() đọc luôn file vừa nhập (đã có trên đĩa).
                init(context)
                return loaded
            }
            val file = storeFile()
            if (!file.isFile) return false
            return runCatching {
                loadFromRootLocked(JSONObject(file.readText()))
                true
            }.getOrDefault(false)
        }
    }

    /** Thêm repo mặc định một lần; người dùng bỏ theo dõi sau đó không bị thêm lại. */
    private fun seedBuiltinLocked() {
        val current = _trackedApps.value.toMutableList()
        for ((name, owner, repo) in BUILTIN_TRACKED_REPOS) {
            // Repo đã bỏ theo dõi thì không seed lại, dù file có thiếu cờ.
            if (repoPath(owner, repo) in untrackedRepos) continue
            val idx = current.indexOfFirst {
                it.owner.equals(owner, true) && it.repo.equals(repo, true)
            }
            if (idx >= 0) {
                if (!current[idx].builtin) current[idx] = current[idx].copy(builtin = true)
            } else {
                current += TrackedApp(owner = owner, repo = repo, name = name, builtin = true)
            }
        }
        _trackedApps.value = current
    }

    fun task(id: String): DownloadTask? = _tasks.value.firstOrNull { it.id == id }?.copyTask()

    fun tracked(id: String): TrackedApp? =
        _trackedApps.value.firstOrNull { it.id == id }?.copyTracked()

    fun addTask(task: DownloadTask) {
        synchronized(lock) {
            _tasks.value = listOf(task.copyTask()) + _tasks.value
            saveLocked()
        }
    }

    fun updateTask(id: String, persist: Boolean = true, transform: (DownloadTask) -> Unit) {
        synchronized(lock) {
            var changed = false
            _tasks.value = _tasks.value.map { current ->
                if (current.id != id) {
                    current
                } else {
                    changed = true
                    current.copyTask().also(transform)
                }
            }
            if (changed && persist) saveLocked()
        }
    }

    fun removeTask(id: String) {
        synchronized(lock) {
            _tasks.value = _tasks.value.filterNot { it.id == id }
            saveLocked()
        }
    }

    fun addTracked(app: TrackedApp) {
        synchronized(lock) {
            // Người dùng thêm lại tường minh (kể cả repo từng bỏ theo dõi):
            // gỡ dấu "đã bỏ" để repo này được theo dõi lại bình thường.
            untrackedRepos = untrackedRepos - repoPath(app.owner, app.repo)
            val existing = _trackedApps.value.firstOrNull {
                it.owner.equals(app.owner, ignoreCase = true) &&
                    it.repo.equals(app.repo, ignoreCase = true)
            }
            _trackedApps.value = if (existing == null) {
                listOf(app.copyTracked()) + _trackedApps.value
            } else {
                _trackedApps.value.map {
                    if (it.id == existing.id) app.copy(id = existing.id).copyTracked() else it
                }
            }
            saveLocked()
        }
    }

    fun updateTracked(id: String, transform: (TrackedApp) -> Unit) {
        synchronized(lock) {
            _trackedApps.value = _trackedApps.value.map { current ->
                if (current.id == id) current.copyTracked().also(transform) else current
            }
            saveLocked()
        }
    }

    fun removeTracked(id: String) {
        synchronized(lock) {
            val removed = _trackedApps.value.firstOrNull { it.id == id }
            if (removed != null) {
                // Ghi nhớ bền vững quyết định bỏ theo dõi: seed mặc định và
                // file sao lưu cũ (xuất trước lúc bỏ) không được hồi sinh
                // repo này. Xem seedBuiltinLocked() và
                // ConfigBackup.filterUntrackedTracked().
                untrackedRepos = untrackedRepos + repoPath(removed.owner, removed.repo)
            }
            _trackedApps.value = _trackedApps.value.filterNot { it.id == id }
            saveLocked()
        }
    }

    /** Hướng xếp lại một nguồn theo dõi trong tab Cập nhật (v1.7.7). */
    enum class MoveDirection { TOP, UP, DOWN, BOTTOM }

    /** Đổi vị trí một repo TRONG NHÓM của nó (nhóm "Có cập nhật" hoặc nhóm
     *  "Đang theo dõi" — groupIds là id các repo trong cùng nhóm, theo thứ
     *  tự hiển thị hiện tại): di chuyển trong danh sách đầy đủ tới ngay
     *  trước/sau repo kề cùng nhóm, để repo khác nhóm không bị chen giữa.
     *  Không cần thêm trường vào TrackedApp — thứ tự đã nằm trong mảng
     *  "tracked" của download_center.json. */
    fun moveTracked(id: String, direction: MoveDirection, groupIds: List<String>) {
        synchronized(lock) {
            val list = _trackedApps.value.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return
            val groupIdx = groupIds.indexOf(id)
            if (groupIdx < 0) return
            val targetGroupIdx = when (direction) {
                MoveDirection.TOP -> 0
                MoveDirection.UP -> groupIdx - 1
                MoveDirection.DOWN -> groupIdx + 1
                MoveDirection.BOTTOM -> groupIds.lastIndex
            }
            if (targetGroupIdx < 0 || targetGroupIdx >= groupIds.size ||
                targetGroupIdx == groupIdx
            ) {
                return
            }
            val item = list.removeAt(idx)
            val anchorId = groupIds[targetGroupIdx]
            val anchorIdx = list.indexOfFirst { it.id == anchorId }
            if (anchorIdx < 0) return
            val insertAt = when (direction) {
                MoveDirection.TOP, MoveDirection.UP -> anchorIdx
                MoveDirection.DOWN, MoveDirection.BOTTOM -> anchorIdx + 1
            }
            list.add(insertAt.coerceIn(0, list.size), item)
            _trackedApps.value = list
            saveLocked()
        }
    }

    fun persist() {
        synchronized(lock) { saveLocked() }
    }

    private fun storeFile(): File {
        val context = requireNotNull(appContext) { "DownloadStore chưa được khởi tạo" }
        return File(context.filesDir, "download_center.json")
    }

    private fun saveLocked() {
        val context = appContext ?: return
        runCatching {
            val root = JSONObject()
                .put("builtin_seeded_v1", true)
                .put(KEY_UNTRACKED, JSONArray().apply {
                    untrackedRepos.sorted().forEach { put(it) }
                })
                .put("tasks", JSONArray().apply {
                    _tasks.value.forEach { put(it.toJson()) }
                })
                .put("tracked", JSONArray().apply {
                    _trackedApps.value.forEach { put(it.toJson()) }
                })
            val target = File(context.filesDir, "download_center.json")
            val temp = File(context.filesDir, "download_center.json.tmp")
            temp.writeText(root.toString())
            if (!temp.renameTo(target)) {
                target.writeText(root.toString())
                temp.delete()
            }
        }
    }

    private fun DownloadTask.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("url", url)
        .put("fileName", fileName)
        .put("mimeType", mimeType)
        .put("totalBytes", totalBytes)
        .put("downloadedBytes", downloadedBytes)
        .put("status", status.name)
        .put("error", error)
        .put("note", note)
        .put("createdAt", createdAt)
        .put("completedAt", completedAt)
        .put("contentUri", contentUri)
        .put("etag", etag)
        .put("lastModified", lastModified)
        .put("rangeSupported", rangeSupported)
        .put("trackedId", trackedId)
        .put("trackedAssetKey", trackedAssetKey)
        .put("sourceLabel", sourceLabel)
        .put("expectedSha256", expectedSha256)
        .put("sha256", sha256)
        .put("apkPackage", apkPackage)
        .put("apkVersionName", apkVersionName)
        .put("apkVersionCode", apkVersionCode)
        .put("signatureMatches", signatureMatches ?: JSONObject.NULL)
        .put("kind", kind.name.lowercase())
        .put("quality", quality)
        .put("progressPercent", progressPercent.toDouble())
        .put("etaSeconds", etaSeconds)
        .put("title", title)
        .put("phase", phase)
        .put("segments", JSONArray().apply {
            segments.forEach { segment ->
                put(
                    JSONObject()
                        .put("start", segment.start)
                        .put("end", segment.end)
                        .put("downloaded", segment.downloaded),
                )
            }
        })

    private fun JSONArray?.toTaskList(): List<DownloadTask> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val obj = optJSONObject(i) ?: continue
                val segments = mutableListOf<DownloadSegment>()
                val segmentArray = obj.optJSONArray("segments")
                if (segmentArray != null) {
                    for (j in 0 until segmentArray.length()) {
                        val segment = segmentArray.optJSONObject(j) ?: continue
                        segments += DownloadSegment(
                            start = segment.optLong("start"),
                            end = segment.optLong("end", -1L),
                            downloaded = segment.optLong("downloaded"),
                        )
                    }
                }
                add(
                    DownloadTask(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        url = obj.optString("url"),
                        fileName = obj.optString("fileName"),
                        mimeType = obj.optString("mimeType", "application/octet-stream"),
                        totalBytes = obj.optLong("totalBytes", -1L),
                        downloadedBytes = obj.optLong("downloadedBytes"),
                        status = runCatching {
                            DownloadStatus.valueOf(obj.optString("status"))
                        }.getOrDefault(DownloadStatus.PAUSED),
                        error = obj.optString("error"),
                        note = obj.optString("note"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        completedAt = obj.optLong("completedAt"),
                        contentUri = obj.optString("contentUri"),
                        etag = obj.optString("etag"),
                        lastModified = obj.optString("lastModified"),
                        rangeSupported = obj.optBoolean("rangeSupported"),
                        segments = segments,
                        trackedId = obj.optString("trackedId"),
                        trackedAssetKey = obj.optString("trackedAssetKey"),
                        sourceLabel = obj.optString("sourceLabel"),
                        expectedSha256 = obj.optString("expectedSha256"),
                        sha256 = obj.optString("sha256"),
                        apkPackage = obj.optString("apkPackage"),
                        apkVersionName = obj.optString("apkVersionName"),
                        apkVersionCode = obj.optLong("apkVersionCode"),
                        signatureMatches = if (obj.isNull("signatureMatches")) {
                            null
                        } else {
                            obj.optBoolean("signatureMatches")
                        },
                        kind = if (obj.optString("kind").equals("video", true)) {
                            DownloadKind.VIDEO
                        } else {
                            DownloadKind.DIRECT
                        },
                        quality = obj.optString("quality"),
                        progressPercent = obj.optDouble("progressPercent", 0.0)
                            .toFloat().coerceIn(0f, 100f),
                        etaSeconds = obj.optLong("etaSeconds", -1L),
                        title = obj.optString("title"),
                        phase = obj.optString("phase"),
                    ),
                )
            }
        }
    }

    private fun TrackedApp.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("owner", owner)
        .put("repo", repo)
        .put("name", name)
        .put("packageName", packageName)
        .put("latestTag", latestTag)
        .put("latestName", latestName)
        .put("assetName", assetName)
        .put("assetUrl", assetUrl)
        .put("assetSizeBytes", assetSizeBytes)
        .put("assetSha256", assetSha256)
        .put("releaseUrl", releaseUrl)
        .put("publishedAt", publishedAt)
        .put("lastCheckedAt", lastCheckedAt)
        .put("etag", etag)
        .put("error", error)
        .put("includePrerelease", includePrerelease)
        .put("lastDownloadedTag", lastDownloadedTag)
        .put("checkEnabled", checkEnabled)
        .put("builtin", builtin)
        .put("assetLinks", JSONArray().apply {
            assetLinks.forEach { link ->
                put(
                    JSONObject()
                        .put("assetKey", link.assetKey)
                        .put("packageName", link.packageName)
                        .put("lastDownloadedTag", link.lastDownloadedTag),
                )
            }
        })
        .put("ignoredAssets", JSONArray().apply {
            ignoredAssets.forEach { ignored ->
                put(
                    JSONObject()
                        .put("assetKey", ignored.assetKey)
                        .put("displayName", ignored.displayName),
                )
            }
        })
        .put("assets", JSONArray().apply {
            assets.forEach { asset ->
                put(
                    JSONObject()
                        .put("name", asset.name)
                        .put("url", asset.url)
                        .put("sizeBytes", asset.sizeBytes)
                        .put("sha256", asset.sha256),
                )
            }
        })

    private fun JSONArray?.toTrackedList(): List<TrackedApp> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val obj = optJSONObject(i) ?: continue
                val assets = mutableListOf<ReleaseAsset>()
                val assetArray = obj.optJSONArray("assets")
                if (assetArray != null) {
                    for (j in 0 until assetArray.length()) {
                        val asset = assetArray.optJSONObject(j) ?: continue
                        assets += ReleaseAsset(
                            name = asset.optString("name"),
                            url = asset.optString("url"),
                            sizeBytes = asset.optLong("sizeBytes"),
                            sha256 = asset.optString("sha256"),
                        )
                    }
                }
                val assetLinks = mutableListOf<AssetLink>()
                val linkArray = obj.optJSONArray("assetLinks")
                if (linkArray != null) {
                    for (j in 0 until linkArray.length()) {
                        val link = linkArray.optJSONObject(j) ?: continue
                        assetLinks += AssetLink(
                            assetKey = link.optString("assetKey"),
                            packageName = link.optString("packageName"),
                            lastDownloadedTag = link.optString("lastDownloadedTag"),
                        )
                    }
                }
                // File cũ không có khoá "ignoredAssets" thì mặc định rỗng.
                val ignoredAssets = mutableListOf<AssetIgnore>()
                val ignoredArray = obj.optJSONArray("ignoredAssets")
                if (ignoredArray != null) {
                    for (j in 0 until ignoredArray.length()) {
                        val ignored = ignoredArray.optJSONObject(j) ?: continue
                        ignoredAssets += AssetIgnore(
                            assetKey = ignored.optString("assetKey"),
                            displayName = ignored.optString("displayName"),
                        )
                    }
                }
                add(
                    TrackedApp(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        owner = obj.optString("owner"),
                        repo = obj.optString("repo"),
                        name = obj.optString("name"),
                        packageName = obj.optString("packageName"),
                        latestTag = obj.optString("latestTag"),
                        latestName = obj.optString("latestName"),
                        assetName = obj.optString("assetName"),
                        assetUrl = obj.optString("assetUrl"),
                        assetSizeBytes = obj.optLong("assetSizeBytes"),
                        assetSha256 = obj.optString("assetSha256"),
                        assets = assets,
                        releaseUrl = obj.optString("releaseUrl"),
                        publishedAt = obj.optString("publishedAt"),
                        lastCheckedAt = obj.optLong("lastCheckedAt"),
                        etag = obj.optString("etag"),
                        error = obj.optString("error"),
                        includePrerelease = obj.optBoolean("includePrerelease"),
                        lastDownloadedTag = obj.optString("lastDownloadedTag"),
                        checkEnabled = obj.optBoolean("checkEnabled", true),
                        builtin = obj.optBoolean("builtin"),
                        assetLinks = assetLinks,
                        ignoredAssets = ignoredAssets,
                    ).also { it.ensureMigratedLinks() },
                )
            }
        }
    }
}
