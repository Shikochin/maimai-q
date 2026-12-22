package com.abcccc.maimaiqueue

import com.abcccc.maimaiqueue.phone.registrationLogTitle
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** 查看日志 in a registration's menu (maintainer, 1.0.0 list item 3; mockup approved 2026-11-28). */
class RegistrationLogTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun at(day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(2026, 11, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private val kai = Registration(
        key = 7,
        displayId = "Kai",
        preference = PlayPreference.SOLO,
        createdAtMillis = at(27, 20, 20)
    )

    private fun entry(
        title: String,
        atMillis: Long,
        keys: List<Int>,
        queueId: String? = "queue-1",
        category: AuditLogCategory = AuditLogCategory.MACHINE_A,
        machineName: String? = "左侧·机台 A",
        source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL
    ) = AuditLogEntry(
        id = title + atMillis,
        timestampMillis = atMillis,
        category = category,
        title = title,
        detail = "$title 的内容",
        source = source,
        queueId = queueId,
        affectedRegistrationKeys = keys,
        machineName = machineName
    )

    @Test
    fun onlyThisRegistrationOfThisQueueFromItsCreationNewestFirst() {
        val entries = listOf(
            entry("登记已创建", at(27, 20, 20), listOf(7)),
            entry("游玩偏好已更改", at(28, 14, 56), listOf(7), source = AuditLogSource.WEBSITE_REMOTE),
            entry("另一份登记", at(28, 15, 0), listOf(8)),
            // The same key in an earlier queue, and before this registration existed.
            entry("旧队列", at(28, 15, 1), listOf(7), queueId = "queue-0"),
            entry("更早的登记", at(27, 19, 0), listOf(7)),
            entry("本轮已结束，下一轮已开始", at(28, 15, 40), listOf(3, 7, 9)),
            entry("机台以外的变动", at(28, 15, 41), listOf(7), category = AuditLogCategory.SYSTEM, machineName = null),
            // Every start of the app restores the whole queue: not part of one registration's log.
            entry("上次队列已恢复", at(28, 15, 42), listOf(3, 7, 8), category = AuditLogCategory.SYSTEM, machineName = null)
                .copy(publicEventType = PublicQueueEventType.QUEUE_RESTORED)
        )
        val lines = registrationLogLines(entries, "queue-1", kai, nowMillis = at(28, 16, 0), zone = zone)
        assertEquals(
            listOf("机台以外的变动", "本轮已结束，下一轮已开始", "游玩偏好已更改", "登记已创建"),
            lines.map(RegistrationLogLine::title)
        )
        assertEquals("15:40", lines[1].time)
        assertEquals("左侧·机台 A　现场终端", lines[1].meta)
        // A row says 移动设备 for the website and the player app (1.4.1); the opened entry says which.
        assertEquals("左侧·机台 A　移动设备", lines[2].meta)
        assertEquals("11 月 27 日 20:20", lines[3].time)
        // An entry outside the machines names only who did it.
        assertEquals("现场终端", lines[0].meta)
    }

    @Test
    fun aRollbackStaysInTheLogOfEachRegistrationItChanged() {
        // Review 2026-12-16: unlike 上次队列已恢复, it names only the registrations it changed.
        val entries = listOf(
            entry("登记已创建", at(28, 9, 0), listOf(7)),
            entry(ROLLBACK_LOG_TITLE, at(28, 9, 30), listOf(7), category = AuditLogCategory.SYSTEM, machineName = null)
                .copy(publicEventType = PublicQueueEventType.QUEUE_RESTORED),
            entry(QUEUE_RESTORED_AFTER_RESTART_TITLE, at(28, 9, 40), listOf(3, 7), category = AuditLogCategory.SYSTEM, machineName = null)
                .copy(publicEventType = PublicQueueEventType.QUEUE_RESTORED)
        )
        val lines = registrationLogLines(entries, "queue-1", kai, nowMillis = at(28, 10, 0), zone = zone)
        assertEquals(listOf(ROLLBACK_LOG_TITLE, "登记已创建"), lines.map(RegistrationLogLine::title))
    }

    @Test
    fun anEntryWithoutAMachineNameFallsBackToTheMachineLetter() {
        val lines = registrationLogLines(
            listOf(entry("登记已创建", at(28, 9, 5), listOf(7), category = AuditLogCategory.MACHINE_B, machineName = null)),
            "queue-1",
            kai,
            nowMillis = at(28, 10, 0),
            zone = zone
        )
        assertEquals("机台 B　现场终端", lines.single().meta)
        assertEquals("09:05", lines.single().time)
    }

    @Test
    fun theWordsOfTheLog() {
        assertEquals("查看日志", REGISTRATION_LOG_ACTION)
        assertEquals("“北川”的登记日志", registrationLogTitle("北川"))
        assertEquals("这份登记还没有日志。", REGISTRATION_LOG_EMPTY)
    }
}
