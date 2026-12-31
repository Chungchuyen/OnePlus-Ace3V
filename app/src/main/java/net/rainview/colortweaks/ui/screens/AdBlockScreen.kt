package net.rainview.colortweaks.ui.screens

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.XposedServiceHub
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.rainview.colortweaks.ui.CouiPage
import tw.fatminmin.xposed.minminguard.next.Common
import tw.fatminmin.xposed.minminguard.next.RootForceStopper
import tw.fatminmin.xposed.minminguard.next.SettingsUriGrantManager
import tw.fatminmin.xposed.minminguard.next.ZygiskBackendInstaller

/**
 * Mục "Chặn quảng cáo trong app" trong ColorTweaks: cơ chế gốc
 * ReMinMinGuard (GPL-3.0) — companion Zygisk/LSPlant chặn SDK quảng cáo
 * theo từng app, không đổi DNS/VPN nên giữ miễn phí YouTube của SIM.
 * Config ghi vào ModSettings (device-protected) đúng định dạng gốc,
 * đồng bộ sang Remote Preferences cho entry hệ thống, companion app tự
 * cài/cập nhật qua root khi bấm nút.
 */
@Composable
fun AdBlockScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs = remember {
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences(Common.MOD_PREFS, Context.MODE_PRIVATE)
    }
    var mode by remember {
        mutableStateOf(prefs.getString(Common.KEY_MODE, Common.VALUE_MODE_BLACKLIST)
            ?: Common.VALUE_MODE_BLACKLIST)
    }
    var companionState by remember { mutableStateOf("Chưa kiểm tra") }
    var confirmApply by remember { mutableStateOf<List<String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }

    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    val apps = rememberPickedApps(context, showSystem)
    val selectedApps = remember(apps, refreshTick) {
        apps.map { it.pkg }.filter { pkg ->
            prefs.getBoolean(pkg, false) || prefs.getBoolean(pkg + "_whitelist", false)
        }.toSet()
    }
    val visibleApps = remember(apps, query, selectedApps) {
        filterPickedApps(apps, query, selectedApps)
    }
    val stats = remember(refreshTick) {
        context.getSharedPreferences("AdBlockStats", Context.MODE_PRIVATE).all
            .mapValues { (it.value as? Number)?.toLong() ?: 0L }
    }

    fun syncRemote() {
        // Chỉ một listener dùng chung cho cả tiến trình (AdBlockRemoteSync ở
        // cuối file): trước đây mỗi lần lưu lại đăng ký thêm một listener vào
        // hub nên lưu càng nhiều, mỗi lần LSPosed bind lại càng ghi trùng.
        AdBlockRemoteSync.sync(prefs)
    }

    fun save(editor: SharedPreferences.Editor) {
        editor.apply()
        SettingsUriGrantManager.syncAsync(context, prefs)
        syncRemote()
        refreshTick++
    }

    fun checkCompanion() {
        busy = true
        ZygiskBackendInstaller.checkInstalled(context) { result ->
            busy = false
            // Cờ cho boot receiver: đã cài (kể cả chờ khởi động lại) thì
            // mới quét/cấp quyền lúc khởi động ở chế độ whitelist/auto.
            prefs.edit()
                .putBoolean(
                    Common.KEY_COMPANION_INSTALLED,
                    result.success || result.output == "pending_reboot",
                )
                .apply()
            companionState = if (result.success) {
                "Đã cài và đang hoạt động"
            } else {
                result.error ?: "Chưa cài"
            }
        }
    }

    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()
    // busy tắt chắc chắn kể cả callback root không về.
    androidx.compose.runtime.LaunchedEffect(busy) {
        if (busy) {
            kotlinx.coroutines.delay(60_000L)
            busy = false
        }
    }
    CouiPage(
        title = "Chặn quảng cáo trong app",
        modifier = modifier,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        // busy là việc áp dụng/kiểm tra companion riêng, không
        // OR vào pull to refresh kẻo kéo lúc busy treo thì trang
        // kẹt Đang làm mới và nuốt cuộn.
        isRefreshing = refreshState.isRefreshing,
        onRefresh = {
            refreshTick++
            checkCompanion()
            scope.launch { refreshState.run { kotlinx.coroutines.delay(600L) } }
        },
        overlays = {
            confirmApply?.let { targets ->
                com.quicktoolbox.kt.guard.ui.components.AppDialog(
                    title = "Buộc dừng ${targets.size} app?",
                    summary = "Áp dụng ngay sẽ buộc dừng ${targets.size} app để lần mở sau " +
                        "dùng cấu hình chặn quảng cáo mới. App đang dùng dở có thể " +
                        "mất nội dung chưa lưu. App bị chặn cũng được cấp quyền " +
                        "QUERY_ALL_PACKAGES như ghi ở mục Lưu ý.",
                    onDismiss = { confirmApply = null },
                    negativeText = "Huỷ",
                    onNegative = { confirmApply = null },
                    neutralText = "Buộc dừng",
                    onNeutral = {
                        confirmApply = null
                        targets.forEach { RootForceStopper.forceStop(it, null) }
                        scope.launch {
                            snackbarHostState.showSnackbar("Đã buộc dừng ${targets.size} app")
                        }
                    },
                )
            }
        },
    ) {
        item(key = "ad_companion") {
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        BasicComponent(
                            title = "Companion chặn quảng cáo",
                            summary = "$companionState. Cần một trình Zygisk đang bật " +
                                "(KernelSU/APatch/Magisk). Cài xong khởi động lại máy. " +
                                "Không đổi DNS nên giữ miễn phí YouTube của SIM; " +
                                "không chặn được quảng cáo YouTube.",
                        )
                    }
                    item {
                        ArrowPreference(
                            title = if (busy) "Đang xử lý…" else "Kiểm tra companion",
                            summary = "Kiểm tra module root đã cài và đang hoạt động chưa",
                            endActions = if (busy) {
                                {
                                    com.quicktoolbox.kt.guard.ui.components
                                        .AppRefreshProgress(small = true)
                                }
                            } else {
                                null
                            },
                            onClick = { if (!busy) checkCompanion() },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Cài / cập nhật companion qua root",
                            summary = "App tự đóng gói và cài thành module root, " +
                                "xong bạn khởi động lại máy",
                            onClick = {
                                if (!busy) {
                                    busy = true
                                    ZygiskBackendInstaller.install(context) { result ->
                                        busy = false
                                        if (result.success) {
                                            prefs.edit()
                                                .putBoolean(Common.KEY_COMPANION_INSTALLED, true)
                                                .apply()
                                        }
                                        companionState = if (result.success) {
                                            "Đã cài, hãy khởi động lại máy"
                                        } else {
                                            result.error ?: "Cài thất bại"
                                        }
                                        scope.launch {
                                            snackbarHostState.showSnackbar(companionState)
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
        item(key = "ad_mode") {
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        // Giá trị đang chọn hiện cuối hàng, ấn ra menu con thả
                        // xuống tại chỗ (Nguyễn chốt 2026-12-26: đừng ẩn trạng
                        // thái, không xoay vòng). Summary là hướng dẫn cố định
                        // giải thích cả ba chế độ, dài nên ẩn sau icon i.
                        OverlayDropdownPreference(
                            title = "Chế độ chặn",
                            summary = "Danh sách đen: chỉ chặn app bật công tắc bên dưới. " +
                                "Danh sách trắng: app bật công tắc được hiện quảng cáo, còn lại chặn. " +
                                "Tự động: chặn mọi app, công tắc từng app không còn tác dụng chọn lọc.",
                            items = listOf("Danh sách đen", "Danh sách trắng", "Tự động"),
                            selectedIndex = when (mode) {
                                Common.VALUE_MODE_WHITELIST -> 1
                                Common.VALUE_MODE_AUTO -> 2
                                else -> 0
                            },
                            onSelectedIndexChange = { index ->
                                val next = listOf(
                                    Common.VALUE_MODE_BLACKLIST,
                                    Common.VALUE_MODE_WHITELIST,
                                    Common.VALUE_MODE_AUTO,
                                )[index]
                                if (next != mode) {
                                    mode = next
                                    save(prefs.edit().putString(Common.KEY_MODE, next))
                                }
                            },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Áp dụng ngay",
                            summary = "Buộc dừng app đã chọn để áp dụng cấu hình mới",
                            onClick = {
                                val targets = apps.map { it.pkg }.filter { pkg ->
                                    when (mode) {
                                        Common.VALUE_MODE_AUTO -> true
                                        Common.VALUE_MODE_WHITELIST ->
                                            !prefs.getBoolean(pkg + "_whitelist", false)
                                        else -> prefs.getBoolean(pkg, false)
                                    }
                                }
                                if (targets.isEmpty()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Chưa chọn app nào")
                                    }
                                } else {
                                    confirmApply = targets
                                }
                            },
                        )
                    }
                }
            }
        }
        item(key = "ad_apps_title") { PreferenceCategory(title = "CHỌN ỨNG DỤNG", marginStartType = PreferenceCategoryMarginStartType.Small) }
        item(key = "ad_search") {
            AppSearchCard(
                query = query,
                onQueryChange = { query = it },
                showSystem = showSystem,
                onShowSystemChange = { showSystem = it },
            )
        }
        item(key = "ad_apps") {
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                // Danh sách chọn app dùng chung (mẫu FCMfix +
                // AlphabetIndexBar): đã chọn lên đầu, còn lại theo tên;
                // công tắc phụ Lọc URL WebView hiện dưới hàng app đang bật.
                com.quicktoolbox.kt.guard.ui.components.AppPickerList(
                    entries = visibleApps.map { (label, pkg, _) ->
                        val key = if (mode == Common.VALUE_MODE_WHITELIST) {
                            pkg + "_whitelist"
                        } else {
                            pkg
                        }
                        val blocked = stats[pkg] ?: 0L
                        com.quicktoolbox.kt.guard.ui.components.AppListEntry(
                            key = pkg,
                            pkg = pkg,
                            label = label,
                            subtitle = if (blocked > 0) {
                                "$pkg · đã chặn $blocked quảng cáo"
                            } else {
                                pkg
                            },
                            selected = prefs.getBoolean(key, false),
                        )
                    },
                    onToggle = { entry, on ->
                        val key = if (mode == Common.VALUE_MODE_WHITELIST) {
                            entry.key + "_whitelist"
                        } else {
                            entry.key
                        }
                        save(prefs.edit().putBoolean(key, on))
                    },
                    emptyText = "Không tìm thấy ứng dụng",
                    extraContent = { entry ->
                        val key = if (mode == Common.VALUE_MODE_WHITELIST) {
                            entry.key + "_whitelist"
                        } else {
                            entry.key
                        }
                        if (mode != Common.VALUE_MODE_AUTO &&
                            prefs.getBoolean(key, false)
                        ) {
                            SwitchPreference(
                                title = "Lọc URL WebView: ${entry.label}",
                                summary = "Chặn thêm URL quảng cáo trong WebView của app này",
                                checked = prefs.getBoolean(entry.key + "_url", false),
                                onCheckedChange = { on ->
                                    save(prefs.edit().putBoolean(entry.key + "_url", on))
                                },
                            )
                        }
                    },
                )
            }
        }
        item(key = "ad_note") {
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        BasicComponent(
                            title = "Lưu ý",
                            summary = "Chỉ bật cho vài app hay có quảng cáo; không bật cho " +
                                "YouTube, Facebook, TikTok, Zalo, Messenger và app ngân hàng. " +
                                "Đổi lựa chọn xong bấm Áp dụng ngay hoặc mở lại app đó. " +
                                "Lưu ý quyền: app bị chặn quảng cáo được hệ thống cấp thêm quyền " +
                                "QUERY_ALL_PACKAGES (thấy danh sách app đã cài) để lõi chặn hoạt động; " +
                                "ở chế độ Tự động điều này áp cho mọi app. Công tắc từng app không " +
                                "có tác dụng chọn lọc ở chế độ Tự động.",
                        )
                    }
                }
            }
        }
    }

}

/**
 * Đồng bộ ModSettings sang Remote Preferences với đúng MỘT listener cho cả
 * tiến trình: đăng ký vào [XposedServiceHub] lần đầu tiên cần đồng bộ, các
 * lần lưu sau chỉ ghi lại. Chưa có service (LSPosed chưa bind) thì nhớ việc
 * đang chờ và ghi ngay khi bind; service chết thì chờ lần bind kế tiếp.
 * Các lần ghi chạy tuần tự dưới một khoá và đọc prefs tại thời điểm ghi nên
 * bản ghi sau luôn là cấu hình mới nhất, không chen nhau làm mất khoá.
 */
// internal (không private) để ConfigBackup.import() xếp hàng ghi lại bản
// remote ModSettings khi nhập lúc service chưa bind — cùng cơ chế màn này
// dùng khi bấm Lưu.
internal object AdBlockRemoteSync {
    private val lock = Any()
    private var service: XposedService? = null
    private var pendingPrefs: SharedPreferences? = null
    private var registered = false

    fun sync(prefs: SharedPreferences) {
        val bound: XposedService?
        val wasRegistered: Boolean
        synchronized(lock) {
            pendingPrefs = prefs
            wasRegistered = registered
            if (!registered) {
                registered = true
                XposedServiceHub.register(object : XposedServiceHelper.OnServiceListener {
                    override fun onServiceBind(boundService: XposedService) {
                        val waiting: SharedPreferences?
                        synchronized(lock) {
                            service = boundService
                            waiting = pendingPrefs
                        }
                        if (waiting != null) writeAsync(boundService, waiting)
                    }

                    override fun onServiceDied(diedService: XposedService) {
                        synchronized(lock) {
                            if (service === diedService) service = null
                        }
                    }
                })
            }
            bound = service
        }
        // Hub gọi onServiceBind ngay trong register() nếu service đã bind sẵn
        // và lần gọi đó đã xếp hàng ghi, nên lần đăng ký đầu không ghi thêm.
        if (wasRegistered && bound != null) writeAsync(bound, prefs)
    }

    private fun writeAsync(boundService: XposedService, prefs: SharedPreferences) {
        CoroutineScope(Dispatchers.IO).launch {
            synchronized(lock) {
                runCatching {
                    val remote = boundService.getRemotePreferences(Common.MOD_PREFS)
                    val editor = remote.edit().clear()
                    for ((k, v) in prefs.all) {
                        when (v) {
                            is String -> editor.putString(k, v)
                            is Boolean -> editor.putBoolean(k, v)
                            is Int -> editor.putInt(k, v)
                            is Long -> editor.putLong(k, v)
                            is Float -> editor.putFloat(k, v)
                            is Set<*> -> editor.putStringSet(
                                k,
                                v.map { it.toString() }.toSet(),
                            )
                        }
                    }
                    editor.commit()
                }
            }
        }
    }
}
