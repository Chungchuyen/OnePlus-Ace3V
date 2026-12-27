package com.kooritea.fcmfix.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import com.kooritea.fcmfix.ui.model.Page
import com.kooritea.fcmfix.ui.model.Row
import com.kooritea.fcmfix.ui.model.RowKind
import com.kooritea.fcmfix.ui.theme.eventColor
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.Chip as CouiChip
import io.github.suqi8.coui.kmp.basic.TextButton as CouiTextButton
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.PreferenceCategoryMarginStartType
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.kooritea.fcmfix.util.SelfCheck.EventKind

enum class EventFilter(val labelRes: Int, val kinds: Set<EventKind>) {
    FCM(R.string.event_fcm, setOf(EventKind.FCM_UP, EventKind.FCM_RECONNECT, EventKind.FCM_DOWN)),
    NETWORK(R.string.event_network, setOf(EventKind.NETWORK)),
    DEVICE(R.string.event_device, setOf(EventKind.SCREEN, EventKind.DOZE)),
    PUSH(R.string.push, setOf(EventKind.PUSH)),
}

data class TimelineDay(val label: String, val events: List<Row>)

/** The EVENTS rows as notes above, one group per day, and the ring-overflow notes below. */
data class Timeline(val intro: List<String>, val days: List<TimelineDay>, val notes: List<String>)

fun timeline(rows: List<Row>): Timeline {
    val intro = ArrayList<String>()
    val days = ArrayList<TimelineDay>()
    val notes = ArrayList<String>()
    var label: String? = null
    var events = ArrayList<Row>()
    var seenTitle = false
    for (row in rows) {
        when (row.kind) {
            RowKind.SECTION -> {
                // The first section is the page title, "Recent events"; the others are days.
                if (!seenTitle) {
                    seenTitle = true
                    continue
                }
                label?.let { days += TimelineDay(it, events) }
                label = row.title
                events = ArrayList()
            }
            RowKind.NOTE -> if (label == null) intro += row.detail else notes += row.detail
            RowKind.EVENT -> events += row
            RowKind.CHECK -> Unit
        }
    }
    label?.let { days += TimelineDay(it, events) }
    return Timeline(intro, days, notes)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TimelineTab(state: AppUiState, actions: AppActions, nav: Navigation, modifier: Modifier = Modifier) {
    var hidden by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val rows = state.report?.rows(Page.EVENTS).orEmpty()
    val timeline = remember(rows) { timeline(rows) }
    TabScaffold(
        title = { Text(stringResource(R.string.tab_timeline)) },
        titleText = stringResource(R.string.tab_timeline),
        modifier = modifier,
        scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(),
        actions = {
            IconButton(onClick = actions::refreshStatus, enabled = !state.refreshing) {
                if (state.refreshing) {
                    com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(small = true)
                } else {
                    Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.refresh))
                }
            }
            IconButton(onClick = nav.openSettings) { Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings)) }
        },
    ) { padding, _, scrollBehavior ->
        com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
            isRefreshing = state.refreshing && !state.loading,
            onRefresh = actions::refreshStatus,
            modifier = Modifier.fillMaxSize(),
            topAppBarScrollBehavior = scrollBehavior,
            indicatorTopPadding = padding.calculateTopPadding(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 12.dp, bottom = if (AquamorphicTheme.colors.isCoui) 104.dp else 24.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (filter in EventFilter.entries) {
                            val shown = filter.name !in hidden
                            if (AquamorphicTheme.colors.isCoui) {
                                CouiChip(
                                    selected = shown,
                                    onClick = { hidden = if (shown) hidden + filter.name else hidden - filter.name },
                                    label = stringResource(filter.labelRes),
                                )
                            } else {
                                FilterChip(
                                    selected = shown,
                                    onClick = { hidden = if (shown) hidden + filter.name else hidden - filter.name },
                                    label = { Text(stringResource(filter.labelRes)) },
                                )
                            }
                        }
                    }
                }
                when {
                    state.loading -> item {
                        Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress()
                        }
                    }
                    rows.isEmpty() -> item {
                        NoteText(stringResource(R.string.timeline_unavailable))
                    }
                    else -> {
                        timeline.intro.forEach { item { NoteText(it) } }
                        val kinds = EventFilter.entries.filter { it.name in hidden }.flatMap { it.kinds }.toSet()
                        if (timeline.days.isNotEmpty() && timeline.days.all { day -> day.events.all { it.eventKind in kinds } }) {
                            item {
                                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        stringResource(R.string.timeline_empty_filter),
                                        style = if (AquamorphicTheme.colors.isCoui) COUITheme.textStyles.bodyL
                                        else MaterialTheme.typography.bodyLarge,
                                        color = if (AquamorphicTheme.colors.isCoui) COUITheme.colorScheme.labelPrimary
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (AquamorphicTheme.colors.isCoui) {
                                        CouiTextButton(
                                            text = stringResource(R.string.filter_reset),
                                            onClick = { hidden = emptySet() },
                                        )
                                    } else {
                                        com.quicktoolbox.kt.guard.ui.components.AppButton(
    label = stringResource(R.string.filter_reset),
    onClick = { hidden = emptySet() },
    kind = com.quicktoolbox.kt.guard.ui.components.AppButtonKind.TRANSPARENT,
    small = true,
)
                                    }
                                }
                            }
                        }
                        for (day in timeline.days) {
                            val events = day.events.filter { it.eventKind !in kinds }
                            if (events.isEmpty()) continue
                            stickyHeader { DayHeader(day.label) }
                            itemsIndexed(events) { index, row -> EventItem(row, index, events.size) }
                        }
                        timeline.notes.forEach { item { NoteText(it) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(label: String) {
    if (AquamorphicTheme.colors.isCoui) {
        PreferenceCategory(
            title = label,
            modifier = Modifier.fillMaxWidth()
                .background(COUITheme.colorScheme.backgroundWithCard),
            marginStartType = PreferenceCategoryMarginStartType.Small,
        )
        return
    }
    Text(
        label,
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun EventItem(row: Row, index: Int, count: Int) {
    val color = eventColor(row.eventKind)
    val textColor = when (row.eventKind) {
        EventKind.FCM_UP, EventKind.FCM_RECONNECT, EventKind.FCM_DOWN -> color
        EventKind.PUSH -> if (AquamorphicTheme.colors.isCoui) COUITheme.colorScheme.labelSecondary
        else MaterialTheme.colorScheme.onSurfaceVariant
        else -> if (AquamorphicTheme.colors.isCoui) COUITheme.colorScheme.labelPrimary
        else MaterialTheme.colorScheme.onSurface
    }
    Row(
        Modifier.groupItem(index, count, MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            row.title,
            Modifier.widthIn(min = 64.dp),
            style = if (AquamorphicTheme.colors.isCoui) {
                COUITheme.textStyles.bodyS.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            },
            color = if (AquamorphicTheme.colors.isCoui) COUITheme.colorScheme.labelSecondary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            softWrap = false,
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Text(
            row.detail,
            Modifier.weight(1f),
            style = if (AquamorphicTheme.colors.isCoui) COUITheme.textStyles.bodyM
            else MaterialTheme.typography.bodyMedium,
            color = textColor,
        )
    }
}
