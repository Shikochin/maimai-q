package com.abcccc.maimaiqueue

/*
 * The filters of 操作日志 on every client (docs/plans/log-categories-titles-2026-12.md 一, approved
 * 2026-12-15): 机台, 类别 and 来源, each starting with 全部. The names and the lines under them in
 * the phone sheets are the same on the player app, the management app and the website.
 */

/**
 * 类别: what the operation is about. The server gives each entry its group (operation_group) and
 * the terminal works it out the same way (auditLogGroup). 玩家资料 is on the terminal and the
 * management side only.
 */
enum class AuditLogGroup(val label: String, val description: String) {
    JOIN_LEAVE("加入和离开", "包括加入排队、签到、退出排队和移除登记。"),
    PLAYING("游玩位置", "包括结束本轮、进入游玩位置、推进至指定等待位置、撤回至等待顺序和补入至游玩位置。"),
    POSTPONE_NO_SHOW("延后游玩和未到场", "包括暂缓一次、轮空一次、暂时离开和记录未到场。"),
    TRANSFER_ADJUST("转至和调整", "包括转至其他机台、调整等待顺序、组成固定组合和更改游玩偏好。"),
    VENUE("机厅", "包括开启和关闭登记排队，以及机台停止使用和恢复正常使用。"),
    PLAYER_PROFILE("玩家资料", "包括创建、修改和删除玩家资料。");

    companion object {
        /** The groups a client offers: 玩家资料 only where the terminal's own records are read. */
        fun offered(withPlayerProfiles: Boolean): List<AuditLogGroup> =
            entries.filter { withPlayerProfiles || it != PLAYER_PROFILE }

        fun of(name: String?): AuditLogGroup? = entries.firstOrNull { it.name == name }
    }
}

/** One choice of a log filter: the value sent or compared, its name, and the line under it in a sheet. */
data class LogFilterOption(val value: String, val label: String, val description: String? = null)

/** The value of 全部 in every filter. */
const val LOG_FILTER_ALL = "ALL"

/**
 * 来源 after 全部 (log categories 三). 管理端 lists the management app and the web console together;
 * 移动端 and 网页端 also list the scan joins before 1.4.0, which did not say which client scanned.
 * QQ Bot is not among them while the Bot is paused (maintainer 2026-12-15).
 */
val LOG_SOURCE_FILTER_OPTIONS = listOf(
    LogFilterOption("ON_SITE_TERMINAL", "现场终端", "在现场终端执行的操作。"),
    // 网页端 and 移动端 as one (1.4.1, maintainer 2026-12-15: “区分这两者并没有必要”).
    LogFilterOption("MOBILE_DEVICE", "移动设备", "在移动设备上执行的操作，包括扫码加入排队。"),
    LogFilterOption("MANAGEMENT_APP", "管理端", "管理员在管理端执行的操作。"),
    LogFilterOption("SYSTEM_AUTOMATIC", "系统", "系统按排队规则自动执行的操作。")
)

/** The 来源 of an entry as rows write it, by the server's operation_source. */
fun logSourceWord(operationSource: String?): String = when (operationSource) {
    "ON_SITE_TERMINAL" -> "现场终端"
    "MOBILE_APP" -> "移动端"
    "WEBSITE_REMOTE" -> "网页端"
    "MANAGEMENT_APP", "MANAGEMENT_WEB" -> "管理端"
    "SYSTEM_AUTOMATIC" -> "系统"
    "QQ_BOT" -> "QQ Bot"
    "MOBILE_DEVICE" -> "移动设备"
    null, "" -> "未知来源"
    else -> operationSource
}

/** The sources 移动设备 stands for: the player app, the website, and a scan join before 1.4.0. */
private val MOBILE_DEVICE_SOURCES = setOf("MOBILE_APP", "WEBSITE_REMOTE", "MOBILE_DEVICE")

/**
 * The 来源 of an entry in a list's row: 网页端 and 移动端 are one 移动设备 there (1.4.1); an
 * opened entry still says which ([logSourceWord]).
 */
fun logSourceRowWord(operationSource: String?): String =
    if (operationSource in MOBILE_DEVICE_SOURCES) "移动设备" else logSourceWord(operationSource)

/** Whether an entry from [operationSource] is listed under the source filter [filter]. */
fun logSourceMatches(operationSource: String?, filter: String): Boolean = when (filter) {
    LOG_FILTER_ALL -> true
    "MANAGEMENT_APP", "MANAGEMENT_WEB" -> operationSource == "MANAGEMENT_APP" || operationSource == "MANAGEMENT_WEB"
    "MOBILE_DEVICE", "MOBILE_APP", "WEBSITE_REMOTE" -> operationSource in MOBILE_DEVICE_SOURCES
    else -> operationSource == filter
}
