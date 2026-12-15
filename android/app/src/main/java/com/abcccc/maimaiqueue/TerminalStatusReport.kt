package com.abcccc.maimaiqueue

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

/**
 * What every upload of the terminal carries privately for 管理端 besides the queue
 * (docs/plans/management-additions-api-2026-12.md 四, 六, 八). None of it goes into the public
 * queue data: the server keeps it apart, as it keeps handled_command_ids.
 */
internal data class TerminalPrivateUploadExtras(
    val terminalStatus: JSONObject? = null,
    val rollback: JSONObject? = null,
    /** Whether to add private_events, the terminal's own records (八). */
    val privateEvents: Boolean = true
)

/** The terminal_status of an upload (四). */
internal data class TerminalStatusReport(
    val batteryPercent: Int?,
    val charging: Boolean?,
    val appVersion: String,
    val appBuild: Int,
    val deviceModel: String,
    val androidVersion: String,
    /** What the screen shows as the reason of the latest failed sync; null once syncing works. */
    val lastSyncError: String?,
    val sizeLevel: Int,
    /** How many sizes there are, so that the server refuses a level beyond them (contract 补充 3). */
    val sizeLevelCount: Int = TERMINAL_SIZE_LEVELS.size,
    val terminalName: String?,
    val capturedAtMillis: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("battery_percent", batteryPercent ?: JSONObject.NULL)
        put("charging", charging ?: JSONObject.NULL)
        put("app_version", appVersion)
        put("app_build", appBuild)
        put("device_model", deviceModel.take(MAX_STATUS_TEXT_LENGTH))
        put("android_version", androidVersion.take(MAX_STATUS_TEXT_LENGTH))
        put(
            "last_sync_error",
            lastSyncError?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_SYNC_ERROR_LENGTH)
                ?: JSONObject.NULL
        )
        put("size_level", sizeLevel)
        put("size_level_count", sizeLevelCount)
        put("terminal_name", terminalName?.trim()?.takeIf { it.isNotEmpty() } ?: JSONObject.NULL)
        put("captured_at", capturedAtMillis)
    }
}

private const val MAX_STATUS_TEXT_LENGTH = 64
private const val MAX_SYNC_ERROR_LENGTH = 300

/** The battery from the sticky ACTION_BATTERY_CHANGED broadcast; nulls where it says nothing. */
internal fun readTerminalBattery(context: Context): Pair<Int?, Boolean?> {
    val intent = runCatching {
        context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    if (intent != null) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
        val charging = when {
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL -> true
            plugged > 0 -> true
            status >= 0 || plugged == 0 -> false
            else -> null
        }
        return percent to charging
    }
    val manager = context.getSystemService(BatteryManager::class.java) ?: return null to null
    val capacity = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return capacity.takeIf { it in 0..100 } to manager.isCharging
}

internal fun currentTerminalStatusReport(
    context: Context,
    terminalName: String?,
    lastSyncError: String?,
    capturedAtMillis: Long = System.currentTimeMillis()
): TerminalStatusReport {
    val (percent, charging) = readTerminalBattery(context)
    return TerminalStatusReport(
        batteryPercent = percent,
        charging = charging,
        appVersion = BuildConfig.VERSION_NAME,
        appBuild = BuildConfig.VERSION_CODE,
        deviceModel = Build.MODEL.orEmpty(),
        androidVersion = Build.VERSION.RELEASE.orEmpty(),
        lastSyncError = lastSyncError,
        sizeLevel = TerminalSizePreference.level.intValue,
        terminalName = terminalName,
        capturedAtMillis = capturedAtMillis
    )
}

/** What the terminal adds privately to an upload of [state]. */
internal fun terminalPrivateUploadExtras(
    context: Context,
    terminalName: String?,
    lastSyncError: String?,
    rollback: TerminalRollbackStore,
    state: PersistedQueueState,
    auditLogs: List<AuditLogEntry>
): TerminalPrivateUploadExtras = TerminalPrivateUploadExtras(
    terminalStatus = currentTerminalStatusReport(
        context = context,
        terminalName = terminalName,
        lastSyncError = lastSyncError
    ).toJson(),
    rollback = rollback.availability(state.queueId, state.registrationOpen, auditLogs).toJson()
)

/**
 * The reason of a failed sync as the screen shows it (the queue upload and 资料与命令同步
 * together), null while syncing works.
 */
internal fun screenSyncFailureReason(
    publicStatus: QueueCloudSyncStatus,
    privateSyncFailureDetail: String?
): String? = combinedQueueCloudSyncStatus(publicStatus, privateSyncFailureDetail)
    .takeIf { it.phase == QueueCloudSyncPhase.WAITING_TO_RETRY }
    ?.retryDetail?.trim()?.takeIf { it.isNotEmpty() }

internal enum class PrivateEventKind { SETTINGS, PLAYER_PROFILE, SYSTEM }

/** Settings changes, player profile changes and system records: the entries no player sees. */
internal fun AuditLogEntry.privateEventKind(): PrivateEventKind? = when {
    publicEventType != null -> null
    category == AuditLogCategory.PLAYER_PROFILE -> PrivateEventKind.PLAYER_PROFILE
    title.contains("设置") -> PrivateEventKind.SETTINGS
    else -> PrivateEventKind.SYSTEM
}

internal const val MAX_PRIVATE_EVENTS_PER_SNAPSHOT = 100

/**
 * The terminal's own records for 管理端 (八), newest first, in the format of the public events
 * with `kind`. QQ numbers and other contacts are taken out of the titles and texts: the known
 * numbers of [playerProfiles] and of the entries, and any number written after “QQ”.
 */
internal fun buildPrivateQueueEvents(
    queueId: String,
    auditLogs: List<AuditLogEntry>,
    playerProfiles: List<PlayerProfile>,
    eventJson: (queueId: String, entry: AuditLogEntry) -> JSONObject
): JSONArray {
    val knownNumbers = (
        playerProfiles.mapNotNull { it.normalizedQqNumber() } +
            auditLogs.flatMap { entry -> entry.affectedPlayerContacts.map { it.qqNumber.trim() } }
        )
        .filter { it.length >= 5 }
        .distinct()
        .sortedByDescending { it.length }
    return JSONArray().apply {
        auditLogs.asSequence()
            .mapNotNull { entry -> entry.privateEventKind()?.let { entry to it } }
            .take(MAX_PRIVATE_EVENTS_PER_SNAPSHOT)
            .forEach { (entry, kind) ->
                val cleaned = entry.copy(
                    title = withoutContacts(entry.title, knownNumbers),
                    detail = withoutContacts(entry.detail, knownNumbers),
                    affectedPlayerContacts = emptyList(),
                    playerNotices = emptyList()
                )
                put(eventJson(entry.queueId ?: queueId, cleaned).apply {
                    remove("player_notices")
                    // None of these notifies anyone. A server up to 1.3.0 refuses an empty list
                    // and kept none of them; without the field it reads the category of OTHER.
                    if (optJSONArray("notification_categories")?.length() == 0) remove("notification_categories")
                    put("kind", kind.name)
                })
            }
    }
}

private val QQ_WITH_NUMBER = Regex("(QQ\\s*号?\\s*[:：为是]?\\s*)[0-9]{5,12}", RegexOption.IGNORE_CASE)

/** [text] without QQ numbers: each known number, and any number written right after “QQ”. */
internal fun withoutContacts(text: String, knownNumbers: List<String>): String {
    var cleaned = QQ_WITH_NUMBER.replace(text) { it.groupValues[1].trimEnd() }
    knownNumbers.forEach { number ->
        cleaned = cleaned.replace(Regex("(?<![0-9])${Regex.escape(number)}(?![0-9])"), "")
    }
    return cleaned
}
