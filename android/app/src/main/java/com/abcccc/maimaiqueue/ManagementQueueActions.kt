package com.abcccc.maimaiqueue

/**
 * Management actions mirror the public queue controls of the on-site terminal.
 * Website and QQ Bot operations deliberately do not use this protocol.
 */
internal enum class ManagementQueueAction {
    ADD_TEMPORARY_REGISTRATION,
    ADD_PROFILE_REGISTRATION,
    FINISH_ROUND,
    END_ROUND_ONLY,
    REMOVE_CURRENT_ROUND_AND_START_NEXT,
    ENTER_PLAYING_POSITION,
    RESTART_PLAYING_TIMER,
    RESTART_PENDING_CHECK_IN_TIMERS,
    RESTART_MACHINE_TIMERS,
    RETURN_PLAYING_TO_WAITING_FRONT,
    MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
    ADVANCE_TO_WAITING_POSITION,
    DEFER_ONE_ROUND,
    CANCEL_DEFER_ONE_ROUND,
    SKIP_ONE_TURN,
    CANCEL_SKIP_ONE_TURN,
    TEMPORARILY_LEAVE,
    CANCEL_TEMPORARY_LEAVE,
    CHANGE_PREFERENCE,
    CREATE_FIXED_PAIR,
    CREATE_FIXED_PAIR_WITH_REGISTRATION,
    RELEASE_FIXED_PAIR,
    RENAME_REGISTRATION,
    CLAIM_WITH_PLAYER_PROFILE,
    MARK_NO_SHOW,
    CHECK_IN,
    REMOVE_REGISTRATIONS,
    MOVE_WAITING_POSITION,
    REPLACE_WAITING_POSITIONS,
    REPLACE_REGISTRATION_ORDER,
    TRANSFER_REGISTRATIONS,
    SET_PAIRED_MACHINE_QUEUEING,
    /** 批量创建临时登记: [ManagementQueueActionCommand.count] temporary registrations at once. */
    BATCH_CREATE_TEMPORARY_REGISTRATIONS;

    /** Actions on the whole machine: the server refuses registration IDs for these. */
    val machineOnly: Boolean
        get() = this in MANAGEMENT_MACHINE_ONLY_ACTIONS
}

internal val MANAGEMENT_MACHINE_ONLY_ACTIONS = setOf(
    ManagementQueueAction.FINISH_ROUND,
    ManagementQueueAction.END_ROUND_ONLY,
    ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT,
    ManagementQueueAction.ENTER_PLAYING_POSITION,
    ManagementQueueAction.RESTART_PLAYING_TIMER,
    ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS,
    ManagementQueueAction.RESTART_MACHINE_TIMERS
)

internal data class ManagementQueueActionCommand(
    override val commandId: String,
    override val operationClient: String? = null,
    val createdAtMillis: Long,
    val queueId: String,
    val queueRevision: Long,
    val machineConfigurationRevision: Long,
    val expectedPolicyRevision: Long? = null,
    val action: ManagementQueueAction,
    val machineId: String,
    val machineStableId: String,
    val expectedPlayingRegistrationIds: List<String>,
    val expectedWaitingPositionRegistrationIds: List<List<String>>,
    val registrationIds: List<String> = emptyList(),
    val profileId: String? = null,
    val friendProfileId: String? = null,
    val displayId: String? = null,
    val preference: PlayPreference? = null,
    val targetMachineId: String? = null,
    val targetMachineStableId: String? = null,
    val sourcePositionIndex: Int? = null,
    val destinationPositionIndex: Int? = null,
    val desiredWaitingPositionRegistrationIds: List<List<String>>? = null,
    val desiredRegistrationOrder: List<String>? = null,
    val noShowResolution: NoShowResolution? = null,
    val startNextWhenPlayingBecomesEmpty: Boolean = true,
    val advanceWhenPlayingEmpty: Boolean = false,
    val reason: String? = null,
    /**
     * For [ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING] the state asked for; for a new
     * profile registration the answer of a profile that asks every time. Null when absent.
     */
    val alsoQueuesAtPairedMachine: Boolean? = null,
    /** For [ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS]: how many to create. */
    val count: Int? = null
) : RemoteTerminalCommand, ManagementSourcedCommand

internal sealed interface ManagementQueueActionDecision {
    data class Apply(
        val state: RemoteQueueExecutionState,
        val detail: String,
        val changedMachineIds: Set<String>,
        val action: QueueAction,
        val updatedProfile: PlayerProfile? = null,
        /** The terminal's 操作日志 title (U83): 对象 + 已 + 结果, as the terminal's own entries. */
        val logTitle: String = "队列已更新"
    ) : ManagementQueueActionDecision

    data class AlreadyApplied(val detail: String) : ManagementQueueActionDecision
    data class Reject(val detail: String) : ManagementQueueActionDecision
}

internal fun decideManagementQueueAction(
    command: ManagementQueueActionCommand,
    state: RemoteQueueExecutionState,
    appliedAtMillis: Long = System.currentTimeMillis(),
    appliedCommandIds: Set<String> = emptySet(),
    /** The names of a batch, as the terminal's 批量创建登记 makes them. */
    temporaryName: () -> String = ::randomChinesePlayerId,
    /** Who asked: the management app, or a player through PLAYER_QUEUE_ACTION (decidePlayerQueueAction). */
    origin: QueueActionOrigin = QueueActionOrigin.MANAGEMENT_APP,
    presence: PresenceRules = PresenceRules.NONE
): ManagementQueueActionDecision {
    fun reject(detail: String) = ManagementQueueActionDecision.Reject(detail)
    if (command.commandId in appliedCommandIds) {
        return ManagementQueueActionDecision.AlreadyApplied(
            "这项管理端队列操作已经由现场终端执行。"
        )
    }
    if (command.queueId != state.queueId) {
        return reject("现场已开始新的队列，请刷新管理端后再操作。")
    }
    if (command.machineConfigurationRevision != state.machineConfigurationRevision) {
        return reject("机台配置已经更新，请刷新管理端后再操作。")
    }
    if (
        command.expectedPolicyRevision != null &&
        command.expectedPolicyRevision != state.managementPolicyRevision
    ) {
        return reject("由管理端接管的设置已经更新，请刷新管理端后再操作。")
    }
    if (state.machineStableIds[command.machineId] != command.machineStableId) {
        return reject("目标机台已经变化，请刷新管理端后再操作。")
    }
    if (
        command.targetMachineId != null &&
        state.machineStableIds[command.targetMachineId] != command.targetMachineStableId
    ) {
        return reject("要转入的机台已经变化，请刷新管理端后再操作。")
    }
    val queue = state.queues[command.machineId] ?: return reject("目标机台不存在。")
    fun publicId(registration: Registration): String =
        publicRegistrationId(state.queueId, registration.key)

    val currentPlayingIds = queue.playing.map(::publicId)
    // The positions as the snapshot publishes them, which are those of the home screen: what the
    // management app shows and the server compares with. They are not always the real grouping
    // (a deferred registration is shown where it will next play, a pending online registration
    // as if it checks in); compared with that, every command on such a machine was refused as
    // “现场队列位置已经变化” (found 2026-11-27).
    val shownWaitingPositionKeys = queue.shownWaitingPositionKeys()
    val currentWaitingPositionIds = shownWaitingPositionKeys.map { position ->
        position.map { publicRegistrationId(state.queueId, it) }
    }
    if (
        currentPlayingIds != command.expectedPlayingRegistrationIds ||
        currentWaitingPositionIds != command.expectedWaitingPositionRegistrationIds
    ) {
        return reject("现场队列位置已经变化，请刷新管理端后再操作。")
    }

    val registrationsById = queue.allRegistrations.associateBy(::publicId)
    fun selectedRegistrations(required: Boolean = true): List<Registration>? {
        if (command.registrationIds.distinct().size != command.registrationIds.size) return null
        val selected = command.registrationIds.mapNotNull(registrationsById::get)
        return selected.takeIf { it.size == command.registrationIds.size && (!required || it.isNotEmpty()) }
    }

    fun resolveProfilePreference(profile: PlayerProfile): PlayPreference? =
        if (state.machineCapacity(command.machineId) == 1) {
            PlayPreference.SOLO
        } else {
            when (profile.defaultPreference) {
                ProfilePlayPreference.ASK_EVERY_TIME -> command.preference
                ProfilePlayPreference.SOLO -> PlayPreference.SOLO
                ProfilePlayPreference.OPEN_TO_JOIN -> PlayPreference.OPEN_TO_JOIN
            }
        }

    var addedRegistrationCount = 0
    var profileUsed: PlayerProfile? = null
    val queueAction: QueueAction = when (command.action) {
        ManagementQueueAction.ADD_TEMPORARY_REGISTRATION -> {
            if (!state.acceptingNewRegistrations) return reject("现场当前未使用登记排队。")
            val displayId = command.displayId?.trim()?.takeIf { it.isNotEmpty() }
                ?: return reject("请输入登记昵称。")
            val preference = if (state.machineCapacity(command.machineId) == 1) {
                PlayPreference.SOLO
            } else {
                command.preference ?: return reject("请选择本次游玩偏好。")
            }
            addedRegistrationCount = 1
            QueueAction.AddRegistrations(
                command.machineId,
                listOf(
                    Registration(
                        key = state.nextRegistrationKey,
                        displayId = displayId,
                        preference = preference,
                        createdAtMillis = appliedAtMillis,
                        originatingCommandId = command.commandId
                    )
                ),
                RegistrationPlacement.ADVANCE_IF_UNAMBIGUOUS
            )
        }

        ManagementQueueAction.ADD_PROFILE_REGISTRATION -> {
            if (!state.acceptingNewRegistrations) return reject("现场当前未使用登记排队。")
            val profile = command.profileId?.let { profileId ->
                state.playerProfiles.firstOrNull { it.id == profileId }
            } ?: return reject("玩家资料已不存在。")
            val preference = resolveProfilePreference(profile)
                ?: return reject("请选择本次游玩偏好。")
            val queuesAtPairedMachine = state.resolvePairedMachineQueueing(
                machineId = command.machineId,
                requested = command.alsoQueuesAtPairedMachine
            ) ?: return reject("一对机台的设置已经变化，请重新确认后再创建。")
            profileUsed = profile
            addedRegistrationCount = 1
            QueueAction.AddRegistrations(
                command.machineId,
                listOf(
                    Registration(
                        key = state.nextRegistrationKey,
                        displayId = profile.nickname,
                        preference = preference,
                        isTemporary = false,
                        createdAtMillis = appliedAtMillis,
                        gender = profile.gender,
                        playerProfileId = profile.id,
                        alsoQueuesAtPairedMachine = queuesAtPairedMachine,
                        originatingCommandId = command.commandId
                    )
                ),
                RegistrationPlacement.ADVANCE_IF_UNAMBIGUOUS
            )
        }

        ManagementQueueAction.FINISH_ROUND -> QueueAction.FinishRound(command.machineId)
        ManagementQueueAction.END_ROUND_ONLY -> QueueAction.EndRoundOnly(command.machineId)
        ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT ->
            QueueAction.RemoveCurrentRoundAndStartNext(command.machineId)
        ManagementQueueAction.ENTER_PLAYING_POSITION ->
            QueueAction.EnterPlayingPosition(command.machineId)
        ManagementQueueAction.RESTART_PLAYING_TIMER ->
            QueueAction.RestartPlayingTimer(command.machineId)
        ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS ->
            QueueAction.RestartPendingCheckInTimers(command.machineId)
        ManagementQueueAction.RESTART_MACHINE_TIMERS ->
            QueueAction.RestartMachineTimers(command.machineId)

        ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT -> {
            val selected = selectedRegistrations() ?: return reject("游玩位置已经变化，请刷新管理端后再操作。")
            QueueAction.ReturnPlayingToWaitingFront(
                command.machineId,
                selected.mapTo(mutableSetOf(), Registration::key)
            )
        }

        ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份等待登记。")
            QueueAction.MoveWaitingRegistrationIntoCurrentRound(command.machineId, registration.key)
        }

        ManagementQueueAction.ADVANCE_TO_WAITING_POSITION -> {
            val selected = selectedRegistrations() ?: return reject("等待位置已经变化，请刷新管理端后再操作。")
            QueueAction.AdvanceToWaitingPosition(
                command.machineId,
                selected.mapTo(mutableSetOf(), Registration::key)
            )
        }

        ManagementQueueAction.DEFER_ONE_ROUND -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            if (queue.playing.any { it.key == registration.key }) {
                return reject("处于游玩位置的登记不能暂缓一次，请先撤回至等待顺序。")
            }
            QueueAction.DeferOneRound(command.machineId, registration.key)
        }

        ManagementQueueAction.CANCEL_DEFER_ONE_ROUND -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            QueueAction.CancelDeferOneRound(command.machineId, registration.key)
        }

        ManagementQueueAction.SKIP_ONE_TURN -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            if (queue.playing.any { it.key == registration.key }) {
                return reject("处于游玩位置的登记不能轮空一次，请先撤回至等待顺序。")
            }
            QueueAction.SkipOneTurn(command.machineId, registration.key)
        }

        ManagementQueueAction.CANCEL_SKIP_ONE_TURN -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            QueueAction.CancelSkipOneTurn(command.machineId, registration.key)
        }

        ManagementQueueAction.TEMPORARILY_LEAVE -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            if (queue.playing.any { it.key == registration.key }) {
                return reject("处于游玩位置的登记不能暂时离开，请先撤回至等待顺序。")
            }
            QueueAction.TemporarilyLeave(command.machineId, registration.key)
        }

        ManagementQueueAction.CANCEL_TEMPORARY_LEAVE -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            QueueAction.CancelTemporaryLeave(command.machineId, registration.key)
        }

        ManagementQueueAction.CHANGE_PREFERENCE -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            QueueAction.ChangePreference(
                command.machineId,
                registration.key,
                command.preference ?: return reject("请选择本次游玩偏好。")
            )
        }

        ManagementQueueAction.CREATE_FIXED_PAIR -> {
            val selected = selectedRegistrations()
                ?.takeIf { it.size == 2 } ?: return reject("请选择两份等待登记。")
            QueueAction.CreateFixedPair(
                command.machineId,
                selected[0].key,
                selected[1].key,
                advanceWhenPlayingEmpty = command.advanceWhenPlayingEmpty
            )
        }

        ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION -> {
            if (!state.acceptingNewRegistrations) return reject("现场当前未使用登记排队。")
            val target = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择要组成固定组合的登记。")
            val friendProfile = command.friendProfileId?.let { profileId ->
                state.playerProfiles.firstOrNull { it.id == profileId }
                    ?: return reject("朋友的玩家资料已不存在。")
            }
            val friendDisplayId = friendProfile?.nickname
                ?: command.displayId?.trim()?.takeIf { it.isNotEmpty() }
                ?: return reject("请输入朋友的登记昵称。")
            val friendPreference = if (state.machineCapacity(command.machineId) == 1) {
                PlayPreference.SOLO
            } else if (friendProfile != null) {
                resolveProfilePreference(friendProfile)
                    ?: return reject("请选择朋友本次的游玩偏好。")
            } else {
                command.preference ?: PlayPreference.SOLO
            }
            profileUsed = friendProfile
            addedRegistrationCount = 1
            QueueAction.CreateFixedPairWithRegistration(
                command.machineId,
                target.key,
                Registration(
                    key = state.nextRegistrationKey,
                    displayId = friendDisplayId,
                    preference = friendPreference,
                    isTemporary = friendProfile == null,
                    createdAtMillis = appliedAtMillis,
                    gender = friendProfile?.gender,
                    playerProfileId = friendProfile?.id,
                    originatingCommandId = command.commandId
                ),
                advanceWhenPlayingEmpty = command.advanceWhenPlayingEmpty
            )
        }

        ManagementQueueAction.RELEASE_FIXED_PAIR -> {
            val selected = selectedRegistrations()
                ?.takeIf { it.size == 2 } ?: return reject("固定组合位置已经变化。")
            val first = selected.first()
            if (first.fixedPartnerKey !in selected.map(Registration::key)) {
                return reject("所选位置已不是固定组合。")
            }
            QueueAction.ChangePreference(
                command.machineId,
                first.key,
                PlayPreference.OPEN_TO_JOIN
            )
        }

        ManagementQueueAction.RENAME_REGISTRATION -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            val displayId = command.displayId?.trim()?.takeIf { it.isNotEmpty() }
                ?: return reject("请输入新的登记昵称。")
            QueueAction.RenameRegistration(command.machineId, registration.key, displayId)
        }

        ManagementQueueAction.CLAIM_WITH_PLAYER_PROFILE -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份临时登记。")
            val profile = command.profileId?.let { profileId ->
                state.playerProfiles.firstOrNull { it.id == profileId }
            } ?: return reject("玩家资料已不存在。")
            profileUsed = profile
            QueueAction.ClaimWithPlayerProfile(
                command.machineId,
                registration.key,
                profile.id,
                profile.nickname,
                profile.gender,
                preferenceOverride = command.preference
            )
        }

        ManagementQueueAction.MARK_NO_SHOW -> {
            val selected = selectedRegistrations() ?: return reject("所选位置已经变化。")
            QueueAction.MarkNoShow(
                command.machineId,
                selected.mapTo(mutableSetOf(), Registration::key),
                command.noShowResolution ?: return reject("请选择未到场处理方式。"),
                command.startNextWhenPlayingBecomesEmpty
            )
        }

        ManagementQueueAction.CHECK_IN -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份线上登记。")
            QueueAction.CheckIn(command.machineId, registration.key)
        }

        ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING -> {
            val registration = selectedRegistrations()?.singleOrNull()
                ?: return reject("请选择一份登记。")
            val enabled = command.alsoQueuesAtPairedMachine
                ?: return reject("未能确定是否允许系统在两台机台之间安排登记，请重新操作。")
            if (registration.alsoQueuesAtPairedMachine == enabled) {
                return ManagementQueueActionDecision.AlreadyApplied(
                    if (enabled) "这份登记已经允许系统在两台机台之间安排。" else "这份登记当前未允许系统在两台机台之间安排。"
                )
            }
            if (enabled) {
                if (state.machinePartners[command.machineId] == null) {
                    return reject("系统规则不允许自动在两台机台之间安排登记。")
                }
                if (registration.fixedPartnerKey != null) {
                    return reject("固定组合只能在当前机台游玩。")
                }
                if (registration.isTemporary) {
                    return reject("临时登记只能在当前机台游玩。")
                }
            }
            QueueAction.SetPairedMachineQueueing(command.machineId, registration.key, enabled)
        }

        ManagementQueueAction.REMOVE_REGISTRATIONS -> {
            val selected = selectedRegistrations() ?: return reject("所选登记已经变化。")
            QueueAction.RemoveRegistrations(
                command.machineId,
                selected.mapTo(mutableSetOf(), Registration::key)
            )
        }

        ManagementQueueAction.MOVE_WAITING_POSITION -> {
            // The indexes are those of the positions as shown; only that position moves.
            val source = command.sourcePositionIndex ?: return reject("没有指定原等待位置。")
            val destination = command.destinationPositionIndex ?: return reject("没有指定目标等待位置。")
            if (source !in shownWaitingPositionKeys.indices || destination !in shownWaitingPositionKeys.indices) {
                return reject("现场队列位置已经变化，请刷新管理端后再操作。")
            }
            val desired = shownWaitingPositionKeys.toMutableList().apply { add(destination, removeAt(source)) }
            val reordered = queue.withShownPositionsReordered(desired)
                ?: return reject("现场队列位置已经变化，请刷新管理端后再操作。")
            QueueAction.ReplaceOrder(
                command.machineId,
                reordered.allRegistrations,
                shownWaitingPositionKeys[source].toSet()
            )
        }

        ManagementQueueAction.REPLACE_WAITING_POSITIONS -> {
            val desiredPositions = command.desiredWaitingPositionRegistrationIds
                ?: return reject("没有提交新的等待位置顺序。")
            if (
                desiredPositions.map(List<String>::toSet).toSet() !=
                currentWaitingPositionIds.map(List<String>::toSet).toSet() ||
                desiredPositions.any { it.isEmpty() }
            ) {
                return reject("新的等待位置必须完整保留当前每个位置。")
            }
            // Only the positions that were moved change place; the real order of the others,
            // which is not always the order shown, stays as it is.
            val desiredKeys = desiredPositions.map { position ->
                position.map { id ->
                    registrationsById[id]?.key ?: return reject("新的等待位置包含不存在的登记。")
                }
            }
            val reordered = queue.withShownPositionsReordered(desiredKeys)
                ?: return reject("新的等待位置必须完整保留当前每个位置。")
            QueueAction.ReplaceOrder(command.machineId, reordered.allRegistrations)
        }

        ManagementQueueAction.REPLACE_REGISTRATION_ORDER -> {
            val desiredIds = command.desiredRegistrationOrder
                ?: return reject("没有提交新的登记顺序。")
            val currentIds = currentPlayingIds + currentWaitingPositionIds.flatten()
            if (
                desiredIds.take(currentPlayingIds.size) != currentPlayingIds ||
                desiredIds.toSet() != currentIds.toSet() ||
                desiredIds.size != currentIds.size
            ) {
                return reject("新的登记顺序必须保留所有登记，且不能更改游玩位置中的登记。")
            }
            val desiredWaitingKeys = desiredIds.drop(currentPlayingIds.size).map { id ->
                registrationsById[id]?.key ?: return reject("新的登记顺序包含不存在的登记。")
            }
            val reordered = queue.withShownRegistrationOrder(desiredWaitingKeys)
                ?: return reject("新的登记顺序必须保留所有登记，且不能更改游玩位置中的登记。")
            QueueAction.ReplaceOrder(command.machineId, reordered.allRegistrations)
        }

        ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS -> {
            if (!state.acceptingNewRegistrations) return reject("现场当前未使用登记排队。")
            if (state.machineStatuses[command.machineId]?.isOperational == false) {
                return reject("${state.machineLabel(command.machineId)} 已停止使用，暂不能创建登记。")
            }
            val remaining = MANAGEMENT_BATCH_REGISTRATION_LIMIT - queue.registrationCount
            if (remaining <= 0) return reject("当前机台已有 20 份登记，不能继续创建登记。")
            val count = command.count ?: return reject("当前机台最多还可以创建 $remaining 份登记。")
            if (count !in 1..remaining) return reject("当前机台最多还可以创建 $remaining 份登记。")
            val names = batchTemporaryRegistrationNames(
                count = count,
                usedNames = state.queues.values.flatMap { it.allRegistrations }.map { it.displayId },
                generate = temporaryName
            ) ?: return reject("可用的临时登记昵称不足，请减少创建的份数。")
            val preference = if (state.machineCapacity(command.machineId) == 1) {
                PlayPreference.SOLO
            } else {
                PlayPreference.OPEN_TO_JOIN
            }
            addedRegistrationCount = count
            QueueAction.AddRegistrations(
                command.machineId,
                names.mapIndexed { index, name ->
                    Registration(
                        key = state.nextRegistrationKey + index,
                        displayId = name,
                        preference = preference,
                        createdAtMillis = appliedAtMillis,
                        originatingCommandId = command.commandId
                    )
                },
                RegistrationPlacement.ADVANCE_IF_UNAMBIGUOUS
            )
        }

        ManagementQueueAction.TRANSFER_REGISTRATIONS -> {
            val selected = selectedRegistrations() ?: return reject("所选登记已经变化。")
            val targetMachineId = command.targetMachineId ?: return reject("请选择目标机台。")
            QueueAction.TransferRegistrations(
                command.machineId,
                targetMachineId,
                selected.mapTo(mutableSetOf(), Registration::key)
            )
        }
    }

    val executed = state.executeQueueAction(
        action = queueAction,
        origin = origin,
        atMillis = appliedAtMillis,
        presence = presence
    )
    val execution = executed as? QueueActionExecution.Applied ?: return reject(
        when ((executed as? QueueActionExecution.Rejected)?.failure?.code) {
            QueueActionFailureCode.NO_SHOW_REMOVAL_ONLY -> ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY
            QueueActionFailureCode.DEFER_ONE_ROUND_ALREADY_USED -> DEFER_ONE_ROUND_USED_REASON
            QueueActionFailureCode.FIXED_PAIR_WHILE_POSTPONED -> FIXED_PAIR_WHILE_POSTPONED_REASON
            else -> "现场终端未执行这项队列操作，请重新确认。"
        }
    )
    if (execution.state.queues == state.queues) {
        return reject("队列状态已经变化，这项操作没有执行。")
    }
    val changedMachineIds = execution.state.queues.keys.filterTo(mutableSetOf()) { machineId ->
        execution.state.queues[machineId] != state.queues[machineId]
    }
    val updatedProfile = profileUsed?.takeIf {
        (it.lastUsedAtMillis ?: Long.MIN_VALUE) < appliedAtMillis
    }?.recordUsage(
        maxOf(appliedAtMillis, profileUsed!!.updatedAtMillis + 1L),
        // Joining, pairing with a friend and claiming all happen at the machine the command names.
        joinedMachineStableId = state.machineStableIds[command.machineId]
    )
    return ManagementQueueActionDecision.Apply(
        state = state.copy(
            queues = execution.state.queues,
            pairedMachineOrders = execution.state.pairedMachineOrders,
            pairedArrangements = execution.state.pairedArrangements,
            nextRegistrationKey = state.nextRegistrationKey + addedRegistrationCount
        ),
        detail = when (command.action) {
            ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS ->
                "已在 ${state.machineLabel(command.machineId)} 创建 $addedRegistrationCount 份临时登记，并按创建先后排列在队尾。"
            // What the round end did, as the terminal's own banner says it (copy consistency 2026-12-21):
            // the playing position stays empty when nobody can enter.
            ManagementQueueAction.FINISH_ROUND,
            ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT -> {
                val empty = execution.state.queues[command.machineId]?.playing.isNullOrEmpty()
                (if (command.action == ManagementQueueAction.FINISH_ROUND) "本轮已结束" else "本轮玩家的登记已移除") +
                    (if (empty) "，游玩位置 ${command.machineId} 当前为空。" else "，下一轮已开始。")
            }
            // Whose registrations went, as a player's removal from a phone is told at the terminal.
            ManagementQueueAction.REMOVE_REGISTRATIONS -> {
                val removed = state.queues[command.machineId]?.allRegistrations.orEmpty()
                    .filter { registration -> execution.state.queues[command.machineId]?.allRegistrations.orEmpty().none { it.key == registration.key } }
                if (removed.isEmpty()) managementQueueActionDetail(command.action, command.machineId)
                else removed.joinToString("、") { "“${it.displayId}”" } + "的登记已移除。"
            }
            // Who joined and where they stand, as the terminal's own banner after joining says it.
            ManagementQueueAction.ADD_TEMPORARY_REGISTRATION,
            ManagementQueueAction.ADD_PROFILE_REGISTRATION -> {
                val queue = execution.state.queues[command.machineId]
                val added = queue?.allRegistrations?.firstOrNull { it.key == state.nextRegistrationKey }
                val label = state.machineLabel(command.machineId)
                when {
                    added == null -> managementQueueActionDetail(command.action, command.machineId)
                    queue.playing.any { it.key == added.key } -> "“${added.displayId}”已经进入 $label 的游玩位置。"
                    else -> "“${added.displayId}”已加入 $label 的等待顺序。"
                }
            }
            else -> managementQueueActionDetail(command.action, command.machineId)
        },
        changedMachineIds = changedMachineIds,
        action = queueAction,
        updatedProfile = updatedProfile,
        logTitle = managementQueueActionLogTitle(command.action)
    )
}

/** As many registrations as one machine holds, as the terminal's 批量创建登记 counts them. */
internal const val MANAGEMENT_BATCH_REGISTRATION_LIMIT = 20

/**
 * [count] names for a batch, none used by a registration of any machine (compared without regard
 * to case, as the terminal's 批量创建登记 does), from the terminal's own name maker. Null when not
 * enough unused names turn up: nothing of the batch is created then.
 */
internal fun batchTemporaryRegistrationNames(
    count: Int,
    usedNames: Collection<String>,
    generate: () -> String,
    attempts: Int = 4_000
): List<String>? {
    val used = usedNames.mapTo(mutableSetOf()) { it.trim().lowercase() }
    val names = mutableListOf<String>()
    var tries = 0
    while (names.size < count && tries < attempts) {
        tries++
        val name = generate().trim()
        if (name.isNotEmpty() && used.add(name.lowercase())) names += name
    }
    return names.takeIf { it.size == count }
}

/** Told by the management app, which names no single registration (see fixedPairPostponedReason). */
internal const val FIXED_PAIR_WHILE_POSTPONED_REASON =
    "将暂缓一次、将轮空一次或暂时离开的登记不能组成固定组合，请先取消暂缓一次、轮空一次或暂时离开。"

/** Why a no-show of a checked-in online registration that has not played yet offers one outcome. */
internal const val ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY =
    "线上登记第一次轮到时未到场，只能移除登记。"

/** Under the two outcomes that are not offered in that case. */
internal const val ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE = "线上登记第一次轮到时不提供。"

/**
 * What the terminal's 操作日志 calls a management operation (U83): the object, 已 and the result,
 * as the terminal's own entries and the players' operations say it (remoteQueueOperationFeedbackTitle,
 * the generated titles in AuditLogs); the source column already says 管理端.
 */
internal fun managementQueueActionLogTitle(action: ManagementQueueAction): String =
    when (action) {
        ManagementQueueAction.ADD_TEMPORARY_REGISTRATION,
        ManagementQueueAction.ADD_PROFILE_REGISTRATION -> "登记已创建"
        ManagementQueueAction.FINISH_ROUND -> "本轮已结束"
        ManagementQueueAction.END_ROUND_ONLY -> AUDIT_LOG_END_ROUND_ONLY_TITLE
        ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT -> "本轮登记已移除"
        ManagementQueueAction.ENTER_PLAYING_POSITION -> "游玩位置已更新"
        ManagementQueueAction.RESTART_PLAYING_TIMER -> "本轮计时已重置"
        ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS -> "待签到计时已重新开始"
        ManagementQueueAction.RESTART_MACHINE_TIMERS -> "机台全部计时已重新开始"
        ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT -> "游玩登记已撤回至等待顺序"
        ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> "等待登记已补入至游玩位置"
        ManagementQueueAction.ADVANCE_TO_WAITING_POSITION -> "指定等待位置已进入游玩位置"
        ManagementQueueAction.DEFER_ONE_ROUND -> "登记将暂缓一次"
        ManagementQueueAction.CANCEL_DEFER_ONE_ROUND -> "暂缓一次已取消"
        ManagementQueueAction.SKIP_ONE_TURN -> "登记将轮空一次"
        ManagementQueueAction.CANCEL_SKIP_ONE_TURN -> "轮空一次已取消"
        ManagementQueueAction.TEMPORARILY_LEAVE -> "登记已设为暂时离开"
        ManagementQueueAction.CANCEL_TEMPORARY_LEAVE -> "暂时离开已取消"
        ManagementQueueAction.CHANGE_PREFERENCE -> "游玩偏好已更改"
        ManagementQueueAction.CREATE_FIXED_PAIR -> "固定组合已建立"
        // The friend joins: 加入排队, as the terminal writes it (review 2026-12-21).
        ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION -> "登记已创建"
        ManagementQueueAction.RELEASE_FIXED_PAIR -> "固定组合已解除"
        ManagementQueueAction.RENAME_REGISTRATION -> "登记昵称已修改"
        ManagementQueueAction.CLAIM_WITH_PLAYER_PROFILE -> "登记已认领"
        ManagementQueueAction.MARK_NO_SHOW -> "未到场处理已完成"
        ManagementQueueAction.CHECK_IN -> "线上登记已完成签到"
        ManagementQueueAction.REMOVE_REGISTRATIONS -> "登记已移除"
        ManagementQueueAction.MOVE_WAITING_POSITION,
        ManagementQueueAction.REPLACE_WAITING_POSITIONS,
        ManagementQueueAction.REPLACE_REGISTRATION_ORDER -> "等待顺序已调整"
        ManagementQueueAction.TRANSFER_REGISTRATIONS -> "登记已转至其他机台"
        ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING -> "两台机台之间的安排已更改"
        ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS -> "批量登记已创建"
    }

internal fun managementQueueActionDetail(action: ManagementQueueAction, machineId: String): String =
    when (action) {
        ManagementQueueAction.ADD_TEMPORARY_REGISTRATION -> "已在 机台 $machineId 创建临时登记。"
        ManagementQueueAction.ADD_PROFILE_REGISTRATION -> "已在 机台 $machineId 使用玩家资料创建登记。"
        ManagementQueueAction.FINISH_ROUND -> "本轮已结束，下一轮已开始。"
        ManagementQueueAction.END_ROUND_ONLY -> "游玩位置 $machineId 已空出，本轮玩家的登记已回到队尾。"
        ManagementQueueAction.REMOVE_CURRENT_ROUND_AND_START_NEXT -> "本轮玩家的登记已移除，下一轮已开始。"
        ManagementQueueAction.ENTER_PLAYING_POSITION -> "等待位置中的登记已进入游玩位置。"
        ManagementQueueAction.RESTART_PLAYING_TIMER -> "已重新开始游玩计时。"
        ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS -> "已重新开始待签到计时。"
        ManagementQueueAction.RESTART_MACHINE_TIMERS -> "已重新开始全部计时。"
        ManagementQueueAction.RETURN_PLAYING_TO_WAITING_FRONT -> "游玩位置中的登记已撤回至等待顺序。"
        ManagementQueueAction.MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND -> "等待中的登记已补入至游玩位置。"
        ManagementQueueAction.ADVANCE_TO_WAITING_POSITION -> "指定等待位置中的登记已进入游玩位置。"
        ManagementQueueAction.DEFER_ONE_ROUND -> "登记将暂缓一次。"
        ManagementQueueAction.CANCEL_DEFER_ONE_ROUND -> "已取消暂缓一次。"
        ManagementQueueAction.SKIP_ONE_TURN -> "登记将轮空一次。"
        ManagementQueueAction.CANCEL_SKIP_ONE_TURN -> "已取消轮空一次。"
        ManagementQueueAction.TEMPORARILY_LEAVE -> "已设为暂时离开。"
        ManagementQueueAction.CANCEL_TEMPORARY_LEAVE -> "已取消暂时离开。"
        ManagementQueueAction.CHANGE_PREFERENCE -> "已更改本次游玩偏好。"
        ManagementQueueAction.CREATE_FIXED_PAIR -> "已将两份登记组成固定组合。"
        ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION -> "已创建朋友登记并组成固定组合。"
        ManagementQueueAction.RELEASE_FIXED_PAIR -> "已解除固定组合。"
        ManagementQueueAction.RENAME_REGISTRATION -> "登记昵称已修改。"
        ManagementQueueAction.CLAIM_WITH_PLAYER_PROFILE -> "已将临时登记与玩家资料关联。"
        ManagementQueueAction.MARK_NO_SHOW -> "已记录未到场。"
        ManagementQueueAction.CHECK_IN -> "管理端已为这份线上登记完成签到。"
        ManagementQueueAction.REMOVE_REGISTRATIONS -> "已移除所选登记。"
        ManagementQueueAction.MOVE_WAITING_POSITION,
        ManagementQueueAction.REPLACE_WAITING_POSITIONS -> "已调整等待顺序。"
        ManagementQueueAction.REPLACE_REGISTRATION_ORDER -> "已调整等待顺序。"
        ManagementQueueAction.TRANSFER_REGISTRATIONS -> "已将所选登记转至其他机台。"
        ManagementQueueAction.SET_PAIRED_MACHINE_QUEUEING -> "已更改本次游玩偏好。"
        ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS -> "已在 机台 $machineId 批量创建临时登记。"
    }
