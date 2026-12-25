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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import io.github.suqi8.coui.kmp.basic.SmallTopAppBar
import io.github.suqi8.coui.kmp.basic.SnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TopAppBar
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/**
 * Khung trang COUI. Mặc định là trang độc lập: Scaffold COUI + thanh tiêu đề
 * tự lo inset thanh trạng thái/điều hướng.
 *
 * [embedded] dùng khi trang lồng trong khung app chính (Scaffold ngoài đã có
 * thẻ tên app + thanh tab và đã trừ inset): không lồng thêm Scaffold COUI nữa
 * (lồng hai Scaffold làm nội dung tràn lên thẻ tên app, thẻ đầu bị che), chỉ
 * vẽ hàng tiêu đề COUI cố định rồi danh sách cuộn ngay dưới, không cộng inset
 * lần hai. Component trong [content] giữ nguyên COUI như trang độc lập.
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
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    val scrollBehavior = COUIScrollBehavior()
    val colors = COUITheme.colorScheme

    if (embedded) {
        Column(
            modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            if (topBarVisible) {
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
                            // v1.2.3: tiêu đề luôn cách nút trở về 12.dp; trước đây
                            // khi có nút trở về thì padding = 0 nên chữ dính sát nút.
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
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .scrollEndHaptic()
                        .overScrollVertical()
                        .fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                ) {
                    content()
                    item(key = "coui_page_tail") { Spacer(Modifier.height(32.dp)) }
                }
                if (snackbarHostState != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp),
                    ) {
                        SnackbarHost(state = snackbarHostState)
                    }
                }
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
                if (useLargeTitle) {
                    TopAppBar(
                        title = title,
                        subtitle = subtitle,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = navIcon,
                        actions = actions,
                    )
                } else {
                    SmallTopAppBar(
                        title = title,
                        subtitle = subtitle,
                        scrollBehavior = scrollBehavior,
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
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .fillMaxHeight(),
                contentPadding = padding,
            ) {
                content()
                item(key = "coui_page_tail") { Spacer(Modifier.height(32.dp)) }
            }
        }
    }
}
