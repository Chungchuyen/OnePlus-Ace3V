package com.quicktoolbox.kt.guard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.quicktoolbox.kt.ui.swipeTabs
import com.quicktoolbox.kt.guard.ui.components.CouiGlowHeader
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.quicktoolbox.kt.guard.ui.icons.rounded.Backup
import com.quicktoolbox.kt.guard.ui.icons.rounded.Memory
import com.quicktoolbox.kt.guard.ui.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import com.quicktoolbox.kt.guard.ui.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quicktoolbox.kt.BuildConfig
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.data.GuardPartition
import com.quicktoolbox.kt.guard.data.MainTab
import com.quicktoolbox.kt.guard.data.PowerAction
import com.quicktoolbox.kt.guard.ui.components.CouiFloatingScrim
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.components.HomeToMainButton
import com.quicktoolbox.kt.guard.ui.components.couiRecord
import com.quicktoolbox.kt.guard.ui.components.rememberCouiBackdrop
import io.github.suqi8.coui.kmp.basic.Card as CouiCard
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.SnackbarHost as CouiSnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState as CouiSnackbarHostState
import com.quicktoolbox.kt.guard.ui.components.SwitchPreference
import com.quicktoolbox.kt.guard.ui.components.AquamorphicFloatingNavBar
import com.quicktoolbox.kt.guard.ui.components.BackupScannerCard
import com.quicktoolbox.kt.guard.ui.components.ConfirmFlashBottomSheet
import com.quicktoolbox.kt.guard.ui.components.SlotStatusCard
import com.quicktoolbox.kt.guard.ui.components.ExtraPartitionsBottomSheet
import com.quicktoolbox.kt.guard.ui.components.FlashLogBottomSheet
import com.quicktoolbox.kt.guard.ui.components.FloatingNavTabItem
import com.quicktoolbox.kt.guard.ui.components.ManualFlashCard
import com.quicktoolbox.kt.guard.ui.components.PartitionExtractPickerSheet
import com.quicktoolbox.kt.guard.ui.components.PartitionPickerBottomSheet
import com.quicktoolbox.kt.guard.ui.components.PostOtaFlashCard
import com.quicktoolbox.kt.guard.ui.components.PowerMenuBottomSheet
import com.quicktoolbox.kt.guard.ui.components.AppSwitch
import com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress
import com.quicktoolbox.kt.guard.ui.components.UpdateAndExtractTabContent
import com.quicktoolbox.kt.guard.ui.i18n.AppI18n
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.viewmodel.MainViewModel

@Composable
fun MainScreen(viewModel: MainViewModel, onBackToMain: () -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val context = LocalContext.current
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }
    val couiSnackbarHostState = remember { CouiSnackbarHostState() }
    val backdrop = rememberCouiBackdrop()
    // Kính mờ đầu trang (v1.4.0): header phủ trên nội dung tab.
    val headerScrollBehavior = COUIScrollBehavior()
    var headerHeight by remember { mutableStateOf(110.dp) }

    var showPowerSheet by remember { mutableStateOf(false) }
    var showPartitionPicker by remember { mutableStateOf(false) }
    var showExtraPartitionsSheet by remember { mutableStateOf(false) }
    // Vuốt trở về đóng sheet/mục con trước, ở màn gốc mới về app chính.
    BackHandler(
        enabled = showPowerSheet || showPartitionPicker ||
            showExtraPartitionsSheet
    ) {
        when {
            showExtraPartitionsSheet -> showExtraPartitionsSheet = false
            showPartitionPicker -> showPartitionPicker = false
            else -> showPowerSheet = false
        }
    }
    var pendingGuardPartitionPick by remember { mutableStateOf<GuardPartition?>(null) }
    var navBarHeightPx by remember { mutableIntStateOf(0) }

    val navBarHeightDp = remember(navBarHeightPx, density) {
        with(density) { navBarHeightPx.toDp() }
    }

    val guardFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = pendingGuardPartitionPick
        pendingGuardPartitionPick = null
        if (uri != null && target != null) {
            viewModel.importGuardPartition(target, uri)
        }
    }

    val manualFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importManualFile(uri)
        }
    }

    val localZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "ota.zip"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx) ?: displayName
                    }
                }
            viewModel.setLocalExtractZip(uri, displayName)
        }
    }

    val copyToClipboard: (String, String) -> Unit = { label, value ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        viewModel.showSnackbar("Đã sao chép $label")
    }

    val copySha256: (String, String) -> Unit = { label, sha256 ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SHA-256 $label", sha256))
        viewModel.showSnackbar(strings.copiedShaToast(label))
    }

    LaunchedEffect(state.snackbarMessage, colors.isCoui) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            if (colors.isCoui) couiSnackbarHostState.showSnackbar(msg)
            else snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val navItems = remember(strings) {
        listOf(
            FloatingNavTabItem(MainTab.UPDATES, strings.tabUpdates, Icons.Rounded.SystemUpdateAlt),
            FloatingNavTabItem(MainTab.POST_OTA, strings.tabPostOta, Icons.Rounded.Shield),
            FloatingNavTabItem(MainTab.BACKUP, strings.tabBackup, Icons.Rounded.Backup),
            FloatingNavTabItem(MainTab.MANUAL, strings.tabManual, Icons.Rounded.Memory)
        )
    }

    // Vuốt ngang chuyển tab dùng chung swipeTabs như FCMfix/app chính:
    // kéo ~48dp hoặc hất nhanh ~24dp là chuyển. Pager cũ hạ ngưỡng snap
    // xuống 0.04 vẫn vuốt dài trên máy thật vì ngưỡng đó chỉ áp khi thả
    // tay với vận tốc thấp; vuốt thường bị fling/cuộn dọc giành.
    val pagerTabs = remember { listOf(MainTab.UPDATES, MainTab.POST_OTA, MainTab.BACKUP, MainTab.MANUAL) }
    val selectedIndex = pagerTabs.indexOf(state.selectedTab).coerceAtLeast(0)
    val pageEase = remember { CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f) }
    val guardSwipe = Modifier.swipeTabs(
        canSwipe = { dir -> selectedIndex + dir in pagerTabs.indices }
    ) { dir ->
        pagerTabs.getOrNull(selectedIndex + dir)?.let { viewModel.selectTab(it) }
    }

    CouiOverlayHost(backdrop = backdrop) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Scaffold(
            containerColor = colors.background,
            snackbarHost = {
                if (colors.isCoui) {
                    Box(Modifier.padding(bottom = navBarHeightDp + 8.dp)) {
                        CouiSnackbarHost(state = couiSnackbarHostState)
                    }
                } else {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = navBarHeightDp + 8.dp)
                    )
                }
            },
        ) { innerPadding ->
            val isBusy = state.isImportingFile || state.flashLogState.isRunning

            AnimatedContent(
                targetState = state.selectedTab,
                transitionSpec = {
                    val dir = if (pagerTabs.indexOf(targetState) >= pagerTabs.indexOf(initialState)) 1 else -1
                    (slideInHorizontally(tween(300, easing = pageEase)) { it / 4 * dir } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(300, easing = pageEase)) { -it / 4 * dir } + fadeOut(tween(200)))
                },
                modifier = Modifier.fillMaxSize().nestedScroll(headerScrollBehavior.nestedScrollConnection).couiRecord(backdrop),
                label = "guardTabs"
            ) { tab ->
                // Không pull to refresh ở Guard (v1.5.2, Nguyễn chốt):
                // làm mới qua nút Làm mới ở header / nút quét lại trong
                // thẻ Sao lưu. PTR cũ bọc cả tab ít nội dung, nested
                // scroll của nó giành cử chỉ cuộn lên.
                if (tab == MainTab.BACKUP) {
                        // Thẻ tràn lên dưới header kính mờ như các tab
                        // Guard khác (contentPadding đầu danh sách):
                        // khoảng chừa header nằm TRONG thẻ qua
                        // topPadding, không đệm ngoài Box nữa — đệm
                        // ngoài làm header chỉ lấy mẫu nền trống và
                        // danh sách không chui dưới kính mờ.
                        Box(
                            modifier = guardSwipe
                                .fillMaxSize()
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = navBarHeightDp + 10.dp
                                )
                        ) {
                            BackupScannerCard(
                                topPadding = headerHeight + 6.dp,

                                deviceInfo = state.deviceInfo,
                                language = state.language,
                                partitions = state.backupPartitions,
                                isScanningPartitions = state.isScanningPartitions,
                                isScanningSha = state.isScanningSha,
                                isBusy = isBusy,
                                onRescan = { viewModel.rescanBackupPartitions() },
                                onToggleSelectAll = { viewModel.toggleSelectAllBackup(it) },
                                onTogglePartition = { path, checked ->
                                    viewModel.toggleBackupPartition(path, checked)
                                },
                                onBackupSingle = { item -> viewModel.backupSinglePartition(item) },
                                onBackupSelected = { viewModel.backupSelectedPartitions() },
                                onOpenExtraPartitions = {
                                    showExtraPartitionsSheet = true
                                    viewModel.loadExtraPartitions()
                                },
                                onCopySha256 = copySha256,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                } else {
                        // LazyColumn + overScrollVertical/scrollEndHaptic
                        // đúng mẫu CouiPage/Coogle (Skill COUI): tab ít
                        // nội dung (Flash thủ công/Sau OTA) vẫn kéo cuộn
                        // lên được như các trang ít nội dung khác, nội
                        // dung chui dưới header kính mờ cố định
                        // (CouiGlowHeader ngoài vùng ghi backdrop, sàn
                        // glow 30dp, heightOffsetLimit ghim 0). Cột
                        // verticalScroll cũ không có over-scroll COUI,
                        // nội dung vừa màn hình là đứng yên, đầu trang
                        // chỉ lấy mẫu nền trống. Khoảng chừa đầu/đáy
                        // nằm trong contentPadding của danh sách.
                        LazyColumn(
                            modifier = guardSwipe
                                .fillMaxSize()
                                .scrollEndHaptic()
                                .overScrollVertical(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = headerHeight + 6.dp,
                                bottom = navBarHeightDp + 28.dp
                            ),
                        ) {
                          item(key = "guard_tab_content") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(colors.cardSpacing)
                            ) {
                            when (tab) {
                                MainTab.UPDATES -> {
                                    SlotStatusCard(
                                        info = state.deviceInfo,
                                        language = state.language
                                    )

                                    UpdateAndExtractTabContent(
                                        language = state.language,
                                        isScanningPayload = state.isScanningPayload,
                                        localZipName = state.localExtractName,
                                        hasLocalZip = state.localExtractUri != null,
                                        onScanPayloadFromUrl = { url, label ->
                                            viewModel.scanPayloadPartitions(url, label)
                                        },
                                        onPickLocalZip = { localZipPicker.launch(arrayOf("*/*")) },
                                        onScanLocalZip = {
                                            val uri = state.localExtractUri
                                            if (uri != null) {
                                                viewModel.scanPayloadPartitions(
                                                    uri.toString(),
                                                    state.localExtractName.removeSuffix(".zip")
                                                )
                                            }
                                        },
                                        onPasteFromClipboard = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                        }
                                    )

                                    if (colors.isCoui) {
                                        CouiCard(modifier = Modifier.fillMaxWidth()) {
                                            CardListGroup {
                                                item {
                                                    SwitchPreference(
                                                        checked = state.autoArbDetection,
                                                        onCheckedChange = { viewModel.setAutoArbDetection(it) },
                                                        title = if (state.language == AppLanguage.VI) "Tự động kiểm tra ARB" else "Auto ARB Detection",
                                                        summary = if (state.language == AppLanguage.VI) "Quét gói OTA: đọc xbl_config so ARB với máy. Flash abl/xbl luôn chặn hạ ARB" else "On OTA scan: compare package ARB with device. abl/xbl downgrade is always blocked",
                                                    )
                                                }
                                            }
                                        }
                                    } else Surface(
                                        shape = RoundedCornerShape(colors.cardRadius),
                                        color = colors.cardSurface,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = if (state.language == AppLanguage.VI) "Tự động kiểm tra ARB" else "Auto ARB Detection",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                                Text(
                                                    text = if (state.language == AppLanguage.VI) "Quét gói OTA: đọc xbl_config so ARB với máy. Flash abl/xbl luôn chặn hạ ARB" else "On OTA scan: compare package ARB with device. abl/xbl downgrade is always blocked",
                                                    fontSize = 12.5.sp,
                                                    color = colors.textSecondary
                                                )
                                            }
                                            AppSwitch(
                                                checked = state.autoArbDetection,
                                                onCheckedChange = { viewModel.setAutoArbDetection(it) }
                                            )
                                        }
                                    }
                                }

                                MainTab.POST_OTA -> {
                                    PostOtaFlashCard(
                                        deviceInfo = state.deviceInfo,
                                        language = state.language,
                                        profile = state.guardProfile,
                                        selection = state.guardSelection,
                                        isBusy = isBusy,
                                        onLoadLatestBackup = { viewModel.loadFromLatestBackup() },
                                        onTogglePartition = { part, checked ->
                                            viewModel.toggleGuardPartition(part, checked)
                                        },
                                        onPickPartitionFile = { part ->
                                            pendingGuardPartitionPick = part
                                            guardFilePicker.launch(arrayOf("*/*"))
                                        },
                                        onClearPartitionFile = { part ->
                                            viewModel.clearGuardPartition(part)
                                        },
                                        onCopySha256 = copySha256,
                                        onFlashSelected = { viewModel.requestPostOtaFlash() }
                                    )
                                }

                                MainTab.MANUAL -> {
                                    ManualFlashCard(
                                        deviceInfo = state.deviceInfo,
                                        language = state.language,
                                        selectedPartition = state.manualPartition,
                                        slotTarget = state.manualSlotTarget,
                                        stagedFile = state.stagedManualFile,
                                        isBusy = isBusy,
                                        onOpenPartitionPicker = { showPartitionPicker = true },
                                        onSelectSlotTarget = { viewModel.selectManualSlotTarget(it) },
                                        onPickManualFile = { manualFilePicker.launch(arrayOf("*/*")) },
                                        onClearManualFile = { viewModel.clearManualFile() },
                                        onFlashManual = { viewModel.requestManualFlash() }
                                    )
                                }

                                MainTab.BACKUP -> Unit
                            }
                            }
                          }
                        }
                }
            }
        }

        // Header phủ trên nội dung, ngoài vùng ghi backdrop (glow lấy
        // mẫu nội dung cuộn qua dưới header như Coogle).
        CouiGlowHeader(
            backdrop = if (colors.isCoui) backdrop else null,
            scrollBehavior = headerScrollBehavior,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
        ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (colors.isCoui) Modifier
                            else Modifier.background(colors.background)
                        )
                        .statusBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Nút quay lại rõ ràng về app chính (ngoài nút Back hệ thống)
                            Surface(
                                shape = CircleShape,
                                color = if (colors.isCoui) colors.cardSurface else Color.Transparent,
                                border = if (colors.isCoui) {
                                    androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
                                } else null,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onBackToMain() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = strings.back,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = "OnePlus Guard",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Nhãn Root + phiên bản, như .tags của app chính
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val isRooted = state.deviceInfo.isRooted
                                val badgeColor = if (isRooted) colors.success else colors.danger
                                Surface(
                                    shape = if (colors.isCoui) CircleShape else RoundedCornerShape(8.dp),
                                    color = if (colors.isCoui) colors.cardSurface else colors.secondarySurface,
                                    border = if (colors.isCoui) {
                                        androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
                                    } else null
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(badgeColor)
                                        )
                                        Text(
                                            text = if (isRooted) "Root" else strings.noRoot,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isRooted) colors.success else colors.danger,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Surface(
                                    shape = if (colors.isCoui) CircleShape else RoundedCornerShape(8.dp),
                                    color = if (colors.isCoui) colors.cardSurface else colors.secondarySurface,
                                    border = if (colors.isCoui) {
                                        androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
                                    } else null
                                ) {
                                    Text(
                                        text = "v" + BuildConfig.VERSION_NAME,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            // Các nút tròn 40dp như .acts/.ib của app chính
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                HomeToMainButton(tint = colors.textPrimary)
                                listOf(
                                    Triple(Icons.Rounded.Refresh, strings.refresh) { viewModel.refreshDeviceInfo() },
                                    Triple(Icons.Rounded.PowerSettingsNew, strings.powerOptions) { showPowerSheet = true }
                                ).forEach { (icon, description, action) ->
                                    val isRefreshButton = description == strings.refresh
                                    Surface(
                                        shape = CircleShape,
                                        color = if (colors.isCoui) colors.cardSurface else Color.Transparent,
                                        border = if (colors.isCoui) {
                                            androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
                                        } else null,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                enabled = !isRefreshButton ||
                                                    !state.isRefreshingDevice
                                            ) { action() }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isRefreshButton &&
                                                state.isRefreshingDevice
                                            ) {
                                                AppRefreshProgress(small = true)
                                            } else {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = description,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.isImportingFile || state.isScanningPayload) {
                        com.quicktoolbox.kt.guard.ui.components.AppLinearProgress(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                        )
                    }
                }
        }

        // Fade đáy COUI dưới thanh tab nổi kính (Skill core rule 9).
        CouiFloatingScrim(Modifier.align(Alignment.BottomCenter))
        // Floating animated pill navigation bar (OTA-Pulse spring physics + ColorOS 17 Aquamorphic)
        AquamorphicFloatingNavBar(
            items = navItems,
            selectedTab = state.selectedTab,
            onSelectTab = { tab -> viewModel.selectTab(tab) },
            backdrop = backdrop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onGloballyPositioned { coords ->
                    if (coords.size.height != navBarHeightPx) {
                        navBarHeightPx = coords.size.height
                    }
                }
        )
    }

    // Dialog (sheet cũ): luôn composed + cờ show (Skill COUI mục
    // Dialogs and sheets), `if (show)` compose mới mỗi lần mở làm
    // panel giật; panel theo dữ liệu nullable tự giữ bản cuối qua
    // lúc đóng.
    PartitionExtractPickerSheet(
        picker = state.extractionPicker,
        language = state.language,
        onDismiss = { viewModel.dismissExtractionPicker() },
        onConfirmExtract = { selected -> viewModel.extractSelectedPartitions(selected) }
    )

    ExtraPartitionsBottomSheet(
        extraPartitions = state.extraPartitions,
        isLoading = state.isLoadingExtraPartitions,
        onAddPartition = { viewModel.addExtraPartition(it) },
        onDismiss = { showExtraPartitionsSheet = false },
        show = showExtraPartitionsSheet
    )

    PowerMenuBottomSheet(
        isRooted = state.deviceInfo.isRooted,
        onDismiss = { showPowerSheet = false },
        onExecutePower = { action -> viewModel.executePowerAction(action) },
        show = showPowerSheet
    )

    PartitionPickerBottomSheet(
        currentPartition = state.manualPartition,
        onDismiss = { showPartitionPicker = false },
        onSelectPartition = { viewModel.selectManualPartition(it) },
        show = showPartitionPicker
    )

    ConfirmFlashBottomSheet(
        jobs = state.pendingConfirmJobs,
        onDismiss = { viewModel.dismissConfirmSheet() },
        onConfirm = { viewModel.executeConfirmedJobs() }
    )

    FlashLogBottomSheet(
        state = state.flashLogState,
        onDismiss = { viewModel.dismissLogSheet() },
        onCopyLog = { msg -> viewModel.showSnackbar(msg) },
        onRebootNow = { viewModel.executePowerAction(PowerAction.REBOOT) },
        show = state.flashLogState.isVisible
    )
    }
}
