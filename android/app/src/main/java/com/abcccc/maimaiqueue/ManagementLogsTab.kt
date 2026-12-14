package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.PageGutter
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.TabPageHeader
import com.abcccc.maimaiqueue.phone.TextLink
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// 操作日志 of the management app (docs/plans/management-redesign-2026-12.md, 三 操作日志; mockup
// m_logs), as the player app's: the 30 title, what the log holds, the source filter that opens a
// sheet, the entries, 查看更早的操作日志 and pull to refresh. The server filters by source and
// pages by cursor (ManagementApi.fetchLogs), 50 at a time, as the old page did.

/** The sources, in the order of the website and the player app (logSourceDefinitions). */
private val MANAGEMENT_LOG_SOURCES = listOf(
    "ALL" to "全部来源",
    "ON_SITE_TERMINAL" to "现场终端",
    "QQ_BOT" to "QQ Bot",
    "SYSTEM_AUTOMATIC" to "系统自动",
    "MOBILE_APP" to "移动端",
    "WEBSITE_REMOTE" to "网页端",
    "MOBILE_DEVICE" to "移动设备",
    "MANAGEMENT_APP" to "管理端",
    // management-additions-api 一: commands sent from the web management console.
    "MANAGEMENT_WEB" to "网页端管理端"
)

private class ManagementLogsList(initialDate: String?) {
    var logs by mutableStateOf<List<ManagementLogEntry>>(emptyList())
    var nextCursor by mutableStateOf<Long?>(null)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var source by mutableStateOf("ALL")
    /**
     * The day whose log is read (C7; YYYY-MM-DD, all of that day's queues), today at first
     * (功能审查后的调整, 2026-12-14); null with a server without the additions, which lists the
     * current queue.
     */
    var date by mutableStateOf(initialDate)
    /** The newest page is to be read again once the reading under way ends. */
    var refreshWanted = false
    /** The terminal's newest entry and the queue's revision the list was last read for. */
    var readFor: Pair<String?, Long>? = null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManagementLogsTab(state: ManagementState) {
    val overview = state.overview
    val queueId = overview?.queueId
    // A server with the additions lists a day (all of its queues); an older one the current queue.
    val dayLogs = overview?.capabilities?.commandQueue == true
    val list = remember(queueId, dayLogs) { ManagementLogsList(if (dayLogs) managementToday() else null) }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    // A preview nobody waits for any more is taken back (功能审查后的调整).
    val rollback = remember(queueId) { ManagementRollbackFlow(abandon = state::cancelQuietly) }
    // Leaving the tab closes the sheets, and takes back a preview still being read.
    DisposableEffect(rollback) { onDispose { rollback.close() } }

    // Set below (readNewestAgain), used by load: the two call each other.
    lateinit var refreshNewest: () -> Unit

    fun load(reset: Boolean, onDone: () -> Unit = {}) {
        val id = queueId
        if (id == null || list.loading || list.loadingMore) {
            onDone()
            return
        }
        if (reset) list.loading = true else list.loadingMore = true
        val source = list.source
        val date = list.date
        scope.launch {
            runCatching {
                state.api().fetchLogs(
                    queueId = id,
                    before = if (reset) null else list.nextCursor,
                    limit = 50,
                    operationSource = source,
                    date = date
                )
            }.onSuccess { page ->
                // A filter changed meanwhile reads again; this answer is of the old one.
                if (source == list.source && date == list.date) {
                    // By cursor: a day's log can hold the same event twice (the server's rows).
                    list.logs = if (reset) page.logs.distinctBy { it.cursor } else managementAppendedLogs(list.logs, page.logs)
                    list.nextCursor = page.nextCursor
                    list.failed = false
                }
            }.onFailure { throwable ->
                // Leaving the tab cancels the read: nothing went wrong.
                if (throwable is kotlinx.coroutines.CancellationException) throw throwable
                if (reset && list.logs.isEmpty()) list.failed = true
                else state.fail(
                    throwable.message?.takeIf { it.isNotBlank() } ?: "操作日志读取失败",
                    MANAGEMENT_NOT_DONE_TITLE
                )
            }
            list.loading = false
            list.loadingMore = false
            if (source != list.source || date != list.date) load(reset = true) else if (list.refreshWanted) refreshNewest()
            onDone()
        }
    }

    /**
     * Reads the newest page again and puts it above what the list holds (the older pages the
     * reader went back to stay), so that the counts of R2 come from the list as it now is.
     */
    fun readNewestAgain() {
        list.refreshWanted = false
        val id = queueId ?: return
        if (list.loading || list.loadingMore) {
            list.refreshWanted = true
            return
        }
        if (list.logs.isEmpty()) {
            load(reset = true)
            return
        }
        list.loading = true
        val source = list.source
        val date = list.date
        scope.launch {
            runCatching {
                state.api().fetchLogs(queueId = id, before = null, limit = 50, operationSource = source, date = date)
            }.onSuccess { page ->
                if (source == list.source && date == list.date) {
                    val merged = managementRefreshedLogs(list.logs, list.nextCursor, page)
                    list.logs = merged.logs
                    list.nextCursor = merged.nextCursor
                }
            }.onFailure { throwable ->
                // The list stays as it was; the next change reads it again.
                if (throwable is kotlinx.coroutines.CancellationException) throw throwable
            }
            list.loading = false
            if (source != list.source || date != list.date) load(reset = true) else if (list.refreshWanted) readNewestAgain()
        }
    }
    refreshNewest = ::readNewestAgain

    LaunchedEffect(queueId, dayLogs) { load(reset = true) }
    // The queue changed or the terminal logged something new (its newest entry for 回溯): read
    // the newest entries again, so that 撤回此后的 N 项操作 and 无需回溯 are not of an old list.
    val latestEventId = overview?.rollback?.latestEventId
    val queueRevision = overview?.queueRevision ?: 0L
    LaunchedEffect(queueId, dayLogs, latestEventId, queueRevision) {
        val now = latestEventId to queueRevision
        val before = list.readFor
        list.readFor = now
        if (before != null && before != now) refreshNewest()
    }

    Box(Modifier.fillMaxSize().background(PageBackground).statusBarsPadding()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                if (state.configured) state.refresh()
                load(reset = true) { refreshing = false }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = PageGutter)) {
                item(key = "header") {
                    Column(Modifier.fillMaxWidth()) {
                        TabPageHeader("操作日志")
                        // The server's queue log (read_queue_logs) plus, from this version, the
                        // terminal's own records (contract 八: settings, profile changes, system
                        // records, kept from public pages and stripped of contacts), so no longer
                        // the website's “仅显示与公开排队状态有关的变动……” (2026-12-14).
                        // R1 of management-rollback: the second sentence where entries can be rolled back.
                        val rollbackOffered = overview?.rollback?.availableSinceMillis != null
                        Text(
                            "显示排队状态的变动，以及现场终端上的设置修改、玩家资料修改和系统记录，不包含联系方式。" +
                                if (rollbackOffered) "点按本次开启登记排队之后的一项操作，可以将排队状态回溯到这项操作刚完成时。" else "",
                            color = SecondaryText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // C7: the day (today first, then the days the server keeps).
                            val shownDate = list.date
                            if (shownDate != null) {
                                ManagementLogDateFilter(shownDate, managementLogDays(overview?.logDates.orEmpty())) { chosen ->
                                    if (chosen != list.date) {
                                        rollback.close()
                                        list.date = chosen
                                        list.logs = emptyList()
                                        list.nextCursor = null
                                        list.failed = false
                                        load(reset = true)
                                    }
                                }
                            }
                            ManagementLogSourceFilter(list.source) { chosen ->
                                if (chosen != list.source) {
                                    list.source = chosen
                                    list.logs = emptyList()
                                    list.nextCursor = null
                                    list.failed = false
                                    load(reset = true)
                                }
                            }
                        }
                    }
                }
                val filtering = list.source != "ALL"
                when {
                    queueId == null || (list.loading && list.logs.isEmpty()) -> item(key = "loading") {
                        ManagementLogsEmpty(null, "正在读取操作日志")
                    }
                    list.failed && list.logs.isEmpty() -> item(key = "failed") {
                        Column {
                            ManagementLogsEmpty("暂时无法读取操作日志", "队列状态仍可正常查看。请稍后重新读取操作日志。")
                            TextLink("重新读取") { load(reset = true) }
                        }
                    }
                    list.logs.isEmpty() -> item(key = "empty") {
                        ManagementLogsEmpty(
                            if (filtering) "这个筛选范围内没有操作日志" else "还没有可显示的操作日志",
                            "现场终端同步后发生的队列变动会显示在这里。"
                        )
                    }
                    else -> {
                        item(key = "gap") { Spacer(Modifier.height(12.dp)) }
                        // The list counts what came after an entry only where it starts at the newest.
                        val newestFirst = !filtering && (list.date == null || list.date == managementToday())
                        itemsIndexed(list.logs, key = { _, entry -> managementLogKey(entry) }) { index, entry ->
                            Column(Modifier.fillMaxWidth().managementLogListSlice(index == 0, index == list.logs.lastIndex)) {
                                if (index > 0) RowDivider()
                                // R1: “›” on what the queue can be rolled back to, whatever the day shown.
                                val rollbackable = overview != null && managementLogEntryRollbackable(
                                    entry,
                                    overview.rollback,
                                    overview.queueId,
                                    listIsCurrentQueue = list.date == null
                                )
                                ManagementLogEntryCard(
                                    entry,
                                    onClick = if (rollbackable) {
                                        {
                                            rollback.open(
                                                entry,
                                                managementOperationsAfter(
                                                    list.logs,
                                                    index,
                                                    complete = newestFirst,
                                                    latestEventId = state.overview?.rollback?.latestEventId
                                                )
                                            )
                                        }
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                        if (list.nextCursor != null) {
                            item(key = "more") {
                                Box(Modifier.padding(top = 8.dp)) {
                                    TextLink(if (list.loadingMore) "正在读取" else "查看更早的操作日志") {
                                        if (!list.loadingMore) load(reset = false)
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
    ManagementRollbackSheets(state, rollback, scope, onApplied = { refreshNewest() })
}

/**
 * The day (C7): 今天, or another day the server keeps the log of; drawn as the mockup's chip that
 * is on (light blue, outlined), and a tap opens the days in a sheet.
 */
@Composable
private fun ManagementLogDateFilter(selected: String, days: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(SoftBlue)
            .border(1.dp, ManagementOutlineBlue, RoundedCornerShape(18.dp))
            .clickable { open = true }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            managementLogDateLabel(selected),
            color = SystemBlue,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(18.dp))
    }
    if (open) {
        val choices = (days + selected).distinct().sortedDescending()
        AppSheet(onDismiss = { open = false }) {
            SheetTitle("日期")
            RowGroup {
                choices.forEachIndexed { index, day ->
                    if (index > 0) RowDivider(48.dp)
                    RadioRow(day == selected, managementLogDateLabel(day), null) {
                        onSelect(day)
                        open = false
                    }
                }
            }
            SheetTextButton("取消") { open = false }
        }
    }
}

/** 来源：… (.chips), blue while it filters; a tap opens the choices in a sheet. */
@Composable
private fun ManagementLogSourceFilter(selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val choice = MANAGEMENT_LOG_SOURCES.firstOrNull { it.first == selected } ?: MANAGEMENT_LOG_SOURCES.first()
    val filtering = choice != MANAGEMENT_LOG_SOURCES.first()
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (filtering) SoftBlue else CardBackground)
            .then(if (filtering) Modifier else Modifier.border(1.dp, Separator, RoundedCornerShape(18.dp)))
            .clickable { open = true }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "来源：${choice.second}",
            color = if (filtering) SystemBlue else PrimaryText,
            fontSize = 13.sp,
            fontWeight = if (filtering) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = if (filtering) SystemBlue else SecondaryText, modifier = Modifier.size(18.dp))
    }
    if (open) {
        AppSheet(onDismiss = { open = false }) {
            SheetTitle("来源")
            RowGroup {
                MANAGEMENT_LOG_SOURCES.forEachIndexed { index, option ->
                    if (index > 0) RowDivider(48.dp)
                    RadioRow(option == choice, option.second, null) {
                        onSelect(option.first)
                        open = false
                    }
                }
            }
            SheetTextButton("取消") { open = false }
        }
    }
}

/**
 * One entry (.le): title and source, what happened, then the time and the machine; with “›” at
 * the right where it opens 回溯排队状态 (.le.tap, R1).
 */
@Composable
private fun ManagementLogEntryCard(entry: ManagementLogEntry, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.CenterEnd
    ) {
        ManagementLogEntryText(entry, endPadding = if (onClick != null) 34.dp else 14.dp)
        if (onClick != null) {
            // The mockup's 14 chevron 10 from the edge: the 18 icon box (as DetailRow's) 8 from it.
            Box(Modifier.padding(end = 8.dp)) { RowChevron(18.dp) }
        }
    }
}

@Composable
private fun ManagementLogEntryText(entry: ManagementLogEntry, endPadding: androidx.compose.ui.unit.Dp) {
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = endPadding, top = 11.dp, bottom = 11.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(entry.title, color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(
                managementLogSourceWord(entry.operationSource),
                color = TertiaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        if (entry.detail.isNotBlank()) {
            Text(entry.detail, color = SecondaryText, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Text(
            joinDetail(managementLogTime(entry.occurredAtMillis), entry.machineName ?: entry.machineId?.let { "机台 $it" }.orEmpty()),
            color = TertiaryText,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}

@Composable
private fun ManagementLogsEmpty(title: String?, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 60.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (title != null) Text(title, color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(text, color = SecondaryText, fontSize = 11.5.sp, lineHeight = 16.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

/** One entry's part of the white log card (.log, no border) in a lazy list. */
private fun Modifier.managementLogListSlice(first: Boolean, last: Boolean): Modifier = drawBehind {
    val radius = 16.dp.toPx()
    val top = if (first) 0f else -radius * 2
    val bottom = if (last) size.height else size.height + radius * 2
    clipRect(0f, 0f, size.width, size.height) {
        drawRoundRect(CardBackground, topLeft = Offset(0f, top), size = Size(size.width, bottom - top), cornerRadius = CornerRadius(radius))
    }
}

/** Today's entries by the time alone (as the mockup's 22:41); earlier ones with the date, as the player app's. */
private fun managementLogTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    if (millis <= 0L) return ""
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    val clock = "%02d:%02d".format(time.hour, time.minute)
    return if (time.toLocalDate() == LocalDate.now(zone)) clock else "${time.monthValue}/${time.dayOfMonth} $clock"
}

internal fun managementLogSourceWord(value: String): String =
    MANAGEMENT_LOG_SOURCES.firstOrNull { it.first == value && value != "ALL" }?.second ?: value.ifBlank { "未知来源" }
