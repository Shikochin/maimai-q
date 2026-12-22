package com.abcccc.maimaiqueue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.MenuCircleRow
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetNotice
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import com.abcccc.maimaiqueue.phone.SectionLine

// 位置菜单 (mockup m_pos_sheet): the position's name and wait, the round buttons (结束本轮 or 进入游玩
// 位置, 转至, 组成 or 解除固定组合), its registrations (each opens its own sheet), and the two
// panels. 与朋友组成固定组合 of the old registration menu lives here as 组成固定组合.

private sealed interface PositionStep {
    data object Menu : PositionStep
    data object TransferChoose : PositionStep
    data class TransferConfirm(val machineId: String) : PositionStep
    data object PairConfirm : PositionStep
    data object Release : PositionStep
    data object Remove : PositionStep
    data object Advance : PositionStep
    data object Withdraw : PositionStep
    data object MoveIntoPlaying : PositionStep
    data object NoShow : PositionStep
    data class NoShowConfirm(val resolution: String) : PositionStep
    data object FriendMethod : PositionStep
    data object FriendExisting : PositionStep
    data class FriendExistingConfirm(val registrationId: String) : PositionStep
    data object FriendCreate : PositionStep
    data object FriendProfile : PositionStep
    data class FriendProfileConfirm(val profileId: String) : PositionStep
    data object FriendTemporary : PositionStep
    data class FriendTemporaryConfirm(val name: String) : PositionStep
}

@Composable
internal fun ManagementPositionSheet(scope: ManagementQueueSheetScope, sheet: ManagementQueueSheet.Position) {
    val playing = sheet.index == null
    // The registrations the operator chose, pinned when the sheet opens: every step acts on
    // them only. A refresh that puts others at the position (a round ended, someone left or
    // was moved) shows that the queue changed, once and for good, instead of acting on whoever
    // is there now. The same registrations further up or down are followed.
    val pinned = remember(sheet) {
        scope.machine(sheet.machineId)?.let { machine ->
            if (playing) machine.playing else machine.waitingPositions.firstOrNull { it.index == sheet.index }?.registrations
        }?.map { it.registrationId }
    }
    var changed by remember(sheet) { mutableStateOf(false) }
    val machine = scope.machine(sheet.machineId)
    val found = if (machine != null && pinned != null) managementPinnedPosition(machine, playing, pinned) else null
    if (changed || machine == null || found == null) {
        if (!changed) LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    val index = found.index
    val registrations = found.registrations
    val rules = positionRules(scope, machine, index, registrations)
    // A step chosen earlier that no longer applies (a stopped machine, a position that is now
    // next) says that the queue changed, as above: going back to the menu silently would put
    // another operation, or the passing tick box, under the operator's next tap.
    var chosen by remember(sheet) { mutableStateOf<PositionStep>(PositionStep.Menu) }
    if (!rules.allows(chosen, scope)) {
        LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    val step = chosen
    val name = managementPositionName(scope.overview, machine, index)
    val subject = joinDetail(registrations.joinToString("、") { it.displayId }, name)
    val toMenu = { chosen = PositionStep.Menu }
    val single = registrations.singleOrNull()
    com.abcccc.maimaiqueue.phone.AppSheet(onDismiss = scope::close) {
        when (val current = step) {
            PositionStep.Menu -> PositionMenu(scope, machine, index, registrations, rules) { chosen = it }
            PositionStep.TransferChoose -> ManagementTransferChoices(
                scope,
                machine,
                registrations,
                onSelect = { chosen = PositionStep.TransferConfirm(it.id) },
                onBack = toMenu
            )
            is PositionStep.TransferConfirm -> {
                val target = scope.machine(current.machineId)
                if (target == null) {
                    LaunchedEffect(Unit) { changed = true }
                } else {
                    ManagementTransferConfirm(scope, machine, registrations, target, subject) {
                        chosen = if (scope.otherMachines(machine).size > 1) PositionStep.TransferChoose else PositionStep.Menu
                    }
                }
            }
            PositionStep.PairConfirm -> if (registrations.size == 2) {
                val (first, second) = registrations
                SheetTitle("组成固定组合？", OperationIcon.FORM_PAIR)
                SheetText("“${first.displayId}”和“${second.displayId}”的登记将组成固定组合。两份登记的游玩轮次不变，其他玩家的游玩轮次也不会推迟。")
                SheetPrimary("确认组成固定组合", icon = OperationIcon.FORM_PAIR, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.CREATE_FIXED_PAIR,
                            machine = machine,
                            registrationIds = registrations.map { it.registrationId },
                            reason = "管理端组成固定组合"
                        ),
                        "组成固定组合",
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            PositionStep.Release -> {
                SheetTitle("解除固定组合？", OperationIcon.DISSOLVE_PAIR)
                SheetText(
                    "确认后，" + registrations.joinToString("和") { "“${it.displayId}”" } +
                        "的固定组合将解除，两份登记的本次游玩偏好都将改为“允许他人加入”，" +
                        (if (index == null) "本轮游玩结束后生效。" else "等待位置将重新划分。")
                )
                SheetPrimary("确认解除固定组合", icon = OperationIcon.DISSOLVE_PAIR, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.RELEASE_FIXED_PAIR,
                            machine = machine,
                            registrationIds = registrations.map { it.registrationId },
                            reason = "管理端解除固定组合"
                        ),
                        "解除固定组合",
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            PositionStep.Remove -> {
                if (single != null) {
                    SheetTitle("移除这份登记？", OperationIcon.REMOVE_REGISTRATION)
                    SheetText("确认后将移除“${single.displayId}”的登记。玩家如需继续游玩，须重新加入排队。")
                } else {
                    SheetTitle("移除这组登记？", OperationIcon.REMOVE_REGISTRATION)
                    SheetText("确认后将同时移除这个位置中的 ${registrations.size} 份登记。玩家如需继续游玩，须重新加入排队。")
                }
                SheetNotice(removalReminder(group = registrations.size > 1))
                ManagementRemovalNoShowPanel(scope, machine, registrations) { chosen = PositionStep.NoShow }
                SheetPrimary("确认移除", danger = true, icon = OperationIcon.REMOVE_REGISTRATION, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.REMOVE_REGISTRATIONS,
                            machine = machine,
                            registrationIds = registrations.map { it.registrationId },
                            reason = if (single != null) "管理端移除登记" else "管理端移除队列位置"
                        ),
                        if (single != null) "移除登记" else "移除这组登记",
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            PositionStep.Advance -> {
                SheetTitle("推进至此位置？", OperationIcon.ADVANCE_TO_POSITION)
                SheetText(
                    managementAdvanceConfirmationText(
                        "$name ",
                        registrations.joinToString("和") { "“${it.displayId}”" },
                        managementPositionName(machine, null)
                    )
                )
                SheetPrimary("确认并补记轮次", icon = OperationIcon.ADVANCE_TO_POSITION, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.ADVANCE_TO_WAITING_POSITION,
                            machine = machine,
                            registrationIds = registrations.map { it.registrationId },
                            reason = "管理端推进至指定等待位置"
                        ),
                        "推进至指定等待位置",
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            PositionStep.Withdraw -> {
                SheetTitle("撤回至等待顺序？", OperationIcon.RETURN_TO_WAITING)
                SheetText(managementWithdrawConfirmText(machine, registrations, wholePosition = true))
                scope.pairedMachineName(machine)?.let { pairedName ->
                    pairedMachinePlaceGivenUpNotice(
                        registrations.filter { it.alsoQueuesAtPairedMachine && !it.skipsPairedMachineThisRound }.map { it.displayId },
                        "撤回",
                        pairedName
                    )
                }?.let { SheetNotice(it) }
                SheetPrimary("确认撤回", icon = OperationIcon.RETURN_TO_WAITING, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT,
                            machine = machine,
                            registrationIds = registrations.map { it.registrationId },
                            reason = "管理端将游玩登记退回队首"
                        ),
                        "撤回至等待顺序",
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            PositionStep.MoveIntoPlaying -> {
                SheetTitle("补入至游玩位置？", OperationIcon.MOVE_INTO_PLAYING)
                SheetText(
                    registrations.singleOrNull()?.let { managementMoveIntoPlayingText(machine, it, machine.playing + machine.waiting) }
                        ?: "确认后，所选登记将进入${managementPositionName(machine, null)}。"
                )
                SheetPrimary("确认补入", icon = OperationIcon.MOVE_INTO_PLAYING, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
                            machine = machine,
                            registrationIds = registrations.map { it.registrationId },
                            reason = "管理端补入至游玩位置"
                        ),
                        MOVE_INTO_PLAYING_ACTION,
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            PositionStep.NoShow -> ManagementNoShowChoices(
                scope,
                machine,
                registrations,
                playing,
                onSelect = { chosen = PositionStep.NoShowConfirm(it) },
                onCancel = toMenu
            )
            is PositionStep.NoShowConfirm -> ManagementNoShowConfirm(
                scope,
                machine,
                registrations,
                playing,
                current.resolution,
                subject,
                onBack = { chosen = PositionStep.NoShow }
            )
            // 组成固定组合 for a position of one registration: with a registration already waiting,
            // or with a new one made for the friend (the terminal's 与朋友共同游玩).
            PositionStep.FriendMethod -> if (single != null) FriendMethod(scope, machine, single, onStep = { chosen = it }, onBack = toMenu)
            PositionStep.FriendExisting -> if (single != null) {
                SheetTitle("选择现有登记")
                RowGroup(top = 14.dp) {
                    friendCandidates(machine, single).forEachIndexed { index, candidate ->
                        if (index > 0) RowDivider()
                        val candidateIndex = machine.waitingPositions.firstOrNull { p ->
                            p.registrations.any { it.registrationId == candidate.registrationId }
                        }?.index
                        ManagementQueueChoiceRow(candidate.displayId, managementPositionName(scope.overview, machine, candidateIndex)) {
                            chosen = PositionStep.FriendExistingConfirm(candidate.registrationId)
                        }
                    }
                }
                SheetTextButton("返回") { chosen = PositionStep.FriendMethod }
            }
            is PositionStep.FriendExistingConfirm -> {
                val friend = single?.let { friendCandidates(machine, it) }?.firstOrNull { it.registrationId == current.registrationId }
                if (single == null || friend == null) {
                    LaunchedEffect(Unit) { changed = true }
                } else {
                    SheetTitle("组成固定组合？", OperationIcon.FORM_PAIR)
                    SheetText("“${single.displayId}”和“${friend.displayId}”的登记将组成固定组合。")
                    SheetPrimary("确认组成固定组合", icon = OperationIcon.FORM_PAIR, onClick = {
                        scope.send(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.CREATE_FIXED_PAIR,
                                machine = machine,
                                registrationIds = listOf(single.registrationId, friend.registrationId),
                                reason = "管理端组成固定组合"
                            ),
                            "组成固定组合",
                            joinDetail("${single.displayId}、${friend.displayId}", machine.name)
                        )
                    })
                    SheetTextButton("返回") { chosen = PositionStep.FriendExisting }
                }
            }
            PositionStep.FriendCreate -> {
                SheetTitle("为朋友加入排队")
                SheetText("可以使用朋友的玩家资料创建登记，也可以创建一份临时登记。两份登记会在当前机台的队尾组成固定组合；其他玩家不会因此延后。")
                RowGroup(top = 14.dp) {
                    ManagementQueueChoiceRow("使用玩家资料库", "从本机玩家资料库选择朋友，登记会保留其昵称、性别和资料关联。") {
                        chosen = PositionStep.FriendProfile
                    }
                    RowDivider()
                    ManagementQueueChoiceRow("创建临时登记", "不保存玩家资料，只输入本次排队使用的昵称。") {
                        chosen = PositionStep.FriendTemporary
                    }
                }
                SheetTextButton("返回") { chosen = PositionStep.FriendMethod }
            }
            PositionStep.FriendProfile -> {
                SheetTitle("使用玩家资料库")
                ManagementQueueProfileChooser(scope) { chosen = PositionStep.FriendProfileConfirm(it.id) }
                SheetTextButton("返回") { chosen = PositionStep.FriendCreate }
            }
            is PositionStep.FriendProfileConfirm -> {
                val profile = scope.overview.profiles.firstOrNull { it.id == current.profileId }
                if (single == null) {
                    LaunchedEffect(Unit) { changed = true }
                } else if (profile == null) {
                    // A profile deleted meanwhile: back to the profiles, where a choice only opens
                    // another confirmation.
                    LaunchedEffect(Unit) { chosen = PositionStep.FriendProfile }
                } else {
                    SheetTitle("为“${profile.nickname}”创建登记并组成固定组合？", OperationIcon.FORM_PAIR)
                    SheetText("新登记将与“${single.displayId}”组成固定组合。")
                    SheetPrimary("确认创建并组成固定组合", icon = OperationIcon.FORM_PAIR, onClick = {
                        scope.send(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION,
                                machine = machine,
                                registrationIds = listOf(single.registrationId),
                                friendProfileId = profile.id,
                                preference = if (profile.defaultPreference == "ASK_EVERY_TIME") "OPEN_TO_JOIN" else null,
                                reason = "管理端为朋友加入排队"
                            ),
                            "组成固定组合",
                            joinDetail("${single.displayId}、${profile.nickname}", machine.name)
                        )
                    })
                    SheetTextButton("返回") { chosen = PositionStep.FriendProfile }
                }
            }
            PositionStep.FriendTemporary -> if (single != null) FriendTemporaryName(scope, onNext = { chosen = PositionStep.FriendTemporaryConfirm(it) }) {
                chosen = PositionStep.FriendCreate
            }
            is PositionStep.FriendTemporaryConfirm -> if (single != null) {
                SheetTitle("为朋友创建临时登记并组成固定组合？", OperationIcon.FORM_PAIR)
                SheetText("系统将以“${current.name}”为昵称创建临时登记，并与“${single.displayId}”的登记组成固定组合。")
                SheetPrimary("确认创建并组成固定组合", icon = OperationIcon.FORM_PAIR, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION,
                            machine = machine,
                            registrationIds = listOf(single.registrationId),
                            displayId = current.name,
                            preference = "OPEN_TO_JOIN",
                            reason = "管理端创建临时登记并组成固定组合"
                        ),
                        "组成固定组合",
                        joinDetail("${single.displayId}、${current.name}", machine.name)
                    )
                })
                SheetTextButton("返回") { chosen = PositionStep.FriendTemporary }
            }
        }
    }
}

/** Waiting registrations of the machine that can pair with [registration]. */
private fun friendCandidates(machine: ManagementMachine, registration: ManagementRegistration): List<ManagementRegistration> =
    machine.waiting.filter {
        it.registrationId != registration.registrationId && !it.fixedPair && !it.pendingCheckIn && !managementPostponed(it)
    }

/**
 * What the position menu offers now, as the terminal's position menu decides it, and why a grey
 * operation is grey (an empty reason: available; null: not offered).
 */
private class PositionRules(
    val playReason: String,
    /** The position enters the playing position next (the terminal's nextGroupKeys). */
    val isNext: Boolean,
    /** 进入游玩位置 of an empty playing position: why it is grey, if it is. */
    val enterReason: String,
    val transferReason: String?,
    val pairReason: String?,
    val releaseReason: String?,
    val canAdvance: Boolean,
    val canMoveIn: Boolean,
    val canWithdraw: Boolean,
    val noShowReason: String?
) {
    /** Whether [step], chosen earlier, still applies; otherwise the sheet goes back to the menu. */
    fun allows(step: PositionStep, scope: ManagementQueueSheetScope): Boolean = when (step) {
        PositionStep.Menu -> true
        PositionStep.Remove -> scope.canEdit
        PositionStep.TransferChoose, is PositionStep.TransferConfirm -> transferReason == ""
        PositionStep.Release -> releaseReason == ""
        PositionStep.PairConfirm, PositionStep.FriendMethod, PositionStep.FriendExisting, is PositionStep.FriendExistingConfirm,
        PositionStep.FriendCreate, PositionStep.FriendProfile, is PositionStep.FriendProfileConfirm,
        PositionStep.FriendTemporary, is PositionStep.FriendTemporaryConfirm -> pairReason == ""
        PositionStep.Advance -> canAdvance && playReason.isEmpty()
        PositionStep.MoveIntoPlaying -> canMoveIn && playReason.isEmpty()
        PositionStep.Withdraw -> canWithdraw && playReason.isEmpty()
        PositionStep.NoShow, is PositionStep.NoShowConfirm -> noShowReason == ""
    }
}

private fun positionRules(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    index: Int?,
    registrations: List<ManagementRegistration>
): PositionRules {
    val playing = index == null
    val stopped = MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON
    val pending = registrations.any { it.pendingCheckIn }
    val postponed = registrations.any { managementPostponed(it) }
    val group = registrations.size > 1
    val playReason = when {
        !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
        !machine.operational -> stopped
        else -> ""
    }
    val next = managementNextWaitingGroup(machine).map { it.registrationId }.toSet()
    val isNext = !playing && registrations.isNotEmpty() && registrations.map { it.registrationId }.toSet() == next
    val others = scope.otherMachines(machine)
    val transferReason = if (!playing && others.isNotEmpty() && registrations.isNotEmpty()) {
        when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            pending -> "这个位置中有待签到的线上登记，签到后才能转至其他机台。"
            others.size == 1 -> managementTransferTargetReason(others[0], registrations)
            others.none { managementTransferTargetReason(it, registrations).isEmpty() } ->
                if (group) "其他机台当前都不能接收这些登记。" else "其他机台当前都不能接收这份登记。"
            else -> ""
        }
    } else {
        null
    }
    val isPair = registrations.size == 2 && registrations.all { it.fixedPair }
    val releaseReason = if (!playing && machine.capacity > 1 && isPair) {
        when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            !machine.operational -> stopped
            pending -> "这个位置中有待签到的线上登记，签到后才能解除固定组合。"
            else -> ""
        }
    } else {
        null
    }
    val pairReason = if (!playing && machine.capacity > 1 && !isPair && registrations.size in 1..2) {
        val pendingOne = registrations.firstOrNull { it.pendingCheckIn }
        when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            !machine.operational -> "当前机台已停止使用，恢复正常使用后才能组成固定组合。"
            pendingOne != null -> "“${pendingOne.displayId}”尚未完成现场签到，签到后才能组成固定组合。"
            postponed -> FIXED_PAIR_WHILE_POSTPONED_REASON
            else -> ""
        }
    } else {
        null
    }
    // 未到场 while the position plays or enters next; the terminal's order of reasons.
    val noShowReason = if (registrations.isNotEmpty() && !pending) {
        when {
            playReason.isNotEmpty() -> playReason
            else -> managementNoShowUnavailableReason(registrations).ifEmpty {
                when {
                    registrations.all { managementCanMarkNoShow(machine, it) } -> ""
                    group -> "现在还未轮到这个位置中的玩家游玩，不能记录为未到场。"
                    else -> "现在还未轮到这名玩家游玩，不能记录为未到场。"
                }
            }
        }
    } else {
        null
    }
    return PositionRules(
        playReason = playReason,
        isNext = isNext,
        enterReason = playReason.ifEmpty { if (next.isEmpty()) "当前没有可以进入游玩位置的登记。" else "" },
        transferReason = transferReason,
        pairReason = pairReason,
        releaseReason = releaseReason,
        canAdvance = managementCanAdvanceTo(machine, index, registrations, scope.nowMillis),
        canMoveIn = !playing && index == scope.firstWaitingIndex(machine) && machine.capacity > 1 && machine.playing.size == 1 &&
            registrations.size == 1 && registrations.all(::managementCanEnterPlaying),
        canWithdraw = playing && registrations.isNotEmpty(),
        noShowReason = noShowReason
    )
}

@Composable
private fun PositionMenu(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    index: Int?,
    registrations: List<ManagementRegistration>,
    rules: PositionRules,
    onStep: (PositionStep) -> Unit
) {
    val playing = index == null
    val name = managementPositionName(scope.overview, machine, index)
    val stopped = MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON
    val pending = registrations.any { it.pendingCheckIn }
    val group = registrations.size > 1
    val playReason = rules.playReason
    Text(name, color = PrimaryText, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
    val sub = if (playing) {
        managementPlayingTime(machine, scope.nowMillis)
    } else {
        // As the row of the tab shows it: counted and timed with the previews of a pair.
        val shown = managementShownPositions(scope.overview, machine).firstOrNull { it.ownIndex == index }
        val order = shown?.number ?: (machine.waitingPositions.indexOfFirst { it.index == index } + 1)
        joinDetail(
            "第 $order 个等待位置",
            if (machine.operational && registrations.none { it.temporarilyAway }) {
                formatPositionWaitEstimate(shown?.estimatedWaitMinutes?.toLong(), shown?.estimatedWaitUncertain == true)
            } else {
                ""
            }
        )
    }
    if (!sub.isNullOrEmpty()) Text(sub, color = SecondaryText, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
    // The round buttons.
    val others = scope.otherMachines(machine)
    val actions = buildList {
        // 结束本轮 on the playing position and on the group that enters next (the terminal's
        // showsRoundEndShortcut); 进入游玩位置 while nobody plays, grey without a group that can.
        if ((playing || rules.isNext) && machine.playing.isNotEmpty()) {
            add(MenuAction(title = "结束本轮", description = playReason, onClick = { scope.go(ManagementQueueSheet.EndRound(machine.id)) }, enabled = playReason.isEmpty(), icon = OperationIcon.END_ROUND))
        } else if ((playing && machine.waiting.isNotEmpty()) || rules.isNext) {
            add(MenuAction(title = "进入游玩位置", description = rules.enterReason, onClick = { scope.go(ManagementQueueSheet.EnterPlaying(machine.id)) }, enabled = rules.enterReason.isEmpty(), icon = OperationIcon.ENTER_PLAYING))
        }
        rules.transferReason?.let { reason ->
            add(
                MenuAction(
                    title = managementTransferLabel(others),
                    description = reason,
                    onClick = { onStep(if (others.size == 1) PositionStep.TransferConfirm(others[0].id) else PositionStep.TransferChoose) },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.TRANSFER
                )
            )
        }
        rules.releaseReason?.let { reason ->
            add(MenuAction(title = "解除固定组合", description = reason, onClick = { onStep(PositionStep.Release) }, enabled = reason.isEmpty(), icon = OperationIcon.DISSOLVE_PAIR))
        }
        rules.pairReason?.let { reason ->
            add(
                MenuAction(
                    title = "组成固定组合",
                    description = reason,
                    onClick = { onStep(if (registrations.size == 2) PositionStep.PairConfirm else PositionStep.FriendMethod) },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.FORM_PAIR
                )
            )
        }
    }
    // 允许后方的登记越过 under the round buttons, as the terminal's position menu: a fixed pair's
    // box, or that of a 单人游玩 registration alone in its position, at a waiting position of a
    // machine for two without a pending online registration, where the terminal carries it out.
    val capabilities = scope.overview.capabilities
    val isPair = registrations.size == 2 && registrations.all { it.fixedPair }
    val soloAlone = registrations.singleOrNull()?.takeIf { !it.fixedPair && it.preference == "SOLO" }
    val passingOffered = !playing && !pending && machine.capacity == 2 && when {
        isPair -> capabilities.fixedPairPassingEdit
        soloAlone != null -> capabilities.allowsPassingEdit
        else -> false
    }
    if (actions.isNotEmpty()) {
        // The mockup's 18 above the circles: their row keeps 4 of its own.
        Spacer(Modifier.padding(top = 14.dp))
        MenuCircleRow(actions) { action -> scope.explain(action.title, action.description, action.icon) }
    }
    if (passingOffered) {
        val ids = registrations.map { it.registrationId }.toSet()
        val actual = if (isPair) registrations.all { it.allowsPassing } else soloAlone!!.allowsPassing
        val waiting = scope.state.pending.any { operation -> operation.keys.any { it in ids } }
        // The value tapped stays shown until the overview shows it or the operation failed;
        // no other tap is taken while it is with the terminal.
        val requested = scope.state.requestedTicks
        val first = ids.first()
        val checked = managementShownTick(actual, requested[first], requested.pending(first, scope.state.pending), scope.nowMillis)
        val reason = when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            !machine.operational -> stopped
            waiting -> MANAGEMENT_QUEUE_WAITING_REASON
            else -> ""
        }
        RowGroup(top = 12.dp) {
            // A tick box: the menu stays open and shows the new state once the terminal has it.
            ManagementPassingTick(scope, checked, fixedPair = isPair, reason = reason) {
                scope.state.sendAllowsPassing(
                    machine.id,
                    registrations,
                    !checked,
                    joinDetail(registrations.joinToString("、") { it.displayId }, name)
                )
            }
        }
    }
    // 此位置中的登记, its line, then 移除这组登记 (the mockup's .slabel with .sa, as 机台操作).
    if (registrations.isNotEmpty()) {
        // Right after the circles 12 (their row has 4 of its own), after the tick box 18.
        val removeTitle = if (group) "移除这组登记" else "移除登记"
        com.abcccc.maimaiqueue.phone.PositionRegistrationsHeading(
            top = if (passingOffered) 18.dp else 12.dp,
            action = removeTitle,
            icon = OperationIcon.REMOVE_REGISTRATION,
            enabled = scope.canEdit
        ) {
            if (scope.canEdit) onStep(PositionStep.Remove)
            else scope.explain(removeTitle, MANAGEMENT_QUEUE_NO_EDIT_REASON, OperationIcon.REMOVE_REGISTRATION)
        }
        RowGroup(top = 8.dp) {
            registrations.forEachIndexed { i, registration ->
                if (i > 0) RowDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .clickable { scope.go(ManagementQueueSheet.Registration(machine.id, registration.registrationId)) }
                        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(registration.displayId, color = PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
                        val line = managementTileLine(registration, managementRegistrationNames(scope.overview))
                        val preference = managementPreferenceLabel(registration.preference)
                        val (_, color) = managementTileColors(registration)
                        Text(
                            if (line == preference) line else joinDetail(line, preference),
                            color = color,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    RowChevron(18.dp)
                }
            }
        }
    }
    // 屏幕记录与现场不一致时: 推进至此位置 only where the terminal offers it (canAdvanceToPlaying).
    val canAdvance = rules.canAdvance
    val canMoveIn = rules.canMoveIn
    val canWithdraw = rules.canWithdraw
    if (canAdvance || canMoveIn || canWithdraw) {
        ManagementQueuePanel(
            CORRECTION_SECTION_TITLE,
            when {
                canWithdraw && group -> "将整组按原顺序撤回等待顺序，${managementPositionName(machine, null)} 会保持空缺。"
                canWithdraw -> "将这份登记撤回等待顺序，${managementPositionName(machine, null)} 会保持空缺。"
                canAdvance -> "如果现场已轮到这个位置的玩家游玩，但屏幕上仍显示之前的轮次，可补记已完成的游玩轮次，将这个位置中的登记移入游玩位置。"
                else -> "如果现场已有两名玩家共同游玩，但屏幕上的${managementPositionName(machine, null)} 中只有一份登记，可将这份登记补入其中。"
            }
        ) {
            val (title, icon, next) = when {
                canWithdraw -> Triple("撤回至等待顺序", OperationIcon.RETURN_TO_WAITING, PositionStep.Withdraw)
                canAdvance -> Triple("推进至此位置", OperationIcon.ADVANCE_TO_POSITION, PositionStep.Advance)
                else -> Triple(MOVE_INTO_PLAYING_ACTION, OperationIcon.MOVE_INTO_PLAYING, PositionStep.MoveIntoPlaying)
            }
            ManagementQueuePanelButton(title, icon, danger = true, enabled = playReason.isEmpty()) {
                if (playReason.isNotEmpty()) scope.explain(title, playReason, icon) else onStep(next)
            }
        }
    }
    // 玩家不在现场时: while the position plays or enters next (the terminal's canMarkNoShow).
    rules.noShowReason?.let { reason ->
        val title = if (group) "这组玩家未到场" else "这名玩家未到场"
        ManagementQueuePanel(
            NO_SHOW_SECTION_TITLE,
            if (group) "这组玩家轮到时不在现场，可在此记录未到场。" else "这名玩家轮到时不在现场，可在此记录未到场。"
        ) {
            ManagementQueuePanelButton(title, OperationIcon.NO_SHOW, danger = true, enabled = reason.isEmpty()) {
                if (reason.isNotEmpty()) scope.explain(title, reason, OperationIcon.NO_SHOW) else onStep(PositionStep.NoShow)
            }
        }
    }
    Spacer(Modifier.padding(top = 4.dp))
    SheetTextButton("关闭", scope::close)
}

/** 与朋友共同游玩: with a registration already waiting, or a new one for the friend. */
@Composable
private fun FriendMethod(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    onStep: (PositionStep) -> Unit,
    onBack: () -> Unit
) {
    val candidates = friendCandidates(machine, registration)
    SheetTitle("与朋友共同游玩", OperationIcon.FORM_PAIR)
    SheetText("请选择朋友已有的登记，或为朋友加入排队。组成固定组合时，两份登记中较靠前的一份会后移，其他玩家不会因此延后。")
    val createReason = when {
        !scope.overview.registrationOpen -> "未使用登记排队，请按照现场顺序排队。"
        machine.registrationCount >= 20 -> "当前机台已有 20 份登记，不能继续创建登记。"
        else -> ""
    }
    RowGroup(top = 14.dp) {
        ManagementQueueChoiceRow(
            "选择现有登记",
            if (candidates.isEmpty()) "当前没有可用于组成固定组合的其他等待登记。" else "从当前机台的等待登记中选择朋友。",
            enabled = candidates.isNotEmpty()
        ) { onStep(PositionStep.FriendExisting) }
        RowDivider()
        ManagementQueueChoiceRow(
            "为朋友加入排队",
            createReason.ifEmpty { "使用玩家资料或创建临时登记，并在队尾组成固定组合。" },
            enabled = createReason.isEmpty()
        ) { onStep(PositionStep.FriendCreate) }
    }
    SheetTextButton("返回", onBack)
}

/** The name of the friend's temporary registration. */
@Composable
private fun FriendTemporaryName(scope: ManagementQueueSheetScope, onNext: (String) -> Unit, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val taken = scope.nameTaken(text)
    SheetTitle("创建临时登记")
    SectionLabel("朋友本次排队使用的昵称")
    InputField(
        value = text,
        onValueChange = {
            text = managementLimitCodePoints(it.filterNot(Char::isISOControl), MANAGEMENT_REGISTRATION_NAME_LIMIT)
            error = ""
        },
        placeholder = "例如：Rin",
        error = error.isNotEmpty() || taken,
        autoFocus = true
    )
    FieldHelp(
        error.ifEmpty { if (taken) "这个昵称已有一份有效登记。" else "最多 18 个字符，不能与其他登记的昵称重复。" },
        error = error.isNotEmpty() || taken
    )
    SheetPrimary("下一步", onClick = {
        val name = text.trim()
        when {
            name.isEmpty() -> error = "请先填写朋友本次排队使用的昵称。"
            taken -> error = "这个昵称已有一份有效登记。"
            else -> onNext(name)
        }
    })
    SheetTextButton("返回", onBack)
}

/**
 * The confirmation of 推进至此位置, in the terminal's words without its count of positions; the
 * mobile clients say the same (PlayerQueueCopy.advanceConfirmationText, copy consistency 2026-12-21).
 */
internal fun managementAdvanceConfirmationText(position: String, names: String, playingPosition: String) =
    "请确认现场已轮到${position}中的${names}游玩。确认后，系统将从本轮开始，按轮换规则补记游玩轮次；" +
        "每补记一轮，该轮玩家的登记会回到队尾。暂缓一次、轮空一次、暂时离开和尚未签到的登记按各自规则处理，" +
        "不记为已经游玩。补记完成后，${names}的登记将进入${playingPosition}。"
