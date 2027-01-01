package net.rainview.colortweaks.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.SnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBar
import io.github.suqi8.coui.kmp.basic.glowScrollOffsetPx
import io.github.suqi8.coui.kmp.blur.TopAppBarGlow
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPanelMaterialBlur
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import com.quicktoolbox.kt.guard.ui.components.CouiGlowHeader
import com.quicktoolbox.kt.ui.LocalPageBackdrop
import com.quicktoolbox.kt.ui.rememberPageBackdrop
import com.quicktoolbox.kt.ui.rememberPopupMaterialBlur
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * Bật/tắt ghi backdrop + kính mờ đầu trang của [CouiPage]. Pager
 * ColorTweaks tắt trong lúc trượt trang: mỗi trang tự ghi backdrop
 * trong vùng đang bị pager dịch chuyển, bản ghi vẽ lệch vị trí so
 * với nội dung thật nên chữ chồng bóng/nhân đôi trong lúc trượt
 * (Nguyễn báo video v1.6.4). Tab chính không bị vì khung chính ghi
 * một bản cố định bao ngoài pager, bản ghi không dịch chuyển.
 * Trang yên vị thì bật lại, kính mờ đầu trang như cũ; trong lúc
 * trượt thanh tiêu đề dùng nền đặc.
 */
val LocalCouiBackdropEnabled = compositionLocalOf { true }

/**
 * Khung trang COUI. Mặc định là trang độc lập: Scaffold COUI + thanh tiêu đề
 * tự lo inset thanh trạng thái/điều hướng.
 *
 * [embedded] dùng khi trang lồng trong khung app chính (Scaffold ngoài đã có
 * thẻ tên app + thanh tab): không lồng thêm Scaffold COUI nữa, hàng tiêu đề
 * COUI (nếu hiện) phủ trên danh sách cuộn qua dưới nó. [embeddedTopInset] là
 * chiều cao thẻ tên app của khung: khoảng chừa nằm trong contentPadding của
 * danh sách (không padding Box bao ngoài) nên nội dung tràn cuộn chui dưới
 * thẻ tên app, kính mờ của khung lấy mẫu nội dung thật như Skill COUI, mục
 * đầu vẫn bắt đầu dưới thẻ, không chồng nội dung. Component trong [content]
 * giữ nguyên COUI như trang độc lập.
 *
 * Kính mờ đầu trang (v1.4.0, như Coogle/Skill): backdrop ghi nội dung trang,
 * thanh trên trong suốt + TopAppBarGlow khi đã cuộn, danh sách tràn lên dưới
 * thanh trên (contentPadding chừa chỗ cho mục đầu) thay vì bị cắt dưới thanh.
 */
@Composable
fun CouiPage(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    useLargeTitle: Boolean = onBack == null,
    topBarVisible: Boolean = true,
    embedded: Boolean = false,
    // Khoảng chừa trên khi nhúng dưới header app chính (kính mờ đầu trang).
    embeddedTopInset: Dp = 0.dp,
    // Khoảng chừa dưới khi nhúng trên thanh tab chính (nội dung tràn xuống
    // dưới thanh tab, mục cuối vẫn cuộn lên được).
    embeddedBottomInset: Dp = 0.dp,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    listState: LazyListState = rememberLazyListState(),
    // Dialog/sheet của trang (Skill COUI: overlays, không đặt trong lazy
    // item kẻo cuộn khỏi màn hình là dialog bị dispose). Overlays nằm
    // trong Scaffold (popup host cho Overlay*) và được cấp
    // LocalPanelMaterialBlur từ backdrop trang, nhưng NGOÀI vùng ghi
    // backdrop để không tự lấy mẫu chính nó.
    overlays: @Composable () -> Unit = {},
    // Kéo xuống làm mới (v1.5.0, Skill COUI): chỉ truyền khi màn có dữ
    // liệu làm mới thật; null thì không gắn giả. Truyền scrollBehavior
    // của thanh trên cho PullToRefresh, header kính mờ vẫn ngoài vùng
    // ghi backdrop như cũ.
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    // Cho phép trang nhúng đặt vòng chỉ báo thấp hơn header cố định của
    // khung chính dù embeddedTopInset của danh sách đang là 0.
    refreshIndicatorTopPadding: Dp? = null,
    // Nội dung pager (v1.5.4, tab Tải xuống): segmented tabs + pager
    // không lồng được trong LazyColumn của trang (chiều cao vô hạn),
    // nên trang nhận nguyên khối composable thay cho danh sách chung.
    // Nhận khoảng chừa trên/dưới (thẻ tên app/thanh tab nổi) để từng
    // trang con tự cuộn + tự kéo-làm-mới, và scrollBehavior đã ghim
    // heightOffsetLimit = 0 khi embedded để pull-to-refresh từng trang
    // không ăn delta cuộn. Backdrop/overlays/snackbar giữ như trang
    // danh sách; onRefresh cấp trang để null khi dùng pagerContent.
    pagerContent: (@Composable (PaddingValues, ScrollBehavior) -> Unit)? = null,
    content: LazyListScope.() -> Unit = {},
) {
    val scrollBehavior = COUIScrollBehavior()
    // Không có TopAppBar thật đặt heightOffsetLimit (embedded: header
    // cố định CouiGlowHeader hoặc tắt hẳn topBarVisible=false như
    // Companion đi kèm/Tải xuống trong khung chính; độc lập mà tắt
    // thanh trên cũng vậy): mặc định -MAX_VALUE làm nestedScroll của
    // PullToRefresh/danh sách ăn toàn bộ delta cuộn lên vào thanh thu
    // gọn không tồn tại, trang kẹt không cuộn lên được, nội dung cuối
    // nằm dưới thanh tab nổi dù contentPadding đáy đã chừa đủ
    // (v1.5.3, cùng cơ chế v1.4.1 ở CouiGlowHeader). Ghim limit = 0:
    // pre-scroll không tiêu thụ delta, danh sách cuộn toàn trang, glow
    // vẫn lấy contentOffset từ post-scroll + sàn glow. Trang độc lập
    // có thanh trên thật thì TopAppBar tự đặt limit thu gọn, không ghim.
    if (embedded || !topBarVisible) {
        SideEffect {
            val state = scrollBehavior.state
            if (state.heightOffsetLimit != 0f) state.heightOffsetLimit = 0f
            if (state.heightOffset != 0f) state.heightOffset = 0f
        }
    }
    val colors = COUITheme.colorScheme
    // Trang nhúng không thanh tiêu đề riêng (Tải xuống/Companion trong
    // khung chính): dùng chung backdrop khung chính đã ghi toàn bộ pane
    // (LocalPageBackdrop), KHÔNG ghi thêm một backdrop riêng lồng bên
    // trong. Ghi lồng hai lớp làm nội dung pager/danh sách chỉ vào bản
    // ghi trong, bản ghi của khung lấy mẫu ra nền đen/trống nên thẻ tên
    // app cố định mất kính mờ khi cuộn, nội dung cắt sắc nét dưới thẻ
    // (Nguyễn báo v1.5.6 tab Tải xuống mục Cài đặt). Một bản ghi duy
    // nhất đúng Skill COUI mục Material blur: ghi trang một lần, header
    // cố định ngoài vùng ghi lấy mẫu, dialog/menu blur từ cùng bản ghi.
    // Trang nhúng còn thanh tiêu đề riêng thì giữ backdrop riêng như cũ
    // (thanh đó nằm trong pane, lấy mẫu bản ghi khung là tự lấy mẫu).
    val shellBackdrop = LocalPageBackdrop.current
    val ownBackdrop = rememberPageBackdrop()
    val backdropEnabled = LocalCouiBackdropEnabled.current
    val reuseShellBackdrop = embedded && !topBarVisible && shellBackdrop != null
    val backdrop = when {
        !backdropEnabled -> null
        reuseShellBackdrop -> shellBackdrop
        else -> ownBackdrop
    }
    val showGlow = backdrop != null
    // Chỉ ghi khi backdrop là của chính trang; dùng chung của khung thì
    // khung đã ghi pane này rồi, ghi lại là lồng hai lớp như lỗi trên.
    val recordBackdrop = !reuseShellBackdrop && backdrop != null
    val glowFloor = com.quicktoolbox.kt.guard.ui.components.glowFloorPx()
    val popupBlur = rememberPopupMaterialBlur(if (showGlow) backdrop else null)

    if (embedded) {
        val density = LocalDensity.current
        var headerHeight by remember { mutableStateOf(56.dp) }
        // Cấp blur vật liệu cho dialog/menu của trang: trang nhúng không
        // thanh riêng dùng chung bản ghi pane của khung (header cố định
        // ngoài vùng ghi, không tự lấy mẫu); trang nhúng còn thanh
        // riêng/độc lập dùng backdrop riêng, header và overlays ngoài
        // vùng ghi danh sách như Skill COUI.
        CompositionLocalProvider(
            LocalPageBackdrop provides backdrop,
            LocalPopupMaterialBlur provides popupBlur,
            LocalPanelMaterialBlur provides popupBlur,
        ) {
        Box(
            modifier
                .fillMaxSize()
                .background(colors.backgroundWithCard),
        ) {
            val embeddedList: @Composable () -> Unit = {
                // Ghi backdrop lên Box bao ngoài danh sách (mẫu Skill
                // COUI/Coogle), không ghi thẳng lên LazyColumn: ghi trên
                // scrollable làm bản ghi lệch nội dung thấy được khi
                // cuộn/overscroll, đầu trang chồng chữ/mất kính (v1.5.1).
                Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .scrollEndHaptic()
                        .overScrollVertical()
                        .then(
                            if (onRefresh == null) {
                                Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                            } else {
                                Modifier
                            }
                        )
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = embeddedTopInset +
                            (if (topBarVisible) headerHeight + 8.dp else 8.dp),
                        bottom = 16.dp + embeddedBottomInset,
                    ),
                ) {
                    content()
                    item(key = "coui_page_tail") { Spacer(Modifier.height(32.dp)) }
                }
                }
            }
            // Backdrop ghi ở Box CỐ ĐỊNH bọc ngoài PullToRefresh/pager
            // (Skill COUI scaffold.md): PullToRefresh gốc đẩy nội dung
            // xuống theo chiều cao header kéo, ghi backdrop bên trong
            // vùng bị đẩy làm gốc bản ghi trượt theo, glow đầu trang
            // lấy mẫu lệch đúng khoảng kéo -> nội dung chồng/nhân đôi
            // khi Thả/Đang làm mới (Bảo trì, Chặn quảng cáo v1.5.7).
            // Header/overlays vẫn ngoài vùng ghi, không tự lấy mẫu.
            Box(
                Modifier.fillMaxSize()
                    .then(if (recordBackdrop) Modifier.layerBackdrop(backdrop) else Modifier)
            ) {
            if (pagerContent != null) {
                // Pager không ghi backdrop riêng khi dùng chung bản ghi
                // khung (recordBackdrop=false): khung đã ghi toàn bộ
                // pane, thẻ tên app cố định lấy mẫu nội dung thật cuộn
                // dưới nó; ghi lồng thêm lớp nữa là mất kính mờ v1.5.6.
                Box(Modifier.fillMaxSize()) {
                    pagerContent(
                        PaddingValues(
                            0.dp,
                            embeddedTopInset +
                                (if (topBarVisible) headerHeight + 8.dp else 8.dp),
                            0.dp,
                            16.dp + embeddedBottomInset,
                        ),
                        scrollBehavior,
                    )
                }
            } else if (onRefresh != null) {
                com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                    topAppBarScrollBehavior = scrollBehavior,
                    // Vòng kéo-làm-mới dưới cả thẻ tên app của khung lẫn
                    // thanh tiêu đề riêng (nếu hiện), không chui sau kính.
                    indicatorTopPadding = refreshIndicatorTopPadding
                        ?: (embeddedTopInset + (if (topBarVisible) headerHeight else 0.dp)),
                ) { embeddedList() }
            } else {
                embeddedList()
            }
            }
            if (topBarVisible) {
                CouiGlowHeader(
                    backdrop = if (showGlow) backdrop else null,
                    scrollBehavior = scrollBehavior,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        // Thanh tiêu đề riêng nằm dưới thẻ tên app của
                        // khung; onSizeChanged sau padding để headerHeight
                        // chỉ là chiều cao thanh, không cộng inset hai lần
                        // vào contentPadding.
                        .padding(top = embeddedTopInset)
                        .onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = COUIIcons.Back,
                                    contentDescription = null,
                                    tint = colors.labelPrimary,
                                )
                            }
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                // Tiêu đề luôn cách nút trở về 12.dp.
                                .padding(start = 12.dp),
                        ) {
                            Text(
                                text = title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.labelPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    text = subtitle,
                                    fontSize = 13.sp,
                                    color = colors.labelSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        actions()
                    }
                }
            }
            if (snackbarHostState != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .padding(bottom = embeddedBottomInset),
                ) {
                    SnackbarHost(state = snackbarHostState)
                }
            }
            overlays()
        }
        }
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            AnimatedVisibility(
                visible = topBarVisible,
                enter = ColorOSMotion.expandEnter(),
                exit = ColorOSMotion.expandExit(),
            ) {
                val navIcon: @Composable () -> Unit = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = COUIIcons.Back,
                                contentDescription = null,
                                tint = colors.labelPrimary,  // COUI 2.0: onSurface -> labelPrimary
                            )
                        }
                    }
                }
                val barColor = if (showGlow) Color.Transparent else colors.backgroundWithCard
                val glow: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? =
                    if (showGlow) {
                        {
                            TopAppBarGlow(
                                backdrop = backdrop,
                                scrollOffsetPx = {
                                    maxOf(scrollBehavior.state.glowScrollOffsetPx, glowFloor)
                                },
                                isDark = colors.isDark,
                                baseColor = colors.backgroundWithCard,
                                enabled = true,
                            )
                        }
                    } else null
                if (useLargeTitle) {
                    TopAppBar(
                        title = title,
                        subtitle = subtitle,
                        color = barColor,
                        scrollBehavior = scrollBehavior,
                        glow = glow,
                        navigationIcon = navIcon,
                        actions = actions,
                    )
                } else {
                    SmallTopAppBar(
                        title = title,
                        subtitle = subtitle,
                        color = barColor,
                        scrollBehavior = scrollBehavior,
                        glow = glow,
                        navigationIcon = navIcon,
                        actions = actions,
                    )
                }
            }
        },
        snackbarHost = {
            if (snackbarHostState != null) {
                SnackbarHost(state = snackbarHostState)
            }
        },
    ) { innerPadding ->
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val effectiveTop = max(innerPadding.calculateTopPadding(), statusTop)
        val padding = remember(innerPadding, navBottom, effectiveTop) {
            object : PaddingValues {
                override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp =
                    innerPadding.calculateLeftPadding(layoutDirection)

                override fun calculateTopPadding(): Dp =
                    effectiveTop + 8.dp

                override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp =
                    innerPadding.calculateRightPadding(layoutDirection)

                override fun calculateBottomPadding(): Dp =
                    max(innerPadding.calculateBottomPadding(), navBottom)
            }
        }
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalPageBackdrop provides backdrop,
                LocalPopupMaterialBlur provides popupBlur,
                LocalPanelMaterialBlur provides popupBlur,
            ) {
                // Chỉ ghi nội dung cuộn vào backdrop; overlays/dialog
                // nằm ngoài vùng ghi (sibling bên dưới) để blur vật liệu
                // không tự lấy mẫu chính dialog.
                val pageList: @Composable () -> Unit = {
                    Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .scrollEndHaptic()
                            .overScrollVertical()
                            .then(
                                if (onRefresh == null) {
                                    Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                                } else {
                                    Modifier
                                }
                            )
                            .fillMaxSize(),
                        contentPadding = padding,
                    ) {
                        content()
                        item(key = "coui_page_tail") { Spacer(Modifier.height(32.dp)) }
                    }
                    }
                }
                // Backdrop ghi ở Box cố định ngoài PullToRefresh như
                // nhánh embedded (xem ghi chú ở đó): ghi bên trong
                // vùng bị header kéo đẩy xuống làm glow lấy mẫu lệch,
                // nội dung chồng/nhân đôi khi kéo làm mới.
                Box(
                    Modifier.fillMaxSize()
                        .then(if (showGlow) Modifier.layerBackdrop(backdrop) else Modifier)
                ) {
                if (pagerContent != null) {
                    pagerContent(padding, scrollBehavior)
                } else if (onRefresh != null) {
                    com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                        topAppBarScrollBehavior = scrollBehavior,
                        indicatorTopPadding = refreshIndicatorTopPadding
                            ?: padding.calculateTopPadding(),
                    ) { pageList() }
                } else {
                    pageList()
                }
                }
                overlays()
            }
        }
    }
}
