package com.abcccc.maimaiqueue

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManagementChainTest {
    /** A reading of the server's queue: its revision, and whether it shows the command's change. */
    private data class Reading(val revision: Long, val showsChange: Boolean)

    private fun await(readings: List<Reading?>, attempts: Int = 20): Pair<Reading?, Int> = runBlocking {
        var next = 0
        var pauses = 0
        val found = awaitManagementQueue(
            revisionBefore = 10L,
            read = { readings.getOrNull(next++) },
            revision = { it.revision },
            shows = { it.showsChange },
            attempts = attempts,
            pause = { pauses += 1 }
        )
        found to pauses
    }

    @Test
    fun waitsForANewerQueueThatShowsTheChange() {
        val (found, pauses) = await(
            listOf(
                // Not uploaded yet.
                Reading(10L, showsChange = false),
                // Another change of the terminal, uploaded before this command was carried out.
                Reading(11L, showsChange = false),
                // The upload after the command.
                Reading(12L, showsChange = true),
                Reading(13L, showsChange = true)
            )
        )
        assertEquals(Reading(12L, showsChange = true), found)
        assertEquals(2, pauses)
    }

    @Test
    fun theQueueTheCommandWasDecidedOnNeverCounts() {
        // The same revision cannot hold the change; a reading that seems to is not trusted.
        val (found, _) = await(listOf(Reading(10L, showsChange = true), Reading(11L, showsChange = true)))
        assertEquals(Reading(11L, showsChange = true), found)
    }

    @Test
    fun aFailedReadingCountsAsOneWithoutTheChange() {
        val (found, pauses) = await(listOf(null, null, Reading(11L, showsChange = true)))
        assertEquals(Reading(11L, showsChange = true), found)
        assertEquals(2, pauses)
    }

    @Test
    fun givesUpAfterTheAttempts() {
        val (found, pauses) = await(List(30) { Reading(10L, showsChange = false) }, attempts = 5)
        assertNull(found)
        // A second apart: four pauses between five readings, none after the last.
        assertEquals(4, pauses)
    }

    private fun registration(id: String, name: String, passingOver: List<String> = emptyList(), playing: Boolean = false) =
        ManagementRegistration(
            registrationId = id,
            displayId = name,
            profileId = null,
            qqNumber = null,
            preference = "OPEN_TO_JOIN",
            position = if (playing) "PLAYING" else "WAITING",
            waitingPosition = if (playing) null else 1,
            pendingCheckIn = false,
            deferredOnce = false,
            temporarilyAway = false,
            fixedPair = false,
            fixedPairId = null,
            temporaryAwaySkippedTurns = 0,
            passingOver = passingOver
        )

    @Test
    fun aRegistrationThatPassesOthersSaysWhom() {
        val names = mapOf("r1" to "小王", "r2" to "小陈")
        assertEquals("将越过“小王”", managementTileLine(registration("r3", "小张", listOf("r1")), names))
        assertEquals("将越过“小王”等 2 份登记", managementTileLine(registration("r3", "小张", listOf("r1", "r2")), names))
        // In the playing position the pass is over: the play preference again.
        assertEquals("允许他人加入", managementTileLine(registration("r3", "小张", listOf("r1"), playing = true), names))
        assertEquals("允许他人加入", managementTileLine(registration("r3", "小张"), names))
    }
}
