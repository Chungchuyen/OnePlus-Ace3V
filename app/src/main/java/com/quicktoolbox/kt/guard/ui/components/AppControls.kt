package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.ButtonDefaults as CouiButtonDefaults
import io.github.suqi8.coui.kmp.basic.CancelButton
import io.github.suqi8.coui.kmp.basic.InputField
import io.github.suqi8.coui.kmp.basic.TextButton as CouiTextButton
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.basic.Tooltip
import io.github.suqi8.coui.kmp.basic.preciseClickAnchor
import io.github.suqi8.coui.kmp.theme.COUITheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.roundToInt

/**
 * Điều khiển dùng chung toàn app (v1.4.3, Nguyễn chốt theo Skill COUI):
 * nút bấm, icon hướng dẫn chữ i và ô tìm kiếm. Kiểu COUI dùng đúng
 * component gốc thư viện COUI 2.3.0 (TextButton/ButtonDefaults,
 * InputField + CancelButton, icon COUIIcons.Info); kiểu Material 3 giữ
 * component M3 tương ứng. Không tự vẽ nút/ô tìm kiếm nữa.
 */

/** Kiểu nút: chính (primary), phụ (secondary xám), trong suốt, nguy hiểm. */
enum class AppButtonKind { PRIMARY, SECONDARY, TRANSPARENT, DANGER }

/**
 * Nút bấm dùng chung. [small] = bậc Small của COUI
 * (ButtonDefaults.MinWidthSmall/MinHeightSmall/InsideMarginSmall/
 * textStyleSmall); mặc định bậc Large. [description] là dòng mô tả nhỏ
 * dưới nhãn (kiểu "With description" của app mẫu COUI) — chỉ hiện khi
 * không phải nút nhỏ. [icon] vẽ trước nhãn.
 */
@Composable
fun AppButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: AppButtonKind = AppButtonKind.SECONDARY,
    small: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconPainter: androidx.compose.ui.graphics.painter.Painter? = null,
    description: String? = null,
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        if (description.isNullOrBlank() && icon == null && iconPainter == null) {
            CouiTextButton(
                text = label,
                onClick = onClick,
                modifier = modifier,
                enabled = enabled,
                minWidth = if (small) CouiButtonDefaults.MinWidthSmall else CouiButtonDefaults.MinWidth,
                minHeight = if (small) CouiButtonDefaults.MinHeightSmall else CouiButtonDefaults.MinHeight,
                insideMargin = if (small) CouiButtonDefaults.InsideMarginSmall else CouiButtonDefaults.InsideMargin,
                textStyle = if (small) CouiButtonDefaults.textStyleSmall()
                else io.github.suqi8.coui.kmp.theme.COUITheme.textStyles.buttonL,
                colors = when (kind) {
                    AppButtonKind.PRIMARY -> CouiButtonDefaults.textButtonColorsPrimary()
                    AppButtonKind.TRANSPARENT -> CouiButtonDefaults.textButtonColorsTransparent()
                    AppButtonKind.DANGER -> CouiButtonDefaults.textButtonColors(
                        color = colors.danger.copy(alpha = 0.16f),
                        textColor = colors.danger,
                    )
                    AppButtonKind.SECONDARY -> CouiButtonDefaults.textButtonColors()
                },
            )
            return
        }
        // Có icon hoặc mô tả: Button gốc COUI (nội dung tuỳ biến), nhãn +
        // mô tả nhỏ xếp dọc như kiểu With description của app mẫu.
        io.github.suqi8.coui.kmp.basic.Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            minWidth = if (small) CouiButtonDefaults.MinWidthSmall else CouiButtonDefaults.MinWidth,
            minHeight = if (small) CouiButtonDefaults.MinHeightSmall else CouiButtonDefaults.MinHeight,
            insideMargin = if (small) CouiButtonDefaults.InsideMarginDesc else CouiButtonDefaults.InsideMargin,
            colors = when (kind) {
                AppButtonKind.PRIMARY -> CouiButtonDefaults.buttonColorsPrimary()
                AppButtonKind.TRANSPARENT -> CouiButtonDefaults.buttonColorsTransparent()
                AppButtonKind.DANGER -> CouiButtonDefaults.buttonColors(
                    color = colors.danger.copy(alpha = 0.16f),
                    contentColor = colors.danger,
                )
                AppButtonKind.SECONDARY -> CouiButtonDefaults.buttonColors()
            },
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            } else if (iconPainter != null) {
                Icon(iconPainter, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                io.github.suqi8.coui.kmp.basic.Text(
                    text = label,
                    style = if (small) CouiButtonDefaults.textStyleSmall()
                    else CouiButtonDefaults.textStyleDesc(),
                )
                if (!description.isNullOrBlank()) {
                    io.github.suqi8.coui.kmp.basic.Text(
                        text = description,
                        style = CouiButtonDefaults.textStyleDescSub(),
                    )
                }
            }
        }
        return
    }
    // Kiểu Material 3: nút M3 tương ứng bậc/kiểu.
    val content: @Composable () -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        } else if (iconPainter != null) {
            Icon(iconPainter, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, maxLines = 1)
            if (!description.isNullOrBlank()) {
                Text(description, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
    // Bậc Small nhỏ gọn cả nhánh M3 (nút hành động trong thẻ), không to
    // như nút Large (Nguyễn chốt 2026-12-26).
    val m3Modifier = if (small) {
        modifier.heightIn(min = 36.dp)
    } else {
        modifier
    }
    val m3Padding = if (small) {
        androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp)
    } else {
        androidx.compose.material3.ButtonDefaults.ContentPadding
    }
    when (kind) {
        AppButtonKind.PRIMARY -> androidx.compose.material3.Button(
            onClick = onClick, modifier = m3Modifier, enabled = enabled,
            contentPadding = m3Padding,
        ) { content() }
        AppButtonKind.DANGER -> androidx.compose.material3.Button(
            onClick = onClick, modifier = m3Modifier, enabled = enabled,
            contentPadding = m3Padding,
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = colors.danger.copy(alpha = 0.16f),
                contentColor = colors.danger,
            ),
        ) { content() }
        AppButtonKind.TRANSPARENT -> androidx.compose.material3.TextButton(
            onClick = onClick, modifier = m3Modifier, enabled = enabled,
            contentPadding = m3Padding,
        ) { content() }
        AppButtonKind.SECONDARY -> androidx.compose.material3.FilledTonalButton(
            onClick = onClick, modifier = m3Modifier, enabled = enabled,
            contentPadding = m3Padding,
        ) { content() }
    }
}

/**
 * Tách phụ đề của một mục thành phần trạng thái giữ hiện và phần hướng
 * dẫn ẩn sau icon chữ i (v1.4.3, Nguyễn chốt): phụ đề là trạng thái/giá
 * trị thật (Đang bật, Đã cài, số liệu, phiên bản, đường dẫn…) thì GIỮ
 * hiện; hướng dẫn/giải thích dài thì ẩn, ấn icon i mới hiện. Câu lẫn cả
 * hai ("Đang bật · giải thích…") giữ vế trạng thái trước dấu ·, toàn bộ
 * câu vào sheet hướng dẫn.
 *
 * Trả về (phần hiện, phần hướng dẫn) — một trong hai có thể null.
 */
fun splitGuideSummary(summary: String?): Pair<String?, String?> {
    val text = summary?.trim().orEmpty()
    if (text.isEmpty()) return null to null
    // QUY TẮC CỨNG (Nguyễn chốt 2026-12-26): đừng ẩn trạng thái. Mọi
    // trạng thái/giá trị hiện tại/số liệu hiện sẵn trên hàng; ẩn phụ lục
    // có chọn lọc, chỉ hướng dẫn dài thật cần mới sau icon i. Mặc định
    // fail-visible: không chắc là hướng dẫn thuần thì hiện nguyên văn.
    val statusSignal = Regex(
        "(?i)(đang|đã|chưa|không thể|không khả dụng|cần cập nhật|thiếu|lỗi|" +
            "thất bại|chờ khởi động|hoạt động|sẵn sàng|hiện tại|lần cuối|" +
            "mới nhất|đã chọn|đã cài|đã lưu|đã chặn|giới hạn|trạng thái)"
    )
    val valueSignal = Regex("""(\d|%|/|Download/)""")
    // Câu lẫn trạng thái + hướng dẫn: câu đầu là trạng thái thì hiện câu
    // đầu, phần hướng dẫn còn lại ẩn sau i (vd Companion chặn quảng cáo:
    // "Bản cập nhật companion đang chờ khởi động lại máy. Cần một trình
    // Zygisk… không đổi DNS giữ miễn phí YouTube…").
    val dot = text.indexOf(". ")
    if (dot > 0) {
        val first = text.substring(0, dot + 1)
        val rest = text.substring(dot + 2)
        if (rest.length >= 40 &&
            (statusSignal.containsMatchIn(first) || valueSignal.containsMatchIn(first))
        ) {
            return first to text
        }
    }
    // Hướng dẫn ngắn/trung bình hiện như cũ, không icon i thừa; chỉ
    // hướng dẫn dài nhiều câu, không dấu hiệu trạng thái/giá trị ở đầu,
    // mới ẩn sau i.
    if (text.length < 110) return text to null
    val head = text.take(90)
    if (statusSignal.containsMatchIn(head) || valueSignal.containsMatchIn(head)) {
        return text to null
    }
    val sentences = text.count { it == '.' || it == '\n' }
    return if (sentences >= 2) null to text else text to null
}

/**
 * Icon chữ i trong vòng tròn (COUIIcons.Info của thư viện COUI icons)
 * cạnh tên mục: ấn vào hiện tooltip hướng dẫn theo Skill COUI
 * (TooltipBox + Tooltip mode Info của thư viện COUI 2.3.0), không còn
 * mở sheet. [title] là tên mục, [guide] là nội dung hướng dẫn đã ẩn.
 * Quy tắc giữ nguyên: chỉ hướng dẫn/phụ lục mới sau icon i, trạng
 * thái/giá trị/số liệu luôn hiện trên hàng (splitGuideSummary).
 */
@Composable
fun InfoIconButton(
    title: String,
    guide: String,
    modifier: Modifier = Modifier,
) {
    val colors = AquamorphicTheme.colors
    AppInfoTooltip(title = title, guide = guide, modifier = modifier) { onClick ->
        Box(
            modifier = Modifier
                .size(40.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = "Hướng dẫn: $title" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = COUIIcons.Info,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Tooltip hướng dẫn dùng chung cho mọi icon chữ i (app chính, Guard,
 * Fluid, FCMfix, ColorTweaks, Coogle): TooltipBox gốc COUI neo tại
 * [anchor], bong bóng Tooltip mode Info (nền đặc, chữ phụ) chứa tiêu đề
 * + nội dung; nội dung dài thư viện tự cho cuộn trong bong bóng khi
 * phải co lại. Đóng khi ấn ngoài hoặc Back (dismissOnTouchOutside),
 * ấn lại icon cũng đóng. Nhánh Material 3 dùng cùng Tooltip COUI gốc
 * (API tooltip M3 còn experimental, đổi chữ ký giữa các bản alpha) bọc
 * COUITheme sáng/tối khớp theme hiện tại để hành vi hai nhánh như nhau.
 */
@Composable
fun AppInfoTooltip(
    title: String,
    guide: String,
    modifier: Modifier = Modifier,
    anchor: @Composable (onClick: () -> Unit) -> Unit,
) {
    val colors = AquamorphicTheme.colors
    val content: @Composable () -> Unit = {
        val state = io.github.suqi8.coui.kmp.basic.rememberTooltipState()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        io.github.suqi8.coui.kmp.basic.TooltipBox(
            state = state,
            tooltip = {
                Tooltip(
                    mode = io.github.suqi8.coui.kmp.basic.TooltipMode.Info,
                ) {
                    Column {
                        io.github.suqi8.coui.kmp.basic.Text(
                            text = title,
                            style = io.github.suqi8.coui.kmp.theme.COUITheme
                                .textStyles.bodyM,
                            color = io.github.suqi8.coui.kmp.theme.COUITheme
                                .colorScheme.labelPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        io.github.suqi8.coui.kmp.basic.Text(
                            text = guide,
                            style = io.github.suqi8.coui.kmp.theme.COUITheme
                                .textStyles.bodyS,
                            color = io.github.suqi8.coui.kmp.theme.COUITheme
                                .colorScheme.labelSecondary,
                        )
                    }
                }
            },
            modifier = modifier,
            placement = io.github.suqi8.coui.kmp.basic.TooltipAnchorPosition.Below,
            dismissOnTouchOutside = true,
        ) {
            anchor {
                if (state.isVisible) {
                    state.dismiss()
                } else {
                    scope.launch { state.show() }
                }
            }
        }
    }
    if (colors.isCoui) {
        content()
    } else {
        // Nhánh M3 không có COUITheme ở gốc: bọc theme sáng/tối khớp
        // bảng màu hiện tại (đoán tối bằng độ sáng chữ như TabBarGlass)
        // để bong bóng không rơi về mặc định sáng khi đang tối/AMOLED.
        val dark = colors.textPrimary.let {
            (0.299f * it.red + 0.587f * it.green + 0.114f * it.blue) > 0.5f
        }
        val controller = remember(dark) {
            io.github.suqi8.coui.kmp.theme.ThemeController(
                colorSchemeMode = if (dark) {
                    io.github.suqi8.coui.kmp.theme.ColorSchemeMode.Dark
                } else {
                    io.github.suqi8.coui.kmp.theme.ColorSchemeMode.Light
                },
            )
        }
        io.github.suqi8.coui.kmp.theme.COUITheme(controller = controller) {
            content()
        }
    }
}

/**
 * Ô nhập liệu dùng chung theo Skill COUI: kiểu COUI là viên bo tròn nền
 * phụ không khung viền chữ nhật (như InputField của thư viện), kiểu
 * Material 3 giữ OutlinedTextField theo bảng màu chung. Dùng cho dialog
 * Thêm link, nhập URL, định dạng đồng hồ... thay OutlinedTextField M3
 * còn sót làm ô nhập/nút dialog tím lệch theme (Nguyễn báo v1.4.3).
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minLines: Int = 1,
) {
    val colors = AquamorphicTheme.colors
    if (!colors.isCoui) {
        androidx.compose.material3.OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            modifier = modifier,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = if (singleLine) 1 else 4,
            shape = RoundedCornerShape(16.dp),
        )
        return
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = if (singleLine) 1 else 4,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontFamily = io.github.suqi8.coui.kmp.theme.COUITheme.fontFamily,
        ),
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.secondarySurface)
                    .padding(horizontal = 16.dp, vertical = 13.dp)
            ) {
                if (value.isEmpty()) {
                    Text(label, fontSize = 14.sp, color = colors.textSecondary)
                }
                inner()
            }
        }
    )
}

/**
 * Ô tìm kiếm dùng chung theo Skill COUI (v1.4.3): kiểu COUI dùng
 * InputField gốc + nút Huỷ (CancelButton) chỉ hiện khi đã ấn vào thanh
 * tìm kiếm (expanded); gợi ý/gần đây do nơi gọi hiện theo [onSearchingChange]
 * khi đang tìm, không hiện sẵn. Huỷ = xoá chữ + thu ô lại. Kiểu M3 giữ
 * thanh tròn cũ nhưng cũng có nút Huỷ khi đang tìm.
 */
@Composable
fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearchingChange: (Boolean) -> Unit = {},
    onSearch: (String) -> Unit = {},
    // Tăng nonce để mở rộng + focus ô tìm từ ngoài (nút tìm kiếm cạnh
    // thanh tab); 0 = không tự mở như cũ.
    autoExpandNonce: Int = 0,
) {
    val colors = AquamorphicTheme.colors
    var searching by rememberSaveable { mutableStateOf(false) }
    fun setSearching(value: Boolean) {
        searching = value
        onSearchingChange(value)
        if (!value) onQueryChange("")
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoExpandNonce) {
        if (autoExpandNonce > 0) {
            setSearching(true)
            // Nhánh COUI InputField tự focus khi expanded; nhánh M3 cần
            // xin focus tường minh. Pane tìm kiếm ẩn ngoài màn hình thì
            // focusRequester chưa gắn nút nào, runCatching bỏ qua.
            runCatching { focusRequester.requestFocus() }
        }
    }
    if (colors.isCoui) {
        Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                expanded = searching,
                onExpandedChange = { setSearching(it) },
                label = placeholder,
                modifier = Modifier.weight(1f),
            )
            if (searching) {
                Spacer(Modifier.width(8.dp))
                CancelButton(onClick = { setSearching(false) }, text = "Huỷ")
            }
        }
        return
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = { onQueryChange(it); if (!searching) setSearching(true) },
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            singleLine = true,
            placeholder = { Text(placeholder) },
            leadingIcon = {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                )
            },
        )
        if (searching) {
            Spacer(Modifier.width(4.dp))
            androidx.compose.material3.TextButton(onClick = { setSearching(false) }) {
                Text("Huỷ")
            }
        }
    }
}

/**
 * Hàng preference COUI có ẩn phụ đề hướng dẫn sau icon chữ i (v1.4.3):
 * bọc đúng component gốc thư viện, chỉ đổi summary theo
 * [splitGuideSummary] và chèn [InfoIconButton] vào endActions (trước
 * công tắc/mũi tên). Các package màn hình khai wrapper trùng tên
 * component gốc trỏ về đây để mọi hàng cũ tự áp dụng, không sửa từng
 * chỗ gọi và không đổi hành vi bấm/công tắc.
 */
@Composable
fun GuideSwitchPreference(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: androidx.compose.foundation.layout.PaddingValues =
        io.github.suqi8.coui.kmp.basic.BasicComponentDefaults.InsideMargin,
    enabled: Boolean = true,
) {
    val (visible, guide) = splitGuideSummary(summary)
    io.github.suqi8.coui.kmp.preference.SwitchPreference(
        checked = checked,
        onCheckedChange = onCheckedChange,
        title = title,
        modifier = modifier,
        summary = visible,
        startAction = startAction,
        endActions = {
            // Ô i cố định 40dp: cột i thẳng hàng trong cùng nhóm, công
            // tắc/mũi tên không nhảy vị trí giữa hàng có/không có i.
            if (guide != null) {
                InfoIconButton(title = title, guide = guide)
            } else {
                Spacer(Modifier.size(40.dp))
            }
            endActions?.invoke(this)
        },
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        enabled = enabled,
    )
}

@Composable
fun GuideArrowPreference(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: androidx.compose.foundation.layout.PaddingValues =
        io.github.suqi8.coui.kmp.basic.BasicComponentDefaults.InsideMargin,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val (visible, guide) = splitGuideSummary(summary)
    io.github.suqi8.coui.kmp.preference.ArrowPreference(
        title = title,
        modifier = modifier,
        summary = visible,
        startAction = startAction,
        endActions = {
            // Ô i cố định 40dp: cột i thẳng hàng trong cùng nhóm, công
            // tắc/mũi tên không nhảy vị trí giữa hàng có/không có i.
            if (guide != null) {
                InfoIconButton(title = title, guide = guide)
            } else {
                Spacer(Modifier.size(40.dp))
            }
            endActions?.invoke(this)
        },
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        onClick = onClick,
        enabled = enabled,
    )
}

@Composable
fun GuideBasicComponent(
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable (androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: androidx.compose.foundation.layout.PaddingValues =
        io.github.suqi8.coui.kmp.basic.BasicComponentDefaults.InsideMargin,
    cardListPosition: io.github.suqi8.coui.kmp.basic.CardListPosition =
        io.github.suqi8.coui.kmp.basic.LocalCardListPosition.current,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
) {
    val (visible, guide) = splitGuideSummary(summary)
    io.github.suqi8.coui.kmp.basic.BasicComponent(
        modifier = modifier,
        title = title,
        summary = visible,
        startAction = startAction,
        endActions = {
            if (guide != null) {
                InfoIconButton(title = title ?: "Hướng dẫn", guide = guide)
            } else {
                Spacer(Modifier.size(40.dp))
            }
            endActions?.invoke(this)
        },
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        cardListPosition = cardListPosition,
        onClick = onClick,
        role = role,
        holdDownState = holdDownState,
        enabled = enabled,
    )
}

/**
 * Bản BasicComponent nội dung tuỳ biến (trailing lambda) của thư viện:
 * không có title/summary nên không có phụ đề để ẩn; giữ nguyên hành vi,
 * chỉ bổ sung cho wrapper đủ cả hai overload gốc (build #50 đỏ vì thiếu).
 */
@Composable
fun GuideBasicComponent(
    modifier: Modifier = Modifier,
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable (androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: androidx.compose.foundation.layout.PaddingValues =
        io.github.suqi8.coui.kmp.basic.BasicComponentDefaults.InsideMargin,
    cardListPosition: io.github.suqi8.coui.kmp.basic.CardListPosition =
        io.github.suqi8.coui.kmp.basic.LocalCardListPosition.current,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    io.github.suqi8.coui.kmp.basic.BasicComponent(
        modifier = modifier,
        startAction = startAction,
        endActions = endActions,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        cardListPosition = cardListPosition,
        onClick = onClick,
        role = role,
        holdDownState = holdDownState,
        enabled = enabled,
        content = content,
    )
}

@Composable
fun GuideOverlayDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: androidx.compose.foundation.layout.PaddingValues =
        io.github.suqi8.coui.kmp.basic.BasicComponentDefaults.InsideMargin,
    enabled: Boolean = true,
    onSelectedIndexChange: ((Int) -> Unit)? = null,
) {
    val (visible, guide) = splitGuideSummary(summary)
    // Hàng chọn tự dựng một hàng duy nhất (v1.4.6, Nguyễn báo ảnh Chặn
    // quảng cáo): component dropdown gốc không có endActions nên bản cũ
    // nhét icon i vào bottomAction, i rơi xuống hàng riêng và để khoảng
    // trống lớn giữa hai mục. Nay tên mục bên trái, icon i (nếu có
    // hướng dẫn thật) + giá trị đang chọn + mũi chọn cùng hàng bên
    // phải; ấn hàng ra menu con thả xuống tại chỗ có dấu tích.
    val colors = AquamorphicTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val anchor = io.github.suqi8.coui.kmp.basic.rememberPreciseClickState()
    Box(modifier.preciseClickAnchor(anchor)) {
        io.github.suqi8.coui.kmp.basic.BasicComponent(
            title = title,
            summary = visible,
            startAction = startAction,
            endActions = {
                if (guide != null) {
                    InfoIconButton(title = title, guide = guide)
                }
                Text(
                    items.getOrNull(selectedIndex).orEmpty(),
                    fontSize = 14.sp,
                    color = if (enabled) colors.textSecondary
                    else colors.textSecondary.copy(alpha = 0.5f),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "▾",
                    fontSize = 14.sp,
                    color = if (enabled) colors.textSecondary
                    else colors.textSecondary.copy(alpha = 0.5f),
                )
            },
            bottomAction = bottomAction,
            insideMargin = insideMargin,
            onClick = if (enabled) ({ expanded = true }) else null,
            enabled = enabled,
        )
        io.github.suqi8.coui.kmp.popup.OverlayDropdownPopup(
            show = expanded,
            entry = io.github.suqi8.coui.kmp.basic.DropdownEntry(
                items.mapIndexed { index, item ->
                    io.github.suqi8.coui.kmp.basic.DropdownItem(
                        text = item,
                        selected = index == selectedIndex,
                        onClick = {
                            expanded = false
                            if (index != selectedIndex) {
                                onSelectedIndexChange?.invoke(index)
                            }
                        },
                    )
                }
            ),
            preciseClickState = anchor,
            maxHeight = null,
            dropdownColors =
                io.github.suqi8.coui.kmp.basic.DropdownDefaults.dropdownColors(),
            renderInRootScaffold = true,
            onDismiss = { expanded = false },
            onDismissFinished = {},
        )
    }
}

/**
 * Sàn kính mờ đầu trang (v1.4.3, Nguyễn chốt): TopAppBarGlow của thư
 * viện mờ dần theo độ cuộn (alpha = min(1, offset/30dp)) nên trang ít
 * nội dung chỉ nảy overscroll, offset về 0, đầu trang không lên kính
 * như trang dài. Mọi đầu trang cấp offset tối thiểu bằng ngưỡng 30dp
 * này để kính mờ sẵn ngay từ đầu, đồng bộ trang ngắn/trang dài; cuộn
 * thật vẫn lấy offset thật khi lớn hơn.
 */
@Composable
fun glowFloorPx(): Float = with(androidx.compose.ui.platform.LocalDensity.current) { 30.dp.toPx() }

/**
 * Nút chọn giá trị ra menu con thả xuống tại chỗ (v1.4.5, Nguyễn chốt:
 * ấn chọn phải ra mục con như Cài đặt để chọn, dấu tích ở mục đang
 * chọn). COUI dùng OverlayDropdownPopup gốc neo tại nút, M3 dùng
 * DropdownMenu. Giá trị đang chọn luôn hiện trên nút, không ẩn trạng
 * thái. Dùng cho chọn trực tiếp trong tìm kiếm cài đặt.
 */
@Composable
fun AppDropdownButton(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    val colors = AquamorphicTheme.colors
    var expanded by remember { mutableStateOf(false) }
    if (colors.isCoui) {
        val anchor = io.github.suqi8.coui.kmp.basic.rememberPreciseClickState()
        Box(Modifier.preciseClickAnchor(anchor)) {
            AppButton(
                label = "$label ▾",
                onClick = { if (enabled) expanded = true },
                kind = AppButtonKind.TRANSPARENT,
                small = true,
                enabled = enabled,
            )
            io.github.suqi8.coui.kmp.popup.OverlayDropdownPopup(
                show = expanded,
                entry = io.github.suqi8.coui.kmp.basic.DropdownEntry(
                    options.mapIndexed { index, option ->
                        io.github.suqi8.coui.kmp.basic.DropdownItem(
                            text = option,
                            selected = index == selectedIndex,
                            onClick = {
                                expanded = false
                                if (index != selectedIndex) onSelect(index)
                            },
                        )
                    }
                ),
                preciseClickState = anchor,
                maxHeight = null,
                dropdownColors =
                    io.github.suqi8.coui.kmp.basic.DropdownDefaults.dropdownColors(),
                renderInRootScaffold = true,
                onDismiss = { expanded = false },
                onDismissFinished = {},
            )
        }
        return
    }
    Box {
        AppButton(
            label = "$label ▾",
            onClick = { if (enabled) expanded = true },
            kind = AppButtonKind.TRANSPARENT,
            small = true,
            enabled = enabled,
        )
        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEachIndexed { index, option ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(if (index == selectedIndex) "✓ $option" else option) },
                    onClick = {
                        expanded = false
                        if (index != selectedIndex) onSelect(index)
                    },
                )
            }
        }
    }
}

/**
 * Tiến trình làm mới dùng chung (v1.5.0, Skill COUI): kiểu COUI dùng
 * CompProgressIndicator gốc (Large 26dp / Small 14dp, kèm chữ khi có
 * [text]), kiểu Material 3 dùng CircularProgressIndicator tương đương.
 * Nút làm mới khi đang chạy hiện cái này thay icon/spinner tự chế; hết
 * làm mới thì nơi gọi bỏ đi, không tự chạy nền.
 */
@Composable
fun AppRefreshProgress(
    modifier: Modifier = Modifier,
    small: Boolean = false,
    text: String? = null,
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.basic.CompProgressIndicator(
            modifier = modifier,
            type = when {
                text.isNullOrBlank() && small ->
                    io.github.suqi8.coui.kmp.basic.CompProgressIndicatorType.Small
                text.isNullOrBlank() ->
                    io.github.suqi8.coui.kmp.basic.CompProgressIndicatorType.Large
                small ->
                    io.github.suqi8.coui.kmp.basic.CompProgressIndicatorType.SmallWithTextHorizontal
                else ->
                    io.github.suqi8.coui.kmp.basic.CompProgressIndicatorType.LargeWithTextVertical
            },
            text = text,
        )
        return
    }
    if (text.isNullOrBlank()) {
        androidx.compose.material3.CircularProgressIndicator(
            modifier = modifier.size(if (small) 16.dp else 26.dp),
            strokeWidth = if (small) 2.dp else 2.5.dp,
            color = colors.primary,
        )
    } else if (small) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.primary,
            )
            Spacer(Modifier.width(6.dp))
            Text(text, fontSize = 13.sp, color = colors.textSecondary, maxLines = 1)
        }
    } else {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.5.dp,
                color = colors.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text, fontSize = 13.sp, color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Kéo xuống làm mới dùng chung (v1.5.0, Skill COUI): kiểu COUI dùng
 * PullToRefresh gốc (truyền [topAppBarScrollBehavior] của thanh trên
 * khi màn có, chữ trạng thái tiếng Việt), kiểu Material 3 dùng
 * PullToRefreshBox tương đương. [isRefreshing] do nơi gọi giữ và phải
 * tắt chắc chắn khi xong/lỗi/timeout; kéo xuống gọi đúng [onRefresh]
 * hiện có của màn, không thêm chạy nền/polling. Nội dung cuộn nằm
 * trong [content] như cũ để kính mờ đầu trang (header ngoài vùng ghi,
 * sàn glow) không đổi.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AppPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    topAppBarScrollBehavior: io.github.suqi8.coui.kmp.basic.ScrollBehavior? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    // Khoảng chừa đầu trang (header kính mờ phủ trên nội dung): chỉ
    // đẩy vòng chỉ báo xuống dưới header, nội dung vẫn tràn lên dưới
    // header như cũ.
    indicatorTopPadding: androidx.compose.ui.unit.Dp = 0.dp,
    // false = màn tĩnh không có dữ liệu làm mới: không gắn giả.
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier) { content() }
        return
    }
    val colors = AquamorphicTheme.colors
    // Chốt trạng thái (v1.5.1): COUI PullToRefresh tự vào Refreshing rồi
    // mới gọi onRefresh, và chỉ thoát khi thấy isRefreshing true -> false
    // sau đó. Việc đồng bộ bật/tắt cờ cùng frame (hoặc không bật cờ) làm
    // nó kẹt "Đang làm mới…" và nuốt cuộn vĩnh viễn. Wrapper tự giữ cờ
    // tối thiểu 700ms, tắt khi việc thật xong, timeout cứng 20 giây.
    var latched by remember { mutableStateOf(false) }
    var sawTrue by remember { mutableStateOf(false) }
    // Timeout cứng phải tắt được cả trạng thái hiển thị: cờ nơi gọi
    // kẹt true (callback root treo, busy OR vào isRefreshing) mà chỉ
    // xoá latch thì COUI vẫn ở Refreshing và nuốt toàn bộ cuộn vô
    // thời hạn. Sau 20 giây bỏ qua cờ ngoài cho tới khi nó tự tắt.
    var timedOut by remember { mutableStateOf(false) }
    val currentRefreshing by rememberUpdatedState(isRefreshing)
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            sawTrue = true
        } else {
            timedOut = false
            if (latched && sawTrue) {
                kotlinx.coroutines.delay(350L)
                latched = false
                sawTrue = false
            }
        }
    }
    LaunchedEffect(latched) {
        if (latched) {
            kotlinx.coroutines.delay(700L)
            if (!currentRefreshing) {
                latched = false
                sawTrue = false
            }
        }
    }
    LaunchedEffect(latched) {
        if (latched) {
            kotlinx.coroutines.delay(20_000L)
            latched = false
            sawTrue = false
            if (currentRefreshing) timedOut = true
        }
    }
    val effectiveRefreshing = (isRefreshing && !timedOut) || latched
    val latchedRefresh: () -> Unit = {
        timedOut = false
        latched = true
        sawTrue = isRefreshing
        onRefresh()
    }
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.basic.PullToRefresh(
            isRefreshing = effectiveRefreshing,
            onRefresh = latchedRefresh,
            modifier = modifier,
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + indicatorTopPadding,
            ),
            topAppBarScrollBehavior = topAppBarScrollBehavior,
            refreshTexts = listOf(
                "Kéo xuống để làm mới",
                "Thả để làm mới",
                "Đang làm mới…",
                "Đã làm mới",
            ),
        ) { content() }
        return
    }
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = effectiveRefreshing,
        onRefresh = latchedRefresh,
        modifier = modifier,
        state = pullState,
        indicator = {
            androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = effectiveRefreshing,
                modifier = Modifier.align(Alignment.TopCenter)
                    .padding(top = indicatorTopPadding),
            )
        },
    ) { content() }
}

/**
 * Stepper +/− dùng chung (v1.5.0, Skill COUI): kiểu COUI dùng Stepper
 * gốc (nút tròn 32dp, giữ để lặp, rung từng bước), kiểu Material 3 giữ
 * nút tròn tương đương. [onValueClick] (ấn vào số để nhập tay) và
 * [valueText] (vd ∞ khi 0 = không giới hạn) chỉ áp ở nhánh M3; nhánh
 * COUI Stepper tự vẽ số nên hiện đúng giá trị, ấn vào vùng số vẫn mở
 * nhập tay qua lớp phủ trong suốt ở giữa.
 */
@Composable
fun AppStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minValue: Int = 0,
    maxValue: Int = 99,
    enabled: Boolean = true,
    valueText: String? = null,
    valueContentDescription: String? = null,
    onValueClick: (() -> Unit)? = null,
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        Box(modifier, contentAlignment = Alignment.Center) {
            io.github.suqi8.coui.kmp.basic.Stepper(
                value = value.coerceIn(minValue, maxValue),
                onValueChange = onValueChange,
                minValue = minValue,
                maxValue = maxValue,
                enabled = enabled,
            )
            if (onValueClick != null) {
                Box(
                    Modifier.size(width = 44.dp, height = 36.dp)
                        .clickable(enabled = enabled, role = Role.Button) { onValueClick() }
                        .semantics {
                            if (valueContentDescription != null) {
                                contentDescription = valueContentDescription
                            }
                        },
                )
            }
        }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AppStepperButton("−", enabled = enabled && value > minValue) {
            onValueChange((value - 1).coerceIn(minValue, maxValue))
        }
        Text(
            valueText ?: value.toString(),
            fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.heightIn(min = 48.dp)
                .then(
                    if (onValueClick != null) {
                        Modifier.clickable(enabled = enabled, role = Role.Button) {
                            onValueClick()
                        }
                    } else {
                        Modifier
                    }
                )
                .semantics {
                    if (valueContentDescription != null) {
                        contentDescription = valueContentDescription
                    }
                }
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
        AppStepperButton("+", enabled = enabled && value < maxValue) {
            onValueChange((value + 1).coerceIn(minValue, maxValue))
        }
    }
}

@Composable
private fun AppStepperButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = AquamorphicTheme.colors
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .background(
                if (enabled) colors.secondarySurface
                else colors.secondarySurface.copy(alpha = 0.4f)
            )
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .semantics {
                contentDescription = if (label == "−") "Giảm" else "Tăng"
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = 20.sp, fontWeight = FontWeight.Medium,
            color = colors.textPrimary.copy(alpha = if (enabled) 1f else 0.4f),
        )
    }
}

/**
 * Hàng slider số nguyên dùng chung (v1.5.0, Skill COUI): kiểu COUI dùng
 * SliderPreference gốc đúng tham số slider tab Hiệu ứng của Fluid
 * (title + valueText cuối hàng + valueRange, insideMargin ngang 0 dọc
 * 10dp khi nằm trong thẻ đã có lề), kiểu Material 3 giữ Slider M3
 * tương đương. Giá trị/bước/khoảng do nơi gọi giữ như cũ; [summary]
 * chỉ hiện ở nhánh COUI (phụ đề của SliderPreference).
 */
@Composable
fun AppSliderRow(
    label: String,
    value: Int,
    valueLabel: String,
    range: IntRange,
    enabled: Boolean = true,
    summary: String? = null,
    steps: Int = 0,
    insideMargin: PaddingValues = PaddingValues(horizontal = 0.dp, vertical = 10.dp),
    modifier: Modifier = Modifier,
    onValueChange: (Int) -> Unit,
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.preference.SliderPreference(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onValueChange(it.roundToInt()) },
            modifier = modifier,
            title = label,
            summary = summary,
            valueText = valueLabel,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = steps,
            enabled = enabled,
            insideMargin = insideMargin,
        )
        return
    }
    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) colors.textPrimary else colors.textSecondary,
            )
            Text(
                text = valueLabel,
                fontSize = 12.sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }
        if (!summary.isNullOrBlank()) {
            Text(text = summary, fontSize = 12.sp, color = colors.textSecondary)
        }
        androidx.compose.material3.Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = steps,
            enabled = enabled,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.secondarySurface,
            ),
        )
    }
}

/**
 * Trạng thái đang làm mới dùng chung cho nút Làm mới/kéo xuống làm mới:
 * [run] bật cờ, chạy đúng hàm nạp lại hiện có của màn, tắt cờ chắc
 * chắn ở finally kể cả lỗi và quá [timeoutMs] (không chạy nền, không
 * polling; lệnh root bên dưới vẫn tự hết hạn theo RootShell).
 */
class AppRefreshingState {
    var isRefreshing by mutableStateOf(false)
        private set

    suspend fun run(timeoutMs: Long = 20_000L, block: suspend () -> Unit) {
        if (isRefreshing) return
        isRefreshing = true
        try {
            kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { block() }
        } finally {
            isRefreshing = false
        }
    }
}

@Composable
fun rememberAppRefreshing(): AppRefreshingState = remember { AppRefreshingState() }

/**
 * Thanh tiến trình ngang dùng chung: kiểu COUI dùng
 * LinearProgressIndicator gốc, kiểu Material 3 dùng bản M3 tương
 * đương. [progress] null = không xác định.
 */
@Composable
fun AppLinearProgress(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    color: androidx.compose.ui.graphics.Color? = null,
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        io.github.suqi8.coui.kmp.basic.LinearProgressIndicator(
            modifier = modifier,
            progress = progress,
            colors = io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults
                .progressIndicatorColors(
                    foregroundColor = color ?: COUITheme.colorScheme.primary,
                ),
        )
        return
    }
    if (progress == null) {
        androidx.compose.material3.LinearProgressIndicator(
            modifier = modifier,
            color = color ?: colors.primary,
            trackColor = colors.secondarySurface,
        )
    } else {
        androidx.compose.material3.LinearProgressIndicator(
            progress = { progress },
            modifier = modifier,
            color = color ?: colors.primary,
            trackColor = colors.secondarySurface,
        )
    }
}
