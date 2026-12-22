package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules the management app's queue sheets take from the terminal (review of 2026-12-13). */
class ManagementQueueRulesTest {
    private fun registration(
        id: String,
        playing: Boolean = false,
        preference: String = "OPEN_TO_JOIN",
        pending: Boolean = false,
        deferred: Boolean = false,
        away: Boolean = false,
        skips: Boolean = false,
        pairId: String? = null,
        deferUsed: Boolean = false,
        next: Boolean? = null
    ) = ManagementRegistration(
        registrationId = id,
        displayId = id,
        profileId = null,
        qqNumber = null,
        preference = preference,
        position = if (playing) "PLAYING" else "WAITING",
        waitingPosition = null,
        pendingCheckIn = pending,
        deferredOnce = deferred,
        temporarilyAway = away,
        fixedPair = pairId != null,
        fixedPairId = pairId,
        temporaryAwaySkippedTurns = 0,
        skipsOneTurn = skips,
        deferOneRoundUsed = deferUsed,
        nextGroup = next
    )

    private fun machine(
        playing: List<ManagementRegistration> = emptyList(),
        positions: List<List<ManagementRegistration>> = emptyList(),
        capacity: Int = 2,
        playingSince: Long? = null,
        operational: Boolean = true,
        registrationCount: Int = playing.size + positions.sumOf { it.size }
    ) = ManagementMachine(
        id = "A",
        name = "机台 A",
        stableId = "1".repeat(32),
        groupId = DEFAULT_MACHINE_GROUP_ID,
        capacity = capacity,
        operational = operational,
        stopReason = if (operational) null else "MAINTENANCE",
        stopReasonDetail = null,
        configuration = MachineConfiguration(remark = "机台 A", capacity = capacity),
        registrationCount = registrationCount,
        playingStartedAtMillis = playingSince,
        playing = playing,
        waitingPositions = positions.mapIndexed { index, registrations ->
            ManagementWaitingPosition(index + 1, registrations, estimatedWaitMinutes = null, commonPlayPreview = null)
        }
    )

    // Pinning (F1, F2) ------------------------------------------------------------------------------

    @Test
    fun aPinnedPositionIsFoundAgainWhereverItNowStands() {
        val before = machine(positions = listOf(listOf(registration("a")), listOf(registration("b"), registration("c"))))
        assertEquals(2, managementPinnedPosition(before, playing = false, pinned = listOf("b", "c"))?.index)
        // The registration ahead left: the same two now stand first.
        val after = machine(positions = listOf(listOf(registration("b"), registration("c"))))
        val found = managementPinnedPosition(after, playing = false, pinned = listOf("b", "c"))
        assertEquals(1, found?.index)
        assertEquals(listOf("b", "c"), found?.registrations?.map { it.registrationId })
    }

    @Test
    fun aPositionHoldingOthersIsNotActedOn() {
        // The round ended: position 1 now holds who stood at position 2.
        val after = machine(playing = listOf(registration("a", playing = true)), positions = listOf(listOf(registration("b"))))
        assertNull(managementPinnedPosition(after, playing = false, pinned = listOf("a")))
        // Someone joined the registration chosen alone, or the order changed.
        val joined = machine(positions = listOf(listOf(registration("a"), registration("d"))))
        assertNull(managementPinnedPosition(joined, playing = false, pinned = listOf("a")))
        assertNull(managementPinnedPosition(machine(positions = listOf(listOf(registration("c"), registration("b")))), false, listOf("b", "c")))
        assertNull(managementPinnedPosition(joined, playing = false, pinned = emptyList()))
    }

    @Test
    fun thePlayingPositionIsPinnedByWhoPlays() {
        val now = machine(playing = listOf(registration("a", playing = true)))
        assertEquals(listOf("a"), managementPinnedPosition(now, playing = true, pinned = listOf("a"))?.registrations?.map { it.registrationId })
        assertNull(managementPinnedPosition(now, playing = true, pinned = listOf("b")))
        // An empty playing position stays the one it was while nobody enters.
        assertEquals(ManagementPinnedPosition(null, emptyList()), managementPinnedPosition(machine(), playing = true, pinned = emptyList()))
        assertNull(managementPinnedPosition(now, playing = true, pinned = emptyList()))
    }

    @Test
    fun aRoundSheetIsPinnedByWhoPlaysAndWhoEntersNext() {
        val opened = machine(playing = listOf(registration("a", playing = true)), positions = listOf(listOf(registration("b")), listOf(registration("c"))))
        val pin = managementRoundPin(opened)
        assertEquals(ManagementRoundPin(listOf("a"), listOf("b")), pin)
        // The next one deferred meanwhile: another group would enter, so the sheet no longer holds.
        val deferred = machine(
            playing = listOf(registration("a", playing = true)),
            positions = listOf(listOf(registration("b", deferred = true)), listOf(registration("c")))
        )
        assertFalse(managementRoundPin(deferred) == pin)
    }

    // The next group and 未到场 (F5) ---------------------------------------------------------------

    @Test
    fun removingOthersOffersNoShowWhenItApplies() {
        val queue = machine(
            playing = listOf(registration("p", playing = true)),
            positions = listOf(
                listOf(registration("f")),
                listOf(registration("g"), registration("h")),
                listOf(registration("away", away = true)),
                listOf(registration("online", pending = true))
            )
        )
        fun waiting(vararg ids: String) = queue.waiting.filter { it.registrationId in ids }
        // Playing, or the group that enters next: the button can be used.
        assertEquals("", managementRemovalNoShowReason(queue, queue.playing))
        assertEquals("", managementRemovalNoShowReason(queue, waiting("f")))
        // Not their turn yet, as the position menu says it.
        assertEquals("现在还未轮到这个位置中的玩家游玩，不能记录为未到场。", managementRemovalNoShowReason(queue, waiting("g", "h")))
        // Their own state comes before whether it is their turn.
        assertEquals("这份登记处于暂时离开状态，本次不会进入游玩位置，不能记录为未到场。", managementRemovalNoShowReason(queue, waiting("away")))
        assertEquals("这份线上登记尚未完成现场签到，不会进入游玩位置，不能记录为未到场。", managementRemovalNoShowReason(queue, waiting("online")))
        // A stopped machine comes first.
        val stopped = machine(playing = listOf(registration("p", playing = true)), operational = false)
        assertEquals(MANAGEMENT_QUEUE_MACHINE_STOPPED_REASON, managementRemovalNoShowReason(stopped, stopped.playing))
        // The reminder above it is the terminal's one sentence.
        assertEquals("除非已确认这组玩家不会回来，或现场有明确要求，否则不应移除他人的登记。", removalReminder(group = true))
        assertEquals("这名玩家不在现场时，应记录为未到场，并选择如何处理这份登记。", removalNoShowExplanation(group = false))
    }

    @Test
    fun theNextGroupSkipsPositionsThatCannotEnter() {
        val queue = machine(
            playing = listOf(registration("p", playing = true)),
            positions = listOf(
                listOf(registration("away", away = true)),
                listOf(registration("online", pending = true)),
                listOf(registration("d", deferred = true), registration("e")),
                listOf(registration("f"), registration("g")),
                listOf(registration("h"))
            )
        )
        assertEquals(listOf("f", "g"), managementNextWaitingGroup(queue).map { it.registrationId })
        assertTrue(managementCanMarkNoShow(queue, queue.playing.single()))
        assertTrue(managementCanMarkNoShow(queue, queue.waiting.first { it.registrationId == "f" }))
        // The first position on screen cannot enter, so it is not its turn either.
        assertFalse(managementCanMarkNoShow(queue, queue.waiting.first { it.registrationId == "away" }))
        assertFalse(managementCanMarkNoShow(queue, queue.waiting.first { it.registrationId == "h" }))
        assertEquals(
            "这份登记处于暂时离开状态，本次不会进入游玩位置，不能记录为未到场。",
            managementNoShowUnavailableReason(listOf(queue.waiting.first { it.registrationId == "away" }))
        )
        assertEquals("", managementNoShowUnavailableReason(listOf(registration("x"))))
    }

    @Test
    fun enterPlayingNamesOnlyEligibleRegistrationsAndKeepsMachineRemark() {
        val first = registration("北川", next = true)
        val waiting = registration("未签到", next = true, pending = true)
        val second = registration("小林", next = true)
        val single = machine(positions = listOf(listOf(first, waiting)))
        val two = machine(positions = listOf(listOf(first, waiting), listOf(second)))
        assertEquals("“北川”的登记将进入游玩位置 A。", managementEnterPlayingText(single))
        assertEquals("“北川”和“小林”的登记将进入游玩位置 A。", managementEnterPlayingText(two))
        assertEquals(
            "“北川”的登记将进入 右侧·机台 A 的游玩位置 A。",
            managementEnterPlayingText(single.copy(name = "右侧·机台 A"))
        )
        assertEquals("当前没有可以进入游玩位置的登记。", managementEnterPlayingText(machine()))
    }

    @Test
    fun nobodyIsNextWhenNoPositionCanEnter() {
        val queue = machine(positions = listOf(listOf(registration("a", skips = true)), listOf(registration("b", pending = true))))
        assertTrue(managementNextWaitingGroup(queue).isEmpty())
        assertEquals(
            "这组登记中有暂缓一次、轮空一次或暂时离开的登记，本次不会进入游玩位置，不能记录为未到场。",
            managementNoShowUnavailableReason(listOf(registration("x", skips = true), registration("y", away = true)))
        )
    }

    @Test
    fun theTerminalsOwnNextGroupIsUsedWhenTheServerForwardsIt() {
        val start = 1_000_000_000L
        val late = start + 21 * 60_000L
        // The terminal lets the third position in next (a pass it refuses, or the other machine
        // of a pair), and also marks the pending online registration whose turn comes with it.
        val told = machine(
            playing = listOf(registration("a", playing = true)),
            positions = listOf(
                listOf(registration("b", next = false)),
                listOf(registration("online", pending = true, next = true)),
                listOf(registration("c", next = true)),
                listOf(registration("d", next = false))
            ),
            playingSince = start
        )
        assertEquals(listOf("c"), managementNextWaitingGroup(told).map { it.registrationId })
        assertTrue(managementCanMarkNoShow(told, told.waiting.first { it.registrationId == "c" }))
        assertFalse(managementCanMarkNoShow(told, told.waiting.first { it.registrationId == "b" }))
        // 推进至此位置 is not offered for the group the terminal lets in next, but is beyond it.
        assertFalse(managementCanAdvanceTo(told, 3, told.waitingPositions[2].registrations, late))
        assertTrue(managementCanAdvanceTo(told, 4, told.waitingPositions[3].registrations, late))
        assertEquals(ManagementRoundPin(listOf("a"), listOf("c")), managementRoundPin(told))
        // The terminal names nobody (a stopped machine): nobody, not the first position on screen.
        val nobody = machine(positions = listOf(listOf(registration("b", next = false)), listOf(registration("c", next = false))))
        assertTrue(managementNextWaitingGroup(nobody).isEmpty())
        // From a server that does not forward it: the first position that can enter.
        val older = machine(positions = listOf(listOf(registration("b", deferred = true)), listOf(registration("c"), registration("d"))))
        assertEquals(listOf("c", "d"), managementNextWaitingGroup(older).map { it.registrationId })
    }

    // 推进至此位置 (F7) ------------------------------------------------------------------------------

    @Test
    fun advancingIsOfferedWhereTheTerminalOffersIt() {
        val start = 1_000_000_000L
        val late = start + 21 * 60_000L
        val positions = listOf(listOf(registration("b")), listOf(registration("c")), listOf(registration("d", away = true)))
        val queue = machine(playing = listOf(registration("a", playing = true)), positions = positions, playingSince = start)
        val c = queue.waitingPositions[1]
        assertTrue(managementCanAdvanceTo(queue, c.index, c.registrations, late))
        // Not within the 20 minutes of a round, not the next group, not one that cannot enter.
        assertFalse(managementCanAdvanceTo(queue, c.index, c.registrations, start + 20 * 60_000L))
        assertFalse(managementCanAdvanceTo(queue, 1, queue.waitingPositions[0].registrations, late))
        assertFalse(managementCanAdvanceTo(queue, 3, queue.waitingPositions[2].registrations, late))
        // Not on a machine for one, nor without a round.
        val single = machine(playing = listOf(registration("a", playing = true)), positions = positions, capacity = 1, playingSince = start)
        assertFalse(managementCanAdvanceTo(single, c.index, c.registrations, late))
        assertFalse(managementCanAdvanceTo(machine(positions = positions), c.index, c.registrations, late))
    }

    // 认领 (F4) ---------------------------------------------------------------------------------------

    @Test
    fun claimingSendsAPreferenceOnlyWhereTheTerminalDoes() {
        val open = registration("t")
        assertEquals(ManagementClaimPreference.Solo, managementClaimPreference(1, open, "OPEN_TO_JOIN"))
        assertEquals(ManagementClaimPreference.Keep, managementClaimPreference(2, open, "ASK_EVERY_TIME"))
        assertEquals(ManagementClaimPreference.Keep, managementClaimPreference(2, open, "OPEN_TO_JOIN"))
        assertEquals(ManagementClaimPreference.Ask("SOLO"), managementClaimPreference(2, open, "SOLO"))
        // A fixed pair with the same preference stays a pair: nothing is sent.
        val paired = registration("t", pairId = "pair")
        assertEquals(ManagementClaimPreference.Keep, managementClaimPreference(2, paired, "OPEN_TO_JOIN"))
        assertEquals(ManagementClaimPreference.Ask("SOLO"), managementClaimPreference(2, paired, "SOLO"))
    }

    // 暂缓一次 (F9) -----------------------------------------------------------------------------------

    @Test
    fun aFixedPartnersDeferralCounts() {
        val mine = registration("a", pairId = "pair")
        val partner = registration("b", pairId = "pair", deferUsed = true)
        val other = registration("c", pairId = "other", deferUsed = true)
        assertEquals(partner, managementFixedPartner(mine, listOf(mine, partner, other)))
        assertTrue(managementDeferOneRoundUsed(listOf(mine), listOf(mine, partner, other)))
        assertFalse(managementDeferOneRoundUsed(listOf(mine), listOf(mine, other)))
        assertFalse(managementDeferOneRoundUsed(listOf(registration("d")), listOf(partner, other)))
    }

    // 创建登记 (F8) -----------------------------------------------------------------------------------

    private fun overview(vararg machines: ManagementMachine) = ManagementOverview(
        venueName = "测试店",
        venueCode = null,
        terminalName = null,
        terminalOnline = true,
        terminalLastSeenAtMillis = null,
        queueId = "q",
        queueRevision = 1L,
        machineConfigurationRevision = 1L,
        receivedAtMillis = 0L,
        registrationOpen = true,
        queueRules = emptyMap(),
        terminalPolicy = ManagementTerminalPolicy(true, true, 1L, true, true, true, false),
        terminalSettings = ManagementTerminalSettings(
            supported = true,
            revision = 1L,
            showCommonPlayPreview = true,
            registrationControlOpen = true,
            businessHours = BusinessHoursSettings(),
            machineGroups = emptyList(),
            defaultMachineGroupId = DEFAULT_MACHINE_GROUP_ID
        ),
        machines = machines.toList(),
        profiles = emptyList(),
        capabilities = ManagementCapabilities(
            queueReadAll = true,
            queueEditAll = true,
            queueReorder = true,
            registrationControl = true,
            machineStatusEdit = true,
            machineConfigurationEdit = true,
            businessHoursEdit = true,
            commonPlayPreviewEdit = true,
            profileReadPrivate = true,
            profileEditAll = true,
            profileDelete = true,
            profileResetPassword = true,
            terminalPolicyEdit = true,
            auditRead = true
        )
    )

    @Test
    fun creatingIsRefusedOnceTheChosenMachineCannotTakeIt() {
        val other = machine().copy(id = "B", name = "机台 B")
        assertEquals("", managementCreateBlockedReason(overview(machine(), other), null, "Rin", "A", "SOLO"))
        assertEquals(
            "机台已停止使用：机台维护。",
            managementCreateBlockedReason(overview(machine(operational = false), other), null, "Rin", "A", "SOLO")
        )
        assertEquals(
            "机台已有 20 份登记，暂不能创建新的登记。",
            managementCreateBlockedReason(overview(machine(registrationCount = 20), other), null, "Rin", "A", "SOLO")
        )
        assertEquals("这个昵称已有一份有效登记。", managementCreateBlockedReason(overview(machine(positions = listOf(listOf(registration("Rin"))))), null, "rin", "A", "SOLO"))
    }

    // The two machines of a pair as the terminal shows them (e2e of 2026-12-13, item 8) ----------

    private fun pairOf(machine: ManagementMachine, id: String, partner: String) =
        machine.copy(id = id, name = "右侧·机台 $id", pairedMachineId = partner)

    private fun entry(id: String, preview: Boolean = false) = ManagementPairedEntry(id, preview)

    private fun pairedPosition(vararg entries: ManagementPairedEntry) =
        ManagementPairedWaitingPosition(entries.toList(), estimatedWaitMinutes = 12, estimatedWaitUncertain = true)

    @Test
    fun aPreviewOfTheOtherMachineIsNumberedAsTheTerminalNumbersIt() {
        val rin = registration("rin").copy(alsoQueuesAtPairedMachine = true)
        val a = pairOf(machine(positions = listOf(listOf(registration("a1")), listOf(rin))), "A", "B")
        // Machine B's own order: 认真的云朵 third, 悠闲的汽水 fourth; the terminal shows Rin's
        // preview with 悠闲的汽水 at B3, which then passes 认真的云朵 (now B4).
        val b = pairOf(
            machine(positions = listOf(listOf(registration("b1")), listOf(registration("b2")), listOf(registration("cloud")), listOf(registration("soda")))),
            "B",
            "A"
        )
        val shown = managementShownPositions(
            b,
            a,
            listOf(
                pairedPosition(entry("b1")),
                pairedPosition(entry("b2")),
                pairedPosition(entry("rin", preview = true), entry("soda")),
                pairedPosition(entry("cloud"))
            )
        )
        assertEquals(listOf(1, 2, 3, 4), shown.map { it.number })
        assertEquals(listOf("rin"), shown[2].pairedPreviews.map { it.registrationId })
        assertEquals(listOf("soda"), shown[2].registrations.map { it.registrationId })
        // Operations still name the machine's own positions: 悠闲的汽水's is the fourth, 认真的云朵's the third.
        assertEquals(4, shown[2].ownIndex)
        assertEquals(3, shown[3].ownIndex)
        assertEquals(12, shown[2].estimatedWaitMinutes)
        assertTrue(shown[2].estimatedWaitUncertain)
    }

    @Test
    fun anOrderThatDoesNotAddUpKeepsTheMachinesOwn() {
        val rin = registration("rin").copy(alsoQueuesAtPairedMachine = true)
        val a = pairOf(machine(positions = listOf(listOf(rin))), "A", "B")
        val b = pairOf(machine(positions = listOf(listOf(registration("b1")), listOf(registration("b2")))), "B", "A")
        fun numbersOf(vararg positions: ManagementPairedWaitingPosition) =
            managementShownPositions(b, a, positions.toList()).map { position -> position.registrations.map { it.registrationId } }
        val own = listOf(listOf("b1"), listOf("b2"))
        // An unknown registration, one left out, no preview at all, a preview that gave up its place.
        assertEquals(own, numbersOf(pairedPosition(entry("rin", true)), pairedPosition(entry("b1")), pairedPosition(entry("nobody"))))
        assertEquals(own, numbersOf(pairedPosition(entry("rin", true)), pairedPosition(entry("b1"))))
        assertEquals(own, numbersOf(pairedPosition(entry("b1")), pairedPosition(entry("b2"))))
        val skipping = pairOf(machine(positions = listOf(listOf(rin.copy(skipsPairedMachineThisRound = true)))), "A", "B")
        assertEquals(
            own,
            managementShownPositions(b, skipping, listOf(pairedPosition(entry("rin", true)), pairedPosition(entry("b1")), pairedPosition(entry("b2"))))
                .map { position -> position.registrations.map { it.registrationId } }
        )
        // Without a pair, or without the other machine's order, the own order as it is.
        assertEquals(own, managementShownPositions(b, null, null).map { position -> position.registrations.map { it.registrationId } })
    }

    @Test
    fun aRegistrationAnnouncedAtTheOtherMachineSaysWhere() {
        val rin = registration("rin").copy(alsoQueuesAtPairedMachine = true)
        val a = pairOf(machine(positions = listOf(listOf(rin))), "A", "B")
        assertEquals("可能转至 B3", managementArrangementNotice(a, rin, announced = true) { "B3" })
        assertEquals("可能转至 机台 B", managementArrangementNotice(a, rin, announced = true) { null })
        assertNull(managementArrangementNotice(a, rin, announced = false) { "B3" })
        // Its own state comes first, and a machine without a pair says nothing.
        val deferred = rin.copy(deferredOnce = true)
        assertNull(managementArrangementNotice(pairOf(machine(positions = listOf(listOf(deferred))), "A", "B"), deferred, announced = true) { "B3" })
        val pending = rin.copy(pendingCheckIn = true)
        assertNull(managementArrangementNotice(pairOf(machine(positions = listOf(listOf(pending))), "A", "B"), pending, announced = true) { "B3" })
        assertNull(managementArrangementNotice(machine(positions = listOf(listOf(rin))), rin, announced = true) { "B3" })
        // On the tile it stands in place of the passing line and the preference.
        assertEquals("可能转至 B3", managementTileLine(rin.copy(passingOver = listOf("x")), mapOf("x" to "小王"), "可能转至 B3"))
        assertEquals("将暂缓一次", managementTileLine(deferred, emptyMap(), "可能转至 B3"))
    }

    @Test
    fun aPreviewSaysWhenItsCountIsHeld() {
        val rin = registration("rin", preference = "SOLO")
        assertEquals("暂停安排", managementPairedPreviewLine(rin, announced = true, notBeforeMillis = null))
        assertEquals("单人游玩", managementPairedPreviewLine(rin, announced = true, notBeforeMillis = 1L))
        assertEquals("固定组合", managementPairedPreviewLine(registration("p", pairId = "x"), announced = false, notBeforeMillis = null))
    }

    @Test
    fun theCommonPlayPreviewIsReadFromWhatTheOverviewSends() {
        assertEquals("r9", managementCommonPlayPreviewId("{\"registration_id\":\"r9\",\"display_id\":\"认真的月亮\"}"))
        assertEquals("r9", managementCommonPlayPreviewId("r9"))
        assertNull(managementCommonPlayPreviewId(null))
        assertNull(managementCommonPlayPreviewId("{}"))
        val moon = registration("moon")
        val waiting = ManagementWaitingPosition(1, listOf(registration("rin")), null, "{\"registration_id\":\"moon\"}")
        val a = machine().copy(waitingPositions = listOf(waiting, ManagementWaitingPosition(2, listOf(moon), null, null)))
        assertEquals("moon", managementShownPositions(a, null, null).first().commonPlayPreview?.registrationId)
    }

    // What the e2e run of 2026-12-13 found (items 2, 4, 5, 7) -------------------------------------

    @Test
    fun aTickBoxShowsTheValueTappedUntilTheOverviewShowsIt() {
        val sent = ManagementRequestedTick(true, operation = null)
        assertTrue(managementShownTick(actual = false, requested = sent, pending = true, nowMillis = 0L))
        // Refused or failed: the overview's value again.
        assertFalse(managementShownTick(actual = false, requested = sent, pending = false, nowMillis = 0L))
        // Done, the terminal's queue not yet on the server: the value tapped, for a while.
        val done = sent.copy(succeededAtMillis = 1_000L)
        assertTrue(managementShownTick(actual = false, requested = done, pending = false, nowMillis = 30_000L))
        assertFalse(managementShownTick(actual = false, requested = done, pending = false, nowMillis = 1_000L + MANAGEMENT_REQUESTED_TICK_HOLD_MILLIS))
        assertTrue(managementShownTick(actual = true, requested = null, pending = false, nowMillis = 0L))
    }

    @Test
    fun aTapIsFollowedByItsOwnOperationUntilTheOverviewShowsIt() {
        val ticks = ManagementRequestedTicks()
        val sent = ManagementPendingOperation(null, ManagementOperationLabel("更改游玩偏好", "r1", "游玩偏好已更改。"), setOf("r1", "A"), 5L)
        ticks.request(listOf("r1"), ManagementRequestedTick(true, sent))
        // Still the same operation once it knows its command; another one on the registration is not it.
        assertTrue(ticks.pending("r1", listOf(sent.copy(commandId = "c1"))))
        assertFalse(ticks.pending("r1", listOf(sent.copy(sentAtMillis = 9L))))
        assertFalse(ticks.pending("r1", emptyList()))
        ticks.succeeded(listOf("r1"), 7L)
        assertEquals(7L, ticks["r1"]?.succeededAtMillis)
        // Not yet shown: kept; shown: forgotten.
        ticks.forgetShown(overview(machine(positions = listOf(listOf(registration("r1"))))))
        assertEquals(true, ticks["r1"]?.value)
        ticks.forgetShown(overview(machine(positions = listOf(listOf(registration("r1").copy(allowsPassing = true))))))
        assertNull(ticks["r1"])
    }

    @Test
    fun aChainIsTitledAsAWhole() {
        val one = ManagementChainStep("a", "已更改本次游玩偏好。", null) { _, _ -> error("not sent") }
        val two = ManagementChainStep("b", "已允许后方的登记越过这份登记与前方的登记共同游玩。", null) { _, _ -> error("not sent") }
        assertEquals("已更改本次游玩偏好。", managementChainSuccess(listOf(one)))
        assertEquals("操作已完成。", managementChainSuccess(listOf(one, two)))
    }

    @Test
    fun aCreatedRegistrationNamesTheMachineInFull() {
        val a = machine().copy(name = "左侧·机台 A")
        assertEquals(
            "已加入排队",
            managementQueueActionSuccess(ManagementTerminalActionRequest(ManagementQueueAction.ADD_TEMPORARY_REGISTRATION, a, displayId = "Rin", reason = "测试"))
        )
        assertEquals(
            "本轮已结束，下一轮已开始",
            managementQueueActionSuccess(ManagementTerminalActionRequest(ManagementQueueAction.FINISH_ROUND, a, reason = "测试"))
        )
    }

    @Test
    fun thePlayingTimeIsWordedAsTheTerminalWordsIt() {
        val playing = listOf(registration("p", playing = true))
        assertEquals("刚刚开始", managementPlayingTime(machine(playing = playing, playingSince = 0L), nowMillis = 59_000L))
        assertEquals("刚刚开始", managementPlayingTime(machine(playing = playing, playingSince = null), nowMillis = 59_000L))
        assertEquals("已游玩 5 分钟", managementPlayingTime(machine(playing = playing, playingSince = 0L), nowMillis = 5 * 60_000L))
        assertNull(managementPlayingTime(machine(playing = playing, playingSince = 0L, operational = false), nowMillis = 0L))
        assertNull(managementPlayingTime(machine(), nowMillis = 0L))
    }

    // Round 2 on the real terminal (2026-12-13) -----------------------------------------------------

    @Test
    fun theRegistrationExpectedToPlayWithAnotherMayBeTheOnePlaying() {
        val yuki = registration("Yuki", playing = true)
        val rin = registration("Rin")
        val waiting = ManagementWaitingPosition(1, listOf(rin), null, "{\"registration_id\":\"Yuki\",\"display_id\":\"Yuki\"}")
        val b = machine(playing = listOf(yuki)).copy(waitingPositions = listOf(waiting))
        assertEquals("Yuki", managementShownPositions(b, null, null).single().commonPlayPreview?.registrationId)
        assertEquals("预计与“Yuki”共同游玩", managementPartnerTag(overview(b), b, rin))
        assertEquals(listOf("预计与“Yuki”共同游玩"), managementMenuTags(rin, emptyMap(), null, "预计与“Yuki”共同游玩"))
    }

    @Test
    fun theMenuTagsWhoARegistrationPlaysWithAsTheTerminalDoes() {
        val p1 = registration("p1", playing = true)
        val p2 = registration("p2", playing = true)
        val w1 = registration("w1")
        val w2 = registration("w2")
        val f1 = registration("f1", pairId = "x")
        val f2 = registration("f2", pairId = "x")
        val solo = registration("solo", preference = "SOLO")
        val a = machine(playing = listOf(p1, p2), positions = listOf(listOf(w1, w2), listOf(f1, f2), listOf(solo)))
        val o = overview(a)
        assertEquals("正在与“p2”共同游玩", managementPartnerTag(o, a, p1))
        assertEquals("将与“w2”共同游玩", managementPartnerTag(o, a, w1))
        assertEquals("与“f2”共同游玩", managementPartnerTag(o, a, f1))
        assertNull(managementPartnerTag(o, a, solo))
        // In place of the preference or 固定组合; beside a state of its own.
        assertEquals(listOf("与“f2”共同游玩"), managementMenuTags(f1, emptyMap(), null, "与“f2”共同游玩"))
        assertEquals(listOf("单人游玩"), managementMenuTags(solo, emptyMap(), null, null))
        val deferred = w1.copy(deferredOnce = true)
        assertEquals(listOf("将暂缓一次", "将与“w2”共同游玩"), managementMenuTags(deferred, emptyMap(), null, "将与“w2”共同游玩"))
        val noShow = w1.copy(noShowCount = 1)
        // The menu says what the last no-show did, as the terminal's menu (2026-12-21).
        assertEquals(listOf("未到场 1 次，上次为移至队尾", "将与“w2”共同游玩"), managementMenuTags(noShow, emptyMap(), null, "将与“w2”共同游玩"))
        assertEquals(
            listOf("未到场 1 次，上次为暂缓一次"),
            managementMenuTags(noShow.copy(lastNoShowActionWasDefer = true), emptyMap(), null, null)
        )
    }

    @Test
    fun theTwoMachineLineIsTheTerminals() {
        val mika = registration("Mika").copy(alsoQueuesAtPairedMachine = true, skipsPairedMachineThisRound = true, registrationType = "PLAYER_PROFILE")
        val kai = registration("Kai").copy(
            alsoQueuesAtPairedMachine = true,
            registrationType = "PLAYER_PROFILE",
            pairedArrangementAnnounced = true,
            pairedArrangementNotBeforeMillis = 600_000L
        )
        val b = pairOf(machine(positions = listOf(listOf(mika), listOf(kai))), "B", "A")
        val a = pairOf(machine(), "A", "B").copy(name = "左侧·机台 A", pairedWaitingPositions = listOf(pairedPosition(entry("Kai", true))))
        val o = overview(a, b)
        assertEquals(
            "已允许系统在当前机台和 左侧·机台 A 之间安排登记。这份登记游玩一轮之前，不会被安排到另一机台。可以在“更改游玩偏好”中取消。",
            managementPairedStatus(o, b, mika, nowMillis = 0L)?.plain
        )
        val clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date(600_000L))
        val announced = managementPairedStatus(o, b, kai, nowMillis = 0L)
        assertEquals("左侧·机台 A 的位置 A1 已显示这份登记的预览，最早 $clock 之后，这份登记可能自动转至该位置，请合理安排时间。", announced?.highlighted)
        assertEquals("这份登记随时可能自动转至该位置，请合理安排时间。", managementPairedStatus(o, b, kai, nowMillis = 600_000L)?.highlighted?.substringAfter("，"))
        assertEquals(PairedMachineArrangementAnnouncement.Held, managementArrangementAnnouncement(true, null, 0L))
        assertNull(managementArrangementAnnouncement(false, 600_000L, 0L))
        // Off, a 临时登记, or a machine without a pair: no line.
        assertNull(managementPairedStatus(o, b, kai.copy(alsoQueuesAtPairedMachine = false), 0L))
        assertNull(managementPairedStatus(o, b, kai.copy(registrationType = "TEMPORARY"), 0L))
        assertNull(managementPairedStatus(o, b.copy(pairedMachineId = null), kai, 0L))
    }

    @Test
    fun theLastRoundIsToldAsTheTerminalTellsIt() {
        assertEquals("2 分钟前游玩过", managementLastPlayedFact(known = true, lastPlayedAtMillis = 0L, playing = false, nowMillis = 2 * 60_000L))
        assertEquals("尚未游玩", managementLastPlayedFact(known = true, lastPlayedAtMillis = null, playing = false, nowMillis = 0L))
        assertNull(managementLastPlayedFact(known = true, lastPlayedAtMillis = null, playing = true, nowMillis = 0L))
        assertNull(managementLastPlayedFact(known = false, lastPlayedAtMillis = 0L, playing = false, nowMillis = 0L))
    }

    @Test
    fun aWaitInTheLabelColumnBreaksBetweenWords() {
        assertEquals("约 1\u00A0小时\n20\u00A0分钟", managementLabelColumnWait("约 1 小时 20 分钟"))
        assertEquals("最快约 1\u00A0小时\n5\u00A0分钟", managementLabelColumnWait("最快约 1 小时 5 分钟"))
        assertEquals("可能很快\n可以游玩", managementLabelColumnWait("可能很快可以游玩"))
        assertEquals("约 45\u00A0分钟", managementLabelColumnWait("约 45 分钟"))
        assertEquals("2\u00A0小时以上", managementLabelColumnWait("2 小时以上"))
        assertEquals("很快可以游玩", managementLabelColumnWait("很快可以游玩"))
    }

    @Test
    fun aTransferAndARenameAreTitledWithTheirOwnSentences() {
        val a = machine().copy(name = "左侧·机台 A")
        val b = machine().copy(id = "B", name = "右侧·机台 B")
        fun transfer(vararg ids: String) = managementQueueActionSuccess(
            ManagementTerminalActionRequest(ManagementQueueAction.TRANSFER_REGISTRATIONS, a, registrationIds = ids.toList(), targetMachine = b, reason = "测试")
        )
        assertEquals("登记已转至 右侧·机台 B。", transfer("r1"))
        assertEquals("多份登记已转至 右侧·机台 B。", transfer("r1", "r2"))
        assertEquals(
            "登记昵称已修改。",
            managementQueueActionSuccess(ManagementTerminalActionRequest(ManagementQueueAction.RENAME_REGISTRATION, a, registrationIds = listOf("r1"), displayId = "Rin", reason = "测试"))
        )
    }
}
