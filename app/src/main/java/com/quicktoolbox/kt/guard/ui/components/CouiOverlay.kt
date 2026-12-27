package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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
import io.github.suqi8.coui.kmp.overlay.OverlayBottomSheet
import io.github.suqi8.coui.kmp.overlay.OverlayDialog

/**
 * Khung Overlay COUI dùng chung Guard / Fluid / FCMfix (COUI 2.3.0, Skill
 * coui-app): khi style=coui, trang nằm trong Scaffold COUI (popup host cho
 * OverlayDialog/OverlayBottomSheet/menu) và cấp LocalPanelMaterialBlur +
 * LocalPopupMaterialBlur từ backdrop ghi nội dung trang, để dialog/sheet/
 * menu tự blur vật liệu COUI 17. Khi style=m3 không bọc gì thêm, hành vi
 * Material 3 cũ giữ nguyên.
 *
 * Backdrop KHÔNG ghi ở đây: nơi gọi tự ghi đúng vùng nội dung bằng
 * [Modifier.couiRecord] (không ghi thanh tab/dialog, tránh tự lấy mẫu
 * chính nó). Máy không có RuntimeShader (API 31-32) backdrop null, mọi
 * component rơi về nền đặc gốc, không crash.
 */
@Composable
fun rememberCouiBackdrop(): LayerBackdrop? =
    if (AquamorphicTheme.colors.isCoui) rememberMainTabBackdrop() else null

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
    if (!colors.isCoui) {
        Box(modifier.fillMaxSize()) { content() }
        return
    }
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

/** Cầu nối backdrop -> blur vật liệu cho dialog/sheet/menu (như Coogle). */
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
 * behavior gắn nestedScroll vào nội dung cuộn. Kiểu M3 hoặc máy không
 * hỗ trợ runtime shader (backdrop null): chỉ vẽ header như cũ, nơi gọi
 * tự giữ nền đặc cho nhánh đó.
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
    val colors = AquamorphicTheme.colors
    Box(
        modifier.then(
            // Không có backdrop (kiểu M3/không hỗ trợ shader/tắt hiệu ứng
            // vật liệu): header phải có nền đặc dự phòng, nếu không nội
            // dung cuộn qua dưới header hiện rõ chồng lên chữ header
            // (lỗi kính mờ Companion đi kèm). Có backdrop thì nền trong
            // suốt để TopAppBarGlow lấy mẫu nội dung như Skill COUI.
            if (backdrop == null && colors.isCoui) {
                Modifier.background(
                    COUITheme.colorScheme.backgroundWithCard
                )
            } else {
                Modifier
            }
        )
    ) {
        // Nơi gọi quyết định bật/tắt bằng backdrop null (kiểu M3/không hỗ
        // trợ shader); ở đây chỉ vẽ glow khi có backdrop ghi trang.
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
 * trong suốt -> 80% ở đáy, đặt trên nội dung, dưới thanh tab. Chỉ vẽ khi
 * style=coui; nơi gọi căn Modifier.align(Alignment.BottomCenter).
 */
@Composable
fun CouiFloatingScrim(modifier: Modifier = Modifier) {
    if (AquamorphicTheme.colors.isCoui) {
        FloatingNavigationBarScrim(modifier = modifier)
    }
}

/**
 * Sheet dùng chung: style=coui dùng OverlayBottomSheet gốc (blur vật liệu
 * qua LocalPanelMaterialBlur của [CouiOverlayHost], tay cầm kéo), style=m3
 * giữ ModalBottomSheet cũ. Nội dung tự lo padding/inset đáy như trước nên
 * tắt defaultWindowInsetsPadding để không đội khoảng đáy hai lần (thư
 * viện chỉ cộng imePadding ở đó, ruột sheet đã tự navigationBarsPadding/
 * imePadding — bật lên là đội inset bàn phím hai lần).
 * [allowDismiss] = false khi đang chạy việc không được đóng (log flash,
 * sheet chạy việc): panel kéo xuống chỉ tới mức peek rồi nảy lại, ấn
 * ngoài/Back không đóng. Đừng chặn đóng bằng cách giữ nguyên state trong
 * [onDismiss] — [onDismiss] phải thật sự gỡ sheet, việc không được đóng
 * thì khai [allowDismiss] = false.
 *
 * Chuyển động (Skill COUI mục Dialogs and sheets: giữ cờ show ở state
 * trang, sheet nằm trong overlays chứ không compose có điều kiện theo
 * `if (show)`): nơi gọi nên giữ GuardSheet luôn composed và đổi [show];
 * panel/trạng thái animation của thư viện được giữ qua lần đóng/mở, mở
 * lại không phải đăng ký popup host + compose/đo lại ruột từ đầu trong
 * cùng frame bắt đầu trượt (nguyên nhân giật nhẹ lúc sheet nảy lên ở
 * các chỗ gọi còn `if (show) GuardSheet(...)` với show=true cứng trước
 * đây). Chỗ gọi còn compose có điều kiện vẫn chạy: kéo/ấn ngoài/Back
 * chỉ hạ cờ nội bộ để panel trượt ra hết rồi mới gọi [onDismiss] ở
 * onDismissFinished, không bị dispose cắt ngang animation đóng như
 * trước; nút trong ruột gọi thẳng [onDismiss] thì nơi gọi tự gỡ sheet
 * ngay như cũ. Nơi gọi tự đổi [show] = false thì onDismissFinished
 * không gọi lại [onDismiss] lần hai.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    allowDismiss: Boolean = true,
    containerColor: Color? = null,
    show: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = AquamorphicTheme.colors
    // Cờ đóng do cử chỉ/ấn ngoài/Back yêu cầu: hạ show nội bộ cho panel
    // trượt ra, xong hẳn (onDismissFinished) mới báo nơi gọi gỡ state.
    var hideRequested by remember { mutableStateOf(false) }
    if (colors.isCoui) {
        OverlayBottomSheet(
            show = show && !hideRequested,
            modifier = modifier,
            onDismissRequest = { hideRequested = true },
            onDismissFinished = {
                if (hideRequested) {
                    hideRequested = false
                    onDismiss()
                }
            },
            showDragHandle = true,
            allowDismiss = allowDismiss,
            defaultWindowInsetsPadding = false,
        ) {
            content()
        }
    } else if (show) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            modifier = modifier,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { target ->
                    allowDismiss || target != androidx.compose.material3.SheetValue.Hidden
                },
            ),
            shape = RoundedCornerShape(
                topStart = colors.sheetRadius,
                topEnd = colors.sheetRadius,
            ),
            containerColor = (containerColor ?: colors.cardSurface).copy(alpha = 1f),
        ) {
            content()
        }
    }
}

/**
 * Dialog xác nhận COUI: OverlayDialog + DialogButtonBar. Hành động nguy
 * hiểm đặt ở [neutralText] (COUI vẽ màu error), hành động chính thường ở
 * [positiveText] với recommended. Chỉ dùng trong nhánh style=coui và dưới
 * [CouiOverlayHost]; nhánh m3 nơi gọi giữ AlertDialog cũ.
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
 * style=coui dùng OverlayDialog gốc + DialogButtonBar (negative/positive,
 * hành động nguy hiểm ở neutral màu error, nút chính recommended), blur
 * vật liệu tự lấy qua LocalPanelMaterialBlur của khung trang/host, không
 * truyền backgroundModifier/backgroundColor/materialStroke và không nền
 * cardBackground mờ chồng chữ. style=m3 giữ AlertDialog tương đương.
 * [customContent] là ruột tuỳ biến (ô nhập, danh sách chọn…) nằm giữa
 * summary và hàng nút; ở COUI nó vào customContent slot của OverlayDialog
 * (tự co/cuộn khi panel hết chiều cao, hàng nút luôn thấy). Slot đó thư
 * viện KHÔNG đệm ngang (chỉ đệm đáy 8dp; tiêu đề/tóm tắt mới đệm ngang
 * DialogDefaults.insideMargin.width = 24dp, hàng chọn COUI cũng 24dp),
 * nên helper bọc ruột bằng đúng lề ngang 24dp đó: ô nhập/chữ không còn
 * sát hai cạnh panel (lỗi dialog Thêm link ở DownloadsScreen, ruột cũ
 * fillMaxWidth không đệm). Hàng preference trong ruột đã có insideMargin
 * ngang riêng thì nơi gọi đặt ngang 0 để chữ vẫn đúng 24dp, không đệm
 * đôi. Nhánh M3 AlertDialog tự đệm vùng text nên không bọc thêm.
 * Đóng bằng ấn ngoài/Back chạy hết animation ra rồi mới gọi [onDismiss]
 * và [show] cho nơi gọi giữ dialog luôn composed (xem [GuardSheet]).
 *
 * Điều kiện nhánh COUI: phải nằm dưới một Scaffold COUI (CouiOverlayHost
 * của shell/module hoặc CouiPage) — Overlay* không có Scaffold thì không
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
    customContent: (@Composable () -> Unit)? = null,
) {
    val colors = AquamorphicTheme.colors
    var hideRequested by remember { mutableStateOf(false) }
    if (colors.isCoui) {
        OverlayDialog(
            show = show && !hideRequested,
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
        return
    }
    if (!show) return
    // Nhánh Material 3 tương đương: AlertDialog nền đặc alpha 1, nút
    // AppButton trong suốt bậc Small như các dialog M3 hiện có.
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (allowDismiss) onDismiss() },
        modifier = modifier,
        containerColor = colors.cardSurface.copy(alpha = 1f),
        title = {
            androidx.compose.material3.Text(
                title,
                color = colors.textPrimary,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            )
        },
        text = if (summary == null && customContent == null) {
            null
        } else {
            {
                // Ruột tuỳ biến có thể chứa LazyColumn tự cuộn: không bọc
                // verticalScroll ngoài kẻo đo chiều cao vô hạn.
                Column(
                    if (customContent == null) {
                        Modifier.verticalScroll(rememberScrollState())
                    } else {
                        Modifier
                    }
                ) {
                    if (summary != null) {
                        androidx.compose.material3.Text(
                            summary,
                            color = colors.textSecondary,
                        )
                    }
                    if (customContent != null) {
                        if (summary != null) Spacer(Modifier.height(12.dp))
                        customContent()
                    }
                }
            }
        },
        confirmButton = {
            Row {
                if (neutralText != null) {
                    AppButton(
                        label = neutralText,
                        onClick = onNeutral,
                        kind = AppButtonKind.DANGER,
                        small = true,
                        enabled = neutralEnabled,
                    )
                }
                if (positiveText != null) {
                    AppButton(
                        label = positiveText,
                        onClick = onPositive,
                        kind = AppButtonKind.TRANSPARENT,
                        small = true,
                        enabled = positiveEnabled,
                    )
                }
            }
        },
        dismissButton = negativeText?.let { label ->
            {
                AppButton(
                    label = label,
                    onClick = onNegative,
                    kind = AppButtonKind.TRANSPARENT,
                    small = true,
                    enabled = negativeEnabled,
                )
            }
        },
    )
}
