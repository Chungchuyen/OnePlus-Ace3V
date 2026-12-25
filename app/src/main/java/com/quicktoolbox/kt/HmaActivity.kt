package com.quicktoolbox.kt

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.isSystemInDarkTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope

/** Màn Hide My Applist trong Premium: trạng thái + cài/xoá/mở app quản lý HMA-OSS. */
class HmaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { HmaScreen() }
            }
        }
    }
}

@Composable
private fun HmaScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<HmaManager.Status?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            status = withContext(Dispatchers.IO) { HmaManager.status(ctx) }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Hide My Applist", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "Ẩn danh sách ứng dụng khỏi app đích (ví dụ app ngân hàng không thấy " +
                "app root/LSPosed), qua module Zygisk HMA-OSS ${HmaManager.BUNDLED_VERSION} " +
                "chính thức (frknkrc44, AGPL-3.0) đóng gói kèm.",
            color = Color(0xFFBBBBBB),
        )
        Surface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF111111),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Trạng thái", fontWeight = FontWeight.SemiBold)
                Text(status?.summary ?: "Đang kiểm tra…", color = Color(0xFFBBBBBB))
            }
        }
        Text(
            "Yêu cầu Zygisk: KernelSU cần cài ZygiskNext hoặc ReZygisk trước, " +
                "chỉ bật một bản Zygisk. Cài module xong phải khởi động lại máy. " +
                "Mặc định không ẩn app nào; bạn tự cấu hình trong app quản lý " +
                "HMA-OSS (chọn app đích, chọn app cần ẩn, có tìm kiếm và hiện app hệ thống).",
            color = Color(0xFFBBBBBB),
        )
        Button(
            onClick = {
                busy = true
                scope.launch {
                    val (ok, msg) = withContext(Dispatchers.IO) { HmaManager.install(ctx) }
                    busy = false
                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    if (ok) refresh()
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(
                when {
                    busy -> "Đang cài…"
                    status?.moduleInstalled == true -> "Cài lại / cập nhật module"
                    else -> "Cài module HMA-OSS"
                }
            )
        }
        OutlinedButton(
            onClick = {
                if (!HmaManager.openManager(ctx)) {
                    Toast.makeText(
                        ctx,
                        "Chưa có app quản lý HMA-OSS, hãy cài module trước rồi khởi động lại máy",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Mở app quản lý HMA-OSS") }
        OutlinedButton(
            onClick = {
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
                    refresh()
                }
            },
            enabled = !busy && status?.moduleInstalled == true,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Xoá module") }
        Spacer(Modifier.height(8.dp))
        Text(
            "Nguồn: github.com/frknkrc44/HMA-OSS — giấy phép AGPL-3.0, " +
                "xem HMA-OSS-LICENSE.txt trong repo OnePlus-Ace3V.",
            color = Color(0xFF888888),
            fontSize = 13.sp,
        )
    }
}
