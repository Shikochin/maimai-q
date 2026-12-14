package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Test

/** A management settings save keeps a game version the terminal holds but does not show. */
class KeepHiddenGameVersionTest {
    private val hidden = DEFAULT_MACHINE_CONFIGURATIONS.getValue(MachineId.A)
        .copy(gameVersion = "PRiSM PLUS", showGameVersion = false)

    @Test
    fun emptyHiddenVersionKeepsTheTerminalsOwn() {
        val requested = hidden.copy(gameVersion = "", capacity = 1)
        val kept = keepHiddenGameVersion(requested, hidden, sameMachine = true)
        assertEquals("PRiSM PLUS", kept.gameVersion)
        assertEquals(false, kept.showGameVersion)
        assertEquals(1, kept.capacity)
    }

    @Test
    fun aVersionTheCommandNamesWins() {
        val requested = hidden.copy(gameVersion = "BUDDiES")
        assertEquals("BUDDiES", keepHiddenGameVersion(requested, hidden, sameMachine = true).gameVersion)
    }

    @Test
    fun anotherMachineAtTheSameLetterStartsEmpty() {
        val requested = hidden.copy(gameVersion = "")
        assertEquals("", keepHiddenGameVersion(requested, hidden, sameMachine = false).gameVersion)
    }

    @Test
    fun noTerminalVersionStaysEmpty() {
        val requested = hidden.copy(gameVersion = "")
        assertEquals("", keepHiddenGameVersion(requested, hidden.copy(gameVersion = ""), sameMachine = true).gameVersion)
    }
}
