package com.abcccc.maimaiqueue

import org.json.JSONObject
import java.util.UUID

/**
 * Commands of 管理端 that act on the terminal itself (docs/plans/management-additions-api-2026-12.md
 * 五): names, size, update check, player profiles and rolling the queue back. The command loop of
 * the terminal only hands them to [processManagementTerminalCommand]; what touches the screen's
 * state goes through [ManagementTerminalHost].
 */
internal sealed interface ManagementTerminalCommand : RemoteTerminalCommand, ManagementSourcedCommand

internal data class UpdateVenueNamesCommand(
    override val commandId: String,
    override val operationClient: String? = null,
    /** Null: the venue name stays. */
    val venueName: String?,
    /** Null: the terminal name stays. */
    val terminalName: String?
) : ManagementTerminalCommand

internal data class SetTerminalSizeCommand(
    override val commandId: String,
    override val operationClient: String? = null,
    val sizeLevel: Int
) : ManagementTerminalCommand

internal data class CheckForUpdateCommand(
    override val commandId: String,
    override val operationClient: String? = null
) : ManagementTerminalCommand

internal data class CreatePlayerProfileCommand(
    override val commandId: String,
    override val operationClient: String? = null,
    /** Made by the server, so that 管理端 knows the profile before the terminal answers. */
    val profileId: String,
    val nickname: String,
    val gender: PlayerGender,
    val defaultPreference: ProfilePlayPreference,
    val qqNumber: String? = null,
    val qqVisibility: QqVisibility? = null
) : ManagementTerminalCommand

internal data class UnbindPlayerAccountCommand(
    override val commandId: String,
    override val operationClient: String? = null,
    val profileId: String
) : ManagementTerminalCommand

internal data class RollbackPreviewCommand(
    override val commandId: String,
    override val operationClient: String? = null,
    val queueId: String,
    val eventId: String
) : ManagementTerminalCommand

internal data class RollbackApplyCommand(
    override val commandId: String,
    override val operationClient: String? = null,
    val queueId: String,
    val eventId: String,
    val expectedLatestEventId: String
) : ManagementTerminalCommand

/** A type of command this terminal does not know: refused, as the terminal is too old for it. */
internal data class UnsupportedTerminalCommand(
    override val commandId: String,
    val type: String
) : ManagementTerminalCommand {
    override val operationClient: String? get() = null
}

internal const val UPDATE_VENUE_NAMES_COMMAND = "UPDATE_VENUE_NAMES"
internal const val SET_TERMINAL_SIZE_COMMAND = "SET_TERMINAL_SIZE"
internal const val CHECK_FOR_UPDATE_COMMAND = "CHECK_FOR_UPDATE"
internal const val CREATE_PLAYER_PROFILE_COMMAND = "CREATE_PLAYER_PROFILE"
internal const val UNBIND_PLAYER_ACCOUNT_COMMAND = "UNBIND_PLAYER_ACCOUNT"
internal const val ROLLBACK_PREVIEW_COMMAND = "ROLLBACK_PREVIEW"
internal const val ROLLBACK_APPLY_COMMAND = "ROLLBACK_APPLY"

internal val MANAGEMENT_TERMINAL_COMMAND_TYPES = setOf(
    UPDATE_VENUE_NAMES_COMMAND,
    SET_TERMINAL_SIZE_COMMAND,
    CHECK_FOR_UPDATE_COMMAND,
    CREATE_PLAYER_PROFILE_COMMAND,
    UNBIND_PLAYER_ACCOUNT_COMMAND,
    ROLLBACK_PREVIEW_COMMAND,
    ROLLBACK_APPLY_COMMAND
)

internal const val UNSUPPORTED_COMMAND_DETAIL = "现场终端版本过旧，请先更新现场终端。"

/** The names 管理端 may set: 1 to 30 characters (contract 五), the terminal name within its own limit. */
internal const val MANAGEMENT_VENUE_NAME_LIMIT = MAX_VENUE_NAME_CHARACTERS
internal val MANAGEMENT_TERMINAL_NAME_LIMIT = minOf(30, MAX_TERMINAL_NAME_CHARACTERS)

/** One of the commands above, or null when it is malformed (it is then left to time out, as before). */
internal fun parseManagementTerminalCommand(command: JSONObject): ManagementTerminalCommand? {
    val type = command.optString("type")
    val commandId = command.optString("command_id").takeIf(::isCommandUuid) ?: return null
    if (type !in MANAGEMENT_TERMINAL_COMMAND_TYPES) return UnsupportedTerminalCommand(commandId, type)
    val payload = command.optJSONObject("payload") ?: JSONObject()
    val source = payload.optString("operation_source")
    if (source.isNotEmpty() && source != RemoteQueueOperationSource.MANAGEMENT_APP.name) return null
    val client = payload.optString("operation_client").trim().takeIf { it.isNotEmpty() }
    fun optionalText(name: String): String? =
        if (!payload.has(name) || payload.isNull(name)) null else payload.optString(name)
    return runCatching {
        when (type) {
            UPDATE_VENUE_NAMES_COMMAND -> UpdateVenueNamesCommand(
                commandId, client,
                venueName = optionalText("venue_name"),
                terminalName = optionalText("terminal_name")
            )
            SET_TERMINAL_SIZE_COMMAND -> SetTerminalSizeCommand(
                commandId, client,
                sizeLevel = if (payload.opt("size_level") is Number) payload.getInt("size_level") else -1
            )
            CHECK_FOR_UPDATE_COMMAND -> CheckForUpdateCommand(commandId, client)
            CREATE_PLAYER_PROFILE_COMMAND -> CreatePlayerProfileCommand(
                commandId, client,
                profileId = payload.getString("profile_id").also { check(isCommandUuid(it)) },
                nickname = payload.getString("nickname"),
                gender = PlayerGender.valueOf(payload.getString("gender")),
                defaultPreference = ProfilePlayPreference.valueOf(payload.getString("default_preference")),
                qqNumber = optionalText("qq_number"),
                qqVisibility = optionalText("qq_visibility")?.let(QqVisibility::valueOf)
            )
            UNBIND_PLAYER_ACCOUNT_COMMAND -> UnbindPlayerAccountCommand(
                commandId, client,
                profileId = payload.getString("profile_id").also { check(isCommandUuid(it)) }
            )
            ROLLBACK_PREVIEW_COMMAND -> RollbackPreviewCommand(
                commandId, client,
                queueId = payload.getString("queue_id").also { check(it.isNotBlank()) },
                eventId = payload.getString("event_id").also { check(it.isNotBlank()) }
            )
            ROLLBACK_APPLY_COMMAND -> RollbackApplyCommand(
                commandId, client,
                queueId = payload.getString("queue_id").also { check(it.isNotBlank()) },
                eventId = payload.getString("event_id").also { check(it.isNotBlank()) },
                expectedLatestEventId = payload.getString("expected_latest_event_id")
                    .also { check(it.isNotBlank()) }
            )
            else -> null
        }
    }.getOrNull()
}

private fun isCommandUuid(value: String): Boolean = runCatching { UUID.fromString(value) }.isSuccess

/** What the terminal answers for one of these commands. */
internal data class TerminalCommandOutcome(
    val applied: Boolean,
    val detail: String,
    /** For ROLLBACK_PREVIEW: what the rollback would change (contract 六). */
    val resultPayload: JSONObject? = null,
    /** False for a command that only reads: nothing to remember, it is worked out again if sent again. */
    val keepReceipt: Boolean = true,
    /** Set when the terminal could not save the change: nothing is answered, the next poll tries again. */
    val localWriteFailure: String? = null
)

/** The terminal's side of these commands; QueueTerminalUi carries them out on its own state. */
internal interface ManagementTerminalHost {
    val currentVenueName: String
    val currentTerminalName: String
    /** Saves the names as the terminal's settings do, then syncs them; false when they could not be saved. */
    fun saveNames(venueName: String, terminalName: String): Boolean
    fun setSizeLevel(level: Int)
    /** Checks for an update as 应用详情 does: whether the check went through, and what it found. */
    suspend fun checkForUpdate(): Pair<Boolean, String>
    val currentProfiles: List<PlayerProfile>
    /** Whether [nickname] is used by a registration of the queue that is not [profileId]'s own. */
    fun nicknameConflictsWithQueue(nickname: String, profileId: String?): Boolean
    /**
     * Saves [profile] and applies it, writing [auditEntry] to the log, or the usual profile entry
     * when it is null; false when it could not be saved.
     */
    suspend fun saveProfile(profile: PlayerProfile, source: AuditLogSource, auditEntry: AuditLogEntry?): Boolean
    suspend fun rollbackInput(): QueueRollbackInput
    /** The saved point of [eventId], read off the main thread. */
    suspend fun rollbackPoint(queueId: String, eventId: String): RollbackPoint?
    /** Applies [plan] in memory; the receipt of [commandId] is then saved with it in one save. */
    fun applyRollback(plan: QueueRollbackPlan, source: AuditLogSource, commandId: String)
    /** Sends the result to the server (contract 五: result_payload beside status and detail). */
    suspend fun complete(commandId: String, applied: Boolean, detail: String, resultPayload: JSONObject?): Boolean
}

internal suspend fun executeManagementTerminalCommand(
    command: ManagementTerminalCommand,
    host: ManagementTerminalHost,
    nowMillis: Long = System.currentTimeMillis()
): TerminalCommandOutcome {
    fun applied(detail: String) = TerminalCommandOutcome(true, detail)
    fun rejected(detail: String) = TerminalCommandOutcome(false, detail)
    val source = command.managementLogSource
    return when (command) {
        is UnsupportedTerminalCommand -> rejected(UNSUPPORTED_COMMAND_DETAIL)

        is UpdateVenueNamesCommand -> {
            venueNamesRejection(command)?.let { return rejected(it) }
            val venue = command.venueName?.trim() ?: host.currentVenueName.trim()
            val terminal = command.terminalName?.trim() ?: host.currentTerminalName.trim()
            if (venue.isEmpty() || terminal.isEmpty()) return rejected("请填写机厅名称和终端名称。")
            if (host.saveNames(venue, terminal)) {
                applied("机厅与终端名称已修改。")
            } else {
                TerminalCommandOutcome(false, "", localWriteFailure = "名称暂时无法写入本机，应用将继续重试。")
            }
        }

        is SetTerminalSizeCommand -> {
            if (command.sizeLevel !in TERMINAL_SIZE_LEVELS.indices) {
                rejected("界面大小的档位无效，未应用这次修改。")
            } else {
                host.setSizeLevel(command.sizeLevel)
                applied("界面大小已修改。")
            }
        }

        is CheckForUpdateCommand -> {
            val (checked, status) = host.checkForUpdate()
            TerminalCommandOutcome(checked, status)
        }

        is CreatePlayerProfileCommand -> {
            val existing = host.currentProfiles.firstOrNull { it.id == command.profileId }
            if (existing != null) return applied("“${existing.nickname}”的玩家资料已创建。")
            when (val decision = decideManagementProfileCreation(
                command, host.currentProfiles, host::nicknameConflictsWithQueue, nowMillis
            )) {
                is PlayerProfileCommandDecision.Apply -> if (host.saveProfile(decision.profile, source, null)) {
                    applied("“${decision.profile.nickname}”的玩家资料已创建。")
                } else {
                    TerminalCommandOutcome(false, "", localWriteFailure = "玩家资料暂时无法写入本机，应用将继续重试。")
                }
                is PlayerProfileCommandDecision.Reject -> rejected(decision.detail)
                PlayerProfileCommandDecision.AlreadyApplied -> applied("玩家资料已创建。")
            }
        }

        is UnbindPlayerAccountCommand -> {
            val profile = host.currentProfiles.firstOrNull { it.id == command.profileId }
                ?: return rejected("玩家资料已不存在。")
            // Already unbound: answered as done, so that the server still ends the account's sessions.
            if (!profile.webAccountBound) return applied("玩家账户绑定已解除。")
            val unbound = unbindPlayerAccount(profile, nowMillis)
            val entry = createAuditLogEntry(
                category = AuditLogCategory.PLAYER_PROFILE,
                title = "玩家账户绑定已解除",
                detail = "已解除“${profile.nickname}”与玩家账户的绑定。",
                source = source,
                timestampMillis = nowMillis
            )
            if (host.saveProfile(unbound, source, entry)) {
                applied("玩家账户绑定已解除。")
            } else {
                TerminalCommandOutcome(false, "", localWriteFailure = "玩家资料暂时无法写入本机，应用将继续重试。")
            }
        }

        is RollbackPreviewCommand -> {
            val input = host.rollbackInput()
            val point = host.rollbackPoint(command.queueId, command.eventId)
            when (val decision = planQueueRollback(input, command.queueId, command.eventId, null) { eventId ->
                point.takeIf { eventId == command.eventId }
            }) {
                is QueueRollbackDecision.Refuse ->
                    TerminalCommandOutcome(false, decision.detail, keepReceipt = false)
                is QueueRollbackDecision.Plan -> TerminalCommandOutcome(
                    applied = true,
                    detail = "已读取回溯后的变化。",
                    resultPayload = decision.plan.previewPayload(input.queueId) { entry ->
                        rollbackEntryMachineName(entry, input)
                    },
                    keepReceipt = false
                )
            }
        }

        is RollbackApplyCommand -> {
            // The saved point first: reading it waits for the store, and an operation on site may
            // come in meanwhile. The queue and its log are taken after it, so the check of
            // expected_latest_event_id and the apply below see the live queue (review 2026-12-16).
            val point = host.rollbackPoint(command.queueId, command.eventId)
            val input = host.rollbackInput()
            when (val decision = planQueueRollback(
                input, command.queueId, command.eventId, command.expectedLatestEventId
            ) { eventId -> point.takeIf { eventId == command.eventId } }) {
                is QueueRollbackDecision.Refuse -> rejected(decision.detail)
                is QueueRollbackDecision.Plan -> {
                    // In memory only: the receipt below is added before the one save that holds
                    // both, so that after a crash the command is either undone or answered again.
                    host.applyRollback(decision.plan, source, command.commandId)
                    applied(rollbackAppliedDetail(decision.plan.eventClockTime))
                }
            }
        }
    }
}

/**
 * Carries out [command] and answers it: the receipt first (so that a command sent again gets the
 * same answer), then the result. Returns what to show when the terminal could not write it down,
 * or null.
 */
internal suspend fun processManagementTerminalCommand(
    command: ManagementTerminalCommand,
    host: ManagementTerminalHost,
    persistReceipt: suspend (TerminalCommandReceipt) -> Boolean,
    nowMillis: Long = System.currentTimeMillis()
): String? {
    val result = executeManagementTerminalCommand(command, host, nowMillis)
    result.localWriteFailure?.let { return it }
    if (result.keepReceipt && !persistReceipt(
            TerminalCommandReceipt(
                commandId = command.commandId,
                applied = result.applied,
                detail = result.detail
            )
        )
    ) {
        return "管理端操作的执行结果暂时无法写入本机，应用将继续重试。"
    }
    host.complete(command.commandId, result.applied, result.detail, result.resultPayload)
    return null
}

/** Why the names cannot be taken; null when they can. */
internal fun venueNamesRejection(command: UpdateVenueNamesCommand): String? {
    val venue = command.venueName?.trim()
    val terminal = command.terminalName?.trim()
    return when {
        venue == null && terminal == null -> "请填写机厅名称和终端名称。"
        venue?.isEmpty() == true || terminal?.isEmpty() == true -> "请填写机厅名称和终端名称。"
        venue != null && venue.codePointCount(0, venue.length) > MANAGEMENT_VENUE_NAME_LIMIT ->
            "机厅名称最多 $MANAGEMENT_VENUE_NAME_LIMIT 个字符。"
        terminal != null && terminal.codePointCount(0, terminal.length) > MANAGEMENT_TERMINAL_NAME_LIMIT ->
            "终端名称最多 $MANAGEMENT_TERMINAL_NAME_LIMIT 个字符。"
        else -> null
    }
}

/** A new profile by the terminal's rules for 创建玩家资料, with the id the server gave it. */
internal fun decideManagementProfileCreation(
    command: CreatePlayerProfileCommand,
    profiles: List<PlayerProfile>,
    nicknameConflictsWithQueue: (nickname: String, profileId: String?) -> Boolean,
    nowMillis: Long
): PlayerProfileCommandDecision {
    val nickname = command.nickname.trim()
    if (nickname.isEmpty()) return PlayerProfileCommandDecision.Reject("请填写玩家昵称。")
    if (nickname.codePointCount(0, nickname.length) > MAX_PROFILE_NICKNAME_CHARACTERS) {
        return PlayerProfileCommandDecision.Reject("昵称会显示在排队登记中，最多 18 个字符。")
    }
    if (
        profiles.any { it.nickname.trim().equals(nickname, ignoreCase = true) } ||
        nicknameConflictsWithQueue(nickname, null)
    ) {
        return PlayerProfileCommandDecision.Reject("这个昵称已经存在于玩家资料库或当前队列中。")
    }
    // The terminal's own 创建玩家资料 requires a QQ number (contract 五).
    val qq = normalizeOptionalContact(command.qqNumber)
        ?: return PlayerProfileCommandDecision.Reject("请输入 QQ 号。")
    managementQqChangeRejection(null, qq, profiles)?.let {
        return PlayerProfileCommandDecision.Reject(it)
    }
    return PlayerProfileCommandDecision.Apply(
        PlayerProfile(
            id = command.profileId,
            nickname = nickname,
            gender = command.gender,
            defaultPreference = command.defaultPreference,
            qqNumber = qq,
            // Left out by the server, it means 仅终端可见 (contract, 服务端实现时的调整 14).
            qqVisibility = command.qqVisibility ?: QqVisibility.TERMINAL_ONLY,
            setupVersion = CURRENT_PLAYER_PROFILE_SETUP_VERSION,
            revision = 1L,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        ).withCanonicalContact()
    )
}

private const val MAX_PROFILE_NICKNAME_CHARACTERS = 18

/**
 * The profile without its 玩家账户, as the server leaves one whose account it ends: editable at the
 * terminal again; the QQ number and the player's privacy choices stay.
 */
internal fun unbindPlayerAccount(profile: PlayerProfile, nowMillis: Long): PlayerProfile = profile.copy(
    webAccountBound = false,
    terminalEditingAllowed = true,
    webProfileRevision = 0L,
    revision = profile.revision + 1L,
    updatedAtMillis = maxOf(nowMillis, profile.updatedAtMillis + 1L)
)

/**
 * Why 管理端 cannot give [profile] the QQ number [requestedQq] (null: none), by the terminal's
 * rules for 创建玩家资料 and editing a profile; null when it can. A profile that has a QQ number
 * cannot have it cleared, as the terminal's editor requires one.
 */
internal fun managementQqChangeRejection(
    profile: PlayerProfile?,
    requestedQq: String?,
    profiles: List<PlayerProfile>
): String? = when {
    requestedQq != null && !isValidQqNumber(requestedQq) -> "QQ 号应为 5 至 12 位数字。"
    profile?.webAccountBound == true -> "这份资料已绑定玩家账户，QQ 只能在玩家账户中修改。"
    requestedQq == null && profile?.normalizedQqNumber() != null -> "请输入 QQ 号。"
    requestedQq != null && profiles.any {
        it.id != profile?.id && it.normalizedQqNumber() == requestedQq
    } -> "这个 QQ 已绑定另一份玩家资料。"
    else -> null
}

private fun rollbackEntryMachineName(entry: AuditLogEntry, input: QueueRollbackInput): String? =
    entry.machineName ?: entry.category.name.removePrefix("MACHINE_")
        .takeIf { it != entry.category.name }
        ?.let { letter -> MachineId.entries.firstOrNull { it.name == letter } }
        ?.let(input.machineName)
