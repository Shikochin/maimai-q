package com.abcccc.maimaiqueue

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// The interface of the management additions (docs/plans/management-additions-api-2026-12.md): the
// command queue (二), the terminal's status (四), the new terminal commands (五), rolling the queue
// back (六) and the logs of past days (八), with the rules the pages draw from. Every field is
// optional: an older server or terminal leaves it out and the page shows what it has.

// ---- 终端状态 (四) ---------------------------------------------------------------------------------

internal data class ManagementOfflinePeriod(val fromMillis: Long, val untilMillis: Long?)

internal data class ManagementTerminalStatus(
    val online: Boolean,
    val lastContactAtMillis: Long? = null,
    val lastSuccessfulSyncAtMillis: Long? = null,
    val batteryPercent: Int? = null,
    val charging: Boolean? = null,
    val appVersion: String? = null,
    val appBuild: Int? = null,
    val deviceModel: String? = null,
    val androidVersion: String? = null,
    /** The reason the terminal showed for its last failed sync; null after a successful one. */
    val lastSyncError: String? = null,
    /** An index of TERMINAL_SIZE_LEVELS. */
    val sizeLevel: Int? = null,
    /** How many size levels the terminal has (size_level_count); null where it does not say. */
    val sizeLevelCount: Int? = null,
    val terminalName: String? = null,
    val venueName: String? = null,
    val todayOfflineCount: Int = 0,
    val todayOfflineMinutes: Int = 0,
    val todayOffline: List<ManagementOfflinePeriod> = emptyList()
)

internal fun parseManagementTerminalStatus(source: JSONObject): ManagementTerminalStatus = ManagementTerminalStatus(
    online = source.optBoolean("online", false),
    lastContactAtMillis = source.additionLong("last_contact_at"),
    lastSuccessfulSyncAtMillis = source.additionLong("last_successful_sync_at"),
    batteryPercent = source.additionInt("battery_percent")?.coerceIn(0, 100),
    charging = if (source.has("charging") && !source.isNull("charging")) source.optBoolean("charging") else null,
    appVersion = source.additionString("app_version"),
    appBuild = source.additionInt("app_build"),
    deviceModel = source.additionString("device_model"),
    androidVersion = source.additionString("android_version"),
    lastSyncError = source.additionString("last_sync_error"),
    sizeLevel = source.additionInt("size_level"),
    sizeLevelCount = source.additionInt("size_level_count")?.takeIf { it > 0 },
    terminalName = source.additionString("terminal_name"),
    venueName = source.additionString("venue_name"),
    todayOfflineCount = source.optInt("today_offline_count", 0).coerceAtLeast(0),
    todayOfflineMinutes = source.optInt("today_offline_minutes", 0).coerceAtLeast(0),
    todayOffline = source.optJSONArray("today_offline")?.let { periods ->
        (0 until periods.length()).mapNotNull { index ->
            val period = periods.optJSONObject(index) ?: return@mapNotNull null
            val from = period.additionLong("from") ?: return@mapNotNull null
            ManagementOfflinePeriod(from, period.additionLong("until"))
        }
    }.orEmpty()
)

// ---- 回溯排队状态 (六) -------------------------------------------------------------------------------

internal data class ManagementRollbackInfo(
    val queueId: String,
    /** The time of the earliest entry the terminal kept the queue of; null when it kept none. */
    val availableSinceMillis: Long?,
    val latestEventId: String?
)

internal fun parseManagementRollbackInfo(source: JSONObject): ManagementRollbackInfo = ManagementRollbackInfo(
    queueId = source.additionString("queue_id").orEmpty(),
    availableSinceMillis = source.additionLong("available_since"),
    latestEventId = source.additionString("latest_event_id")
)

internal fun parseManagementLogDates(source: JSONArray): List<String> =
    (0 until source.length()).mapNotNull { index ->
        source.optString(index).trim().takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
    }.distinct()

/** An operation the rollback takes back (将撤回的操作). */
internal data class ManagementRollbackUndone(
    val eventId: String,
    val timeMillis: Long,
    val title: String,
    val subject: String,
    val source: String,
    val machineName: String?
)

/** A registration the rollback changes; [kind] RESTORED, TO_PLAYING, FROM_PLAYING, MOVED or STATE. */
internal data class ManagementRollbackChange(
    val registrationId: String,
    val name: String,
    val kind: String,
    val text: String
)

internal data class ManagementRollbackKept(val registrationId: String, val name: String, val machineName: String?)

internal data class ManagementRollbackNotRestored(val name: String, val reason: String)

/** The result_payload of ROLLBACK_PREVIEW: what rolling back to [eventId] would change. */
internal data class ManagementRollbackPreview(
    val eventId: String,
    val eventTimeMillis: Long,
    val eventTitle: String,
    val eventSource: String,
    /** Sent back with ROLLBACK_APPLY, which the terminal refuses when the queue moved on since. */
    val latestEventId: String,
    val undone: List<ManagementRollbackUndone>,
    /** Operations taken back beyond the 50 listed. */
    val undoneMore: Int,
    val changes: List<ManagementRollbackChange>,
    val keptAfter: List<ManagementRollbackKept>,
    val notRestored: List<ManagementRollbackNotRestored>
) {
    val undoneCount: Int get() = undone.size + undoneMore
}

/** The preview, or null where the payload is missing or lacks what the rollback needs. */
internal fun parseManagementRollbackPreview(payload: String?): ManagementRollbackPreview? {
    val source = payload?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
    val eventId = source.additionString("event_id") ?: return null
    val latest = source.additionString("latest_event_id") ?: return null
    fun objects(name: String): List<JSONObject> = source.optJSONArray(name)?.let { array ->
        (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }.orEmpty()
    return ManagementRollbackPreview(
        eventId = eventId,
        eventTimeMillis = source.additionLong("event_time") ?: 0L,
        eventTitle = source.additionString("event_title").orEmpty(),
        eventSource = source.additionString("event_source").orEmpty(),
        latestEventId = latest,
        undone = objects("undone").map {
            ManagementRollbackUndone(
                eventId = it.additionString("event_id").orEmpty(),
                timeMillis = it.additionLong("time") ?: 0L,
                title = it.additionString("title").orEmpty(),
                subject = it.additionString("subject").orEmpty(),
                source = it.additionString("source").orEmpty(),
                machineName = it.additionString("machine_name")
            )
        },
        undoneMore = source.optInt("undone_more", 0).coerceAtLeast(0),
        changes = objects("changes").map {
            ManagementRollbackChange(
                registrationId = it.additionString("registration_id").orEmpty(),
                name = it.additionString("name").orEmpty(),
                kind = it.additionString("kind").orEmpty(),
                text = it.additionString("text").orEmpty()
            )
        },
        keptAfter = objects("kept_after").map {
            ManagementRollbackKept(
                registrationId = it.additionString("registration_id").orEmpty(),
                name = it.additionString("name").orEmpty(),
                machineName = it.additionString("machine_name")
            )
        },
        notRestored = objects("not_restored").map {
            ManagementRollbackNotRestored(it.additionString("name").orEmpty(), it.additionString("reason").orEmpty())
        }
    )
}

/**
 * Whether [entry] opens 回溯排队状态 (the “›” of R1), in whatever day's log it is shown (功能审查后的
 * 调整, 2026-12-14): a public entry of the current queue (its queue_id), at or after
 * [ManagementRollbackInfo.availableSinceMillis]. The terminal's own records (settings, profiles,
 * system) have no queue state of their own. An entry without a queue_id (an older server) counts
 * as the current queue's only where the list holds nothing else ([listIsCurrentQueue]).
 */
internal fun managementLogEntryRollbackable(
    entry: ManagementLogEntry,
    rollback: ManagementRollbackInfo?,
    currentQueueId: String,
    listIsCurrentQueue: Boolean
): Boolean {
    if (rollback == null) return false
    val since = rollback.availableSinceMillis ?: return false
    if (rollback.queueId.isNotEmpty() && rollback.queueId != currentQueueId) return false
    if (entry.eventId.isBlank() || entry.occurredAtMillis < since) return false
    val ofCurrentQueue = entry.queueId?.let { it == currentQueueId } ?: listIsCurrentQueue
    return ofCurrentQueue && managementLogEntryIsQueueEvent(entry)
}

/** A public queue entry, as opposed to one of the terminal's own records (private_events). */
internal fun managementLogEntryIsQueueEvent(entry: ManagementLogEntry): Boolean =
    entry.kind == null && (entry.visibility == null || entry.visibility.equals("PUBLIC", ignoreCase = true))

/**
 * How many operations of the same queue came after the entry at [index] of [logs] (newest first):
 * the public entries above it, not counting those written by the same operation (same time). Null where the list cannot tell ([complete] false: filtered by
 * source, or a day other than the newest), and where the list shows none after it but the
 * terminal's newest entry ([latestEventId]) is another one: the list may be behind, so the
 * terminal's preview decides, never “无需回溯” from the list alone.
 */
internal fun managementOperationsAfter(
    logs: List<ManagementLogEntry>,
    index: Int,
    complete: Boolean,
    latestEventId: String?
): Int? {
    if (!complete || index !in logs.indices) return null
    val entry = logs[index]
    // One operation can write several entries (machine A and the paired machine B, a round end and
    // the 暂缓一次 it completed): the terminal stamps them with one time and rolls back to after all
    // of them, so entries at the entry's own time are not operations after it.
    val count = logs.take(index).count { above ->
        managementLogEntryIsQueueEvent(above) && above.occurredAtMillis != entry.occurredAtMillis &&
            (above.queueId == null || entry.queueId == null || above.queueId == entry.queueId)
    }
    val latestIsSameOperation = latestEventId == entry.eventId ||
        logs.any { it.eventId == latestEventId && it.occurredAtMillis == entry.occurredAtMillis }
    return if (count == 0 && !latestIsSameOperation) null else count
}

// ---- 等待执行的操作 (二) -----------------------------------------------------------------------------

/** A command of GET /api/queue-management/commands. */
internal data class ManagementQueuedCommand(
    val commandId: String,
    val type: String,
    /** WAITING, CLAIMED, APPLIED, REJECTED, TIMED_OUT or CANCELLED. */
    val state: String,
    val title: String,
    val subject: String,
    val sourceLabel: String,
    val createdAtMillis: Long,
    val completedAtMillis: Long?,
    val resultDetail: String?,
    val cancellable: Boolean,
    val sentHere: Boolean
)

internal data class ManagementCommandList(
    val waiting: List<ManagementQueuedCommand>,
    val recent: List<ManagementQueuedCommand>,
    val serverTimeMillis: Long
)

internal fun parseManagementQueuedCommand(source: JSONObject): ManagementQueuedCommand = ManagementQueuedCommand(
    commandId = source.optString("command_id"),
    type = source.optString("type"),
    state = source.optString("state").uppercase(),
    title = source.additionString("title").orEmpty(),
    subject = source.additionString("subject").orEmpty(),
    sourceLabel = source.additionString("source_label").orEmpty(),
    createdAtMillis = source.additionLong("created_at") ?: 0L,
    completedAtMillis = source.additionLong("completed_at"),
    resultDetail = source.additionString("result_detail"),
    cancellable = source.optBoolean("cancellable", false),
    sentHere = source.optBoolean("sent_here", false)
)

internal fun parseManagementCommandList(response: String): ManagementCommandList {
    val source = JSONObject(response)
    fun commands(name: String) = source.optJSONArray(name)?.let { array ->
        (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::parseManagementQueuedCommand) }
    }.orEmpty().filter { it.commandId.isNotBlank() }
    return ManagementCommandList(
        waiting = commands("waiting"),
        recent = commands("recent"),
        serverTimeMillis = source.additionLong("server_time") ?: System.currentTimeMillis()
    )
}

/** Only an operation the terminal has not taken yet, sent by the management app, can be taken back. */
internal fun managementCommandCancellable(command: ManagementQueuedCommand): Boolean =
    command.cancellable && command.state == "WAITING"

internal enum class ManagementCommandTone { WAITING, DONE, NOT_DONE, CANCELLED }

/** The status line of a command (等待现场终端取走 …) and its colour, as the contract words them. */
internal fun managementCommandStatus(command: ManagementQueuedCommand): Pair<String, ManagementCommandTone> = when (command.state) {
    "WAITING" -> "等待现场终端取走" to ManagementCommandTone.WAITING
    "CLAIMED" -> "现场终端正在处理" to ManagementCommandTone.WAITING
    "APPLIED" -> "现场终端已执行" to ManagementCommandTone.DONE
    "REJECTED" -> (command.resultDetail?.let { "现场终端未执行：$it" } ?: "现场终端未执行") to ManagementCommandTone.NOT_DONE
    "TIMED_OUT" -> "现场终端未在时限内执行" to ManagementCommandTone.NOT_DONE
    "CANCELLED" -> "已撤销" to ManagementCommandTone.CANCELLED
    else -> command.resultDetail.orEmpty() to ManagementCommandTone.CANCELLED
}

/** 刚刚, N 分钟前, or the time for an hour and more, counted on the server's clock. */
internal fun managementTimeAgo(timeMillis: Long, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val minutes = ((nowMillis - timeMillis).coerceAtLeast(0L)) / 60_000L
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "$minutes 分钟前"
        else -> managementClock(timeMillis, zone)
    }
}

/** HH:mm in [zone]. */
internal fun managementClock(timeMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = Instant.ofEpochMilli(timeMillis).atZone(zone)
    return "%02d:%02d".format(time.hour, time.minute)
}

// ---- 批量创建临时登记 (五) -----------------------------------------------------------------------------

/** Registrations a machine holds at most (the terminal's limit). */
internal const val MANAGEMENT_MACHINE_REGISTRATION_LIMIT = 20

/** How many temporary registrations [machine] can still take. */
internal fun managementBatchRemaining(machine: ManagementMachine): Int =
    (MANAGEMENT_MACHINE_REGISTRATION_LIMIT - machine.registrationCount).coerceAtLeast(0)

/** The count the page starts with, as the terminal's: two, or fewer where fewer fit. */
internal fun managementBatchDefaultCount(machine: ManagementMachine): Int =
    minOf(2, managementBatchRemaining(machine))

/** Whether [count] registrations can be created on [machine] at once (1 to what it can take). */
internal fun managementBatchCountAllowed(machine: ManagementMachine, count: Int): Boolean =
    machine.operational && count in 1..managementBatchRemaining(machine)

// ---- 名称 (五) ---------------------------------------------------------------------------------------

/** A name trimmed, or null where it is empty or longer than [limit] characters. */
internal fun managementValidName(name: String, limit: Int): String? =
    name.trim().takeIf { it.isNotEmpty() && it.codePointCount(0, it.length) <= limit }

/**
 * What 保存 sends on 机厅与终端名称: only the name that changed, checked alone, so a long name
 * nobody touched never stops the other from being saved. The problems are the server's sentences.
 */
internal data class ManagementNamesChange(
    val venueName: String?,
    val terminalName: String?,
    val venueProblem: String?,
    val terminalProblem: String?
) {
    val sendable: Boolean
        get() = venueProblem == null && terminalProblem == null && (venueName != null || terminalName != null)
}

internal fun managementNamesChange(savedVenue: String, venue: String, savedTerminal: String, terminal: String): ManagementNamesChange {
    val venueChanged = venue.trim() != savedVenue.trim()
    val terminalChanged = terminal.trim() != savedTerminal.trim()
    val validVenue = managementValidName(venue, MAX_VENUE_NAME_CHARACTERS)
    val validTerminal = managementValidName(terminal, MAX_TERMINAL_NAME_CHARACTERS)
    return ManagementNamesChange(
        venueName = validVenue.takeIf { venueChanged },
        terminalName = validTerminal.takeIf { terminalChanged },
        venueProblem = "机厅名称必须为 1 至 $MAX_VENUE_NAME_CHARACTERS 个字符。".takeIf { venueChanged && validVenue == null },
        terminalProblem = "终端名称必须为 1 至 $MAX_TERMINAL_NAME_CHARACTERS 个字符。".takeIf { terminalChanged && validTerminal == null }
    )
}

// ---- 终端尚未更新 (服务端实现时的调整 2) ------------------------------------------------------------------

/** The server's sentence for an addition the terminal does not carry out yet (TERMINAL_NOT_UPDATED). */
internal const val MANAGEMENT_TERMINAL_NOT_UPDATED = "现场终端尚未更新，暂不能使用这项操作。"

/** Why an addition is grey: the server's sentence where its capability is off, else null. */
internal fun managementAdditionReason(supported: Boolean): String? =
    if (supported) null else MANAGEMENT_TERMINAL_NOT_UPDATED

// ---- QQ 号 -------------------------------------------------------------------------------------------

/** What a QQ field keeps of what was typed or pasted: ASCII digits only (not full-width ones), at most 12. */
internal fun managementQqDigits(input: String): String = input.filter { it in '0'..'9' }.take(12)

// ---- 界面大小 ---------------------------------------------------------------------------------------------

/** The levels 界面大小 offers: the terminal's, as many as it reports it has (size_level_count). */
internal fun managementSizeLevels(status: ManagementTerminalStatus?): IntRange {
    val count = status?.sizeLevelCount?.coerceIn(1, TERMINAL_SIZE_LEVELS.size) ?: TERMINAL_SIZE_LEVELS.size
    return 0 until count
}

// ---- 往日的操作日志 (八) ----------------------------------------------------------------------------------

/** The venue's time zone, in which the server counts days. */
internal val MANAGEMENT_VENUE_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

/** 今天, 昨天, 12 月 10 日, or with the year when it is another year's (JoinFlowScreens' wording). */
internal fun managementLogDateLabel(date: String, today: LocalDate = LocalDate.now(MANAGEMENT_VENUE_ZONE)): String {
    val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
    return when {
        day == today -> "今天"
        day == today.minusDays(1) -> "昨天"
        day.year == today.year -> "${day.monthValue} 月 ${day.dayOfMonth} 日"
        else -> "${day.year} 年 ${day.monthValue} 月 ${day.dayOfMonth} 日"
    }
}

/** Today in the venue's time zone (YYYY-MM-DD), the day the log shows first. */
internal fun managementToday(): String = LocalDate.now(MANAGEMENT_VENUE_ZONE).toString()

/**
 * The days a log can be read for (功能审查后的调整: 今天 is today, all of its queues): today first,
 * then the other days of [logDates] up to today, newest first.
 */
internal fun managementLogDays(logDates: List<String>, today: LocalDate = LocalDate.now(MANAGEMENT_VENUE_ZONE)): List<String> =
    (listOf(today) + logDates.mapNotNull { date -> runCatching { LocalDate.parse(date) }.getOrNull()?.takeIf { it <= today } })
        .distinct().sortedDescending().map(LocalDate::toString)

// ---- the log list ------------------------------------------------------------------------------------

/** The key of an entry in the list: the server's cursor (its row), unique where event IDs repeat. */
internal fun managementLogKey(entry: ManagementLogEntry): String = "log-${entry.cursor}"

/** [current] with the entries of [more] it does not hold yet (by cursor), for 查看更早的操作日志. */
internal fun managementAppendedLogs(current: List<ManagementLogEntry>, more: List<ManagementLogEntry>): List<ManagementLogEntry> {
    val known = current.mapTo(HashSet()) { it.cursor }
    return current + more.filter { known.add(it.cursor) }
}

/**
 * The list after reading its newest page again ([page]) while it may hold older pages too: the
 * page, then what the list held below it, with the list's cursor for more. Where the page does not
 * reach what the list held (more new entries than a page), only the page, so nothing is skipped.
 */
internal fun managementRefreshedLogs(
    current: List<ManagementLogEntry>,
    currentNext: Long?,
    page: ManagementLogsPage
): ManagementLogsPage {
    val fresh = page.logs.distinctBy { it.cursor }
    if (fresh.isEmpty() || page.nextCursor == null) return ManagementLogsPage(fresh, page.nextCursor)
    val cursors = fresh.mapTo(HashSet()) { it.cursor }
    if (current.none { it.cursor in cursors }) return ManagementLogsPage(fresh, page.nextCursor)
    // Below the page by the list's own order (the server's: by when each entry happened, since
    // 1.4.0), not by cursor: an entry that reached the server late has a higher cursor than the
    // entries around it, and a cursor test dropped it from the list on every refresh.
    val lastHeld = current.indexOfLast { it.cursor in cursors }
    val older = current.drop(lastHeld + 1).filter { it.cursor !in cursors }
    return if (older.isEmpty()) ManagementLogsPage(fresh, page.nextCursor) else ManagementLogsPage(fresh + older, currentNext)
}

// ---- the requests -----------------------------------------------------------------------------------

private fun managementRequestBody(build: JSONObject.() -> Unit): JSONObject = JSONObject().apply {
    put("request_id", java.util.UUID.randomUUID().toString())
    build()
}

internal suspend fun ManagementApi.fetchCommandList(recentSeconds: Int = 600): ManagementCommandList =
    parseManagementCommandList(call("GET", "/api/queue-management/commands?recent_seconds=${recentSeconds.coerceIn(1, 3600)}"))

/**
 * Takes back [commandId] while the terminal has not taken it. A refusal throws
 * [ManagementApiException]: COMMAND_ALREADY_CLAIMED with the server's sentence, COMMAND_FINISHED
 * with the command itself.
 */
internal suspend fun ManagementApi.cancelCommand(commandId: String): ManagementQueuedCommand =
    parseManagementQueuedCommand(JSONObject(call("POST", "/api/queue-management/commands/$commandId/cancel")))

/** UPDATE_VENUE_NAMES: only the names given are sent. */
internal suspend fun ManagementApi.updateVenueNames(venueName: String?, terminalName: String?): ManagementCommandResult =
    parseCommandResult(
        call("PATCH", "/api/queue-management/terminal-names", managementRequestBody {
            venueName?.let { put("venue_name", it.trim()) }
            terminalName?.let { put("terminal_name", it.trim()) }
        })
    )

/** SET_TERMINAL_SIZE: [level] an index of TERMINAL_SIZE_LEVELS. */
internal suspend fun ManagementApi.setTerminalSize(level: Int): ManagementCommandResult =
    parseCommandResult(call("PATCH", "/api/queue-management/terminal-size", managementRequestBody { put("size_level", level) }))

/** CHECK_FOR_UPDATE: the terminal checks and shows its usual prompt; installing stays on site. */
internal suspend fun ManagementApi.requestTerminalUpdateCheck(): ManagementCommandResult =
    parseCommandResult(call("POST", "/api/queue-management/terminal-update-check", managementRequestBody {}))

/** CREATE_PLAYER_PROFILE; the server gives the profile its ID. */
internal suspend fun ManagementApi.createPlayerProfile(
    nickname: String,
    gender: String,
    defaultPreference: String,
    qqNumber: String?,
    qqVisibility: String
): ManagementCommandResult = parseCommandResult(
    call("POST", "/api/queue-management/profiles", managementRequestBody {
        put("nickname", nickname.trim())
        put("gender", gender)
        put("default_preference", defaultPreference)
        qqNumber?.trim()?.takeIf { it.isNotEmpty() }?.let {
            put("qq_number", it)
            put("qq_visibility", qqVisibility)
        }
    })
)

/** UPDATE_PLAYER_PROFILE with a new QQ number (empty clears it) and, where it changed, its visibility. */
internal suspend fun ManagementApi.updateProfileQq(profileId: String, qqNumber: String?, qqVisibility: String?): ManagementCommandResult =
    parseCommandResult(
        call("PATCH", "/api/queue-management/profiles/$profileId", managementRequestBody {
            qqNumber?.let { put("qq_number", it.trim()) }
            qqVisibility?.let { put("qq_visibility", it) }
        })
    )

/** UNBIND_PLAYER_ACCOUNT. */
internal suspend fun ManagementApi.unbindPlayerAccount(profileId: String): ManagementCommandResult =
    parseCommandResult(call("POST", "/api/queue-management/profiles/$profileId/unbind-account", managementRequestBody {}))

/** Done by the server alone: the number of sessions it ended, where it says. */
internal suspend fun ManagementApi.signOutEverywhere(profileId: String): Int? {
    val answer = JSONObject(call("POST", "/api/queue-management/profiles/$profileId/sign-out-everywhere", managementRequestBody {}))
    return listOf("count", "revoked_count", "signed_out", "session_count")
        .firstOrNull { answer.has(it) && !answer.isNull(it) }
        ?.let { answer.optInt(it, -1) }
        ?.takeIf { it >= 0 }
}

/**
 * 在所有设备上取消记住 (1.4.0): every device that keeps this profile without an account stops
 * showing it. Done by the server alone; the number of devices, where it says.
 */
internal suspend fun ManagementApi.forgetProfileEverywhere(profileId: String): Int? {
    val answer = JSONObject(call("POST", "/api/queue-management/profiles/$profileId/forget-everywhere", managementRequestBody {}))
    return answer.optInt("ended_count", -1).takeIf { it >= 0 }
}

/** ROLLBACK_PREVIEW: only reads; follow the command for its result_payload. */
internal suspend fun ManagementApi.requestRollbackPreview(queueId: String, eventId: String): ManagementCommandResult =
    parseCommandResult(
        call("POST", "/api/queue-management/rollback-previews", managementRequestBody {
            put("queue_id", queueId)
            put("event_id", eventId)
        })
    )

/** ROLLBACK_APPLY with the newest entry the preview was read at. */
internal suspend fun ManagementApi.applyRollback(queueId: String, eventId: String, expectedLatestEventId: String): ManagementCommandResult =
    parseCommandResult(
        call("POST", "/api/queue-management/rollbacks", managementRequestBody {
            put("queue_id", queueId)
            put("event_id", eventId)
            put("expected_latest_event_id", expectedLatestEventId)
        })
    )

/**
 * The queue action BATCH_CREATE_TEMPORARY_REGISTRATIONS (count temporary registrations on
 * [machine] at once, numbered as the terminal numbers them), sent with the machine's positions as
 * every queue action is (terminalQueueAction).
 */
internal suspend fun ManagementApi.batchCreateTemporaryRegistrations(
    overview: ManagementOverview,
    machine: ManagementMachine,
    count: Int
): ManagementCommandResult {
    val stableId = machine.stableId ?: throw ManagementApiException(409, "无法确认目标机台，请刷新后重试。")
    val body = managementRequestBody {
        put("expected_queue_id", overview.queueId)
        put("expected_queue_revision", overview.queueRevision)
        put("expected_machine_configuration_revision", overview.machineConfigurationRevision)
        put("expected_management_policy_revision", overview.terminalPolicy.revision)
        put("action", MANAGEMENT_BATCH_CREATE_ACTION)
        put("machine_id", machine.id)
        put("expected_machine_stable_id", stableId)
        put("expected_playing_registration_ids", JSONArray(machine.playing.map(ManagementRegistration::registrationId)))
        put(
            "expected_waiting_positions",
            JSONArray().apply {
                machine.waitingPositions.forEach { position ->
                    put(JSONArray(position.registrations.map(ManagementRegistration::registrationId)))
                }
            }
        )
        put("registration_ids", JSONArray())
        put("count", count)
        put("start_next_when_playing_becomes_empty", true)
        put("advance_when_playing_empty", false)
        put("reason", "管理端批量创建临时登记")
    }
    return parseCommandResult(call("POST", "/api/queue-management/terminal-actions", body))
}

internal const val MANAGEMENT_BATCH_CREATE_ACTION = "BATCH_CREATE_TEMPORARY_REGISTRATIONS"

// ---- JSON helpers ----------------------------------------------------------------------------------

private fun JSONObject.additionString(name: String): String? =
    if (!has(name) || isNull(name)) null else optString(name).trim().takeIf { it.isNotEmpty() }

private fun JSONObject.additionLong(name: String): Long? =
    if (!has(name) || isNull(name)) null else optLong(name, 0L).takeIf { it > 0L }

private fun JSONObject.additionInt(name: String): Int? =
    if (!has(name) || isNull(name)) null else optInt(name, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
