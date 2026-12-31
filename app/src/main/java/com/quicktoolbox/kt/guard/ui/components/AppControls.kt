package com.quicktoolbox.kt.guard.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.Text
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import kotlin.math.roundToInt

/**
 * Điều khiển dùng chung toàn app (v1.4.3, Nguyễn chốt theo Skill COUI):
 * nút bấm, icon hướng dẫn chữ i và ô tìm kiếm, dùng đúng component gốc
 * thư viện COUI 2.3.0 (TextButton/ButtonDefaults, InputField +
 * CancelButton, icon COUIIcons.Info). Không tự vẽ nút/ô tìm kiếm nữa.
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
 * ấn lại icon cũng đóng.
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
    content()

}

/**
 * Tooltip hiện khi nhấn giữ (v1.7.5): bọc nút/icon đã có sẵn thao tác
 * bấm, chỉ thêm tooltip khi long-press (enableUserInput) — bấm thường
 * của nội dung vẫn chạy bình thường, không bị tooltip chặn. Theo đúng
 * pattern AppInfoTooltip (TooltipBox + Tooltip mode Info, hiện phía
 * dưới anchor), chỉ khác là hiện bằng long-press thay vì bấm.
 */
@Composable
fun AppLongPressTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = io.github.suqi8.coui.kmp.basic.rememberTooltipState()
    io.github.suqi8.coui.kmp.basic.TooltipBox(
        state = state,
        tooltip = {
            Tooltip(
                mode = io.github.suqi8.coui.kmp.basic.TooltipMode.Info,
            ) {
                io.github.suqi8.coui.kmp.basic.Text(
                    text = text,
                    style = io.github.suqi8.coui.kmp.theme.COUITheme
                        .textStyles.bodyM,
                    color = io.github.suqi8.coui.kmp.theme.COUITheme
                        .colorScheme.labelPrimary,
                )
            }
        },
        modifier = modifier,
        placement = io.github.suqi8.coui.kmp.basic.TooltipAnchorPosition.Below,
        dismissOnTouchOutside = true,
        enableUserInput = true,
    ) {
        content()
    }
}

/**
 * Sao chép văn bản vào clipboard (v1.7.5): dùng chung cho các menu
 * "Sao chép..." (tên gói, link, tên file). Android 13+ tự hiện thông
 * báo "Đã sao chép" của hệ thống nên không cần snackbar riêng.
 */
fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Ô nhập liệu dùng chung theo Skill COUI: viên bo tròn nền phụ không
 * khung viền chữ nhật (như InputField của thư viện). Dùng cho dialog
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
    // Ô mật khẩu: ẩn ký tự + bàn phím mật khẩu, còn lại y hệt ô thường.
    password: Boolean = false,
) {
    val colors = AquamorphicTheme.colors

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
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
            imeAction = ImeAction.Done,
        ),
        visualTransformation = if (password) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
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
 * Ô tìm kiếm dùng chung theo Skill COUI (v1.4.3): InputField gốc + nút
 * Huỷ (CancelButton) chỉ hiện khi đã ấn vào thanh tìm kiếm (expanded);
 * gợi ý/gần đây do nơi gọi hiện theo [onSearchingChange] khi đang tìm,
 * không hiện sẵn. Huỷ = xoá chữ + thu ô lại.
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
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(autoExpandNonce) {
        if (autoExpandNonce > 0) {
            setSearching(true)
            // Focus thật vào InputField rồi hiện bàn phím luôn (v1.7.7):
            // focusRequester đã gắn vào InputField (modifier bên dưới) nên
            // requestFocus() có tác dụng; show() ngay sau đó vì focus đơn
            // độc chưa chắc đã kéo bàn phím lên ở mọi máy.
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        InputField(
            query = query,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            expanded = searching,
            onExpandedChange = { setSearching(it) },
            label = placeholder,
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
        )
        if (searching) {
            Spacer(Modifier.width(8.dp))
            CancelButton(onClick = { setSearching(false) }, text = "Huỷ")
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
}

/**
 * Tiến trình làm mới dùng chung (v1.5.0, Skill COUI):
 * CompProgressIndicator gốc (Large 26dp / Small 14dp, kèm chữ khi có
 * [text]).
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
}

/**
 * Kéo xuống làm mới dùng chung (v1.5.0, Skill COUI): PullToRefresh gốc
 * (truyền [topAppBarScrollBehavior] của thanh trên khi màn có, chữ
 * trạng thái tiếng Việt). [isRefreshing] do nơi gọi giữ và phải
 * tắt chắc chắn khi xong/lỗi/timeout; kéo xuống gọi đúng [onRefresh]
 * hiện có của màn, không thêm chạy nền/polling. Nội dung cuộn nằm
 * trong [content] như cũ để kính mờ đầu trang (header ngoài vùng ghi,
 * sàn glow) không đổi.
 */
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
}

/**
 * Stepper +/− dùng chung (v1.5.0, Skill COUI): Stepper gốc (nút tròn
 * 32dp, giữ để lặp, rung từng bước). Stepper tự vẽ số nên hiện đúng giá
 * trị; [onValueClick] (ấn vào số để nhập tay) mở nhập tay qua lớp phủ
 * trong suốt ở giữa.
 */
@Composable
fun AppStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minValue: Int = 0,
    maxValue: Int = 99,
    enabled: Boolean = true,
    // [valueText] giữ cho nơi gọi ngoài guard/ (TabScreens); Stepper COUI tự vẽ số.
    @Suppress("UNUSED_PARAMETER") valueText: String? = null,
    valueContentDescription: String? = null,
    onValueClick: (() -> Unit)? = null,
) {
    val colors = AquamorphicTheme.colors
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
}

/**
 * Hàng slider số nguyên dùng chung (v1.5.0, Skill COUI):
 * SliderPreference gốc đúng tham số slider tab Hiệu ứng của Fluid
 * (title + valueText cuối hàng + valueRange, insideMargin ngang 0 dọc
 * 10dp khi nằm trong thẻ đã có lề). Giá trị/bước/khoảng do nơi gọi giữ
 * như cũ; [summary] là phụ đề của SliderPreference.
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
 * Thanh tiến trình ngang dùng chung: LinearProgressIndicator gốc COUI.
 * [progress] null = không xác định.
 */
@Composable
fun AppLinearProgress(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    color: androidx.compose.ui.graphics.Color? = null,
) {
    val colors = AquamorphicTheme.colors
    io.github.suqi8.coui.kmp.basic.LinearProgressIndicator(
        modifier = modifier,
        progress = progress,
        colors = io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults
            .progressIndicatorColors(
                foregroundColor = color ?: COUITheme.colorScheme.primary,
            ),
    )
}
