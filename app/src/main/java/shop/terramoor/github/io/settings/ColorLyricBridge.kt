package shop.terramoor.github.io.settings

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import com.topjohnwu.superuser.Shell
import io.github.andrealtb.coloroslyrics.provider.universal.LyricsSourceConfigStore
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalAppIo
import io.github.andrealtb.coloroslyrics.provider.universal.UniversalSettingsConstants
import io.github.andrealtb.coloroslyrics.provider.universal.api.CandidateLyricsResult
import io.github.andrealtb.coloroslyrics.provider.universal.api.LyricsSourceAggregator
import io.github.andrealtb.coloroslyrics.provider.universal.api.SearchCandidate
import io.github.libxposed.service.TrustedXposedProvider
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import shop.terramoor.github.io.diagnostics.DiagnosticLog
import shop.terramoor.github.io.diagnostics.DiagnosticStore
import shop.terramoor.github.io.systemui.NativeContract

enum class XposedConnectionState {
    CHECKING,
    DISCONNECTED,
    NO_SCOPE,
    READY,
    FAILED
}

data class RecentLyricItem(
    val key: String,
    val title: String,
    val artist: String,
    val source: String,
    val translationLang: String
)

data class ManualLyricCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val source: String,
    val durationMs: Long,
    val artworkUrl: String = "",
    internal val raw: SearchCandidate
)

data class InstalledPlayerOption(
    val packageName: String,
    val label: String,
    val isBound: Boolean
)

data class FluidLyricsUiState(
    val connection: XposedConnectionState = XposedConnectionState.CHECKING,
    val apiVersion: Int = 0,
    val lastError: String? = null,
    val enabled: Boolean = true,
    val doubleLine: Boolean = true,
    val secondRowContent: String = "LYRIC", // LYRIC, PRONUNCIATION (dịch đã bỏ)
    val wordLyrics: Boolean = true,
    val wordLift: Boolean = true,
    val lyricBold: Boolean = true,
    val introDots: Boolean = true,
    val cameraWordAvoidance: Boolean = false,
    val fallbackSingleLineExpand: Boolean = true,
    val lyricAlignment: String = "LEFT", // LEFT, CENTER
    val artwork: Boolean = true,
    val lyricTintEnabled: Boolean = true,
    val lyricTintMode: String = "GRADIENT", // GRADIENT, OKLCH, TEXTURE
    val showCover: Boolean = true,
    val showWaveform: Boolean = true,
    val borderProgress: Boolean = false,
    val borderProgressFollowTint: Boolean = false,
    val borderProgressHdr: Boolean = false,
    val cameraFade: Boolean = true,
    val trueFullScreen: Boolean = false,
    val hdrLyricHighlight: Boolean = false,
    val hdrFirstRow: Boolean = true,
    val hdrSecondRow: Boolean = false,
    val hdrBackground: Boolean = false,
    val cos16AodLyrics: Boolean = true,
    val cos16AodUnlockWhitelist: Boolean = true,
    val lineMotion: String = "UP", // UP, FADE, NONE
    val noLyricsMode: String = "TRACK", // TRACK, NATIVE, EMPTY
    val pauseBehavior: String = "KEEP_CURRENT", // KEEP_CURRENT, RESTORE_NATIVE
    val providerMode: String = "builtin", // builtin, super_lyric, lyric_info, lyricon
    // Nhóm `capsule` vừa nhập từ file sao lưu, hook trong SystemUI chưa đọc
    // lại nên giá trị mới chưa có tác dụng — UI hiện đúng giá trị vừa nhập
    // nhưng xám đi (xem PendingReboot). Chỉ xoá khi khởi động lại máy thật.
    val pendingReboot: Boolean = false,
    val externalNetworkFallback: Boolean = false,
    // Source priority order & bound music players
    val enabledSources: List<String> = listOf("QQ", "NETEASE", "KUGOU", "APPLE_MUSIC"),
    val allSources: List<String> = listOf(
        "QQ", "NETEASE", "KUGOU", "APPLE_MUSIC",
        "LRCLIB", "LYRICSPLUS", "UNISON", "LRC_RED", "KARALYR", "AMLL", "AMLL_BETA", "LUNABEAT"
    ),
    val boundPlayers: Set<String> = emptySet(),
    val installedPlayers: List<InstalledPlayerOption> = emptyList(),
    // Now playing snapshot, recent cached lyrics & manual search
    val nowPlayingTitle: String = "",
    val nowPlayingArtist: String = "",
    val nowPlayingDurationMs: Long? = null,
    val nowPlayingArtwork: Bitmap? = null,
    val recentLyrics: List<RecentLyricItem> = emptyList(),
    val isLoadingRecentLyrics: Boolean = false,
    val manualSearchResults: List<ManualLyricCandidate> = emptyList(),
    val isSearchingManualLyrics: Boolean = false,
    // Fine-tuning sliders
    val firstRowSize: Int = 12,
    val secondRowSize: Int = 8,
    val islandWidth: Int = 170,
    val artworkBlur: Int = 5,
    val artworkDim: Int = 0,
    val tintStrength: Int = 100,
    val borderProgressBrightness: Int = 65,
    val hdrBrightness: Int = 150,
    val lyricDelayMs: Int = 0
)

/**
 * Bridge between Guard's Material 3 Aquamorphic UI and Color-lyric's
 * LSPosed API 102 runtime (`TrustedXposedProvider`, `CapsuleSettings`, `BuiltinLyricsConfig`).
 */
object ColorLyricBridge : XposedServiceHelper.OnServiceListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(FluidLyricsUiState())
    val uiState: StateFlow<FluidLyricsUiState> = _uiState.asStateFlow()

    @Volatile private var appContext: Application? = null
    @Volatile private var service: XposedService? = null
    @Volatile private var remotePrefs: SharedPreferences? = null
    // Giá trị ô Cài đặt nhanh đặt khi LSPosed chưa bind xong: áp vào
    // remote prefs ngay lần refresh đầu tiên đọc được prefs.
    @Volatile private var pendingTileEnabled: Boolean? = null
    private var diagnostics: DiagnosticLog? = null

    fun install(app: Application) {
        if (appContext != null) return
        appContext = app
        if (Application.getProcessName() == "${app.packageName}:superlyric") return
        diagnostics = DiagnosticLog("ColorOSPlus-Lyrics") { DiagnosticStore.append(app, it) }
        runCatching { BuiltinLyricsConfig.install(app) }
        refreshBuiltinConfig(app)
        observeBuiltinEvents()
        // Listener LSPosed duy nhất qua hub của app chính (tránh ghi đè FCMfix/ColorTweaks/Coogle).
        runCatching { com.quicktoolbox.kt.XposedServiceHub.register(this) }
            .onFailure { err ->
                diagnostics?.failure("Register XposedServiceHub listener", err)
                _uiState.update {
                    it.copy(
                        connection = XposedConnectionState.FAILED,
                        lastError = "XposedServiceHub: ${err.javaClass.simpleName}: ${err.message}"
                    )
                }
            }
        mainHandler.postDelayed({
            if (service == null) refresh()
        }, 1200)
    }

    override fun onServiceBind(service: XposedService) {
        mainHandler.post {
            this.service = service
            this.remotePrefs = null
            appContext?.let { app ->
                UniversalAppIo.execute { runCatching { BuiltinLyricsConfig.syncAll(app) } }
            }
            refresh()
        }
    }

    override fun onServiceDied(service: XposedService) {
        mainHandler.post {
            if (this.service === service) {
                this.service = null
                this.remotePrefs = null
                refresh()
            }
        }
    }

    fun refresh() {
        val app = appContext ?: return
        refreshBuiltinConfig(app)
        UniversalAppIo.execute {
            runCatching { BuiltinLyricsConfig.syncAll(app) }
        }
        BuiltinLyricsEvents.requestSnapshot(app)
        val bound = service
        if (bound == null) {
            // LSPosed chưa bind: hiện cấu hình cũ từ file local "capsule"
            // (chỉ là bản sao, KHÔNG cùng backing store với remote prefs —
            // remote sống trong SQLite của daemon LSPosed) thay vì mặc định.
            // Chỉ đọc, không ghi gì — kể cả không đồng bộ mirror
            // BuiltinLyricsConfig (syncMirror = false). Ô Cài đặt nhanh đã
            // đổi trước khi bind (pendingTileEnabled) vẫn giữ nguyên giá
            // trị chờ ghi, không bị giá trị cũ trong file ghi đè mất.
            val local = runCatching {
                CapsuleSettings.read(app.getSharedPreferences(CapsuleSettings.GROUP, Context.MODE_PRIVATE))
            }.getOrNull()
            if (local != null) {
                val pending = pendingTileEnabled
                applyCapsuleSettingsToState(XposedConnectionState.DISCONNECTED, 0, local, syncMirror = false)
                if (pending != null) _uiState.update { it.copy(enabled = pending) }
            } else {
                _uiState.update { it.copy(connection = XposedConnectionState.DISCONNECTED, apiVersion = 0) }
            }
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val inScope = NativeContract.SYSTEM_UI in bound.scope
                    // RemotePreferences là snapshot nạp 1 lần lúc newInstance
                    // (chỉ đổi khi ghi qua chính instance đó — xem
                    // libxposed RemotePreferences.mMap): nhập từ file sao
                    // lưu ghi qua instance khác trong ConfigBackup nên KHÔNG
                    // được dùng lại instance cũ — mỗi lần refresh phải lấy
                    // instance mới từ daemon thì mới đọc đúng giá trị vừa
                    // nhập. Dùng lại instance cũ là lý do Fluid sau nhập
                    // vẫn hiện sai tới khi service bind lại.
                    val prefs = TrustedXposedProvider.readPreferences(bound, CapsuleSettings.GROUP)
                    remotePrefs = prefs
                    Triple(inScope, bound.apiVersion, CapsuleSettings.read(prefs))
                }
            }
            result.onSuccess { (inScope, apiVer, settings) ->
                val conn = if (inScope) XposedConnectionState.READY else XposedConnectionState.NO_SCOPE
                _uiState.update { it.copy(lastError = null) }
                val pending = pendingTileEnabled
                if (pending != null && pending != settings.enabled) {
                    // Ô nhanh đã đổi trạng thái trước khi bind: ghi thật vào
                    // remote prefs thay vì để refresh ghi đè mirror về cũ.
                    pendingTileEnabled = null
                    setBooleanPref(CapsuleSettings.ENABLED, pending)
                } else {
                    pendingTileEnabled = null
                    applyCapsuleSettingsToState(conn, apiVer, settings)
                }
            }.onFailure { err ->
                diagnostics?.failure("Read LSPosed preferences", err)
                _uiState.update {
                    it.copy(
                        connection = XposedConnectionState.FAILED,
                        lastError = "${err.javaClass.simpleName}: ${err.message}"
                    )
                }
            }
        }
    }

    private fun observeBuiltinEvents() {
        scope.launch {
            BuiltinLyricsEvents.snapshot.collect { snap ->
                val title = snap.fields["title"].orEmpty().takeUnless { it == "(missing)" }.orEmpty()
                val artist = snap.fields["artist"].orEmpty().takeUnless { it == "(missing)" }.orEmpty()
                val duration = snap.fields["durationMs"]?.toLongOrNull()
                _uiState.update {
                    it.copy(
                        nowPlayingTitle = title,
                        nowPlayingArtist = artist,
                        nowPlayingDurationMs = duration,
                        nowPlayingArtwork = snap.artwork?.takeUnless { bmp -> bmp.isRecycled }
                    )
                }
            }
        }
        scope.launch {
            BuiltinLyricsEvents.cachePage.collect { page ->
                _uiState.update {
                    it.copy(
                        isLoadingRecentLyrics = page.loading,
                        recentLyrics = page.rows.map { row ->
                            RecentLyricItem(
                                key = row.key,
                                title = row.title,
                                artist = row.artist,
                                source = formatSourceNameEn(row.source),
                                translationLang = row.translationLanguageTag
                            )
                        }
                    )
                }
            }
        }
    }

    private fun refreshBuiltinConfig(app: Application) {
        runCatching {
            val builtin = BuiltinLyricsConfig.read(app)
            _uiState.update {
                it.copy(
                    providerMode = builtin.providerMode.id,
                    externalNetworkFallback = builtin.externalNetworkFallback,
                    enabledSources = builtin.sources,
                    allSources = LyricsSourceConfigStore.ALL,
                    boundPlayers = builtin.players
                )
            }
        }
    }

    private fun applyCapsuleSettingsToState(
        connection: XposedConnectionState,
        apiVersion: Int,
        s: CapsuleSettings,
        // Đường hiển thị chỉ-đọc (service chưa bind) truyền false: chỉ
        // đọc file local, tuyệt đối không ghi mirror BuiltinLyricsConfig.
        syncMirror: Boolean = true,
    ) {
        // Đồng bộ mirror phía app với công tắc thật trong remote prefs (bản cũ
        // tắt capsule trước khi có mirror thì system_server vẫn phải dừng fetch).
        if (syncMirror) {
            appContext?.let { app ->
                if (BuiltinLyricsConfig.read(app).fluidEnabled != s.enabled) {
                    BuiltinLyricsConfig.setFluidEnabled(app, s.enabled)
                }
            }
        }
        // Nhóm `capsule` vừa nhập: công tắc hiện đúng nhưng xám đi tới khi
        // khởi động lại máy (xem PendingReboot).
        val pendingReboot = appContext?.let {
            com.quicktoolbox.kt.PendingReboot.isPending(it, CapsuleSettings.GROUP)
        } ?: false
        _uiState.update {
            it.copy(
                connection = connection,
                apiVersion = apiVersion,
                pendingReboot = pendingReboot,
                enabled = s.enabled,
                doubleLine = s.doubleLine,
                secondRowContent = s.secondRowContent.name,
                wordLyrics = s.wordLyrics,
                wordLift = s.wordLift,
                lyricBold = s.lyricBold,
                introDots = s.introDots,
                cameraWordAvoidance = s.cameraWordAvoidance,
                fallbackSingleLineExpand = s.fallbackSingleLineExpand,
                lyricAlignment = s.lyricAlignment.name,
                artwork = s.artwork,
                lyricTintEnabled = s.lyricTintEnabled,
                lyricTintMode = s.lyricTintMode.name,
                showCover = s.showCover,
                showWaveform = s.showWaveform,
                borderProgress = s.borderProgress,
                borderProgressFollowTint = s.borderProgressFollowTint,
                borderProgressHdr = s.borderProgressHdr,
                cameraFade = s.cameraFade,
                trueFullScreen = s.trueFullScreen,
                hdrLyricHighlight = s.hdrLyricHighlight,
                hdrFirstRow = s.hdrFirstRow,
                hdrSecondRow = s.hdrSecondRow,
                hdrBackground = s.hdrBackground,
                cos16AodLyrics = s.cos16AodLyrics,
                cos16AodUnlockWhitelist = s.cos16AodUnlockWhitelist,
                lineMotion = s.motion.name,
                noLyricsMode = s.noLyricsMode.name,
                pauseBehavior = s.pauseBehavior.name,
                firstRowSize = s[CapsuleTuning.FIRST_ROW_SIZE],
                secondRowSize = s[CapsuleTuning.SECOND_ROW_SIZE],
                islandWidth = s[CapsuleTuning.ISLAND_WIDTH],
                artworkBlur = s[CapsuleTuning.BLUR],
                artworkDim = s[CapsuleTuning.ARTWORK_DIM],
                tintStrength = s[CapsuleTuning.TINT_STRENGTH],
                borderProgressBrightness = s[CapsuleTuning.BORDER_PROGRESS_BRIGHTNESS],
                hdrBrightness = s[CapsuleTuning.HDR_LYRIC_BRIGHTNESS],
                lyricDelayMs = s[CapsuleTuning.LYRIC_DELAY]
            )
        }
    }

    /**
     * Bật/tắt lời bài hát từ ô Cài đặt nhanh: cùng đường với công tắc trong
     * app (remote prefs ENABLED + mirror BuiltinLyricsConfig). LSPosed chưa
     * bind thì lưu mirror + uiState ngay và xếp hàng ghi remote khi bind.
     */
    fun setEnabledFromTile(app: Application, value: Boolean) {
        install(app)
        pendingTileEnabled = value
        BuiltinLyricsConfig.setFluidEnabled(app, value)
        _uiState.update { it.copy(enabled = value) }
        if (remotePrefs != null) {
            pendingTileEnabled = null
            setBooleanPref(CapsuleSettings.ENABLED, value)
        }
    }

    /** Trả false (kèm uiState.lastError) khi chưa lưu được. */
    fun setBooleanPref(key: String, value: Boolean): Boolean {
        // Dịch lời đã bỏ: không cho bật đảo dòng dịch từ bất kỳ lối nào.
        val effective = if (key == CapsuleSettings.SWAP_TRANSLATION) false else value
        return commitRemoteEdit {
            putBoolean(key, effective)
            if (key == CapsuleSettings.ENABLED) {
                // Tắt là dừng cả tìm lời phía system_server, không chỉ ẩn capsule.
                appContext?.let { BuiltinLyricsConfig.setFluidEnabled(it, effective) }
            }
            if (key == CapsuleSettings.WORD_LYRICS) {
                appContext?.let { BuiltinLyricsConfig.setBoolean(it, "prefer_word_timed", value) }
            }
        }
    }

    fun setStringPref(key: String, value: String): Boolean {
        // Dịch lời đã bỏ: dòng 2 chỉ còn câu tiếp/phiên âm.
        val effective = if (key == CapsuleSettings.SECOND_ROW_CONTENT && value == "TRANSLATION") "LYRIC" else value
        return commitRemoteEdit { putString(key, effective) }
    }

    fun setIntPref(key: String, value: Int): Boolean {
        val tuning = CapsuleTuning.entries.firstOrNull { it.key == key }
        val normalized = tuning?.normalize(value) ?: value
        return commitRemoteEdit { putInt(key, normalized) }
    }

    fun setProviderMode(modeId: String) {
        val app = appContext ?: return
        val mode = LyricsProviderMode.fromId(modeId)
        BuiltinLyricsConfig.setProviderMode(app, mode)
        _uiState.update { it.copy(providerMode = mode.id) }
    }

    fun setExternalNetworkFallback(enabled: Boolean) {
        val app = appContext ?: return
        BuiltinLyricsConfig.setBoolean(app, UniversalSettingsConstants.KEY_EXTERNAL_NETWORK_FALLBACK, enabled)
        _uiState.update { it.copy(externalNetworkFallback = enabled) }
    }

    fun toggleLyricsSource(sourceId: String, enabled: Boolean) {
        val app = appContext ?: return
        val current = _uiState.value.enabledSources.toMutableList()
        if (enabled) {
            if (sourceId !in current) current.add(sourceId)
        } else {
            if (current.size <= 1) return // Always keep at least 1 active source
            current.remove(sourceId)
        }
        BuiltinLyricsConfig.setSources(app, current)
        _uiState.update { it.copy(enabledSources = current) }
    }

    fun moveLyricsSource(sourceId: String, direction: Int) {
        val app = appContext ?: return
        val current = _uiState.value.enabledSources.toMutableList()
        val idx = current.indexOf(sourceId)
        if (idx == -1) return
        val target = (idx + direction).coerceIn(0, current.lastIndex)
        if (target == idx) return
        current.removeAt(idx)
        current.add(target, sourceId)
        BuiltinLyricsConfig.setSources(app, current)
        _uiState.update { it.copy(enabledSources = current) }
    }

    fun loadRecentLyrics(query: String = "") {
        val app = appContext ?: return
        BuiltinLyricsEvents.requestSnapshot(app)
        BuiltinLyricsEvents.requestCachePage(app, query.trim(), append = false, ai = false)
    }

    fun requestNowPlayingSnapshot() {
        val app = appContext ?: return
        BuiltinLyricsEvents.requestSnapshot(app)
    }

    fun loadInstalledPlayers() {
        val app = appContext ?: return
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching {
                    val pm = app.packageManager
                    val bound = _uiState.value.boundPlayers
                    val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                        addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                    }
                    val resolved = pm.queryIntentActivities(intent, 0)
                        .map { it.activityInfo.packageName }
                        .distinct()
                    val allPkgs = (bound + resolved).distinct()
                    allPkgs.mapNotNull { pkg ->
                        val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
                        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
                        InstalledPlayerOption(
                            packageName = pkg,
                            label = label,
                            isBound = pkg in bound
                        )
                    }.sortedWith(
                        compareByDescending<InstalledPlayerOption> { it.isBound }
                            .thenByDescending {
                                val lp = it.packageName.lowercase()
                                lp.contains("music") || lp.contains("spotify") || lp.contains("zing") ||
                                    lp.contains("nct") || lp.contains("audio") || lp.contains("player") ||
                                    lp.contains("soundcloud") || lp.contains("tidal") || lp.contains("deezer") ||
                                    lp.contains("kugou") || lp.contains("kuwo") || lp.contains("qqmusic")
                            }
                            .thenBy { it.label.lowercase() }
                    )
                }.getOrDefault(emptyList())
            }
            _uiState.update { it.copy(installedPlayers = list) }
        }
    }

    fun toggleBoundPlayer(packageName: String, enabled: Boolean) {
        val app = appContext ?: return
        val updated = _uiState.value.boundPlayers.toMutableSet()
        if (enabled) updated.add(packageName) else updated.remove(packageName)
        BuiltinLyricsConfig.setPlayers(app, updated)
        UniversalAppIo.execute { runCatching { BuiltinLyricsConfig.syncAll(app) } }
        _uiState.update { state ->
            state.copy(
                boundPlayers = updated,
                installedPlayers = state.installedPlayers.map {
                    if (it.packageName == packageName) it.copy(isBound = enabled) else it
                }
            )
        }
    }

    fun deleteCachedLyric(key: String) {
        val app = appContext ?: return
        BuiltinLyricsEvents.cacheRequest(app, "delete", key = key)
        _uiState.update { state ->
            state.copy(recentLyrics = state.recentLyrics.filterNot { it.key == key })
        }
    }

    fun searchLyricsManually(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val sources = manualSearchSources(_uiState.value.enabledSources)
            .ifEmpty { listOf(LyricsSourceAggregator.SourceId.QQ, LyricsSourceAggregator.SourceId.NETEASE, LyricsSourceAggregator.SourceId.LRCLIB) }

        scope.launch {
            _uiState.update { it.copy(isSearchingManualLyrics = true, manualSearchResults = emptyList()) }
            runCatching {
                val aggregator = LyricsSourceAggregator()
                collectManualCandidates(
                    sources = sources,
                    search = { src ->
                        withContext(Dispatchers.IO) {
                            aggregator.searchCandidates(src, clean)
                        }
                    },
                    onUpdate = { list ->
                        _uiState.update { state ->
                            state.copy(
                                manualSearchResults = list.take(25).map { c ->
                                    ManualLyricCandidate(
                                        id = c.id,
                                        title = c.title,
                                        artist = c.artist,
                                        album = c.album,
                                        source = formatSourceNameEn(c.source),
                                        durationMs = c.durationMs,
                                        artworkUrl = c.coverUrl,
                                        raw = c
                                    )
                                }
                            )
                        }
                    }
                )
            }
            _uiState.update { it.copy(isSearchingManualLyrics = false) }
        }
    }

    fun applyManualCandidate(candidate: ManualLyricCandidate, onResult: (Boolean) -> Unit) {
        val app = appContext ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val aggregator = LyricsSourceAggregator()
                    val lyric = aggregator.fetchByCandidate(
                        candidate.raw,
                        preferTtml = _uiState.value.wordLyrics
                    )
                    if (lyric != null) {
                        val title = _uiState.value.nowPlayingTitle.ifBlank { candidate.title }
                        val artist = _uiState.value.nowPlayingArtist.ifBlank { candidate.artist }
                        val dur = _uiState.value.nowPlayingDurationMs ?: candidate.durationMs.takeIf { it > 0L }
                        BuiltinLyricsEvents.bindManual(app, title, artist, lyric, dur)
                        true
                    } else false
                }.getOrDefault(false)
            }
            onResult(ok)
        }
    }

    fun resetDefaults(): Boolean {
        return commitRemoteEdit {
            clear()
            putBoolean(CapsuleSettings.ENABLED, true)
            putBoolean(CapsuleSettings.DOUBLE_LINE, true)
            appContext?.let { BuiltinLyricsConfig.setFluidEnabled(it, true) }
        }
    }

    suspend fun loadArtworkThumbnail(url: String): Bitmap? {
        if (url.isBlank()) return null
        return runCatching { SearchResultArtwork.load(url) }.getOrNull()
    }

    suspend fun loadCachedCover(title: String, artist: String): Bitmap? {
        val app = appContext ?: return null
        if (title.isBlank()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                BuiltinLyricsEvents.cover(app, title, artist)?.takeUnless { it.isRecycled }
            }.getOrNull()
        }
    }

    fun formatSourceNameEn(raw: String): String {
        val cleaned = raw.trim()
            .substringAfter("universal/")
            .substringBefore('|')
            .trim()
        return when {
            cleaned.equals("QQ", true) || cleaned.contains("QQ音乐") -> "QQ Music"
            cleaned.equals("NETEASE", true) || cleaned.contains("网易云") -> "NetEase"
            cleaned.equals("KUGOU", true) || cleaned.contains("酷狗") -> "Kugou"
            cleaned.equals("APPLE_MUSIC", true) || cleaned.contains("苹果音乐") -> "Apple Music"
            cleaned.equals("LRCLIB", true) -> "LRCLIB"
            cleaned.equals("LYRICSPLUS", true) -> "LyricsPlus"
            cleaned.equals("UNISON", true) -> "Unison"
            cleaned.equals("LRC_RED", true) -> "lrc.red"
            cleaned.equals("KARALYR", true) -> "Karalyr"
            cleaned.equals("AMLL", true) -> "AMLL TTML"
            cleaned.equals("AMLL_BETA", true) -> "AMLL Beta"
            cleaned.equals("LUNABEAT", true) -> "LunaBeat"
            cleaned.contains("词幕") -> "Lyricon"
            else -> cleaned.ifBlank { "Online" }
        }
    }

    suspend fun restartSystemUiWithRoot(): Boolean = withContext(Dispatchers.IO) {
        if (!Shell.getShell().isRoot) return@withContext false
        val res = Shell.cmd("killall com.android.systemui 2>/dev/null || pkill -f com.android.systemui 2>/dev/null").exec()
        res.isSuccess
    }

    /**
     * Ghi prefs remote bất đồng bộ. Trả false ngay khi app/prefs chưa sẵn sàng;
     * commit hỏng/lỗi cũng đặt uiState.lastError "Chưa lưu được…" để UI Fluid
     * báo thật thay vì thành công giả. Ghi thành công thì xoá lastError.
     */
    private fun commitRemoteEdit(editBlock: SharedPreferences.Editor.() -> Unit): Boolean {
        val app = appContext
        val prefs = remotePrefs
        if (app == null || prefs == null) {
            _uiState.update {
                it.copy(lastError = "Chưa lưu được: LSPosed chưa sẵn sàng, kiểm tra phạm vi Fluid Cloud rồi thử lại.")
            }
            return false
        }
        val apiVer = _uiState.value.apiVersion
        val conn = _uiState.value.connection
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val editor = prefs.edit()
                    editBlock(editor)
                    if (editor.commit()) {
                        val settings = CapsuleSettings.read(prefs)
                        runCatching { CapsuleSettingsUpdate.publish(app, settings) }
                        settings
                    } else null
                }
            }
            val updated = result.getOrNull()
            if (updated != null) {
                applyCapsuleSettingsToState(conn, apiVer, updated)
                _uiState.update { it.copy(lastError = null) }
            } else {
                val cause = result.exceptionOrNull()
                _uiState.update {
                    it.copy(lastError = "Chưa lưu được cài đặt Fluid Cloud" +
                        (cause?.let { e -> ": ${e.javaClass.simpleName}: ${e.message}" } ?: " (commit thất bại)") +
                        ", thử lại sau.")
                }
            }
        }
        return true
    }

    object Keys {
        const val ENABLED = CapsuleSettings.ENABLED
        const val DOUBLE_LINE = CapsuleSettings.DOUBLE_LINE
        const val SECOND_ROW_CONTENT = CapsuleSettings.SECOND_ROW_CONTENT
        const val WORD_LYRICS = CapsuleSettings.WORD_LYRICS
        const val WORD_LIFT = CapsuleSettings.WORD_LIFT
        const val LYRIC_BOLD = CapsuleSettings.LYRIC_BOLD
        const val INTRO_DOTS = CapsuleSettings.INTRO_DOTS
        const val CAMERA_WORD_AVOIDANCE = CapsuleSettings.CAMERA_WORD_AVOIDANCE
        const val FALLBACK_SINGLE_LINE_EXPAND = CapsuleSettings.FALLBACK_SINGLE_LINE_EXPAND
        const val LYRIC_ALIGNMENT = CapsuleSettings.LYRIC_ALIGNMENT
        const val ARTWORK = CapsuleSettings.ARTWORK
        const val LYRIC_TINT_ENABLED = CapsuleSettings.LYRIC_TINT_ENABLED
        const val LYRIC_TINT_MODE = CapsuleSettings.LYRIC_TINT_MODE
        const val SHOW_COVER = CapsuleSettings.SHOW_COVER
        const val SHOW_WAVEFORM = CapsuleSettings.SHOW_WAVEFORM
        const val BORDER_PROGRESS = CapsuleSettings.BORDER_PROGRESS
        const val BORDER_PROGRESS_FOLLOW_TINT = CapsuleSettings.BORDER_PROGRESS_FOLLOW_TINT
        const val BORDER_PROGRESS_HDR = CapsuleSettings.BORDER_PROGRESS_HDR
        const val CAMERA_FADE = CapsuleSettings.CAMERA_FADE
        const val TRUE_FULL_SCREEN = CapsuleSettings.TRUE_FULL_SCREEN
        const val HDR_LYRIC_HIGHLIGHT = CapsuleSettings.HDR_LYRIC_HIGHLIGHT
        const val HDR_FIRST_ROW = CapsuleSettings.HDR_FIRST_ROW
        const val HDR_SECOND_ROW = CapsuleSettings.HDR_SECOND_ROW
        const val HDR_BACKGROUND = CapsuleSettings.HDR_BACKGROUND
        const val COS16_AOD_LYRICS = CapsuleSettings.COS16_AOD_LYRICS
        const val COS16_AOD_UNLOCK_WHITELIST = CapsuleSettings.COS16_AOD_UNLOCK_WHITELIST
        const val MOTION = CapsuleSettings.MOTION
        const val NO_LYRICS = CapsuleSettings.NO_LYRICS
        const val PAUSE_BEHAVIOR = CapsuleSettings.PAUSE_BEHAVIOR
        val FIRST_ROW_SIZE = CapsuleTuning.FIRST_ROW_SIZE.key
        val SECOND_ROW_SIZE = CapsuleTuning.SECOND_ROW_SIZE.key
        val ISLAND_WIDTH = CapsuleTuning.ISLAND_WIDTH.key
        val BLUR = CapsuleTuning.BLUR.key
        val ARTWORK_DIM = CapsuleTuning.ARTWORK_DIM.key
        val TINT_STRENGTH = CapsuleTuning.TINT_STRENGTH.key
        val BORDER_PROGRESS_BRIGHTNESS = CapsuleTuning.BORDER_PROGRESS_BRIGHTNESS.key
        val HDR_LYRIC_BRIGHTNESS = CapsuleTuning.HDR_LYRIC_BRIGHTNESS.key
        val LYRIC_DELAY = CapsuleTuning.LYRIC_DELAY.key
    }
}
