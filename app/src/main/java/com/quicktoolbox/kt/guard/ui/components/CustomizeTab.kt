package com.quicktoolbox.kt.guard.ui.components

import com.quicktoolbox.kt.ui.swipeTabs

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.quicktoolbox.kt.guard.ui.icons.automirrored.rounded.Sort
import com.quicktoolbox.kt.guard.ui.icons.rounded.ArrowDownward
import com.quicktoolbox.kt.guard.ui.icons.rounded.ArrowUpward
import com.quicktoolbox.kt.guard.ui.icons.rounded.ChevronRight
import com.quicktoolbox.kt.guard.ui.icons.rounded.DeleteOutline
import com.quicktoolbox.kt.guard.ui.icons.rounded.GraphicEq
import com.quicktoolbox.kt.guard.ui.icons.rounded.MusicNote
import com.quicktoolbox.kt.guard.ui.icons.rounded.Storage
import com.quicktoolbox.kt.guard.ui.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Refresh
import com.quicktoolbox.kt.guard.ui.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.BuildConfig
import com.quicktoolbox.kt.guard.data.AppLanguage
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.Card as CouiCard
import io.github.suqi8.coui.kmp.basic.Chip as CouiChip
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.ViewBlurStyle
import io.github.suqi8.coui.kmp.blur.couiViewBlur
import io.github.suqi8.coui.kmp.effect.MaterialBackdropSpec
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import shop.terramoor.github.io.settings.ColorLyricBridge
import shop.terramoor.github.io.settings.FluidLyricsUiState
import shop.terramoor.github.io.settings.ManualLyricCandidate
import shop.terramoor.github.io.settings.XposedConnectionState
import kotlin.math.roundToInt

/**
 * Viewport-fitted "Customize / Tùy biến" hub pinned cleanly above the Floating NavBar.
 * Hosts Fluid Cloud Lyrics (LSPosed API 100–102) with inline Recent Lyrics,
 * Manual Search with artwork thumbnails, and 4 compact inner categories.
 */
@Composable
fun CustomizeTabContent(
    language: AppLanguage,
    isRooted: Boolean,
    lyricsState: FluidLyricsUiState,
    onRefreshLspStatus: () -> Unit,
    onRestartSystemUi: () -> Unit,
    onResetLyricsDefaults: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LayerBackdrop? = null
) {
    val colors = AquamorphicTheme.colors
    val isVi = true // Tab Tùy biến/Fluid Cloud chỉ dùng tiếng Việt (chốt của Nguyễn)
    var activeSection by rememberSaveable { mutableIntStateOf(0) } // 0=Lyrics, 1=Display, 2=Effects, 3=Sources

    var showPlayersSheet by remember { mutableStateOf(false) }
    var showSourceOrderSheet by remember { mutableStateOf(false) }
    var showManualSearchSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ColorLyricBridge.loadRecentLyrics()
    }

    val isReady = lyricsState.connection == XposedConnectionState.READY
    val statusColor = when (lyricsState.connection) {
        XposedConnectionState.READY -> colors.success
        XposedConnectionState.NO_SCOPE -> colors.warning
        XposedConnectionState.CHECKING -> colors.primary
        else -> colors.danger
    }
    val statusText = when (lyricsState.connection) {
        XposedConnectionState.READY -> "LSPosed API ${lyricsState.apiVersion} · Sẵn sàng"
        XposedConnectionState.NO_SCOPE -> "Thiếu phạm vi SystemUI"
        XposedConnectionState.CHECKING -> "Đang kiểm tra LSPosed..."
        XposedConnectionState.FAILED -> "Lỗi kết nối LSPosed"
        XposedConnectionState.DISCONNECTED -> "Chưa bật LSPosed"
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ─────────────────────────────────────────────────────────────────────
        // 1. PINNED COMPACT 2-ROW HEADER CARD (Full Title + Status Pill + SystemUI Pill)
        // ─────────────────────────────────────────────────────────────────────
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, if (isReady) colors.highlightBorder else colors.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Row 1: Icon + Full Title + Master Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = "Lời bài hát Fluid Cloud",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    AppSwitch(
                        checked = lyricsState.enabled,
                        enabled = isReady,
                        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.ENABLED, it) }
                    )
                }

                // Row 2: Full LSPosed Status Pill + Compact Restart SystemUI Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusColor.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isRooted) colors.primaryContainer else colors.secondarySurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = isRooted, onClick = onRestartSystemUi)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Khởi động lại SystemUI",
                                tint = if (isRooted) colors.primary else colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "SystemUI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isRooted) colors.primary else colors.textSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Text(
                    text = buildString {
                        append("Chẩn đoán tìm lời: đã chọn ")
                        append(lyricsState.boundPlayers.size)
                        append(" ứng dụng · nguồn ")
                        append(lyricsState.enabledSources.joinToString(", "))
                        append(" · ")
                        if (lyricsState.nowPlayingTitle.isNotBlank()) {
                            append("đang phát: ")
                            append(lyricsState.nowPlayingTitle)
                            if (lyricsState.nowPlayingArtist.isNotBlank()) {
                                append(" — ")
                                append(lyricsState.nowPlayingArtist)
                            }
                        } else {
                            append("chưa nhận bài đang phát (phát nhạc trong ứng dụng đã chọn, hoặc kiểm tra phạm vi system + khởi động lại máy)")
                        }
                    },
                    fontSize = 10.sp,
                    color = colors.textSecondary,
                    lineHeight = 14.sp
                )
                Text(
                    text = "Đổi công tắc, nguồn và ứng dụng nghe nhạc áp dụng ngay. Chỉ khởi động lại SystemUI khi vừa cài bản mới; đổi phạm vi LSPosed cần khởi động lại máy.",
                    fontSize = 10.sp,
                    color = colors.textSecondary,
                    lineHeight = 14.sp
                )
                if (!lyricsState.enabled) {
                    Text(
                        text = "Đang tắt: hệ thống dừng tìm lời trên mạng, dừng ghi cache và không gắn lời lên Fluid Cloud.",
                        fontSize = 10.sp,
                        color = colors.textSecondary,
                        lineHeight = 14.sp
                    )
                }

                if (!isReady) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(statusColor.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Bật OnePlus Ace3V (${BuildConfig.APPLICATION_ID}) trong LSPosed → đánh dấu SystemUI & Khung hệ thống (system).",
                            fontSize = 11.sp,
                            color = colors.textPrimary,
                            lineHeight = 15.sp
                        )
                        if (!lyricsState.lastError.isNullOrBlank()) {
                            Text(
                                text = "Chẩn đoán: ${lyricsState.lastError}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colors.danger
                            )
                        }
                    }
                }
            }
        }

        // ─────────────────────────────────────────────────────────────────────
        // 2. PINNED SLIM LIVE CAPSULE PREVIEW
        // ─────────────────────────────────────────────────────────────────────
        FluidCloudCapsulePreview(isVi = isVi, state = lyricsState)

        // ─────────────────────────────────────────────────────────────────────
        // 3. PINNED 4-WAY CATEGORY BAR (Lyrics | Display | Effects | Sources)
        // ─────────────────────────────────────────────────────────────────────
        if (colors.isCoui) {
            // Thanh tab con COUI gốc, nền kính blur backdrop trang; nằm giữa
            // trang nên tắt defaultWindowInsetsPadding, không đội khoảng
            // đáy thanh điều hướng như thanh tab đáy thật.
            val tabBackground = if (backdrop != null) {
                Modifier.couiViewBlur(
                    backdrop = backdrop,
                    style = FloatingNavigationBarDefaults
                        .backdropSpec(COUITheme.colorScheme.isDark)
                        .toFluidViewBlurStyle(),
                    shape = RoundedCornerShape(FloatingNavigationBarDefaults.CornerRadius),
                )
            } else {
                Modifier
            }
            FloatingNavigationBar(
                backgroundModifier = tabBackground,
                defaultWindowInsetsPadding = false,
                color = if (backdrop != null) Color.Transparent
                else FloatingNavigationBarDefaults.color(),
            ) {
                listOf(
                    "Lời bài" to Icons.Rounded.MusicNote,
                    "Hiển thị" to Icons.Rounded.Tune,
                    "Hiệu ứng" to Icons.Rounded.GraphicEq,
                    "Nguồn" to Icons.Rounded.Storage,
                ).forEachIndexed { index, (label, icon) ->
                    FloatingNavigationBarItem(
                        selected = activeSection == index,
                        onClick = { activeSection = index },
                        icon = icon,
                        label = label,
                        colors = FloatingNavigationBarDefaults.itemColors(
                            selectedColor = colors.primary
                        ),
                    )
                }
            }
        } else Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(colors.secondarySurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val tabs = listOf(
                "Lời bài",
                "Hiển thị",
                "Hiệu ứng",
                "Nguồn"
            )
            tabs.forEachIndexed { idx, label ->
                val selected = activeSection == idx
                val bg by animateColorAsState(
                    if (selected) colors.cardSurface else Color.Transparent,
                    label = "cust_sub_bg"
                )
                val txt by animateColorAsState(
                    if (selected) colors.primary else colors.textSecondary,
                    label = "cust_sub_txt"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .clickable { activeSection = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = txt,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // ─────────────────────────────────────────────────────────────────────
        // 4. BOUNDED SCROLLABLE CONTENT CARD (Fits cleanly above NavBar!)
        // ─────────────────────────────────────────────────────────────────────
        // Vùng nội dung ghi vào backdrop (thanh tab con + sheet blur lấy mẫu
        // ở đây, thanh tab nằm ngoài vùng ghi nên không tự lấy mẫu).
        val contentModifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .couiRecord(backdrop)
            .swipeTabs(canSwipe = { dir -> activeSection + dir in 0..3 }) { dir ->
                activeSection = (activeSection + dir).coerceIn(0, 3)
            }
        if (colors.isCoui) {
            CouiCard(modifier = contentModifier) {
                Box(Modifier.fillMaxSize()) {
                    CustomizeSectionContent(
                        activeSection = activeSection,
                        isVi = isVi,
                        isReady = isReady,
                        lyricsState = lyricsState,
                        onOpenManualSearch = {
                            ColorLyricBridge.requestNowPlayingSnapshot()
                            showManualSearchSheet = true
                        },
                        onOpenPlayers = {
                            ColorLyricBridge.loadInstalledPlayers()
                            showPlayersSheet = true
                        },
                        onOpenSourceOrder = { showSourceOrderSheet = true },
                        onResetDefaults = onResetLyricsDefaults,
                    )
                }
            }
        } else Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.cardSurface,
            border = BorderStroke(1.dp, colors.cardBorder),
            modifier = contentModifier
        ) {
            CustomizeSectionContent(
                activeSection = activeSection,
                isVi = isVi,
                isReady = isReady,
                lyricsState = lyricsState,
                onOpenManualSearch = {
                    ColorLyricBridge.requestNowPlayingSnapshot()
                    showManualSearchSheet = true
                },
                onOpenPlayers = {
                    ColorLyricBridge.loadInstalledPlayers()
                    showPlayersSheet = true
                },
                onOpenSourceOrder = { showSourceOrderSheet = true },
                onResetDefaults = onResetLyricsDefaults,
            )
        }
    }

    if (showPlayersSheet) {
        MusicPlayersBottomSheet(
            isVi = isVi,
            state = lyricsState,
            onDismiss = { showPlayersSheet = false }
        )
    }

    if (showSourceOrderSheet) {
        LyricsSourceOrderBottomSheet(
            isVi = isVi,
            enabledSources = lyricsState.enabledSources,
            allSources = lyricsState.allSources,
            onDismiss = { showSourceOrderSheet = false }
        )
    }

    if (showManualSearchSheet) {
        ManualLyricsSearchBottomSheet(
            isVi = isVi,
            state = lyricsState,
            onShowMessage = onShowMessage,
            onDismiss = { showManualSearchSheet = false }
        )
    }

}

@Composable
private fun LyricsHomeSection(
    isVi: Boolean,
    state: FluidLyricsUiState,
    onOpenManualSearch: () -> Unit,
    onOpenPlayers: () -> Unit,
    onOpenSourceOrder: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Now Playing + 1-Tap Manual Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.primaryContainer.copy(alpha = 0.55f))
                .clickable(onClick = onOpenManualSearch)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.primary),
                contentAlignment = Alignment.Center
            ) {
                val liveCover = state.nowPlayingArtwork
                if (liveCover != null && !liveCover.isRecycled) {
                    Image(
                        bitmap = liveCover.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (state.nowPlayingTitle.isNotBlank()) {
                        state.nowPlayingTitle
                    } else {
                        "Tìm lời bài hát thủ công"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee()
                )
                Text(
                    text = if (state.nowPlayingTitle.isNotBlank()) {
                        state.nowPlayingArtist.ifBlank { "Đang phát nhạc" }
                    } else {
                        "Tự điền bài đang phát & gắn lời"
                    },
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.primary
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Text(
                        text = "Tìm lời",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Quick 2-chip utility bar: Music Apps | Source Order
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuickToolPill(
                icon = Icons.Rounded.MusicNote,
                label = "Ứng dụng (${state.boundPlayers.size})",
                onClick = onOpenPlayers,
                modifier = Modifier.weight(1f)
            )
            QuickToolPill(
                icon = Icons.AutoMirrored.Rounded.Sort,
                label = "Nguồn (${state.enabledSources.size})",
                onClick = onOpenSourceOrder,
                modifier = Modifier.weight(1.1f)
            )
        }

        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

        // Inline Recent Cached Lyrics Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Lời bài hát gần đây (${state.recentLyrics.size})",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            IconButton(
                onClick = { ColorLyricBridge.loadRecentLyrics() },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
            }
        }

        // Inline Recent Cached Lyrics Scrollable List
        if (state.isLoadingRecentLyrics && state.recentLyrics.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp, color = colors.primary)
            }
        } else if (state.recentLyrics.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Chưa có lời bài hát nào trong bộ nhớ đệm.\nHãy mở nhạc hoặc tìm lời thủ công ở trên.",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.recentLyrics, key = { it.key }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.secondarySurface.copy(alpha = 0.72f))
                            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CachedSongCoverThumb(title = item.title, artist = item.artist)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title.ifBlank { item.key },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee()
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (item.artist.isNotBlank()) {
                                    Text(
                                        text = item.artist,
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                if (item.source.isNotBlank()) {
                                    Surface(shape = RoundedCornerShape(50), color = colors.primaryContainer) {
                                        Text(
                                            text = ColorLyricBridge.formatSourceNameEn(item.source),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primary,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = { ColorLyricBridge.deleteCachedLyric(item.key) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CachedSongCoverThumb(title: String, artist: String) {
    val colors = AquamorphicTheme.colors
    var bitmap by remember(title, artist) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(title, artist) {
        bitmap = ColorLyricBridge.loadCachedCover(title, artist)
    }

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null && !loaded.isRecycled) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun QuickToolPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AquamorphicTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(colors.secondarySurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FluidCloudCapsulePreview(
    isVi: Boolean,
    state: FluidLyricsUiState
) {
    val colors = AquamorphicTheme.colors
    val tintBrush = if (state.artwork && state.lyricTintEnabled) {
        Brush.horizontalGradient(
            listOf(Color(0xFF0E1B3A), Color(0xFF1E3A6E), Color(0xFF0F2147))
        )
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF141416), Color(0xFF1C1C1E)))
    }
    val borderColor = when {
        state.borderProgress && state.borderProgressFollowTint -> Color(0xFF60A5FA)
        state.borderProgress -> Color.White.copy(alpha = 0.7f)
        else -> colors.cardBorder.copy(alpha = 0.5f)
    }

    val widthFraction = ((state.islandWidth - 156f) / (202f - 156f)).coerceIn(0f, 1f) * 0.22f + 0.78f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.secondarySurface.copy(alpha = 0.65f))
            .padding(vertical = 8.dp, horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .clip(RoundedCornerShape(50))
                .background(tintBrush)
                .border(
                    width = if (state.borderProgress) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(50)
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.showCover) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF8B5CF6)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = if (state.lyricAlignment == "CENTER") Alignment.CenterHorizontally else Alignment.Start
            ) {
                val firstText = "Lời bài hát nổi trên Fluid Cloud"
                val secondText = when (state.secondRowContent) {
                    "LYRIC" -> "Tô sáng từng chữ mượt mà theo nhịp"
                    "PRONUNCIATION" -> "Loi bai hat noi tren Fluid Cloud"
                    else -> "Tô sáng từng chữ mượt mà theo nhịp"
                }
                val topLine = firstText
                val bottomLine = secondText

                Text(
                    text = topLine,
                    fontSize = state.firstRowSize.coerceIn(10, 13).sp,
                    fontWeight = if (state.lyricBold) FontWeight.Bold else FontWeight.Medium,
                    color = if (state.lyricTintEnabled) Color(0xFFDBEAFE) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (state.lyricAlignment == "CENTER") TextAlign.Center else TextAlign.Start
                )
                if (state.doubleLine) {
                    Text(
                        text = bottomLine,
                        fontSize = state.secondRowSize.coerceIn(8, 10).sp,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (state.lyricAlignment == "CENTER") TextAlign.Center else TextAlign.Start
                    )
                }
            }

            if (state.showWaveform) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (state.lyricTintEnabled) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun DisplaySettingsSection(
    isVi: Boolean,
    enabled: Boolean,
    state: FluidLyricsUiState
) {
    CustomizeToggleRow(
        title = "Hiển thị 2 dòng",
        subtitle = "Hiển thị thêm câu tiếp theo hoặc phiên âm",
        checked = state.doubleLine,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.DOUBLE_LINE, it) }
    )

    AnimatedVisibility(visible = state.doubleLine) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CustomizeChipSelector(
                label = "Nội dung dòng 2",
                options = listOf(
                    "LYRIC" to ("Câu tiếp"),
                    "PRONUNCIATION" to ("Phiên âm")
                ),
                selectedKey = state.secondRowContent,
                enabled = enabled,
                onSelect = { ColorLyricBridge.setStringPref(ColorLyricBridge.Keys.SECOND_ROW_CONTENT, it) }
            )
        }
    }

    HorizontalDivider(color = AquamorphicTheme.colors.cardBorder, thickness = 1.dp)

    CustomizeToggleRow(
        title = "Tô sáng từng chữ",
        subtitle = "Chạy tiến độ mượt theo từng từ (TTML / QRC / YRC)",
        checked = state.wordLyrics,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.WORD_LYRICS, it) }
    )
    CustomizeToggleRow(
        title = "Hiệu ứng nâng chữ đang hát",
        subtitle = "Nâng nhẹ từ đang phát theo phong cách Apple Music",
        checked = state.wordLift,
        enabled = enabled && state.wordLyrics,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.WORD_LIFT, it) }
    )
    CustomizeToggleRow(
        title = "Chữ đậm",
        subtitle = "Tăng độ rõ nét trên thanh trạng thái",
        checked = state.lyricBold,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.LYRIC_BOLD, it) }
    )
    CustomizeToggleRow(
        title = "Chấm chờ đoạn dạo đầu",
        subtitle = "Hiển thị 3 chấm đếm ngược khi nhạc dạo đầu",
        checked = state.introDots,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.INTRO_DOTS, it) }
    )
    CustomizeToggleRow(
        title = "Né camera đục lỗ",
        subtitle = "Tự căn chỉnh chữ không bị che bởi camera trước",
        checked = state.cameraWordAvoidance,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.CAMERA_WORD_AVOIDANCE, it) }
    )

    CustomizeChipSelector(
        label = "Căn lề lời bài hát",
        options = listOf(
            "LEFT" to ("Căn trái"),
            "CENTER" to ("Căn giữa")
        ),
        selectedKey = state.lyricAlignment,
        enabled = enabled,
        onSelect = { ColorLyricBridge.setStringPref(ColorLyricBridge.Keys.LYRIC_ALIGNMENT, it) }
    )

    HorizontalDivider(color = AquamorphicTheme.colors.cardBorder, thickness = 1.dp)

    CustomizeSliderRow(
        label = "Cỡ chữ dòng 1",
        value = state.firstRowSize,
        valueLabel = "${state.firstRowSize} sp",
        range = 9..14,
        enabled = enabled,
        onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.FIRST_ROW_SIZE, it) }
    )
    CustomizeSliderRow(
        label = "Cỡ chữ dòng 2",
        value = state.secondRowSize,
        valueLabel = "${state.secondRowSize} sp",
        range = 7..11,
        enabled = enabled && state.doubleLine,
        onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.SECOND_ROW_SIZE, it) }
    )
    CustomizeSliderRow(
        label = "Độ rộng Fluid Cloud",
        value = state.islandWidth,
        valueLabel = "${state.islandWidth} dp",
        range = 156..202,
        enabled = enabled,
        onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.ISLAND_WIDTH, it) }
    )
    CustomizeSliderRow(
        label = "Độ lệch thời gian lời",
        value = state.lyricDelayMs,
        valueLabel = "${if (state.lyricDelayMs > 0) "+" else ""}${state.lyricDelayMs} ms",
        range = -3000..3000,
        enabled = enabled,
        onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.LYRIC_DELAY, it) }
    )
}

@Composable
private fun EffectsSettingsSection(
    isVi: Boolean,
    enabled: Boolean,
    state: FluidLyricsUiState
) {
    CustomizeToggleRow(
        title = "Nền ảnh bìa mờ",
        subtitle = "Đổ nền mờ từ ảnh bìa bài hát vào Fluid Cloud",
        checked = state.artwork,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.ARTWORK, it) }
    )
    if (state.artwork) {
        CustomizeSliderRow(
            label = "Độ mờ ảnh bìa",
            value = state.artworkBlur,
            valueLabel = "${state.artworkBlur}",
            range = 0..10,
            enabled = enabled,
            onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.BLUR, it) }
        )
        CustomizeSliderRow(
            label = "Độ tối nền",
            value = state.artworkDim,
            valueLabel = "${state.artworkDim}%",
            range = 0..80,
            enabled = enabled,
            onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.ARTWORK_DIM, it) }
        )
    }

    HorizontalDivider(color = AquamorphicTheme.colors.cardBorder, thickness = 1.dp)

    CustomizeToggleRow(
        title = "Nhuộm màu chữ theo ảnh bìa",
        subtitle = "Tự trích xuất bảng màu hài hòa từ ảnh bìa",
        checked = state.lyricTintEnabled,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.LYRIC_TINT_ENABLED, it) }
    )
    if (state.lyricTintEnabled) {
        CustomizeChipSelector(
            label = "Chế độ phối màu",
            options = listOf(
                "GRADIENT" to "Chuyển sắc",
                "OKLCH" to "OKLCH",
                "TEXTURE" to "Kết cấu"
            ),
            selectedKey = state.lyricTintMode,
            enabled = enabled,
            onSelect = { ColorLyricBridge.setStringPref(ColorLyricBridge.Keys.LYRIC_TINT_MODE, it) }
        )
        CustomizeSliderRow(
            label = "Cường độ màu",
            value = state.tintStrength,
            valueLabel = "${state.tintStrength}%",
            range = 25..100,
            enabled = enabled,
            onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.TINT_STRENGTH, it) }
        )
    }

    HorizontalDivider(color = AquamorphicTheme.colors.cardBorder, thickness = 1.dp)

    CustomizeToggleRow(
        title = "Hiện ảnh bìa thu nhỏ",
        subtitle = "Hiển thị biểu tượng ảnh bìa bên trái viên nang",
        checked = state.showCover,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.SHOW_COVER, it) }
    )
    CustomizeToggleRow(
        title = "Hiện sóng nhạc",
        subtitle = "Hiển thị thanh sóng nhạc bên phải viên nang",
        checked = state.showWaveform,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.SHOW_WAVEFORM, it) }
    )
    CustomizeToggleRow(
        title = "Viền tiến độ viên nang",
        subtitle = "Vẽ thanh tiến độ bài hát chạy quanh viền Fluid Cloud",
        checked = state.borderProgress,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.BORDER_PROGRESS, it) }
    )
    if (state.borderProgress) {
        CustomizeToggleRow(
            title = "Viền theo màu ảnh bìa",
            subtitle = "Đồng bộ màu viền với ảnh bìa bài hát",
            checked = state.borderProgressFollowTint,
            enabled = enabled,
            onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.BORDER_PROGRESS_FOLLOW_TINT, it) }
        )
        CustomizeSliderRow(
            label = "Độ sáng viền",
            value = state.borderProgressBrightness,
            valueLabel = "${state.borderProgressBrightness}%",
            range = 0..100,
            enabled = enabled,
            onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.BORDER_PROGRESS_BRIGHTNESS, it) }
        )
    }

    HorizontalDivider(color = AquamorphicTheme.colors.cardBorder, thickness = 1.dp)

    CustomizeToggleRow(
        title = "Tăng sáng HDR lời bài hát",
        subtitle = "Tận dụng độ sáng HDR màn hình làm nổi bật lời đang hát",
        checked = state.hdrLyricHighlight,
        enabled = enabled,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.HDR_LYRIC_HIGHLIGHT, it) }
    )
    if (state.hdrLyricHighlight) {
        CustomizeSliderRow(
            label = "Cường độ HDR",
            value = state.hdrBrightness,
            valueLabel = "${state.hdrBrightness}%",
            range = 100..400,
            enabled = enabled,
            onValueChange = { ColorLyricBridge.setIntPref(ColorLyricBridge.Keys.HDR_LYRIC_BRIGHTNESS, it) }
        )
    }

    CustomizeToggleRow(
        title = "Lời bài hát trên màn hình luôn bật",
        subtitle = "Chỉ áp dụng trên ColorOS 16; máy ColorOS 17 không có tác dụng nên đã tắt lựa chọn này",
        checked = state.cos16AodLyrics,
        enabled = false,
        onCheckedChange = { ColorLyricBridge.setBooleanPref(ColorLyricBridge.Keys.COS16_AOD_LYRICS, it) }
    )
}

@Composable
private fun SourcesAndBehaviorSection(
    isVi: Boolean,
    enabled: Boolean,
    state: FluidLyricsUiState,
    onOpenPlayers: () -> Unit,
    onOpenSourceOrder: () -> Unit,
    onResetDefaults: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    CustomizeChipSelector(
        label = "Nguồn lấy lời bài hát",
        options = listOf(
            "builtin" to ("Trực tuyến sẵn"),
            "super_lyric" to "SuperLyric",
            "lyric_info" to "LyricInfo",
            "lyricon" to "Lyricon"
        ),
        selectedKey = state.providerMode,
        enabled = true,
        disabledKeys = setOf("lyricon"),
        onSelect = { ColorLyricBridge.setProviderMode(it) }
    )
    Text(
        text = "Lyricon chưa khả dụng trên bản này (thiếu cầu nối hệ thống) nên không chọn được; hãy dùng Trực tuyến sẵn, SuperLyric hoặc LyricInfo.",
        fontSize = 11.sp,
        color = colors.textSecondary,
        lineHeight = 14.sp
    )

    CustomizeActionRow(
        icon = Icons.Rounded.MusicNote,
        title = "Ứng dụng nghe nhạc áp dụng",
        subtitle = "Đã chọn ${state.boundPlayers.size} ứng dụng",
        onClick = onOpenPlayers
    )

    CustomizeActionRow(
        icon = Icons.AutoMirrored.Rounded.Sort,
        title = "Thứ tự ưu tiên nguồn lời",
        subtitle = "${state.enabledSources.size}/${state.allSources.size} · ${state.enabledSources.take(3).joinToString(" → ") { ColorLyricBridge.formatSourceNameEn(it) }}",
        onClick = onOpenSourceOrder
    )

    CustomizeToggleRow(
        title = "Tự tìm lời trực tuyến dự phòng",
        subtitle = "Khi SuperLyric/LyricInfo không có lời sẽ tự tìm trên mạng",
        checked = state.externalNetworkFallback,
        enabled = state.providerMode != "builtin",
        onCheckedChange = { ColorLyricBridge.setExternalNetworkFallback(it) }
    )

    HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

    CustomizeChipSelector(
        label = "Hiệu ứng chuyển dòng",
        options = listOf(
            "UP" to ("Trượt lên"),
            "FADE" to ("Mờ dần"),
            "NONE" to ("Tắt")
        ),
        selectedKey = state.lineMotion,
        enabled = enabled,
        onSelect = { ColorLyricBridge.setStringPref(ColorLyricBridge.Keys.MOTION, it) }
    )

    CustomizeChipSelector(
        label = "Khi bài hát không có lời",
        options = listOf(
            "TRACK" to ("Tên bài"),
            "NATIVE" to ("Về gốc"),
            "EMPTY" to ("Trống")
        ),
        selectedKey = state.noLyricsMode,
        enabled = enabled,
        onSelect = { ColorLyricBridge.setStringPref(ColorLyricBridge.Keys.NO_LYRICS, it) }
    )

    CustomizeChipSelector(
        label = "Khi tạm dừng phát nhạc",
        options = listOf(
            "KEEP_CURRENT" to ("Giữ câu hiện tại"),
            "RESTORE_NATIVE" to ("Về giao diện gốc")
        ),
        selectedKey = state.pauseBehavior,
        enabled = enabled,
        onSelect = { ColorLyricBridge.setStringPref(ColorLyricBridge.Keys.PAUSE_BEHAVIOR, it) }
    )

    Spacer(modifier = Modifier.height(4.dp))

    OutlinedButton(
        onClick = onResetDefaults,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
    ) {
        Text(
            text = "Khôi phục cài đặt mặc định",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Nội dung 4 mục con Fluid; thẻ chứa là COUI Card hoặc Surface M3 theo kiểu. */
@Composable
private fun CustomizeSectionContent(
    activeSection: Int,
    isVi: Boolean,
    isReady: Boolean,
    lyricsState: FluidLyricsUiState,
    onOpenManualSearch: () -> Unit,
    onOpenPlayers: () -> Unit,
    onOpenSourceOrder: () -> Unit,
    onResetDefaults: () -> Unit,
) {
    when (activeSection) {
        0 -> LyricsHomeSection(
            isVi = isVi,
            state = lyricsState,
            onOpenManualSearch = {
                ColorLyricBridge.requestNowPlayingSnapshot()
                showManualSearchSheet = true
            },
            onOpenPlayers = {
                ColorLyricBridge.loadInstalledPlayers()
                showPlayersSheet = true
            },
            onOpenSourceOrder = onOpenSourceOrder
        )

        1 -> Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DisplaySettingsSection(isVi = isVi, enabled = isReady, state = lyricsState)
        }

        2 -> Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EffectsSettingsSection(isVi = isVi, enabled = isReady, state = lyricsState)
        }

        else -> Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SourcesAndBehaviorSection(
                isVi = isVi,
                enabled = isReady,
                state = lyricsState,
                onOpenPlayers = {
                    ColorLyricBridge.loadInstalledPlayers()
                    showPlayersSheet = true
                },
                onOpenSourceOrder = onOpenSourceOrder,
                onResetDefaults = onResetLyricsDefaults
            )
        }
    }
}

/** Đổi spec backdrop của thư viện sang style blur coui-blur (như CouiTabBar). */
private fun MaterialBackdropSpec.toFluidViewBlurStyle(): ViewBlurStyle = ViewBlurStyle(
    blurRadiusPx = blurRadiusPx,
    layer1 = layer1,
    mode1 = mode1,
    layer2 = layer2,
    mode2 = mode2,
)

@Composable
private fun CustomizeActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        ArrowPreference(
            title = title,
            summary = subtitle,
            startAction = {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = COUITheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            },
            insideMargin = PaddingValues(horizontal = 0.dp, vertical = 10.dp),
            onClick = onClick,
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondarySurface.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(17.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun formatDurationMmSs(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSec = durationMs / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}

@Composable
private fun CandidateArtworkThumb(artworkUrl: String) {
    val colors = AquamorphicTheme.colors
    var bitmap by remember(artworkUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNotBlank()) {
            bitmap = ColorLyricBridge.loadArtworkThumbnail(artworkUrl)
        }
    }

    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    listOf(colors.primary.copy(alpha = 0.20f), colors.primaryContainer)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null && !loaded.isRecycled) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualLyricsSearchBottomSheet(
    isVi: Boolean,
    state: FluidLyricsUiState,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nowPlayingQuery = remember(state.nowPlayingTitle, state.nowPlayingArtist) {
        listOf(state.nowPlayingTitle, state.nowPlayingArtist).filter { it.isNotBlank() }.joinToString(" ")
    }
    var query by rememberSaveable { mutableStateOf(nowPlayingQuery) }
    var userEdited by remember { mutableStateOf(false) }
    var applyingId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ColorLyricBridge.requestNowPlayingSnapshot()
    }
    LaunchedEffect(nowPlayingQuery) {
        if (!userEdited && nowPlayingQuery.isNotBlank()) {
            query = nowPlayingQuery
        }
    }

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
                text = "Tìm lời bài hát thủ công",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            if (state.nowPlayingTitle.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.primaryContainer.copy(alpha = 0.55f))
                        .clickable {
                            query = nowPlayingQuery
                            userEdited = false
                            ColorLyricBridge.searchLyricsManually(nowPlayingQuery)
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ("Đang phát: ") + state.nowPlayingTitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.nowPlayingArtist.isNotBlank()) {
                            Text(
                                text = state.nowPlayingArtist,
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = "Tìm ngay",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        userEdited = true
                    },
                    placeholder = {
                        Text("Tên bài hát, ca sĩ...", fontSize = 13.sp)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { ColorLyricBridge.searchLyricsManually(query) },
                    enabled = query.isNotBlank() && !state.isSearchingManualLyrics,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (state.isSearchingManualLyrics) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (state.manualSearchResults.isEmpty() && !state.isSearchingManualLyrics) {
                Text(
                    text = "Nhập tên bài hát rồi bấm tìm kiếm. Chạm vào kết quả để gắn lời cho bài đang phát.",
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.manualSearchResults, key = { "${it.source}_${it.id}" }) { cand: ManualLyricCandidate ->
                        val isApplying = applyingId == "${cand.source}_${cand.id}"
                        val durText = formatDurationMmSs(cand.durationMs)
                        val metaLine = listOf(cand.artist, cand.album, durText)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.secondarySurface)
                                .clickable(enabled = applyingId == null) {
                                    applyingId = "${cand.source}_${cand.id}"
                                    ColorLyricBridge.applyManualCandidate(cand) { ok ->
                                        applyingId = null
                                        onShowMessage(
                                            if (ok) {
                                                "Đã gắn lời bài hát: ${cand.title}"
                                            } else {
                                                "Bản ghi này không có lời đồng bộ."
                                            }
                                        )
                                        if (ok) onDismiss()
                                    }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CandidateArtworkThumb(cand.artworkUrl)

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = cand.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(shape = RoundedCornerShape(50), color = colors.primaryContainer) {
                                    Text(
                                        text = ColorLyricBridge.formatSourceNameEn(cand.source),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (isApplying) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.primary)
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
private fun LyricsSourceOrderBottomSheet(
    isVi: Boolean,
    enabledSources: List<String>,
    allSources: List<String>,
    onDismiss: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedDisplay = remember(enabledSources, allSources) {
        enabledSources + allSources.filterNot { it in enabledSources }
    }

    GuardSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Thứ tự ưu tiên nguồn lời",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = "Đánh dấu các nguồn muốn dùng và nhấn mũi tên để thay đổi thứ tự ưu tiên.",
                fontSize = 12.sp,
                color = colors.textSecondary
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(orderedDisplay, key = { it }) { srcId ->
                    val isEnabled = srcId in enabledSources
                    val rank = enabledSources.indexOf(srcId)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isEnabled) colors.primaryContainer.copy(alpha = 0.45f) else colors.secondarySurface)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isEnabled,
                            onCheckedChange = { ColorLyricBridge.toggleLyricsSource(srcId, it) },
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ColorLyricBridge.formatSourceNameEn(srcId),
                                fontSize = 14.sp,
                                fontWeight = if (isEnabled) FontWeight.Bold else FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isEnabled) ("Ưu tiên #${rank + 1}")
                                else ("Đang tắt"),
                                fontSize = 11.sp,
                                color = if (isEnabled) colors.primary else colors.textSecondary
                            )
                        }
                        if (isEnabled) {
                            IconButton(
                                onClick = { ColorLyricBridge.moveLyricsSource(srcId, -1) },
                                enabled = rank > 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { ColorLyricBridge.moveLyricsSource(srcId, +1) },
                                enabled = rank < enabledSources.lastIndex,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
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
private fun MusicPlayersBottomSheet(
    isVi: Boolean,
    state: FluidLyricsUiState,
    onDismiss: () -> Unit
) {
    val colors = AquamorphicTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filter by rememberSaveable { mutableStateOf("") }
    val filtered = remember(state.installedPlayers, filter) {
        val q = filter.trim().lowercase()
        if (q.isBlank()) state.installedPlayers
        else state.installedPlayers.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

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
                text = "Ứng dụng nghe nhạc áp dụng",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = "Chọn các ứng dụng nghe nhạc để hệ thống tự tìm lời và cho phép gắn lời thủ công.",
                fontSize = 12.sp,
                color = colors.textSecondary
            )

            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("Tìm ứng dụng (YouTube Music, Spotify, Zing MP3...)", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.installedPlayers.isEmpty()) {
                        CircularProgressIndicator(color = colors.primary)
                    } else {
                        Text(
                            text = "Không tìm thấy ứng dụng phù hợp.",
                            fontSize = 13.sp,
                            color = colors.textSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (item.isBound) colors.primaryContainer.copy(alpha = 0.45f) else colors.secondarySurface)
                                .clickable { ColorLyricBridge.toggleBoundPlayer(item.packageName, !item.isBound) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = item.isBound,
                                onCheckedChange = { ColorLyricBridge.toggleBoundPlayer(item.packageName, it) },
                                colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.label,
                                    fontSize = 14.sp,
                                    fontWeight = if (item.isBound) FontWeight.Bold else FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.packageName,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomizeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        SwitchPreference(
            checked = checked,
            onCheckedChange = onCheckedChange,
            title = title,
            summary = subtitle,
            insideMargin = PaddingValues(horizontal = 0.dp, vertical = 10.dp),
            enabled = enabled,
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) colors.textPrimary else colors.textSecondary
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = colors.textSecondary,
                lineHeight = 14.sp
            )
        }
        AppSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun CustomizeChipSelector(
    label: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    enabled: Boolean,
    disabledKeys: Set<String> = emptySet(),
    onSelect: (String) -> Unit
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = label,
                style = COUITheme.textStyles.bodyS,
                color = COUITheme.colorScheme.labelSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { (key, title) ->
                    CouiChip(
                        selected = selectedKey.equals(key, ignoreCase = true),
                        onClick = { onSelect(key) },
                        label = title,
                        enabled = enabled && key !in disabledKeys,
                    )
                }
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(colors.secondarySurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (key, title) ->
                val selected = selectedKey.equals(key, ignoreCase = true)
                val optionEnabled = enabled && key !in disabledKeys
                val bg by animateColorAsState(
                    if (selected) colors.cardSurface else Color.Transparent,
                    label = "chip_bg"
                )
                val txt by animateColorAsState(
                    if (selected) colors.primary else colors.textSecondary,
                    label = "chip_txt"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .clickable(enabled = optionEnabled) { onSelect(key) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (optionEnabled) txt else colors.textSecondary.copy(alpha = 0.45f),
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
private fun CustomizeSliderRow(
    label: String,
    value: Int,
    valueLabel: String,
    range: IntRange,
    enabled: Boolean,
    onValueChange: (Int) -> Unit
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        SliderPreference(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onValueChange(it.roundToInt()) },
            title = label,
            valueText = valueLabel,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            enabled = enabled,
            insideMargin = PaddingValues(horizontal = 0.dp, vertical = 10.dp),
        )
        return
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) colors.textPrimary else colors.textSecondary
            )
            Text(
                text = valueLabel,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
        }
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.secondarySurface
            )
        )
    }
}
