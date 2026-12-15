package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.Box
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
    /** 移除登记？ (P6). */
    data object Remove : OperationStep
    /** The three no-show cards (P7). */
    data object NoShow : OperationStep
    /** 确认暂缓一次？ and the others, for [resolution]. */
    data class NoShowConfirm(val resolution: String) : OperationStep
    /** 推进至此位置？ (P8). */
    data object Advance : OperationStep
    /** 撤回至等待顺序？ (P9). */
    data object Withdraw : OperationStep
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

    fun viewOf(flow: OperationFlow, view: QueueView): OperationFlowView? {
        val machine = view.machines.firstOrNull { it.id == flow.machineId } ?: return null
        val all = machine.playing + machine.waitingPositions.flatMap { it.registrations }
        val current = flow.registrations.mapNotNull { seen -> all.firstOrNull { it.registrationId == seen.registrationId } }
        val next = PlayerQueueActions.nextWaitingGroup(machine, view.data.registrationExtras)
        val nextIndex = next.firstOrNull()?.let { first ->
            machine.waitingPositions.indexOfFirst { position -> position.registrations.any { it.registrationId == first.registrationId } }
        } ?: -1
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
        val title = PlayerQueueCopy.successTitle(action, startsNext = pinned.nextIds.isNotEmpty(), resolution = resolution)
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
            PlayerQueueActions.ADVANCE_TO_WAITING_POSITION -> "推进至此位置"
            PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT -> "撤回至等待顺序"
            else -> "操作现场队列"
        }
    }
}

/**
 * The parts a position's sheet adds above its registrations (P2, P10): 在现场扫码后可以操作 with
 * 扫码 (or why nothing can be done), and 结束本轮 on the playing position; then the label
 * 此位置中的登记 with 移除登记 on its right.
 */
@Composable
fun PositionOperationsTop(actions: PositionActions, onScan: () -> Unit, onEndRound: () -> Unit, onRemove: () -> Unit) {
    actions.gate?.let { gate -> OperationGate(gate.title, gate.text, if (gate.scan) onScan else null) }
    actions.endRound?.let { endRound ->
        SheetPrimary("结束本轮", onClick = onEndRound, enabled = endRound.enabled, icon = OperationIcon.END_ROUND)
        if (endRound.reason.isNotEmpty()) PageNote(endRound.reason, top = 6.dp)
    }
    PositionRegistrationsHeading(
        top = 18.dp,
        action = actions.remove.title,
        icon = OperationIcon.REMOVE_REGISTRATION,
        enabled = actions.remove.enabled,
        onAction = { if (actions.remove.enabled) onRemove() }
    )
}

/**
 * The parts under the registrations (P2–P4): why 移除 is grey, then the two light panels
 * 屏幕记录与现场不一致时 (撤回至等待顺序 or 推进至此位置) and 玩家不在现场时.
 */
@Composable
fun PositionOperationsBottom(actions: PositionActions, onCorrection: () -> Unit, onNoShow: () -> Unit) {
    if (actions.remove.reason.isNotEmpty()) PageNote(actions.remove.reason, top = 6.dp)
    actions.correction?.let { correction ->
        QueuePanel(PlayerQueueCopy.CORRECTION_SECTION_TITLE, correction.description) {
            QueuePanelButton(
                correction.title,
                if (correction.action == PlayerQueueActions.ADVANCE_TO_WAITING_POSITION) OperationIcon.ADVANCE_TO_POSITION else OperationIcon.RETURN_TO_WAITING,
                danger = true,
                enabled = correction.enabled
            ) { if (correction.enabled) onCorrection() }
        }
    }
    actions.noShow?.let { noShow ->
        QueuePanel(PlayerQueueCopy.NO_SHOW_SECTION_TITLE, noShow.description) {
            QueuePanelButton(noShow.title, OperationIcon.NO_SHOW, danger = true, enabled = noShow.enabled) {
                if (noShow.enabled) onNoShow()
            }
        }
    }
}

/** The confirmation, waiting or failure of these operations, over 排队状态. */
@Composable
fun QueueOperationSheets(operations: QueueOperations, view: QueueView, closeDetail: () -> Unit) {
    val sheet = operations.sheet ?: return
    val waiting = sheet is OperationSheet.Waiting
    AppSheet(onDismiss = { if (sheet is OperationSheet.Confirm) operations.back() else operations.close() }, dismissible = !waiting) {
        when (sheet) {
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
                NextGroupRow(flowView.nextName) {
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
            SheetTitle(if (group) "移除这组登记？" else "移除登记？", OperationIcon.REMOVE_REGISTRATION)
            SheetText(
                if (group) {
                    "确认后会同时移除这个位置中的 ${registrations.size} 份登记；玩家如需继续游玩，需要重新加入队尾。"
                } else {
                    "确认后会移除这份登记；玩家如需继续游玩，需要重新加入队尾。"
                }
            )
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
                if (group) "移除这组登记" else "移除登记",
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
            OperatorNote(operatorLine)
            SheetTextButton("取消", operations::back)
        }
        is OperationStep.NoShowConfirm -> {
            val confirmation = PlayerQueueActions.noShowConfirmation(machine, registrations, flow.isPlaying, step.resolution)
            SheetTitle(confirmation.title, if (confirmation.remove) OperationIcon.REMOVE_REGISTRATION else null)
            SheetText(confirmation.text)
            OperatorNote(if (confirmation.remove) removalLine else operatorLine)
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
            SheetText("确认后，系统会按正常轮换规则连续处理，直到这个位置进入游玩位置；之前能够正常进入游玩位置的登记会按已经完成游玩处理，并按实际游玩顺序回到队尾。")
            OperatorNote(PlayerQueueCopy.affectedOperatorNote(name))
            SheetPrimary(
                "确认并补记轮次",
                onClick = { send(PlayerQueueActions.ADVANCE_TO_WAITING_POSITION) },
                danger = true,
                icon = OperationIcon.ADVANCE_TO_POSITION
            )
            SheetTextButton("取消", operations::back)
        }
        OperationStep.Withdraw -> {
            SheetTitle("撤回至等待顺序？", OperationIcon.RETURN_TO_WAITING)
            SheetText("所选登记会离开游玩位置并回到队首；游玩位置保持空缺，系统不会自动开始下一轮。")
            val pairedName = machine.pairedMachineId?.let { id -> view.machines.firstOrNull { it.id == id }?.name }
            PlayerQueueActions.withdrawPairedNotice(registrations, pairedName).takeIf { it.isNotEmpty() }?.let { SheetNotice(it) }
            OperatorNote(PlayerQueueCopy.affectedOperatorNote(name))
            SheetPrimary(
                "确认撤回",
                onClick = { send(PlayerQueueActions.RETURN_PLAYING_TO_WAITING_FRONT) },
                danger = true,
                icon = OperationIcon.RETURN_TO_WAITING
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
    // Grey for the same reasons as on the position; a tap says why (the gate's first).
    val reason = actions.gate?.text ?: endRound.reason
    return OwnEndRound(if (endRound.enabled) "" else reason.ifEmpty { PlayerQueueCopy.UNAVAILABLE_TEXT }) {
        operations.start(OperationStep.EndRound, machine, machine.playing, isPlaying = true, fromOwn = true, view = view)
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
        onEndRound = { start(OperationStep.EndRound, machine.playing) },
        onRemove = { start(OperationStep.Remove, registrations) },
        onCorrection = {
            val advance = actions.correction?.action == PlayerQueueActions.ADVANCE_TO_WAITING_POSITION
            start(if (advance) OperationStep.Advance else OperationStep.Withdraw, registrations)
        },
        onNoShow = { start(OperationStep.NoShow, registrations) }
    )
}
