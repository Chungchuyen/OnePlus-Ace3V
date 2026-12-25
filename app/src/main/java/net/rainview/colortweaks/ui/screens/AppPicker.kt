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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.theme.COUITheme
import java.text.Normalizer

/** Một ứng dụng trong danh sách chọn app dùng chung cho các mục ColorTweaks. */
data class PickedApp(val label: String, val pkg: String, val system: Boolean)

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
    return result.sortedBy { it.label.lowercase() }
}

private fun fold(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('đ', 'd')

/** Lọc theo tên/gói, không phân biệt dấu; app đã chọn đưa lên đầu. */
fun filterPickedApps(
    apps: List<PickedApp>,
    query: String,
    selected: Set<String>,
): List<PickedApp> {
    val q = fold(query.trim())
    val filtered = if (q.isEmpty()) {
        apps
    } else {
        apps.filter { fold(it.label).contains(q) || it.pkg.lowercase().contains(q) }
    }
    return filtered.sortedWith(
        compareByDescending<PickedApp> { it.pkg in selected }
            .thenBy { it.label.lowercase() },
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
    Card(modifier = modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Y hệt ô tìm ứng dụng ở tab sao lưu app: thanh tròn nền secondaryContainer,
            // chữ 15sp rõ màu, không khung viền.
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = TextStyle(color = COUITheme.colorScheme.labelPrimary, fontSize = 15.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                cursorBrush = SolidColor(COUITheme.colorScheme.primary),
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(99.dp))
                            .background(COUITheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Search, null,
                            tint = COUITheme.colorScheme.labelSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    "Tìm ứng dụng…", fontSize = 15.sp,
                                    color = COUITheme.colorScheme.labelSecondary, maxLines = 1,
                                )
                            }
                            inner()
                        }
                        if (query.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close, "Xoá tìm kiếm",
                                tint = COUITheme.colorScheme.labelSecondary,
                                modifier = Modifier.size(20.dp).clickable { onQueryChange("") },
                            )
                        }
                    }
                },
            )
        }
        SwitchPreference(
            title = "Hiện ứng dụng hệ thống",
            summary = "Hiện cả app hệ thống trong danh sách chọn",
            checked = showSystem,
            onCheckedChange = onShowSystemChange,
        )
    }
}
