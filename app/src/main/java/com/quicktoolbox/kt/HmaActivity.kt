package com.quicktoolbox.kt

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kooritea.fcmfix.ui.data.ModuleConnection
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hide My Applist đầy đủ qua module Zygisk HMA-OSS oss-179 đóng gói kèm
 * (xem HmaManager). Màn này giữ cấu hình đen/trắng từng app đích ngay trong
 * app: lưu RemotePreferences nhóm "hide_applist" để hiển thị và đồng bộ
 * sang config.json của HMA-OSS qua root (service tự đọc lại khi file đổi,
 * không cần khởi động lại; app đích đang chạy nên buộc dừng/mở lại).
 * Preset/settings template nâng cao cấu hình trong app quản lý HMA-OSS.
 */
class HmaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ModuleConnection.start()
        setContent {
            val ui = UiPrefs.read(this)
            val systemDark = isSystemInDarkTheme()
            val dark = when (ui["theme"]) {
                "light" -> false
                "dark", "amoled" -> true
                else -> systemDark
            }
            OneplusGuardTheme(
                darkTheme = dark,
                amoledDark = ui["theme"] == "amoled",
                uiStyle = ui["style"],
                accent = ui["accent"]
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    HmaScreen()
                }
            }
        }
    }
}

private data class HmaApp(val label: String, val pkg: String, val system: Boolean)

/** Cấu hình riêng của một app đích: trắng = chỉ thấy app được phép. */
private data class TargetConfig(val white: Boolean, val apps: Set<String>)

/** Nút nhỏ gọn một hàng, chữ không xuống dòng (Nguyễn chốt 2026-12-25). */
@Composable
private fun SmallChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.clickable(enabled = enabled) { onClick() },
    ) {
        Text(
            text,
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            textAlign = TextAlign.Center,
            fontSize = 12.5.sp,
            maxLines = 1,
            softWrap = false,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun HmaScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val conn by ModuleConnection.state.collectAsState()
    var enabled by remember { mutableStateOf(false) }
    var configs by remember { mutableStateOf<Map<String, TargetConfig>>(emptyMap()) }
    var apps by remember { mutableStateOf<List<HmaApp>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<HmaManager.Status?>(null) }
    var busy by remember { mutableStateOf(false) }
    var syncMsg by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var syncJob by remember { mutableStateOf<Job?>(null) }

    fun refreshStatus() {
        scope.launch { status = withContext(Dispatchers.IO) { HmaManager.status(ctx) } }
    }

    fun save(
        newEnabled: Boolean = enabled,
        newConfigs: Map<String, TargetConfig> = configs,
        removed: Set<String> = emptySet(),
    ) {
        val service = (conn as? ModuleConnection.State.Bound)?.service
        if (service != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val prefs = service.getRemotePreferences("hide_applist")
                    val editor = prefs.edit()
                    // Xoá khóa cấu hình cũ không còn dùng, ghi cấu hình từng app đích.
                    prefs.all.keys.filter { it.startsWith("cfg:") }.forEach { editor.remove(it) }
                    removed.forEach { editor.remove("stash:$it") }
                    editor.putBoolean("enabled", newEnabled)
                        .putStringSet("targets", HashSet(newConfigs.keys))
                    newConfigs.forEach { (pkg, cfg) ->
                        editor.putString("cfg:$pkg:mode", if (cfg.white) "white" else "black")
                            .putStringSet("cfg:$pkg:apps", HashSet(cfg.apps))
                    }
                    editor.commit()
                }.onFailure {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(ctx, "Không lưu được cấu hình: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        // Đồng bộ sang HMA-OSS, gộp các lần bấm liên tiếp thành một lần ghi.
        syncJob?.cancel()
        syncJob = scope.launch {
            delay(600)
            val result = withContext(Dispatchers.IO) {
                val prefs = service?.let {
                    runCatching { it.getRemotePreferences("hide_applist") }.getOrNull()
                }
                if (!newEnabled && prefs != null) {
                    // Giữ field nâng cao (preset/template) để bật lại không mất.
                    val stash = HmaManager.readScopeJson()
                    val editor = prefs.edit()
                    newConfigs.keys.forEach { pkg ->
                        stash[pkg]?.let { editor.putString("stash:$pkg", it) }
                    }
                    editor.commit()
                }
                val stash = newConfigs.keys.mapNotNull { pkg ->
                    prefs?.getString("stash:$pkg", null)?.let { pkg to it }
                }.toMap()
                HmaManager.syncRules(
                    rules = newConfigs.mapValues { (_, cfg) ->
                        HmaManager.AppRule(white = cfg.white, apps = cfg.apps)
                    },
                    enabled = newEnabled,
                    removed = removed,
                    stash = stash,
                )
            }
            syncMsg = result.message
        }
    }

    LaunchedEffect(conn) {
        if (loaded) return@LaunchedEffect
        val service = (conn as? ModuleConnection.State.Bound)?.service
        if (service == null && conn !is ModuleConnection.State.Missing) return@LaunchedEffect
        loaded = true
        withContext(Dispatchers.IO) {
            var localEnabled = false
            var local = emptyMap<String, TargetConfig>()
            if (service != null) {
                runCatching {
                    val prefs = service.getRemotePreferences("hide_applist")
                    localEnabled = prefs.getBoolean("enabled", false)
                    val targets = prefs.getStringSet("targets", null).orEmpty()
                    val loadedConfigs = targets.mapNotNull { pkg ->
                        val mode = prefs.getString("cfg:$pkg:mode", null) ?: return@mapNotNull null
                        pkg to TargetConfig(
                            white = mode == "white",
                            apps = prefs.getStringSet("cfg:$pkg:apps", null).orEmpty().toSet(),
                        )
                    }.toMap()
                    local = if (loadedConfigs.isNotEmpty() || targets.isEmpty()) loadedConfigs else {
                        // Di trú cấu hình chung v1.4.0 sang từng app đích đã chọn.
                        val white = prefs.getString("mode", "black") == "white"
                        val hidden = prefs.getStringSet("hidden", null).orEmpty().toSet()
                        targets.associateWith { TargetConfig(white, hidden) }
                    }
                }
            }
            // Cấu hình đang chạy trong HMA-OSS thắng bản hiển thị trong app
            // (kể cả app đích đã cấu hình bằng app quản lý HMA-OSS).
            val hmaRules = HmaManager.readRules()
            if (hmaRules != null && (localEnabled || service == null)) {
                if (service == null && hmaRules.isNotEmpty()) localEnabled = true
                local = local + hmaRules.mapValues { (_, rule) ->
                    TargetConfig(white = rule.white, apps = rule.apps)
                }
            }
            enabled = localEnabled
            configs = local
            // Tự đồng bộ cấu hình cũ (bản gọn) sang HMA-OSS khi mở màn này.
            if (localEnabled && local.isNotEmpty()) {
                withContext(Dispatchers.Main) { save(localEnabled, local) }
            }
        }
    }
    LaunchedEffect(Unit) {
        refreshStatus()
        apps = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            pm.getInstalledApplications(0)
                .filter { it.packageName != ctx.packageName }
                .map {
                    HmaApp(
                        label = it.loadLabel(pm).toString(),
                        pkg = it.packageName,
                        system = it.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                    )
                }
                .sortedBy { it.label.lowercase() }
        }
    }

    val colors = AquamorphicTheme.colors
    val editingPkg = editing
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (editingPkg != null) editing = null
                else (ctx as? android.app.Activity)?.finish()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại", tint = colors.textPrimary)
            }
            Text(
                if (editingPkg == null) "Hide My Applist"
                else apps.firstOrNull { it.pkg == editingPkg }?.label ?: editingPkg,
                fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary,
            )
        }
        if (editingPkg == null) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Column(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Module HMA-OSS ${HmaManager.BUNDLED_VERSION}: ${status?.summary ?: "đang kiểm tra…"}",
                        fontSize = 12.5.sp, color = colors.textSecondary,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SmallChip(
                            if (busy) "Đang xử lý…" else if (status?.moduleInstalled == true) "Cập nhật module" else "Cài module",
                            selected = false, enabled = !busy, modifier = Modifier.weight(1f),
                        ) {
                            busy = true
                            scope.launch {
                                val (ok, msg) = withContext(Dispatchers.IO) { HmaManager.install(ctx) }
                                busy = false
                                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                                if (ok) refreshStatus()
                            }
                        }
                        SmallChip(
                            "App quản lý", selected = false, modifier = Modifier.weight(1f),
                        ) {
                            if (!HmaManager.openManager(ctx)) {
                                Toast.makeText(
                                    ctx,
                                    "Chưa có app quản lý HMA-OSS, hãy cài module trước rồi khởi động lại máy",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                        SmallChip(
                            "Xoá module", selected = false,
                            enabled = !busy && status?.moduleInstalled == true,
                            modifier = Modifier.weight(1f),
                        ) {
                            busy = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { HmaManager.remove() }
                                busy = false
                                Toast.makeText(
                                    ctx,
                                    if (ok) "Đã đánh dấu xoá, khởi động lại máy để gỡ hẳn"
                                    else "Xoá thất bại",
                                    Toast.LENGTH_LONG,
                                ).show()
                                refreshStatus()
                            }
                        }
                    }
                }
            }
            Text(
                "Cần Zygisk: KernelSU cài ZygiskNext hoặc ReZygisk, chỉ một bản. " +
                    "Cài module xong khởi động lại máy, cấu hình xong buộc dừng app đích rồi mở lại. " +
                    "Preset và cài đặt nâng cao nằm trong app quản lý HMA-OSS.",
                fontSize = 12.5.sp, color = colors.textSecondary,
            )
            syncMsg?.let {
                Text(it, fontSize = 12.5.sp, color = colors.textSecondary)
            }
            Text(
                "Bấm một app đích để chọn riêng danh sách đen/trắng cho app đó.",
                fontSize = 12.5.sp, color = colors.textSecondary,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Bật ẩn danh sách ứng dụng", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Switch(checked = enabled, onCheckedChange = { enabled = it; save(newEnabled = it) })
            }
        } else {
            val cfg = configs[editingPkg] ?: TargetConfig(white = false, apps = emptySet())
            Text(
                if (cfg.white) "Danh sách trắng: app này chỉ thấy app được phép, chính nó và app hệ thống."
                else "Danh sách đen: app này thấy mọi app trừ app cần ẩn đã chọn.",
                fontSize = 12.5.sp, color = colors.textSecondary,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SmallChip(
                    "Danh sách đen", selected = !cfg.white, modifier = Modifier.weight(1f),
                ) {
                    val updated = configs + (editingPkg to cfg.copy(white = false))
                    configs = updated; save(newConfigs = updated)
                }
                SmallChip(
                    "Danh sách trắng", selected = cfg.white, modifier = Modifier.weight(1f),
                ) {
                    val updated = configs + (editingPkg to cfg.copy(white = true))
                    configs = updated; save(newConfigs = updated)
                }
                if (editingPkg in configs) {
                    SmallChip(
                        "Xoá cấu hình", selected = false, modifier = Modifier.weight(1f),
                    ) {
                        val updated = configs - editingPkg
                        configs = updated
                        save(newConfigs = updated, removed = setOf(editingPkg))
                        editing = null
                    }
                }
            }
            Text(
                (if (cfg.white) "App được phép" else "App cần ẩn") + " (${cfg.apps.size})",
                fontWeight = FontWeight.SemiBold,
            )
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text("Tìm ứng dụng") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Hiện ứng dụng hệ thống", Modifier.weight(1f))
            Switch(checked = showSystem, onCheckedChange = { showSystem = it })
        }
        val cfg = editingPkg?.let { configs[it] }
        val visible = apps.filter { app ->
            app.pkg != editingPkg &&
                (showSystem || !app.system || app.pkg in configs || (cfg != null && app.pkg in cfg.apps)) &&
                (query.isBlank() || app.label.contains(query, true) || app.pkg.contains(query, true))
        }.sortedWith(
            compareByDescending<HmaApp> { app ->
                if (editingPkg == null) app.pkg in configs else cfg != null && app.pkg in cfg.apps
            }.thenBy { it.label.lowercase() }
        )
        LazyColumn(Modifier.weight(1f)) {
            items(visible, key = { it.pkg }) { app ->
                if (editingPkg == null) {
                    val targetCfg = configs[app.pkg]
                    Row(
                        Modifier.fillMaxWidth().clickable { query = ""; editing = app.pkg }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(app.label, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(app.pkg, fontSize = 12.sp, color = colors.textSecondary)
                        }
                        Text(
                            when {
                                targetCfg == null -> "Chưa cấu hình"
                                targetCfg.white -> "Trắng · ${targetCfg.apps.size} app"
                                else -> "Đen · ${targetCfg.apps.size} app"
                            },
                            fontSize = 12.5.sp, color = colors.textSecondary,
                        )
                    }
                } else {
                    val current = cfg ?: TargetConfig(white = false, apps = emptySet())
                    val checked = app.pkg in current.apps
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            val newApps = if (checked) current.apps - app.pkg else current.apps + app.pkg
                            val updated = configs + (editingPkg to current.copy(apps = newApps))
                            configs = updated; save(newConfigs = updated)
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked, onCheckedChange = null,
                            colors = CheckboxDefaults.colors(checkedColor = colors.primary)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.label, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(app.pkg, fontSize = 12.sp, color = colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
