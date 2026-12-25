package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import com.quicktoolbox.kt.guard.ui.icons.rounded.Fingerprint
import com.quicktoolbox.kt.guard.ui.icons.rounded.FolderOpen
import com.quicktoolbox.kt.guard.ui.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import com.quicktoolbox.kt.guard.ui.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import com.quicktoolbox.kt.guard.ui.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import com.quicktoolbox.kt.guard.ui.icons.rounded.Shield
import com.quicktoolbox.kt.guard.ui.icons.rounded.Storage
import com.quicktoolbox.kt.guard.ui.icons.rounded.SystemUpdate
import com.quicktoolbox.kt.guard.ui.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.quicktoolbox.kt.guard.data.VabState
import com.quicktoolbox.kt.guard.ui.i18n.AppI18n
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.Card as CouiCard

@Composable
fun AquamorphicCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        // Kiểu COUI: thẻ COUI gốc như module Coogle/ColorTweaks.
        // COUI 2.3: Card gốc bo 24dp (CardDefaults), nhịp trong 16/16
        // theo Skill; lề trang 16dp do cột chứa thẻ đảm nhiệm.
        CouiCard(modifier = modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                content()
            }
        }
        return
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(colors.cardRadius),
        color = colors.cardSurface,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) colors.highlightBorder else colors.cardBorder
        ),
        shadowElevation = 0.dp
    ) {
        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            content()
        }
    }
}

/**
 * Pure Vector illustration of a OnePlus 12 smartphone back with its signature circular camera island.
 */
@Composable
private fun OnePlusPhoneVector(
    accentColor: Color,
    frameColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 62.dp, height = 104.dp)) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(14.dp.toPx(), 14.dp.toPx())

        // Soft body fill
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.22f),
                    accentColor.copy(alpha = 0.08f)
                )
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = corner
        )

        // Outer metallic frame
        drawRoundRect(
            color = frameColor.copy(alpha = 0.7f),
            topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
            size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
            cornerRadius = corner,
            style = Stroke(width = 1.6.dp.toPx())
        )

        // Signature circular Hasselblad camera island (upper-left offset like OnePlus 12)
        val islandCenter = Offset(w * 0.42f, h * 0.27f)
        val islandRadius = w * 0.27f
        drawCircle(
            color = frameColor.copy(alpha = 0.85f),
            radius = islandRadius,
            center = islandCenter
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.55f),
            radius = islandRadius,
            center = islandCenter,
            style = Stroke(width = 1.4.dp.toPx())
        )

        // 4 subtle lenses inside the circular module
        val lensOffset = islandRadius * 0.40f
        val lensRadius = islandRadius * 0.20f
        val lensColor = Color.White.copy(alpha = 0.85f)
        drawCircle(lensColor, lensRadius, Offset(islandCenter.x - lensOffset, islandCenter.y - lensOffset))
        drawCircle(lensColor, lensRadius, Offset(islandCenter.x + lensOffset, islandCenter.y - lensOffset))
        drawCircle(lensColor, lensRadius, Offset(islandCenter.x - lensOffset, islandCenter.y + lensOffset))
        drawCircle(accentColor, lensRadius * 0.75f, Offset(islandCenter.x + lensOffset, islandCenter.y + lensOffset))

        // LED Flash dot outside upper-left corner
        drawCircle(
            color = accentColor.copy(alpha = 0.85f),
            radius = 2.2.dp.toPx(),
            center = Offset(w * 0.78f, h * 0.14f)
        )

        // Minimal centered emblem line at lower back
        drawRoundRect(
            color = frameColor.copy(alpha = 0.35f),
            topLeft = Offset(w * 0.36f, h * 0.72f),
            size = Size(w * 0.28f, 3.dp.toPx()),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        )
    }
}

@Composable
fun DeviceDashboardContent(
    info: DeviceInfo,
    language: AppLanguage,
    isRefreshing: Boolean,
    onOpenSettings: () -> Unit,
    onCopyBuildId: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings

    val heroGradient = Brush.linearGradient(
        colors = listOf(
            colors.primary.copy(alpha = 0.12f),
            colors.primary.copy(alpha = 0.05f)
        )
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Hero Card with OnePlus Vector Illustration + Settings trigger
        AquamorphicCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Left: Framed Vector Smartphone Silhouette
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(heroGradient)
                        .border(1.dp, colors.primary.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    OnePlusPhoneVector(
                        accentColor = colors.primary,
                        frameColor = colors.textPrimary,
                        modifier = Modifier.size(width = 54.dp, height = 90.dp)
                    )
                }

                // Right: 2-line Name & Model, OS, clickable Build ID & Settings button
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isRefreshing) strings.readingDeviceInfo else info.displayPrimaryName,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!isRefreshing && info.displayModelCode.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = colors.secondarySurface
                                ) {
                                    Text(
                                        text = info.displayModelCode,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = colors.secondarySurface,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { onOpenSettings() }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = strings.settings,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = info.androidVersion.ifBlank { "Android" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )

                    if (info.osDisplayId.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.secondarySurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onCopyBuildId(info.osDisplayId) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = info.osDisplayId,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 6.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = strings.copyLog,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Uniform-Height 2x2 Hardware & System Specs Grid
        val vabColor = when (info.vabStatus.state) {
            VabState.IDLE -> colors.success
            VabState.OTA_PENDING_REBOOT -> colors.primary
            VabState.MERGING -> colors.warning
            VabState.UNKNOWN -> colors.textSecondary
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HardwareSpecTile(
                    icon = Icons.Rounded.Memory,
                    iconTint = colors.primary,
                    label = strings.chipsetLabel,
                    value = info.chipset.ifBlank { "—" },
                    singleLineValue = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                HardwareSpecTile(
                    icon = Icons.Rounded.Storage,
                    iconTint = colors.primary,
                    label = strings.ramStorageLabel,
                    value = info.ramStorage.ifBlank { "—" },
                    singleLineValue = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HardwareSpecTile(
                    icon = Icons.Rounded.VerifiedUser,
                    iconTint = if (info.isRooted) colors.success else colors.danger,
                    label = strings.rootProviderLabel,
                    value = info.rootMethod,
                    subtitle = info.rootVersion.takeIf { it.isNotBlank() },
                    singleLineValue = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                val otaTileLabel = if (language == AppLanguage.VI) "Hỗ trợ Virtual A/B" else "Virtual A/B Support"
                val otaTileValue = when (info.vabStatus.state) {
                    VabState.IDLE -> if (language == AppLanguage.VI) "Không có tiến trình merge" else "No active merge process"
                    VabState.OTA_PENDING_REBOOT -> if (language == AppLanguage.VI) "OTA chờ khởi động lại" else "OTA pending reboot"
                    VabState.MERGING -> if (language == AppLanguage.VI) "Đang hợp nhất phân vùng" else "Merging partitions"
                    VabState.UNKNOWN -> info.vabStatus.label
                }
                HardwareSpecTile(
                    icon = Icons.Rounded.SystemUpdate,
                    iconTint = vabColor,
                    label = otaTileLabel,
                    value = otaTileValue,
                    valueColor = vabColor,
                    singleLineValue = false,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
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

@Composable
private fun HardwareSpecTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueColor: Color? = null,
    singleLineValue: Boolean = false
) {
    val colors = AquamorphicTheme.colors
    Surface(
        modifier = modifier.heightIn(min = 96.dp),
        shape = RoundedCornerShape(20.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.cardBorder),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor ?: colors.textPrimary,
                    maxLines = if (singleLineValue) 1 else 2,
                    softWrap = !singleLineValue,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 14.sp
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
                    Text(
                        text = strings.postOtaSubtitle,
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        lineHeight = 16.sp
                    )
                }
            }

            // 1-Tap Load from Latest Backup
            FilledTonalButton(
                onClick = onLoadLatestBackup,
                enabled = deviceInfo.isRooted && !isBusy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.primaryContainer,
                    contentColor = colors.primary
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.loadLatestBackup,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = if (colors.isCoui) io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider else colors.cardBorder, thickness = 1.dp)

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
                                checked = isChecked,
                                onCheckedChange = { onTogglePartition(part, it) },
                                enabled = isConfigured && !isBusy,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.primary,
                                    checkmarkColor = Color.White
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
                            Text(
                                text = partDesc,
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Primary CTA Button
            Button(
                onClick = onFlashSelected,
                enabled = deviceInfo.isRooted &&
                    deviceInfo.inactiveSlot.isNotBlank() &&
                    selectedReadyCount > 0 &&
                    !isBusy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selectedReadyCount > 0) {
                        strings.flashSelectedCount(selectedReadyCount, targetSlotDisplay)
                    } else {
                        strings.pickOrLoadToFlash
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun BackupScannerCard(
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
            modifier = Modifier.fillMaxSize(),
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
                    FilledTonalButton(
                        onClick = onRescan,
                        enabled = deviceInfo.isRooted && !isScanningPartitions && !isBusy,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.secondarySurface,
                            contentColor = colors.textPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = strings.rescan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    FilledTonalButton(
                        onClick = { onToggleSelectAll(!allSelected) },
                        enabled = partitions.isNotEmpty() && !isBusy,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.secondarySurface,
                            contentColor = colors.textPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                    ) {
                        Text(
                            text = if (allSelected) strings.deselectAll else strings.selectAll,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (isScanningSha) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(50)),
                        color = colors.primary,
                        trackColor = colors.secondarySurface
                    )
                }
            }

            HorizontalDivider(color = if (colors.isCoui) io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider else colors.cardBorder, thickness = 1.dp)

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
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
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
                                        checked = item.isSelected,
                                        onCheckedChange = { onTogglePartition(item.blockPath, it) },
                                        enabled = !isBusy,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = colors.primary,
                                            checkmarkColor = Color.White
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

            HorizontalDivider(color = if (colors.isCoui) io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider else colors.cardBorder, thickness = 1.dp)

            // ── PINNED BOTTOM ACTIONS (Always above Floating NavBar) ─────────
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenExtraPartitions,
                    enabled = deviceInfo.isRooted && !isBusy,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.scanMorePartitions,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Button(
                    onClick = onBackupSelected,
                    enabled = deviceInfo.isRooted && selectedCount > 0 && !isBusy,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Backup,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedCount > 0) strings.backupSelectedCount(selectedCount)
                        else strings.selectPartitionsToBackup,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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

                    // Khe đang chạy bị cấm flash: chip vô hiệu, bấm vào ViewModel cũng chặn.
                    val targetEnabled = !isBusy && target != SlotTarget.ACTIVE
                    Box(
                        modifier = Modifier
                            .weight(1f)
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
                            color = if (target == SlotTarget.ACTIVE) {
                                txtColor.copy(alpha = 0.35f)
                            } else {
                                txtColor
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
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
                    FilledTonalButton(
                        onClick = onPickManualFile,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.cardSurface,
                            contentColor = colors.primary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.pickImgFile,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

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
            OutlinedButton(
                onClick = onFlashManual,
                enabled = deviceInfo.isRooted && stagedFile != null && !isBusy,
                shape = RoundedCornerShape(50),
                border = BorderStroke(
                    1.5.dp,
                    if (deviceInfo.isRooted && stagedFile != null && !isBusy) colors.primary else colors.cardBorder
                ),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = strings.flashSelectedPartition,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
