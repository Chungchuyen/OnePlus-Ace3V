package net.rainview.colortweaks.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.theme.COUITheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import com.quicktoolbox.kt.BuildConfig
import com.quicktoolbox.kt.KernelModuleManager
import com.quicktoolbox.kt.ScriptInstaller
import io.github.zopulus.coogle.CompanionInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.rainview.colortweaks.download.VideoEngineClient
import net.rainview.colortweaks.ui.CouiPage
import tw.fatminmin.xposed.minminguard.next.ZygiskBackendInstaller

private enum class CompanionConfirm { VIDEO, BOOT, COOGLE, ZYGISK, ALL }

private enum class CompanionDot { GREEN, YELLOW, RED }

/** Cham mau nho o dau mo ta trang thai companion (v1.8.8): xanh da cai
 *  hoat dong binh thuong, vang cho khoi dong lai/co ban moi, do chua cai/loi. */
@Composable
private fun CompanionStatusRow(title: String, summary: String, dot: CompanionDot) {
    val color = when (dot) {
        CompanionDot.GREEN -> Color(0xFF22C55E)
        CompanionDot.YELLOW -> Color(0xFFF59E0B)
        CompanionDot.RED -> Color(0xFFEF4444)
    }
    BasicComponent {
        Text(
            text = title,
            fontSize = 16.sp,
            color = COUITheme.colorScheme.labelPrimary,
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(color),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = summary,
                fontSize = 13.sp,
                color = COUITheme.colorScheme.labelSecondary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun moduleDot(info: KernelModuleManager.ModuleInfo?): CompanionDot = when {
    info == null -> CompanionDot.YELLOW
    !info.installed -> CompanionDot.RED
    info.pendingRemoval || info.pendingReboot || info.needsUpdate -> CompanionDot.YELLOW
    else -> CompanionDot.GREEN
}

/**
 * Quản lý mọi companion đi kèm tại một chỗ: Video Engine (APK riêng tải
 * video) và 3 module KernelSU (Boot Helper, Coogle Companion, lõi chặn
 * quảng cáo). Module đều mang tên "OnePlus Ace3V - <chức năng 2 từ>" và
 * version theo app. Cài/cập nhật/xoá từng cái hoặc tất cả, xoá hỏi trước.
 */
@Composable
fun CompanionManagerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // true khi mở trong Cài đặt app chính (đã có khung tên app + thanh tab):
    // không lồng Scaffold COUI trong Scaffold app chính, tránh tràn thẻ đầu.
    embedded: Boolean = false,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val videoState by VideoEngineClient.state.collectAsStateWithLifecycle()
    var modules by remember { mutableStateOf<List<KernelModuleManager.ModuleInfo>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<CompanionConfirm?>(null) }
    // Cài tất cả: cài lõi Zygisk trước, xong mới mở chọn file Video Engine.
    var installAllPending by remember { mutableStateOf(false) }

    fun message(text: String) {
        scope.launch { snackbarHostState.showSnackbar(text) }
    }

    fun checkModules() {
        scope.launch {
            modules = withContext(Dispatchers.IO) { KernelModuleManager.statusAll() }
        }
    }

    fun moduleState(id: String): String =
        modules.firstOrNull { it.id == id }?.summary ?: "Chưa kiểm tra"

    fun moduleInfo(id: String): KernelModuleManager.ModuleInfo? =
        modules.firstOrNull { it.id == id }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = VideoEngineClient.installFromUri(context, uri)
            busy = false
            VideoEngineClient.refresh(context)
            message(
                if (result.isSuccess) {
                    "Đã mở trình cài Video Engine, cài xong quay lại kiểm tra trạng thái"
                } else {
                    "Không cài được Video Engine: ${result.exceptionOrNull()?.message ?: "lỗi không rõ"}"
                },
            )
        }
    }

    fun installVideo() {
        if (!busy) {
            videoPicker.launch(
                arrayOf("application/vnd.android.package-archive", "*/*"),
            )
        }
    }

    fun installZygisk(thenInstallVideo: Boolean = false) {
        if (busy) return
        busy = true
        // Người dùng cài lại tay thì xoá cờ đã xoá để auto-update sau này chạy lại.
        KernelModuleManager.setModuleDisabled(context, "reminminguard_zygisk", false)
        installAllPending = thenInstallVideo
        ZygiskBackendInstaller.install(context) { result ->
            busy = false
            message(
                if (result.success) "Đã cài lõi chặn quảng cáo, hãy khởi động lại máy"
                else result.error ?: "Cài thất bại",
            )
            checkModules()
            if (installAllPending) {
                installAllPending = false
                installVideo()
            }
        }
    }

    fun deleteVideo() {
        VideoEngineClient.uninstallCompanion(context)
            .onSuccess { message("Đã mở trình gỡ Video Engine") }
            .onFailure { message("Không mở được trình gỡ Video Engine") }
    }

    fun deleteZygisk(thenDeleteVideo: Boolean = false) {
        if (busy) return
        busy = true
        // Ghi co "da xoa" nhu 2 module kia: tu cap nhat khong duoc dong vao
        // nua ke ca khi sau nay ban cu duoc cai tay qua KernelSU.
        KernelModuleManager.setModuleDisabled(context, "reminminguard_zygisk", true)
        ZygiskBackendInstaller.uninstall(context) { result ->
            busy = false
            if (!result.success) {
                KernelModuleManager.setModuleDisabled(context, "reminminguard_zygisk", false)
            }
            message(
                if (result.success) "Đã đánh dấu xoá lõi chặn quảng cáo, hãy khởi động lại máy"
                else result.error ?: "Xoá thất bại",
            )
            checkModules()
            if (thenDeleteVideo) deleteVideo()
        }
    }

    fun installBoot() {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { ScriptInstaller.installBootHelper(context) }
            busy = false
            message(
                if (ok) "Đã cài/cập nhật Boot Helper theo version app, không cần khởi động lại"
                else "Không cài được Boot Helper (cần quyền root)",
            )
            checkModules()
        }
    }

    fun installCoogle() {
        if (busy) return
        busy = true
        // Người dùng cài lại tay thì xoá cờ đã xoá để auto-update sau này chạy lại.
        KernelModuleManager.setModuleDisabled(context, "coogle_companion", false)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { CompanionInstaller.installPreservingFeatures(context) }
            }
            busy = false
            message(
                if (result.isSuccess) "Đã cài/cập nhật Coogle Companion, hãy khởi động lại máy"
                else "Không cài được Coogle Companion: ${result.exceptionOrNull()?.message ?: "lỗi không rõ"}",
            )
            checkModules()
        }
    }

    fun removeModule(id: String, label: String, thenDeleteVideo: Boolean = false) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { KernelModuleManager.remove(context, id) }
            busy = false
            message(
                if (ok) "Đã đánh dấu xoá $label, khởi động lại máy để gỡ hẳn"
                else "Không xoá được $label (cần quyền root)",
            )
            checkModules()
            if (thenDeleteVideo) deleteVideo()
        }
    }

    // Cài tất cả: Boot Helper + Coogle + lõi chặn quảng cáo, xong chọn file Video Engine.
    fun installAll() {
        if (busy) return
        busy = true
        // Cài lại tay thì xoá cờ đã xoá của Coogle (installZygisk xoá cờ
        // Zygisk, installBootHelper xoá cờ Boot Helper).
        KernelModuleManager.setModuleDisabled(context, "coogle_companion", false)
        scope.launch {
            val bootOk = withContext(Dispatchers.IO) { ScriptInstaller.installBootHelper(context) }
            val coogleOk = withContext(Dispatchers.IO) {
                runCatching { CompanionInstaller.installPreservingFeatures(context) }.isSuccess
            }
            busy = false
            message(
                "Boot Helper: ${if (bootOk) "đã cài" else "lỗi"} · " +
                    "Coogle Companion: ${if (coogleOk) "đã cài" else "lỗi"} · tiếp tục lõi chặn quảng cáo",
            )
            checkModules()
            installZygisk(thenInstallVideo = true)
        }
    }

    // Xoá tất cả: 3 module KernelSU + Video Engine.
    fun deleteAll() {
        if (busy) return
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) {
                KernelModuleManager.remove(context, ScriptInstaller.BOOT_MODULE_ID)
                KernelModuleManager.remove(context, "coogle_companion")
            }
            busy = false
            checkModules()
            deleteZygisk(thenDeleteVideo = true)
        }
    }

    LaunchedEffect(Unit) {
        VideoEngineClient.refresh(context)
        checkModules()
    }
    val refreshState = com.quicktoolbox.kt.guard.ui.components.rememberAppRefreshing()
    // busy tắt chắc chắn kể cả callback cài/xoá root không về.
    LaunchedEffect(busy) {
        if (busy) {
            kotlinx.coroutines.delay(120_000L)
            busy = false
        }
    }

    // Nhúng trong Cài đặt app chính (v1.5.2): embeddedTopInset của
    // CouiPage chừa khoảng NGOÀI danh sách (Box padding top) nên nội
    // dung không bao giờ cuộn chui dưới thẻ tên app của khung, thẻ đó
    // không lên kính mờ khi cuộn trang này như các trang khác; thanh
    // tiêu đề riêng của CouiPage lại nằm ngay dưới thẻ tên app. Nay khi
    // embedded: tắt thanh tiêu đề riêng, khoảng chừa thẻ tên app
    // (topPadding) + hàng tiêu đề/quay lại nằm ở đầu danh sách cuộn
    // (item companion_header bên dưới), nội dung tràn lên dưới header
    // kính mờ cố định của khung (backdrop ghi cả pane, sàn glow 30dp),
    // không chồng nội dung vì mục đầu vẫn bắt đầu dưới thẻ tên app.
    // Chỉ thẻ tên app của khung cố định; tiêu đề Companion + toàn bộ
    // nội dung cuộn theo trang. CouiPage embedded ghim
    // heightOffsetLimit = 0 cho scrollBehavior của chính nó (v1.5.3):
    // thiếu ghim thì PullToRefresh ăn hết delta cuộn lên, trang không
    // cuộn được và hàng cuối kẹt dưới thanh tab nổi.
    // Không embedded (mở từ ColorTweaks) giữ nguyên thanh trên CouiPage.
    CouiPage(
        title = "Companion đi kèm",
        modifier = modifier,
        onBack = onBack,
        embedded = embedded,
        topBarVisible = !embedded,
        embeddedTopInset = if (embedded) 0.dp else topPadding,
        embeddedBottomInset = bottomPadding,
        snackbarHostState = snackbarHostState,
        isRefreshing = refreshState.isRefreshing,
        onRefresh = {
            scope.launch {
                refreshState.run {
                    VideoEngineClient.refresh(context, requestStatus = true)
                    modules = withContext(Dispatchers.IO) {
                        KernelModuleManager.statusAll()
                    }
                }
            }
        },
        overlays = {
            confirm?.let { target ->
                com.quicktoolbox.kt.guard.ui.components.AppDialog(
                    title = when (target) {
                        CompanionConfirm.VIDEO -> "Xoá Video Engine?"
                        CompanionConfirm.BOOT -> "Xoá Boot Helper?"
                        CompanionConfirm.COOGLE -> "Xoá Coogle Companion?"
                        CompanionConfirm.ZYGISK -> "Xoá lõi chặn quảng cáo?"
                        CompanionConfirm.ALL -> "Xoá tất cả companion?"
                    },
                    summary = when (target) {
                        CompanionConfirm.VIDEO ->
                            "Tải video sẽ không dùng được cho tới khi cài lại Video Engine."
                        CompanionConfirm.BOOT ->
                            "Khôi phục cấu hình LSPosed lúc khởi động sẽ không áp dụng nữa. " +
                                "Xoá xong hãy khởi động lại máy."
                        CompanionConfirm.COOGLE ->
                            "Hey Google và Android Auto của Coogle sẽ ngừng sau khi khởi động lại máy."
                        CompanionConfirm.ZYGISK ->
                            "Chặn quảng cáo trong app sẽ ngừng sau khi khởi động lại máy."
                        CompanionConfirm.ALL ->
                            "Video Engine và cả 3 module KernelSU sẽ bị gỡ. " +
                                "Xoá xong hãy khởi động lại máy."
                    },
                    onDismiss = { confirm = null },
                    negativeText = "Huỷ",
                    onNegative = { confirm = null },
                    neutralText = "Xoá",
                    onNeutral = {
                        confirm = null
                        when (target) {
                            CompanionConfirm.VIDEO -> deleteVideo()
                            CompanionConfirm.BOOT ->
                                removeModule(ScriptInstaller.BOOT_MODULE_ID, "Boot Helper")
                            CompanionConfirm.COOGLE ->
                                removeModule("coogle_companion", "Coogle Companion")
                            CompanionConfirm.ZYGISK -> deleteZygisk()
                            CompanionConfirm.ALL -> deleteAll()
                        }
                    },
                )
            }
        },
    ) {
        if (embedded) {
            item(key = "companion_header") {
                Spacer(Modifier.height(topPadding))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = COUIIcons.Back,
                            contentDescription = "Quay lại",
                            tint = COUITheme.colorScheme.labelPrimary,
                        )
                    }
                    Text(
                        text = "Companion đi kèm",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = COUITheme.colorScheme.labelPrimary,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        item(key = "companion_all") {
            PreferenceCategory(title = "TẤT CẢ COMPANION", marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        BasicComponent(
                            title = "Companion đi kèm",
                            summary = "Video Engine tải video và 3 module KernelSU: Boot Helper, " +
                                "Coogle Companion, lõi chặn quảng cáo. Module đều mang tên " +
                                "OnePlus Ace3V và version theo app. Cài tất cả cài 3 module qua root " +
                                "trước, rồi mở chọn file APK Video Engine (app không tự tải).",
                        )
                    }
                    item {
                        ArrowPreference(
                            title = if (busy) "Đang xử lý…" else "Cài / cập nhật tất cả",
                            summary = "3 module KernelSU qua root, sau đó chọn file Video Engine",
                            endActions = if (busy) {
                                {
                                    com.quicktoolbox.kt.guard.ui.components
                                        .AppRefreshProgress(small = true)
                                }
                            } else {
                                null
                            },
                            onClick = { installAll() },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Xoá tất cả companion",
                            summary = "Gỡ Video Engine và đánh dấu xoá cả 3 module KernelSU, " +
                                "xong khởi động lại máy",
                            onClick = { if (!busy) confirm = CompanionConfirm.ALL },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = if (refreshState.isRefreshing) {
                                "Đang kiểm tra lại trạng thái…"
                            } else {
                                "Kiểm tra lại trạng thái"
                            },
                            summary = "Đọc lại trạng thái Video Engine và 3 module KernelSU",
                            endActions = if (refreshState.isRefreshing) {
                                {
                                    com.quicktoolbox.kt.guard.ui.components
                                        .AppRefreshProgress(small = true)
                                }
                            } else {
                                null
                            },
                            onClick = {
                                scope.launch {
                                    refreshState.run {
                                        VideoEngineClient.refresh(
                                            context, requestStatus = true,
                                        )
                                        modules = withContext(Dispatchers.IO) {
                                            KernelModuleManager.statusAll()
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
        item(key = "companion_video") {
            PreferenceCategory(title = "VIDEO ENGINE", marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        CompanionStatusRow(
                            title = "Video Engine",
                            dot = when {
                                !videoState.installed || !videoState.enabled ||
                                    !videoState.signatureMatches -> CompanionDot.RED
                                videoState.versionCode < BuildConfig.VERSION_CODE.toLong() ->
                                    CompanionDot.YELLOW
                                else -> CompanionDot.GREEN
                            },
                            summary = when {
                                !videoState.installed -> "Chưa cài. Companion riêng chứa yt-dlp/FFmpeg để tải video."
                                !videoState.enabled ->
                                    "Đã cài v${videoState.versionName} nhưng đang bị tắt."
                                videoState.versionCode < BuildConfig.VERSION_CODE.toLong() ->
                                    "Đã cài v${videoState.versionName}, cũ hơn app chính v${BuildConfig.VERSION_NAME} — chọn file APK bản mới đi kèm để cập nhật."
                                !videoState.signatureMatches ->
                                    "Đã cài v${videoState.versionName}, chữ ký không khớp app chính."
                                else -> "Đã cài v${videoState.versionName}, chữ ký khớp."
                            },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Cài / cập nhật từ file APK",
                            summary = "Chọn file Video Engine đúng bản đi kèm",
                            onClick = { installVideo() },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Xoá Video Engine",
                            summary = "Gỡ companion tải video khỏi máy",
                            onClick = { if (!busy) confirm = CompanionConfirm.VIDEO },
                        )
                    }
                }
            }
        }
        item(key = "companion_boot") {
            PreferenceCategory(title = "MODULE KERNELSU · BOOT HELPER", marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        CompanionStatusRow(
                            title = "OnePlus Ace3V - Boot Helper",
                            dot = moduleDot(moduleInfo(ScriptInstaller.BOOT_MODULE_ID)),
                            summary = moduleState(ScriptInstaller.BOOT_MODULE_ID) +
                                ". Áp cấu hình LSPosed đã khôi phục lúc khởi động. " +
                                "Cập nhật ghi đè ngay, không cần khởi động lại.",
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Cài / cập nhật qua root",
                            summary = "Ghi đè tên và version theo app",
                            onClick = { installBoot() },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Xoá Boot Helper",
                            summary = "Đánh dấu xoá module, khởi động lại để gỡ hẳn; app sẽ không tự tạo lại",
                            onClick = { if (!busy) confirm = CompanionConfirm.BOOT },
                        )
                    }
                }
            }
        }
        item(key = "companion_coogle") {
            PreferenceCategory(title = "MODULE KERNELSU · COOGLE", marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        CompanionStatusRow(
                            title = "OnePlus Ace3V - Coogle Companion",
                            dot = moduleDot(moduleInfo("coogle_companion")),
                            summary = moduleState("coogle_companion") +
                                ". Hỗ trợ Hey Google và Android Auto cho Coogle. " +
                                "Cài hoặc xoá xong khởi động lại máy.",
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Cài / cập nhật qua root",
                            summary = "Giữ nguyên cấu hình Hey Google/Android Auto hiện có",
                            onClick = { installCoogle() },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Xoá Coogle Companion",
                            summary = "Đánh dấu xoá module, khởi động lại để gỡ hẳn",
                            onClick = { if (!busy) confirm = CompanionConfirm.COOGLE },
                        )
                    }
                }
            }
        }
        item(key = "companion_zygisk") {
            PreferenceCategory(title = "MODULE KERNELSU · CHẶN QUẢNG CÁO", marginStartType = PreferenceCategoryMarginStartType.Small)
            Card(
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                        CompanionStatusRow(
                            title = "OnePlus Ace3V - Chặn quảng cáo",
                            dot = moduleDot(moduleInfo("reminminguard_zygisk")),
                            summary = moduleState("reminminguard_zygisk") +
                                ". Cần một trình Zygisk đang bật (KernelSU/APatch/Magisk). " +
                                "Cài hoặc xoá xong khởi động lại máy.",
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Cài / cập nhật qua root",
                            summary = "App tự đóng gói và cài thành module root",
                            onClick = { installZygisk() },
                        )
                    }
                    item {
                        ArrowPreference(
                            title = "Xoá lõi chặn quảng cáo",
                            summary = "Đánh dấu xoá module root, khởi động lại để gỡ hẳn",
                            onClick = { if (!busy) confirm = CompanionConfirm.ZYGISK },
                        )
                    }
                }
            }
        }
    }

}
