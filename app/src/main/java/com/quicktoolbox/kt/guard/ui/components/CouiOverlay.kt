package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import com.quicktoolbox.kt.guard.ui.theme.rememberMainTabBackdrop
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarScrim
import io.github.suqi8.coui.kmp.basic.Scaffold as CouiScaffold
import io.github.suqi8.coui.kmp.basic.ScrollBehavior as CouiScrollBehavior
import io.github.suqi8.coui.kmp.basic.glowScrollOffsetPx
import io.github.suqi8.coui.kmp.blur.TopAppBarGlow
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.blur.Backdrop
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.MaterialBlendMode
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.blur.couiMaterialBlur
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPanelMaterialBlur
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurProvider
import io.github.suqi8.coui.kmp.effect.MaterialBlurSpec
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.overlay.OverlayDialog

/**
 * Khung Overlay COUI dùng chung Guard / Fluid / FCMfix (COUI 2.3.0, Skill
 * coui-app): trang nằm trong Scaffold COUI (popup host cho
 * OverlayDialog/menu) và cấp LocalPanelMaterialBlur +
 * LocalPopupMaterialBlur từ backdrop ghi nội dung trang, để dialog/menu
 * tự blur vật liệu COUI 17.
 *
 * Backdrop KHÔNG ghi ở đây: nơi gọi tự ghi đúng vùng nội dung bằng
 * [Modifier.couiRecord] (không ghi thanh tab/dialog, tránh tự lấy mẫu
 * chính nó). Máy không có RuntimeShader (API 31-32) backdrop null, mọi
 * component rơi về nền đặc gốc, không crash.
 */
@Composable
fun rememberCouiBackdrop(): LayerBackdrop? = rememberMainTabBackdrop()

/** Ghi vùng nội dung này vào [backdrop] để thanh tab/dialog lấy mẫu blur. */
fun Modifier.couiRecord(backdrop: LayerBackdrop?): Modifier =
    if (backdrop != null) layerBackdrop(backdrop) else this

@Composable
fun CouiOverlayHost(
    backdrop: LayerBackdrop?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = AquamorphicTheme.colors
    val panelBlur = rememberPanelMaterialBlur(backdrop)
    CouiScaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        // Khung trong (Scaffold M3/header từng màn) đã tự lo inset thanh
        // trạng thái/điều hướng; khung COUI ngoài không cộng inset lần hai.
        contentWindowInsets = WindowInsets(0),
    ) {
        CompositionLocalProvider(
            LocalPopupMaterialBlur provides panelBlur,
            LocalPanelMaterialBlur provides panelBlur,
        ) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}

/** Cầu nối backdrop -> blur vật liệu cho dialog/menu (như Coogle). */
@Composable
private fun rememberPanelMaterialBlur(backdrop: Backdrop?): MaterialBlurProvider? {
    if (backdrop == null || !isRuntimeShaderSupported()) return null
    return remember(backdrop) {
        MaterialBlurProvider { spec, shape ->
            Modifier.couiMaterialBlur(
                backdrop = backdrop,
                style = spec.toMaterialBlurStyle(),
                shape = shape,
            )
        }
    }
}

private fun MaterialBlurSpec.toMaterialBlurStyle(): MaterialBlurStyle = MaterialBlurStyle(
    blurRadiusPx = blurRadiusPx,
    mixColor = mixColor,
    blendColor = blendColor,
    blendMode = when (blendMode) {
        MaterialBlurBlendMode.Overlay -> MaterialBlendMode.Overlay
        MaterialBlurBlendMode.ColorDodge -> MaterialBlendMode.ColorDodge
        MaterialBlurBlendMode.GlowOverlay -> MaterialBlendMode.GlowOverlay
        MaterialBlurBlendMode.GlowColorDodge -> MaterialBlendMode.GlowColorDodge
    },
)

/**
 * Kính mờ đầu trang COUI 17 cho header tự chế (app chính/Guard/Fluid,
 * v1.4.0): cùng cơ chế Coogle/Skill — nội dung trang ghi vào [backdrop],
 * header nằm NGOÀI vùng ghi, nền trong suốt, [TopAppBarGlow] mờ kính
 * phần nội dung cuộn qua dưới header. [scrollBehavior] phải là cùng một
 * behavior gắn nestedScroll vào nội dung cuộn. Máy không hỗ trợ runtime
 * shader (backdrop null): header giữ nền đặc dự phòng ở dưới.
 */
@Composable
fun CouiGlowHeader(
    backdrop: LayerBackdrop?,
    scrollBehavior: CouiScrollBehavior?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Header tự chế cố định, không có TopAppBar thật để đặt
    // heightOffsetLimit: mặc định -MAX_VALUE làm nestedScroll ăn toàn bộ
    // delta cuộn lên vào thanh thu gọn không tồn tại, trang kẹt không
    // cuộn được (v1.4.0). Ghim limit = 0 như SmallTopAppBar tự làm:
    // pre-scroll không tiêu thụ delta, glow vẫn lấy contentOffset từ
    // post-scroll nên kính mờ đầu trang giữ nguyên.
    SideEffect {
        scrollBehavior?.state?.let { state ->
            if (state.heightOffsetLimit != 0f) state.heightOffsetLimit = 0f
            if (state.heightOffset != 0f) state.heightOffset = 0f
        }
    }
    Box(
        modifier.then(
            // Không có backdrop (không hỗ trợ shader/tắt hiệu ứng vật
            // liệu): header phải có nền đặc dự phòng, nếu không nội dung
            // cuộn qua dưới header hiện rõ chồng lên chữ header (lỗi kính
            // mờ Companion đi kèm). Có backdrop thì nền trong suốt để
            // TopAppBarGlow lấy mẫu nội dung như Skill COUI.
            if (backdrop == null) {
                Modifier.background(
                    COUITheme.colorScheme.backgroundWithCard
                )
            } else {
                Modifier
            }
        )
    ) {
        // Nơi gọi quyết định bật/tắt bằng backdrop null (không hỗ trợ
        // shader); ở đây chỉ vẽ glow khi có backdrop ghi trang.
        if (backdrop != null) {
            val scheme = COUITheme.colorScheme
            val glowFloor = glowFloorPx()
            TopAppBarGlow(
                backdrop = backdrop,
                scrollOffsetPx = { maxOf(scrollBehavior?.state?.glowScrollOffsetPx ?: 0f, glowFloor) },
                isDark = scheme.isDark,
                baseColor = scheme.backgroundWithCard,
                enabled = true,
            )
        }
        content()
    }
}

/**
 * Fade đáy dưới thanh tab nổi (Skill core rule 9): gradient màu trang
 * trong suốt -> 80% ở đáy, đặt trên nội dung, dưới thanh tab; nơi gọi
 * căn Modifier.align(Alignment.BottomCenter).
 */
@Composable
fun CouiFloatingScrim(modifier: Modifier = Modifier) {
    FloatingNavigationBarScrim(modifier = modifier)
}

/**
 * Panel dùng chung cho các sheet cũ, nay là dialog (Nguyễn chốt v1.5.4:
 * bottom sheet bị giật nên bỏ hẳn, đổi thành dialog theo Skill COUI mục
 * Dialogs and sheets): OverlayDialog gốc (blur vật liệu qua
 * LocalPanelMaterialBlur của [CouiOverlayHost], lề ngoài/lề trong mặc
 * định của thư viện, không tay cầm kéo; không có blur provider/máy
 * không hỗ trợ shader thì thư viện tự rơi về nền đặc gốc, không cần
 * BasicAlertDialog dự phòng riêng).
 * API chỗ gọi giữ nguyên (show/onDismiss/allowDismiss):
 * mọi sheet qua helper này (Premium, Nguồn, chọn app/phân vùng, menu
 * nguồn, log flash/chạy việc, chi tiết app FCMfix...) thành dialog một
 * lần, nội dung/nút bấm/chức năng trong ruột giữ nguyên.
 *
 * Ruột nằm ở customContent slot của OverlayDialog: slot này thư viện tự
 * cho cuộn trong panel tối đa 600dp (DialogDefaults.MaxHeight) nên nội
 * dung dài (Cài đặt Guard, danh sách phân vùng/app, log) cuộn được, nút
 * đáy ruột không bị cắt hay bị thanh tab che (dialog render ở root
 * Scaffold, lề đáy mặc định 32dp); danh sách LazyColumn trong ruột đều
 * đã có trần chiều cao riêng nên không đo chiều cao vô hạn trong vùng
 * cuộn. Tiêu đề sheet cũ giữ nguyên trong ruột nên không truyền title
 * cho OverlayDialog, tránh hai tiêu đề; helper chỉ cộng lề trên
 * insideMargin.height (24dp, chỗ drag handle/title cũ) để tiêu đề ruột
 * không sát mép panel. Lề ngang ruột tự đệm 24dp như lề chữ dialog
 * (insideMargin.width) nên helper không đệm ngang thêm kẻo đệm đôi.
 * Không truyền backgroundColor để blur vật liệu tự chạy theo Skill.
 * [allowDismiss] = false khi đang chạy việc không được đóng (log flash,
 * sheet chạy việc): ấn ngoài/Back không đóng ở cả hai nhánh. Đừng chặn
 * đóng bằng cách giữ nguyên state trong [onDismiss] — [onDismiss] phải
 * thật sự gỡ panel, việc không được đóng thì khai [allowDismiss] =
 * false.
 *
 * Chuyển động (Skill COUI mục Dialogs and sheets: giữ cờ show ở state
 * trang, dialog nằm trong overlays chứ không compose có điều kiện theo
 * `if (show)`): nơi gọi giữ GuardSheet luôn composed và đổi [show];
 * panel/trạng thái animation của thư viện được giữ qua lần đóng/mở.
 * Ấn ngoài/Back chỉ hạ cờ nội bộ để panel chạy hết animation ra rồi
 * mới gọi [onDismiss] ở onDismissFinished, không bị dispose cắt ngang
 * animation đóng; nút trong ruột gọi thẳng [onDismiss] thì nơi gọi tự
 * gỡ panel ngay như cũ. Nơi gọi tự đổi [show] = false thì
 * onDismissFinished không gọi lại [onDismiss] lần hai.
 */
@Composable
fun GuardSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    allowDismiss: Boolean = true,
    show: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Cờ đóng do ấn ngoài/Back yêu cầu: hạ show nội bộ cho panel chạy
    // hết animation ra, xong hẳn (onDismissFinished) mới báo nơi gọi
    // gỡ state.
    var hideRequested by remember { mutableStateOf(false) }
    OverlayDialog(
        show = show && !hideRequested,
        // Nguyễn chốt 28/12/2026: dialog phải hiện giữa màn hình
        // như dialog thật, không neo đáy trượt lên như bottom sheet
        // (mặc định OverlayDialog trên điện thoại neo BottomCenter;
        // largeScreen = true ép căn giữa + phóng mờ theo thư viện).
        largeScreen = true,
        modifier = modifier,
        onDismissRequest = { if (allowDismiss) hideRequested = true },
        onDismissFinished = {
            if (hideRequested) {
                hideRequested = false
                onDismiss()
            }
        },
        // Ruột sheet cũ vào customContent để thư viện tự co/cuộn
        // trong panel; content slot để trống vì nút bấm đã nằm
        // trong ruột. Lề trên bằng insideMargin.height như tiêu
        // đề dialog gốc, không sát mép panel.
        customContent = {
            Box(
                Modifier.padding(
                    top = DialogDefaults.insideMargin.height,
                )
            ) {
                content()
            }
        },
    ) {
    }
}

/**
 * Dialog xác nhận COUI: OverlayDialog + DialogButtonBar. Hành động nguy
 * hiểm đặt ở [neutralText] (COUI vẽ màu error), hành động chính thường ở
 * [positiveText] với recommended. Phải nằm dưới [CouiOverlayHost] (hoặc
 * Scaffold COUI của trang).
 *
 * [content] nằm trong content slot không đệm của OverlayDialog (slot này
 * để trống lề cho DialogButtonBar tự lo padding ô nút 16dp cạnh panel):
 * ruột tự chế phải tự đệm ngang bằng lề chữ tiêu đề/tóm tắt
 * (DialogDefaults.insideMargin.width = 24dp) như các chỗ gọi FCMfix đã
 * làm, không để chữ/nút sát cạnh panel. Đóng bằng ấn ngoài/Back chạy hết
 * animation ra rồi mới gọi [onDismiss] (xem [GuardSheet]); [show] cho
 * nơi gọi giữ dialog luôn composed và đổi cờ như Skill COUI.
 */
@Composable
fun CouiConfirmDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    negativeText: String? = null,
    onNegative: () -> Unit = onDismiss,
    negativeEnabled: Boolean = true,
    positiveText: String? = null,
    onPositive: () -> Unit = {},
    positiveEnabled: Boolean = true,
    neutralText: String? = null,
    onNeutral: () -> Unit = {},
    neutralEnabled: Boolean = true,
    allowDismiss: Boolean = true,
    show: Boolean = true,
    content: @Composable () -> Unit = {},
) {
    var hideRequested by remember { mutableStateOf(false) }
    OverlayDialog(
        show = show && !hideRequested,
        // Nguyễn chốt 28/12/2026: dialog phải hiện giữa màn hình
        // như dialog thật, không neo đáy trượt lên như bottom sheet
        // (mặc định OverlayDialog trên điện thoại neo BottomCenter;
        // largeScreen = true ép căn giữa + phóng mờ theo thư viện).
        largeScreen = true,
        modifier = modifier,
        title = title,
        summary = summary,
        onDismissRequest = { if (allowDismiss) hideRequested = true },
        onDismissFinished = {
            if (hideRequested) {
                hideRequested = false
                onDismiss()
            }
        },
    ) {
        content()
        DialogButtonBar(
            negative = negativeText?.let {
                DialogButtonBarAction(
                    it,
                    enabled = negativeEnabled,
                    onClick = { if (!hideRequested) onNegative() },
                )
            },
            positive = positiveText?.let {
                DialogButtonBarAction(
                    it,
                    enabled = positiveEnabled,
                    recommended = neutralText == null,
                    onClick = { if (!hideRequested) onPositive() },
                )
            },
            neutral = neutralText?.let {
                DialogButtonBarAction(
                    it,
                    enabled = neutralEnabled,
                    onClick = { if (!hideRequested) onNeutral() },
                )
            },
        )
    }
}

/**
 * Dialog dùng chung toàn app (Skill COUI mục "Dialogs and sheets"):
 * OverlayDialog gốc + DialogButtonBar (negative/positive, hành động nguy
 * hiểm ở neutral màu error, nút chính recommended), blur vật liệu tự lấy
 * qua LocalPanelMaterialBlur của khung trang/host, không truyền
 * backgroundModifier/backgroundColor/materialStroke và không nền
 * cardBackground mờ chồng chữ; không có blur thì thư viện tự rơi về nền
 * đặc gốc.
 * [customContent] là ruột tuỳ biến (ô nhập, danh sách chọn…) nằm giữa
 * summary và hàng nút; ở COUI nó vào customContent slot của OverlayDialog
 * (tự co/cuộn khi panel hết chiều cao, hàng nút luôn thấy). Slot đó thư
 * viện KHÔNG đệm ngang (chỉ đệm đáy 8dp; tiêu đề/tóm tắt mới đệm ngang
 * DialogDefaults.insideMargin.width = 24dp, hàng chọn COUI cũng 24dp),
 * nên helper bọc ruột bằng đúng lề ngang 24dp đó: ô nhập/chữ không còn
 * sát hai cạnh panel (lỗi dialog Thêm link ở DownloadsScreen, ruột cũ
 * fillMaxWidth không đệm). Hàng preference trong ruột đã có insideMargin
 * ngang riêng thì nơi gọi đặt ngang 0 để chữ vẫn đúng 24dp, không đệm
 * đôi.
 * Đóng bằng ấn ngoài/Back chạy hết animation ra rồi mới gọi [onDismiss]
 * và [show] cho nơi gọi giữ dialog luôn composed (xem [GuardSheet]).
 *
 * Điều kiện: phải nằm dưới một Scaffold COUI (CouiOverlayHost của
 * shell/module hoặc CouiPage) — Overlay* không có Scaffold thì không
 * hiện (pitfalls Skill). Module tự bọc COUITheme riêng phải qua
 * SharedCouiThemeBridge để AquamorphicTheme đúng sáng/tối.
 */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    negativeText: String? = null,
    onNegative: () -> Unit = onDismiss,
    negativeEnabled: Boolean = true,
    positiveText: String? = null,
    onPositive: () -> Unit = {},
    positiveEnabled: Boolean = true,
    neutralText: String? = null,
    onNeutral: () -> Unit = {},
    neutralEnabled: Boolean = true,
    allowDismiss: Boolean = true,
    show: Boolean = true,
    // Gọi khi animation đóng chạy hết: nơi gọi giữ dialog luôn composed
    // + cờ show (Skill COUI) và chỉ gỡ state/dữ liệu ở đây, không gỡ
    // ngay khi ấn nút kẻo cắt animation, dialog giật/chồng mờ lúc đóng
    // (dialog Liên kết ứng dụng v1.5.6). Có thể gọi hơn một lần khi đóng
    // bằng ấn ngoài/Back, nơi gọi gỡ state kiểu idempotent.
    onDismissFinished: (() -> Unit)? = null,
    customContent: (@Composable () -> Unit)? = null,
) {
    var hideRequested by remember { mutableStateOf(false) }
    OverlayDialog(
        show = show && !hideRequested,
        // Nguyễn chốt 28/12/2026: dialog phải hiện giữa màn hình
        // như dialog thật, không neo đáy trượt lên như bottom sheet
        // (mặc định OverlayDialog trên điện thoại neo BottomCenter;
        // largeScreen = true ép căn giữa + phóng mờ theo thư viện).
        largeScreen = true,
        modifier = modifier,
        title = title,
        summary = summary,
        onDismissRequest = { if (allowDismiss) hideRequested = true },
        onDismissFinished = {
            if (hideRequested) {
                hideRequested = false
                onDismiss()
            }
            onDismissFinished?.invoke()
        },
        // Lề ngang ruột = lề chữ tiêu đề/tóm tắt của thư viện
        // (insideMargin.width), không để ô nhập/chữ sát cạnh panel.
        customContent = if (customContent == null) {
            null
        } else {
            {
                Box(
                    Modifier.padding(
                        horizontal = DialogDefaults.insideMargin.width,
                    )
                ) {
                    customContent()
                }
            }
        },
    ) {
        DialogButtonBar(
            negative = negativeText?.let {
                DialogButtonBarAction(
                    it,
                    enabled = negativeEnabled,
                    onClick = { if (!hideRequested) onNegative() },
                )
            },
            positive = positiveText?.let {
                DialogButtonBarAction(
                    it,
                    enabled = positiveEnabled,
                    recommended = neutralText == null,
                    onClick = { if (!hideRequested) onPositive() },
                )
            },
            neutral = neutralText?.let {
                DialogButtonBarAction(
                    it,
                    enabled = neutralEnabled,
                    onClick = { if (!hideRequested) onNeutral() },
                )
            },
        )
    }
}
