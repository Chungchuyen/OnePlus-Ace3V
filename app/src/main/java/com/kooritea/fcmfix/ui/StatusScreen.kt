package com.kooritea.fcmfix.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import com.kooritea.fcmfix.ui.model.Page
import com.kooritea.fcmfix.ui.model.Row
import com.kooritea.fcmfix.ui.model.RowKind
import com.kooritea.fcmfix.ui.model.Summary
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Card as CouiCard
import io.github.suqi8.coui.kmp.basic.TextButton as CouiTextButton
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.kooritea.fcmfix.util.SelfCheck.Level

/** A page's rows as cards: each section's checks share one card; notes stand alone. */
sealed interface Block {
    data class Header(val title: String) : Block
    data class Checks(val rows: List<Row>) : Block
    data class Note(val text: String) : Block
}

fun blocks(rows: List<Row>): List<Block> {
    val blocks = ArrayList<Block>()
    var checks = ArrayList<Row>()
    fun flush() {
        if (checks.isNotEmpty()) blocks += Block.Checks(checks)
        checks = ArrayList()
    }
    for (row in rows) {
        when (row.kind) {
            RowKind.SECTION -> {
                flush()
                blocks += Block.Header(row.title)
            }
            RowKind.NOTE -> {
                flush()
                blocks += Block.Note(row.detail)
            }
            RowKind.CHECK, RowKind.EVENT -> checks += row
        }
    }
    flush()
    return blocks
}

@Composable
fun StatusTab(state: AppUiState, actions: AppActions, nav: Navigation, modifier: Modifier = Modifier) {
    val report = state.report
    var systemExpanded by rememberSaveable { mutableStateOf(false) }
    TabScaffold(
        // v1.7.7: tiêu đề là tên module, không còn tên tab.
        titleText = "FCMfix ColorOS",
        modifier = modifier,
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
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 12.dp, bottom = 128.dp)) {
                item { SummaryCard(if (state.loading) null else report?.summary()) }
                if (report == null || state.loading) return@LazyColumn
                item { StatusMetrics(state) }
                for (block in blocks(report.rows(Page.OVERVIEW).filterNot { it.technical })) {
                    when (block) {
                        is Block.Header -> item { SectionHeader(block.title) }
                        is Block.Note -> item { NoteText(block.text) }
                        is Block.Checks -> item {
                            CouiRowCard {
                                block.rows.forEach { row ->
                                    item {
                                        val action = row.action
                                        CheckRowItem(
                                            row,
                                            onClick = action?.let { { nav.run(it) } },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (report.rows.any { it.technical }) {
                    item { SectionHeader(stringResource(R.string.system_details)) }
                    item {
                        CouiRowCard {
                            item {
                                BasicComponent(
                                    title = stringResource(R.string.system_details_hint),
                                    endActions = {
                                        Text(
                                            stringResource(if (systemExpanded) R.string.collapse else R.string.expand),
                                            style = COUITheme.textStyles.bodyS,
                                            color = COUITheme.colorScheme.primary,
                                        )
                                    },
                                    onClick = { systemExpanded = !systemExpanded },
                                )
                            }
                            if (systemExpanded) {
                                report.rows.filter { it.technical && it.kind == RowKind.CHECK }
                                    .forEach { row -> item { CheckRowItem(row) } }
                            }
                        }
                    }
                }
                item { SectionHeader(stringResource(R.string.feedback)) }
                item { FeedbackCard(onCopy = nav.copy, onExport = actions::startExport) }
            }
        }
    }
}

/** The verdict at the top: the first problem, or the FCM connection when all is well. */
@Composable
fun SummaryCard(summary: Summary?, modifier: Modifier = Modifier) {
    val level = summary?.level ?: Level.UNKNOWN
    CouiCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = 16.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            if (summary == null) {
                com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress(modifier = Modifier.size(48.dp).padding(6.dp))
            } else {
                LevelIcon(level, size = 48.dp)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.status_overview),
                    style = COUITheme.textStyles.bodyS,
                    color = COUITheme.colorScheme.labelSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    summary?.title ?: stringResource(R.string.checking),
                    style = COUITheme.textStyles.headlineM,
                    color = COUITheme.colorScheme.labelPrimary,
                )
                summary?.detail?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        it.substringBefore('\n'),
                        style = COUITheme.textStyles.bodyM,
                        color = COUITheme.colorScheme.labelSecondary,
                    )
                }
                summary?.footer?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        it,
                        style = COUITheme.textStyles.bodyS,
                        color = COUITheme.colorScheme.labelSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusMetrics(state: AppUiState) {
    val status = state.report?.status
    val hooks = status?.hooks?.values?.sumOf { it.active?.size ?: 0 }
    val allowed = state.config?.let { config -> state.apps?.count { config.allows(it.packageName, it.includeFcm) } }
    val metrics = listOf(
        R.string.metric_allowed to allowed,
        R.string.metric_hooks to if (status?.answered == true) hooks else null,
        R.string.metric_attention to state.report?.problems?.size,
    )
    CouiCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            metrics.forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(
                        value?.toString() ?: "—",
                        style = COUITheme.textStyles.headlineM,
                        color = COUITheme.colorScheme.labelPrimary,
                    )
                    Text(
                        stringResource(label),
                        style = COUITheme.textStyles.bodyS,
                        color = COUITheme.colorScheme.labelSecondary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackCard(onCopy: () -> Unit, onExport: () -> Unit) {
    GroupCard {
        Text(
            stringResource(R.string.feedback_hint),
            Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            style = COUITheme.textStyles.bodyM,
            color = COUITheme.colorScheme.labelSecondary,
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CouiTextButton(
                text = stringResource(R.string.copy_results),
                onClick = onCopy,
            )
            CouiTextButton(
                text = stringResource(R.string.export_full),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = onExport,
            )
        }
    }
}
