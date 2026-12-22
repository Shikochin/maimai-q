package com.abcccc.maimaiqueue

import com.abcccc.maimaiqueue.phone.registrationLogTitle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import com.abcccc.maimaiqueue.phone.LogDayHeading
import com.abcccc.maimaiqueue.phone.LogListRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.NoticeBox
import com.abcccc.maimaiqueue.phone.NoticeTone
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SheetNotice
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.TextLink
import com.abcccc.maimaiqueue.phone.TickRow
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException

// The steps the sheets of 排队登记 share: choosing a profile, a registration's log, 延后游玩,
// 更改游玩偏好, 转至 and 未到场, each with its confirmation. The sentences are those of the
// player app (player-client QueueActions, which the management app does not depend on) and of
// the terminal, with the player's nickname in place of 本人.

/** The profiles without a registration, searchable; [onPick] gets the one tapped. */
@Composable
internal fun ManagementQueueProfileChooser(scope: ManagementQueueSheetScope, onPick: (ManagementProfile) -> Unit) {
    var query by remember { mutableStateOf("") }
    val registered = scope.allRegistrations.mapNotNull { it.profileId }.toSet()
    val normalized = query.trim().lowercase()
    val available = scope.overview.profiles.filter { it.id !in registered }.sortedByDescending { it.updatedAtMillis }
    val shown = available.filter { profile ->
        normalized.isEmpty() || listOfNotNull(profile.nickname, profile.publicPlayerId, profile.qqNumber).any { it.lowercase().contains(normalized) }
    }
    Spacer(Modifier.padding(top = 6.dp))
    InputField(value = query, onValueChange = { query = it }, placeholder = "搜索昵称、QQ 号或玩家编号")
    when {
        scope.overview.profiles.isEmpty() -> PageNote("还没有玩家资料", centred = true, top = 18.dp)
        available.isEmpty() -> PageNote("玩家资料库中的玩家都已经有一份有效登记。", centred = true, top = 18.dp)
        shown.isEmpty() -> {
            PageNote("没有符合搜索条件的玩家", centred = true, top = 18.dp)
            PageNote("请尝试其他昵称、QQ 号或玩家编号。", centred = true, top = 4.dp)
        }
        else -> RowGroup(top = 12.dp) {
            shown.forEachIndexed { index, profile ->
                if (index > 0) RowDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onPick(profile) }
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(profile.nickname, color = PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
                            managementGenderMark(profile.gender)?.let { (symbol, color) ->
                                Text(symbol, color = color, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                        Text(
                            joinDetail(
                                profile.publicPlayerId?.let { "玩家编号 $it" }.orEmpty(),
                                "默认游玩偏好：${managementPreferenceLabel(profile.defaultPreference)}"
                            ),
                            color = SecondaryText,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    RowChevron(18.dp)
                }
            }
        }
    }
}

/** ♂ in blue, ♀ in pink; nothing for 不愿透露. */
internal fun managementGenderMark(gender: String): Pair<String, Color>? = when (gender) {
    "MALE" -> "♂" to Color(0xFF1479D1)
    "FEMALE" -> "♀" to Color(0xFFD6457A)
    else -> null
}

// 查看日志 -------------------------------------------------------------------------------------------

/**
 * A registration's log: the server filters the venue's log by registration_id; 查看更早的日志
 * reads the next page from nextCursor.
 */
@Composable
internal fun ManagementRegistrationLog(scope: ManagementQueueSheetScope, registration: ManagementRegistration, onBack: () -> Unit) {
    var logs by remember(registration.registrationId) { mutableStateOf<List<ManagementLogEntry>>(emptyList()) }
    var loading by remember(registration.registrationId) { mutableStateOf(true) }
    var failed by remember(registration.registrationId) { mutableStateOf(false) }
    var cursor by remember(registration.registrationId) { mutableStateOf<Long?>(null) }
    var exhausted by remember(registration.registrationId) { mutableStateOf(false) }
    var attempt by remember(registration.registrationId) { mutableIntStateOf(0) }
    LaunchedEffect(registration.registrationId, attempt) {
        loading = true
        failed = false
        runCatching {
            scope.state.api().fetchLogs(
                scope.overview.queueId,
                before = cursor,
                limit = 50,
                registrationId = registration.registrationId
            )
        }.onSuccess { page ->
            logs = logs + page.logs
            cursor = page.nextCursor
            exhausted = page.nextCursor == null
        }.onFailure { failed = true }
        loading = false
    }
    // An entry opened from the list (each row opens, plan 九); 返回 goes back to the list.
    var opened by remember(registration.registrationId) { mutableStateOf<ManagementLogEntry?>(null) }
    opened?.let { entry ->
        ManagementLogEntryBody(scope.state, entry) { profileId ->
            scope.close()
            scope.state.open(ManagementPage.Profile(profileId))
        }
        SheetTextButton("返回") { opened = null }
        return
    }
    SheetTitle(registrationLogTitle(registration.displayId))
    when {
        loading && logs.isEmpty() -> PageNote("正在读取日志", centred = true, top = 18.dp)
        failed && logs.isEmpty() -> {
            PageNote("暂时无法读取日志", centred = true, top = 18.dp)
            TextLink("重新读取") { attempt += 1 }
        }
        logs.isEmpty() -> PageNote("这份登记还没有日志", centred = true, top = 18.dp)
        else -> {
            // Usually one day, without a heading; a log that runs over midnight is cut into days.
            val now = remember(logs) { System.currentTimeMillis() }
            val days = managementLogRows(logs).groupBy { auditLogDayLabel(it.entry.occurredAtMillis, now, MANAGEMENT_VENUE_ZONE) }.toList()
            days.forEachIndexed { dayIndex, (day, rows) ->
                if (days.size > 1) LogDayHeading(day, top = if (dayIndex == 0) 12.dp else 14.dp)
                Column(
                    Modifier.padding(top = if (days.size > 1) 8.dp else 12.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)).border(1.dp, Separator, RoundedCornerShape(12.dp))
                ) {
                    rows.forEachIndexed { index, row ->
                        LogListRow(managementLogRowContent(row), divider = index > 0) { opened = row.entry }
                    }
                }
            }
        }
    }
    if (!exhausted && !(failed && logs.isEmpty()) && !(loading && logs.isEmpty())) {
        TextLink(if (loading) "正在读取" else "查看更早的日志") { if (!loading) attempt += 1 }
    }
    SheetTextButton("返回", onBack)
}

// 延后游玩 -------------------------------------------------------------------------------------------

/** The three ways side by side as cards (player app A4). */
@Composable
internal fun ManagementPostponeChoices(
    scope: ManagementQueueSheetScope,
    registration: ManagementRegistration,
    onSelect: (ManagementQueueAction) -> Unit,
    onBack: () -> Unit
) {
    val policy = scope.overview.terminalPolicy
    SheetTitle("延后游玩", OperationIcon.POSTPONE)
    SheetText(
        if (registration.fixedPair) "这组登记是固定组合，所选方式会同时作用于两份登记。"
        else "暂不能游玩时，请选择一种方式。三种方式的区别如下。"
    )
    ManagementQueueChoiceCard(
        title = "暂缓一次",
        summary = "跳过一次，等待顺序不变",
        facts = listOf(
            "适用" to "仍在现场，只是这一次轮到时还没有准备好。",
            "轮到时" to "跳过这一次进入游玩位置的机会，这份登记的等待顺序不变。",
            "结束" to "跳过一次后自动解除，不需要再操作。"
        ),
        reason = when {
            !policy.allowDeferOneRound -> "系统规则不允许暂缓一次。"
            // As the engine: a fixed pair defers together, so either one's earlier deferral counts.
            managementDeferOneRoundUsed(listOf(registration), scope.allRegistrations) -> DEFER_ONE_ROUND_USED_REASON
            else -> ""
        }
    ) { onSelect(ManagementQueueAction.DEFER_ONE_ROUND) }
    ManagementQueueChoiceCard(
        title = "轮空一次",
        summary = "轮到时移至队尾",
        facts = listOf(
            "适用" to "需要延后游玩，预计能在再次轮到前返回。",
            "轮到时" to "下一次轮到时移至队尾，计一次轮空。",
            "结束" to "移至队尾后自动解除，不需要再操作；轮空次数与暂时离开合并计算。"
        ),
        reason = ""
    ) { onSelect(ManagementQueueAction.SKIP_ONE_TURN) }
    ManagementQueueChoiceCard(
        title = "暂时离开",
        summary = "离开期间轮空，返回后取消",
        facts = listOf(
            "适用" to "需要离开现场一段时间。",
            "轮到时" to "每次轮到都移至队尾，计一次轮空；离开期间不参与游玩组合。",
            "结束" to "返回后，请手动取消暂时离开。累计轮空 3 次后，再次轮到时仍未取消，登记会自动移除。"
        ),
        reason = if (policy.allowTemporaryLeave) "" else "系统规则不允许暂时离开。"
    ) { onSelect(ManagementQueueAction.TEMPORARILY_LEAVE) }
    SheetTextButton("返回", onBack)
}

/**
 * Whether 暂缓一次 was used by [registrations] or their fixed partners among [all] and they have
 * not played since: the engine refuses another (DEFER_ONE_ROUND_ALREADY_USED over fixedGroupKeys).
 */
internal fun managementDeferOneRoundUsed(registrations: List<ManagementRegistration>, all: List<ManagementRegistration>): Boolean =
    registrations.any { registration ->
        registration.deferOneRoundUsed || managementFixedPartner(registration, all)?.deferOneRoundUsed == true
    }

/** 暂缓一次？ and the like (player app A4-b). */
@Composable
internal fun ManagementPostponeConfirm(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    action: ManagementQueueAction,
    bannerSubject: String,
    onBack: () -> Unit
) {
    val pair = registration.fixedPair
    val subject = if (pair) "这组登记" else "“${registration.displayId}”"
    val skipped = registration.temporaryAwaySkippedTurns
    data class Copy(val title: String, val detail: String, val limit: String, val note: String, val confirm: String, val operation: String, val reason: String)
    val copy = when (action) {
        ManagementQueueAction.DEFER_ONE_ROUND -> Copy(
            if (pair) "整组暂缓一次？" else "暂缓一次？",
            if (pair) {
                "下一次轮到${subject}时，系统会跳过这次游玩机会，随后自动解除暂缓。两份登记的等待顺序不变。"
            } else {
                "下一次轮到${subject}时，系统会跳过这次游玩机会，随后自动解除暂缓。这份登记的等待顺序不变。"
            },
            "",
            "跳过的这一轮，系统会根据其余在场登记的游玩偏好安排共同游玩。",
            if (pair) "确认整组暂缓一次" else "确认暂缓一次",
            "暂缓一次",
            "管理端暂缓一次"
        )
        ManagementQueueAction.SKIP_ONE_TURN -> Copy(
            if (pair) "整组轮空一次？" else "轮空一次？",
            if (skipped >= 3) {
                "轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。"
            } else if (pair) {
                "下一次轮到${subject}时，两份登记将一起移至队尾，各计一次轮空，轮空一次随即自动解除。"
            } else {
                "下一次轮到${subject}时，这份登记将移至队尾，计一次轮空，轮空一次随即自动解除。"
            },
            when {
                skipped >= 3 -> "${subject}已轮空 $skipped 次。下一次轮到时，登记会自动移除，而不会移至队尾。"
                skipped == 2 -> "${subject}已轮空 2 次，这次将是第 3 次。此后再轮到时，如果仍设置了轮空一次或暂时离开，登记会自动移除。"
                else -> ""
            },
            "轮到之前，可以取消轮空一次。轮空时，系统会根据其余在场登记的游玩偏好安排共同游玩。",
            if (pair) "确认整组轮空一次" else "确认轮空一次",
            "轮空一次",
            "管理端设置轮空一次"
        )
        else -> Copy(
            if (pair) "整组暂时离开？" else "暂时离开？",
            if (skipped >= 3) "下一次轮到${subject}时，如果仍未取消暂时离开，登记会自动移除。"
            else "下一次轮到${subject}时，登记将移至队尾，计一次轮空。暂时离开期间，轮空次数会继续累计。",
            if (skipped > 0) "${subject}已轮空 $skipped 次。轮空一次和暂时离开期间的轮空次数合并计算。" else "",
            "暂时离开期间，系统会根据其余在场登记的游玩偏好安排共同游玩。返回后，请手动取消暂时离开。" +
                (if (skipped < 3) "累计轮空 3 次后，再次轮到时仍未取消，登记会自动移除。" else "") +
                "游玩一轮后，轮空次数会清零。",
            if (pair) "确认整组暂时离开" else "确认暂时离开",
            "暂时离开",
            "管理端设置暂时离开"
        )
    }
    SheetTitle(copy.title)
    SheetText(copy.detail)
    if (copy.limit.isNotEmpty()) SheetNotice(copy.limit, danger = true)
    SheetNotice(copy.note)
    SheetPrimary(copy.confirm, onClick = {
        scope.send(
            ManagementTerminalActionRequest(
                action = action,
                machine = machine,
                registrationIds = listOf(registration.registrationId),
                reason = copy.reason
            ),
            copy.operation,
            bannerSubject
        )
    })
    SheetTextButton("返回", onBack)
}

// 更改游玩偏好 ---------------------------------------------------------------------------------------

/**
 * The player app's 更改游玩偏好 with the tick box for the two machines inside. Confirming sends
 * CHANGE_PREFERENCE and then, once the terminal has done it, SET_PAIRED_MACHINE_QUEUEING.
 */
@Composable
internal fun ManagementPreferenceContent(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registration: ManagementRegistration,
    bannerSubject: String,
    onBack: () -> Unit
) {
    var choice by remember(registration.registrationId) { mutableStateOf(if (registration.fixedPair) null else registration.preference) }
    var paired by remember(registration.registrationId) { mutableStateOf(registration.alsoQueuesAtPairedMachine) }
    // The two passing boxes start as the registration is (the player app's initialPassingChoices).
    var passing by remember(registration.registrationId) { mutableStateOf(registration.allowsPassing && !registration.fixedPair) }
    var pairPassing by remember(registration.registrationId) { mutableStateOf(registration.allowsPassing && registration.fixedPair) }
    val pairedName = scope.pairedMachineName(machine)
    val playing = registration.position == "PLAYING"
    val capabilities = scope.overview.capabilities
    // Offered where the terminal carries out SET_ALLOWS_PASSING, on a machine for two (the terminal
    // refuses it on a machine for one): 单人游玩's own box, or the fixed pair's while it is kept.
    val passingOffered = capabilities.allowsPassingEdit && machine.capacity == 2 && !registration.fixedPair
    val pairPassingOffered = capabilities.fixedPairPassingEdit && machine.capacity == 2 && registration.fixedPair
    val pairMembers = if (registration.fixedPair) {
        (machine.playing + machine.waiting).filter { it.fixedPairId != null && it.fixedPairId == registration.fixedPairId }
            .ifEmpty { listOf(registration) }
    } else {
        listOf(registration)
    }
    SheetTitle("更改游玩偏好", OperationIcon.CHANGE_PREFERENCE)
    if (machine.capacity > 1) {
        SheetText(
            if (playing) "新的选择只用于本次排队，本轮游玩结束后生效；玩家资料中的默认游玩偏好不会改变。"
            else "新的选择只用于本次排队，并会立即用于重新划分等待位置；玩家资料中的默认游玩偏好不会改变。"
        )
        if (registration.fixedPair) {
            SheetNotice("当前属于固定组合。改为单人游玩或允许他人加入时，双方的固定组合会同时解除。${fixedPairRetention(registration)}")
        }
        // A fixed pair's own box, while the pair is kept (no preference chosen), as the player app's.
        if (pairPassingOffered && choice == null) {
            RowGroup(top = 14.dp) {
                ManagementPassingTick(scope, pairPassing, fixedPair = true, reason = "") { pairPassing = !pairPassing }
            }
        }
        RowGroup(top = 14.dp) {
            RadioRow(choice == "SOLO", "单人游玩", "这份登记将独自占用一个等待位置。") { choice = "SOLO" }
            if (choice == "SOLO" && passingOffered) {
                ManagementPassingTick(scope, passing, fixedPair = false, reason = "") { passing = !passing }
            }
            RowDivider(48.dp)
            RadioRow(choice == "OPEN_TO_JOIN", "允许他人加入", "与其他允许他人加入的登记组成共同游玩，通常可以缩短等待时间；每轮最多两人。") {
                choice = "OPEN_TO_JOIN"
            }
        }
    } else {
        SheetText("当前机台仅能容纳一人游玩，这份登记使用“单人游玩”。")
    }
    if (pairedName != null) {
        val current = registration.alsoQueuesAtPairedMachine
        val reason = when {
            current -> ""
            registration.fixedPair && choice == null -> PAIRED_MACHINE_ARRANGEMENT_FIXED_PAIR_REASON
            registration.profileId == null -> "临时登记关联玩家资料后，才能选择这一项。"
            else -> ""
        }
        RowGroup(top = 12.dp) {
            TickRow(
                checked = paired,
                title = pairedMachineArrangementLabel(pairedName),
                description = reason.ifEmpty {
                    if (paired && !current && !playing) PAIRED_MACHINE_ARRANGEMENT_STARTS_LATER_HINT else PAIRED_MACHINE_ARRANGEMENT_HINT
                },
                enabled = reason.isEmpty()
            ) { paired = !paired }
        }
    }
    // As the player app's preferenceChangeCommands: the play preference, the passing box, the box
    // for the two machines, in the order the terminal receives them.
    val preferenceChanged = machine.capacity > 1 && choice != null && (choice != registration.preference || registration.fixedPair)
    val passingChanged = passingOffered && choice == "SOLO" && passing != (registration.allowsPassing && !registration.fixedPair)
    val pairPassingChanged = pairPassingOffered && choice == null && pairPassing != registration.allowsPassing
    val pairedChanged = pairedName != null && paired != registration.alsoQueuesAtPairedMachine
    SheetPrimary(
        "确认更改游玩偏好",
        enabled = preferenceChanged || passingChanged || pairPassingChanged || pairedChanged,
        onClick = {
            // The player app's preferenceChangeCommands, in the order the terminal receives them.
            val id = registration.registrationId
            // The choices as they are now: the lambdas below run after the sheet has closed.
            val wantsPassing = passing
            val wantsPairPassing = pairPassing
            val wantsPaired = paired
            val steps = buildList {
                if (preferenceChanged) {
                    val chosen = choice!!
                    add(
                        managementTerminalStep(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.CHANGE_PREFERENCE,
                                machine = machine,
                                registrationIds = listOf(id),
                                preference = chosen,
                                reason = "管理端更改本次游玩偏好"
                            ),
                            change = "本次游玩偏好改为“${managementPreferenceLabel(chosen)}”",
                            shows = { _, now -> managementRegistrationShows(now, id) { it.preference == chosen && !it.fixedPair } }
                        )
                    )
                }
                if (passingChanged) managementPassingStep(listOf(registration), wantsPassing)?.let(::add)
                if (pairPassingChanged) managementPassingStep(pairMembers, wantsPairPassing)?.let(::add)
                if (pairedChanged) {
                    // A machine name is set off by spaces (the player app's preferenceChangeText).
                    val machines = "当前机台和 $pairedName "
                    add(
                        managementTerminalStep(
                            ManagementTerminalActionRequest(
                                action = ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING,
                                machine = machine,
                                registrationIds = listOf(id),
                                alsoQueuesAtPairedMachine = wantsPaired,
                                reason = if (wantsPaired) "管理端允许系统在两台机台之间安排" else "管理端取消系统在两台机台之间安排"
                            ),
                            change = if (wantsPaired) "允许系统在${machines}之间安排登记" else "不再允许系统在${machines}之间安排登记",
                            shows = { _, now -> managementRegistrationShows(now, id) { it.alsoQueuesAtPairedMachine == wantsPaired } }
                        )
                    )
                }
            }
            scope.close()
            scope.state.sendManagementChain(
                "更改游玩偏好",
                bannerSubject,
                pairMembers.map { it.registrationId }.toSet() + machine.id,
                steps,
                // Several changes: the operation as a whole (the player app's title for it).
                success = if (steps.size > 1) MANAGEMENT_PREFERENCE_CHANGED else managementChainSuccess(steps)
            )
        }
    )
    SheetTextButton("返回", onBack)
}

/**
 * The terminal's tick box 允许后方的登记越过 (SoloPassingChoice), as the player app draws it: the
 * sentence, the small text under it or why it cannot be changed now, and the question mark that
 * opens the explanation.
 */
@Composable
internal fun ManagementPassingTick(
    scope: ManagementQueueSheetScope,
    checked: Boolean,
    fixedPair: Boolean,
    reason: String,
    onToggle: () -> Unit
) {
    TickRow(
        checked = checked,
        title = if (fixedPair) FIXED_PAIR_PASSING_CHOICE else SOLO_PASSING_CHOICE,
        description = reason.ifEmpty { if (fixedPair) FIXED_PAIR_PASSING_HINT else SOLO_PASSING_HINT },
        enabled = reason.isEmpty(),
        onHelp = { scope.explain(PASSING_DETAILS_TITLE, passingDetails(fixedPair).joinToString("\n\n"), null) },
        onToggle = onToggle
    )
}

/** Said in place of the small text of a box while the terminal has not answered its last change. */
internal const val MANAGEMENT_QUEUE_WAITING_REASON = "$MANAGEMENT_WAITING_TITLE。"

/**
 * 允许后方的登记越过 on or off for [registrations] (one registration, or both of a fixed pair: the
 * terminal takes either for the two) by itself, from the position menu.
 */
internal fun ManagementState.sendAllowsPassing(
    machineId: String,
    registrations: List<ManagementRegistration>,
    enabled: Boolean,
    subject: String
) {
    val step = managementPassingStep(registrations, enabled) ?: return
    val ids = registrations.map { it.registrationId }
    val requested = requestedTicks
    sendManagementChain(
        "更改游玩偏好",
        subject,
        ids.toSet() + machineId,
        listOf(step),
        onDone = { requested.succeeded(ids, System.currentTimeMillis()) }
    )
    // The operation ManagementState.track has just added (it adds it before it sends).
    requested.request(ids, ManagementRequestedTick(enabled, pending.lastOrNull()))
}

/**
 * A tick box set by a tap and sent: the [operation] that carries it, and [succeededAtMillis]
 * once the terminal has carried it out.
 */
internal data class ManagementRequestedTick(
    val value: Boolean,
    val operation: ManagementPendingOperation?,
    val succeededAtMillis: Long? = null
)

/**
 * The values tick boxes were set to by a tap, by registration. The box shows its value from the
 * tap until the overview shows it, instead of going back and forth while the terminal's queue
 * is on its way (found on 2026-12-13: the box went back ~10 s after the terminal had done it).
 */
internal class ManagementRequestedTicks {
    private val ticks = mutableStateMapOf<String, ManagementRequestedTick>()

    fun request(ids: Collection<String>, tick: ManagementRequestedTick) {
        ids.forEach { ticks[it] = tick }
    }

    fun succeeded(ids: Collection<String>, atMillis: Long) {
        ids.forEach { id -> ticks[id]?.let { ticks[id] = it.copy(succeededAtMillis = atMillis) } }
    }

    operator fun get(id: String): ManagementRequestedTick? = ticks[id]

    /**
     * Whether the operation of [id]'s tap is still followed by ManagementState.track (known by when
     * it was sent, whatever it has learnt since, such as its command); without it, any of [id]'s.
     */
    fun pending(id: String, pending: List<ManagementPendingOperation>): Boolean {
        val tick = ticks[id] ?: return false
        val sent = tick.operation ?: return pending.any { id in it.keys }
        return pending.any { it.sentAtMillis == sent.sentAtMillis && it.keys == sent.keys && it.label == sent.label }
    }

    /** Forgets the values the overview shows (a later change at the terminal is then shown as it is). */
    fun forgetShown(overview: ManagementOverview) {
        val shown = overview.machines.flatMap { it.playing + it.waiting }.associateBy { it.registrationId }
        ticks.keys.toList().forEach { id ->
            if (shown[id]?.allowsPassing == ticks[id]?.value) ticks.remove(id)
        }
    }
}

private val managementRequestedTicks = java.util.WeakHashMap<ManagementState, ManagementRequestedTicks>()

/** The tick boxes of this app's queue sent and not yet shown by the overview. */
internal val ManagementState.requestedTicks: ManagementRequestedTicks
    get() = managementRequestedTicks.getOrPut(this) { ManagementRequestedTicks() }

/** How long a box keeps its value after the terminal has done it while the overview lags behind. */
internal const val MANAGEMENT_REQUESTED_TICK_HOLD_MILLIS = 120_000L

/**
 * What a tick box shows: the overview's [actual] value, or the one [requested] by its last tap
 * while the operation of that tap is [pending], and for a while after the terminal has done it
 * until the overview shows it. A refused or failed operation (no success) shows the overview's
 * value again.
 */
internal fun managementShownTick(actual: Boolean, requested: ManagementRequestedTick?, pending: Boolean, nowMillis: Long): Boolean {
    if (requested == null || requested.value == actual) return actual
    if (pending) return requested.value
    val succeededAt = requested.succeededAtMillis ?: return actual
    return if (nowMillis - succeededAt < MANAGEMENT_REQUESTED_TICK_HOLD_MILLIS) requested.value else actual
}

// Commands sent one after another ------------------------------------------------------------------

/**
 * One command of a chain (更改游玩偏好 with its tick boxes, 创建登记 with 保存为默认游玩偏好).
 * [change] names what it changes, as the player app's preferenceChangeText, for the banner when the
 * chain stops; [success] is the green banner's title when the command comes first; [shows] tells
 * whether the server's queue ([before] the one the command was decided on) shows it carried out, which
 * the next command waits for (null where nothing follows it); [send] sends it, decided on the queue
 * as the server holds it.
 */
internal class ManagementChainStep(
    val change: String,
    val success: String,
    val shows: ((before: ManagementOverview, now: ManagementOverview) -> Boolean)?,
    val send: suspend (ManagementApi, ManagementOverview) -> ManagementCommandResult
)

/** The chain stopped part of the way: the red banner's [title] and [detail] (ManagementState.track). */
internal class ManagementChainStopped(val title: String, val detail: String) : Exception(detail)

/** How many times, a second apart, the server's queue is read for the terminal's upload. */
internal const val MANAGEMENT_CHAIN_SYNC_ATTEMPTS = 20

/** Said when the terminal carried out a command but its queue did not reach the server in time. */
internal const val MANAGEMENT_CHAIN_NOT_SYNCED = "现场终端尚未同步更改后的队列，请稍后刷新查看。"

private const val MANAGEMENT_QUEUE_CHANGED_REASON = "确认期间现场队列或登记已经变化，请重新查询后再操作。"
private const val MANAGEMENT_SEND_FAILED = "请求没有送达服务端，请稍后再试。"
private const val MANAGEMENT_TERMINAL_DID_NOT_EXECUTE = "现场终端没有执行这次操作。"
private const val MANAGEMENT_RESULT_UNKNOWN_CHECK = "请在网络恢复后刷新查看登记的最新状态。"

/**
 * Sends [steps] one after another under one banner. Each command after the first waits until the
 * terminal has carried out the one before and the server holds a queue uploaded after it (see
 * [awaitManagementQueue]), and is then decided on that queue: the terminal and the server check every
 * command against the queue it was decided on. When the chain stops, the banner says, in the player
 * app's words, what was done and what was not. [success] is the green banner's title: the
 * operation as a whole, as the operator chose it, not its first change.
 */
internal fun ManagementState.sendManagementChain(
    operation: String,
    subject: String,
    keys: Set<String>,
    steps: List<ManagementChainStep>,
    success: String = managementChainSuccess(steps),
    onDone: (() -> Unit)? = null
) {
    if (steps.isEmpty()) return
    val decidedOn = overview
    track(ManagementOperationLabel(operation, subject, success), keys, onDone) { api ->
        runManagementChain(api, steps, decidedOn)
    }
}

/** The title of a chain's green banner: a single command's own sentence; for several, the caller names the whole. */
internal fun managementChainSuccess(steps: List<ManagementChainStep>): String =
    steps.singleOrNull()?.success ?: "操作已完成。"

/** 更改游玩偏好 with several changes, titled as the player app titles it. */
internal const val MANAGEMENT_PREFERENCE_CHANGED = "游玩偏好已更改。"

private suspend fun ManagementState.runManagementChain(
    api: ManagementApi,
    steps: List<ManagementChainStep>,
    decidedOn: ManagementOverview?
): ManagementCommandResult {
    // One command: as every other operation, followed by ManagementState.track itself.
    if (steps.size == 1) return steps[0].send(api, decidedOn ?: api.fetchOverview())
    val applied = mutableListOf<String>()
    fun changes(from: Int): String = steps.drop(from).joinToString("；") { it.change }
    fun unsent(from: Int): String = if (from < steps.size) "以下更改尚未提交：${changes(from)}。" else ""
    fun stop(detail: String, title: String = if (applied.isEmpty()) "操作未完成" else "操作未全部完成"): Nothing {
        refresh()
        throw ManagementChainStopped(title, applied.joinToString("") + detail)
    }
    var queue = decidedOn ?: api.fetchOverview()
    for ((index, step) in steps.withIndex()) {
        val initial = try {
            sendManagementChainStep(api, step, queue, retriesNewerQueue = index > 0)
        } catch (error: CancellationException) {
            throw error
        } catch (error: ManagementApiException) {
            stop("以下更改未完成：${changes(index)}。${managementSentence(error.message ?: MANAGEMENT_SEND_FAILED)}")
        } catch (error: Exception) {
            stop("以下更改未完成：${changes(index)}。$MANAGEMENT_SEND_FAILED")
        }
        var result = initial
        var attempts = 0
        while (managementCommandWaiting(result) && initial.commandId.isNotEmpty() && attempts < 30) {
            delay(1_000L)
            attempts += 1
            result = try {
                api.fetchCommand(initial.commandId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                stop("以下更改暂时无法确认是否已经完成：${step.change}。$MANAGEMENT_RESULT_UNKNOWN_CHECK${unsent(index + 1)}")
            }
        }
        when {
            result.status.equals("REJECTED", true) || result.status.equals("FAILED", true) ->
                stop("以下更改未完成：${changes(index)}。${managementSentence(result.detail ?: MANAGEMENT_TERMINAL_DID_NOT_EXECUTE)}")
            // Withdrawn from 等待执行的操作 meanwhile, here or on another device: not done, and
            // the rest is not sent (review 2026-12-16; it used to count as done).
            result.status.equals("CANCELLED", true) ->
                stop("以下更改已撤销：${step.change}。${unsent(index + 1)}")
            managementCommandWaiting(result) -> {
                // The last one may still be carried out: ManagementState.track follows it on by its
                // own command, as any single command.
                if (index == steps.lastIndex) return result.copy(commandId = initial.commandId)
                stop(
                    "以下更改仍在等待现场终端处理：${step.change}。请稍后刷新查看。${unsent(index + 1)}",
                    title = "操作未全部完成"
                )
            }
        }
        // This app's own sentence: it names a machine by its full name, as the banners do
        // (the terminal's answer says 机台 A).
        applied += managementSentence(step.success)
        if (index == steps.lastIndex) return result
        val before = queue
        val shows = step.shows
        queue = if (shows == null) {
            api.fetchOverview()
        } else {
            awaitManagementQueue(
                revisionBefore = before.queueRevision,
                read = { runCatching { api.fetchOverview() }.getOrNull() },
                revision = { it.queueRevision },
                shows = { shows(before, it) }
            ) ?: stop("${unsent(index + 1)}$MANAGEMENT_CHAIN_NOT_SYNCED")
        }
    }
    error("a chain always returns from its last command")
}

/**
 * Sends [step] decided on [queue]. A command after the first may find that the terminal uploaded its
 * queue once more meanwhile (it saves the command's receipt after the change itself), which the
 * server refuses for a terminal action as a changed queue before it creates the command: it is then
 * decided again on the newer queue, a second later, up to three times.
 */
private suspend fun sendManagementChainStep(
    api: ManagementApi,
    step: ManagementChainStep,
    queue: ManagementOverview,
    retriesNewerQueue: Boolean
): ManagementCommandResult {
    var current = queue
    repeat(3) {
        try {
            return step.send(api, current)
        } catch (error: ManagementApiException) {
            if (!retriesNewerQueue || error.statusCode != 409 || error.message != MANAGEMENT_SERVER_QUEUE_CHANGED) throw error
        }
        delay(1_000L)
        val newer = runCatching { api.fetchOverview() }.getOrNull()
        if (newer != null && newer.queueRevision > current.queueRevision) current = newer
    }
    return step.send(api, current)
}

/** The server's refusal of a terminal action decided on an older queue than it holds. */
private const val MANAGEMENT_SERVER_QUEUE_CHANGED = "现场队列或机台配置已经更新，请刷新后重试。"

/**
 * Reads the server's queue, a second apart, until it holds one uploaded after the terminal carried
 * out the command before: newer than the queue that command was decided on ([revisionBefore]; the
 * terminal counts up with every change it saves) and showing the command's change ([shows]). The
 * upload is the terminal's own and may come seconds after its answer, before it, or (as a heartbeat)
 * only later; the change in the queue is what tells. A reading that fails counts as one without it.
 * Null when it has not come after [attempts] readings.
 */
internal suspend fun <T : Any> awaitManagementQueue(
    revisionBefore: Long,
    read: suspend () -> T?,
    revision: (T) -> Long,
    shows: (T) -> Boolean,
    attempts: Int = MANAGEMENT_CHAIN_SYNC_ATTEMPTS,
    pause: suspend () -> Unit = { delay(1_000L) }
): T? {
    repeat(attempts) { attempt ->
        if (attempt > 0) pause()
        val queue = read() ?: return@repeat
        if (revision(queue) > revisionBefore && shows(queue)) return queue
    }
    return null
}

private fun managementCommandWaiting(result: ManagementCommandResult): Boolean =
    result.status.uppercase() in setOf("PENDING", "PROCESSING", "IN_PROGRESS")

/** [text] trimmed, with a full stop unless it ends in one (the player app's sentence). */
private fun managementSentence(text: String): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.last() in "。？！") trimmed else "$trimmed。"
}

/** The machine and the registration [registrationId] in [overview], wherever it is now. */
private fun managementFindRegistration(overview: ManagementOverview, registrationId: String): Pair<ManagementMachine, ManagementRegistration>? {
    overview.machines.forEach { machine ->
        (machine.playing + machine.waiting).firstOrNull { it.registrationId == registrationId }?.let { return machine to it }
    }
    return null
}

/**
 * SET_ALLOWS_PASSING through queue-commands, with the terminal's result sentence. Null when there is
 * no registration.
 */
internal fun managementPassingStep(registrations: List<ManagementRegistration>, enabled: Boolean): ManagementChainStep? {
    val registration = registrations.firstOrNull() ?: return null
    val ids = registrations.map { it.registrationId }
    val who = if (registration.fixedPair) "这组固定组合" else "这份登记"
    val fromNextRound = if (registration.position == "PLAYING") "，本轮游玩结束后生效" else ""
    return ManagementChainStep(
        change = if (enabled) "允许后方的登记越过$who" else "不再允许后方的登记越过$who",
        success = if (enabled) {
            "已允许后方的登记越过${who}与前方的登记共同游玩$fromNextRound。"
        } else {
            "${who}不再允许后方的登记越过$fromNextRound。"
        },
        shows = { _, now -> ids.all { id -> managementFindRegistration(now, id)?.second?.allowsPassing == enabled } }
    ) { api, queue ->
        val (machine, current) = managementFindRegistration(queue, registration.registrationId)
            ?: throw ManagementApiException(409, MANAGEMENT_QUEUE_CHANGED_REASON)
        api.queueAction(
            profileId = null,
            operation = "SET_ALLOWS_PASSING",
            queueId = queue.queueId,
            registration = current,
            machine = machine,
            machineConfigurationRevision = queue.machineConfigurationRevision,
            allowsPassing = enabled
        )
    }
}

/**
 * A terminal action of a chain: [request] with its machine as [queue] has it, so that the expected
 * positions and the queue's revision are those of the queue the command is decided on.
 */
internal fun managementTerminalStep(
    request: ManagementTerminalActionRequest,
    change: String,
    shows: ((before: ManagementOverview, now: ManagementOverview) -> Boolean)?
): ManagementChainStep = ManagementChainStep(
    change = change,
    success = managementQueueActionSuccess(request),
    shows = shows
) { api, queue ->
    val machine = queue.machines.firstOrNull { it.id == request.machine.id }
        ?: throw ManagementApiException(409, MANAGEMENT_QUEUE_CHANGED_REASON)
    api.terminalQueueAction(queue, request.copy(machine = machine))
}

/**
 * The green banner's title for [request]: the title the terminal's own banner gives the same
 * operation (对象 + 已 + 结果, copy consistency 2026-12-21), naming machines by their full name as
 * the banner's detail does (左侧·机台 A, not 机台 A). A transfer names where it went, as the
 * terminal's own banner after a transfer (登记已转至 右侧·机台 B), with the machine, since the
 * position the registrations take is known only once the terminal has carried it out. Creating
 * a registration and the timers keep their sentences, which the terminal has no banner for.
 */
/** The reason 清空全部登记 sends with REMOVE_REGISTRATIONS; the server names the command after it. */
internal const val MANAGEMENT_CLEAR_MACHINE_REASON = "管理端清空本机全部登记"

internal fun managementQueueActionSuccess(request: ManagementTerminalActionRequest): String = when (request.action) {
    ManagementQueueAction.ADD_TEMPORARY_REGISTRATION,
    ManagementQueueAction.ADD_PROFILE_REGISTRATION -> "已加入排队"
    ManagementQueueAction.TRANSFER_REGISTRATIONS -> request.targetMachine?.let { target ->
        (if (request.registrationIds.size > 1) "多份登记已转至 " else "登记已转至 ") + "${target.name}。"
    } ?: "登记已转至其他机台"
    ManagementQueueAction.FINISH_ROUND -> "本轮已结束，下一轮已开始"
    ManagementQueueAction.END_ROUND_ONLY -> "本轮已结束"
    ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT -> "本轮登记已移除"
    ManagementQueueAction.ENTER_PLAYING_POSITION -> "登记已进入游玩位置"
    // Named as the machine menu's buttons 重新开始游玩计时／待签到计时／全部计时 (copy consistency 2026-12-21).
    ManagementQueueAction.RESTART_PLAYING_TIMER -> "游玩计时已重新开始"
    ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS -> "待签到计时已重新开始"
    ManagementQueueAction.RESTART_MACHINE_TIMERS -> "全部计时已重新开始"
    ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT -> "登记已撤回至等待顺序"
    ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> "登记已补入至游玩位置"
    ManagementQueueAction.ADVANCE_TO_WAITING_POSITION -> "游玩轮次已补记"
    ManagementQueueAction.DEFER_ONE_ROUND -> "登记将暂缓一次"
    ManagementQueueAction.CANCEL_DEFER_ONE_ROUND -> "登记已取消暂缓一次"
    ManagementQueueAction.SKIP_ONE_TURN -> "登记将轮空一次"
    ManagementQueueAction.CANCEL_SKIP_ONE_TURN -> "登记已取消轮空一次"
    ManagementQueueAction.TEMPORARILY_LEAVE -> "登记已设为暂时离开"
    ManagementQueueAction.CANCEL_TEMPORARY_LEAVE -> "登记已取消暂时离开"
    ManagementQueueAction.CHANGE_PREFERENCE,
    ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING -> "游玩偏好已更改"
    ManagementQueueAction.CREATE_FIXED_PAIR,
    ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION -> "固定组合已建立"
    ManagementQueueAction.RELEASE_FIXED_PAIR -> "固定组合已解除"
    ManagementQueueAction.MARK_NO_SHOW -> when (request.noShowResolution) {
        NO_SHOW_DEFER, NO_SHOW_DEFER_GROUP -> "未到场，登记将暂缓一次"
        NO_SHOW_MOVE_TO_TAIL -> "未到场，登记已移至队尾"
        NO_SHOW_REMOVE -> "未到场，登记已移除"
        else -> "已记录未到场"
    }
    ManagementQueueAction.CHECK_IN -> "线上登记已签到"
    ManagementQueueAction.REMOVE_REGISTRATIONS ->
        if (request.reason == MANAGEMENT_CLEAR_MACHINE_REASON) "${request.machine.name} 的全部登记已移除" else "登记已移除"
    ManagementQueueAction.MOVE_WAITING_POSITION,
    ManagementQueueAction.REPLACE_WAITING_POSITIONS,
    ManagementQueueAction.REPLACE_REGISTRATION_ORDER -> "等待顺序已调整"
    ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS -> "临时登记已批量创建"
    else -> managementQueueActionDetail(request.action, request.machine.id)
}

/** Whether [registrationId] is in [overview] with [check] true. */
internal fun managementRegistrationShows(
    overview: ManagementOverview,
    registrationId: String,
    check: (ManagementRegistration) -> Boolean
): Boolean = managementFindRegistration(overview, registrationId)?.second?.let(check) == true

/** What a fixed pair keeps of its postponement when it is released (player app). */
private fun fixedPairRetention(registration: ManagementRegistration): String = when {
    registration.deferredOnce -> "两份登记的暂缓一次不会因解除固定组合而取消。"
    registration.skipsOneTurn -> "两份登记的轮空一次不会因解除固定组合而取消。"
    registration.temporarilyAway ->
        "两份登记的暂时离开不会因解除固定组合而取消。共同轮空的次数计入两份登记，此前的轮空次数各自保留。"
    else -> ""
}

// 转至 -----------------------------------------------------------------------------------------------

/** 选择要转至的机台: every other machine, grey with its reason where it cannot take them. */
@Composable
internal fun ManagementTransferChoices(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    onSelect: (ManagementMachine) -> Unit,
    onBack: () -> Unit
) {
    SheetTitle("选择要转至的机台", OperationIcon.TRANSFER)
    RowGroup(top = 14.dp) {
        scope.otherMachines(machine).forEachIndexed { index, target ->
            if (index > 0) RowDivider()
            val reason = managementTransferTargetReason(target, registrations)
            ManagementQueueChoiceRow(
                target.name,
                reason.ifEmpty { if (target.registrationCount == 0) "当前没有登记。" else managementMachineSummary(target) },
                enabled = reason.isEmpty()
            ) { onSelect(target) }
        }
    }
    SheetTextButton("返回", onBack)
}

/** 转至 X？ for one registration (the player app's) or for a whole position (the old management app's). */
@Composable
internal fun ManagementTransferConfirm(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    target: ManagementMachine,
    bannerSubject: String,
    onBack: () -> Unit
) {
    val reason = managementTransferTargetReason(target, registrations)
    val single = registrations.singleOrNull()
    SheetTitle("转至 ${target.name}？", OperationIcon.TRANSFER)
    if (single != null) {
        SheetText("“${single.displayId}”的登记将从 ${machine.name} 转至 ${target.name} 的队尾。")
        if (single.fixedPair) {
            SheetText("这份登记属于固定组合。只将其中一份转至 ${target.name} 会解除固定组合；转入的登记和留在原机台的登记，本次游玩偏好都将改为“允许他人加入”。")
        }
        if (target.capacity == 1) {
            SheetText("${target.name} 仅能容纳一人游玩。转入后，这份登记会使用“单人游玩”；玩家资料中的默认游玩偏好不会改变。之后转回支持共同游玩的机台时，这份登记仍会保持“单人游玩”；需要时，请手动更改本次游玩偏好。")
        }
    } else {
        // A whole position, in the terminal's words (copy consistency 2026-12-21).
        SheetText(
            registrations.joinToString("、") { "“${it.displayId}”" } +
                "的登记将一起从 ${machine.name} 转至 ${target.name} 的队尾。"
        )
        if (target.capacity == 1) {
            SheetText("${target.name} 仅能容纳一人游玩。转入后，这些登记会分别使用“单人游玩”；玩家资料中的默认游玩偏好不会改变。之后转回支持共同游玩的机台时，这些登记仍会保持“单人游玩”；需要时，请手动更改本次游玩偏好。")
        }
        when {
            registrations.any { it.temporarilyAway } -> SheetText(
                "暂时离开状态和已轮空 ${registrations.filter { it.temporarilyAway }.maxOf { it.temporaryAwaySkippedTurns }} 次会保留；转入后仍需手动取消。"
            )
            registrations.any { it.skipsOneTurn } -> SheetText("这些登记转入后已在队尾，不再轮空。")
            registrations.any { it.deferredOnce } -> SheetText("这些登记转入后不再暂缓。")
        }
    }
    val pairedName = scope.pairedMachineName(machine)
    if (pairedName != null) {
        pairedMachineTransferNotice(
            registrations.filter { it.alsoQueuesAtPairedMachine }.map { it.displayId },
            machine.name,
            pairedName,
            target.id == machine.pairedMachineId,
            target.name
        )?.let { SheetText(it) }
    }
    if (single != null) {
        val skipped = single.temporaryAwaySkippedTurns
        when {
            single.temporarilyAway -> SheetText(
                if (single.fixedPair) "两份登记仍为暂时离开。共同轮空的次数计入两份登记，此前的轮空次数各自保留。返回后，请手动取消暂时离开。"
                else "暂时离开状态和已轮空 $skipped 次会保留；转入后仍需手动取消。"
            )
            single.skipsOneTurn -> SheetText(
                if (single.fixedPair) "转入的登记已在队尾，不再轮空；留在原机台的登记仍将轮空一次。" else "这份登记转入后已在队尾，不再轮空。"
            )
            single.deferredOnce -> SheetText(
                if (single.fixedPair) "转入的登记不再暂缓；留在原机台的登记仍将暂缓一次。" else "这份登记转入后不再暂缓。"
            )
        }
    }
    SheetNotice(
        "原来的排队位置不会保留。如果转回 ${machine.name}，登记将排在队尾。转入后，等待位置会按照 ${target.name} 的等待顺序和游玩偏好重新划分。"
    )
    if (reason.isNotEmpty()) SheetNotice(reason, danger = true)
    SheetPrimary("确认转至 ${target.name}", enabled = reason.isEmpty(), icon = OperationIcon.TRANSFER, onClick = {
        scope.send(
            ManagementTerminalActionRequest(
                action = ManagementQueueAction.TRANSFER_REGISTRATIONS,
                machine = machine,
                registrationIds = registrations.map { it.registrationId },
                targetMachine = target,
                reason = if (single != null) "管理端将登记转至其他机台" else "管理端将等待位置转至其他机台"
            ),
            "转至 ${target.name}",
            bannerSubject
        )
    })
    SheetTextButton("返回", onBack)
}

// 未到场 ---------------------------------------------------------------------------------------------

private const val NO_SHOW_DEFER = "DEFER_ONE_ROUND"
private const val NO_SHOW_DEFER_GROUP = "DEFER_GROUP_ONE_ROUND"
private const val NO_SHOW_MOVE_TO_TAIL = "MOVE_TO_TAIL"
private const val NO_SHOW_REMOVE = "REMOVE"

/** 这名玩家未到场 / 这组玩家未到场: the three ways as cards, as the terminal's. */
@Composable
internal fun ManagementNoShowChoices(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    playing: Boolean,
    onSelect: (String) -> Unit,
    onCancel: () -> Unit
) {
    val group = registrations.size > 1
    val removalOnly = registrations.any { it.onlineRegistrationNotPlayed }
    // Settling a no-show by deferring defers the whole fixed pair, as the engine checks it.
    val deferUsed = managementDeferOneRoundUsed(registrations, scope.allRegistrations)
    val allowDefer = scope.overview.terminalPolicy.allowDeferOneRound
    val label = managementPositionName(machine, null)
    val fixedPair = group && registrations.size == 2 && registrations.all { it.fixedPair }
    // The terminal's titles: 记录这名玩家未到场 for one registration (the count opens the text), 记录这组玩家未到场 for a group.
    val occurrence = (registrations.singleOrNull()?.noShowCount ?: 0) + 1
    val anyPreviousNoShow = registrations.any { it.noShowCount > 0 }
    SheetTitle(if (group) "记录这组玩家未到场" else "记录这名玩家未到场", OperationIcon.NO_SHOW)
    if (playing) {
        NoticeBox(
            null,
            if (group) {
                "处理后，两份登记都将离开$label。该位置将保持空缺，请核对现场情况后手动开始下一轮。"
            } else {
                "处理后，这份登记将离开$label。如果游玩位置空出，请核对现场情况后手动开始下一轮。"
            },
            NoticeTone.INFO,
            top = 10.dp
        )
    }
    SheetText(
        (if (group) "" else "这是这名玩家第 $occurrence 次未到场。") + when {
            group && removalOnly -> "组内有已完成签到、尚未游玩的线上登记。$ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY" +
                if (fixedPair) "需要保留另一份登记时，请先解除固定组合，再分别对两份登记记录未到场。"
                else "需要保留另一份登记时，请分别对两份登记记录未到场。"
            removalOnly -> "这份线上登记已完成签到，尚未游玩。$ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY"
            group && deferUsed -> "组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。请根据玩家是否仍会回来，选择整组移至队尾或移除整组登记。"
            deferUsed -> "这份登记已暂缓过一次，游玩一轮之后才能再次暂缓。请根据玩家是否仍会回来，选择移至队尾或移除登记。"
            group && !anyPreviousNoShow -> "以下操作会同时作用于组内全部登记。请根据玩家是否仍会回来选择处理方式。"
            group && !allowDefer -> "这组玩家中，至少一人已有未到场记录。系统规则不允许暂缓一次，请选择整组移至队尾或移除整组登记。"
            group -> "这组玩家中，至少一人已有未到场记录。确认仍会回来时可以暂缓一次或移至队尾，否则建议移除整组登记。"
            occurrence == 1 -> "请根据玩家是否仍会回来，选择暂缓一次、移至队尾或移除登记。"
            !allowDefer -> "系统规则不允许暂缓一次，请选择移至队尾或移除登记。"
            else -> "确认玩家仍会回来时可以暂缓一次或移至队尾，否则建议移除登记。"
        }
    )
    if (registrations.any { it.alsoQueuesAtPairedMachine }) SheetNotice(PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE)
    val players = if (group) "这组玩家" else "玩家"
    val registrationWord = if (group) "这组登记" else "这份登记"
    val whole = if (group) "整组" else ""
    ManagementQueueChoiceCard(
        title = if (group) "整组暂缓一次" else "暂缓一次",
        summary = "${whole}跳过一次游玩机会",
        facts = listOf(
            "适用" to "${players}暂时不在现场，预计很快回来。",
            "处理后" to if (playing) {
                "${whole}离开$label 并回到队首，跳过本次机会。"
            } else {
                "${whole}跳过本次机会，${registrationWord}的等待顺序不变。"
            },
            "之后" to "跳过一次后自动解除。游玩一轮之前，${registrationWord}不能再次暂缓。"
        ),
        reason = when {
            removalOnly -> ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
            deferUsed -> if (group) "组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。" else DEFER_ONE_ROUND_USED_REASON
            !allowDefer -> "系统规则不允许暂缓一次。"
            else -> ""
        }
    ) { onSelect(if (group) NO_SHOW_DEFER_GROUP else NO_SHOW_DEFER) }
    ManagementQueueChoiceCard(
        title = if (group) "整组移至队尾" else "移至队尾",
        summary = "保留登记，${whole}移至队尾",
        facts = listOf(
            // As the terminal (noShowMoveToTailFits): the first time, also a player not known to come back.
            "适用" to noShowMoveToTailFits(players, repeated = anyPreviousNoShow),
            "处理后" to if (playing) "${whole}离开$label 并移至队尾。" else "${registrationWord}移至队尾。",
            "之后" to "按正常轮换再次轮到，不需要再操作。"
        ),
        reason = if (removalOnly) ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE else ""
    ) { onSelect(NO_SHOW_MOVE_TO_TAIL) }
    ManagementQueueChoiceCard(
        title = if (group) "移除整组登记" else "移除登记",
        summary = "${whole}从队列中移除",
        facts = listOf(
            // The first time only a player surely gone; later (or when removing is the only choice) also one not known to come back.
            "适用" to noShowRemoveFits(players, broad = anyPreviousNoShow || removalOnly),
            "处理后" to "从队列中移除${registrationWord}。",
            "之后" to "玩家如需继续游玩，须重新加入排队。"
        ),
        reason = "",
        destructive = true,
        titleIcon = OperationIcon.REMOVE_REGISTRATION
    ) { onSelect(NO_SHOW_REMOVE) }
    SheetTextButton("取消", onCancel)
}

/** 暂缓一次？ / 移至队尾？ / 移除这份登记？ of a no-show (the terminal's sentences). */
@Composable
internal fun ManagementNoShowConfirm(
    scope: ManagementQueueSheetScope,
    machine: ManagementMachine,
    registrations: List<ManagementRegistration>,
    playing: Boolean,
    resolution: String,
    bannerSubject: String,
    onBack: () -> Unit
) {
    val group = registrations.size > 1
    val subject = managementQuotedNames(registrations)
    val label = managementPositionName(machine, null)
    val isDefer = resolution == NO_SHOW_DEFER || resolution == NO_SHOW_DEFER_GROUP
    val remove = resolution == NO_SHOW_REMOVE
    val actionLabel = when {
        isDefer -> if (group) "整组暂缓一次" else "暂缓一次"
        resolution == NO_SHOW_MOVE_TO_TAIL -> if (group) "整组移至队尾" else "移至队尾"
        else -> if (group) "移除这组登记" else "移除这份登记"
    }
    SheetTitle("$actionLabel？", if (remove) OperationIcon.REMOVE_REGISTRATION else null)
    SheetText(
        when {
            playing && isDefer ->
                "${subject}的登记将离开$label，回到队首，未到场记录将增加一次。登记不会立即重新进入游玩位置，跳过这次游玩机会后会自动解除暂缓。"
            playing && resolution == NO_SHOW_MOVE_TO_TAIL ->
                "${subject}的登记将离开$label 并移至队尾，未到场记录将增加一次。如果游玩位置空出，需要手动开始下一轮。"
            playing -> "${subject}的登记将从队列中移除，并记为未到场。如果游玩位置空出，需要手动开始下一轮。"
            isDefer -> "${subject}的未到场记录将增加一次，登记的等待顺序不变。系统跳过这次游玩机会后会自动解除暂缓。"
            resolution == NO_SHOW_MOVE_TO_TAIL -> "${subject}的登记将移至队尾，未到场记录将增加一次。"
            else -> "${subject}的登记将从队列中移除，并记为未到场。"
        }
    )
    SheetPrimary(
        if (remove) "确认移除" else "确认$actionLabel",
        danger = remove,
        icon = if (remove) OperationIcon.REMOVE_REGISTRATION else null,
        onClick = {
            scope.send(
                ManagementTerminalActionRequest(
                    action = ManagementQueueAction.MARK_NO_SHOW,
                    machine = machine,
                    registrationIds = registrations.map { it.registrationId },
                    noShowResolution = resolution,
                    startNextWhenPlayingBecomesEmpty = !playing,
                    reason = "管理端处理未到场"
                ),
                "记录未到场",
                bannerSubject
            )
        }
    )
    SheetTextButton("返回", onBack)
}
