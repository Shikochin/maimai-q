package com.abcccc.maimaiqueue

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** terminal_status, rollback and private_events of an upload (management additions 四, 六, 八). */
class TerminalPrivateUploadTest {

    @Test
    fun privateEventsHoldSettingsProfileAndSystemRecordsWithoutQqNumbers() {
        val profiles = listOf(
            PlayerProfile(
                id = "00000000-0000-0000-0000-000000000901",
                nickname = "小林",
                gender = PlayerGender.UNDISCLOSED,
                defaultPreference = ProfilePlayPreference.OPEN_TO_JOIN,
                qqNumber = "12345678",
                createdAtMillis = 1L,
                updatedAtMillis = 1L
            )
        )
        val logs = listOf(
            entry("p1", AuditLogCategory.PLAYER_PROFILE, "玩家资料已修改", "已修改“小林”的玩家资料，QQ 12345678。"),
            entry("s1", AuditLogCategory.SYSTEM, "排队设置已修改", "已允许线上登记。"),
            entry("y1", AuditLogCategory.SYSTEM, "终端已重新启动", "联系 QQ：87654321 的玩家已收到提醒。")
                .copy(affectedPlayerContacts = listOf(AuditPlayerContact(1, "x", "87654321"))),
            entry("q1", AuditLogCategory.MACHINE_A, "登记已加入", "“小林”已加入排队。", PublicQueueEventType.REGISTRATION_ADDED)
        )
        val snapshot = buildQueueSyncSnapshot(
            state = state(),
            terminalId = "terminal-1",
            capturedAtMillis = 2_000L,
            auditLogs = logs,
            playerProfiles = profiles,
            privateExtras = TerminalPrivateUploadExtras(
                terminalStatus = JSONObject().put("battery_percent", 80),
                rollback = RollbackAvailability(QUEUE_ID, 1_000L, "q1").toJson()
            )
        )
        val events = snapshot.getJSONArray("private_events")
        assertEquals(3, events.length())
        val byId = (0 until events.length()).map { events.getJSONObject(it) }
            .associateBy { it.getString("event_id") }
        assertEquals("PLAYER_PROFILE", byId.getValue("p1").getString("kind"))
        assertEquals("SETTINGS", byId.getValue("s1").getString("kind"))
        assertEquals("SYSTEM", byId.getValue("y1").getString("kind"))
        assertFalse(byId.containsKey("q1"))
        val text = events.toString()
        assertFalse(text.contains("12345678"))
        assertFalse(text.contains("87654321"))
        assertFalse(text.contains("player_notices"))
        // The server refuses an empty category list (and up to 1.3.0 kept none of these).
        byId.values.forEach { event -> assertFalse(event.has("notification_categories")) }
        assertTrue(byId.getValue("p1").toString().contains("小林"))

        assertEquals(80, snapshot.getJSONObject("terminal_status").getInt("battery_percent"))
        assertEquals("q1", snapshot.getJSONObject("rollback").getString("latest_event_id"))
        assertEquals(1_000L, snapshot.getJSONObject("rollback").getLong("available_since"))
    }

    @Test
    fun withoutPrivateExtrasTheUploadIsAsBefore() {
        val snapshot = buildQueueSyncSnapshot(state = state(), terminalId = "terminal-1", capturedAtMillis = 2_000L)
        assertFalse(snapshot.has("private_events"))
        assertFalse(snapshot.has("terminal_status"))
        assertFalse(snapshot.has("rollback"))
    }

    @Test
    fun contactsAreTakenOutOfAnyText() {
        assertEquals("QQ 号 的玩家", withoutContacts("QQ 号 123456 的玩家", emptyList()))
        assertEquals("绑定 QQ：。", withoutContacts("绑定 QQ：98765。", emptyList()))
        assertEquals("号码  已更换。", withoutContacts("号码 55556666 已更换。", listOf("55556666")))
        // A longer number that only contains a known one stays.
        assertEquals("编号 1555566667", withoutContacts("编号 1555566667", listOf("55556666")))
    }

    @Test
    fun terminalStatusHasTheContractFields() {
        val json = TerminalStatusReport(
            batteryPercent = 64,
            charging = true,
            appVersion = "1.3.0",
            appBuild = 90,
            deviceModel = "iPlay_20",
            androidVersion = "11",
            lastSyncError = "  ",
            sizeLevel = 2,
            terminalName = "入口终端",
            capturedAtMillis = 3_000L
        ).toJson()
        assertEquals(
            setOf(
                "battery_percent", "charging", "app_version", "app_build", "device_model",
                "android_version", "last_sync_error", "size_level", "size_level_count",
                "terminal_name", "captured_at"
            ),
            json.keys().asSequence().toSet()
        )
        assertEquals(64, json.getInt("battery_percent"))
        assertTrue(json.getBoolean("charging"))
        assertTrue(json.isNull("last_sync_error"))
        assertEquals(2, json.getInt("size_level"))
        assertEquals(7, json.getInt("size_level_count"))
        assertEquals(3_000L, json.getLong("captured_at"))

        val unknown = TerminalStatusReport(
            batteryPercent = null, charging = null, appVersion = "1.3.0", appBuild = 90,
            deviceModel = "x", androidVersion = "11", lastSyncError = "资料与命令同步：连接超时。",
            sizeLevel = 0, terminalName = null, capturedAtMillis = 1L
        ).toJson()
        assertTrue(unknown.isNull("battery_percent"))
        assertTrue(unknown.isNull("charging"))
        assertTrue(unknown.isNull("terminal_name"))
        assertEquals("资料与命令同步：连接超时。", unknown.getString("last_sync_error"))
    }

    @Test
    fun lastSyncErrorIsTheReasonTheScreenShows() {
        val failing = QueueCloudSyncStatus(QueueCloudSyncPhase.WAITING_TO_RETRY, retryDetail = "连接超时。")
        assertEquals("连接超时。", screenSyncFailureReason(failing, null))
        assertEquals("连接超时。资料与命令同步：服务端拒绝了请求。", screenSyncFailureReason(failing, "服务端拒绝了请求。"))
        val privateMessage = "资料与命令同步：服务端拒绝了请求。"
        assertEquals(privateMessage, screenSyncFailureReason(failing.copy(retryDetail = privateMessage), "服务端拒绝了请求。"))
        val working = QueueCloudSyncStatus(QueueCloudSyncPhase.SYNCED)
        assertEquals("资料与命令同步：服务端拒绝了请求。", screenSyncFailureReason(working, "服务端拒绝了请求。"))
        assertEquals(null, screenSyncFailureReason(working, null))
    }

    private fun state() = PersistedQueueState(
        queueId = QUEUE_ID,
        revision = 1L,
        machineA = MachineQueue(),
        machineB = MachineQueue(),
        machineAStatus = MachineStatus(),
        machineBStatus = MachineStatus(),
        registrationOpen = true,
        nextRegistrationKey = 1,
        savedAtMillis = 1_000L
    )

    private fun entry(
        id: String,
        category: AuditLogCategory,
        title: String,
        detail: String,
        type: PublicQueueEventType? = null
    ) = AuditLogEntry(
        id = id,
        timestampMillis = 1_500L,
        category = category,
        title = title,
        detail = detail,
        queueId = QUEUE_ID,
        publicEventType = type
    )

    private companion object {
        const val QUEUE_ID = "00000000-0000-0000-0000-000000000001"
    }
}
