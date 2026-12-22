package com.abcccc.maimaiqueue

import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the management app follows an operation and words a failure (end-to-end findings, 2026-12-13). */
class ManagementFollowTest {
    @Test
    fun networkFailuresAreWordedLikeTheTerminalNeverInTheSystemsEnglish() {
        val fallback = "请求没有送达服务端，请稍后再试。"
        assertEquals("无法连接服务端。", managementFailureText(ConnectException("Failed to connect to localhost/127.0.0.1:8794"), fallback))
        assertEquals("连接服务端超时。", managementFailureText(SocketTimeoutException("timeout"), fallback))
        assertEquals("无法解析服务端地址。", managementFailureText(UnknownHostException("example.invalid"), fallback))
        assertEquals(fallback, managementFailureText(java.io.IOException("unexpected end of stream"), fallback))
        assertEquals(fallback, managementFailureText(IllegalStateException("Expected BEGIN_OBJECT"), fallback))
        assertEquals("现场终端暂未同步。", managementFailureText(ManagementApiException(404, "现场终端暂未同步。"), fallback))
    }

    @Test
    fun theOverviewCountsOnceTheTerminalSaysItHandledTheCommand() {
        val command = "00000000-0000-0000-0000-0000000009A1"
        // An upload built before the command, received after it was completed: not yet.
        val before = parseOverview("""{"venue": {}, "queue": {"received_at": 1005000, "handled_command_ids": []}}""")
        assertFalse(managementOverviewShows(before, command, 1_000_000L))
        val after = parseOverview(
            """{"venue": {}, "queue": {"received_at": 1000000, "handled_command_ids": ["${command.lowercase()}"]}}"""
        )
        assertTrue(managementOverviewShows(after, command, 1_000_000L))
    }

    @Test
    fun withoutHandledCommandsTheOverviewMustBeReceivedInALaterSecond() {
        val sameSecond = parseOverview("""{"venue": {}, "queue": {"received_at": 1000000}}""")
        assertEquals(null, sameSecond.handledCommandIds)
        assertFalse(managementOverviewShows(sameSecond, "00000000-0000-0000-0000-0000000009a1", 1_000_000L))
        val later = parseOverview("""{"venue": {}, "queue": {"received_at": 1001000, "handled_command_ids": null}}""")
        assertTrue(managementOverviewShows(later, "00000000-0000-0000-0000-0000000009a1", 1_000_000L))
    }

    @Test
    fun machineLevelActionsMatchTheServersListAndSendNoRegistration() {
        // The server refuses registration IDs on these (这项机台操作不接受登记编号。): 结束本轮 was
        // refused every time because the sheet sent the players' IDs.
        val server = File("../../cloud-server/app.py").takeIf { it.exists() }?.readText() ?: return
        val block = Regex("""machine_only_actions = \{([^}]*)\}""").find(server)!!.groupValues[1]
        val serverActions = Regex("\"([A-Z_]+)\"").findAll(block).map { it.groupValues[1] }.toSet()
        assertEquals(serverActions, MANAGEMENT_MACHINE_ONLY_ACTIONS.map { it.name }.toSet())
        assertTrue(ManagementQueueAction.FINISH_ROUND.machineOnly)
        assertFalse(ManagementQueueAction.DEFER_ONE_ROUND.machineOnly)
    }

    @Test
    fun aManagementOperationIsLoggedAsTheTerminalLogsItsOwn() {
        ManagementQueueAction.entries.forEach { action ->
            val title = managementQueueActionLogTitle(action)
            assertFalse(title, title.startsWith("管理端"))
            // 仅结束本轮 has only the 1.4.0 words (1.4.1): it was written as 本轮已结束 before.
            assertTrue(title, title.contains("已") || title.startsWith("登记将") || title == AUDIT_LOG_END_ROUND_ONLY_TITLE)
            assertFalse(title, title.endsWith("。"))
        }
        assertEquals("登记已设为暂时离开", managementQueueActionLogTitle(ManagementQueueAction.TEMPORARILY_LEAVE))
        assertEquals("暂缓一次已取消", managementQueueActionLogTitle(ManagementQueueAction.CANCEL_DEFER_ONE_ROUND))
        // 仅结束本轮 is not 结束本轮 (maintainer 2026-12-15: “每条日志都应该精准的是那一个操作”).
        assertEquals("仅结束本轮", shownAuditLogTitle(managementQueueActionLogTitle(ManagementQueueAction.END_ROUND_ONLY)))
        assertEquals("结束本轮", shownAuditLogTitle(managementQueueActionLogTitle(ManagementQueueAction.FINISH_ROUND)))
    }

    @Test
    fun aPanelKeepsItsLastWordWithItsFullStop() {
        assertEquals(
            "这名玩家轮到时不在现场，可在此记录未到\u2060场\u2060。",
            managementPanelDescription("这名玩家轮到时不在现场，可在此记录未到场。")
        )
        // An ending with Latin text keeps its spacing, so it is left as it is.
        assertEquals("将这份登记移入游玩位置 A", managementPanelDescription("将这份登记移入游玩位置 A"))
        assertEquals("短句。", managementPanelDescription("短句。"))
    }

    @Test
    fun factsWrapOnlyAfterTheirDots() {
        assertEquals(
            listOf("09:05创建·", "位置 A2·", "约 12 分钟后游玩"),
            managementFactPieces(listOf("09:05创建", "", "位置 A2", "约 12 分钟后游玩"))
        )
        // The title helper keeps Chinese text together and reads as before.
        val title = managementKeptTogether("开始下一轮？")
        assertEquals("开始下一轮？", title.replace("\u2060", ""))
    }
}
