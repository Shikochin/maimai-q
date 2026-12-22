package com.abcccc.maimaiqueue

import androidx.compose.ui.text.withLink
import com.abcccc.maimaiqueue.phone.SheetTopLine
import com.abcccc.maimaiqueue.phone.SheetActions
import com.abcccc.maimaiqueue.phone.LogDiagramMachine
import com.abcccc.maimaiqueue.phone.LogDiagramMachineView
import com.abcccc.maimaiqueue.phone.LogDiagramMessage
import com.abcccc.maimaiqueue.phone.LogOldEntryNote
import com.abcccc.maimaiqueue.phone.SectionLabel
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import com.abcccc.maimaiqueue.phone.LogEntryFacts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLine
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.Hairline
import androidx.compose.material3.HorizontalDivider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 回溯排队状态 from 操作日志 (docs/plans/management-additions-2026-12.md, 六; mockup frames R1–R6, R2′):
// an entry of the current queue the terminal kept the state of opens a sheet (R2); 查看回溯后的变化
// asks the terminal what rolling back would change, without changing anything (ROLLBACK_PREVIEW,
// R3); the confirmation lists it (R4); 回溯排队状态 sends ROLLBACK_APPLY, which the terminal refuses
// when the queue moved on meanwhile (R6). The results are banners (R5, R6).

private const val ROLLBACK_KEY = "rollback"

/** How long 正在读取回溯后的变化 waits for the terminal's answer before giving up. */
private const val ROLLBACK_PREVIEW_WAIT_MILLIS = 30_000L

/**
 * The sheets' state: the entry opened, how many operations came after it, the reading, the
 * preview. A preview command sent and not answered yet is taken back ([abandon]) when nobody waits
 * for it any more: the sheet closed, or the reading given up (功能审查后的调整, 2026-12-14).
 */
internal class ManagementRollbackFlow(private val abandon: (String) -> Unit = {}) {
    var entry by mutableStateOf<ManagementLogEntry?>(null)
        private set
    /** The operations after [entry] in the log; null where the list cannot tell. */
    var after by mutableStateOf<Int?>(null)
        private set
    /** Whether the queue can be rolled back to [entry] (R1's rule); any entry opens (log visualisation, M3). */
    var rollbackable by mutableStateOf(false)
        private set
    var reading by mutableStateOf(false)
    var preview by mutableStateOf<ManagementRollbackPreview?>(null)
    var job: Job? = null
    /** The preview command waiting for the terminal, while this sheet waits for it. */
    var pendingCommandId: String? = null

    /** Moved on by every new reading and every close, so that an older reading's end changes nothing. */
    private var readToken = 0

    fun startRead(): Int {
        readToken += 1
        reading = true
        return readToken
    }

    fun isCurrent(token: Int): Boolean = token == readToken

    fun open(entry: ManagementLogEntry, after: Int?, rollbackable: Boolean = true) {
        close()
        this.entry = entry
        this.after = after
        this.rollbackable = rollbackable
    }

    fun close() {
        readToken += 1
        job?.cancel()
        job = null
        pendingCommandId?.let(abandon)
        pendingCommandId = null
        reading = false
        preview = null
        entry = null
        after = null
        rollbackable = false
    }
}

/**
 * What the panel of R2 says: why it cannot read (a terminal not updated yet, R2′ offline), nothing
 * to roll back, or what it would do.
 */
internal fun managementRollbackSentence(supported: Boolean, online: Boolean, after: Int?): String = when {
    !supported -> MANAGEMENT_TERMINAL_NOT_UPDATED
    !online -> "现场终端离线，暂时无法读取回溯后的变化。"
    after == 0 -> "当前排队状态与这项操作刚完成时相同，无需回溯。"
    after == null -> "将排队状态回溯到这项操作刚完成时。"
    else -> "将排队状态回溯到这项操作刚完成时，此后 $after 项操作对队列的改动将取消。"
}

/**
 * Whether the terminal can be asked: online by its last upload (the server's terminal.online,
 * which it refuses on) and by its last contact (terminal_status.online), both.
 */
internal fun managementRollbackOnline(overview: ManagementOverview, serverUnreachable: Boolean): Boolean =
    !serverUnreachable && overview.terminalOnline && overview.terminalStatus?.online == true

@Composable
internal fun ManagementRollbackSheets(
    state: ManagementState,
    flow: ManagementRollbackFlow,
    scope: CoroutineScope,
    onApplied: () -> Unit
) {
    val entry = flow.entry ?: return
    val overview = state.overview
    val preview = flow.preview
    if (preview != null && overview != null) {
        RollbackConfirmSheet(state, flow, overview, entry, preview, onApplied)
        return
    }
    val online = overview != null && managementRollbackOnline(overview, state.serverUnreachable)
    val supported = overview?.capabilities?.queueRollback == true
    val after = flow.after
    AppSheet(onDismiss = { flow.close() }) {
        ManagementLogEntryBody(state, entry) { profileId ->
            flow.close()
            state.open(ManagementPage.Profile(profileId))
        }
        if (flow.rollbackable) {
            // Grey with the reason in the panel's sentence (R2′), as the approved mockup draws it.
            val readable = supported && online && after != 0 && overview != null && !state.isPending(ROLLBACK_KEY)
            ManagementQueuePanel("回溯排队状态", managementRollbackSentence(supported, online, after), top = 14.dp) {
                RollbackPanelButton(reading = flow.reading, enabled = readable) {
                    if (overview != null && !flow.reading) readPreview(state, flow, scope, overview.queueId, entry)
                }
            }
        } else if (managementLogEntryIsQueueEvent(entry)) {
            // M3: an entry the queue cannot go back to opens too, its panel grey with why. The
            // terminal's own records (settings, profiles) are no operations on the queue: no panel.
            ManagementQueuePanel(
                "回溯排队状态",
                managementRollbackBlockedSentence(supported, entry, overview),
                top = 14.dp
            ) {
                RollbackPanelButton(reading = false, enabled = false) {}
            }
        }
        SheetTextButton("关闭") { flow.close() }
    }
}

/**
 * Why the queue cannot go back to [entry] (M3), as the web management console says it: a
 * terminal without rollback; registration not open now (closing clears the saved states, so every
 * entry of the queue just closed would say “not saved” otherwise); an entry of this opening of
 * registration the terminal kept no state of (已开始新的队列, past the 500 it keeps, or from before
 * an update); otherwise one from before this opening, as every opening starts a new queue id (an
 * entry without a queue id too).
 */
internal fun managementRollbackBlockedSentence(supported: Boolean, entry: ManagementLogEntry, overview: ManagementOverview?): String = when {
    !supported -> MANAGEMENT_TERMINAL_NOT_UPDATED
    overview != null && !overview.registrationOpen -> ROLLBACK_REGISTRATION_CLOSED
    entry.queueId != null && entry.queueId == overview?.queueId -> ROLLBACK_STATE_NOT_SAVED
    else -> "只能回溯到本次开启登记排队之后的操作。"
}


/**
 * The top of an opened entry (M2, M3; a registration's 查看日志): the title with its operation's
 * icon, time, machine and source, the whole sentence, then 这项操作刚完成时, read from the server once,
 * or for an entry of an older terminal why there is none.
 */
@Composable
internal fun ManagementLogEntryBody(
    state: ManagementState,
    entry: ManagementLogEntry,
    /** Opens the profile of the player who did it (M4); the caller closes its sheet first. */
    onOpenActor: ((String) -> Unit)? = null
) {
    val kind = managementLogDetailKind(entry)
    var layout by remember(entry.cursor, entry.eventId) { mutableStateOf<List<LogDiagramMachine>?>(null) }
    var loading by remember(entry.cursor, entry.eventId) { mutableStateOf(kind == "LAYOUT") }
    var failed by remember(entry.cursor, entry.eventId) { mutableStateOf(false) }
    LaunchedEffect(entry.cursor, entry.eventId) {
        if (kind != "LAYOUT" || entry.eventId.isBlank()) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        failed = false
        try {
            layout = state.api().fetchLogLayout(entry.eventId)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    SheetTitle(entry.title, managementLogIcon(entry))
    SheetTopLine()
    LogEntryFacts(
        entry.occurredAtMillis.takeIf { it > 0L }?.let {
            auditLogEntryTimeText(it, System.currentTimeMillis(), MANAGEMENT_VENUE_ZONE)
        },
        managementLogMachine(entry),
        managementLogSourceWord(entry.operationSource),
        modifier = Modifier.padding(top = 3.dp)
    )
    // 玩家操作现场队列 (1.4.0, M4): the nickname in “由“北川”操作。” opens that player's profile,
    // where the server names who did it and the profile is still in the library.
    val actor = managementLogActorParts(entry)?.takeIf {
        onOpenActor != null && state.overview?.profiles?.any { it.id == entry.actorProfileId } == true
    }
    if (actor != null && onOpenActor != null) {
        val profileId = entry.actorProfileId.orEmpty()
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append(actor.first)
                withLink(
                    androidx.compose.ui.text.LinkAnnotation.Clickable(
                        "actor",
                        androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = SystemBlue))
                    ) { onOpenActor(profileId) }
                ) { append(actor.second) }
                append(actor.third)
            },
            color = SecondaryText,
            fontSize = QueueTextSize.Body,
            lineHeight = (18f / 0.86f).sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    } else if (entry.detail.isNotBlank()) {
        Text(
            entry.detail,
            color = SecondaryText,
            fontSize = QueueTextSize.Body,
            lineHeight = (18f / 0.86f).sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
    val shown = layout
    when (kind) {
        "LAYOUT" -> when {
            loading -> {
                SectionLabel("这项操作刚完成时", top = 14.dp)
                LogDiagramMessage("正在读取")
            }
            failed -> {
                SectionLabel("这项操作刚完成时", top = 14.dp)
                LogDiagramMessage("暂时无法读取这项操作刚完成时的排队情况。请稍后重新打开这一项。")
            }
            shown != null -> {
                SectionLabel("这项操作刚完成时", top = 14.dp)
                shown.forEach { LogDiagramMachineView(it) }
            }
        }
        "OLD" -> LogOldEntryNote()
    }
}

/** 查看回溯后的变化 (.rbp span): white, blue; the spinner and 正在读取回溯后的变化 while it reads. */
@Composable
private fun RollbackPanelButton(reading: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled || reading) SystemBlue else TertiaryText
    Row(
        Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(CardBackground)
            .clickable(enabled = enabled && !reading, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (reading) {
            CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            if (reading) "正在读取回溯后的变化" else "查看回溯后的变化",
            color = color,
            fontSize = QueueTextSize.Control,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Sends ROLLBACK_PREVIEW and follows it, once a second, for at most
 * [ROLLBACK_PREVIEW_WAIT_MILLIS]: the confirmation with what it would change, or a red banner.
 */
private fun readPreview(
    state: ManagementState,
    flow: ManagementRollbackFlow,
    scope: CoroutineScope,
    queueId: String,
    entry: ManagementLogEntry
) {
    val token = flow.startRead()
    flow.job = scope.launch {
        val api = state.api()
        // Sent to the end even when the sheet closes meanwhile, so that its ID is known and the
        // command can be taken back; the check runs in the same step, before a close can slip in.
        val first = try {
            withContext(NonCancellable) {
                val sent = api.requestRollbackPreview(queueId, entry.eventId)
                when {
                    // Closed while it was being sent: nobody waits for it.
                    !flow.isCurrent(token) -> {
                        if (sent.rollbackWaiting()) state.cancelQuietly(sent.commandId)
                        null
                    }
                    else -> {
                        if (sent.rollbackWaiting()) flow.pendingCommandId = sent.commandId
                        sent
                    }
                }
            }
        } catch (throwable: Throwable) {
            if (throwable !is CancellationException && flow.isCurrent(token)) {
                flow.close()
                state.fail(managementFailureText(throwable, "请求没有送达服务端，请稍后再试。"), MANAGEMENT_NOT_DONE_TITLE)
            }
            return@launch
        } ?: return@launch
        var result = first
        val giveUpAt = System.currentTimeMillis() + ROLLBACK_PREVIEW_WAIT_MILLIS
        // A close meanwhile cancels this wait (and takes the command back).
        while (result.rollbackWaiting() && first.commandId.isNotEmpty() && System.currentTimeMillis() < giveUpAt) {
            delay(1_000L)
            result = runCatching { api.fetchCommand(first.commandId) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(result)
        }
        if (!flow.isCurrent(token)) return@launch
        flow.reading = false
        val read = parseManagementRollbackPreview(result.resultPayload)
        when {
            // Given up: close() takes the command back, so the terminal does not read it later.
            result.rollbackWaiting() -> {
                flow.close()
                state.fail("现场终端未及时响应，暂时无法读取回溯后的变化。", MANAGEMENT_NOT_DONE_TITLE)
            }
            result.status.equals("REJECTED", true) || result.status.equals("FAILED", true) -> {
                flow.pendingCommandId = null
                flow.close()
                state.fail(result.detail ?: "现场终端没有执行这次操作。")
            }
            // Taken back elsewhere (a newer reading): nothing to show.
            result.status.equals("CANCELLED", true) -> {
                flow.pendingCommandId = null
                flow.close()
            }
            read == null -> {
                flow.pendingCommandId = null
                flow.close()
                state.fail("现场终端未返回回溯后的变化，请稍后重试。", MANAGEMENT_NOT_DONE_TITLE)
            }
            else -> {
                flow.pendingCommandId = null
                flow.preview = read
            }
        }
    }
}

private fun ManagementCommandResult.rollbackWaiting() =
    status.uppercase() in setOf("PENDING", "PROCESSING", "IN_PROGRESS")

/** R4: what goes back, which registrations change, the note, and the red 回溯排队状态. */
@Composable
private fun RollbackConfirmSheet(
    state: ManagementState,
    flow: ManagementRollbackFlow,
    overview: ManagementOverview,
    entry: ManagementLogEntry,
    preview: ManagementRollbackPreview,
    onApplied: () -> Unit
) {
    val time = managementClock(preview.eventTimeMillis.takeIf { it > 0L } ?: entry.occurredAtMillis)
    AppSheet(onDismiss = { flow.close() }) {
        SheetTitle("将排队状态回溯到 $time？")
        SheetTopLine()
        Text(
            joinDetail(
                entry.detail.trim().removeSuffix("。").ifBlank { entry.title },
                managementLogSourceWord(entry.operationSource)
            ),
            color = SecondaryText,
            fontSize = QueueTextSize.Body,
            lineHeight = 20.sp,
            modifier = Modifier.padding(top = 3.dp)
        )
        RollbackLabel("此后的操作（${preview.undoneCount} 项）", top = 14.dp)
        RowGroup(top = 8.dp) {
            preview.undone.forEachIndexed { index, operation ->
                if (index > 0) RollbackDivider()
                RollbackRow(
                    time = managementClock(operation.timeMillis),
                    name = operation.title,
                    detail = joinDetail(
                        operation.subject.ifBlank { operation.machineName.orEmpty() },
                        managementLogSourceWord(operation.source)
                    ),
                    detailColor = SecondaryText
                )
            }
            if (preview.undoneMore > 0) {
                if (preview.undone.isNotEmpty()) RollbackDivider()
                RollbackRow(time = null, name = "另有 ${preview.undoneMore} 项操作", detail = "", detailColor = SecondaryText)
            }
        }
        if (preview.changes.isNotEmpty()) {
            RollbackLabel("回溯后有变化的登记", top = 18.dp)
            RowGroup(top = 8.dp) {
                preview.changes.forEachIndexed { index, change ->
                    if (index > 0) RollbackDivider()
                    RollbackRow(
                        time = null,
                        name = change.name,
                        detail = change.text,
                        detailColor = if (change.kind == "RESTORED") SuccessText else SystemBlue
                    )
                }
            }
        }
        if (preview.notRestored.isNotEmpty()) {
            RollbackLabel("不会恢复的登记", top = 18.dp)
            RowGroup(top = 8.dp) {
                preview.notRestored.forEachIndexed { index, item ->
                    if (index > 0) RollbackDivider()
                    RollbackRow(time = null, name = item.name, detail = item.reason, detailColor = SecondaryText)
                }
            }
        }
        Text(
            "$time 之后创建的登记将保留，并按创建先后排在各自所在机台的队尾。确认前如果排队状态有新的变动，现场终端不会执行本次回溯。",
            color = TertiaryText,
            fontSize = QueueTextSize.Caption,
            lineHeight = 18.6.sp,
            modifier = Modifier.padding(top = 10.dp)
        )
        SheetActions(
            confirmText = "确认",
            onConfirm = {
            // Sent once: the sheet is closed by the first tap, so a second (in the same moment)
            // finds no preview and sends nothing.
            if (flow.preview !== preview) return@SheetActions
            val queueId = overview.queueId
            val count = preview.undoneCount
            flow.close()
            state.track(
                ManagementOperationLabel("回溯排队状态", "所选操作之后的 $count 项操作", "排队状态已回溯到 $time。"),
                setOf(ROLLBACK_KEY),
                onDone = onApplied,
                reasonOnlyWhenRefused = true
            ) { api -> api.applyRollback(queueId, preview.eventId, preview.latestEventId) }
        },
            onCancel = { flow.close() },
            danger = true,
            enabled = !state.isPending(ROLLBACK_KEY)
        )
    }
}

/** The sheet's .slabel: 12 semibold, the line after it; its top as the mockup's (14 for the first). */
@Composable
private fun RollbackLabel(text: String, top: Dp) {
    Row(Modifier.fillMaxWidth().padding(top = top), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = SecondaryText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(SectionLine))
    }
}

@Composable
private fun RollbackDivider() {
    HorizontalDivider(Modifier.padding(start = 12.dp), thickness = 1.dp, color = Hairline)
}

/** One row (.ch): the time (34 wide), the name (semibold, at least 64), what it is. */
@Composable
private fun RollbackRow(time: String?, name: String, detail: String, detailColor: Color) {
    // align-items: baseline, as the mockup's.
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (time != null) {
            Text(time, color = TertiaryText, fontSize = QueueTextSize.Caption, modifier = Modifier.width(34.dp).alignByBaseline())
        }
        Text(
            name,
            color = PrimaryText,
            fontSize = QueueTextSize.Control,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 21.sp,
            modifier = Modifier.widthIn(min = 64.dp).alignByBaseline()
        )
        if (detail.isNotEmpty()) {
            Text(
                detail,
                color = detailColor,
                fontSize = QueueTextSize.Caption,
                lineHeight = 18.6.sp,
                modifier = Modifier.weight(1f).alignByBaseline()
            )
        }
    }
}
