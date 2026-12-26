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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import io.github.suqi8.coui.kmp.basic.preciseClickAnchor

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
        if (rest.length >= 25 &&
            (statusSignal.containsMatchIn(first) || valueSignal.containsMatchIn(first))
        ) {
            return first to text
        }
    }
    // Hướng dẫn thuần dài từ ~2 dòng trở lên ẩn sau i chọn lọc (v1.4.6:
    // ngưỡng cũ 110 ký tự làm phụ đề hướng dẫn 2 dòng hiện hết, phình
    // hàng — Nguyễn báo ở Chặn quảng cáo). Phụ đề ngắn tự rõ hiện như
    // cũ, không icon i thừa. Có dấu hiệu trạng thái/giá trị ở đầu thì
    // luôn hiện, không bao giờ ẩn trạng thái.
    val head = text.take(90)
    if (statusSignal.containsMatchIn(head) || valueSignal.containsMatchIn(head)) {
        return text to null
    }
    return if (text.length >= 65) null to text else text to null
}

/**
 * Icon chữ i trong vòng tròn (COUIIcons.Info của thư viện COUI icons)
 * cạnh tên mục: ấn vào hiện sheet hướng dẫn nền đặc (không chồng chữ).
 * [title] là tên mục, [guide] là nội dung hướng dẫn đã ẩn.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoIconButton(
    title: String,
    guide: String,
    modifier: Modifier = Modifier,
) {
    val colors = AquamorphicTheme.colors
    var show by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(40.dp)
            .clickable(role = Role.Button) { show = true }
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
    if (show) {
        ModalBottomSheet(
            onDismissRequest = { show = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            // Nền đặc alpha 1, không lấy lớp mờ cardBackground COUI kẻo
            // chữ phía sau xuyên qua chồng chữ (bài học v1.4.2).
            containerColor = colors.cardSurface.copy(alpha = 1f),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 22.dp)
            ) {
                Text(
                    title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    guide,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
                AppButton(
                    label = "Đóng",
                    onClick = { show = false },
                    kind = AppButtonKind.PRIMARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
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
) {
    val colors = AquamorphicTheme.colors
    var searching by rememberSaveable { mutableStateOf(false) }
    fun setSearching(value: Boolean) {
        searching = value
        onSearchingChange(value)
        if (!value) onQueryChange("")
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
            modifier = Modifier.weight(1f),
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
