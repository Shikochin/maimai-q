package com.abcccc.maimaiqueue

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The terminal's side of the management additions' commands (management-additions-api-2026-12 五). */
class ManagementTerminalCommandsTest {

    // ---- Parsing ----------------------------------------------------------------------------

    @Test
    fun newCommandTypesAreParsedAndUnknownOnesRefused() {
        val parsed = parseRemoteTerminalCommands(
            """
            {"commands": [
              {"command_id": "${id(1)}", "type": "UPDATE_VENUE_NAMES",
               "payload": {"operation_source": "MANAGEMENT_APP", "operation_client": "WEB", "terminal_name": "入口终端"}},
              {"command_id": "${id(2)}", "type": "SET_TERMINAL_SIZE", "payload": {"size_level": 3}},
              {"command_id": "${id(3)}", "type": "CHECK_FOR_UPDATE", "payload": {}},
              {"command_id": "${id(4)}", "type": "CREATE_PLAYER_PROFILE",
               "payload": {"profile_id": "${id(904)}", "nickname": "阿杰", "gender": "MALE",
                           "default_preference": "SOLO", "qq_number": "123456", "qq_visibility": "TERMINAL_ONLY"}},
              {"command_id": "${id(5)}", "type": "UNBIND_PLAYER_ACCOUNT", "payload": {"profile_id": "${id(905)}"}},
              {"command_id": "${id(6)}", "type": "ROLLBACK_PREVIEW", "payload": {"queue_id": "q", "event_id": "e"}},
              {"command_id": "${id(7)}", "type": "ROLLBACK_APPLY",
               "payload": {"queue_id": "q", "event_id": "e", "expected_latest_event_id": "l"}},
              {"command_id": "${id(8)}", "type": "SOMETHING_NEWER", "payload": {}},
              {"command_id": "not-a-uuid", "type": "SET_TERMINAL_SIZE", "payload": {"size_level": 3}},
              {"command_id": "${id(9)}", "type": "SET_TERMINAL_SIZE", "payload": {"operation_source": "QQ_BOT", "size_level": 3}},
              {"command_id": "${id(10)}", "type": "CREATE_PLAYER_PROFILE", "payload": {"nickname": "缺少编号"}}
            ]}
            """.trimIndent()
        )

        assertEquals(
            listOf(
                UpdateVenueNamesCommand(id(1), "WEB", venueName = null, terminalName = "入口终端"),
                SetTerminalSizeCommand(id(2), null, 3),
                CheckForUpdateCommand(id(3), null),
                CreatePlayerProfileCommand(
                    id(4), null, id(904), "阿杰", PlayerGender.MALE, ProfilePlayPreference.SOLO,
                    "123456", QqVisibility.TERMINAL_ONLY
                ),
                UnbindPlayerAccountCommand(id(5), null, id(905)),
                RollbackPreviewCommand(id(6), null, "q", "e"),
                RollbackApplyCommand(id(7), null, "q", "e", "l"),
                UnsupportedTerminalCommand(id(8), "SOMETHING_NEWER")
            ),
            parsed
        )
        assertEquals(AuditLogSource.MANAGEMENT_WEB, (parsed[0] as ManagementTerminalCommand).managementLogSource)
        assertEquals(AuditLogSource.MANAGEMENT_APP, (parsed[1] as ManagementTerminalCommand).managementLogSource)
    }

    @Test
    fun webManagementCommandsAreLoggedAsTheWebManagementConsole() {
        assertEquals(AuditLogSource.MANAGEMENT_WEB, managementAuditLogSource("WEB"))
        assertEquals(AuditLogSource.MANAGEMENT_APP, managementAuditLogSource(null))
        assertEquals(AuditLogSource.MANAGEMENT_APP, managementAuditLogSource("APP"))
        assertTrue(AuditLogSource.MANAGEMENT_WEB.isManagement)
        assertTrue(AuditLogSource.MANAGEMENT_APP.isManagement)
        assertFalse(AuditLogSource.MOBILE_APP.isManagement)
        val command = SetTerminalSizeCommand(id(1), "WEB", 2)
        assertEquals(AuditLogSource.MANAGEMENT_WEB, command.managementLogSource)
    }

    @Test
    fun unsupportedCommandIsAnsweredAsTooOld() = runBlocking {
        val host = FakeHost()
        val failure = processManagementTerminalCommand(
            UnsupportedTerminalCommand(id(8), "SOMETHING_NEWER"), host, { host.receipts += it; true }
        )
        assertNull(failure)
        assertEquals(listOf(Triple(id(8), false, "现场终端版本过旧，请先更新现场终端。")), host.completed)
        assertEquals("现场终端版本过旧，请先更新现场终端。", host.receipts.single().detail)
    }

    // ---- Names -------------------------------------------------------------------------------

    @Test
    fun namesAreTrimmedAndSavedAndAMissingOneStays() = runBlocking {
        val host = FakeHost()
        val both = executeManagementTerminalCommand(UpdateVenueNamesCommand(id(1), null, "  滨海店 ", " 二号终端 "), host)
        assertEquals(TerminalCommandOutcome(true, "机厅与终端名称已修改。"), both)
        assertEquals("滨海店" to "二号终端", host.savedNames)

        executeManagementTerminalCommand(UpdateVenueNamesCommand(id(2), null, null, "三号终端"), host)
        assertEquals("测试机厅" to "三号终端", host.savedNames)
    }

    @Test
    fun namesThatAreTooLongOrEmptyAreRefusedAndNothingIsSaved() = runBlocking {
        val host = FakeHost()
        suspend fun detail(venue: String?, terminal: String?) =
            executeManagementTerminalCommand(UpdateVenueNamesCommand(id(1), null, venue, terminal), host)
                .also { assertFalse(it.applied) }.detail

        assertEquals("机厅名称最多 40 个字符。", detail("店".repeat(41), null))
        assertEquals("终端名称最多 24 个字符。", detail(null, "端".repeat(25)))
        assertEquals("请填写机厅名称和终端名称。", detail("   ", null))
        assertEquals("请填写机厅名称和终端名称。", detail(null, null))
        assertNull(host.savedNames)
        // The limits themselves are accepted.
        assertTrue(executeManagementTerminalCommand(
            UpdateVenueNamesCommand(id(2), null, "店".repeat(40), "端".repeat(24)), host
        ).applied)
    }

    @Test
    fun namesThatCannotBeWrittenAreRetriedWithoutAnAnswer() = runBlocking {
        val host = FakeHost(saveSucceeds = false)
        val failure = processManagementTerminalCommand(
            UpdateVenueNamesCommand(id(1), null, "滨海店", null), host, { host.receipts += it; true }
        )
        assertEquals("名称暂时无法写入本机，应用将继续重试。", failure)
        assertTrue(host.completed.isEmpty())
        assertTrue(host.receipts.isEmpty())
    }

    // ---- Size and update ---------------------------------------------------------------------

    @Test
    fun sizeLevelIsAppliedWithinTheSevenLevels() = runBlocking {
        val host = FakeHost()
        assertEquals(
            TerminalCommandOutcome(true, "界面大小已修改。"),
            executeManagementTerminalCommand(SetTerminalSizeCommand(id(1), null, 6), host)
        )
        assertEquals(6, host.sizeLevel)
        listOf(-1, 7).forEach { level ->
            val outcome = executeManagementTerminalCommand(SetTerminalSizeCommand(id(2), null, level), host)
            assertEquals(TerminalCommandOutcome(false, "界面大小的档位无效，未应用这次修改。"), outcome)
        }
        assertEquals(6, host.sizeLevel)
    }

    @Test
    fun updateCheckAnswersWhatTheCheckFound() = runBlocking {
        val found = FakeHost(update = true to "发现新版本 1.3.0。")
        assertEquals(
            TerminalCommandOutcome(true, "发现新版本 1.3.0。"),
            executeManagementTerminalCommand(CheckForUpdateCommand(id(1), null), found)
        )
        val failed = FakeHost(update = false to "暂时无法连接服务器，请稍后重试。")
        assertEquals(
            TerminalCommandOutcome(false, "暂时无法连接服务器，请稍后重试。"),
            executeManagementTerminalCommand(CheckForUpdateCommand(id(1), null), failed)
        )
    }

    // ---- Player profiles ---------------------------------------------------------------------

    @Test
    fun profileIsCreatedWithTheServersIdByTheTerminalsRules() = runBlocking {
        val host = FakeHost()
        val outcome = executeManagementTerminalCommand(
            CreatePlayerProfileCommand(
                id(1), "WEB", id(904), "  阿杰 ", PlayerGender.MALE, ProfilePlayPreference.SOLO, "123456"
            ),
            host,
            nowMillis = 5_000L
        )
        assertEquals(TerminalCommandOutcome(true, "“阿杰”的玩家资料已创建。"), outcome)
        val (profile, source, entry) = host.savedProfiles.single()
        assertEquals(id(904), profile.id)
        assertEquals("阿杰", profile.nickname)
        assertEquals("123456", profile.qqNumber)
        assertEquals(QqVisibility.TERMINAL_ONLY, profile.qqVisibility)
        assertEquals(CURRENT_PLAYER_PROFILE_SETUP_VERSION, profile.setupVersion)
        assertEquals(5_000L, profile.createdAtMillis)
        assertEquals(AuditLogSource.MANAGEMENT_WEB, source)
        assertNull(entry)

        // Sent again: answered the same, nothing saved twice.
        host.profiles = listOf(profile)
        val again = executeManagementTerminalCommand(
            CreatePlayerProfileCommand(id(1), "WEB", id(904), "阿杰", PlayerGender.MALE, ProfilePlayPreference.SOLO),
            host
        )
        assertEquals(TerminalCommandOutcome(true, "“阿杰”的玩家资料已创建。"), again)
        assertEquals(1, host.savedProfiles.size)
    }

    @Test
    fun profileCreationRefusesAQqNumberOfAnotherProfileAndOtherBadInput() = runBlocking {
        val host = FakeHost()
        host.profiles = listOf(profile(id(901), "小林", qq = "123456"))
        suspend fun detail(nickname: String, qq: String? = null) = executeManagementTerminalCommand(
            CreatePlayerProfileCommand(id(1), null, id(904), nickname, PlayerGender.FEMALE, ProfilePlayPreference.OPEN_TO_JOIN, qq),
            host
        ).also { assertFalse(it.applied) }.detail

        assertEquals("这个 QQ 已绑定另一份玩家资料。", detail("阿杰", "123456"))
        assertEquals("QQ 号应为 5 至 12 位数字。", detail("阿杰", "12ab"))
        // Without a QQ number, or with a blank one, no profile is created.
        assertEquals("请输入 QQ 号。", detail("阿杰"))
        assertEquals("请输入 QQ 号。", detail("阿杰", ""))
        assertEquals("请输入 QQ 号。", detail("阿杰", "   "))
        assertEquals("请填写玩家昵称。", detail("  "))
        assertEquals("昵称会显示在排队登记中，最多 18 个字符。", detail("名".repeat(19)))
        assertEquals("这个昵称已经存在于玩家资料库或当前队列中。", detail("小林"))
        host.queueNicknames = setOf("阿星")
        assertEquals("这个昵称已经存在于玩家资料库或当前队列中。", detail("阿星"))
        assertTrue(host.savedProfiles.isEmpty())
    }

    @Test
    fun managementMayChangeTheQqNumberOfAProfile() {
        val profiles = listOf(
            profile(id(901), "小林", qq = "123456"),
            profile(id(902), "阿明", qq = "654321"),
            profile(id(903), "阿峰", qq = "777777").copy(webAccountBound = true),
            profile(id(904), "小雨")
        )
        fun update(profileId: String, qq: String) = decidePlayerProfileUpdate(
            PlayerProfileUpdateCommand(
                commandId = id(1),
                profileId = profileId,
                qqNumber = qq,
                source = RemoteQueueOperationSource.MANAGEMENT_APP,
                expectedUpdatedAtMillis = 500L,
                nickname = profiles.single { it.id == profileId }.nickname,
                gender = PlayerGender.UNDISCLOSED,
                defaultPreference = ProfilePlayPreference.OPEN_TO_JOIN,
                qqVisibility = QqVisibility.TERMINAL_ONLY
            ),
            profiles,
            { _, _ -> false },
            nowMillis = 9_000L
        )

        assertEquals(
            PlayerProfileCommandDecision.Reject("这个 QQ 已绑定另一份玩家资料。"),
            update(id(901), "654321")
        )
        assertEquals(
            PlayerProfileCommandDecision.Reject("这份资料已绑定玩家账户，QQ 只能在玩家账户中修改。"),
            update(id(903), "888888")
        )
        val changed = update(id(901), "13579") as PlayerProfileCommandDecision.Apply
        assertEquals("13579", changed.profile.qqNumber)
        // The same number as now changes nothing.
        assertEquals(PlayerProfileCommandDecision.AlreadyApplied, update(id(902), "654321"))
    }

    @Test
    fun managementCannotClearTheQqNumberOfAProfile() {
        val profiles = listOf(profile(id(901), "小林", qq = "123456"), profile(id(904), "小雨"))
        fun update(profileId: String, qq: String) = decidePlayerProfileUpdate(
            PlayerProfileUpdateCommand(
                commandId = id(1),
                profileId = profileId,
                qqNumber = qq,
                source = RemoteQueueOperationSource.MANAGEMENT_APP,
                expectedUpdatedAtMillis = 500L,
                nickname = profiles.single { it.id == profileId }.nickname,
                gender = PlayerGender.UNDISCLOSED,
                defaultPreference = ProfilePlayPreference.OPEN_TO_JOIN,
                qqVisibility = QqVisibility.TERMINAL_ONLY
            ),
            profiles,
            { _, _ -> false },
            nowMillis = 9_000L
        )

        // A profile with a QQ number keeps it: empty or blank is refused.
        assertEquals(PlayerProfileCommandDecision.Reject("请输入 QQ 号。"), update(id(901), ""))
        assertEquals(PlayerProfileCommandDecision.Reject("请输入 QQ 号。"), update(id(901), "   "))
        // A profile without one keeps none when the field is empty, and may be given one.
        assertEquals(PlayerProfileCommandDecision.AlreadyApplied, update(id(904), ""))
        val given = update(id(904), "13579") as PlayerProfileCommandDecision.Apply
        assertEquals("13579", given.profile.qqNumber)
    }

    @Test
    fun unbindingEndsTheAccountBindingAndKeepsTheRest() = runBlocking {
        val host = FakeHost()
        val bound = profile(id(901), "小林", qq = "123456").copy(
            webAccountBound = true,
            terminalEditingAllowed = false,
            visitedVenuesPublic = false,
            webProfileRevision = 4L,
            revision = 3L
        )
        host.profiles = listOf(bound, profile(id(902), "阿明"))

        val outcome = executeManagementTerminalCommand(UnbindPlayerAccountCommand(id(1), null, id(901)), host, 9_000L)
        assertEquals(TerminalCommandOutcome(true, "玩家账户绑定已解除。"), outcome)
        val (profile, _, entry) = host.savedProfiles.single()
        assertFalse(profile.webAccountBound)
        assertTrue(profile.terminalEditingAllowed)
        assertEquals("123456", profile.qqNumber)
        assertFalse(profile.visitedVenuesPublic)
        assertEquals(4L, profile.revision)
        assertEquals("解除玩家账户绑定", entry!!.title) // 1.4.0: the operation's name
        assertEquals("已解除“小林”与玩家账户的绑定。", entry.detail)
        assertEquals(AuditLogCategory.PLAYER_PROFILE, entry.category)
        assertEquals(AuditLogSource.MANAGEMENT_APP, entry.source)

        // Not bound (any more): answered as done, nothing saved, so that the server still ends
        // the account's sessions after a resend.
        assertEquals(
            TerminalCommandOutcome(true, "玩家账户绑定已解除。"),
            executeManagementTerminalCommand(UnbindPlayerAccountCommand(id(2), null, id(902)), host)
        )
        assertEquals(
            TerminalCommandOutcome(false, "玩家资料已不存在。"),
            executeManagementTerminalCommand(UnbindPlayerAccountCommand(id(3), null, id(999)), host)
        )
        assertEquals(1, host.savedProfiles.size)
    }

    // ---- Batch registrations -----------------------------------------------------------------

    @Test
    fun batchCreatesTheRequestedNumberOfRegistrationsInOrder() {
        val state = batchState(waiting = listOf(reg(1, "阿杰")))
        var counter = 0
        val decision = decideManagementQueueAction(
            batchCommand(state, count = 3), state, appliedAtMillis = 5_000L,
            temporaryName = { "临时玩家${++counter}" }
        ) as ManagementQueueActionDecision.Apply

        val waiting = decision.state.queues.getValue("A").waiting
        assertEquals(listOf("阿杰", "临时玩家1", "临时玩家2", "临时玩家3"), waiting.map { it.displayId })
        assertEquals(listOf(1, 2, 3, 4), waiting.map { it.key })
        assertTrue(waiting.drop(1).all { it.isTemporary && it.createdAtMillis == 5_000L })
        assertEquals(5, decision.state.nextRegistrationKey)
        assertEquals("已在 机台 A 创建 3 份登记，并按创建顺序加入队列。", decision.detail)
        assertEquals("批量登记已创建", decision.logTitle)
    }

    @Test
    fun batchAboveTheRemainingCapacityCreatesNothing() {
        val state = batchState(waiting = (1..18).map { reg(it, "玩家$it") })
        val decision = decideManagementQueueAction(
            batchCommand(state, count = 3), state, appliedAtMillis = 5_000L
        )
        assertEquals(
            ManagementQueueActionDecision.Reject("当前机台最多还可以创建 2 份登记。"),
            decision
        )
        val full = batchState(waiting = (1..20).map { reg(it, "玩家$it") })
        assertEquals(
            ManagementQueueActionDecision.Reject("当前机台已有 20 份登记，不能继续创建登记。"),
            decideManagementQueueAction(batchCommand(full, count = 1), full, appliedAtMillis = 5_000L)
        )
        assertEquals(
            ManagementQueueActionDecision.Reject("当前机台最多还可以创建 2 份登记。"),
            decideManagementQueueAction(batchCommand(state, count = 0), state, appliedAtMillis = 5_000L)
        )
    }

    @Test
    fun batchNamesGiveUpInsteadOfRunningOnWhenTheNamesAreUsedUp() {
        // The terminal's own 批量创建登记 uses the same capped helper.
        assertNull(batchTemporaryRegistrationNames(2, listOf("安静的海盐"), generate = { "安静的海盐" }, attempts = 50))
        assertEquals(
            listOf("甲", "乙"),
            batchTemporaryRegistrationNames(2, listOf("丙"), generate = sequenceOf("丙", "甲", "甲", "乙").iterator()::next)
        )
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private class FakeHost(
        private val saveSucceeds: Boolean = true,
        private val update: Pair<Boolean, String> = true to "当前已是最新版本。"
    ) : ManagementTerminalHost {
        var savedNames: Pair<String, String>? = null
        var sizeLevel: Int? = null
        var profiles: List<PlayerProfile> = emptyList()
        var queueNicknames: Set<String> = emptySet()
        val savedProfiles = mutableListOf<Triple<PlayerProfile, AuditLogSource, AuditLogEntry?>>()
        val completed = mutableListOf<Triple<String, Boolean, String>>()
        val receipts = mutableListOf<TerminalCommandReceipt>()

        override val currentVenueName = "测试机厅"
        override val currentTerminalName = "入口终端"
        override fun saveNames(venueName: String, terminalName: String): Boolean {
            if (saveSucceeds) savedNames = venueName to terminalName
            return saveSucceeds
        }
        override fun setSizeLevel(level: Int) {
            sizeLevel = level
        }
        override suspend fun checkForUpdate() = update
        override val currentProfiles: List<PlayerProfile> get() = profiles
        override fun nicknameConflictsWithQueue(nickname: String, profileId: String?) = nickname in queueNicknames
        override suspend fun saveProfile(profile: PlayerProfile, source: AuditLogSource, auditEntry: AuditLogEntry?): Boolean {
            if (!saveSucceeds) return false
            savedProfiles += Triple(profile, source, auditEntry)
            return true
        }
        override suspend fun rollbackInput(): QueueRollbackInput = error("unused")
        override suspend fun rollbackPoint(queueId: String, eventId: String): RollbackPoint? = null
        override fun applyRollback(plan: QueueRollbackPlan, source: AuditLogSource, commandId: String) = error("unused")
        override suspend fun complete(commandId: String, applied: Boolean, detail: String, resultPayload: JSONObject?): Boolean {
            completed += Triple(commandId, applied, detail)
            return true
        }
    }

    private companion object {
        const val QUEUE_ID = "00000000-0000-0000-0000-000000000001"
        val stableIds = mapOf(
            "A" to "10000000000000000000000000000001",
            "B" to "10000000000000000000000000000002"
        )

        fun id(number: Int) = "00000000-0000-0000-0000-%012d".format(number)

        fun profile(id: String, nickname: String, qq: String? = null) = PlayerProfile(
            id = id,
            nickname = nickname,
            gender = PlayerGender.UNDISCLOSED,
            defaultPreference = ProfilePlayPreference.OPEN_TO_JOIN,
            qqNumber = qq,
            createdAtMillis = 500L,
            updatedAtMillis = 500L
        )

        fun reg(key: Int, name: String) = Registration(
            key = key,
            displayId = name,
            preference = PlayPreference.OPEN_TO_JOIN,
            createdAtMillis = 500L
        )

        fun batchState(waiting: List<Registration>) = RemoteQueueExecutionState(
            queueId = QUEUE_ID,
            queues = linkedMapOf("A" to MachineQueue(waiting = waiting), "B" to MachineQueue()),
            machineStatuses = mapOf("A" to MachineStatus(), "B" to MachineStatus()),
            playerProfiles = emptyList(),
            nextRegistrationKey = (waiting.maxOfOrNull { it.key } ?: 0) + 1,
            acceptingNewRegistrations = true,
            websiteRemoteEnabled = true,
            oneBotSyncEnabled = true,
            allowOnlineRegistration = true,
            allowDeferOneRound = true,
            allowTemporaryLeave = true
        ).copy(machineStableIds = stableIds)

        fun batchCommand(state: RemoteQueueExecutionState, count: Int) = ManagementQueueActionCommand(
            commandId = "00000000-0000-0000-0000-000000000480",
            createdAtMillis = 2_000L,
            queueId = QUEUE_ID,
            queueRevision = 1L,
            machineConfigurationRevision = 1L,
            action = ManagementQueueAction.BATCH_CREATE_TEMPORARY_REGISTRATIONS,
            machineId = "A",
            machineStableId = stableIds.getValue("A"),
            expectedPlayingRegistrationIds = state.queues.getValue("A").playing.map {
                publicRegistrationId(QUEUE_ID, it.key)
            },
            expectedWaitingPositionRegistrationIds = state.queues.getValue("A")
                .waitingPositions().map { position -> position.map { publicRegistrationId(QUEUE_ID, it.key) } },
            count = count
        )
    }
}
