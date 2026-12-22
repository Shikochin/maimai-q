package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.DisabledBackground
import com.abcccc.maimaiqueue.OperationIconImage
import com.abcccc.maimaiqueue.TertiaryText
import com.abcccc.maimaiqueue.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.player.CommandDelivery
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.PlayerQueueActionSender
import com.abcccc.maimaiqueue.player.PlayerQueueActions
import com.abcccc.maimaiqueue.player.PlayerQueueCopy
import com.abcccc.maimaiqueue.player.PositionActions
import com.abcccc.maimaiqueue.player.RegistrationActions
import com.abcccc.maimaiqueue.player.QueueCommandOutcome
import com.abcccc.maimaiqueue.player.QueueMachine
import com.abcccc.maimaiqueue.player.QueueRegistration
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.app.data.VenueRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// 玩家操作现场队列 (1.4.0; plan 5.1, mockup P1–P11): the parts a position's sheet adds, the
// confirmations of the five operations with the line naming who acts, and the sending, which is
// followed as the player's own operations are (a waiting sheet, then a banner or why not). The
// rules and sentences are PlayerQueueActions, the website's playerQueueActions.js in Kotlin.

/** A step of a confirmation (P5–P9); the last of [OperationFlow.steps] is shown. */
sealed interface OperationStep {
    /** 结束本轮游玩 (P5). */
    data object EndRound : OperationStep
    /** 仅结束本轮？ */
    data object EndOnly : OperationStep
    /** 移除本轮玩家的登记并开始下一轮？ */
    data object RemoveCurrent : OperationStep
    /** 移除这份登记？ (P6). */
    data object Remove : OperationStep
    /** The three no-show cards (P7). */
    data object NoShow : OperationStep
    /** 暂缓一次？ and the others, for [resolution]. */
    data class NoShowConfirm(val resolution: String) : OperationStep
    /** 推进至此位置？ (P8). */
    data object Advance : OperationStep
    /** 撤回至等待顺序？ (P9). */
    data object Withdraw : OperationStep
    /** 补入至游玩位置？ (1.4.1, the management app's confirmation). */
    data object MoveIntoPlaying : OperationStep
}

/**
 * The confirmation open now: the steps taken, and what the player saw when it was opened, which
 * must still hold when it is sent (plan 4.1): the machine, the chosen registrations, the playing
 * ones and those who would enter next.
 */
data class OperationFlow(
    val steps: List<OperationStep>,
    /** Opened from 我的排队 (P1) rather than from a position's sheet. */
    val fromOwn: Boolean,
    val machineId: String,
    val isPlaying: Boolean,
    val registrations: List<QueueRegistration>,
    val playingIds: List<String?>,
    val nextIds: List<String?>
) {
    val step: OperationStep get() = steps.last()
    val registrationIds: List<String?> get() = registrations.map { it.registrationId }
}

/** What the open confirmation shows, from the queue as the app holds it now. */
class OperationFlowView(
    val machine: QueueMachine,
    /** The registrations as they are now; as they were seen when one of them has left meanwhile. */
    val registrations: List<QueueRegistration>,
    val next: List<QueueRegistration>,
    /** Where [next] waits (位置 A1), without ·固定组合: the terminal's sentence names the position. */
    val nextName: String,
    /** The registrations, the playing ones and the next group are still those the player saw. */
    val unchanged: Boolean
)

/** The sheet of these operations over 排队状态, in place of the position's sheet. */
sealed interface OperationSheet {
    data class Confirm(val flow: OperationFlow) : OperationSheet
    data class Waiting(val title: String) : OperationSheet
    data class Failed(val title: String, val heading: String, val text: String) : OperationSheet
    /**
     * 在现场扫码后可以操作 with 扫码 and 关闭 (1.4.1): a grey operation tapped while the player has
     * not confirmed being on site.
     */
    data object ScanGate : OperationSheet
}

/** The open confirmation or waiting, and the operation being followed. */
class QueueOperations(
    private val apiOf: () -> PlayerApi?,
    private val repositoryOf: () -> VenueRepository?,
    /** Shows the result banner of 排队状态 (the one the player's own operations use). */
    private val showBanner: (ResultBanner) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var sheet by mutableStateOf<OperationSheet?>(null)
    /** An operation is being followed; nothing else is sent meanwhile. */
    var running by mutableStateOf(false)
        private set
    /** The server has not answered yet and the same request is being sent again. */
    var confirming by mutableStateOf(false)
        private set

    val flow: OperationFlow? get() = (sheet as? OperationSheet.Confirm)?.flow

    /** Opens [step] for [registrations] of [machine]; [isPlaying]: the playing position. */
    fun start(
        step: OperationStep,
        machine: QueueMachine,
        registrations: List<QueueRegistration>,
        isPlaying: Boolean,
        fromOwn: Boolean,
        view: QueueView
    ) {
        if (registrations.isEmpty() || running) return
        sheet = OperationSheet.Confirm(
            OperationFlow(
                steps = listOf(step),
                fromOwn = fromOwn,
                machineId = machine.id,
                isPlaying = isPlaying,
                registrations = registrations,
                playingIds = machine.playing.map { it.registrationId },
                nextIds = PlayerQueueActions.nextWaitingGroup(machine, view.data.registrationExtras).map { it.registrationId }
            )
        )
    }

    fun go(step: OperationStep) {
        val current = flow ?: return
        sheet = OperationSheet.Confirm(current.copy(steps = current.steps + step))
    }

    /** 取消 and 返回: one step back; from the first, back to the position's sheet (or 我的排队). */
    fun back() {
        val current = flow ?: run {
            sheet = null
            return
        }
        sheet = if (current.steps.size > 1) OperationSheet.Confirm(current.copy(steps = current.steps.dropLast(1))) else null
    }

    fun close() {
        sheet = null
    }

    /** A grey operation tapped under 在现场扫码后可以操作 (1.4.1): the dialog with 扫码. */
    fun showScanGate() {
        if (!running) sheet = OperationSheet.ScanGate
    }

    fun viewOf(flow: OperationFlow, view: QueueView): OperationFlowView? {
        val machine = view.machines.firstOrNull { it.id == flow.machineId } ?: return null
        val all = machine.playing + machine.waitingPositions.flatMap { it.registrations }
        val current = flow.registrations.mapNotNull { seen -> all.firstOrNull { it.registrationId == seen.registrationId } }
        val next = PlayerQueueActions.nextWaitingGroup(machine, view.data.registrationExtras)
        val nextIds = next.map { it.registrationId }.toSet()
        val nextIndex = machine.waitingPositions.indexOfFirst { position ->
            nextIds.isNotEmpty() && position.registrations.map { it.registrationId }.toSet() == nextIds
        }
        val whole = current.size == flow.registrations.size
        return OperationFlowView(
            machine = machine,
            registrations = if (whole) current else flow.registrations,
            next = next,
            nextName = if (nextIndex >= 0) "位置 ${machine.id}${nextIndex + 1}" else "",
            unchanged = whole &&
                machine.playing.map { it.registrationId } == flow.playingIds &&
                next.map { it.registrationId } == flow.nextIds
        )
    }

    /**
     * Sends [action] from the queue as the app holds it now, after checking that what the player
     * confirmed still holds; [closeDetail] closes the position's sheet under the confirmation.
     */
    fun submit(view: QueueView, action: String, resolution: String?, closeDetail: () -> Unit) {
        val pinned = flow ?: return
        if (running) return
        val api = apiOf() ?: return
        val current = viewOf(pinned, view)
        if (!pinned.fromOwn) closeDetail()
        val access = view.playerQueueAccess
        val gate = PlayerQueueActions.accessGate(access, view.operationsTerminalOnline)
        val fields = view.snapshot?.fields
        val queueId = fields?.queueId
        val revision = view.data.queueRevision
        if (access == null || gate != null || current == null || !current.unchanged || fields == null || queueId == null || revision == null) {
            sheet = null
            showBanner(ResultBanner(BannerKind.FAILURE, NOT_DONE, gate?.text ?: PlayerQueueCopy.QUEUE_CHANGED_TEXT))
            return
        }
        val body = PlayerQueueActions.requestBody(
            action = action,
            machine = current.machine,
            queueId = queueId,
            queueRevision = revision,
            machineConfigurationRevision = fields.machineConfigurationRevision,
            registrationIds = pinned.registrationIds.filterNotNull(),
            noShowResolution = resolution
        )
        val title = PlayerQueueCopy.successTitle(action, startsNext = pinned.nextIds.isNotEmpty())
        val waitingTitle = operationLabel(action, pinned.registrations.size > 1)
        running = true
        confirming = false
        sheet = OperationSheet.Waiting(waitingTitle)
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                PlayerQueueActionSender(api).send(body, title) { now -> scope.launch { confirming = now } }
            }
            running = false
            confirming = false
            val waiting = sheet is OperationSheet.Waiting
            when (outcome.kind) {
                QueueCommandOutcome.Kind.SUCCESS -> {
                    if (waiting) sheet = null
                    showBanner(ResultBanner(BannerKind.SUCCESS, outcome.title, outcome.detail))
                }
                QueueCommandOutcome.Kind.PENDING -> {
                    if (waiting) sheet = null
                    showBanner(ResultBanner(BannerKind.RUNNING, outcome.title, outcome.detail))
                }
                else -> if (waiting) {
                    sheet = OperationSheet.Failed(waitingTitle, outcome.title, outcome.detail)
                } else {
                    showBanner(ResultBanner(BannerKind.FAILURE, outcome.title, outcome.detail))
                }
            }
            // A 401 is read again there: the account's session has ended (登录已失效).
            repositoryOf()?.refresh()
            repositoryOf()?.refreshAfterChange(now = false)
        }
    }

    companion object {
        const val NOT_DONE = PlayerQueueActionSender.NOT_DONE_TITLE

        /** The operation's name, as its button names it, for the waiting sheet. */
        fun operationLabel(action: String, group: Boolean): String = when (action) {
            PlayerQueueActions.FINISH_ROUND -> "结束本轮"
            PlayerQueueActions.END_ROUND_ONLY -> "仅结束本轮"
            PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT -> "移除本轮玩家的登记并开始下一轮"
            PlayerQueueActions.REMOVE_REGISTRATIONS -> if (group) "移除这组登记" else "移除登记"
            PlayerQueueActions.MARK_NO_SHOW -> if (group) "这组玩家未到场" else "这名玩家未到场"
            PlayerQueueActions.ADVANCE_TO_WAITING_POSITION -> "推进至指定等待位置"
            PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT -> "撤回至等待顺序"
            PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> "补入至游玩位置"
            else -> "使用移动设备操作队列"
        }
    }
}

/**
 * The parts a position's sheet adds above its registrations (P2, P10): 在现场扫码后可以操作 with
 * 扫码 (or why nothing can be done), and 结束本轮 on the playing position and on 位置 A1 (1.4.1,
 * with the terminal's sentence there); then the label 此位置中的登记 with 移除登记 on its right.
 * A grey button tapped under 在现场扫码后可以操作 calls [onGate] (1.4.1).
 */
@Composable
fun PositionOperationsTop(
    actions: PositionActions,
    onScan: () -> Unit,
    onEndRound: () -> Unit,
    onRemove: () -> Unit,
    onGate: () -> Unit = {},
    /** False while the result of the scan of 在现场扫码后可以操作 stands where the gate was (1.4.1). */
    showGate: Boolean = true
) {
    val scanGate = actions.gate?.scan == true
    if (showGate) actions.gate?.let { gate -> OperationGate(gate.title, gate.text, if (gate.scan) onScan else null) }
    actions.endRound?.let { endRound ->
        OperationPrimary("结束本轮", OperationIcon.END_ROUND, endRound.enabled) {
            if (endRound.enabled) onEndRound() else if (scanGate) onGate()
        }
        val note = endRound.reason.ifEmpty { endRound.description }
        if (note.isNotEmpty()) PageNote(note, top = 6.dp)
    }
    PositionRegistrationsHeading(
        top = 18.dp,
        action = actions.remove.title,
        icon = OperationIcon.REMOVE_REGISTRATION,
        enabled = actions.remove.enabled,
        onAction = { if (actions.remove.enabled) onRemove() else if (scanGate) onGate() }
    )
}

/**
 * The parts under the registrations (P2–P4): why 移除 is grey, then the two light panels
 * 屏幕记录与现场不一致时 (撤回至等待顺序 or 推进至此位置) and 玩家不在现场时.
 */
@Composable
fun PositionOperationsBottom(actions: PositionActions, onCorrection: () -> Unit, onNoShow: () -> Unit, onGate: () -> Unit = {}) {
    if (actions.remove.reason.isNotEmpty()) PageNote(actions.remove.reason, top = 6.dp)
    OperationPanels(actions.gate, actions.correction, actions.noShow, onCorrection, onNoShow, onGate)
}

/**
 * The two light panels of a position or a registration: 屏幕记录与现场不一致时 (撤回至等待顺序,
 * 推进至此位置 or 补入至游玩位置) and 玩家不在现场时. A grey button tapped under 在现场扫码后可以操作
 * calls [onGate].
 */
@Composable
private fun OperationPanels(
    gate: com.abcccc.maimaiqueue.player.PlayerQueueGate?,
    correction: com.abcccc.maimaiqueue.player.CorrectionPart?,
    noShow: com.abcccc.maimaiqueue.player.NoShowPart?,
    onCorrection: () -> Unit,
    onNoShow: () -> Unit,
    onGate: () -> Unit
) {
    val scanGate = gate?.scan == true
    correction?.let { part ->
        QueuePanel(PlayerQueueCopy.CORRECTION_SECTION_TITLE, part.description) {
            QueuePanelButton(
                part.title,
                when (part.action) {
                    PlayerQueueActions.ADVANCE_TO_WAITING_POSITION -> OperationIcon.ADVANCE_TO_POSITION
                    PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> OperationIcon.MOVE_INTO_PLAYING
                    else -> OperationIcon.RETURN_TO_WAITING
                },
                danger = true,
                enabled = part.enabled
            ) { if (part.enabled) onCorrection() else if (scanGate) onGate() }
        }
    }
    noShow?.let { part ->
        QueuePanel(PlayerQueueCopy.NO_SHOW_SECTION_TITLE, part.description) {
            QueuePanelButton(part.title, OperationIcon.NO_SHOW, danger = true, enabled = part.enabled) {
                if (part.enabled) onNoShow() else if (scanGate) onGate()
            }
        }
    }
}

/**
 * The parts another player's registration sheet adds above its details (1.4.1, as the website's
 * PlayerQueuePositionActions kind registration): 在现场扫码后可以操作 with 扫码, or why nothing can
 * be done.
 */
@Composable
fun RegistrationOperationsTop(actions: RegistrationActions, onScan: () -> Unit) {
    actions.gate?.let { gate -> OperationGate(gate.title, gate.text, if (gate.scan) onScan else null) }
}

/**
 * Under the registration's details (1.4.1, as the website): why 移除登记 (the small text beside
 * 查看日志) is grey, then the two light panels.
 */
@Composable
fun RegistrationOperationsBottom(
    actions: RegistrationActions,
    onCorrection: () -> Unit,
    onNoShow: () -> Unit,
    onGate: () -> Unit
) {
    // 移除登记 itself is the small text on the right of 查看日志 (2026-12-16); why it is grey here.
    val remove = actions.remove
    if (remove.reason.isNotEmpty()) PageNote(remove.reason, top = 6.dp)
    OperationPanels(actions.gate, actions.correction, actions.noShow, onCorrection, onNoShow, onGate)
}

/**
 * What the scan of 在现场扫码后可以操作 came to (1.4.1), where the gate was on the sheet it went
 * back to, as the website shows it: 已在现场确认 in the gate's blue, or why not in its grey.
 */
@Composable
fun OnSiteConfirmNotice(result: ResultBanner) {
    if (result.kind != BannerKind.SUCCESS) {
        OperationGate(null, result.detail, null)
        return
    }
    Column(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SoftBlue)
            .padding(horizontal = 13.dp, vertical = 10.dp)
    ) {
        Text(result.title, color = SystemBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
        Text(result.detail, color = com.abcccc.maimaiqueue.SecondaryText, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 1.dp))
    }
}

/**
 * The main button of an operation with its icon (SheetPrimary's), which stays tappable when grey,
 * so that a tap can say why (在现场扫码后可以操作, 1.4.1).
 */
@Composable
private fun OperationPrimary(text: String, icon: OperationIcon, enabled: Boolean, onClick: () -> Unit) {
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
            .background(if (enabled) SystemBlue else DisabledBackground)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = if (enabled) Color.White else TertiaryText
        OperationIconImage(icon, color, 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * 结束本轮 in place of a machine's 新登记预计等待 (1.4.1, as the management app's QueueRoundButton):
 * soft blue, grey when it cannot be used; a grey one stays tappable so that it can say why.
 */
@Composable
fun MachineRoundButtonView(enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) SystemBlue else TertiaryText
    Row(
        Modifier.padding(start = 8.dp).height(38.dp).clip(RoundedCornerShape(11.dp))
            .background(if (enabled) SoftBlue else DisabledBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        OperationIconImage(OperationIcon.END_ROUND, color, 16.dp)
        Spacer(Modifier.width(6.dp))
        Text("结束本轮", color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * The confirmation, waiting or failure of these operations, over 排队状态; [onScan]: 扫码 of
 * 在现场扫码后可以操作 (1.4.1), the scan for the on-site confirmation alone.
 */
@Composable
fun QueueOperationSheets(operations: QueueOperations, view: QueueView, closeDetail: () -> Unit, onScan: () -> Unit = {}) {
    val sheet = operations.sheet ?: return
    val waiting = sheet is OperationSheet.Waiting
    AppSheet(onDismiss = { if (sheet is OperationSheet.Confirm) operations.back() else operations.close() }, dismissible = !waiting) {
        when (sheet) {
            OperationSheet.ScanGate -> {
                SheetTitle(PlayerQueueCopy.ON_SITE_CONFIRMATION_TITLE)
                SheetText(PlayerQueueCopy.ON_SITE_CONFIRMATION_TEXT)
                SheetPrimary("扫码", onClick = onScan)
                SheetTextButton("关闭", operations::close)
            }
            is OperationSheet.Waiting -> {
                SheetTitle(sheet.title)
                Box(Modifier.fillMaxWidth().padding(top = 22.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = SystemBlue, trackColor = SoftBlue, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                }
                PageNote(
                    if (operations.confirming) CommandDelivery.CONFIRMING_OPERATION_NOTICE else PlayerQueueCopy.SUBMITTED_NOTICE,
                    centred = true
                )
                Spacer(Modifier.height(14.dp))
                BarButton("在后台等待", onClick = operations::close, secondary = true)
            }
            is OperationSheet.Failed -> {
                SheetTitle(sheet.title)
                SheetNotice(sheet.text, danger = true, title = sheet.heading)
                SheetPrimary("返回", onClick = operations::close)
            }
            is OperationSheet.Confirm -> {
                val flowView = operations.viewOf(sheet.flow, view)
                if (flowView == null) {
                    // The machine has gone from the queue since the confirmation opened.
                    SheetText(PlayerQueueCopy.QUEUE_CHANGED_TEXT)
                    SheetTextButton("关闭", operations::close)
                } else {
                    ConfirmContent(operations, view, sheet.flow, flowView, closeDetail)
                }
            }
        }
    }
}

@Composable
private fun ConfirmContent(operations: QueueOperations, view: QueueView, flow: OperationFlow, flowView: OperationFlowView, closeDetail: () -> Unit) {
    val machine = flowView.machine
    val registrations = flowView.registrations
    val group = registrations.size > 1
    val name = view.playerQueueAccess?.operatorName.orEmpty()
    val operatorLine = PlayerQueueCopy.operatorNote(name)
    val removalLine = PlayerQueueCopy.removalOperatorNote(name, group)
    fun send(action: String, resolution: String? = null) = operations.submit(view, action, resolution, closeDetail)
    when (val step = flow.step) {
        OperationStep.EndRound -> {
            val closingGrace = operationsClosingGrace(view)
            // Not over the player's own registration: 退出排队 removes it (PlayerQueueActions.positionActions).
            val removeCurrent = operationActions(view, machine, machine.playing, isPlaying = true, busy = operations.running)
                ?.endRound?.removeCurrent != false
            val texts = PlayerQueueActions.endRoundTexts(machine, flowView.next, flowView.nextName, closingGrace)
            SheetTitle("结束本轮游玩", OperationIcon.END_ROUND)
            SheetText(texts.main)
            if (flowView.next.isNotEmpty() && !closingGrace) {
                NextGroupRow(flowView.nextName.ifEmpty { "下一轮" }) {
                    val alone = flowView.next.size == 1
                    flowView.next.forEach { registration ->
                        RegistrationBlock(view, machine, registration, preview = false, alone = alone, modifier = Modifier.weight(1f, fill = alone)) { }
                    }
                }
            }
            if (closingGrace) SheetNotice(PlayerQueueCopy.CLOSING_GRACE_END_ROUND_NOTICE)
            OperatorNote(operatorLine)
            if (closingGrace) {
                if (removeCurrent) {
                    SheetPrimary(
                        "移除本轮玩家的登记并开始下一轮",
                        onClick = { operations.go(OperationStep.RemoveCurrent) },
                        danger = true,
                        icon = OperationIcon.REMOVE_REGISTRATION
                    )
                } else {
                    // The only way to end the round here; 结束本轮 is grey for it, unless closing grace began meanwhile.
                    PageNote(PlayerQueueCopy.OWN_REMOVAL_TEXT, top = 6.dp)
                }
            } else {
                // Neither way of ending the round carries the icon (maintainer, 2026-11-28); removing keeps its own.
                SheetPrimary("确认结束本轮并开始下一轮", onClick = { send(PlayerQueueActions.FINISH_ROUND) })
                if (removeCurrent) {
                    OutlineSheetButton("移除本轮玩家的登记并开始下一轮", OperationIcon.REMOVE_REGISTRATION, danger = true, top = 10.dp, iconSize = 16.dp) {
                        operations.go(OperationStep.RemoveCurrent)
                    }
                }
                OutlineSheetButton("仅结束本轮", null, danger = false, top = 10.dp, iconSize = 16.dp) {
                    operations.go(OperationStep.EndOnly)
                }
            }
            SheetTextButton("取消", operations::back)
        }
        OperationStep.EndOnly -> {
            // 仅结束本轮 has no icon: the arrow would not tell it from 结束本轮并开始下一轮.
            SheetTitle("仅结束本轮？")
            SheetText(PlayerQueueActions.endRoundTexts(machine, flowView.next, flowView.nextName, closingGrace = false).endOnly)
            OperatorNote(operatorLine)
            SheetPrimary("确认仅结束本轮", onClick = { send(PlayerQueueActions.END_ROUND_ONLY) })
            SheetTextButton("返回", operations::back)
        }
        OperationStep.RemoveCurrent -> {
            // 开始下一轮？ kept together: wrapped, it left 轮？ alone on a line (the management app's).
            SheetTitle("移除本轮玩家的登记并${keptTogether("开始下一轮？")}", OperationIcon.REMOVE_REGISTRATION)
            SheetText(PlayerQueueActions.endRoundTexts(machine, flowView.next, flowView.nextName, closingGrace = false).remove)
            OperatorNote(PlayerQueueCopy.removalOperatorNote(name, machine.playing.size > 1))
            SheetPrimary(
                "确认移除并开始下一轮",
                onClick = { send(PlayerQueueActions.REMOVE_CURRENT_ROUND_AND_START_NEXT) },
                danger = true,
                icon = OperationIcon.REMOVE_REGISTRATION
            )
            SheetTextButton("返回", operations::back)
        }
        OperationStep.Remove -> {
            SheetTitle(if (group) "移除这组登记？" else "移除这份登记？", OperationIcon.REMOVE_REGISTRATION)
            SheetText(
                if (group) {
                    "确认后将同时移除这个位置中的 ${registrations.size} 份登记。玩家如需继续游玩，须重新加入排队。"
                } else {
                    registrations.singleOrNull()
                        ?.let { "确认后将移除“${it.displayId}”的登记。玩家如需继续游玩，须重新加入排队。" }
                        ?: "确认后将移除这份登记。玩家如需继续游玩，须重新加入排队。"
                }
            )
            // One registration of a fixed pair (its own sheet, 1.4.1): the management app's sentence.
            PlayerQueueActions.removalFixedPairNotice(registrations).takeIf { it.isNotEmpty() }?.let { SheetNotice(it) }
            SheetNotice(PlayerQueueCopy.removalReminder(group))
            // The 未到场 button in its panel without a heading (P6): grey with the position's reason.
            if (registrations.none { it.onlineRegistrationPendingCheckIn }) {
                val reason = PlayerQueueActions.noShowReason(machine, registrations, view.data.registrationExtras)
                QueuePanel(null, reason.ifEmpty { PlayerQueueCopy.removalNoShowExplanation(group) }) {
                    QueuePanelButton(
                        if (group) "这组玩家未到场" else "这名玩家未到场",
                        OperationIcon.NO_SHOW,
                        danger = true,
                        enabled = reason.isEmpty()
                    ) { if (reason.isEmpty()) operations.go(OperationStep.NoShow) }
                }
            }
            OperatorNote(removalLine)
            SheetPrimary(
                "确认移除",
                onClick = { send(PlayerQueueActions.REMOVE_REGISTRATIONS) },
                danger = true,
                icon = OperationIcon.REMOVE_REGISTRATION
            )
            SheetTextButton("取消", operations::back)
        }
        OperationStep.NoShow -> {
            val allowDefer = view.data.accountQueue?.queue?.rules?.allowDeferOneRound ?: true
            val choices = PlayerQueueActions.noShowChoices(machine, registrations, flow.isPlaying, view.data.registrationExtras, allowDefer)
            SheetTitle(choices.title, OperationIcon.NO_SHOW)
            if (choices.playingNotice.isNotEmpty()) NoticeBox(null, choices.playingNotice, NoticeTone.INFO, top = 10.dp)
            SheetText(choices.intro)
            if (choices.pairedNotice.isNotEmpty()) SheetNotice(choices.pairedNotice)
            choices.cards.forEach { card ->
                QueueChoiceCard(
                    title = card.title,
                    summary = card.summary,
                    facts = card.facts,
                    reason = card.reason,
                    destructive = card.destructive,
                    titleIcon = if (card.destructive) OperationIcon.REMOVE_REGISTRATION else null
                ) { operations.go(OperationStep.NoShowConfirm(card.resolution)) }
            }
            OperatorNote(removalLine)
            SheetTextButton("取消", operations::back)
        }
        is OperationStep.NoShowConfirm -> {
            val confirmation = PlayerQueueActions.noShowConfirmation(machine, registrations, flow.isPlaying, step.resolution)
            SheetTitle(confirmation.title, if (confirmation.remove) OperationIcon.REMOVE_REGISTRATION else null)
            SheetText(confirmation.text)
            OperatorNote(removalLine)
            SheetPrimary(
                confirmation.confirm,
                onClick = { send(PlayerQueueActions.MARK_NO_SHOW, step.resolution) },
                danger = confirmation.remove,
                icon = if (confirmation.remove) OperationIcon.REMOVE_REGISTRATION else null
            )
            SheetTextButton("返回", operations::back)
        }
        OperationStep.Advance -> {
            SheetTitle("推进至此位置？", OperationIcon.ADVANCE_TO_POSITION)
            SheetText(
                PlayerQueueCopy.advanceConfirmationText(
                    "所选位置",
                    PlayerQueueCopy.quotedNames(registrations),
                    PlayerQueueCopy.playingPositionName(machine)
                )
            )
            OperatorNote(PlayerQueueCopy.affectedOperatorNote(name))
            SheetPrimary(
                "确认并补记轮次",
                onClick = { send(PlayerQueueActions.ADVANCE_TO_WAITING_POSITION) },
                icon = OperationIcon.ADVANCE_TO_POSITION
            )
            SheetTextButton("取消", operations::back)
        }
        OperationStep.Withdraw -> {
            SheetTitle("撤回至等待顺序？", OperationIcon.RETURN_TO_WAITING)
            // One registration of two that play (its own sheet, 1.4.1): the other stays, as the
            // management app's confirmation says.
            SheetText(PlayerQueueActions.withdrawConfirmationText(machine, registrations))
            val pairedName = machine.pairedMachineId?.let { id -> view.machines.firstOrNull { it.id == id }?.name }
            PlayerQueueActions.withdrawPairedNotice(registrations, pairedName).takeIf { it.isNotEmpty() }?.let { SheetNotice(it) }
            OperatorNote(PlayerQueueCopy.affectedOperatorNote(name))
            SheetPrimary(
                "确认撤回",
                onClick = { send(PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT) },
                icon = OperationIcon.RETURN_TO_WAITING
            )
            SheetTextButton("取消", operations::back)
        }
        OperationStep.MoveIntoPlaying -> {
            // The management app's confirmation, with the line naming who acts (1.4.1).
            SheetTitle("补入至游玩位置？", OperationIcon.MOVE_INTO_PLAYING)
            SheetText(registrations.singleOrNull()?.let { PlayerQueueActions.moveIntoPlayingText(machine, it) }.orEmpty())
            OperatorNote(PlayerQueueCopy.affectedOperatorNote(name))
            SheetPrimary(
                "确认补入",
                onClick = { send(PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND) },
                icon = OperationIcon.MOVE_INTO_PLAYING
            )
            SheetTextButton("取消", operations::back)
        }
    }
}

/** Whether the venue is in its closing grace, where a round ends only by removing its registrations. */
private fun operationsClosingGrace(view: QueueView): Boolean =
    view.snapshot?.fields?.businessHours?.let { QueueSnapshot.closingGrace(it, view.operationsTerminalOnline) } == true

/**
 * What a position's sheet offers (P2–P4, P10), with the closing grace that greys 结束本轮 over the
 * player's own registration; null for none. [busy]: an operation is being followed.
 */
private fun operationActions(
    view: QueueView,
    machine: QueueMachine,
    registrations: List<QueueRegistration>,
    isPlaying: Boolean,
    busy: Boolean
): PositionActions? = PlayerQueueActions.positionActions(
    view.playerQueueAccess,
    machine,
    registrations,
    isPlaying,
    view.data.registrationExtras,
    view.nowMillis,
    view.operationsTerminalOnline,
    busy,
    closingGrace = operationsClosingGrace(view)
)

/** 结束本轮 of 我的排队 while the player's registration plays (P1); null where not offered. */
fun ownEndRound(view: QueueView, operations: QueueOperations): OwnEndRound? {
    val location = view.resolution.location ?: return null
    if (location.kind != com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING) return null
    val machine = view.machines.firstOrNull { it.id == location.machine.id } ?: return null
    if (machine.playing.isEmpty()) return null
    val actions = operationActions(view, machine, machine.playing, isPlaying = true, busy = operations.running) ?: return null
    val endRound = actions.endRound ?: return null
    // Grey for the same reasons as on the position; a tap says why (the gate's first), and under
    // 在现场扫码后可以操作 opens its dialog with 扫码 (1.4.1).
    val reason = actions.gate?.text ?: endRound.reason
    return OwnEndRound(
        if (endRound.enabled) "" else reason.ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT },
        onGate = if (actions.gate?.scan == true) operations::showScanGate else null
    ) {
        operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = true, view = view)
    }
}

/** 结束本轮 in place of a machine's 新登记预计等待 (1.4.1): whether it can be used, and its tap. */
class MachineRound(val enabled: Boolean, val onClick: () -> Unit)

/**
 * 结束本轮 on [machine]'s heading while the player queues here and someone plays (1.4.1); null
 * shows the estimate. A tap opens the end-round confirmation; grey, the dialog of 在现场扫码后可以
 * 操作 or the reason ([onExplain]).
 */
fun machineRound(
    view: QueueView,
    operations: QueueOperations,
    machine: QueueMachine,
    onExplain: (String, String, OperationIcon) -> Unit
): MachineRound? {
    val button = PlayerQueueActions.machineRoundButton(
        view.playerQueueAccess,
        machine,
        view.nowMillis,
        view.operationsTerminalOnline,
        operations.running,
        closingGrace = operationsClosingGrace(view)
    ) ?: return null
    return MachineRound(button.enabled) {
        when {
            button.enabled -> operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = true, view = view)
            button.gate?.scan == true -> operations.showScanGate()
            else -> onExplain(
                "结束本轮",
                button.gate?.text ?: button.reason.ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT },
                OperationIcon.END_ROUND
            )
        }
    }
}

/** What the sheet of [machine]'s position [index] (null: its playing position) offers, and where its buttons lead. */
fun positionOperations(
    view: QueueView,
    operations: QueueOperations,
    machine: QueueMachine,
    index: Int?,
    onScan: () -> Unit
): PositionOperationsCallbacks {
    val playing = index == null
    val registrations = if (playing) machine.playing else machine.waitingPositions.getOrNull(index!!)?.registrations.orEmpty()
    val actions = operationActions(view, machine, registrations, playing, operations.running)
        ?: return PositionOperationsCallbacks(null)
    fun start(step: OperationStep, chosen: List<QueueRegistration>) =
        operations.start(step, machine, chosen, isPlaying = playing, fromOwn = false, view = view)
    return PositionOperationsCallbacks(
        actions = actions,
        onScan = onScan,
        // The playing position's, also from 位置 A1 (1.4.1).
        onEndRound = { operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = false, view = view) },
        onGate = operations::showScanGate,
        onRemove = { start(OperationStep.Remove, registrations) },
        onCorrection = {
            val advance = actions.correction?.action == PlayerQueueActions.ADVANCE_TO_WAITING_POSITION
            start(if (advance) OperationStep.Advance else OperationStep.Withdraw, registrations)
        },
        onNoShow = { start(OperationStep.NoShow, registrations) }
    )
}

/**
 * What another player's registration [registration] of [machine] offers (1.4.1, the terminal's
 * registration menu) and where its buttons lead; null actions show the details alone.
 */
fun registrationOperations(
    view: QueueView,
    operations: QueueOperations,
    machine: QueueMachine,
    registration: QueueRegistration,
    isPlaying: Boolean,
    onScan: () -> Unit
): RegistrationOperationsCallbacks {
    val actions = PlayerQueueActions.registrationActions(
        view.playerQueueAccess,
        machine,
        registration,
        isPlaying,
        view.data.registrationExtras,
        view.nowMillis,
        view.operationsTerminalOnline,
        operations.running,
        closingGrace = operationsClosingGrace(view)
    ) ?: return RegistrationOperationsCallbacks(null)
    fun start(step: OperationStep, registrations: List<QueueRegistration> = listOf(registration)) =
        operations.start(step, machine, registrations, isPlaying = isPlaying, fromOwn = false, view = view)
    return RegistrationOperationsCallbacks(
        actions = actions,
        onScan = onScan,
        onRemove = { start(OperationStep.Remove) },
        onCorrection = {
            start(
                when (actions.correction?.action) {
                    PlayerQueueActions.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> OperationStep.MoveIntoPlaying
                    else -> OperationStep.Withdraw
                }
            )
        },
        // A fixed pair is reported together, as the terminal does (review 2026-12-16).
        onNoShow = { start(OperationStep.NoShow, PlayerQueueActions.noShowRegistrationsOf(machine, registration)) },
        onGate = operations::showScanGate
    )
}
