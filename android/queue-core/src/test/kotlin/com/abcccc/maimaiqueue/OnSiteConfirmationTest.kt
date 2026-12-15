package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * When a registration counts as its player having been on site lately (玩家操作现场队列, plan 2.2):
 * created at the terminal, checked in there, or a round played and ended normally there or by
 * another player. A no-show voids what came before.
 */
class OnSiteConfirmationTest {
    private val policy = QueueEnginePolicy(
        machineStatuses = mapOf("A" to MachineStatus()),
        machineCapacities = mapOf("A" to 2),
        maxRegistrationsPerMachine = 20
    )

    private fun registration(key: Int, profile: String? = "profile-$key") = Registration(
        key = key,
        displayId = "玩家-$key",
        preference = PlayPreference.OPEN_TO_JOIN,
        isTemporary = profile == null,
        playerProfileId = profile,
        createdAtMillis = 100L
    )

    private fun run(
        queue: MachineQueue,
        action: QueueAction,
        origin: QueueActionOrigin = QueueActionOrigin.ON_SITE_TERMINAL,
        presence: PresenceRules = PresenceRules.forOrigin(origin),
        atMillis: Long = 10 * 60_000L
    ): MachineQueue {
        val execution = QueueEngine.execute(
            state = QueueEngineState.single("A", queue),
            action = action,
            context = QueueActionContext(atMillis = atMillis, origin = origin, policy = policy, presence = presence)
        )
        return (execution as QueueActionExecution.Applied).state.queue("A")!!
    }

    private fun MachineQueue.of(key: Int) = allRegistrations.first { it.key == key }

    @Test
    fun creatingAtTheTerminalConfirmsButNotFromAPhone() {
        val added = run(
            MachineQueue(),
            QueueAction.AddRegistrations("A", listOf(registration(1)), RegistrationPlacement.WAITING_TAIL)
        )
        assertEquals(10 * 60_000L, added.of(1).onSiteConfirmedAtMillis)
        val remote = run(
            MachineQueue(),
            QueueAction.AddRegistrations("A", listOf(registration(1)), RegistrationPlacement.WAITING_TAIL),
            origin = QueueActionOrigin.WEBSITE
        )
        assertNull(remote.of(1).onSiteConfirmedAtMillis)
        // A temporary registration has no player to confirm.
        val temporary = run(
            MachineQueue(),
            QueueAction.AddRegistrations("A", listOf(registration(2, profile = null)), RegistrationPlacement.WAITING_TAIL)
        )
        assertNull(temporary.of(2).onSiteConfirmedAtMillis)
    }

    @Test
    fun checkingInConfirms() {
        val pending = registration(1).copy(requiresOnSiteCheckIn = true, wasOnlineRegistration = true)
        val queue = MachineQueue(playing = listOf(registration(9)), waiting = listOf(pending), playingStartedAtMillis = 0L)
        val checked = run(queue, QueueAction.CheckIn("A", 1))
        assertEquals(10 * 60_000L, checked.of(1).onSiteConfirmedAtMillis)
        val remote = run(queue, QueueAction.CheckIn("A", 1), origin = QueueActionOrigin.WEBSITE, presence = PresenceRules(checkIn = true))
        assertEquals(10 * 60_000L, remote.of(1).onSiteConfirmedAtMillis)
    }

    @Test
    fun aRoundEndedNormallyConfirmsItsPlayersExceptTheOneWhoEndedItFromAway() {
        val queue = MachineQueue(
            playing = listOf(registration(1), registration(2)),
            waiting = listOf(registration(3)),
            playingStartedAtMillis = 0L
        )
        val ended = run(queue, QueueAction.FinishRound("A"))
        assertEquals(10 * 60_000L, ended.of(1).onSiteConfirmedAtMillis)
        assertEquals(10 * 60_000L, ended.of(2).onSiteConfirmedAtMillis)
        // The registration that entered was not part of the round.
        assertNull(ended.of(3).onSiteConfirmedAtMillis)

        val byPlayer = run(
            queue,
            QueueAction.FinishRound("A"),
            origin = QueueActionOrigin.MOBILE_DEVICE,
            presence = PresenceRules(roundEnd = true, roundEndExcludedProfileId = "profile-1")
        )
        assertNull(byPlayer.of(1).onSiteConfirmedAtMillis)
        assertEquals(10 * 60_000L, byPlayer.of(2).onSiteConfirmedAtMillis)

        // The management app's round end proves nothing about who was there.
        val byManagement = run(queue, QueueAction.FinishRound("A"), origin = QueueActionOrigin.MANAGEMENT_APP)
        assertNull(byManagement.of(1).onSiteConfirmedAtMillis)
    }

    @Test
    fun aNoShowVoidsWhatCameBefore() {
        val confirmed = registration(1).copy(onSiteConfirmedAtMillis = 5_000L)
        val queue = MachineQueue(
            playing = listOf(confirmed),
            waiting = listOf(registration(2), registration(3)),
            playingStartedAtMillis = 0L
        )
        val reported = run(
            queue,
            QueueAction.MarkNoShow("A", setOf(1), NoShowResolution.MOVE_TO_TAIL),
            origin = QueueActionOrigin.MOBILE_DEVICE
        )
        assertNull(reported.of(1).onSiteConfirmedAtMillis)
        assertEquals(10 * 60_000L, reported.of(1).onSiteConfirmationVoidedAtMillis)
    }

    private fun restore(current: MachineQueue, restored: MachineQueue) =
        QueueAction.RestoreSnapshot("A", expectedCurrentQueue = current, restoredQueue = restored)

    @Test
    fun undoingARoundEndBringsBackTheConfirmationsAsTheyWere() {
        // Player 1 missed a turn earlier: ending the round clears the count, undoing it raises the
        // count again, which is no new no-show (review 2026-12-14).
        val before = MachineQueue(
            playing = listOf(registration(1).copy(noShowCount = 1, onSiteConfirmedAtMillis = 5_000L), registration(2)),
            waiting = listOf(registration(3)),
            playingStartedAtMillis = 0L
        )
        val ended = run(before, QueueAction.FinishRound("A"))
        assertEquals(0, ended.of(1).noShowCount)
        assertEquals(10 * 60_000L, ended.of(1).onSiteConfirmedAtMillis)
        // The terminal's undo (SYSTEM) and the management app's rollback (SYSTEM) alike; nor does
        // an on-site origin make a restore count as anything.
        for (origin in listOf(QueueActionOrigin.SYSTEM, QueueActionOrigin.ON_SITE_TERMINAL)) {
            val undone = run(ended, restore(ended, before), origin = origin, atMillis = 11 * 60_000L)
            assertEquals(1, undone.of(1).noShowCount)
            assertEquals(5_000L, undone.of(1).onSiteConfirmedAtMillis)
            assertNull(undone.of(1).onSiteConfirmationVoidedAtMillis)
            assertNull(undone.of(2).onSiteConfirmedAtMillis)
        }
    }

    @Test
    fun undoingANoShowOrARemovalBringsBackTheConfirmationsAsTheyWere() {
        val before = MachineQueue(
            playing = listOf(registration(1).copy(onSiteConfirmedAtMillis = 5_000L)),
            waiting = listOf(registration(2), registration(3).copy(onSiteConfirmationVoidedAtMillis = 4_000L)),
            playingStartedAtMillis = 0L
        )
        val reported = run(
            before,
            QueueAction.MarkNoShow("A", setOf(1), NoShowResolution.MOVE_TO_TAIL),
            origin = QueueActionOrigin.MOBILE_DEVICE
        )
        assertNull(reported.of(1).onSiteConfirmedAtMillis)
        val undoneNoShow = run(reported, restore(reported, before), origin = QueueActionOrigin.SYSTEM, atMillis = 11 * 60_000L)
        assertEquals(5_000L, undoneNoShow.of(1).onSiteConfirmedAtMillis)
        assertNull(undoneNoShow.of(1).onSiteConfirmationVoidedAtMillis)

        // A registration that comes back is no registration made at the terminal just now.
        val removed = run(before, QueueAction.RemoveRegistrations("A", setOf(2, 3)))
        val undoneRemoval = run(removed, restore(removed, before), atMillis = 11 * 60_000L)
        assertNull(undoneRemoval.of(2).onSiteConfirmedAtMillis)
        assertNull(undoneRemoval.of(3).onSiteConfirmedAtMillis)
        assertEquals(4_000L, undoneRemoval.of(3).onSiteConfirmationVoidedAtMillis)
    }
}
