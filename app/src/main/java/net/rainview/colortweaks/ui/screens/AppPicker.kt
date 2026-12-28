package net.rainview.colortweaks.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.theme.COUITheme
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun foldPicked(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('đ', 'd')

/**
 * Một ứng dụng trong danh sách chọn app dùng chung cho các mục ColorTweaks.
 * Nhãn gấp dấu/chữ thường tiền tính một lần lúc quét để lọc/sắp xếp khi gõ
 * tìm kiếm không phải gấp dấu lại toàn bộ danh sách mỗi lần recompose.
 */
data class PickedApp(
    val label: String,
    val pkg: String,
    val system: Boolean,
    val foldedLabel: String = foldPicked(label),
    val lowerLabel: String = label.lowercase(),
    val lowerPkg: String = pkg.lowercase(),
)

/**
 * Tải danh sách app: mặc định chỉ app có biểu tượng mở (như trước), bật
 * [showSystem] thì gồm cả app hệ thống. Luôn loại chính app này.
 */
fun loadPickedApps(context: Context, showSystem: Boolean): List<PickedApp> {
    val pm = context.packageManager
    val own = context.packageName
    val result = mutableListOf<PickedApp>()
    if (showSystem) {
        for (info in pm.getInstalledApplications(PackageManager.MATCH_ALL)) {
            if (info.packageName == own) continue
            val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            result += PickedApp(info.loadLabel(pm).toString(), info.packageName, system)
        }
    } else {
        val probe = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = mutableSetOf<String>()
        for (resolve in pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)) {
            val info = resolve.activityInfo
            if (info.packageName == own || !seen.add(info.packageName)) continue
            val system = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
            result += PickedApp(info.loadLabel(pm).toString(), info.packageName, system)
        }
    }
    return result.sortedBy { it.lowerLabel }
}

// Cache danh sách app theo chế độ hiện hệ thống (TTL ngắn để app mới
// cài/gỡ vẫn hiện sau ít phút, không quét lại PackageManager mỗi lần
// mở màn). Quét chạy trên IO qua rememberPickedApps.
private data class PickedAppsCacheEntry(val atMs: Long, val apps: List<PickedApp>)

private val pickedAppsCache = mutableMapOf<Pair<String, Boolean>, PickedAppsCacheEntry>()
private const val PICKED_APPS_CACHE_TTL_MS = 60_000L

private fun cachedPickedApps(context: Context, showSystem: Boolean): List<PickedApp>? =
    synchronized(pickedAppsCache) {
        val entry = pickedAppsCache[context.packageName to showSystem] ?: return null
        if (System.currentTimeMillis() - entry.atMs > PICKED_APPS_CACHE_TTL_MS) null
        else entry.apps
    }

private fun loadPickedAppsCached(context: Context, showSystem: Boolean): List<PickedApp> {
    cachedPickedApps(context, showSystem)?.let { return it }
    val apps = loadPickedApps(context, showSystem)
    synchronized(pickedAppsCache) {
        pickedAppsCache[context.packageName to showSystem] =
            PickedAppsCacheEntry(System.currentTimeMillis(), apps)
    }
    return apps
}

/**
 * Danh sách app cho màn chọn: lấy từ cache nếu còn hạn, quét
 * PackageManager trên Dispatchers.IO nếu chưa có (không chặn luồng UI).
 */
@Composable
fun rememberPickedApps(context: Context, showSystem: Boolean): List<PickedApp> {
    val apps by produceState(
        initialValue = cachedPickedApps(context, showSystem) ?: emptyList(),
        context.packageName,
        showSystem,
    ) {
        value = withContext(Dispatchers.IO) { loadPickedAppsCached(context, showSystem) }
    }
    return apps
}

/** Lọc theo tên/gói, không phân biệt dấu; app đã chọn đưa lên đầu. */
fun filterPickedApps(
    apps: List<PickedApp>,
    query: String,
    selected: Set<String>,
): List<PickedApp> {
    val q = foldPicked(query.trim())
    val filtered = if (q.isEmpty()) {
        apps
    } else {
        apps.filter { it.foldedLabel.contains(q) || it.lowerPkg.contains(q) }
    }
    return filtered.sortedWith(
        compareByDescending<PickedApp> { it.pkg in selected }
            .thenBy { it.lowerLabel },
    )
}

/** Ô tìm kiếm ứng dụng + công tắc hiện app hệ thống, giao diện COUI đồng bộ. */
@Composable
fun AppSearchCard(
    query: String,
    onQueryChange: (String) -> Unit,
    showSystem: Boolean,
    onShowSystemChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        // Ô tìm kiếm theo Skill COUI: InputField gốc dạng viên + nút Huỷ
        // khi đã ấn vào thanh tìm kiếm, đứng riêng như mẫu Coogle, không
        // nằm trong thẻ khung viền chữ nhật (Nguyễn báo v1.4.3).
        com.quicktoolbox.kt.guard.ui.components.AppSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = "Tìm ứng dụng…",
            modifier = Modifier.fillMaxWidth(),
        )
        Card(modifier = Modifier.padding(top = 12.dp)) {
            CardListGroup {
                item {
                    SwitchPreference(
                        title = "Hiện ứng dụng hệ thống",
                        summary = "Hiện cả app hệ thống trong danh sách chọn",
                        checked = showSystem,
                        onCheckedChange = onShowSystemChange,
                    )
                }
            }
        }
    }
}
