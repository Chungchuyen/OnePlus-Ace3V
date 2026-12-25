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

@Composable
private fun HmaScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val conn by ModuleConnection.state.collectAsState()
    var enabled by remember { mutableStateOf(false) }
    var targets by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hidden by remember { mutableStateOf<Set<String>>(emptySet()) }
    var apps by remember { mutableStateOf<List<HmaApp>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }
    var whitelist by remember { mutableStateOf(false) }

    fun save() {
        val service = (conn as? ModuleConnection.State.Bound)?.service ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                service.getRemotePreferences("hide_applist").edit()
                    .putBoolean("enabled", enabled)
                    .putStringSet("targets", HashSet(targets))
                    .putStringSet("hidden", HashSet(hidden))
                    .putString("mode", if (whitelist) "white" else "black")
                    .commit()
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
                targets = prefs.getStringSet("targets", null).orEmpty().toSet()
                hidden = prefs.getStringSet("hidden", null).orEmpty().toSet()
                whitelist = prefs.getString("mode", "black") == "white"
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

    val selected = if (tab == 0) targets else hidden
    val visible = apps.filter {
        (showSystem || !it.system || it.pkg in selected) &&
            (query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true))
    }

    val colors = AquamorphicTheme.colors
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { (ctx as? android.app.Activity)?.finish() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại", tint = colors.textPrimary)
            }
            Text("Hide My Applist", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
        }
        Text(
            "Ẩn ứng dụng khỏi app đích. Đổi cấu hình áp dụng sau vài giây; app đích đang chạy thì buộc dừng rồi mở lại.",
            fontSize = 12.5.sp, color = colors.textSecondary,
        )
        if (conn is ModuleConnection.State.Missing) {
            Text(
                "Module chưa hoạt động: bật OnePlus Ace3V trong LSPosed, tick phạm vi system rồi khởi động lại máy.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Bật ẩn danh sách ứng dụng", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Switch(checked = enabled, onCheckedChange = { enabled = it; save() })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "Danh sách đen", true to "Danh sách trắng").forEach { (white, label) ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = if (whitelist == white) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { whitelist = white; save() },
                ) {
                    Text(label, Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
        Text(
            if (whitelist) "App đích chỉ thấy app được phép, chính nó và app hệ thống thiết yếu."
            else "App đích thấy mọi app trừ app cần ẩn đã chọn.",
            fontSize = 12.5.sp, color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("App đích (${targets.size})", (if (whitelist) "App được phép" else "App cần ẩn") + " (${hidden.size})").forEachIndexed { i, label ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = if (tab == i) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { tab = i },
                ) {
                    Text(label, Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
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
        LazyColumn(Modifier.weight(1f)) {
            items(visible, key = { it.pkg }) { app ->
                val checked = app.pkg in selected
                Row(
                    Modifier.fillMaxWidth().clickable {
                        if (tab == 0) targets = if (checked) targets - app.pkg else targets + app.pkg
                        else hidden = if (checked) hidden - app.pkg else hidden + app.pkg
                        save()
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
