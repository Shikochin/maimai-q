package com.abcccc.maimaiqueue

import org.junit.Assert.assertEquals
import org.junit.Test

/** The profile list's order and the machine page's 游戏版本 row (2026-12-13 end-to-end run). */
class ManagementProfilesAndMachinesTest {
    private fun profile(id: String, updatedAtMillis: Long) = ManagementProfile(
        id = id,
        publicPlayerId = null,
        nickname = id,
        gender = "UNDISCLOSED",
        defaultPreference = "ASK_EVERY_TIME",
        qqNumber = null,
        qqVisibility = "TERMINAL_ONLY",
        terminalEditingAllowed = true,
        visitedVenuesPublic = true,
        webAccountBound = false,
        profileRevision = 1L,
        updatedAtMillis = updatedAtMillis
    )

    @Test
    fun anEditedProfileKeepsItsPlaceInTheList() {
        val opened = listOf(profile("a", 300), profile("b", 200), profile("c", 100))
        val order = opened.sortedByDescending { it.updatedAtMillis }.map { it.id }
        // c is edited: the most recently updated now, but its row stays where it was.
        val afterEdit = listOf(profile("a", 300), profile("b", 200), profile("c", 400))
        assertEquals(listOf("a", "b", "c"), managementProfilesInOpenedOrder(afterEdit, order).map { it.id })
    }

    @Test
    fun aProfileAddedMeanwhileComesFirstAndADeletedOneIsLeftOut() {
        val order = listOf("a", "b", "c")
        val now = listOf(profile("c", 100), profile("a", 300), profile("d", 500), profile("e", 600))
        assertEquals(listOf("e", "d", "a", "c"), managementProfilesInOpenedOrder(now, order).map { it.id })
    }

    @Test
    fun aHiddenGameVersionIsShownAsNotShownRatherThanNotFilledIn() {
        val machine = MachineConfiguration(remark = "右侧")
        // The terminal does not upload a hidden version: the app reads it as empty.
        assertEquals("不显示", managementGameVersionValue(machine.copy(gameVersion = "", showGameVersion = false)))
        assertEquals("PRiSM·不显示", managementGameVersionValue(machine.copy(gameVersion = "PRiSM", showGameVersion = false)))
        assertEquals("PRiSM", managementGameVersionValue(machine.copy(gameVersion = "PRiSM", showGameVersion = true)))
    }
}
