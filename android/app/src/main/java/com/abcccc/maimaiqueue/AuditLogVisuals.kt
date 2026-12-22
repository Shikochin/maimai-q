package com.abcccc.maimaiqueue

import com.abcccc.maimaiqueue.phone.LogDiagramMachine
import com.abcccc.maimaiqueue.phone.LogDiagramPosition
import com.abcccc.maimaiqueue.phone.LogDiagramTile
import com.abcccc.maimaiqueue.phone.LogDiagramTone
import com.abcccc.maimaiqueue.phone.LogOutcomeLine
import com.abcccc.maimaiqueue.phone.LogRowContent
import com.abcccc.maimaiqueue.phone.LogTile
import com.abcccc.maimaiqueue.phone.LogTileKind
import java.time.Instant
import java.time.ZoneId

/*
 * What the visual operation log draws (docs/plans/log-visualisation-2026-12.md, approved
 * 2026-12-14): which operation an entry is (its icon), the registrations it concerns as name
 * tiles, and the queue right after it (这项操作刚完成时). The terminal works these out when it
 * writes an entry; the server keeps them and every client draws them the same way.
 */

/**
 * Which operation a log entry is. The first fourteen are the names of the operation icons
 * ([OperationIcon]); the rest have no icon. Titles map to these in [auditLogOperation], which
 * also serves entries written before 1.4.0 (cloud-server has the same table).
 */
object AuditLogOperation {
    const val END_ROUND = "END_ROUND"
    const val ENTER_PLAYING = "ENTER_PLAYING"
    const val CHECK_IN = "CHECK_IN"
    const val POSTPONE = "POSTPONE"
    const val TRANSFER = "TRANSFER"
    const val CHANGE_PREFERENCE = "CHANGE_PREFERENCE"
    const val FORM_PAIR = "FORM_PAIR"
    const val DISSOLVE_PAIR = "DISSOLVE_PAIR"
    const val LEAVE_QUEUE = "LEAVE_QUEUE"
    const val REMOVE_REGISTRATION = "REMOVE_REGISTRATION"
    const val NO_SHOW = "NO_SHOW"
    const val RETURN_TO_WAITING = "RETURN_TO_WAITING"
    const val MOVE_INTO_PLAYING = "MOVE_INTO_PLAYING"
    const val ADVANCE_TO_POSITION = "ADVANCE_TO_POSITION"
    const val REGISTRATION_ADDED = "REGISTRATION_ADDED"
    const val ONLINE_REGISTRATION_ADDED = "ONLINE_REGISTRATION_ADDED"
    const val QUEUE_REORDERED = "QUEUE_REORDERED"
    const val OTHER = "OTHER"
}

/*
 * Log titles from 1.4.0 name the operation, as its button and icon do (docs/plans/
 * log-categories-titles-2026-12.md 四, maintainer 2026-12-15: “这些标题也不太好听”): no 已, no
 * subject 登记, no comma, and 自动 in front of what the rules did. Entries are written so, and older
 * ones are read so ([modernAuditLogTitle]), so a list never mixes the two. cloud-server has the
 * same tables; both are tested against src/test/resources/log-title-fixtures.json.
 */
private val AUDIT_LOG_TITLE_RENAMES = mapOf(
    "登记已创建" to "加入排队",
    // 1.4.0 and 1.4.1 wrote these two (maintainer 2026-12-16: the button players tap is 加入排队).
    "创建登记" to "加入排队",
    "创建线上登记" to "线上加入排队",
    "批量登记已创建" to "批量创建临时登记",
    "线上登记已创建" to "线上加入排队",
    "线上登记已完成签到" to "签到",
    "登记已退出排队" to "退出排队",
    "登记已移除" to "移除登记",
    "本轮登记已移除" to "移除本轮登记",
    "未签到登记已自动移除" to "自动移除登记",
    "线上登记签到超时" to "自动移除登记",
    "已达轮空上限，登记已移除" to "自动移除登记",
    "暂时离开已达轮空上限" to "自动移除登记",
    "本轮已结束" to "结束本轮",
    "游玩位置已更新" to "进入游玩位置",
    "游玩登记已撤回至等待顺序" to "撤回至等待顺序",
    "登记已撤回至等待顺序" to "撤回至等待顺序",
    "等待登记已补入至游玩位置" to "补入至游玩位置",
    "指定等待位置已进入游玩位置" to "推进至指定等待位置",
    "游玩位置已校正" to "推进至指定等待位置",
    "本轮计时已重置" to "重新开始游玩计时",
    "待签到计时已重新开始" to "重新开始待签到计时",
    "机台全部计时已重新开始" to "重新开始全部计时",
    // 1.4.0 to 1.4.3 named these two otherwise than the 管理端 buttons (review 2026-12-21).
    "重新开始本轮计时" to "重新开始游玩计时",
    "重新开始机台全部计时" to "重新开始全部计时",
    "登记将暂缓一次" to "暂缓一次",
    "登记将轮空一次" to "轮空一次",
    "登记已设为暂时离开" to "暂时离开",
    "暂缓一次已取消" to "取消暂缓一次",
    "轮空一次已取消" to "取消轮空一次",
    "暂时离开已取消" to "取消暂时离开",
    "未签到，已轮空一次" to "自动轮空一次",
    "暂缓一次已完成" to "自动解除暂缓一次",
    "暂缓一次、轮空一次或暂时离开状态已更新" to "更改延后游玩",
    "未到场，已暂缓一次" to "记录未到场并暂缓一次",
    "未到场，将暂缓一次" to "记录未到场并暂缓一次",
    // 暂缓一次 chosen, and used up at once because nobody could take the turn (review 2026-12-16).
    "未到场，本次机会已跳过" to "记录未到场并暂缓一次",
    "未到场，已移至队尾" to "记录未到场并移至队尾",
    "未到场，已移除登记" to "记录未到场并移除登记",
    "未到场，登记已移除" to "记录未到场并移除登记",
    "未到场处理已完成" to "记录未到场",
    "未到场状态已更新" to "记录未到场",
    "未到场记录已清除" to "自动清除未到场记录",
    "登记已转至其他机台" to "转至其他机台",
    "等待顺序已调整" to "调整等待顺序",
    "队列位置已调整" to "调整等待顺序",
    "固定组合已建立" to "组成固定组合",
    "固定组合已解除" to "解除固定组合",
    "固定组合已修改" to "更改固定组合",
    "游玩偏好已更改" to "更改游玩偏好",
    // Part of 本次游玩偏好, named as its pending command is (copy consistency 2026-12-21).
    "两台机台之间的安排已更改" to "更改游玩偏好",
    "登记昵称已修改" to "修改登记昵称",
    "登记资料已更新" to "修改登记资料",
    "登记已认领" to "认领登记",
    "线上登记签到状态已更新" to "更改签到状态",
    "队列已更新" to "更改队列",
    "登记排队已开启" to "开启登记排队",
    "登记排队已重新开启" to "开启登记排队",
    "登记排队已关闭" to "关闭登记排队",
    "营业结束，登记排队已关闭" to "自动关闭登记排队",
    "机台已停止使用" to "停止使用",
    "机台已恢复正常使用" to "恢复正常使用",
    "上次队列已恢复" to "恢复上次队列",
    "已开始新的队列" to "开始新的队列",
    "排队状态已回溯" to "回溯排队状态",
    "操作已撤销" to "撤销操作",
    "无法撤销这次操作" to "撤销操作未执行",
    "本次操作未执行" to "操作未执行",
    "本次调整未执行" to "调整未执行",
    "营业时间已更新" to "更改营业时间",
    "应用设置已更新" to "更改设置",
    "机厅身份已重新绑定" to "重新绑定机厅身份",
    "管理端操作已执行" to "执行管理端操作",
    "玩家资料已创建" to "创建玩家资料",
    "玩家资料已修改" to "修改玩家资料",
    "玩家资料已删除" to "删除玩家资料",
    "玩家账户绑定已解除" to "解除玩家账户绑定",
    "玩家资料已从服务端同步" to "从服务端同步玩家资料"
)

/** Titles with a machine or a count in them, and what they become. */
private val AUDIT_LOG_TITLE_PATTERNS: List<Pair<Regex, String>> = listOf(
    Regex("^(?:多份)?登记已转至 ?(.+)$") to "转至 $1",
    Regex("^登记已自动转至 ?(.+)$") to "自动转至 $1",
    Regex("^登记已回到 ?(.+)$") to "回到 $1",
    Regex("^登记可能自动转至 ?(.+)$") to "可能自动转至 $1",
    Regex("^(?:轮空一次|暂时离开)，已轮空 \\d+ 次$") to "自动轮空一次",
    Regex("^游玩位置 [A-J] 已校正$") to "推进至指定等待位置",
    Regex("^.+ 已停止使用$") to "停止使用",
    Regex("^.+ 已恢复正常使用$") to "恢复正常使用"
)

/** Titles of terminals before 1.4.0 began with the machine: “左侧·机台 A：……”, “左侧·机台 A 的本轮已结束”. */
private val AUDIT_LOG_TITLE_MACHINE_PREFIX = Regex("^(?:[^：]{0,40}·)?机台 [A-J](?:：| ?的)(.+)$")

internal const val AUDIT_LOG_UNDO_TITLE_PREFIX = "撤销："

/** A title as 1.4.0 writes it (plan 四); one the tables do not know is left as it is. */
fun modernAuditLogTitle(title: String): String {
    val bare = compactAppMiddleDotSpacing(title).trim()
    if (bare.startsWith(AUDIT_LOG_UNDO_TITLE_PREFIX) && bare.length > AUDIT_LOG_UNDO_TITLE_PREFIX.length) {
        return AUDIT_LOG_UNDO_TITLE_PREFIX + modernAuditLogTitle(bare.removePrefix(AUDIT_LOG_UNDO_TITLE_PREFIX))
    }
    if (bare.endsWith("的本轮已结束")) return "结束本轮"
    AUDIT_LOG_TITLE_RENAMES[bare]?.let { return it }
    AUDIT_LOG_TITLE_PATTERNS.forEach { (pattern, replacement) ->
        if (pattern.matches(bare)) return pattern.replace(bare, replacement)
    }
    return bare
}

/** An entry's title as a list shows it: without the machine an older terminal wrote in front, in the words of 1.4.0. */
fun shownAuditLogTitle(title: String, vararg machineLabels: String?): String {
    // An undo is “撤销：” and the title of what it undid, which has its own machine and words.
    val compacted = compactAppMiddleDotSpacing(title).trim()
    if (compacted.startsWith(AUDIT_LOG_UNDO_TITLE_PREFIX) && compacted.length > AUDIT_LOG_UNDO_TITLE_PREFIX.length) {
        return AUDIT_LOG_UNDO_TITLE_PREFIX +
            shownAuditLogTitle(compacted.removePrefix(AUDIT_LOG_UNDO_TITLE_PREFIX), *machineLabels)
    }
    val withoutMachine = auditLogTitleWithoutMachine(title, *machineLabels)
    val bare = AUDIT_LOG_TITLE_MACHINE_PREFIX.matchEntire(withoutMachine)?.groupValues?.get(1)?.trim()
        ?: withoutMachine
    return modernAuditLogTitle(bare)
}

/** A title as 1.4.0 writes it: entries before 1.4.0 began with the machine (plan 二.3, 决定 4). */
fun auditLogTitleWithoutMachine(title: String, vararg machineLabels: String?): String {
    val compacted = compactAppMiddleDotSpacing(title)
    machineLabels.filterNotNull().map(::compactAppMiddleDotSpacing).filter(String::isNotBlank)
        .forEach { label ->
            listOf("$label：", "$label 的", "${label}的").forEach { prefix ->
                if (compacted.startsWith(prefix) && compacted.length > prefix.length) {
                    return compacted.removePrefix(prefix).trim()
                }
            }
        }
    return compacted
}

private val AUDIT_LOG_POSTPONE_TITLES = setOf(
    "暂缓一次",
    "轮空一次",
    "暂时离开",
    "取消暂缓一次",
    "取消轮空一次",
    "取消暂时离开",
    "自动轮空一次",
    "自动解除暂缓一次",
    "更改延后游玩"
)

private val AUDIT_LOG_TITLE_OPERATIONS = mapOf(
    "结束本轮" to AuditLogOperation.END_ROUND,
    "仅结束本轮" to AuditLogOperation.END_ROUND,
    "进入游玩位置" to AuditLogOperation.ENTER_PLAYING,
    "签到" to AuditLogOperation.CHECK_IN,
    "转至其他机台" to AuditLogOperation.TRANSFER,
    "更改游玩偏好" to AuditLogOperation.CHANGE_PREFERENCE,
    "更改两台机台之间的安排" to AuditLogOperation.CHANGE_PREFERENCE,
    "组成固定组合" to AuditLogOperation.FORM_PAIR,
    "解除固定组合" to AuditLogOperation.DISSOLVE_PAIR,
    "退出排队" to AuditLogOperation.LEAVE_QUEUE,
    "移除登记" to AuditLogOperation.REMOVE_REGISTRATION,
    "移除本轮登记" to AuditLogOperation.REMOVE_REGISTRATION,
    "自动移除登记" to AuditLogOperation.REMOVE_REGISTRATION,
    "撤回至等待顺序" to AuditLogOperation.RETURN_TO_WAITING,
    "补入至游玩位置" to AuditLogOperation.MOVE_INTO_PLAYING,
    "推进至指定等待位置" to AuditLogOperation.ADVANCE_TO_POSITION,
    "加入排队" to AuditLogOperation.REGISTRATION_ADDED,
    "批量创建临时登记" to AuditLogOperation.REGISTRATION_ADDED,
    "线上加入排队" to AuditLogOperation.ONLINE_REGISTRATION_ADDED,
    "调整等待顺序" to AuditLogOperation.QUEUE_REORDERED
)

/** The operation of an entry with this title, old or new (plan 二.3). */
fun auditLogOperation(title: String): String {
    val bare = shownAuditLogTitle(title)
    AUDIT_LOG_TITLE_OPERATIONS[bare]?.let { return it }
    return when {
        bare in AUDIT_LOG_POSTPONE_TITLES -> AuditLogOperation.POSTPONE
        bare.startsWith("转至 ") || bare.startsWith("自动转至 ") ||
            bare.startsWith("回到 ") || bare.startsWith("可能自动转至 ") -> AuditLogOperation.TRANSFER
        bare.startsWith("记录未到场") -> AuditLogOperation.NO_SHOW
        else -> AuditLogOperation.OTHER
    }
}

private val AUDIT_LOG_OPERATION_GROUPS = mapOf(
    AuditLogOperation.REGISTRATION_ADDED to AuditLogGroup.JOIN_LEAVE,
    AuditLogOperation.ONLINE_REGISTRATION_ADDED to AuditLogGroup.JOIN_LEAVE,
    AuditLogOperation.CHECK_IN to AuditLogGroup.JOIN_LEAVE,
    AuditLogOperation.LEAVE_QUEUE to AuditLogGroup.JOIN_LEAVE,
    AuditLogOperation.REMOVE_REGISTRATION to AuditLogGroup.JOIN_LEAVE,
    AuditLogOperation.END_ROUND to AuditLogGroup.PLAYING,
    AuditLogOperation.ENTER_PLAYING to AuditLogGroup.PLAYING,
    AuditLogOperation.RETURN_TO_WAITING to AuditLogGroup.PLAYING,
    AuditLogOperation.MOVE_INTO_PLAYING to AuditLogGroup.PLAYING,
    AuditLogOperation.ADVANCE_TO_POSITION to AuditLogGroup.PLAYING,
    AuditLogOperation.POSTPONE to AuditLogGroup.POSTPONE_NO_SHOW,
    AuditLogOperation.NO_SHOW to AuditLogGroup.POSTPONE_NO_SHOW,
    AuditLogOperation.TRANSFER to AuditLogGroup.TRANSFER_ADJUST,
    AuditLogOperation.QUEUE_REORDERED to AuditLogGroup.TRANSFER_ADJUST,
    AuditLogOperation.FORM_PAIR to AuditLogGroup.TRANSFER_ADJUST,
    AuditLogOperation.DISSOLVE_PAIR to AuditLogGroup.TRANSFER_ADJUST,
    AuditLogOperation.CHANGE_PREFERENCE to AuditLogGroup.TRANSFER_ADJUST
)

private val AUDIT_LOG_TITLE_GROUPS = mapOf(
    "重新开始游玩计时" to AuditLogGroup.PLAYING,
    "重新开始待签到计时" to AuditLogGroup.PLAYING,
    "重新开始全部计时" to AuditLogGroup.PLAYING,
    "自动清除未到场记录" to AuditLogGroup.POSTPONE_NO_SHOW,
    "修改登记昵称" to AuditLogGroup.TRANSFER_ADJUST,
    "修改登记资料" to AuditLogGroup.TRANSFER_ADJUST,
    "认领登记" to AuditLogGroup.TRANSFER_ADJUST,
    "更改签到状态" to AuditLogGroup.TRANSFER_ADJUST,
    "更改固定组合" to AuditLogGroup.TRANSFER_ADJUST,
    "更改队列" to AuditLogGroup.TRANSFER_ADJUST,
    "创建玩家资料" to AuditLogGroup.PLAYER_PROFILE,
    "修改玩家资料" to AuditLogGroup.PLAYER_PROFILE,
    "删除玩家资料" to AuditLogGroup.PLAYER_PROFILE,
    "从服务端同步玩家资料" to AuditLogGroup.PLAYER_PROFILE
)

/** The 类别 of an entry: by its operation, else by its title; the rest is 机厅 (the server's log_entry_group). */
fun auditLogGroup(operation: String?, title: String, playerProfileRecord: Boolean = false): AuditLogGroup {
    if (playerProfileRecord) return AuditLogGroup.PLAYER_PROFILE
    val shown = shownAuditLogTitle(title)
    // An undo is 机厅 (撤销操作, plan 一), whatever the operation it undid; its entry may still
    // carry that operation.
    if (shown.startsWith(AUDIT_LOG_UNDO_TITLE_PREFIX)) return AuditLogGroup.VENUE
    return AUDIT_LOG_OPERATION_GROUPS[operation ?: auditLogOperation(title)]
        ?: AUDIT_LOG_TITLE_GROUPS[shown]
        ?: AuditLogGroup.VENUE
}

internal val AuditLogEntry.group: AuditLogGroup
    get() = auditLogGroup(operation, title, category == AuditLogCategory.PLAYER_PROFILE)

/** What became of a registration an entry concerns: the colour of its name tile (plan 二.2). */
enum class AuditSubjectOutcome {
    /** Concerned, its state unchanged (转至, 组成固定组合): grey. */
    UNCHANGED,
    /** In the playing position after it: blue. */
    PLAYING,
    /** An online registration waiting for its check-in: cyan. */
    PENDING_CHECK_IN,
    /** 将暂缓一次, 将轮空一次, 暂时离开: orange. */
    POSTPONED,
    /** A no-show was recorded: red. */
    NO_SHOW,
    /** Just created or just checked in: green outline. */
    NEW,
    /** Removed, left the queue or removed automatically: red, struck through. */
    REMOVED,
    /** Its round ended and it left the queue: grey. */
    ENDED
}

/** One name tile of a log row: one registration, or the two of a fixed pair. */
data class AuditLogSubject(
    val registrationKeys: List<Int>,
    val names: List<String>,
    val outcome: AuditSubjectOutcome
)

/** The colour of a registration tile in the diagram, as the queue page colours it. */
enum class AuditLayoutTone { NORMAL, NEW, POSTPONED, PENDING_CHECK_IN, NO_SHOW, REMOVED, ENDED }

/** A registration in the diagram: its public nickname and the small line of its queue tile. */
data class AuditLayoutTile(
    val registrationKey: Int,
    val name: String,
    val state: String,
    val tone: AuditLayoutTone = AuditLayoutTone.NORMAL,
    /** Concerned by the operation: drawn in black, the others dimmed. */
    val involved: Boolean = false
)

/** A position of the diagram, as the queue page draws it. */
data class AuditLayoutPosition(
    /** 游玩位置 A, 位置 A1; for one that left, 原游玩位置 A or 原 A3. */
    val label: String,
    val tiles: List<AuditLayoutTile>,
    val playing: Boolean = false,
    /** Where the registrations concerned were before it, such as 原 A1; null when they did not move. */
    val previous: String? = null,
    /** Registrations that left this machine: the dashed box below the queue. */
    val departed: Boolean = false
)

data class AuditLayoutMachine(
    val machineId: String,
    /** The machine as the queue page names it, such as 左侧·机台 A. */
    val name: String,
    val positions: List<AuditLayoutPosition>
)

/** The queue right after an operation, on the machines it concerns (at most two). */
data class AuditLogLayout(val machines: List<AuditLayoutMachine>)

internal const val MAX_AUDIT_LOG_SUBJECTS = 12
internal const val MAX_AUDIT_LAYOUT_MACHINES = 2
internal const val MAX_AUDIT_LAYOUT_POSITIONS = 30
internal const val MAX_AUDIT_LAYOUT_DEPARTED = 10

internal fun AuditLogCategory.machineIdName(): String? =
    name.removePrefix("MACHINE_").takeIf { it != name }

/**
 * Adds [AuditLogEntry.subjects] and [AuditLogEntry.layout] to the entries one operation wrote,
 * from the queues before and after it ([before] and [after] by machine id, such as "A").
 * Outcome entries ([AuditLogEntry.parentId] set) get no layout of their own: they show their
 * main entry's. [machineName] names a machine as the queue page does.
 */
internal fun withAuditLogVisuals(
    entries: List<AuditLogEntry>,
    before: Map<String, MachineQueue>,
    after: Map<String, MachineQueue>,
    machineName: (String) -> String
): List<AuditLogEntry> {
    if (entries.none { it.affectedRegistrationKeys.isNotEmpty() }) return entries
    // When the order changes the log names every registration (each one's 查看日志 keeps the
    // entry); the picture leaves out those that only moved up behind the others (plan 五:
    // 其他登记是灰字; T1).
    // A reorder by hand moves the ones it moves forward too: there every changed place counts.
    val shifted = if (entries.any { it.operation == AuditLogOperation.QUEUE_REORDERED }) {
        emptySet()
    } else {
        auditShiftedOnlyKeys(before, after)
    }
    fun drawnKeys(entry: AuditLogEntry): List<Int> =
        entry.affectedRegistrationKeys.filter { it !in shifted }.ifEmpty { entry.affectedRegistrationKeys }
    val involved = entries.flatMap(::drawnKeys).toSet()
    // The operation each concerned registration took part in, to tell 已移除 from 本轮已结束.
    val operationByKey = buildMap {
        entries.forEach { entry ->
            entry.affectedRegistrationKeys.forEach { key -> putIfAbsent(key, entry.operation) }
        }
    }
    val snapshot = AuditQueueChange(before, after, operationByKey)
    return entries.map { entry ->
        if (entry.affectedRegistrationKeys.isEmpty() || entry.subjects.isNotEmpty()) return@map entry
        if (entry.isWholeQueueRestoreForVisuals()) {
            // 上次队列已恢复 says nothing about any one registration (each one's 查看日志 leaves
            // it out): the row keeps its sentence; opened, it draws the queue as it came back,
            // nobody marked as new.
            val keys = entry.affectedRegistrationKeys
            return@map entry.copy(
                layout = entry.layout ?: snapshot.layout(null, keys, keys.toSet(), machineName, restored = true)
            )
        }
        val keys = drawnKeys(entry)
        val subjects = snapshot.subjects(keys)
        val layout = if (entry.parentId == null && entry.layout == null && subjects.isNotEmpty()) {
            snapshot.layout(entry.category.machineIdName(), keys, involved, machineName)
        } else {
            entry.layout
        }
        entry.copy(subjects = subjects, layout = layout)
    }
}

/**
 * The registrations that stayed on their machine unchanged and only moved up (or stayed): nobody
 * got ahead of them who was not ahead before. One that others passed, or that went back, is
 * concerned, and so is one whose own state or playing position changed.
 */
internal fun auditShiftedOnlyKeys(
    before: Map<String, MachineQueue>,
    after: Map<String, MachineQueue>
): Set<Int> = buildSet {
    before.forEach { (machineId, old) ->
        val new = after[machineId] ?: return@forEach
        val oldOrder = old.allRegistrations
        val newOrder = new.allRegistrations
        val oldByKey = oldOrder.associateBy(Registration::key)
        val oldPlaying = old.playing.mapTo(mutableSetOf(), Registration::key)
        newOrder.forEachIndexed { index, registration ->
            val key = registration.key
            if (oldByKey[key] != registration) return@forEachIndexed
            if ((key in oldPlaying) != new.playing.any { it.key == key }) return@forEachIndexed
            val aheadBefore = oldOrder.takeWhile { it.key != key }.mapTo(mutableSetOf(), Registration::key)
            if (newOrder.take(index).all { it.key in aheadBefore }) add(key)
        }
    }
}

/** 上次队列已恢复 after a restart, as opposed to a restore on one machine (undoing a removal). */
private fun AuditLogEntry.isWholeQueueRestoreForVisuals(): Boolean =
    category == AuditLogCategory.SYSTEM && publicEventType == PublicQueueEventType.QUEUE_RESTORED

private class AuditQueueChange(
    val before: Map<String, MachineQueue>,
    val after: Map<String, MachineQueue>,
    val operationByKey: Map<Int, String?>
) {
    private fun locate(queues: Map<String, MachineQueue>, key: Int): Pair<String, Registration>? =
        queues.entries.firstNotNullOfOrNull { (machineId, queue) ->
            queue.allRegistrations.firstOrNull { it.key == key }?.let { machineId to it }
        }

    private fun wasPlaying(key: Int): Boolean =
        before.values.any { queue -> queue.playing.any { it.key == key } }

    /** For a registration that is in no queue after the operation. */
    private fun departedOutcome(key: Int): AuditSubjectOutcome = when (operationByKey[key]) {
        AuditLogOperation.REMOVE_REGISTRATION,
        AuditLogOperation.LEAVE_QUEUE,
        AuditLogOperation.NO_SHOW -> AuditSubjectOutcome.REMOVED
        else -> if (wasPlaying(key)) AuditSubjectOutcome.ENDED else AuditSubjectOutcome.REMOVED
    }

    private fun outcome(key: Int): AuditSubjectOutcome? {
        val old = locate(before, key)
        val new = locate(after, key) ?: return old?.let { departedOutcome(key) }
        val (machineId, registration) = new
        val previous = old?.second
        val playingNow = after[machineId]?.playing?.any { it.key == key } == true
        return when {
            previous == null ->
                if (registration.requiresOnSiteCheckIn) {
                    AuditSubjectOutcome.PENDING_CHECK_IN
                } else {
                    AuditSubjectOutcome.NEW
                }
            previous.requiresOnSiteCheckIn && !registration.requiresOnSiteCheckIn -> AuditSubjectOutcome.NEW
            registration.noShowCount > previous.noShowCount -> AuditSubjectOutcome.NO_SHOW
            playingNow && !wasPlaying(key) -> AuditSubjectOutcome.PLAYING
            registration.absenceStatus != QueueAbsenceStatus.NONE &&
                (registration.absenceStatus != previous.absenceStatus ||
                    registration.temporaryAwaySkippedTurns != previous.temporaryAwaySkippedTurns) ->
                AuditSubjectOutcome.POSTPONED
            else -> AuditSubjectOutcome.UNCHANGED
        }
    }

    fun subjects(keys: List<Int>): List<AuditLogSubject> {
        val result = mutableListOf<AuditLogSubject>()
        val done = mutableSetOf<Int>()
        keys.distinct().forEach { key ->
            if (key in done) return@forEach
            val registration = locate(after, key)?.second ?: locate(before, key)?.second ?: return@forEach
            val outcome = outcome(key) ?: return@forEach
            done += key
            // The two of a fixed pair share one tile.
            val partner = registration.fixedPartnerKey
                ?.takeIf { it in keys && it !in done }
                ?.let { partnerKey -> locate(after, partnerKey)?.second ?: locate(before, partnerKey)?.second }
            if (partner != null) {
                done += partner.key
                result += AuditLogSubject(
                    listOf(registration.key, partner.key),
                    listOf(registration.displayId, partner.displayId),
                    outcome
                )
            } else {
                result += AuditLogSubject(listOf(registration.key), listOf(registration.displayId), outcome)
            }
        }
        return result.take(MAX_AUDIT_LOG_SUBJECTS)
    }

    /** 游玩位置 A, or the waiting position such as A3, of every registration in [queues]. */
    private fun shortLabels(queues: Map<String, MachineQueue>): Map<Int, String> = buildMap {
        queues.forEach { (machineId, queue) ->
            queue.playing.forEach { put(it.key, "游玩位置 $machineId") }
            queue.waitingProjection(includeCommonPlayPreview = false).positions
                .forEachIndexed { index, position ->
                    position.registrations.forEach { put(it.key, "$machineId${index + 1}") }
                }
        }
    }

    private fun previousLabel(short: String): String =
        if (short.startsWith("游玩位置")) "原$short" else "原 $short"

    fun layout(
        entryMachineId: String?,
        entryKeys: List<Int>,
        involved: Set<Int>,
        machineName: (String) -> String,
        /** The whole queue came back after a restart: nobody is new. */
        restored: Boolean = false
    ): AuditLogLayout? {
        val machineIds = buildList {
            entryMachineId?.takeIf { it in after || it in before }?.let(::add)
            entryKeys.forEach { key ->
                listOfNotNull(locate(before, key)?.first, locate(after, key)?.first).forEach { machineId ->
                    if (machineId !in this) add(machineId)
                }
            }
        }.take(MAX_AUDIT_LAYOUT_MACHINES)
        if (machineIds.isEmpty()) return null
        val beforeLabels = shortLabels(before)
        val afterLabels = shortLabels(after)
        val machines = machineIds.map { machineId ->
            val queue = after[machineId] ?: MachineQueue()
            fun tile(registration: Registration, departedState: String? = null): AuditLayoutTile {
                val isInvolved = registration.key in involved
                val outcome = if (isInvolved) outcome(registration.key) else null
                return AuditLayoutTile(
                    registrationKey = registration.key,
                    name = registration.displayId,
                    state = departedState ?: auditLayoutTileState(registration),
                    tone = when {
                        departedState != null ->
                            if (outcome == AuditSubjectOutcome.REMOVED) AuditLayoutTone.REMOVED else AuditLayoutTone.ENDED
                        registration.requiresOnSiteCheckIn -> AuditLayoutTone.PENDING_CHECK_IN
                        registration.absenceStatus != QueueAbsenceStatus.NONE -> AuditLayoutTone.POSTPONED
                        outcome == AuditSubjectOutcome.NEW && !restored -> AuditLayoutTone.NEW
                        registration.noShowCount > 0 -> AuditLayoutTone.NO_SHOW
                        else -> AuditLayoutTone.NORMAL
                    },
                    involved = isInvolved
                )
            }
            fun previous(registrations: List<Registration>): String? =
                registrations.firstNotNullOfOrNull { registration ->
                    if (registration.key !in involved) return@firstNotNullOfOrNull null
                    val was = beforeLabels[registration.key] ?: return@firstNotNullOfOrNull null
                    previousLabel(was).takeIf { was != afterLabels[registration.key] }
                }
            val positions = buildList {
                add(
                    AuditLayoutPosition(
                        label = "游玩位置 $machineId",
                        tiles = queue.playing.map { tile(it) },
                        playing = true,
                        previous = previous(queue.playing)
                    )
                )
                queue.waitingProjection(includeCommonPlayPreview = false).positions
                    .forEachIndexed { index, position ->
                        add(
                            AuditLayoutPosition(
                                label = "位置 $machineId${index + 1}",
                                tiles = position.registrations.map { tile(it) },
                                previous = previous(position.registrations)
                            )
                        )
                    }
            }.take(MAX_AUDIT_LAYOUT_POSITIONS)
            // The registrations that left this machine, by the position they left.
            val afterKeys = queue.allRegistrations.mapTo(mutableSetOf(), Registration::key)
            val departed = (before[machineId]?.allRegistrations.orEmpty())
                .filter { it.key !in afterKeys }
                .groupBy { beforeLabels[it.key].orEmpty() }
                .map { (short, registrations) ->
                    AuditLayoutPosition(
                        label = previousLabel(short),
                        tiles = registrations.map { registration ->
                            val destination = locate(after, registration.key)?.first
                            val state = when {
                                destination != null -> "已转至 ${machineName(destination)}"
                                operationByKey[registration.key] == AuditLogOperation.LEAVE_QUEUE -> "已退出排队"
                                departedOutcome(registration.key) == AuditSubjectOutcome.ENDED -> "本轮已结束"
                                else -> "已移除"
                            }
                            tile(registration, state).let {
                                if (destination != null) it.copy(tone = AuditLayoutTone.ENDED) else it
                            }
                        },
                        departed = true
                    )
                }
                .take(MAX_AUDIT_LAYOUT_DEPARTED)
            AuditLayoutMachine(machineId, machineName(machineId), positions + departed)
        }
        return AuditLogLayout(machines)
    }
}

/** The small line of a registration tile, as the queue page writes it. */
internal fun auditLayoutTileState(registration: Registration): String = when {
    registration.requiresOnSiteCheckIn -> "线上登记·待签到"
    registration.absenceStatus == QueueAbsenceStatus.DEFER_ONE_ROUND -> "将暂缓一次"
    registration.absenceStatus == QueueAbsenceStatus.SKIP_ONE_TURN -> "将轮空一次"
    registration.absenceStatus == QueueAbsenceStatus.TEMPORARILY_AWAY -> "暂时离开"
    registration.noShowCount > 0 -> "未到场 ${registration.noShowCount} 次"
    registration.fixedPartnerKey != null -> "固定组合"
    registration.preference == PlayPreference.SOLO -> "单人游玩"
    else -> "允许他人加入"
}

/*
 * The same shape is kept on the terminal (registration keys) and uploaded (public registration
 * ids, [registrationId]); cloud-server/app.py `normalize_event_visuals` checks it.
 */

internal fun auditSubjectsToJson(
    subjects: List<AuditLogSubject>,
    registrationId: (Int) -> Any
): org.json.JSONArray = org.json.JSONArray().apply {
    subjects.take(MAX_AUDIT_LOG_SUBJECTS).forEach { subject ->
        put(
            org.json.JSONObject()
                .put("registration_ids", org.json.JSONArray(subject.registrationKeys.map(registrationId)))
                .put("names", org.json.JSONArray(subject.names))
                .put("outcome", subject.outcome.name)
        )
    }
}

internal fun auditLayoutToJson(
    layout: AuditLogLayout,
    registrationId: (Int) -> Any
): org.json.JSONObject = org.json.JSONObject().put(
    "machines",
    org.json.JSONArray().apply {
        layout.machines.take(MAX_AUDIT_LAYOUT_MACHINES).forEach { machine ->
            put(
                org.json.JSONObject()
                    .put("machine_id", machine.machineId)
                    .put("name", machine.name)
                    .put(
                        "positions",
                        org.json.JSONArray().apply {
                            machine.positions.forEach { position ->
                                put(
                                    org.json.JSONObject()
                                        .put("label", position.label)
                                        .put("playing", position.playing)
                                        .put("departed", position.departed)
                                        .put("previous", position.previous ?: org.json.JSONObject.NULL)
                                        .put(
                                            "tiles",
                                            org.json.JSONArray().apply {
                                                position.tiles.forEach { tile ->
                                                    put(
                                                        org.json.JSONObject()
                                                            .put("registration_id", registrationId(tile.registrationKey))
                                                            .put("name", tile.name)
                                                            .put("state", tile.state)
                                                            .put("tone", tile.tone.name)
                                                            .put("involved", tile.involved)
                                                    )
                                                }
                                            }
                                        )
                                )
                            }
                        }
                    )
            )
        }
    }
)

/** The subjects as this terminal keeps them (registration keys); empty when unreadable. */
internal fun auditSubjectsFromJson(source: org.json.JSONArray?): List<AuditLogSubject> {
    if (source == null) return emptyList()
    return runCatching {
        buildList {
            for (index in 0 until source.length()) {
                val item = source.optJSONObject(index) ?: continue
                val keys = item.optJSONArray("registration_ids") ?: continue
                val names = item.optJSONArray("names") ?: continue
                val outcome = enumValues<AuditSubjectOutcome>().firstOrNull {
                    it.name == item.optString("outcome")
                } ?: continue
                val keyList = (0 until keys.length()).map { keys.getInt(it) }
                val nameList = (0 until names.length()).map { names.getString(it) }
                if (keyList.isEmpty() || keyList.size != nameList.size) continue
                add(AuditLogSubject(keyList, nameList, outcome))
            }
        }
    }.getOrDefault(emptyList())
}

/** The layout as this terminal keeps it; null when absent or unreadable. */
internal fun auditLayoutFromJson(source: org.json.JSONObject?): AuditLogLayout? {
    if (source == null) return null
    return runCatching {
        val machines = source.getJSONArray("machines")
        AuditLogLayout(
            (0 until machines.length()).map { machineIndex ->
                val machine = machines.getJSONObject(machineIndex)
                val positions = machine.getJSONArray("positions")
                AuditLayoutMachine(
                    machineId = machine.getString("machine_id"),
                    name = machine.getString("name"),
                    positions = (0 until positions.length()).map { positionIndex ->
                        val position = positions.getJSONObject(positionIndex)
                        val tiles = position.getJSONArray("tiles")
                        AuditLayoutPosition(
                            label = position.getString("label"),
                            playing = position.optBoolean("playing"),
                            departed = position.optBoolean("departed"),
                            previous = position.optString("previous")
                                .takeIf { !position.isNull("previous") && it.isNotBlank() },
                            tiles = (0 until tiles.length()).map { tileIndex ->
                                val tile = tiles.getJSONObject(tileIndex)
                                AuditLayoutTile(
                                    registrationKey = tile.getInt("registration_id"),
                                    name = tile.getString("name"),
                                    state = tile.getString("state"),
                                    tone = enumValues<AuditLayoutTone>().firstOrNull {
                                        it.name == tile.optString("tone")
                                    } ?: AuditLayoutTone.NORMAL,
                                    involved = tile.optBoolean("involved")
                                )
                            }
                        )
                    }
                )
            }
        ).takeIf { it.machines.isNotEmpty() }
    }.getOrNull()
}

// ---------------------------------------------------------------------------------------------
// What the terminal's pages show of it (AuditLogScreen, 查看日志): the shared parts of ui-common.
// ---------------------------------------------------------------------------------------------

/** A row of a log list: an entry and the entries it caused, shown under it (plan 二.4). */
internal data class AuditLogListRow(val entry: AuditLogEntry, val outcomes: List<AuditLogEntry>)

/** The rows of [entries]: an entry whose cause is listed goes under it; the order is kept. */
internal fun nestAuditLogEntries(entries: List<AuditLogEntry>): List<AuditLogListRow> {
    val ids = entries.mapTo(HashSet(), AuditLogEntry::id)
    fun isOutcome(entry: AuditLogEntry) = entry.parentId != null && entry.parentId != entry.id && entry.parentId in ids
    val outcomes = entries.filter(::isOutcome).groupBy { it.parentId }
    return entries.filterNot(::isOutcome).map { AuditLogListRow(it, outcomes[it.id].orEmpty()) }
}

private val AUDIT_LOG_WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** The heading of a day of the list: 今天, 昨天, 12 月 11 日 周五, or with the year when it is another. */
internal fun auditLogDayLabel(millis: Long, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    if (date == today) return "今天"
    if (date == today.minusDays(1)) return "昨天"
    val text = "${date.monthValue} 月 ${date.dayOfMonth} 日 ${AUDIT_LOG_WEEKDAYS[date.dayOfWeek.value - 1]}"
    return if (date.year == today.year) text else "${date.year} 年 $text"
}

/** The time of a row: 22:47. */
internal fun auditLogClockText(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    return "%02d:%02d".format(time.hour, time.minute)
}

/** The time of an opened entry: 今天 22:42, 12 月 11 日 21:12 (the day heading without its weekday). */
internal fun auditLogEntryTimeText(millis: Long, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    "${auditLogDayLabel(millis, nowMillis, zone).replace(Regex(" 周[一二三四五六日]$"), "")} ${auditLogClockText(millis, zone)}"

/** The icon of an entry's operation, when it has one (plan 二.3). */
internal fun auditLogIcon(entry: AuditLogEntry): OperationIcon? = auditLogIcon(entry.operation, entry.title)

/**
 * The icon of a log entry from its operation, or from its title when it kept none: the terminal's
 * own log and the management app's (the server's) use the same.
 */
internal fun auditLogIcon(operation: String?, title: String): OperationIcon? {
    // An entry written before 1.4.0 kept no operation: its title says which it was, so that a
    // 结束本轮 of last month has the same icon as today's (maintainer, 2026-12-22: “注意登记日志的icon”).
    return when (val shown = operation ?: auditLogOperation(title)) {
        // Every way of joining shows the plus of 加入排队 (batch creation and online joins included).
        AuditLogOperation.REGISTRATION_ADDED, AuditLogOperation.ONLINE_REGISTRATION_ADDED -> OperationIcon.JOIN_QUEUE
        // The one title of old entries for both 组成 and 解除固定组合: the fixed pair's link.
        AuditLogOperation.OTHER -> OperationIcon.FORM_PAIR.takeIf { shownAuditLogTitle(title) == "更改固定组合" }
        else -> OperationIcon.entries.firstOrNull { it.name == shown }
    }
}

internal fun AuditLogEntry.logTiles(): List<LogTile> = subjects.map { subject ->
    LogTile(subject.names, LogTileKind.of(subject.outcome.name))
}

/** A row of the visual log; [machineLabel] is the entry's machine, 机厅 or 玩家资料. */
internal fun AuditLogListRow.content(machineLabel: String, zone: ZoneId = ZoneId.systemDefault()): LogRowContent =
    LogRowContent(
        clock = auditLogClockText(entry.timestampMillis, zone),
        icon = auditLogIcon(entry),
        title = entry.title,
        tiles = entry.logTiles(),
        sentence = entry.detail,
        outcomes = outcomes.map { LogOutcomeLine(it.title, it.logTiles()) },
        meta = "$machineLabel·${auditLogSourceRowLabel(entry.source)}"
    )

/** The queue right after [entry]: its own, or for an outcome its main entry's (kept in [all]). */
internal fun auditLogDetailLayout(entry: AuditLogEntry, all: List<AuditLogEntry>): AuditLogLayout? =
    entry.layout ?: entry.parentId?.let { id -> all.firstOrNull { it.id == id }?.layout }

/** An entry of a terminal before 1.4.0 kept no positions: it says so instead of the diagram (P3). */
internal fun auditLogKeptNoPositions(entry: AuditLogEntry): Boolean =
    entry.operation == null && entry.affectedRegistrationKeys.isNotEmpty() && entry.category.machineIdName() != null

internal fun AuditLogLayout.diagramMachines(): List<LogDiagramMachine> = machines.map { machine ->
    LogDiagramMachine(
        machine.name,
        machine.positions.map { position ->
            LogDiagramPosition(
                position.label,
                position.previous,
                position.playing,
                position.departed,
                position.tiles.map { tile ->
                    LogDiagramTile(tile.name, tile.state, LogDiagramTone.of(tile.tone.name), tile.involved)
                }
            )
        }
    )
}

/** A line of a registration's log as a menu row shows it (MenuParts.kt in ui-common). */
internal fun RegistrationLogLine.menuLogItem(): MenuLogItem = MenuLogItem(
    title = shownAuditLogTitle(title),
    clock = entry?.let { auditLogClockText(it.timestampMillis) } ?: time,
    icon = entry?.let(::auditLogIcon),
    timestampMillis = entry?.timestampMillis
)
