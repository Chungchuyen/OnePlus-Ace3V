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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kooritea.fcmfix.ui.data.ModuleConnection
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hide My Applist: chỉ ẩn danh sách ứng dụng. Cấu hình lưu RemotePreferences
 * nhóm "hide_applist" (cùng cơ chế FCMfix), system_server đọc lại sau tối đa
 * 2 giây, không cần khởi động lại; app đích đang chạy nên buộc dừng/mở lại.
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

    fun save(newEnabled: Boolean = enabled, newConfigs: Map<String, TargetConfig> = configs) {
        val service = (conn as? ModuleConnection.State.Bound)?.service ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val prefs = service.getRemotePreferences("hide_applist")
                val editor = prefs.edit()
                // Xoá khóa cấu hình cũ không còn dùng, ghi cấu hình từng app đích.
                prefs.all.keys.filter { it.startsWith("cfg:") }.forEach { editor.remove(it) }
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

    LaunchedEffect(conn) {
        val service = (conn as? ModuleConnection.State.Bound)?.service ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                val prefs = service.getRemotePreferences("hide_applist")
                enabled = prefs.getBoolean("enabled", false)
                val targets = prefs.getStringSet("targets", null).orEmpty()
                val loaded = targets.mapNotNull { pkg ->
                    val mode = prefs.getString("cfg:$pkg:mode", null) ?: return@mapNotNull null
                    pkg to TargetConfig(
                        white = mode == "white",
                        apps = prefs.getStringSet("cfg:$pkg:apps", null).orEmpty().toSet(),
                    )
                }.toMap()
                configs = if (loaded.isNotEmpty() || targets.isEmpty()) loaded else {
                    // Di trú cấu hình chung v1.4.0 sang từng app đích đã chọn.
                    val white = prefs.getString("mode", "black") == "white"
                    val hidden = prefs.getStringSet("hidden", null).orEmpty().toSet()
                    targets.associateWith { TargetConfig(white, hidden) }
                        .also { save(enabled, it) }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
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
        if (conn is ModuleConnection.State.Missing) {
            Text(
                "Module chưa hoạt động: bật OnePlus Ace3V trong LSPosed, tick phạm vi system rồi khởi động lại máy.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (editingPkg == null) {
            Text(
                "Bấm một app đích để chọn riêng danh sách đen/trắng cho app đó. Đổi cấu hình áp dụng sau vài giây; app đích đang chạy thì buộc dừng rồi mở lại.",
                fontSize = 12.5.sp, color = colors.textSecondary,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Bật ẩn danh sách ứng dụng", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Switch(checked = enabled, onCheckedChange = { enabled = it; save(newEnabled = it) })
            }
        } else {
            val cfg = configs[editingPkg] ?: TargetConfig(white = false, apps = emptySet())
            Text(
                if (cfg.white) "Danh sách trắng: app này chỉ thấy app được phép, chính nó và app hệ thống thiết yếu."
                else "Danh sách đen: app này thấy mọi app trừ app cần ẩn đã chọn.",
                fontSize = 12.5.sp, color = colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "Danh sách đen", true to "Danh sách trắng").forEach { (white, label) ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = if (cfg.white == white) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            val updated = configs + (editingPkg to cfg.copy(white = white))
                            configs = updated; save(newConfigs = updated)
                        },
                    ) {
                        Text(label, Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
                if (editingPkg in configs) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            val updated = configs - editingPkg
                            configs = updated; save(newConfigs = updated); editing = null
                        },
                    ) {
                        Text("Xoá cấu hình", Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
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
