package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.quicktoolbox.kt.guard.ui.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import com.quicktoolbox.kt.guard.ui.icons.rounded.ContentPaste
import com.quicktoolbox.kt.guard.ui.icons.rounded.FolderZip
import com.quicktoolbox.kt.guard.ui.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.data.ExtractionPickerState
import com.quicktoolbox.kt.guard.data.RootUtils
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme

@Composable
fun UpdateAndExtractTabContent(
    language: AppLanguage,
    isScanningPayload: Boolean,
    localZipName: String,
    hasLocalZip: Boolean,
    onScanPayloadFromUrl: (String, String) -> Unit,
    onPickLocalZip: () -> Unit,
    onScanLocalZip: () -> Unit,
    onPasteFromClipboard: () -> String,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    val isVi = language == AppLanguage.VI

    var payloadUrlInput by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ─────────────────────────────────────────────────────────────────────
        // Trích xuất phân vùng trực tiếp (URL & ZIP có sẵn trên máy)
        // ─────────────────────────────────────────────────────────────────────
        AquamorphicCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.secondarySurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Archive,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isVi) "TRÍCH XUẤT PHÂN VÙNG" else "PARTITION EXTRACTOR",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isVi) "Trích init_boot, recovery, abl trực tiếp từ URL OTA hoặc tệp ZIP"
                            else "Extract partitions directly from remote OTA URL or local ZIP",
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = payloadUrlInput,
                    onValueChange = { payloadUrlInput = it },
                    label = {
                        Text(
                            if (isVi) "Đường dẫn URL gói OTA (.zip)" else "Direct OTA ZIP URL",
                            fontSize = 12.sp
                        )
                    },
                    placeholder = { Text("https://gauss-componentotacostmanual...", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        if (payloadUrlInput.isNotBlank()) {
                            IconButton(onClick = { payloadUrlInput = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        } else {
                            IconButton(onClick = {
                                val clip = onPasteFromClipboard()
                                if (clip.isNotBlank()) payloadUrlInput = clip
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (payloadUrlInput.trim().startsWith("http://", ignoreCase = true)) {
                    Text(
                        text = if (isVi) {
                            "Link http không an toàn (gói OTA có thể bị sửa giữa đường) — chỉ nhận link https."
                        } else {
                            "http links are not accepted — use an https OTA link."
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.danger
                    )
                }

                FilledTonalButton(
                    onClick = {
                        val trimmed = payloadUrlInput.trim()
                        if (trimmed.isNotBlank()) {
                            onScanPayloadFromUrl(trimmed, "Remote_OTA")
                        }
                    },
                    enabled = payloadUrlInput.trim().startsWith("https://", ignoreCase = true) && !isScanningPayload,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.primaryContainer,
                        contentColor = colors.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    if (isScanningPayload) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isVi) "Đang đọc bảng phân vùng..." else "Reading payload manifest...",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isVi) "Quét phân vùng từ URL" else "Scan Partitions from URL",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.secondarySurface.copy(alpha = 0.7f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderZip,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (hasLocalZip) localZipName
                            else if (isVi) "Chọn tệp OTA .zip trên máy" else "Pick local OTA .zip file",
                            fontSize = 13.sp,
                            fontWeight = if (hasLocalZip) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (hasLocalZip) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.cardSurface,
                        border = BorderStroke(1.dp, colors.cardBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !isScanningPayload) { onPickLocalZip() }
                    ) {
                        Text(
                            text = if (isVi) "Chọn tệp" else "Browse",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (hasLocalZip) {
                    OutlinedButton(
                        onClick = onScanLocalZip,
                        enabled = !isScanningPayload,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.5.dp, colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text(
                            text = if (isVi) "Quét phân vùng từ tệp ZIP" else "Scan Partitions from Local ZIP",
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartitionExtractPickerSheet(
    picker: ExtractionPickerState,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onConfirmExtract: (List<String>) -> Unit
) {
    val colors = AquamorphicTheme.colors
    val isVi = language == AppLanguage.VI

    var searchQuery by remember { mutableStateOf("") }
    val selectedNames = remember(picker) {
        mutableStateListOf<String>().apply {
            val defaults = setOf("init_boot", "recovery", "abl")
            picker.partitions.filter { it.name in defaults }.forEach { add(it.name) }
        }
    }

    val filtered = remember(picker.partitions, searchQuery) {
        if (searchQuery.isBlank()) picker.partitions
        else picker.partitions.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = colors.sheetRadius, topEnd = colors.sheetRadius),
        containerColor = colors.cardSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isVi) "Chọn phân vùng cần trích xuất" else "Select Partitions to Extract",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "${picker.versionLabel} • ${picker.partitions.size} ${if (isVi) "phân vùng" else "partitions"}",
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }

            picker.arbSummary?.let { arb ->
                Text(
                    text = arb,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (picker.arbIsWarning) colors.danger else colors.textPrimary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        selectedNames.clear()
                        val otaSet = setOf("init_boot", "recovery", "abl")
                        picker.partitions.filter { it.name in otaSet }.forEach { selectedNames.add(it.name) }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.primaryContainer,
                        contentColor = colors.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isVi) "Chọn nhanh 3 phân vùng OTA" else "Quick: 3 Post-OTA",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                FilledTonalButton(
                    onClick = { selectedNames.clear() },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.secondarySurface,
                        contentColor = colors.textPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isVi) "Bỏ chọn" else "Clear",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(if (isVi) "Tìm tên phân vùng (vd: init_boot, abl)..." else "Filter partitions...", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.name }) { part ->
                    val checked = part.name in selectedNames
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (checked) colors.primaryContainer.copy(alpha = 0.55f) else colors.secondarySurface)
                            .clickable {
                                if (checked) selectedNames.remove(part.name) else selectedNames.add(part.name)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                if (isChecked && !checked) selectedNames.add(part.name)
                                else if (!isChecked) selectedNames.remove(part.name)
                            },
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                        )
                        Text(
                            text = "${part.name}.img",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = RootUtils.formatBytes(part.sizeBytes),
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Button(
                onClick = { onConfirmExtract(selectedNames.toList()) },
                enabled = selectedNames.isNotEmpty(),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = if (isVi) "Trích xuất ${selectedNames.size} phân vùng" else "Extract ${selectedNames.size} Partition(s)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
