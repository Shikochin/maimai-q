package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The log says what the operation did (review 2026-12-21: “确保日志内容与实际行为完全匹配”): each
 * case runs the engine and reads the entries the terminal writes for it.
 */
class AuditLogMatchesActionTest {
    private fun r(key: Int, name: String, preference: PlayPreference = PlayPreference.SOLO) = Registration(
        key = key,
        displayId = name,
        preference = preference,
        createdAtMillis = 100L + key,
        isTemporary = false,
        playerProfileId = "p$key"
    )

    private val a = r(1, "甲")
    private val b = r(2, "乙")
    private val c = r(3, "丙")
    private val d = r(4, "丁")
    private val playing = MachineQueue(playing = listOf(a), waiting = listOf(b, c, d), playingStartedAtMillis = 500L)

    private fun run(before: MachineQueue, action: QueueAction, origin: QueueActionOrigin = QueueActionOrigin.ON_SITE_TERMINAL): MachineQueue {
        val execution = QueueEngine.execute(
            QueueEngineState.single("A", before),
            action,
            QueueActionContext(atMillis = 1_000_000L, origin = origin)
        )
        check(execution is QueueActionExecution.Applied) { "rejected: $execution" }
        return execution.state.queue("A")!!
    }

    private fun logs(
        before: MachineQueue,
        action: QueueAction,
        eventType: PublicQueueEventType? = null,
        affected: Collection<Int> = emptyList(),
        title: String? = null,
        classify: Boolean = true,
        logBefore: MachineQueue = before,
        source: AuditLogSource = AuditLogSource.ON_SITE_TERMINAL
    ): List<AuditLogEntry> = createQueueAuditLogs(
        category = AuditLogCategory.MACHINE_A,
        machineLabel = "机台 A",
        before = logBefore,
        after = run(before, action),
        titleOverride = title,
        publicEventTypeOverride = eventType,
        affectedRegistrationKeysOverride = affected,
        source = source,
        classifyAvailabilityOutcomes = classify,
        semanticAction = action
    )

    @Test
    fun aNoShowAtThePlayingPositionIsOneEntryThatSaysWhoEnteredInstead() {
        val entries = logs(
            playing,
            QueueAction.MarkNoShow("A", setOf(1), NoShowResolution.REMOVE),
            PublicQueueEventType.NO_SHOW_REMOVED,
            setOf(1)
        )
        val main = entries.single { it.parentId == null }
        assertEquals("记录未到场并移除登记", main.title)
        assertTrue(main.detail, "游玩位置由“甲”变为“乙”" in main.detail)
        assertFalse(entries.any { it.title == "进入游玩位置" })
        assertTrue(1 in main.affectedRegistrationKeys && 2 in main.affectedRegistrationKeys)
    }

    @Test
    fun aNoShowOfTheNextRegistrationWhileARoundIsPlayedDoesNotPromiseItWillNotEnter() {
        val entry = logs(
            playing,
            QueueAction.MarkNoShow("A", setOf(2), NoShowResolution.MOVE_TO_TAIL, startNextWhenPlayingBecomesEmpty = true),
            PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            setOf(2)
        ).single()
        assertEquals("“乙”本次未到场，登记已移至队尾。", entry.detail)
        val started = logs(
            MachineQueue(waiting = listOf(b, c, d)),
            QueueAction.MarkNoShow("A", setOf(2), NoShowResolution.MOVE_TO_TAIL, startNextWhenPlayingBecomesEmpty = true),
            PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            setOf(2)
        ).single()
        assertTrue(started.detail, "本次不会重新进入游玩位置" in started.detail)
    }

    @Test
    fun joiningWithTheTwoMachineChoiceSaysTheChoice() {
        // Found end to end (2026-12-21): 加入排队 with 允许系统在当前机台和 … 之间安排登记 ticked
        // read only “已加入排队”.
        fun detail(vararg joined: Registration) = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = MachineQueue(waiting = listOf(b)),
            after = MachineQueue(waiting = listOf(b) + joined),
            source = AuditLogSource.ON_SITE_TERMINAL
        ).single().detail
        val arranged = r(7, "己").copy(alsoQueuesAtPairedMachine = true)
        assertEquals("“己”已加入排队，并允许系统在两台机台之间安排登记。", detail(arranged))
        assertEquals(
            "“己”、“庚”已加入排队；“己”已允许系统在两台机台之间安排登记。",
            detail(arranged, r(8, "庚"))
        )
        assertEquals("“庚”已加入排队。", detail(r(8, "庚")))
    }

    @Test
    fun oneOfTwoInARoundMissingLeavesThePlayingPositionWhileTheOtherPlaysOn() {
        // Found end to end (2026-12-21): the management app's 记录未到场并移至队尾 for one of two
        // in a round said no new round would start for them, as if a round had begun.
        val round = MachineQueue(playing = listOf(a, b), waiting = listOf(c, d), playingStartedAtMillis = 500L)
        val entry = logs(
            round,
            QueueAction.MarkNoShow("A", setOf(1), NoShowResolution.MOVE_TO_TAIL, startNextWhenPlayingBecomesEmpty = true),
            PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            setOf(1)
        ).single { it.parentId == null }
        assertEquals(listOf(b), run(round, QueueAction.MarkNoShow("A", setOf(1), NoShowResolution.MOVE_TO_TAIL, startNextWhenPlayingBecomesEmpty = true)).playing)
        assertTrue(entry.detail, entry.detail.startsWith("“甲”本次未到场，登记已离开游玩位置并移至队尾。"))
        assertFalse(entry.detail, "本次不会重新进入游玩位置" in entry.detail)
    }

    @Test
    fun aNoShowOfARegistrationSentBackToTheOtherMachineIsStillTheOperation() {
        // The baseline across the pair leaves out the registration that went back (it has its
        // own entry, 回到 …): the entry is 记录未到场, and the place was not empty before.
        val arrived = r(9, "外")
        val before = MachineQueue(playing = listOf(arrived), waiting = listOf(b, c), playingStartedAtMillis = 500L)
        val after = MachineQueue(playing = listOf(b), waiting = listOf(c), playingStartedAtMillis = 1_000_000L)
        val entry = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = before.removeAll(setOf(9)),
            after = after,
            publicEventTypeOverride = PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            classifyAvailabilityOutcomes = true,
            semanticAction = QueueAction.MarkNoShow("A", setOf(9), NoShowResolution.MOVE_TO_TAIL),
            playingBefore = before.playing
        ).single()
        assertEquals("记录未到场", entry.title)
        assertTrue(entry.detail, "游玩位置由“外”变为“乙”" in entry.detail)
    }

    @Test
    fun undoingARoundEndRestoresTheNoShowCountItHadClearedWithoutRecordingANewOne() {
        val before = playing.copy(playing = listOf(a.copy(noShowCount = 1)))
        val done = run(before, QueueAction.FinishRound("A"))
        val entry = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = done,
            after = before,
            titleOverride = "撤销：本轮已结束",
            publicEventTypeOverride = PublicQueueEventType.QUEUE_RESTORED
        ).single()
        assertTrue(entry.detail, "“甲”的未到场记录已恢复为 1 次" in entry.detail)
        assertFalse(entry.detail, "已记录第" in entry.detail)
        assertFalse(entry.detail, "正常完成游玩" in entry.detail)
    }

    @Test
    fun advancingToAWaitingPositionSaysWhoseRoundsWereRecorded() {
        val main = logs(playing, QueueAction.AdvanceToWaitingPosition("A", setOf(3))).single { it.parentId == null }
        assertEquals("推进至指定等待位置", main.title)
        assertTrue(main.detail, "已补记游玩轮次，" in main.detail && "的登记已回到队尾" in main.detail)
        assertTrue(main.detail, "“乙”" in main.detail.substringBefore("的登记已回到队尾"))
    }

    @Test
    fun aRegistrationRemovedByNameAtItsSkipLimitWasRemovedByThatOperation() {
        val before = playing.copy(
            waiting = listOf(b.copy(absenceStatus = QueueAbsenceStatus.TEMPORARILY_AWAY, temporaryAwaySkippedTurns = 3), c, d)
        )
        val entry = logs(before, QueueAction.RemoveRegistrations("A", setOf(2)), source = AuditLogSource.MANAGEMENT_APP).single()
        assertEquals("移除登记", entry.title)
        assertEquals("“乙”的登记已移除。", entry.detail)
        assertEquals(PublicQueueEventType.REGISTRATION_REMOVED, entry.publicEventType)
    }

    @Test
    fun aRegistrationMovedIntoTheRoundChangesThePreferenceOfThisRound() {
        val entry = logs(
            MachineQueue(playing = listOf(a), waiting = listOf(b, c), playingStartedAtMillis = 500L),
            QueueAction.MoveWaitingRegistrationIntoCurrentRound("A", 2),
            classify = false
        ).single()
        assertEquals("补入至游玩位置", entry.title)
        assertFalse(entry.detail, "本轮游玩结束后生效" in entry.detail)
    }

    @Test
    fun aRoundEndedWithNobodyWaitingSaysTheSamePlayersPlayAgain() {
        val entry = logs(MachineQueue(playing = listOf(a), playingStartedAtMillis = 500L), QueueAction.FinishRound("A")).single()
        assertTrue(entry.detail, "“甲”再次进入游玩位置" in entry.detail)
        assertFalse(entry.detail, "游玩计时已重新开始" in entry.detail)
    }

    @Test
    fun joiningWithAFriendIsAJoinThatSaysThePair() {
        val friend = r(10, "友", PlayPreference.OPEN_TO_JOIN)
        val pairWithWaiting = logs(
            MachineQueue(playing = listOf(a), waiting = listOf(b.copy(preference = PlayPreference.OPEN_TO_JOIN)), playingStartedAtMillis = 500L),
            QueueAction.CreateFixedPairWithRegistration("A", 2, friend)
        ).single()
        assertEquals("加入排队", pairWithWaiting.title)
        assertTrue(pairWithWaiting.detail, "“乙”已与“友”组成固定组合" in pairWithWaiting.detail)
        // 与朋友共同游玩 on the terminal: the player's own registration was held in the queue
        // while the friend was chosen, unlogged; both join in one entry.
        val staged = r(9, "临", PlayPreference.OPEN_TO_JOIN)
        val withStaged = playing.copy(waiting = playing.waiting + staged)
        val entry = logs(
            withStaged,
            QueueAction.CreateFixedPairWithRegistration("A", 9, friend, advanceWhenPlayingEmpty = true),
            logBefore = withStaged.removeAll(setOf(9))
        ).single()
        assertEquals("加入排队", entry.title)
        assertEquals("“临”、“友”已加入排队；“临”已与“友”组成固定组合。", entry.detail)
    }

    @Test
    fun aPairFormedOfTwoWaitingRegistrationsIsSaidOnce() {
        val entry = logs(
            MachineQueue(
                playing = listOf(a),
                waiting = listOf(b.copy(preference = PlayPreference.OPEN_TO_JOIN), c.copy(preference = PlayPreference.OPEN_TO_JOIN)),
                playingStartedAtMillis = 500L
            ),
            QueueAction.CreateFixedPair("A", 2, 3)
        ).single()
        assertEquals("组成固定组合", entry.title)
        assertEquals(1, Regex("组成固定组合").findAll(entry.detail).count())
    }

    @Test
    fun anOperationWhoseEveryChangeWasAnOutcomeKeepsItsOwnEntry() {
        val entries = logs(
            MachineQueue(waiting = listOf(b.copy(absenceStatus = QueueAbsenceStatus.DEFER_ONE_ROUND))),
            QueueAction.EnterPlayingPosition("A")
        )
        val main = entries.single { it.parentId == null }
        assertEquals("进入游玩位置", main.title)
        assertEquals("没有登记进入游玩位置。", main.detail)
        assertEquals("自动解除暂缓一次", entries.single { it.parentId == main.id }.title)
    }

    @Test
    fun theRoundsOnlyRegistrationLeavingIsWrittenAsLeaving() {
        val entry = logs(playing, QueueAction.RemoveCurrentRoundAndStartNext("A"), title = "登记已退出排队").single()
        assertEquals("退出排队", entry.title)
        assertTrue(entry.detail, entry.detail.startsWith("“甲”已退出排队"))
    }

    @Test
    fun aTransferNamesThePartnerLeftBehindAndWhatTheRegistrationKeeps() {
        val moved = b.copy(
            absenceStatus = QueueAbsenceStatus.TEMPORARILY_AWAY,
            temporaryAwaySkippedTurns = 2,
            fixedPartnerKey = 3,
            preference = PlayPreference.OPEN_TO_JOIN,
            alsoQueuesAtPairedMachine = true
        )
        val entry = createMachineTransferAuditLog(
            category = AuditLogCategory.MACHINE_A,
            sourceMachineLabel = "机台 A",
            destinationMachineLabel = "机台 C",
            registrations = listOf(moved),
            releasedPartnerRegistrations = listOf(c.copy(fixedPartnerKey = 2, preference = PlayPreference.OPEN_TO_JOIN)),
            arrivedRegistrations = listOf(
                moved.copy(temporaryAwaySkippedTurns = 0, fixedPartnerKey = null, alsoQueuesAtPairedMachine = false)
            )
        )!!
        assertTrue(entry.detail, "“乙”与“丙”的固定组合已解除" in entry.detail)
        assertTrue(entry.detail, "“乙”的暂时离开状态已保留，尚未轮空" in entry.detail)
        assertFalse(entry.detail, "已轮空 2 次已保留" in entry.detail)
        assertTrue(entry.detail, "“乙”不再由系统在两台机台之间安排" in entry.detail)
    }

    @Test
    fun aPairMemberMovedToAMachineForOnePlayerIsNotSaidToBeOpenToOthers() {
        // Independent review 2026-12-21: the moved one plays alone there, and the entry said both
        // registrations had become 允许他人加入, then that it had become 单人游玩.
        val moved = b.copy(fixedPartnerKey = 3, preference = PlayPreference.OPEN_TO_JOIN)
        val entry = createMachineTransferAuditLog(
            category = AuditLogCategory.MACHINE_A,
            sourceMachineLabel = "机台 A",
            destinationMachineLabel = "机台 C",
            registrations = listOf(moved),
            releasedPartnerRegistrations = listOf(c.copy(fixedPartnerKey = 2, preference = PlayPreference.OPEN_TO_JOIN)),
            destinationMachineCapacity = 1,
            arrivedRegistrations = listOf(moved.copy(preference = PlayPreference.SOLO, fixedPartnerKey = null))
        )!!
        assertTrue(entry.detail, "“乙”与“丙”的固定组合已解除，“丙”的本次游玩偏好已改为“允许他人加入”" in entry.detail)
        assertTrue(entry.detail, "“乙”的本次游玩偏好已改为“单人游玩”" in entry.detail)
        assertFalse(entry.detail, "两份登记" in entry.detail)
    }

    @Test
    fun aNoShowOfTheOnlyPlayerBroughtOverWithNobodyToEnterIsStillWrittenHere() {
        // Independent review 2026-12-21: the baseline leaves out the registration that went back,
        // so the queue looked unchanged and the operation had no entry on this machine.
        val entry = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = MachineQueue(),
            after = MachineQueue(),
            publicEventTypeOverride = PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            classifyAvailabilityOutcomes = true,
            semanticAction = QueueAction.MarkNoShow("A", setOf(9), NoShowResolution.MOVE_TO_TAIL),
            playingBefore = listOf(r(9, "外"))
        ).single()
        assertEquals("游玩位置由“外”变为空。", entry.detail)
    }

    @Test
    fun aMergedNoShowNamesEveryoneWhoHeldThePlayingPosition() {
        // Independent review 2026-12-21: a registration brought over that the same no-show sent
        // back was left out of who held the place.
        val returned = r(9, "外")
        val entry = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = MachineQueue(playing = listOf(a), waiting = listOf(b), playingStartedAtMillis = 500L),
            after = MachineQueue(playing = listOf(b), waiting = listOf(a.copy(noShowCount = 1)), playingStartedAtMillis = 1_000_000L),
            publicEventTypeOverride = PublicQueueEventType.NO_SHOW_MOVED_TO_TAIL,
            affectedRegistrationKeysOverride = setOf(1, 9),
            classifyAvailabilityOutcomes = true,
            semanticAction = QueueAction.MarkNoShow("A", setOf(1, 9), NoShowResolution.MOVE_TO_TAIL, startNextWhenPlayingBecomesEmpty = true),
            playingBefore = listOf(a, returned)
        ).single { it.parentId == null }
        assertTrue(entry.detail, "游玩位置由“甲”、“外”变为“乙”" in entry.detail)
    }

    @Test
    fun aMachineReachedFromItsPairNamesEveryoneNowPlaying() {
        // Independent review 2026-12-21: the registration brought over has its own entry, but it
        // plays beside this machine's own, and the sentence read as if they played alone.
        val entry = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = MachineQueue(waiting = listOf(b)),
            after = MachineQueue(playing = listOf(b), playingStartedAtMillis = 1_000_000L),
            classifyAvailabilityOutcomes = true,
            playingAfter = listOf(b, r(9, "外"))
        ).single()
        assertTrue(entry.detail, "游玩位置由空变为“乙”、“外”" in entry.detail)
    }

    @Test
    fun aNoShowThatEndsAFixedPairSaysSo() {
        // Independent review 2026-12-21: the partner who stays loses the pair, and no entry said it.
        val pairB = b.copy(fixedPartnerKey = 3, preference = PlayPreference.OPEN_TO_JOIN)
        val pairC = c.copy(fixedPartnerKey = 2, preference = PlayPreference.OPEN_TO_JOIN)
        val round = MachineQueue(playing = listOf(pairB, pairC), waiting = listOf(d), playingStartedAtMillis = 500L)
        val action = QueueAction.MarkNoShow("A", setOf(2), NoShowResolution.REMOVE)
        assertNull(run(round, action).playing.single { it.key == 3 }.fixedPartnerKey)
        val entry = logs(round, action, PublicQueueEventType.NO_SHOW_REMOVED, setOf(2))
            .single { it.parentId == null }
        assertTrue(
            entry.detail,
            "“乙”与“丙”的固定组合已解除，“丙”的本次游玩偏好已改为“允许他人加入”。" in entry.detail
        )
        assertTrue(3 in entry.affectedRegistrationKeys)
    }

    @Test
    fun managementPairTitlesNameWhatWasDone() {
        assertEquals("加入排队", shownAuditLogTitle(managementQueueActionLogTitle(ManagementQueueAction.CREATE_FIXED_PAIR_WITH_REGISTRATION)))
        assertEquals("组成固定组合", shownAuditLogTitle(managementQueueActionLogTitle(ManagementQueueAction.CREATE_FIXED_PAIR)))
        // 清空全部登记 of the management app stays 移除登记, its detail naming every registration
        // (maintainer's decision, docs/reviews/copy-consistency-2026-12-21.md 六.4).
        assertEquals("移除登记", shownAuditLogTitle(managementQueueActionLogTitle(ManagementQueueAction.REMOVE_REGISTRATIONS)))
    }

    @Test
    fun timerRestartsAreNamedAsTheirButtonsAndSayWhichTimerStartedAgain() {
        // The 管理端 machine menu's buttons (review 2026-12-21): the log title is the button's name,
        // its detail says which timer started again and whose.
        val online = b.copy(requiresOnSiteCheckIn = true, onSiteCheckInStartedAtMillis = 200L)
        val round = MachineQueue(playing = listOf(a), waiting = listOf(online, c), playingStartedAtMillis = 500L)
        fun entry(action: QueueAction, title: String) = logs(
            round, action, title = title, source = AuditLogSource.MANAGEMENT_APP
        ).single()

        val playing = entry(QueueAction.RestartPlayingTimer("A"), managementQueueActionLogTitle(ManagementQueueAction.RESTART_PLAYING_TIMER))
        assertEquals("重新开始游玩计时", playing.title)
        assertEquals("游玩计时已重新开始。", playing.detail)

        val pending = entry(QueueAction.RestartPendingCheckInTimers("A"), managementQueueActionLogTitle(ManagementQueueAction.RESTART_PENDING_CHECK_IN_TIMERS))
        assertEquals("重新开始待签到计时", pending.title)
        assertEquals("“乙”的待签到计时已重新开始。", pending.detail)

        val all = entry(QueueAction.RestartMachineTimers("A"), managementQueueActionLogTitle(ManagementQueueAction.RESTART_MACHINE_TIMERS))
        assertEquals("重新开始全部计时", all.title)
        assertEquals("游玩计时已重新开始；“乙”的待签到计时已重新开始。", all.detail)

        // An undo puts the earlier start back: it is not a restart.
        val undone = createQueueAuditLogs(
            category = AuditLogCategory.MACHINE_A,
            machineLabel = "机台 A",
            before = run(round, QueueAction.RestartMachineTimers("A")),
            after = round,
            titleOverride = "撤销：重新开始全部计时",
            publicEventTypeOverride = PublicQueueEventType.QUEUE_RESTORED,
            source = AuditLogSource.ON_SITE_TERMINAL
        ).single()
        assertTrue(undone.detail, "游玩计时已恢复为原来的开始时间" in undone.detail)
        assertTrue(undone.detail, "“乙”的待签到计时已恢复为原来的开始时间" in undone.detail)
        assertFalse(undone.detail, "已重新开始" in undone.detail)

        // Entries 1.4.0 to 1.4.3 stored are shown in the same words.
        assertEquals("重新开始游玩计时", shownAuditLogTitle("重新开始本轮计时"))
        assertEquals("重新开始全部计时", shownAuditLogTitle("重新开始机台全部计时"))
    }
}
