package com.kooritea.fcmfix.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.quicktoolbox.kt.guard.ui.components.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quicktoolbox.kt.R
import com.kooritea.fcmfix.ui.data.InstalledApp
import com.kooritea.fcmfix.ui.data.ModuleConnection
import com.kooritea.fcmfix.ui.model.AppCheck
import com.kooritea.fcmfix.ui.model.AppVerdict
import com.kooritea.fcmfix.ui.model.ReportLanguage
import com.kooritea.fcmfix.ui.theme.levelColor
import com.quicktoolbox.kt.guard.ui.components.GuardSheet
import com.quicktoolbox.kt.guard.ui.components.HomeToMainButton
import com.quicktoolbox.kt.guard.ui.theme.AquamorphicTheme
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.basic.Chip as CouiChip
import io.github.suqi8.coui.kmp.basic.TextButton as CouiTextButton
import io.github.suqi8.coui.kmp.basic.topAppBarSearchContent
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.kooritea.fcmfix.util.SelfCheck.Level
import java.util.Locale

/** An installed app with its allow state and, once allowed, what system_server reports for it. */
data class AppItem(
    val app: InstalledApp,
    val allowed: Boolean,
    /** Allowed by the auto-allow switch rather than ticked by hand. */
    val auto: Boolean,
    /** Only for allowed apps system_server already reported. */
    val check: AppCheck?,
    val language: ReportLanguage = ReportLanguage(Locale.ENGLISH),
) {
    val verdict: AppVerdict? = check?.let { AppVerdict.of(it, language) }
    val attention: Boolean get() = allowed && verdict?.attention == true
}

fun appItems(state: AppUiState): List<AppItem> {
    val apps = state.apps ?: return emptyList()
    val config = state.config
    val checks = state.report?.status?.appChecks.orEmpty()
    return apps.map { app ->
        val allowed = config?.allows(app.packageName, app.includeFcm) == true
        AppItem(
            app, allowed,
            auto = config?.allowsAutomatically(app.packageName, app.includeFcm) == true,
            check = if (allowed) checks[app.packageName] else null,
            language = state.report?.language ?: ReportLanguage(Locale.getDefault()),
        )
    }
}

enum class AppFilter(val labelRes: Int) {
    ALL(R.string.filter_all), FCM(R.string.filter_fcm), ALLOWED(R.string.filter_allowed), ATTENTION(R.string.filter_attention);

    fun matches(item: AppItem): Boolean = when (this) {
        ALL -> true
        FCM -> item.app.includeFcm
        ALLOWED -> item.allowed
        ATTENTION -> item.attention
    }
}

fun AppItem.matches(query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase(Locale.ROOT)
    return app.label.lowercase(Locale.ROOT).contains(q) || app.packageName.lowercase(Locale.ROOT).contains(q)
}

/** "Push received 5 min ago". */
@Composable
fun pushText(lastPush: Long): String = stringResource(R.string.push_received, LocalRelativeTime.current(lastPush))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsTab(state: AppUiState, actions: AppActions, nav: Navigation, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
    val items = remember(state.apps, state.config, state.report) { appItems(state) }
    // Quy tắc chung danh sách chọn app: app đã cho phép lên đầu, phần
    // còn lại xếp theo tên (chỉ mục chữ cái tính trên phần còn lại).
    val shown = remember(items, query, filter) {
        items.filter { filter.matches(it) && it.matches(query) }
            .sortedWith(
                compareByDescending<AppItem> { it.allowed }
                    .thenBy {
                        com.quicktoolbox.kt.guard.ui.components.foldAppName(it.app.label)
                    }
                    .thenBy { it.app.packageName }
            )
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val editable = state.config != null
    val focus = remember { FocusRequester() }

    BackHandler(searching) {
        searching = false
        query = ""
    }
    TabScaffold(
        title = {
            if (searching) {
                LaunchedEffect(Unit) { focus.requestFocus() }
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            } else {
                Text(stringResource(R.string.tab_apps))
            }
        },
        titleText = stringResource(R.string.tab_apps),
        searchQuery = query,
        onSearchQueryChange = { query = it },
        searching = searching,
        onSearchingChange = { searching = it },
        modifier = modifier,
        scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(),
        navigationIcon = {
            if (AquamorphicTheme.colors.isCoui) {
                HomeToMainButton()
            } else if (searching) {
                IconButton(onClick = {
                    searching = false
                    query = ""
                }) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.search_close)) }
            }
        },
        actions = {
            if (AquamorphicTheme.colors.isCoui) {
                IconButton(onClick = nav.openSettings) { Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings)) }
            } else if (searching) {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.search_clear)) }
                }
            } else {
                IconButton(onClick = { searching = true }) { Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.search)) }
                IconButton(onClick = nav.openSettings) { Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings)) }
            }
        },
    ) { padding, searchState, scrollBehavior ->
        Box(Modifier.fillMaxSize()) {
        com.quicktoolbox.kt.guard.ui.components.AppPullToRefresh(
            isRefreshing = state.scanning && state.apps != null,
            onRefresh = actions::scanApps,
            modifier = Modifier.fillMaxSize(),
            topAppBarScrollBehavior = scrollBehavior,
            indicatorTopPadding = padding.calculateTopPadding(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
                    .then(if (searchState != null) Modifier.topAppBarSearchContent(searchState) else Modifier),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 12.dp,
                    bottom = if (AquamorphicTheme.colors.isCoui) 128.dp else 24.dp,
                    end = if (shown.size >= 12) 40.dp else 0.dp,
                ),
            ) {
                item {
                    AutoAllowCard(
                        checked = state.config?.autoAllowFcm == true,
                        enabled = editable,
                        onChange = actions::setAutoAllow,
                    )
                }
                item {
                    FilterRow(filter, items) { filter = it }
                }
                if (state.apps != null && shown.isNotEmpty()) {
                    item { NoteText(stringResource(R.string.apps_count, shown.size, items.size)) }
                }
                when {
                    state.apps == null -> item {
                        Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            com.quicktoolbox.kt.guard.ui.components.AppRefreshProgress()
                        }
                    }
                    shown.isEmpty() -> item {
                        Text(
                            if (filter == AppFilter.ATTENTION && query.isBlank()) stringResource(R.string.apps_no_problems) else stringResource(R.string.apps_no_matches),
                            Modifier.fillMaxWidth().padding(48.dp),
                            style = if (AquamorphicTheme.colors.isCoui) COUITheme.textStyles.bodyM
                            else MaterialTheme.typography.bodyMedium,
                            color = if (AquamorphicTheme.colors.isCoui) COUITheme.colorScheme.labelSecondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> itemsIndexed(shown, key = { _, item -> item.app.packageName }) { index, item ->
                        Column(Modifier.groupItem(index, shown.size, MaterialTheme.colorScheme.surfaceBright)) {
                            if (index > 0) RowDivider()
                            AppRowItem(
                                item,
                                index = index,
                                count = shown.size,
                                enabled = editable,
                                onToggle = { actions.setAllowed(item.app, it) },
                                onClick = { nav.openApp(item.app.packageName) },
                            )
                        }
                    }
                }
            }
        }
        // AlphabetIndexBar dùng chung: sao = nhóm đã cho phép ở đầu,
        // A-Z nhảy theo phần còn lại; offset gồm thẻ tự động + hàng lọc
        // + dòng đếm (nếu hiện) đứng trước danh sách app. Vùng thanh đo
        // từ vị trí thật của hàng app đầu tiên (AppAlphabetBarOverlay),
        // không phủ toàn trang và không đoán chiều cao thẻ/chip: thanh
        // chỉ nằm cạnh danh sách app, trên thanh tab nổi.
        val alphabetEntries = remember(shown) {
            shown.map { item ->
                com.quicktoolbox.kt.guard.ui.components.AppListEntry(
                    key = item.app.packageName,
                    pkg = item.app.packageName,
                    label = item.app.label,
                    selected = item.allowed,
                )
            }
        }
        com.quicktoolbox.kt.guard.ui.components.AppAlphabetBarOverlay(
            entries = alphabetEntries,
            listState = listState,
            modifier = Modifier.align(Alignment.TopEnd),
            indexOffset = 2 + if (state.apps != null && shown.isNotEmpty()) 1 else 0,
            topInset = padding.calculateTopPadding(),
            bottomInset = if (AquamorphicTheme.colors.isCoui) 112.dp else 0.dp,
        )
        }
    }
}

@Composable
private fun AutoAllowCard(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    if (AquamorphicTheme.colors.isCoui) {
        CouiRowCard(Modifier.padding(top = 8.dp)) {
            item {
                SwitchPreference(
                    checked = checked,
                    onCheckedChange = onChange,
                    title = stringResource(R.string.auto_allow_title),
                    summary = stringResource(R.string.auto_allow_hint),
                    enabled = enabled,
                )
            }
        }
        return
    }
    GroupCard(Modifier.padding(top = 8.dp)) {
        ListItem(
            modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(stringResource(R.string.auto_allow_title), fontWeight = FontWeight.Medium) },
            supportingContent = { Text(stringResource(R.string.auto_allow_hint)) },
            trailingContent = { AppSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
        )
    }
}

@Composable
private fun FilterRow(selected: AppFilter, items: List<AppItem>, onSelect: (AppFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (filter in AppFilter.entries) {
            val count = items.count { filter.matches(it) }
            if (filter == AppFilter.ATTENTION && count == 0 && filter != selected) continue
            if (AquamorphicTheme.colors.isCoui) {
                CouiChip(
                    selected = filter == selected,
                    onClick = { onSelect(filter) },
                    label = if (items.isEmpty()) stringResource(filter.labelRes)
                    else "${stringResource(filter.labelRes)} $count",
                )
            } else {
                FilterChip(
                    selected = filter == selected,
                    onClick = { onSelect(filter) },
                    label = { Text(if (items.isEmpty()) stringResource(filter.labelRes) else "${stringResource(filter.labelRes)} $count") },
                )
            }
        }
    }
}

@Composable
fun AppRowItem(
    item: AppItem,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    index: Int = 0,
    count: Int = 1,
) {
    val verdict = item.verdict
    if (AquamorphicTheme.colors.isCoui) {
        val problem = verdict?.text
        val lastPush = item.check?.lastPush ?: 0
        BasicComponent(
            startAction = { AppIcon(item.app.packageName, item.app.label, size = 24.dp) },
            endActions = {
                AppSwitch(checked = item.allowed, onCheckedChange = onToggle, enabled = enabled)
            },
            cardListPosition = when {
                count <= 1 -> CardListPosition.Full
                index == 0 -> CardListPosition.Head
                index == count - 1 -> CardListPosition.Tail
                else -> CardListPosition.Middle
            },
            onClick = onClick,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.app.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = COUITheme.textStyles.headlineXS,
                    color = COUITheme.colorScheme.labelPrimary,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.app.includeFcm) {
                    Spacer(Modifier.width(6.dp))
                    Pill(
                        "FCM",
                        COUITheme.colorScheme.secondary,
                        COUITheme.colorScheme.primaryText,
                    )
                }
            }
            Text(
                item.app.packageName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = COUITheme.textStyles.bodyS,
                color = COUITheme.colorScheme.labelSecondary,
            )
            when {
                problem != null -> Text(
                    problem,
                    style = COUITheme.textStyles.bodyS,
                    color = levelColor(verdict.level),
                )
                item.allowed && lastPush > 0 -> Text(
                    pushText(lastPush),
                    style = COUITheme.textStyles.bodyS,
                    color = COUITheme.colorScheme.primary,
                )
            }
        }
        return
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { AppIcon(item.app.packageName, item.app.label) },
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (item.app.includeFcm) {
                    Spacer(Modifier.width(6.dp))
                    Pill("FCM", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        },
        supportingContent = {
            Column {
                Text(item.app.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                val problem = verdict?.text
                val lastPush = item.check?.lastPush ?: 0
                when {
                    problem != null -> Text(problem, color = levelColor(verdict.level), style = MaterialTheme.typography.bodySmall)
                    item.allowed && lastPush > 0 -> Text(
                        pushText(lastPush), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        trailingContent = { AppSwitch(checked = item.allowed, onCheckedChange = onToggle, enabled = enabled) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailSheet(item: AppItem?, state: AppUiState, actions: AppActions, nav: Navigation, onDismiss: () -> Unit) {
    // Always composed with a show flag (COUI skill, Dialogs and
    // sheets): item == null closes, the last item stays for the
    // slide-out instead of disposing the sheet mid-animation. No
    // dummy item before the first open (it would load an icon for a
    // fake package), so the content composes on first open only.
    var lastItem by remember { mutableStateOf<AppItem?>(null) }
    SideEffect { if (item != null) lastItem = item }
    val shown = item ?: lastItem
    GuardSheet(onDismiss = onDismiss, show = item != null) {
        if (shown != null) {
            AppDetailContent(
                shown,
                editable = state.config != null,
                onToggle = { actions.setAllowed(shown.app, it) },
                onOpenSettings = { nav.openAppSettings(shown.app.packageName) },
                onExport = {
                    onDismiss()
                    actions.export(shown.app.packageName)
                },
                exportable = state.connection is ModuleConnection.State.Bound,
            )
        }
    }
}


/** The sheet's content, apart so screenshot tests can render it without a window. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDetailContent(
    item: AppItem,
    editable: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onExport: () -> Unit,
    exportable: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(item.app.packageName, item.app.label, size = 56.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(item.app.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(item.app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.app.includeFcm || item.auto) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (item.app.includeFcm) {
                            Pill(stringResource(R.string.filter_fcm), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                        if (item.auto) {
                            Pill(stringResource(R.string.auto_allowed), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (AquamorphicTheme.colors.isCoui) {
            CouiRowCard {
                item {
                    SwitchPreference(
                        checked = item.allowed,
                        onCheckedChange = onToggle,
                        title = stringResource(R.string.allow),
                        summary = allowSummary(item),
                        enabled = editable,
                    )
                }
            }
        } else {
            GroupCard {
                ListItem(
                    modifier = Modifier.clickable(enabled = editable) { onToggle(!item.allowed) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(stringResource(R.string.allow), fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(allowSummary(item)) },
                    trailingContent = { AppSwitch(checked = item.allowed, onCheckedChange = onToggle, enabled = editable) },
                )
            }
        }
        val check = item.check
        val verdict = item.verdict
        if (check != null && verdict != null) {
            SectionHeader(stringResource(R.string.since_boot))
            if (AquamorphicTheme.colors.isCoui) {
                CouiRowCard {
                    item { DetailRow(verdict.notify.level, stringResource(R.string.notifications), verdict.notify.text, verdict.notify.hint) }
                    verdict.bucket?.let {
                        item {
                            DetailRow(it.level, stringResource(R.string.standby_bucket), it.text.substringAfter(item.language.text("Standby bucket: ", "Nhóm chờ: ")), it.hint)
                        }
                    }
                    item {
                        DetailRow(
                            if (check.lastPush > 0) Level.OK else Level.INFO, stringResource(R.string.push),
                            if (check.lastPush == 0L) stringResource(R.string.push_none) else stringResource(R.string.push_count, pushText(check.lastPush), check.pushCount),
                            null,
                        )
                    }
                    item {
                        DetailRow(
                            Level.INFO, stringResource(R.string.process),
                            when {
                                check.running -> stringResource(R.string.process_running)
                                check.stopped -> stringResource(R.string.process_stopped)
                                else -> stringResource(R.string.process_not_running)
                            },
                            null,
                        )
                    }
                }
            } else GroupCard {
                DetailRow(verdict.notify.level, stringResource(R.string.notifications), verdict.notify.text, verdict.notify.hint)
                verdict.bucket?.let {
                    RowDivider()
                    DetailRow(it.level, stringResource(R.string.standby_bucket), it.text.substringAfter(item.language.text("Standby bucket: ", "Nhóm chờ: ")), it.hint)
                }
                RowDivider()
                DetailRow(
                    if (check.lastPush > 0) Level.OK else Level.INFO, stringResource(R.string.push),
                    if (check.lastPush == 0L) stringResource(R.string.push_none) else stringResource(R.string.push_count, pushText(check.lastPush), check.pushCount),
                    null,
                )
                RowDivider()
                DetailRow(
                    Level.INFO, stringResource(R.string.process),
                    when {
                        check.running -> stringResource(R.string.process_running)
                        check.stopped -> stringResource(R.string.process_stopped)
                        else -> stringResource(R.string.process_not_running)
                    },
                    null,
                )
            }
            NoteText(stringResource(R.string.push_explanation))
        } else {
            NoteText(
                if (item.allowed) stringResource(R.string.app_waiting) else stringResource(R.string.app_allow_hint),
                Modifier.padding(top = 8.dp),
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (AquamorphicTheme.colors.isCoui) {
                CouiTextButton(
                    text = stringResource(R.string.app_settings),
                    onClick = onOpenSettings,
                )
                if (item.allowed && exportable) {
                    CouiTextButton(
                        text = stringResource(R.string.export_report),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        onClick = onExport,
                    )
                }
            } else {
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.app_settings))
            }
            if (item.allowed && exportable) {
                FilledTonalButton(onClick = onExport, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(painterResource(R.drawable.ic_report), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.export_report))
                }
            }
            }
        }
    }
}

@Composable
private fun allowSummary(item: AppItem): String = when {
    item.auto -> stringResource(R.string.allow_auto_hint)
    item.allowed -> stringResource(R.string.allow_enabled_hint)
    item.app.includeFcm -> stringResource(R.string.allow_fcm_hint)
    else -> stringResource(R.string.allow_no_fcm_hint)
}

@Composable
private fun DetailRow(level: Level, title: String, text: String, hint: String?) {
    if (AquamorphicTheme.colors.isCoui) {
        BasicComponent(
            title = text,
            startAction = { LevelIcon(level, size = 24.dp) },
            bottomAction = hint?.let { hintText ->
                {
                    Text(
                        hintText,
                        style = COUITheme.textStyles.bodyS,
                        color = levelColor(level),
                    )
                }
            },
            endActions = {
                Text(
                    title,
                    style = COUITheme.textStyles.bodyS,
                    color = COUITheme.colorScheme.labelSecondary,
                )
            },
        )
        return
    }
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { LevelIcon(level, size = 36.dp) },
        overlineContent = { Text(title) },
        headlineContent = { Text(text) },
        supportingContent = hint?.let { { Text(it, color = levelColor(level), style = MaterialTheme.typography.bodySmall) } },
    )
}
