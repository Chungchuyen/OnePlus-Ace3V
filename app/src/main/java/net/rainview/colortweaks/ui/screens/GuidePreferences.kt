package net.rainview.colortweaks.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.quicktoolbox.kt.guard.ui.components.GuideArrowPreference
import com.quicktoolbox.kt.guard.ui.components.GuideBasicComponent
import com.quicktoolbox.kt.guard.ui.components.GuideOverlayDropdownPreference
import com.quicktoolbox.kt.guard.ui.components.GuideSwitchPreference
import io.github.suqi8.coui.kmp.basic.BasicComponentDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.LocalCardListPosition

/**
 * Hàng preference của package này đi qua wrapper ẩn phụ đề hướng dẫn sau
 * icon chữ i (v1.4.3): trùng tên component gốc COUI để mọi chỗ gọi cũ tự
 * áp dụng; bên trong vẫn là component gốc thư viện, hành vi giữ nguyên.
 * Phụ đề trạng thái/giá trị thật vẫn hiện như cũ.
 */
@Composable
fun SwitchPreference(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    enabled: Boolean = true,
) = GuideSwitchPreference(
    checked, onCheckedChange, title, modifier, summary, startAction,
    endActions, bottomAction, insideMargin, enabled,
)

@Composable
fun ArrowPreference(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) = GuideArrowPreference(
    title, modifier, summary, startAction, endActions, bottomAction,
    insideMargin, onClick, enabled,
)

@Composable
fun BasicComponent(
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable (RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    cardListPosition: CardListPosition = LocalCardListPosition.current,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
) = GuideBasicComponent(
    modifier, title, summary, startAction, endActions, bottomAction,
    insideMargin, cardListPosition, onClick, role, holdDownState, enabled,
)

@Composable
fun OverlayDropdownPreference(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    enabled: Boolean = true,
    onSelectedIndexChange: ((Int) -> Unit)? = null,
) = GuideOverlayDropdownPreference(
    items, selectedIndex, title, modifier, summary, startAction,
    bottomAction, insideMargin, enabled, onSelectedIndexChange,
)

/** Overload nội dung tuỳ biến (trailing lambda) của BasicComponent gốc. */
@Composable
fun BasicComponent(
    modifier: Modifier = Modifier,
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable (RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    cardListPosition: CardListPosition = LocalCardListPosition.current,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) = GuideBasicComponent(
    modifier, startAction, endActions, bottomAction, insideMargin,
    cardListPosition, onClick, role, holdDownState, enabled, content,
)
