package com.kooritea.fcmfix.ui

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import io.github.suqi8.coui.kmp.basic.Card as CouiCard
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.CardListGroupScope
import io.github.suqi8.coui.kmp.basic.TagView
import io.github.suqi8.coui.kmp.basic.TagViewDefaults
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
    // Tiêu đề nhóm COUI gốc; nhịp 24dp trên / 8dp dưới do Card phía trên
    // (padding bottom 16dp) + PreferenceCategory tự lo, không spacer tay.
    PreferenceCategory(
        title = text,
        modifier = modifier,
        marginStartType = PreferenceCategoryMarginStartType.Small,
    )
}

/**
 * Grouped rows, as in the system settings. Card gốc COUI (lề trang 16dp,
 * khoảng dưới thẻ 16dp theo Skill); hàng preference thật sự đi qua
 * [CouiRowCard] để CardListGroup tự vẽ divider/bo góc.
 */
@Composable
fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CouiCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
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
fun NoteText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp),
        style = COUITheme.textStyles.bodyS,
        color = COUITheme.colorScheme.labelSecondary,
    )
}

/**
 * A check: result icon, name, details, and what to do about it in the
 * result's colour. Hàng preference gốc COUI (có hành động thì
 * ArrowPreference, không thì BasicComponent; gợi ý giữ màu mức độ ở
 * bottomAction).
 */
@Composable
fun CheckRowItem(row: Row, onClick: (() -> Unit)? = null) {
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
            modifier.size(size).clip(CircleShape).background(COUITheme.colorScheme.secondary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.trim().take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                color = COUITheme.colorScheme.labelPrimary,
            )
        }
    }
}

@Composable
fun Pill(text: String, container: Color, content: Color) {
    TagView(
        text = text,
        colors = TagViewDefaults.tagViewColors(
            containerColor = container,
            contentColor = content,
        ),
    )
}

/**
 * One row of a card that a lazy list draws item by item: the first item rounds the top
 * corners, the last the bottom ones.
 */
@Composable
fun Modifier.groupItem(index: Int, count: Int): Modifier {
    val radius = 24.dp
    val top = if (index == 0) radius else 0.dp
    val bottom = if (index == count - 1) radius else 0.dp
    return padding(horizontal = 16.dp)
        .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
        .background(COUITheme.colorScheme.cardBackground)
}
