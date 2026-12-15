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
 */
internal enum class ConfirmedOperation(val code: String) {
    CHANGE_PREFERENCE("CHANGE_PREFERENCE"),
    TRANSFER_MACHINE("TRANSFER_MACHINE"),
    POSTPONE("POSTPONE"),
    LEAVE_QUEUE("LEAVE_QUEUE")
}

/** Shown under the round buttons of a registration whose player asks for it (contract 十). */
internal const val OPERATION_CONFIRMATION_NOTE = "玩家已设置：在终端上操作这份登记前，须由本人扫码认证。"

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
    val machineId: String,
    val registrationIds: List<String>,
    val profileIds: List<String>,
    val operation: ConfirmedOperation,
    /** The registration as the player knows it: “Rin”, or “Rin”和“北川” for a fixed pair. */
    val displayName: String,
    /** Where it is, such as 左侧·机台 A·位置 A2. */
    val positionLabel: String,
    /** The button that was pressed, such as 退出排队. */
    val operationLabel: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("request_id", requestId)
        put("queue_id", queueId)
        put("machine_id", machineId)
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

/** The dialog's countdown: 01:59. */
internal fun operationConfirmationCountdown(expiresAtMillis: Long, nowMillis: Long): String {
    val seconds = ((expiresAtMillis - nowMillis + 999) / 1_000).coerceAtLeast(0)
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}

/** What the dialog says above the code, as the approved mockup does; [group] for a fixed pair. */
internal fun operationConfirmationIntro(displayName: String, operationLabel: String, group: Boolean = false): String =
    "${displayName}未允许现场终端直接操作${if (group) "这组登记" else "这份登记"}。" +
        "请本人使用手机扫描二维码，确认后继续“$operationLabel”。"

/** The code on the terminal's screen, and what the terminal does once the player has confirmed. */
internal data class PendingOperationConfirmation(
    val session: OperationConfirmationSession,
    /** The players asked, quoted: “Rin”, or “Rin”和“北川”. */
    val displayName: String,
    val operationLabel: String,
    val group: Boolean,
    val proceed: () -> Unit,
    /**
     * A small 移除登记 in the dialog, for another player doing it instead (退出排队, maintainer
     * 2026-12-15: “如果弹出的是使用移动设备扫码认证，也加一个小小的移除登记按钮”); null where none.
     */
    val remove: (() -> Unit)? = null
)

/** What replaces the countdown once the code has expired. */
internal fun operationConfirmationExpiredLine(operationLabel: String): String =
    "二维码已过期。请关闭后重新点按“$operationLabel”。"
