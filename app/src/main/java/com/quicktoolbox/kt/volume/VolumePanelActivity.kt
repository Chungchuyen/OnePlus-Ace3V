package com.quicktoolbox.kt.volume

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.RootShell
import com.quicktoolbox.kt.UiPrefs
import com.quicktoolbox.kt.XposedServiceHub
import com.quicktoolbox.kt.guard.GuardActivity
import com.quicktoolbox.kt.guard.ui.components.AppButton
import com.quicktoolbox.kt.guard.ui.components.AppButtonKind
import com.quicktoolbox.kt.guard.ui.components.AquamorphicCard
import com.quicktoolbox.kt.guard.ui.components.CouiGlowHeader
import com.quicktoolbox.kt.guard.ui.components.CouiOverlayHost
import com.quicktoolbox.kt.guard.ui.components.GuideBasicComponent
import com.quicktoolbox.kt.guard.ui.components.GuideOverlayDropdownPreference
import com.quicktoolbox.kt.guard.ui.components.GuideSwitchPreference
import com.quicktoolbox.kt.guard.ui.components.HomeToMainButton
import com.quicktoolbox.kt.guard.ui.components.couiRecord
import com.quicktoolbox.kt.guard.ui.components.rememberCouiBackdrop
import com.quicktoolbox.kt.guard.ui.icons.rounded.GraphicEq
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.OneplusGuardTheme
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.Card as CouiCard
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.preference.SliderPreference
import kotlin.math.roundToInt

/**
 * Màn "Bảng âm lượng" trong Premium (v1.4.7): tùy biến bảng âm lượng
 * SystemUI. Giao diện theo Skill coui-app như toàn app: thẻ nhóm bo
 * 24dp + CardListGroup (divider gốc), hàng preference COUI gốc qua
 * wrapper Guide* (trạng thái/giá trị hiện sẵn trên hàng, hướng dẫn dài
 * ẩn sau icon i chọn lọc), hàng chọn ra menu thả xuống tại chỗ có dấu
 * tích, thanh trượt SliderPreference, nút AppButton, kính mờ đầu trang.
 * Nhánh Material 3 giữ cùng hàng/thẻ theo AquamorphicTheme.
 * Cấu hình ghi vào remote prefs nhóm volume_panel; hook trong SystemUI
 * đọc lại mỗi lần bảng hiện nên áp dụng ngay, không chạy nền.
 */
class VolumePanelActivity : ComponentActivity() {

    private var config by mutableStateOf(VolumePanelPrefs.Config())
    private var ready by mutableStateOf(false)
    private var scopeOk by mutableStateOf(false)
    private var prefs: SharedPreferences? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(UiPrefs.windowBackgroundColor(this))
        )
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_OPEN,
                R.anim.qt_enter_from_right,
                R.anim.qt_exit_to_left
            )
            overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_CLOSE,
                R.anim.qt_enter_from_left,
                R.anim.qt_exit_to_right
            )
        }
        XposedServiceHub.register(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(bound: XposedService) {
                runOnUiThread {
                    scopeOk = runCatching {
                        bound.scope.contains("com.android.systemui")
                    }.getOrDefault(false)
                    val p = runCatching {
                        bound.getRemotePreferences(VolumePanelPrefs.GROUP)
                    }.getOrNull()
                    prefs = p
                    if (p != null) {
                        config = VolumePanelPrefs.read(p)
                        ready = true
                    }
                }
            }

            override fun onServiceDied(died: XposedService) {
                runOnUiThread {
                    ready = false
                    prefs = null
                }
            }
        })

        setContent {
            val ui = remember { UiPrefs.read(this) }
            val systemDark = isSystemInDarkTheme()
            val dark = when (ui["theme"]) {
                "light" -> false
                "dark", "amoled" -> true
                else -> systemDark
            }
            SideEffect {
                val barStyle = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            OneplusGuardTheme(
                darkTheme = dark,
                amoledDark = ui["theme"] == "amoled",
                uiStyle = ui["style"],
                themeMode = ui["theme"],
                darkStyleChoice = ui.darkStyle
            ) {
                VolumePanelScreen(
                    config = config,
                    ready = ready,
                    scopeOk = scopeOk,
                    onSaveBool = { key, value -> saveBool(key, value) },
                    onSaveInt = { key, value -> saveInt(key, value) },
                    onRestartSystemUi = { restartSystemUi() },
                    onBack = { finishWithQtTransition() },
                )
            }
        }
    }

    private fun saveBool(key: String, value: Boolean) {
        val p = prefs
        if (p == null) {
            Toast.makeText(
                this,
                "Chưa lưu được: LSPosed chưa sẵn sàng, kiểm tra phạm vi SystemUI rồi thử lại.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        p.edit().putBoolean(key, value).apply()
        config = VolumePanelPrefs.read(p)
    }

    private fun saveInt(key: String, value: Int) {
        val p = prefs
        if (p == null) {
            Toast.makeText(
                this,
                "Chưa lưu được: LSPosed chưa sẵn sàng, kiểm tra phạm vi SystemUI rồi thử lại.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        p.edit().putInt(key, value).apply()
        config = VolumePanelPrefs.read(p)
    }

    private fun restartSystemUi() {
        Toast.makeText(this, "Đang khởi động lại SystemUI…", Toast.LENGTH_SHORT).show()
        Thread {
            val r = RootShell.run(
                "killall com.android.systemui 2>/dev/null || pkill -f com.android.systemui 2>/dev/null"
            )
            runOnUiThread {
                Toast.makeText(
                    this,
                    if (r.code == 0) "Đã khởi động lại SystemUI"
                    else "Không khởi động lại được SystemUI (cần quyền root)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }.start()
    }

    private fun finishWithQtTransition() {
        finish()
        GuardActivity.applyQtCloseTransition(this)
    }
}

@Composable
private fun VolumePanelScreen(
    config: VolumePanelPrefs.Config,
    ready: Boolean,
    scopeOk: Boolean,
    onSaveBool: (String, Boolean) -> Unit,
    onSaveInt: (String, Int) -> Unit,
    onRestartSystemUi: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = AquamorphicTheme.colors
    val backdrop = rememberCouiBackdrop()
    val headerScrollBehavior = COUIScrollBehavior()
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(84.dp) }
    val editable = ready
    val statusText = when {
        !ready -> "Chưa kết nối LSPosed: chưa đọc/ghi được cấu hình. " +
            "Mở LSPosed, bật module OnePlus Ace3V và tick phạm vi SystemUI, rồi quay lại màn này."
        !scopeOk -> "Đã kết nối LSPosed nhưng chưa tick phạm vi SystemUI. " +
            "Tick com.android.systemui trong LSPosed rồi khởi động lại SystemUI để bảng âm lượng nhận tùy biến."
        config.enabled -> "Đang hoạt động · phạm vi SystemUI đã tick. " +
            "Thay đổi áp dụng ngay lần hiện bảng âm lượng kế tiếp, không cần khởi động lại máy."
        else -> "Sẵn sàng · phạm vi SystemUI đã tick, công tắc tổng đang tắt. " +
            "Bật công tắc tổng để bảng âm lượng dùng các tùy biến bên dưới."
    }

    CouiOverlayHost(backdrop = backdrop) {
        Box(Modifier.fillMaxSize().background(colors.background)) {
            Column(
                Modifier.fillMaxSize()
                    .nestedScroll(headerScrollBehavior.nestedScrollConnection)
                    .couiRecord(backdrop)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = headerHeight + 6.dp, bottom = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Trạng thái hiện sẵn, không ẩn sau icon i.
                SectionTitle("Trạng thái")
                RowCard {
                    item {
                        GuideBasicComponent(
                            title = "Bảng âm lượng",
                            summary = statusText,
                            startAction = {
                                Icon(
                                    Icons.Rounded.GraphicEq, null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            bottomAction = {
                                AppButton(
                                    label = "Khởi động lại SystemUI",
                                    onClick = onRestartSystemUi,
                                    kind = AppButtonKind.SECONDARY,
                                    small = true,
                                )
                            },
                        )
                    }
                }

                SectionTitle("Tùy biến bảng")
                RowCard {
                    item {
                        GuideSwitchPreference(
                            checked = config.enabled,
                            onCheckedChange = { onSaveBool(VolumePanelPrefs.KEY_ENABLED, it) },
                            title = "Bật tùy biến bảng âm lượng",
                            summary = if (config.enabled) {
                                "Đang bật. Tắt đi thì lần hiện bảng kế tiếp bảng trở về nguyên trạng gốc của ColorOS, các giá trị bên dưới vẫn được giữ để bật lại sau."
                            } else {
                                "Đang tắt. Bật lên để đổi vị trí, độ dài, bo góc của bảng âm lượng và thêm nút tắt nhanh cạnh thanh."
                            },
                            enabled = editable,
                        )
                    }
                    item {
                        GuideOverlayDropdownPreference(
                            items = listOf("Bên trái", "Bên phải"),
                            selectedIndex = config.side,
                            title = "Vị trí bảng",
                            summary = if (config.side == 0) "Đang ở bên trái" else "Đang ở bên phải",
                            enabled = editable && config.enabled,
                            onSelectedIndexChange = { onSaveInt(VolumePanelPrefs.KEY_SIDE, it) },
                        )
                    }
                    item {
                        VolumeSliderRow(
                            label = "Vị trí dọc",
                            value = config.vertical,
                            valueLabel = when (config.vertical) {
                                50 -> "Giữa màn hình"
                                else -> "${config.vertical}%"
                            },
                            range = 0..100,
                            enabled = editable && config.enabled,
                        ) { onSaveInt(VolumePanelPrefs.KEY_VERTICAL, it) }
                    }
                    item {
                        VolumeSliderRow(
                            label = "Độ dài khi dọc màn hình",
                            value = config.lenPortrait,
                            valueLabel = "${config.lenPortrait}%",
                            range = 80..120,
                            enabled = editable && config.enabled,
                        ) { onSaveInt(VolumePanelPrefs.KEY_LEN_PORTRAIT, it) }
                    }
                    item {
                        VolumeSliderRow(
                            label = "Độ dài khi ngang màn hình",
                            value = config.lenLandscape,
                            valueLabel = "${config.lenLandscape}%",
                            range = 80..120,
                            enabled = editable && config.enabled,
                        ) { onSaveInt(VolumePanelPrefs.KEY_LEN_LANDSCAPE, it) }
                    }
                    item {
                        VolumeSliderRow(
                            label = "Bo góc bảng",
                            value = config.corner,
                            valueLabel = if (config.corner == 0) "Giữ bo gốc"
                            else "${config.corner} dp",
                            range = 0..48,
                            enabled = editable && config.enabled,
                        ) { onSaveInt(VolumePanelPrefs.KEY_CORNER, it) }
                    }
                    item {
                        GuideSwitchPreference(
                            checked = config.hideName,
                            onCheckedChange = { onSaveBool(VolumePanelPrefs.KEY_HIDE_NAME, it) },
                            title = "Ẩn tên âm lượng",
                            summary = if (config.hideName) {
                                "Đang ẩn tên. Chỉ ẩn dòng chữ tên loại âm lượng trên bảng, số phần trăm âm lượng vẫn hiện như cũ."
                            } else {
                                "Đang hiện tên. Bật lên để ẩn dòng chữ tên loại âm lượng, bảng gọn hơn, số phần trăm vẫn giữ."
                            },
                            enabled = editable && config.enabled,
                        )
                    }
                }

                SectionTitle("Nút tắt nhanh")
                RowCard {
                    item {
                        GuideSwitchPreference(
                            checked = config.quickButtons,
                            onCheckedChange = {
                                onSaveBool(VolumePanelPrefs.KEY_QUICK_BUTTONS, it)
                            },
                            title = "Nút cạnh thanh âm lượng",
                            summary = if (config.quickButtons) {
                                "Đang bật. Cạnh thanh âm lượng có một nút chuyển chế độ Chuông / Rung / Im lặng phía trên nút phụ đề, ấn để xoay vòng khi bảng đang hiện."
                            } else {
                                "Đang tắt. Bật lên để cạnh thanh âm lượng có một nút chuyển chế độ Chuông / Rung / Im lặng phía trên nút phụ đề, ấn để xoay vòng."
                            },
                            enabled = editable && config.enabled,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            CouiGlowHeader(
                backdrop = if (colors.isCoui) backdrop else null,
                scrollBehavior = headerScrollBehavior,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .then(
                        if (colors.isCoui) Modifier
                        else Modifier.background(colors.background)
                    )
                    .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (colors.isCoui) colors.cardSurface
                        else androidx.compose.ui.graphics.Color.Transparent,
                        border = if (colors.isCoui) {
                            BorderStroke(1.dp, colors.cardBorder)
                        } else null,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onBack() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Quay lại",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = "Bảng âm lượng",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.weight(1f))
                    HomeToMainButton(tint = colors.textPrimary)
                }
            }
        }
    }
}

/** Tiêu đề nhóm: PreferenceCategory gốc COUI, nhánh M3 chữ nhóm chung. */
@Composable
private fun SectionTitle(text: String) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        PreferenceCategory(
            title = text,
            marginStartType = PreferenceCategoryMarginStartType.Small,
        )
    } else {
        Text(
            text,
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 16.dp, bottom = 8.dp),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
        )
    }
}

/**
 * Thẻ hàng theo Skill COUI: Card bo 24dp + CardListGroup (divider gốc,
 * không kẻ tay), lề trang 16dp do cột chứa đảm nhiệm, khoảng dưới thẻ
 * 16dp. Nhánh M3 dùng thẻ chung AquamorphicCard, hàng vẫn qua wrapper
 * Guide* như các màn Guard/Fluid.
 */
@Composable
private fun RowCard(content: io.github.suqi8.coui.kmp.basic.CardListGroupScope.() -> Unit) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        CouiCard(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            cornerRadius = 24.dp,
        ) {
            CardListGroup(content = content)
        }
    } else {
        AquamorphicCard(modifier = Modifier.padding(bottom = 16.dp)) {
            Column {
                // Nhánh M3 không có CardListGroup: dựng lại các hàng bằng
                // cùng nội dung item qua CardListGroup của thư viện vẫn
                // giữ divider/bo góc đồng bộ hai kiểu giao diện.
                CardListGroup(content = content)
            }
        }
    }
}

/** Hàng thanh trượt: SliderPreference gốc COUI, M3 giữ Slider chung. */
@Composable
private fun VolumeSliderRow(
    label: String,
    value: Int,
    valueLabel: String,
    range: IntRange,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        SliderPreference(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(range.first, range.last)) },
            title = label,
            valueText = valueLabel,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            enabled = enabled,
            insideMargin = io.github.suqi8.coui.kmp.basic.BasicComponentDefaults.InsideMargin,
        )
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                color = if (enabled) colors.textPrimary else colors.textSecondary
            )
            Text(
                text = valueLabel,
                fontSize = 14.sp,
                color = colors.textSecondary
            )
        }
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(range.first, range.last)) },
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
