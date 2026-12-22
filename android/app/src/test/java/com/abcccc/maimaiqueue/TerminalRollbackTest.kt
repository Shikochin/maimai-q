package com.abcccc.maimaiqueue

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** 回溯排队状态 (docs/plans/management-additions-api-2026-12.md 六). */
class TerminalRollbackTest {
    private val directory: File = Files.createTempDirectory("rollback-test").toFile()

    @After
    fun removeDirectory() {
        directory.deleteRecursively()
    }

    // ---- The store -------------------------------------------------------------------------

    @Test
    fun storeSavesTheStateAfterEachQueueEntryAndSharesOneFileWithinAnOperation() {
        val store = TerminalRollbackStore(directory)
        val first = persisted(machineA = MachineQueue(waiting = listOf(reg(1, "阿杰"))))
        store.noteAppended(entry("e1", 1_000L))
        store.record(first)
        assertEquals(listOf("e1"), store.savedEventIds())

        // Two entries of one operation, then a save: both get that state, in one file.
        val second = persisted(machineA = MachineQueue(waiting = listOf(reg(1, "阿杰"), reg(2, "小林"))))
        store.noteAppended(entry("e2", 2_000L))
        store.noteAppended(entry("e3", 2_000L))
        store.record(second)
        assertEquals(listOf("e1", "e2", "e3"), store.savedEventIds())
        assertEquals(second.machines, store.savedState(QUEUE_ID, "e2")?.machines)
        assertEquals(second.machines, store.savedState(QUEUE_ID, "e3")?.machines)
        assertEquals(first.machines, store.savedState(QUEUE_ID, "e1")?.machines)
        assertEquals(2, stateFiles().size)

        // A save without a new entry adds nothing.
        store.record(second.copy(revision = 3L))
        assertEquals(3, store.savedEventIds().size)
    }

    @Test
    fun storeSkipsEntriesThatAreNoRollbackPoint() {
        val store = TerminalRollbackStore(directory)
        store.noteAppended(entry("opened", 1_000L, type = PublicQueueEventType.REGISTRATION_OPENED))
        store.noteAppended(entry("settings", 1_000L, type = null))
        store.noteAppended(entry("other-queue", 1_000L, queueId = OTHER_QUEUE_ID))
        store.record(persisted())
        assertEquals(emptyList<String>(), store.savedEventIds())
    }

    @Test
    fun storeKeepsTheNewest500StatesAndDeletesTheOldestFirst() {
        val store = TerminalRollbackStore(directory)
        repeat(MAX_ROLLBACK_STATES + 2) { index ->
            store.noteAppended(entry("e$index", 1_000L + index))
            store.record(persisted(revision = index.toLong()))
        }
        val saved = store.savedEventIds()
        assertEquals(500, MAX_ROLLBACK_STATES)
        assertEquals(500, saved.size)
        assertEquals("e2", saved.first())
        assertEquals("e501", saved.last())
        assertNull(store.savedState(QUEUE_ID, "e0"))
        assertNull(store.savedState(QUEUE_ID, "e1"))
        assertEquals(500, stateFiles().size)
        assertEquals(1_002L, store.availableSince(QUEUE_ID, registrationOpen = true))
    }

    @Test
    fun closingRegistrationDeletesEverythingSaved() {
        val store = TerminalRollbackStore(directory)
        store.noteAppended(entry("e1", 1_000L))
        store.record(persisted())
        store.noteAppended(entry("e2", 2_000L))
        store.record(persisted(registrationOpen = false))

        assertEquals(emptyList<String>(), store.savedEventIds())
        assertNull(store.availableSince(QUEUE_ID, registrationOpen = true))
        assertEquals(0, stateFiles().size)
        // Nothing comes back after a restart either.
        assertEquals(emptyList<String>(), TerminalRollbackStore(directory).savedEventIds())
    }

    @Test
    fun aNewQueueDeletesEverythingSavedForTheOldOne() {
        val store = TerminalRollbackStore(directory)
        store.noteAppended(entry("e1", 1_000L))
        store.record(persisted())
        store.noteAppended(entry("n1", 5_000L, queueId = OTHER_QUEUE_ID))
        store.record(persisted(queueId = OTHER_QUEUE_ID))

        assertEquals(listOf("n1"), store.savedEventIds())
        assertNull(store.savedState(QUEUE_ID, "e1"))
        assertNull(store.availableSince(QUEUE_ID, registrationOpen = true))
        assertEquals(5_000L, store.availableSince(OTHER_QUEUE_ID, registrationOpen = true))
        assertEquals(1, stateFiles().size)
    }

    @Test
    fun savedStatesOutlastARestart() {
        val store = TerminalRollbackStore(directory)
        val state = persisted(machineA = MachineQueue(waiting = listOf(reg(1, "阿杰"))))
        store.noteAppended(entry("e1", 1_000L))
        store.record(state)

        val reopened = TerminalRollbackStore(directory)
        assertEquals(listOf("e1"), reopened.savedEventIds())
        assertEquals(state.machines, reopened.savedState(QUEUE_ID, "e1")?.machines)
        assertNull(reopened.savedState(OTHER_QUEUE_ID, "e1"))
    }

    @Test
    fun availabilityIsUploadedWithTheEarliestTimeAndTheNewestQueueEntry() {
        val store = TerminalRollbackStore(directory)
        store.noteAppended(entry("e1", 1_000L))
        store.record(persisted())
        // e2 is appended and its operation not finished yet: it is the newest all the same.
        store.noteAppended(entry("e2", 2_000L))
        store.awaitIdle()
        val logs = listOf(
            entry("settings", 3_000L, type = null),
            entry("e2", 2_000L),
            entry("e1", 1_000L)
        )
        val json = store.availability(QUEUE_ID, registrationOpen = true, auditLogs = logs).toJson()
        assertEquals(QUEUE_ID, json.getString("queue_id"))
        assertEquals(1_000L, json.getLong("available_since"))
        assertEquals("e2", json.getString("latest_event_id"))

        val closed = store.availability(QUEUE_ID, registrationOpen = false, auditLogs = logs).toJson()
        assertTrue(closed.isNull("available_since"))
    }

    // ---- Refusals ---------------------------------------------------------------------------

    @Test
    fun rollbackIsRefusedWhileRegistrationIsClosed() {
        val scenario = simpleScenario()
        assertEquals(
            ROLLBACK_REGISTRATION_CLOSED,
            refusal(planQueueRollback(scenario.input(open = false), QUEUE_ID, "p", "latest", scenario.saved))
        )
    }

    @Test
    fun rollbackOfAnotherQueueIsRefused() {
        val scenario = simpleScenario()
        assertEquals(
            ROLLBACK_OTHER_QUEUE,
            refusal(planQueueRollback(scenario.input(), OTHER_QUEUE_ID, "p", "latest", scenario.saved))
        )
    }

    @Test
    fun rollbackIsRefusedWhenTheQueueChangedWhileConfirming() {
        val scenario = simpleScenario()
        assertEquals(
            ROLLBACK_CHANGED_MEANWHILE,
            refusal(planQueueRollback(scenario.input(), QUEUE_ID, "p", "older", scenario.saved))
        )
        // The preview does not check it; the apply with the right id goes through.
        assertTrue(planQueueRollback(scenario.input(), QUEUE_ID, "p", null, scenario.saved) is QueueRollbackDecision.Plan)
        assertTrue(planQueueRollback(scenario.input(), QUEUE_ID, "p", "latest", scenario.saved) is QueueRollbackDecision.Plan)
    }

    @Test
    fun rollbackWithoutASavedStateIsRefused() {
        val scenario = simpleScenario()
        assertEquals(
            ROLLBACK_STATE_NOT_SAVED,
            refusal(planQueueRollback(scenario.input(), QUEUE_ID, "p", "latest") { null })
        )
        assertEquals(
            ROLLBACK_STATE_NOT_SAVED,
            refusal(planQueueRollback(scenario.input(), QUEUE_ID, "unknown", "latest", scenario.saved))
        )
    }

    @Test
    fun rollbackToTheNewestEntryIsRefused() {
        val scenario = simpleScenario()
        assertEquals(
            ROLLBACK_NOTHING_AFTER,
            refusal(planQueueRollback(scenario.input(), QUEUE_ID, "latest", "latest") {
                RollbackPoint(scenario.savedState, setOf("latest"))
            })
        )
    }

    // ---- What a rollback changes ------------------------------------------------------------

    @Test
    fun previewDescribesEachKindOfChange() {
        // At the point: 阿杰 plays at A, 小林, 阿明 and 小雨 wait; 阿强 plays at B with 小周
        // waiting there (not yet checked in); 阿伟 plays at C.
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(reg(2, "小林"), reg(3, "阿明"), reg(4, "小雨")),
                playingStartedAtMillis = 900L
            ),
            machineB = MachineQueue(
                playing = listOf(reg(5, "阿强")),
                waiting = listOf(reg(6, "小周").copy(requiresOnSiteCheckIn = true, isTemporary = false)),
                playingStartedAtMillis = 900L
            ),
            machineC = MachineQueue(playing = listOf(reg(8, "阿伟")), playingStartedAtMillis = 900L)
        )
        // Since then: 阿杰's round ended and 小林 plays, 小雨 was removed, 阿明 left for a while,
        // 小周 checked in, 阿伟 went back to waiting.
        val current = engineState(
            "A" to MachineQueue(
                playing = listOf(reg(2, "小林")),
                waiting = listOf(reg(3, "阿明").copy(absenceStatus = QueueAbsenceStatus.TEMPORARILY_AWAY)),
                playingStartedAtMillis = 2_000L
            ),
            "B" to MachineQueue(
                playing = listOf(reg(5, "阿强")),
                waiting = listOf(reg(6, "小周").copy(isTemporary = false)),
                playingStartedAtMillis = 900L
            ),
            "C" to MachineQueue(waiting = listOf(reg(8, "阿伟")))
        )
        val logs = listOf(
            entry("u4", 4_000L, keys = listOf(8)),
            entry("u3", 3_500L, type = PublicQueueEventType.ONLINE_CHECK_IN_COMPLETED, keys = listOf(6)),
            entry("u2", 3_000L, type = PublicQueueEventType.ABSENCE_CHANGED, keys = listOf(3)),
            entry("u1", 2_500L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(4)),
            entry("u0", 2_000L, type = PublicQueueEventType.PLAYING_CHANGED, keys = listOf(1, 2)),
            entry("p", 1_000L)
        )
        val plan = plan(
            input(current, logs, machines = listOf(MachineId.A, MachineId.B, MachineId.C)),
            "p", "u4"
        ) { saved }

        val texts = plan.changes.associate { it.name to (it.kind to it.text) }
        assertEquals(RollbackChangeKind.RESTORED to "恢复登记·游玩位置 A", texts["阿杰"])
        assertEquals(RollbackChangeKind.FROM_PLAYING to "游玩位置 A → 位置 A1", texts["小林"])
        assertEquals(RollbackChangeKind.MOVED to "位置 A1 → 位置 A2，不再暂时离开", texts["阿明"])
        assertEquals(RollbackChangeKind.RESTORED to "恢复登记·位置 A3", texts["小雨"])
        assertEquals(RollbackChangeKind.STATE to "恢复为待签到", texts["小周"])
        assertEquals(RollbackChangeKind.TO_PLAYING to "回到游玩位置 C", texts["阿伟"])
        assertFalse(texts.containsKey("阿强"))

        // The queue is the saved one again, the playing start time included.
        assertEquals(saved.machines.getValue(MachineId.A).queue, plan.state.queue("A"))
        assertEquals(900L, plan.state.queue("C")?.playingStartedAtMillis)
        assertEquals(5, plan.undone.size)

        val log = plan.logEntry(AuditLogSource.MANAGEMENT_APP, 9_000L)
        val clock = noticeClockTime(1_000L)
        assertEquals("回溯排队状态", log.title)
        assertEquals("已回溯到 $clock 的排队状态，此后 5 项操作对队列的改动已取消。", log.detail)
        assertEquals(PublicQueueEventType.QUEUE_RESTORED, log.publicEventType)
        assertEquals(AuditLogSource.MANAGEMENT_APP, log.source)
        val notice = log.playerNotices.single { it.registrationKey == 3 }
        assertEquals("排队状态已由管理端回溯到 $clock，这份登记当前在位置 A2。", notice.text)
        assertEquals(PlayerNoticeKind.ORDER_CHANGED, notice.kind)
        assertEquals(PlayerNoticeKind.RESTORED, log.playerNotices.single { it.registrationKey == 4 }.kind)
        assertEquals("排队状态已回溯到 $clock。", rollbackAppliedDetail(plan.eventClockTime))

        val payload = plan.previewPayload(QUEUE_ID) { "机台 A" }
        assertEquals("p", payload.getString("event_id"))
        assertEquals("u4", payload.getString("latest_event_id"))
        assertEquals(5, payload.getJSONArray("undone").length())
        assertEquals("u4", payload.getJSONArray("undone").getJSONObject(0).getString("event_id"))
        assertEquals(6, payload.getJSONArray("changes").length())
        val restoredChange = (0 until 6).map { payload.getJSONArray("changes").getJSONObject(it) }
            .single { it.getString("name") == "阿杰" }
        assertEquals("RESTORED", restoredChange.getString("kind"))
        assertEquals(publicRegistrationId(QUEUE_ID, 1), restoredChange.getString("registration_id"))
    }

    @Test
    fun registrationsCreatedAfterThePointStayAtTheEndInTheOrderTheyWereCreated() {
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(reg(2, "小林")),
                playingStartedAtMillis = 900L
            )
        )
        // Created later: 10 at 5 000, the fixed pair 13 (6 000) and 14 (7 000), and 15 at 6 500;
        // the queue was reordered meanwhile. 14 plays now with 13.
        val current = engineState(
            "A" to MachineQueue(
                playing = listOf(reg(13, "阿峰", 6_000L, partner = 14), reg(14, "小琪", 7_000L, partner = 13)),
                waiting = listOf(reg(15, "阿远", 6_500L), reg(2, "小林"), reg(10, "阿星", 5_000L)),
                playingStartedAtMillis = 8_000L
            ),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry("u2", 8_000L, type = PublicQueueEventType.PLAYING_CHANGED, keys = listOf(1, 13, 14)),
            entry("u1", 7_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(13, 14)),
            entry("u0", 5_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(10)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u2") { saved }

        val queueA = plan.state.queue("A")!!
        assertEquals(listOf(1), queueA.playing.map { it.key })
        // 小林 first as at the point, then by creation: 阿星, the pair side by side, 阿远.
        assertEquals(listOf(2, 10, 13, 14, 15), queueA.waiting.map { it.key })
        assertEquals(14, queueA.waiting.single { it.key == 13 }.fixedPartnerKey)
        assertEquals(listOf("阿星", "阿峰", "阿远", "小琪"), plan.keptAfter.map { it.name })
        assertTrue(plan.keptAfter.all { it.machineName == "机台 A" })
        assertTrue(plan.state.invariantViolations().isEmpty())
    }

    @Test
    fun aRegistrationRemovedForAMissedCheckInIsNotRestored() {
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(
                    reg(2, "小林").copy(requiresOnSiteCheckIn = true, isTemporary = false, wasOnlineRegistration = true),
                    reg(3, "阿明")
                ),
                playingStartedAtMillis = 900L
            )
        )
        val current = engineState(
            "A" to MachineQueue(playing = listOf(reg(1, "阿杰")), playingStartedAtMillis = 900L),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry("u1", 3_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(3)),
            entry(
                "u0", 2_000L, type = PublicQueueEventType.ONLINE_CHECK_IN_TIMED_OUT, keys = listOf(2),
                notices = mapOf(2 to PlayerNoticeKind.CHECK_IN_TIMED_OUT)
            ),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u1") { saved }

        assertEquals(listOf(3), plan.state.queue("A")!!.waiting.map { it.key })
        assertEquals(listOf(RollbackNotRestored("小林", "这份登记因未签到已自动移除，本次回溯不会将其恢复。")), plan.notRestored)
        assertEquals(listOf("阿明"), plan.changes.map { it.name })
        val payload = plan.previewPayload(QUEUE_ID) { null }
        assertEquals(
            "这份登记因未签到已自动移除，本次回溯不会将其恢复。",
            payload.getJSONArray("not_restored").getJSONObject(0).getString("reason")
        )
    }

    @Test
    fun aFixedPairSplitAfterThePointIsAPairAgain() {
        val saved = persisted(
            machineA = MachineQueue(
                waiting = listOf(reg(2, "小林", partner = 3), reg(3, "阿明", partner = 2), reg(4, "小雨"))
            )
        )
        val current = engineState(
            "A" to MachineQueue(waiting = listOf(reg(2, "小林"), reg(4, "小雨"), reg(3, "阿明"))),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry("u0", 2_000L, type = PublicQueueEventType.REGISTRATION_UPDATED, keys = listOf(2, 3)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u0") { saved }

        val waiting = plan.state.queue("A")!!.waiting
        assertEquals(listOf(2, 3, 4), waiting.map { it.key })
        assertEquals(3, waiting[0].fixedPartnerKey)
        assertEquals(2, waiting[1].fixedPartnerKey)
        val texts = plan.changes.associate { it.name to it.text }
        assertEquals("与“阿明”组成固定组合", texts["小林"])
        assertEquals("位置 A3 → 位置 A2，与“小林”组成固定组合", texts["阿明"])
    }

    @Test
    fun aRegistrationArrangedToThePairedMachineGoesBackWithTheSharedOrder() {
        val partners = mapOf("A" to "B", "B" to "A")
        val policy = QueueEnginePolicy(machinePartners = partners)
        // At the point: 小林 waits at A and may be arranged to B; B is busy.
        val atPoint = QueueEngine.settlePairedMachines(
            QueueEngineState(
                linkedMapOf(
                    "A" to MachineQueue(
                        playing = listOf(reg(1, "阿杰")),
                        waiting = listOf(
                            reg(2, "小林").copy(
                                alsoQueuesAtPairedMachine = true,
                                isTemporary = false,
                                playerProfileId = "00000000-0000-0000-0000-000000000901"
                            )
                        ),
                        playingStartedAtMillis = 900L
                    ),
                    "B" to MachineQueue(
                        playing = listOf(reg(3, "阿强")),
                        waiting = listOf(reg(4, "小周")),
                        playingStartedAtMillis = 900L
                    )
                )
            ),
            policy,
            1_000L
        )
        assertTrue(atPoint.pairedMachineOrders["B"].orEmpty().contains(2))
        val saved = persisted(
            machineA = atPoint.queue("A")!!,
            machineB = atPoint.queue("B")!!,
            pairedOrders = atPoint.pairedMachineOrders
        )
        // Since then B's round ended and 小林 was arranged to play there with 小周.
        val current = (QueueEngine.execute(
            atPoint,
            QueueAction.FinishRound("B"),
            QueueActionContext(atMillis = 2_000L, policy = policy)
        ) as QueueActionExecution.Applied).state
        assertTrue(current.queue("B")!!.playing.any { it.key == 2 })
        assertTrue(current.queue("A")!!.waiting.isEmpty())

        val logs = listOf(
            entry("u0", 2_000L, category = AuditLogCategory.MACHINE_B, type = PublicQueueEventType.PLAYING_CHANGED, keys = listOf(3, 4, 2)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs, policy = policy), "p", "u0") { saved }

        assertEquals(atPoint.queue("A"), plan.state.queue("A"))
        assertEquals(atPoint.queue("B"), plan.state.queue("B"))
        assertEquals(atPoint.pairedMachineOrders, plan.state.pairedMachineOrders)
        assertTrue(plan.state.invariantViolations().isEmpty())
        val change = plan.changes.single { it.name == "小林" }
        assertEquals(RollbackChangeKind.FROM_PLAYING, change.kind)
        assertEquals("游玩位置 B → 位置 A1", change.text)
        // 阿强 waits again after the round and goes back to playing.
        assertEquals("回到游玩位置 B", plan.changes.single { it.name == "阿强" }.text)
    }

    @Test
    fun aPlayerWhoRegisteredAgainKeepsTheNewRegistration() {
        val profileId = "00000000-0000-0000-0000-000000000901"
        val saved = persisted(
            machineA = MachineQueue(waiting = listOf(reg(2, "小林").copy(playerProfileId = profileId, isTemporary = false)))
        )
        // 小林 left and registered again; 阿明 was removed meanwhile.
        val current = engineState(
            "A" to MachineQueue(waiting = listOf(reg(9, "小林", 3_000L).copy(playerProfileId = profileId, isTemporary = false))),
            "B" to MachineQueue()
        )
        val savedWithOther = saved.copy(
            machines = saved.machines + (MachineId.B to PersistedMachineState(MachineQueue(waiting = listOf(reg(3, "阿明")))))
        )
        val logs = listOf(
            entry("u2", 3_500L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(3)),
            entry("u1", 3_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(9)),
            entry("u0", 2_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(2)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u2") { savedWithOther }
        assertEquals(listOf(9), plan.state.queue("A")!!.waiting.map { it.key })
        assertEquals(listOf(3), plan.state.queue("B")!!.waiting.map { it.key })
        assertEquals(listOf(RollbackNotRestored("小林", ROLLBACK_REJOINED_REASON)), plan.notRestored)

        // Without 阿明 the rolled-back queue would be the current one: nothing to do.
        assertEquals(
            "当前排队状态与这项操作刚完成时相同，无需回溯。",
            refusal(planQueueRollback(input(current, logs.drop(1)), QUEUE_ID, "p", "u1") {
                RollbackPoint(saved, setOf("p"))
            })
        )
    }

    // ---- Through the commands ---------------------------------------------------------------

    @Test
    fun applyCommandRollsBackAndPreviewOnlyReads() = runBlocking {
        val scenario = simpleScenario()
        val host = RollbackHost(scenario)

        val preview = executeManagementTerminalCommand(
            RollbackPreviewCommand(COMMAND_ID, null, QUEUE_ID, "p"), host
        )
        assertTrue(preview.applied)
        assertFalse(preview.keepReceipt)
        assertEquals(1, preview.resultPayload!!.getJSONArray("changes").length())
        assertNull(host.applied)

        val stale = executeManagementTerminalCommand(
            RollbackApplyCommand(COMMAND_ID, "WEB", QUEUE_ID, "p", "older"), host
        )
        assertFalse(stale.applied)
        assertEquals(ROLLBACK_CHANGED_MEANWHILE, stale.detail)
        assertNull(host.applied)

        val receipts = mutableListOf<TerminalCommandReceipt>()
        assertNull(processManagementTerminalCommand(
            RollbackPreviewCommand(COMMAND_ID, null, QUEUE_ID, "p"), host, { receipts += it; true }
        ))
        assertTrue(receipts.isEmpty())

        val applied = executeManagementTerminalCommand(
            RollbackApplyCommand(COMMAND_ID, "WEB", QUEUE_ID, "p", "latest"), host
        )
        assertTrue(applied.applied)
        assertEquals(COMMAND_ID, host.appliedCommandId)
        assertEquals("排队状态已回溯到 ${noticeClockTime(1_000L)}。", applied.detail)
        assertEquals(AuditLogSource.MANAGEMENT_WEB, host.appliedSource)
        assertEquals(listOf(2), host.applied!!.state.queue("A")!!.waiting.map { it.key })
    }

    // ---- Review 2026-12-14: probes kept as tests ---------------------------------------------

    @Test
    fun aRollbackThatOnlyMovesTheRoundStartListsItForThePlayers() {
        // E2E 2026-12-14: the same players play at both times, but the round started later at the
        // point; without this line the preview listed no change at all.
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰"), reg(2, "小林")),
                waiting = listOf(reg(4, "阿明")),
                playingStartedAtMillis = 5_000_000L
            )
        )
        val current = engineState(
            "A" to MachineQueue(
                playing = listOf(reg(1, "阿杰"), reg(2, "小林")),
                waiting = listOf(reg(4, "阿明")),
                playingStartedAtMillis = 2_000_000L
            ),
            "B" to MachineQueue()
        )
        val logs = listOf(entry("u0", 6_000_000L), entry("p", 5_000_000L))
        val plan = plan(input(current, logs), "p", "u0") { saved }
        assertEquals(5_000_000L, plan.state.queue("A")?.playingStartedAtMillis)
        val text = "已游玩时间改为从 ${noticeClockTime(5_000_000L)} 起计算"
        assertEquals(
            listOf(
                RollbackRegistrationChange(1, "阿杰", RollbackChangeKind.STATE, text, "游玩位置 A"),
                RollbackRegistrationChange(2, "小林", RollbackChangeKind.STATE, text, "游玩位置 A")
            ),
            plan.changes
        )
    }

    @Test
    fun aRollbackBringsBackTheOnSiteConfirmationsOfThePoint() {
        // 阿杰 had missed a turn once at the point; the round ended since cleared the count and
        // confirmed him again. Going back raises the count, which is no new no-show (review
        // 2026-12-14): his confirmation of the point comes back, not voided.
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰").copy(isTemporary = false, playerProfileId = P1, noShowCount = 1, onSiteConfirmedAtMillis = 500L)),
                waiting = listOf(reg(2, "小林").copy(isTemporary = false, playerProfileId = P2)),
                playingStartedAtMillis = 900L
            )
        )
        val current = engineState(
            "A" to MachineQueue(
                playing = listOf(reg(2, "小林").copy(isTemporary = false, playerProfileId = P2)),
                waiting = listOf(reg(1, "阿杰").copy(isTemporary = false, playerProfileId = P1, onSiteConfirmedAtMillis = 5_000L)),
                playingStartedAtMillis = 5_000L
            ),
            "B" to MachineQueue()
        )
        val logs = listOf(entry("u0", 5_000L, type = PublicQueueEventType.PLAYING_CHANGED, keys = listOf(1, 2)), entry("p", 1_000L))
        val plan = plan(input(current, logs), "p", "u0") { saved }
        val back = plan.state.queue("A")!!.playing.single()
        assertEquals(1, back.key)
        assertEquals(1, back.noShowCount)
        assertEquals(500L, back.onSiteConfirmedAtMillis)
        assertNull(back.onSiteConfirmationVoidedAtMillis)
        assertNull(plan.state.queue("A")!!.waiting.single().onSiteConfirmedAtMillis)
    }

    @Test
    fun playersRemovedWithTheRoundComeBackButTheMissedCheckInDoesNot() {
        // 移除本轮登记 removed 阿杰 and 小林; the next online registration, unsigned for the second
        // time, was removed in the same entry.
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰"), reg(2, "小林")),
                waiting = listOf(onlinePending(3, "线上", startedAt = 900L, skipped = 1), reg(4, "阿明")),
                playingStartedAtMillis = 900L
            )
        )
        val current = engineState(
            "A" to MachineQueue(playing = listOf(reg(4, "阿明")), playingStartedAtMillis = 2_000L),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry(
                "u0", 2_000L, type = PublicQueueEventType.ONLINE_CHECK_IN_MISSED, keys = listOf(1, 2, 3, 4),
                notices = mapOf(
                    1 to PlayerNoticeKind.REMOVED,
                    2 to PlayerNoticeKind.REMOVED,
                    3 to PlayerNoticeKind.CHECK_IN_MISSED
                )
            ),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u0") { saved }
        assertEquals(listOf(1, 2), plan.state.queue("A")!!.playing.map { it.key })
        assertEquals(listOf(4), plan.state.queue("A")!!.waiting.map { it.key })
        assertEquals(listOf(RollbackNotRestored("线上", "这份登记因未签到已自动移除，本次回溯不会将其恢复。")), plan.notRestored)
    }

    @Test
    fun aMissedCheckInRemovedTogetherWithANoShowIsNotRestored() {
        // 未到场 · 移至队尾 for 阿杰; the next online registration, unsigned for the second time,
        // was removed in the same entry, which is typed as the no-show.
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(onlinePending(3, "线上", startedAt = 8_000L, skipped = 1), reg(4, "阿明")),
                playingStartedAtMillis = 900L
            )
        )
        val current = engineState(
            "A" to MachineQueue(
                playing = listOf(reg(4, "阿明")),
                waiting = listOf(reg(1, "阿杰").copy(noShowCount = 1)),
                playingStartedAtMillis = 2_000L
            ),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry(
                "u0", 2_000L, type = PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL, keys = listOf(1, 3, 4),
                notices = mapOf(1 to PlayerNoticeKind.NO_SHOW_MOVED, 3 to PlayerNoticeKind.CHECK_IN_MISSED)
            ),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u0") { saved }
        assertTrue(plan.state.allRegistrations.none { it.key == 3 })
        assertEquals(listOf(1), plan.state.queue("A")!!.playing.map { it.key })
        assertEquals(listOf(RollbackNotRestored("线上", ROLLBACK_MISSED_CHECK_IN_REASON)), plan.notRestored)
    }

    @Test
    fun anOnlineRegistrationRemovedByHandIsRestored() {
        val saved = persisted(
            machineA = MachineQueue(waiting = listOf(onlinePending(3, "线上", startedAt = 500L), reg(4, "阿明")))
        )
        val current = engineState("A" to MachineQueue(waiting = listOf(reg(4, "阿明"))), "B" to MachineQueue())
        val logs = listOf(
            entry(
                "u0", 2_000L, type = PublicQueueEventType.ONLINE_CHECK_IN_TIMED_OUT, keys = listOf(3),
                notices = mapOf(3 to PlayerNoticeKind.REMOVED)
            ),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u0") { saved }
        val restored = plan.state.queue("A")!!.waiting.first()
        assertEquals(3, restored.key)
        // It must check in again, from now: no old timer comes back.
        assertEquals(9_000L, restored.onSiteCheckInStartedAtMillis)
        assertTrue(plan.notRestored.isEmpty())
    }

    @Test
    fun aRegistrationWhoseNameIsNowTakenIsNotRestored() {
        val saved = persisted(machineA = MachineQueue(waiting = listOf(reg(2, "Amy"), reg(3, "阿明"), reg(4, "小雨"))))
        val current = engineState(
            "A" to MachineQueue(waiting = listOf(reg(3, "阿明"), reg(9, "amy", 3_000L))),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry("u2", 3_500L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(4)),
            entry("u1", 3_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(9)),
            entry("u0", 2_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(2)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u2") { saved }
        assertEquals(listOf(3, 4, 9), plan.state.queue("A")!!.waiting.map { it.key })
        assertEquals(listOf(RollbackNotRestored("Amy", "当前队列中已有同名的登记，本次回溯不会恢复这份登记。")), plan.notRestored)
        val names = plan.state.allRegistrations.map { it.displayId.lowercase() }
        assertEquals(names.distinct(), names)
    }

    @Test
    fun aNameGivenBackThatIsNowTakenStaysAsItIs() {
        val saved = persisted(machineA = MachineQueue(waiting = listOf(reg(2, "小林"), reg(3, "阿明"))))
        // 小林 was renamed 小明, then a new 小林 joined, then 阿明 was removed.
        val current = engineState(
            "A" to MachineQueue(waiting = listOf(reg(2, "小明"), reg(9, "小林", 3_000L))),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry("u2", 3_500L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(3)),
            entry("u1", 3_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(9)),
            entry("u0", 2_000L, type = PublicQueueEventType.REGISTRATION_UPDATED, keys = listOf(2)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs), "p", "u2") { saved }
        assertEquals(listOf("小明", "阿明", "小林"), plan.state.queue("A")!!.waiting.map { it.displayId })
    }

    @Test
    fun pairedMachinesWithARegistrationCreatedAfterThePointStayConsistent() {
        val policy = QueueEnginePolicy(machinePartners = mapOf("A" to "B", "B" to "A"))
        val atPoint = QueueEngine.settlePairedMachines(
            QueueEngineState(
                linkedMapOf(
                    "A" to MachineQueue(
                        playing = listOf(reg(1, "阿杰")),
                        waiting = listOf(reg(2, "小林").copy(alsoQueuesAtPairedMachine = true, isTemporary = false, playerProfileId = P1)),
                        playingStartedAtMillis = 900L
                    ),
                    "B" to MachineQueue(
                        playing = listOf(reg(3, "阿强")),
                        waiting = listOf(reg(4, "小周")),
                        playingStartedAtMillis = 900L
                    )
                )
            ),
            policy, 1_000L
        )
        val saved = persisted(atPoint.queue("A")!!, atPoint.queue("B")!!, pairedOrders = atPoint.pairedMachineOrders)
        val added = (QueueEngine.execute(
            atPoint,
            QueueAction.AddRegistrations(
                "A",
                listOf(reg(10, "阿星", 3_000L).copy(alsoQueuesAtPairedMachine = true, isTemporary = false, playerProfileId = P2)),
                RegistrationPlacement.ADVANCE_IF_UNAMBIGUOUS
            ),
            QueueActionContext(atMillis = 3_000L, policy = policy)
        ) as QueueActionExecution.Applied).state
        val current = (QueueEngine.execute(
            added, QueueAction.RemoveRegistrations("B", setOf(4)),
            QueueActionContext(atMillis = 3_500L, policy = policy)
        ) as QueueActionExecution.Applied).state
        val logs = listOf(
            entry("u1", 3_500L, category = AuditLogCategory.MACHINE_B, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(4)),
            entry("u0", 3_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(10)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs, policy = policy), "p", "u1") { saved }
        assertTrue(plan.state.invariantViolations().isEmpty())
        assertEquals(listOf(2, 10), plan.state.queue("A")!!.waiting.map { it.key })
        assertEquals(listOf(4), plan.state.queue("B")!!.waiting.map { it.key })
    }

    @Test
    fun aRegistrationCreatedAfterThePointAndArrangedToThePairedMachineGoesHomeWithItsRecord() {
        val policy = QueueEnginePolicy(
            machinePartners = mapOf("A" to "B", "B" to "A"),
            pairedArrangementRules = PairedArrangementRules()
        )
        val saved = persisted(
            machineA = MachineQueue(playing = listOf(reg(1, "阿杰")), waiting = listOf(reg(5, "阿明")), playingStartedAtMillis = 900L),
            machineB = MachineQueue(playing = listOf(reg(3, "阿强")), waiting = listOf(reg(6, "小周")), playingStartedAtMillis = 900L)
        )
        // 阿星 joined at A after the point and the system arranged it to B, where it plays now.
        val record = PairedArrangementRecord(arrangedFromMachineId = "A", aheadKeysAtOrigin = listOf(5))
        val current = QueueEngineState(
            linkedMapOf(
                "A" to MachineQueue(playing = listOf(reg(1, "阿杰")), waiting = listOf(reg(5, "阿明")), playingStartedAtMillis = 900L),
                "B" to MachineQueue(
                    playing = listOf(reg(10, "阿星", 3_000L).copy(alsoQueuesAtPairedMachine = true, isTemporary = false, playerProfileId = P2)),
                    playingStartedAtMillis = 4_000L
                )
            ),
            pairedArrangements = mapOf(10 to record)
        )
        val logs = listOf(
            entry("u1", 4_000L, category = AuditLogCategory.MACHINE_B, type = PublicQueueEventType.PLAYING_CHANGED, keys = listOf(3, 6, 10)),
            entry("u0", 3_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(10)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs, policy = policy), "p", "u1") { saved }
        assertEquals(listOf(5, 10), plan.state.queue("A")!!.waiting.map { it.key })
        assertEquals(listOf(3), plan.state.queue("B")!!.playing.map { it.key })
        assertEquals(listOf("机台 A"), plan.keptAfter.map { it.machineName })
        // The record of the round it played at B ends with that round.
        assertEquals(null, plan.state.pairedArrangements[10]?.arrangedFromMachineId)
        assertTrue(plan.state.invariantViolations().isEmpty())
    }

    @Test
    fun aRegistrationCreatedAfterThePointKeepsItsAnnouncementToThePairedMachine() {
        val policy = QueueEnginePolicy(
            machinePartners = mapOf("A" to "B", "B" to "A"),
            pairedArrangementRules = PairedArrangementRules()
        )
        val saved = persisted(
            machineA = MachineQueue(playing = listOf(reg(1, "阿杰")), waiting = listOf(reg(5, "阿明")), playingStartedAtMillis = 900L),
            machineB = MachineQueue(playing = listOf(reg(3, "阿强")), waiting = listOf(reg(6, "小周")), playingStartedAtMillis = 900L)
        )
        // 阿星 joined at A after the point and has been told it may be arranged to B.
        val record = PairedArrangementRecord(previewSinceMillis = 3_500L, noticedAtMillis = 3_600L)
        val current = QueueEngineState(
            linkedMapOf(
                "A" to MachineQueue(
                    playing = listOf(reg(1, "阿杰")),
                    waiting = listOf(reg(5, "阿明"), reg(10, "阿星", 3_000L).copy(alsoQueuesAtPairedMachine = true, isTemporary = false, playerProfileId = P2)),
                    playingStartedAtMillis = 900L
                ),
                "B" to MachineQueue(playing = listOf(reg(3, "阿强")), playingStartedAtMillis = 900L)
            ),
            pairedArrangements = mapOf(10 to record)
        )
        val logs = listOf(
            entry("u1", 4_000L, category = AuditLogCategory.MACHINE_B, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(6)),
            entry("u0", 3_000L, type = PublicQueueEventType.REGISTRATION_ADDED, keys = listOf(10)),
            entry("p", 1_000L)
        )
        val plan = plan(input(current, logs, policy = policy, now = 4_100L), "p", "u1") { saved }
        assertEquals(listOf(5, 10), plan.state.queue("A")!!.waiting.map { it.key })
        assertEquals(listOf(6), plan.state.queue("B")!!.waiting.map { it.key })
        assertEquals(3_600L, plan.state.pairedArrangements[10]?.noticedAtMillis)
    }

    @Test
    fun checkInTimersOfRegistrationsStillThereAreKeptAndRestoredOnesStartNow() {
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(onlinePending(3, "线上", startedAt = 1_000L), reg(4, "阿明"), onlinePending(5, "远程", startedAt = 1_000L)),
                playingStartedAtMillis = 1_000L
            )
        )
        val now = 40 * 60_000L
        val current = engineState(
            "A" to MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(onlinePending(3, "线上", startedAt = 30 * 60_000L)),
                playingStartedAtMillis = 1_000L
            ),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry("u1", now - 60_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(5)),
            entry("u0", now - 120_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(4)),
            entry("p", 2_000L)
        )
        val plan = plan(input(current, logs, now = now), "p", "u1") { saved }
        val waiting = plan.state.queue("A")!!.waiting.associateBy { it.key }
        assertEquals(30 * 60_000L, waiting.getValue(3).onSiteCheckInStartedAtMillis)
        assertEquals(now, waiting.getValue(5).onSiteCheckInStartedAtMillis)
        // Nothing has stopped or restarted: the playing time of the point comes back.
        assertEquals(1_000L, plan.state.queue("A")!!.playingStartedAtMillis)
        assertTrue(plan.state.queue("A")!!.expiredOnlineRegistrationKeys(now).isEmpty())
    }

    @Test
    fun timersStartAgainOnAMachineRestoredSinceThePoint() {
        val start = 1_000L
        val saved = persisted(
            machineA = MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(onlinePending(3, "线上", startedAt = start), reg(4, "阿明")),
                playingStartedAtMillis = start
            )
        )
        val now = start + 60 * 60_000L
        val restarted = now - 10 * 60_000L
        val current = engineState(
            "A" to MachineQueue(
                playing = listOf(reg(1, "阿杰")),
                waiting = listOf(onlinePending(3, "线上", startedAt = restarted)),
                playingStartedAtMillis = restarted
            ),
            "B" to MachineQueue()
        )
        val logs = listOf(
            entry("u1", now - 60_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(4)),
            entry("u0", restarted, type = PublicQueueEventType.MACHINE_RESTORED, keys = listOf(1, 3)),
            entry("p", start + 5 * 60_000L, type = PublicQueueEventType.MACHINE_STOPPED, keys = listOf(1, 3))
        )
        val plan = plan(input(current, logs, now = now), "p", "u1") { saved }
        val queue = plan.state.queue("A")!!
        assertTrue(queue.expiredOnlineRegistrationKeys(now).isEmpty())
        assertEquals(now, queue.playingStartedAtMillis)
        assertEquals(now, queue.waiting.first { it.key == 3 }.onSiteCheckInStartedAtMillis)
    }

    @Test
    fun timersStartAgainOnlyWhereTheMachineStatusDiffers() {
        val saved = persisted(
            machineA = MachineQueue(playing = listOf(reg(1, "阿杰")), waiting = listOf(reg(4, "阿明")), playingStartedAtMillis = 1_000L),
            machineB = MachineQueue(playing = listOf(reg(2, "小林")), waiting = listOf(reg(5, "小雨")), playingStartedAtMillis = 1_000L),
            statusA = MachineStatus(stopReason = MachineStopReason.entries.first(), stoppedAtMillis = 1_500L)
        )
        val current = engineState(
            "A" to MachineQueue(playing = listOf(reg(1, "阿杰")), playingStartedAtMillis = 5_000L),
            "B" to MachineQueue(playing = listOf(reg(2, "小林")), playingStartedAtMillis = 5_000L)
        )
        val logs = listOf(
            entry("u1", 6_000L, category = AuditLogCategory.MACHINE_B, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(5)),
            entry("u0", 5_500L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(4)),
            entry("p", 2_000L)
        )
        // A was stopped at the point and runs now; B ran all along.
        val plan = plan(input(current, logs), "p", "u1") { saved }
        assertEquals(9_000L, plan.state.queue("A")!!.playingStartedAtMillis)
        assertEquals(1_000L, plan.state.queue("B")!!.playingStartedAtMillis)
        // Across a restart the playing time of the point comes back too, as the terminal keeps
        // it when it restores the queue (maintainer 2026-12-14).
        val restoredEntry = entry("r", 5_200L, type = PublicQueueEventType.QUEUE_RESTORED, category = AuditLogCategory.SYSTEM)
            .copy(title = QUEUE_RESTORED_AFTER_RESTART_TITLE)
        val afterRestart = plan(input(current, listOf(logs[0], logs[1], restoredEntry, logs[2])), "p", "u1") { saved }
        assertEquals(1_000L, afterRestart.state.queue("B")!!.playingStartedAtMillis)
        assertEquals(9_000L, afterRestart.state.queue("A")!!.playingStartedAtMillis)
    }

    @Test
    fun eachOperationGetsTheStateAtItsOwnEnd() {
        val posted = mutableListOf<Runnable>()
        val store = TerminalRollbackStore(directory, post = { posted += it })
        val afterOp1 = persisted(machineA = MachineQueue(waiting = listOf(reg(1, "阿杰"))))
        val afterOp2 = persisted(machineA = MachineQueue(waiting = listOf(reg(1, "阿杰"), reg(2, "小林"))))
        var live = afterOp1
        store.noteAppended(entry("e1", 1_000L)) { live }
        posted.removeAt(0).run()
        live = afterOp2
        // One operation on two paired machines writes two entries: one point.
        store.noteAppended(entry("e2", 1_010L)) { live }
        store.noteAppended(entry("e3", 1_010L, category = AuditLogCategory.MACHINE_B)) { live }
        assertEquals(1, posted.size)
        posted.removeAt(0).run()

        assertEquals(afterOp1.machines, store.savedState(QUEUE_ID, "e1")?.machines)
        assertEquals(afterOp2.machines, store.savedState(QUEUE_ID, "e2")?.machines)
        val point = runBlocking { store.point(QUEUE_ID, "e2") }!!
        assertEquals(setOf("e2", "e3"), point.eventIds)
        assertEquals(listOf("e1", "e2", "e3"), runBlocking { store.appendOrder(QUEUE_ID) })
    }

    @Test
    fun rollingBackToAnEntryOfAnOperationKeepsTheWholeOperation() {
        val saved = persisted(machineA = MachineQueue(waiting = listOf(reg(2, "小林"))), machineB = MachineQueue(waiting = listOf(reg(3, "阿明"))))
        val current = engineState("A" to MachineQueue(), "B" to MachineQueue(waiting = listOf(reg(3, "阿明"))))
        val logs = listOf(
            entry("later", 3_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(2)),
            entry("opB", 2_000L, category = AuditLogCategory.MACHINE_B),
            entry("opA", 2_000L)
        )
        val decision = planQueueRollback(input(current, logs), QUEUE_ID, "opA", "later") {
            RollbackPoint(saved, setOf("opA", "opB"))
        }
        val plan = (decision as QueueRollbackDecision.Plan).plan
        assertEquals(listOf("later"), plan.undone.map { it.id })
        assertEquals(listOf("later"), (0 until plan.previewPayload(QUEUE_ID) { null }.getJSONArray("undone").length())
            .map { plan.previewPayload(QUEUE_ID) { null }.getJSONArray("undone").getJSONObject(it).getString("event_id") })
    }

    @Test
    fun theOrderOfAppendingCountsNotTheTimes() {
        val saved = persisted(machineA = MachineQueue(waiting = listOf(reg(2, "小林"), reg(3, "阿明"))))
        val current = engineState("A" to MachineQueue(), "B" to MachineQueue())
        // After a restart the log is ordered by time; u0 was appended last with an earlier time.
        val logs = listOf(
            entry("u1", 3_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(2)),
            entry("u0", 2_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(3)),
            entry("p", 1_000L)
        )
        val order = listOf("p", "u1", "u0")
        val point: (String) -> RollbackPoint? = { RollbackPoint(saved, setOf("p")) }
        assertEquals(
            ROLLBACK_CHANGED_MEANWHILE,
            refusal(planQueueRollback(input(current, logs, appendOrder = order), QUEUE_ID, "p", "u1", point))
        )
        val plan = (planQueueRollback(input(current, logs, appendOrder = order), QUEUE_ID, "p", "u0", point)
            as QueueRollbackDecision.Plan).plan
        assertEquals(listOf("u0", "u1"), plan.undone.map { it.id })
        assertEquals("u0", plan.latestEventId)
    }

    @Test
    fun appendOrderOutlastsARestart() {
        val store = TerminalRollbackStore(directory)
        store.noteAppended(entry("e1", 2_000L))
        store.noteAppended(entry("e2", 1_000L))
        store.record(persisted())
        store.noteAppended(entry("e3", 3_000L))
        store.record(persisted(revision = 2L))
        store.awaitIdle()

        val reopened = TerminalRollbackStore(directory)
        assertEquals(listOf("e1", "e2", "e3"), runBlocking { reopened.appendOrder(QUEUE_ID) })
        assertTrue(runBlocking { reopened.point(QUEUE_ID, "e3") } != null)
        assertEquals("e3", reopened.availability(QUEUE_ID, true, emptyList()).latestEventId)
    }

    // ---- Helpers ----------------------------------------------------------------------------

    private class Scenario(
        val current: QueueEngineState,
        val logs: List<AuditLogEntry>,
        val savedState: PersistedQueueState
    ) {
        val saved: (String) -> RollbackPoint? = { if (it == "p") RollbackPoint(savedState, setOf("p")) else null }
        fun input(open: Boolean = true) = QueueRollbackInput(
            queueId = QUEUE_ID,
            registrationOpen = open,
            state = current,
            machineIds = listOf(MachineId.A, MachineId.B),
            auditLogs = logs,
            policy = QueueEnginePolicy(),
            machineName = { "机台 ${it.name}" },
            waitingPosition = ::position,
            nowMillis = 9_000L
        )
    }

    /** 小林 waited at A at the point and was removed after it. */
    private fun simpleScenario() = Scenario(
        current = engineState("A" to MachineQueue(), "B" to MachineQueue()),
        logs = listOf(
            entry("latest", 2_000L, type = PublicQueueEventType.REGISTRATION_REMOVED, keys = listOf(2)),
            entry("p", 1_000L)
        ),
        savedState = persisted(machineA = MachineQueue(waiting = listOf(reg(2, "小林"))))
    )

    private class RollbackHost(private val scenario: Scenario) : ManagementTerminalHost {
        var applied: QueueRollbackPlan? = null
        var appliedSource: AuditLogSource? = null
        override val currentVenueName = "测试机厅"
        override val currentTerminalName = "入口终端"
        override fun saveNames(venueName: String, terminalName: String) = error("unused")
        override fun setSizeLevel(level: Int) = error("unused")
        override suspend fun checkForUpdate(): Pair<Boolean, String> = error("unused")
        override val currentProfiles = emptyList<PlayerProfile>()
        override fun nicknameConflictsWithQueue(nickname: String, profileId: String?) = false
        override suspend fun saveProfile(profile: PlayerProfile, source: AuditLogSource, auditEntry: AuditLogEntry?) =
            error("unused")
        var appliedCommandId: String? = null
        override suspend fun rollbackInput() = scenario.input()
        override suspend fun rollbackPoint(queueId: String, eventId: String) = scenario.saved(eventId)
        override fun applyRollback(plan: QueueRollbackPlan, source: AuditLogSource, commandId: String) {
            applied = plan
            appliedSource = source
            appliedCommandId = commandId
        }
        override suspend fun complete(commandId: String, applied: Boolean, detail: String, resultPayload: JSONObject?) = true
    }

    private fun input(
        current: QueueEngineState,
        logs: List<AuditLogEntry>,
        machines: List<MachineId> = listOf(MachineId.A, MachineId.B),
        policy: QueueEnginePolicy = QueueEnginePolicy(),
        now: Long = 9_000L,
        appendOrder: List<String>? = null
    ) = QueueRollbackInput(
        queueId = QUEUE_ID,
        registrationOpen = true,
        state = current,
        machineIds = machines,
        auditLogs = logs,
        policy = policy,
        machineName = { "机台 ${it.name}" },
        waitingPosition = ::position,
        nowMillis = now,
        appendOrder = appendOrder
    )

    private fun plan(
        input: QueueRollbackInput,
        eventId: String,
        latest: String,
        saved: (String) -> PersistedQueueState?
    ): QueueRollbackPlan = when (val decision = planQueueRollback(input, QUEUE_ID, eventId, latest) { id ->
        saved(id)?.let { RollbackPoint(it, setOf(id)) }
    }) {
        is QueueRollbackDecision.Plan -> decision.plan
        is QueueRollbackDecision.Refuse -> error("refused: ${decision.detail}")
    }

    private fun refusal(decision: QueueRollbackDecision): String =
        (decision as? QueueRollbackDecision.Refuse)?.detail ?: error("not refused")

    private fun stateFiles(): List<File> =
        directory.listFiles().orEmpty().filter { it.name.matches(Regex("[0-9]{12}\\.json")) }

    private companion object {
        const val QUEUE_ID = "00000000-0000-0000-0000-000000000001"
        const val OTHER_QUEUE_ID = "00000000-0000-0000-0000-000000000002"
        const val COMMAND_ID = "00000000-0000-0000-0000-000000000401"

        fun position(state: QueueEngineState, machine: MachineId, key: Int): String? =
            state.queue(machine.name)?.waiting?.indexOfFirst { it.key == key }
                ?.takeIf { it >= 0 }?.let { "${machine.name}${it + 1}" }

        fun reg(key: Int, name: String, createdAt: Long = 500L, partner: Int? = null) = Registration(
            key = key,
            displayId = name,
            preference = PlayPreference.OPEN_TO_JOIN,
            createdAtMillis = createdAt,
            fixedPartnerKey = partner
        )

        fun engineState(vararg queues: Pair<String, MachineQueue>) = QueueEngineState(linkedMapOf(*queues))

        const val P1 = "00000000-0000-0000-0000-000000000901"
        const val P2 = "00000000-0000-0000-0000-000000000902"

        fun onlinePending(key: Int, name: String, startedAt: Long, skipped: Int = 0) = reg(key, name).copy(
            requiresOnSiteCheckIn = true,
            isTemporary = false,
            wasOnlineRegistration = true,
            temporaryAwaySkippedTurns = skipped,
            onSiteCheckInStartedAtMillis = startedAt
        )

        fun entry(
            id: String,
            at: Long,
            type: PublicQueueEventType? = PublicQueueEventType.QUEUE_REORDERED,
            keys: List<Int> = emptyList(),
            queueId: String = QUEUE_ID,
            category: AuditLogCategory = AuditLogCategory.MACHINE_A,
            notices: Map<Int, PlayerNoticeKind> = emptyMap()
        ) = AuditLogEntry(
            id = id,
            timestampMillis = at,
            category = category,
            title = "排队已调整",
            detail = "已调整“阿杰”的位置。",
            queueId = queueId,
            publicEventType = type,
            affectedRegistrationKeys = keys,
            playerNotices = notices.map { (key, kind) -> PlayerNotice(key, kind, "通知", "通知内容。") }
        )

        fun persisted(
            machineA: MachineQueue = MachineQueue(),
            machineB: MachineQueue = MachineQueue(),
            machineC: MachineQueue? = null,
            statusA: MachineStatus = MachineStatus(),
            queueId: String = QUEUE_ID,
            revision: Long = 1L,
            registrationOpen: Boolean = true,
            pairedOrders: Map<String, List<Int>> = emptyMap()
        ) = PersistedQueueState(
            queueId = queueId,
            revision = revision,
            machines = linkedMapOf<MachineId, PersistedMachineState>().apply {
                put(MachineId.A, PersistedMachineState(machineA, statusA, pairedOrder = pairedOrders["A"].orEmpty()))
                put(MachineId.B, PersistedMachineState(machineB, pairedOrder = pairedOrders["B"].orEmpty()))
                machineC?.let { put(MachineId.C, PersistedMachineState(it)) }
            },
            registrationOpen = registrationOpen,
            nextRegistrationKey = 20,
            savedAtMillis = 1_000L
        )
    }
}
