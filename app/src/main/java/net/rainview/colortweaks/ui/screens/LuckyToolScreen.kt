package net.rainview.colortweaks.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import io.github.suqi8.coui.kmp.basic.Text as CouiText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch
import com.quicktoolbox.kt.R
import net.rainview.colortweaks.config.PrefKeys
import net.rainview.colortweaks.config.XposedBridgeState
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import net.rainview.colortweaks.ui.CouiPage
import com.quicktoolbox.kt.guard.ui.components.AppDialog

private data class LtSwitch(
    val key: String,
    val titleRes: Int,
    val summaryRes: Int = 0,
    val defaultValue: Boolean = false,
)

private data class LtGroup(
    val titleRes: Int,
    val switches: List<LtSwitch>,
)

/** Tiến trình đích của từng nhóm LuckyTool, để ghi rõ cần khởi động lại gì. */
private fun ltRestartNote(titleRes: Int): String = when (titleRes) {
    R.string.ct_lt_group_statusbar ->
        "Chạy trong SystemUI: đổi công tắc mà chưa thấy tác dụng (kể cả khi tắt) thì khởi động lại SystemUI."
    R.string.ct_lt_group_settings ->
        "Chạy trong Cài đặt và trình cài đặt hệ thống: chưa thấy tác dụng thì buộc dừng rồi mở lại Cài đặt."
    R.string.ct_lt_group_launcher ->
        "Chạy trong Launcher: đổi công tắc mà chưa thấy tác dụng (kể cả khi tắt) thì khởi động lại Launcher."
    else ->
        "Chụp màn hình bảo mật chạy trong system_server, áp dụng ngay theo công tắc; " +
            "chụp dài và giới hạn thông báo chạy trong app tương ứng, chưa thấy tác dụng " +
            "thì buộc dừng rồi mở lại app đó."
}

/**
 * Mục "LuckyTool" trong ColorTweaks: chỉ các tính năng người dùng đang dùng
 * trong LuckyTool-Reborn (GPL-3.0), viết gọn lại, mặc định tắt toàn bộ.
 * Switch COUI gốc của ColorTweaks, màu theo chủ đề/accent của app.
 */
@Composable
fun LuckyToolScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // Chỉ-đọc khi service chưa bind: đọc hiển thị từ file local (cùng
    // backing store với remote prefs). Mọi đường ghi vẫn qua
    // XposedBridgeState.remotePrefs (saveBool) và đã chặn khi null —
    // không bao giờ ghi qua object prefs này.
    val prefs = XposedBridgeState.remotePrefs
        ?: context.getSharedPreferences(PrefKeys.REMOTE_PREFS_NAME, Context.MODE_PRIVATE)
    val serviceBound = XposedBridgeState.isServiceBound
    val unavailableMsg = stringResource(R.string.ct_prefs_unavailable)
    val readonlyMsg = stringResource(R.string.prefs_readonly_reboot)

    val groups = remember {
        listOf(
            LtGroup(
                R.string.ct_lt_group_statusbar,
                listOf(
                    LtSwitch("lt_clock", R.string.ct_lt_clock_title, R.string.ct_lt_clock_summary),
                    LtSwitch("lt_network_bold", R.string.ct_lt_network_bold_title),
                    LtSwitch("lt_cc_clock_second", R.string.ct_lt_cc_second_title),
                    LtSwitch("lt_cc_progress_percent", R.string.ct_lt_cc_percent_title),
                    LtSwitch("lt_ringer_tile", R.string.ct_lt_ringer_title),
                    LtSwitch("lt_rotate_button", R.string.ct_lt_rotate_title),
                    LtSwitch(
                        "lt_high_volume_warning", R.string.ct_lt_high_volume_title,
                        R.string.ct_lt_high_volume_summary,
                    ),
                ),
            ),
            LtGroup(
                R.string.ct_lt_group_settings,
                listOf(
                    LtSwitch("lt_disable_system_apps", R.string.ct_lt_disable_system_title),
                    LtSwitch("lt_unlock_restricted", R.string.ct_lt_unlock_restricted_title),
                    LtSwitch("lt_custom_language", R.string.ct_lt_custom_language_title),
                    LtSwitch(
                        "lt_settings_extra_entries", R.string.ct_lt_extra_entries_title,
                        R.string.ct_lt_extra_entries_summary,
                    ),
                    LtSwitch(
                        "lt_app_details", R.string.ct_lt_app_details_title,
                        R.string.ct_lt_app_details_summary,
                    ),
                    LtSwitch("lt_copy_details", R.string.ct_lt_copy_title),
                    LtSwitch("lt_clone_jump", R.string.ct_lt_clone_title),
                    LtSwitch("lt_market_jump", R.string.ct_lt_market_title),
                    LtSwitch(
                        "lt_apk_info", R.string.ct_lt_apk_info_title,
                        R.string.ct_lt_apk_info_summary,
                    ),
                ),
            ),
            LtGroup(
                R.string.ct_lt_group_launcher,
                listOf(
                    LtSwitch("lt_long_press_menu", R.string.ct_lt_long_press_title),
                    LtSwitch(
                        "lt_badges", R.string.ct_lt_badges_title,
                        R.string.ct_lt_badges_summary,
                    ),
                    LtSwitch("lt_volume_percent", R.string.ct_lt_volume_percent_title),
                    LtSwitch("lt_headphone_warning", R.string.ct_lt_headphone_title),
                ),
            ),
            LtGroup(
                R.string.ct_lt_group_screenshot,
                listOf(
                    LtSwitch(
                        "lt_flag_secure", R.string.ct_lt_flag_secure_title,
                        R.string.ct_lt_flag_secure_summary,
                    ),
                    LtSwitch("lt_long_screenshot", R.string.ct_lt_long_screenshot_title),
                    LtSwitch(
                        "lt_notification_limit", R.string.ct_lt_notification_limit_title,
                    ),
                ),
            ),
        )
    }

    val states = remember {
        mutableStateMapOf<String, Boolean>().apply {
            groups.forEach { group ->
                group.switches.forEach { item ->
                    put(item.key, prefs?.getBoolean(item.key, item.defaultValue)
                        ?: item.defaultValue)
                }
            }
        }
    }

    var showClockScreen by remember { mutableStateOf(false) }
    var clockFormat by remember {
        mutableStateOf(prefs?.getString("lt_clock_format", "HH:mm\nEEEEE d/M")
            ?: "HH:mm\nEEEEE d/M")
    }

    fun saveBool(key: String, value: Boolean) {
        val current = XposedBridgeState.remotePrefs
        if (current == null) {
            scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
            return
        }
        current.edit().putBoolean(key, value).apply()
        states[key] = value
    }

    CouiPage(
        title = stringResource(R.string.ct_lt_name),
        modifier = modifier,
        subtitle = stringResource(R.string.ct_lt_restart_hint),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) {
        if (!serviceBound) {
            item(key = "service_notice") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                ) {
                    CardListGroup {
                        item {
                            BasicComponent(
                                title = stringResource(R.string.ct_home_status_inactive),
                                summary = "$unavailableMsg\n$readonlyMsg",
                            )
                        }
                    }
                }
            }
        }

        groups.forEach { group ->
            item(key = "group_${group.titleRes}") {
                PreferenceCategory(
                    title = stringResource(group.titleRes),
                    marginStartType = PreferenceCategoryMarginStartType.Small,
                )
            }
            item(key = "card_${group.titleRes}") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                ) {
                    // Skill COUI mục 3-4: Card + CardListGroup, hàng
                    // preference gốc tự nhận vị trí đầu/giữa/cuối,
                    // divider và bo góc do thư viện vẽ. Trước đây Card
                    // trần lề 12dp, hàng xếp trực tiếp không nhóm nên
                    // list item chưa đúng Skill (Nguyễn báo v1.6.1).
                    CardListGroup {
                        item {
                            BasicComponent(
                                title = "Lưu ý khởi động lại",
                                summary = ltRestartNote(group.titleRes),
                            )
                        }
                        group.switches.forEach { item ->
                            item {
                                SwitchPreference(
                                    title = stringResource(item.titleRes),
                                    summary = if (item.summaryRes != 0) {
                                        stringResource(item.summaryRes)
                                    } else {
                                        ""
                                    },
                                    checked = states[item.key] ?: item.defaultValue,
                                    enabled = serviceBound,
                                    onCheckedChange = { saveBool(item.key, it) },
                                )
                            }
                            if (item.key == "lt_clock") {
                                item {
                                    ArrowPreference(
                                        title = stringResource(R.string.ct_lt_clock_format),
                                        summary = clockFormat.replace("\n", " / "),
                                        enabled = serviceBound,
                                        onClick = { showClockScreen = true },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClockScreen) {
        ClockScreen(
            onBack = { showClockScreen = false },
            onFormatSaved = { clockFormat = it },
            onUnavailable = {
                scope.launch { snackbarHostState.showSnackbar(unavailableMsg) }
            },
        )
    }
}

/**
 * Màn "Thanh trạng thái đồng hồ" theo đúng app LuckyTool gốc: chế độ,
 * định dạng, canh lề, slider cỡ chữ/chiều rộng tối thiểu và khoảng đệm
 * tùy chỉnh. Giá trị đặt sẵn đúng cấu hình người dùng đang dùng; mọi thay
 * đổi ghi ngay vào remote prefs (key lt_clock_*).
 */
@Composable
private fun ClockScreen(
    onBack: () -> Unit,
    onFormatSaved: (String) -> Unit,
    onUnavailable: () -> Unit,
) {
    val context = LocalContext.current
    // Chỉ-đọc khi service chưa bind: đọc hiển thị từ file local (cùng
    // backing store với remote prefs). Mọi đường ghi (saveInt/saveBool/
    // onSaved của dialog) vẫn qua XposedBridgeState.remotePrefs và đã
    // chặn khi null — không bao giờ ghi qua object prefs này.
    val prefs = XposedBridgeState.remotePrefs
        ?: context.getSharedPreferences(PrefKeys.REMOTE_PREFS_NAME, Context.MODE_PRIVATE)
    val serviceBound = XposedBridgeState.isServiceBound
    val readonlyMsg = stringResource(R.string.prefs_readonly_reboot)
    var mode by remember { mutableStateOf(prefs?.getInt("lt_clock_mode", 1) ?: 1) }
    var format by remember {
        mutableStateOf(prefs?.getString("lt_clock_format", "HH:mm\nEEEEE d/M") ?: "HH:mm\nEEEEE d/M")
    }
    var align by remember { mutableStateOf(prefs?.getInt("lt_clock_align", 1) ?: 1) }
    var fontSize by remember { mutableStateOf(prefs?.getInt("lt_clock_fontsize", 10) ?: 10) }
    var fontSizeLine1 by remember {
        mutableStateOf(prefs?.getInt("lt_clock_fontsize_line1", 0) ?: 0)
    }
    var fontSizeLine2 by remember {
        mutableStateOf(prefs?.getInt("lt_clock_fontsize_line2", 0) ?: 0)
    }
    var minWidth by remember { mutableStateOf(prefs?.getInt("lt_clock_min_width", 14) ?: 14) }
    var customPadding by remember {
        mutableStateOf(prefs?.getBoolean("lt_clock_custom_padding", true) ?: true)
    }
    var padTop by remember { mutableStateOf(prefs?.getInt("lt_clock_pad_top", 0) ?: 0) }
    var padBottom by remember { mutableStateOf(prefs?.getInt("lt_clock_pad_bottom", 0) ?: 0) }
    var padLeft by remember { mutableStateOf(prefs?.getInt("lt_clock_pad_left", -3) ?: -3) }
    var padRight by remember { mutableStateOf(prefs?.getInt("lt_clock_pad_right", 0) ?: 0) }
    var bold by remember { mutableStateOf(prefs?.getBoolean("lt_clock_bold", true) ?: true) }
    var userTypeface by remember {
        mutableStateOf(prefs?.getBoolean("lt_clock_user_typeface", true) ?: true)
    }
    var showFormatDialog by remember { mutableStateOf(false) }

    fun saveInt(key: String, value: Int) {
        val current = XposedBridgeState.remotePrefs
        if (current == null) { onUnavailable(); return }
        current.edit().putInt(key, value).apply()
    }
    fun saveBool(key: String, value: Boolean) {
        val current = XposedBridgeState.remotePrefs
        if (current == null) { onUnavailable(); return }
        current.edit().putBoolean(key, value).apply()
    }

    CouiPage(
        title = stringResource(R.string.ct_lt_clock_screen_title),
        onBack = onBack,
        overlays = {
            if (showFormatDialog) {
                ClockFormatDialog(
                    initial = format,
                    onDismiss = { showFormatDialog = false },
                    onSaved = { value ->
                        val current = XposedBridgeState.remotePrefs
                        if (current == null) {
                            onUnavailable()
                        } else {
                            val safe = value.ifBlank { "HH:mm\nEEEEE d/M" }
                            current.edit().putString("lt_clock_format", safe).apply()
                            format = safe
                            onFormatSaved(safe)
                        }
                        showFormatDialog = false
                    },
                )
            }
        },
    ) {
        if (!serviceBound) {
            item(key = "service_notice") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                ) {
                    CardListGroup {
                        item {
                            BasicComponent(
                                title = stringResource(R.string.ct_home_status_inactive),
                                summary = readonlyMsg,
                            )
                        }
                    }
                }
            }
        }

        item(key = "clock_card") {
            Card(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
            ) {
                CardListGroup {
                    item {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.ct_lt_clock_mode_title),
                        items = listOf(
                            stringResource(R.string.ct_lt_clock_mode_default),
                            stringResource(R.string.ct_lt_clock_mode_customize),
                        ),
                        selectedIndex = mode,
                        enabled = serviceBound,
                        onSelectedIndexChange = { mode = it; saveInt("lt_clock_mode", it) },
                    )
                    }
                    item {
                    ArrowPreference(
                        title = stringResource(R.string.ct_lt_clock_format),
                        summary = format,
                        enabled = serviceBound,
                        onClick = { showFormatDialog = true },
                    )
                    }
                    item {
                    OverlayDropdownPreference(
                        title = stringResource(R.string.ct_lt_clock_align_title),
                        items = listOf(
                            stringResource(R.string.ct_lt_clock_align_start),
                            stringResource(R.string.ct_lt_clock_align_center),
                            stringResource(R.string.ct_lt_clock_align_end),
                        ),
                        selectedIndex = align,
                        enabled = serviceBound,
                        onSelectedIndexChange = { align = it; saveInt("lt_clock_align", it) },
                    )
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_fontsize,
                        value = fontSize,
                        range = 0..30,
                        enabled = serviceBound,
                    ) { fontSize = it; saveInt("lt_clock_fontsize", it) }
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_fontsize_line1,
                        value = fontSizeLine1,
                        range = 0..30,
                        hintRes = R.string.ct_lt_clock_line_size_hint,
                        enabled = serviceBound,
                    ) { fontSizeLine1 = it; saveInt("lt_clock_fontsize_line1", it) }
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_fontsize_line2,
                        value = fontSizeLine2,
                        range = 0..30,
                        hintRes = R.string.ct_lt_clock_line_size_hint,
                        enabled = serviceBound,
                    ) { fontSizeLine2 = it; saveInt("lt_clock_fontsize_line2", it) }
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_min_width,
                        value = minWidth,
                        range = 0..60,
                        enabled = serviceBound,
                    ) { minWidth = it; saveInt("lt_clock_min_width", it) }
                    }
                    item {
                    SwitchPreference(
                        title = stringResource(R.string.ct_lt_clock_custom_padding),
                        checked = customPadding,
                        enabled = serviceBound,
                        onCheckedChange = {
                            customPadding = it
                            saveBool("lt_clock_custom_padding", it)
                        },
                    )
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_pad_top,
                        value = padTop,
                        range = -30..30,
                        enabled = serviceBound,
                    ) { padTop = it; saveInt("lt_clock_pad_top", it) }
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_pad_bottom,
                        value = padBottom,
                        range = -30..30,
                        enabled = serviceBound,
                    ) { padBottom = it; saveInt("lt_clock_pad_bottom", it) }
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_pad_left,
                        value = padLeft,
                        range = -30..30,
                        enabled = serviceBound,
                    ) { padLeft = it; saveInt("lt_clock_pad_left", it) }
                    }
                    item {
                    ClockSlider(
                        titleRes = R.string.ct_lt_clock_pad_right,
                        value = padRight,
                        range = -30..30,
                        enabled = serviceBound,
                    ) { padRight = it; saveInt("lt_clock_pad_right", it) }
                    }
                    item {
                    SwitchPreference(
                        title = stringResource(R.string.ct_lt_clock_bold),
                        checked = bold,
                        enabled = serviceBound,
                        onCheckedChange = { bold = it; saveBool("lt_clock_bold", it) },
                    )
                    }
                    item {
                    SwitchPreference(
                        title = stringResource(R.string.ct_lt_clock_user_typeface),
                        summary = stringResource(R.string.ct_lt_clock_user_typeface_summary),
                        checked = userTypeface,
                        enabled = serviceBound,
                        onCheckedChange = {
                            userTypeface = it
                            saveBool("lt_clock_user_typeface", it)
                        },
                    )
                    }
                }
            }
        }
    }

}

@Composable
private fun ClockSlider(
    titleRes: Int,
    value: Int,
    range: IntRange,
    hintRes: Int = R.string.ct_lt_clock_slider_hint,
    enabled: Boolean = true,
    onChange: (Int) -> Unit,
) {
    // Slider theo Skill COUI giống slider tab Hiệu ứng của Fluid
    // (AppSliderRow -> SliderPreference gốc, nhánh M3 Slider tương
    // đương); insideMargin mặc định của hàng preference để thẳng hàng
    // với các hàng COUI khác trong cùng thẻ. Giá trị/bước/khoảng giữ
    // như cũ (bước rời từng số nguyên), gợi ý 0 = không sửa giữ ở
    // summary vì nó giải thích chính giá trị đang chọn.
    com.quicktoolbox.kt.guard.ui.components.AppSliderRow(
        label = stringResource(titleRes),
        value = value,
        valueLabel = value.toString(),
        range = range,
        enabled = enabled,
        summary = stringResource(hintRes),
        insideMargin = io.github.suqi8.coui.kmp.basic.BasicComponentDefaults.InsideMargin,
        onValueChange = { onChange(it.coerceIn(range.first, range.last)) },
    )
}

/** Hộp thoại định dạng đồng hồ như LuckyTool gốc: bảng ký hiệu + ô nhập nhiều dòng. */
@Composable
private fun ClockFormatDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val colors = COUITheme.colorScheme
    var format by remember { mutableStateOf(initial) }
    // AppDialog dùng chung: OverlayDialog COUI + DialogButtonBar, blur
    // vật liệu qua LocalPanelMaterialBlur của CouiPage, không nền
    // cardBackground mờ chồng chữ.
    com.quicktoolbox.kt.guard.ui.components.AppDialog(
        title = stringResource(R.string.ct_lt_clock_format),
        onDismiss = onDismiss,
        negativeText = stringResource(R.string.ct_common_cancel),
        onNegative = onDismiss,
        positiveText = "OK",
        onPositive = { onSaved(format) },
        customContent = {
            Column(modifier = Modifier.fillMaxWidth()) {
                CouiText(
                    text = stringResource(R.string.ct_lt_clock_format_guide),
                    color = colors.labelPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(14.dp))
                com.quicktoolbox.kt.guard.ui.components.AppTextField(
                    value = format,
                    onValueChange = { format = it },
                    label = stringResource(R.string.ct_lt_clock_format),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            }
        },
    )
}
