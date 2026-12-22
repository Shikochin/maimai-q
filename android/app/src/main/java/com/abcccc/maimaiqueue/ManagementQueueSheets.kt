package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset

// The sheets of 排队登记 (docs/plans/management-redesign-2026-12.md, 二; mockups m_reg_sheet,
// m_reg_sheet_checkin, m_pos_sheet, m_machine_sheet): one sheet a registration, a position or a
// machine, each with its steps (延后游玩, 更改游玩偏好, 转至, 移除, 未到场 and their confirmations)
// inside the same sheet. Every operation closes the sheet once sent; the result banner of
// ManagementState follows it. A grey operation says why in a sheet of its own (我知道了).

/** Which sheet is open over 排队登记. */
internal sealed interface ManagementQueueSheet {
    data class Registration(val machineId: String, val registrationId: String) : ManagementQueueSheet

    /** [index] the waiting position (from 1), null the playing position. */
    data class Position(val machineId: String, val index: Int?) : ManagementQueueSheet
    data class Machine(val machineId: String) : ManagementQueueSheet
    data class EndRound(val machineId: String) : ManagementQueueSheet
    data class EnterPlaying(val machineId: String) : ManagementQueueSheet
}

/** What every sheet of 排队登记 needs: the data, sending, moving to another sheet, explaining. */
internal class ManagementQueueSheetScope(
    val state: ManagementState,
    val overview: ManagementOverview,
    val nowMillis: Long,
    val go: (ManagementQueueSheet?) -> Unit,
    val explain: (title: String, reason: String, icon: OperationIcon?) -> Unit
) {
    val canEdit: Boolean get() = overview.capabilities.queueEditAll

    fun machine(id: String): ManagementMachine? = overview.machines.firstOrNull { it.id == id }

    fun close() = go(null)

    /** Set by the first send: a second tap before the sheet has closed sends nothing. */
    private var sent = false

    /** Closes the sheet and sends [request]; the banner says the rest. */
    fun send(request: ManagementTerminalActionRequest, operation: String, subject: String, onDone: (() -> Unit)? = null) {
        if (sent) return
        sent = true
        close()
        state.queueAction(request, operation, subject, onDone)
    }

    fun otherMachines(machine: ManagementMachine): List<ManagementMachine> = overview.machines.filter { it.id != machine.id }

    fun pairedMachineName(machine: ManagementMachine): String? =
        machine.pairedMachineId?.let { id -> machine(id)?.name ?: "机台 $id" }

    val allRegistrations: List<ManagementRegistration>
        get() = overview.machines.flatMap { it.playing + it.waiting }

    /** Whether [name] is used by another registration of the venue (as the terminal compares). */
    fun nameTaken(name: String, exceptRegistrationId: String? = null): Boolean {
        val normalized = name.trim()
        if (normalized.isEmpty()) return false
        return allRegistrations.any {
            it.registrationId != exceptRegistrationId && it.displayId.trim().equals(normalized, ignoreCase = true)
        }
    }

    /** The first waiting position of [machine] (its index from 1), or null. */
    fun firstWaitingIndex(machine: ManagementMachine): Int? = machine.waitingPositions.firstOrNull()?.index
}

/** The current sheet, and the explanation of a grey operation over it. */
@Composable
internal fun ManagementQueueSheetHost(
    state: ManagementState,
    overview: ManagementOverview,
    sheet: ManagementQueueSheet,
    nowMillis: Long,
    onChange: (ManagementQueueSheet?) -> Unit
) {
    var explanation by remember(sheet) { mutableStateOf<Triple<String, String, OperationIcon?>?>(null) }
    val scope = ManagementQueueSheetScope(state, overview, nowMillis, onChange) { title, reason, icon ->
        explanation = Triple(title, reason, icon)
    }
    when (sheet) {
        is ManagementQueueSheet.Registration -> ManagementRegistrationSheet(scope, sheet)
        is ManagementQueueSheet.Position -> ManagementPositionSheet(scope, sheet)
        is ManagementQueueSheet.Machine -> ManagementMachineSheet(scope, sheet.machineId)
        is ManagementQueueSheet.EndRound -> ManagementEndRoundSheet(scope, sheet.machineId)
        is ManagementQueueSheet.EnterPlaying -> ManagementEnterPlayingSheet(scope, sheet.machineId)
    }
    explanation?.let { (title, reason, icon) ->
        AppSheet(onDismiss = { explanation = null }) {
            SheetTitle(title, icon)
            SheetText(reason)
            SheetPrimary("我知道了", onClick = { explanation = null })
        }
    }
}

/**
 * What a sheet was opened on is gone or no longer where it was, or the step the operator was
 * looking at no longer applies: it acts on nobody and says so in the terminal's words
 * (showStalePositionActionNotApplied). Never closed silently: the operator's next tap would
 * land on the list under it.
 */
@Composable
internal fun ManagementQueueSheetChanged(scope: ManagementQueueSheetScope) {
    AppSheet(onDismiss = scope::close) {
        SheetTitle("队列已更新")
        SheetText(MANAGEMENT_QUEUE_SHEET_CHANGED)
        SheetPrimary("我知道了", onClick = scope::close)
    }
}

internal const val MANAGEMENT_QUEUE_SHEET_CHANGED = "队列位置、组内登记或登记状态已发生变化，请重新选择后再操作。"

/** The terminal's stopped-machine sentence of the position menu and the machine's operations. */
internal const val MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON = "当前机台已停止使用，恢复正常使用前只能移除登记或转至其他机台。"

/**
 * The same in the registration menu: an online registration that has not checked in cannot
 * move to another machine either (the terminal's registration menu, handoff 8.70).
 */
internal fun managementRegistrationStoppedReason(registration: ManagementRegistration): String =
    if (registration.pendingCheckIn) "当前机台已停止使用，恢复正常使用前只能移除登记。" else MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON

/** What 认领 does with the play preference, decided as the terminal decides it. */
internal sealed interface ManagementClaimPreference {
    /** No preference is sent: the registration keeps its own, and a fixed pair stays. */
    data object Keep : ManagementClaimPreference

    /** A machine for one: 单人游玩, as the terminal sends it there. */
    data object Solo : ManagementClaimPreference

    /** The profile's default differs from the registration's: asked first (ClaimPreferenceMismatchDialog). */
    data class Ask(val profilePreference: String) : ManagementClaimPreference
}

internal fun managementClaimPreference(
    capacity: Int,
    registration: ManagementRegistration,
    profileDefaultPreference: String
): ManagementClaimPreference = when {
    capacity == 1 -> ManagementClaimPreference.Solo
    profileDefaultPreference != "SOLO" && profileDefaultPreference != "OPEN_TO_JOIN" -> ManagementClaimPreference.Keep
    profileDefaultPreference != registration.preference -> ManagementClaimPreference.Ask(profileDefaultPreference)
    else -> ManagementClaimPreference.Keep
}

/** The other registration of [registration]'s fixed pair among [registrations], or null. */
internal fun managementFixedPartner(registration: ManagementRegistration, registrations: List<ManagementRegistration>): ManagementRegistration? {
    val pairId = registration.fixedPairId?.takeIf { registration.fixedPair } ?: return null
    return registrations.firstOrNull { it.registrationId != registration.registrationId && it.fixedPair && it.fixedPairId == pairId }
}

/** What stays with the other registration once a fixed pair is dissolved (remainingPartnerAbsenceNotice). */
private fun managementRemainingPartnerNotice(partner: ManagementRegistration): String = when {
    partner.deferredOnce -> "另一份登记仍将暂缓一次，并会在下一次轮到后自动解除。"
    partner.skipsOneTurn -> "另一份登记仍将轮空一次，并会在下一次轮到时移至队尾。"
    partner.temporarilyAway -> "另一份登记仍为暂时离开，并保留此前的轮空次数和共同轮空的次数，返回后需要手动取消。"
    else -> ""
}

// The registration sheet ---------------------------------------------------------------------------

private sealed interface RegistrationStep {
    data object Menu : RegistrationStep
    data object PencilChoice : RegistrationStep
    data object Rename : RegistrationStep
    data object Claim : RegistrationStep
    data class ClaimConfirm(val profileId: String) : RegistrationStep
    data object Log : RegistrationStep
    data object Postpone : RegistrationStep
    data class PostponeConfirm(val action: ManagementQueueAction) : RegistrationStep
    data object Preference : RegistrationStep
    data object TransferChoose : RegistrationStep
    data class TransferConfirm(val machineId: String) : RegistrationStep
    data object Remove : RegistrationStep
    data object NoShow : RegistrationStep
    data class NoShowConfirm(val resolution: String) : RegistrationStep
    data object Withdraw : RegistrationStep
    data object MoveIntoPlaying : RegistrationStep
}

@Composable
private fun ManagementRegistrationSheet(scope: ManagementQueueSheetScope, sheet: ManagementQueueSheet.Registration) {
    // Looked up anew on every refresh; a registration moved to another machine is followed there.
    val machine = scope.overview.machines.firstOrNull { machine ->
        (machine.playing + machine.waiting).any { it.registrationId == sheet.registrationId }
    }
    val registration = machine?.let { (it.playing + it.waiting).firstOrNull { r -> r.registrationId == sheet.registrationId } }
    // A registration that is gone (退出排队 or removed at the terminal meanwhile) says so, once and
    // for good, instead of closing under the operator's finger: the next tap would land on the
    // list and open another registration. So does a step that no longer applies.
    var changed by remember(sheet) { mutableStateOf(false) }
    if (changed || machine == null || registration == null) {
        if (!changed) LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    var chosen by remember(sheet) { mutableStateOf<RegistrationStep>(RegistrationStep.Menu) }
    val playing = registration.position == "PLAYING"
    val index = if (playing) null else machine.waitingPositions.firstOrNull { position ->
        position.registrations.any { it.registrationId == registration.registrationId }
    }?.index
    // Where the registration stood when a step was chosen: a step chosen for the playing position
    // or for one machine is not carried out once the registration is elsewhere; nor one that no
    // longer applies (a stopped machine, a registration that is no longer next). The sheet then
    // says that the queue changed (the terminal's showStalePositionActionNotApplied).
    val place = machine.id to playing
    var chosenAt by remember(sheet) { mutableStateOf(place) }
    val rules = registrationRules(scope, machine, registration, index)
    if (chosen != RegistrationStep.Menu && (chosenAt != place || !rules.allows(chosen, scope, registration))) {
        LaunchedEffect(Unit) { changed = true }
        ManagementQueueSheetChanged(scope)
        return
    }
    val step = chosen
    // Named as the terminal's home screen names it (with the previews of a pair counted).
    val positionName = managementRegistrationPositionName(scope.overview, machine, registration)
    val subject = joinDetail(registration.displayId, positionName)
    // A fixed pair is reported together, as at the terminal (openRegistrationNoShow): settling a
    // no-show acts on both registrations, so both are listed and both are sent.
    val noShowRegistrations = managementFixedPartner(registration, machine.playing + machine.waiting)
        ?.let { partner -> (machine.playing + machine.waiting).filter { it.registrationId == registration.registrationId || it.registrationId == partner.registrationId } }
        ?: listOf(registration)
    val noShowSubject = if (noShowRegistrations.size > 1) {
        joinDetail(noShowRegistrations.joinToString("、") { it.displayId }, positionName)
    } else {
        subject
    }
    val toMenu = { chosen = RegistrationStep.Menu }
    AppSheet(onDismiss = scope::close) {
        when (val current = step) {
            RegistrationStep.Menu -> RegistrationMenu(scope, machine, registration, index, rules) {
                chosenAt = place
                chosen = it
            }
            RegistrationStep.PencilChoice -> {
                SheetTitle(registration.displayId)
                RowGroup(top = 14.dp) {
                    ManagementQueueChoiceRow(
                        "修改这份登记的昵称",
                        "只修改这份登记显示的昵称，不会修改玩家资料。"
                    ) { chosen = RegistrationStep.Rename }
                    RowDivider()
                    ManagementQueueChoiceRow("编辑玩家资料", null) {
                        scope.close()
                        registration.profileId?.let { scope.state.open(ManagementPage.Profile(it)) }
                    }
                }
                SheetTextButton("返回", toMenu)
            }
            RegistrationStep.Rename -> RenameContent(scope, machine, registration, positionName, onBack = toMenu)
            RegistrationStep.Claim -> {
                SheetTitle("认领临时登记")
                SheetText("选择用于认领这份临时登记的玩家资料。")
                ManagementQueueProfileChooser(scope) { chosen = RegistrationStep.ClaimConfirm(it.id) }
                SheetTextButton("返回", toMenu)
            }
            is RegistrationStep.ClaimConfirm -> {
                val profile = scope.overview.profiles.firstOrNull { it.id == current.profileId }
                if (profile == null) {
                    LaunchedEffect(Unit) { chosen = RegistrationStep.Claim }
                } else {
                    // As the terminal: no preference is sent unless the profile's default differs,
                    // and then it asks first; a machine for one sends 单人游玩. A preference sent
                    // dissolves a fixed pair even when it is the same, so it is never sent idly.
                    val claim = { preference: String? ->
                        scope.send(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.CLAIM_WITH_PLAYER_PROFILE,
                                machine = machine,
                                registrationIds = listOf(registration.registrationId),
                                profileId = profile.id,
                                preference = preference,
                                reason = "管理端关联临时登记与玩家资料"
                            ),
                            "认领临时登记",
                            subject
                        )
                    }
                    when (val decision = managementClaimPreference(machine.capacity, registration, profile.defaultPreference)) {
                        is ManagementClaimPreference.Ask -> ClaimPreferenceChoice(
                            profile,
                            registration,
                            decision.profilePreference,
                            managementFixedPartner(registration, machine.playing + machine.waiting),
                            onKeep = { claim(null) },
                            onUseDefault = { claim(decision.profilePreference) }
                        )
                        else -> {
                            SheetTitle("关联“${profile.nickname}”的玩家资料？")
                            SheetText("临时登记“${registration.displayId}”将改用这份玩家资料中的昵称和其他信息。")
                            SheetPrimary("确认关联", onClick = {
                                claim(if (decision == ManagementClaimPreference.Solo) "SOLO" else null)
                            })
                        }
                    }
                    SheetTextButton("返回") { chosen = RegistrationStep.Claim }
                }
            }
            RegistrationStep.Log -> ManagementRegistrationLog(scope, registration, onBack = toMenu)
            RegistrationStep.Postpone -> ManagementPostponeChoices(scope, registration, onSelect = { chosen = RegistrationStep.PostponeConfirm(it) }, onBack = toMenu)
            is RegistrationStep.PostponeConfirm -> ManagementPostponeConfirm(scope, machine, registration, current.action, subject) {
                chosen = RegistrationStep.Postpone
            }
            RegistrationStep.Preference -> ManagementPreferenceContent(scope, machine, registration, subject, onBack = toMenu)
            RegistrationStep.TransferChoose -> ManagementTransferChoices(
                scope,
                machine,
                listOf(registration),
                onSelect = { chosen = RegistrationStep.TransferConfirm(it.id) },
                onBack = toMenu
            )
            is RegistrationStep.TransferConfirm -> {
                val target = scope.machine(current.machineId)
                if (target == null) {
                    LaunchedEffect(Unit) { changed = true }
                } else {
                    ManagementTransferConfirm(scope, machine, listOf(registration), target, subject) {
                        chosen = if (scope.otherMachines(machine).size > 1) RegistrationStep.TransferChoose else RegistrationStep.Menu
                    }
                }
            }
            RegistrationStep.Remove -> {
                SheetTitle("移除这份登记？", OperationIcon.REMOVE_REGISTRATION)
                SheetText("确认后将移除“${registration.displayId}”的登记。玩家如需继续游玩，须重新加入排队。")
                if (registration.fixedPair) SheetNotice("固定组合也将解除，另一份登记将保留在原位置，本次游玩偏好将改为“允许他人加入”。")
                SheetNotice(removalReminder(group = noShowRegistrations.size > 1))
                ManagementRemovalNoShowPanel(scope, machine, noShowRegistrations) { chosen = RegistrationStep.NoShow }
                SheetPrimary("确认移除", danger = true, icon = OperationIcon.REMOVE_REGISTRATION, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.REMOVE_REGISTRATIONS,
                            machine = machine,
                            registrationIds = listOf(registration.registrationId),
                            reason = "管理端移除登记"
                        ),
                        "移除登记",
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            RegistrationStep.NoShow -> ManagementNoShowChoices(
                scope,
                machine,
                noShowRegistrations,
                playing,
                onSelect = { chosen = RegistrationStep.NoShowConfirm(it) },
                onCancel = toMenu
            )
            is RegistrationStep.NoShowConfirm -> ManagementNoShowConfirm(
                scope,
                machine,
                noShowRegistrations,
                playing,
                current.resolution,
                noShowSubject,
                onBack = { chosen = RegistrationStep.NoShow }
            )
            RegistrationStep.Withdraw -> {
                SheetTitle("撤回至等待顺序？", OperationIcon.RETURN_TO_WAITING)
                SheetText(managementWithdrawConfirmText(machine, listOf(registration), wholePosition = false))
                scope.pairedMachineName(machine)?.let { pairedName ->
                    pairedMachinePlaceGivenUpNotice(
                        listOf(registration).filter { it.alsoQueuesAtPairedMachine && !it.skipsPairedMachineThisRound }.map { it.displayId },
                        "撤回",
                        pairedName
                    )
                }?.let { SheetNotice(it) }
                SheetPrimary("确认撤回", icon = OperationIcon.RETURN_TO_WAITING, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT,
                            machine = machine,
                            registrationIds = listOf(registration.registrationId),
                            reason = "管理端将游玩登记退回队首"
                        ),
                        "撤回至等待顺序",
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
            RegistrationStep.MoveIntoPlaying -> {
                SheetTitle("补入至游玩位置？", OperationIcon.MOVE_INTO_PLAYING)
                SheetText(managementMoveIntoPlayingText(machine, registration, machine.playing + machine.waiting))
                SheetPrimary("确认补入", icon = OperationIcon.MOVE_INTO_PLAYING, onClick = {
                    scope.send(
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
                            machine = machine,
                            registrationIds = listOf(registration.registrationId),
                            reason = "管理端补入至游玩位置"
                        ),
                        MOVE_INTO_PLAYING_ACTION,
                        subject
                    )
                })
                SheetTextButton("取消", toMenu)
            }
        }
    }
}

/** 选择本次游玩偏好 before 认领 (the terminal's ClaimPreferenceMismatchDialog and its sentences). */
@Composable
private fun ClaimPreferenceChoice(
    profile: ManagementProfile,
    registration: ManagementRegistration,
    profilePreference: String,
    partner: ManagementRegistration?,
    onKeep: () -> Unit,
    onUseDefault: () -> Unit
) {
    val current = if (registration.fixedPair) "与朋友共同游玩" else managementPreferenceLabel(registration.preference)
    val wanted = managementPreferenceLabel(profilePreference)
    SheetTitle("选择本次游玩偏好")
    SheetText(
        "“${profile.nickname}”的资料默认游玩偏好为“$wanted”，这份临时登记的本次游玩偏好为“$current”。请选择认领后使用的本次游玩偏好；这项选择不会修改玩家资料中的默认游玩偏好。"
    )
    if (partner != null) {
        SheetNotice(
            "使用资料默认游玩偏好会解除与“${partner.displayId}”的固定组合；另一份登记将保留在原位置，本次游玩偏好将改为“允许他人加入”。" +
                managementRemainingPartnerNotice(partner),
            danger = true
        )
    }
    RowGroup(top = 14.dp) {
        ManagementQueueChoiceRow("保留当前游玩偏好", "继续使用“$current”，队列组合保持不变。", onClick = onKeep)
        RowDivider()
        ManagementQueueChoiceRow(
            "使用资料默认游玩偏好",
            if (partner != null) "解除固定组合，本次将使用“$wanted”；等待位置会重新划分。" else "本次将使用“$wanted”；等待位置可能重新划分。",
            onClick = onUseDefault
        )
    }
}

/**
 * What the registration menu offers now, as the terminal's menu decides it: why its operations
 * are grey on a stopped machine, and the two panels.
 */
private class RegistrationRules(
    /** Empty while the machine is in use; otherwise the terminal's sentence. */
    val stoppedReason: String,
    val canMoveIn: Boolean,
    /** Null: 未到场 is not offered (a pending online registration); empty: it can be recorded. */
    val noShowReason: String?
) {
    /** Whether [step], chosen earlier, still applies; otherwise the sheet goes back to the menu. */
    fun allows(step: RegistrationStep, scope: ManagementQueueSheetScope, registration: ManagementRegistration): Boolean {
        val playing = registration.position == "PLAYING"
        val pending = registration.pendingCheckIn
        val running = scope.canEdit && stoppedReason.isEmpty()
        return when (step) {
            RegistrationStep.Menu, RegistrationStep.Log -> true
            RegistrationStep.Remove -> scope.canEdit
            RegistrationStep.TransferChoose, is RegistrationStep.TransferConfirm -> scope.canEdit && !playing && !pending
            RegistrationStep.PencilChoice, RegistrationStep.Rename, RegistrationStep.Preference -> running && !pending
            RegistrationStep.Claim, is RegistrationStep.ClaimConfirm -> running && !pending && registration.registrationType == "TEMPORARY"
            RegistrationStep.Postpone, is RegistrationStep.PostponeConfirm ->
                running && !playing && !pending && !managementPostponed(registration) && !registration.onlineRegistrationNotPlayed
            RegistrationStep.Withdraw -> running && playing
            RegistrationStep.MoveIntoPlaying -> running && canMoveIn
            RegistrationStep.NoShow, is RegistrationStep.NoShowConfirm -> noShowReason == ""
        }
    }
}

private fun registrationRules(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    index: Int?
): RegistrationRules {
    val playing = index == null
    val stopped = if (machine.operational) "" else managementRegistrationStoppedReason(registration)
    val firstIndex = scope.firstWaitingIndex(machine)
    // The terminal's condition: one registration of the first waiting position, also of a pair
    // (the confirmation then says the fixed pair is released; maintainer 2026-12-21: “都按建议处理”).
    val canMoveIn = !playing && index == firstIndex && machine.capacity > 1 && machine.playing.size == 1 &&
        managementCanEnterPlaying(registration)
    // The terminal's order: stopped, then the registration's own state, then whether it is its turn.
    val noShowReason = if (registration.pendingCheckIn) null else when {
        !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
        stopped.isNotEmpty() -> stopped
        else -> managementNoShowUnavailableReason(listOf(registration)).ifEmpty {
            if (managementCanMarkNoShow(machine, registration)) "" else "现在还未轮到这名玩家游玩，不能记录为未到场。"
        }
    }
    return RegistrationRules(stopped, canMoveIn, noShowReason)
}

/**
 * The sentences of 撤回至等待顺序？ for [registrations] of the playing position, the terminal's
 * (ReturnPlayingToWaitingConfirmation and ReturnPlayingRegistrationConfirmation): what happens to
 * the round, the fixed pair and the preferences (copy consistency 2026-12-21).
 */
internal fun managementWithdrawConfirmText(
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    wholePosition: Boolean
): String {
    val label = managementPositionName(machine, null)
    val registration = registrations.singleOrNull()
    val remaining = registration?.let { one -> machine.playing.firstOrNull { it.registrationId != one.registrationId } }
    return when {
        wholePosition || registration == null ->
            "如果这些登记对应的玩家均未参加本轮游玩，可撤回$label 中的全部登记。撤回后，这些登记将按原有顺序回到队首，系统不会记录本轮游玩。" +
                "$label 会保持空缺，系统不会自动开始下一轮。如需调整等待顺序或更改本次游玩偏好，请在撤回后操作。"
        remaining == null ->
            "确认后，“${registration.displayId}”的登记将回到队首，$label 会保持空缺，系统不会自动开始下一轮。这份登记的游玩偏好不会改变。"
        registration.fixedPair ->
            "“${registration.displayId}”和“${remaining.displayId}”当前为固定组合。确认后，固定组合将解除，两份登记的本次游玩偏好都将改为“允许他人加入”。" +
                "“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在$label。"
        else ->
            "确认后，“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在$label。两份登记的本次游玩偏好仍为“允许他人加入”。"
    }
}

/**
 * The sentences of 补入至游玩位置？ for [registration], the terminal's (MoveIntoPlayingConfirmation):
 * whose preference changes, and the fixed pair it leaves (copy consistency 2026-12-21).
 */
internal fun managementMoveIntoPlayingText(
    machine: ManagementMachine,
    registration: ManagementRegistration,
    registrations: List<ManagementRegistration>
): String = buildString {
    val label = managementPositionName(machine, null)
    val current = machine.playing.filter { it.registrationId != registration.registrationId }
    append("确认后，“${registration.displayId}”的登记将进入$label")
    append(if (current.isEmpty()) "。" else "，与${managementQuotedNames(current)}共同游玩。")
    val solo = (current + registration).filter { !it.fixedPair && it.preference == "SOLO" }
    if (solo.isNotEmpty()) append("${managementQuotedNames(solo)}的本次游玩偏好将改为“允许他人加入”。")
    managementFixedPartner(registration, registrations)?.let { partner ->
        append("“${registration.displayId}”当前与“${partner.displayId}”组成固定组合。补入后，这组固定组合将解除。")
        append("“${partner.displayId}”的登记仍在等待顺序中，本次游玩偏好将改为“允许他人加入”。")
    }
}

/** What 撤回至等待顺序 does to one registration of the playing position (the terminal's sentences). */
private fun withdrawDescription(machine: ManagementMachine, registration: ManagementRegistration): String {
    val label = managementPositionName(machine, null)
    return when {
        machine.playing.size < 2 -> "将这份登记撤回等待顺序，$label 会保持空缺。"
        registration.fixedPair -> "只撤回这份登记；确认后会解除固定组合，另一份登记继续留在$label。"
        else -> "只撤回这份登记；另一份登记会继续留在$label，双方游玩偏好保持不变。"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegistrationMenu(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    index: Int?,
    rules: RegistrationRules,
    onStep: (RegistrationStep) -> Unit
) {
    val playing = index == null
    val positionName = managementRegistrationPositionName(scope.overview, machine, registration)
    val subject = joinDetail(registration.displayId, positionName)
    // On a stopped machine only 移除登记 and 转至 stay (and 编辑 of the profile, the log), as in
    // the terminal's registration menu.
    val stopped = rules.stoppedReason
    // Name with the pencil at the top right.
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            registration.displayId,
            color = PrimaryText,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 28.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (scope.canEdit) {
            ManagementQueuePencil {
                when {
                    stopped.isNotEmpty() -> scope.explain("修改登记昵称", stopped, null)
                    registration.pendingCheckIn -> scope.explain(
                        "修改登记昵称",
                        "这份线上登记尚未完成现场签到，签到后才能修改昵称。",
                        null
                    )
                    registration.profileId != null -> onStep(RegistrationStep.PencilChoice)
                    else -> onStep(RegistrationStep.Rename)
                }
            }
        }
    }
    // 玩家资料 编辑 or 临时登记 认领, QQ, the state.
    FlowRow(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // As the terminal's: the kind from registration_type, 已认领登记 for one without a profile.
        when {
            registration.registrationType == "TEMPORARY" ->
                ManagementQueuePill(
                    "临时登记",
                    action = "认领".takeIf { scope.canEdit && !registration.pendingCheckIn },
                    actionEnabled = stopped.isEmpty()
                ) {
                    if (stopped.isNotEmpty()) scope.explain("认领临时登记", stopped, null) else onStep(RegistrationStep.Claim)
                }
            registration.profileId != null -> {
                val profileExists = scope.overview.profiles.any { it.id == registration.profileId }
                // 查看, as on the terminal (maintainer 2026-12-16): the profile's page, where 编辑 is.
                ManagementQueuePill("玩家资料", action = "查看".takeIf { profileExists }) {
                    scope.close()
                    scope.state.open(ManagementPage.Profile(registration.profileId))
                }
            }
            else -> ManagementQueuePill("已认领登记")
        }
        registration.qqNumber?.takeIf { it.isNotBlank() }?.let { ManagementQueuePill("QQ $it") }
        // 可能转至 B3 as on its tile, in blue.
        val arrangement = managementArrangementNotice(scope.overview, machine, registration)
        val (background, color) = when {
            registration.pendingCheckIn -> OnlineRegistrationStatusBackground to OnlineRegistrationStatusColor
            managementPostponed(registration) -> AbsenceStatusBackground to AbsenceStatusColor
            registration.noShowCount > 0 -> NeutralBadgeBackground to NoShowStatusColor
            arrangement != null -> NeutralBadgeBackground to SystemBlue
            else -> NeutralBadgeBackground to SecondaryText
        }
        // Its state as on its tile; who it plays with (预计与“Yuki”共同游玩) as the terminal's menu
        // says it, in place of the play preference.
        managementMenuTags(
            registration,
            managementRegistrationNames(scope.overview),
            arrangement,
            managementPartnerTag(scope.overview, machine, registration)
        ).forEachIndexed { tagIndex, tag ->
            if (tagIndex == 0) ManagementQueuePill(tag, background, color) else ManagementQueuePill(tag)
        }
    }
    // The terminal's line while the system may arrange the registration between the two machines:
    // what holds it back, or the move a preview announces (in blue), and where it is cancelled.
    managementPairedStatus(scope.overview, machine, registration, scope.nowMillis)?.let { status ->
        ManagementMenuStatusLine(status)
    }
    // The terminal's line while the registration lets others pass (soloPassingStatusText): who
    // passes it, now or next, with that part in blue, or only that it is turned on.
    if (registration.allowsPassing && machine.capacity > 1 && (registration.fixedPair || registration.preference == "SOLO")) {
        ManagementMenuStatusLine(
            soloPassingStatusText(
                managementPassingState(scope.overview, registration.registrationId),
                fixedPair = registration.fixedPair
            )
        )
    }
    // As the mockup: when it was created, where it stands, then its wait, or the check-in time
    // left of a pending online registration (the terminal's 45 minutes, which pause while the
    // machine is stopped, so then the time left is not shown).
    val facts = buildList {
        registration.createdAtMillis?.let { add("${managementRegistrationTime(it, scope.nowMillis)}创建") }
        managementLastPlayedFact(registration, playing, scope.nowMillis)?.let(::add)
        add(positionName)
        val checkInLeft = managementCheckInMinutesLeft(registration, scope.nowMillis)
            ?.takeIf { machine.operational }
        if (playing) {
            managementPlayingTime(machine, scope.nowMillis)?.let(::add)
        } else if (registration.pendingCheckIn) {
            checkInLeft?.let { add("签到剩余 $it 分钟") }
        } else if (machine.operational && !registration.temporarilyAway) {
            // The wait of its position as the tab shows it (with the previews of a pair).
            val position = managementShownPositions(scope.overview, machine).firstOrNull { shown ->
                shown.registrations.any { it.registrationId == registration.registrationId }
            }
            add(formatPositionWaitEstimate(position?.estimatedWaitMinutes?.toLong(), position?.estimatedWaitUncertain == true))
        }
        if (registration.temporaryAwaySkippedTurns > 0) add("已轮空 ${registration.temporaryAwaySkippedTurns} 次")
    }
    // 12 above and nothing around 查看日志, so the line sits where the mockup has it
    // (compared 2026-12-13).
    Row(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Piece by piece, so a line wraps only after a dot and never inside a fact; read as one.
        FlowRow(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            managementFactPieces(facts).forEach { piece ->
                Text(piece, color = SecondaryText, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 1, softWrap = false)
            }
        }
        Spacer(Modifier.width(10.dp))
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable { onStep(RegistrationStep.Log) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            OperationIconImage(OperationIcon.LOG, SystemBlue, 15.dp)
            Spacer(Modifier.width(4.dp))
            Text(REGISTRATION_LOG_ACTION, color = SystemBlue, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp)
        }
    }
    // 立即签到 first for a pending online registration.
    if (registration.pendingCheckIn) {
        val checkInReason = when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            else -> stopped
        }
        val enabled = checkInReason.isEmpty()
        Row(
            Modifier.padding(top = 16.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
                .background(if (enabled) OnlineRegistrationStatusColor else DisabledBackground)
                .clickable {
                    if (!enabled) {
                        scope.explain("立即签到", checkInReason, OperationIcon.CHECK_IN)
                    } else {
                        scope.send(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.CHECK_IN,
                                machine = machine,
                                registrationIds = listOf(registration.registrationId),
                                reason = "管理端立即签到"
                            ),
                            "立即签到",
                            subject
                        )
                    }
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val color = if (enabled) Color.White else TertiaryText
            OperationIconImage(OperationIcon.CHECK_IN, color, 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("立即签到", color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    // The round buttons: only what applies; grey ones say why.
    val others = scope.otherMachines(machine)
    val actions = buildList {
        if (machine.capacity > 1 || machine.pairedMachineId != null) {
            val reason = when {
                !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                stopped.isNotEmpty() -> stopped
                registration.pendingCheckIn -> "这份线上登记尚未完成现场签到，签到后才能更改游玩偏好。"
                // Its boxes start from the overview, which does not show a change still with
                // the terminal (such as 允许后方的登记越过 from the position menu).
                scope.state.isPending(registration.registrationId) -> MANAGEMENT_QUEUE_WAITING_REASON
                else -> ""
            }
            add(
                MenuAction(
                    title = "更改游玩偏好",
                    description = reason,
                    onClick = { onStep(RegistrationStep.Preference) },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.CHANGE_PREFERENCE
                )
            )
        }
        if (others.isNotEmpty()) {
            val reason = when {
                !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                playing -> "处于${positionName}的登记不能转至其他机台。"
                registration.pendingCheckIn -> "这份线上登记尚未完成现场签到，签到后才能转至其他机台。"
                others.size == 1 -> managementTransferTargetReason(others[0], listOf(registration))
                others.none { managementTransferTargetReason(it, listOf(registration)).isEmpty() } -> "其他机台当前都不能接收这份登记。"
                else -> ""
            }
            add(
                MenuAction(
                    title = managementTransferLabel(others),
                    description = reason,
                    onClick = {
                        onStep(if (others.size == 1) RegistrationStep.TransferConfirm(others[0].id) else RegistrationStep.TransferChoose)
                    },
                    enabled = reason.isEmpty(),
                    icon = OperationIcon.TRANSFER
                )
            )
        }
        if (!playing && !registration.pendingCheckIn) {
            val cancel = when {
                registration.deferredOnce -> Triple("取消暂缓一次", ManagementQueueAction.CANCEL_DEFER_ONE_ROUND, "管理端取消暂缓一次")
                registration.skipsOneTurn -> Triple("取消轮空一次", ManagementQueueAction.CANCEL_SKIP_ONE_TURN, "管理端取消轮空一次")
                registration.temporarilyAway -> Triple("取消暂时离开", ManagementQueueAction.CANCEL_TEMPORARY_LEAVE, "管理端取消暂时离开")
                else -> null
            }
            if (cancel != null) {
                val (title, action, reasonText) = cancel
                val reason = when {
                    !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                    else -> stopped
                }
                add(
                    MenuAction(
                        title = title,
                        description = reason,
                        onClick = {
                            scope.send(
                                ManagementTerminalActionRequest(
                                    action = action,
                                    machine = machine,
                                    registrationIds = listOf(registration.registrationId),
                                    reason = reasonText
                                ),
                                title,
                                subject
                            )
                        },
                        enabled = reason.isEmpty(),
                        icon = OperationIcon.POSTPONE
                    )
                )
            } else {
                val reason = when {
                    !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
                    stopped.isNotEmpty() -> stopped
                    registration.onlineRegistrationNotPlayed -> ONLINE_REGISTRATION_POSTPONE_REASON
                    else -> ""
                }
                add(
                    MenuAction(
                        title = "延后游玩",
                        description = reason,
                        onClick = { onStep(RegistrationStep.Postpone) },
                        enabled = reason.isEmpty(),
                        icon = OperationIcon.POSTPONE
                    )
                )
            }
        }
        add(
            MenuAction(
                title = "移除登记",
                description = if (scope.canEdit) "" else MANAGEMENT_QUEUE_NO_EDIT_REASON,
                onClick = { onStep(RegistrationStep.Remove) },
                destructive = true,
                enabled = scope.canEdit,
                icon = OperationIcon.REMOVE_REGISTRATION
            )
        )
    }
    // The mockup's 18 above the circles: their row keeps 4 of its own.
    Spacer(Modifier.height(14.dp))
    MenuCircleRow(actions) { action -> scope.explain(action.title, action.description, action.icon) }
    // 屏幕记录与现场不一致时: 撤回至等待顺序 from the playing position, 补入至游玩位置 from the first waiting one.
    if (playing || rules.canMoveIn) {
        val reason = when {
            !scope.canEdit -> MANAGEMENT_QUEUE_NO_EDIT_REASON
            else -> stopped
        }
        ManagementQueuePanel(
            CORRECTION_SECTION_TITLE,
            top = 8.dp,
            description = if (playing) {
                withdrawDescription(machine, registration)
            } else {
                "如果现场已有两名玩家共同游玩，但屏幕上的${managementPositionName(machine, null)} 中只有一份登记，可将这份登记补入其中。"
            }
        ) {
            val title = if (playing) "撤回至等待顺序" else MOVE_INTO_PLAYING_ACTION
            val icon = if (playing) OperationIcon.RETURN_TO_WAITING else OperationIcon.MOVE_INTO_PLAYING
            ManagementQueuePanelButton(title, icon, danger = true, enabled = reason.isEmpty()) {
                if (reason.isNotEmpty()) {
                    scope.explain(title, reason, icon)
                } else {
                    onStep(if (playing) RegistrationStep.Withdraw else RegistrationStep.MoveIntoPlaying)
                }
            }
        }
    }
    // 玩家不在现场时: while it plays or is in the group that enters next (the terminal's canMarkNoShow).
    rules.noShowReason?.let { reason ->
        // A fixed pair is recorded together, as on the terminal, so it is named as a group.
        val group = managementFixedPartner(registration, machine.playing + machine.waiting) != null
        val who = if (group) "这组玩家" else "这名玩家"
        ManagementQueuePanel(NO_SHOW_SECTION_TITLE, "${who}轮到时不在现场，可在此记录未到场。", top = if (playing || rules.canMoveIn) 12.dp else 8.dp) {
            ManagementQueuePanelButton("${who}未到场", OperationIcon.NO_SHOW, danger = true, enabled = reason.isEmpty()) {
                if (reason.isNotEmpty()) scope.explain("${who}未到场", reason, OperationIcon.NO_SHOW) else onStep(RegistrationStep.NoShow)
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    SheetTextButton("关闭", scope::close)
}

/** 修改登记昵称, as the player app's (A6), sent as RENAME_REGISTRATION. */
@Composable
private fun RenameContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    positionName: String,
    onBack: () -> Unit
) {
    var text by remember(registration.registrationId) { mutableStateOf(registration.displayId) }
    var error by remember(registration.registrationId) { mutableStateOf("") }
    val taken = scope.nameTaken(text, registration.registrationId)
    SheetTitle("修改登记昵称")
    SheetText("只修改这份登记显示的昵称，不会修改玩家资料。请使用现场玩家能够认出的昵称。")
    SectionLabel("昵称")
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
    FieldHelp(error.ifEmpty { if (taken) "这个昵称已有一份有效登记。" else "请使用现场玩家能够认出的昵称。" }, error = error.isNotEmpty() || taken)
    // Grey until the name differs from the one it has, as the profile pages' 保存.
    SheetPrimary("保存昵称", enabled = text.trim() != registration.displayId, onClick = {
        val name = text.trim()
        when {
            name.isEmpty() -> error = "请先填写新的登记昵称。"
            taken -> error = "这个昵称已有一份有效登记。"
            name == registration.displayId -> Unit
            else -> scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.RENAME_REGISTRATION,
                    machine = machine,
                    registrationIds = listOf(registration.registrationId),
                    displayId = name,
                    reason = "管理端修改登记昵称"
                ),
                "修改登记昵称",
                // The banners name the registration as it is called once renamed.
                joinDetail(name, positionName)
            )
        }
    })
    SheetTextButton("取消", onBack)
}

/** A registration's name: at most 18 characters, as on the terminal and the player app. */
internal const val MANAGEMENT_REGISTRATION_NAME_LIMIT = 18

// Shared pieces of the sheets ----------------------------------------------------------------------

/** 转至 右侧·机台 B when there is one other machine, otherwise 转至其他机台. */
internal fun managementTransferLabel(others: List<ManagementMachine>): String =
    if (others.size == 1) "转至 ${others[0].name}" else "转至其他机台"

/** Why [target] cannot take [registrations], or an empty string (the player app's sentences). */
internal fun managementTransferTargetReason(target: ManagementMachine, registrations: List<ManagementRegistration>): String = when {
    !target.operational -> "${target.name} 已停止使用，暂不能转入。"
    target.capacity == 1 && registrations.any { it.fixedPair } -> "${target.name} 仅能容纳一人游玩，请先解除固定组合再转入。"
    target.registrationCount + registrations.size > 20 && registrations.size > 1 ->
        "${target.name} 的登记将超过 20 份，暂不能转入。"
    target.registrationCount + registrations.size > 20 -> "${target.name} 的登记将超过 20 份，暂不能转入。"
    else -> ""
}

/** The pencil at the top right of a sheet. */
@Composable
internal fun ManagementQueuePencil(onClick: () -> Unit) {
    // As the mockup has it: the pen makes the title's line no taller, and its right edge is on the
    // content's edge. Its round 44-dp touch area stays, reaching past both (compared 2026-12-13).
    Box(
        Modifier.height(0.dp).wrapContentHeight(unbounded = true).offset(x = 11.5.dp)
            .size(44.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(ManagementQueuePencilIcon, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(21.dp))
    }
}

/**
 * A pill (.pill), with a blue word after it that acts ([action], such as 编辑); grey while
 * [actionEnabled] is false, when a tap says why.
 */
@Composable
internal fun ManagementQueuePill(
    text: String,
    background: Color = NeutralBadgeBackground,
    color: Color = SecondaryText,
    action: String? = null,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {}
) {
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).background(background)
            .then(if (action != null) Modifier.clickable(onClick = onAction) else Modifier)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)
        if (action != null) {
            Spacer(Modifier.width(6.dp))
            Text(action, color = if (actionEnabled) SystemBlue else TertiaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
        }
    }
}

/** A grey panel with its one button (ui-common's [com.abcccc.maimaiqueue.phone.QueuePanel], shared with the player app). */
@Composable
internal fun ManagementQueuePanel(
    title: String?,
    description: String?,
    top: Dp = 12.dp,
    button: @Composable () -> Unit
) = com.abcccc.maimaiqueue.phone.QueuePanel(title, description, top, button)

/** A white button of a panel; a grey one stays tappable so that it can say why. */
@Composable
internal fun ManagementQueuePanelButton(
    text: String,
    icon: OperationIcon?,
    danger: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) = com.abcccc.maimaiqueue.phone.QueuePanelButton(text, icon, danger, enabled, onClick)

/**
 * 这名玩家未到场 on removing others' registrations (maintainer 2026-12-14, as the terminal's), so that
 * a player who is only absent is recorded so instead: the menus' 未到场 button in its panel, here
 * without the heading; grey with the reason in place of the explanation when it does not apply.
 */
@Composable
internal fun ManagementRemovalNoShowPanel(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    onNoShow: () -> Unit
) {
    val group = registrations.size > 1
    val title = if (group) "这组玩家未到场" else "这名玩家未到场"
    val reason = managementRemovalNoShowReason(machine, registrations)
    ManagementQueuePanel(null, reason.ifEmpty { removalNoShowExplanation(group) }) {
        ManagementQueuePanelButton(title, OperationIcon.NO_SHOW, danger = true, enabled = reason.isEmpty()) {
            if (reason.isNotEmpty()) scope.explain(title, reason, OperationIcon.NO_SHOW) else onNoShow()
        }
    }
}

/** A row of a choice in a sheet: name, a line under it, the chevron; a grey one is not tappable. */
@Composable
internal fun ManagementQueueChoiceRow(
    title: String,
    description: String?,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        // The mockup's .lr: 64 high, the 15 title in semibold, the 13 line under it.
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) PrimaryText else TertiaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
            if (!description.isNullOrEmpty()) {
                Text(
                    description,
                    color = if (enabled) SecondaryText else TertiaryText,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (enabled) RowChevron(18.dp)
    }
}

/** A card of a choice (延后游玩, 未到场); ui-common's, shared with the player app. */
@Composable
internal fun ManagementQueueChoiceCard(
    title: String,
    summary: String,
    facts: List<Pair<String, String>>,
    reason: String,
    destructive: Boolean = false,
    titleIcon: OperationIcon? = null,
    onClick: () -> Unit
) = com.abcccc.maimaiqueue.phone.QueueChoiceCard(title, summary, facts, reason, destructive, titleIcon, onClick)

/** 刚刚, “5 分钟前” up to half an hour, then the clock time (the terminal's formatRegistrationTime). */
private fun managementRegistrationTime(timeMillis: Long, nowMillis: Long): String {
    val difference = (nowMillis - timeMillis).coerceAtLeast(0L)
    if (difference < 60_000L) return "刚刚"
    if (difference <= 30 * 60_000L) return "${difference / 60_000L} 分钟前"
    val pattern = if (difference < 24 * 60 * 60_000L) "HH:mm" else "M 月 d 日 HH:mm"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.CHINA).format(java.util.Date(timeMillis))
}

/**
 * 2 分钟前游玩过 or 尚未游玩, as the terminal's registration menu says it after the time it was
 * created; null in the playing position (尚未游玩 would contradict the screen) and while the
 * overview does not say when registrations last played ([known]).
 */
internal fun managementLastPlayedFact(known: Boolean, lastPlayedAtMillis: Long?, playing: Boolean, nowMillis: Long): String? = when {
    !known || playing -> null
    lastPlayedAtMillis == null -> "尚未游玩"
    else -> "${managementRegistrationTime(lastPlayedAtMillis, nowMillis)}游玩过"
}

/** 游玩过 or 尚未游玩, as the terminal's menu says; nothing from a server that does not forward last_played_at. */
private fun managementLastPlayedFact(registration: ManagementRegistration, playing: Boolean, nowMillis: Long): String? =
    managementLastPlayedFact(
        known = registration.lastPlayedKnown,
        lastPlayedAtMillis = registration.lastPlayedAtMillis,
        playing = playing,
        nowMillis = nowMillis
    )

/** A line of the registration menu with its blue part (the terminal's RegistrationMenuStatusLine). */
@Composable
private fun ManagementMenuStatusLine(status: PairedMachineArrangementStatusText) {
    Text(
        buildAnnotatedString {
            append(status.before)
            status.highlighted?.let { highlighted ->
                withStyle(SpanStyle(color = PairedArrangementNoticeColor, fontWeight = FontWeight.Medium)) { append(highlighted) }
            }
            append(status.after)
        },
        color = SecondaryText,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = Modifier.padding(top = 10.dp)
    )
}

/**
 * Whole minutes, rounded up, until a pending online registration must have checked in: the
 * terminal's ONLINE_REGISTRATION_CHECK_IN_MINUTES from the start of its check-in time (as the
 * player app's Reminders.checkInDeadline). Null when nothing is left or the time is unknown.
 */
private fun managementCheckInMinutesLeft(registration: ManagementRegistration, nowMillis: Long): Long? {
    if (!registration.pendingCheckIn) return null
    val startedAt = registration.onlineCheckInStartedAtMillis ?: registration.createdAtMillis ?: return null
    val left = startedAt + ONLINE_REGISTRATION_CHECK_IN_MINUTES * 60_000L - nowMillis
    return if (left <= 0L) null else (left + 59_999L) / 60_000L
}
