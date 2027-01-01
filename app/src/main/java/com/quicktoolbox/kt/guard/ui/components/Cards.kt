package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.ui.state.ToggleableState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import com.quicktoolbox.kt.guard.ui.icons.rounded.Backup
import com.quicktoolbox.kt.guard.ui.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import com.quicktoolbox.kt.guard.ui.icons.rounded.ContentCopy
import com.quicktoolbox.kt.guard.ui.icons.rounded.FolderOpen
import com.quicktoolbox.kt.guard.ui.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import com.quicktoolbox.kt.guard.ui.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import com.quicktoolbox.kt.guard.ui.icons.rounded.SaveAlt
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import io.github.suqi8.coui.kmp.basic.Checkbox
import io.github.suqi8.coui.kmp.basic.CheckboxDefaults
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Surface
import io.github.suqi8.coui.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.data.BackupPartitionItem
import com.quicktoolbox.kt.guard.data.CorePartitionCatalog
import com.quicktoolbox.kt.guard.data.DeviceInfo
import com.quicktoolbox.kt.guard.data.GuardPartition
import com.quicktoolbox.kt.guard.data.PartitionFileMeta
import com.quicktoolbox.kt.guard.data.RootUtils
import com.quicktoolbox.kt.guard.data.SlotTarget
import com.quicktoolbox.kt.guard.data.StagedManualFile
import com.quicktoolbox.kt.guard.ui.i18n.AppI18n
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.Card as CouiCard

@Composable
fun AquamorphicCard(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    // Thẻ COUI gốc như module Coogle/ColorTweaks. COUI 2.3: Card gốc bo
    // 24dp (CardDefaults), nhịp trong 16/16 theo Skill; lề trang 16dp do
    // cột chứa thẻ đảm nhiệm. [highlighted] giữ cho nơi gọi cũ, thẻ COUI
    // không có viền nhấn như nhánh M3 đã bỏ.
    CouiCard(modifier = modifier.fillMaxWidth(), cornerRadius = 24.dp) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            content()
        }
    }
}

@Composable
fun SlotStatusCard(
    info: DeviceInfo,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    AquamorphicCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = strings.slotStatusHeader,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = colors.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondarySurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = strings.activeSlotLabel,
                        fontSize = 11.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = info.formatSlotName(info.activeSlot, language),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.primaryContainer)
                        .border(1.dp, colors.highlightBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = strings.targetInactiveSlotLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = info.formatSlotName(info.inactiveSlot, language),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostOtaFlashCard(
    deviceInfo: DeviceInfo,
    language: AppLanguage,
    profile: Map<GuardPartition, PartitionFileMeta>,
    selection: Map<GuardPartition, Boolean>,
    isBusy: Boolean,
    onLoadLatestBackup: () -> Unit,
    onTogglePartition: (GuardPartition, Boolean) -> Unit,
    onPickPartitionFile: (GuardPartition) -> Unit,
    onClearPartitionFile: (GuardPartition) -> Unit,
    onCopySha256: (String, String) -> Unit,
    onFlashSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val targetSlotDisplay = deviceInfo.formatSlotName(deviceInfo.inactiveSlot, language)
    val selectedReadyCount = GuardPartition.entries.count { part ->
        selection[part] == true && profile.containsKey(part)
    }

    AquamorphicCard(modifier = modifier, highlighted = true) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.postOtaTitle(targetSlotDisplay),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
                InfoIconButton(
                    title = strings.postOtaTitle(targetSlotDisplay),
                    guide = strings.postOtaSubtitle,
                )
            }

            // 1-Tap Load from Latest Backup
            com.quicktoolbox.kt.guard.ui.components.AppButton(
                label = strings.loadLatestBackup,
                onClick = onLoadLatestBackup,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                enabled = deviceInfo.isRooted && !isBusy,
                icon = Icons.Rounded.History,
            )

            HorizontalDivider(color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider, thickness = 1.dp)

            // 3 Compact Partition Cards (fits cleanly above Floating NavBar)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GuardPartition.entries.forEach { part ->
                    val meta = profile[part]
                    val isConfigured = meta != null
                    val isChecked = selection[part] == true && isConfigured
                    val partDesc = if (language == AppLanguage.VI) part.descriptionVi else part.descriptionEn

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.secondarySurface.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                state = if (isChecked) ToggleableState.On else ToggleableState.Off,
                                onClick = { onTogglePartition(part, !isChecked) },
                                enabled = isConfigured && !isBusy,
                                colors = CheckboxDefaults.checkboxColors(
                                    checkedBackgroundColor = colors.primary,
                                    checkedForegroundColor = Color.White
                                ),
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = part.defaultFileName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (part.isDangerous) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colors.danger.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = strings.bootloaderTag,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.danger,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.cardSurface,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(enabled = !isBusy) { onPickPartitionFile(part) }
                            ) {
                                Text(
                                    text = if (isConfigured) strings.change else strings.pick,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            if (isConfigured) {
                                IconButton(
                                    onClick = { onClearPartitionFile(part) },
                                    enabled = !isBusy,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.clearFile,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        if (meta != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.cardSurface.copy(alpha = 0.85f))
                                    .clickable { onCopySha256(part.defaultFileName, meta.sha256) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${RootUtils.formatBytes(meta.sizeBytes)} • SHA: ${RootUtils.formatShaMiddleEllipsis(meta.sha256)}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy SHA-256",
                                    tint = colors.primary.copy(alpha = 0.75f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        } else {
                            InfoIconButton(title = part.partitionName, guide = partDesc)
                        }
                    }
                }
            }

            // Primary CTA Button
            com.quicktoolbox.kt.guard.ui.components.AppButton(
                label = if (selectedReadyCount > 0) {
                        strings.flashSelectedCount(selectedReadyCount, targetSlotDisplay)
                    } else {
                        strings.pickOrLoadToFlash
                    },
                onClick = onFlashSelected,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
                enabled = deviceInfo.isRooted &&
                    deviceInfo.inactiveSlot.isNotBlank() &&
                    selectedReadyCount > 0 &&
                    !isBusy,
                icon = Icons.Rounded.Bolt,
            )
        }
    }
}

/**
 * Thẻ Sao lưu phân vùng: [topPadding] là chiều cao header kính mờ
 * (+6) cấp vào TRONG thẻ như contentPadding đầu danh sách các tab
 * Guard khác — thẻ tràn lên dưới header để kính mờ lấy mẫu nền thẻ,
 * tiêu đề/thanh công cụ vẫn nằm dưới header đúng vị trí cũ (đệm trong
 * AquamorphicCard 16dp + topPadding), danh sách cuộn trong vùng còn
 * lại, nút đáy ghim trên thanh tab nổi như cũ.
 */
@Composable
fun BackupScannerCard(
    topPadding: Dp = 0.dp,
    deviceInfo: DeviceInfo,
    language: AppLanguage,
    partitions: List<BackupPartitionItem>,
    isScanningPartitions: Boolean,
    isScanningSha: Boolean,
    isBusy: Boolean,
    onRescan: () -> Unit,
    onToggleSelectAll: (Boolean) -> Unit,
    onTogglePartition: (String, Boolean) -> Unit,
    onBackupSingle: (BackupPartitionItem) -> Unit,
    onBackupSelected: () -> Unit,
    onOpenExtraPartitions: () -> Unit,
    onCopySha256: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val selectedCount = partitions.count { it.isSelected }
    val allSelected = partitions.isNotEmpty() && selectedCount == partitions.size
    val activeSlotBadge = deviceInfo.formatSlotName(deviceInfo.activeSlot, language).uppercase()

    AquamorphicCard(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize().padding(top = topPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ── PINNED HEADER ────────────────────────────────────────────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.backupSectionTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = strings.backupDetectedCount(partitions.size),
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.primaryContainer
                    ) {
                        Text(
                            text = activeSlotBadge,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Compact 2-button toolbar: Quét lại | Chọn tất cả (SHA auto-computes!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier.weight(1f).height(36.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        com.quicktoolbox.kt.guard.ui.components.AppButton(
                            label = if (isScanningPartitions) {
                                strings.scanningPartitions
                            } else {
                                strings.rescan
                            },
                            onClick = onRescan,
                            modifier = Modifier.fillMaxWidth().height(36.dp),
                            kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                            enabled = deviceInfo.isRooted && !isScanningPartitions && !isBusy,
                            icon = if (isScanningPartitions) null else Icons.Rounded.Refresh,
                        )
                        if (isScanningPartitions) {
                            AppRefreshProgress(
                                small = true,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }

                    com.quicktoolbox.kt.guard.ui.components.AppButton(
                        label = if (allSelected) strings.deselectAll else strings.selectAll,
                        onClick = { onToggleSelectAll(!allSelected) },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                        enabled = partitions.isNotEmpty() && !isBusy,
                    )
                }

                if (isScanningSha) {
                    AppLinearProgress(
                        modifier = Modifier.fillMaxWidth().height(2.5.dp),
                    )
                }
            }

            HorizontalDivider(color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider, thickness = 1.dp)

            // ── SCROLLABLE PARTITION LIST BOX ────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (isScanningPartitions) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppRefreshProgress(small = true)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.scanningPartitions,
                            fontSize = 13.sp,
                            color = colors.textSecondary
                        )
                    }
                } else if (partitions.isEmpty()) {
                    Text(
                        text = strings.noPartitionsFound,
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(partitions, key = { it.blockPath }) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.secondarySurface.copy(alpha = 0.65f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                // Row 1: [Checkbox] + Partition Name (weight 1f) + Compact Backup button
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        state = if (item.isSelected) ToggleableState.On else ToggleableState.Off,
                                        onClick = { onTogglePartition(item.blockPath, !item.isSelected) },
                                        enabled = !isBusy,
                                        colors = CheckboxDefaults.checkboxColors(
                                            checkedBackgroundColor = colors.primary,
                                            checkedForegroundColor = Color.White
                                        ),
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = item.blockName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 6.dp)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colors.cardSurface,
                                        border = BorderStroke(1.dp, colors.cardBorder),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable(enabled = deviceInfo.isRooted && !isBusy) {
                                                onBackupSingle(item)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SaveAlt,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = strings.backupSingle,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.primary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                // Row 2: Size + Bootloader badges
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colors.cardSurface
                                    ) {
                                        Text(
                                            text = "${strings.sizePrefix} ${RootUtils.formatBytes(item.sizeBytes)}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (item.isDangerous) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = colors.danger.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = strings.bootloaderTag,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.danger,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                // Row 3: Full untruncated partition definition
                                Text(
                                    text = CorePartitionCatalog.describe(item.baseName, language),
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary,
                                    lineHeight = 15.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Row 3: Compact SHA-256 Pill (auto-computed)
                                ShaCopyPill(
                                    hash = item.sha256,
                                    placeholder = if (isScanningSha) strings.scanningSha else strings.shaNotScanned,
                                    onClick = {
                                        if (item.sha256 != null) {
                                            onCopySha256(item.blockName, item.sha256)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider, thickness = 1.dp)

            // ── PINNED BOTTOM ACTIONS (Always above Floating NavBar) ─────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = strings.scanMorePartitions,
                    onClick = onOpenExtraPartitions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                    enabled = deviceInfo.isRooted && !isBusy,
                    icon = Icons.Rounded.Add,
                )

                com.quicktoolbox.kt.guard.ui.components.AppButton(
                    label = if (selectedCount > 0) strings.backupSelectedCount(selectedCount)
                        else strings.selectPartitionsToBackup,
                    onClick = onBackupSelected,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.PRIMARY,
                    enabled = deviceInfo.isRooted && selectedCount > 0 && !isBusy,
                    icon = Icons.Rounded.Backup,
                )
            }
        }
    }
}

@Composable
private fun ShaCopyPill(
    hash: String?,
    placeholder: String,
    onClick: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val hasHash = !hash.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.cardSurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, colors.cardBorder.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = hasHash, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (hasHash) "SHA-256: ${RootUtils.formatShaMiddleEllipsis(hash!!)}" else placeholder,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (hasHash) FontWeight.Medium else FontWeight.Normal,
                color = if (hasHash) colors.primary else colors.textSecondary.copy(alpha = 0.75f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (hasHash) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy SHA-256",
                    tint = colors.primary.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun ManualFlashCard(
    deviceInfo: DeviceInfo,
    language: AppLanguage,
    selectedPartition: String,
    slotTarget: SlotTarget,
    stagedFile: StagedManualFile?,
    isBusy: Boolean,
    onOpenPartitionPicker: () -> Unit,
    onSelectSlotTarget: (SlotTarget) -> Unit,
    onPickManualFile: () -> Unit,
    onClearManualFile: () -> Unit,
    onFlashManual: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings

    val resolvedSuffix = when (slotTarget) {
        SlotTarget.INACTIVE -> deviceInfo.inactiveSlot
        SlotTarget.ACTIVE -> deviceInfo.activeSlot
        SlotTarget.NO_SUFFIX -> ""
    }

    AquamorphicCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.secondarySurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = strings.manualFlashTitle,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${strings.manualTargetPrefix} /dev/block/by-name/$selectedPartition$resolvedSuffix",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Partition Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.secondarySurface)
                    .clickable(enabled = !isBusy) { onOpenPartitionPicker() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = strings.partitionLabel,
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    )
                    Text(
                        text = selectedPartition,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = colors.textPrimary
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = strings.partitionLabel,
                    tint = colors.textSecondary
                )
            }

            // 3-Option Aquamorphic Pill Segmented Control
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(colors.secondarySurface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SlotTarget.entries.forEach { target ->
                    val selected = slotTarget == target
                    val bgColor by animateColorAsState(
                        // Nền đoạn đang chọn phải tách rõ khỏi rãnh
                        // secondarySurface: cardSurface gần trùng màu rãnh
                        // ở tối/AMOLED nên đoạn chọn như không có nền
                        // (ảnh Guard Thủ công v1.4.1).
                        targetValue = if (selected) colors.primaryContainer else Color.Transparent,
                        label = "segment_bg"
                    )
                    val txtColor by animateColorAsState(
                        targetValue = if (selected) colors.primary else colors.textSecondary,
                        label = "segment_text"
                    )

                    val baseLabel = when (target) {
                        SlotTarget.INACTIVE -> strings.slotInactive
                        SlotTarget.ACTIVE -> strings.slotActive
                        SlotTarget.NO_SUFFIX -> strings.slotNoSuffix
                    }
                    val suffixHint = when (target) {
                        SlotTarget.INACTIVE -> deviceInfo.inactiveSlot.takeIf { it.isNotBlank() }?.let { " (${it.removePrefix("_").uppercase()})" } ?: ""
                        SlotTarget.ACTIVE -> deviceInfo.activeSlot.takeIf { it.isNotBlank() }?.let { " (${it.removePrefix("_").uppercase()})" } ?: ""
                        SlotTarget.NO_SUFFIX -> ""
                    }

                    // Khe đang chạy cho phép chọn, nhưng sheet xác nhận sẽ yêu cầu tick cảnh báo riêng.
                    val targetEnabled = !isBusy && (target != SlotTarget.ACTIVE || deviceInfo.activeSlot in listOf("_a", "_b"))
                    // Đoạn khe (v1.7.5): tách ra để đoạn ACTIVE bọc thêm
                    // tooltip nhấn giữ, các đoạn khác giữ nguyên.
                    val segment: @Composable (Modifier) -> Unit = { m ->
                        Box(
                            modifier = m
                                .clip(RoundedCornerShape(50))
                                .background(bgColor)
                                .clickable(enabled = targetEnabled) { onSelectSlotTarget(target) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$baseLabel$suffixHint",
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = txtColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (target == SlotTarget.ACTIVE) {
                        AppLongPressTooltip(
                            text = if (language == AppLanguage.VI) "Ghi vào khe đang chạy có rủi ro không khởi động được; cần xác nhận riêng." else "Writing the active slot may prevent boot; separate confirmation required.",
                            modifier = Modifier.weight(1f),
                        ) {
                            segment(Modifier.fillMaxWidth())
                        }
                    } else {
                        segment(Modifier.weight(1f))
                    }
                }
            }

            // File Picker Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.secondarySurface.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (stagedFile != null) {
                        Text(
                            text = stagedFile.fileName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${RootUtils.formatBytes(stagedFile.sizeBytes)} • ${RootUtils.formatShaMiddleEllipsis(stagedFile.sha256)}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = strings.noImgSelected,
                            fontSize = 14.sp,
                            color = colors.textSecondary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.quicktoolbox.kt.guard.ui.components.AppButton(
                        label = strings.pickImgFile,
                        onClick = onPickManualFile,
                        kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                        enabled = !isBusy,
                        icon = Icons.Rounded.FolderOpen,
                    )

                    if (stagedFile != null) {
                        IconButton(
                            onClick = onClearManualFile,
                            enabled = !isBusy,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.clearFile,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Outlined Pill Action Button
            com.quicktoolbox.kt.guard.ui.components.AppButton(
                label = strings.flashSelectedPartition,
                onClick = onFlashManual,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.SECONDARY,
                enabled = deviceInfo.isRooted && stagedFile != null && !isBusy,
            )
        }
    }
}
