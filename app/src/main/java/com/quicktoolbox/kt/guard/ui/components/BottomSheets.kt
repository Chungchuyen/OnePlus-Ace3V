package com.quicktoolbox.kt.guard.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import com.quicktoolbox.kt.guard.ui.icons.rounded.ContentCopy
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeveloperBoard
import com.quicktoolbox.kt.guard.ui.icons.rounded.ErrorOutline
import com.quicktoolbox.kt.guard.ui.icons.rounded.PowerSettingsNew
import com.quicktoolbox.kt.guard.ui.icons.rounded.RestartAlt
import com.quicktoolbox.kt.guard.ui.icons.rounded.WarningAmber
import androidx.compose.ui.state.ToggleableState
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.basic.CheckboxDefaults
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Surface
import io.github.suqi8.coui.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.guard.data.BackupPartitionItem
import com.quicktoolbox.kt.guard.data.CommonPartitions
import com.quicktoolbox.kt.guard.data.FlashJobItem
import com.quicktoolbox.kt.guard.data.GuardSafety
import com.quicktoolbox.kt.guard.data.LogLevel
import com.quicktoolbox.kt.guard.data.PowerAction
import com.quicktoolbox.kt.guard.data.RootUtils
import com.quicktoolbox.kt.guard.ui.i18n.AppI18n
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.viewmodel.FlashLogState

@Composable
fun ExtraPartitionsBottomSheet(
    extraPartitions: List<BackupPartitionItem>,
    isLoading: Boolean,
    onAddPartition: (BackupPartitionItem) -> Unit,
    onDismiss: () -> Unit,
    show: Boolean = true
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings

    GuardSheet(onDismiss = onDismiss, show = show) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = strings.extraPartitionsTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = strings.extraPartitionsSubtitle,
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AppRefreshProgress()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(extraPartitions, key = { it.blockPath }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.secondarySurface)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.blockName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = RootUtils.formatBytes(item.sizeBytes),
                                    fontSize = 12.sp,
                                    color = colors.textSecondary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.primaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onAddPartition(item) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = strings.addPartition,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PowerMenuBottomSheet(
    isRooted: Boolean,
    onDismiss: () -> Unit,
    onExecutePower: (PowerAction) -> Unit,
    show: Boolean = true
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    var confirmEdl by remember { mutableStateOf(false) }
    // Luôn composed + cờ show: mở lại luôn về menu, không kẹt màn
    // xác nhận EDL của lần mở trước.
    LaunchedEffect(show) { if (show) confirmEdl = false }

    GuardSheet(onDismiss = onDismiss, show = show) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!confirmEdl) {
                Text(
                    text = strings.powerMenuTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                PowerAction.entries.forEach { action ->
                    val accent = if (action.isDangerous) colors.danger else colors.primary
                    val icon = when (action) {
                        PowerAction.REBOOT -> Icons.Rounded.RestartAlt
                        PowerAction.FASTBOOTD -> Icons.Rounded.Build
                        PowerAction.BOOTLOADER -> Icons.Rounded.DeveloperBoard
                        PowerAction.EDL -> Icons.Rounded.WarningAmber
                    }
                    val title = when (action) {
                        PowerAction.REBOOT -> strings.rebootTitle
                        PowerAction.FASTBOOTD -> strings.fastbootdTitle
                        PowerAction.BOOTLOADER -> strings.bootloaderTitle
                        PowerAction.EDL -> strings.edlTitle
                    }
                    val subtitle = when (action) {
                        PowerAction.REBOOT -> strings.rebootSubtitle
                        PowerAction.FASTBOOTD -> strings.fastbootdSubtitle
                        PowerAction.BOOTLOADER -> strings.bootloaderSubtitle
                        PowerAction.EDL -> strings.edlSubtitle
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (action.isDangerous) colors.danger.copy(alpha = 0.08f)
                                else colors.secondarySurface
                            )
                            .clickable(enabled = isRooted) {
                                if (action == PowerAction.EDL) {
                                    confirmEdl = true
                                } else {
                                    onDismiss()
                                    onExecutePower(action)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (action.isDangerous) colors.danger else colors.textPrimary
                            )
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = strings.confirmEdlTitle,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.danger
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.danger.copy(alpha = 0.10f))
                        .padding(14.dp)
                ) {
                    Text(
                        text = strings.confirmEdlBody,
                        fontSize = 13.sp,
                        color = colors.textPrimary,
                        lineHeight = 19.sp
                    )
                }

                io.github.suqi8.coui.kmp.layout.DialogButtonBar(
                    negative = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(strings.back) {
                        confirmEdl = false
                    },
                    neutral = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(strings.enterEdlNow) {
                        onDismiss()
                        onExecutePower(PowerAction.EDL)
                    },
                    positive = null
                )
            }
        }
    }
}

@Composable
fun PartitionPickerBottomSheet(
    currentPartition: String,
    onDismiss: () -> Unit,
    onSelectPartition: (String) -> Unit,
    show: Boolean = true
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    var customInput by remember { mutableStateOf("") }
    // Luôn composed + cờ show: ô nhập tay reset mỗi lần mở như khi
    // sheet còn compose theo `if (show)`.
    LaunchedEffect(show) { if (show) customInput = "" }
    val customTrimmed = customInput.trim()
    val isCustomDenied = GuardSafety.isDeniedManualPartition(customTrimmed)
    val isCustomValid = RootUtils.isValidPartitionName(customTrimmed) && !isCustomDenied

    GuardSheet(onDismiss = onDismiss, show = show) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.pickTargetPartitionTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CommonPartitions.presets.forEach { preset ->
                    val isSelected = preset == currentPartition
                    val isAbl = preset == "abl"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) colors.primaryContainer else colors.secondarySurface
                            )
                            .clickable {
                                onSelectPartition(preset)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = preset,
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                            color = if (isSelected) colors.primary else colors.textPrimary
                        )
                        if (isAbl) {
                            Text(
                                text = strings.bootloaderCaution,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.danger
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = strings.customPartitionHint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary
            )

            if (isCustomDenied) {
                Text(
                    text = "Phân vùng '$customTrimmed' chứa dữ liệu riêng của máy — Guard không cho flash phân vùng này.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.danger
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppTextField(
                    value = customInput,
                    onValueChange = { customInput = it },
                    label = strings.customPartitionPlaceholder,
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = strings.pick,
                    onClick = {
                        onSelectPartition(customInput.trim())
                        onDismiss()
                    },
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
                    enabled = isCustomValid,
                )
            }
        }
    }
}

@Composable
fun ConfirmFlashBottomSheet(
    jobs: List<FlashJobItem>?,
    onDismiss: () -> Unit,
    // Hai xác nhận độc lập: ARB chưa đọc được và ghi trực tiếp khe đang chạy.
    onConfirm: (Boolean, Boolean) -> Unit
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    // Luôn composed + cờ show theo jobs (null = đóng): giữ danh sách
    // cuối qua lúc trượt ra, xác nhận/huỷ xoá pendingConfirmJobs ngay
    // mà ruột không trống giữa animation.
    var lastJobs by remember { mutableStateOf<List<FlashJobItem>>(emptyList()) }
    SideEffect { if (jobs != null) lastJobs = jobs }
    val shownJobs = jobs ?: lastJobs
    val hasDangerous = shownJobs.any { it.isDangerous }
    val hasArbUnknown = shownJobs.any { it.arbUnknown }
    val hasActiveSlot = shownJobs.any { it.isActiveSlotTarget }
    // Hai xác nhận luôn reset khi mở hộp thoại mới.
    var arbAck by remember { mutableStateOf(false) }
    var activeSlotAck by remember { mutableStateOf(false) }
    LaunchedEffect(jobs) {
        if (jobs != null) { arbAck = false; activeSlotAck = false }
    }

    GuardSheet(onDismiss = onDismiss, show = jobs != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.confirmFlashTitle(shownJobs.size),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            if (hasDangerous) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.danger.copy(alpha = 0.12f))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = strings.ablWarningBody,
                        fontSize = 13.sp,
                        color = colors.danger,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shownJobs.forEach { job ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.secondarySurface)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${job.partition}${job.slotSuffix}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = if (job.isDangerous) colors.danger else colors.primary
                            )
                            Text(
                                text = RootUtils.formatBytes(job.sizeBytes),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textSecondary
                            )
                        }
                        Text(
                            text = "${strings.fileLabel} ${job.displayName}",
                            fontSize = 12.sp,
                            color = colors.textPrimary
                        )
                        if (!job.sha256.isNullOrBlank()) {
                            Text(
                                text = "SHA-256: ${RootUtils.formatShaMiddleEllipsis(job.sha256)}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colors.textSecondary
                            )
                        }
                        job.arbSummary?.let { arb ->
                            Text(
                                text = arb,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (job.isDangerous) colors.danger else colors.textPrimary
                            )
                        }
                        job.warnings.filter { it != job.arbSummary }.forEach { warning ->
                            Text(
                                text = "⚠ $warning",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.danger
                            )
                        }
                    }
                }
            }

            if (hasActiveSlot) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.danger.copy(alpha = 0.16f))
                        .clickable { activeSlotAck = !activeSlotAck }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        state = if (activeSlotAck) ToggleableState.On else ToggleableState.Off,
                        onClick = { activeSlotAck = !activeSlotAck },
                        colors = CheckboxDefaults.checkboxColors(
                            checkedBackgroundColor = colors.danger,
                            checkedForegroundColor = Color.White
                        )
                    )
                    Text(
                        text = if (strings.close == "Đóng") {
                            "Tôi hiểu đang ghi đè khe đang chạy. File sai hoặc không tương thích có thể khiến điện thoại không khởi động được; tôi vẫn muốn tiếp tục."
                        } else {
                            "I understand this overwrites the active slot. An incorrect or incompatible image may make the phone unbootable; I still want to continue."
                        },
                        fontSize = 13.sp,
                        color = colors.danger,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (hasArbUnknown) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.danger.copy(alpha = 0.12f))
                        .clickable { arbAck = !arbAck }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        state = if (arbAck) ToggleableState.On else ToggleableState.Off,
                        onClick = { arbAck = !arbAck },
                        colors = CheckboxDefaults.checkboxColors(
                            checkedBackgroundColor = colors.danger,
                            checkedForegroundColor = Color.White
                        )
                    )
                    Text(
                        text = "Tôi hiểu ARB chưa xác minh được: nếu file có ARB thấp hơn máy, " +
                            "flash có thể hard-brick (9008) và tôi vẫn muốn flash.",
                        fontSize = 13.sp,
                        color = colors.danger,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            io.github.suqi8.coui.kmp.layout.DialogButtonBar(
                negative = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(strings.cancel) { onDismiss() },
                neutral = if (hasDangerous) {
                    io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                        strings.confirmAndFlash, enabled = (!hasArbUnknown || arbAck) && (!hasActiveSlot || activeSlotAck)
                    ) { onConfirm(arbAck, activeSlotAck) }
                } else null,
                positive = if (hasDangerous) null else {
                    io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                        strings.confirmAndFlash, recommended = true,
                        enabled = (!hasArbUnknown || arbAck) && (!hasActiveSlot || activeSlotAck)
                    ) { onConfirm(arbAck, activeSlotAck) }
                }
            )
        }
    }
}

@Composable
fun FlashLogBottomSheet(
    state: FlashLogState,
    onDismiss: () -> Unit,
    onCopyLog: (String) -> Unit,
    onRebootNow: () -> Unit,
    show: Boolean = true
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var confirmReboot by remember { mutableStateOf(false) }
    // Luôn composed + cờ show: lần flash mới không kẹt bước xác nhận
    // khởi động lại của lần trước.
    LaunchedEffect(show) { if (show) confirmReboot = false }

    val latestIsRunning by rememberUpdatedState(state.isRunning)

    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            listState.scrollToItem(state.logs.lastIndex)
        }
    }

    GuardSheet(
        onDismiss = { if (!state.isRunning) onDismiss() },
        allowDismiss = !state.isRunning,
        show = show,
    ) {

        val showDiagnosis = !state.isRunning && !state.isSuccess && state.errorDiagnosis != null
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!state.isRunning) {
                    Icon(
                        imageVector = if (state.isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (state.isSuccess) colors.success else colors.danger,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = state.stepLabel,
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            AppLinearProgress(
                progress = state.progress,
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = when {
                    state.isRunning -> colors.primary
                    state.isSuccess -> colors.success
                    else -> colors.danger
                },
            )

            if (showDiagnosis) {
                val diagnosis = state.errorDiagnosis!!
                val isVi = strings.close == "Đóng"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.danger.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = (if (isVi) "Nguyên nhân: " else "Cause: ") + diagnosis.cause,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.danger,
                            lineHeight = 17.sp
                        )
                        Text(
                            text = (if (isVi) "Đề xuất xử lý:\n" else "Suggested fix:\n") + diagnosis.suggestion,
                            fontSize = 12.sp,
                            color = colors.textPrimary,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (showDiagnosis) 210.dp else 290.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.terminalBg)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 44.dp, top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = state.logs,
                        key = { index, _ -> index }
                    ) { _, line ->
                        val lineColor = when (line.level) {
                            LogLevel.INFO -> Color(0xFFE5E7EB)
                            LogLevel.SUCCESS -> Color(0xFF34D399)
                            LogLevel.WARNING -> Color(0xFFFBBF24)
                            LogLevel.ERROR -> Color(0xFFF87171)
                        }
                        Text(
                            text = "[${line.timestamp}] ${line.message}",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = lineColor,
                            lineHeight = 16.sp
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val fullText = state.logs.joinToString("\n") { "[${it.timestamp}] ${it.message}" }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("OnePlus Guard Log", fullText))
                        onCopyLog(strings.copiedLogToast)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = strings.copyLog,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (!state.isRunning) {
                if (confirmReboot) {
                    // Khởi động lại là hành động nguy hiểm: nút ở neutral
                    // (COUI vẽ màu error), vẫn giữ bước xác nhận riêng.
                    io.github.suqi8.coui.kmp.layout.DialogButtonBar(
                        negative = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(strings.cancel) {
                            confirmReboot = false
                        },
                        positive = null,
                        neutral = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                            strings.confirmReboot
                        ) { onRebootNow() }
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        com.quicktoolbox.kt.guard.ui.components.AppButton(
                            label = strings.close,
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(if (state.showRebootButton) 0.85f else 1f)
                                .height(50.dp),
                            kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                        )

                        if (state.showRebootButton) {
                            com.quicktoolbox.kt.guard.ui.components.AppButton(
                                label = strings.reboot,
                                onClick = { confirmReboot = true },
                                modifier = Modifier
                                    .weight(1.45f)
                                    .height(50.dp),
                                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
                                icon = Icons.Rounded.PowerSettingsNew,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = strings.doNotTurnOffScreen,
                    fontSize = 12.sp,
                    color = colors.warning,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
