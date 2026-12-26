package com.quicktoolbox.kt.guard.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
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
    Box(modifier) {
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
 * tắt defaultWindowInsetsPadding để không đội khoảng đáy hai lần.
 * [allowDismiss] = false khi đang chạy việc không được đóng (log flash).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    allowDismiss: Boolean = true,
    containerColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val colors = AquamorphicTheme.colors
    if (colors.isCoui) {
        OverlayBottomSheet(
            show = true,
            modifier = modifier,
            onDismissRequest = onDismiss,
            showDragHandle = true,
            allowDismiss = allowDismiss,
            defaultWindowInsetsPadding = false,
        ) {
            content()
        }
    } else {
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
 */
@Composable
fun CouiConfirmDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    negativeText: String? = null,
    onNegative: () -> Unit = onDismiss,
    positiveText: String? = null,
    onPositive: () -> Unit = {},
    neutralText: String? = null,
    onNeutral: () -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    OverlayDialog(
        show = true,
        modifier = modifier,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        content()
        DialogButtonBar(
            negative = negativeText?.let {
                DialogButtonBarAction(it, onClick = onNegative)
            },
            positive = positiveText?.let {
                DialogButtonBarAction(it, recommended = neutralText == null, onClick = onPositive)
            },
            neutral = neutralText?.let {
                DialogButtonBarAction(it, onClick = onNeutral)
            },
        )
    }
}
