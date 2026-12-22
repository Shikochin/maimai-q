package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*
import com.abcccc.maimaiqueue.phone.SheetTopLine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.AuditLogGroup
import com.abcccc.maimaiqueue.LOG_FILTER_ALL
import com.abcccc.maimaiqueue.LOG_SOURCE_FILTER_OPTIONS
import com.abcccc.maimaiqueue.LogFilterOption
import com.abcccc.maimaiqueue.logSourceMatches
import com.abcccc.maimaiqueue.phone.LogFilterChip
import com.abcccc.maimaiqueue.player.LogEvent
import com.abcccc.maimaiqueue.player.LogLayout
import com.abcccc.maimaiqueue.player.LogRow
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.QueueSnapshot
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 操作日志 (design 2.6, mockup L1): the website's log, its two groups of filters and its sentences
// (QueueStatusPanel.vue, the logs section). Read when the tab opens and on pull to refresh only, so
// that the list being read does not move. Since 1.4.0 the rows are the visual log's (P1), grouped by
// day, and a row opens (P2, P3): docs/plans/log-visualisation-2026-12.md.

class LogsState {
    var logs by mutableStateOf<List<LogEvent>>(emptyList())
    var nextCursor by mutableStateOf<Long?>(null)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf(false)
    var queueId by mutableStateOf<String?>(null)
    // 机台, 类别 and 来源 (docs/plans/log-categories-titles-2026-12.md 一, 1.4.0), as the website's.
    var machineFilter by mutableStateOf(LOG_FILTER_ALL)
    var groupFilter by mutableStateOf(LOG_FILTER_ALL)
    var sourceFilter by mutableStateOf(LOG_FILTER_ALL)
    /** The entry opened (P2), over the list. */
    var opened by mutableStateOf<OpenedLogEntry?>(null)
    private var api: PlayerApi? = null

    /** loadCurrentLogs of the website: [reset] reads the newest page, otherwise the one before. */
    suspend fun load(api: PlayerApi, currentQueueId: String?, reset: Boolean) {
        if (currentQueueId == null || loading || loadingMore) return
        this.api = api
        if (reset) loading = true else loadingMore = true
        error = false
        try {
            val payload = withContext(Dispatchers.IO) {
                api.readQueueLogs(currentQueueId, 50, if (reset) null else nextCursor)
            }
            val page = payload.optJSONArray("logs")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map(QueueSnapshot::normalizeLogEvent)
            }.orEmpty()
            logs = if (reset || queueId != currentQueueId) page else logs + page.filter { event -> logs.none { it.eventId == event.eventId } }
            queueId = currentQueueId
            nextCursor = QueueSnapshot.toNonNegativeInteger(payload.opt("next_cursor"))
        } catch (_: Exception) {
            error = true
        } finally {
            loading = false
            loadingMore = false
        }
    }

    fun open(event: LogEvent) {
        opened = OpenedLogEntry(event, api, queueId)
    }

    /** 机台 lists only that machine's entries; those of the venue (no machine) are under 全部 alone. */
    fun filtered(machines: List<QueueMachine>): List<LogEvent> {
        val byMachine = when (machineFilter) {
            LOG_FILTER_ALL -> logs
            else -> logs.filter { event ->
                if (event.machineStableId != null) {
                    event.machineStableId == machineFilter
                } else {
                    !event.machineId.isNullOrEmpty() &&
                        event.machineId == machines.firstOrNull { (it.stableId ?: it.id) == machineFilter }?.id
                }
            }
        }
        return byMachine.filter { event ->
            (groupFilter == LOG_FILTER_ALL || event.operationGroup == groupFilter) &&
                logSourceMatches(event.operationSource, sourceFilter)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LogsTab(state: LogsState, machines: List<QueueMachine>, ownRegistrationIds: Set<String>, onRetry: () -> Unit, onMore: () -> Unit) {
    TabPageHeader("操作日志", OperationIcon.LOG)
    TestNoticeBox()
    Text(
        "操作日志记录加入排队、转至其他机台和结束本轮等操作，不显示联系方式或玩家资料。",
        color = SecondaryText,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(top = 4.dp)
    )
    // A machine the venue no longer has takes its filter back to 全部 (not an empty list under a
    // choice that is no longer offered).
    val machineValues = machines.map { it.stableId ?: it.id }
    LaunchedEffect(machineValues) {
        if (machineValues.isNotEmpty() && state.machineFilter != LOG_FILTER_ALL && state.machineFilter !in machineValues) {
            state.machineFilter = LOG_FILTER_ALL
        }
    }
    // One row of three filters; a tap opens its choices, each with what it holds (U54, log categories 一).
    // A long choice (类别：延后游玩和未到场) moves the next filter to a second row.
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(top = 12.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LogFilterChip(
            "机台",
            machines.map { LogFilterOption(it.stableId ?: it.id, "机台 ${it.id}") },
            state.machineFilter
        ) { state.machineFilter = it }
        LogFilterChip(
            "类别",
            AuditLogGroup.offered(withPlayerProfiles = false).map { LogFilterOption(it.name, it.label, it.description) },
            state.groupFilter
        ) { state.groupFilter = it }
        LogFilterChip("来源", LOG_SOURCE_FILTER_OPTIONS, state.sourceFilter) { state.sourceFilter = it }
    }
    val shown = state.filtered(machines)
    when {
        state.loading && state.logs.isEmpty() -> EmptyLog(null, "正在读取操作日志")
        state.error && state.logs.isEmpty() -> {
            EmptyLog("暂时无法读取操作日志", "队列状态仍可正常查看。请稍后重新读取操作日志。")
            TextLink("重新读取", onClick = onRetry)
        }
        shown.isEmpty() -> {
            // Older pages may still hold entries of this filter: the link to them stays.
            val more = state.nextCursor != null && !state.error
            EmptyLog(
                if (state.logs.isNotEmpty()) "这个筛选范围内没有操作日志" else "还没有可显示的操作日志",
                if (more && state.logs.isNotEmpty()) "已读取的操作日志中没有符合筛选的记录，可以继续查看更早的操作日志。"
                else "现场终端同步后发生的队列变动会显示在这里。"
            )
            if (more) TextLink(if (state.loadingMore) "正在读取" else "查看更早的操作日志", onClick = onMore)
        }
        else -> {
            val now = remember(state.logs) { System.currentTimeMillis() }
            QueueSnapshot.groupLogRowsByDay(QueueSnapshot.nestLogEvents(shown), now).forEach { (day, rows) ->
                LogDayHeading(day)
                Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBackground)) {
                    rows.forEachIndexed { index, row ->
                        LogListRow(logRowContent(row, machines, ownRegistrationIds), divider = index > 0) { state.open(row.event) }
                    }
                }
            }
            if (state.nextCursor != null && !state.error) {
                TextLink(if (state.loadingMore) "正在读取" else "查看更早的操作日志", onClick = onMore)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    state.opened?.let { entry ->
        AppSheet(onDismiss = { state.opened = null }) {
            LogEntryContent(entry, machines, "关闭") { state.opened = null }
        }
    }
}

/**
 * The icon of an entry's operation, when it has one (plan 二.3). An entry written before 1.4.0
 * kept no operation (or one without an icon): its title says which it was, as on the terminal (AuditLogVisuals.kt
 * auditLogIcon; maintainer 2026-12-22: “注意登记日志的icon”).
 */
internal fun logEntryIcon(event: LogEvent): OperationIcon? =
    (QueueSnapshot.logOperationIcon(event.operation) ?: QueueSnapshot.logOperationIcon(logTitleOperation(event.title)))
        ?.let { name -> OperationIcon.entries.firstOrNull { it.name == name } }

/** The operation an old entry's title names (the terminal's AUDIT_LOG_TITLE_OPERATIONS and the like). */
internal fun logTitleOperation(title: String): String? {
    // Entries before 1.4.0 began with the machine: “左侧·机台 A：结束本轮”.
    val bare = title.substringAfter('：').trim()
    LOG_TITLE_OPERATIONS[bare]?.let { return it }
    return when {
        bare in LOG_POSTPONE_TITLES -> "POSTPONE"
        bare.startsWith("转至 ") || bare.startsWith("自动转至 ") || bare.startsWith("回到 ") || bare.startsWith("可能自动转至 ") -> "TRANSFER"
        bare.startsWith("记录未到场") -> "NO_SHOW"
        else -> null
    }
}

private val LOG_POSTPONE_TITLES = setOf(
    "暂缓一次", "轮空一次", "暂时离开", "取消暂缓一次", "取消轮空一次", "取消暂时离开", "自动轮空一次", "自动解除暂缓一次", "更改延后游玩"
)

private val LOG_TITLE_OPERATIONS = mapOf(
    "结束本轮" to "END_ROUND",
    "仅结束本轮" to "END_ROUND",
    "进入游玩位置" to "ENTER_PLAYING",
    "签到" to "CHECK_IN",
    "转至其他机台" to "TRANSFER",
    "更改游玩偏好" to "CHANGE_PREFERENCE",
    "更改两台机台之间的安排" to "CHANGE_PREFERENCE",
    "组成固定组合" to "FORM_PAIR",
    "更改固定组合" to "FORM_PAIR",
    "解除固定组合" to "DISSOLVE_PAIR",
    "退出排队" to "LEAVE_QUEUE",
    "移除登记" to "REMOVE_REGISTRATION",
    "移除本轮登记" to "REMOVE_REGISTRATION",
    "自动移除登记" to "REMOVE_REGISTRATION",
    "撤回至等待顺序" to "RETURN_TO_WAITING",
    "补入至游玩位置" to "MOVE_INTO_PLAYING",
    "推进至指定等待位置" to "ADVANCE_TO_POSITION",
    "加入排队" to "REGISTRATION_ADDED",
    "批量创建临时登记" to "REGISTRATION_ADDED",
    "线上加入排队" to "ONLINE_REGISTRATION_ADDED"
)

/** The machine of a row: 机厅 for an entry of the venue (the filter's word). */
private fun logRowMachine(machines: List<QueueMachine>, event: LogEvent): String =
    if (event.machineId.isNullOrEmpty()) "机厅" else QueueSnapshot.logMachineLabel(machines, event)

/**
 * A row of the visual log (P1): the player's own registrations outlined in blue, and 与我有关 on
 * the row unless [tag] is off (a registration's own log, P4).
 */
internal fun logRowContent(row: LogRow, machines: List<QueueMachine>, own: Set<String>, tag: Boolean = true): LogRowContent {
    val event = row.event
    fun tiles(entry: LogEvent) = entry.subjects.map { subject ->
        LogTile(subject.names, LogTileKind.of(subject.outcome), mine = subject.registrationIds.any(own::contains))
    }
    return LogRowContent(
        clock = QueueSnapshot.logClockText(event.occurredAt),
        icon = logEntryIcon(event),
        title = event.title,
        tiles = tiles(event),
        sentence = event.detail,
        outcomes = row.outcomes.map { LogOutcomeLine(it.title, tiles(it)) },
        meta = listOf(logRowMachine(machines, event), QueueSnapshot.operationSourceRowLabel(event.operationSource)).joinToString("　"),
        mine = tag && (listOf(event) + row.outcomes).any { entry -> entry.registrationIds.any(own::contains) }
    )
}

/** An entry opened (P2): its row's entry and the queue right after it, read from the server. */
class OpenedLogEntry(val event: LogEvent, private val api: PlayerApi?, private val queueId: String?) {
    val kind = QueueSnapshot.logEntryDetailKind(event)
    var layout by mutableStateOf<LogLayout?>(null)
        private set
    var loading by mutableStateOf(kind == "LAYOUT")
        private set
    var error by mutableStateOf(false)
        private set

    suspend fun load() {
        val id = event.eventId
        if (kind != "LAYOUT" || api == null || id == null) {
            loading = false
            return
        }
        loading = true
        error = false
        try {
            val payload = withContext(Dispatchers.IO) { api.readQueueLog(queueId, id) }
            layout = QueueSnapshot.normalizeLogLayout(payload.optJSONObject("log")?.opt("layout"))
        } catch (_: Exception) {
            error = true
        } finally {
            loading = false
        }
    }
}

/** The machines of 这项操作刚完成时 as the shared diagram draws them. */
internal fun LogLayout.diagram(): List<LogDiagramMachine> = machines.map { machine ->
    LogDiagramMachine(
        machine.name,
        machine.positions.map { position ->
            LogDiagramPosition(
                position.label,
                position.previous,
                position.playing,
                position.departed,
                position.tiles.map { LogDiagramTile(it.name, it.state, LogDiagramTone.of(it.tone), it.involved) }
            )
        }
    )
}

/**
 * One entry (P2, P3): the title with its operation's icon, time, machine and source, the whole sentence,
 * then 这项操作刚完成时 (or, for an entry of an older terminal, why there is none) and [closeLabel].
 */
@Composable
fun LogEntryContent(entry: OpenedLogEntry, machines: List<QueueMachine>, closeLabel: String, onClose: () -> Unit) {
    val event = entry.event
    LaunchedEffect(entry) { entry.load() }
    val now = remember(entry) { System.currentTimeMillis() }
    SheetTitle(event.title, logEntryIcon(event))
    SheetTopLine()
    LogEntryFacts(
        QueueSnapshot.logEntryTimeText(event.occurredAt, now).ifEmpty { null },
        if (event.machineId.isNullOrEmpty()) null else QueueSnapshot.logMachineLabel(machines, event),
        QueueSnapshot.operationSourceLabel(event.operationSource),
        modifier = Modifier.padding(top = 3.dp)
    )
    if (event.detail.isNotEmpty()) {
        Text(event.detail, color = SecondaryText, fontSize = 14.sp, lineHeight = (18f / 0.86f).sp, modifier = Modifier.padding(top = 8.dp))
    }
    when (entry.kind) {
        "LAYOUT" -> {
            val layout = entry.layout
            when {
                entry.loading -> {
                    SectionLabel("这项操作刚完成时", top = 14.dp)
                    LogDiagramMessage("正在读取")
                }
                entry.error -> {
                    SectionLabel("这项操作刚完成时", top = 14.dp)
                    LogDiagramMessage("暂时无法读取这项操作刚完成时的排队情况。请稍后重新打开这一项。")
                }
                layout != null -> {
                    SectionLabel("这项操作刚完成时", top = 14.dp)
                    layout.diagram().forEach { LogDiagramMachineView(it) }
                }
            }
        }
        "OLD" -> LogOldEntryNote()
    }
    Spacer(Modifier.height(6.dp))
    SheetTextButton(closeLabel, onClose)
}

@Composable
private fun EmptyLog(title: String?, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 60.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (title != null) Text(title, color = PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(text, color = SecondaryText, fontSize = 11.sp, lineHeight = 16.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

