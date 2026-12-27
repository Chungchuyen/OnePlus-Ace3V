package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.AlphabetIndexBar
import io.github.suqi8.coui.kmp.basic.AlphabetIndexBarDefaults
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Checkbox as CouiCheckbox
import io.github.suqi8.coui.kmp.basic.RadioButton as CouiRadioButton
import io.github.suqi8.coui.kmp.theme.COUITheme
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Danh sách chọn ứng dụng dùng chung toàn app (một kiểu duy nhất, mẫu là
 * danh sách app FCMfix): hàng COUI BasicComponent (icon app 24dp + tên +
 * phụ đề gói/trạng thái + điều khiển cuối hàng), nhánh Material 3 là
 * ListItem tương đương; thanh AlphabetIndexBar gốc COUI ở mép phải để
 * nhảy theo chữ cái đầu.
 *
 * Quy tắc chung mọi danh sách: app đã chọn lên đầu (ngôi sao đầu thanh
 * chỉ mục nhảy về nhóm đã chọn), phần còn lại xếp theo tên và chỉ mục
 * chữ cái tính trên phần còn lại đó; tìm kiếm do nơi gọi giữ bằng
 * AppSearchField (gợi ý/gần đây chỉ hiện khi ấn thanh tìm kiếm + Huỷ),
 * tuỳ chọn hiện app hệ thống do nơi gọi giữ và lọc trước khi truyền vào.
 */

/** Một ứng dụng trong danh sách chọn dùng chung. */
data class AppListEntry(
    /** Khoá duy nhất của hàng (thường là package, có thể kèm UID/activity). */
    val key: String,
    /** Package để tải icon; rỗng thì hiện chữ cái đầu của [label]. */
    val pkg: String,
    val label: String,
    /** Phụ đề hiện sẵn: package, trạng thái, số liệu — không ẩn sau icon i. */
    val subtitle: String? = null,
    val selected: Boolean = false,
    val enabled: Boolean = true,
)

/** Điều khiển cuối hàng của danh sách chọn app. */
enum class AppListTrailingMode {
    /** Công tắc bật/tắt từng app (FCMfix, AdBlock, Ẩn thanh trạng thái, Chặn mạng). */
    SWITCH,

    /** Ô tick chọn nhiều (dọn cache, sao lưu). */
    CHECK,

    /** Dấu chọn một (trình cài đặt InxLocker, liên kết ứng dụng Cập nhật). */
    MARK,

    /** Không điều khiển, ấn hàng là chọn (nơi gọi tự xử lý qua onRowClick). */
    NONE,
}

/** Bỏ dấu tiếng Việt để lọc/sắp xếp/chỉ mục không phân biệt dấu. */
private val DIACRITICS = Regex("\\p{Mn}+")

fun foldAppName(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .replace('đ', 'd')

/** Chữ cái chỉ mục của một tên app: A–Z theo chữ đầu đã bỏ dấu, còn lại là #. */
fun appIndexKey(label: String): String {
    val first = foldAppName(label.trim()).firstOrNull() ?: return "#"
    return if (first in 'a'..'z') first.uppercase() else "#"
}

/**
 * Sắp xếp chuẩn của danh sách chọn app: đã chọn lên đầu, trong mỗi nhóm
 * xếp theo tên đã bỏ dấu. Nơi gọi có tiêu chí phụ riêng (dung lượng
 * cache giảm dần…) tự sắp xếp rồi truyền vào, chỉ mục vẫn theo tên của
 * phần chưa chọn như quy tắc chung.
 */
fun sortAppListEntries(entries: List<AppListEntry>): List<AppListEntry> =
    // Gấp tên một lần cho mỗi app trước khi sắp xếp: comparator gọi
    // foldAppName theo từng lần so sánh (482 app = hàng nghìn lần
    // Normalize trên luồng chính) làm dialog chọn app giật lúc mở/lọc.
    entries
        .map { it to foldAppName(it.label) }
        .sortedWith(
            compareByDescending<Pair<AppListEntry, String>> { it.first.selected }
                .thenBy { it.second }
                .thenBy { it.first.pkg },
        )
        .map { it.first }

/**
 * Thanh chỉ mục chữ cái dùng chung: ngôi sao (CollectKey) là nhóm app đã
 * chọn ở đầu danh sách, A–Z/# nhảy tới app chưa chọn đầu tiên có chữ cái
 * đó trong phần còn lại đã xếp theo tên. [indexOffset] là số item đứng
 * trước danh sách app trong cùng LazyColumn (trang FCMfix có thẻ/tìm
 * kiếm phía trên). Danh sách ngắn dưới 12 app không hiện thanh (bar cao
 * hơn danh sách, không giúp nhảy nhanh).
 */
@Composable
fun AppAlphabetBar(
    entries: List<AppListEntry>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    indexOffset: Int = 0,
) {
    if (entries.size < 12) return
    val scope = rememberCoroutineScope()
    val availableKeys = remember(entries) {
        val keys = mutableSetOf<String>()
        if (entries.any { it.selected }) keys += AlphabetIndexBarDefaults.CollectKey
        entries.filter { !it.selected }.forEach { keys += appIndexKey(it.label) }
        keys
    }
    val selectedKey by remember(entries, listState, indexOffset) {
        derivedStateOf {
            val index = (listState.firstVisibleItemIndex - indexOffset)
                .coerceIn(0, entries.lastIndex.coerceAtLeast(0))
            val entry = entries.getOrNull(index)
            when {
                entry == null -> null
                entry.selected -> AlphabetIndexBarDefaults.CollectKey
                else -> appIndexKey(entry.label)
            }
        }
    }
    AlphabetIndexBar(
        onKeySelected = { key ->
            val target = if (key == AlphabetIndexBarDefaults.CollectKey) {
                0
            } else {
                entries.indexOfFirst { !it.selected && appIndexKey(it.label) == key }
            }
            if (target >= 0) {
                scope.launch { listState.scrollToItem(indexOffset + target) }
            }
        },
        modifier = modifier,
        selectedKey = selectedKey,
        availableKeys = availableKeys,
        showCollectKey = true,
    )
}

/**
 * Thanh chữ cái phủ trên một LazyColumn của cả trang, trong đó danh sách
 * app chỉ là một mục phía dưới thẻ/tìm kiếm/chip lọc ([indexOffset] item
 * đứng trước). Vùng của thanh được đo từ vị trí thật của hàng app đầu
 * tiên trong [LazyListState.layoutInfo], không đoán chiều cao phần đầu
 * trang và không kéo dài toàn trang: đầu vùng là mép trên hàng app đầu
 * (khi phần đầu trang đã cuộn khỏi màn hình thì là [topInset], dưới thanh
 * trên/tìm kiếm), đáy vùng chừa [bottomInset] cho thanh tab nổi. Thanh
 * giữ chiều cao nội tại của COUI (28 phím × 16dp + đệm) và canh giữa
 * vùng danh sách; vùng thấp hơn chiều cao đó thì thư viện tự thu phím
 * thành dấu chấm như COUITouchSearchView. Chỉ composable này recompose
 * theo cuộn, trang gọi không bị kéo theo từng frame.
 */
@Composable
fun AppAlphabetBarOverlay(
    entries: List<AppListEntry>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    indexOffset: Int = 0,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp,
) {
    if (entries.size < 12) return
    val density = LocalDensity.current
    val topInsetPx = with(density) { topInset.roundToPx() }
    val regionTopPx by remember(listState, indexOffset, topInsetPx) {
        derivedStateOf {
            val firstApp = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index >= indexOffset }
                ?: return@derivedStateOf null
            if (firstApp.index > indexOffset) {
                // Phần đầu trang đã cuộn khỏi màn hình, danh sách app
                // chiếm toàn bộ vùng dưới thanh trên/tìm kiếm.
                topInsetPx
            } else {
                maxOf(firstApp.offset, topInsetPx)
            }
        }
    }
    val topPx = regionTopPx ?: return
    Box(
        modifier
            .padding(top = with(density) { topPx.toDp() }, bottom = bottomInset)
            .fillMaxHeight(),
    ) {
        AppAlphabetBar(
            entries = entries,
            listState = listState,
            modifier = Modifier.align(Alignment.CenterEnd),
            indexOffset = indexOffset,
        )
    }
}

/**
 * Danh sách chọn app cuộn riêng (trong sheet/thẻ của trang): LazyColumn
 * giới hạn chiều cao + AlphabetIndexBar phủ mép phải, hàng chừa 40dp
 * phải khi có thanh chỉ mục để điều khiển cuối hàng không bị bar đè.
 * [extraContent] vẽ thêm dưới hàng (vd công tắc phụ Lọc URL WebView của
 * AdBlock khi app đang bật). [dangerSwitch] cho công tắc kiểu nguy hiểm
 * (Chặn mạng: bật là chặn).
 */
@Composable
fun AppPickerList(
    entries: List<AppListEntry>,
    onToggle: (AppListEntry, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 520.dp,
    trailingMode: AppListTrailingMode = AppListTrailingMode.SWITCH,
    dangerSwitch: Boolean = false,
    onRowClick: ((AppListEntry) -> Unit)? = null,
    emptyText: String? = null,
    extraContent: @Composable (AppListEntry) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val showBar = entries.size >= 12
    Box(modifier.fillMaxWidth().heightIn(max = maxHeight)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(end = if (showBar) 40.dp else 0.dp),
        ) {
            if (entries.isEmpty() && emptyText != null) {
                item(key = "app_list_empty") {
                    AppListEmptyText(emptyText)
                }
            }
            itemsIndexed(entries, key = { _, entry -> entry.key }) { index, entry ->
                Column {
                    AppListRow(
                        entry = entry,
                        index = index,
                        count = entries.size,
                        trailingMode = trailingMode,
                        dangerSwitch = dangerSwitch,
                        onToggle = { onToggle(entry, it) },
                        onRowClick = onRowClick?.let { click -> { click(entry) } },
                    )
                    extraContent(entry)
                }
            }
        }
        if (showBar) {
            AppAlphabetBar(
                entries = entries,
                listState = listState,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun AppListEmptyText(text: String) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        BasicComponent(title = text)
    } else {
        Text(
            text,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
        )
    }
}

/** Một hàng app theo mẫu FCMfix: COUI BasicComponent / M3 ListItem. */
@Composable
fun AppListRow(
    entry: AppListEntry,
    index: Int,
    count: Int,
    trailingMode: AppListTrailingMode,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    dangerSwitch: Boolean = false,
    onRowClick: (() -> Unit)? = null,
) {
    val colors = AquamorphicTheme.colors
    val rowClick: () -> Unit = {
        if (onRowClick != null) {
            onRowClick()
        } else if (entry.enabled) {
            onToggle(!entry.selected)
        }
    }
    if (colors.isCoui) {
        BasicComponent(
            modifier = modifier,
            title = entry.label,
            summary = entry.subtitle,
            startAction = { AppListIcon(entry.pkg, entry.label) },
            endActions = {
                AppListTrailing(entry, trailingMode, dangerSwitch, onToggle)
            },
            cardListPosition = when {
                count <= 1 -> CardListPosition.Full
                index == 0 -> CardListPosition.Head
                index == count - 1 -> CardListPosition.Tail
                else -> CardListPosition.Middle
            },
            onClick = rowClick,
            role = when (trailingMode) {
                AppListTrailingMode.SWITCH -> Role.Switch
                AppListTrailingMode.CHECK -> Role.Checkbox
                AppListTrailingMode.MARK -> Role.RadioButton
                AppListTrailingMode.NONE -> Role.Button
            },
            enabled = entry.enabled,
            selected = entry.selected,
        )
        return
    }
    ListItem(
        modifier = modifier.clickable(enabled = entry.enabled, onClick = rowClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { AppListIcon(entry.pkg, entry.label) },
        headlineContent = {
            Text(
                entry.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = colors.textPrimary,
            )
        },
        supportingContent = entry.subtitle?.let { subtitle ->
            {
                Text(
                    subtitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        trailingContent = {
            AppListTrailing(entry, trailingMode, dangerSwitch, onToggle)
        },
    )
}

@Composable
private fun AppListTrailing(
    entry: AppListEntry,
    trailingMode: AppListTrailingMode,
    dangerSwitch: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val colors = AquamorphicTheme.colors
    when (trailingMode) {
        AppListTrailingMode.SWITCH -> AppSwitch(
            checked = entry.selected,
            onCheckedChange = onToggle,
            enabled = entry.enabled,
            danger = dangerSwitch,
        )
        AppListTrailingMode.CHECK -> if (colors.isCoui) {
            CouiCheckbox(
                state = if (entry.selected) ToggleableState.On else ToggleableState.Off,
                onClick = if (entry.enabled) {
                    { onToggle(!entry.selected) }
                } else {
                    null
                },
                enabled = entry.enabled,
            )
        } else {
            androidx.compose.material3.Checkbox(
                checked = entry.selected,
                onCheckedChange = onToggle,
                enabled = entry.enabled,
            )
        }
        AppListTrailingMode.MARK -> if (colors.isCoui) {
            CouiRadioButton(
                selected = entry.selected,
                onClick = if (entry.enabled) {
                    { onToggle(true) }
                } else {
                    null
                },
                enabled = entry.enabled,
            )
        } else {
            androidx.compose.material3.RadioButton(
                selected = entry.selected,
                onClick = { onToggle(true) },
                enabled = entry.enabled,
            )
        }
        AppListTrailingMode.NONE -> Unit
    }
}

/** Icon app 24dp như hàng FCMfix; chưa tải được/không có thì chữ cái đầu. */
// Cache icon app dùng chung: không cache thì mỗi hàng cuộn vào màn hình
// lại getApplicationIcon + vẽ bitmap 96px trên IO rồi đổi placeholder ->
// icon, cuộn danh sách chọn app giật và icon nhấp nháy (dialog Liên kết
// ứng dụng, Nguyễn báo v1.5.6). 128 icon x ~36KB = dưới 5MB.
private val appIconCache =
    android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(128)

@Composable
fun AppListIcon(pkg: String, label: String, modifier: Modifier = Modifier) {
    val colors = AquamorphicTheme.colors
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = if (pkg.isBlank()) null else appIconCache.get(pkg),
        pkg,
    ) {
        if (value == null && pkg.isNotBlank()) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.packageManager.getApplicationIcon(pkg)
                        .toBitmap(96, 96)
                        .asImageBitmap()
                        .also { appIconCache.put(pkg, it) }
                }.getOrNull()
            }
        }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = null,
            modifier = modifier.size(24.dp),
        )
    } else {
        Box(
            modifier.size(24.dp).clip(CircleShape).background(
                if (colors.isCoui) {
                    COUITheme.colorScheme.secondary
                } else {
                    colors.secondarySurface
                }
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.trim().take(1).uppercase(),
                color = colors.textPrimary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
