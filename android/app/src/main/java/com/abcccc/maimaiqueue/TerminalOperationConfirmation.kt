package com.abcccc.maimaiqueue

import org.json.JSONArray
import org.json.JSONObject

/**
 * 终端操作前扫码认证 (1.4.0, docs/plans/remote-player-operations-contract-2026-12.md 乙): a player
 * whose account has 允许现场终端操作登记 turned off confirms on a phone before the terminal
 * changes the play preference of the registration, moves it to another machine, postpones it
 * or takes it out of the queue. Others' operations (未到场, 移除登记, 补入至游玩位置, 结束本轮)
 * and the management app's need no confirmation; nor does anything while the server cannot be
 * reached (maintainer, 2026-11-30).
 *
 * From 1.4.2 the same code is asked before the terminal edits a profile whose player turned
 * 允许现场终端编辑资料 off (maintainer 2026-12-16: “以后不允许终端修改玩家资料，一样是扫码认证，
 * 而不是完全禁止。默认不允许。”). Unlike the queue's operations, editing never goes on without
 * the player's confirmation: the server takes the terminal's change only after it.
 */
internal enum class ConfirmedOperation(val code: String) {
    CHANGE_PREFERENCE("CHANGE_PREFERENCE"),
    TRANSFER_MACHINE("TRANSFER_MACHINE"),
    POSTPONE("POSTPONE"),
    LEAVE_QUEUE("LEAVE_QUEUE"),
    EDIT_PROFILE("EDIT_PROFILE")
}

/** The button of the profile editor, and what the phone shows as the operation. */
internal const val PROFILE_EDIT_OPERATION_LABEL = "编辑玩家资料"

/** Why the profile editor does not open when the code cannot be made or answered. */
internal const val PROFILE_EDIT_CONFIRMATION_UNAVAILABLE =
    "暂时无法连接服务端，无法完成扫码认证。请稍后重试。"

/** Shown under the round buttons of a registration whose player asks for it (contract 十). */
internal const val OPERATION_CONFIRMATION_NOTE = "这名玩家已设置：在现场终端操作这份登记前，须由本人扫码认证。"

/** The note when the setting is the fixed partner's, not this player's (copy consistency 2026-12-21). */
internal fun partnerOperationConfirmationNote(partnerDisplayId: String): String =
    "固定组合中的“$partnerDisplayId”已设置：在现场终端操作这组登记前，须扫码认证，两名玩家均可认证。"

/**
 * The note under the registration menu's operations, or null when nobody asks for a confirmation:
 * the setting is told as whose it is, the partner's not put on this player.
 */
internal fun operationConfirmationNoteFor(
    queue: MachineQueue,
    key: Int,
    profiles: List<PlayerProfile>
): String? {
    val asking = profilesAskingForConfirmation(queue, listOf(key), profiles)
    if (asking.isEmpty()) return null
    val registration = queue.allRegistrations.firstOrNull { it.key == key } ?: return null
    if (asking.any { it.id == registration.playerProfileId }) return OPERATION_CONFIRMATION_NOTE
    val partner = queue.allRegistrations.firstOrNull { it.key == registration.fixedPartnerKey }
        ?: return OPERATION_CONFIRMATION_NOTE
    return partnerOperationConfirmationNote(partner.displayId)
}

/** Why 转至其他机台 of a whole position is unavailable when one of its players asks for it. */
internal const val OPERATION_CONFIRMATION_TRANSFER_REASON =
    "此位置中有须由本人扫码认证的登记，不能整体转出。请点按各份登记，分别转至其他机台。"

/** How often the dialog asks whether the player has confirmed. */
internal const val OPERATION_CONFIRMATION_POLL_MILLIS = 1_500L

/** The dialog gives up asking, and lets the operation go on, after this many failures in a row. */
internal const val OPERATION_CONFIRMATION_FAILURES_BEFORE_CONTINUING = 3

internal data class OperationConfirmationRequest(
    val requestId: String,
    val queueId: String,
    /** Null for 编辑玩家资料, which concerns no machine. */
    val machineId: String?,
    val registrationIds: List<String>,
    val profileIds: List<String>,
    val operation: ConfirmedOperation,
    /** The registration as the player knows it: “Rin”, or “Rin”和“北川” for a fixed pair. */
    val displayName: String,
    /** Where it is, such as 左侧·机台 A 的位置 A2. */
    val positionLabel: String,
    /** The button that was pressed, such as 退出排队. */
    val operationLabel: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("request_id", requestId)
        put("queue_id", queueId)
        machineId?.let { put("machine_id", it) }
        put("registration_ids", JSONArray(registrationIds))
        put("profile_ids", JSONArray(profileIds))
        put("operation", operation.code)
        put("display_name", displayName)
        put("position_label", positionLabel)
        put("operation_label", operationLabel)
    }
}

internal data class OperationConfirmationSession(
    val confirmationId: String,
    val link: String,
    val expiresAtMillis: Long
)

internal sealed interface OperationConfirmationStart {
    /** The profiles turned the setting back on since the terminal last heard: go on. */
    data object NotRequired : OperationConfirmationStart

    data class Pending(val session: OperationConfirmationSession) : OperationConfirmationStart

    /** No answer, an error, or a server before 1.4.0: go on without a confirmation. */
    data object Unavailable : OperationConfirmationStart
}

internal enum class OperationConfirmationStatus { PENDING, CONFIRMED, EXPIRED, CANCELLED }

internal fun parseOperationConfirmationStart(payload: JSONObject): OperationConfirmationStart =
    when (payload.optString("status")) {
        "NOT_REQUIRED" -> OperationConfirmationStart.NotRequired
        "PENDING" -> {
            val id = payload.optString("confirmation_id").trim()
            val link = payload.optString("link").trim()
            val expiresAt = payload.optLong("expires_at", 0L)
            if (id.isEmpty() || !(link.startsWith("https://") || link.startsWith("http://")) || expiresAt <= 0L) {
                OperationConfirmationStart.Unavailable
            } else {
                OperationConfirmationStart.Pending(OperationConfirmationSession(id, link, expiresAt))
            }
        }
        else -> OperationConfirmationStart.Unavailable
    }

internal fun parseOperationConfirmationStatus(payload: JSONObject): OperationConfirmationStatus? =
    OperationConfirmationStatus.entries.firstOrNull { it.name == payload.optString("status") }

/** The registrations of [keys] with their fixed partners: those an operation on [keys] concerns. */
internal fun registrationsConcerned(queue: MachineQueue, keys: Collection<Int>): List<Registration> {
    val byKey = queue.allRegistrations.associateBy(Registration::key)
    return keys.flatMap { key ->
        listOfNotNull(byKey[key], byKey[key]?.fixedPartnerKey?.let(byKey::get))
    }.distinctBy(Registration::key)
}

/**
 * The profiles among [keys] and their fixed partners that ask for a confirmation (turned
 * 允许现场终端操作登记 off): one of a fixed pair asking is enough for the operation to need one.
 * Who may confirm is wider: either player of the pair ([profileIdsThatMayConfirm], contract 十).
 */
internal fun profilesAskingForConfirmation(
    queue: MachineQueue,
    keys: Collection<Int>,
    profiles: List<PlayerProfile>
): List<PlayerProfile> {
    val profileById = profiles.associateBy(PlayerProfile::id)
    return registrationsConcerned(queue, keys)
        .mapNotNull { registration -> registration.playerProfileId?.let(profileById::get) }
        .filter { it.requiresOperationConfirmation }
        .distinctBy(PlayerProfile::id)
}

/**
 * The profile_ids of a confirmation request (contract 十, 十一): every player of [keys] and their
 * fixed partners, the one who left the setting on included, since either of a fixed pair may
 * confirm and the server lets only the profiles named here confirm. Empty when none of them asks.
 */
internal fun profileIdsThatMayConfirm(
    queue: MachineQueue,
    keys: Collection<Int>,
    profiles: List<PlayerProfile>
): List<String> {
    if (profilesAskingForConfirmation(queue, keys, profiles).isEmpty()) return emptyList()
    return registrationsConcerned(queue, keys).mapNotNull(Registration::playerProfileId).distinct()
}

/**
 * Whether [keys] are moved as a whole although one of them asks for a confirmation: allowed only
 * for one registration or a fixed pair, whose players confirm; otherwise each is moved on its own.
 */
internal fun wholePositionTransferNeedsSplit(
    queue: MachineQueue,
    keys: Collection<Int>,
    profiles: List<PlayerProfile>
): Boolean {
    if (keys.size <= 1) return false
    val byKey = queue.allRegistrations.associateBy(Registration::key)
    val fixedPair = keys.size == 2 && keys.all { key ->
        val partner = byKey[key]?.fixedPartnerKey
        partner != null && partner in keys
    }
    if (fixedPair) return false
    return profilesAskingForConfirmation(queue, keys, profiles).isNotEmpty()
}

/**
 * The time left in the dialog's 二维码 1 分 59 秒后过期: never 01:59, which reads as a clock time
 * (maintainer 2026-12-16: “改”).
 */
internal fun operationConfirmationCountdown(expiresAtMillis: Long, nowMillis: Long): String {
    val seconds = ((expiresAtMillis - nowMillis + 999) / 1_000).coerceAtLeast(0)
    val minutes = seconds / 60
    val rest = seconds % 60
    return when {
        minutes == 0L -> "$rest 秒"
        rest == 0L -> "$minutes 分钟"
        else -> "$minutes 分 $rest 秒"
    }
}

/**
 * What the dialog says above the code, as the approved mockup does; [group] for a fixed pair.
 * [confirmers] names both players of a pair, either of whom may confirm (contract 十): only the
 * one who asked was named, and the partner did not know they could (copy consistency 2026-12-21).
 */
internal fun operationConfirmationIntro(
    displayName: String,
    operationLabel: String,
    group: Boolean = false,
    confirmers: String? = null
): String = when {
    // Either player of a fixed pair may confirm (mockup confirmations.html, 扫码认证).
    group && confirmers != null -> "这组登记未允许现场终端直接操作。请其中任一名玩家本人使用手机扫描二维码确认。"
    else -> "${displayName}未允许现场终端直接操作${if (group) "这组登记" else "这份登记"}。请本人使用手机扫描二维码确认。"
}

/** The code on the terminal's screen, and what the terminal does once the player has confirmed. */
internal data class PendingOperationConfirmation(
    val session: OperationConfirmationSession,
    /** The players asked, quoted: “Rin”, or “Rin”和“北川”. */
    val displayName: String,
    val operationLabel: String,
    val group: Boolean,
    val proceed: () -> Unit,
    /** Both players of a fixed pair, quoted and joined by 或; null for one player. */
    val confirmers: String? = null,
    /**
     * A small 移除登记 in the dialog, for another player doing it instead (退出排队, maintainer
     * 2026-12-15: “如果弹出的是使用移动设备扫码认证，也加一个小小的移除登记按钮”); null where none.
     */
    val remove: (() -> Unit)? = null,
    /** What the dialog says above the code; null for the queue's [operationConfirmationIntro]. */
    val intro: String? = null,
    /** What replaces the countdown once expired; null for [operationConfirmationExpiredLine]. */
    val expiredLine: String? = null,
    /**
     * Whether the operation goes on when the server stops answering, as the queue's do; editing a
     * profile does not, and says why instead.
     */
    val proceedWhenUnreachable: Boolean = true,
    /** The rows of the form on the player's phone, in its order: 登记, 位置, 操作 (or 玩家资料, 终端, 操作). */
    val facts: List<Pair<String, String>> = emptyList()
)

/** The rows the phone shows for [request] (OperationConfirmationPage), for the terminal's dialog too. */
internal fun operationConfirmationFacts(request: OperationConfirmationRequest): List<Pair<String, String>> =
    if (request.operation == ConfirmedOperation.EDIT_PROFILE) {
        listOf("玩家资料" to request.displayName, "终端" to request.positionLabel, "操作" to request.operationLabel)
    } else {
        listOf("登记" to request.displayName, "位置" to request.positionLabel, "操作" to request.operationLabel)
    }

/** The dialog's line for 编辑玩家资料 of “[nickname]”. */
internal fun profileEditConfirmationIntro(nickname: String): String =
    "“${nickname}”未允许现场终端编辑这份玩家资料。请本人使用手机扫描二维码确认。"

/** What replaces the countdown of 编辑玩家资料 once expired: the button pressed has more than one name. */
internal const val PROFILE_EDIT_CONFIRMATION_EXPIRED_LINE = "二维码已过期。请关闭后重试。"

/** The profile's player turned 允许现场终端编辑资料 off: editing it asks for 扫码认证 (1.4.2). */
internal val PlayerProfile.requiresEditingConfirmation: Boolean
    get() = webAccountBound && !terminalEditingAllowed

/** What replaces the countdown once the code has expired. */
internal fun operationConfirmationExpiredLine(operationLabel: String): String =
    "二维码已过期。请关闭后重新点按“$operationLabel”。"
