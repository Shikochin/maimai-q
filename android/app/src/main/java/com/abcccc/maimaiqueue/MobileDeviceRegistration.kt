package com.abcccc.maimaiqueue

internal data class MobileProfileCompletion(
    val qqNumber: String,
    val qqVisibility: QqVisibility,
    val notificationPreferences: QueueNotificationPreferences,
    val setupVersion: Int
)

internal data class MobileNewPlayerProfile(
    val nickname: String,
    val gender: PlayerGender,
    val defaultPreference: ProfilePlayPreference,
    val qqNumber: String,
    val qqVisibility: QqVisibility,
    val notificationPreferences: QueueNotificationPreferences,
    val setupVersion: Int
)

internal data class MobileDeviceRegistrationCommand(
    override val commandId: String,
    val createdAtMillis: Long,
    val sessionId: String?,
    val queueId: String,
    val machineId: String,
    val machineStableId: String? = null,
    val actorQq: String,
    val preference: PlayPreference,
    val profileId: String,
    val expectedProfileRevision: Long?,
    val completion: MobileProfileCompletion?,
    val newProfile: MobileNewPlayerProfile?,
    val machineConfigurationRevision: Long? = null,
    /** The answer given on the phone; null when the page did not ask. */
    val alsoQueuesAtPairedMachine: Boolean? = null,
    /** The answer to 允许后方的登记越过 on the phone; null when the page did not offer it. */
    val allowsPassing: Boolean? = null,
    /** 将本次选择保存为默认偏好: the chosen preference becomes the profile's default. */
    val rememberPreference: Boolean = false,
    /** Which client scanned, from servers of 1.4.0: MOBILE (the player app) or WEB; null before. */
    val operationClient: String? = null
) : RemoteTerminalCommand {
    val createsProfile: Boolean
        get() = newProfile != null

    /**
     * The source the join is logged under (log categories 三, 1.4.0): 移动端 or 网页端 by the client
     * that scanned; an older server does not say, and the join stays 网页端或移动端.
     */
    val auditLogSource: AuditLogSource
        get() = when (operationClient) {
            "MOBILE" -> AuditLogSource.MOBILE_APP
            "WEB" -> AuditLogSource.WEBSITE_REMOTE
            else -> AuditLogSource.MOBILE_DEVICE
        }
}

internal fun MobileDeviceRegistrationCommand.matchesSession(
    session: MobileRegistrationSession?
): Boolean = sessionId != null && sessionId == session?.sessionId

internal sealed interface MobileDeviceRegistrationDecision {
    data class Apply(
        val state: RemoteQueueExecutionState,
        val profileToPersist: PlayerProfile?,
        val changedMachineId: String,
        val needsAvailabilityConfirmation: Boolean,
        val detail: String
    ) : MobileDeviceRegistrationDecision

    data class AlreadyApplied(
        val detail: String,
        val profileToPersist: PlayerProfile? = null
    ) : MobileDeviceRegistrationDecision
    data class Reject(val detail: String) : MobileDeviceRegistrationDecision
}

internal fun decideMobileDeviceRegistration(
    command: MobileDeviceRegistrationCommand,
    state: RemoteQueueExecutionState,
    appliedCommandIds: Set<String> = emptySet(),
    appliedAtMillis: Long = System.currentTimeMillis()
): MobileDeviceRegistrationDecision {
    fun reject(detail: String) = MobileDeviceRegistrationDecision.Reject(detail)
    if (command.commandId in appliedCommandIds) {
        return MobileDeviceRegistrationDecision.AlreadyApplied(
            "已通过移动设备加入排队。"
        )
    }
    val exactRegistration = state.queues.values.asSequence()
        .flatMap { it.allRegistrations.asSequence() }
        .firstOrNull { it.originatingCommandId == command.commandId }
    if (exactRegistration != null) {
        return MobileDeviceRegistrationDecision.AlreadyApplied(
            "已通过移动设备加入排队。",
            profileToPersist = profileAfterAppliedMobileRegistration(
                command = command,
                state = state,
                registration = exactRegistration
            )
        )
    }
    if (command.queueId != state.queueId) {
        return reject("现场已开始新的队列，请重新扫描现场终端上正在显示的二维码。")
    }
    if (
        command.machineConfigurationRevision != null &&
        command.machineConfigurationRevision != state.machineConfigurationRevision
    ) {
        return reject("机台配置已经更新，请重新扫描现场终端上正在显示的二维码。")
    }
    if (
        command.machineStableId != null &&
        state.machineStableIds[command.machineId] != command.machineStableId
    ) {
        return reject("目标机台已经变化，请重新扫描现场终端上正在显示的二维码。")
    }
    if (!state.websiteRemoteEnabled) {
        return reject("与服务端同步已关闭，暂不能使用移动设备扫码。")
    }
    if (!state.allowOnlineRegistration) {
        return reject("系统规则不允许线上登记，暂不能使用移动设备扫码。")
    }
    if (!state.acceptingNewRegistrations) {
        return reject("现场当前未使用登记排队。")
    }
    val queue = state.queues[command.machineId] ?: return reject("目标机台不存在。")
    if (state.machineStatuses[command.machineId]?.isOperational != true) {
        return reject("${state.machineLabel(command.machineId)} 已停止使用，暂不能加入排队。")
    }
    if (queue.registrationCount >= MAX_MOBILE_REGISTRATIONS_PER_MACHINE) {
        return reject("${state.machineLabel(command.machineId)} 的登记已满，请选择其他机台。")
    }

    val existingProfile = state.playerProfiles.firstOrNull { it.id == command.profileId }
    val profileBeforeUsage = if (command.createsProfile) {
        val requested = command.newProfile ?: return reject("新玩家资料内容不完整。")
        if (existingProfile == null) {
            PlayerProfile(
                id = command.profileId,
                nickname = requested.nickname.trim(),
                gender = requested.gender,
                defaultPreference = requested.defaultPreference,
                qqNumber = requested.qqNumber,
                qqVisibility = requested.qqVisibility,
                notificationPreferences = requested.notificationPreferences,
                setupVersion = requested.setupVersion,
                revision = 1L,
                createdAtMillis = command.createdAtMillis,
                updatedAtMillis = command.createdAtMillis
            ).withCanonicalContact()
        } else {
            val createdByThisCommand = existingProfile.nickname == requested.nickname.trim() &&
                existingProfile.gender == requested.gender &&
                existingProfile.defaultPreference == requested.defaultPreference &&
                existingProfile.normalizedQqNumber() == requested.qqNumber &&
                existingProfile.qqVisibility == requested.qqVisibility &&
                existingProfile.notificationPreferences == requested.notificationPreferences &&
                existingProfile.setupVersion >= requested.setupVersion &&
                (existingProfile.lastUsedAtMillis ?: Long.MIN_VALUE) >= command.createdAtMillis
            if (!createdByThisCommand) {
                return reject("玩家资料编号已经用于其他资料，请重新扫码。")
            }
            existingProfile
        }
    } else {
        val profile = existingProfile ?: return reject("所选玩家资料已经不存在。")
        val expectedRevision = command.expectedProfileRevision
            ?: return reject("所选玩家资料的信息不完整，请重新扫码。")
        val completion = command.completion
        when {
            profile.revision == expectedRevision && completion != null -> {
                if (profile.hasCompleteRequiredDetails && profile.hasValidContact) {
                    return reject("这份玩家资料已经完整，不能通过登记页面修改。")
                }
                profile.copy(
                    qqNumber = completion.qqNumber,
                    qqVisibility = completion.qqVisibility,
                    notificationPreferences = completion.notificationPreferences,
                    setupVersion = completion.setupVersion,
                    revision = profile.revision + 1L,
                    updatedAtMillis = maxOf(
                        command.createdAtMillis,
                        profile.updatedAtMillis + 1L
                    )
                ).withCanonicalContact()
            }

            profile.revision == expectedRevision && completion == null -> {
                if (!profile.hasCompleteRequiredDetails || !profile.hasValidContact) {
                    return reject("请先补全玩家资料后再加入排队。")
                }
                profile
            }

            completion != null &&
                profile.normalizedQqNumber() == completion.qqNumber &&
                profile.qqVisibility == completion.qqVisibility &&
                profile.notificationPreferences == completion.notificationPreferences &&
                profile.setupVersion >= completion.setupVersion &&
                (profile.lastUsedAtMillis ?: Long.MIN_VALUE) >= command.createdAtMillis -> profile

            completion == null &&
                profile.hasCompleteRequiredDetails &&
                profile.hasValidContact &&
                (profile.lastUsedAtMillis ?: Long.MIN_VALUE) >= command.createdAtMillis -> profile

            else -> return reject("玩家资料已经更新，请重新扫码并确认。")
        }
    }

    if (!profileBeforeUsage.hasValidContact ||
        profileBeforeUsage.normalizedQqNumber() != command.actorQq
    ) {
        return reject("玩家资料绑定的 QQ 已经变化，请重新扫码。")
    }
    val duplicateProfile = state.playerProfiles.any { profile ->
        profile.id != profileBeforeUsage.id &&
            !profile.isContactlessLegacyAliasOf(profileBeforeUsage) && (
            profile.nickname.equals(profileBeforeUsage.nickname, ignoreCase = true) ||
                profile.normalizedQqNumber() == profileBeforeUsage.normalizedQqNumber()
            )
    }
    if (duplicateProfile) {
        return reject("昵称或 QQ 号已用于其他玩家资料。")
    }
    val alreadyRegistered = state.queues.values.any { currentQueue ->
        currentQueue.allRegistrations.any { registration ->
            registration.playerProfileId == profileBeforeUsage.id ||
                registration.displayId.equals(profileBeforeUsage.nickname, ignoreCase = true)
        }
    }
    if (alreadyRegistered) {
        return reject("这名玩家已经有一份有效登记，不能重复加入。")
    }
    val singlePlayerMachine = state.machineCapacity(command.machineId) == 1
    val expectedPreference = if (singlePlayerMachine) {
        PlayPreference.SOLO
    } else {
        profileBeforeUsage.defaultPreference.toPlayPreferenceOrNull() ?: command.preference
    }
    if (!singlePlayerMachine && command.preference != expectedPreference) {
        return reject("玩家资料的默认游玩偏好已经变化，请重新确认。")
    }

    val usedProfile = if (
        (profileBeforeUsage.lastUsedAtMillis ?: Long.MIN_VALUE) < command.createdAtMillis
    ) {
        profileBeforeUsage.recordUsage(
            atMillis = maxOf(
                command.createdAtMillis,
                profileBeforeUsage.updatedAtMillis + 1L
            ),
            preferenceToRemember = expectedPreference.takeIf {
                command.rememberPreference && !singlePlayerMachine
            },
            // The phone page opens the explanation before it sends a ticked box.
            pairedMachineQueueingIntroducedNow = command.alsoQueuesAtPairedMachine == true,
            joinedMachineStableId = state.machineStableIds[command.machineId],
            // The profile remembers the answer for next time, where the page offered the box.
            passingChoice = command.allowsPassing.takeIf {
                expectedPreference == PlayPreference.SOLO && !singlePlayerMachine
            }
        )
    } else {
        profileBeforeUsage
    }
    val queuesAtPairedMachine = state.resolvePairedMachineQueueing(
        machineId = command.machineId,
        requested = command.alsoQueuesAtPairedMachine
    ) ?: return reject("一对机台的设置已经变化，请重新确认。")
    val registration = Registration(
        key = state.nextRegistrationKey,
        displayId = usedProfile.nickname,
        preference = expectedPreference,
        isTemporary = false,
        createdAtMillis = command.createdAtMillis,
        gender = usedProfile.gender,
        playerProfileId = usedProfile.id,
        requiresOnSiteCheckIn = false,
        originatingCommandId = command.commandId,
        alsoQueuesAtPairedMachine = queuesAtPairedMachine,
        allowsPassing = command.allowsPassing == true &&
            expectedPreference == PlayPreference.SOLO && !singlePlayerMachine
    )
    val execution = state.executeQueueAction(
        action = QueueAction.AddRegistrations(
            machineId = command.machineId,
            registrations = listOf(registration),
            placement = RegistrationPlacement.ADVANCE_IF_UNAMBIGUOUS
        ),
        origin = QueueActionOrigin.MOBILE_DEVICE,
        atMillis = appliedAtMillis,
        // Made through the terminal's own code: the player stands in front of it.
        presence = PresenceRules(creation = true)
    ) as? QueueActionExecution.Applied
    // The registration may already be on the other machine of the pair, which took it at once.
    val holdingMachineId = execution?.state?.machineHolding(registration.key)
        ?: return reject("现场终端未能创建登记，请重新扫码后再试。")
    return MobileDeviceRegistrationDecision.Apply(
        state = state.copy(
            queues = execution.state.queues,
            pairedMachineOrders = execution.state.pairedMachineOrders,
            pairedArrangements = execution.state.pairedArrangements,
            nextRegistrationKey = state.nextRegistrationKey + 1
        ),
        profileToPersist = usedProfile.takeIf { it != existingProfile },
        changedMachineId = command.machineId,
        needsAvailabilityConfirmation = execution.impact.requiresAvailabilityConfirmation,
        detail = buildString {
            append("已通过移动设备加入排队。")
            if (singlePlayerMachine) append("${state.machineLabel(command.machineId)} 仅能容纳一人游玩，这份登记的本次游玩偏好为“单人游玩”。")
            if (holdingMachineId != command.machineId) {
                append(
                    "${state.machineLabel(holdingMachineId)} 当前可以游玩，" +
                        "登记已自动转至 ${state.machineLabel(holdingMachineId)}，并进入游玩位置。"
                )
            }
        }
    )
}

private fun profileAfterAppliedMobileRegistration(
    command: MobileDeviceRegistrationCommand,
    state: RemoteQueueExecutionState,
    registration: Registration
): PlayerProfile? {
    val existingProfile = state.playerProfiles.firstOrNull { it.id == command.profileId }
    val profileBeforeUsage = if (command.newProfile != null) {
        val requested = command.newProfile
        if (existingProfile == null) {
            PlayerProfile(
                id = command.profileId,
                nickname = requested.nickname.trim(),
                gender = requested.gender,
                defaultPreference = requested.defaultPreference,
                qqNumber = requested.qqNumber,
                qqVisibility = requested.qqVisibility,
                notificationPreferences = requested.notificationPreferences,
                setupVersion = requested.setupVersion,
                revision = 1L,
                createdAtMillis = command.createdAtMillis,
                updatedAtMillis = command.createdAtMillis
            ).withCanonicalContact()
        } else {
            existingProfile.takeIf {
                it.nickname == requested.nickname.trim() &&
                    it.gender == requested.gender &&
                    it.defaultPreference == requested.defaultPreference &&
                    it.normalizedQqNumber() == requested.qqNumber &&
                    it.qqVisibility == requested.qqVisibility &&
                    it.notificationPreferences == requested.notificationPreferences &&
                    it.setupVersion >= requested.setupVersion
            }
        }
    } else {
        existingProfile?.let { profile ->
            val completion = command.completion
            when {
                completion == null &&
                    profile.hasCompleteRequiredDetails &&
                    profile.hasValidContact -> profile
                completion != null &&
                    profile.normalizedQqNumber() == completion.qqNumber &&
                    profile.qqVisibility == completion.qqVisibility &&
                    profile.notificationPreferences == completion.notificationPreferences &&
                    profile.setupVersion >= completion.setupVersion -> profile
                completion != null && profile.revision == command.expectedProfileRevision ->
                    profile.copy(
                        qqNumber = completion.qqNumber,
                        qqVisibility = completion.qqVisibility,
                        notificationPreferences = completion.notificationPreferences,
                        setupVersion = completion.setupVersion,
                        revision = profile.revision + 1L,
                        updatedAtMillis = maxOf(
                            command.createdAtMillis,
                            profile.updatedAtMillis + 1L
                        )
                    ).withCanonicalContact()
                else -> null
            }
        }
    } ?: return null
    if (
        profileBeforeUsage.id != registration.playerProfileId ||
        profileBeforeUsage.nickname != registration.displayId ||
        profileBeforeUsage.normalizedQqNumber() != command.actorQq
    ) return null
    val usedProfile = if (
        (profileBeforeUsage.lastUsedAtMillis ?: Long.MIN_VALUE) < registration.createdAtMillis
    ) {
        profileBeforeUsage.recordUsage(
            atMillis = maxOf(
                registration.createdAtMillis,
                profileBeforeUsage.updatedAtMillis + 1L
            ),
            joinedMachineStableId = state.machineStableIds[command.machineId]
        )
    } else {
        profileBeforeUsage
    }
    return usedProfile.takeIf { it != existingProfile }
}

private const val MAX_MOBILE_REGISTRATIONS_PER_MACHINE = 20
