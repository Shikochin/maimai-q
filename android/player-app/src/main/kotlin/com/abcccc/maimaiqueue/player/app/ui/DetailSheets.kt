package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.runtime.LaunchedEffect
import com.abcccc.maimaiqueue.phone.*
import com.abcccc.maimaiqueue.phone.SheetTopLine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.abcccc.maimaiqueue.Separator
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.EstimateState
import com.abcccc.maimaiqueue.player.LogEvent
import com.abcccc.maimaiqueue.player.OnlineCheckInCopy
import com.abcccc.maimaiqueue.player.OnlineCheckInRule
import com.abcccc.maimaiqueue.player.PairedQueueCopy
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.QueueActions
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.RegistrationLocation
import com.abcccc.maimaiqueue.player.RegistrationPlace
import com.abcccc.maimaiqueue.player.WaitEstimateCopy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The details of the queue page (design 4.2, mockup Q2, Q4, A7): a machine, another player's
// registration (its details, and since 1.4.1 the operations of the queue) and a registration's
// log, with the website's rows and sentences (QueueStatusPanel.vue, the detail dialog).

/** What the detail sheet shows. */
sealed interface DetailSheet {
    data class Machine(val machineId: String) : DetailSheet
    data class Registration(val registrationId: String) : DetailSheet
    /** Q3: [index] of the waiting positions, null for the playing position. */
    data class Position(val machineId: String, val index: Int?) : DetailSheet
    /** A7 for another player's registration; 返回 goes back to its details. */
    data class Log(val registrationId: String, val displayId: String) : DetailSheet
}

// A queue restored at start names everyone. A rollback names just the registrations it changed.
// The server gives it as 回溯排队状态 (1.4.0); older servers gave the stored 排队状态已回溯.
internal fun LogEvent.concernsRegistration(id: String): Boolean =
    id in registrationIds && (type != "QUEUE_RESTORED" || !machineId.isNullOrEmpty() || title in ROLLBACK_TITLES)

private val ROLLBACK_TITLES = setOf("回溯排队状态", "排队状态已回溯")

/** One registration's log (A7), read 50 at a time, newest first. */
class RegistrationLogState {
    var registrationId by mutableStateOf<String?>(null)
        private set
    var logs by mutableStateOf<List<LogEvent>>(emptyList())
        private set
    var cursor by mutableStateOf<Long?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf(false)
        private set
    /** An entry opened from the list (P4: each row opens as in 操作日志); 返回 goes back to the list. */
    var opened by mutableStateOf<OpenedLogEntry?>(null)
    private var api: PlayerApi? = null
    private var queueId: String? = null
    private var generation = 0

    fun open(event: LogEvent) {
        opened = OpenedLogEntry(event, api, queueId)
    }

    /** The website's loadRegistrationLogs: a server without the filter lists everything, so this registration's entries are kept. */
    suspend fun load(api: PlayerApi, queueId: String?, id: String, reset: Boolean) {
        val changed = registrationId != id || this.queueId != queueId
        if (loading && !reset && !changed) return
        val mine = ++generation
        this.api = api
        this.queueId = queueId
        if (reset || changed) opened = null
        if (changed) {
            registrationId = id
            logs = emptyList()
            cursor = null
        }
        loading = true
        error = false
        try {
            val before = if (reset || changed) null else cursor
            val payload = withContext(Dispatchers.IO) { api.readQueueLogs(queueId, 50, before, registrationId = id) }
            if (generation != mine) return
            val page = payload.optJSONArray("logs")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map(QueueSnapshot::normalizeLogEvent)
            }.orEmpty().filter { it.concernsRegistration(id) }
            logs = if (reset) page else logs + page.filter { event -> logs.none { it.eventId == event.eventId } }
            cursor = QueueSnapshot.toNonNegativeInteger(payload.opt("next_cursor"))
        } catch (_: Exception) {
            if (generation == mine) error = true
        } finally {
            if (generation == mine) loading = false
        }
    }
}

/** A7: the title, the entries, 查看更早的日志 and 返回. */
@Composable
fun RegistrationLogContent(
    state: RegistrationLogState,
    displayId: String,
    machines: List<QueueMachine>,
    /** The player's own registrations: their tiles are outlined in blue (P4). */
    ownRegistrationIds: Set<String>,
    onRetry: () -> Unit,
    onMore: () -> Unit,
    onBack: () -> Unit
) {
    state.opened?.let { entry ->
        LogEntryContent(entry, machines, "返回") { state.opened = null }
        return
    }
    SheetTitle(registrationLogTitle(displayId), OperationIcon.LOG)
    SheetTopLine()
    when {
        state.loading && state.logs.isEmpty() -> PageNote("正在读取日志", centred = true, top = 18.dp)
        state.error && state.logs.isEmpty() -> {
            PageNote("暂时无法读取日志", centred = true, top = 18.dp)
            TextLink("重新读取", onClick = onRetry)
        }
        state.logs.isEmpty() -> PageNote("这份登记还没有日志", centred = true, top = 18.dp)
        else -> {
            // Usually one day, drawn as P4 without a heading; a log that runs over midnight is cut
            // into days as 操作日志 is, since a row shows the time alone.
            val now = remember(state.logs) { System.currentTimeMillis() }
            val days = QueueSnapshot.groupLogRowsByDay(QueueSnapshot.nestLogEvents(state.logs), now)
            days.forEachIndexed { dayIndex, (day, rows) ->
                if (days.size > 1) LogDayHeading(day, top = if (dayIndex == 0) 12.dp else 14.dp)
                // .lv.bd1 of the mockup: the sheet's list with a hairline frame and 12 corners.
                Column(
                    Modifier.padding(top = if (days.size > 1) 8.dp else 12.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)).border(1.dp, Separator, RoundedCornerShape(12.dp))
                ) {
                    rows.forEachIndexed { index, row ->
                        LogListRow(logRowContent(row, machines, ownRegistrationIds, tag = false), divider = index > 0) {
                            state.open(row.event)
                        }
                    }
                }
            }
        }
    }
    if (state.cursor != null && !(state.error && state.logs.isEmpty())) {
        TextLink(if (state.loading) "正在读取" else "查看更早的日志", onClick = onMore)
    }
    SheetTextButton("返回", onBack)
}

/** Q2 机台详情. */
@Composable
fun MachineDetailContent(view: QueueView, machine: QueueMachine, onClose: () -> Unit) {
    val configuration = machine.configuration
    val groups = view.snapshot?.layout?.groups.orEmpty()
    SheetTitle(machine.name)
    SheetText("机台 ${machine.id}·${QueueSnapshot.machineGroupName(groups, machine)}")
    // As the terminal's 机台详情: the state in one sentence, amber when stopped (no tinted tags).
    Text(
        if (machine.operational) {
            "当前正常使用。"
        } else {
            "已停止使用：${QueueSnapshot.stopReasonLabel(machine.stopReason, machine.stopReasonDetail)}。"
        },
        color = if (machine.operational) SecondaryText else com.abcccc.maimaiqueue.WarningText,
        fontSize = com.abcccc.maimaiqueue.QueueTextSize.Body,
        lineHeight = 20.sp,
        modifier = Modifier.padding(top = 2.dp)
    )
    SheetTopLine()
    RowGroup(top = 14.dp) {
        val rows = buildList {
            add("机台编号" to machine.id)
            add("机台备注" to configuration.remark.ifEmpty { "未填写" })
            if (groups.size > 1) add("所属分组" to QueueSnapshot.machineGroupName(groups, machine))
            add("游戏类型" to QueueSnapshot.machineGameTypeLabel(configuration))
            QueueSnapshot.machineServerLabel(configuration)?.let { add("游戏服务器" to it) }
            if (configuration.gameVersionVisible && configuration.gameVersion.isNotEmpty()) add("游戏版本" to configuration.gameVersion)
            add("游玩容量" to "${configuration.capacity} 人")
            add("计划游玩时间" to QueueSnapshot.machineRoundTimeLabel(configuration))
        }
        rows.forEachIndexed { index, (label, value) ->
            if (index > 0) RowDivider()
            KeyValueRow(label, value)
        }
    }
    SheetTextButton("关闭", onClose)
}

/**
 * Q4 他人的登记, drawn as the terminal's registration menu (RegistrationMenuMain; maintainer
 * 2026-12-22: “保持终端一致的，尤其是移动端和网页端”): the nickname, the bold line of its state and
 * counts, who it plays with, its notes and the last few log entries; then what other players present
 * may do ([operations]; none for a player who does not queue here) in the folding grey band; 取消.
 * The round buttons are the player's own, so there are none here. [result]: what the scan of
 * 在现场扫码后可以操作 came to, back on this sheet.
 */
@Composable
fun RegistrationDetailContent(
    view: QueueView,
    location: RegistrationLocation,
    onLog: () -> Unit,
    onClose: () -> Unit,
    operations: RegistrationOperationsCallbacks = RegistrationOperationsCallbacks(null),
    result: ResultBanner? = null,
    /** The last few entries of its log, as the terminal's menu shows them; any row opens the whole log. */
    logRows: List<com.abcccc.maimaiqueue.MenuLogRow> = emptyList()
) {
    val registration = location.registration
    val machine = location.machine
    val now = view.nowMillis
    val playing = location.kind == RegistrationPlace.PLAYING
    val pending = registration.onlineRegistrationPendingCheckIn
    val head = registrationHead(view, location)
    SheetFullWidth {
        // The grey band follows at once (no round buttons here), so only a tinted top needs its edge.
        com.abcccc.maimaiqueue.DialogTopArea(head.tone, line = head.tone != null) {
            Text(
                registration.displayId,
                color = PrimaryText,
                fontSize = com.abcccc.maimaiqueue.QueueTextSize.DialogTitle,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 28.sp
            )
            RegistrationIdentityLine(registration)
            Spacer(Modifier.height(18.dp))
            if (head.headline.isNotEmpty()) com.abcccc.maimaiqueue.MenuHeadline(head.headline)
            head.second?.let { com.abcccc.maimaiqueue.MenuSecondLine(it) }
            com.abcccc.maimaiqueue.MenuSecondLine(
                QueueSnapshot.registrationPartnerText(registration, location.registrations, location.commonPlayPreview, playing)
                    ?: QueueSnapshot.preferencePillLabel(registration)
            )
            if (registration.noShowCount > 0) com.abcccc.maimaiqueue.MenuNote(NO_SHOW_CLEARS_NOTE)
            if (!playing && QueueSnapshot.registrationIsAnnounced(registration, machine)) {
                val pairedName = view.machines.firstOrNull { it.id == machine.pairedMachineId }?.name
                if (pairedName != null) {
                    com.abcccc.maimaiqueue.MenuNote(
                        PairedQueueCopy.announcementSentence(
                            pairedName,
                            registration.pairedArrangementNotBefore,
                            now,
                            QueueSnapshot.pairedPreviewPosition(view.machines, registration.registrationId)
                        )
                    )
                }
            }
            PassingSentence(view, registration, tellsHowToCancel = false)
            if (pending) {
                val rule = view.snapshot?.fields?.onlineCheckIn ?: OnlineCheckInRule.BEFORE_1_1_0
                val skippedTurns = registration.temporaryAwaySkippedTurns
                val limit = OnlineCheckInCopy.limitText(
                    restarted = QueueSnapshot.hasRestartedOnlineCheckInWindow(registration),
                    tellsHowToCheckIn = false,
                    rule = rule,
                    skippedTurns = skippedTurns
                )
                // What happens at its turn is part of the sentence and stands out in it.
                val turn = OnlineCheckInCopy.turnNotice(rule, skippedTurns)
                val at = limit.indexOf(turn).takeIf { it >= 0 && turn.isNotEmpty() }
                com.abcccc.maimaiqueue.MenuNote(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(limit)
                        at?.let { addStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold), it, it + turn.length) }
                    },
                    com.abcccc.maimaiqueue.OnlineRegistrationStatusColor
                )
            }
            RegistrationEstimateNotes(view, location)
            com.abcccc.maimaiqueue.MenuLogBox(logRows, now, onLog)
        }
    }
    // The scan of 在现场扫码后可以操作, or what it came to, between the top and what it opens.
    val actions = operations.actions
    when {
        result != null -> OnSiteConfirmNotice(result)
        actions?.gate != null -> actions.gate?.let { gate -> OperationGate(gate.title, gate.text, if (gate.scan) operations.onScan else null) }
    }
    if (actions != null) {
        val follows = result == null && actions.gate == null
        RegistrationBand(
            view, machine, registration, playing, actions, operations,
            top = if (follows && head.tone == null) 0.dp else 20.dp,
            joinsTop = follows && head.tone != null
        )
    }
    Spacer(Modifier.height(13.dp))
    com.abcccc.maimaiqueue.CancelAction("取消", onClose)
}

/** Under a registration's nickname, as on the terminal: its QQ number, or that it is a temporary one. */
@Composable
internal fun RegistrationIdentityLine(registration: QueueRegistration) {
    // The QQ number only when the player lets the website show it (the server leaves it out otherwise).
    val identity = registration.qqNumber?.takeIf(String::isNotEmpty)?.let { "QQ：$it" }
        ?: "临时登记".takeIf { registration.registrationType == "TEMPORARY" }
        ?: return
    Text(
        identity,
        color = SecondaryText,
        fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption,
        lineHeight = 17.sp,
        modifier = Modifier.padding(top = 2.dp)
    )
}

/** What holds the estimate of a waiting registration, as the website's registrationMenuView has it. */
@Composable
internal fun RegistrationEstimateNotes(view: QueueView, location: RegistrationLocation) {
    if (location.kind == RegistrationPlace.PLAYING) return
    val registration = location.registration
    val machine = location.machine
    val minutes = location.estimate
    val state = EstimateState(view.state?.snapshotStale == true, view.state?.terminalOnline == true)
    if (QueueSnapshot.positionEstimateUncertain(minutes, location.registrations, machine, location.estimateUncertain, state)) {
        com.abcccc.maimaiqueue.MenuNote(QueueSnapshot.uncertainEstimateNote("这份登记", location.estimateUpper))
    }
    earlierThanAheadNote(
        listOfNotNull(registration.registrationId),
        minutes,
        location.registrations,
        machine,
        state,
        position = false
    )?.let { com.abcccc.maimaiqueue.MenuNote(it) }
    if (QueueSnapshot.positionEstimateUnavailableText(minutes, location.registrations, machine, state) == null) {
        WaitEstimateCopy.onlineMissingWaitNote("这份登记", registration.waitMinutesIfOnlineMissing)
            ?.let { com.abcccc.maimaiqueue.MenuNote(it) }
    }
}

/**
 * The website's earlierThanAheadNote: a later position plays earlier than one ahead of it only
 * through moves between the two machines of a pair. [keys] are the registrations of the position,
 * or the one registration; [position] words it for a whole position.
 */
private fun earlierThanAheadNote(
    keys: List<String>,
    minutes: Int?,
    registrations: List<QueueRegistration>,
    machine: QueueMachine,
    state: EstimateState,
    position: Boolean
): String? {
    if (keys.isEmpty() || minutes == null) return null
    if (QueueSnapshot.positionEstimateUnavailableText(minutes, registrations, machine, state) != null) return null
    val positions = machine.waitingPositions
    val index = positions.indexOfFirst { candidate -> candidate.registrations.any { it.registrationId in keys } }
    if (index <= 0) return null
    if (positions.take(index).none { (it.estimatedWaitMinutes ?: -1) > minutes }) return null
    return if (position) {
        "受系统在两台机台之间安排登记的影响，这个位置预计早于前方的部分位置游玩。"
    } else {
        "受系统在两台机台之间安排登记的影响，这份登记预计早于前方的部分登记游玩。"
    }
}

/**
 * The website's 越过 sentence (detailSoloPassParts), with its middle part in blue; only the
 * player of the registration is told how to cancel.
 */
@Composable
fun PassingSentence(view: QueueView, registration: QueueRegistration, tellsHowToCancel: Boolean) {
    val id = registration.registrationId ?: return
    val states = androidx.compose.runtime.remember(view.machines) {
        com.abcccc.maimaiqueue.player.SoloPassCopy.statesByRegistrationId(view.machines.map(QueueSnapshot::passingMachine))
    }
    val parts = com.abcccc.maimaiqueue.player.SoloPassCopy.statusParts(states[id], tellsHowToCancel, registration.fixedPair) ?: return
    // As the notes of the terminal's menu (MenuNote).
    com.abcccc.maimaiqueue.MenuNote(
        androidx.compose.ui.text.buildAnnotatedString {
            append(parts.before)
            withStyle(androidx.compose.ui.text.SpanStyle(color = SystemBlue, fontWeight = FontWeight.SemiBold)) { append(parts.highlighted) }
            append(parts.after)
        }
    )
}

/**
 * What a position's sheet offers of 玩家操作现场队列 (P2–P4, P10) and where its buttons lead;
 * [actions] null shows the sheet as before.
 */
class PositionOperationsCallbacks(
    val actions: com.abcccc.maimaiqueue.player.PositionActions?,
    val onScan: () -> Unit = {},
    val onEndRound: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onCorrection: () -> Unit = {},
    val onNoShow: () -> Unit = {},
    /** A grey operation tapped under 在现场扫码后可以操作 (1.4.1): its dialog with 扫码. */
    val onGate: () -> Unit = {}
)

/**
 * What another player's registration sheet offers (1.4.1, the terminal's registration menu) and
 * where its buttons lead; [actions] null shows the details alone, as before.
 */
class RegistrationOperationsCallbacks(
    val actions: com.abcccc.maimaiqueue.player.RegistrationActions?,
    val onScan: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onCorrection: () -> Unit = {},
    val onNoShow: () -> Unit = {},
    val onGate: () -> Unit = {}
)

/** Q3 位置详情 (the website's position detail), with the operations of the queue (P2–P4). */
@Composable
fun PositionDetailContent(
    view: QueueView,
    machine: QueueMachine,
    index: Int?,
    onRegistration: (QueueRegistration) -> Unit,
    onClose: () -> Unit,
    operations: PositionOperationsCallbacks = PositionOperationsCallbacks(null),
    result: ResultBanner? = null
) {
    val playing = index == null
    val position = index?.let { machine.waitingPositions.getOrNull(it) }
    if (!playing && position == null) {
        SheetTextButton("关闭", onClose)
        return
    }
    val registrations = if (playing) machine.playing else position!!.registrations
    val estimateState = EstimateState(view.state?.snapshotStale == true, view.state?.terminalOnline == true)
    val online = view.state?.terminalOnline == true
    val preview = position?.commonPlayPreview
    val isPair = registrations.size == 2 && registrations.all { it.fixedPair }
    // As the terminal's position menu (position-menu.html, 2026-12-22): the title, the state in
    // bold, 固定组合 and the notes; the registrations as one list headed by 顺序 N; what other
    // players present do in the folding grey band; then 取消. No 此位置中的登记 heading (the
    // terminal has none) and no tinted words under the title.
    SheetTitle(if (playing) "游玩位置 ${machine.id}" else "位置 ${machine.id}${index!! + 1}")
    Spacer(Modifier.height(8.dp))
    when {
        registrations.isEmpty() -> Text("这个位置当前没有登记。", color = SecondaryText, fontSize = com.abcccc.maimaiqueue.QueueTextSize.Body, lineHeight = 20.sp)
        playing -> {
            val started = machine.playingStartedAt
            val minutes = started?.let { maxOf(0L, Math.floorDiv(view.nowMillis - it, 60_000L)) }
            val overtime = QueueSnapshot.playingOvertime(machine, online, view.nowMillis)
            com.abcccc.maimaiqueue.MenuHeadline(
                listOf(
                    (minutes?.takeIf { it > 0 }?.let { "已游玩 $it 分钟" } ?: "本轮刚刚开始") to
                        (if (overtime) com.abcccc.maimaiqueue.AbsenceStatusColor else PrimaryText)
                )
            )
            if (overtime && machine.operational) com.abcccc.maimaiqueue.MenuNote("本轮已超过 20 分钟，请确认游玩是否已结束。", com.abcccc.maimaiqueue.AbsenceStatusColor)
        }
        else -> com.abcccc.maimaiqueue.MenuHeadline(
            listOf(
                QueueSnapshot.positionEstimateText(position!!.estimatedWaitMinutes, registrations, machine, position.estimatedWaitUncertain, estimateState) to PrimaryText
            )
        )
    }
    if (isPair) com.abcccc.maimaiqueue.MenuSecondLine("固定组合")
    if (preview != null) com.abcccc.maimaiqueue.MenuSecondLine("预计与“${preview.displayId}”共同游玩")
    if (!playing) {
        val minutes = position!!.estimatedWaitMinutes
        if (QueueSnapshot.positionEstimateUncertain(minutes, registrations, machine, position.estimatedWaitUncertain, estimateState)) {
            com.abcccc.maimaiqueue.MenuNote(QueueSnapshot.uncertainEstimateNote("这个位置", position.estimatedWaitUpperMinutes))
        }
        earlierThanAheadNote(registrations.mapNotNull { it.registrationId }.takeIf { it.size == registrations.size }.orEmpty(), minutes, registrations, machine, estimateState, position = true)
            ?.let { com.abcccc.maimaiqueue.MenuNote(it) }
        // The earlier time when the pending online registrations ahead do not check in, for the
        // whole position: only when every registration of it would play earlier.
        if (QueueSnapshot.positionEstimateUnavailableText(minutes, registrations, machine, estimateState) == null) {
            val earlier = registrations.map { it.waitMinutesIfOnlineMissing }
            if (earlier.isNotEmpty() && earlier.none { it == null }) {
                WaitEstimateCopy.onlineMissingWaitNote("这个位置", earlier.filterNotNull().minOrNull())?.let { com.abcccc.maimaiqueue.MenuNote(it) }
            }
        }
    }
    if (registrations.isNotEmpty()) PositionRegistrationRows(machine, registrations, onRegistration)
    // The scan of 在现场扫码后可以操作 (or its result) where the terminal has the position's own
    // round buttons: a phone has none here (转至 and 固定组合 are each player's own).
    val actions = operations.actions
    when {
        result != null -> OnSiteConfirmNotice(result)
        actions?.gate != null -> actions.gate?.let { gate -> OperationGate(gate.title, gate.text, if (gate.scan) operations.onScan else null) }
    }
    if (actions != null) PositionBand(view, machine, registrations, actions, operations)
    Spacer(Modifier.height(13.dp))
    com.abcccc.maimaiqueue.CancelAction("取消", onClose)
}

/**
 * The registrations of a position as the terminal's position menu lists them: 顺序 N (in the
 * machine's whole waiting order; none in the playing position), the nickname, the state that
 * matters in its colour (or the preference of a registration alone), and ›.
 */
@Composable
private fun PositionRegistrationRows(machine: QueueMachine, registrations: List<QueueRegistration>, onRegistration: (QueueRegistration) -> Unit) {
    val order = com.abcccc.maimaiqueue.player.PlayerQueueActions.ownWaitingPositions(machine).flatMap { it.registrations }.map { it.registrationId }
    val shape = RoundedCornerShape(com.abcccc.maimaiqueue.ControlRadius)
    Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(shape).border(1.dp, Separator, shape)) {
        registrations.forEachIndexed { rowIndex, registration ->
            if (rowIndex > 0) androidx.compose.material3.HorizontalDivider(color = com.abcccc.maimaiqueue.DialogZoneLine, thickness = 1.dp)
            val number = registration.registrationId?.let { id -> order.indexOf(id).takeIf { it >= 0 }?.plus(1) }
            val absence = QueueSnapshot.absenceLabel(registration, includeSkippedTurns = false)
            val (status, color, tint) = when {
                registration.onlineRegistrationPendingCheckIn -> Triple(
                    "待签到",
                    com.abcccc.maimaiqueue.OnlineRegistrationStatusColor,
                    com.abcccc.maimaiqueue.OnlineRegistrationStatusBackground
                )
                absence != null -> Triple(absence, com.abcccc.maimaiqueue.AbsenceStatusColor, null)
                registration.noShowCount > 0 -> Triple(
                    "未到场 ${registration.noShowCount} 次",
                    com.abcccc.maimaiqueue.NoShowStatusColor,
                    com.abcccc.maimaiqueue.NoShowStatusBackground
                )
                registrations.size == 1 -> Triple(QueueSnapshot.preferenceLabel(registration), SecondaryText, null)
                else -> Triple("", SecondaryText, null)
            }
            Row(
                Modifier.fillMaxWidth()
                    .then(if (tint != null) Modifier.background(tint) else Modifier)
                    .clickable { onRegistration(registration) }
                    .heightIn(min = 48.dp)
                    .padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (number != null) {
                    Text(
                        "顺序 $number",
                        color = com.abcccc.maimaiqueue.TertiaryText,
                        fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(46.dp)
                    )
                }
                Text(
                    registration.displayId,
                    color = PrimaryText,
                    fontSize = com.abcccc.maimaiqueue.QueueTextSize.Control,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (status.isNotEmpty()) {
                    Text(
                        status,
                        color = color,
                        fontSize = com.abcccc.maimaiqueue.QueueTextSize.Caption,
                        fontWeight = if (color == SecondaryText) FontWeight.Normal else FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = com.abcccc.maimaiqueue.TertiaryText.copy(alpha = .6f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * The grey band of the terminal's position menu, folded item by item: 游玩结束时 (结束本轮), 屏幕记录
 * 与现场不一致时 (撤回至等待顺序 or 推进至此位置), and 玩家不在现场时 (未到场, with 移除登记 in small red
 * text under it, the lesser choice: maintainer 2026-12-21), in the terminal's sentences. A grey
 * button under 在现场扫码后可以操作 opens the scan (1.4.1).
 */
@Composable
private fun PositionBand(
    view: QueueView,
    machine: QueueMachine,
    registrations: List<QueueRegistration>,
    actions: com.abcccc.maimaiqueue.player.PositionActions,
    operations: PositionOperationsCallbacks
) {
    val label = com.abcccc.maimaiqueue.player.PlayerQueueCopy.playingPositionName(machine)
    val gated = actions.gate != null
    fun button(text: String, icon: OperationIcon, enabled: Boolean, reason: String?, onClick: () -> Unit, primary: Boolean = false) =
        bandButton(actions.gate, operations.onGate, text, icon, enabled, reason, onClick, primary)
    val roundCell = actions.endRound?.let { part ->
        com.abcccc.maimaiqueue.MenuBandCell(
            "游玩结束时",
            "结束$label 的本轮游玩，再选择结束方式。",
            button("结束本轮", OperationIcon.END_ROUND, part.enabled, part.reason, operations.onEndRound, primary = true)
        )
    }
    val correctionCell = actions.correction?.let { part ->
        if (part.onlyOnTerminal) return@let onlyOnTerminalCell(part)
        val advance = part.action == com.abcccc.maimaiqueue.player.PlayerQueueActions.ADVANCE_TO_WAITING_POSITION
        val sentence = when {
            advance -> "将这个位置中的登记移入$label，补记之前已完成的游玩轮次。"
            actions.group -> "将整组按原顺序撤回至等待顺序最前，$label 会保持空缺。"
            else -> "将这份登记撤回至等待顺序最前，$label 会保持空缺。"
        }
        com.abcccc.maimaiqueue.MenuBandCell(
            com.abcccc.maimaiqueue.player.PlayerQueueCopy.CORRECTION_SECTION_TITLE,
            sentence,
            button(
                part.title,
                if (advance) OperationIcon.ADVANCE_TO_POSITION else OperationIcon.RETURN_TO_WAITING,
                part.enabled,
                // Under a gate the part keeps its sentence; otherwise a grey part's sentence is its reason.
                if (!part.enabled && !gated) part.description else null,
                operations.onCorrection
            )
        )
    }
    // A position with a pending online registration cannot be recorded as absent (the terminal
    // says why); 移除 stays under the grey button, where the phone has offered it since 1.4.0.
    val noShowReason = actions.noShow?.let { part -> if (part.enabled || gated) "" else part.description }
        ?: com.abcccc.maimaiqueue.player.PlayerQueueActions.noShowReason(machine, registrations, view.data.registrationExtras)
    val noShowEnabled = actions.noShow?.enabled == true
    val who = if (actions.group) "这组玩家" else "这名玩家"
    val remove = actions.remove
    val noShowCell = com.abcccc.maimaiqueue.MenuBandCell(
        com.abcccc.maimaiqueue.player.PlayerQueueCopy.NO_SHOW_SECTION_TITLE,
        noShowReason.ifEmpty { "由现场其他玩家记录未到场，再选择处理方式。" },
        button("${who}未到场", OperationIcon.NO_SHOW, noShowEnabled, noShowReason, operations.onNoShow),
        textAction = button(remove.title, OperationIcon.REMOVE_REGISTRATION, remove.enabled, remove.reason, operations.onRemove)
    )
    // Over the sheet's margins, as on the terminal: folded, the list keeps the margins; open, the
    // band reaches the sheet's edges.
    SheetFullWidth {
        com.abcccc.maimaiqueue.MenuBand(listOfNotNull(roundCell, correctionCell, noShowCell).map { listOf(it) }, foldable = true)
    }
}

/**
 * A button of the grey band: red-outlined, or blue for [primary]; grey with [reason] or, under
 * [gate], with the gate's text, where a tap opens the scan (在现场扫码后可以操作, 1.4.1).
 */
private fun bandButton(
    gate: com.abcccc.maimaiqueue.player.PlayerQueueGate?,
    onGate: () -> Unit,
    text: String,
    icon: OperationIcon,
    enabled: Boolean,
    reason: String?,
    onClick: () -> Unit,
    primary: Boolean = false
) = com.abcccc.maimaiqueue.BandButton(
    text,
    onClick,
    icon,
    when {
        !enabled -> com.abcccc.maimaiqueue.BandButtonKind.DISABLED
        primary -> com.abcccc.maimaiqueue.BandButtonKind.PRIMARY
        else -> com.abcccc.maimaiqueue.BandButtonKind.DANGER
    },
    reason?.takeIf { it.isNotEmpty() } ?: gate?.text,
    onDisabledClick = if (gate?.scan == true) onGate else null
)

/**
 * The grey band of another player's registration, folded item by item as the position's:
 * 屏幕记录与现场不一致时 (补入至游玩位置 or 撤回至等待顺序) and 玩家不在现场时 (未到场, with 移除登记 in
 * small red text under it), in the sentences of the terminal's registration menu.
 */
@Composable
private fun RegistrationBand(
    view: QueueView,
    machine: QueueMachine,
    registration: QueueRegistration,
    playing: Boolean,
    actions: com.abcccc.maimaiqueue.player.RegistrationActions,
    operations: RegistrationOperationsCallbacks,
    top: androidx.compose.ui.unit.Dp,
    joinsTop: Boolean
) {
    val label = com.abcccc.maimaiqueue.player.PlayerQueueCopy.playingPositionName(machine)
    val gated = actions.gate != null
    val partner = fixedPartnerOf(machine, registration)
    fun button(text: String, icon: OperationIcon, enabled: Boolean, reason: String?, onClick: () -> Unit) =
        bandButton(actions.gate, operations.onGate, text, icon, enabled, reason, onClick)
    val correctionCell = actions.correction?.let { part ->
        val others = machine.playing.filter { it.registrationId != registration.registrationId }
        val sentence = if (playing) {
            withdrawSentence(registration, others.firstOrNull(), label)
        } else {
            "将这份登记补入至$label" + (others.firstOrNull()?.let { "，与“${it.displayId}”共同游玩。" } ?: "。")
        }
        com.abcccc.maimaiqueue.MenuBandCell(
            com.abcccc.maimaiqueue.player.PlayerQueueCopy.CORRECTION_SECTION_TITLE,
            sentence,
            button(
                part.title,
                if (playing) OperationIcon.RETURN_TO_WAITING else OperationIcon.MOVE_INTO_PLAYING,
                part.enabled,
                if (!part.enabled && !gated) part.description else null,
                operations.onCorrection
            )
        )
    }
    // Why 未到场 is grey, a pending online registration included; 移除登记 stays under it.
    val noShowReason = actions.noShow?.let { part -> if (part.enabled || gated) "" else part.description }
        ?: com.abcccc.maimaiqueue.player.PlayerQueueActions.noShowReason(machine, listOf(registration), view.data.registrationExtras)
    val who = if (partner != null) "这组玩家" else "这名玩家"
    val remove = actions.remove
    val noShowCell = com.abcccc.maimaiqueue.MenuBandCell(
        com.abcccc.maimaiqueue.player.PlayerQueueCopy.NO_SHOW_SECTION_TITLE,
        noShowReason.ifEmpty {
            "由现场其他玩家记录未到场，再选择处理方式。" +
                (partner?.let { "这份登记与“${it.displayId}”是固定组合，两份登记会一起处理。" } ?: "")
        },
        button("${who}未到场", OperationIcon.NO_SHOW, actions.noShow?.enabled == true, noShowReason, operations.onNoShow),
        textAction = button(remove.title, OperationIcon.REMOVE_REGISTRATION, remove.enabled, remove.reason, operations.onRemove)
    )
    SheetFullWidth {
        com.abcccc.maimaiqueue.MenuBand(listOfNotNull(correctionCell, noShowCell).map { listOf(it) }, top = top, foldable = true, joinsTop = joinsTop)
    }
}

/** 屏幕记录与现场不一致时 with an operation done on the terminal only: its sentence, and no button. */
private fun onlyOnTerminalCell(part: com.abcccc.maimaiqueue.player.CorrectionPart) = com.abcccc.maimaiqueue.MenuBandCell(
    com.abcccc.maimaiqueue.player.PlayerQueueCopy.CORRECTION_SECTION_TITLE,
    part.description,
    button = null,
    icon = if (part.action == com.abcccc.maimaiqueue.player.PlayerQueueActions.ADVANCE_TO_WAITING_POSITION) {
        OperationIcon.ADVANCE_TO_POSITION
    } else {
        OperationIcon.MOVE_INTO_PLAYING
    }
)

/**
 * The grey band of the player's own menu: 结束本轮 while the registration plays or enters next, as
 * that position's menu offers it; and 屏幕记录与现场不一致时, with 撤回至等待顺序 of this registration
 * while it plays, or where 补入至游玩位置 or 推进至此位置 is done while it waits. What only other
 * players may do (未到场, 移除登记) is never here.
 */
@Composable
internal fun OwnBand(view: QueueView, registration: QueueRegistration, operations: QueueOperations) {
    val callbacks = ownOperations(view, operations, registration) ?: return
    val machine = callbacks.machine
    val actions = callbacks.actions
    val label = com.abcccc.maimaiqueue.player.PlayerQueueCopy.playingPositionName(machine)
    val others = machine.playing.filter { it.registrationId != registration.registrationId }
    val cells = listOfNotNull(
        actions.endRound?.let { part ->
            com.abcccc.maimaiqueue.MenuBandCell(
                "游玩结束时",
                "结束$label 的本轮游玩，再选择结束方式。",
                bandButton(actions.gate, callbacks.onGate, "结束本轮", OperationIcon.END_ROUND, part.enabled, part.reason, callbacks.onEndRound, primary = true)
            )
        },
        actions.correction?.let { part ->
            if (part.onlyOnTerminal) return@let onlyOnTerminalCell(part)
            com.abcccc.maimaiqueue.MenuBandCell(
                com.abcccc.maimaiqueue.player.PlayerQueueCopy.CORRECTION_SECTION_TITLE,
                withdrawSentence(registration, others.firstOrNull(), label),
                bandButton(
                    actions.gate,
                    callbacks.onGate,
                    part.title,
                    OperationIcon.RETURN_TO_WAITING,
                    part.enabled,
                    if (!part.enabled && actions.gate == null) part.description else null,
                    callbacks.onWithdraw
                )
            )
        }
    )
    com.abcccc.maimaiqueue.MenuBand(cells.map { listOf(it) }, foldable = true)
}

/** What 撤回至等待顺序 does to [registration] alone, as the terminal's registration menu says it. */
private fun withdrawSentence(registration: QueueRegistration, other: QueueRegistration?, label: String): String = when {
    other == null -> "将这份登记撤回至等待顺序最前，$label 会保持空缺。"
    registration.fixedPair -> "将这份登记撤回至等待顺序最前，并解除固定组合。“${other.displayId}”会继续留在$label。"
    else -> "将这份登记撤回至等待顺序最前。“${other.displayId}”会继续留在$label，双方的游玩偏好不变。"
}

/** A row of a detail group (.kv): its name on the left, the value on the right, wrapping there. */
@Composable
internal fun KeyValueRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = SecondaryText, fontSize = 14.sp, lineHeight = 19.sp)
        Spacer(Modifier.width(12.dp))
        Text(value, color = PrimaryText, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** The whole detail sheet over 排队状态. */
@Composable
fun DetailSheetView(
    sheet: DetailSheet,
    view: QueueView,
    log: RegistrationLogState,
    onLoadLog: (registrationId: String, reset: Boolean) -> Unit,
    onOpen: (DetailSheet?) -> Unit,
    /** The player's own registration was chosen in Q3: its menu opens instead. */
    onOwn: () -> Unit = {},
    /** What a position's sheet offers of 玩家操作现场队列, for [DetailSheet.Position]. */
    positionOperations: (QueueMachine, Int?) -> PositionOperationsCallbacks = { _, _ -> PositionOperationsCallbacks(null) },
    /** What another player's registration offers (1.4.1), for [DetailSheet.Registration]. */
    registrationOperations: (RegistrationLocation) -> RegistrationOperationsCallbacks = { RegistrationOperationsCallbacks(null) },
    /** What the scan of 在现场扫码后可以操作 came to, shown on the sheet it went back to (1.4.1). */
    onSiteConfirmResult: ResultBanner? = null
) {
    AppSheet(onDismiss = { onOpen(null) }) {
        when (sheet) {
            is DetailSheet.Position -> view.machines.firstOrNull { it.id == sheet.machineId }?.let { machine ->
                PositionDetailContent(view, machine, sheet.index, onRegistration = { registration ->
                    val id = registration.registrationId
                    when {
                        id == null -> Unit
                        id == view.resolution.location?.registration?.registrationId -> onOwn()
                        else -> onOpen(DetailSheet.Registration(id))
                    }
                }, onClose = { onOpen(null) }, operations = positionOperations(machine, sheet.index), result = onSiteConfirmResult)
            } ?: SheetTextButton("关闭") { onOpen(null) }
            is DetailSheet.Machine -> view.machines.firstOrNull { it.id == sheet.machineId }?.let { machine ->
                MachineDetailContent(view, machine) { onOpen(null) }
            } ?: SheetTextButton("关闭") { onOpen(null) }
            is DetailSheet.Registration -> view.locations.firstOrNull { it.registration.registrationId == sheet.registrationId }?.let { location ->
                // Its log is read when the sheet opens, for the rows; 返回 from the log keeps it.
                LaunchedEffect(sheet.registrationId) {
                    if (log.registrationId != sheet.registrationId || log.logs.isEmpty()) onLoadLog(sheet.registrationId, true)
                }
                val logs = log.logs.takeIf { log.registrationId == sheet.registrationId }.orEmpty()
                val rows = remember(logs) { registrationMenuLogRows(logs) }
                RegistrationDetailContent(
                    view,
                    location,
                    onLog = {
                        onOpen(DetailSheet.Log(sheet.registrationId, location.registration.displayId))
                        onLoadLog(sheet.registrationId, true)
                    },
                    onClose = { onOpen(null) },
                    operations = registrationOperations(location),
                    result = onSiteConfirmResult,
                    logRows = rows
                )
            } ?: run {
                // The registration has left the queue since the sheet opened.
                SheetText("这份登记已不在队列中。")
                SheetTextButton("关闭") { onOpen(null) }
            }
            is DetailSheet.Log -> RegistrationLogContent(
                log,
                sheet.displayId,
                view.machines,
                view.ownRegistrationIds,
                onRetry = { onLoadLog(sheet.registrationId, true) },
                onMore = { onLoadLog(sheet.registrationId, false) },
                onBack = { onOpen(DetailSheet.Registration(sheet.registrationId)) }
            )
        }
    }
}
