package com.quicktoolbox.kt.guard.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.quicktoolbox.kt.guard.ui.icons.rounded.DarkMode
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeveloperBoard
import com.quicktoolbox.kt.guard.ui.icons.rounded.ErrorOutline
import com.quicktoolbox.kt.guard.ui.icons.rounded.Folder
import com.quicktoolbox.kt.guard.ui.icons.rounded.Language
import com.quicktoolbox.kt.guard.ui.icons.rounded.LightMode
import com.quicktoolbox.kt.guard.ui.icons.rounded.PowerSettingsNew
import com.quicktoolbox.kt.guard.ui.icons.rounded.RestartAlt
import com.quicktoolbox.kt.guard.ui.icons.rounded.Security
import com.quicktoolbox.kt.guard.ui.icons.rounded.SettingsBrightness
import com.quicktoolbox.kt.guard.ui.icons.rounded.Vibration
import com.quicktoolbox.kt.guard.ui.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.BuildConfig
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.data.BackupPartitionItem
import com.quicktoolbox.kt.guard.data.CommonPartitions
import com.quicktoolbox.kt.guard.data.FlashJobItem
import com.quicktoolbox.kt.guard.data.GuardSafety
import com.quicktoolbox.kt.guard.data.LogLevel
import com.quicktoolbox.kt.guard.data.PowerAction
import com.quicktoolbox.kt.guard.data.RootUtils
import com.quicktoolbox.kt.guard.data.ThemeMode
import com.quicktoolbox.kt.guard.ui.i18n.AppI18n
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.viewmodel.FlashLogState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    themeMode: ThemeMode,
    amoledDark: Boolean,
    language: AppLanguage,
    uiStyle: String = "m3",
    accent: String = "",
    autoArbDetection: Boolean,
    hapticEnabled: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleAmoledDark: (Boolean) -> Unit,
    onSelectUiStyle: (String) -> Unit = {},
    onSelectAccent: (String) -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleAutoArb: (Boolean) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val isVi = language == AppLanguage.VI
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    GuardSheet(onDismiss = onDismiss, containerColor = colors.background) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.settingsTitle,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary
            )

            // Section 1: Appearance (OTA-Pulse style grouped card)
            SettingsSectionLabel(if (isVi) "GIAO DIỆN & HIỂN THỊ" else "APPEARANCE")
            Surface(
                shape = RoundedCornerShape(colors.cardRadius),
                color = colors.cardSurface,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 3-way Theme Mode Selector with icons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(colors.secondarySurface)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val options = listOf(
                            Triple(ThemeMode.SYSTEM, strings.themeAuto, Icons.Rounded.SettingsBrightness),
                            Triple(ThemeMode.LIGHT, strings.themeLight, Icons.Rounded.LightMode),
                            Triple(ThemeMode.DARK, strings.themeDark, Icons.Rounded.DarkMode),
                            Triple(ThemeMode.AMOLED, "AMOLED", Icons.Rounded.DarkMode)
                        )
                        options.forEach { (mode, label, icon) ->
                            val selected = themeMode == mode
                            val bg by animateColorAsState(
                                if (selected) colors.cardSurface else Color.Transparent,
                                label = "theme_bg"
                            )
                            val txt by animateColorAsState(
                                if (selected) colors.primary else colors.textSecondary,
                                label = "theme_txt"
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(bg)
                                    .clickable { onSelectThemeMode(mode) }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, contentDescription = null, tint = txt, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = txt,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = if (colors.isCoui) io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider else colors.cardBorder, thickness = 1.dp)

                    // Kiểu giao diện + màu accent: dùng chung với app chính,
                    // đổi ở đây thì app chính theo và ngược lại.
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isVi) "Kiểu giao diện" else "UI style",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                .background(colors.secondarySurface)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                "m3" to "Material 3",
                                "coui" to "COUI"
                            ).forEach { (style, label) ->
                                // Giá trị kiểu cũ "apple" coi như COUI.
                                val selected = (if (uiStyle == "apple") "coui" else uiStyle) == style
                                val bg by animateColorAsState(
                                    if (selected) colors.cardSurface else Color.Transparent,
                                    label = "style_bg"
                                )
                                val txt by animateColorAsState(
                                    if (selected) colors.primary else colors.textSecondary,
                                    label = "style_txt"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(50))
                                        .background(bg)
                                        .clickable { onSelectUiStyle(style) }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = txt,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (isVi) "Màu nút nổi bật" else "Accent color",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        // Cùng bộ màu preset với Cài đặt của app chính (ACC_PRESETS)
                        val accentPresets = listOf(
                            "" to (if (isVi) "Mặc định" else "Default"),
                            "3482ff" to (if (isVi) "Xanh dương" else "Blue"),
                            "7c4dff" to (if (isVi) "Tím" else "Purple"),
                            "e91e63" to (if (isVi) "Hồng" else "Pink"),
                            "f2433a" to (if (isVi) "Đỏ" else "Red"),
                            "ff7a00" to (if (isVi) "Cam" else "Orange"),
                            "f5b400" to (if (isVi) "Vàng" else "Yellow"),
                            "16a34a" to (if (isVi) "Xanh lá" else "Green"),
                            "00b8a9" to (if (isVi) "Ngọc" else "Teal")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            accentPresets.forEach { (hex, name) ->
                                val selected = accent.equals(hex, ignoreCase = true)
                                val swatch = if (hex.isEmpty()) {
                                    // Swatch mau mac dinh: hex mau mau (ngoai le Skill).
                                    if (colors.isCoui) Color(0xFF3482FF) else Color(0xFF3D5BA9)
                                } else {
                                    Color(0xFF000000L or hex.toLong(16))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) colors.textPrimary else colors.cardBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectAccent(hex) }
                                        .semantics { contentDescription = name },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (hex.isEmpty()) {
                                        Text(
                                            text = "A",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = if (isVi) {
                                "Chủ đề, kiểu giao diện, màu và ngôn ngữ dùng chung với OnePlus Ace3V — đổi một lần ở một bên là bên kia tự theo."
                            } else {
                                "Theme, UI style, accent and language are shared with OnePlus Ace3V — change once on either side."
                            },
                            fontSize = 11.5.sp,
                            color = colors.textSecondary
                        )
                    }

                    HorizontalDivider(color = if (colors.isCoui) io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider else colors.cardBorder, thickness = 1.dp)

                    // Language Selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.languageLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                .background(colors.secondarySurface)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val langs = listOf(
                                AppLanguage.VI to strings.langVietnamese,
                                AppLanguage.EN to strings.langEnglish
                            )
                            langs.forEach { (lang, label) ->
                                val selected = language == lang
                                val bg by animateColorAsState(
                                    if (selected) colors.cardSurface else Color.Transparent,
                                    label = "lang_bg"
                                )
                                val txt by animateColorAsState(
                                    if (selected) colors.primary else colors.textSecondary,
                                    label = "lang_txt"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(50))
                                        .background(bg)
                                        .clickable { onSelectLanguage(lang) }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = txt,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: OTA & Safety (OTA-Pulse style switches)
            SettingsSectionLabel(if (isVi) "OTA & AN TOÀN" else "OTA & SAFETY")
            Surface(
                shape = RoundedCornerShape(colors.cardRadius),
                color = colors.cardSurface,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Security,
                        title = if (isVi) "Tự động kiểm tra ARB" else "Auto ARB Detection",
                        subtitle = if (isVi) "Quét gói OTA: đọc xbl_config so ARB với máy. Flash abl/xbl luôn chặn hạ ARB"
                        else "On OTA scan: compare package ARB with device. abl/xbl downgrade is always blocked",
                        checked = autoArbDetection,
                        onCheckedChange = onToggleAutoArb
                    )

                    HorizontalDivider(color = if (colors.isCoui) io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider else colors.cardBorder, thickness = 1.dp)

                    SettingsToggleRow(
                        icon = Icons.Rounded.Vibration,
                        title = if (isVi) "Phản hồi rung (Haptic)" else "Haptic Feedback",
                        subtitle = if (isVi) "Rung nhẹ khi chuyển tab và bấm thao tác"
                        else "Subtle tactile tick when navigating tabs",
                        checked = hapticEnabled,
                        onCheckedChange = onToggleHaptic
                    )
                }
            }

            // Section 3: Storage Paths & Version
            SettingsSectionLabel(if (isVi) "LƯU TRỮ & THÔNG TIN" else "STORAGE & ABOUT")
            Surface(
                shape = RoundedCornerShape(colors.cardRadius),
                color = colors.cardSurface,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StoragePathRow("Firmware OTA", "/sdcard/OnePlus Guard/Firmware/")
                    StoragePathRow(if (isVi) "Bản sao lưu" else "Backups", "/sdcard/OnePlus Guard/Backup/")
                    StoragePathRow(if (isVi) "Trích xuất" else "Extracted", "/sdcard/OnePlus Guard/Extracted/")
                    HorizontalDivider(color = if (colors.isCoui) io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.divider else colors.cardBorder, thickness = 1.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.appVersionLabel, fontSize = 13.sp, color = colors.textSecondary)
                        Text(
                            text = "OnePlus Ace3V v${BuildConfig.VERSION_NAME}",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                }
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    val colors = AquamorphicTheme.colors
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        color = colors.primary,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AquamorphicTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(text = subtitle, fontSize = 11.sp, color = colors.textSecondary, lineHeight = 15.sp)
        }
        AppSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun StoragePathRow(label: String, path: String) {
    val colors = AquamorphicTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text(
                text = path,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtraPartitionsBottomSheet(
    extraPartitions: List<BackupPartitionItem>,
    isLoading: Boolean,
    onAddPartition: (BackupPartitionItem) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    GuardSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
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
                    CircularProgressIndicator(color = colors.primary)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowerMenuBottomSheet(
    isRooted: Boolean,
    onDismiss: () -> Unit,
    onExecutePower: (PowerAction) -> Unit
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmEdl by remember { mutableStateOf(false) }

    GuardSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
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

                if (colors.isCoui) {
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
                } else Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { confirmEdl = false },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(strings.back, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            onExecutePower(PowerAction.EDL)
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.danger,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                    ) {
                        Text(strings.enterEdlNow, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartitionPickerBottomSheet(
    currentPartition: String,
    onDismiss: () -> Unit,
    onSelectPartition: (String) -> Unit
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    var customInput by remember { mutableStateOf("") }
    val customTrimmed = customInput.trim()
    val isCustomDenied = GuardSafety.isDeniedManualPartition(customTrimmed)
    val isCustomValid = RootUtils.isValidPartitionName(customTrimmed) && !isCustomDenied

    GuardSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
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
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { customInput = it },
                    placeholder = { Text(strings.customPartitionPlaceholder, fontSize = 14.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onSelectPartition(customInput.trim())
                        onDismiss()
                    },
                    enabled = isCustomValid,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(strings.pick, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmFlashBottomSheet(
    jobs: List<FlashJobItem>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val hasDangerous = jobs.any { it.isDangerous }

    GuardSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.confirmFlashTitle(jobs.size),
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
                jobs.forEach { job ->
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

            if (colors.isCoui) {
                io.github.suqi8.coui.kmp.layout.DialogButtonBar(
                    negative = io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(strings.cancel) { onDismiss() },
                    neutral = if (hasDangerous) {
                        io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(strings.confirmAndFlash) { onConfirm() }
                    } else null,
                    positive = if (hasDangerous) null else {
                        io.github.suqi8.coui.kmp.layout.DialogButtonBarAction(
                            strings.confirmAndFlash, recommended = true
                        ) { onConfirm() }
                    }
                )
            } else Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.cardBorder),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(50.dp)
                ) {
                    Text(
                        text = strings.cancel,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasDangerous) colors.danger else colors.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                ) {
                    Text(
                        text = strings.confirmAndFlash,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashLogBottomSheet(
    state: FlashLogState,
    onDismiss: () -> Unit,
    onCopyLog: (String) -> Unit,
    onRebootNow: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val strings = AppI18n.strings
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var confirmReboot by remember { mutableStateOf(false) }

    val latestIsRunning by rememberUpdatedState(state.isRunning)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = remember {
            { targetValue ->
                !(latestIsRunning && targetValue == SheetValue.Hidden)
            }
        }
    )

    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            listState.scrollToItem(state.logs.lastIndex)
        }
    }

    GuardSheet(
        onDismiss = { if (!state.isRunning) onDismiss() },
        allowDismiss = !state.isRunning,
    ) {
        val showDiagnosis = !state.isRunning && !state.isSuccess && state.errorDiagnosis != null
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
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

            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = when {
                    state.isRunning -> colors.primary
                    state.isSuccess -> colors.success
                    else -> colors.danger
                },
                trackColor = colors.secondarySurface,
                strokeCap = StrokeCap.Round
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
                if (confirmReboot && colors.isCoui) {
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
                } else if (confirmReboot) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { confirmReboot = false },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                        ) {
                            Text(strings.cancel, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onRebootNow,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                        ) {
                            Text(strings.confirmReboot, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.secondarySurface,
                                contentColor = colors.textPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(if (state.showRebootButton) 0.85f else 1f)
                                .height(50.dp)
                        ) {
                            Text(
                                text = strings.close,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        if (state.showRebootButton) {
                            Button(
                                onClick = { confirmReboot = true },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier
                                    .weight(1.45f)
                                    .height(50.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.reboot,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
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
