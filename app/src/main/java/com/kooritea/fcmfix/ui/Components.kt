package com.kooritea.fcmfix.ui

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.Card as CouiCard
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.CardListGroupScope
import io.github.suqi8.coui.kmp.basic.TagView
import io.github.suqi8.coui.kmp.basic.TagViewDefaults
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.kooritea.fcmfix.ui.data.IconSource
import com.kooritea.fcmfix.ui.model.Row
import com.kooritea.fcmfix.ui.theme.levelColor
import com.kooritea.fcmfix.util.SelfCheck.Level

val LocalIconSource = compositionLocalOf<IconSource> { IconSource.None }

/** "5 min ago"; screenshot tests replace it to get the same text on every run. */
val LocalRelativeTime = staticCompositionLocalOf<(Long) -> String> {
    { time -> DateUtils.getRelativeTimeSpanString(time).toString() }
}

/** Bo góc thẻ theo kiểu giao diện dùng chung (M3 24dp / COUI 28dp). */
val CardShape: RoundedCornerShape
    @Composable get() = RoundedCornerShape(com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme.colors.cardRadius)

fun levelIcon(level: Level): Int = when (level) {
    Level.OK -> R.drawable.ic_level_ok
    Level.WARN -> R.drawable.ic_level_warn
    Level.FAIL -> R.drawable.ic_level_fail
    Level.UNKNOWN -> R.drawable.ic_level_unknown
    Level.INFO -> R.drawable.ic_level_info
}

/** The check result as an icon in a tinted circle. */
@Composable
fun LevelIcon(level: Level, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val color = levelColor(level)
    Box(
        modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(levelIcon(level)), contentDescription = null, tint = color, modifier = Modifier.size(size * 0.6f))
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    if (AquamorphicTheme.colors.isCoui) {
        // Tiêu đề nhóm COUI gốc; nhịp 24dp trên / 8dp dưới do Card phía trên
        // (padding bottom 16dp) + PreferenceCategory tự lo, không spacer tay.
        PreferenceCategory(
            title = text,
            modifier = modifier,
            marginStartType = PreferenceCategoryMarginStartType.Small,
        )
        return
    }
    Text(
        text,
        modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * Grouped rows, as in the system settings. Kiểu COUI dùng Card gốc COUI
 * (lề trang 16dp, khoảng dưới thẻ 16dp theo Skill); hàng preference thật
 * sự đi qua [CouiRowCard] để CardListGroup tự vẽ divider/bo góc.
 */
@Composable
fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val aqua = AquamorphicTheme.colors
    if (aqua.isCoui) {
        CouiCard(
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
        ) {
            Column(content = content)
        }
        return
    }
    Card(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = aqua.cardSurface),
        border = null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(content = content)
    }
}

/** Thẻ hàng COUI chuẩn: Card 16/16 + CardListGroup (divider gốc, không kẻ tay). */
@Composable
fun CouiRowCard(
    modifier: Modifier = Modifier,
    content: CardListGroupScope.() -> Unit,
) {
    CouiCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
    ) {
        CardListGroup(content = content)
    }
}

@Composable
fun RowDivider(startIndent: Dp = 72.dp) {
    // COUI: CardListGroup tự vẽ divider đúng vị trí, không kẻ thêm.
    if (AquamorphicTheme.colors.isCoui) return
    HorizontalDivider(Modifier.padding(start = startIndent), color = MaterialTheme.colorScheme.surfaceContainer)
}

@Composable
fun NoteText(text: String, modifier: Modifier = Modifier) {
    if (AquamorphicTheme.colors.isCoui) {
        Text(
            text = text,
            modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp),
            style = COUITheme.textStyles.bodyS,
            color = COUITheme.colorScheme.labelSecondary,
        )
        return
    }
    Text(
        text,
        modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A check: result icon, name, details, and what to do about it in the
 * result's colour. Kiểu COUI là hàng preference gốc (có hành động thì
 * ArrowPreference, không thì BasicComponent; gợi ý giữ màu mức độ ở
 * bottomAction), kiểu M3 giữ ListItem cũ. [onClick] là hành động của hàng
 * ở nhánh COUI; nhánh M3 vẫn nhận clickable qua [modifier] như trước.
 */
@Composable
fun CheckRowItem(row: Row, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    if (AquamorphicTheme.colors.isCoui) {
        val summary = row.detail.ifEmpty { null }
        val hint: (@Composable () -> Unit)? = row.hint?.let { hintText ->
            {
                Text(
                    text = hintText,
                    style = COUITheme.textStyles.bodyS,
                    color = levelColor(row.level),
                )
            }
        }
        if (onClick != null) {
            ArrowPreference(
                title = row.title,
                summary = summary,
                startAction = { LevelIcon(row.level, size = 24.dp) },
                bottomAction = hint,
                onClick = onClick,
            )
        } else {
            BasicComponent(
                title = row.title,
                summary = summary,
                startAction = { LevelIcon(row.level, size = 24.dp) },
                bottomAction = hint,
            )
        }
        return
    }
    ListItem(
        modifier = modifier,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { LevelIcon(row.level) },
        headlineContent = { Text(row.title, fontWeight = FontWeight.Medium) },
        supportingContent = {
            Column {
                if (row.detail.isNotEmpty()) Text(row.detail)
                row.hint?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = levelColor(row.level), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        trailingContent = if (row.action != null) {
            { Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null) }
        } else {
            null
        },
    )
}

/** The app's icon, or its first letter while the icon loads or when there is none. */
@Composable
fun AppIcon(packageName: String, label: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val source = LocalIconSource.current
    val icon by produceState(source.cached(packageName), packageName, source) {
        if (value == null) value = source.load(packageName)
    }
    val bitmap = icon
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = modifier.size(size))
    } else {
        Box(
            modifier.size(size).clip(CircleShape).background(
                if (AquamorphicTheme.colors.isCoui) COUITheme.colorScheme.secondary
                else MaterialTheme.colorScheme.secondaryContainer
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.trim().take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = if (AquamorphicTheme.colors.isCoui) COUITheme.colorScheme.labelPrimary
                else MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
fun Pill(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    if (AquamorphicTheme.colors.isCoui) {
        TagView(
            text = text,
            colors = TagViewDefaults.tagViewColors(
                containerColor = container,
                contentColor = content,
            ),
        )
        return
    }
    Text(
        text,
        modifier.clip(RoundedCornerShape(50)).background(container).padding(horizontal = 6.dp, vertical = 1.dp),
        style = MaterialTheme.typography.labelSmall,
        color = content,
    )
}

/**
 * One row of a card that a lazy list draws item by item: the first item rounds the top
 * corners, the last the bottom ones.
 */
@Composable
fun Modifier.groupItem(index: Int, count: Int, color: Color): Modifier {
    val coui = AquamorphicTheme.colors.isCoui
    val radius = if (coui) 24.dp else 20.dp
    val top = if (index == 0) radius else 0.dp
    val bottom = if (index == count - 1) radius else 0.dp
    val bg = if (coui) COUITheme.colorScheme.cardBackground else color
    return padding(horizontal = 16.dp)
        .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
        .background(bg)
}
