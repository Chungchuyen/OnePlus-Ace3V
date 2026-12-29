package net.rainview.colortweaks.download

import android.content.Context
import android.content.pm.ApplicationInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class InstalledAppChoice(
    val label: String,
    val packageName: String,
    val versionName: String,
    val system: Boolean,
)

object GitHubUpdates {
    private val checkMutexes = ConcurrentHashMap<String, Mutex>()
    private val repoPattern = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

    fun parseRepo(input: String): Pair<String, String>? {
        val extracted = DownloadEngine.extractUrl(input) ?: input.trim()
        val clean = extracted.trim().trimEnd('/')
        val path = when {
            clean.startsWith("git@github.com:", ignoreCase = true) ->
                clean.substringAfter(':')
            clean.contains("://") || clean.contains(".com/", ignoreCase = true) ||
                clean.contains(".be/", ignoreCase = true) ||
                clean.contains(".watch/", ignoreCase = true) -> {
                val uri = runCatching { URI(clean) }.getOrNull() ?: return null
                if (!uri.host.equals("github.com", ignoreCase = true)) return null
                uri.path.trim('/')
            }
            else -> clean
        }.removeSuffix(".git")
        val parts = path.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        // owner/repo trần không được có dấu chấm ở owner; tránh nuốt
        // youtube.com/watch, facebook.com/... thành repo GitHub.
        if ('.' in parts[0]) return null
        val candidate = "${parts[0]}/${parts[1]}"
        if (!repoPattern.matches(candidate)) return null
        return parts[0] to parts[1].removeSuffix(".git")
    }

    fun isRepoUrl(input: String): Boolean {
        val url = DownloadEngine.extractUrl(input) ?: return false
        if (!url.contains("github.com/", ignoreCase = true)) return false
        if (url.contains("/releases/download/", ignoreCase = true)) return false
        return parseRepo(url) != null
    }

    suspend fun addAndCheck(
        context: Context,
        input: String,
        includePrerelease: Boolean = false,
    ): Result<TrackedApp> = withContext(Dispatchers.IO) {
        val parsed = parseRepo(input)
            ?: return@withContext Result.failure(
                IllegalArgumentException("invalid_github_repo"),
            )
        val existing = DownloadStore.trackedApps.value.firstOrNull {
            it.owner.equals(parsed.first, ignoreCase = true) &&
                it.repo.equals(parsed.second, ignoreCase = true)
        }
        val tracked = existing?.copyTracked() ?: TrackedApp(
            owner = parsed.first,
            repo = parsed.second,
            name = prettyRepoName(parsed.second),
        )
        tracked.includePrerelease = includePrerelease
        if (tracked.packageName.isBlank()) {
            autoMatchInstalledApp(context, tracked)?.let { match ->
                tracked.packageName = match.packageName
                tracked.name = match.label
            }
        }
        DownloadStore.addTracked(tracked)
        val saved = DownloadStore.trackedApps.value.first {
            it.owner.equals(parsed.first, ignoreCase = true) &&
                it.repo.equals(parsed.second, ignoreCase = true)
        }
        check(context, saved.id).map {
            DownloadStore.tracked(saved.id) ?: saved
        }
    }

    suspend fun checkAll(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        var checked = 0
        var firstError: Throwable? = null
        for (tracked in DownloadStore.trackedApps.value.filter { it.checkEnabled }) {
            val result = check(context, tracked.id)
            result.onSuccess { checked++ }
                .onFailure { if (firstError == null) firstError = it }
            if (result.exceptionOrNull()?.message == "github_rate_limited") break
        }
        if (firstError?.message == "github_rate_limited") {
            Result.failure(firstError!!)
        } else if (checked == 0 && firstError != null) {
            Result.failure(firstError!!)
        } else {
            Result.success(checked)
        }
    }

    suspend fun check(context: Context, trackedId: String): Result<Unit> =
        checkMutexes.getOrPut(trackedId) { Mutex() }.withLock {
            checkLocked(context, trackedId)
        }

    private suspend fun checkLocked(context: Context, trackedId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val tracked = DownloadStore.tracked(trackedId)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("tracked_app_not_found"),
                )
            runCatching {
                val url = "https://api.github.com/repos/${tracked.owner}/${tracked.repo}" +
                    "/releases?per_page=10"
                val requestBuilder = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", "OnePlusAce3V-Downloads/1.0")
                if (tracked.etag.isNotBlank()) {
                    requestBuilder.header("If-None-Match", tracked.etag)
                }

                DownloadHttp.client.newCall(requestBuilder.build()).execute().use { response ->
                    if (response.code == 304) {
                        DownloadStore.updateTracked(trackedId) {
                            it.lastCheckedAt = System.currentTimeMillis()
                            it.error = ""
                        }
                        return@runCatching
                    }
                    if (response.code == 403 || response.code == 429) {
                        val remaining = response.header("X-RateLimit-Remaining")
                        if (remaining == "0") throw IOException("github_rate_limited")
                        throw IOException("github_http_${response.code}")
                    }
                    if (!response.isSuccessful) {
                        throw IOException("github_http_${response.code}")
                    }
                    val body = response.body?.string().orEmpty()
                    val releases = JSONArray(body)
                    val release = chooseRelease(releases, tracked.includePrerelease)
                        ?: throw IOException(
                            if (tracked.includePrerelease) {
                                "github_no_release"
                            } else {
                                "github_no_stable_release"
                            },
                        )
                    val assets = parseAssets(release.optJSONArray("assets"))
                    // Repo nguồn module có thể chỉ phát hành mã nguồn, không có
                    // APK: vẫn ghi phiên bản mới nhất để theo dõi, không báo lỗi.
                    val selected = chooseAsset(assets)
                    val tag = release.optString("tag_name").trim()
                    val releaseName = release.optString("name").trim()

                    DownloadStore.updateTracked(trackedId) { stored ->
                        stored.latestTag = tag
                        stored.latestName = releaseName
                        stored.assets = assets.toMutableList()
                        // Giữ file chính cũ nếu còn ở bản mới (khớp theo khoá
                        // chuẩn hoá, tên file đổi version vẫn nhận ra).
                        val previousChoice = assets.firstOrNull {
                            stored.assetName.isNotBlank() &&
                                assetLinkKey(it.name) == assetLinkKey(stored.assetName)
                        }
                        val finalAsset = previousChoice ?: selected
                        stored.assetName = finalAsset?.name.orEmpty()
                        stored.assetUrl = finalAsset?.url.orEmpty()
                        stored.assetSizeBytes = finalAsset?.sizeBytes ?: 0L
                        stored.assetSha256 = finalAsset?.sha256.orEmpty()
                        stored.releaseUrl = release.optString("html_url")
                        stored.publishedAt = release.optString("published_at")
                            .substringBefore('T')
                        stored.lastCheckedAt = System.currentTimeMillis()
                        stored.etag = response.header("ETag").orEmpty()
                        stored.error = ""
                        if (stored.name.isBlank()) {
                            stored.name = prettyRepoName(stored.repo)
                        }
                    }
                }
            }.onFailure { error ->
                DownloadStore.updateTracked(trackedId) {
                    it.lastCheckedAt = System.currentTimeMillis()
                    it.error = error.message ?: error.javaClass.simpleName
                }
            }
        }

    /** Mọi file trong Release để hiện mỗi file một dòng: file khuyến nghị
     *  (APK điểm cao nhất) lên đầu, còn lại theo tên. Chưa check lần nào mà
     *  còn trường file cũ thì hiện file đó. File đã bị bỏ theo dõi riêng
     *  (v1.7.7) thì ẩn khỏi danh sách — trạng thái repo (updateState) tính
     *  từ danh sách này nên tự không tính file ẩn nữa. */
    fun displayAssets(tracked: TrackedApp): List<ReleaseAsset> {
        val all = if (tracked.assets.isNotEmpty()) {
            tracked.assets
        } else if (tracked.assetUrl.isNotBlank()) {
            listOf(
                ReleaseAsset(
                    tracked.assetName, tracked.assetUrl,
                    tracked.assetSizeBytes, tracked.assetSha256,
                ),
            )
        } else {
            emptyList()
        }
        val visible = all.filterNot { tracked.isAssetIgnored(it) }
        val primary = chooseAsset(visible)
        return visible.sortedWith(
            compareByDescending<ReleaseAsset> { it == primary }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
    }

    fun updateState(context: Context, tracked: TrackedApp): UpdateState {
        val states = displayAssets(tracked)
            .filter { it.name.endsWith(".apk", ignoreCase = true) }
            .map { assetState(context, tracked, it) }
        return when {
            UpdateState.UPDATE_AVAILABLE in states -> UpdateState.UPDATE_AVAILABLE
            UpdateState.NOT_INSTALLED in states -> UpdateState.NOT_INSTALLED
            states.isNotEmpty() && states.all { it == UpdateState.UP_TO_DATE } ->
                UpdateState.UP_TO_DATE
            UpdateState.DOWNLOADED in states -> UpdateState.DOWNLOADED
            else -> UpdateState.UNKNOWN
        }
    }

    /** Trạng thái cập nhật riêng của một file theo liên kết app của file đó. */
    fun assetState(
        context: Context,
        tracked: TrackedApp,
        asset: ReleaseAsset,
    ): UpdateState {
        if (tracked.latestTag.isBlank() || asset.url.isBlank()) {
            return UpdateState.UNKNOWN
        }
        val link = tracked.linkFor(asset)
        val pkg = link?.packageName.orEmpty()
        val downloadedTag = link?.lastDownloadedTag.orEmpty()
        val installed = ApkTools.installedInfo(context, pkg)
        if (pkg.isNotBlank() && installed == null) {
            return if (tracked.latestTag == downloadedTag) {
                UpdateState.DOWNLOADED
            } else {
                UpdateState.NOT_INSTALLED
            }
        }
        val installedVersion = installed?.versionName.orEmpty()
        if (installedVersion.isNotBlank()) {
            return if (isVersionNewer(tracked.latestTag, installedVersion)) {
                UpdateState.UPDATE_AVAILABLE
            } else {
                UpdateState.UP_TO_DATE
            }
        }
        return if (tracked.latestTag == downloadedTag) {
            UpdateState.DOWNLOADED
        } else {
            UpdateState.UPDATE_AVAILABLE
        }
    }

    enum class UpdateState {
        UNKNOWN,
        UPDATE_AVAILABLE,
        UP_TO_DATE,
        NOT_INSTALLED,
        DOWNLOADED,
    }

    fun installedVersion(context: Context, tracked: TrackedApp): String =
        ApkTools.installedInfo(context, tracked.packageName)?.versionName.orEmpty()

    fun installedVersionFor(context: Context, packageName: String): String =
        ApkTools.installedInfo(context, packageName)?.versionName.orEmpty()

    fun installedApps(context: Context): List<InstalledAppChoice> {
        val pm = context.packageManager
        return runCatching {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
                .mapNotNull { info ->
                    val app = info.applicationInfo ?: return@mapNotNull null
                    val label = app.loadLabel(pm).toString().trim()
                    if (label.isBlank()) return@mapNotNull null
                    InstalledAppChoice(
                        label = label,
                        packageName = app.packageName,
                        versionName = info.versionName.orEmpty(),
                        system = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    )
                }
                .sortedWith(
                    compareBy<InstalledAppChoice> { it.system }
                        .thenBy { it.label.lowercase(Locale.ROOT) },
                )
        }.getOrDefault(emptyList())
    }

    fun chooseAsset(assets: List<ReleaseAsset>): ReleaseAsset? {
        return assets
            .filter { it.name.endsWith(".apk", ignoreCase = true) }
            .maxByOrNull { assetScore(it.name) }
    }

    fun isVersionNewer(candidate: String, current: String): Boolean {
        val candidateParts = versionParts(candidate)
        val currentParts = versionParts(current)
        if (candidateParts.isEmpty() || currentParts.isEmpty()) {
            return candidate.trim().removePrefix("v") != current.trim().removePrefix("v")
        }
        val max = maxOf(candidateParts.size, currentParts.size)
        for (i in 0 until max) {
            val left = candidateParts.getOrElse(i) { 0L }
            val right = currentParts.getOrElse(i) { 0L }
            if (left != right) return left > right
        }
        val candidatePrerelease = candidate.contains('-')
        val currentPrerelease = current.contains('-')
        return currentPrerelease && !candidatePrerelease
    }

    private fun chooseRelease(releases: JSONArray, includePrerelease: Boolean): JSONObject? {
        var fallback: JSONObject? = null
        for (i in 0 until releases.length()) {
            val release = releases.optJSONObject(i) ?: continue
            if (release.optBoolean("draft")) continue
            if (!includePrerelease && release.optBoolean("prerelease")) continue
            val assets = parseAssets(release.optJSONArray("assets"))
            if (assets.any { it.name.endsWith(".apk", ignoreCase = true) }) {
                return release
            }
            if (fallback == null) fallback = release
        }
        return fallback
    }

    private fun parseAssets(array: JSONArray?): List<ReleaseAsset> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val asset = array.optJSONObject(i) ?: continue
                val name = asset.optString("name").trim()
                val url = asset.optString("browser_download_url").trim()
                if (name.isBlank() || url.isBlank()) continue
                add(
                    ReleaseAsset(
                        name = name,
                        url = url,
                        sizeBytes = asset.optLong("size"),
                        sha256 = parseDigest(asset.optString("digest")),
                    ),
                )
            }
        }
    }

    /** GitHub asset digest looks like "sha256:<64 hex>"; anything else is ignored. */
    private fun parseDigest(raw: String): String {
        val hex = raw.trim().lowercase(Locale.ROOT).removePrefix("sha256:")
        return if (hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) hex else ""
    }

    private fun assetScore(name: String): Int {
        val lower = name.lowercase(Locale.ROOT)
        var score = 0
        when {
            "arm64-v8a" in lower || "arm64" in lower || "aarch64" in lower -> score += 100
            "universal" in lower || "all" in lower -> score += 70
            "armeabi-v7a" in lower || "arm-v7" in lower -> score += 25
            "x86_64" in lower || "x86" in lower -> score -= 100
            else -> score += 55
        }
        if ("release" in lower) score += 8
        if ("signed" in lower) score += 5
        if ("debug" in lower) score -= 60
        if ("unsigned" in lower) score -= 80
        if ("source" in lower || "sources" in lower) score -= 80
        if ("fdroid" in lower) score += 3
        return score
    }

    private fun versionParts(raw: String): List<Long> {
        val text = raw.trim()
        val dotted = Regex("(?i)(?:^|[^0-9])v?(\\d+(?:\\.\\d+){1,3})")
            .find(text)?.groupValues?.getOrNull(1)
        val single = Regex("(?i)^v(\\d+)(?:[-+].*)?$")
            .find(text)?.groupValues?.getOrNull(1)
        val version = dotted ?: single ?: return emptyList()
        return version.split('.').mapNotNull { it.toLongOrNull() }
    }

    private fun autoMatchInstalledApp(
        context: Context,
        tracked: TrackedApp,
    ): InstalledAppChoice? {
        val repoKey = normalize(tracked.repo)
        val ownerKey = normalize(tracked.owner)
        val matches = installedApps(context).filter { app ->
            val labelKey = normalize(app.label)
            val packageKey = normalize(app.packageName)
            val lastPackagePart = normalize(app.packageName.substringAfterLast('.'))
            labelKey == repoKey ||
                lastPackagePart == repoKey ||
                (repoKey.length >= 5 && packageKey.contains(repoKey)) ||
                (ownerKey.length >= 4 && repoKey.length >= 4 &&
                    packageKey.contains(ownerKey) && packageKey.contains(repoKey))
        }
        return matches.singleOrNull()
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun prettyRepoName(repo: String): String =
        repo.replace('-', ' ').replace('_', ' ').trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
}
